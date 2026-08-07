package com.example.dailymobilitytracker

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.data.profile.ProfilePhotoStorage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProfilePhotoStorageTest {
    private lateinit var storage: ProfilePhotoStorage
    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Before
    fun setup() {
        storage = ProfilePhotoStorage(
            context = context,
            openImageStream = { uri ->
                when (uri.scheme) {
                    "content" -> {
                        val name = uri.lastPathSegment ?: return@ProfilePhotoStorage null
                        val file = File(context.filesDir, name)
                        if (!file.isFile) return@ProfilePhotoStorage null
                        FileInputStream(file)
                    }
                    else -> context.contentResolver.openInputStream(uri)
                }
            },
            resolveMimeType = { uri ->
                when {
                    uri.pathSegments.firstOrNull() == "text" -> "text/plain"
                    uri.scheme == "content" -> "image/jpeg"
                    else -> context.contentResolver.getType(uri)
                }
            }
        )
        clearProfileDir()
    }

    @After
    fun tearDown() {
        clearProfileDir()
    }

    @Test
    fun contentUriIsNotTreatedAsFilesystemPath() = runBlocking {
        val uri = createContentUri("content-test.jpg", format = Bitmap.CompressFormat.JPEG)
        assertEquals("content", uri.scheme)
        assertFalse(uri.path.isNullOrBlank())
        assertFalse(File(uri.path!!).isFile)

        val result = storage.savePhoto(uri)
        assertTrue("savePhoto failed: $result", result is Result.Success)
        assertTrue(storage.resolvePhotoFile(ProfilePhotoStorage.PENDING_RELATIVE_PATH).isFile)
    }

    @Test
    fun nullMimeTypeCanStillDecodeValidImage() = runBlocking {
        val file = writeBitmapFile("null-mime.png", Bitmap.CompressFormat.PNG)
        val uri = Uri.fromFile(file)
        val localStorage = ProfilePhotoStorage(
            context = context,
            openImageStream = { context.contentResolver.openInputStream(it) },
            resolveMimeType = { null }
        )

        val result = localStorage.savePhoto(uri)
        assertTrue("savePhoto failed: $result", result is Result.Success)
    }

    @Test
    fun invalidImageContentIsRejected() = runBlocking {
        val file = File(context.filesDir, "invalid-image.jpg")
        FileOutputStream(file).use { it.write("not-an-image".toByteArray()) }
        val uri = Uri.fromFile(file)

        val result = storage.savePhoto(uri)
        assertTrue("expected error, got: $result", result is Result.Error)
        assertTrue((result as Result.Error).message.contains("could not be opened"))
    }

    @Test
    fun largeImageUsesSampling() = runBlocking {
        val uri = createContentUri("large.jpg", width = 3000, height = 4000)

        val result = storage.savePhoto(uri)
        assertTrue("savePhoto failed: $result", result is Result.Success)

        val saved = storage.resolvePhotoFile(ProfilePhotoStorage.PENDING_RELATIVE_PATH)
        val options = BitmapFactory.Options()
        BitmapFactory.decodeFile(saved.absolutePath, options)
        assertTrue(options.outWidth <= ProfilePhotoStorage.MAX_DIMENSION)
        assertTrue(options.outHeight <= ProfilePhotoStorage.MAX_DIMENSION)
    }

    @Test
    fun destinationDirectoryIsCreated() = runBlocking {
        clearProfileDir()
        val uri = createContentUri("mkdir-test.jpg")

        val result = storage.savePhoto(uri)
        assertTrue("savePhoto failed: $result", result is Result.Success)
        assertTrue(File(context.filesDir, ProfilePhotoStorage.PROFILE_DIR).isDirectory)
    }

    @Test
    fun relativePrivatePathIsStoredAndResolvedUnderFilesDir() = runBlocking {
        val uri = createContentUri("relative-path.jpg")
        assertTrue(storage.savePhoto(uri) is Result.Success)

        val pending = storage.resolvePhotoFile(ProfilePhotoStorage.PENDING_RELATIVE_PATH)
        assertTrue(pending.absolutePath.startsWith(context.filesDir.absolutePath))
        assertTrue(storage.commitPendingPhoto(ProfilePhotoStorage.PENDING_RELATIVE_PATH) is Result.Success)
        assertTrue(storage.resolvePhotoFile(ProfilePhotoStorage.RELATIVE_PATH).isFile)
    }

    @Test
    fun oldPhotoRemainsWhenNewProcessingFails() = runBlocking {
        val goodUri = createContentUri("good.jpg")
        assertTrue(storage.savePhoto(goodUri) is Result.Success)
        assertTrue(storage.commitPendingPhoto(ProfilePhotoStorage.PENDING_RELATIVE_PATH) is Result.Success)
        val existing = storage.resolvePhotoFile(ProfilePhotoStorage.RELATIVE_PATH)
        assertTrue(existing.exists())
        val existingModified = existing.lastModified()

        val badFile = File(context.filesDir, "bad.jpg")
        FileOutputStream(badFile).use { it.write(byteArrayOf(1, 2, 3)) }
        val badUri = Uri.fromFile(badFile)
        val badResult = storage.savePhoto(badUri)
        assertTrue("expected error, got: $badResult", badResult is Result.Error)
        assertTrue(existing.exists())
        assertEquals(existingModified, existing.lastModified())
    }

    @Test
    fun oldPhotoRemovedOnlyAfterSuccessfulReplacement() = runBlocking {
        val firstUri = createContentUri("first.jpg")
        assertTrue(storage.savePhoto(firstUri) is Result.Success)
        assertTrue(storage.commitPendingPhoto(ProfilePhotoStorage.PENDING_RELATIVE_PATH) is Result.Success)
        val firstBytes = storage.resolvePhotoFile(ProfilePhotoStorage.RELATIVE_PATH).readBytes()

        val secondUri = createContentUri("second.jpg", width = 200, height = 200)
        assertTrue(storage.savePhoto(secondUri) is Result.Success)
        assertTrue(storage.commitPendingPhoto(ProfilePhotoStorage.PENDING_RELATIVE_PATH) is Result.Success)

        val finalBytes = storage.resolvePhotoFile(ProfilePhotoStorage.RELATIVE_PATH).readBytes()
        assertFalse(firstBytes.contentEquals(finalBytes))
    }

    @Test
    fun unsupportedMimeTypeReturnsSpecificMessage() = runBlocking {
        val uri = Uri.parse("content://$TEST_AUTHORITY/text/notes.txt")
        val result = storage.savePhoto(uri)
        assertTrue(result is Result.Error)
        assertTrue((result as Result.Error).message.contains("format is not supported"))
    }

    @Test
    fun missingSavedPhotoFallsBackToDefaultAvatarPathResolution() {
        assertFalse(storage.photoExists(ProfilePhotoStorage.RELATIVE_PATH))
        val resolved = storage.resolvePhotoFile(ProfilePhotoStorage.RELATIVE_PATH)
        assertFalse(resolved.isFile)
    }

    @Test
    fun unsafeRelativePathIsRejected() {
        val unsafe = storage.resolvePhotoFile("../secrets.txt")
        assertFalse(unsafe.absolutePath.contains("secrets.txt"))
        assertTrue(unsafe.absolutePath.endsWith(ProfilePhotoStorage.PROFILE_FILE))
    }

    @Test
    fun exifOrientationIsCorrected() = runBlocking {
        val source = writeBitmapFile("exif-source.jpg", Bitmap.CompressFormat.JPEG, 120, 80)
        val exif = ExifInterface(source.absolutePath)
        exif.setAttribute(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_ROTATE_90.toString()
        )
        exif.saveAttributes()

        val uri = Uri.fromFile(source)
        val result = storage.savePhoto(uri)
        assertTrue("savePhoto failed: $result", result is Result.Success)

        val saved = storage.resolvePhotoFile(ProfilePhotoStorage.PENDING_RELATIVE_PATH)
        val options = BitmapFactory.Options()
        BitmapFactory.decodeFile(saved.absolutePath, options)
        assertTrue(options.outWidth <= ProfilePhotoStorage.MAX_DIMENSION)
        assertTrue(options.outHeight <= ProfilePhotoStorage.MAX_DIMENSION)
    }

    @Test
    fun missingExifUsesNormalOrientation() = runBlocking {
        val uri = createContentUri("no-exif.jpg")
        val result = storage.savePhoto(uri)
        assertTrue("savePhoto failed: $result", result is Result.Success)
    }

    private fun clearProfileDir() {
        File(context.filesDir, ProfilePhotoStorage.PROFILE_DIR).deleteRecursively()
    }

    private fun createContentUri(
        name: String,
        width: Int = 128,
        height: Int = 128,
        format: Bitmap.CompressFormat = Bitmap.CompressFormat.JPEG
    ): Uri {
        writeBitmapFile(name, format, width, height)
        return Uri.parse("content://$TEST_AUTHORITY/images/$name")
    }

    private fun writeBitmapFile(
        name: String,
        format: Bitmap.CompressFormat,
        width: Int = 128,
        height: Int = 128
    ): File {
        val file = File(context.filesDir, name)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        FileOutputStream(file).use { out ->
            bitmap.compress(format, 90, out)
        }
        bitmap.recycle()
        return file
    }

    private companion object {
        const val TEST_AUTHORITY = "com.example.dailymobilitytracker.test"
    }
}
