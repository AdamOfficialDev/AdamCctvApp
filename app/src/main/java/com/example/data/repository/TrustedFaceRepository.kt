package com.example.data.repository

import android.content.Context
import com.example.camera.FaceDescriptorEngine
import com.example.data.local.TrustedFace
import com.example.data.local.TrustedFaceDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class TrustedFaceRepository(
    context: Context,
    private val dao: TrustedFaceDao
) {

    private val facesDir: File = File(context.applicationContext.filesDir, "faces").apply {
        if (!exists()) mkdirs()
    }

    val allFaces: Flow<List<TrustedFace>> = dao.observeAll()

    suspend fun getAllEnabled(): List<TrustedFace> = dao.getAllEnabled()

    suspend fun enrollFace(
        name: String,
        descriptor: FloatArray,
        thumbnailJpeg: ByteArray
    ): TrustedFace = withContext(Dispatchers.IO) {
        val cleanName = name.trim().take(32).ifBlank { "Pemilik" }
        val fileName = "face_${UUID.randomUUID().toString().substring(0, 8)}.jpg"
        if (!facesDir.exists()) facesDir.mkdirs()
        File(facesDir, fileName).writeBytes(thumbnailJpeg)

        val entity = TrustedFace(
            name = cleanName,
            descriptorCsv = FaceDescriptorEngine.encodeCsv(descriptor),
            sampleCount = 1,
            thumbnailFileName = fileName,
            enabled = true,
            createdAtMs = System.currentTimeMillis()
        )
        val id = dao.insert(entity)
        entity.copy(id = id)
    }

    suspend fun setEnabled(id: Long, enabled: Boolean) = dao.setEnabled(id, enabled)

    suspend fun deleteFace(id: Long): Boolean = withContext(Dispatchers.IO) {
        val existing = dao.getById(id) ?: return@withContext false
        resolveThumbnailFile(existing.thumbnailFileName)?.delete()
        dao.deleteById(id)
        true
    }

    fun resolveThumbnailFile(fileName: String): File? {
        if (!SAFE_NAME.matches(fileName)) return null
        return try {
            val base = facesDir.canonicalFile
            val target = File(facesDir, fileName).canonicalFile
            if (target.parentFile == base && target.exists()) target else null
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private val SAFE_NAME = Regex("^[a-zA-Z0-9_-]+\\.jpg$")
    }
}
