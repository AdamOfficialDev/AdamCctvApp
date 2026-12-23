package com.example.core.config

enum class ResolutionPreset(
    val id: String,
    val label: String,
    val width: Int,
    val height: Int,
    val jpegQuality: Int,
    val defaultFps: Int
) {
    LOW_480P("LOW_480P", "480p Hemat", 640, 480, 62, 10),
    MEDIUM_720P("MEDIUM_720P", "720p Standar", 1280, 720, 72, 12),
    HIGH_1080P("HIGH_1080P", "1080p Tajam", 1920, 1080, 78, 10);

    companion object {
        fun fromId(id: String?): ResolutionPreset =
            entries.firstOrNull { it.id == id } ?: MEDIUM_720P
    }
}

enum class CameraFacing(val id: String, val label: String) {
    BACK("BACK", "Belakang"),
    FRONT("FRONT", "Depan");

    fun toggled(): CameraFacing = if (this == BACK) FRONT else BACK

    companion object {
        fun fromId(id: String?): CameraFacing =
            entries.firstOrNull { it.id == id } ?: BACK
    }
}

enum class MotionSensitivity(val id: String, val label: String, val thresholdPct: Int) {
    LOW("LOW", "Rendah", 14),
    MEDIUM("MEDIUM", "Sedang", 8),
    HIGH("HIGH", "Tinggi", 4);

    companion object {
        fun fromId(id: String?): MotionSensitivity =
            entries.firstOrNull { it.id == id } ?: MEDIUM
    }
}

data class ServerConfig(
    val activePin: String,
    val pinHashHex: String,
    val pinSaltHex: String,
    val port: Int = DEFAULT_PORT,
    val resolutionPreset: ResolutionPreset = ResolutionPreset.MEDIUM_720P,
    val targetFps: Int = ResolutionPreset.MEDIUM_720P.defaultFps,
    val cooldownSeconds: Int = DEFAULT_COOLDOWN_SECONDS,
    val detectionEnabled: Boolean = true,
    val trustedWhitelistEnabled: Boolean = true,
    val faceMatchThreshold: Float = DEFAULT_FACE_MATCH_THRESHOLD,
    val motionDetectionEnabled: Boolean = false,
    val motionSensitivity: MotionSensitivity = MotionSensitivity.MEDIUM,
    val zoneMask: Int = ALL_ZONES_MASK,
    val scheduleEnabled: Boolean = false,
    val scheduleStartMinute: Int = 22 * 60, // 22:00
    val scheduleEndMinute: Int = 6 * 60,    // 06:00
    val watermarkEnabled: Boolean = true,
    val minFaceSizeRatio: Float = DEFAULT_MIN_FACE_SIZE,
    val retentionDays: Int = DEFAULT_RETENTION_DAYS,
    val cameraFacing: CameraFacing = CameraFacing.BACK,
    val autoAudioAlertWeb: Boolean = false
) {
    fun isArmedNow(minuteOfDay: Int): Boolean {
        if (!scheduleEnabled) return true
        return if (scheduleStartMinute <= scheduleEndMinute) {
            minuteOfDay in scheduleStartMinute..scheduleEndMinute
        } else {
            // Overnight window (e.g. 22:00 -> 06:00)
            minuteOfDay >= scheduleStartMinute || minuteOfDay <= scheduleEndMinute
        }
    }

    companion object {
        const val DEFAULT_PORT = 8080
        const val MIN_PORT = 1024
        const val MAX_PORT = 65535
        const val DEFAULT_COOLDOWN_SECONDS = 10
        const val DEFAULT_RETENTION_DAYS = 7
        const val DEFAULT_MIN_FACE_SIZE = 0.12f
        const val DEFAULT_FACE_MATCH_THRESHOLD = 0.78f
        const val ALL_ZONES_MASK = 0b111_111_111
        const val MIN_PIN_LENGTH = 4
        const val MAX_PIN_LENGTH = 6
    }
}
