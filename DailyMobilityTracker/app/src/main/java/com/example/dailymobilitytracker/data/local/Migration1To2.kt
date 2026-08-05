package com.example.dailymobilitytracker.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS workout_configuration (
                workoutId TEXT NOT NULL PRIMARY KEY,
                name TEXT NOT NULL,
                description TEXT NOT NULL,
                schemaVersion INTEGER NOT NULL,
                configurationRevision INTEGER NOT NULL,
                source TEXT NOT NULL,
                createdAt TEXT NOT NULL,
                updatedAt TEXT NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS workout_sections (
                sectionId TEXT NOT NULL PRIMARY KEY,
                workoutId TEXT NOT NULL,
                name TEXT NOT NULL,
                description TEXT NOT NULL,
                displayOrder INTEGER NOT NULL,
                active INTEGER NOT NULL,
                createdAt TEXT NOT NULL,
                updatedAt TEXT NOT NULL,
                FOREIGN KEY(workoutId) REFERENCES workout_configuration(workoutId) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_workout_sections_workoutId ON workout_sections(workoutId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_workout_sections_displayOrder ON workout_sections(displayOrder)")

        db.execSQL("ALTER TABLE exercise_definitions ADD COLUMN workoutId TEXT NOT NULL DEFAULT 'daily_mobility_routine'")
        db.execSQL("ALTER TABLE exercise_definitions ADD COLUMN customTargetText TEXT")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_exercise_definitions_sectionId ON exercise_definitions(sectionId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_exercise_definitions_workoutId ON exercise_definitions(workoutId)")
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_exercise_definitions_sectionOrder_exerciseOrder ON exercise_definitions(sectionOrder, exerciseOrder)"
        )
    }
}
