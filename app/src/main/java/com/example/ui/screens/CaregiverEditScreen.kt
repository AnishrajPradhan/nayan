package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Kitchen
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.ActivityLogEntity
import com.example.data.SavedItemEntity
import com.example.memory.RecordedVoiceNote
import com.example.memory.ReminderScheduleCalculator
import com.example.memory.VoiceNoteAudioState
import com.example.ui.components.CaregiverSosContactCard
import com.example.ui.components.NayanModeTopBar
import com.example.ui.components.NayanPrimaryPillButton
import com.example.ui.theme.NayanColors
import com.example.ui.theme.NayanTextStyles
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CaregiverEditScreen(
    savedItems: List<SavedItemEntity>,
    activityLogs: List<ActivityLogEntity>,
    voiceNoteState: VoiceNoteAudioState,
    caregiverName: String,
    caregiverPhone: String,
    autoShareLocationOnSos: Boolean,
    onSaveCaregiverContact: (name: String, phone: String, autoShareLocation: Boolean) -> Unit,
    onBackToHome: () -> Unit,
    onOpenSos: () -> Unit,
    onStartRecording: () -> Boolean,
    onStopRecording: () -> RecordedVoiceNote?,
    onCancelRecording: () -> Unit,
    onTogglePreviewVoiceNote: (filePath: String, itemId: Long?) -> Unit,
    onDeleteTempVoiceFile: (filePath: String?) -> Unit,
    onStopAudio: () -> Unit,
    onTriggerTestReminder: (SavedItemEntity) -> Boolean,
    onSaveItem: (
        id: Long,
        name: String,
        note: String,
        iconType: String,
        colorSlot: Int,
        takenDaysMask: Int,
        voiceNotePath: String?,
        voiceNoteDurationMs: Long,
        reminderEnabled: Boolean,
        reminderHour: Int,
        reminderMinute: Int,
        reminderDaysMask: Int
    ) -> Unit,
    onAnnounce: (String) -> Unit
) {
    val context = LocalContext.current
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Items, 1 = Activity
    var selectedItemId by remember { mutableLongStateOf(-1L) }
    var isCreatingNew by remember { mutableStateOf(false) }

    var nameField by remember { mutableStateOf("") }
    var noteField by remember { mutableStateOf("") }
    var activeIconType by remember { mutableStateOf("medication") }
    var activeColorSlot by remember { mutableIntStateOf(0) }
    var activeTakenMask by remember { mutableIntStateOf(0b0000011) }

    // Caregiver voice note draft state
    var draftVoicePath by remember { mutableStateOf<String?>(null) }
    var draftVoiceDurationMs by remember { mutableLongStateOf(0L) }
    var unsavedTempRecordingPath by remember { mutableStateOf<String?>(null) }
    var micPermissionNotice by remember { mutableStateOf<String?>(null) }

    // Reminder schedule draft state
    var reminderEnabled by remember { mutableStateOf(false) }
    var reminderHour by remember { mutableIntStateOf(20) }
    var reminderMinute by remember { mutableIntStateOf(0) }
    var reminderDaysMask by remember { mutableIntStateOf(0b1111111) }
    var notificationNotice by remember { mutableStateOf<String?>(null) }

    var saveFeedbackText by remember { mutableStateOf<String?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionNotice = null
            onStartRecording()
        } else {
            micPermissionNotice = "Microphone access is needed to record a caregiver voice note."
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationNotice = if (granted) {
            null
        } else {
            "Reminder saved. Turn on Notifications in Settings to hear alerts when Nayan is closed."
        }
    }

    fun loadItemIntoEditor(item: SavedItemEntity) {
        if (voiceNoteState.isRecording) onCancelRecording()
        onStopAudio()
        if (!unsavedTempRecordingPath.isNullOrBlank() && unsavedTempRecordingPath != item.voiceNotePath) {
            onDeleteTempVoiceFile(unsavedTempRecordingPath)
            unsavedTempRecordingPath = null
        }
        isCreatingNew = false
        selectedItemId = item.id
        nameField = item.name
        noteField = item.note
        activeIconType = item.iconType
        activeColorSlot = item.colorSlot
        activeTakenMask = item.takenDaysMask
        draftVoicePath = item.voiceNotePath
        draftVoiceDurationMs = item.voiceNoteDurationMs
        reminderEnabled = item.reminderEnabled
        reminderHour = item.reminderHour
        reminderMinute = item.reminderMinute
        reminderDaysMask = item.reminderDaysMask
        saveFeedbackText = null
        micPermissionNotice = null
        notificationNotice = null
    }

    // Automatically select the first item once loaded from Room
    LaunchedEffect(savedItems) {
        if (!isCreatingNew && selectedItemId == -1L && savedItems.isNotEmpty()) {
            loadItemIntoEditor(savedItems.first())
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onCancelRecording()
            onStopAudio()
        }
    }

    fun adjustReminderTime(deltaMinutes: Int) {
        val total = (reminderHour * 60 + reminderMinute + deltaMinutes + 1440) % 1440
        reminderHour = total / 60
        reminderMinute = total % 60
        saveFeedbackText = null
    }

    val hasValidDraftVoice = remember(draftVoicePath) {
        val path = draftVoicePath
        !path.isNullOrBlank() && File(path).let { it.exists() && it.length() > 0L }
    }
    val isPreviewPlaying = voiceNoteState.isPlaying &&
        !draftVoicePath.isNullOrBlank() &&
        voiceNoteState.playingFilePath == draftVoicePath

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
            // Header: Top Bar + Saved items Title + Add Item + Underline Tabs
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NayanModeTopBar(
                    onBackClick = onBackToHome,
                    onSosClick = onOpenSos
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Saved items",
                        style = NayanTextStyles.ScreenTitle,
                        color = NayanColors.OnSurface
                    )
                    Surface(
                        shape = CircleShape,
                        color = NayanColors.SurfaceContainer,
                        border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                        shadowElevation = 1.dp,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button) {
                                if (voiceNoteState.isRecording) onCancelRecording()
                                onStopAudio()
                                activeTab = 0
                                isCreatingNew = true
                                selectedItemId = 0L
                                nameField = ""
                                noteField = ""
                                activeIconType = "custom"
                                activeColorSlot = savedItems.size % 4
                                activeTakenMask = 0
                                draftVoicePath = null
                                draftVoiceDurationMs = 0L
                                reminderEnabled = true
                                reminderHour = 9
                                reminderMinute = 0
                                reminderDaysMask = 0b1111111
                                saveFeedbackText = null
                                micPermissionNotice = null
                                notificationNotice = null
                            }
                            .testTag("caregiver_add_item_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = null,
                                tint = NayanColors.OnSurface,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Add item",
                                style = NayanTextStyles.LabelLg,
                                color = NayanColors.OnSurface
                            )
                        }
                    }
                }

                // Underline Tabs: Items / Activity
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        CaregiverTabButton(
                            label = "Items",
                            selected = activeTab == 0,
                            onClick = { activeTab = 0 },
                            testTagName = "caregiver_tab_items"
                        )
                        CaregiverTabButton(
                            label = "Activity",
                            selected = activeTab == 1,
                            onClick = { activeTab = 1 },
                            testTagName = "caregiver_tab_activity"
                        )
                    }
                    HorizontalDivider(color = NayanColors.OutlineVariant, thickness = 1.dp)
                }
            }

            if (activeTab == 0) {
                // Items List + Item Note Editor Form
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        savedItems.forEach { item ->
                            val isSelected = !isCreatingNew && item.id == selectedItemId
                            val isRowPlaying = voiceNoteState.isPlaying &&
                                !item.voiceNotePath.isNullOrBlank() &&
                                voiceNoteState.playingFilePath == item.voiceNotePath
                            SavedItemListRow(
                                item = item,
                                isSelected = isSelected,
                                isPlayingVoice = isRowPlaying,
                                onPlayVoice = {
                                    val path = item.voiceNotePath
                                    if (!path.isNullOrBlank()) {
                                        onTogglePreviewVoiceNote(path, item.id)
                                    }
                                },
                                onClick = { loadItemIntoEditor(item) }
                            )
                        }
                    }

                    // Item Note Editor Form Card
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = NayanColors.SurfaceContainer,
                        border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                        shadowElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = if (isCreatingNew) "NEW ITEM NAME" else "ITEM NAME",
                                    style = NayanTextStyles.LabelSm,
                                    color = NayanColors.OnSurfaceMuted
                                )
                                OutlinedTextField(
                                    value = nameField,
                                    onValueChange = {
                                        nameField = it
                                        saveFeedbackText = null
                                    },
                                    placeholder = {
                                        Text(
                                            text = "e.g., Reading Glasses",
                                            style = NayanTextStyles.BodyLg,
                                            color = NayanColors.OnSurfaceMuted
                                        )
                                    },
                                    singleLine = true,
                                    textStyle = NayanTextStyles.BodyLg.copy(color = NayanColors.OnSurface),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = NayanColors.SurfaceContainerLow,
                                        unfocusedContainerColor = NayanColors.SurfaceContainerLow,
                                        focusedBorderColor = NayanColors.Primary,
                                        unfocusedBorderColor = NayanColors.OutlineVariant,
                                        cursorColor = NayanColors.Primary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("caregiver_item_name_input")
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "NOTE TEXT",
                                    style = NayanTextStyles.LabelSm,
                                    color = NayanColors.OnSurfaceMuted
                                )
                                OutlinedTextField(
                                    value = noteField,
                                    onValueChange = {
                                        noteField = it
                                        saveFeedbackText = null
                                    },
                                    placeholder = {
                                        Text(
                                            text = "Spoken reminder when item is seen",
                                            style = NayanTextStyles.BodyLg,
                                            color = NayanColors.OnSurfaceMuted
                                        )
                                    },
                                    minLines = 2,
                                    maxLines = 4,
                                    textStyle = NayanTextStyles.BodyLg.copy(color = NayanColors.OnSurface),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = NayanColors.SurfaceContainerLow,
                                        unfocusedContainerColor = NayanColors.SurfaceContainerLow,
                                        focusedBorderColor = NayanColors.Primary,
                                        unfocusedBorderColor = NayanColors.OutlineVariant,
                                        cursorColor = NayanColors.Primary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("caregiver_item_note_input")
                                )
                            }

                            HorizontalDivider(color = NayanColors.OutlineVariant, thickness = 1.dp)

                            // Section 1: Caregiver Voice Note Recorder & Audio Playback
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "CAREGIVER VOICE NOTE",
                                        style = NayanTextStyles.LabelSm,
                                        color = NayanColors.OnSurfaceMuted
                                    )
                                    if (hasValidDraftVoice && !voiceNoteState.isRecording) {
                                        Text(
                                            text = ReminderScheduleCalculator.formatDurationMs(draftVoiceDurationMs),
                                            style = NayanTextStyles.LabelSm,
                                            color = NayanColors.OnOfflineContainer
                                        )
                                    }
                                }

                                if (voiceNoteState.isRecording) {
                                    // Active Recording Meter Card
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = NayanColors.SosScrim,
                                        border = BorderStroke(1.dp, NayanColors.Sos),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(10.dp)
                                                            .clip(CircleShape)
                                                            .background(NayanColors.Sos)
                                                    )
                                                    Text(
                                                        text = "Recording voice note…",
                                                        style = NayanTextStyles.LabelLg,
                                                        color = NayanColors.OnSurface
                                                    )
                                                }
                                                Text(
                                                    text = ReminderScheduleCalculator.formatDurationMs(
                                                        voiceNoteState.recordingElapsedMs
                                                    ),
                                                    style = NayanTextStyles.TitleLg,
                                                    color = NayanColors.Sos
                                                )
                                            }

                                            // Live 7-bar mic amplitude indicator
                                            VoiceAmplitudeMeter(
                                                amplitude = voiceNoteState.recordingAmplitude,
                                                modifier = Modifier.fillMaxWidth()
                                            )

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = NayanColors.SurfaceContainer,
                                                    border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                        .clip(CircleShape)
                                                        .clickable(role = Role.Button) {
                                                            onCancelRecording()
                                                        }
                                                        .testTag("caregiver_cancel_record_button")
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(
                                                            text = "Cancel",
                                                            style = NayanTextStyles.LabelLg,
                                                            color = NayanColors.OnSurface
                                                        )
                                                    }
                                                }
                                                Surface(
                                                    shape = CircleShape,
                                                    color = NayanColors.Sos,
                                                    modifier = Modifier
                                                        .weight(1.4f)
                                                        .heightIn(min = 48.dp)
                                                        .clip(CircleShape)
                                                        .clickable(role = Role.Button) {
                                                            val recorded = onStopRecording()
                                                            if (recorded != null) {
                                                                if (!unsavedTempRecordingPath.isNullOrBlank()) {
                                                                    onDeleteTempVoiceFile(unsavedTempRecordingPath)
                                                                }
                                                                draftVoicePath = recorded.filePath
                                                                draftVoiceDurationMs = recorded.durationMs
                                                                unsavedTempRecordingPath = recorded.filePath
                                                                saveFeedbackText = "Voice note ready — tap Save to keep"
                                                            }
                                                        }
                                                        .testTag("caregiver_stop_record_button")
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                                        modifier = Modifier.padding(horizontal = 12.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Outlined.Stop,
                                                            contentDescription = null,
                                                            tint = NayanColors.OnSos,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                        Text(
                                                            text = "Stop & attach",
                                                            style = NayanTextStyles.LabelLg,
                                                            color = NayanColors.OnSos
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else if (hasValidDraftVoice) {
                                    // Attached Caregiver Voice Note Player Card
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = NayanColors.SurfaceContainerLow,
                                        border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = if (isPreviewPlaying) NayanColors.AccentOrange else NayanColors.Primary,
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .clip(CircleShape)
                                                        .clickable(role = Role.Button) {
                                                            draftVoicePath?.let { path ->
                                                                onTogglePreviewVoiceNote(path, selectedItemId.takeIf { it > 0L })
                                                            }
                                                        }
                                                        .testTag("caregiver_play_voice_button")
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = if (isPreviewPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                                                            contentDescription = if (isPreviewPlaying) "Stop voice note" else "Play voice note",
                                                            tint = if (isPreviewPlaying) NayanColors.OnAccentOrange else NayanColors.OnPrimary,
                                                            modifier = Modifier.size(22.dp)
                                                        )
                                                    }
                                                }

                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = if (isPreviewPlaying) "Playing caregiver voice" else "Caregiver voice attached",
                                                        style = NayanTextStyles.LabelLg,
                                                        color = NayanColors.OnSurface
                                                    )
                                                    LinearProgressIndicator(
                                                        progress = {
                                                            if (isPreviewPlaying) voiceNoteState.playbackProgress else 0f
                                                        },
                                                        color = NayanColors.AccentOrange,
                                                        trackColor = NayanColors.OutlineVariant,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(5.dp)
                                                            .clip(CircleShape)
                                                    )
                                                }

                                                Surface(
                                                    shape = CircleShape,
                                                    color = NayanColors.SurfaceContainer,
                                                    border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .clip(CircleShape)
                                                        .clickable(role = Role.Button) {
                                                            onStopAudio()
                                                            if (unsavedTempRecordingPath == draftVoicePath) {
                                                                onDeleteTempVoiceFile(unsavedTempRecordingPath)
                                                                unsavedTempRecordingPath = null
                                                            }
                                                            draftVoicePath = null
                                                            draftVoiceDurationMs = 0L
                                                            saveFeedbackText = null
                                                        }
                                                        .testTag("caregiver_delete_voice_button")
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = Icons.Outlined.DeleteOutline,
                                                            contentDescription = "Remove voice note",
                                                            tint = NayanColors.OnSurfaceVariant,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                            }

                                            // Re-record pill
                                            Surface(
                                                shape = CircleShape,
                                                color = NayanColors.SurfaceContainer,
                                                border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                                                modifier = Modifier
                                                    .heightIn(min = 44.dp)
                                                    .clip(CircleShape)
                                                    .clickable(role = Role.Button) {
                                                        val hasMic = ContextCompat.checkSelfPermission(
                                                            context,
                                                            Manifest.permission.RECORD_AUDIO
                                                        ) == PackageManager.PERMISSION_GRANTED
                                                        if (hasMic) {
                                                            onStartRecording()
                                                        } else {
                                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                        }
                                                    }
                                                    .testTag("caregiver_rerecord_voice_button")
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Mic,
                                                        contentDescription = null,
                                                        tint = NayanColors.OnSurface,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Text(
                                                        text = "Re-record voice note",
                                                        style = NayanTextStyles.LabelLg,
                                                        color = NayanColors.OnSurface
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    // Record Voice Note CTA
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = NayanColors.SurfaceContainerLow,
                                        border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable(role = Role.Button) {
                                                val hasMic = ContextCompat.checkSelfPermission(
                                                    context,
                                                    Manifest.permission.RECORD_AUDIO
                                                ) == PackageManager.PERMISSION_GRANTED
                                                if (hasMic) {
                                                    micPermissionNotice = null
                                                    onStartRecording()
                                                } else {
                                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                }
                                            }
                                            .testTag("caregiver_record_voice_button")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .background(NayanColors.HeroPeach)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Mic,
                                                    contentDescription = null,
                                                    tint = NayanColors.OnHero,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Record caregiver voice note",
                                                    style = NayanTextStyles.LabelLg,
                                                    color = NayanColors.OnSurface
                                                )
                                                Text(
                                                    text = "Plays your voice offline when item is recognized",
                                                    style = NayanTextStyles.LabelSm,
                                                    color = NayanColors.OnSurfaceMuted
                                                )
                                            }
                                        }
                                    }
                                }

                                val audioError = micPermissionNotice ?: voiceNoteState.errorMessage
                                if (!audioError.isNullOrBlank()) {
                                    Text(
                                        text = audioError,
                                        style = NayanTextStyles.LabelSm,
                                        color = NayanColors.Sos
                                    )
                                }
                            }

                            HorizontalDivider(color = NayanColors.OutlineVariant, thickness = 1.dp)

                            // Section 2: Offline Memory Item Reminder Schedule
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "ITEM REMINDER",
                                            style = NayanTextStyles.LabelSm,
                                            color = NayanColors.OnSurfaceMuted
                                        )
                                        Text(
                                            text = if (reminderEnabled) {
                                                "${ReminderScheduleCalculator.formatReminderTime(reminderHour, reminderMinute)} • ${ReminderScheduleCalculator.formatReminderDaysSummary(reminderDaysMask)}"
                                            } else {
                                                "Off — manual identification only"
                                            },
                                            style = NayanTextStyles.BodyMd,
                                            color = NayanColors.OnSurface
                                        )
                                    }
                                    Switch(
                                        checked = reminderEnabled,
                                        onCheckedChange = { enabled ->
                                            reminderEnabled = enabled
                                            saveFeedbackText = null
                                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                val granted = ContextCompat.checkSelfPermission(
                                                    context,
                                                    Manifest.permission.POST_NOTIFICATIONS
                                                ) == PackageManager.PERMISSION_GRANTED
                                                if (!granted) {
                                                    notificationPermissionLauncher.launch(
                                                        Manifest.permission.POST_NOTIFICATIONS
                                                    )
                                                }
                                            }
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = NayanColors.OnPrimary,
                                            checkedTrackColor = NayanColors.Primary,
                                            uncheckedThumbColor = NayanColors.OnSurfaceVariant,
                                            uncheckedTrackColor = NayanColors.SurfaceContainerHighest
                                        ),
                                        modifier = Modifier.testTag("caregiver_reminder_switch")
                                    )
                                }

                                if (reminderEnabled) {
                                    // Time Stepper Row (-15m | 8:00 PM | +15m)
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = NayanColors.SurfaceContainerLow,
                                        border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = NayanColors.SurfaceContainer,
                                                border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(CircleShape)
                                                    .clickable(role = Role.Button) { adjustReminderTime(-15) }
                                                    .testTag("caregiver_time_minus_button")
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Remove,
                                                        contentDescription = "15 minutes earlier",
                                                        tint = NayanColors.OnSurface,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }

                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(
                                                    text = ReminderScheduleCalculator.formatReminderTime(
                                                        reminderHour,
                                                        reminderMinute
                                                    ),
                                                    style = NayanTextStyles.TitleFrauncesMd,
                                                    color = NayanColors.OnSurface,
                                                    modifier = Modifier.testTag("caregiver_reminder_time_text")
                                                )
                                                Text(
                                                    text = "Offline daily alert",
                                                    style = NayanTextStyles.LabelSm,
                                                    color = NayanColors.OnSurfaceMuted
                                                )
                                            }

                                            Surface(
                                                shape = CircleShape,
                                                color = NayanColors.SurfaceContainer,
                                                border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(CircleShape)
                                                    .clickable(role = Role.Button) { adjustReminderTime(+15) }
                                                    .testTag("caregiver_time_plus_button")
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Add,
                                                        contentDescription = "15 minutes later",
                                                        tint = NayanColors.OnSurface,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Quick Time Presets + Test Reminder Pill
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val presets = listOf(
                                            Triple("8 AM", 8, 0),
                                            Triple("1 PM", 13, 0),
                                            Triple("8 PM", 20, 0)
                                        )
                                        presets.forEach { (label, h, m) ->
                                            val selected = reminderHour == h && reminderMinute == m
                                            Surface(
                                                shape = CircleShape,
                                                color = if (selected) NayanColors.Primary else NayanColors.SurfacePeach,
                                                border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                                                modifier = Modifier
                                                    .heightIn(min = 40.dp)
                                                    .clip(CircleShape)
                                                    .clickable(role = Role.Button) {
                                                        reminderHour = h
                                                        reminderMinute = m
                                                        saveFeedbackText = null
                                                    }
                                                    .testTag("caregiver_time_preset_${h}")
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                                ) {
                                                    Text(
                                                        text = label,
                                                        style = NayanTextStyles.LabelSm,
                                                        color = if (selected) NayanColors.OnPrimary else NayanColors.OnSurface
                                                    )
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.weight(1f))

                                        Surface(
                                            shape = CircleShape,
                                            color = NayanColors.WarningContainer,
                                            border = BorderStroke(1.dp, NayanColors.AccentOrange),
                                            modifier = Modifier
                                                .heightIn(min = 40.dp)
                                                .clip(CircleShape)
                                                .clickable(role = Role.Button) {
                                                    val previewItem = SavedItemEntity(
                                                        id = selectedItemId.coerceAtLeast(1L),
                                                        name = nameField.ifBlank { "Saved Item" },
                                                        note = noteField.ifBlank { "Time to check this item." },
                                                        iconType = activeIconType,
                                                        colorSlot = activeColorSlot,
                                                        takenDaysMask = activeTakenMask,
                                                        voiceNotePath = draftVoicePath,
                                                        voiceNoteDurationMs = draftVoiceDurationMs,
                                                        reminderEnabled = true,
                                                        reminderHour = reminderHour,
                                                        reminderMinute = reminderMinute,
                                                        reminderDaysMask = reminderDaysMask
                                                    )
                                                    val posted = onTriggerTestReminder(previewItem)
                                                    saveFeedbackText = if (posted) {
                                                        "Test reminder sent & playing now"
                                                    } else {
                                                        "Playing reminder aloud (enable Notifications for banner)"
                                                    }
                                                }
                                                .testTag("caregiver_test_reminder_button")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.NotificationsActive,
                                                    contentDescription = null,
                                                    tint = NayanColors.OnWarningContainer,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = "Test",
                                                    style = NayanTextStyles.LabelSm,
                                                    color = NayanColors.OnWarningContainer
                                                )
                                            }
                                        }
                                    }

                                    // Weekly Reminder Days Selector (M T W T F S S)
                                    val dayLetters = listOf("M", "T", "W", "T", "F", "S", "S")
                                    val dayNames = listOf(
                                        "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        dayLetters.forEachIndexed { idx, letter ->
                                            val bit = 1 shl idx
                                            val enabled = (reminderDaysMask and bit) != 0
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                                    .clickable(role = Role.Checkbox) {
                                                        val toggled = reminderDaysMask xor bit
                                                        // Keep at least one day selected while reminder is on
                                                        if (toggled != 0) {
                                                            reminderDaysMask = toggled
                                                            saveFeedbackText = null
                                                        }
                                                    }
                                                    .semantics {
                                                        contentDescription =
                                                            "${dayNames[idx]} reminder ${if (enabled) "enabled" else "off"}"
                                                    }
                                                    .testTag("caregiver_reminder_day_$idx")
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (enabled) NayanColors.AccentOrange else NayanColors.SurfacePeach
                                                        )
                                                ) {
                                                    Text(
                                                        text = letter,
                                                        style = NayanTextStyles.LabelSm,
                                                        color = if (enabled) {
                                                            NayanColors.OnAccentOrange
                                                        } else {
                                                            NayanColors.OnSurfaceVariant
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (!notificationNotice.isNullOrBlank()) {
                                        Text(
                                            text = notificationNotice.orEmpty(),
                                            style = NayanTextStyles.LabelSm,
                                            color = NayanColors.OnSurfaceVariant
                                        )
                                    }
                                }
                            }

                            if (saveFeedbackText != null) {
                                Surface(
                                    shape = CircleShape,
                                    color = NayanColors.OfflineContainer
                                ) {
                                    Text(
                                        text = saveFeedbackText.orEmpty(),
                                        style = NayanTextStyles.LabelSm,
                                        color = NayanColors.OnOfflineContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Emergency SOS Caregiver Contact & GPS Sharing Config Card
                    CaregiverSosContactCard(
                        caregiverName = caregiverName,
                        caregiverPhone = caregiverPhone,
                        autoShareLocationOnSos = autoShareLocationOnSos,
                        onSaveContact = { name, phone, autoShare ->
                            onSaveCaregiverContact(name, phone, autoShare)
                            onAnnounce("Saved emergency contact for $name")
                        }
                    )
                }

                // Zone 3: Save Dark Pill Button
                NayanPrimaryPillButton(
                    text = stringResource(R.string.action_save),
                    onClick = {
                        if (nameField.isNotBlank()) {
                            if (voiceNoteState.isRecording) {
                                val recorded = onStopRecording()
                                if (recorded != null) {
                                    draftVoicePath = recorded.filePath
                                    draftVoiceDurationMs = recorded.durationMs
                                }
                            }
                            onSaveItem(
                                if (isCreatingNew) 0L else selectedItemId.coerceAtLeast(0L),
                                nameField,
                                noteField,
                                activeIconType,
                                activeColorSlot,
                                activeTakenMask,
                                draftVoicePath,
                                draftVoiceDurationMs,
                                reminderEnabled,
                                reminderHour,
                                reminderMinute,
                                reminderDaysMask
                            )
                            unsavedTempRecordingPath = null
                            val savedTitle = nameField.trim()
                            saveFeedbackText = if (reminderEnabled) {
                                val t = ReminderScheduleCalculator.formatReminderTime(reminderHour, reminderMinute)
                                "Saved \"$savedTitle\" • Reminder $t"
                            } else {
                                "Saved \"$savedTitle\" offline"
                            }
                            onAnnounce("Saved note for $savedTitle")
                            if (isCreatingNew) {
                                isCreatingNew = false
                                selectedItemId = -1L
                            }
                        }
                    },
                    enabled = nameField.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    testTagName = "caregiver_save_button"
                )
            } else {
                // Activity Timeline Tab
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (activityLogs.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = NayanColors.SurfaceContainer,
                            border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No offline activity recorded yet.",
                                style = NayanTextStyles.BodyLg,
                                color = NayanColors.OnSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    } else {
                        activityLogs.forEach { log ->
                            ActivityLogCard(log = log)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceAmplitudeMeter(
    amplitude: Float,
    modifier: Modifier = Modifier
) {
    val barFactors = listOf(0.45f, 0.75f, 1.0f, 0.65f, 0.9f, 0.6f, 0.4f)
    Row(
        modifier = modifier.height(28.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        barFactors.forEach { factor ->
            val h = (6f + (22f * amplitude * factor)).dp
            Box(
                modifier = Modifier
                    .width(8.dp)
                    .height(h)
                    .clip(CircleShape)
                    .background(NayanColors.Sos)
            )
        }
    }
}

@Composable
private fun CaregiverTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTagName: String
) {
    Column(
        modifier = Modifier
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(top = 6.dp)
            .testTag(testTagName),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = NayanTextStyles.LabelLg,
            color = if (selected) NayanColors.OnSurface else NayanColors.OnSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Box(
            modifier = Modifier
                .width(52.dp)
                .height(2.dp)
                .background(if (selected) NayanColors.Primary else NayanColors.SurfacePeach.copy(alpha = 0f))
        )
    }
}

@Composable
private fun SavedItemListRow(
    item: SavedItemEntity,
    isSelected: Boolean,
    isPlayingVoice: Boolean,
    onPlayVoice: () -> Unit,
    onClick: () -> Unit
) {
    val (badgeBg, badgeFg) = when (item.colorSlot) {
        0 -> NayanColors.HeroPeach to NayanColors.OnHero
        1 -> NayanColors.HeroPink to NayanColors.OnHero
        2 -> NayanColors.OfflineContainer to NayanColors.OnOfflineContainer
        else -> NayanColors.WarningContainer to NayanColors.OnWarningContainer
    }
    val icon = when (item.iconType) {
        "medication" -> Icons.Outlined.Medication
        "kitchen" -> Icons.Outlined.Kitchen
        "key" -> Icons.Outlined.Key
        else -> Icons.Outlined.PushPin
    }
    val hasVoice = remember(item.voiceNotePath) {
        val path = item.voiceNotePath
        !path.isNullOrBlank() && File(path).let { it.exists() && it.length() > 0L }
    }

    val shape = RoundedCornerShape(20.dp)
    Surface(
        shape = shape,
        color = NayanColors.SurfaceContainer,
        border = if (isSelected) {
            BorderStroke(2.dp, NayanColors.AccentOrange)
        } else {
            BorderStroke(1.dp, NayanColors.OutlineVariant)
        },
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("caregiver_item_row_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(badgeBg)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = badgeFg,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = item.name,
                        style = NayanTextStyles.TitleLg,
                        color = NayanColors.OnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = item.note,
                        style = NayanTextStyles.BodyMd,
                        color = NayanColors.OnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.reminderEnabled || hasVoice) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (item.reminderEnabled) {
                                Text(
                                    text = ReminderScheduleCalculator.formatReminderTime(
                                        item.reminderHour,
                                        item.reminderMinute
                                    ),
                                    style = NayanTextStyles.LabelSm,
                                    color = NayanColors.OnWarningContainer
                                )
                            }
                            if (item.reminderEnabled && hasVoice) {
                                Text(
                                    text = "•",
                                    style = NayanTextStyles.LabelSm,
                                    color = NayanColors.OnSurfaceMuted
                                )
                            }
                            if (hasVoice) {
                                Text(
                                    text = "Voice ${ReminderScheduleCalculator.formatDurationMs(item.voiceNoteDurationMs)}",
                                    style = NayanTextStyles.LabelSm,
                                    color = NayanColors.OnOfflineContainer
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (hasVoice) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onPlayVoice)
                            .testTag("caregiver_row_play_${item.id}")
                    ) {
                        Icon(
                            imageVector = if (isPlayingVoice) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                            contentDescription = if (isPlayingVoice) "Stop ${item.name} voice note" else "Play ${item.name} voice note",
                            tint = if (isPlayingVoice) NayanColors.AccentOrange else NayanColors.OnOfflineContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Edit ${item.name}",
                        tint = if (isSelected) NayanColors.OnSurface else NayanColors.OnSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ActivityLogCard(log: ActivityLogEntity) {
    val (bg, fg, icon) = when (log.category) {
        "vision" -> Triple(NayanColors.HeroPeach, NayanColors.OnHero, Icons.Outlined.Visibility)
        "face" -> Triple(NayanColors.HeroPink, NayanColors.OnHero, Icons.Outlined.Face)
        "sos" -> Triple(NayanColors.SosScrim, NayanColors.Sos, Icons.Outlined.Warning)
        "memory" -> Triple(NayanColors.OfflineContainer, NayanColors.OnOfflineContainer, Icons.Outlined.NotificationsActive)
        else -> Triple(NayanColors.WarningContainer, NayanColors.OnWarningContainer, Icons.Outlined.Edit)
    }

    val timeLabel = remember(log.timestamp) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(log.timestamp))
    }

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
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(bg)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = log.title,
                        style = NayanTextStyles.LabelLg,
                        color = NayanColors.OnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = timeLabel,
                        style = NayanTextStyles.LabelSm,
                        color = NayanColors.OnSurfaceMuted
                    )
                }
                Text(
                    text = log.subtitle,
                    style = NayanTextStyles.BodyMd,
                    color = NayanColors.OnSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
