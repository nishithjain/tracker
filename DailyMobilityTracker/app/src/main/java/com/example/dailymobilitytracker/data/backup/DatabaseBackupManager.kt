package com.example.dailymobilitytracker.data.backup

import android.content.Context
import com.example.dailymobilitytracker.data.local.AppDatabase
import java.io.File
import java.io.IOException

/**
 * Coordinates safe Room/SQLite file operations for backup and restore.
 */
class DatabaseBackupManager {
    fun checkpointWal(database: AppDatabase) {
        val supportDb = database.openHelper.writableDatabase
        supportDb.query("PRAGMA wal_checkpoint(FULL)").use { cursor ->
            // Drain the result so SQLite completes the checkpoint.
            while (cursor.moveToNext()) {
                // no-op
            }
        }
    }

    fun findDatabaseFile(context: Context, name: String): File =
        context.getDatabasePath(name)

    fun copyDatabaseFile(dbFile: File, dest: File) {
        if (!dbFile.isFile) {
            throw IOException("Database file not found: ${dbFile.name}")
        }
        dest.parentFile?.mkdirs()
        dbFile.copyTo(dest, overwrite = true)
    }

    /** Removes main DB plus companion WAL/SHM files at [dbFile]'s location. */
    fun deleteDatabaseFiles(dbFile: File) {
        val wal = File(dbFile.path + "-wal")
        val shm = File(dbFile.path + "-shm")
        if (dbFile.exists() && !dbFile.delete()) {
            throw IOException("Unable to remove existing database file.")
        }
        if (wal.exists()) wal.delete()
        if (shm.exists()) shm.delete()
    }

    fun companionFiles(dbFile: File): List<File> = listOf(
        File(dbFile.path + "-wal"),
        File(dbFile.path + "-shm")
    )
}
