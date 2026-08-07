package com.example.dailymobilitytracker.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE user_profile ADD COLUMN profilePhotoPath TEXT")
        db.execSQL("ALTER TABLE user_profile ADD COLUMN dateOfBirth TEXT")
        db.execSQL("ALTER TABLE user_profile ADD COLUMN gender TEXT")
    }
}
