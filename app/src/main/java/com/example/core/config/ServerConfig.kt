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

data class ServerConfig(
    val activePin: String,
    val pinHashHex: String,
    val pinSaltHex: String,
    val port: Int = DEFAULT_PORT,
    val resolutionPreset: ResolutionPreset = ResolutionPreset.MEDIUM_720P,
    val targetFps: Int = ResolutionPreset.MEDIUM_720P.defaultFps,
    val cooldownSeconds: Int = DEFAULT_COOLDOWN_SECONDS,
    val detectionEnabled: Boolean = true,
    val minFaceSizeRatio: Float = DEFAULT_MIN_FACE_SIZE,
    val retentionDays: Int = DEFAULT_RETENTION_DAYS,
    val cameraFacing: CameraFacing = CameraFacing.BACK,
    val autoAudioAlertWeb: Boolean = false
) {
    companion object {
        const val DEFAULT_PORT = 8080
        const val MIN_PORT = 1024
        const val MAX_PORT = 65535
        const val DEFAULT_COOLDOWN_SECONDS = 10
        const val DEFAULT_RETENTION_DAYS = 7
        const val DEFAULT_MIN_FACE_SIZE = 0.12f
        const val MIN_PIN_LENGTH = 4
        const val MAX_PIN_LENGTH = 6
    }
}
