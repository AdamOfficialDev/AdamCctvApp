package com.example.service

import androidx.camera.core.Preview
import com.example.core.config.CameraFacing
import com.example.core.config.ResolutionPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class ServiceStatus {
    STOPPED,
    STARTING,
    RUNNING,
    ERROR
}

data class CctvServiceState(
    val status: ServiceStatus = ServiceStatus.STOPPED,
    val localIp: String? = null,
    val interfaceName: String? = null,
    val isHotspotLikely: Boolean = false,
    val port: Int = 8080,
    val connectedClients: Int = 0,
    val cameraFacing: CameraFacing = CameraFacing.BACK,
    val resolutionPreset: ResolutionPreset = ResolutionPreset.MEDIUM_720P,
    val hasTorch: Boolean = false,
    val torchEnabled: Boolean = false,
    val detectionEnabled: Boolean = true,
    val actualFps: Int = 0,
    val lastFaceCount: Int = 0,
    val lastAlertTimestampMs: Long = 0L,
    val lastAlertFaceCount: Int = 0,
    val batteryPct: Int = -1,
    val isCharging: Boolean = false,
    val startedAtMs: Long = 0L,
    val errorMessage: String? = null
) {
    val accessUrl: String?
        get() = if (status == ServiceStatus.RUNNING && !localIp.isNullOrBlank()) {
            "http://$localIp:$port"
        } else {
            null
        }
}

interface CctvServiceController {
    fun attachPreview(provider: Preview.SurfaceProvider?)
    fun switchCamera()
    fun toggleTorch()
    fun toggleDetection()
    fun setPreset(preset: ResolutionPreset)
    fun captureManualSnapshotFromPhone()
    fun reloadConfig(restartServerIfPortChanged: Boolean)
    fun notifySnapshotsChanged()
}

object CctvRuntimeHub {
    private val _state = MutableStateFlow(CctvServiceState())
    val state: StateFlow<CctvServiceState> = _state.asStateFlow()

    @Volatile
    private var controller: CctvServiceController? = null

    @Volatile
    private var pendingPreviewProvider: Preview.SurfaceProvider? = null

    fun registerController(ctrl: CctvServiceController) {
        controller = ctrl
        ctrl.attachPreview(pendingPreviewProvider)
    }

    fun unregisterController(ctrl: CctvServiceController) {
        if (controller === ctrl) {
            controller = null
        }
    }

    fun setPreviewSurfaceProvider(provider: Preview.SurfaceProvider?) {
        pendingPreviewProvider = provider
        controller?.attachPreview(provider)
    }

    fun getController(): CctvServiceController? = controller

    fun updateState(transform: (CctvServiceState) -> CctvServiceState) {
        _state.update(transform)
    }

    fun resetToStopped(errorMessage: String? = null) {
        _state.update { prev ->
            prev.copy(
                status = if (errorMessage != null) ServiceStatus.ERROR else ServiceStatus.STOPPED,
                connectedClients = 0,
                actualFps = 0,
                torchEnabled = false,
                lastFaceCount = 0,
                startedAtMs = 0L,
                errorMessage = errorMessage
            )
        }
    }
}
