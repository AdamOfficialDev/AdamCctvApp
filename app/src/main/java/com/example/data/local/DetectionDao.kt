package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DetectionDao {

    @Query("SELECT * FROM detection_events ORDER BY timestampMs DESC")
    fun observeAllEvents(): Flow<List<DetectionEvent>>

    @Query("SELECT * FROM detection_events ORDER BY timestampMs DESC LIMIT :limit")
    suspend fun getRecentEvents(limit: Int): List<DetectionEvent>

    @Query("SELECT * FROM detection_events WHERE id = :id LIMIT 1")
    suspend fun getEventById(id: Long): DetectionEvent?

    @Query("SELECT * FROM detection_events WHERE timestampMs < :cutoffMs")
    suspend fun getEventsOlderThan(cutoffMs: Long): List<DetectionEvent>

    @Query("SELECT COUNT(*) FROM detection_events WHERE timestampMs >= :sinceMs")
    fun observeCountSince(sinceMs: Long): Flow<Int>

    @Query("SELECT COALESCE(SUM(fileSizeBytes), 0) FROM detection_events")
    fun observeTotalStorageBytes(): Flow<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: DetectionEvent): Long

    @Query("DELETE FROM detection_events WHERE id = :id")
    suspend fun deleteEventById(id: Long)

    @Query("DELETE FROM detection_events WHERE timestampMs < :cutoffMs")
    suspend fun deleteEventsOlderThan(cutoffMs: Long): Int

    @Query("DELETE FROM detection_events")
    suspend fun deleteAllEvents()
}
