package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CurrencyRupee
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Vaccines
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.components.NayanMediaAssets
import com.example.ui.components.NayanModeTopBar
import com.example.ui.components.NayanPrimaryPillButton
import com.example.ui.components.VisionCameraCaptureController
import com.example.ui.components.VisionOcrCameraSurface
import com.example.ui.components.rememberVisionCameraCaptureController
import com.example.ui.theme.NayanColors
import com.example.ui.theme.NayanTextStyles
import com.example.viewmodel.VisionReadingResult
import com.example.viewmodel.VisionScreenState
import com.example.viewmodel.VisionStatTile
import com.example.viewmodel.VisionSubMode
import com.example.viewmodel.VisionUiState
import com.example.vision.LiveOcrFrameResult
import com.example.vision.OcrTextRecognizer

@Composable
fun VisionScreen(
    state: VisionUiState,
    ocrRecognizer: OcrTextRecognizer,
    spokenGuidanceEnabled: Boolean,
    speechRate: Float,
    onBackToHome: () -> Unit,
    onOpenSos: () -> Unit,
    onSelectSubMode: (VisionSubMode) -> Unit,
    onToggleSpokenGuidance: () -> Unit,
    onToggleLiveRead: () -> Unit,
    onLiveOcrFrame: (LiveOcrFrameResult) -> Unit,
    onBeginCapture: () -> Unit,
    onImageCapturedForOcr: (Uri) -> Unit,
    onScanLiveFrameFallback: () -> Boolean,
    onCaptureError: (String) -> Unit,
    onResetToCamera: () -> Unit,
    onCycleSpeechRate: () -> Unit,
    onTogglePlayback: () -> Unit,
    onSelectSentence: (Int) -> Unit,
    onPreviousSentence: () -> Unit,
    onNextSentence: () -> Unit,
    onReplayReading: () -> Unit,
    onSaveResultToMemory: () -> Unit
) {
    val context = LocalContext.current
    val cameraController = rememberVisionCameraCaptureController()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasRequestedPermissionOnce by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onBeginCapture()
            onImageCapturedForOcr(uri)
        }
    }

    // Request CAMERA permission automatically once on opening Vision mode
    LaunchedEffect(Unit) {
        if (!hasCameraPermission && !hasRequestedPermissionOnce) {
            hasRequestedPermissionOnce = true
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Intercept system back when viewing scanning/error/result to return to Vision Camera first
    BackHandler(enabled = state.screenState != VisionScreenState.CAMERA) {
        onResetToCamera()
    }

    when (state.screenState) {
        VisionScreenState.CAMERA -> VisionCameraView(
            state = state,
            cameraController = cameraController,
            ocrRecognizer = ocrRecognizer,
            hasCameraPermission = hasCameraPermission,
            spokenGuidanceEnabled = spokenGuidanceEnabled,
            onBackToHome = onBackToHome,
            onOpenSos = onOpenSos,
            onSelectSubMode = onSelectSubMode,
            onToggleSpokenGuidance = onToggleSpokenGuidance,
            onToggleLiveRead = onToggleLiveRead,
            onLiveOcrFrame = onLiveOcrFrame,
            onReadLiveSnippetNow = { onScanLiveFrameFallback() },
            onRequestCameraPermission = {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            },
            onCaptureClick = {
                if (!hasCameraPermission) {
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                } else if (cameraController.isCameraReady) {
                    onBeginCapture()
                    cameraController.capturePhoto(
                        onSaved = { uri -> onImageCapturedForOcr(uri) },
                        onError = { msg ->
                            if (!onScanLiveFrameFallback()) {
                                onCaptureError(msg)
                            }
                        }
                    )
                } else if (!onScanLiveFrameFallback()) {
                    onCaptureError("Camera is unavailable on this device. Tap Gallery to scan a photo.")
                }
            },
            onPickGalleryPhoto = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
        )

        VisionScreenState.SCANNING -> VisionScanningView(
            state = state,
            cameraController = cameraController,
            ocrRecognizer = ocrRecognizer,
            hasCameraPermission = hasCameraPermission,
            onBackToHome = onBackToHome,
            onOpenSos = onOpenSos
        )

        VisionScreenState.BLURRY_ERROR -> VisionBlurryErrorView(
            state = state,
            cameraController = cameraController,
            ocrRecognizer = ocrRecognizer,
            hasCameraPermission = hasCameraPermission,
            onBackToHome = onBackToHome,
            onOpenSos = onOpenSos,
            onTryAgain = onResetToCamera
        )

        VisionScreenState.RESULT -> VisionReadingResultView(
            result = state.readingResult,
            activeSentenceIndex = state.activeSentenceIndex,
            activeWordStart = state.activeWordStart,
            activeWordEnd = state.activeWordEnd,
            highlightedWord = state.highlightedWord,
            isPlaying = state.isPlaying,
            savedToMemory = state.savedToMemory,
            speechRate = speechRate,
            onBackToHome = onBackToHome,
            onOpenSos = onOpenSos,
            onRetake = onResetToCamera,
            onCycleSpeechRate = onCycleSpeechRate,
            onTogglePlayback = onTogglePlayback,
            onSelectSentence = onSelectSentence,
            onPreviousSentence = onPreviousSentence,
            onNextSentence = onNextSentence,
            onReplayReading = onReplayReading,
            onSaveResultToMemory = onSaveResultToMemory
        )
    }
}

@Composable
private fun VisionCameraView(
    state: VisionUiState,
    cameraController: VisionCameraCaptureController,
    ocrRecognizer: OcrTextRecognizer,
    hasCameraPermission: Boolean,
    spokenGuidanceEnabled: Boolean,
    onBackToHome: () -> Unit,
    onOpenSos: () -> Unit,
    onSelectSubMode: (VisionSubMode) -> Unit,
    onToggleSpokenGuidance: () -> Unit,
    onToggleLiveRead: () -> Unit,
    onLiveOcrFrame: (LiveOcrFrameResult) -> Unit,
    onReadLiveSnippetNow: () -> Unit,
    onRequestCameraPermission: () -> Unit,
    onCaptureClick: () -> Unit,
    onPickGalleryPhoto: () -> Unit
) {
    val framingPillText = when {
        !hasCameraPermission -> stringResource(R.string.vision_allow_camera_prompt)
        state.liveTextDetected && state.liveSnippet.isNotBlank() ->
            if (state.liveReadEnabled) "Reading live: ${state.liveSnippet}" else "Ready: ${state.liveSnippet}"
        state.liveTextDetected -> stringResource(R.string.vision_text_detected_prompt)
        else -> state.subMode.framingPrompt
    }
    val framingPillBg = when {
        !hasCameraPermission -> NayanColors.WarningContainer
        state.liveTextDetected -> NayanColors.OfflineContainer
        else -> NayanColors.SurfaceContainer
    }
    val framingPillFg = when {
        !hasCameraPermission -> NayanColors.OnWarningContainer
        state.liveTextDetected -> NayanColors.OnOfflineContainer
        else -> NayanColors.OnSurface
    }
    val frameBorderColor = if (state.liveTextDetected) {
        NayanColors.AccentOrange
    } else {
        NayanColors.SurfaceContainer
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NayanColors.ScreenBackgroundBrush),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            // Zone 1: Full-Bleed Live CameraX Rear Viewfinder + Live ML Kit Text Presence Analyzer
            VisionOcrCameraSurface(
                controller = cameraController,
                ocrRecognizer = ocrRecognizer,
                hasCameraPermission = hasCameraPermission,
                enableLiveAnalysis = true,
                overrideImageUri = state.selectedImageUri,
                onLiveOcrFrame = onLiveOcrFrame,
                modifier = Modifier.fillMaxSize()
            )

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Shared Top Bar with translucent warm surface
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(NayanColors.SurfacePeach.copy(alpha = 0.92f))
                            .statusBarsPadding()
                    ) {
                        NayanModeTopBar(
                            onBackClick = onBackToHome,
                            onSosClick = onOpenSos,
                            translucentOverlay = true
                        )
                    }
                    HorizontalDivider(color = NayanColors.OutlineVariant, thickness = 1.dp)
                }

                // Zone 2: Center Framing Rectangle + Live Read Toggle + Torch Button
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    // Top-Left: Hands-Free Live Read Toggle for Signboards & Labels
                    Surface(
                        shape = CircleShape,
                        color = if (state.liveReadEnabled) {
                            NayanColors.AccentOrange
                        } else {
                            NayanColors.SurfaceContainer.copy(alpha = 0.92f)
                        },
                        border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(top = 12.dp)
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onToggleLiveRead)
                            .testTag("vision_live_read_toggle")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.GraphicEq,
                                contentDescription = null,
                                tint = if (state.liveReadEnabled) {
                                    NayanColors.OnAccentOrange
                                } else {
                                    NayanColors.OnSurface
                                },
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (state.liveReadEnabled) "Live Read: On" else "Live Read",
                                style = NayanTextStyles.LabelSm,
                                color = if (state.liveReadEnabled) {
                                    NayanColors.OnAccentOrange
                                } else {
                                    NayanColors.OnSurface
                                }
                            )
                        }
                    }

                    if (cameraController.hasFlashUnit) {
                        Surface(
                            shape = CircleShape,
                            color = if (cameraController.torchEnabled) {
                                NayanColors.AccentOrange
                            } else {
                                NayanColors.SurfaceContainer.copy(alpha = 0.92f)
                            },
                            border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 12.dp)
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button) { cameraController.toggleTorch() }
                                .testTag("vision_torch_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (cameraController.torchEnabled) {
                                        Icons.Outlined.FlashOn
                                    } else {
                                        Icons.Outlined.FlashOff
                                    },
                                    contentDescription = if (cameraController.torchEnabled) {
                                        "Turn flashlight off"
                                    } else {
                                        "Turn flashlight on"
                                    },
                                    tint = if (cameraController.torchEnabled) {
                                        NayanColors.OnAccentOrange
                                    } else {
                                        NayanColors.OnSurface
                                    },
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = framingPillBg,
                            border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .clip(CircleShape)
                                .then(
                                    when {
                                        !hasCameraPermission -> Modifier.clickable(
                                            role = Role.Button,
                                            onClick = onRequestCameraPermission
                                        )
                                        state.liveTextDetected -> Modifier.clickable(
                                            role = Role.Button,
                                            onClick = onReadLiveSnippetNow
                                        )
                                        else -> Modifier
                                    }
                                )
                                .testTag("vision_framing_status_pill")
                        ) {
                            Text(
                                text = framingPillText,
                                style = NayanTextStyles.LabelSm,
                                color = framingPillFg,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Box(
                            modifier = Modifier
                                .size(width = 256.dp, height = 192.dp)
                                .border(
                                    width = if (state.liveTextDetected) 3.dp else 2.dp,
                                    color = frameBorderColor,
                                    shape = RoundedCornerShape(20.dp)
                                )
                        )
                    }
                }

                // Zone 3: Segmented Pills + Shutter Control Row
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(NayanColors.SurfacePeach.copy(alpha = 0.95f))
                        .navigationBarsPadding()
                ) {
                    HorizontalDivider(color = NayanColors.OutlineVariant, thickness = 1.dp)

                    // Segmented Mode Pills (Read | Describe | Currency)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = NayanColors.SurfaceContainer,
                            border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                            shadowElevation = 1.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                VisionSubMode.entries.forEach { subMode ->
                                    val selected = state.subMode == subMode
                                    Surface(
                                        shape = CircleShape,
                                        color = if (selected) NayanColors.AccentOrange else NayanColors.SurfaceContainer,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clip(CircleShape)
                                            .clickable(role = Role.Button) { onSelectSubMode(subMode) }
                                            .testTag("vision_mode_${subMode.name.lowercase()}")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                        ) {
                                            Text(
                                                text = subMode.label,
                                                style = NayanTextStyles.LabelLg,
                                                color = if (selected) NayanColors.OnAccentOrange else NayanColors.OnSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Shutter Control Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Left: Spoken guidance toggle
                        Surface(
                            shape = CircleShape,
                            color = NayanColors.SurfaceContainer,
                            border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                            shadowElevation = 1.dp,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button, onClick = onToggleSpokenGuidance)
                                .testTag("vision_speaker_toggle")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (spokenGuidanceEnabled) {
                                        Icons.AutoMirrored.Outlined.VolumeUp
                                    } else {
                                        Icons.AutoMirrored.Outlined.VolumeOff
                                    },
                                    contentDescription = "Toggle spoken guidance",
                                    tint = NayanColors.OnSurface,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        // Center: 72dp Shutter Button -> captures live camera photo & runs ML Kit OCR
                        Surface(
                            shape = CircleShape,
                            color = NayanColors.Primary,
                            border = BorderStroke(4.dp, NayanColors.SurfaceContainer),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button, onClick = onCaptureClick)
                                .semantics { contentDescription = "Capture and read" }
                                .testTag("vision_shutter_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.PhotoCamera,
                                    contentDescription = null,
                                    tint = NayanColors.OnPrimary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }

                        // Right: Gallery Photo Picker -> runs real ML Kit OCR on chosen image
                        Surface(
                            shape = CircleShape,
                            color = NayanColors.SurfaceContainer,
                            border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                            shadowElevation = 1.dp,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button, onClick = onPickGalleryPhoto)
                                .testTag("vision_gallery_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.PhotoLibrary,
                                    contentDescription = "Upload from gallery",
                                    tint = NayanColors.OnSurface,
                                    modifier = Modifier.size(22.dp)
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
private fun VisionScanningView(
    state: VisionUiState,
    cameraController: VisionCameraCaptureController,
    ocrRecognizer: OcrTextRecognizer,
    hasCameraPermission: Boolean,
    onBackToHome: () -> Unit,
    onOpenSos: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "scanning_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NayanColors.ScreenBackgroundBrush),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            VisionOcrCameraSurface(
                controller = cameraController,
                ocrRecognizer = ocrRecognizer,
                hasCameraPermission = hasCameraPermission,
                enableLiveAnalysis = false,
                overrideImageUri = state.selectedImageUri,
                onLiveOcrFrame = {},
                modifier = Modifier.fillMaxSize()
            )

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(NayanColors.SurfacePeach.copy(alpha = 0.92f))
                            .statusBarsPadding()
                    ) {
                        NayanModeTopBar(
                            onBackClick = onBackToHome,
                            onSosClick = onOpenSos,
                            translucentOverlay = true
                        )
                    }
                    HorizontalDivider(color = NayanColors.OutlineVariant, thickness = 1.dp)
                }

                // Zone 2: Soft Pulsing Orange Bracket Outline + Scanning Tag
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = NayanColors.AccentOrange,
                        shadowElevation = 2.dp
                    ) {
                        Text(
                            text = "Scanning, hold steady",
                            style = NayanTextStyles.LabelSm,
                            color = NayanColors.OnAccentOrange,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .size(width = 256.dp, height = 192.dp)
                            .alpha(pulseAlpha)
                            .border(
                                width = 2.dp,
                                color = NayanColors.AccentOrange,
                                shape = RoundedCornerShape(20.dp)
                            )
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = 4.dp.toPx()
                            val arm = 24.dp.toPx()
                            val c = NayanColors.AccentOrange
                            drawLine(c, Offset(0f, 0f), Offset(arm, 0f), stroke, StrokeCap.Round)
                            drawLine(c, Offset(0f, 0f), Offset(0f, arm), stroke, StrokeCap.Round)
                            drawLine(c, Offset(size.width - arm, 0f), Offset(size.width, 0f), stroke, StrokeCap.Round)
                            drawLine(c, Offset(size.width, 0f), Offset(size.width, arm), stroke, StrokeCap.Round)
                            drawLine(c, Offset(0f, size.height), Offset(arm, size.height), stroke, StrokeCap.Round)
                            drawLine(c, Offset(0f, size.height - arm), Offset(0f, size.height), stroke, StrokeCap.Round)
                            drawLine(c, Offset(size.width - arm, size.height), Offset(size.width, size.height), stroke, StrokeCap.Round)
                            drawLine(c, Offset(size.width, size.height - arm), Offset(size.width, size.height), stroke, StrokeCap.Round)
                        }
                    }
                }

                // Zone 3: Disabled Scanning Status Pill
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(NayanColors.SurfacePeach.copy(alpha = 0.95f))
                        .navigationBarsPadding()
                ) {
                    HorizontalDivider(color = NayanColors.OutlineVariant, thickness = 1.dp)
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        NayanPrimaryPillButton(
                            text = "Scanning…",
                            onClick = {},
                            enabled = false,
                            modifier = Modifier.fillMaxWidth(),
                            testTagName = "vision_scanning_pill"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VisionBlurryErrorView(
    state: VisionUiState,
    cameraController: VisionCameraCaptureController,
    ocrRecognizer: OcrTextRecognizer,
    hasCameraPermission: Boolean,
    onBackToHome: () -> Unit,
    onOpenSos: () -> Unit,
    onTryAgain: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NayanColors.ScreenBackgroundBrush),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            VisionOcrCameraSurface(
                controller = cameraController,
                ocrRecognizer = ocrRecognizer,
                hasCameraPermission = hasCameraPermission,
                enableLiveAnalysis = false,
                overrideImageUri = state.selectedImageUri,
                imageAlpha = 0.75f,
                onLiveOcrFrame = {},
                modifier = Modifier.fillMaxSize()
            )

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(NayanColors.SurfacePeach.copy(alpha = 0.92f))
                            .statusBarsPadding()
                    ) {
                        NayanModeTopBar(
                            onBackClick = onBackToHome,
                            onSosClick = onOpenSos,
                            translucentOverlay = true
                        )
                    }
                    HorizontalDivider(color = NayanColors.OutlineVariant, thickness = 1.dp)
                }

                // Zone 2: Amber Warning Frame
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 256.dp, height = 192.dp)
                            .border(
                                width = 2.dp,
                                color = NayanColors.WarningContainer,
                                shape = RoundedCornerShape(20.dp)
                            )
                    )
                }

                // Zone 3: Amber Alert Card + Try Again Dark Pill
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(NayanColors.SurfacePeach.copy(alpha = 0.95f))
                        .navigationBarsPadding()
                ) {
                    HorizontalDivider(color = NayanColors.OutlineVariant, thickness = 1.dp)
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = NayanColors.WarningContainer,
                            border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                            shadowElevation = 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vision_blurry_alert")
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Warning,
                                    contentDescription = "Warning",
                                    tint = NayanColors.OnWarningContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = state.errorMessage,
                                    style = NayanTextStyles.BodyLg,
                                    color = NayanColors.OnWarningContainer
                                )
                            }
                        }

                        NayanPrimaryPillButton(
                            text = stringResource(R.string.action_try_again),
                            onClick = onTryAgain,
                            modifier = Modifier.fillMaxWidth(),
                            testTagName = "vision_try_again_button"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VisionReadingResultView(
    result: VisionReadingResult,
    activeSentenceIndex: Int,
    activeWordStart: Int,
    activeWordEnd: Int,
    highlightedWord: String,
    isPlaying: Boolean,
    savedToMemory: Boolean,
    speechRate: Float,
    onBackToHome: () -> Unit,
    onOpenSos: () -> Unit,
    onRetake: () -> Unit,
    onCycleSpeechRate: () -> Unit,
    onTogglePlayback: () -> Unit,
    onSelectSentence: (Int) -> Unit,
    onPreviousSentence: () -> Unit,
    onNextSentence: () -> Unit,
    onReplayReading: () -> Unit,
    onSaveResultToMemory: () -> Unit
) {
    val context = LocalContext.current
    var copiedNotice by remember(result) { mutableStateOf(false) }
    val speedLabel = when {
        speechRate < 0.9f -> "0.75x"
        speechRate < 1.15f -> "1x"
        speechRate < 1.4f -> "1.25x"
        else -> "1.5x"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NayanColors.ScreenBackgroundBrush)
            .safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Zone 1: Shared Top Bar + Rounded 30% Captured Image Header (Tap to Scan Again)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NayanModeTopBar(
                    onBackClick = onBackToHome,
                    onSosClick = onOpenSos
                )

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(144.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(role = Role.Button, onClick = onRetake)
                        .testTag("vision_result_header_image")
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AsyncImage(
                            model = result.capturedImageUri ?: NayanMediaAssets.VISION_MEDICINE_BOTTLE_URL,
                            contentDescription = "Captured label or document. Tap to scan again",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Surface(
                            shape = CircleShape,
                            color = NayanColors.SurfaceContainer.copy(alpha = 0.92f),
                            border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.vision_tap_to_scan_again),
                                style = NayanTextStyles.LabelSm,
                                color = NayanColors.OnSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Zone 2: Serif Reading Card with Live Spoken Word Highlight + 2x2 Stat Tile Grid
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = NayanColors.SurfaceContainer,
                    border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.testTag("vision_reading_text")
                        ) {
                            result.sentences.forEachIndexed { idx, sentence ->
                                val isCurrentSentence = idx == activeSentenceIndex
                                val annotatedSentence = buildAnnotatedString {
                                    if (isCurrentSentence &&
                                        activeWordStart >= 0 &&
                                        activeWordEnd <= sentence.length &&
                                        activeWordEnd > activeWordStart
                                    ) {
                                        append(sentence.substring(0, activeWordStart))
                                        withStyle(
                                            SpanStyle(
                                                background = NayanColors.ReadingHighlight,
                                                color = NayanColors.OnReadingHighlight
                                            )
                                        ) {
                                            append(sentence.substring(activeWordStart, activeWordEnd))
                                        }
                                        append(sentence.substring(activeWordEnd))
                                    } else if (isCurrentSentence && highlightedWord.isNotBlank()) {
                                        val matchIdx = sentence.indexOf(highlightedWord, ignoreCase = true)
                                        if (matchIdx >= 0) {
                                            append(sentence.substring(0, matchIdx))
                                            withStyle(
                                                SpanStyle(
                                                    background = NayanColors.ReadingHighlight,
                                                    color = NayanColors.OnReadingHighlight
                                                )
                                            ) {
                                                append(sentence.substring(matchIdx, matchIdx + highlightedWord.length))
                                            }
                                            append(sentence.substring(matchIdx + highlightedWord.length))
                                        } else {
                                            append(sentence)
                                        }
                                    } else {
                                        append(sentence)
                                    }
                                }

                                Text(
                                    text = annotatedSentence,
                                    style = NayanTextStyles.ReadingLg,
                                    color = if (isCurrentSentence) {
                                        NayanColors.OnSurface
                                    } else {
                                        NayanColors.OnSurfaceVariant
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(role = Role.Button) { onSelectSentence(idx) }
                                        .testTag("vision_sentence_$idx")
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = NayanColors.WarningContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = NayanColors.OnWarningContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = result.advisoryText,
                                    style = NayanTextStyles.LabelSm,
                                    color = NayanColors.OnWarningContainer
                                )
                            }
                        }

                        // Quick actions: Copy scanned text | Save to offline Memory
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (copiedNotice) NayanColors.OfflineContainer else NayanColors.SurfaceContainerLow,
                                border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                                modifier = Modifier
                                    .heightIn(min = 44.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button) {
                                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                            as? android.content.ClipboardManager
                                        val clip = android.content.ClipData.newPlainText(
                                            "Nayan Vision Text",
                                            result.sentences.joinToString(" ")
                                        )
                                        clipboard?.setPrimaryClip(clip)
                                        copiedNotice = true
                                    }
                                    .testTag("vision_copy_text_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = null,
                                        tint = if (copiedNotice) NayanColors.OnOfflineContainer else NayanColors.OnSurface,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (copiedNotice) "Copied" else "Copy text",
                                        style = NayanTextStyles.LabelSm,
                                        color = if (copiedNotice) NayanColors.OnOfflineContainer else NayanColors.OnSurface
                                    )
                                }
                            }

                            Surface(
                                shape = CircleShape,
                                color = if (savedToMemory) NayanColors.OfflineContainer else NayanColors.SurfaceContainerLow,
                                border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                                modifier = Modifier
                                    .heightIn(min = 44.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = !savedToMemory, role = Role.Button) {
                                        onSaveResultToMemory()
                                    }
                                    .testTag("vision_save_to_memory_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (savedToMemory) {
                                            Icons.Outlined.BookmarkAdded
                                        } else {
                                            Icons.Outlined.BookmarkAdd
                                        },
                                        contentDescription = null,
                                        tint = if (savedToMemory) NayanColors.OnOfflineContainer else NayanColors.OnSurface,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (savedToMemory) "Saved to Memory" else "Save to Memory",
                                        style = NayanTextStyles.LabelSm,
                                        color = if (savedToMemory) NayanColors.OnOfflineContainer else NayanColors.OnSurface
                                    )
                                }
                            }
                        }
                    }
                }

                // 2x2 Stat Tile Grid
                val statRows = result.stats.chunked(2)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    statRows.forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { stat ->
                                VisionStatCard(
                                    stat = stat,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // Zone 3: Playback Row
            Surface(
                shape = CircleShape,
                color = NayanColors.SurfaceContainer,
                border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = CircleShape,
                        color = NayanColors.SurfacePeach,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onCycleSpeechRate)
                            .testTag("playback_speed_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = speedLabel,
                                style = NayanTextStyles.LabelLg,
                                color = NayanColors.OnSurface
                            )
                        }
                    }

                    PlaybackCircleButton(
                        icon = Icons.Outlined.SkipPrevious,
                        contentDescription = "Previous sentence",
                        onClick = onPreviousSentence,
                        testTagName = "playback_previous_button"
                    )

                    Surface(
                        shape = CircleShape,
                        color = NayanColors.Primary,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onTogglePlayback)
                            .testTag("playback_toggle_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                contentDescription = if (isPlaying) "Pause reading" else "Play reading",
                                tint = NayanColors.OnPrimary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    PlaybackCircleButton(
                        icon = Icons.Outlined.SkipNext,
                        contentDescription = "Next sentence",
                        onClick = onNextSentence,
                        testTagName = "playback_next_button"
                    )

                    PlaybackCircleButton(
                        icon = Icons.Outlined.Replay,
                        contentDescription = "Replay reading",
                        onClick = onReplayReading,
                        testTagName = "playback_replay_button"
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaybackCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTagName: String
) {
    Surface(
        shape = CircleShape,
        color = NayanColors.SurfaceContainer,
        border = BorderStroke(1.dp, NayanColors.OutlineVariant),
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(testTagName)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = NayanColors.OnSurface,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun VisionStatCard(
    stat: VisionStatTile,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = when (stat.badgeColorSlot) {
        0 -> NayanColors.HeroPeach to NayanColors.OnHero
        1 -> NayanColors.HeroPink to NayanColors.OnHero
        2 -> NayanColors.OfflineContainer to NayanColors.OnOfflineContainer
        else -> NayanColors.WarningContainer to NayanColors.OnWarningContainer
    }
    val icon = when (stat.iconKey) {
        "medication" -> Icons.Outlined.Medication
        "science" -> Icons.Outlined.Science
        "pill" -> Icons.Outlined.Vaccines
        "schedule" -> Icons.Outlined.Schedule
        "currency" -> Icons.Outlined.CurrencyRupee
        "check" -> Icons.Outlined.CheckCircle
        "info" -> Icons.Outlined.Info
        else -> Icons.Outlined.Visibility
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = NayanColors.SurfaceContainer,
        border = BorderStroke(1.dp, NayanColors.OutlineVariant),
        shadowElevation = 1.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stat.label,
                    style = NayanTextStyles.LabelSm,
                    color = NayanColors.OnSurfaceMuted
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(bg)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = stat.value,
                style = NayanTextStyles.TitleLg.copy(fontFeatureSettings = "tnum"),
                color = NayanColors.OnSurface
            )
        }
    }
}
