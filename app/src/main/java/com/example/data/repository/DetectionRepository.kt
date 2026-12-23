package com.example.data.repository

import com.example.core.config.ServerConfig
import com.example.data.local.DetectionDao
import com.example.data.local.DetectionEvent
import com.example.data.local.SnapshotStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.io.File
import java.util.Calendar
import java.util.concurrent.TimeUnit

class DetectionRepository(
    private val dao: DetectionDao,
    private val storage: SnapshotStorage
) {

    val allEvents: Flow<List<DetectionEvent>> = dao.observeAllEvents()

    val totalStorageBytes: Flow<Long> = dao.observeTotalStorageBytes()

    fun observeTodayCount(): Flow<Int> {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return dao.observeCountSince(cal.timeInMillis)
    }

    suspend fun saveSnapshotEvent(
        jpegBytes: ByteArray,
        faceCount: Int,
        cameraFacing: String,
        triggerType: String,
        timestampMs: Long = System.currentTimeMillis()
    ): DetectionEvent {
        val prefix = when {
            faceCount > 0 -> "face_${faceCount}"
            else -> "snap"
        }
        val (fileName, sizeBytes) = storage.saveJpeg(jpegBytes, timestampMs, prefix)
        val entity = DetectionEvent(
            timestampMs = timestampMs,
            faceCount = faceCount,
            cameraFacing = cameraFacing,
            triggerType = triggerType,
            imageFileName = fileName,
            fileSizeBytes = sizeBytes
        )
        val id = dao.insertEvent(entity)
        return entity.copy(id = id)
    }

    suspend fun getRecentEvents(limit: Int = 40): List<DetectionEvent> =
        dao.getRecentEvents(limit)

    suspend fun getEventById(id: Long): DetectionEvent? =
        dao.getEventById(id)

    fun resolveSnapshotFile(fileName: String): File? =
        storage.resolveSafeFile(fileName)

    suspend fun deleteEvent(id: Long): Boolean {
        val existing = dao.getEventById(id) ?: return false
        storage.deleteFile(existing.imageFileName)
        dao.deleteEventById(id)
        return true
    }

    suspend fun clearAll() {
        storage.deleteAllFiles()
        dao.deleteAllEvents()
    }

    suspend fun pruneExpiredEvents(
        retentionDays: Int = ServerConfig.DEFAULT_RETENTION_DAYS,
        nowMs: Long = System.currentTimeMillis()
    ): Int {
        val cutoffMs = nowMs - TimeUnit.DAYS.toMillis(retentionDays.toLong())
        val expired = dao.getEventsOlderThan(cutoffMs)
        expired.forEach { storage.deleteFile(it.imageFileName) }
        val deletedRows = dao.deleteEventsOlderThan(cutoffMs)
        val remainingNames = dao.observeAllEvents().first().map { it.imageFileName }.toSet()
        storage.pruneOrphanAndExpiredFiles(cutoffMs, remainingNames)
        return deletedRows
    }
}
