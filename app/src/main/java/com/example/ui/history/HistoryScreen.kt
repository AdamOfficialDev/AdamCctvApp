package com.example.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Face
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.local.DetectionEvent
import com.example.ui.components.FlatLevelMeter
import com.example.ui.components.FlatOutlineButton
import com.example.ui.components.FlatPanel
import com.example.ui.components.FlatPrimaryButton
import com.example.ui.components.Formatters
import com.example.ui.components.SectionHeader
import com.example.ui.components.SegmentedBar
import com.example.ui.components.SnapshotPreviewDialog
import com.example.ui.components.StatusTag
import com.example.ui.components.ThumbnailImage
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.io.File

private enum class HistoryFilter {
    ALL, FACE, MOTION, MANUAL
}

@Composable
fun HistoryScreen(
    events: List<DetectionEvent>,
    totalStorageBytes: Long,
    resolveFile: (String) -> File?,
    onDeleteEvent: (Long) -> Unit,
    onClearAll: () -> Unit,
    onRunRetentionCleanup: () -> Unit
) {
    var activeFilter by remember { mutableStateOf(HistoryFilter.ALL) }
    var selectedEvent by remember { mutableStateOf<DetectionEvent?>(null) }
    var confirmClearAll by remember { mutableStateOf(false) }

    val faceEventsCount = remember(events) { events.count { it.faceCount > 0 } }
    val motionEventsCount = remember(events) { events.count { it.triggerType == "MOTION_AUTO" } }
    val manualEventsCount = remember(events) { events.count { it.faceCount == 0 && it.triggerType != "MOTION_AUTO" } }

    val filteredEvents = remember(events, activeFilter) {
        when (activeFilter) {
            HistoryFilter.ALL -> events
            HistoryFilter.FACE -> events.filter { it.faceCount > 0 }
            HistoryFilter.MOTION -> events.filter { it.triggerType == "MOTION_AUTO" }
            HistoryFilter.MANUAL -> events.filter { it.faceCount == 0 && it.triggerType != "MOTION_AUTO" }
        }
    }

    val groupedByDay = remember(filteredEvents) {
        filteredEvents.groupBy { Formatters.formatDayHeader(it.timestampMs) }
    }

    selectedEvent?.let { ev ->
        SnapshotPreviewDialog(
            event = ev,
            file = resolveFile(ev.imageFileName),
            onDelete = {
                onDeleteEvent(ev.id)
                selectedEvent = null
            },
            onDismiss = { selectedEvent = null }
        )
    }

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 14.dp)
    ) {
        Spacer(Modifier.height(12.dp))

        // KPI Summary Matrix Panel
        FlatPanel(
            headerIndex = "LOG",
            headerTitle = "Arsip Snapshot",
            headerTrailing = {
                StatusTag(label = "RETENSI 7H", isAlert = false, filled = false)
            },
            contentPadding = PaddingValues(0.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                KpiCell("TOTAL", "${events.size}", isAlert = false, Modifier.weight(1f))
                VerticalDivider(modifier = Modifier.height(58.dp), thickness = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                KpiCell("ASING", "$faceEventsCount", isAlert = faceEventsCount > 0, Modifier.weight(1f))
                VerticalDivider(modifier = Modifier.height(58.dp), thickness = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                KpiCell("GERAK", "$motionEventsCount", isAlert = motionEventsCount > 0, Modifier.weight(1f))
                VerticalDivider(modifier = Modifier.height(58.dp), thickness = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                KpiCell("SIZE", Formatters.formatBytes(totalStorageBytes), isAlert = false, Modifier.weight(1.2f))
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val storageFraction = (totalStorageBytes.toFloat() / (100f * 1024f * 1024f)).coerceIn(0.03f, 1f)
                FlatLevelMeter(
                    fraction = if (totalStorageBytes > 0L) storageFraction else 0f,
                    isAlert = totalStorageBytes > 80L * 1024L * 1024L,
                    segments = 14
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FlatOutlineButton(
                        text = "Bersihkan >7h",
                        icon = Icons.Default.CleaningServices,
                        onClick = onRunRetentionCleanup,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("prune_retention_button")
                    )
                    FlatOutlineButton(
                        text = "Hapus Semua",
                        icon = Icons.Default.DeleteForever,
                        isAlert = true,
                        enabled = events.isNotEmpty(),
                        onClick = { confirmClearAll = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("clear_all_history_button")
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Flush Segmented Filter with Live Counts
        SegmentedBar(
            options = listOf(
                "SEMUA (${events.size})",
                "ASING ($faceEventsCount)",
                "GERAK ($motionEventsCount)",
                "MANUAL ($manualEventsCount)"
            ),
            selectedIndex = activeFilter.ordinal,
            onSelect = { idx -> activeFilter = HistoryFilter.entries[idx] },
            highlightAlert = activeFilter == HistoryFilter.FACE || activeFilter == HistoryFilter.MOTION,
            testTagPrefix = "history_filter"
        )

        Spacer(Modifier.height(12.dp))

        if (filteredEvents.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(2.dp))
                    .padding(28.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Face,
                        contentDescription = "Tidak ada data riwayat",
                        tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                        modifier = Modifier.size(38.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "BELUM ADA SNAPSHOT",
                        style = MaterialTheme.typography.titleMedium.copy(letterSpacing = 1.2.sp),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Tangkapan wajah otomatis dan snapshot manual akan tercatat kronologis di sini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                groupedByDay.forEach { (dayLabel, dayEvents) ->
                    item(key = "header_$dayLabel") {
                        SectionHeader(
                            index = "//",
                            title = "$dayLabel  (${dayEvents.size})",
                            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                        )
                    }
                    items(dayEvents, key = { it.id }) { event ->
                        val isFace = event.faceCount > 0
                        val isMotion = event.triggerType == "MOTION_AUTO"
                        val isAlertEv = isFace || isMotion
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = 1.dp,
                                    color = if (isAlertEv) MaterialTheme.colorScheme.error.copy(alpha = 0.75f)
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(2.dp)
                                )
                                .clickable { selectedEvent = event }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.size(84.dp)) {
                                ThumbnailImage(
                                    file = resolveFile(event.imageFileName),
                                    contentDescription = "Thumbnail snapshot ${event.imageFileName}",
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .background(
                                            if (isAlertEv) MaterialTheme.colorScheme.error
                                            else MaterialTheme.colorScheme.background
                                        )
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "#${event.id.toString().padStart(3, '0')}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 9.sp
                                        ),
                                        color = if (isAlertEv) MaterialTheme.colorScheme.onError
                                        else MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusTag(
                                        label = when {
                                            isFace -> "${event.faceCount} ASING"
                                            isMotion -> "GERAKAN"
                                            else -> "MANUAL"
                                        },
                                        isAlert = isAlertEv,
                                        filled = isAlertEv
                                    )
                                    Text(
                                        text = if (event.cameraFacing == "FRONT") "DEPAN" else "BELAKANG",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                                    )
                                }
                                Text(
                                    text = Formatters.formatTimeOnly(event.timestampMs),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${Formatters.formatBytes(event.fileSizeBytes)}  •  ${
                                        when (event.triggerType) {
                                            "MANUAL_WEB" -> "WEB"
                                            "MANUAL_PHONE" -> "HP"
                                            "MOTION_AUTO" -> "SENSOR GERAK"
                                            else -> "AI AUTO"
                                        }
                                    }",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                                )
                            }
                            IconButton(
                                onClick = { onDeleteEvent(event.id) },
                                modifier = Modifier.testTag("delete_event_${event.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Hapus snapshot",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiCell(
    label: String,
    value: String,
    isAlert: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            ),
            color = if (isAlert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground,
            maxLines = 1
        )
    }
}
