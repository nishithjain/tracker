package com.example.dailymobilitytracker.data.backup

import java.io.BufferedOutputStream
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes a backup ZIP from staged files. Entry names must be relative and traversal-safe.
 */
class BackupArchiveWriter {
    fun write(output: OutputStream, entries: Map<String, File>) {
        require(entries.isNotEmpty()) { "Backup archive requires at least one entry." }
        ZipOutputStream(BufferedOutputStream(output)).use { zip ->
            for ((rawPath, file) in entries) {
                val path = normalizeEntryPath(rawPath)
                require(file.isFile) { "Missing staged file for archive entry: $path" }
                zip.putNextEntry(ZipEntry(path))
                file.inputStream().use { input -> input.copyTo(zip) }
                zip.closeEntry()
            }
            zip.finish()
        }
    }

    companion object {
        fun normalizeEntryPath(raw: String): String {
            val path = raw.replace('\\', '/').trim().trimStart('/')
            require(path.isNotEmpty()) { "Archive entry path is empty." }
            require(!path.startsWith("/")) { "Absolute archive paths are not allowed." }
            require(!path.contains(":")) { "Invalid archive entry path: $path" }
            val segments = path.split('/')
            require(segments.none { it.isEmpty() || it == "." || it == ".." }) {
                "Path traversal is not allowed in archive entry: $path"
            }
            return path
        }
    }
}
