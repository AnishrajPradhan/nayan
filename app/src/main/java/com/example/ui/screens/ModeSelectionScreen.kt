package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.face.FaceGestureAnalyzer
import com.example.face.FaceGestureObservation
import com.example.ui.components.HeadlessFaceGestureTracker
import com.example.ui.components.LineArtClockIllustration
import com.example.ui.components.LineArtEyeIllustration
import com.example.ui.components.LineArtFaceIllustration
import com.example.ui.components.NayanHomeTopBar
import com.example.ui.theme.NayanColors
import com.example.ui.theme.NayanTextStyles

@Composable
fun ModeSelectionScreen(
    faceAnalyzer: FaceGestureAnalyzer,
    handsFreeEnabled: Boolean,
    focusedIndex: Int,
    onToggleHandsFree: () -> Unit,
    onSetFocusedIndex: (Int) -> Unit,
    onHomeFaceObservation: (FaceGestureObservation) -> Unit,
    onStartVision: () -> Unit,
    onStartFaceControl: () -> Unit,
    onStartMemory: () -> Unit,
    onOpenCaregiverNotes: () -> Unit,
    onOpenSos: () -> Unit,
    onAnnounceFocus: (String) -> Unit
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var userTouchedFocus by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted && !handsFreeEnabled) {
            onToggleHandsFree()
        }
    }

    // Live hands-free face navigation across Vision / Face Control / Memory when enabled
    HeadlessFaceGestureTracker(
        enabled = handsFreeEnabled && hasCameraPermission,
        analyzer = faceAnalyzer,
        hasCameraPermission = hasCameraPermission,
        onObservation = onHomeFaceObservation
    )

    val showFocusHighlight = handsFreeEnabled || userTouchedFocus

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
            NayanHomeTopBar(onSosClick = onOpenSos)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.home_title),
                        style = NayanTextStyles.ScreenTitle,
                        color = NayanColors.OnSurface
                    )
                    Text(
                        text = if (handsFreeEnabled) {
                            stringResource(R.string.home_hands_free_hint)
                        } else {
                            stringResource(R.string.home_subtitle)
                        },
                        style = NayanTextStyles.BodyLg,
                        color = NayanColors.OnSurfaceVariant
                    )
                }

                // Vision Hero Card
                val visionTitle = stringResource(R.string.mode_vision_title)
                val visionDesc = stringResource(R.string.mode_vision_desc)
                ModeHeroCard(
                    title = visionTitle,
                    description = visionDesc,
                    isFocused = showFocusHighlight && focusedIndex == 0,
                    onCardClick = {
                        userTouchedFocus = true
                        onSetFocusedIndex(0)
                        onAnnounceFocus("$visionTitle. $visionDesc")
                    },
                    onFocusGained = {
                        userTouchedFocus = true
                        onSetFocusedIndex(0)
                    },
                    onStartClick = onStartVision,
                    cardTestTag = "mode_card_vision",
                    startButtonTestTag = "start_vision_button",
                    illustration = { LineArtEyeIllustration(size = 72.dp) }
                )

                // Face Control Hero Card
                val faceTitle = stringResource(R.string.mode_face_title)
                val faceDesc = stringResource(R.string.mode_face_desc)
                ModeHeroCard(
                    title = faceTitle,
                    description = faceDesc,
                    isFocused = showFocusHighlight && focusedIndex == 1,
                    onCardClick = {
                        userTouchedFocus = true
                        onSetFocusedIndex(1)
                        onAnnounceFocus("$faceTitle. $faceDesc")
                    },
                    onFocusGained = {
                        userTouchedFocus = true
                        onSetFocusedIndex(1)
                    },
                    onStartClick = onStartFaceControl,
                    cardTestTag = "mode_card_face_control",
                    startButtonTestTag = "start_face_control_button",
                    illustration = { LineArtFaceIllustration(size = 72.dp) }
                )

                // Memory Hero Card
                val memoryTitle = stringResource(R.string.mode_memory_title)
                val memoryDesc = stringResource(R.string.mode_memory_desc)
                ModeHeroCard(
                    title = memoryTitle,
                    description = memoryDesc,
                    isFocused = showFocusHighlight && focusedIndex == 2,
                    onCardClick = {
                        userTouchedFocus = true
                        onSetFocusedIndex(2)
                        onAnnounceFocus("$memoryTitle. $memoryDesc")
                    },
                    onFocusGained = {
                        userTouchedFocus = true
                        onSetFocusedIndex(2)
                    },
                    onStartClick = onStartMemory,
                    cardTestTag = "mode_card_memory",
                    startButtonTestTag = "start_memory_button",
                    illustration = { LineArtClockIllustration(size = 72.dp) }
                )
            }

            // Bottom Row: Caregiver Notes Link + Hands-Free Face Nav Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onOpenCaregiverNotes)
                        .padding(horizontal = 8.dp, vertical = 12.dp)
                        .testTag("caregiver_notes_link")
                ) {
                    Text(
                        text = stringResource(R.string.home_caregiver_link),
                        style = NayanTextStyles.LabelLg.copy(
                            textDecoration = TextDecoration.Underline
                        ),
                        color = NayanColors.OnSurface
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = if (handsFreeEnabled) NayanColors.AccentOrange else NayanColors.SurfaceContainer,
                    border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Switch) {
                            if (!hasCameraPermission) {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            } else {
                                onToggleHandsFree()
                            }
                        }
                        .testTag("home_hands_free_toggle")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Face,
                            contentDescription = null,
                            tint = if (handsFreeEnabled) NayanColors.OnAccentOrange else NayanColors.OnSurface,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (handsFreeEnabled) "Face Nav On" else "Face Nav",
                            style = NayanTextStyles.LabelSm,
                            color = if (handsFreeEnabled) NayanColors.OnAccentOrange else NayanColors.OnSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeHeroCard(
    title: String,
    description: String,
    isFocused: Boolean,
    onCardClick: () -> Unit,
    onFocusGained: () -> Unit,
    onStartClick: () -> Unit,
    cardTestTag: String,
    startButtonTestTag: String,
    illustration: @Composable () -> Unit
) {
    val cardShape = RoundedCornerShape(20.dp)
    val borderStroke = if (isFocused) {
        BorderStroke(3.dp, NayanColors.Outline)
    } else {
        BorderStroke(1.dp, NayanColors.OutlineVariant)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 120.dp)
            .shadow(elevation = 1.dp, shape = cardShape, clip = false)
            .clip(cardShape)
            .background(NayanColors.HeroCardBrush)
            .border(borderStroke, cardShape)
            .onFocusChanged { if (it.hasFocus) onFocusGained() }
            .clickable(role = Role.Button, onClick = onCardClick)
            .semantics { selected = isFocused }
            .padding(16.dp)
            .testTag(cardTestTag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = title,
                            style = NayanTextStyles.HeadlineMd,
                            color = NayanColors.OnHero
                        )
                        if (isFocused) {
                            Surface(
                                shape = CircleShape,
                                color = NayanColors.Primary
                            ) {
                                Text(
                                    text = "Focused",
                                    style = NayanTextStyles.LabelSm,
                                    color = NayanColors.OnPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = description,
                        style = NayanTextStyles.BodyMd,
                        color = NayanColors.OnHero
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = NayanColors.SurfaceContainer,
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onStartClick)
                        .testTag(startButtonTestTag)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.action_start),
                            style = NayanTextStyles.LabelLg,
                            color = NayanColors.OnSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))
            illustration()
        }
    }
}
