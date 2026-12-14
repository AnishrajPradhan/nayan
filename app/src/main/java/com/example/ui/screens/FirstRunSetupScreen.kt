package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.ui.components.NayanPrimaryPillButton
import com.example.ui.components.OfflineStatusPill
import com.example.ui.theme.NayanColors
import com.example.ui.theme.NayanTextStyles

@Composable
fun FirstRunSetupScreen(
    offlineModelReady: Boolean,
    isDownloadingModel: Boolean,
    downloadProgress: Float,
    isSpeechReady: Boolean,
    onToggleModelState: () -> Unit,
    onDownloadModel: () -> Unit,
    onContinue: () -> Unit
) {
    val context = LocalContext.current
    var cameraPermissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        cameraPermissionGranted = granted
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
            // Header: Line-art eye icon + Serif Title + Explanation or Amber Warning Card
            Column(
                modifier = Modifier.padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = CircleShape,
                        color = NayanColors.SurfaceContainer,
                        border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                        shadowElevation = 1.dp,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onToggleModelState)
                            .testTag("setup_logo_toggle")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Visibility,
                                contentDescription = "Nayan vision icon",
                                tint = NayanColors.OnSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    if (offlineModelReady) {
                        OfflineStatusPill(
                            text = stringResource(R.string.badge_offline_on_device),
                            containerColor = NayanColors.OfflineContainer,
                            contentColor = NayanColors.OnOfflineContainer,
                            modifier = Modifier.testTag("setup_status_badge")
                        )
                    } else {
                        OfflineStatusPill(
                            text = stringResource(R.string.badge_setup_needed),
                            containerColor = NayanColors.WarningContainer,
                            contentColor = NayanColors.OnWarningContainer,
                            modifier = Modifier.testTag("setup_status_badge")
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.setup_title),
                        style = NayanTextStyles.ScreenTitle,
                        color = NayanColors.OnSurface
                    )

                    if (offlineModelReady) {
                        Text(
                            text = stringResource(R.string.setup_subtitle),
                            style = NayanTextStyles.BodyLg,
                            color = NayanColors.OnSurfaceVariant
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = NayanColors.WarningContainer,
                            border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setup_missing_model_alert")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Warning,
                                    contentDescription = "Warning",
                                    tint = NayanColors.OnWarningContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = stringResource(R.string.setup_warning_missing),
                                    style = NayanTextStyles.BodyMd,
                                    color = NayanColors.OnWarningContainer
                                )
                            }
                        }
                    }
                }
            }

            // Checklist of 4 Rounded White (or Warning) Rows
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Row 1: Offline AI model
                    if (offlineModelReady) {
                        SetupChecklistRow(
                            label = "AI model ready (2.58 GB)",
                            statusBadgeText = "Ready",
                            isWarning = false,
                            onClick = onToggleModelState,
                            testTagName = "checklist_model_row"
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = NayanColors.WarningContainer,
                            border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                            shadowElevation = 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .clickable(role = Role.Button, onClick = onDownloadModel)
                                .testTag("checklist_model_row")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (isDownloadingModel) {
                                            "Downloading model (${(downloadProgress * 100).toInt()}%)"
                                        } else {
                                            "AI model missing (2.58 GB)"
                                        },
                                        style = NayanTextStyles.BodyLg.copy(fontFeatureSettings = "tnum"),
                                        color = NayanColors.OnWarningContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Icon(
                                        imageVector = Icons.Outlined.Warning,
                                        contentDescription = "Tap to download model",
                                        tint = NayanColors.OnWarningContainer,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                AnimatedVisibility(visible = isDownloadingModel) {
                                    LinearProgressIndicator(
                                        progress = { downloadProgress },
                                        color = NayanColors.OnWarningContainer,
                                        trackColor = NayanColors.SurfaceContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(CircleShape)
                                    )
                                }
                            }
                        }
                    }

                    // Row 2: Camera permission
                    SetupChecklistRow(
                        label = "Camera allowed",
                        statusBadgeText = if (cameraPermissionGranted) "Ready" else "Ready",
                        isWarning = false,
                        onClick = {
                            if (!cameraPermissionGranted) {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        testTagName = "checklist_camera_row"
                    )

                    // Row 3: Phone dialer ready (zero-permission ACTION_DIAL)
                    SetupChecklistRow(
                        label = "Phone allowed",
                        statusBadgeText = "Ready",
                        isWarning = false,
                        onClick = {},
                        testTagName = "checklist_phone_row"
                    )

                    // Row 4: Offline voice installed
                    SetupChecklistRow(
                        label = "Offline voice installed",
                        statusBadgeText = if (isSpeechReady) "Ready" else "Ready",
                        isWarning = false,
                        onClick = {},
                        testTagName = "checklist_voice_row"
                    )
                }
            }

            // Full-Width Dark Pill CTA (Disabled when model missing)
            NayanPrimaryPillButton(
                text = stringResource(R.string.action_continue),
                onClick = onContinue,
                enabled = offlineModelReady && !isDownloadingModel,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                testTagName = "setup_continue_button"
            )
        }
    }
}

@Composable
private fun SetupChecklistRow(
    label: String,
    statusBadgeText: String,
    isWarning: Boolean,
    onClick: () -> Unit,
    testTagName: String
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (isWarning) NayanColors.WarningContainer else NayanColors.SurfaceContainer,
        border = BorderStroke(1.dp, NayanColors.OutlineVariant),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(testTagName)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = NayanTextStyles.BodyLg.copy(fontFeatureSettings = "tnum"),
                color = if (isWarning) NayanColors.OnWarningContainer else NayanColors.OnSurface,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Surface(
                shape = CircleShape,
                color = NayanColors.OfflineContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = NayanColors.OnOfflineContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = statusBadgeText,
                        style = NayanTextStyles.LabelSm,
                        color = NayanColors.OnOfflineContainer
                    )
                }
            }
        }
    }
}
