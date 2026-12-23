package com.example.camera

import com.example.core.config.MotionSensitivity
import com.example.core.config.ServerConfig
import kotlin.math.abs

data class MotionResult(
    val percent: Int,
    val triggered: Boolean
)

class MotionDetector {

    private var prevGrid: IntArray? = null

    fun reset() {
        prevGrid = null
    }

    fun analyzeNv21(
        nv21: ByteArray,
        width: Int,
        height: Int,
        rotationDegrees: Int,
        zoneMask: Int,
        sensitivity: MotionSensitivity
    ): MotionResult {
        if (width <= 0 || height <= 0 || nv21.size < width * height) {
            return MotionResult(0, false)
        }
        val curr = IntArray(GRID_W * GRID_H)
        val stepX = (width / GRID_W).coerceAtLeast(1)
        val stepY = (height / GRID_H).coerceAtLeast(1)

        var idx = 0
        for (gy in 0 until GRID_H) {
            val y = (gy * stepY).coerceAtMost(height - 1)
            val rowOff = y * width
            for (gx in 0 until GRID_W) {
                val x = (gx * stepX).coerceAtMost(width - 1)
                curr[idx++] = nv21[rowOff + x].toInt() and 0xFF
            }
        }

        val previous = prevGrid
        prevGrid = curr
        if (previous == null) {
            return MotionResult(0, false)
        }

        val safeMask = (zoneMask and ServerConfig.ALL_ZONES_MASK).let {
            if (it == 0) ServerConfig.ALL_ZONES_MASK else it
        }

        var checked = 0
        var changed = 0
        for (gy in 0 until GRID_H) {
            for (gx in 0 until GRID_W) {
                // Map raw grid coordinate to upright 3x3 zone cell
                val (ux, uy) = when (rotationDegrees) {
                    90 -> (GRID_H - 1 - gy).toFloat() / GRID_H to gx.toFloat() / GRID_W
                    180 -> (GRID_W - 1 - gx).toFloat() / GRID_W to (GRID_H - 1 - gy).toFloat() / GRID_H
                    270 -> gy.toFloat() / GRID_H to (GRID_W - 1 - gx).toFloat() / GRID_W
                    else -> gx.toFloat() / GRID_W to gy.toFloat() / GRID_H
                }
                val zoneCol = (ux * 3f).toInt().coerceIn(0, 2)
                val zoneRow = (uy * 3f).toInt().coerceIn(0, 2)
                val bit = 1 shl (zoneRow * 3 + zoneCol)
                if ((safeMask and bit) == 0) continue

                val i = gy * GRID_W + gx
                checked++
                if (abs(curr[i] - previous[i]) > PIXEL_DIFF_THRESHOLD) {
                    changed++
                }
            }
        }

        val pct = if (checked > 0) ((changed * 100) / checked).coerceIn(0, 100) else 0
        return MotionResult(
            percent = pct,
            triggered = pct >= sensitivity.thresholdPct
        )
    }

    companion object {
        private const val GRID_W = 48
        private const val GRID_H = 36
        private const val PIXEL_DIFF_THRESHOLD = 28
    }
}
