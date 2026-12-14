package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.memory.MemoryReminderScheduler
import com.example.ui.screens.CaregiverEditScreen
import com.example.ui.screens.FaceControlScreen
import com.example.ui.screens.FirstRunSetupScreen
import com.example.ui.screens.GestureSetupScreen
import com.example.ui.screens.MemoryCameraScreen
import com.example.ui.screens.ModeSelectionScreen
import com.example.ui.screens.SosConfirmationScreen
import com.example.ui.screens.VisionScreen
import com.example.ui.theme.NayanTheme
import com.example.viewmodel.NayanViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object NayanRoutes {
    const val ROUTE_FIRST_RUN_SETUP = "first_run_setup"
    const val ROUTE_MODE_SELECTION = "mode_selection"
    const val ROUTE_VISION = "vision"
    const val ROUTE_FACE_CONTROL = "face_control"
    const val ROUTE_GESTURE_SETUP = "gesture_setup"
    const val ROUTE_MEMORY_CAMERA = "memory_camera"
    const val ROUTE_CAREGIVER_EDIT = "caregiver_edit"
    const val ROUTE_SOS_CONFIRMATION = "sos_confirmation"
}

data class ReminderDeepLink(
    val itemId: Long,
    val autoPlay: Boolean,
    val eventId: Long = System.nanoTime()
)

class MainActivity : ComponentActivity() {
    private val _pendingReminder = MutableStateFlow<ReminderDeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleReminderIntent(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        setContent {
            NayanTheme {
                NayanApp(
                    pendingReminderFlow = _pendingReminder.asStateFlow(),
                    onConsumePendingReminder = { _pendingReminder.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleReminderIntent(intent)
    }

    private fun handleReminderIntent(intent: Intent?) {
        val itemId = intent?.getLongExtra(MemoryReminderScheduler.EXTRA_OPEN_MEMORY_ITEM_ID, -1L) ?: -1L
        if (itemId > 0L) {
            val autoPlay = intent?.getBooleanExtra(MemoryReminderScheduler.EXTRA_AUTOPLAY_VOICE_NOTE, true) ?: true
            _pendingReminder.value = ReminderDeepLink(itemId = itemId, autoPlay = autoPlay)
        }
    }
}

@Composable
fun NayanApp(
    viewModel: NayanViewModel = viewModel(),
    pendingReminderFlow: StateFlow<ReminderDeepLink?> = MutableStateFlow(null),
    onConsumePendingReminder: () -> Unit = {}
) {
    val navController = rememberNavController()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val savedItems by viewModel.savedItems.collectAsStateWithLifecycle()
    val activityLogs by viewModel.activityLogs.collectAsStateWithLifecycle()
    val isSpeechReady by viewModel.isSpeechReady.collectAsStateWithLifecycle()
    val isDownloadingModel by viewModel.isDownloadingModel.collectAsStateWithLifecycle()
    val downloadProgress by viewModel.modelDownloadProgress.collectAsStateWithLifecycle()
    val visionState by viewModel.visionState.collectAsStateWithLifecycle()
    val faceState by viewModel.faceState.collectAsStateWithLifecycle()
    val memoryState by viewModel.memoryState.collectAsStateWithLifecycle()
    val voiceNoteState by viewModel.voiceNoteState.collectAsStateWithLifecycle()
    val pendingReminder by pendingReminderFlow.collectAsStateWithLifecycle()

    LaunchedEffect(pendingReminder) {
        val deepLink = pendingReminder ?: return@LaunchedEffect
        viewModel.focusMemoryItemById(deepLink.itemId, autoPlayReminder = deepLink.autoPlay)
        navController.navigate(NayanRoutes.ROUTE_MEMORY_CAMERA) {
            launchSingleTop = true
        }
        onConsumePendingReminder()
    }

    val openSos: () -> Unit = {
        viewModel.stopAllAudio()
        navController.navigate(NayanRoutes.ROUTE_SOS_CONFIRMATION) {
            launchSingleTop = true
        }
    }

    val returnHome: () -> Unit = {
        viewModel.stopAllAudio()
        if (!navController.popBackStack(NayanRoutes.ROUTE_MODE_SELECTION, inclusive = false)) {
            navController.navigate(NayanRoutes.ROUTE_MODE_SELECTION) {
                popUpTo(NayanRoutes.ROUTE_FIRST_RUN_SETUP) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = NayanRoutes.ROUTE_FIRST_RUN_SETUP
    ) {
        composable(NayanRoutes.ROUTE_FIRST_RUN_SETUP) {
            FirstRunSetupScreen(
                offlineModelReady = settings.offlineModelReady,
                isDownloadingModel = isDownloadingModel,
                downloadProgress = downloadProgress,
                isSpeechReady = isSpeechReady,
                onToggleModelState = { viewModel.toggleSimulatedModelMissing() },
                onDownloadModel = { viewModel.downloadOfflineModelPack() },
                onContinue = {
                    viewModel.completeSetup()
                    navController.navigate(NayanRoutes.ROUTE_MODE_SELECTION) {
                        popUpTo(NayanRoutes.ROUTE_FIRST_RUN_SETUP) { inclusive = true }
                    }
                }
            )
        }

        composable(NayanRoutes.ROUTE_MODE_SELECTION) {
            val openVisionMode: () -> Unit = {
                viewModel.resetVisionToCamera()
                navController.navigate(NayanRoutes.ROUTE_VISION)
            }
            val openFaceMode: () -> Unit = {
                viewModel.resumeFaceControl()
                navController.navigate(NayanRoutes.ROUTE_FACE_CONTROL)
            }
            val openMemoryMode: () -> Unit = {
                navController.navigate(NayanRoutes.ROUTE_MEMORY_CAMERA)
            }

            ModeSelectionScreen(
                faceAnalyzer = viewModel.faceAnalyzer,
                handsFreeEnabled = faceState.handsFreeHomeEnabled,
                focusedIndex = faceState.homeFocusedIndex,
                onToggleHandsFree = { viewModel.toggleHandsFreeHomeNavigation() },
                onSetFocusedIndex = { viewModel.setHomeFocusedIndex(it) },
                onHomeFaceObservation = { obs ->
                    viewModel.onHomeFaceObservation(
                        observation = obs,
                        onLaunchHomeMode = { idx ->
                            when (idx) {
                                0 -> openVisionMode()
                                1 -> openFaceMode()
                                else -> openMemoryMode()
                            }
                        },
                        onTriggerSos = openSos
                    )
                },
                onStartVision = openVisionMode,
                onStartFaceControl = openFaceMode,
                onStartMemory = openMemoryMode,
                onOpenCaregiverNotes = {
                    navController.navigate(NayanRoutes.ROUTE_CAREGIVER_EDIT)
                },
                onOpenSos = openSos,
                onAnnounceFocus = { viewModel.speakAnnouncement(it) }
            )
        }

        composable(NayanRoutes.ROUTE_VISION) {
            VisionScreen(
                state = visionState,
                ocrRecognizer = viewModel.ocrRecognizer,
                spokenGuidanceEnabled = settings.spokenGuidanceEnabled,
                speechRate = settings.speechRate,
                onBackToHome = returnHome,
                onOpenSos = openSos,
                onSelectSubMode = { viewModel.selectVisionSubMode(it) },
                onToggleSpokenGuidance = { viewModel.toggleSpokenGuidance() },
                onToggleLiveRead = { viewModel.toggleVisionLiveRead() },
                onLiveOcrFrame = { frame -> viewModel.onLiveOcrFrame(frame) },
                onBeginCapture = { viewModel.beginVisionCapture() },
                onImageCapturedForOcr = { uri -> viewModel.processCapturedImageForOcr(uri) },
                onScanLiveFrameFallback = { viewModel.processLatestLiveFrameForOcr() },
                onCaptureError = { msg -> viewModel.onVisionCaptureError(msg) },
                onResetToCamera = { viewModel.resetVisionToCamera() },
                onCycleSpeechRate = { viewModel.cycleSpeechRate() },
                onTogglePlayback = { viewModel.toggleVisionPlayback() },
                onSelectSentence = { idx -> viewModel.selectVisionSentence(idx) },
                onPreviousSentence = { viewModel.previousVisionSentence() },
                onNextSentence = { viewModel.nextVisionSentence() },
                onReplayReading = { viewModel.replayVisionReading() },
                onSaveResultToMemory = { viewModel.saveCurrentVisionResultToMemory() }
            )
        }

        composable(NayanRoutes.ROUTE_FACE_CONTROL) {
            val navigateFromFace: (com.example.viewmodel.FaceNavDestination) -> Unit = { dest ->
                when (dest) {
                    com.example.viewmodel.FaceNavDestination.VISION -> {
                        viewModel.resetVisionToCamera()
                        navController.navigate(NayanRoutes.ROUTE_VISION)
                    }
                    com.example.viewmodel.FaceNavDestination.MEMORY -> {
                        navController.navigate(NayanRoutes.ROUTE_MEMORY_CAMERA)
                    }
                    com.example.viewmodel.FaceNavDestination.CAREGIVER -> {
                        navController.navigate(NayanRoutes.ROUTE_CAREGIVER_EDIT)
                    }
                    com.example.viewmodel.FaceNavDestination.GESTURE_SETUP -> {
                        navController.navigate(NayanRoutes.ROUTE_GESTURE_SETUP)
                    }
                    com.example.viewmodel.FaceNavDestination.PAUSE -> {
                        viewModel.pauseFaceControl()
                    }
                    com.example.viewmodel.FaceNavDestination.HOME -> {
                        returnHome()
                    }
                }
            }

            FaceControlScreen(
                state = faceState,
                faceAnalyzer = viewModel.faceAnalyzer,
                onBackToHome = returnHome,
                onOpenSos = openSos,
                onOpenGestureSetup = {
                    navController.navigate(NayanRoutes.ROUTE_GESTURE_SETUP)
                },
                onSelectBoardMode = { viewModel.selectFaceBoardMode(it) },
                onSelectPhrase = { idx ->
                    val phrase = faceState.phrases.getOrNull(idx)
                    viewModel.selectFacePhrase(idx, speakImmediately = true)
                    if (phrase?.id == "caregiver") {
                        openSos()
                    }
                },
                onSelectNavDestination = { dest ->
                    viewModel.activateFaceNavDestination(dest, navigateFromFace)
                },
                onBrowRaiseNext = { viewModel.cycleNextFaceFocus() },
                onMouthOpenActivate = {
                    viewModel.activateFocusedFaceItem(
                        onTriggerSos = openSos,
                        onNavigateDestination = navigateFromFace
                    )
                },
                onFaceObservation = { obs ->
                    viewModel.onFaceControlObservation(
                        observation = obs,
                        onTriggerSos = openSos,
                        onNavigateDestination = navigateFromFace
                    )
                },
                onCameraActiveChanged = { viewModel.setFaceCameraActive(it) },
                onPause = { viewModel.pauseFaceControl() },
                onLookLeft = { viewModel.onPausedLookLeft() },
                onResume = { viewModel.resumeFaceControl() }
            )
        }

        composable(NayanRoutes.ROUTE_GESTURE_SETUP) {
            GestureSetupScreen(
                settings = settings,
                faceAnalyzer = viewModel.faceAnalyzer,
                onBackToHome = returnHome,
                onOpenSos = openSos,
                onAnnounce = { viewModel.speakAnnouncement(it) },
                onPrevious = { navController.popBackStack() },
                onSaveAndContinue = { browOn, browSens, mouthOn, mouthSens, headOn, headSens ->
                    viewModel.saveGestureSettings(
                        eyebrowEnabled = browOn,
                        eyebrowSensitivity = browSens,
                        mouthEnabled = mouthOn,
                        mouthSensitivity = mouthSens,
                        headTurnEnabled = headOn,
                        headTurnSensitivity = headSens
                    )
                    navController.popBackStack()
                }
            )
        }

        composable(NayanRoutes.ROUTE_MEMORY_CAMERA) {
            MemoryCameraScreen(
                state = memoryState,
                savedItems = savedItems,
                voiceNoteState = voiceNoteState,
                onBackToHome = returnHome,
                onOpenSos = openSos,
                onReplayNote = { viewModel.playOrStopMemoryItemAudio(it) },
                onStopAudio = { viewModel.stopAllAudio() },
                onToggleDay = { item, dayIdx -> viewModel.toggleMemoryDay(item, dayIdx) },
                onOpenCaregiverEdit = {
                    viewModel.stopAllAudio()
                    navController.navigate(NayanRoutes.ROUTE_CAREGIVER_EDIT)
                },
                onIdentifyAndRemind = { viewModel.identifyNextMemoryItem() }
            )
        }

        composable(NayanRoutes.ROUTE_CAREGIVER_EDIT) {
            CaregiverEditScreen(
                savedItems = savedItems,
                activityLogs = activityLogs,
                voiceNoteState = voiceNoteState,
                caregiverName = settings.caregiverName,
                caregiverPhone = settings.caregiverPhone,
                autoShareLocationOnSos = settings.autoShareLocationOnSos,
                onSaveCaregiverContact = { name, phone, autoShare ->
                    viewModel.updateCaregiverContact(name, phone, autoShare)
                },
                onBackToHome = returnHome,
                onOpenSos = openSos,
                onStartRecording = { viewModel.startCaregiverVoiceRecording() },
                onStopRecording = { viewModel.stopCaregiverVoiceRecording() },
                onCancelRecording = { viewModel.cancelCaregiverVoiceRecording() },
                onTogglePreviewVoiceNote = { path, itemId ->
                    viewModel.togglePreviewVoiceNote(path, itemId)
                },
                onDeleteTempVoiceFile = { path -> viewModel.deleteVoiceNoteFile(path) },
                onStopAudio = { viewModel.stopAllAudio() },
                onTriggerTestReminder = { item -> viewModel.triggerTestReminder(item) },
                onSaveItem = { id, name, note, iconType, colorSlot, mask, voicePath, voiceDurationMs, remEnabled, remHour, remMin, remDays ->
                    viewModel.saveCaregiverItem(
                        id = id,
                        name = name,
                        note = note,
                        iconType = iconType,
                        colorSlot = colorSlot,
                        takenDaysMask = mask,
                        voiceNotePath = voicePath,
                        voiceNoteDurationMs = voiceDurationMs,
                        reminderEnabled = remEnabled,
                        reminderHour = remHour,
                        reminderMinute = remMin,
                        reminderDaysMask = remDays
                    )
                },
                onAnnounce = { viewModel.speakAnnouncement(it) }
            )
        }

        composable(NayanRoutes.ROUTE_SOS_CONFIRMATION) {
            SosConfirmationScreen(
                caregiverName = settings.caregiverName,
                caregiverPhone = settings.caregiverPhone,
                autoShareLocationOnSos = settings.autoShareLocationOnSos,
                onAnnounce = { viewModel.speakAnnouncement(it) },
                onCancel = {
                    viewModel.stopAllAudio()
                    viewModel.logSosEvent(cancelled = true)
                    navController.popBackStack()
                },
                onCallTriggered = {
                    viewModel.logSosEvent(cancelled = false)
                },
                onLocationShared = { viaSms, hasCoords ->
                    viewModel.logSosLocationShared(viaSms = viaSms, hasCoordinates = hasCoords)
                }
            )
        }
    }
}
