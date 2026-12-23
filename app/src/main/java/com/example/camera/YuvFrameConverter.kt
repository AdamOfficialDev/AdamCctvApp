package com.example.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.YuvImage
import androidx.camera.core.ImageProxy
import java.io.ByteArrayOutputStream

data class LabeledFaceBox(
    val rect: Rect,
    val label: String,
    val isTrusted: Boolean
)

object YuvFrameConverter {

    private const val ALERT_RED = 0xFFE53935.toInt()
    private const val CLEAN_WHITE = 0xFFF5F5F5.toInt()
    private const val CHARCOAL_BG = 0xFF121212.toInt()

    fun imageProxyToNv21(image: ImageProxy): ByteArray {
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val width = image.width
        val height = image.height
        val ySize = width * height
        val uvSize = ySize / 2
        val nv21 = ByteArray(ySize + uvSize)

        val yBuffer = yPlane.buffer
        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride
        var outPos = 0
        if (yPixelStride == 1 && yRowStride == width) {
            yBuffer.get(nv21, 0, ySize)
            outPos = ySize
        } else {
            val rowData = ByteArray(yRowStride)
            for (row in 0 until height) {
                val length = if (row == height - 1) {
                    minOf(yBuffer.remaining(), yRowStride)
                } else {
                    yRowStride
                }
                yBuffer.get(rowData, 0, length)
                var col = 0
                while (col < width) {
                    val idx = col * yPixelStride
                    nv21[outPos++] = if (idx < length) rowData[idx] else 0
                    col++
                }
            }
        }

        val uBuffer = uPlane.buffer
        val vBuffer = vPlane.buffer
        val uvRowStride = uPlane.rowStride
        val uvPixelStride = uPlane.pixelStride
        val halfHeight = height / 2
        val halfWidth = width / 2

        val uBytes = ByteArray(uBuffer.remaining()).also { uBuffer.get(it) }
        val vBytes = ByteArray(vBuffer.remaining()).also { vBuffer.get(it) }

        for (row in 0 until halfHeight) {
            val rowOffset = row * uvRowStride
            for (col in 0 until halfWidth) {
                val uvIndex = rowOffset + col * uvPixelStride
                val vVal = if (uvIndex < vBytes.size) vBytes[uvIndex] else 0
                val uVal = if (uvIndex < uBytes.size) uBytes[uvIndex] else 0
                nv21[outPos++] = vVal
                nv21[outPos++] = uVal
            }
        }
        return nv21
    }

    fun nv21ToUprightBitmap(
        nv21: ByteArray,
        width: Int,
        height: Int,
        rotationDegrees: Int,
        mirrorHorizontal: Boolean,
        quality: Int = 80
    ): Bitmap? {
        val rawStream = ByteArrayOutputStream()
        YuvImage(nv21, ImageFormat.NV21, width, height, null)
            .compressToJpeg(Rect(0, 0, width, height), quality.coerceIn(45, 95), rawStream)
        val rawBytes = rawStream.toByteArray()
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return null
        if (rotationDegrees == 0 && !mirrorHorizontal) return decoded

        val matrix = Matrix().apply {
            if (rotationDegrees != 0) postRotate(rotationDegrees.toFloat())
            if (mirrorHorizontal) postScale(-1f, 1f)
        }
        return try {
            val transformed = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (transformed !== decoded) decoded.recycle()
            transformed
        } catch (_: OutOfMemoryError) {
            decoded
        }
    }

    fun nv21ToRotatedJpeg(
        nv21: ByteArray,
        width: Int,
        height: Int,
        rotationDegrees: Int,
        mirrorHorizontal: Boolean,
        quality: Int,
        labeledBoxes: List<LabeledFaceBox> = emptyList(),
        watermarkText: String? = null
    ): ByteArray {
        val rawStream = ByteArrayOutputStream()
        YuvImage(nv21, ImageFormat.NV21, width, height, null)
            .compressToJpeg(Rect(0, 0, width, height), quality.coerceIn(45, 95), rawStream)
        val rawBytes = rawStream.toByteArray()

        if (rotationDegrees == 0 && !mirrorHorizontal && labeledBoxes.isEmpty() && watermarkText.isNullOrBlank()) {
            return rawBytes
        }

        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return rawBytes
        val matrix = Matrix().apply {
            if (rotationDegrees != 0) postRotate(rotationDegrees.toFloat())
            if (mirrorHorizontal) postScale(-1f, 1f)
        }

        val transformed = try {
            if (rotationDegrees != 0 || mirrorHorizontal) {
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            } else {
                decoded
            }
        } catch (_: OutOfMemoryError) {
            return rawBytes
        }

        val needsOverlay = labeledBoxes.isNotEmpty() || !watermarkText.isNullOrBlank()
        val finalBitmap = if (needsOverlay) {
            val mutable = transformed.copy(Bitmap.Config.ARGB_8888, true)
            val canvas = Canvas(mutable)
            if (labeledBoxes.isNotEmpty()) {
                drawLabeledBrackets(canvas, mutable.width, mutable.height, labeledBoxes)
            }
            if (!watermarkText.isNullOrBlank()) {
                drawWatermarkBar(canvas, mutable.width, mutable.height, watermarkText)
            }
            if (transformed !== decoded && transformed !== mutable) {
                transformed.recycle()
            }
            mutable
        } else {
            transformed
        }

        if (decoded !== finalBitmap) {
            decoded.recycle()
        }

        val out = ByteArrayOutputStream()
        finalBitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(45, 95), out)
        finalBitmap.recycle()
        return out.toByteArray()
    }

    private fun drawLabeledBrackets(
        canvas: Canvas,
        bmpW: Int,
        bmpH: Int,
        boxes: List<LabeledFaceBox>
    ) {
        val strokeWidth = (minOf(bmpW, bmpH) * 0.007f).coerceIn(3f, 7f)
        val textSize = (minOf(bmpW, bmpH) * 0.032f).coerceIn(14f, 26f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
            strokeCap = Paint.Cap.SQUARE
        }
        val tagBgPaint = Paint().apply { style = Paint.Style.FILL }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.textSize = textSize
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

        for (item in boxes) {
            val rect = item.rect
            val left = rect.left.coerceIn(0, bmpW - 1).toFloat()
            val top = rect.top.coerceIn(0, bmpH - 1).toFloat()
            val right = rect.right.coerceIn(0, bmpW - 1).toFloat()
            val bottom = rect.bottom.coerceIn(0, bmpH - 1).toFloat()
            val w = right - left
            val h = bottom - top
            if (w <= 6f || h <= 6f) continue
            val len = minOf(w, h) * 0.28f

            val frameColor = if (item.isTrusted) CLEAN_WHITE else ALERT_RED
            paint.color = frameColor

            canvas.drawLine(left, top, left + len, top, paint)
            canvas.drawLine(left, top, left, top + len, paint)
            canvas.drawLine(right - len, top, right, top, paint)
            canvas.drawLine(right, top, right, top + len, paint)
            canvas.drawLine(left, bottom - len, left, bottom, paint)
            canvas.drawLine(left, bottom, left + len, bottom, paint)
            canvas.drawLine(right - len, bottom, right, bottom, paint)
            canvas.drawLine(right, bottom - len, right, bottom, paint)

            val padX = 8f
            val padY = 5f
            val tw = textPaint.measureText(item.label)
            val th = textSize
            val labelTop = (top - th - padY * 2f).coerceAtLeast(0f)
            tagBgPaint.color = if (item.isTrusted) CHARCOAL_BG else ALERT_RED
            textPaint.color = CLEAN_WHITE
            canvas.drawRect(left, labelTop, (left + tw + padX * 2f).coerceAtMost(bmpW.toFloat()), labelTop + th + padY * 2f, tagBgPaint)
            canvas.drawText(item.label, left + padX, labelTop + th + padY * 0.6f, textPaint)
        }
    }

    private fun drawWatermarkBar(canvas: Canvas, bmpW: Int, bmpH: Int, text: String) {
        val textSize = (minOf(bmpW, bmpH) * 0.025f).coerceIn(12f, 20f)
        val padH = textSize * 0.55f
        val barH = textSize + padH * 2f
        val bgPaint = Paint().apply {
            color = 0xCC121212.toInt()
            style = Paint.Style.FILL
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = CLEAN_WHITE
            this.textSize = textSize
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawRect(0f, bmpH - barH, bmpW.toFloat(), bmpH.toFloat(), bgPaint)
        canvas.drawText(text, padH, bmpH - padH * 1.15f, textPaint)
    }
}
