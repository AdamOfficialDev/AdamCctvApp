package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.service.ServiceStatus
import com.example.ui.CctvViewModel
import com.example.ui.components.LiveBlinkDot
import com.example.ui.components.StatusTag
import com.example.ui.history.HistoryScreen
import com.example.ui.monitor.MonitorScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.WatchNodeTheme

private enum class WatchNodeTab(
    val route: String,
    val titleRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    MONITOR("monitor", R.string.nav_monitor, Icons.Filled.Videocam, Icons.Outlined.Videocam),
    HISTORY("history", R.string.nav_history, Icons.Filled.History, Icons.Outlined.History),
    SETTINGS("settings", R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WatchNodeTheme {
                WatchNodeApp()
            }
        }
    }
}

@Composable
fun WatchNodeApp(viewModel: CctvViewModel = viewModel()) {
    val context = LocalContext.current
    val serviceState by viewModel.serviceState.collectAsStateWithLifecycle()
    val config by viewModel.configState.collectAsStateWithLifecycle()
    val events by viewModel.events.collectAsStateWithLifecycle()
    val trustedFaces by viewModel.trustedFaces.collectAsStateWithLifecycle()
    val isEnrollingFace by viewModel.isEnrollingFace.collectAsStateWithLifecycle()
    val todayCount by viewModel.todayCount.collectAsStateWithLifecycle()
    val totalStorageBytes by viewModel.totalStorageBytes.collectAsStateWithLifecycle()
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(WatchNodeTab.MONITOR) }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val isRunning = serviceState.status == ServiceStatus.RUNNING
    val faceAlertNow = isRunning && serviceState.lastFaceCount > 0 && serviceState.detectionEnabled

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val camGranted = results[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        hasCameraPermission = camGranted
        if (camGranted) {
            viewModel.startCctv()
        } else {
            viewModel.showMessage("Izin kamera ditolak. Aktifkan izin kamera untuk memulai CCTV.")
        }
    }

    val requestPermissionsAndStart: () -> Unit = {
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.CAMERA)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (needed.isEmpty()) {
            hasCameraPermission = true
            viewModel.startCctv()
        } else {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    LaunchedEffect(feedback) {
        val msg = feedback ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearMessage()
    }

    BackHandler(enabled = currentTab != WatchNodeTab.MONITOR) {
        currentTab = WatchNodeTab.MONITOR
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .background(MaterialTheme.colorScheme.background)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LiveBlinkDot(isActive = isRunning, size = 10.dp)
                            Text(
                                text = "WATCHNODE",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 2.sp
                                ),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "// ${stringResource(currentTab.titleRes).uppercase()}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f)
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isRunning) {
                                Text(
                                    text = "${serviceState.connectedClients}C",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            StatusTag(
                                label = when {
                                    faceAlertNow -> "ALERT"
                                    isRunning -> "LIVE"
                                    serviceState.status == ServiceStatus.STARTING -> "INIT"
                                    serviceState.status == ServiceStatus.ERROR -> "ERR"
                                    else -> "IDLE"
                                },
                                isAlert = isRunning || serviceState.status == ServiceStatus.ERROR,
                                filled = isRunning
                            )
                        }
                    }
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = if (faceAlertNow) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
                    )
                }
            },
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = RoundedCornerShape(2.dp),
                        modifier = Modifier
                            .padding(12.dp)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(2.dp))
                    ) {
                        Text(
                            text = data.visuals.message.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    FlatBottomDock(
                        currentTab = currentTab,
                        historyBadgeCount = events.size,
                        onSelectTab = { currentTab = it }
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    FlatSideRail(
                        currentTab = currentTab,
                        historyBadgeCount = events.size,
                        onSelectTab = { currentTab = it }
                    )
                    VerticalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    when (currentTab) {
                        WatchNodeTab.MONITOR -> MonitorScreen(
                            serviceState = serviceState,
                            config = config,
                            todayCount = todayCount,
                            hasCameraPermission = hasCameraPermission,
                            onRequestPermissionsAndStart = requestPermissionsAndStart,
                            onStop = viewModel::stopCctv,
                            onRefreshNetwork = { viewModel.refreshOfflineTelemetry(config?.port) },
                            onAttachPreview = viewModel::attachPreview,
                            onSwitchCamera = viewModel::switchCamera,
                            onToggleTorch = viewModel::toggleTorch,
                            onToggleDetection = viewModel::toggleDetection,
                            onToggleWhitelist = viewModel::toggleWhitelist,
                            onToggleMotion = viewModel::toggleMotion,
                            onToggleSiren = viewModel::toggleSiren,
                            onCaptureSnapshot = viewModel::captureManualSnapshot,
                            onSelectPreset = viewModel::setResolutionPreset,
                            onOpenHistory = { currentTab = WatchNodeTab.HISTORY },
                            onShowMessage = viewModel::showMessage
                        )

                        WatchNodeTab.HISTORY -> HistoryScreen(
                            events = events,
                            totalStorageBytes = totalStorageBytes,
                            resolveFile = viewModel::resolveSnapshotFile,
                            onDeleteEvent = viewModel::deleteEvent,
                            onClearAll = viewModel::clearAllEvents,
                            onRunRetentionCleanup = viewModel::runManualRetentionCleanup
                        )

                        WatchNodeTab.SETTINGS -> SettingsScreen(
                            config = config,
                            trustedFaces = trustedFaces,
                            isEnrollingFace = isEnrollingFace,
                            isCameraRunning = isRunning,
                            totalStorageBytes = totalStorageBytes,
                            resolveFaceThumbnail = viewModel::resolveFaceThumbnail,
                            onToggleWhitelist = viewModel::toggleWhitelist,
                            onUpdateMatchThreshold = viewModel::updateFaceMatchThreshold,
                            onEnrollFaceFromUri = viewModel::enrollFaceFromUri,
                            onEnrollFaceFromLive = viewModel::enrollFaceFromLiveCamera,
                            onToggleTrustedFace = viewModel::toggleTrustedFace,
                            onDeleteTrustedFace = viewModel::deleteTrustedFace,
                            onToggleMotion = viewModel::toggleMotion,
                            onUpdateMotionSensitivity = viewModel::updateMotionSensitivity,
                            onUpdateZoneMask = viewModel::updateZoneMask,
                            onUpdateSchedule = viewModel::updateSchedule,
                            onToggleWatermark = viewModel::toggleWatermark,
                            onUpdatePin = viewModel::updatePin,
                            onRegeneratePin = viewModel::regenerateRandomPin,
                            onUpdatePort = viewModel::updatePort,
                            onUpdateCooldown = viewModel::updateCooldownSeconds,
                            onUpdateTargetFps = viewModel::updateTargetFps,
                            onUpdatePreset = viewModel::setResolutionPreset,
                            onUpdateAutoAudioWeb = viewModel::updateAutoAudioAlertWeb,
                            onPruneNow = viewModel::runManualRetentionCleanup,
                            onClearAll = viewModel::clearAllEvents
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FlatBottomDock(
    currentTab: WatchNodeTab,
    historyBadgeCount: Int,
    onSelectTab: (WatchNodeTab) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
    ) {
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
        Row(modifier = Modifier.fillMaxWidth()) {
            WatchNodeTab.entries.forEachIndexed { idx, tab ->
                val selected = currentTab == tab
                val label = stringResource(tab.titleRes).uppercase()
                val displayLabel = if (tab == WatchNodeTab.HISTORY && historyBadgeCount > 0) {
                    "$label ($historyBadgeCount)"
                } else {
                    label
                }
                if (idx > 0) {
                    VerticalDivider(
                        modifier = Modifier.height(64.dp),
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(64.dp)
                        .background(MaterialTheme.colorScheme.background)
                        .clickable { onSelectTab(tab) }
                        .testTag("nav_${tab.route}"),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Top solid indicator bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(
                                if (selected) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.background
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = label,
                            tint = if (selected) MaterialTheme.colorScheme.onBackground
                            else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = displayLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                letterSpacing = 0.8.sp
                            ),
                            color = if (selected) MaterialTheme.colorScheme.onBackground
                            else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FlatSideRail(
    currentTab: WatchNodeTab,
    historyBadgeCount: Int,
    onSelectTab: (WatchNodeTab) -> Unit
) {
    Column(
        modifier = Modifier
            .width(88.dp)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.background)
    ) {
        WatchNodeTab.entries.forEach { tab ->
            val selected = currentTab == tab
            val label = stringResource(tab.titleRes).uppercase()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 68.dp)
                    .clickable { onSelectTab(tab) }
                    .testTag("rail_${tab.route}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(68.dp)
                        .background(
                            if (selected) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.background
                        )
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = label,
                        tint = if (selected) MaterialTheme.colorScheme.onBackground
                        else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f),
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = if (tab == WatchNodeTab.HISTORY && historyBadgeCount > 0) "$historyBadgeCount LOG" else label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 9.sp
                        ),
                        color = if (selected) MaterialTheme.colorScheme.onBackground
                        else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f),
                        maxLines = 1
                    )
                }
            }
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
        }
    }
}
