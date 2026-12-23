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
import com.example.core.config.ResolutionPreset
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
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
    val errorMessage: String? = null
)

class CameraEngine(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val onStreamFrame: (ByteArray) -> Unit,
    private val onFaceAlert: (jpegBytes: ByteArray, faceCount: Int, facing: CameraFacing) -> Unit,
    private val onStatusChanged: (CameraStatusSnapshot) -> Unit
) {

    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val mainExecutor = ContextCompat.getMainExecutor(context)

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
    private var cooldownMs: Long = 10_000L

    @Volatile
    private var minFaceSizeRatio: Float = 0.12f

    @Volatile
    private var torchEnabled: Boolean = false

    @Volatile
    private var lastStreamFrameMs: Long = 0L

    @Volatile
    private var lastDetectionCheckMs: Long = 0L

    private val lastAlertMs = AtomicLong(0L)
    private val frameCounter = AtomicInteger(0)
    private val fpsWindowStartMs = AtomicLong(System.currentTimeMillis())

    @Volatile
    private var lastMeasuredFps: Int = 0

    @Volatile
    private var lastDetectedFaceCount: Int = 0

    @Volatile
    private var lastFaceBoxes: List<Rect> = emptyList()

    @Volatile
    private var lastFaceBoxesTimestampMs: Long = 0L

    @Volatile
    private var latestJpeg: ByteArray? = null

    @Volatile
    private var isStarted: Boolean = false

    fun getLatestJpeg(): ByteArray? = latestJpeg

    fun start(
        facing: CameraFacing,
        preset: ResolutionPreset,
        fps: Int,
        detectionOn: Boolean,
        cooldownSeconds: Int,
        minFaceRatio: Float
    ) {
        currentFacing = facing
        currentPreset = preset
        targetFps = fps.coerceIn(4, 24)
        detectionEnabled = detectionOn
        cooldownMs = cooldownSeconds.coerceIn(3, 120) * 1000L
        minFaceSizeRatio = minFaceRatio.coerceIn(0.05f, 0.5f)
        isStarted = true

        rebuildFaceDetector()
        bindCamera()
    }

    fun updateRuntimeSettings(
        fps: Int,
        detectionOn: Boolean,
        cooldownSeconds: Int,
        minFaceRatio: Float
    ) {
        val rebuildDetector = minFaceRatio != minFaceSizeRatio
        targetFps = fps.coerceIn(4, 24)
        detectionEnabled = detectionOn
        cooldownMs = cooldownSeconds.coerceIn(3, 120) * 1000L
        minFaceSizeRatio = minFaceRatio.coerceIn(0.05f, 0.5f)
        if (!detectionOn) {
            lastDetectedFaceCount = 0
            lastFaceBoxes = emptyList()
        }
        if (rebuildDetector && isStarted) {
            rebuildFaceDetector()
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
        if (isStarted) {
            bindCamera()
        }
    }

    fun updateResolutionPreset(preset: ResolutionPreset, fps: Int) {
        val changed = preset != currentPreset
        currentPreset = preset
        targetFps = fps.coerceIn(4, 24)
        if (changed && isStarted) {
            bindCamera()
        }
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
        mainExecutor.execute {
            try {
                activeCamera?.cameraControl?.enableTorch(false)
                cameraProvider?.unbindAll()
            } catch (_: Exception) {
                // Ignore unbind errors during teardown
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
            .setMinFaceSize(minFaceSizeRatio)
            .build()
        faceDetector = FaceDetection.getClient(options)
    }

    private fun releaseDetector() {
        try {
            faceDetector?.close()
        } catch (_: Exception) {
            // Safe close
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

        // Convert YUV planes once per accepted frame
        val nv21 = try {
            YuvFrameConverter.imageProxyToNv21(imageProxy)
        } catch (_: Exception) {
            imageProxy.close()
            return
        }
        val frameWidth = imageProxy.width
        val frameHeight = imageProxy.height

        // Use recent bounding boxes on live MJPEG briefly (1.2s) for visual feedback
        val activeBoxes = if (detectionEnabled && (now - lastFaceBoxesTimestampMs) <= 1200L) {
            lastFaceBoxes
        } else {
            emptyList()
        }

        val streamJpeg = try {
            YuvFrameConverter.nv21ToRotatedJpeg(
                nv21 = nv21,
                width = frameWidth,
                height = frameHeight,
                rotationDegrees = rotation,
                mirrorHorizontal = mirror,
                quality = quality,
                faceBoxes = activeBoxes
            )
        } catch (_: Exception) {
            null
        }

        if (streamJpeg != null) {
            latestJpeg = streamJpeg
            onStreamFrame(streamJpeg)
            updateFpsCounter(now)
        }

        // Throttled ML Kit face detection (~3 checks per second)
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
                imageProxy.close()
                return
            }

            val facingSnapshot = currentFacing
            imageProxy.close()

            detector!!.process(inputImage)
                .addOnSuccessListener(analysisExecutor) { faces ->
                    val detectTime = System.currentTimeMillis()
                    if (faces.isNotEmpty()) {
                        val boxes = faces.map { face ->
                            if (mirror) {
                                val uprightWidth = if (rotation == 90 || rotation == 270) frameHeight else frameWidth
                                Rect(
                                    uprightWidth - face.boundingBox.right,
                                    face.boundingBox.top,
                                    uprightWidth - face.boundingBox.left,
                                    face.boundingBox.bottom
                                )
                            } else {
                                face.boundingBox
                            }
                        }
                        lastDetectedFaceCount = faces.size
                        lastFaceBoxes = boxes
                        lastFaceBoxesTimestampMs = detectTime

                        val previousAlert = lastAlertMs.get()
                        if (detectTime - previousAlert >= cooldownMs &&
                            lastAlertMs.compareAndSet(previousAlert, detectTime)
                        ) {
                            val alertJpeg = try {
                                YuvFrameConverter.nv21ToRotatedJpeg(
                                    nv21 = nv21,
                                    width = frameWidth,
                                    height = frameHeight,
                                    rotationDegrees = rotation,
                                    mirrorHorizontal = mirror,
                                    quality = maxOf(quality, 78),
                                    faceBoxes = boxes
                                )
                            } catch (_: Exception) {
                                streamJpeg
                            }
                            if (alertJpeg != null) {
                                onFaceAlert(alertJpeg, faces.size, facingSnapshot)
                            }
                        }
                        emitStatus(bound = true, error = null)
                    } else if (lastDetectedFaceCount != 0) {
                        lastDetectedFaceCount = 0
                        emitStatus(bound = true, error = null)
                    }
                }
                .addOnCompleteListener {
                    isDetecting.set(false)
                }
        } else {
            imageProxy.close()
        }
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
                lastFaceCount = lastDetectedFaceCount,
                errorMessage = error
            )
        )
    }

    companion object {
        private const val DETECTION_CHECK_INTERVAL_MS = 320L
    }
}
