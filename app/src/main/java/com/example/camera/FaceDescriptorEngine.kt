package com.example.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Rect
import com.example.data.local.TrustedFace
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

data class FaceMatchResult(
    val face: TrustedFace,
    val score: Float
)

data class EnrolledFaceSample(
    val descriptor: FloatArray,
    val thumbnailJpeg: ByteArray
)

object FaceDescriptorEngine {

    private const val PATCH_SIZE = 32
    private const val GRID_CELLS = 4
    private const val VECTOR_DIM = 96

    /**
     * Computes a 96-dim L2-normalized hybrid descriptor from an upright bitmap + detected ML Kit Face:
     * - 16 dims: inter-ocular normalized landmark geometric ratios
     * - 16 dims: 4x4 zero-mean unit-variance intensity grid
     * - 64 dims: 4x4 cell directional gradient summary (4 signed axes)
     */
    fun computeDescriptor(uprightBitmap: Bitmap, face: Face): FloatArray? {
        val crop = cropAlignedFace(uprightBitmap, face) ?: return null
        val scaled = Bitmap.createScaledBitmap(crop, PATCH_SIZE, PATCH_SIZE, true)
        if (crop !== uprightBitmap && crop !== scaled) crop.recycle()

        // Convert to grayscale and compute mean/std for lighting normalization
        val gray = FloatArray(PATCH_SIZE * PATCH_SIZE)
        val pixels = IntArray(PATCH_SIZE * PATCH_SIZE)
        scaled.getPixels(pixels, 0, PATCH_SIZE, 0, 0, PATCH_SIZE, PATCH_SIZE)
        scaled.recycle()

        var sum = 0.0
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val lum = 0.299f * r + 0.587f * g + 0.114f * b
            gray[i] = lum
            sum += lum
        }
        val mean = (sum / gray.size).toFloat()
        var varSum = 0.0
        for (v in gray) {
            val d = v - mean
            varSum += d * d
        }
        val std = sqrt(varSum / gray.size).toFloat().coerceAtLeast(1e-3f)
        for (i in gray.indices) {
            gray[i] = ((gray[i] - mean) / std).coerceIn(-3f, 3f)
        }

        val vec = FloatArray(VECTOR_DIM)
        var offset = 0

        // Part 1: 16 landmark geometric ratios (pose/scale invariant)
        val geom = extractLandmarkRatios(face)
        for (i in 0 until 16) {
            vec[offset++] = geom[i] * 0.85f
        }

        // Part 2: 4x4 spatial normalized intensity block averages (16 dims)
        val cellW = PATCH_SIZE / GRID_CELLS
        for (cy in 0 until GRID_CELLS) {
            for (cx in 0 until GRID_CELLS) {
                var acc = 0f
                for (y in cy * cellW until (cy + 1) * cellW) {
                    val row = y * PATCH_SIZE
                    for (x in cx * cellW until (cx + 1) * cellW) {
                        acc += gray[row + x]
                    }
                }
                vec[offset++] = (acc / (cellW * cellW)) * 0.55f
            }
        }

        // Part 3: 4x4 cell directional gradient histogram (64 dims)
        for (cy in 0 until GRID_CELLS) {
            for (cx in 0 until GRID_CELLS) {
                var gxPos = 0f
                var gxNeg = 0f
                var gyPos = 0f
                var gyNeg = 0f
                for (y in (cy * cellW).coerceAtLeast(1) until ((cy + 1) * cellW).coerceAtMost(PATCH_SIZE - 1)) {
                    for (x in (cx * cellW).coerceAtLeast(1) until ((cx + 1) * cellW).coerceAtMost(PATCH_SIZE - 1)) {
                        val gx = gray[y * PATCH_SIZE + (x + 1)] - gray[y * PATCH_SIZE + (x - 1)]
                        val gy = gray[(y + 1) * PATCH_SIZE + x] - gray[(y - 1) * PATCH_SIZE + x]
                        if (gx >= 0f) gxPos += gx else gxNeg -= gx
                        if (gy >= 0f) gyPos += gy else gyNeg -= gy
                    }
                }
                val norm = (cellW * cellW).toFloat()
                vec[offset++] = gxPos / norm
                vec[offset++] = gxNeg / norm
                vec[offset++] = gyPos / norm
                vec[offset++] = gyNeg / norm
            }
        }

        l2Normalize(vec)
        return vec
    }

    fun cropThumbnailJpeg(uprightBitmap: Bitmap, face: Face, sizePx: Int = 160): ByteArray {
        val raw = cropAlignedFace(uprightBitmap, face) ?: uprightBitmap
        val thumb = Bitmap.createScaledBitmap(raw, sizePx, sizePx, true)
        if (raw !== uprightBitmap && raw !== thumb) raw.recycle()
        val out = ByteArrayOutputStream()
        thumb.compress(Bitmap.CompressFormat.JPEG, 82, out)
        if (thumb !== uprightBitmap) thumb.recycle()
        return out.toByteArray()
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size || a.isEmpty()) return 0f
        var dot = 0f
        for (i in a.indices) {
            dot += a[i] * b[i]
        }
        return dot.coerceIn(-1f, 1f)
    }

    fun findBestMatch(
        query: FloatArray,
        trustedFaces: List<TrustedFace>,
        threshold: Float
    ): FaceMatchResult? {
        var best: FaceMatchResult? = null
        for (trusted in trustedFaces) {
            if (!trusted.enabled) continue
            val ref = decodeCsv(trusted.descriptorCsv) ?: continue
            val score = cosineSimilarity(query, ref)
            if (score >= threshold && (best == null || score > best.score)) {
                best = FaceMatchResult(trusted, score)
            }
        }
        return best
    }

    fun averageDescriptors(existingCsv: String, newVec: FloatArray, existingCount: Int): String {
        val prev = decodeCsv(existingCsv) ?: return encodeCsv(newVec)
        val total = existingCount.coerceAtLeast(1) + 1
        val merged = FloatArray(newVec.size) { i ->
            (prev.getOrElse(i) { 0f } * existingCount.coerceAtLeast(1) + newVec[i]) / total
        }
        l2Normalize(merged)
        return encodeCsv(merged)
    }

    fun encodeCsv(vec: FloatArray): String =
        vec.joinToString(",") { "%.5f".format(java.util.Locale.US, it) }

    fun decodeCsv(csv: String): FloatArray? {
        val parts = csv.split(",")
        if (parts.size != VECTOR_DIM) return null
        val out = FloatArray(VECTOR_DIM)
        for (i in 0 until VECTOR_DIM) {
            out[i] = parts[i].toFloatOrNull() ?: return null
        }
        return out
    }

    suspend fun extractSampleFromBitmap(bitmap: Bitmap): EnrolledFaceSample? {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setMinFaceSize(0.15f)
            .build()
        val detector = FaceDetection.getClient(options)
        return try {
            val faces = suspendCancellableCoroutine<List<Face>> { cont ->
                detector.process(InputImage.fromBitmap(bitmap, 0))
                    .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(emptyList()) }
            }
            val largest = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
                ?: return null
            val descriptor = computeDescriptor(bitmap, largest) ?: return null
            val thumb = cropThumbnailJpeg(bitmap, largest, 160)
            EnrolledFaceSample(descriptor, thumb)
        } finally {
            detector.close()
        }
    }

    private fun extractLandmarkRatios(face: Face): FloatArray {
        val out = FloatArray(16)
        val box = face.boundingBox
        val bw = box.width().coerceAtLeast(1).toFloat()
        val bh = box.height().coerceAtLeast(1).toFloat()
        val leftEye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position
        val rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position
        val nose = face.getLandmark(FaceLandmark.NOSE_BASE)?.position
        val mouthL = face.getLandmark(FaceLandmark.MOUTH_LEFT)?.position
        val mouthR = face.getLandmark(FaceLandmark.MOUTH_RIGHT)?.position
        val mouthB = face.getLandmark(FaceLandmark.MOUTH_BOTTOM)?.position
        val cheekL = face.getLandmark(FaceLandmark.LEFT_CHEEK)?.position
        val cheekR = face.getLandmark(FaceLandmark.RIGHT_CHEEK)?.position

        val eyeDist = if (leftEye != null && rightEye != null) {
            hypot((rightEye.x - leftEye.x).toDouble(), (rightEye.y - leftEye.y).toDouble()).toFloat().coerceAtLeast(1f)
        } else {
            bw * 0.42f
        }

        out[0] = (bw / bh).coerceIn(0.4f, 1.8f) - 0.8f
        out[1] = eyeDist / bw
        if (leftEye != null && rightEye != null) {
            val midX = (leftEye.x + rightEye.x) / 2f
            val midY = (leftEye.y + rightEye.y) / 2f
            if (nose != null) {
                out[2] = hypot((nose.x - midX).toDouble(), (nose.y - midY).toDouble()).toFloat() / eyeDist
                out[3] = hypot((nose.x - leftEye.x).toDouble(), (nose.y - leftEye.y).toDouble()).toFloat() / eyeDist
                out[4] = hypot((nose.x - rightEye.x).toDouble(), (nose.y - rightEye.y).toDouble()).toFloat() / eyeDist
            }
            if (mouthB != null) {
                out[5] = hypot((mouthB.x - midX).toDouble(), (mouthB.y - midY).toDouble()).toFloat() / eyeDist
                out[6] = (mouthB.y - midY) / bh
            }
            if (mouthL != null && mouthR != null) {
                val mouthW = hypot((mouthR.x - mouthL.x).toDouble(), (mouthR.y - mouthL.y).toDouble()).toFloat()
                out[7] = mouthW / eyeDist
                out[8] = mouthW / bw
                if (nose != null) {
                    val mMidX = (mouthL.x + mouthR.x) / 2f
                    val mMidY = (mouthL.y + mouthR.y) / 2f
                    out[9] = hypot((mMidX - nose.x).toDouble(), (mMidY - nose.y).toDouble()).toFloat() / eyeDist
                }
            }
            if (cheekL != null && cheekR != null) {
                val cheekW = hypot((cheekR.x - cheekL.x).toDouble(), (cheekR.y - cheekL.y).toDouble()).toFloat()
                out[10] = cheekW / eyeDist
                out[11] = cheekW / bw
                if (nose != null) {
                    out[12] = hypot((cheekL.x - nose.x).toDouble(), (cheekL.y - nose.y).toDouble()).toFloat() / eyeDist
                    out[13] = hypot((cheekR.x - nose.x).toDouble(), (cheekR.y - nose.y).toDouble()).toFloat() / eyeDist
                }
            }
            if (mouthL != null && mouthR != null && cheekL != null && cheekR != null) {
                out[14] = (mouthL.y - cheekL.y) / bh
                out[15] = (mouthR.y - cheekR.y) / bh
            }
        }
        return out
    }

    private fun cropAlignedFace(bitmap: Bitmap, face: Face): Bitmap? {
        return try {
            val box = face.boundingBox
            val padX = (box.width() * 0.12f).toInt()
            val padY = (box.height() * 0.12f).toInt()
            val safeRect = Rect(
                (box.left - padX).coerceAtLeast(0),
                (box.top - padY).coerceAtLeast(0),
                (box.right + padX).coerceAtMost(bitmap.width),
                (box.bottom + padY).coerceAtMost(bitmap.height)
            )
            if (safeRect.width() < 24 || safeRect.height() < 24) return null

            val cropped = Bitmap.createBitmap(
                bitmap,
                safeRect.left,
                safeRect.top,
                safeRect.width(),
                safeRect.height()
            )

            val leftEye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position
            val rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position
            if (leftEye != null && rightEye != null) {
                val dx = (rightEye.x - leftEye.x).toDouble()
                val dy = (rightEye.y - leftEye.y).toDouble()
                val angle = Math.toDegrees(atan2(dy, dx)).toFloat()
                if (kotlin.math.abs(angle) in 3f..35f) {
                    val m = Matrix().apply { postRotate(-angle) }
                    val rotated = Bitmap.createBitmap(cropped, 0, 0, cropped.width, cropped.height, m, true)
                    if (rotated !== cropped) cropped.recycle()
                    return rotated
                }
            }
            cropped
        } catch (_: Exception) {
            null
        }
    }

    private fun l2Normalize(vec: FloatArray) {
        var normSq = 0.0
        for (v in vec) normSq += v * v
        val norm = sqrt(normSq).toFloat().coerceAtLeast(1e-6f)
        for (i in vec.indices) vec[i] /= norm
    }
}
