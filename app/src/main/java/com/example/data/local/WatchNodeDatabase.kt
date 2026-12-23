package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [DetectionEvent::class],
    version = 1,
    exportSchema = false
)
abstract class WatchNodeDatabase : RoomDatabase() {
    abstract fun detectionDao(): DetectionDao

    companion object {
        @Volatile
        private var instance: WatchNodeDatabase? = null

        fun getInstance(context: Context): WatchNodeDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    WatchNodeDatabase::class.java,
                    "watchnode.db"
                ).build().also { instance = it }
            }
        }
    }
}
