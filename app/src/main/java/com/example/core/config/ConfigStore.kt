package com.example.core.config

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.security.PinAuthManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.SecureRandom

private val Context.watchNodeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "watchnode_config"
)

class ConfigStore(private val context: Context) {

    private object Keys {
        val ACTIVE_PIN = stringPreferencesKey("active_pin")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val PORT = intPreferencesKey("port")
        val RESOLUTION = stringPreferencesKey("resolution_preset")
        val TARGET_FPS = intPreferencesKey("target_fps")
        val COOLDOWN_SECONDS = intPreferencesKey("cooldown_seconds")
        val DETECTION_ENABLED = booleanPreferencesKey("detection_enabled")
        val WHITELIST_ENABLED = booleanPreferencesKey("trusted_whitelist_enabled")
        val FACE_MATCH_THRESHOLD = floatPreferencesKey("face_match_threshold")
        val MOTION_ENABLED = booleanPreferencesKey("motion_detection_enabled")
        val MOTION_SENSITIVITY = stringPreferencesKey("motion_sensitivity")
        val ZONE_MASK = intPreferencesKey("zone_mask")
        val SCHEDULE_ENABLED = booleanPreferencesKey("schedule_enabled")
        val SCHEDULE_START_MIN = intPreferencesKey("schedule_start_min")
        val SCHEDULE_END_MIN = intPreferencesKey("schedule_end_min")
        val WATERMARK_ENABLED = booleanPreferencesKey("watermark_enabled")
        val MIN_FACE_SIZE = floatPreferencesKey("min_face_size")
        val CAMERA_FACING = stringPreferencesKey("camera_facing")
        val AUTO_AUDIO_ALERT = booleanPreferencesKey("auto_audio_alert_web")
    }

    val configFlow: Flow<ServerConfig> = context.watchNodeDataStore.data.map { prefs ->
        val savedPin = prefs[Keys.ACTIVE_PIN]
        val savedHash = prefs[Keys.PIN_HASH]
        val savedSalt = prefs[Keys.PIN_SALT]
        val resolution = ResolutionPreset.fromId(prefs[Keys.RESOLUTION])
        val hasValidPin = !savedPin.isNullOrBlank() && !savedHash.isNullOrBlank() && !savedSalt.isNullOrBlank()
        val pin = if (hasValidPin) savedPin else ""
        val salt = if (hasValidPin) savedSalt else ""
        val hash = if (hasValidPin) savedHash else ""
        val rawMask = prefs[Keys.ZONE_MASK] ?: ServerConfig.ALL_ZONES_MASK
        val safeMask = (rawMask and ServerConfig.ALL_ZONES_MASK).let {
            if (it == 0) ServerConfig.ALL_ZONES_MASK else it
        }

        ServerConfig(
            activePin = pin,
            pinHashHex = hash,
            pinSaltHex = salt,
            port = (prefs[Keys.PORT] ?: ServerConfig.DEFAULT_PORT)
                .coerceIn(ServerConfig.MIN_PORT, ServerConfig.MAX_PORT),
            resolutionPreset = resolution,
            targetFps = (prefs[Keys.TARGET_FPS] ?: resolution.defaultFps).coerceIn(4, 24),
            cooldownSeconds = (prefs[Keys.COOLDOWN_SECONDS] ?: ServerConfig.DEFAULT_COOLDOWN_SECONDS)
                .coerceIn(3, 120),
            detectionEnabled = prefs[Keys.DETECTION_ENABLED] ?: true,
            trustedWhitelistEnabled = prefs[Keys.WHITELIST_ENABLED] ?: true,
            faceMatchThreshold = (prefs[Keys.FACE_MATCH_THRESHOLD] ?: ServerConfig.DEFAULT_FACE_MATCH_THRESHOLD)
                .coerceIn(0.60f, 0.94f),
            motionDetectionEnabled = prefs[Keys.MOTION_ENABLED] ?: false,
            motionSensitivity = MotionSensitivity.fromId(prefs[Keys.MOTION_SENSITIVITY]),
            zoneMask = safeMask,
            scheduleEnabled = prefs[Keys.SCHEDULE_ENABLED] ?: false,
            scheduleStartMinute = (prefs[Keys.SCHEDULE_START_MIN] ?: (22 * 60)).coerceIn(0, 1439),
            scheduleEndMinute = (prefs[Keys.SCHEDULE_END_MIN] ?: (6 * 60)).coerceIn(0, 1439),
            watermarkEnabled = prefs[Keys.WATERMARK_ENABLED] ?: true,
            minFaceSizeRatio = (prefs[Keys.MIN_FACE_SIZE] ?: ServerConfig.DEFAULT_MIN_FACE_SIZE)
                .coerceIn(0.05f, 0.5f),
            retentionDays = ServerConfig.DEFAULT_RETENTION_DAYS,
            cameraFacing = CameraFacing.fromId(prefs[Keys.CAMERA_FACING]),
            autoAudioAlertWeb = prefs[Keys.AUTO_AUDIO_ALERT] ?: false
        )
    }

    suspend fun ensureInitialized(): ServerConfig {
        val current = configFlow.first()
        if (current.activePin.isNotBlank() && current.pinHashHex.isNotBlank()) {
            return current
        }
        val initialPin = generateRandomPin(6)
        updatePin(initialPin)
        return configFlow.first()
    }

    suspend fun updatePin(newPin: String): Boolean {
        if (!PinAuthManager.isValidPinFormat(newPin)) return false
        val (saltHex, hashHex) = PinAuthManager.hashPin(newPin)
        context.watchNodeDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_PIN] = newPin
            prefs[Keys.PIN_SALT] = saltHex
            prefs[Keys.PIN_HASH] = hashHex
        }
        return true
    }

    suspend fun updatePort(port: Int): Boolean {
        if (port !in ServerConfig.MIN_PORT..ServerConfig.MAX_PORT) return false
        context.watchNodeDataStore.edit { prefs -> prefs[Keys.PORT] = port }
        return true
    }

    suspend fun updateResolutionPreset(preset: ResolutionPreset) {
        context.watchNodeDataStore.edit { prefs ->
            prefs[Keys.RESOLUTION] = preset.id
            prefs[Keys.TARGET_FPS] = preset.defaultFps
        }
    }

    suspend fun updateTargetFps(fps: Int) {
        context.watchNodeDataStore.edit { prefs -> prefs[Keys.TARGET_FPS] = fps.coerceIn(4, 24) }
    }

    suspend fun updateCooldownSeconds(seconds: Int) {
        context.watchNodeDataStore.edit { prefs -> prefs[Keys.COOLDOWN_SECONDS] = seconds.coerceIn(3, 120) }
    }

    suspend fun updateDetectionEnabled(enabled: Boolean) {
        context.watchNodeDataStore.edit { prefs -> prefs[Keys.DETECTION_ENABLED] = enabled }
    }

    suspend fun updateWhitelistEnabled(enabled: Boolean) {
        context.watchNodeDataStore.edit { prefs -> prefs[Keys.WHITELIST_ENABLED] = enabled }
    }

    suspend fun updateFaceMatchThreshold(threshold: Float) {
        context.watchNodeDataStore.edit { prefs ->
            prefs[Keys.FACE_MATCH_THRESHOLD] = threshold.coerceIn(0.60f, 0.94f)
        }
    }

    suspend fun updateMotionEnabled(enabled: Boolean) {
        context.watchNodeDataStore.edit { prefs -> prefs[Keys.MOTION_ENABLED] = enabled }
    }

    suspend fun updateMotionSensitivity(sensitivity: MotionSensitivity) {
        context.watchNodeDataStore.edit { prefs -> prefs[Keys.MOTION_SENSITIVITY] = sensitivity.id }
    }

    suspend fun updateZoneMask(mask: Int) {
        val safe = (mask and ServerConfig.ALL_ZONES_MASK).let {
            if (it == 0) ServerConfig.ALL_ZONES_MASK else it
        }
        context.watchNodeDataStore.edit { prefs -> prefs[Keys.ZONE_MASK] = safe }
    }

    suspend fun updateSchedule(enabled: Boolean, startMinute: Int, endMinute: Int) {
        context.watchNodeDataStore.edit { prefs ->
            prefs[Keys.SCHEDULE_ENABLED] = enabled
            prefs[Keys.SCHEDULE_START_MIN] = startMinute.coerceIn(0, 1439)
            prefs[Keys.SCHEDULE_END_MIN] = endMinute.coerceIn(0, 1439)
        }
    }

    suspend fun updateWatermarkEnabled(enabled: Boolean) {
        context.watchNodeDataStore.edit { prefs -> prefs[Keys.WATERMARK_ENABLED] = enabled }
    }

    suspend fun updateCameraFacing(facing: CameraFacing) {
        context.watchNodeDataStore.edit { prefs -> prefs[Keys.CAMERA_FACING] = facing.id }
    }

    suspend fun updateAutoAudioAlertWeb(enabled: Boolean) {
        context.watchNodeDataStore.edit { prefs -> prefs[Keys.AUTO_AUDIO_ALERT] = enabled }
    }

    companion object {
        fun generateRandomPin(length: Int = 6): String {
            val safeLen = length.coerceIn(ServerConfig.MIN_PIN_LENGTH, ServerConfig.MAX_PIN_LENGTH)
            val rng = SecureRandom()
            return buildString(safeLen) {
                repeat(safeLen) { append(rng.nextInt(10)) }
            }
        }
    }
}
