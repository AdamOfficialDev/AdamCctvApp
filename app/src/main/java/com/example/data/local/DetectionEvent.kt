package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

object TriggerType {
    const val FACE_AUTO = "FACE_AUTO"
    const val MANUAL_PHONE = "MANUAL_PHONE"
    const val MANUAL_WEB = "MANUAL_WEB"
}

@Entity(tableName = "detection_events")
data class DetectionEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMs: Long,
    val faceCount: Int,
    val cameraFacing: String,
    val triggerType: String,
    val imageFileName: String,
    val fileSizeBytes: Long
)
