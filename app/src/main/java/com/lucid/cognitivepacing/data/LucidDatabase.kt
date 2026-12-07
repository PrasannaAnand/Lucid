package com.lucid.cognitivepacing.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [TelemetryEntity::class, InterventionLogEntity::class],
    version = 2,
    exportSchema = false
)
abstract class LucidDatabase : RoomDatabase() {
    abstract fun telemetryDao(): TelemetryDao
    abstract fun interventionLogDao(): InterventionLogDao

    companion object {
        @Volatile
        private var INSTANCE: LucidDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `intervention_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `packageName` TEXT NOT NULL,
                        `level` TEXT NOT NULL,
                        `feedback` TEXT
                    )
                    """.trimIndent()
                )
            }
        }

        fun getDatabase(context: Context): LucidDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    LucidDatabase::class.java,
                    "lucid_database"
                )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addMigrations(MIGRATION_1_2)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
