package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.SavedItemEntity
import com.example.memory.ReminderScheduleCalculator
import com.example.memory.VoiceNoteAudioState
import com.example.ui.components.NayanCameraPreviewSurface
import com.example.ui.components.NayanMediaAssets
import com.example.ui.components.NayanModeTopBar
import com.example.ui.components.NayanOutlinedPillButton
import com.example.ui.components.NayanPrimaryPillButton
import com.example.ui.theme.NayanColors
import com.example.ui.theme.NayanTextStyles
import com.example.viewmodel.MemoryUiState
import java.io.File

@Composable
fun MemoryCameraScreen(
    state: MemoryUiState,
    savedItems: List<SavedItemEntity>,
    voiceNoteState: VoiceNoteAudioState,
    onBackToHome: () -> Unit,
    onOpenSos: () -> Unit,
    onReplayNote: (SavedItemEntity) -> Unit,
    onStopAudio: () -> Unit,
    onToggleDay: (SavedItemEntity, Int) -> Unit,
    onOpenCaregiverEdit: () -> Unit,
    onIdentifyAndRemind: () -> Unit
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequested by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission && !permissionRequested) {
            permissionRequested = true
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onStopAudio()
        }
    }

    val activeItem = savedItems.getOrNull(state.currentItemIndex) ?: savedItems.firstOrNull()
        ?: SavedItemEntity(
            id = 0L,
            name = "Blue Pill Organizer",
            note = "Evening dose: 1 white tablet after dinner at 8:00 PM.",
            takenDaysMask = 0b0000011,
            reminderEnabled = true,
            reminderHour = 20,
            reminderMinute = 0,
            reminderDaysMask = 0b1111111
        )

    val hasVoiceNote = remember(activeItem.voiceNotePath) {
        val path = activeItem.voiceNotePath
        !path.isNullOrBlank() && File(path).let { it.exists() && it.length() > 0L }
    }
    val isPlayingThisVoice = voiceNoteState.isPlaying &&
        (voiceNoteState.playingItemId == activeItem.id ||
            (!activeItem.voiceNotePath.isNullOrBlank() &&
                voiceNoteState.playingFilePath == activeItem.voiceNotePath))

    val todayIndex = remember { ReminderScheduleCalculator.currentDayOfWeekIndex() }
    val isDueToday = ReminderScheduleCalculator.isReminderPendingToday(activeItem, todayIndex)
    val reminderLabel = if (activeItem.reminderEnabled) {
        val time = ReminderScheduleCalculator.formatReminderTime(
            activeItem.reminderHour,
            activeItem.reminderMinute
        )
        val days = ReminderScheduleCalculator.formatReminderDaysSummary(activeItem.reminderDaysMask)
        if (isDueToday) "Due today • $time" else "$time • $days"
    } else {
        null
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
            // Zone 1: Full-Bleed Rear Camera
            NayanCameraPreviewSurface(
                fallbackImageUrl = NayanMediaAssets.MEMORY_PILL_ORGANIZER_URL,
                contentDescription = "Rear camera view of ${activeItem.name}",
                useFrontCamera = false,
                preferLiveCamera = hasCameraPermission,
                modifier = Modifier.fillMaxSize()
            )

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Translucent Top Bar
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

                // Center White Pill Tag over Camera
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = NayanColors.SurfaceContainer,
                        border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                        shadowElevation = 2.dp,
                        modifier = Modifier.testTag("memory_status_pill")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            if (isPlayingThisVoice) {
                                Icon(
                                    imageVector = Icons.Outlined.GraphicEq,
                                    contentDescription = null,
                                    tint = NayanColors.AccentOrange,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = if (isPlayingThisVoice) {
                                    "Playing caregiver voice note"
                                } else {
                                    state.statusPillText
                                },
                                style = NayanTextStyles.LabelSm,
                                color = NayanColors.OnSurface
                            )
                        }
                    }
                }

                // Zone 2 & 3: Peach-Pink Hero Result Card + Weekly Day Selectors + 40/60 Action Bar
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
                        // Peach-Pink Hero Saved Item Note Card
                        val cardShape = RoundedCornerShape(20.dp)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(elevation = 1.dp, shape = cardShape, clip = false)
                                .clip(cardShape)
                                .background(NayanColors.HeroCardBrush)
                                .border(1.dp, NayanColors.OutlineVariant, cardShape)
                                .padding(16.dp)
                                .testTag("memory_saved_note_card")
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = if (hasVoiceNote) {
                                                    val dur = ReminderScheduleCalculator.formatDurationMs(
                                                        activeItem.voiceNoteDurationMs
                                                    )
                                                    "CAREGIVER VOICE • $dur"
                                                } else {
                                                    "SAVED ITEM NOTE"
                                                },
                                                style = NayanTextStyles.LabelSm,
                                                color = NayanColors.OnHero
                                            )
                                        }
                                        Text(
                                            text = activeItem.name,
                                            style = NayanTextStyles.TitleFrauncesMd,
                                            color = NayanColors.OnHero
                                        )
                                        Text(
                                            text = activeItem.note,
                                            style = NayanTextStyles.BodyMd,
                                            color = NayanColors.OnHero
                                        )
                                        if (reminderLabel != null) {
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Surface(
                                                shape = CircleShape,
                                                color = if (isDueToday) {
                                                    NayanColors.WarningContainer
                                                } else {
                                                    NayanColors.SurfaceContainer.copy(alpha = 0.85f)
                                                },
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (isDueToday) NayanColors.AccentOrange else NayanColors.OutlineVariant
                                                ),
                                                modifier = Modifier.testTag("memory_reminder_badge")
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.NotificationsActive,
                                                        contentDescription = null,
                                                        tint = if (isDueToday) {
                                                            NayanColors.OnWarningContainer
                                                        } else {
                                                            NayanColors.OnSurface
                                                        },
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Text(
                                                        text = reminderLabel,
                                                        style = NayanTextStyles.LabelSm,
                                                        color = if (isDueToday) {
                                                            NayanColors.OnWarningContainer
                                                        } else {
                                                            NayanColors.OnSurface
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Surface(
                                        shape = CircleShape,
                                        color = if (isPlayingThisVoice) {
                                            NayanColors.Primary
                                        } else {
                                            NayanColors.SurfaceContainer
                                        },
                                        border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                                        shadowElevation = 1.dp,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .clickable(role = Role.Button) { onReplayNote(activeItem) }
                                            .testTag("memory_replay_note_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (isPlayingThisVoice) {
                                                    Icons.Outlined.Stop
                                                } else {
                                                    Icons.AutoMirrored.Outlined.VolumeUp
                                                },
                                                contentDescription = if (isPlayingThisVoice) {
                                                    "Stop caregiver voice note"
                                                } else if (hasVoiceNote) {
                                                    "Play caregiver voice note"
                                                } else {
                                                    "Replay note"
                                                },
                                                tint = if (isPlayingThisVoice) {
                                                    NayanColors.OnPrimary
                                                } else {
                                                    NayanColors.OnSurface
                                                },
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }

                                // Live playback progress bar when caregiver voice recording is playing
                                AnimatedVisibility(visible = isPlayingThisVoice) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        LinearProgressIndicator(
                                            progress = { voiceNoteState.playbackProgress },
                                            color = NayanColors.Primary,
                                            trackColor = NayanColors.SurfaceContainer.copy(alpha = 0.7f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(CircleShape)
                                                .testTag("memory_voice_progress")
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = ReminderScheduleCalculator.formatDurationMs(
                                                    voiceNoteState.playbackPositionMs
                                                ),
                                                style = NayanTextStyles.LabelSm,
                                                color = NayanColors.OnHero
                                            )
                                            Text(
                                                text = ReminderScheduleCalculator.formatDurationMs(
                                                    voiceNoteState.playbackDurationMs
                                                ),
                                                style = NayanTextStyles.LabelSm,
                                                color = NayanColors.OnHero
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Weekly Reminder Row of 7 Circular Day Selectors
                        val dayLetters = listOf("M", "T", "W", "T", "F", "S", "S")
                        val dayFullNames = listOf(
                            "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
                        )

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = NayanColors.SurfaceContainer,
                            border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                            shadowElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                dayLetters.forEachIndexed { idx, letter ->
                                    val isTaken = (activeItem.takenDaysMask and (1 shl idx)) != 0
                                    val isToday = idx == todayIndex
                                    val isScheduledDay = activeItem.reminderEnabled &&
                                        ((activeItem.reminderDaysMask and (1 shl idx)) != 0)
                                    val (bg, fg) = when {
                                        isTaken -> NayanColors.OfflineContainer to NayanColors.OnOfflineContainer
                                        isToday -> NayanColors.AccentOrange to NayanColors.OnAccentOrange
                                        else -> NayanColors.SurfacePeach to NayanColors.OnSurfaceVariant
                                    }
                                    val cd = buildString {
                                        append(dayFullNames[idx])
                                        append(
                                            when {
                                                isTaken -> " taken"
                                                isToday -> " today"
                                                else -> " not taken"
                                            }
                                        )
                                        if (isScheduledDay) append(", reminder scheduled")
                                    }

                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .clickable(role = Role.Checkbox) {
                                                onToggleDay(activeItem, idx)
                                            }
                                            .semantics { contentDescription = cd }
                                            .testTag("memory_day_$idx")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(bg)
                                                .then(
                                                    if (isScheduledDay && !isTaken && !isToday) {
                                                        Modifier.border(
                                                            1.dp,
                                                            NayanColors.AccentOrange.copy(alpha = 0.65f),
                                                            CircleShape
                                                        )
                                                    } else {
                                                        Modifier
                                                    }
                                                )
                                        ) {
                                            Text(
                                                text = if (isTaken) "✓" else letter,
                                                style = NayanTextStyles.LabelSm,
                                                color = fg
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 40 / 60 Action Bar (Save Note | Identify & Remind)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            NayanOutlinedPillButton(
                                text = "Save Note",
                                onClick = onOpenCaregiverEdit,
                                modifier = Modifier.weight(2f),
                                testTagName = "memory_save_note_button"
                            )
                            NayanPrimaryPillButton(
                                text = if (state.isIdentifying) "Identifying…" else "Identify & Remind",
                                onClick = onIdentifyAndRemind,
                                enabled = !state.isIdentifying,
                                modifier = Modifier.weight(3f),
                                testTagName = "memory_identify_button"
                            )
                        }
                    }
                }
            }
        }
    }
}
