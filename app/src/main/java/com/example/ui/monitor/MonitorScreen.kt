package com.example.ui.monitor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.view.ViewGroup
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.config.ResolutionPreset
import com.example.core.config.ServerConfig
import com.example.service.CctvServiceState
import com.example.service.ServiceStatus
import com.example.ui.components.FlatLevelMeter
import com.example.ui.components.FlatOutlineButton
import com.example.ui.components.FlatPanel
import com.example.ui.components.FlatPrimaryButton
import com.example.ui.components.Formatters
import com.example.ui.components.LiveBlinkDot
import com.example.ui.components.PinDigitBoxes
import com.example.ui.components.QrCodeDialog
import com.example.ui.components.SegmentedBar
import com.example.ui.components.StatusTag
import com.example.ui.components.ViewfinderOverlay
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay

@Composable
fun MonitorScreen(
    serviceState: CctvServiceState,
    config: ServerConfig?,
    todayCount: Int,
    hasCameraPermission: Boolean,
    onRequestPermissionsAndStart: () -> Unit,
    onStop: () -> Unit,
    onRefreshNetwork: () -> Unit,
    onAttachPreview: (androidx.camera.core.Preview.SurfaceProvider?) -> Unit,
    onSwitchCamera: () -> Unit,
    onToggleTorch: () -> Unit,
    onToggleDetection: () -> Unit,
    onToggleWhitelist: () -> Unit,
    onToggleMotion: () -> Unit,
    onToggleSiren: () -> Unit,
    onCaptureSnapshot: () -> Unit,
    onSelectPreset: (ResolutionPreset) -> Unit,
    onOpenHistory: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var showQr by remember { mutableStateOf(false) }
    var showPin by remember { mutableStateOf(false) }
    var dimGuardEnabled by remember { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val isRunning = serviceState.status == ServiceStatus.RUNNING
    val isStarting = serviceState.status == ServiceStatus.STARTING
    val activePin = config?.activePin.orEmpty()
    val url = serviceState.accessUrl
    val faceActiveNow = isRunning && serviceState.lastFaceCount > 0 && serviceState.detectionEnabled

    LaunchedEffect(isRunning) {
        while (isRunning) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    if (dimGuardEnabled && isRunning) {
        val elapsed = if (serviceState.startedAtMs > 0L) (nowMs - serviceState.startedAtMs) else 0L
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .clickable { dimGuardEnabled = false }
                .padding(24.dp)
                .testTag("dim_guard_overlay"),
            contentAlignment = Alignment.Center
        ) {
            ViewfinderOverlay(
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.25f),
                isAlert = false,
                showCrosshair = false
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                LiveBlinkDot(isActive = true, size = 12.dp)
                Spacer(Modifier.height(16.dp))
                Text(
                    text = Formatters.formatDuration(elapsed),
                    style = MaterialTheme.typography.displaySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "MODE HEMAT LAYAR • DETEKSI TETAP AKTIF",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Ketuk layar di mana saja untuk kembali",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f)
                )
            }
        }
        return
    }

    if (showQr && url != null) {
        QrCodeDialog(
            url = url,
            pin = activePin.ifBlank { "------" },
            onDismiss = { showQr = false }
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val isWide = maxWidth >= 700.dp

        val viewfinderAndPower: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Animated live face warning strip
                AnimatedVisibility(
                    visible = faceActiveNow,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.error, RoundedCornerShape(2.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(2.dp))
                            .clickable { onOpenHistory() }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Peringatan wajah terdeteksi",
                            tint = MaterialTheme.colorScheme.onError,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "ALERT: ${serviceState.lastFaceCount} WAJAH TERDETEKSI • TAP LIHAT",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onError,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Error alert panel
                if (!serviceState.errorMessage.isNullOrBlank()) {
                    FlatPanel(
                        borderColor = MaterialTheme.colorScheme.error,
                        contentPadding = PaddingValues(12.dp)
                    ) {
                        Text(
                            text = "ERROR // ${serviceState.errorMessage}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                // Broadcast Viewfinder Container
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = if (faceActiveNow) 2.dp else 1.dp,
                            color = if (faceActiveNow) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.outline,
                            shape = RoundedCornerShape(2.dp)
                        )
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    // Top Viewfinder Telemetry Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LiveBlinkDot(isActive = isRunning, size = 8.dp)
                            Text(
                                text = when {
                                    faceActiveNow -> "ALERT // WAJAH"
                                    isRunning -> "REC // ${serviceState.cameraFacing.label.uppercase()}"
                                    isStarting -> "INIT // KAMERA"
                                    else -> "CAM // STANDBY"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (faceActiveNow) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onBackground
                            )
                        }
                        val uptime = if (isRunning && serviceState.startedAtMs > 0L) {
                            Formatters.formatDuration(nowMs - serviceState.startedAtMs)
                        } else {
                            "00:00:00"
                        }
                        Text(
                            text = "$uptime  •  ${serviceState.resolutionPreset.width}x${serviceState.resolutionPreset.height}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
                        )
                    }

                    HorizontalDivider(
                        thickness = 1.dp,
                        color = if (faceActiveNow) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                    )

                    // Viewport
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f)
                            .background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isRunning && hasCameraPermission) {
                            CameraPreviewSurface(
                                onAttachPreview = onAttachPreview,
                                modifier = Modifier.fillMaxSize()
                            )
                            ViewfinderOverlay(
                                color = if (faceActiveNow) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onBackground,
                                isAlert = faceActiveNow,
                                showCrosshair = true
                            )
                            val trustedName = serviceState.recognizedTrustedName
                            if (!trustedName.isNullOrBlank() && serviceState.detectionEnabled) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 18.dp)
                                ) {
                                    StatusTag(
                                        label = "DIKENAL: $trustedName",
                                        isAlert = false,
                                        filled = true
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(18.dp)
                            ) {
                                StatusTag(
                                    label = if (!serviceState.isArmedNow) "QUIET"
                                    else if (serviceState.detectionEnabled) "AI WAJAH: ON"
                                    else "AI WAJAH: PAUSE",
                                    isAlert = faceActiveNow,
                                    filled = faceActiveNow || !serviceState.isArmedNow
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(18.dp)
                            ) {
                                StatusTag(
                                    label = "${serviceState.actualFps} FPS",
                                    isAlert = false,
                                    filled = false
                                )
                            }
                        } else {
                            ViewfinderOverlay(
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.35f),
                                isAlert = false,
                                showCrosshair = true
                            )
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CameraAlt,
                                    contentDescription = "Kamera dalam mode standby",
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = if (!hasCameraPermission) "IZIN KAMERA DIPERLUKAN"
                                    else "SIAP MEREKAM",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        letterSpacing = 1.4.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                // Pre-flight Readiness Checklist
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ReadinessChip("KAMERA", hasCameraPermission)
                                    ReadinessChip("LAN", serviceState.localIp != null)
                                    ReadinessChip("PIN", activePin.isNotBlank())
                                }
                            }
                        }
                    }
                }

                // Primary Power Control Deck
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isRunning || isStarting) {
                        FlatPrimaryButton(
                            text = "Hentikan CCTV",
                            icon = Icons.Default.Stop,
                            isAlert = true,
                            onClick = onStop,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stop_cctv_button")
                        )
                        FlatOutlineButton(
                            text = if (serviceState.sirenPlaying) "Stop" else "Sirine",
                            icon = if (serviceState.sirenPlaying) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                            active = serviceState.sirenPlaying,
                            isAlert = true,
                            onClick = onToggleSiren,
                            modifier = Modifier.testTag("toggle_siren_button")
                        )
                        FlatOutlineButton(
                            text = "Gelap",
                            icon = Icons.Default.VisibilityOff,
                            onClick = { dimGuardEnabled = true },
                            modifier = Modifier.testTag("dim_guard_button")
                        )
                    } else {
                        FlatPrimaryButton(
                            text = "Mulai CCTV",
                            icon = Icons.Default.PlayArrow,
                            isAlert = false,
                            onClick = onRequestPermissionsAndStart,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("start_cctv_button")
                        )
                    }
                }

                // Live Motion Sensor Meter Strip
                val motionOn = config?.motionDetectionEnabled ?: serviceState.motionEnabled
                if (isRunning && motionOn) {
                    val threshold = (config?.motionSensitivity ?: serviceState.motionSensitivity).thresholdPct
                    val motionAlertNow = serviceState.motionPercent >= threshold
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (motionAlertNow) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                                RoundedCornerShape(2.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "GERAK",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (motionAlertNow) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onBackground
                        )
                        FlatLevelMeter(
                            fraction = (serviceState.motionPercent / 35f).coerceIn(0f, 1f),
                            isAlert = motionAlertNow,
                            segments = 12,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${serviceState.motionPercent}%",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (motionAlertNow) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onBackground
                        )
                    }
                }

                // Flush Hardware Telemetry Matrix
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(2.dp))
                ) {
                    TelemetryCell("KLIEN", "${serviceState.connectedClients}", Modifier.weight(1f))
                    VerticalDivider(modifier = Modifier.height(54.dp), thickness = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    TelemetryCell("FPS", "${serviceState.actualFps}", Modifier.weight(1f))
                    VerticalDivider(modifier = Modifier.height(54.dp), thickness = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    TelemetryCell("HARI INI", "$todayCount", Modifier.weight(1f))
                    VerticalDivider(modifier = Modifier.height(54.dp), thickness = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    Column(
                        modifier = Modifier
                            .weight(1.2f)
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "BATERAI",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                            maxLines = 1
                        )
                        Text(
                            text = if (serviceState.batteryPct >= 0) {
                                "${serviceState.batteryPct}%${if (serviceState.isCharging) " +" else ""}"
                            } else "-",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = if (serviceState.batteryPct in 0..20 && !serviceState.isCharging) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onBackground
                            },
                            maxLines = 1
                        )
                        FlatLevelMeter(
                            fraction = (serviceState.batteryPct.coerceAtLeast(0)) / 100f,
                            isAlert = serviceState.batteryPct in 0..20 && !serviceState.isCharging,
                            segments = 6
                        )
                    }
                }
            }
        }

        val accessAndControlDeck: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // 01 // Access Credential Panel
                FlatPanel(
                    headerIndex = "01",
                    headerTitle = "Akses Link Lokal",
                    headerTrailing = {
                        StatusTag(
                            label = when {
                                serviceState.localIp == null -> "OFFLINE"
                                serviceState.isHotspotLikely -> "HOTSPOT"
                                else -> "WI-FI"
                            },
                            isAlert = serviceState.localIp == null,
                            filled = serviceState.localIp == null
                        )
                    },
                    contentPadding = PaddingValues(12.dp)
                ) {
                    val displayUrl = url
                        ?: if (serviceState.localIp != null) "http://${serviceState.localIp}:${serviceState.port}"
                        else "Sambungkan Wi-Fi atau aktifkan Hotspot"

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(2.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ALAMAT BROWSER",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                            )
                            Text(
                                text = displayUrl,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (serviceState.localIp != null) MaterialTheme.colorScheme.onBackground
                                else MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onRefreshNetwork,
                            modifier = Modifier.testTag("refresh_network_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Perbarui status jaringan lokal",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // PIN box display row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PinDigitBoxes(
                            pin = activePin,
                            revealed = showPin,
                            boxCount = activePin.length.coerceAtLeast(4),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { showPin = !showPin },
                            modifier = Modifier
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(2.dp))
                                .size(48.dp)
                                .testTag("toggle_pin_visibility_button")
                        ) {
                            Icon(
                                imageVector = if (showPin) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showPin) "Sembunyikan PIN" else "Tampilkan PIN",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        IconButton(
                            onClick = {
                                if (activePin.isNotBlank()) {
                                    copyToClipboard(context, "WatchNode PIN", activePin)
                                    onShowMessage("PIN disalin.")
                                }
                            },
                            modifier = Modifier
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(2.dp))
                                .size(48.dp)
                                .testTag("copy_pin_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Salin PIN",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FlatOutlineButton(
                            text = "Salin",
                            icon = Icons.Default.ContentCopy,
                            enabled = url != null,
                            onClick = {
                                url?.let {
                                    copyToClipboard(context, "WatchNode URL", it)
                                    onShowMessage("Link lokal disalin.")
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("copy_link_button")
                        )
                        FlatOutlineButton(
                            text = "Bagikan",
                            icon = Icons.Default.Share,
                            enabled = url != null,
                            onClick = {
                                url?.let { shareAccessLink(context, it, activePin) }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("share_link_button")
                        )
                        FlatOutlineButton(
                            text = "QR",
                            icon = Icons.Default.QrCode2,
                            enabled = url != null,
                            onClick = { showQr = true },
                            modifier = Modifier.testTag("show_qr_button")
                        )
                    }
                }

                // 02 // Tactical Camera Control Deck
                FlatPanel(
                    headerIndex = "02",
                    headerTitle = "Kontrol Kamera",
                    contentPadding = PaddingValues(0.dp)
                ) {
                    val detectOn = config?.detectionEnabled ?: serviceState.detectionEnabled
                    // Zero-gap 2x2 command grid
                    Row(modifier = Modifier.fillMaxWidth()) {
                        ConsoleKey(
                            label = "KAMERA",
                            value = serviceState.cameraFacing.label.uppercase(),
                            icon = Icons.Default.Cameraswitch,
                            active = false,
                            enabled = true,
                            onClick = onSwitchCamera,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("switch_camera_button")
                        )
                        VerticalDivider(modifier = Modifier.height(68.dp), thickness = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        ConsoleKey(
                            label = "SENTER",
                            value = if (serviceState.torchEnabled) "ON" else "OFF",
                            icon = if (serviceState.torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                            active = serviceState.torchEnabled,
                            enabled = isRunning && serviceState.hasTorch,
                            onClick = onToggleTorch,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toggle_torch_button")
                        )
                    }
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        ConsoleKey(
                            label = "DETEKSI WAJAH",
                            value = if (detectOn) "AKTIF" else "JEDA",
                            icon = Icons.Default.Face,
                            active = detectOn,
                            enabled = true,
                            onClick = onToggleDetection,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toggle_detection_button")
                        )
                        VerticalDivider(modifier = Modifier.height(68.dp), thickness = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        ConsoleKey(
                            label = "SNAPSHOT",
                            value = "MANUAL",
                            icon = Icons.Default.CameraAlt,
                            active = false,
                            enabled = isRunning,
                            onClick = onCaptureSnapshot,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("manual_snapshot_button")
                        )
                    }
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    val wlOn = config?.trustedWhitelistEnabled ?: serviceState.whitelistEnabled
                    val motionOnGrid = config?.motionDetectionEnabled ?: serviceState.motionEnabled
                    Row(modifier = Modifier.fillMaxWidth()) {
                        ConsoleKey(
                            label = "WHITELIST",
                            value = if (wlOn) "AKTIF" else "OFF",
                            icon = Icons.Default.VerifiedUser,
                            active = wlOn,
                            enabled = true,
                            onClick = onToggleWhitelist,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toggle_whitelist_button")
                        )
                        VerticalDivider(modifier = Modifier.height(68.dp), thickness = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        ConsoleKey(
                            label = "GERAKAN",
                            value = if (motionOnGrid) "AKTIF" else "OFF",
                            icon = Icons.Default.DirectionsRun,
                            active = motionOnGrid,
                            enabled = true,
                            onClick = onToggleMotion,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toggle_motion_button")
                        )
                    }
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "KUALITAS STREAM",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                        )
                        Spacer(Modifier.height(6.dp))
                        val currentPreset = config?.resolutionPreset ?: serviceState.resolutionPreset
                        SegmentedBar(
                            options = listOf("480p", "720p", "1080p"),
                            selectedIndex = ResolutionPreset.entries.indexOf(currentPreset).coerceAtLeast(0),
                            onSelect = { idx -> onSelectPreset(ResolutionPreset.entries[idx]) },
                            testTagPrefix = "preset_segment"
                        )
                    }
                }

                // Latest Alert Quick Jump
                if (serviceState.lastAlertTimestampMs > 0L) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.error, RoundedCornerShape(2.dp))
                            .clickable { onOpenHistory() }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "DETEKSI WAJAH TERAKHIR",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = "${Formatters.formatDateTime(serviceState.lastAlertTimestampMs)} • ${serviceState.lastAlertFaceCount} wajah",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        StatusTag(label = "BUKA", isAlert = true, filled = true)
                    }
                }
            }
        }

        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(modifier = Modifier.weight(1.2f)) { viewfinderAndPower() }
                Box(modifier = Modifier.weight(1f)) { accessAndControlDeck() }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                viewfinderAndPower()
                accessAndControlDeck()
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun ReadinessChip(label: String, ready: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = if (ready) Icons.Default.Check else Icons.Default.Close,
            contentDescription = null,
            tint = if (ready) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = if (ready) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.error
        )
    }
}

@Composable
private fun TelemetryCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1
        )
    }
}

@Composable
private fun ConsoleKey(
    label: String,
    value: String,
    icon: ImageVector,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (active && enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background
    val fg = when {
        !enabled -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.35f)
        active -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onBackground
    }

    Row(
        modifier = modifier
            .heightIn(min = 68.dp)
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg.copy(alpha = if (enabled) 0.72f else 0.5f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CameraPreviewSurface(
    onAttachPreview: (androidx.camera.core.Preview.SurfaceProvider?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
    }

    DisposableEffect(previewView) {
        onAttachPreview(previewView.surfaceProvider)
        onDispose {
            onAttachPreview(null)
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun shareAccessLink(context: Context, url: String, pin: String) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "Akses CCTV WatchNode (jaringan lokal): $url\nPIN: $pin")
    }
    context.startActivity(Intent.createChooser(shareIntent, "Bagikan Link CCTV"))
}
