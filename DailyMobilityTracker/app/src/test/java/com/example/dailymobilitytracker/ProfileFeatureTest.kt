package com.example.dailymobilitytracker

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.dailymobilitytracker.core.DateTimeProvider
import com.example.dailymobilitytracker.core.Result
import com.example.dailymobilitytracker.data.local.AppDatabase
import com.example.dailymobilitytracker.data.local.MIGRATION_2_3
import com.example.dailymobilitytracker.data.profile.ProfilePhotoStorage
import com.example.dailymobilitytracker.data.repository.ProfileRepository
import com.example.dailymobilitytracker.data.repository.toDomain
import com.example.dailymobilitytracker.data.local.entity.UserProfileEntity
import com.example.dailymobilitytracker.domain.AgeCalculator
import com.example.dailymobilitytracker.domain.ProfileValidator
import com.example.dailymobilitytracker.domain.model.Gender
import com.example.dailymobilitytracker.domain.usecase.ProfileInput
import com.example.dailymobilitytracker.domain.usecase.ProfileUseCase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ProfileValidationTest {
    private val today = LocalDate.of(2026, 8, 6)

    @Test
    fun optionalDobAbsentAccepted() {
        assertTrue(ProfileValidator.validateDateOfBirth(null, today).isSuccess)
    }

    @Test
    fun validDobAccepted() {
        val dob = LocalDate.of(1982, 5, 15)
        assertTrue(ProfileValidator.validateDateOfBirth(dob, today).isSuccess)
    }

    @Test
    fun futureDobRejected() {
        val result = ProfileValidator.validateDateOfBirth(today.plusDays(1), today)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("future"))
    }

    @Test
    fun genderValuesAcceptedIncludingAbsent() {
        assertTrue(ProfileValidator.validateGender(null).isSuccess)
        assertTrue(ProfileValidator.validateGender(Gender.MALE).isSuccess)
        assertTrue(ProfileValidator.validateGender(Gender.FEMALE).isSuccess)
        assertTrue(ProfileValidator.validateGender(Gender.PREFER_NOT_TO_SAY).isSuccess)
    }

    @Test
    fun ageUsesBirthdayNotYearOnly() {
        val dob = LocalDate.of(2000, 12, 31)
        assertEquals(25, AgeCalculator.years(dob, LocalDate.of(2026, 8, 6)))
        assertEquals(26, AgeCalculator.years(dob, LocalDate.of(2026, 12, 31)))
    }

    @Test
    fun genderDisplayLabelsAreFriendly() {
        assertEquals("Prefer not to say", Gender.PREFER_NOT_TO_SAY.displayLabel())
        assertEquals("Male", Gender.MALE.displayLabel())
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProfileFeatureTest {
    private val today = LocalDate.of(2026, 8, 6)
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var profileUseCase: ProfileUseCase
    private lateinit var photoStorage: ProfilePhotoStorage

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val zone = ZoneId.systemDefault()
        val provider = DateTimeProvider(Clock.fixed(today.atStartOfDay(zone).toInstant(), zone))
        photoStorage = ProfilePhotoStorage(context)
        profileUseCase = ProfileUseCase(
            ProfileRepository(database.profileDao()),
            provider,
            photoStorage
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun setupWithoutOptionalFields() = runBlocking {
        val result = profileUseCase.completeSetup(ProfileInput(personName = "Deepak K V"))
        assertTrue(result is Result.Success)
        val profile = (result as Result.Success).data
        assertEquals("Deepak K V", profile.personName)
        assertNull(profile.dateOfBirth)
        assertNull(profile.gender)
        assertNull(profile.profilePhotoPath)
        assertTrue(profile.setupCompleted)
    }

    @Test
    fun setupWithDobGenderAndPhoto() = runBlocking {
        val imageUri = createTestImageUri()
        val saved = photoStorage.savePhoto(imageUri)
        assertTrue(saved is Result.Success)
        val pendingPath = (saved as Result.Success).data
        val result = profileUseCase.completeSetup(
            ProfileInput(
                personName = "Deepak",
                dateOfBirth = LocalDate.of(1982, 5, 15),
                gender = Gender.MALE,
                profilePhotoPath = pendingPath
            )
        )
        assertTrue(result is Result.Success)
        val profile = (result as Result.Success).data
        assertEquals(LocalDate.of(1982, 5, 15), profile.dateOfBirth)
        assertEquals(Gender.MALE, profile.gender)
        assertEquals(ProfilePhotoStorage.RELATIVE_PATH, profile.profilePhotoPath)
        assertTrue(photoStorage.photoExists(profile.profilePhotoPath))
    }

    @Test
    fun updateProfileAndRemovePhoto() = runBlocking {
        val imageUri = createTestImageUri()
        val pending = (photoStorage.savePhoto(imageUri) as Result.Success).data
        assertTrue(
            profileUseCase.completeSetup(
                ProfileInput(personName = "Deepak", profilePhotoPath = pending)
            ) is Result.Success
        )
        assertTrue(photoStorage.resolvePhotoFile(ProfilePhotoStorage.RELATIVE_PATH).exists())

        val updated = profileUseCase.updateProfile(
            ProfileInput(
                personName = "Deepak K V",
                dateOfBirth = LocalDate.of(1990, 1, 1),
                gender = Gender.PREFER_NOT_TO_SAY,
                clearPhoto = true
            )
        )
        assertTrue(updated is Result.Success)
        val profile = (updated as Result.Success).data
        assertEquals("Deepak K V", profile.personName)
        assertEquals(Gender.PREFER_NOT_TO_SAY, profile.gender)
        assertNull(profile.profilePhotoPath)
        assertFalse(photoStorage.resolvePhotoFile(ProfilePhotoStorage.RELATIVE_PATH).exists())
    }

    @Test
    fun entityDomainMappingSupportsNulls() {
        val now = LocalDateTime.now()
        val entity = UserProfileEntity(
            id = 1,
            personName = "Asha",
            profilePhotoPath = null,
            dateOfBirth = null,
            gender = null,
            setupCompleted = true,
            createdAt = now,
            updatedAt = now
        )
        val domain = entity.toDomain()
        assertNull(domain.profilePhotoPath)
        assertNull(domain.dateOfBirth)
        assertNull(domain.gender)
    }

    @Test
    fun resetSetupPreservesPersonalFields() = runBlocking {
        assertTrue(
            profileUseCase.completeSetup(
                ProfileInput(
                    personName = "Deepak",
                    dateOfBirth = LocalDate.of(1982, 5, 15),
                    gender = Gender.MALE
                )
            ) is Result.Success
        )
        val reset = profileUseCase.resetSetup()
        assertTrue(reset is Result.Success)
        val profile = (reset as Result.Success).data
        assertFalse(profile.setupCompleted)
        assertEquals("Deepak", profile.personName)
        assertEquals(LocalDate.of(1982, 5, 15), profile.dateOfBirth)
        assertEquals(Gender.MALE, profile.gender)
    }

    @Test
    fun rejectFutureDobOnUpdate() = runBlocking {
        assertTrue(profileUseCase.completeSetup("Deepak") is Result.Success)
        val result = profileUseCase.updateProfile(
            ProfileInput(personName = "Deepak", dateOfBirth = today.plusDays(2))
        )
        assertTrue(result is Result.Error)
    }

    private fun createTestImageUri(): Uri {
        val file = File(context.cacheDir, "test_profile.png")
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        return Uri.fromFile(file)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Migration2To3Test {
    @Test
    fun migratesProfileColumns() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration-2-3.db"
        context.deleteDatabase(dbName)

        val configuration = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(2) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS user_profile (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            personName TEXT NOT NULL,
                            setupCompleted INTEGER NOT NULL,
                            createdAt TEXT NOT NULL,
                            updatedAt TEXT NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO user_profile(personName, setupCompleted, createdAt, updatedAt)
                        VALUES ('Deepak', 1, '2026-08-01 00:00:00', '2026-08-01 00:00:00')
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        FrameworkSQLiteOpenHelperFactory().create(configuration).writableDatabase.close()

        val upgraded = FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        if (oldVersion == 2 && newVersion == 3) {
                            MIGRATION_2_3.migrate(db)
                        }
                    }
                })
                .build()
        )

        upgraded.writableDatabase.use { db ->
            db.query("SELECT personName, profilePhotoPath, dateOfBirth, gender FROM user_profile").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Deepak", cursor.getString(0))
                assertTrue(cursor.isNull(1))
                assertTrue(cursor.isNull(2))
                assertTrue(cursor.isNull(3))
            }
        }
        context.deleteDatabase(dbName)
    }
}
