package com.example.data.local

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class SnapshotStorage(context: Context) {

    private val snapshotsDir: File = File(context.applicationContext.filesDir, "snapshots").apply {
        if (!exists()) mkdirs()
    }

    suspend fun saveJpeg(jpegBytes: ByteArray, timestampMs: Long, prefix: String): Pair<String, Long> =
        withContext(Dispatchers.IO) {
            if (!snapshotsDir.exists()) snapshotsDir.mkdirs()
            val formatter = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
            val stamp = formatter.format(Date(timestampMs))
            val shortId = UUID.randomUUID().toString().substring(0, 6)
            val safePrefix = prefix.lowercase(Locale.US).replace(Regex("[^a-z0-9_]"), "")
            val fileName = "${safePrefix}_${stamp}_${shortId}.jpg"
            val target = File(snapshotsDir, fileName)
            target.writeBytes(jpegBytes)
            fileName to target.length()
        }

    fun resolveSafeFile(fileName: String): File? {
        if (!SAFE_FILENAME_REGEX.matches(fileName)) return null
        return try {
            val baseCanonical = snapshotsDir.canonicalFile
            val targetCanonical = File(snapshotsDir, fileName).canonicalFile
            if (targetCanonical.parentFile == baseCanonical && targetCanonical.exists()) {
                targetCanonical
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun deleteFile(fileName: String): Boolean = withContext(Dispatchers.IO) {
        val file = resolveSafeFile(fileName) ?: return@withContext false
        file.delete()
    }

    suspend fun deleteAllFiles() = withContext(Dispatchers.IO) {
        snapshotsDir.listFiles()?.forEach { file ->
            if (file.isFile) file.delete()
        }
    }

    suspend fun pruneOrphanAndExpiredFiles(cutoffMs: Long, validFileNames: Set<String>) =
        withContext(Dispatchers.IO) {
            snapshotsDir.listFiles()?.forEach { file ->
                if (!file.isFile) return@forEach
                val expired = file.lastModified() < cutoffMs
                val orphan = !validFileNames.contains(file.name)
                if (expired || orphan) {
                    file.delete()
                }
            }
        }

    companion object {
        private val SAFE_FILENAME_REGEX = Regex("^[a-zA-Z0-9_-]+\\.jpg$")
    }
}
