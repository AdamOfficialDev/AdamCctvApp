package com.example.camera

import android.content.Context
import android.graphics.Rect
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.example.core.config.CameraFacing
import com.example.core.config.MotionSensitivity
import com.example.core.config.ResolutionPreset
import com.example.core.config.ServerConfig
import com.example.data.local.TrustedFace
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class CameraStatusSnapshot(
    val isBound: Boolean = false,
    val facing: CameraFacing = CameraFacing.BACK,
    val hasTorch: Boolean = false,
    val torchEnabled: Boolean = false,
    val actualFps: Int = 0,
    val lastFaceCount: Int = 0,
    val recognizedTrustedName: String? = null,
    val motionPercent: Int = 0,
    val isArmedNow: Boolean = true,
    val errorMessage: String? = null
)

class CameraEngine(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val onStreamFrame: (ByteArray) -> Unit,
    private val onUnknownFaceAlert: (jpegBytes: ByteArray, unknownCount: Int, facing: CameraFacing) -> Unit,
    private val onTrustedFaceSeen: (name: String, score: Float) -> Unit,
    private val onMotionAlert: (jpegBytes: ByteArray, motionPct: Int, facing: CameraFacing) -> Unit,
    private val onStatusChanged: (CameraStatusSnapshot) -> Unit
) {

    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val mainExecutor = ContextCompat.getMainExecutor(context)
    private val motionDetector = MotionDetector()

    private var cameraProvider: ProcessCameraProvider? = null
    private var activeCamera: Camera? = null
    private var previewUseCase: Preview? = null
    private var pendingSurfaceProvider: Preview.SurfaceProvider? = null

    private var faceDetector: FaceDetector? = null
    private val isDetecting = AtomicBoolean(false)

    @Volatile
    private var currentFacing: CameraFacing = CameraFacing.BACK

    @Volatile
    private var currentPreset: ResolutionPreset = ResolutionPreset.MEDIUM_720P

    @Volatile
    private var targetFps: Int = ResolutionPreset.MEDIUM_720P.defaultFps

    @Volatile
    private var detectionEnabled: Boolean = true

    @Volatile
    private var whitelistEnabled: Boolean = true

    @Volatile
    private var faceMatchThreshold: Float = ServerConfig.DEFAULT_FACE_MATCH_THRESHOLD

    @Volatile
    private var motionEnabled: Boolean = false

    @Volatile
    private var motionSensitivity: MotionSensitivity = MotionSensitivity.MEDIUM

    @Volatile
    private var zoneMask: Int = ServerConfig.ALL_ZONES_MASK

    @Volatile
    private var scheduleEnabled: Boolean = false

    @Volatile
    private var scheduleStartMin: Int = 22 * 60

    @Volatile
    private var scheduleEndMin: Int = 6 * 60

    @Volatile
    private var watermarkEnabled: Boolean = true

    @Volatile
    private var cooldownMs: Long = 10_000L

    @Volatile
    private var minFaceSizeRatio: Float = 0.12f

    @Volatile
    private var trustedFacesSnapshot: List<TrustedFace> = emptyList()

    @Volatile
    private var torchEnabled: Boolean = false

    @Volatile
    private var lastStreamFrameMs: Long = 0L

    @Volatile
    private var lastDetectionCheckMs: Long = 0L

    @Volatile
    private var lastTrustedLogMs: Long = 0L

    private val lastFaceAlertMs = AtomicLong(0L)
    private val lastMotionAlertMs = AtomicLong(0L)
    private val frameCounter = AtomicInteger(0)
    private val fpsWindowStartMs = AtomicLong(System.currentTimeMillis())

    @Volatile
    private var lastMeasuredFps: Int = 0

    @Volatile
    private var lastUnknownFaceCount: Int = 0

    @Volatile
    private var lastTrustedName: String? = null

    @Volatile
    private var lastMotionPct: Int = 0

    @Volatile
    private var lastLabeledBoxes: List<LabeledFaceBox> = emptyList()

    @Volatile
    private var lastBoxesTimestampMs: Long = 0L

    @Volatile
    private var latestJpeg: ByteArray? = null

    @Volatile
    private var lastNv21: ByteArray? = null

    @Volatile
    private var lastFrameW: Int = 0

    @Volatile
    private var lastFrameH: Int = 0

    @Volatile
    private var lastFrameRot: Int = 0

    @Volatile
    private var lastFrameMirror: Boolean = false

    @Volatile
    private var isStarted: Boolean = false

    private val watermarkFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    fun getLatestJpeg(): ByteArray? = latestJpeg

    fun captureUprightFrameForEnrollment(): android.graphics.Bitmap? {
        val nv21 = lastNv21 ?: return null
        if (lastFrameW <= 0 || lastFrameH <= 0) return null
        return YuvFrameConverter.nv21ToUprightBitmap(
            nv21 = nv21,
            width = lastFrameW,
            height = lastFrameH,
            rotationDegrees = lastFrameRot,
            mirrorHorizontal = lastFrameMirror,
            quality = 90
        )
    }

    fun updateTrustedFaces(faces: List<TrustedFace>) {
        trustedFacesSnapshot = faces
    }

    fun start(config: ServerConfig) {
        applyConfigFields(config)
        isStarted = true
        motionDetector.reset()
        rebuildFaceDetector()
        bindCamera()
    }

    fun updateRuntimeConfig(config: ServerConfig) {
        val rebuildDetector = config.minFaceSizeRatio != minFaceSizeRatio
        val presetChanged = config.resolutionPreset != currentPreset
        applyConfigFields(config)
        if (!config.detectionEnabled) {
            lastUnknownFaceCount = 0
            lastTrustedName = null
            lastLabeledBoxes = emptyList()
        }
        if (!config.motionDetectionEnabled) {
            lastMotionPct = 0
            motionDetector.reset()
        }
        if (rebuildDetector && isStarted) {
            rebuildFaceDetector()
        }
        if (presetChanged && isStarted) {
            bindCamera()
        }
    }

    private fun applyConfigFields(config: ServerConfig) {
        currentFacing = config.cameraFacing
        currentPreset = config.resolutionPreset
        targetFps = config.targetFps.coerceIn(4, 24)
        detectionEnabled = config.detectionEnabled
        whitelistEnabled = config.trustedWhitelistEnabled
        faceMatchThreshold = config.faceMatchThreshold.coerceIn(0.60f, 0.94f)
        motionEnabled = config.motionDetectionEnabled
        motionSensitivity = config.motionSensitivity
        zoneMask = config.zoneMask
        scheduleEnabled = config.scheduleEnabled
        scheduleStartMin = config.scheduleStartMinute
        scheduleEndMin = config.scheduleEndMinute
        watermarkEnabled = config.watermarkEnabled
        cooldownMs = config.cooldownSeconds.coerceIn(3, 120) * 1000L
        minFaceSizeRatio = config.minFaceSizeRatio.coerceIn(0.05f, 0.5f)
    }

    private fun isArmedNow(): Boolean {
        if (!scheduleEnabled) return true
        val cal = Calendar.getInstance()
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return if (scheduleStartMin <= scheduleEndMin) {
            minuteOfDay in scheduleStartMin..scheduleEndMin
        } else {
            minuteOfDay >= scheduleStartMin || minuteOfDay <= scheduleEndMin
        }
    }

    fun setSurfaceProvider(surfaceProvider: Preview.SurfaceProvider?) {
        pendingSurfaceProvider = surfaceProvider
        mainExecutor.execute {
            previewUseCase?.setSurfaceProvider(surfaceProvider)
        }
    }

    fun switchCamera(facing: CameraFacing) {
        if (currentFacing == facing && activeCamera != null) return
        currentFacing = facing
        torchEnabled = false
        motionDetector.reset()
        if (isStarted) bindCamera()
    }

    fun updateResolutionPreset(preset: ResolutionPreset, fps: Int) {
        val changed = preset != currentPreset
        currentPreset = preset
        targetFps = fps.coerceIn(4, 24)
        motionDetector.reset()
        if (changed && isStarted) bindCamera()
    }

    fun setTorch(enabled: Boolean): Boolean {
        val cam = activeCamera ?: return false
        if (!cam.cameraInfo.hasFlashUnit()) return false
        torchEnabled = enabled
        mainExecutor.execute {
            try {
                cam.cameraControl.enableTorch(enabled)
                emitStatus(bound = true, error = null)
            } catch (_: Exception) {
                torchEnabled = false
                emitStatus(bound = true, error = "Gagal mengubah senter")
            }
        }
        return true
    }

    fun stop() {
        isStarted = false
        torchEnabled = false
        lastNv21 = null
        mainExecutor.execute {
            try {
                activeCamera?.cameraControl?.enableTorch(false)
                cameraProvider?.unbindAll()
            } catch (_: Exception) {
            }
            activeCamera = null
            previewUseCase = null
            emitStatus(bound = false, error = null)
        }
        releaseDetector()
    }

    fun release() {
        stop()
        analysisExecutor.shutdown()
    }

    private fun rebuildFaceDetector() {
        releaseDetector()
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setMinFaceSize(minFaceSizeRatio)
            .build()
        faceDetector = FaceDetection.getClient(options)
    }

    private fun releaseDetector() {
        try {
            faceDetector?.close()
        } catch (_: Exception) {
        }
        faceDetector = null
    }

    private fun bindCamera() {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (!isStarted) return@addListener
            try {
                val provider = future.get()
                cameraProvider = provider
                provider.unbindAll()

                val selector = CameraSelector.Builder()
                    .requireLensFacing(
                        if (currentFacing == CameraFacing.FRONT) {
                            CameraSelector.LENS_FACING_FRONT
                        } else {
                            CameraSelector.LENS_FACING_BACK
                        }
                    )
                    .build()

                val resolutionSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(currentPreset.width, currentPreset.height),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                        )
                    )
                    .build()

                val preview = Preview.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .build()
                    .also { it.setSurfaceProvider(pendingSurfaceProvider) }
                previewUseCase = preview

                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                    .build()
                    .also { it.setAnalyzer(analysisExecutor, ::processFrame) }

                val camera = provider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    analysis
                )
                activeCamera = camera
                emitStatus(bound = true, error = null)
            } catch (e: Exception) {
                activeCamera = null
                emitStatus(bound = false, error = "Kamera tidak dapat dibuka: ${e.localizedMessage ?: "error"}")
            }
        }, mainExecutor)
    }

    @OptIn(ExperimentalGetImage::class)
    private fun processFrame(imageProxy: ImageProxy) {
        if (!isStarted) {
            imageProxy.close()
            return
        }

        val now = System.currentTimeMillis()
        val minIntervalMs = (1000L / targetFps.coerceIn(4, 24)).coerceAtLeast(35L)
        if (now - lastStreamFrameMs < minIntervalMs) {
            imageProxy.close()
            return
        }
        lastStreamFrameMs = now

        val rotation = imageProxy.imageInfo.rotationDegrees
        val mirror = currentFacing == CameraFacing.FRONT
        val quality = currentPreset.jpegQuality
        val facingSnapshot = currentFacing

        val nv21 = try {
            YuvFrameConverter.imageProxyToNv21(imageProxy)
        } catch (_: Exception) {
            imageProxy.close()
            return
        }
        val frameWidth = imageProxy.width
        val frameHeight = imageProxy.height
        imageProxy.close()

        lastNv21 = nv21
        lastFrameW = frameWidth
        lastFrameH = frameHeight
        lastFrameRot = rotation
        lastFrameMirror = mirror

        val armed = isArmedNow()

        // Motion detection on Y-plane (runs fast on every accepted stream frame)
        if (motionEnabled) {
            val motion = motionDetector.analyzeNv21(
                nv21 = nv21,
                width = frameWidth,
                height = frameHeight,
                rotationDegrees = rotation,
                zoneMask = zoneMask,
                sensitivity = motionSensitivity
            )
            lastMotionPct = motion.percent
            if (armed && motion.triggered) {
                val prev = lastMotionAlertMs.get()
                if (now - prev >= cooldownMs && lastMotionAlertMs.compareAndSet(prev, now)) {
                    val wm = buildWatermark(now, facingSnapshot, motion.percent, armed)
                    val motionJpeg = YuvFrameConverter.nv21ToRotatedJpeg(
                        nv21 = nv21,
                        width = frameWidth,
                        height = frameHeight,
                        rotationDegrees = rotation,
                        mirrorHorizontal = mirror,
                        quality = maxOf(quality, 76),
                        watermarkText = wm
                    )
                    onMotionAlert(motionJpeg, motion.percent, facingSnapshot)
                }
            }
        } else {
            lastMotionPct = 0
        }

        val activeBoxes = if (detectionEnabled && (now - lastBoxesTimestampMs) <= 1300L) {
            lastLabeledBoxes
        } else {
            emptyList()
        }

        val wmText = buildWatermark(now, facingSnapshot, lastMotionPct, armed)
        val streamJpeg = try {
            YuvFrameConverter.nv21ToRotatedJpeg(
                nv21 = nv21,
                width = frameWidth,
                height = frameHeight,
                rotationDegrees = rotation,
                mirrorHorizontal = mirror,
                quality = quality,
                labeledBoxes = activeBoxes,
                watermarkText = wmText
            )
        } catch (_: Exception) {
            null
        }

        if (streamJpeg != null) {
            latestJpeg = streamJpeg
            onStreamFrame(streamJpeg)
            updateFpsCounter(now)
        }

        val detector = faceDetector
        val shouldDetect = detectionEnabled &&
            detector != null &&
            (now - lastDetectionCheckMs) >= DETECTION_CHECK_INTERVAL_MS &&
            isDetecting.compareAndSet(false, true)

        if (shouldDetect) {
            lastDetectionCheckMs = now
            val inputImage = try {
                InputImage.fromByteArray(
                    nv21,
                    frameWidth,
                    frameHeight,
                    rotation,
                    InputImage.IMAGE_FORMAT_NV21
                )
            } catch (_: Exception) {
                isDetecting.set(false)
                return
            }

            val whitelistSnapshot = if (whitelistEnabled) trustedFacesSnapshot else emptyList()

            detector.process(inputImage)
                .addOnSuccessListener(analysisExecutor) { faces ->
                    val detectTime = System.currentTimeMillis()
                    if (faces.isEmpty()) {
                        if (lastUnknownFaceCount != 0 || lastTrustedName != null) {
                            lastUnknownFaceCount = 0
                            lastTrustedName = null
                            emitStatus(bound = true, error = null)
                        }
                        return@addOnSuccessListener
                    }

                    // Keep unmirrored upright coordinates so ML Kit boundingBox & landmarks match bitmap pixels
                    val uprightBitmap = if (whitelistSnapshot.isNotEmpty()) {
                        YuvFrameConverter.nv21ToUprightBitmap(
                            nv21 = nv21,
                            width = frameWidth,
                            height = frameHeight,
                            rotationDegrees = rotation,
                            mirrorHorizontal = false,
                            quality = 80
                        )
                    } else null

                    val uprightWidth = if (rotation == 90 || rotation == 270) frameHeight else frameWidth
                    val labeled = mutableListOf<LabeledFaceBox>()
                    var unknownCount = 0
                    var bestTrusted: FaceMatchResult? = null

                    try {
                        for (face in faces) {
                            val uprightRect = if (mirror) {
                                Rect(
                                    uprightWidth - face.boundingBox.right,
                                    face.boundingBox.top,
                                    uprightWidth - face.boundingBox.left,
                                    face.boundingBox.bottom
                                )
                            } else {
                                face.boundingBox
                            }

                            var matched: FaceMatchResult? = null
                            if (uprightBitmap != null && whitelistSnapshot.isNotEmpty()) {
                                val desc = FaceDescriptorEngine.computeDescriptor(uprightBitmap, face)
                                if (desc != null) {
                                    matched = FaceDescriptorEngine.findBestMatch(
                                        desc,
                                        whitelistSnapshot,
                                        faceMatchThreshold
                                    )
                                }
                            }

                            if (matched != null) {
                                if (bestTrusted == null || matched.score > bestTrusted.score) {
                                    bestTrusted = matched
                                }
                                labeled.add(
                                    LabeledFaceBox(
                                        rect = uprightRect,
                                        label = "DIKENAL: ${matched.face.name.uppercase(Locale.US)}",
                                        isTrusted = true
                                    )
                                )
                            } else {
                                unknownCount++
                                labeled.add(
                                    LabeledFaceBox(
                                        rect = uprightRect,
                                        label = "ASING",
                                        isTrusted = false
                                    )
                                )
                            }
                        }
                    } finally {
                        uprightBitmap?.recycle()
                    }

                    lastUnknownFaceCount = unknownCount
                    lastTrustedName = bestTrusted?.face?.name
                    lastLabeledBoxes = labeled
                    lastBoxesTimestampMs = detectTime

                    if (bestTrusted != null && (detectTime - lastTrustedLogMs) >= 5_000L) {
                        lastTrustedLogMs = detectTime
                        onTrustedFaceSeen(bestTrusted.face.name, bestTrusted.score)
                    }

                    // Only trigger alert if armed AND at least one UNKNOWN face is present!
                    if (armed && unknownCount > 0) {
                        val previousAlert = lastFaceAlertMs.get()
                        if (detectTime - previousAlert >= cooldownMs &&
                            lastFaceAlertMs.compareAndSet(previousAlert, detectTime)
                        ) {
                            val wm = buildWatermark(detectTime, facingSnapshot, lastMotionPct, armed)
                            val alertJpeg = try {
                                YuvFrameConverter.nv21ToRotatedJpeg(
                                    nv21 = nv21,
                                    width = frameWidth,
                                    height = frameHeight,
                                    rotationDegrees = rotation,
                                    mirrorHorizontal = mirror,
                                    quality = maxOf(quality, 80),
                                    labeledBoxes = labeled,
                                    watermarkText = wm
                                )
                            } catch (_: Exception) {
                                streamJpeg
                            }
                            if (alertJpeg != null) {
                                onUnknownFaceAlert(alertJpeg, unknownCount, facingSnapshot)
                            }
                        }
                    }
                    emitStatus(bound = true, error = null)
                }
                .addOnCompleteListener {
                    isDetecting.set(false)
                }
        }
    }

    private fun buildWatermark(nowMs: Long, facing: CameraFacing, motionPct: Int, armed: Boolean): String? {
        if (!watermarkEnabled) return null
        val armTag = if (armed) "ARMED" else "QUIET"
        val motionTag = if (motionEnabled) "  M:$motionPct%" else ""
        return "WATCHNODE  ${watermarkFormatter.format(Date(nowMs))}  ${facing.label.uppercase(Locale.US)}  $armTag$motionTag"
    }

    private fun updateFpsCounter(now: Long) {
        val count = frameCounter.incrementAndGet()
        val windowStart = fpsWindowStartMs.get()
        val elapsed = now - windowStart
        if (elapsed >= 1000L && fpsWindowStartMs.compareAndSet(windowStart, now)) {
            frameCounter.set(0)
            lastMeasuredFps = ((count * 1000L) / elapsed).toInt()
            emitStatus(bound = activeCamera != null, error = null)
        }
    }

    private fun emitStatus(bound: Boolean, error: String?) {
        val hasTorch = activeCamera?.cameraInfo?.hasFlashUnit() ?: false
        onStatusChanged(
            CameraStatusSnapshot(
                isBound = bound,
                facing = currentFacing,
                hasTorch = hasTorch,
                torchEnabled = torchEnabled && hasTorch,
                actualFps = lastMeasuredFps,
                lastFaceCount = lastUnknownFaceCount,
                recognizedTrustedName = lastTrustedName,
                motionPercent = lastMotionPct,
                isArmedNow = isArmedNow(),
                errorMessage = error
            )
        )
    }

    companion object {
        private const val DETECTION_CHECK_INTERVAL_MS = 350L
    }
}
