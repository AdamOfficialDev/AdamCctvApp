package com.example.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Face
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.config.MotionSensitivity
import com.example.core.config.ServerConfig
import com.example.data.local.TrustedFace
import com.example.ui.components.FlatOutlineButton
import com.example.ui.components.FlatPanel
import com.example.ui.components.FlatPrimaryButton
import com.example.ui.components.Formatters
import com.example.ui.components.SegmentedBar
import com.example.ui.components.StatusTag
import com.example.ui.components.ThumbnailImage
import com.example.ui.components.ZoneGridSelector
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.io.File
import kotlin.math.abs

@Composable
fun TrustedFacesPanel(
    config: ServerConfig?,
    trustedFaces: List<TrustedFace>,
    isEnrolling: Boolean,
    isCameraRunning: Boolean,
    resolveFaceThumbnail: (String) -> File?,
    onToggleWhitelist: () -> Unit,
    onUpdateMatchThreshold: (Float) -> Unit,
    onEnrollFromUri: (Uri, String) -> Unit,
    onEnrollFromLive: (String) -> Unit,
    onToggleFace: (Long, Boolean) -> Unit,
    onDeleteFace: (Long) -> Unit
) {
    var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var showLiveNameDialog by remember { mutableStateOf(false) }
    var faceNameInput by remember { mutableStateOf("Pemilik") }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            faceNameInput = "Pemilik"
            pendingPhotoUri = uri
        }
    }

    if (pendingPhotoUri != null || showLiveNameDialog) {
        val isLive = showLiveNameDialog
        AlertDialog(
            onDismissRequest = {
                pendingPhotoUri = null
                showLiveNameDialog = false
            },
            containerColor = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(2.dp),
            title = {
                Text(
                    text = if (isLive) "DAFTAR DARI KAMERA LIVE" else "NAMA WAJAH TERDAFTAR",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isLive) {
                            "Pastikan wajah Anda menghadap depan ke kamera aktif dengan cahaya cukup."
                        } else {
                            "Beri nama untuk wajah yang akan diabaikan dari peringatan otomatis."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f)
                    )
                    OutlinedTextField(
                        value = faceNameInput,
                        onValueChange = { faceNameInput = it.take(32) },
                        label = { Text("Nama (mis. Adam)") },
                        singleLine = true,
                        shape = RoundedCornerShape(2.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.error,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                            focusedTextColor = MaterialTheme.colorScheme.onBackground,
                            unfocusedTextColor = MaterialTheme.colorScheme.onBackground,
                            cursorColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("enroll_face_name_input")
                    )
                }
            },
            confirmButton = {
                FlatPrimaryButton(
                    text = "Daftarkan",
                    enabled = faceNameInput.isNotBlank() && !isEnrolling,
                    onClick = {
                        val name = faceNameInput.trim()
                        val uri = pendingPhotoUri
                        pendingPhotoUri = null
                        showLiveNameDialog = false
                        if (isLive) {
                            onEnrollFromLive(name)
                        } else if (uri != null) {
                            onEnrollFromUri(uri, name)
                        }
                    },
                    modifier = Modifier.testTag("confirm_enroll_face_button")
                )
            },
            dismissButton = {
                FlatOutlineButton(
                    text = "Batal",
                    onClick = {
                        pendingPhotoUri = null
                        showLiveNameDialog = false
                    }
                )
            }
        )
    }

    val whitelistOn = config?.trustedWhitelistEnabled ?: true
    val thresholdOptions = listOf(0.72f, 0.78f, 0.86f)
    val currentThreshold = config?.faceMatchThreshold ?: ServerConfig.DEFAULT_FACE_MATCH_THRESHOLD
    val selectedThresholdIdx = thresholdOptions.indices.minByOrNull { abs(thresholdOptions[it] - currentThreshold) } ?: 1

    FlatPanel(
        headerIndex = "00",
        headerTitle = "Whitelist Wajah Dikenal",
        headerTrailing = {
            StatusTag(
                label = "${trustedFaces.count { it.enabled }} AKTIF",
                isAlert = !whitelistOn,
                filled = whitelistOn && trustedFaces.any { it.enabled }
            )
        },
        contentPadding = PaddingValues(12.dp)
    ) {
        Text(
            text = "Wajah yang didaftarkan tidak akan memicu alarm atau snapshot otomatis. Pencocokan dilakukan lokal di perangkat (terbaik saat menghadap depan & cahaya cukup; tambah 2–3 sudut wajah untuk hasil lebih stabil).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f)
        )
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(2.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Abaikan Wajah Dikenal",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (whitelistOn) "Hanya wajah asing yang memicu alert" else "Semua wajah memicu alert",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                )
            }
            Switch(
                checked = whitelistOn,
                onCheckedChange = { onToggleWhitelist() },
                colors = watchNodeSwitchColors(),
                modifier = Modifier.testTag("whitelist_enabled_switch")
            )
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = "TINGKAT KECOCOKAN (THRESHOLD)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
        )
        Spacer(Modifier.height(6.dp))
        SegmentedBar(
            options = listOf("LONGGAR 72%", "STANDAR 78%", "KETAT 86%"),
            selectedIndex = selectedThresholdIdx,
            onSelect = { idx -> onUpdateMatchThreshold(thresholdOptions[idx]) },
            testTagPrefix = "face_threshold"
        )

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FlatPrimaryButton(
                text = if (isEnrolling) "Memproses..." else "Pilih Foto",
                icon = Icons.Default.AddAPhoto,
                enabled = !isEnrolling,
                onClick = {
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("enroll_face_gallery_button")
            )
            FlatOutlineButton(
                text = "Kamera Live",
                icon = Icons.Default.CameraAlt,
                enabled = isCameraRunning && !isEnrolling,
                onClick = {
                    faceNameInput = "Pemilik"
                    showLiveNameDialog = true
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("enroll_face_live_button")
            )
        }

        if (isEnrolling) {
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = "MENGEKSTRAK FITUR WAJAH...",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        if (trustedFaces.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(2.dp))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Face,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "BELUM ADA WAJAH TERDAFTAR",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                trustedFaces.forEach { face ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (face.enabled) MaterialTheme.colorScheme.outline
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                                RoundedCornerShape(2.dp)
                            )
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ThumbnailImage(
                            file = resolveFaceThumbnail(face.thumbnailFileName),
                            contentDescription = "Foto wajah ${face.name}",
                            modifier = Modifier.size(52.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = face.name,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (face.enabled) "DIABAIKAN SAAT TERDETEKSI" else "NONAKTIF",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp
                                ),
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                            )
                        }
                        Switch(
                            checked = face.enabled,
                            onCheckedChange = { onToggleFace(face.id, it) },
                            colors = watchNodeSwitchColors(),
                            modifier = Modifier.testTag("face_toggle_${face.id}")
                        )
                        IconButton(
                            onClick = { onDeleteFace(face.id) },
                            modifier = Modifier.testTag("face_delete_${face.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Hapus ${face.name}",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MotionZoneAndSchedulePanel(
    config: ServerConfig?,
    onToggleMotion: () -> Unit,
    onUpdateMotionSensitivity: (MotionSensitivity) -> Unit,
    onUpdateZoneMask: (Int) -> Unit,
    onUpdateSchedule: (Boolean, Int, Int) -> Unit,
    onToggleWatermark: () -> Unit
) {
    val motionOn = config?.motionDetectionEnabled ?: false
    val watermarkOn = config?.watermarkEnabled ?: true
    val scheduleOn = config?.scheduleEnabled ?: false
    val zoneMask = config?.zoneMask ?: ServerConfig.ALL_ZONES_MASK
    var startMin by remember(config?.scheduleStartMinute) {
        mutableIntStateOf(config?.scheduleStartMinute ?: (22 * 60))
    }
    var endMin by remember(config?.scheduleEndMinute) {
        mutableIntStateOf(config?.scheduleEndMinute ?: (6 * 60))
    }

    FlatPanel(
        headerIndex = "03B",
        headerTitle = "Sensor Gerakan, Zona ROI & Jadwal",
        headerTrailing = {
            StatusTag(
                label = if (motionOn) "GERAK ON" else "GERAK OFF",
                isAlert = motionOn,
                filled = motionOn
            )
        },
        contentPadding = PaddingValues(12.dp)
    ) {
        // Motion toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(2.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Deteksi Gerakan (Y-Plane)",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Simpan foto & kirim alert saat ada perubahan area aktif.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                )
            }
            Switch(
                checked = motionOn,
                onCheckedChange = { onToggleMotion() },
                colors = watchNodeSwitchColors(),
                modifier = Modifier.testTag("settings_motion_switch")
            )
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = "SENSITIVITAS GERAKAN",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
        )
        Spacer(Modifier.height(6.dp))
        SegmentedBar(
            options = MotionSensitivity.entries.map { it.label.uppercase() },
            selectedIndex = MotionSensitivity.entries.indexOf(
                config?.motionSensitivity ?: MotionSensitivity.MEDIUM
            ).coerceAtLeast(0),
            onSelect = { idx -> onUpdateMotionSensitivity(MotionSensitivity.entries[idx]) },
            testTagPrefix = "motion_sens"
        )

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ZONA AKTIF ROI 3×3",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
            )
            Text(
                text = "${Integer.bitCount(zoneMask)}/9 AKTIF",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.error
            )
        }
        Spacer(Modifier.height(6.dp))
        ZoneGridSelector(
            mask = zoneMask,
            onChange = onUpdateZoneMask
        )

        Spacer(Modifier.height(14.dp))
        // Watermark HUD toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(2.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Watermark HUD Timestamp",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Cetak waktu, kamera, dan status ARMED di live stream & snapshot.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                )
            }
            Switch(
                checked = watermarkOn,
                onCheckedChange = { onToggleWatermark() },
                colors = watchNodeSwitchColors(),
                modifier = Modifier.testTag("settings_watermark_switch")
            )
        }

        Spacer(Modifier.height(14.dp))
        // Armed Schedule (Night Guard)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(2.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Jadwal Penjagaan (Night Guard)",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (scheduleOn) {
                        "Alert aktif ${Formatters.formatMinutesOfDay(startMin)} – ${Formatters.formatMinutesOfDay(endMin)}"
                    } else {
                        "Alert aktif 24 jam penuh"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                )
            }
            Switch(
                checked = scheduleOn,
                onCheckedChange = { onUpdateSchedule(it, startMin, endMin) },
                colors = watchNodeSwitchColors(),
                modifier = Modifier.testTag("settings_schedule_switch")
            )
        }

        if (scheduleOn) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FlatOutlineButton(
                    text = "22–06",
                    active = startMin == 22 * 60 && endMin == 6 * 60,
                    onClick = {
                        startMin = 22 * 60; endMin = 6 * 60
                        onUpdateSchedule(true, startMin, endMin)
                    },
                    modifier = Modifier.weight(1f)
                )
                FlatOutlineButton(
                    text = "20–07",
                    active = startMin == 20 * 60 && endMin == 7 * 60,
                    onClick = {
                        startMin = 20 * 60; endMin = 7 * 60
                        onUpdateSchedule(true, startMin, endMin)
                    },
                    modifier = Modifier.weight(1f)
                )
                FlatOutlineButton(
                    text = "08–17",
                    active = startMin == 8 * 60 && endMin == 17 * 60,
                    onClick = {
                        startMin = 8 * 60; endMin = 17 * 60
                        onUpdateSchedule(true, startMin, endMin)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FlatOutlineButton(
                    text = "Mulai +1j",
                    onClick = {
                        startMin = (startMin + 60) % 1440
                        onUpdateSchedule(true, startMin, endMin)
                    },
                    modifier = Modifier.weight(1f)
                )
                FlatOutlineButton(
                    text = "Selesai +1j",
                    onClick = {
                        endMin = (endMin + 60) % 1440
                        onUpdateSchedule(true, startMin, endMin)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun watchNodeSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = MaterialTheme.colorScheme.onError,
    checkedTrackColor = MaterialTheme.colorScheme.error,
    uncheckedThumbColor = MaterialTheme.colorScheme.onBackground,
    uncheckedTrackColor = MaterialTheme.colorScheme.background,
    uncheckedBorderColor = MaterialTheme.colorScheme.outline
)
