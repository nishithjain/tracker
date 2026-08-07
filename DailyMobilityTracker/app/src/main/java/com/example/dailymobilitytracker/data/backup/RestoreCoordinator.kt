package com.example.dailymobilitytracker.data.backup

import android.content.Context
import android.net.Uri
import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.data.config.WorkoutConfigJson
import com.example.dailymobilitytracker.data.local.AppDatabase
import com.example.dailymobilitytracker.data.profile.ProfilePhotoStorage
import com.example.dailymobilitytracker.domain.backup.BackupArchivePaths
import com.example.dailymobilitytracker.domain.backup.BackupMetadata
import com.example.dailymobilitytracker.domain.backup.RestorePrepareResult
import com.example.dailymobilitytracker.domain.backup.RestorePreview
import com.example.dailymobilitytracker.domain.backup.RestoreResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Validates a backup ZIP for preview (no app data changes), then applies restore with rollback.
 *
 * Timer preferences / DataStore settings are intentionally preserved; only Room data and the
 * profile photo under filesDir are replaced. Active timer state should be cleared by the caller
 * via [pauseTimer] / UI reload after success.
 */
class RestoreCoordinator(
    private val context: Context,
    private val databaseAccessor: () -> AppDatabase,
    private val closeDatabase: suspend () -> Unit,
    private val reopenDatabase: suspend () -> Unit,
    private val profilePhotoStorage: ProfilePhotoStorage,
    private val currentDatabaseVersion: Int,
    private val databaseName: String = BackupCoordinator.DEFAULT_DATABASE_NAME,
    private val pauseTimer: suspend () -> Unit = {},
    private val verifyRestoredData: suspend () -> Unit = {},
    private val databaseBackupManager: DatabaseBackupManager = DatabaseBackupManager(),
    private val archiveReader: BackupArchiveReader = BackupArchiveReader(context),
    private val validator: BackupValidator = BackupValidator(currentDatabaseVersion)
) {
    private val mutex = Mutex()

    @Volatile
    private var pending: PendingRestore? = null

    @Volatile
    private var cancelled = false

    fun cancel() {
        cancelled = true
    }

    /**
     * Copies and validates the backup without modifying application data.
     * Keeps staging until [confirmRestore], [discardPrepare], or failure cleanup.
     */
    suspend fun preparePreview(uri: Uri): RestorePrepareResult = mutex.withLock {
        cancelled = false
        discardPendingUnlocked()
        return withContext(Dispatchers.IO) {
            var stagingRoot: File? = null
            try {
                ensureNotCancelled()
                stagingRoot = File(context.cacheDir, "restore_staging/${UUID.randomUUID()}").also { dir ->
                    if (dir.exists()) dir.deleteRecursively()
                    if (!dir.mkdirs()) throw IOException("Unable to create restore staging directory.")
                }
                val extracted = archiveReader.copyAndExtract(uri, stagingRoot!!)
                ensureNotCancelled()

                val metadataFile = extracted.extractedFiles[BackupArchivePaths.METADATA]
                    ?: return@withContext RestorePrepareResult.Failure("Backup is missing metadata.json.")

                val metadata = when (val parsed = validator.parseMetadata(metadataFile)) {
                    is Result.Error -> return@withContext RestorePrepareResult.Failure(parsed.message)
                    is Result.Success -> parsed.data
                }
                when (val validatedMeta = validator.validateMetadata(metadata)) {
                    is Result.Error -> return@withContext RestorePrepareResult.Failure(validatedMeta.message)
                    is Result.Success -> Unit
                }
                when (val checksums = validator.validateChecksums(metadata, extracted.extractedFiles)) {
                    is Result.Error -> return@withContext RestorePrepareResult.Failure(checksums.message)
                    is Result.Success -> Unit
                }

                val dbFile = extracted.extractedFiles.getValue(metadata.databaseFile)
                when (val dbCheck = validator.validateSqliteDatabase(dbFile)) {
                    is Result.Error -> return@withContext RestorePrepareResult.Failure(dbCheck.message)
                    is Result.Success -> Unit
                }

                val profileFile = extracted.extractedFiles.getValue(metadata.profileFile)
                val profile = when (val profileCheck = validator.validateProfileJson(profileFile)) {
                    is Result.Error -> return@withContext RestorePrepareResult.Failure(profileCheck.message)
                    is Result.Success -> profileCheck.data
                }

                val workoutsFile = extracted.extractedFiles.getValue(metadata.workoutConfigurationFile)
                when (val workoutsCheck = validator.validateWorkoutsJson(workoutsFile)) {
                    is Result.Error -> return@withContext RestorePrepareResult.Failure(workoutsCheck.message)
                    is Result.Success -> Unit
                }

                val photoFile = metadata.profilePhotoFile?.let { extracted.extractedFiles[it] }
                when (
                    val photoCheck = validator.validateProfilePhoto(
                        file = photoFile,
                        expectedPresent = metadata.profilePhotoFile != null
                    )
                ) {
                    is Result.Error -> return@withContext RestorePrepareResult.Failure(photoCheck.message)
                    is Result.Success -> Unit
                }

                if (profile.hasProfilePhoto != (metadata.profilePhotoFile != null)) {
                    return@withContext RestorePrepareResult.Failure(
                        "Backup profile photo metadata does not match the archive contents."
                    )
                }

                val workoutConfig = WorkoutConfigJson.decode(workoutsFile.readText(Charsets.UTF_8))
                val historyDays = validator.countWorkoutHistoryDays(dbFile)
                val preview = RestorePreview(
                    createdAt = metadata.createdAt,
                    appVersionName = metadata.appVersionName,
                    roomDatabaseVersion = metadata.roomDatabaseVersion,
                    profileName = profile.personName.takeIf { it.isNotBlank() },
                    sectionCount = workoutConfig.sections.size,
                    exerciseCount = workoutConfig.sections.sumOf { it.exercises.size },
                    hasProfilePhoto = metadata.profilePhotoFile != null,
                    hasWorkoutHistory = historyDays > 0,
                    willUpgradeDatabase = metadata.roomDatabaseVersion < currentDatabaseVersion,
                    workoutSchemaVersion = metadata.workoutSchemaVersion
                )

                pending = PendingRestore(
                    stagingRoot = stagingRoot!!,
                    extractDir = extracted.extractDir,
                    metadata = metadata,
                    preview = preview,
                    databaseFile = dbFile,
                    photoFile = photoFile
                )
                RestorePrepareResult.Ready(preview)
            } catch (cancelledEx: CancellationSignal) {
                stagingRoot?.deleteRecursively()
                pending = null
                RestorePrepareResult.Failure("Restore cancelled.")
            } catch (exception: Exception) {
                stagingRoot?.deleteRecursively()
                pending = null
                RestorePrepareResult.Failure(
                    exception.message?.takeIf { it.isNotBlank() }
                        ?: "The selected backup could not be read."
                )
            }
        }
    }

    suspend fun discardPrepare() = mutex.withLock {
        discardPendingUnlocked()
    }

    /**
     * Replaces current Room DB and profile photo using the pending validated staging.
     * Creates a rollback snapshot first; restores it if replacement or verification fails.
     */
    suspend fun confirmRestore(preview: RestorePreview): RestoreResult = mutex.withLock {
        val pendingRestore = pending
            ?: return RestoreResult.Failure("No validated backup is ready to restore.")
        if (pendingRestore.preview != preview) {
            return RestoreResult.Failure("Restore preview is out of date. Please select the backup again.")
        }

        cancelled = false
        var databaseClosed = false
        var replacementStarted = false
        var rollbackDir: File? = null

        return try {
            ensureNotCancelled()
            pauseTimer()

            // Checkpoint then close so the rollback copy is a stable main DB file.
            databaseBackupManager.checkpointWal(databaseAccessor())
            closeDatabase()
            databaseClosed = true

            rollbackDir = createRollbackSnapshotAfterClose()
            ensureNotCancelled()

            replacementStarted = true
            replaceDatabase(pendingRestore.databaseFile)
            replaceProfilePhoto(pendingRestore.photoFile)

            reopenDatabase()
            databaseClosed = false

            when (val liveCheck = validateLiveDatabase()) {
                is Result.Error -> throw RestoreVerificationException(liveCheck.message)
                is Result.Success -> Unit
            }
            verifyRestoredData()

            clearRollback(rollbackDir)
            rollbackDir = null
            discardPendingUnlocked()

            RestoreResult.Success(preview)
        } catch (cancelledEx: CancellationSignal) {
            val rolledBack = if (replacementStarted || databaseClosed) {
                runCatching { recoverFromRollback(rollbackDir, databaseClosed) }.getOrDefault(false)
            } else {
                false
            }
            discardPendingUnlocked()
            if (replacementStarted) {
                RestoreResult.Failure(RESTORE_FAILED_RECOVERED, rolledBack = rolledBack)
            } else {
                if (databaseClosed && !rolledBack) runCatching { reopenDatabase() }
                clearRollback(rollbackDir)
                RestoreResult.Cancelled
            }
        } catch (exception: Exception) {
            val rolledBack = if (replacementStarted || databaseClosed) {
                runCatching { recoverFromRollback(rollbackDir, databaseClosed) }.getOrDefault(false)
            } else {
                false
            }
            discardPendingUnlocked()
            if (!replacementStarted) {
                clearRollback(rollbackDir)
            }
            val message = if (replacementStarted) {
                RESTORE_FAILED_RECOVERED
            } else {
                exception.message?.takeIf { it.isNotBlank() } ?: RESTORE_FAILED_RECOVERED
            }
            RestoreResult.Failure(message, rolledBack = rolledBack)
        }
    }

    private fun discardPendingUnlocked() {
        pending?.stagingRoot?.deleteRecursively()
        pending = null
    }

    /** Requires Room to already be closed after a WAL checkpoint. */
    private fun createRollbackSnapshotAfterClose(): File {
        val rollback = File(context.cacheDir, "restore_rollback").also { dir ->
            if (dir.exists()) dir.deleteRecursively()
            if (!dir.mkdirs()) throw IOException("Unable to create restore rollback directory.")
        }
        val liveDb = databaseBackupManager.findDatabaseFile(context, databaseName)
        if (liveDb.isFile) {
            databaseBackupManager.copyDatabaseFile(liveDb, File(rollback, databaseName))
        }
        val photo = profilePhotoStorage.resolvePhotoFile(ProfilePhotoStorage.RELATIVE_PATH)
        if (photo.isFile) {
            photo.copyTo(File(rollback, "profile_photo.jpg"), overwrite = true)
        }
        File(rollback, "rollback.marker").writeText("ok", Charsets.UTF_8)
        return rollback
    }

    private fun replaceDatabase(stagedDb: File) {
        val target = databaseBackupManager.findDatabaseFile(context, databaseName)
        databaseBackupManager.deleteDatabaseFiles(target)
        target.parentFile?.mkdirs()
        stagedDb.copyTo(target, overwrite = true)
    }

    private fun replaceProfilePhoto(stagedPhoto: File?) {
        val dest = profilePhotoStorage.resolvePhotoFile(ProfilePhotoStorage.RELATIVE_PATH)
        dest.parentFile?.mkdirs()
        if (stagedPhoto != null && stagedPhoto.isFile) {
            stagedPhoto.copyTo(dest, overwrite = true)
        } else if (dest.exists()) {
            dest.delete()
        }
    }

    private suspend fun recoverFromRollback(rollbackDir: File?, databaseAlreadyClosed: Boolean): Boolean {
        if (rollbackDir == null || !rollbackDir.isDirectory) {
            if (databaseAlreadyClosed) runCatching { reopenDatabase() }
            return false
        }
        try {
            if (!databaseAlreadyClosed) {
                closeDatabase()
            }
            val rollbackDb = File(rollbackDir, databaseName)
            if (!rollbackDb.isFile) {
                reopenDatabase()
                return false
            }
            replaceDatabase(rollbackDb)
            val rollbackPhoto = File(rollbackDir, "profile_photo.jpg")
            replaceProfilePhoto(if (rollbackPhoto.isFile) rollbackPhoto else null)
            reopenDatabase()
            clearRollback(rollbackDir)
            return true
        } catch (_: Exception) {
            runCatching { reopenDatabase() }
            return false
        }
    }

    private fun clearRollback(rollbackDir: File?) {
        rollbackDir?.deleteRecursively()
        File(context.cacheDir, "restore_rollback").deleteRecursively()
    }

    private fun validateLiveDatabase(): Result<Unit> {
        return try {
            val database = databaseAccessor()
            database.openHelper.writableDatabase.query("PRAGMA quick_check").use { cursor ->
                val ok = cursor.moveToFirst() && cursor.getString(0).equals("ok", ignoreCase = true)
                if (!ok) return Result.Error("Restored database failed integrity check.")
            }
            Result.Success(Unit)
        } catch (exception: Exception) {
            Result.Error("Restored database could not be opened: ${exception.message}")
        }
    }

    private fun ensureNotCancelled() {
        if (cancelled) throw CancellationSignal()
    }

    private data class PendingRestore(
        val stagingRoot: File,
        val extractDir: File,
        val metadata: BackupMetadata,
        val preview: RestorePreview,
        val databaseFile: File,
        val photoFile: File?
    )

    private class CancellationSignal : Exception("cancelled")
    private class RestoreVerificationException(message: String) : Exception(message)

    companion object {
        private const val RESTORE_FAILED_RECOVERED =
            "The backup could not be restored. Your previous application data was recovered."
    }
}
