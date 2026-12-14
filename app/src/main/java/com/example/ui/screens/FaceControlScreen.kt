package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Healing
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.face.FaceGestureAnalyzer
import com.example.face.FaceGestureObservation
import com.example.ui.components.FaceTrackingCameraSurface
import com.example.ui.components.FaceTrackingLandmarkOverlay
import com.example.ui.components.HeadlessFaceGestureTracker
import com.example.ui.components.NayanModeTopBar
import com.example.ui.components.NayanOutlinedPillButton
import com.example.ui.theme.NayanColors
import com.example.ui.theme.NayanTextStyles
import com.example.viewmodel.FaceBoardMode
import com.example.viewmodel.FaceControlUiState
import com.example.viewmodel.FaceNavDestination
import com.example.viewmodel.FacePhrase

@Composable
fun FaceControlScreen(
    state: FaceControlUiState,
    faceAnalyzer: FaceGestureAnalyzer,
    onBackToHome: () -> Unit,
    onOpenSos: () -> Unit,
    onOpenGestureSetup: () -> Unit,
    onSelectBoardMode: (FaceBoardMode) -> Unit,
    onSelectPhrase: (Int) -> Unit,
    onSelectNavDestination: (FaceNavDestination) -> Unit,
    onBrowRaiseNext: () -> Unit,
    onMouthOpenActivate: () -> Unit,
    onFaceObservation: (FaceGestureObservation) -> Unit,
    onCameraActiveChanged: (Boolean) -> Unit,
    onPause: () -> Unit,
    onLookLeft: () -> Unit,
    onResume: () -> Unit
) {
    val context = LocalContext.current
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

    LaunchedEffect(Unit) {
        if (!hasCameraPermission && !hasRequestedPermissionOnce) {
            hasRequestedPermissionOnce = true
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (state.isPaused) {
        FaceControlPausedView(
            resumeLeftSeen = state.resumeLeftSeen,
            faceAnalyzer = faceAnalyzer,
            hasCameraPermission = hasCameraPermission,
            onFaceObservation = onFaceObservation,
            onBackToHome = onBackToHome,
            onOpenSos = onOpenSos,
            onLookLeft = onLookLeft,
            onResume = onResume
        )
    } else {
        FaceControlLiveView(
            state = state,
            faceAnalyzer = faceAnalyzer,
            hasCameraPermission = hasCameraPermission,
            onRequestCameraPermission = {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            },
            onFaceObservation = onFaceObservation,
            onCameraActiveChanged = onCameraActiveChanged,
            onBackToHome = onBackToHome,
            onOpenSos = onOpenSos,
            onOpenGestureSetup = onOpenGestureSetup,
            onSelectBoardMode = onSelectBoardMode,
            onSelectPhrase = onSelectPhrase,
            onSelectNavDestination = onSelectNavDestination,
            onBrowRaiseNext = onBrowRaiseNext,
            onMouthOpenActivate = onMouthOpenActivate,
            onPause = onPause
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FaceControlLiveView(
    state: FaceControlUiState,
    faceAnalyzer: FaceGestureAnalyzer,
    hasCameraPermission: Boolean,
    onRequestCameraPermission: () -> Unit,
    onFaceObservation: (FaceGestureObservation) -> Unit,
    onCameraActiveChanged: (Boolean) -> Unit,
    onBackToHome: () -> Unit,
    onOpenSos: () -> Unit,
    onOpenGestureSetup: () -> Unit,
    onSelectBoardMode: (FaceBoardMode) -> Unit,
    onSelectPhrase: (Int) -> Unit,
    onSelectNavDestination: (FaceNavDestination) -> Unit,
    onBrowRaiseNext: () -> Unit,
    onMouthOpenActivate: () -> Unit,
    onPause: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "face_landmark_pulse")
    val landmarkJitter by infiniteTransition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "landmark_jitter"
    )

    val statusText = when {
        !hasCameraPermission -> stringResource(R.string.vision_allow_camera_prompt)
        state.sosHoldProgress > 0.12f -> stringResource(R.string.face_hold_sos_warning)
        state.activeGestureBadge != null -> state.activeGestureBadge
        state.cameraActive && state.faceDetected -> stringResource(R.string.face_tracking_active)
        state.cameraActive && !state.faceDetected -> stringResource(R.string.face_align_prompt)
        else -> stringResource(R.string.face_tracking_active)
    }
    val statusBg = when {
        !hasCameraPermission -> NayanColors.WarningContainer
        state.sosHoldProgress > 0.12f -> NayanColors.Sos
        state.activeGestureBadge != null -> NayanColors.OfflineContainer
        else -> NayanColors.SurfaceContainer
    }
    val statusFg = when {
        !hasCameraPermission -> NayanColors.OnWarningContainer
        state.sosHoldProgress > 0.12f -> NayanColors.OnSos
        state.activeGestureBadge != null -> NayanColors.OnOfflineContainer
        else -> NayanColors.OnSurface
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
            // Zone 1: Shared Top Bar + Rounded Top 30% Front Camera Panel
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NayanModeTopBar(
                    onBackClick = onBackToHome,
                    onSosClick = onOpenSos
                )

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(
                        width = if (state.sosHoldProgress > 0.12f) 2.dp else 1.dp,
                        color = if (state.sosHoldProgress > 0.12f) NayanColors.Sos else NayanColors.OutlineVariant
                    ),
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        FaceTrackingCameraSurface(
                            analyzer = faceAnalyzer,
                            hasCameraPermission = hasCameraPermission,
                            onObservation = onFaceObservation,
                            onCameraActiveChanged = onCameraActiveChanged,
                            modifier = Modifier.fillMaxSize()
                        )

                        // Live 7-dot orange face landmark overlay (tracks real face when detected)
                        if (state.liveLandmarks.isNotEmpty()) {
                            FaceTrackingLandmarkOverlay(
                                liveLandmarks = state.liveLandmarks,
                                imageAspectRatio = state.imageAspectRatio,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else if (!state.cameraActive) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                FaceTrackingLandmarkOverlay(
                                    pulseOffset = landmarkJitter,
                                    size = 96.dp
                                )
                            }
                        }

                        // Top-left board mode segmented switch (Responses | Navigate)
                        Surface(
                            shape = CircleShape,
                            color = NayanColors.SurfaceContainer.copy(alpha = 0.94f),
                            border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                            shadowElevation = 1.dp,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(2.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BoardModePillChip(
                                    label = "Responses",
                                    selected = state.boardMode == FaceBoardMode.RESPONSES,
                                    onClick = { onSelectBoardMode(FaceBoardMode.RESPONSES) },
                                    testTagName = "face_board_responses"
                                )
                                BoardModePillChip(
                                    label = "Navigate",
                                    selected = state.boardMode == FaceBoardMode.NAVIGATE,
                                    onClick = { onSelectBoardMode(FaceBoardMode.NAVIGATE) },
                                    testTagName = "face_board_navigate"
                                )
                            }
                        }

                        // Bottom-left live tracking / gesture status badge
                        Surface(
                            shape = CircleShape,
                            color = statusBg,
                            border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                            shadowElevation = 1.dp,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(8.dp)
                                .clip(CircleShape)
                                .then(
                                    if (!hasCameraPermission) {
                                        Modifier.clickable(role = Role.Button, onClick = onRequestCameraPermission)
                                    } else {
                                        Modifier
                                    }
                                )
                                .testTag("face_tracking_status_badge")
                        ) {
                            Text(
                                text = statusText,
                                style = NayanTextStyles.LabelSm,
                                color = statusFg,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }

                        // Bottom-right Gesture Setup shortcut pill
                        Surface(
                            shape = CircleShape,
                            color = NayanColors.SurfaceContainer,
                            border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                            shadowElevation = 1.dp,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button, onClick = onOpenGestureSetup)
                                .testTag("face_open_gesture_setup")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = "Gesture setup",
                                    tint = NayanColors.OnSurface,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Gestures",
                                    style = NayanTextStyles.LabelSm,
                                    color = NayanColors.OnSurface
                                )
                            }
                        }

                        // Live SOS hold indicator bar at top edge when head turn is held
                        androidx.compose.animation.AnimatedVisibility(
                            visible = state.sosHoldProgress > 0.08f,
                            modifier = Modifier.align(Alignment.TopCenter)
                        ) {
                            LinearProgressIndicator(
                                progress = { state.sosHoldProgress },
                                color = NayanColors.Sos,
                                trackColor = NayanColors.SosScrim,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                            )
                        }
                    }
                }
            }

            // Zone 2: 2-Column Phrase or Navigation Tiles + Interactive Gesture Chips
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                if (state.boardMode == FaceBoardMode.RESPONSES) {
                    val rows = state.phrases.chunked(2)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        rows.forEachIndexed { rowIdx, pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEachIndexed { colIdx, phrase ->
                                    val idx = rowIdx * 2 + colIdx
                                    FaceActionTileButton(
                                        label = phrase.label,
                                        icon = iconForKey(phrase.iconKey),
                                        badgeSlot = phrase.badgeSlot,
                                        isFocused = state.focusedIndex == idx,
                                        onClick = { onSelectPhrase(idx) },
                                        testTagName = "phrase_tile_${phrase.id}",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val navRows = state.navDestinations.chunked(2)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        navRows.forEachIndexed { rowIdx, pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEachIndexed { colIdx, dest ->
                                    val idx = rowIdx * 2 + colIdx
                                    FaceActionTileButton(
                                        label = dest.label,
                                        icon = iconForKey(dest.iconKey),
                                        badgeSlot = dest.badgeSlot,
                                        isFocused = state.navFocusedIndex == idx,
                                        onClick = { onSelectNavDestination(dest) },
                                        testTagName = "nav_tile_${dest.id}",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Gesture Chips with small colored square at left (live feedback + manual tap fallback)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GestureChipPill(
                        swatchColor = NayanColors.HeroPeach,
                        label = "Brow Raise: Next",
                        highlighted = state.activeGestureBadge?.startsWith("Brow") == true,
                        onClick = onBrowRaiseNext,
                        testTagName = "chip_brow_raise"
                    )
                    GestureChipPill(
                        swatchColor = NayanColors.OfflineContainer,
                        label = if (state.boardMode == FaceBoardMode.RESPONSES) {
                            "Mouth Open: Speak"
                        } else {
                            "Mouth Open: Open"
                        },
                        highlighted = state.activeGestureBadge?.startsWith("Mouth") == true,
                        onClick = onMouthOpenActivate,
                        testTagName = "chip_mouth_open"
                    )
                    GestureChipPill(
                        swatchColor = NayanColors.SosScrim,
                        label = "Head Turn: SOS",
                        highlighted = state.sosHoldProgress > 0.12f || state.activeGestureBadge?.startsWith("Head") == true,
                        onClick = onOpenSos,
                        testTagName = "chip_head_turn"
                    )
                }
            }

            // Zone 3: Outlined Pill Pause Button
            NayanOutlinedPillButton(
                text = stringResource(R.string.action_pause),
                onClick = onPause,
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Pause,
                        contentDescription = null,
                        tint = NayanColors.OnSurface,
                        modifier = Modifier.size(20.dp)
                    )
                },
                testTagName = "face_pause_button"
            )
        }
    }
}

@Composable
private fun BoardModePillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTagName: String
) {
    Surface(
        shape = CircleShape,
        color = if (selected) NayanColors.Primary else Color.Transparent,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(role = Role.Tab, onClick = onClick)
            .testTag(testTagName)
    ) {
        Text(
            text = label,
            style = NayanTextStyles.LabelSm,
            color = if (selected) NayanColors.OnPrimary else NayanColors.OnSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun FaceActionTileButton(
    label: String,
    icon: ImageVector,
    badgeSlot: Int,
    isFocused: Boolean,
    onClick: () -> Unit,
    testTagName: String,
    modifier: Modifier = Modifier
) {
    val (badgeBg, badgeFg) = when (badgeSlot) {
        0 -> NayanColors.AccentOrange to NayanColors.OnAccentOrange
        1 -> NayanColors.HeroPeach to NayanColors.OnHero
        2 -> NayanColors.HeroPink to NayanColors.OnHero
        3 -> NayanColors.WarningContainer to NayanColors.OnWarningContainer
        4 -> NayanColors.OfflineContainer to NayanColors.OnOfflineContainer
        else -> NayanColors.SosScrim to NayanColors.OnSosScrim
    }

    val shape = RoundedCornerShape(20.dp)
    Surface(
        shape = shape,
        color = if (isFocused) NayanColors.PrimaryContainer else NayanColors.SurfaceContainer,
        border = if (isFocused) {
            BorderStroke(2.5.dp, NayanColors.AccentOrange)
        } else {
            BorderStroke(1.dp, NayanColors.OutlineVariant)
        },
        shadowElevation = 1.dp,
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = isFocused }
            .testTag(testTagName)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(badgeBg)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = badgeFg,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = label,
                style = NayanTextStyles.LabelLg,
                color = NayanColors.OnSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun iconForKey(iconKey: String): ImageVector = when (iconKey) {
    "water_drop" -> Icons.Outlined.WaterDrop
    "medication" -> Icons.Outlined.Medication
    "healing" -> Icons.Outlined.Healing
    "call" -> Icons.Outlined.Call
    "check_circle" -> Icons.Outlined.CheckCircle
    "visibility" -> Icons.Outlined.Visibility
    "schedule" -> Icons.Outlined.Schedule
    "edit" -> Icons.Outlined.Edit
    "tune" -> Icons.Outlined.Tune
    "pause" -> Icons.Outlined.Pause
    "home" -> Icons.Outlined.Home
    else -> Icons.Outlined.Cancel
}

@Composable
private fun GestureChipPill(
    swatchColor: Color,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    testTagName: String
) {
    Surface(
        shape = CircleShape,
        color = if (highlighted) NayanColors.PrimaryContainer else NayanColors.SurfaceContainer,
        border = if (highlighted) {
            BorderStroke(2.dp, NayanColors.AccentOrange)
        } else {
            BorderStroke(1.dp, NayanColors.OutlineVariant)
        },
        shadowElevation = 1.dp,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(testTagName)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(swatchColor)
            )
            Text(
                text = label,
                style = NayanTextStyles.LabelSm,
                color = NayanColors.OnSurface
            )
        }
    }
}

@Composable
private fun FaceControlPausedView(
    resumeLeftSeen: Boolean,
    faceAnalyzer: FaceGestureAnalyzer,
    hasCameraPermission: Boolean,
    onFaceObservation: (FaceGestureObservation) -> Unit,
    onBackToHome: () -> Unit,
    onOpenSos: () -> Unit,
    onLookLeft: () -> Unit,
    onResume: () -> Unit
) {
    // Silent front-camera tracking so turning head left then right resumes hands-free
    HeadlessFaceGestureTracker(
        enabled = true,
        analyzer = faceAnalyzer,
        hasCameraPermission = hasCameraPermission,
        onObservation = onFaceObservation
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NayanColors.ScreenBackgroundBrush)
            .clickable(onClick = onResume)
            .safeDrawingPadding()
            .testTag("face_paused_screen"),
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

            // Centered Snoozed Pattern Card
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = NayanColors.SurfaceContainer,
                    border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Paused",
                                style = NayanTextStyles.ScreenTitle,
                                color = NayanColors.OnSurface
                            )
                            Text(
                                text = if (resumeLeftSeen) {
                                    "Now look right to resume"
                                } else {
                                    "Look left then right to resume"
                                },
                                style = NayanTextStyles.BodyLg,
                                color = NayanColors.OnSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (resumeLeftSeen) NayanColors.OfflineContainer else NayanColors.SurfacePeach,
                                border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                                shadowElevation = 1.dp,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button, onClick = onLookLeft)
                                    .testTag("face_paused_look_left")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                        contentDescription = "Look left",
                                        tint = if (resumeLeftSeen) NayanColors.OnOfflineContainer else NayanColors.OnSurface,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }

                            Surface(
                                shape = CircleShape,
                                color = NayanColors.AccentOrange,
                                shadowElevation = 1.dp,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button, onClick = onResume)
                                    .testTag("face_paused_look_right")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                        contentDescription = "Look right",
                                        tint = NayanColors.OnAccentOrange,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Footer Note
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Tap anywhere to resume",
                    style = NayanTextStyles.BodyMd,
                    color = NayanColors.OnSurface
                )
            }
        }
    }
}
