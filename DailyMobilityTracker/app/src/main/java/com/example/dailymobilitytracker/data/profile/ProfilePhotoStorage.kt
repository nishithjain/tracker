package com.example.dailymobilitytracker.data.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.example.dailymobilitytracker.core.Result
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.roundToInt

class ProfilePhotoStorage(
    private val context: Context,
    private val openImageStream: (Uri) -> java.io.InputStream? = { uri ->
        context.contentResolver.openInputStream(uri)
    },
    private val resolveMimeType: (Uri) -> String? = { uri ->
        context.contentResolver.getType(uri)
    }
) {
    suspend fun savePhoto(sourceUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        var working: Bitmap? = null
        var tempFile: File? = null
        try {
            Log.d(TAG, "savePhoto: scheme=${sourceUri.scheme}")
            when (val failure = validateMimeType(sourceUri)) {
                is PhotoProcessFailure.UnsupportedFormat ->
                    return@withContext Result.Error(failure.userMessage)
                else -> Unit
            }

            if (!looksLikeSupportedImage(sourceUri)) {
                Log.w(TAG, "savePhoto: content does not look like a supported image")
                return@withContext Result.Error(PhotoProcessFailure.UnreadableImage.userMessage)
            }

            val decodeResult = decodeBitmap(sourceUri, MAX_DIMENSION)
            if (decodeResult is DecodeResult.Failure) {
                Log.w(
                    TAG,
                    "savePhoto: decode failed at ${decodeResult.stage}: " +
                        decodeResult.cause?.javaClass?.simpleName
                )
                return@withContext Result.Error(decodeResult.failure.userMessage)
            }

            var bitmap = (decodeResult as DecodeResult.Success).bitmap
            working = bitmap

            val oriented = applyExifOrientation(sourceUri, bitmap)
            if (oriented !== bitmap) {
                bitmap.recycle()
                bitmap = oriented
                working = bitmap
            }

            val scaled = scaleDown(bitmap, MAX_DIMENSION)
            if (scaled !== bitmap) {
                bitmap.recycle()
                bitmap = scaled
                working = bitmap
            }

            val software = bitmap.copy(Bitmap.Config.ARGB_8888, false)
                ?: return@withContext Result.Error(PhotoProcessFailure.StorageFailure(null).userMessage)
            if (software !== bitmap) {
                bitmap.recycle()
                bitmap = software
                working = bitmap
            }

            Log.d(TAG, "savePhoto: output ${bitmap.width}x${bitmap.height}")

            val profileDir = File(context.filesDir, PROFILE_DIR)
            if (!profileDir.exists() && !profileDir.mkdirs()) {
                return@withContext Result.Error(PhotoProcessFailure.StorageFailure(null).userMessage)
            }

            val jpegBytes = java.io.ByteArrayOutputStream().use { buffer ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, buffer)) {
                    throw IOException("Bitmap.compress returned false")
                }
                buffer.toByteArray()
            }
            if (jpegBytes.isEmpty()) {
                return@withContext Result.Error(PhotoProcessFailure.StorageFailure(null).userMessage)
            }

            tempFile = File(profileDir, TEMP_FILE)
            FileOutputStream(tempFile).use { output ->
                output.write(jpegBytes)
                output.flush()
            }
            if (!tempFile.isFile || tempFile.length() <= 0L) {
                tempFile.delete()
                return@withContext Result.Error(PhotoProcessFailure.StorageFailure(null).userMessage)
            }

            val pendingFile = File(profileDir, PENDING_FILE)
            if (pendingFile.exists()) pendingFile.delete()
            if (!tempFile.renameTo(pendingFile)) {
                tempFile.copyTo(pendingFile, overwrite = true)
                tempFile.delete()
            }
            tempFile = null

            Log.d(TAG, "savePhoto: saved pending photo bytes=${jpegBytes.size}")
            Result.Success(PENDING_RELATIVE_PATH)
        } catch (error: OutOfMemoryError) {
            Log.e(TAG, "savePhoto: out of memory", error)
            tempFile?.delete()
            Result.Error(PhotoProcessFailure.TooLarge.userMessage)
        } catch (error: SecurityException) {
            Log.e(TAG, "savePhoto: permission denied", error)
            tempFile?.delete()
            Result.Error(PhotoProcessFailure.PermissionDenied.userMessage)
        } catch (error: Exception) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            Log.e(TAG, "savePhoto: unexpected failure", error)
            tempFile?.delete()
            Result.Error(PhotoProcessFailure.StorageFailure(error).userMessage)
        } finally {
            working?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    suspend fun deletePhoto(relativePath: String?): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val file = resolvePhotoFile(relativePath ?: RELATIVE_PATH)
            if (file.exists() && !file.delete()) {
                Log.w(TAG, "Unable to delete profile photo")
            }
            Result.Success(Unit)
        } catch (exception: Exception) {
            Log.e(TAG, "Failed to delete profile photo", exception)
            Result.Error("Unable to remove the profile photo.")
        }
    }

    fun resolvePhotoFile(relativePath: String?): File {
        val normalized = normalizeRelativePath(relativePath) ?: RELATIVE_PATH
        return File(context.filesDir, normalized)
    }

    fun photoExists(relativePath: String?): Boolean {
        val normalized = normalizeRelativePath(relativePath) ?: return false
        return File(context.filesDir, normalized).isFile
    }

    private fun normalizeRelativePath(relativePath: String?): String? {
        val path = relativePath?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (path.contains("..") || path.startsWith("/") || path.contains(":")) return null
        if (!path.startsWith("$PROFILE_DIR/")) return null
        return path
    }

    private fun validateMimeType(uri: Uri): PhotoProcessFailure? {
        val mime = resolveMimeType(uri)
        Log.d(TAG, "validateMimeType: mime=$mime")
        if (mime == null) return null
        if (mime.startsWith("image/")) return null
        if (mime == "application/octet-stream") return null
        return PhotoProcessFailure.UnsupportedFormat(mime)
    }

    private fun looksLikeSupportedImage(uri: Uri): Boolean {
        return try {
            openImageStream(uri)?.use { stream ->
                val header = ByteArray(16)
                val read = stream.read(header)
                if (read < 3) return false
                isJpegHeader(header, read) ||
                    isPngHeader(header, read) ||
                    isWebpHeader(header, read) ||
                    isGifHeader(header, read) ||
                    isHeifHeader(header, read)
            } ?: false
        } catch (error: Exception) {
            Log.w(TAG, "looksLikeSupportedImage failed: ${error.javaClass.simpleName}")
            false
        }
    }

    private fun isJpegHeader(header: ByteArray, read: Int): Boolean =
        read >= 3 &&
            header[0] == 0xFF.toByte() &&
            header[1] == 0xD8.toByte() &&
            header[2] == 0xFF.toByte()

    private fun isPngHeader(header: ByteArray, read: Int): Boolean =
        read >= 8 &&
            header[0] == 0x89.toByte() &&
            header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() &&
            header[3] == 0x47.toByte()

    private fun isWebpHeader(header: ByteArray, read: Int): Boolean =
        read >= 12 &&
            header[0] == 'R'.code.toByte() &&
            header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() &&
            header[3] == 'F'.code.toByte() &&
            header[8] == 'W'.code.toByte() &&
            header[9] == 'E'.code.toByte() &&
            header[10] == 'B'.code.toByte() &&
            header[11] == 'P'.code.toByte()

    private fun isGifHeader(header: ByteArray, read: Int): Boolean =
        read >= 6 &&
            header[0] == 'G'.code.toByte() &&
            header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() &&
            header[3] == '8'.code.toByte()

    private fun isHeifHeader(header: ByteArray, read: Int): Boolean {
        if (read < 12) return false
        val brand = String(header, 4, 4, Charsets.US_ASCII)
        if (brand != "ftyp") return false
        val minor = String(header, 8, 4, Charsets.US_ASCII)
        return minor.startsWith("heic") ||
            minor.startsWith("heif") ||
            minor.startsWith("mif1") ||
            minor.startsWith("msf1")
    }

    private sealed interface DecodeResult {
        data class Success(val bitmap: Bitmap) : DecodeResult
        data class Failure(
            val failure: PhotoProcessFailure,
            val stage: String,
            val cause: Throwable?
        ) : DecodeResult
    }

    private fun decodeBitmap(uri: Uri, maxDimension: Int): DecodeResult {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        if (!decodeBounds(uri, bounds) || bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return DecodeResult.Failure(
                PhotoProcessFailure.UnreadableImage,
                stage = "preflight-bounds",
                cause = null
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            decodeWithImageDecoder(uri, maxDimension)?.let { bitmap ->
                if (canCompressToJpeg(bitmap)) {
                    return DecodeResult.Success(bitmap)
                }
                Log.w(TAG, "decodeWithImageDecoder produced bitmap that cannot compress; falling back")
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
        return decodeWithBitmapFactory(uri, maxDimension)
    }

    private fun canCompressToJpeg(bitmap: Bitmap): Boolean {
        return try {
            val probe = java.io.ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, probe) && probe.size() > 0
        } catch (_: Exception) {
            false
        }
    }

    private fun decodeWithImageDecoder(uri: Uri, maxDimension: Int): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return try {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val width = info.size.width
                val height = info.size.height
                if (width <= 0 || height <= 0) {
                    throw IOException("Invalid image dimensions: ${width}x$height")
                }
                val scale = calculateScale(width, height, maxDimension)
                decoder.setTargetSize(
                    (width * scale).roundToInt().coerceAtLeast(1),
                    (height * scale).roundToInt().coerceAtLeast(1)
                )
            }
            ensureSoftwareBitmap(decoded)
        } catch (error: Exception) {
            Log.w(TAG, "decodeWithImageDecoder failed: ${error.javaClass.simpleName}")
            null
        }
    }

    private fun decodeWithBitmapFactory(uri: Uri, maxDimension: Int): DecodeResult {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        if (!decodeBounds(uri, bounds)) {
            return DecodeResult.Failure(
                PhotoProcessFailure.UnreadableImage,
                stage = "bounds",
                cause = null
            )
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return DecodeResult.Failure(
                PhotoProcessFailure.UnreadableImage,
                stage = "bounds-dimensions",
                cause = null
            )
        }

        val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
        Log.d(
            TAG,
            "decodeWithBitmapFactory: ${bounds.outWidth}x${bounds.outHeight}, sampleSize=$sampleSize"
        )

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val bitmap = decodeSampledBitmap(uri, options)
            ?: return DecodeResult.Failure(
                PhotoProcessFailure.UnreadableImage,
                stage = "bitmap",
                cause = null
            )
        return DecodeResult.Success(ensureSoftwareBitmap(bitmap))
    }

    private fun decodeBounds(
        uri: Uri,
        bounds: BitmapFactory.Options
    ): Boolean {
        val streamOk = try {
            openImageStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
                bounds.outWidth > 0 && bounds.outHeight > 0
            } ?: false
        } catch (error: Exception) {
            Log.w(TAG, "decodeBounds via stream failed: ${error.javaClass.simpleName}")
            false
        }
        if (streamOk) return true

        bounds.outWidth = 0
        bounds.outHeight = 0
        return try {
            openImageFileDescriptor(uri)?.use { pfd ->
                BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, bounds)
                bounds.outWidth > 0 && bounds.outHeight > 0
            } ?: false
        } catch (error: Exception) {
            Log.w(TAG, "decodeBounds via FD failed: ${error.javaClass.simpleName}")
            false
        }
    }

    private fun decodeSampledBitmap(
        uri: Uri,
        options: BitmapFactory.Options
    ): Bitmap? {
        try {
            openImageStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)?.let { return it }
            }
        } catch (error: Exception) {
            Log.w(TAG, "decodeSampledBitmap via stream failed: ${error.javaClass.simpleName}")
        }
        return try {
            openImageFileDescriptor(uri)?.use { pfd ->
                BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, options)
            }
        } catch (error: Exception) {
            Log.w(TAG, "decodeSampledBitmap via FD failed: ${error.javaClass.simpleName}")
            null
        }
    }

    private fun openImageFileDescriptor(uri: Uri) =
        try {
            context.contentResolver.openFileDescriptor(uri, "r")
        } catch (error: Exception) {
            Log.w(TAG, "openFileDescriptor failed: ${error.javaClass.simpleName}")
            null
        }

    private fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var sampleSize = 1
        val halfWidth = width / 2
        val halfHeight = height / 2
        while (halfWidth / sampleSize >= maxDimension && halfHeight / sampleSize >= maxDimension) {
            sampleSize *= 2
        }
        return sampleSize.coerceAtLeast(1)
    }

    private fun calculateScale(width: Int, height: Int, maxDimension: Int): Float {
        val largest = maxOf(width, height)
        return if (largest <= maxDimension) 1f else maxDimension.toFloat() / largest.toFloat()
    }

    private fun applyExifOrientation(uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = readExifOrientation(uri)
        Log.d(TAG, "applyExifOrientation: orientation=$orientation")
        if (
            orientation == ExifInterface.ORIENTATION_NORMAL ||
            orientation == ExifInterface.ORIENTATION_UNDEFINED
        ) {
            return bitmap
        }
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return try {
            ensureSoftwareBitmap(
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            )
        } catch (error: Exception) {
            Log.w(TAG, "applyExifOrientation failed: ${error.javaClass.simpleName}")
            bitmap
        }
    }

    private fun readExifOrientation(uri: Uri): Int {
        return try {
            openImageStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: try {
                openImageFileDescriptor(uri)?.use { pfd ->
                    ExifInterface(pfd.fileDescriptor).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }
            } catch (error: Exception) {
                Log.w(TAG, "readExifOrientation via FD failed: ${error.javaClass.simpleName}")
                null
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun scaleDown(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxDimension) return bitmap
        val scale = maxDimension.toFloat() / largest.toFloat()
        val width = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val height = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return ensureSoftwareBitmap(Bitmap.createScaledBitmap(bitmap, width, height, true))
    }

    private fun ensureSoftwareBitmap(bitmap: Bitmap): Bitmap {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || bitmap.config != Bitmap.Config.HARDWARE) {
            return bitmap
        }
        return bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: bitmap
    }

    suspend fun commitPendingPhoto(pendingRelativePath: String?): Result<String?> =
        withContext(Dispatchers.IO) {
            try {
                if (pendingRelativePath.isNullOrBlank()) return@withContext Result.Success(null)
                val normalized = normalizeRelativePath(pendingRelativePath)
                    ?: return@withContext Result.Error("Selected photo is no longer available.")
                if (normalized == RELATIVE_PATH) return@withContext Result.Success(RELATIVE_PATH)
                val pending = resolvePhotoFile(normalized)
                if (!pending.isFile) {
                    return@withContext Result.Error("Selected photo is no longer available.")
                }
                val profileDir = File(context.filesDir, PROFILE_DIR).apply { mkdirs() }
                val finalFile = File(profileDir, PROFILE_FILE)
                if (finalFile.exists() && !finalFile.delete()) {
                    Log.w(TAG, "Unable to delete previous profile photo before commit")
                }
                if (!pending.renameTo(finalFile)) {
                    pending.copyTo(finalFile, overwrite = true)
                    pending.delete()
                }
                Result.Success(RELATIVE_PATH)
            } catch (exception: Exception) {
                Log.e(TAG, "Failed to commit pending photo", exception)
                Result.Error(PhotoProcessFailure.StorageFailure(exception).userMessage)
            }
        }

    suspend fun discardPendingPhoto() = withContext(Dispatchers.IO) {
        val pending = File(context.filesDir, PENDING_RELATIVE_PATH)
        if (pending.exists()) pending.delete()
        val temp = File(context.filesDir, TEMP_RELATIVE_PATH)
        if (temp.exists()) temp.delete()
    }

    private sealed class PhotoProcessFailure {
        abstract val userMessage: String

        data object UnreadableImage : PhotoProcessFailure() {
            override val userMessage =
                "The selected image could not be opened. Please choose another photo."
        }

        data class UnsupportedFormat(val mimeType: String?) : PhotoProcessFailure() {
            override val userMessage =
                "This image format is not supported. Please choose a JPEG, PNG, or WebP image."
        }

        data object TooLarge : PhotoProcessFailure() {
            override val userMessage =
                "The selected image is too large to process. Please choose a smaller photo."
        }

        data object PermissionDenied : PhotoProcessFailure() {
            override val userMessage =
                "The app could not access the selected photo. Please select it again."
        }

        data class StorageFailure(val cause: Throwable?) : PhotoProcessFailure() {
            override val userMessage =
                "The photo was opened but could not be saved. Please try again."
        }
    }

    companion object {
        private const val TAG = "ProfilePhotoStorage"
        const val PROFILE_DIR = "profile"
        const val PROFILE_FILE = "profile_photo.jpg"
        const val PENDING_FILE = "profile_photo_pending.jpg"
        const val TEMP_FILE = "profile_photo.tmp"
        const val RELATIVE_PATH = "$PROFILE_DIR/$PROFILE_FILE"
        const val PENDING_RELATIVE_PATH = "$PROFILE_DIR/$PENDING_FILE"
        const val TEMP_RELATIVE_PATH = "$PROFILE_DIR/$TEMP_FILE"
        const val MAX_DIMENSION = 1024
        const val JPEG_QUALITY = 90
    }
}
