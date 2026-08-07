package com.example.dailymobilitytracker.data.backup

import android.content.Context
import android.net.Uri
import com.example.dailymobilitytracker.core.DateTimeProvider
import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.data.config.WorkoutConfigValidator
import com.example.dailymobilitytracker.data.local.AppDatabase
import com.example.dailymobilitytracker.data.profile.ProfilePhotoStorage
import com.example.dailymobilitytracker.domain.backup.APPLICATION_ID
import com.example.dailymobilitytracker.domain.backup.BackupArchivePaths
import com.example.dailymobilitytracker.domain.backup.BackupManifestEntry
import com.example.dailymobilitytracker.domain.backup.BackupMetadata
import com.example.dailymobilitytracker.domain.backup.BackupPreview
import com.example.dailymobilitytracker.domain.backup.BackupProfileJson
import com.example.dailymobilitytracker.domain.backup.BackupProgress
import com.example.dailymobilitytracker.domain.backup.BackupResult
import com.example.dailymobilitytracker.domain.backup.CURRENT_BACKUP_FORMAT_VERSION
import com.example.dailymobilitytracker.domain.usecase.ConfigurationSyncUseCase
import com.example.dailymobilitytracker.domain.usecase.ProfileUseCase
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import java.io.File
import java.io.IOException
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

/**
 * Creates a complete local backup ZIP via the Storage Access Framework destination URI.
 *
 * Does not modify AppContainer; callers supply close/reopen and timer-pause hooks.
 */
class BackupCoordinator(
    private val context: Context,
    private val databaseAccessor: () -> AppDatabase,
    private val closeDatabase: suspend () -> Unit,
    private val reopenDatabase: suspend () -> Unit,
    private val profileUseCase: ProfileUseCase,
    private val profilePhotoStorage: ProfilePhotoStorage,
    private val configurationSyncUseCase: ConfigurationSyncUseCase,
    private val dateTimeProvider: DateTimeProvider,
    private val appVersionName: String,
    private val appVersionCode: Int,
    private val databaseVersion: Int,
    private val databaseName: String = DEFAULT_DATABASE_NAME,
    private val pauseTimer: suspend () -> Unit = {},
    private val databaseBackupManager: DatabaseBackupManager = DatabaseBackupManager(),
    private val archiveWriter: BackupArchiveWriter = BackupArchiveWriter()
) {
    private val mutex = Mutex()
    private val _progress = MutableSharedFlow<BackupProgress>(extraBufferCapacity = 16)
    val progress: SharedFlow<BackupProgress> = _progress.asSharedFlow()

    @Volatile
    private var cancelled = false

    fun cancel() {
        cancelled = true
    }

    suspend fun createBackup(destinationUri: Uri): BackupResult = mutex.withLock {
        cancelled = false
        var stagingDir: File? = null
        var databaseClosed = false
        return try {
            emit(BackupProgress.Preparing)
            pauseTimer()
            ensureNotCancelled()

            stagingDir = File(context.cacheDir, "backup_staging/${UUID.randomUUID()}").also { dir ->
                if (dir.exists()) dir.deleteRecursively()
                if (!dir.mkdirs()) throw IOException("Unable to create backup staging directory.")
            }
            val staging = stagingDir

            // Export Room-backed JSON while the database is still open.
            emit(BackupProgress.SavingProfile)
            ensureNotCancelled()
            val profile = profileUseCase.getProfile()
            val profileJsonFile = stageProfileJson(staging, profile)
            val photoFile = stageProfilePhoto(staging, profile?.profilePhotoPath)

            emit(BackupProgress.SavingConfiguration)
            ensureNotCancelled()
            val workoutsFile = stageWorkoutsJson(staging)

            emit(BackupProgress.SavingDatabase)
            ensureNotCancelled()
            val dbFile = stageDatabase(staging)

            val manifestFiles = buildList {
                add(dbFile)
                add(profileJsonFile)
                photoFile?.let { add(it) }
                add(workoutsFile)
            }
            val entries = manifestFiles.map { (path, file) ->
                BackupManifestEntry(
                    path = path,
                    size = file.length(),
                    sha256 = Sha256.hash(file)
                )
            }

            val createdAt = formatCreatedAt()
            val metadata = BackupMetadata(
                backupFormatVersion = CURRENT_BACKUP_FORMAT_VERSION,
                applicationId = APPLICATION_ID,
                appVersionName = appVersionName,
                appVersionCode = appVersionCode,
                roomDatabaseVersion = databaseVersion,
                workoutSchemaVersion = WorkoutConfigValidator.SUPPORTED_SCHEMA_VERSION,
                createdAt = createdAt,
                deviceTimezone = dateTimeProvider.zoneId().id,
                databaseFile = BackupArchivePaths.DATABASE,
                profileFile = BackupArchivePaths.PROFILE,
                profilePhotoFile = photoFile?.first,
                workoutConfigurationFile = BackupArchivePaths.WORKOUTS,
                files = entries
            )
            val metadataFile = File(staging, BackupArchivePaths.METADATA).also { file ->
                file.parentFile?.mkdirs()
                file.writeText(BackupJson.json.encodeToString(metadata), Charsets.UTF_8)
            }

            emit(BackupProgress.CreatingZip)
            ensureNotCancelled()
            val zipEntries = linkedMapOf<String, File>().apply {
                put(BackupArchivePaths.METADATA, metadataFile)
                for ((path, file) in manifestFiles) {
                    put(path, file)
                }
            }
            val zipFile = File(staging, "backup.zip")
            zipFile.outputStream().use { output -> archiveWriter.write(output, zipEntries) }

            emit(BackupProgress.WritingFile)
            ensureNotCancelled()
            writeZipToUri(zipFile, destinationUri)

            val preview = BackupPreview(
                createdAt = createdAt,
                appVersionName = appVersionName,
                roomDatabaseVersion = databaseVersion,
                profileName = profile?.personName,
                hasProfilePhoto = photoFile != null,
                workoutSchemaVersion = WorkoutConfigValidator.SUPPORTED_SCHEMA_VERSION,
                fileCount = zipEntries.size,
                archiveBytes = zipFile.length()
            )
            emit(BackupProgress.Complete)
            BackupResult.Success(preview)
        } catch (cancelledEx: CancellationSignal) {
            emit(BackupProgress.Failed("Backup cancelled."))
            BackupResult.Cancelled
        } catch (exception: Exception) {
            val message = when {
                exception.message?.contains("selected location", ignoreCase = true) == true ->
                    exception.message ?: DESTINATION_WRITE_ERROR
                exception is IOException && exception.message?.contains("open", ignoreCase = true) == true ->
                    DESTINATION_WRITE_ERROR
                else -> GENERIC_BACKUP_ERROR
            }
            emit(BackupProgress.Failed(message))
            BackupResult.Failure(message)
        } finally {
            if (databaseClosed) {
                runCatching { reopenDatabase() }
            }
            stagingDir?.deleteRecursively()
        }
    }

    private suspend fun stageDatabase(staging: File): Pair<String, File> {
        val database = databaseAccessor()
        // FULL checkpoint makes the main DB file consistent without closing Room,
        // so live use-case/DAO references remain valid after backup.
        databaseBackupManager.checkpointWal(database)
        val source = databaseBackupManager.findDatabaseFile(context, databaseName)
        val dest = File(staging, BackupArchivePaths.DATABASE).also { it.parentFile?.mkdirs() }
        databaseBackupManager.copyDatabaseFile(source, dest)
        return BackupArchivePaths.DATABASE to dest
    }

    private fun stageProfileJson(
        staging: File,
        profile: com.example.dailymobilitytracker.domain.model.UserProfile?
    ): Pair<String, File> {
        val snapshot = BackupProfileJson(
            personName = profile?.personName.orEmpty(),
            dateOfBirth = profile?.dateOfBirth?.toString(),
            gender = profile?.gender?.name,
            hasProfilePhoto = profilePhotoStorage.photoExists(profile?.profilePhotoPath),
            setupCompleted = profile?.setupCompleted == true
        )
        val dest = File(staging, BackupArchivePaths.PROFILE).also { it.parentFile?.mkdirs() }
        dest.writeText(BackupJson.json.encodeToString(snapshot), Charsets.UTF_8)
        return BackupArchivePaths.PROFILE to dest
    }

    private fun stageProfilePhoto(
        staging: File,
        relativePath: String?
    ): Pair<String, File>? {
        if (!profilePhotoStorage.photoExists(relativePath)) return null
        val source = profilePhotoStorage.resolvePhotoFile(relativePath)
        if (!source.isFile) return null
        val dest = File(staging, BackupArchivePaths.PROFILE_PHOTO).also { it.parentFile?.mkdirs() }
        source.copyTo(dest, overwrite = true)
        return BackupArchivePaths.PROFILE_PHOTO to dest
    }

    private suspend fun stageWorkoutsJson(staging: File): Pair<String, File> {
        return when (val exported = configurationSyncUseCase.exportJson(includeInactive = true)) {
            is Result.Error -> throw IOException(exported.message)
            is Result.Success -> {
                val dest = File(staging, BackupArchivePaths.WORKOUTS).also { it.parentFile?.mkdirs() }
                dest.writeBytes(exported.data.bytes)
                BackupArchivePaths.WORKOUTS to dest
            }
        }
    }

    private fun writeZipToUri(zipFile: File, destinationUri: Uri) {
        val resolver = context.contentResolver
        try {
            resolver.openOutputStream(destinationUri)?.use { output ->
                zipFile.inputStream().use { input -> input.copyTo(output) }
                output.flush()
            } ?: throw IOException(DESTINATION_WRITE_ERROR)
        } catch (exception: Exception) {
            throw IOException(DESTINATION_WRITE_ERROR, exception)
        }
    }

    private fun formatCreatedAt(): String {
        val zone = dateTimeProvider.zoneId()
        val instant = dateTimeProvider.now().atZone(zone).toOffsetDateTime()
        return instant.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
    }

    private suspend fun emit(state: BackupProgress) {
        _progress.emit(state)
    }

    private fun ensureNotCancelled() {
        if (cancelled) throw CancellationSignal()
    }

    private class CancellationSignal : Exception("cancelled")

    companion object {
        const val DEFAULT_DATABASE_NAME = "daily_mobility_tracker.db"
        private const val GENERIC_BACKUP_ERROR =
            "The backup could not be created. Your application data was not changed."
        private const val DESTINATION_WRITE_ERROR =
            "The backup was prepared but could not be saved to the selected location."

        fun suggestedFilename(now: OffsetDateTime = OffsetDateTime.now()): String {
            val stamp = now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss"))
            return "daily_mobility_backup_${stamp}.zip"
        }
    }
}
