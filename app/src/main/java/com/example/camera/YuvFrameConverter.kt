package com.example.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.YuvImage
import androidx.camera.core.ImageProxy
import java.io.ByteArrayOutputStream

object YuvFrameConverter {

    private const val ALERT_RED = 0xFFE53935.toInt()

    fun imageProxyToNv21(image: ImageProxy): ByteArray {
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val width = image.width
        val height = image.height
        val ySize = width * height
        val uvSize = ySize / 2
        val nv21 = ByteArray(ySize + uvSize)

        // Copy Y plane row-by-row to respect rowStride and pixelStride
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

        // Interleave V and U planes into NV21 format (VU)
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

    fun nv21ToRotatedJpeg(
        nv21: ByteArray,
        width: Int,
        height: Int,
        rotationDegrees: Int,
        mirrorHorizontal: Boolean,
        quality: Int,
        faceBoxes: List<Rect> = emptyList()
    ): ByteArray {
        val rawStream = ByteArrayOutputStream()
        YuvImage(nv21, ImageFormat.NV21, width, height, null)
            .compressToJpeg(Rect(0, 0, width, height), quality.coerceIn(45, 95), rawStream)
        val rawBytes = rawStream.toByteArray()

        if (rotationDegrees == 0 && !mirrorHorizontal && faceBoxes.isEmpty()) {
            return rawBytes
        }

        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return rawBytes
        val matrix = Matrix().apply {
            if (rotationDegrees != 0) {
                postRotate(rotationDegrees.toFloat())
            }
            if (mirrorHorizontal) {
                postScale(-1f, 1f)
            }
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

        val finalBitmap = if (faceBoxes.isNotEmpty()) {
            val mutable = transformed.copy(Bitmap.Config.ARGB_8888, true)
            drawAlertBrackets(mutable, faceBoxes)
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

    private fun drawAlertBrackets(bitmap: Bitmap, boxes: List<Rect>) {
        val canvas = Canvas(bitmap)
        val strokeWidth = (minOf(bitmap.width, bitmap.height) * 0.008f).coerceIn(3f, 8f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ALERT_RED
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
            strokeCap = Paint.Cap.SQUARE
        }
        for (rect in boxes) {
            val left = rect.left.coerceIn(0, bitmap.width - 1).toFloat()
            val top = rect.top.coerceIn(0, bitmap.height - 1).toFloat()
            val right = rect.right.coerceIn(0, bitmap.width - 1).toFloat()
            val bottom = rect.bottom.coerceIn(0, bitmap.height - 1).toFloat()
            val w = right - left
            val h = bottom - top
            if (w <= 4f || h <= 4f) continue
            val len = minOf(w, h) * 0.28f

            // Top-left
            canvas.drawLine(left, top, left + len, top, paint)
            canvas.drawLine(left, top, left, top + len, paint)
            // Top-right
            canvas.drawLine(right - len, top, right, top, paint)
            canvas.drawLine(right, top, right, top + len, paint)
            // Bottom-left
            canvas.drawLine(left, bottom - len, left, bottom, paint)
            canvas.drawLine(left, bottom, left + len, bottom, paint)
            // Bottom-right
            canvas.drawLine(right - len, bottom, right, bottom, paint)
            canvas.drawLine(right, bottom - len, right, bottom, paint)
        }
    }
}
