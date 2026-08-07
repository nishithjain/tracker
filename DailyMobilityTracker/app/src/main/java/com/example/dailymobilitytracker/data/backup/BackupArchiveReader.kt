package com.example.dailymobilitytracker.data.backup

import android.content.Context
import android.net.Uri
import com.example.dailymobilitytracker.domain.backup.BackupArchivePaths
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipFile

/**
 * Copies a backup ZIP from a content URI into staging and extracts it with ZIP-slip protection.
 */
class BackupArchiveReader(
    private val context: Context
) {
    data class ExtractedArchive(
        val zipFile: File,
        val extractDir: File,
        val extractedFiles: Map<String, File>
    )

    fun copyAndExtract(uri: Uri, stagingDir: File): ExtractedArchive {
        if (!stagingDir.exists() && !stagingDir.mkdirs()) {
            throw IOException("Unable to create restore staging directory.")
        }
        val zipFile = File(stagingDir, "backup.zip")
        val extractDir = File(stagingDir, "extracted").also {
            if (it.exists()) it.deleteRecursively()
            if (!it.mkdirs()) throw IOException("Unable to create extract directory.")
        }

        copyUriToFile(uri, zipFile)
        if (zipFile.length() > MAX_ZIP_BYTES) {
            throw IOException(
                "This backup file is too large. Maximum size is ${MAX_ZIP_BYTES / (1024 * 1024)} MB."
            )
        }

        val extracted = extractZip(zipFile, extractDir)
        return ExtractedArchive(zipFile = zipFile, extractDir = extractDir, extractedFiles = extracted)
    }

    fun copyUriToFile(uri: Uri, destination: File) {
        val resolver = context.contentResolver
        resolver.openInputStream(uri)?.use { input ->
            copyLimited(input, destination, MAX_ZIP_BYTES)
        } ?: throw IOException("Unable to open the selected backup file.")
    }

    fun extractZip(zipFile: File, destDir: File): Map<String, File> {
        val extracted = linkedMapOf<String, File>()
        var totalExtracted = 0L
        ZipFile(zipFile).use { zip ->
            val entries = zip.entries().asSequence().toList()
            if (entries.size > MAX_FILE_COUNT) {
                throw IOException("This backup contains too many files.")
            }
            for (entry in entries) {
                if (entry.isDirectory) continue
                val relative = sanitizeEntryName(entry.name)
                enforcePerFileLimit(relative, entry.size)
                val outFile = File(destDir, relative)
                val canonicalDest = destDir.canonicalFile
                val canonicalOut = outFile.canonicalFile
                if (!canonicalOut.path.startsWith(canonicalDest.path + File.separator) &&
                    canonicalOut != canonicalDest
                ) {
                    throw IOException("Invalid path in backup archive.")
                }
                outFile.parentFile?.mkdirs()
                zip.getInputStream(entry).use { input ->
                    val limit = perFileLimit(relative)
                    copyLimited(input, outFile, limit)
                }
                totalExtracted += outFile.length()
                if (totalExtracted > MAX_EXTRACTED_BYTES) {
                    throw IOException("This backup expands to more than the allowed size.")
                }
                if (extracted.containsKey(relative)) {
                    throw IOException("Duplicate entry in backup archive: $relative")
                }
                extracted[relative] = outFile
            }
        }
        return extracted
    }

    private fun sanitizeEntryName(raw: String): String {
        val path = raw.replace('\\', '/').trim()
        if (path.isEmpty()) throw IOException("Empty path in backup archive.")
        if (path.startsWith("/") || path.startsWith("\\") || path.contains(":")) {
            throw IOException("Absolute paths are not allowed in backup archives.")
        }
        val segments = path.split('/')
        if (segments.any { it.isEmpty() || it == "." || it == ".." }) {
            throw IOException("Path traversal is not allowed in backup archives.")
        }
        return segments.joinToString("/")
    }

    private fun enforcePerFileLimit(path: String, reportedSize: Long) {
        if (reportedSize < 0) return
        val limit = perFileLimit(path)
        if (reportedSize > limit) {
            throw IOException("A file in the backup exceeds the allowed size ($path).")
        }
    }

    private fun perFileLimit(path: String): Long = when (path) {
        BackupArchivePaths.METADATA -> MAX_METADATA_BYTES
        BackupArchivePaths.PROFILE -> MAX_PROFILE_JSON_BYTES
        BackupArchivePaths.WORKOUTS -> MAX_WORKOUTS_BYTES
        BackupArchivePaths.PROFILE_PHOTO -> MAX_PHOTO_BYTES
        else -> MAX_EXTRACTED_BYTES
    }

    private fun copyLimited(input: InputStream, destination: File, maxBytes: Long) {
        destination.outputStream().use { output ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) {
                    throw IOException("File exceeds the allowed size limit.")
                }
                output.write(buffer, 0, read)
            }
            output.flush()
        }
    }

    companion object {
        const val MAX_ZIP_BYTES = 250L * 1024L * 1024L
        const val MAX_EXTRACTED_BYTES = 500L * 1024L * 1024L
        const val MAX_FILE_COUNT = 100
        const val MAX_PHOTO_BYTES = 20L * 1024L * 1024L
        const val MAX_METADATA_BYTES = 1L * 1024L * 1024L
        const val MAX_PROFILE_JSON_BYTES = 1L * 1024L * 1024L
        const val MAX_WORKOUTS_BYTES = 2L * 1024L * 1024L
    }
}
