package com.example.dailymobilitytracker.data.backup

import android.database.sqlite.SQLiteDatabase
import android.graphics.BitmapFactory
import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.data.config.WorkoutConfigJson
import com.example.dailymobilitytracker.data.config.WorkoutConfigValidator
import com.example.dailymobilitytracker.domain.backup.APPLICATION_ID
import com.example.dailymobilitytracker.domain.backup.BackupArchivePaths
import com.example.dailymobilitytracker.domain.backup.BackupMetadata
import com.example.dailymobilitytracker.domain.backup.BackupProfileJson
import com.example.dailymobilitytracker.domain.backup.CURRENT_BACKUP_FORMAT_VERSION
import com.example.dailymobilitytracker.domain.model.Gender
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate

class BackupValidator(
    private val currentRoomDatabaseVersion: Int,
    private val workoutConfigValidator: WorkoutConfigValidator = WorkoutConfigValidator(),
    private val json: Json = BackupJson.json
) {
    fun parseMetadata(file: File): Result<BackupMetadata> {
        return try {
            if (file.length() > BackupArchiveReader.MAX_METADATA_BYTES) {
                return Result.Error("Backup metadata is too large.")
            }
            val text = file.readText(Charsets.UTF_8)
            Result.Success(json.decodeFromString(BackupMetadata.serializer(), text))
        } catch (exception: Exception) {
            Result.Error("Backup metadata could not be read: ${exception.message}")
        }
    }

    fun validateMetadata(metadata: BackupMetadata): Result<BackupMetadata> {
        if (metadata.backupFormatVersion < 1) {
            return Result.Error("Backup metadata is missing a valid format version.")
        }
        if (metadata.backupFormatVersion > CURRENT_BACKUP_FORMAT_VERSION) {
            return Result.Error(
                "This backup was created by a newer version of the app and cannot be restored by this version."
            )
        }
        if (metadata.applicationId != APPLICATION_ID) {
            return Result.Error("This backup belongs to a different application and cannot be restored.")
        }
        if (metadata.roomDatabaseVersion < 1) {
            return Result.Error("Backup metadata has an invalid database version.")
        }
        if (metadata.roomDatabaseVersion > currentRoomDatabaseVersion) {
            return Result.Error(
                "This backup was created by a newer version of the app and cannot be restored by this version."
            )
        }
        if (metadata.databaseFile != BackupArchivePaths.DATABASE) {
            return Result.Error("Backup metadata references an unexpected database path.")
        }
        if (metadata.profileFile != BackupArchivePaths.PROFILE) {
            return Result.Error("Backup metadata references an unexpected profile path.")
        }
        if (metadata.workoutConfigurationFile != BackupArchivePaths.WORKOUTS) {
            return Result.Error("Backup metadata references an unexpected workout configuration path.")
        }
        val photo = metadata.profilePhotoFile
        if (photo != null && photo != BackupArchivePaths.PROFILE_PHOTO) {
            return Result.Error("Backup metadata references an unexpected profile photo path.")
        }
        if (metadata.files.isEmpty()) {
            return Result.Error("Backup metadata does not list any files.")
        }
        return Result.Success(metadata)
    }

    fun validateChecksums(
        metadata: BackupMetadata,
        extractedFiles: Map<String, File>
    ): Result<Unit> {
        for (entry in metadata.files) {
            val file = extractedFiles[entry.path]
                ?: return Result.Error("Backup is missing required file: ${entry.path}")
            if (file.length() != entry.size) {
                return Result.Error("Backup file size mismatch for ${entry.path}.")
            }
            val actual = Sha256.hash(file)
            if (!actual.equals(entry.sha256, ignoreCase = true)) {
                return Result.Error("Backup checksum mismatch for ${entry.path}.")
            }
        }
        val required = buildList {
            add(metadata.databaseFile)
            add(metadata.profileFile)
            add(metadata.workoutConfigurationFile)
            metadata.profilePhotoFile?.let { add(it) }
        }
        for (path in required) {
            if (metadata.files.none { it.path == path }) {
                return Result.Error("Backup manifest is missing entry for $path.")
            }
            if (!extractedFiles.containsKey(path)) {
                return Result.Error("Backup is missing required file: $path")
            }
        }
        if (metadata.profilePhotoFile == null && extractedFiles.containsKey(BackupArchivePaths.PROFILE_PHOTO)) {
            return Result.Error("Backup contains an unexpected profile photo.")
        }
        return Result.Success(Unit)
    }

    fun validateProfileJson(file: File): Result<BackupProfileJson> {
        return try {
            if (file.length() > BackupArchiveReader.MAX_PROFILE_JSON_BYTES) {
                return Result.Error("Profile data in the backup is too large.")
            }
            val profile = json.decodeFromString(BackupProfileJson.serializer(), file.readText(Charsets.UTF_8))
            if (profile.setupCompleted && profile.personName.isBlank()) {
                return Result.Error("Backup profile is missing a name.")
            }
            if (profile.personName.length > 80) {
                return Result.Error("Backup profile name is invalid.")
            }
            if (profile.dateOfBirth != null) {
                try {
                    LocalDate.parse(profile.dateOfBirth)
                } catch (_: Exception) {
                    return Result.Error("Backup profile has an invalid date of birth.")
                }
            }
            if (profile.gender != null && Gender.fromStorage(profile.gender) == null) {
                return Result.Error("Backup profile has an invalid gender value.")
            }
            Result.Success(profile)
        } catch (exception: Exception) {
            Result.Error("Backup profile JSON is invalid: ${exception.message}")
        }
    }

    fun validateWorkoutsJson(file: File): Result<Unit> {
        return try {
            if (file.length() > BackupArchiveReader.MAX_WORKOUTS_BYTES) {
                return Result.Error("Workout configuration in the backup is too large.")
            }
            val text = file.readText(Charsets.UTF_8)
            val config = WorkoutConfigJson.decode(text)
            when (val validated = workoutConfigValidator.validate(config)) {
                is Result.Error -> Result.Error("Workout configuration in the backup is invalid: ${validated.message}")
                is Result.Success -> Result.Success(Unit)
            }
        } catch (exception: Exception) {
            Result.Error("Workout configuration in the backup could not be read: ${exception.message}")
        }
    }

    fun validateSqliteDatabase(dbFile: File): Result<Unit> {
        if (!dbFile.isFile || dbFile.length() == 0L) {
            return Result.Error("Backup database file is missing or empty.")
        }
        var database: SQLiteDatabase? = null
        return try {
            database = SQLiteDatabase.openDatabase(
                dbFile.path,
                null,
                SQLiteDatabase.OPEN_READONLY
            )
            val quickCheck = database.rawQuery("PRAGMA quick_check", null).use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
            if (!quickCheck.equals("ok", ignoreCase = true)) {
                return Result.Error("Backup database failed integrity check.")
            }
            val missing = REQUIRED_TABLES.filterNot { tableName ->
                database.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name=?",
                    arrayOf(tableName)
                ).use { it.moveToFirst() }
            }
            if (missing.isNotEmpty()) {
                return Result.Error("Backup database is missing required tables: ${missing.joinToString()}")
            }
            Result.Success(Unit)
        } catch (exception: Exception) {
            Result.Error("Backup database could not be validated: ${exception.message}")
        } finally {
            database?.close()
        }
    }

    fun validateProfilePhoto(file: File?, expectedPresent: Boolean): Result<Unit> {
        if (!expectedPresent) {
            return if (file == null || !file.exists()) {
                Result.Success(Unit)
            } else {
                Result.Error("Backup contains an unexpected profile photo.")
            }
        }
        if (file == null || !file.isFile) {
            return Result.Error("Backup metadata says a profile photo is included, but the file is missing.")
        }
        if (file.length() > BackupArchiveReader.MAX_PHOTO_BYTES) {
            return Result.Error("Profile photo in the backup is too large.")
        }
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        if (options.outWidth <= 0 || options.outHeight <= 0) {
            return Result.Error("Profile photo in the backup is not a valid image.")
        }
        return Result.Success(Unit)
    }

    fun countWorkoutHistoryDays(dbFile: File): Int {
        var database: SQLiteDatabase? = null
        return try {
            database = SQLiteDatabase.openDatabase(
                dbFile.path,
                null,
                SQLiteDatabase.OPEN_READONLY
            )
            database.rawQuery("SELECT COUNT(*) FROM workout_days", null).use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else 0
            }
        } catch (_: Exception) {
            0
        } finally {
            database?.close()
        }
    }

    companion object {
        val REQUIRED_TABLES = listOf(
            "user_profile",
            "workout_configuration",
            "workout_sections",
            "exercise_definitions",
            "workout_days",
            "exercise_completions"
        )
    }
}

object BackupJson {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
        explicitNulls = true
    }
}
