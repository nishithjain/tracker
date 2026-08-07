package com.example.dailymobilitytracker.domain.backup

import kotlinx.serialization.Serializable

const val CURRENT_BACKUP_FORMAT_VERSION = 1
const val APPLICATION_ID = "com.example.dailymobilitytracker"

/** Progress states emitted while creating a backup. */
sealed class BackupProgress {
    data object Preparing : BackupProgress()
    data object SavingDatabase : BackupProgress()
    data object SavingProfile : BackupProgress()
    data object SavingConfiguration : BackupProgress()
    data object CreatingZip : BackupProgress()
    data object WritingFile : BackupProgress()
    data object Complete : BackupProgress()
    data class Failed(val message: String) : BackupProgress()
}

@Serializable
data class BackupManifestEntry(
    val path: String,
    val size: Long,
    val sha256: String
)

@Serializable
data class BackupMetadata(
    val backupFormatVersion: Int,
    val applicationId: String,
    val appVersionName: String,
    val appVersionCode: Int,
    val roomDatabaseVersion: Int,
    val workoutSchemaVersion: Int,
    /** ISO-8601 timestamp with offset, e.g. 2026-08-06T19:45:00+05:30 */
    val createdAt: String,
    val deviceTimezone: String,
    val databaseFile: String,
    val profileFile: String,
    val profilePhotoFile: String? = null,
    val workoutConfigurationFile: String,
    val files: List<BackupManifestEntry>
)

/** Readable profile snapshot stored beside the Room DB in the archive. */
@Serializable
data class BackupProfileJson(
    val personName: String,
    val dateOfBirth: String? = null,
    val gender: String? = null,
    val hasProfilePhoto: Boolean = false,
    val setupCompleted: Boolean = false
)

data class BackupPreview(
    val createdAt: String,
    val appVersionName: String,
    val roomDatabaseVersion: Int,
    val profileName: String?,
    val hasProfilePhoto: Boolean,
    val workoutSchemaVersion: Int,
    val fileCount: Int,
    val archiveBytes: Long? = null
)

data class RestorePreview(
    val createdAt: String,
    val appVersionName: String,
    val roomDatabaseVersion: Int,
    val profileName: String?,
    val sectionCount: Int,
    val exerciseCount: Int,
    val hasProfilePhoto: Boolean,
    val hasWorkoutHistory: Boolean,
    val willUpgradeDatabase: Boolean,
    val workoutSchemaVersion: Int
)

sealed class BackupResult {
    data class Success(val preview: BackupPreview) : BackupResult()
    data object Cancelled : BackupResult()
    data class Failure(val message: String) : BackupResult()
}

sealed class RestoreResult {
    data class Success(val preview: RestorePreview) : RestoreResult()
    data object Cancelled : RestoreResult()
    data class Failure(
        val message: String,
        val rolledBack: Boolean = false
    ) : RestoreResult()
}

sealed class RestorePrepareResult {
    data class Ready(val preview: RestorePreview) : RestorePrepareResult()
    data class Failure(val message: String) : RestorePrepareResult()
}

/** Canonical paths inside a backup ZIP (forward-slash separators). */
object BackupArchivePaths {
    const val METADATA = "metadata.json"
    const val DATABASE = "database/daily_mobility.db"
    const val PROFILE = "profile/profile.json"
    const val PROFILE_PHOTO = "profile/profile_photo.jpg"
    const val WORKOUTS = "configuration/workouts.json"
}
