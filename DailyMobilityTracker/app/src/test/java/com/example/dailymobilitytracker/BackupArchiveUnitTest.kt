package com.example.dailymobilitytracker

import com.example.dailymobilitytracker.data.backup.BackupArchiveWriter
import com.example.dailymobilitytracker.data.backup.Sha256
import com.example.dailymobilitytracker.domain.backup.BackupArchivePaths
import com.example.dailymobilitytracker.domain.backup.BackupManifestEntry
import com.example.dailymobilitytracker.domain.backup.BackupMetadata
import com.example.dailymobilitytracker.domain.backup.BackupProfileJson
import com.example.dailymobilitytracker.domain.backup.CURRENT_BACKUP_FORMAT_VERSION
import com.example.dailymobilitytracker.data.backup.BackupJson
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

class BackupArchiveUnitTest {
    @Test
    fun metadataSerializesAndDeserializes() {
        val metadata = BackupMetadata(
            backupFormatVersion = CURRENT_BACKUP_FORMAT_VERSION,
            applicationId = "com.example.dailymobilitytracker",
            appVersionName = "1.0",
            appVersionCode = 1,
            roomDatabaseVersion = 3,
            workoutSchemaVersion = 1,
            createdAt = "2026-08-06T19:45:00+05:30",
            deviceTimezone = "Asia/Kolkata",
            databaseFile = BackupArchivePaths.DATABASE,
            profileFile = BackupArchivePaths.PROFILE,
            profilePhotoFile = BackupArchivePaths.PROFILE_PHOTO,
            workoutConfigurationFile = BackupArchivePaths.WORKOUTS,
            files = listOf(
                BackupManifestEntry(BackupArchivePaths.DATABASE, 10, "abc")
            )
        )
        val encoded = BackupJson.json.encodeToString(metadata)
        val decoded = BackupJson.json.decodeFromString<BackupMetadata>(encoded)
        assertEquals(metadata, decoded)
        assertFalse(encoded.contains("C:\\\\"))
        assertFalse(encoded.contains("/data/user"))
    }

    @Test
    fun profileJsonOmitsAbsolutePaths() {
        val profile = BackupProfileJson(
            personName = "Deepak K V",
            dateOfBirth = "1982-05-15",
            gender = "MALE",
            hasProfilePhoto = true,
            setupCompleted = true
        )
        val encoded = BackupJson.json.encodeToString(profile)
        assertFalse(encoded.contains("/data/"))
        assertFalse(encoded.contains("filesDir"))
        val decoded = BackupJson.json.decodeFromString<BackupProfileJson>(encoded)
        assertTrue(decoded.hasProfilePhoto)
        assertEquals("Deepak K V", decoded.personName)
    }

    @Test
    fun sha256IsStable() {
        val dir = createTempDir()
        val file = File(dir, "sample.bin")
        file.writeBytes(byteArrayOf(1, 2, 3, 4, 5))
        val hash1 = Sha256.hash(file)
        val hash2 = Sha256.hash(file)
        assertEquals(hash1, hash2)
        assertEquals(64, hash1.length)
        dir.deleteRecursively()
    }

    @Test
    fun zipContainsExpectedEntriesWithoutPhoto() {
        val dir = createTempDir()
        val metadata = File(dir, "metadata.json").also { it.writeText("{}") }
        val database = File(dir, "db").also { it.writeBytes(byteArrayOf(1)) }
        val profile = File(dir, "profile.json").also { it.writeText("{}") }
        val workouts = File(dir, "workouts.json").also { it.writeText("{}") }
        val output = ByteArrayOutputStream()
        BackupArchiveWriter().write(
            output,
            linkedMapOf(
                BackupArchivePaths.METADATA to metadata,
                BackupArchivePaths.DATABASE to database,
                BackupArchivePaths.PROFILE to profile,
                BackupArchivePaths.WORKOUTS to workouts
            )
        )
        val names = mutableListOf<String>()
        ZipInputStream(output.toByteArray().inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                names += entry.name
                zip.closeEntry()
            }
        }
        assertTrue(names.contains(BackupArchivePaths.METADATA))
        assertTrue(names.contains(BackupArchivePaths.DATABASE))
        assertTrue(names.contains(BackupArchivePaths.PROFILE))
        assertTrue(names.contains(BackupArchivePaths.WORKOUTS))
        assertFalse(names.contains(BackupArchivePaths.PROFILE_PHOTO))
        dir.deleteRecursively()
    }

    @Test
    fun backupFilenameIsSafe() {
        val name = com.example.dailymobilitytracker.data.backup.BackupCoordinator.suggestedFilename()
        assertTrue(name.startsWith("daily_mobility_backup_"))
        assertTrue(name.endsWith(".zip"))
        assertFalse(name.contains(" "))
        assertFalse(name.contains("/"))
        assertFalse(name.contains("\\"))
    }
}
