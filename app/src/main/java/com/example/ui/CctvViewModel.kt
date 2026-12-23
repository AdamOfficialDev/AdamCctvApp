package com.example.ui

import android.app.Application
import androidx.camera.core.Preview
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.config.ConfigStore
import com.example.core.config.ResolutionPreset
import com.example.core.config.ServerConfig
import com.example.core.network.NetworkMonitor
import com.example.data.local.DetectionEvent
import com.example.data.local.SnapshotStorage
import com.example.data.local.WatchNodeDatabase
import com.example.data.repository.DetectionRepository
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
import java.io.File

class CctvViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val configStore = ConfigStore(appContext)
    private val db = WatchNodeDatabase.getInstance(appContext)
    private val repository = DetectionRepository(db.detectionDao(), SnapshotStorage(appContext))

    val serviceState: StateFlow<CctvServiceState> = CctvRuntimeHub.state

    val configState: StateFlow<ServerConfig?> = configStore.configFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val events: StateFlow<List<DetectionEvent>> = repository.allEvents
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val todayCount: StateFlow<Int> = repository.observeTodayCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val totalStorageBytes: StateFlow<Long> = repository.totalStorageBytes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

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
}
