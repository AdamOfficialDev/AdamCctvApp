package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import androidx.camera.core.Preview
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.example.MainActivity
import com.example.R
import com.example.camera.CameraEngine
import com.example.core.audio.SirenPlayer
import com.example.core.config.ConfigStore
import com.example.core.config.MotionSensitivity
import com.example.core.config.ResolutionPreset
import com.example.core.config.ServerConfig
import com.example.core.network.NetworkMonitor
import com.example.core.security.PinAuthManager
import com.example.data.local.SnapshotStorage
import com.example.data.local.TriggerType
import com.example.data.local.WatchNodeDatabase
import com.example.data.repository.DetectionRepository
import com.example.data.repository.TrustedFaceRepository
import com.example.server.LocalHttpServer
import com.example.server.ServerControlDelegate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

class CctvForegroundService : LifecycleService(), ServerControlDelegate, CctvServiceController {

    private lateinit var configStore: ConfigStore
    private lateinit var repository: DetectionRepository
    private lateinit var trustedFaceRepo: TrustedFaceRepository
    private lateinit var authManager: PinAuthManager
    private lateinit var cameraEngine: CameraEngine
    private lateinit var httpServer: LocalHttpServer
    private lateinit var sirenPlayer: SirenPlayer

    private var wakeLock: PowerManager.WakeLock? = null
    private var telemetryJob: Job? = null
    private var retentionJob: Job? = null
    private var facesObserverJob: Job? = null

    @Volatile
    private var currentConfig: ServerConfig? = null

    @Volatile
    private var activePort: Int = ServerConfig.DEFAULT_PORT

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        configStore = ConfigStore(applicationContext)
        val db = WatchNodeDatabase.getInstance(applicationContext)
        repository = DetectionRepository(db.detectionDao(), SnapshotStorage(applicationContext))
        trustedFaceRepo = TrustedFaceRepository(applicationContext, db.trustedFaceDao())
        authManager = PinAuthManager()
        sirenPlayer = SirenPlayer { playing ->
            CctvRuntimeHub.updateState { it.copy(sirenPlaying = playing) }
            httpServer.broadcastStatus()
        }

        cameraEngine = CameraEngine(
            context = applicationContext,
            lifecycleOwner = this,
            onStreamFrame = { jpeg ->
                httpServer.publishFrame(jpeg)
            },
            onUnknownFaceAlert = { jpegBytes, unknownCount, facing ->
                lifecycleScope.launch(Dispatchers.IO) {
                    val event = repository.saveSnapshotEvent(
                        jpegBytes = jpegBytes,
                        faceCount = unknownCount,
                        cameraFacing = facing.id,
                        triggerType = TriggerType.FACE_AUTO
                    )
                    CctvRuntimeHub.updateState {
                        it.copy(
                            lastAlertTimestampMs = event.timestampMs,
                            lastAlertFaceCount = unknownCount
                        )
                    }
                    httpServer.broadcastFaceAlert(event, "face_alert")
                }
            },
            onTrustedFaceSeen = { name, score ->
                httpServer.broadcastActivityLog("DIKENAL: $name (${(score * 100).toInt()}%) — alert dilewati")
            },
            onMotionAlert = { jpegBytes, motionPct, facing ->
                lifecycleScope.launch(Dispatchers.IO) {
                    val event = repository.saveSnapshotEvent(
                        jpegBytes = jpegBytes,
                        faceCount = 0,
                        cameraFacing = facing.id,
                        triggerType = TriggerType.MOTION_AUTO
                    )
                    CctvRuntimeHub.updateState {
                        it.copy(lastAlertTimestampMs = event.timestampMs)
                    }
                    httpServer.broadcastFaceAlert(event, "motion_alert", extraMotionPct = motionPct)
                }
            },
            onStatusChanged = { cam ->
                CctvRuntimeHub.updateState { prev ->
                    prev.copy(
                        cameraFacing = cam.facing,
                        hasTorch = cam.hasTorch,
                        torchEnabled = cam.torchEnabled,
                        actualFps = cam.actualFps,
                        lastFaceCount = cam.lastFaceCount,
                        recognizedTrustedName = cam.recognizedTrustedName,
                        motionPercent = cam.motionPercent,
                        isArmedNow = cam.isArmedNow,
                        errorMessage = cam.errorMessage ?: prev.errorMessage
                    )
                }
            }
        )

        httpServer = LocalHttpServer(
            authManager = authManager,
            repository = repository,
            trustedFaceRepo = trustedFaceRepo,
            controlDelegate = this,
            onClientCountChanged = { count ->
                CctvRuntimeHub.updateState { it.copy(connectedClients = count) }
            }
        )

        facesObserverJob = lifecycleScope.launch(Dispatchers.IO) {
            trustedFaceRepo.allFaces.collect { list ->
                cameraEngine.updateTrustedFaces(list.filter { it.enabled })
            }
        }

        CctvRuntimeHub.registerController(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_STOP -> {
                stopCctvAndSelf()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                startForegroundWithNotification("Menyiapkan kamera dan server lokal...")
                lifecycleScope.launch(Dispatchers.IO) { bootCctv() }
            }
        }
        return START_STICKY
    }

    private suspend fun bootCctv() {
        val currentState = CctvRuntimeHub.state.value
        if (currentState.status == ServiceStatus.RUNNING || currentState.status == ServiceStatus.STARTING) {
            return
        }
        CctvRuntimeHub.updateState {
            it.copy(status = ServiceStatus.STARTING, errorMessage = null)
        }

        val config = configStore.ensureInitialized()
        currentConfig = config
        activePort = config.port
        authManager.updateCredentials(
            saltHex = config.pinSaltHex,
            hashHex = config.pinHashHex,
            invalidateSessions = true
        )

        val serverResult = httpServer.start(config.port)
        if (serverResult.isFailure) {
            CctvRuntimeHub.resetToStopped("Port ${config.port} sedang dipakai atau tidak tersedia.")
            stopSelf()
            return
        }

        acquireWakeLock()
        cameraEngine.updateTrustedFaces(trustedFaceRepo.getAllEnabled())
        cameraEngine.start(config)

        val net = NetworkMonitor.getLocalIpv4Info()
        val (batteryPct, charging) = NetworkMonitor.getBatteryStatus(applicationContext)
        syncRuntimeConfigIntoHub(config)
        CctvRuntimeHub.updateState {
            it.copy(
                status = ServiceStatus.RUNNING,
                localIp = net.ipAddress,
                interfaceName = net.interfaceName,
                isHotspotLikely = net.isHotspotLikely,
                port = config.port,
                batteryPct = batteryPct,
                isCharging = charging,
                startedAtMs = System.currentTimeMillis(),
                errorMessage = null
            )
        }

        updateNotificationText(
            if (net.ipAddress != null) "Akses: http://${net.ipAddress}:${config.port}"
            else "Menunggu koneksi Wi-Fi / hotspot"
        )

        startTelemetryLoop()
        startRetentionLoop()
    }

    private fun syncRuntimeConfigIntoHub(config: ServerConfig) {
        CctvRuntimeHub.updateState {
            it.copy(
                cameraFacing = config.cameraFacing,
                resolutionPreset = config.resolutionPreset,
                detectionEnabled = config.detectionEnabled,
                whitelistEnabled = config.trustedWhitelistEnabled,
                motionEnabled = config.motionDetectionEnabled,
                motionSensitivity = config.motionSensitivity,
                zoneMask = config.zoneMask,
                watermarkEnabled = config.watermarkEnabled
            )
        }
    }

    private fun startTelemetryLoop() {
        telemetryJob?.cancel()
        telemetryJob = lifecycleScope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(2_500L)
                val net = NetworkMonitor.getLocalIpv4Info()
                val (batteryPct, charging) = NetworkMonitor.getBatteryStatus(applicationContext)
                val prevUrl = CctvRuntimeHub.state.value.accessUrl
                CctvRuntimeHub.updateState {
                    it.copy(
                        localIp = net.ipAddress,
                        interfaceName = net.interfaceName,
                        isHotspotLikely = net.isHotspotLikely,
                        batteryPct = batteryPct,
                        isCharging = charging
                    )
                }
                val nextUrl = CctvRuntimeHub.state.value.accessUrl
                if (prevUrl != nextUrl) {
                    updateNotificationText(
                        nextUrl?.let { "Akses: $it" } ?: "Menunggu koneksi Wi-Fi / hotspot"
                    )
                }
                httpServer.broadcastStatus()
            }
        }
    }

    private fun startRetentionLoop() {
        retentionJob?.cancel()
        retentionJob = lifecycleScope.launch(Dispatchers.IO) {
            while (isActive) {
                try {
                    repository.pruneExpiredEvents(ServerConfig.DEFAULT_RETENTION_DAYS)
                } catch (_: Exception) {
                }
                delay(RETENTION_CHECK_INTERVAL_MS)
            }
        }
    }

    override fun attachPreview(provider: Preview.SurfaceProvider?) {
        cameraEngine.setSurfaceProvider(provider)
    }

    override fun switchCamera() {
        lifecycleScope.launch(Dispatchers.IO) { switchCameraAndAwait() }
    }

    private suspend fun switchCameraAndAwait() {
        val next = CctvRuntimeHub.state.value.cameraFacing.toggled()
        configStore.updateCameraFacing(next)
        currentConfig = configStore.configFlow.first()
        cameraEngine.switchCamera(next)
        CctvRuntimeHub.updateState { it.copy(cameraFacing = next, torchEnabled = false) }
        httpServer.broadcastStatus()
        httpServer.broadcastActivityLog("Kamera diganti ke ${next.label}")
    }

    override fun toggleTorch() {
        val next = !CctvRuntimeHub.state.value.torchEnabled
        if (cameraEngine.setTorch(next)) {
            CctvRuntimeHub.updateState { it.copy(torchEnabled = next) }
            httpServer.broadcastStatus()
        }
    }

    override fun toggleDetection() {
        lifecycleScope.launch(Dispatchers.IO) { toggleDetectionAndAwait() }
    }

    private suspend fun toggleDetectionAndAwait(): Boolean {
        val next = !CctvRuntimeHub.state.value.detectionEnabled
        configStore.updateDetectionEnabled(next)
        val cfg = configStore.configFlow.first()
        currentConfig = cfg
        cameraEngine.updateRuntimeConfig(cfg)
        syncRuntimeConfigIntoHub(cfg)
        httpServer.broadcastStatus()
        httpServer.broadcastActivityLog("Deteksi wajah: ${if (next) "AKTIF" else "JEDA"}")
        return next
    }

    override fun toggleSiren() {
        if (sirenPlayer.isPlaying) {
            sirenPlayer.stop()
            httpServer.broadcastActivityLog("Sirine darurat dimatikan")
        } else {
            sirenPlayer.start()
            httpServer.broadcastActivityLog("SIRINE DARURAT DIAKTIFKAN")
        }
    }

    override fun setPreset(preset: ResolutionPreset) {
        lifecycleScope.launch(Dispatchers.IO) { setPresetAndAwait(preset) }
    }

    private suspend fun setPresetAndAwait(preset: ResolutionPreset) {
        configStore.updateResolutionPreset(preset)
        val cfg = configStore.configFlow.first()
        currentConfig = cfg
        cameraEngine.updateResolutionPreset(preset, cfg.targetFps)
        syncRuntimeConfigIntoHub(cfg)
        httpServer.broadcastStatus()
        httpServer.broadcastActivityLog("Kualitas stream: ${preset.label}")
    }

    override fun captureManualSnapshotFromPhone() {
        lifecycleScope.launch(Dispatchers.IO) { saveManualSnapshot(TriggerType.MANUAL_PHONE) }
    }

    override fun captureLiveFaceForEnrollment(onResult: (android.graphics.Bitmap?) -> Unit) {
        lifecycleScope.launch(Dispatchers.IO) {
            val bmp = cameraEngine.captureUprightFrameForEnrollment()
            onResult(bmp)
        }
    }

    override fun reloadConfig(restartServerIfPortChanged: Boolean) {
        lifecycleScope.launch(Dispatchers.IO) {
            val prevCfg = currentConfig
            val cfg = configStore.ensureInitialized()
            currentConfig = cfg
            val pinChanged = prevCfg == null ||
                prevCfg.pinHashHex != cfg.pinHashHex ||
                prevCfg.pinSaltHex != cfg.pinSaltHex
            if (pinChanged) {
                authManager.updateCredentials(
                    saltHex = cfg.pinSaltHex,
                    hashHex = cfg.pinHashHex,
                    invalidateSessions = true
                )
            }
            cameraEngine.updateRuntimeConfig(cfg)
            syncRuntimeConfigIntoHub(cfg)

            if (restartServerIfPortChanged && cfg.port != activePort) {
                val res = httpServer.start(cfg.port)
                if (res.isSuccess) {
                    activePort = cfg.port
                    CctvRuntimeHub.updateState { it.copy(port = cfg.port, errorMessage = null) }
                    val url = CctvRuntimeHub.state.value.accessUrl
                    updateNotificationText(url?.let { "Akses: $it" } ?: "Menunggu koneksi Wi-Fi / hotspot")
                } else {
                    CctvRuntimeHub.updateState { it.copy(errorMessage = "Gagal pindah ke port ${cfg.port}.") }
                }
            }
            httpServer.broadcastStatus()
        }
    }

    override fun notifySnapshotsChanged() {
        httpServer.broadcastSnapshotsChanged()
    }

    override fun notifyTrustedFacesChanged() {
        lifecycleScope.launch(Dispatchers.IO) {
            cameraEngine.updateTrustedFaces(trustedFaceRepo.getAllEnabled())
            httpServer.broadcastFacesChanged()
        }
    }

    override fun getStatusJson(connectedClients: Int): JSONObject {
        val state = CctvRuntimeHub.state.value
        val cfg = currentConfig
        return JSONObject().apply {
            put("status", state.status.name)
            put("connectedClients", connectedClients)
            put("cameraFacing", state.cameraFacing.id)
            put("resolutionId", state.resolutionPreset.id)
            put("resolutionLabel", state.resolutionPreset.label)
            put("actualFps", state.actualFps)
            put("hasTorch", state.hasTorch)
            put("torchEnabled", state.torchEnabled)
            put("detectionEnabled", state.detectionEnabled)
            put("whitelistEnabled", cfg?.trustedWhitelistEnabled ?: state.whitelistEnabled)
            put("motionEnabled", cfg?.motionDetectionEnabled ?: state.motionEnabled)
            put("motionSensitivity", (cfg?.motionSensitivity ?: state.motionSensitivity).id)
            put("motionPercent", state.motionPercent)
            put("zoneMask", cfg?.zoneMask ?: state.zoneMask)
            put("watermarkEnabled", cfg?.watermarkEnabled ?: state.watermarkEnabled)
            put("isArmedNow", state.isArmedNow)
            put("sirenPlaying", state.sirenPlaying)
            put("recognizedTrustedName", state.recognizedTrustedName ?: "")
            put("lastFaceCount", state.lastFaceCount)
            put("batteryPct", state.batteryPct)
            put("isCharging", state.isCharging)
            put("autoAudioAlertWeb", cfg?.autoAudioAlertWeb ?: false)
        }
    }

    override suspend fun handleControl(action: String, value: String): Pair<Boolean, String> {
        return when (action) {
            "switch_camera" -> {
                switchCameraAndAwait()
                true to "Kamera diganti"
            }
            "toggle_torch" -> {
                val next = !CctvRuntimeHub.state.value.torchEnabled
                if (cameraEngine.setTorch(next)) {
                    CctvRuntimeHub.updateState { it.copy(torchEnabled = next) }
                    true to if (next) "Senter dinyalakan" else "Senter dimatikan"
                } else false to "Kamera aktif tidak memiliki senter"
            }
            "toggle_detection" -> {
                val next = toggleDetectionAndAwait()
                true to if (next) "Deteksi wajah aktif" else "Deteksi wajah dijeda"
            }
            "toggle_whitelist" -> {
                val next = !(currentConfig?.trustedWhitelistEnabled ?: true)
                configStore.updateWhitelistEnabled(next)
                val cfg = configStore.configFlow.first()
                currentConfig = cfg
                cameraEngine.updateRuntimeConfig(cfg)
                syncRuntimeConfigIntoHub(cfg)
                httpServer.broadcastActivityLog("Whitelist wajah dikenal: ${if (next) "ON" else "OFF"}")
                true to if (next) "Abaikan wajah dikenal aktif" else "Semua wajah akan memicu alert"
            }
            "toggle_motion" -> {
                val next = !(currentConfig?.motionDetectionEnabled ?: false)
                configStore.updateMotionEnabled(next)
                val cfg = configStore.configFlow.first()
                currentConfig = cfg
                cameraEngine.updateRuntimeConfig(cfg)
                syncRuntimeConfigIntoHub(cfg)
                httpServer.broadcastActivityLog("Deteksi gerakan: ${if (next) "ON" else "OFF"}")
                true to if (next) "Deteksi gerakan aktif" else "Deteksi gerakan dimatikan"
            }
            "set_motion_sensitivity" -> {
                val sens = MotionSensitivity.fromId(value)
                configStore.updateMotionSensitivity(sens)
                val cfg = configStore.configFlow.first()
                currentConfig = cfg
                cameraEngine.updateRuntimeConfig(cfg)
                syncRuntimeConfigIntoHub(cfg)
                true to "Sensitivitas gerak: ${sens.label}"
            }
            "set_zone_mask" -> {
                val mask = value.toIntOrNull() ?: return false to "Mask zona tidak valid"
                configStore.updateZoneMask(mask)
                val cfg = configStore.configFlow.first()
                currentConfig = cfg
                cameraEngine.updateRuntimeConfig(cfg)
                syncRuntimeConfigIntoHub(cfg)
                httpServer.broadcastActivityLog("Zona aktif ROI diperbarui")
                true to "Zona deteksi diperbarui"
            }
            "toggle_watermark" -> {
                val next = !(currentConfig?.watermarkEnabled ?: true)
                configStore.updateWatermarkEnabled(next)
                val cfg = configStore.configFlow.first()
                currentConfig = cfg
                cameraEngine.updateRuntimeConfig(cfg)
                syncRuntimeConfigIntoHub(cfg)
                true to if (next) "Watermark aktif" else "Watermark dimatikan"
            }
            "toggle_siren" -> {
                toggleSiren()
                val playing = sirenPlayer.isPlaying
                true to if (playing) "Sirine darurat dinyalakan" else "Sirine dimatikan"
            }
            "manual_snapshot" -> {
                val ok = saveManualSnapshot(TriggerType.MANUAL_WEB)
                if (ok) true to "Snapshot tersimpan" else false to "Frame kamera belum siap"
            }
            "set_preset" -> {
                val preset = ResolutionPreset.fromId(value)
                setPresetAndAwait(preset)
                true to "Kualitas diatur ke ${preset.label}"
            }
            else -> false to "Perintah tidak dikenal"
        }
    }

    private suspend fun saveManualSnapshot(triggerType: String): Boolean {
        val frame = cameraEngine.getLatestJpeg() ?: return false
        val state = CctvRuntimeHub.state.value
        repository.saveSnapshotEvent(
            jpegBytes = frame,
            faceCount = 0,
            cameraFacing = state.cameraFacing.id,
            triggerType = triggerType
        )
        httpServer.broadcastSnapshotsChanged()
        httpServer.broadcastActivityLog("Snapshot manual (${if (triggerType == TriggerType.MANUAL_WEB) "Web" else "HP"})")
        return true
    }

    private fun stopCctvAndSelf() {
        telemetryJob?.cancel()
        retentionJob?.cancel()
        sirenPlayer.stop()
        httpServer.stop()
        cameraEngine.stop()
        releaseWakeLock()
        CctvRuntimeHub.resetToStopped(null)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        telemetryJob?.cancel()
        retentionJob?.cancel()
        facesObserverJob?.cancel()
        sirenPlayer.stop()
        httpServer.release()
        cameraEngine.release()
        releaseWakeLock()
        CctvRuntimeHub.unregisterController(this)
        if (CctvRuntimeHub.state.value.status != ServiceStatus.ERROR) {
            CctvRuntimeHub.resetToStopped(null)
        }
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(PowerManager::class.java) ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WatchNode::CctvStreamLock").apply {
            setReferenceCounted(false)
            acquire(24 * 60 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {
        }
        wakeLock = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(contentText: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, CctvForegroundService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_watchnode)
            .setContentTitle(getString(R.string.notification_title_running))
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentPending)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.notification_action_stop),
                stopPending
            )
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun startForegroundWithNotification(text: String) {
        val notification = buildNotification(text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotificationText(text: String) {
        getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, buildNotification(text))
    }

    companion object {
        private const val CHANNEL_ID = "watchnode_cctv_channel"
        private const val NOTIFICATION_ID = 4107
        private const val RETENTION_CHECK_INTERVAL_MS = 60 * 60 * 1000L

        const val ACTION_START = "com.example.action.START_CCTV"
        const val ACTION_STOP = "com.example.action.STOP_CCTV"

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, CctvForegroundService::class.java).apply { action = ACTION_START }
            )
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, CctvForegroundService::class.java).apply { action = ACTION_STOP }
            )
        }
    }
}
