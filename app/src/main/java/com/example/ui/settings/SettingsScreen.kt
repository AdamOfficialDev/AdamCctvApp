package com.example.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.config.MotionSensitivity
import com.example.core.config.ResolutionPreset
import com.example.core.config.ServerConfig
import com.example.data.local.TrustedFace
import com.example.ui.components.FlatOutlineButton
import com.example.ui.components.FlatPanel
import com.example.ui.components.FlatPrimaryButton
import com.example.ui.components.Formatters
import com.example.ui.components.PinDigitBoxes
import com.example.ui.components.SegmentedBar
import com.example.ui.components.StatusTag
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.io.File

@Composable
fun SettingsScreen(
    config: ServerConfig?,
    trustedFaces: List<TrustedFace>,
    isEnrollingFace: Boolean,
    isCameraRunning: Boolean,
    totalStorageBytes: Long,
    resolveFaceThumbnail: (String) -> File?,
    onToggleWhitelist: () -> Unit,
    onUpdateMatchThreshold: (Float) -> Unit,
    onEnrollFaceFromUri: (Uri, String) -> Unit,
    onEnrollFaceFromLive: (String) -> Unit,
    onToggleTrustedFace: (Long, Boolean) -> Unit,
    onDeleteTrustedFace: (Long) -> Unit,
    onToggleMotion: () -> Unit,
    onUpdateMotionSensitivity: (MotionSensitivity) -> Unit,
    onUpdateZoneMask: (Int) -> Unit,
    onUpdateSchedule: (Boolean, Int, Int) -> Unit,
    onToggleWatermark: () -> Unit,
    onUpdatePin: (String) -> Unit,
    onRegeneratePin: () -> Unit,
    onUpdatePort: (String) -> Unit,
    onUpdateCooldown: (Int) -> Unit,
    onUpdateTargetFps: (Int) -> Unit,
    onUpdatePreset: (ResolutionPreset) -> Unit,
    onUpdateAutoAudioWeb: (Boolean) -> Unit,
    onPruneNow: () -> Unit,
    onClearAll: () -> Unit
) {
    val context = LocalContext.current
    var pinInput by remember { mutableStateOf("") }
    var portInput by remember { mutableStateOf(ServerConfig.DEFAULT_PORT.toString()) }
    var showCurrentPin by remember { mutableStateOf(true) }
    var confirmClearAll by remember { mutableStateOf(false) }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            containerColor = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(2.dp),
            title = {
                Text(
                    text = "HAPUS SEMUA RIWAYAT?",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            },
            text = {
                Text(
                    text = "Seluruh foto snapshot dan catatan deteksi wajah di HP ini akan dihapus permanen.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            },
            confirmButton = {
                FlatPrimaryButton(
                    text = "Hapus Semua",
                    isAlert = true,
                    onClick = {
                        confirmClearAll = false
                        onClearAll()
                    }
                )
            },
            dismissButton = {
                FlatOutlineButton(
                    text = "Batal",
                    onClick = { confirmClearAll = false }
                )
            }
        )
    }

    LaunchedEffect(config?.port) {
        config?.port?.let { portInput = it.toString() }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = MaterialTheme.colorScheme.error,
        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
        focusedTextColor = MaterialTheme.colorScheme.onBackground,
        unfocusedTextColor = MaterialTheme.colorScheme.onBackground,
        cursorColor = MaterialTheme.colorScheme.error,
        focusedLabelColor = MaterialTheme.colorScheme.onBackground,
        unfocusedLabelColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
    )

    val fpsOptions = listOf(8, 12, 15, 20)
    val cooldownOptions = listOf(5, 10, 20, 30)
    val activePin = config?.activePin.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 00 // Trusted Face Whitelist
        TrustedFacesPanel(
            config = config,
            trustedFaces = trustedFaces,
            isEnrolling = isEnrollingFace,
            isCameraRunning = isCameraRunning,
            resolveFaceThumbnail = resolveFaceThumbnail,
            onToggleWhitelist = onToggleWhitelist,
            onUpdateMatchThreshold = onUpdateMatchThreshold,
            onEnrollFromUri = onEnrollFaceFromUri,
            onEnrollFromLive = onEnrollFaceFromLive,
            onToggleFace = onToggleTrustedFace,
            onDeleteFace = onDeleteTrustedFace
        )

        // 01 // Security / PIN Console
        FlatPanel(
            headerIndex = "01",
            headerTitle = "Keamanan Akses PIN",
            headerTrailing = {
                StatusTag(label = "4–6 DIGIT", isAlert = false, filled = false)
            },
            contentPadding = PaddingValues(12.dp)
        ) {
            Text(
                text = "PIN AKTIF SAAT INI",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PinDigitBoxes(
                    pin = activePin,
                    revealed = showCurrentPin,
                    boxCount = activePin.length.coerceAtLeast(4),
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { showCurrentPin = !showCurrentPin },
                    modifier = Modifier
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(2.dp))
                        .size(48.dp)
                ) {
                    Icon(
                        imageVector = if (showCurrentPin) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = if (showCurrentPin) "Sembunyikan PIN" else "Tampilkan PIN",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                IconButton(
                    onClick = {
                        if (activePin.isNotBlank()) {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("WatchNode PIN", activePin))
                        }
                    },
                    modifier = Modifier
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(2.dp))
                        .size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Salin PIN aktif",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = pinInput,
                onValueChange = { raw ->
                    pinInput = raw.filter { it.isDigit() }.take(ServerConfig.MAX_PIN_LENGTH)
                },
                label = { Text("Masukkan PIN Baru (4–6 angka)") },
                singleLine = true,
                shape = RoundedCornerShape(2.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                colors = fieldColors,
                textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_pin_input")
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlatPrimaryButton(
                    text = "Simpan PIN",
                    icon = Icons.Default.Save,
                    enabled = pinInput.length in ServerConfig.MIN_PIN_LENGTH..ServerConfig.MAX_PIN_LENGTH,
                    onClick = {
                        onUpdatePin(pinInput)
                        pinInput = ""
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_save_pin_button")
                )
                FlatOutlineButton(
                    text = "Acak",
                    icon = Icons.Default.Refresh,
                    onClick = onRegeneratePin,
                    modifier = Modifier.testTag("settings_random_pin_button")
                )
            }
        }

        // 02 // Server Port
        FlatPanel(
            headerIndex = "02",
            headerTitle = "Server Jaringan Lokal",
            headerTrailing = {
                StatusTag(label = "LAN ONLY", isAlert = false, filled = false)
            },
            contentPadding = PaddingValues(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = portInput,
                    onValueChange = { raw ->
                        portInput = raw.filter { it.isDigit() }.take(5)
                    },
                    label = { Text("Port HTTP (1024–65535)") },
                    singleLine = true,
                    shape = RoundedCornerShape(2.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = fieldColors,
                    textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_port_input")
                )
                FlatOutlineButton(
                    text = "Set",
                    icon = Icons.Default.Save,
                    onClick = { onUpdatePort(portInput) },
                    modifier = Modifier.testTag("settings_save_port_button")
                )
            }
        }

        // 03 // Camera & AI Face Detection Tuning
        FlatPanel(
            headerIndex = "03",
            headerTitle = "Kamera & Deteksi Wajah",
            contentPadding = PaddingValues(12.dp)
        ) {
            Text(
                text = "PRESET RESOLUSI STREAM",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
            )
            Spacer(Modifier.height(6.dp))
            SegmentedBar(
                options = listOf("480P", "720P", "1080P"),
                selectedIndex = ResolutionPreset.entries.indexOf(
                    config?.resolutionPreset ?: ResolutionPreset.MEDIUM_720P
                ).coerceAtLeast(0),
                onSelect = { idx -> onUpdatePreset(ResolutionPreset.entries[idx]) }
            )

            Spacer(Modifier.height(12.dp))
            Text(
                text = "TARGET FRAME RATE (FPS)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
            )
            Spacer(Modifier.height(6.dp))
            SegmentedBar(
                options = fpsOptions.map { "$it FPS" },
                selectedIndex = fpsOptions.indexOf(config?.targetFps ?: 12).coerceAtLeast(1),
                onSelect = { idx -> onUpdateTargetFps(fpsOptions[idx]) }
            )

            Spacer(Modifier.height(12.dp))
            Text(
                text = "JEDA AUTO-SNAPSHOT (COOLDOWN)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
            )
            Spacer(Modifier.height(6.dp))
            SegmentedBar(
                options = cooldownOptions.map { "${it}S" },
                selectedIndex = cooldownOptions.indexOf(config?.cooldownSeconds ?: 10).coerceAtLeast(1),
                onSelect = { idx -> onUpdateCooldown(cooldownOptions[idx]) },
                highlightAlert = true
            )

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(2.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Alarm Suara Otomatis Web",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Aktifkan bunyi peringatan default saat halaman web dibuka.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                    )
                }
                Switch(
                    checked = config?.autoAudioAlertWeb ?: false,
                    onCheckedChange = onUpdateAutoAudioWeb,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onError,
                        checkedTrackColor = MaterialTheme.colorScheme.error,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onBackground,
                        uncheckedTrackColor = MaterialTheme.colorScheme.background,
                        uncheckedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier.testTag("settings_web_audio_switch")
                )
            }
        }

        // 03B // Motion Detection, 3x3 ROI Zones, Watermark & Schedule
        MotionZoneAndSchedulePanel(
            config = config,
            onToggleMotion = onToggleMotion,
            onUpdateMotionSensitivity = onUpdateMotionSensitivity,
            onUpdateZoneMask = onUpdateZoneMask,
            onUpdateSchedule = onUpdateSchedule,
            onToggleWatermark = onToggleWatermark
        )

        // 04 // Storage & Retention Diagnostics
        FlatPanel(
            headerIndex = "04",
            headerTitle = "Retensi & Sistem",
            contentPadding = PaddingValues(0.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                DiagCell("TERPAKAI", Formatters.formatBytes(totalStorageBytes), Modifier.weight(1f))
                VerticalDivider(modifier = Modifier.height(54.dp), thickness = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                DiagCell("RETENSI", "${ServerConfig.DEFAULT_RETENTION_DAYS} HARI", Modifier.weight(1f))
                VerticalDivider(modifier = Modifier.height(54.dp), thickness = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                DiagCell("MIN SDK", "API 24", Modifier.weight(1f))
            }
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FlatOutlineButton(
                        text = "Bersihkan >7h",
                        onClick = onPruneNow,
                        modifier = Modifier.weight(1f)
                    )
                    FlatOutlineButton(
                        text = "Hapus Semua",
                        isAlert = true,
                        onClick = { confirmClearAll = true },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Battery / 24-7 Advisory Card
        FlatPanel(
            borderColor = MaterialTheme.colorScheme.error,
            headerIndex = "!",
            headerTitle = "Panduan Operasi 24/7",
            contentPadding = PaddingValues(12.dp)
        ) {
            Text(
                text = "Ubah mode baterai WatchNode ke Tidak Dibatasi agar layanan kamera tidak dihentikan oleh sistem saat layar mati lama. Gunakan link HTTP hanya pada jaringan Wi-Fi atau hotspot privat.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
            )
            Spacer(Modifier.height(10.dp))
            FlatOutlineButton(
                text = "Buka Info Aplikasi & Baterai",
                icon = Icons.Default.BatteryAlert,
                isAlert = true,
                onClick = {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null)
                    )
                    context.startActivity(intent)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_battery_settings_button")
            )
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun DiagCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}
