package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [DetectionEvent::class, TrustedFace::class],
    version = 2,
    exportSchema = false
)
abstract class WatchNodeDatabase : RoomDatabase() {
    abstract fun detectionDao(): DetectionDao
    abstract fun trustedFaceDao(): TrustedFaceDao

    companion object {
        @Volatile
        private var instance: WatchNodeDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trusted_faces` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `descriptorCsv` TEXT NOT NULL,
                        `sampleCount` INTEGER NOT NULL,
                        `thumbnailFileName` TEXT NOT NULL,
                        `enabled` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): WatchNodeDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    WatchNodeDatabase::class.java,
                    "watchnode.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
