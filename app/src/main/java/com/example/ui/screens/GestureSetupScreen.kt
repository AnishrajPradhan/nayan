package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.NayanSettings
import com.example.face.FaceGestureAnalyzer
import com.example.face.FaceGestureConfig
import com.example.face.FaceGestureEngine
import com.example.face.FaceGestureEvent
import com.example.ui.components.FaceGestureDiagram
import com.example.ui.components.HeadlessFaceGestureTracker
import com.example.ui.components.NayanModeTopBar
import com.example.ui.components.NayanOutlinedPillButton
import com.example.ui.components.NayanPrimaryPillButton
import com.example.ui.theme.NayanColors
import com.example.ui.theme.NayanTextStyles
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun GestureSetupScreen(
    settings: NayanSettings,
    faceAnalyzer: FaceGestureAnalyzer,
    onBackToHome: () -> Unit,
    onOpenSos: () -> Unit,
    onAnnounce: (String) -> Unit,
    onPrevious: () -> Unit,
    onSaveAndContinue: (
        eyebrowEnabled: Boolean,
        eyebrowSensitivity: Int,
        mouthEnabled: Boolean,
        mouthSensitivity: Int,
        headTurnEnabled: Boolean,
        headTurnSensitivity: Int
    ) -> Unit
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    var eyebrowEnabled by remember(settings.eyebrowEnabled) { mutableStateOf(settings.eyebrowEnabled) }
    var eyebrowSensitivity by remember(settings.eyebrowSensitivity) { mutableIntStateOf(settings.eyebrowSensitivity) }
    var mouthEnabled by remember(settings.mouthEnabled) { mutableStateOf(settings.mouthEnabled) }
    var mouthSensitivity by remember(settings.mouthSensitivity) { mutableIntStateOf(settings.mouthSensitivity) }
    var headTurnEnabled by remember(settings.headTurnEnabled) { mutableStateOf(settings.headTurnEnabled) }
    var headTurnSensitivity by remember(settings.headTurnSensitivity) { mutableIntStateOf(settings.headTurnSensitivity) }

    // Live camera "Try it" calibration state
    var isLiveTesting by remember { mutableStateOf(false) }
    val testEngine = remember { FaceGestureEngine() }
    var liveFaceDetected by remember { mutableStateOf(false) }
    var liveBrow by remember { mutableFloatStateOf(0f) }
    var liveMouth by remember { mutableFloatStateOf(0f) }
    var liveHead by remember { mutableFloatStateOf(0f) }
    var detectedGestureLabel by remember { mutableStateOf<String?>(null) }

    // Fallback animated preview if camera isn't available when Try it is tapped
    var demoStep by remember { mutableIntStateOf(0) }
    LaunchedEffect(demoStep) {
        if (demoStep > 0) {
            delay(850L)
            demoStep = if (demoStep < 3) demoStep + 1 else 0
        }
    }

    LaunchedEffect(detectedGestureLabel) {
        if (detectedGestureLabel != null) {
            delay(1_200L)
            detectedGestureLabel = null
        }
    }

    HeadlessFaceGestureTracker(
        enabled = isLiveTesting && hasCameraPermission,
        analyzer = faceAnalyzer,
        hasCameraPermission = hasCameraPermission,
        onObservation = { obs ->
            val result = testEngine.processFrame(
                observation = obs,
                config = FaceGestureConfig(
                    eyebrowEnabled = eyebrowEnabled,
                    eyebrowSensitivity = eyebrowSensitivity,
                    mouthEnabled = mouthEnabled,
                    mouthSensitivity = mouthSensitivity,
                    headTurnEnabled = headTurnEnabled,
                    headTurnSensitivity = headTurnSensitivity
                ),
                isPaused = false
            )
            liveFaceDetected = result.faceDetected
            liveBrow = result.browIntensity
            liveMouth = result.mouthIntensity
            liveHead = result.headTurnNormalized

            when (result.triggeredEvent) {
                FaceGestureEvent.BrowRaiseNext -> {
                    detectedGestureLabel = "Brow Raise ✓"
                    onAnnounce("Eyebrow raise detected")
                }

                FaceGestureEvent.MouthOpenSpeak -> {
                    detectedGestureLabel = "Mouth Open ✓"
                    onAnnounce("Mouth open detected")
                }

                FaceGestureEvent.HeadTurnSos -> {
                    detectedGestureLabel = "Head Turn ✓"
                    onAnnounce("Head turn detected")
                }

                else -> Unit
            }
        }
    )

    val targetBrow = if (isLiveTesting && liveFaceDetected) liveBrow else if (demoStep == 1) 1f else 0f
    val targetMouth = if (isLiveTesting && liveFaceDetected) liveMouth else if (demoStep == 2) 1f else 0f
    val targetHead = if (isLiveTesting && liveFaceDetected) liveHead else if (demoStep == 3) 1f else 0f

    val browProgress by animateFloatAsState(
        targetValue = targetBrow,
        animationSpec = tween(160),
        label = "brow_anim"
    )
    val mouthProgress by animateFloatAsState(
        targetValue = targetMouth,
        animationSpec = tween(160),
        label = "mouth_anim"
    )
    val headOffset by animateFloatAsState(
        targetValue = targetHead,
        animationSpec = tween(160),
        label = "head_anim"
    )

    val tryItBadgeText = when {
        detectedGestureLabel != null -> detectedGestureLabel.orEmpty()
        isLiveTesting && liveFaceDetected -> "Live — Try now"
        isLiveTesting -> "Look at camera…"
        demoStep == 1 -> "Brow Raise"
        demoStep == 2 -> "Mouth Open"
        demoStep == 3 -> "Head Turn"
        else -> "Try it"
    }
    val tryItBadgeBg = when {
        detectedGestureLabel != null -> NayanColors.OfflineContainer
        else -> NayanColors.AccentOrange
    }
    val tryItBadgeFg = when {
        detectedGestureLabel != null -> NayanColors.OnOfflineContainer
        else -> NayanColors.OnAccentOrange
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
            NayanModeTopBar(
                onBackClick = onBackToHome,
                onSosClick = onOpenSos
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Zone 1: Line-Art Face with Live Calibration Try it Tag
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = NayanColors.SurfaceContainer,
                    border = BorderStroke(
                        width = if (detectedGestureLabel != null) 2.dp else 1.dp,
                        color = if (detectedGestureLabel != null) NayanColors.OnOfflineContainer else NayanColors.OutlineVariant
                    ),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp, horizontal = 12.dp)
                    ) {
                        FaceGestureDiagram(
                            browLiftProgress = browProgress,
                            mouthOpenProgress = mouthProgress,
                            headTurnOffset = headOffset,
                            size = 88.dp,
                            modifier = Modifier.align(Alignment.Center)
                        )

                        Surface(
                            shape = CircleShape,
                            color = tryItBadgeBg,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .clip(CircleShape)
                                .clickable(role = Role.Button) {
                                    if (!hasCameraPermission) {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                        demoStep = 1
                                        onAnnounce("Testing gestures. Raise eyebrows, open mouth, turn head.")
                                    } else {
                                        isLiveTesting = !isLiveTesting
                                        testEngine.reset()
                                        if (isLiveTesting) {
                                            onAnnounce("Live gesture test active. Raise eyebrows, open mouth, or turn your head.")
                                        }
                                    }
                                }
                                .testTag("gesture_try_it_button")
                        ) {
                            Text(
                                text = tryItBadgeText,
                                style = NayanTextStyles.LabelSm,
                                color = tryItBadgeFg,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Zone 2: Gesture Toggles + Sensitivity Sliders
                GestureControlCard(
                    title = "Raise eyebrows: next phrase",
                    checked = eyebrowEnabled,
                    onCheckedChange = { eyebrowEnabled = it },
                    sensitivity = eyebrowSensitivity,
                    onSensitivityChange = { eyebrowSensitivity = it },
                    checkboxTag = "gesture_eyebrow_checkbox",
                    sliderTag = "gesture_eyebrow_slider"
                )

                GestureControlCard(
                    title = "Open mouth: speak phrase",
                    checked = mouthEnabled,
                    onCheckedChange = { mouthEnabled = it },
                    sensitivity = mouthSensitivity,
                    onSensitivityChange = { mouthSensitivity = it },
                    checkboxTag = "gesture_mouth_checkbox",
                    sliderTag = "gesture_mouth_slider"
                )

                GestureControlCard(
                    title = "Turn head: emergency alert",
                    checked = headTurnEnabled,
                    onCheckedChange = { headTurnEnabled = it },
                    sensitivity = headTurnSensitivity,
                    onSensitivityChange = { headTurnSensitivity = it },
                    checkboxTag = "gesture_head_checkbox",
                    sliderTag = "gesture_head_slider"
                )
            }

            // Zone 3: Outlined Previous / Dark Next Pill Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                NayanOutlinedPillButton(
                    text = stringResource(R.string.action_previous),
                    onClick = onPrevious,
                    modifier = Modifier.weight(1f),
                    testTagName = "gesture_previous_button"
                )
                NayanPrimaryPillButton(
                    text = stringResource(R.string.action_next),
                    onClick = {
                        isLiveTesting = false
                        onSaveAndContinue(
                            eyebrowEnabled,
                            eyebrowSensitivity,
                            mouthEnabled,
                            mouthSensitivity,
                            headTurnEnabled,
                            headTurnSensitivity
                        )
                    },
                    modifier = Modifier.weight(1f),
                    testTagName = "gesture_next_button"
                )
            }
        }
    }
}

@Composable
private fun GestureControlCard(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    sensitivity: Int,
    onSensitivityChange: (Int) -> Unit,
    checkboxTag: String,
    sliderTag: String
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
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = NayanTextStyles.BodyLg,
                    color = NayanColors.OnSurface,
                    modifier = Modifier.weight(1f)
                )
                Checkbox(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    colors = CheckboxDefaults.colors(
                        checkedColor = NayanColors.AccentOrange,
                        uncheckedColor = NayanColors.OnSurfaceVariant,
                        checkmarkColor = NayanColors.OnPrimary
                    ),
                    modifier = Modifier.testTag(checkboxTag)
                )
            }

            Slider(
                value = sensitivity.toFloat(),
                onValueChange = { onSensitivityChange(it.roundToInt().coerceIn(1, 5)) },
                valueRange = 1f..5f,
                steps = 3,
                enabled = checked,
                colors = SliderDefaults.colors(
                    thumbColor = NayanColors.AccentOrange,
                    activeTrackColor = NayanColors.AccentOrange,
                    inactiveTrackColor = NayanColors.SurfaceContainerHighest,
                    activeTickColor = NayanColors.OnAccentOrange.copy(alpha = 0.25f),
                    inactiveTickColor = NayanColors.OnSurfaceMuted.copy(alpha = 0.25f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(sliderTag)
            )
        }
    }
}
