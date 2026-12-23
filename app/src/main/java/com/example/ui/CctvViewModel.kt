package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.camera.core.Preview
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.camera.FaceDescriptorEngine
import com.example.core.config.ConfigStore
import com.example.core.config.MotionSensitivity
import com.example.core.config.ResolutionPreset
import com.example.core.config.ServerConfig
import com.example.core.network.NetworkMonitor
import com.example.data.local.DetectionEvent
import com.example.data.local.SnapshotStorage
import com.example.data.local.TrustedFace
import com.example.data.local.WatchNodeDatabase
import com.example.data.repository.DetectionRepository
import com.example.data.repository.TrustedFaceRepository
import com.example.service.CctvForegroundService
import com.example.service.CctvRuntimeHub
import com.example.service.CctvServiceState
import com.example.service.ServiceStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

class CctvViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val configStore = ConfigStore(appContext)
    private val db = WatchNodeDatabase.getInstance(appContext)
    private val repository = DetectionRepository(db.detectionDao(), SnapshotStorage(appContext))
    private val trustedFaceRepo = TrustedFaceRepository(appContext, db.trustedFaceDao())

    val serviceState: StateFlow<CctvServiceState> = CctvRuntimeHub.state

    val configState: StateFlow<ServerConfig?> = configStore.configFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val events: StateFlow<List<DetectionEvent>> = repository.allEvents
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trustedFaces: StateFlow<List<TrustedFace>> = trustedFaceRepo.allFaces
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val todayCount: StateFlow<Int> = repository.observeTodayCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val totalStorageBytes: StateFlow<Long> = repository.totalStorageBytes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    private val _isEnrollingFace = MutableStateFlow(false)
    val isEnrollingFace: StateFlow<Boolean> = _isEnrollingFace.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val cfg = configStore.ensureInitialized()
            repository.pruneExpiredEvents(cfg.retentionDays)
            refreshOfflineTelemetry(cfg.port)
        }
    }

    fun refreshOfflineTelemetry(fallbackPort: Int? = null) {
        if (serviceState.value.status == ServiceStatus.RUNNING) return
        val net = NetworkMonitor.getLocalIpv4Info()
        val (batteryPct, charging) = NetworkMonitor.getBatteryStatus(appContext)
        CctvRuntimeHub.updateState { prev ->
            prev.copy(
                localIp = net.ipAddress,
                interfaceName = net.interfaceName,
                isHotspotLikely = net.isHotspotLikely,
                port = fallbackPort ?: prev.port,
                batteryPct = batteryPct,
                isCharging = charging
            )
        }
    }

    fun startCctv() {
        refreshOfflineTelemetry(configState.value?.port)
        CctvForegroundService.start(appContext)
    }

    fun stopCctv() {
        CctvForegroundService.stop(appContext)
    }

    fun attachPreview(provider: Preview.SurfaceProvider?) {
        CctvRuntimeHub.setPreviewSurfaceProvider(provider)
    }

    fun switchCamera() {
        val controller = CctvRuntimeHub.getController()
        if (controller != null) {
            controller.switchCamera()
        } else {
            viewModelScope.launch(Dispatchers.IO) {
                val cfg = configStore.ensureInitialized()
                val next = cfg.cameraFacing.toggled()
                configStore.updateCameraFacing(next)
                CctvRuntimeHub.updateState { it.copy(cameraFacing = next) }
            }
        }
    }

    fun toggleTorch() {
        CctvRuntimeHub.getController()?.toggleTorch()
    }

    fun toggleDetection() {
        val controller = CctvRuntimeHub.getController()
        if (controller != null) {
            controller.toggleDetection()
        } else {
            viewModelScope.launch(Dispatchers.IO) {
                val cfg = configStore.ensureInitialized()
                configStore.updateDetectionEnabled(!cfg.detectionEnabled)
            }
        }
    }

    fun toggleSiren() {
        val controller = CctvRuntimeHub.getController()
        if (controller != null) {
            controller.toggleSiren()
        } else {
            showMessage("Mulai CCTV terlebih dahulu untuk mengaktifkan sirine.")
        }
    }

    fun toggleWhitelist() {
        viewModelScope.launch(Dispatchers.IO) {
            val cfg = configStore.ensureInitialized()
            val next = !cfg.trustedWhitelistEnabled
            configStore.updateWhitelistEnabled(next)
            CctvRuntimeHub.updateState { it.copy(whitelistEnabled = next) }
            CctvRuntimeHub.getController()?.reloadConfig(restartServerIfPortChanged = false)
            showMessage(if (next) "Whitelist wajah dikenal aktif." else "Whitelist dijeda — semua wajah memicu alert.")
        }
    }

    fun updateFaceMatchThreshold(threshold: Float) {
        viewModelScope.launch(Dispatchers.IO) {
            configStore.updateFaceMatchThreshold(threshold)
            CctvRuntimeHub.getController()?.reloadConfig(restartServerIfPortChanged = false)
            val label = when {
                threshold >= 0.84f -> "Ketat (${(threshold * 100).toInt()}%)"
                threshold <= 0.74f -> "Longgar (${(threshold * 100).toInt()}%)"
                else -> "Standar (${(threshold * 100).toInt()}%)"
            }
            showMessage("Sensitivitas kecocokan wajah: $label.")
        }
    }

    fun toggleMotion() {
        viewModelScope.launch(Dispatchers.IO) {
            val cfg = configStore.ensureInitialized()
            val next = !cfg.motionDetectionEnabled
            configStore.updateMotionEnabled(next)
            CctvRuntimeHub.updateState { it.copy(motionEnabled = next) }
            CctvRuntimeHub.getController()?.reloadConfig(restartServerIfPortChanged = false)
            showMessage(if (next) "Deteksi gerakan diaktifkan." else "Deteksi gerakan dimatikan.")
        }
    }

    fun updateMotionSensitivity(sensitivity: MotionSensitivity) {
        viewModelScope.launch(Dispatchers.IO) {
            configStore.updateMotionSensitivity(sensitivity)
            CctvRuntimeHub.updateState { it.copy(motionSensitivity = sensitivity) }
            CctvRuntimeHub.getController()?.reloadConfig(restartServerIfPortChanged = false)
            showMessage("Sensitivitas gerakan: ${sensitivity.label}.")
        }
    }

    fun updateZoneMask(mask: Int) {
        val safe = (mask and ServerConfig.ALL_ZONES_MASK).let {
            if (it == 0) ServerConfig.ALL_ZONES_MASK else it
        }
        viewModelScope.launch(Dispatchers.IO) {
            configStore.updateZoneMask(safe)
            CctvRuntimeHub.updateState { it.copy(zoneMask = safe) }
            CctvRuntimeHub.getController()?.reloadConfig(restartServerIfPortChanged = false)
            showMessage("Zona ROI deteksi gerakan disimpan.")
        }
    }

    fun updateSchedule(enabled: Boolean, startMinute: Int, endMinute: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            configStore.updateSchedule(enabled, startMinute, endMinute)
            CctvRuntimeHub.getController()?.reloadConfig(restartServerIfPortChanged = false)
            showMessage(if (enabled) "Jadwal penjagaan aktif." else "Jadwal penjagaan nonaktif (24 jam aktif).")
        }
    }

    fun toggleWatermark() {
        viewModelScope.launch(Dispatchers.IO) {
            val cfg = configStore.ensureInitialized()
            val next = !cfg.watermarkEnabled
            configStore.updateWatermarkEnabled(next)
            CctvRuntimeHub.updateState { it.copy(watermarkEnabled = next) }
            CctvRuntimeHub.getController()?.reloadConfig(restartServerIfPortChanged = false)
            showMessage(if (next) "Watermark HUD aktif pada stream & foto." else "Watermark HUD dimatikan.")
        }
    }

    fun enrollFaceFromUri(uri: Uri, name: String) {
        if (_isEnrollingFace.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isEnrollingFace.value = true
            try {
                val bmp = decodeScaledBitmapFromUri(uri, maxDim = 960)
                if (bmp == null) {
                    showMessage("Gagal membaca file foto.")
                    return@launch
                }
                try {
                    enrollBitmapInternal(bmp, name)
                } finally {
                    bmp.recycle()
                }
            } finally {
                _isEnrollingFace.value = false
            }
        }
    }

    fun enrollFaceFromLiveCamera(name: String) {
        val controller = CctvRuntimeHub.getController()
        if (controller == null || serviceState.value.status != ServiceStatus.RUNNING) {
            showMessage("Mulai CCTV terlebih dahulu untuk daftar dari kamera live.")
            return
        }
        if (_isEnrollingFace.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isEnrollingFace.value = true
            try {
                val bmp = suspendCancellableCoroutine<Bitmap?> { cont ->
                    controller.captureLiveFaceForEnrollment { captured ->
                        if (cont.isActive) cont.resume(captured)
                    }
                }
                if (bmp == null) {
                    showMessage("Frame kamera belum siap. Coba lagi sebentar.")
                    return@launch
                }
                try {
                    enrollBitmapInternal(bmp, name)
                } finally {
                    bmp.recycle()
                }
            } finally {
                _isEnrollingFace.value = false
            }
        }
    }

    private suspend fun enrollBitmapInternal(bitmap: Bitmap, name: String) {
        val sample = FaceDescriptorEngine.extractSampleFromBitmap(bitmap)
        if (sample == null) {
            showMessage("Wajah tidak terdeteksi jelas. Gunakan foto menghadap depan & cahaya cukup.")
            return
        }
        val cleanName = name.trim().ifBlank { "Pemilik" }
        trustedFaceRepo.enrollFace(cleanName, sample.descriptor, sample.thumbnailJpeg)
        CctvRuntimeHub.getController()?.notifyTrustedFacesChanged()
        showMessage("Wajah \"$cleanName\" berhasil didaftarkan ke whitelist.")
    }

    fun toggleTrustedFace(id: Long, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            trustedFaceRepo.setEnabled(id, enabled)
            CctvRuntimeHub.getController()?.notifyTrustedFacesChanged()
        }
    }

    fun deleteTrustedFace(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            trustedFaceRepo.deleteFace(id)
            CctvRuntimeHub.getController()?.notifyTrustedFacesChanged()
            showMessage("Wajah dihapus dari whitelist.")
        }
    }

    fun resolveFaceThumbnail(fileName: String): File? = trustedFaceRepo.resolveThumbnailFile(fileName)

    fun setResolutionPreset(preset: ResolutionPreset) {
        val controller = CctvRuntimeHub.getController()
        if (controller != null) {
            controller.setPreset(preset)
        } else {
            viewModelScope.launch(Dispatchers.IO) {
                configStore.updateResolutionPreset(preset)
            }
        }
    }

    fun captureManualSnapshot() {
        val controller = CctvRuntimeHub.getController()
        if (controller != null) {
            controller.captureManualSnapshotFromPhone()
            showMessage("Snapshot tersimpan ke riwayat.")
        } else {
            showMessage("Mulai CCTV terlebih dahulu untuk mengambil snapshot.")
        }
    }

    fun updatePin(newPin: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = configStore.updatePin(newPin)
            if (ok) {
                CctvRuntimeHub.getController()?.reloadConfig(restartServerIfPortChanged = false)
                showMessage("PIN diperbarui. Perangkat web wajib login ulang.")
            } else {
                showMessage("PIN harus 4 sampai 6 digit angka.")
            }
        }
    }

    fun regenerateRandomPin() {
        val generated = ConfigStore.generateRandomPin(6)
        updatePin(generated)
    }

    fun updatePort(portText: String) {
        val parsed = portText.toIntOrNull()
        if (parsed == null || parsed !in ServerConfig.MIN_PORT..ServerConfig.MAX_PORT) {
            showMessage("Port harus angka antara ${ServerConfig.MIN_PORT}–${ServerConfig.MAX_PORT}.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            configStore.updatePort(parsed)
            CctvRuntimeHub.updateState { it.copy(port = parsed) }
            CctvRuntimeHub.getController()?.reloadConfig(restartServerIfPortChanged = true)
            showMessage("Port server diatur ke $parsed.")
        }
    }

    fun updateCooldownSeconds(seconds: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            configStore.updateCooldownSeconds(seconds)
            CctvRuntimeHub.getController()?.reloadConfig(restartServerIfPortChanged = false)
            showMessage("Jeda snapshot otomatis: $seconds detik.")
        }
    }

    fun updateTargetFps(fps: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            configStore.updateTargetFps(fps)
            CctvRuntimeHub.getController()?.reloadConfig(restartServerIfPortChanged = false)
        }
    }

    fun updateAutoAudioAlertWeb(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            configStore.updateAutoAudioAlertWeb(enabled)
            CctvRuntimeHub.getController()?.reloadConfig(restartServerIfPortChanged = false)
        }
    }

    fun resolveSnapshotFile(fileName: String): File? = repository.resolveSnapshotFile(fileName)

    fun deleteEvent(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteEvent(id)
            CctvRuntimeHub.getController()?.notifySnapshotsChanged()
            showMessage("Snapshot dihapus.")
        }
    }

    fun clearAllEvents() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearAll()
            CctvRuntimeHub.getController()?.notifySnapshotsChanged()
            showMessage("Semua riwayat snapshot dibersihkan.")
        }
    }

    fun runManualRetentionCleanup() {
        viewModelScope.launch(Dispatchers.IO) {
            val deleted = repository.pruneExpiredEvents(ServerConfig.DEFAULT_RETENTION_DAYS)
            CctvRuntimeHub.getController()?.notifySnapshotsChanged()
            showMessage(
                if (deleted > 0) "$deleted snapshot kedaluwarsa (>7 hari) dihapus."
                else "Tidak ada data lebih dari 7 hari."
            )
        }
    }

    fun showMessage(message: String) {
        _feedbackMessage.value = message
    }

    fun clearMessage() {
        _feedbackMessage.value = null
    }

    private suspend fun decodeScaledBitmapFromUri(uri: Uri, maxDim: Int): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                appContext.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

                var sample = 1
                while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                val raw = appContext.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                } ?: return@withContext null

                val longest = maxOf(raw.width, raw.height)
                if (longest <= maxDim) return@withContext raw
                val scale = maxDim.toFloat() / longest.toFloat()
                val matrix = Matrix().apply { postScale(scale, scale) }
                val scaled = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
                if (scaled !== raw) raw.recycle()
                scaled
            } catch (_: Exception) {
                null
            }
        }
}
