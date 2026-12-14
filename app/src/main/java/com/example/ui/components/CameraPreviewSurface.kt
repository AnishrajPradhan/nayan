package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.view.ViewGroup
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.face.FaceGestureAnalyzer
import com.example.face.FaceGestureObservation
import com.example.ui.theme.NayanColors
import com.example.vision.OcrTextRecognizer
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

@Stable
class VisionCameraCaptureController(private val appContext: Context) {
    internal var imageCapture: ImageCapture? = null
    internal var boundCamera: Camera? = null

    var isCameraReady by mutableStateOf(false)
        internal set

    var hasFlashUnit by mutableStateOf(false)
        internal set

    var torchEnabled by mutableStateOf(false)
        internal set

    fun toggleTorch() {
        val cam = boundCamera ?: return
        if (!cam.cameraInfo.hasFlashUnit()) return
        val next = !torchEnabled
        cam.cameraControl.enableTorch(next)
        torchEnabled = next
    }

    fun capturePhoto(
        onSaved: (Uri) -> Unit,
        onError: (String) -> Unit
    ) {
        val capture = imageCapture
        if (capture == null || !isCameraReady) {
            onError("Camera is not ready yet. Please try again.")
            return
        }

        val outputFile = File(appContext.cacheDir, "nayan_ocr_${System.currentTimeMillis()}.jpg")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(outputFile).build()
        val mainExecutor = ContextCompat.getMainExecutor(appContext)

        capture.takePicture(
            outputOptions,
            mainExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    val savedUri = outputFileResults.savedUri ?: Uri.fromFile(outputFile)
                    onSaved(savedUri)
                }

                override fun onError(exception: ImageCaptureException) {
                    onError(exception.message ?: "Could not capture image. Hold steady and try again.")
                }
            }
        )
    }

    internal fun clear() {
        imageCapture = null
        boundCamera = null
        isCameraReady = false
        hasFlashUnit = false
        torchEnabled = false
    }
}

@Composable
fun rememberVisionCameraCaptureController(): VisionCameraCaptureController {
    val appContext = LocalContext.current.applicationContext
    return remember(appContext) { VisionCameraCaptureController(appContext) }
}

/**
 * Full CameraX surface for Vision OCR: binds Preview + ImageCapture + throttled live ImageAnalysis
 * using ML Kit Text Recognition when CAMERA permission is granted.
 */
@Composable
fun VisionOcrCameraSurface(
    controller: VisionCameraCaptureController,
    ocrRecognizer: OcrTextRecognizer,
    hasCameraPermission: Boolean,
    enableLiveAnalysis: Boolean,
    overrideImageUri: Uri? = null,
    imageAlpha: Float = 1f,
    onLiveOcrFrame: (com.example.vision.LiveOcrFrameResult) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val lastAnalyzedTimestamp = remember { AtomicLong(0L) }
    var bindFailed by remember(hasCameraPermission) { mutableStateOf(false) }
    var boundKey by remember { mutableStateOf<String?>(null) }
    val latestOnLiveOcrFrame = androidx.compose.runtime.rememberUpdatedState(onLiveOcrFrame)

    DisposableEffect(Unit) {
        onDispose {
            analysisExecutor.shutdown()
            controller.clear()
        }
    }

    Box(modifier = modifier.background(NayanColors.SurfacePeach)) {
        // Fallback / selected photo preview layer underneath
        AsyncImage(
            model = overrideImageUri ?: NayanMediaAssets.VISION_MEDICINE_BOTTLE_URL,
            contentDescription = "Camera viewfinder preview",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(imageAlpha)
        )

        if (overrideImageUri == null && hasCameraPermission && !bindFailed) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    }
                },
                update = { previewView ->
                    val targetKey = "$hasCameraPermission:$enableLiveAnalysis"
                    if (boundKey == targetKey) return@AndroidView
                    boundKey = targetKey

                    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                    cameraProviderFuture.addListener(
                        {
                            try {
                                val cameraProvider = cameraProviderFuture.get()
                                val selector = when {
                                    cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) ->
                                        CameraSelector.DEFAULT_BACK_CAMERA
                                    cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) ->
                                        CameraSelector.DEFAULT_FRONT_CAMERA
                                    else -> null
                                }

                                if (selector == null) {
                                    bindFailed = true
                                    boundKey = null
                                    controller.clear()
                                    return@addListener
                                }

                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }

                                val imageCapture = ImageCapture.Builder()
                                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                    .build()

                                cameraProvider.unbindAll()

                                val camera = if (enableLiveAnalysis) {
                                    val imageAnalysis = ImageAnalysis.Builder()
                                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                        .build()
                                    val mainExecutor = ContextCompat.getMainExecutor(context)
                                    imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                                        val now = SystemClock.elapsedRealtime()
                                        if (now - lastAnalyzedTimestamp.get() < 850L) {
                                            imageProxy.close()
                                            return@setAnalyzer
                                        }
                                        lastAnalyzedTimestamp.set(now)
                                        ocrRecognizer.analyzeLiveFrame(imageProxy) { frameResult ->
                                            mainExecutor.execute {
                                                latestOnLiveOcrFrame.value(frameResult)
                                            }
                                        }
                                    }
                                    cameraProvider.bindToLifecycle(
                                        lifecycleOwner,
                                        selector,
                                        preview,
                                        imageCapture,
                                        imageAnalysis
                                    )
                                } else {
                                    cameraProvider.bindToLifecycle(
                                        lifecycleOwner,
                                        selector,
                                        preview,
                                        imageCapture
                                    )
                                }

                                controller.imageCapture = imageCapture
                                controller.boundCamera = camera
                                controller.hasFlashUnit = camera.cameraInfo.hasFlashUnit()
                                controller.isCameraReady = true
                            } catch (_: Exception) {
                                bindFailed = true
                                boundKey = null
                                controller.clear()
                            }
                        },
                        ContextCompat.getMainExecutor(context)
                    )
                },
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(imageAlpha)
            )

            DisposableEffect(lifecycleOwner, hasCameraPermission) {
                onDispose {
                    try {
                        ProcessCameraProvider.getInstance(context).get().unbindAll()
                    } catch (_: Exception) {
                        // Safe no-op
                    }
                    controller.clear()
                }
            }
        }
    }
}

/**
 * Lightweight CameraX preview surface used by Face Control and Memory screens.
 */
@Composable
fun NayanCameraPreviewSurface(
    fallbackImageUrl: String,
    contentDescription: String,
    useFrontCamera: Boolean = false,
    preferLiveCamera: Boolean = false,
    overrideImageUri: Uri? = null,
    imageAlpha: Float = 1f,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val hasCameraPermission = remember(context, preferLiveCamera) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
    }
    var cameraAvailable by remember(useFrontCamera, preferLiveCamera, hasCameraPermission) {
        mutableStateOf(preferLiveCamera && hasCameraPermission)
    }

    Box(
        modifier = modifier
            .background(NayanColors.SurfacePeach)
    ) {
        AsyncImage(
            model = overrideImageUri ?: fallbackImageUrl,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(imageAlpha)
        )

        if (overrideImageUri == null && cameraAvailable) {
            val cameraSelector = if (useFrontCamera) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }

            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                },
                update = { previewView ->
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                    cameraProviderFuture.addListener(
                        {
                            try {
                                val cameraProvider = cameraProviderFuture.get()
                                if (cameraProvider.hasCamera(cameraSelector)) {
                                    val preview = Preview.Builder().build().also {
                                        it.surfaceProvider = previewView.surfaceProvider
                                    }
                                    cameraProvider.unbindAll()
                                    cameraProvider.bindToLifecycle(
                                        lifecycleOwner,
                                        cameraSelector,
                                        preview
                                    )
                                } else {
                                    cameraAvailable = false
                                }
                            } catch (_: Exception) {
                                cameraAvailable = false
                            }
                        },
                        ContextCompat.getMainExecutor(context)
                    )
                },
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(imageAlpha)
            )

            DisposableEffect(lifecycleOwner, useFrontCamera) {
                onDispose {
                    try {
                        ProcessCameraProvider.getInstance(context).get().unbindAll()
                    } catch (_: Exception) {
                        // Safe no-op if provider not yet resolved
                    }
                }
            }
        }
    }
}

/**
 * Front-camera CameraX Preview + throttled ML Kit Face Detection ImageAnalysis surface for
 * Face Control Live tracking.
 */
@Composable
fun FaceTrackingCameraSurface(
    analyzer: FaceGestureAnalyzer,
    hasCameraPermission: Boolean,
    onObservation: (FaceGestureObservation) -> Unit,
    onCameraActiveChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val lastAnalyzedMs = remember { AtomicLong(0L) }
    var bindFailed by remember(hasCameraPermission) { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            analysisExecutor.shutdown()
            onCameraActiveChanged(false)
        }
    }

    Box(modifier = modifier.background(NayanColors.SurfacePeach)) {
        AsyncImage(
            model = NayanMediaAssets.FACE_TRACKING_PREVIEW_URL,
            contentDescription = "Front camera face tracking",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        if (hasCameraPermission && !bindFailed) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    }
                },
                update = { previewView ->
                    val providerFuture = ProcessCameraProvider.getInstance(context)
                    providerFuture.addListener(
                        {
                            try {
                                val provider = providerFuture.get()
                                val useFront = provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                                val selector = when {
                                    useFront -> CameraSelector.DEFAULT_FRONT_CAMERA
                                    provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) ->
                                        CameraSelector.DEFAULT_BACK_CAMERA
                                    else -> null
                                }
                                if (selector == null) {
                                    bindFailed = true
                                    onCameraActiveChanged(false)
                                    return@addListener
                                }

                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                val imageAnalysis = ImageAnalysis.Builder()
                                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                    .build()
                                val mainExecutor = ContextCompat.getMainExecutor(context)

                                imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                                    val now = SystemClock.elapsedRealtime()
                                    if (now - lastAnalyzedMs.get() < 120L) {
                                        imageProxy.close()
                                        return@setAnalyzer
                                    }
                                    lastAnalyzedMs.set(now)
                                    analyzer.analyzeFrame(
                                        imageProxy = imageProxy,
                                        mirrorHorizontally = useFront
                                    ) { obs ->
                                        mainExecutor.execute { onObservation(obs) }
                                    }
                                }

                                provider.unbindAll()
                                provider.bindToLifecycle(
                                    lifecycleOwner,
                                    selector,
                                    preview,
                                    imageAnalysis
                                )
                                onCameraActiveChanged(true)
                            } catch (_: Exception) {
                                bindFailed = true
                                onCameraActiveChanged(false)
                            }
                        },
                        ContextCompat.getMainExecutor(context)
                    )
                },
                modifier = Modifier.fillMaxSize()
            )

            DisposableEffect(lifecycleOwner, hasCameraPermission) {
                onDispose {
                    try {
                        ProcessCameraProvider.getInstance(context).get().unbindAll()
                    } catch (_: Exception) {
                        // Safe no-op
                    }
                    onCameraActiveChanged(false)
                }
            }
        }
    }
}

/**
 * Headless front-camera CameraX ImageAnalysis tracker (no Preview surface) used for:
 * - Hands-free Paused wakeup ("Look left then right to resume")
 * - Live Gesture Setup ("Try it" real-time calibration)
 * - Hands-free Home Mode Selection navigation
 */
@Composable
fun HeadlessFaceGestureTracker(
    enabled: Boolean,
    analyzer: FaceGestureAnalyzer,
    hasCameraPermission: Boolean,
    onObservation: (FaceGestureObservation) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val lastAnalyzedMs = remember { AtomicLong(0L) }

    DisposableEffect(Unit) {
        onDispose {
            analysisExecutor.shutdown()
        }
    }

    DisposableEffect(enabled, hasCameraPermission, lifecycleOwner) {
        if (enabled && hasCameraPermission) {
            val providerFuture = ProcessCameraProvider.getInstance(context)
            providerFuture.addListener(
                {
                    try {
                        val provider = providerFuture.get()
                        val useFront = provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                        val selector = when {
                            useFront -> CameraSelector.DEFAULT_FRONT_CAMERA
                            provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) ->
                                CameraSelector.DEFAULT_BACK_CAMERA
                            else -> null
                        } ?: return@addListener

                        val imageAnalysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                        val mainExecutor = ContextCompat.getMainExecutor(context)

                        imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                            val now = SystemClock.elapsedRealtime()
                            if (now - lastAnalyzedMs.get() < 130L) {
                                imageProxy.close()
                                return@setAnalyzer
                            }
                            lastAnalyzedMs.set(now)
                            analyzer.analyzeFrame(
                                imageProxy = imageProxy,
                                mirrorHorizontally = useFront
                            ) { obs ->
                                mainExecutor.execute { onObservation(obs) }
                            }
                        }

                        provider.unbindAll()
                        provider.bindToLifecycle(lifecycleOwner, selector, imageAnalysis)
                    } catch (_: Exception) {
                        // Graceful no-op if camera hardware is unavailable
                    }
                },
                ContextCompat.getMainExecutor(context)
            )
        }

        onDispose {
            if (enabled && hasCameraPermission) {
                try {
                    ProcessCameraProvider.getInstance(context).get().unbindAll()
                } catch (_: Exception) {
                    // Safe no-op
                }
            }
        }
    }
}

