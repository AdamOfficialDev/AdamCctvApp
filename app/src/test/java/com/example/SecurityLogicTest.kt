package com.example

import com.example.camera.FaceDescriptorEngine
import com.example.camera.MotionDetector
import com.example.core.config.MotionSensitivity
import com.example.core.config.ServerConfig
import com.example.data.local.TrustedFace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class SecurityLogicTest {

    @Test
    fun motionDetector_baselineThenChangeAndZoneMask() {
        val detector = MotionDetector()
        val w = 96
        val h = 72
        val base = ByteArray(w * h) { 40 }

        // First frame establishes baseline
        val first = detector.analyzeNv21(base, w, h, 0, ServerConfig.ALL_ZONES_MASK, MotionSensitivity.MEDIUM)
        assertEquals(0, first.percent)
        assertFalse(first.triggered)

        // Change ONLY top-left quadrant (zone bit 0)
        val changedTopLeft = base.clone()
        for (y in 0 until h / 3) {
            for (x in 0 until w / 3) {
                changedTopLeft[y * w + x] = 200.toByte()
            }
        }

        // Monitoring ONLY bottom-right (bit 8) should ignore top-left motion
        val ignored = detector.analyzeNv21(changedTopLeft, w, h, 0, 1 shl 8, MotionSensitivity.HIGH)
        assertEquals(0, ignored.percent)
        assertFalse(ignored.triggered)

        // Monitoring ONLY top-left (bit 0) against fresh baseline should trigger strongly
        detector.reset()
        detector.analyzeNv21(base, w, h, 0, 1 shl 0, MotionSensitivity.LOW)
        val hit = detector.analyzeNv21(changedTopLeft, w, h, 0, 1 shl 0, MotionSensitivity.LOW)
        assertTrue(hit.percent >= 80)
        assertTrue(hit.triggered)
    }

    @Test
    fun faceDescriptor_csvRoundTripAndMatching() {
        val raw = FloatArray(96) { if (it == 0) 1f else if (it == 1) 1f else 0f }
        val norm = sqrt(2.0).toFloat()
        val unit = FloatArray(96) { raw[it] / norm }

        val csv = FaceDescriptorEngine.encodeCsv(unit)
        val decoded = FaceDescriptorEngine.decodeCsv(csv)
        assertNotNull(decoded)
        assertEquals(1f, FaceDescriptorEngine.cosineSimilarity(unit, decoded!!), 0.001f)

        val enabledFace = TrustedFace(
            id = 1,
            name = "Adam",
            descriptorCsv = csv,
            thumbnailFileName = "face_abc.jpg",
            enabled = true
        )
        val disabledFace = enabledFace.copy(id = 2, name = "Nonaktif", enabled = false)

        // Matching enabled face succeeds
        val match = FaceDescriptorEngine.findBestMatch(unit, listOf(enabledFace), 0.78f)
        assertNotNull(match)
        assertEquals("Adam", match!!.face.name)

        // Disabled face is ignored
        val skipped = FaceDescriptorEngine.findBestMatch(unit, listOf(disabledFace), 0.78f)
        assertNull(skipped)

        // Orthogonal vector does not match
        val ortho = FloatArray(96) { if (it == 10) 1f else 0f }
        assertNull(FaceDescriptorEngine.findBestMatch(ortho, listOf(enabledFace), 0.78f))
    }

    @Test
    fun serverConfig_scheduleHandlesOvernightAndDaytimeWindows() {
        val base = ServerConfig(activePin = "1234", pinHashHex = "aa", pinSaltHex = "bb")

        // Disabled schedule is always armed
        assertTrue(base.copy(scheduleEnabled = false).isArmedNow(12 * 60))

        // Overnight window: 22:00 -> 06:00
        val night = base.copy(
            scheduleEnabled = true,
            scheduleStartMinute = 22 * 60,
            scheduleEndMinute = 6 * 60
        )
        assertTrue(night.isArmedNow(23 * 60))
        assertTrue(night.isArmedNow(2 * 60))
        assertTrue(night.isArmedNow(6 * 60))
        assertFalse(night.isArmedNow(12 * 60))
        assertFalse(night.isArmedNow(21 * 60 + 59))

        // Daytime window: 08:00 -> 17:00
        val day = base.copy(
            scheduleEnabled = true,
            scheduleStartMinute = 8 * 60,
            scheduleEndMinute = 17 * 60
        )
        assertTrue(day.isArmedNow(9 * 60))
        assertFalse(day.isArmedNow(22 * 60))
    }
}
