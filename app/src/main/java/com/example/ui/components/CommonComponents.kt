package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.core.network.QrCodeGenerator
import com.example.data.local.DetectionEvent
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun FlatPanel(
    modifier: Modifier = Modifier,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    headerIndex: String? = null,
    headerTitle: String? = null,
    headerTrailing: (@Composable () -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .border(1.dp, borderColor, RoundedCornerShape(2.dp))
    ) {
        if (headerTitle != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (headerIndex != null) {
                        Text(
                            text = headerIndex,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Text(
                        text = headerTitle.uppercase(Locale.US),
                        style = MaterialTheme.typography.labelLarge.copy(
                            letterSpacing = 1.2.sp
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (headerTrailing != null) {
                    headerTrailing()
                }
            }
            HorizontalDivider(thickness = 1.dp, color = borderColor.copy(alpha = 0.35f))
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun SectionHeader(
    index: String,
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = index,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = title.uppercase(Locale.US),
                    style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.4.sp),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            trailing?.invoke()
        }
        Spacer(Modifier.height(6.dp))
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    }
}

@Composable
fun LiveBlinkDot(
    isActive: Boolean,
    size: Dp = 8.dp,
    modifier: Modifier = Modifier
) {
    val activeColor = MaterialTheme.colorScheme.error
    val idleColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.35f)
    if (!isActive) {
        Box(
            modifier = modifier
                .size(size)
                .background(idleColor)
        )
        return
    }
    val transition = rememberInfiniteTransition(label = "live_blink")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "live_dot_alpha"
    )
    Box(
        modifier = modifier
            .size(size)
            .background(activeColor.copy(alpha = alpha))
    )
}

@Composable
fun ViewfinderOverlay(
    color: Color,
    isAlert: Boolean = false,
    showCrosshair: Boolean = true,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val inset = 14.dp.toPx()
        val bracketLen = minOf(w, h) * 0.11f
        val stroke = if (isAlert) 3.dp.toPx() else 1.5.dp.toPx()

        // Top-left bracket
        drawLine(color, Offset(inset, inset), Offset(inset + bracketLen, inset), strokeWidth = stroke, cap = StrokeCap.Square)
        drawLine(color, Offset(inset, inset), Offset(inset, inset + bracketLen), strokeWidth = stroke, cap = StrokeCap.Square)

        // Top-right bracket
        drawLine(color, Offset(w - inset - bracketLen, inset), Offset(w - inset, inset), strokeWidth = stroke, cap = StrokeCap.Square)
        drawLine(color, Offset(w - inset, inset), Offset(w - inset, inset + bracketLen), strokeWidth = stroke, cap = StrokeCap.Square)

        // Bottom-left bracket
        drawLine(color, Offset(inset, h - inset - bracketLen), Offset(inset, h - inset), strokeWidth = stroke, cap = StrokeCap.Square)
        drawLine(color, Offset(inset, h - inset), Offset(inset + bracketLen, h - inset), strokeWidth = stroke, cap = StrokeCap.Square)

        // Bottom-right bracket
        drawLine(color, Offset(w - inset - bracketLen, h - inset), Offset(w - inset, h - inset), strokeWidth = stroke, cap = StrokeCap.Square)
        drawLine(color, Offset(w - inset, h - inset - bracketLen), Offset(w - inset, h - inset), strokeWidth = stroke, cap = StrokeCap.Square)

        if (showCrosshair) {
            val gridColor = color.copy(alpha = 0.22f)
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 8f), 0f)
            val cx = w / 2f
            val cy = h / 2f
            val cross = 10.dp.toPx()
            drawLine(gridColor, Offset(cx - cross, cy), Offset(cx + cross, cy), strokeWidth = 1.dp.toPx())
            drawLine(gridColor, Offset(cx, cy - cross), Offset(cx, cy + cross), strokeWidth = 1.dp.toPx())
            drawLine(gridColor, Offset(w / 3f, inset), Offset(w / 3f, h - inset), strokeWidth = 0.75.dp.toPx(), pathEffect = dash)
            drawLine(gridColor, Offset(w * 2f / 3f, inset), Offset(w * 2f / 3f, h - inset), strokeWidth = 0.75.dp.toPx(), pathEffect = dash)
        }
    }
}

@Composable
fun StatusTag(
    label: String,
    isAlert: Boolean = false,
    filled: Boolean = isAlert,
    modifier: Modifier = Modifier
) {
    val bg = when {
        filled && isAlert -> MaterialTheme.colorScheme.error
        filled -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.background
    }
    val fg = when {
        filled && isAlert -> MaterialTheme.colorScheme.onError
        filled -> MaterialTheme.colorScheme.onPrimary
        isAlert -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onBackground
    }
    val border = if (isAlert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline

    Box(
        modifier = modifier
            .background(bg, RoundedCornerShape(2.dp))
            .border(1.dp, border, RoundedCornerShape(2.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label.uppercase(Locale.US),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            ),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SegmentedBar(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    highlightAlert: Boolean = false,
    testTagPrefix: String? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(2.dp))
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            val bg = when {
                selected && highlightAlert -> MaterialTheme.colorScheme.error
                selected -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.background
            }
            val fg = when {
                selected && highlightAlert -> MaterialTheme.colorScheme.onError
                selected -> MaterialTheme.colorScheme.onPrimary
                else -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .background(bg)
                    .then(
                        if (idx > 0) Modifier.border(
                            width = 0.5.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                        ) else Modifier
                    )
                    .clickable { onSelect(idx) }
                    .let { m ->
                        if (testTagPrefix != null) m.testTag("${testTagPrefix}_$idx") else m
                    }
                    .padding(horizontal = 6.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label.uppercase(Locale.US),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun PinDigitBoxes(
    pin: String,
    revealed: Boolean,
    boxCount: Int = 6,
    modifier: Modifier = Modifier
) {
    val activeLen = pin.length.coerceAtLeast(boxCount)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        repeat(activeLen.coerceAtMost(6)) { index ->
            val hasDigit = index < pin.length
            val char = when {
                !hasDigit -> "-"
                revealed -> pin[index].toString()
                else -> "•"
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .background(MaterialTheme.colorScheme.background)
                    .border(
                        width = 1.dp,
                        color = if (hasDigit && revealed) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.outline.copy(alpha = if (hasDigit) 1f else 0.35f),
                        shape = RoundedCornerShape(2.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = char,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    ),
                    color = if (hasDigit) MaterialTheme.colorScheme.onBackground
                    else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.3f)
                )
            }
        }
    }
}

@Composable
fun FlatLevelMeter(
    fraction: Float,
    isAlert: Boolean = false,
    segments: Int = 10,
    modifier: Modifier = Modifier
) {
    val filledCount = (fraction.coerceIn(0f, 1f) * segments).toInt()
    val activeColor = if (isAlert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground
    val emptyColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.16f)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        repeat(segments) { idx ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(6.dp)
                    .background(if (idx < filledCount) activeColor else emptyColor)
            )
        }
    }
}

@Composable
fun FlatPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    isAlert: Boolean = false,
    enabled: Boolean = true
) {
    val containerColor = if (isAlert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val contentColor = if (isAlert) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary

    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(2.dp),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = MaterialTheme.colorScheme.background,
            disabledContentColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f)
        ),
        border = if (!enabled) BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)) else null,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier = modifier.heightIn(min = 50.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text.uppercase(Locale.US),
            style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun FlatOutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    active: Boolean = false,
    isAlert: Boolean = false,
    enabled: Boolean = true
) {
    val borderColor = if (isAlert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
    val bg = when {
        active && isAlert -> MaterialTheme.colorScheme.error
        active -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.background
    }
    val fg = when {
        active && isAlert -> MaterialTheme.colorScheme.onError
        active -> MaterialTheme.colorScheme.onPrimary
        isAlert -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onBackground
    }

    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(2.dp),
        border = BorderStroke(1.dp, if (enabled) borderColor else borderColor.copy(alpha = 0.35f)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = bg,
            contentColor = fg,
            disabledContainerColor = MaterialTheme.colorScheme.background,
            disabledContentColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.35f)
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(17.dp)
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text.uppercase(Locale.US),
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun QrCodeDialog(
    url: String,
    pin: String,
    onDismiss: () -> Unit
) {
    var qrBitmap by remember(url) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(url) {
        qrBitmap = withContext(Dispatchers.Default) {
            QrCodeGenerator.generateBitmap(content = url, sizePx = 512)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(2.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "AKSES QR LOKAL",
                        style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.2.sp),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("qr_dialog_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Tutup dialog QR",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val bmp = qrBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Kode QR akses CCTV lokal",
                            modifier = Modifier
                                .size(220.dp)
                                .border(2.dp, MaterialTheme.colorScheme.outline)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = url,
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(10.dp))
                    PinDigitBoxes(
                        pin = pin,
                        revealed = true,
                        boxCount = pin.length.coerceAtLeast(4),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(16.dp))
                    FlatOutlineButton(
                        text = "Tutup",
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
fun SnapshotPreviewDialog(
    event: DetectionEvent,
    file: File?,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var bitmap by remember(file?.absolutePath) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(file?.absolutePath) {
        bitmap = withContext(Dispatchers.IO) {
            if (file != null && file.exists()) {
                BitmapFactory.decodeFile(file.absolutePath)
            } else {
                null
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(2.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        val isMotion = event.triggerType == "MOTION_AUTO"
                        val isAlertEv = event.faceCount > 0 || isMotion
                        StatusTag(
                            label = when {
                                event.faceCount > 0 -> "${event.faceCount} ASING"
                                isMotion -> "GERAKAN"
                                else -> "MANUAL"
                            },
                            isAlert = isAlertEv,
                            filled = isAlertEv
                        )
                        Text(
                            text = "#${event.id.toString().padStart(4, '0')}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f)
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Tutup pratinjau",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = bitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Foto tangkapan kejadian CCTV",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                        ViewfinderOverlay(
                            color = if (event.faceCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground,
                            isAlert = false,
                            showCrosshair = false
                        )
                    } else {
                        Text(
                            text = "FILE GAMBAR TIDAK DITEMUKAN",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                        )
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MetaColumn("WAKTU", Formatters.formatDateTime(event.timestampMs))
                    MetaColumn("KAMERA", if (event.cameraFacing == "FRONT") "DEPAN" else "BELAKANG")
                    MetaColumn("UKURAN", Formatters.formatBytes(event.fileSizeBytes))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FlatOutlineButton(
                        text = "Hapus",
                        icon = Icons.Default.Delete,
                        isAlert = true,
                        onClick = onDelete,
                        modifier = Modifier.weight(1f)
                    )
                    FlatOutlineButton(
                        text = "Tutup",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MetaColumn(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
fun ThumbnailImage(
    file: File?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    var bitmap by remember(file?.absolutePath) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(file?.absolutePath) {
        bitmap = withContext(Dispatchers.IO) {
            if (file != null && file.exists()) {
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                BitmapFactory.decodeFile(file.absolutePath, opts)
            } else {
                null
            }
        }
    }

    val boxModifier = if (onClick != null) modifier.clickable(onClick = onClick) else modifier

    Box(
        modifier = boxModifier
            .background(MaterialTheme.colorScheme.background)
            .border(1.dp, MaterialTheme.colorScheme.outline),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        } else {
            Text(
                text = "NO IMG",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
fun ZoneGridSelector(
    mask: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val labels = listOf("TL", "TC", "TR", "ML", "MC", "MR", "BL", "BC", "BR")
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (row in 0..2) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (col in 0..2) {
                        val bit = row * 3 + col
                        val active = (mask and (1 shl bit)) != 0
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                                .background(
                                    if (active) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.background,
                                    RoundedCornerShape(2.dp)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (active) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(2.dp)
                                )
                                .clickable {
                                    val next = mask xor (1 shl bit)
                                    if (next != 0) onChange(next)
                                }
                                .testTag("zone_cell_$bit"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = labels[bit],
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (active) MaterialTheme.colorScheme.onError
                                else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FlatOutlineButton(
                text = "Semua",
                onClick = { onChange(0b111_111_111) },
                modifier = Modifier.weight(1f)
            )
            FlatOutlineButton(
                text = "Tengah",
                onClick = { onChange(1 shl 4) },
                modifier = Modifier.weight(1f)
            )
            FlatOutlineButton(
                text = "Bawah",
                onClick = { onChange(0b111_000_000) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

object Formatters {
    private val ID_LOCALE = Locale.forLanguageTag("id-ID")

    fun formatDateTime(timestampMs: Long): String {
        val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", ID_LOCALE)
        return sdf.format(Date(timestampMs))
    }

    fun formatTimeOnly(timestampMs: Long): String {
        val sdf = SimpleDateFormat("HH:mm:ss", ID_LOCALE)
        return sdf.format(Date(timestampMs))
    }

    fun formatDayHeader(timestampMs: Long): String {
        val target = Calendar.getInstance().apply { timeInMillis = timestampMs }
        val today = Calendar.getInstance()
        val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        return when {
            sameDay(target, today) -> "HARI INI"
            sameDay(target, yesterday) -> "KEMARIN"
            else -> SimpleDateFormat("dd MMM yyyy", ID_LOCALE).format(Date(timestampMs)).uppercase(ID_LOCALE)
        }
    }

    fun formatDuration(elapsedMs: Long): String {
        val totalSec = (elapsedMs / 1000L).coerceAtLeast(0L)
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }

    fun formatMinutesOfDay(minuteOfDay: Int): String {
        val safe = minuteOfDay.coerceIn(0, 1439)
        return String.format(Locale.US, "%02d:%02d", safe / 60, safe % 60)
    }

    private fun sameDay(a: Calendar, b: Calendar): Boolean =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

    fun formatBytes(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
            else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }
}
