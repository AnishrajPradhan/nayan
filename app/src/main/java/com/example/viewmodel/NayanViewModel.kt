package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActivityLogEntity
import com.example.data.NayanDatabase
import com.example.data.NayanPreferencesRepository
import com.example.data.NayanRepository
import com.example.data.NayanSettings
import com.example.data.SavedItemEntity
import com.example.face.FaceGestureAnalyzer
import com.example.face.FaceGestureConfig
import com.example.face.FaceGestureEngine
import com.example.face.FaceGestureEvent
import com.example.face.FaceGestureObservation
import com.example.face.NormalizedFacePoint
import com.example.memory.CaregiverVoiceNoteEngine
import com.example.memory.MemoryReminderScheduler
import com.example.memory.RecordedVoiceNote
import com.example.memory.ReminderScheduleCalculator
import com.example.memory.VoiceNoteAudioState
import com.example.speech.NayanSpeechEngine
import com.example.vision.LiveOcrFrameResult
import com.example.vision.OcrTextRecognizer
import com.example.vision.RawOcrOutput
import com.example.vision.VisionOcrOutcome
import com.example.vision.VisionOcrParser
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class VisionSubMode(val label: String, val framingPrompt: String) {
    READ("Read", "Hold steady, label in frame"),
    DESCRIBE("Describe", "Hold steady, document in frame"),
    CURRENCY("Currency", "Hold steady, note in frame")
}

enum class VisionScreenState {
    CAMERA,
    SCANNING,
    BLURRY_ERROR,
    RESULT
}

data class VisionStatTile(
    val label: String,
    val value: String,
    val iconKey: String, // medication, science, pill, schedule, visibility, currency, check, info
    val badgeColorSlot: Int // 0=peach, 1=pink, 2=offline, 3=warning
)

data class VisionReadingResult(
    val mode: VisionSubMode,
    val sentences: List<String>,
    val defaultHighlightWord: String,
    val advisoryText: String,
    val stats: List<VisionStatTile>,
    val capturedImageUri: Uri? = null
)

data class FacePhrase(
    val id: String,
    val label: String,
    val spokenText: String,
    val iconKey: String,
    val badgeSlot: Int // 0=accent, 1=peach, 2=pink, 3=warning, 4=offline, 5=sos
)

data class VisionUiState(
    val subMode: VisionSubMode = VisionSubMode.READ,
    val screenState: VisionScreenState = VisionScreenState.CAMERA,
    val selectedImageUri: Uri? = null,
    val readingResult: VisionReadingResult = NayanViewModel.defaultReadingResultFor(VisionSubMode.READ),
    val activeSentenceIndex: Int = 0,
    val activeWordStart: Int = -1,
    val activeWordEnd: Int = -1,
    val highlightedWord: String = "tablet",
    val isPlaying: Boolean = false,
    val errorMessage: String = "Text is blurry. Move closer",
    val liveTextDetected: Boolean = false,
    val liveLineCount: Int = 0,
    val liveSnippet: String = "",
    val liveReadEnabled: Boolean = false,
    val savedToMemory: Boolean = false
)

enum class FaceBoardMode {
    RESPONSES,
    NAVIGATE
}

enum class FaceNavDestination(
    val id: String,
    val label: String,
    val spokenLabel: String,
    val iconKey: String,
    val badgeSlot: Int
) {
    VISION("vision", "Vision Reader", "Opening Vision Reader", "visibility", 0),
    MEMORY("memory", "Memory Mode", "Opening Memory Mode", "schedule", 1),
    CAREGIVER("caregiver", "Caregiver Notes", "Opening Caregiver Notes", "edit", 2),
    GESTURE_SETUP("gesture_setup", "Gesture Setup", "Opening Gesture Setup", "tune", 3),
    PAUSE("pause", "Pause Tracking", "Pausing face tracking", "pause", 4),
    HOME("home", "Home Modes", "Returning to Home Modes", "home", 5)
}

data class FaceControlUiState(
    val boardMode: FaceBoardMode = FaceBoardMode.RESPONSES,
    val phrases: List<FacePhrase> = NayanViewModel.defaultFacePhrases(),
    val navDestinations: List<FaceNavDestination> = FaceNavDestination.entries,
    val focusedIndex: Int = 0,
    val navFocusedIndex: Int = 0,
    val isPaused: Boolean = false,
    val lastSpokenPhrase: String? = null,
    val resumeLeftSeen: Boolean = false,
    val useLiveCamera: Boolean = false,
    val cameraActive: Boolean = false,
    val faceDetected: Boolean = false,
    val liveLandmarks: List<NormalizedFacePoint> = emptyList(),
    val imageAspectRatio: Float = 0.75f,
    val sosHoldProgress: Float = 0f,
    val activeGestureBadge: String? = null,
    val handsFreeHomeEnabled: Boolean = false,
    val homeFocusedIndex: Int = 0
)

data class MemoryUiState(
    val currentItemIndex: Int = 0,
    val isIdentifying: Boolean = false,
    val statusPillText: String = "Point at an item",
    val useLiveCamera: Boolean = false
)

class NayanViewModel(application: Application) : AndroidViewModel(application) {
    private val database = NayanDatabase.getInstance(application)
    private val preferences = NayanPreferencesRepository(application)
    private val repository = NayanRepository(database, preferences)
    val speechEngine = NayanSpeechEngine(application)
    val ocrRecognizer = OcrTextRecognizer(application)
    val faceAnalyzer = FaceGestureAnalyzer()
    val voiceNoteEngine = CaregiverVoiceNoteEngine(application)
    val reminderScheduler = MemoryReminderScheduler(application)
    private val faceGestureEngine = FaceGestureEngine()
    private val homeFaceGestureEngine = FaceGestureEngine()

    val settings: StateFlow<NayanSettings> = repository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NayanSettings()
    )

    val savedItems: StateFlow<List<SavedItemEntity>> = repository.savedItems.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val activityLogs: StateFlow<List<ActivityLogEntity>> = repository.activityLogs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val isSpeechReady: StateFlow<Boolean> = speechEngine.isReady
    val isSpeaking: StateFlow<Boolean> = speechEngine.isSpeaking
    val voiceNoteState: StateFlow<VoiceNoteAudioState> = voiceNoteEngine.state

    private val _isDownloadingModel = MutableStateFlow(false)
    val isDownloadingModel: StateFlow<Boolean> = _isDownloadingModel.asStateFlow()

    private val _modelDownloadProgress = MutableStateFlow(0f)
    val modelDownloadProgress: StateFlow<Float> = _modelDownloadProgress.asStateFlow()

    private val _visionState = MutableStateFlow(VisionUiState())
    val visionState: StateFlow<VisionUiState> = _visionState.asStateFlow()

    private val _faceState = MutableStateFlow(FaceControlUiState())
    val faceState: StateFlow<FaceControlUiState> = _faceState.asStateFlow()

    private val _memoryState = MutableStateFlow(MemoryUiState())
    val memoryState: StateFlow<MemoryUiState> = _memoryState.asStateFlow()

    private var scanJob: Job? = null
    private var readingJob: Job? = null
    private var gestureBadgeJob: Job? = null
    private var latestLiveRawOcr: RawOcrOutput? = null
    private var lastLiveSpokenText: String = ""
    private var lastLiveSpokenAtMs: Long = 0L

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
            reminderScheduler.syncAllReminders(repository.getAllItemsSync())
        }
    }

    // --- Setup Actions ---

    fun completeSetup() {
        viewModelScope.launch {
            repository.setSetupCompleted(true)
        }
    }

    fun toggleSimulatedModelMissing() {
        viewModelScope.launch {
            val currentlyReady = settings.value.offlineModelReady
            repository.setOfflineModelReady(!currentlyReady)
        }
    }

    fun downloadOfflineModelPack() {
        if (_isDownloadingModel.value) return
        viewModelScope.launch {
            _isDownloadingModel.value = true
            _modelDownloadProgress.value = 0f
            for (step in 1..10) {
                delay(120L)
                _modelDownloadProgress.value = step / 10f
            }
            repository.setOfflineModelReady(true)
            _isDownloadingModel.value = false
            repository.logActivity(
                title = "Offline AI model verified",
                subtitle = "2.58 GB on-device pack ready for zero-internet use",
                category = "caregiver"
            )
        }
    }

    // --- Vision OCR & Read-Aloud Actions ---

    fun selectVisionSubMode(mode: VisionSubMode) {
        _visionState.update { it.copy(subMode = mode) }
        if (settings.value.spokenGuidanceEnabled) {
            speechEngine.speak("${mode.label} mode. ${mode.framingPrompt}")
        }
    }

    fun toggleSpokenGuidance() {
        val next = !settings.value.spokenGuidanceEnabled
        viewModelScope.launch {
            repository.setSpokenGuidance(next)
        }
        if (next) {
            speechEngine.speak("Spoken guidance on")
        } else {
            speechEngine.stop()
        }
    }

    fun toggleVisionLiveRead() {
        val next = !_visionState.value.liveReadEnabled
        lastLiveSpokenText = ""
        lastLiveSpokenAtMs = 0L
        _visionState.update { it.copy(liveReadEnabled = next) }
        if (next) {
            speechEngine.setSpeechRate(settings.value.speechRate)
            speechEngine.speak("Live read on. Point camera at a signboard or label.")
        } else {
            speechEngine.stop()
        }
    }

    fun onLiveOcrFrame(frame: LiveOcrFrameResult) {
        if (frame.hasText && frame.rawOutput != null) {
            latestLiveRawOcr = frame.rawOutput
        } else if (!frame.hasText) {
            latestLiveRawOcr = null
        }

        _visionState.update {
            if (it.liveTextDetected == frame.hasText &&
                it.liveLineCount == frame.lineCount &&
                it.liveSnippet == frame.snippet
            ) {
                it
            } else {
                it.copy(
                    liveTextDetected = frame.hasText,
                    liveLineCount = frame.lineCount,
                    liveSnippet = frame.snippet
                )
            }
        }

        val current = _visionState.value
        if (current.screenState == VisionScreenState.CAMERA &&
            current.liveReadEnabled &&
            frame.hasText &&
            frame.snippet.length >= 3
        ) {
            val now = System.currentTimeMillis()
            val textToSpeak = frame.rawOutput?.lines?.take(3)?.joinToString(". ") ?: frame.snippet
            val isSame = VisionOcrParser.isSubstantiallySameLiveText(lastLiveSpokenText, textToSpeak)
            if (!isSame && now - lastLiveSpokenAtMs >= 2_600L) {
                lastLiveSpokenText = textToSpeak
                lastLiveSpokenAtMs = now
                speechEngine.setSpeechRate(settings.value.speechRate)
                speechEngine.speak(textToSpeak)
            }
        }
    }

    fun processLatestLiveFrameForOcr(): Boolean {
        val raw = latestLiveRawOcr ?: return false
        scanJob?.cancel()
        readingJob?.cancel()
        speechEngine.stop()
        applyOcrOutcome(
            raw = raw,
            mode = _visionState.value.subMode,
            capturedUri = null
        )
        return true
    }

    fun saveCurrentVisionResultToMemory() {
        val result = _visionState.value.readingResult
        val fullText = result.sentences.joinToString(" ").trim()
        if (fullText.isBlank()) return

        val firstStat = result.stats.firstOrNull()
        val isMedicine = firstStat?.label.equals("Medicine", ignoreCase = true)
        val itemTitle = when {
            isMedicine && !firstStat?.value.isNullOrBlank() && firstStat?.value != "Medicine label" ->
                firstStat!!.value
            firstStat?.label.equals("Sign Type", ignoreCase = true) ->
                result.stats.getOrNull(1)?.value?.takeIf { it.isNotBlank() } ?: "Scanned Signboard"
            else ->
                result.sentences.firstOrNull()?.take(28)?.trimEnd('.', ':', ';') ?: "Scanned Note"
        }

        viewModelScope.launch {
            repository.saveItem(
                SavedItemEntity(
                    name = itemTitle,
                    note = fullText.take(220),
                    iconType = if (isMedicine) "medication" else "custom",
                    colorSlot = if (isMedicine) 0 else 2,
                    takenDaysMask = 0,
                    reminderEnabled = false
                )
            )
            _visionState.update { it.copy(savedToMemory = true) }
            if (settings.value.spokenGuidanceEnabled) {
                speechEngine.speak("Saved $itemTitle to Memory notes")
            }
        }
    }

    fun beginVisionCapture() {
        scanJob?.cancel()
        readingJob?.cancel()
        speechEngine.stop()
        _visionState.update {
            it.copy(
                screenState = VisionScreenState.SCANNING,
                isPlaying = false
            )
        }
        if (settings.value.spokenGuidanceEnabled) {
            speechEngine.speak("Scanning, hold steady")
        }
    }

    fun onVisionCaptureError(message: String) {
        scanJob?.cancel()
        readingJob?.cancel()
        _visionState.update {
            it.copy(
                screenState = VisionScreenState.BLURRY_ERROR,
                errorMessage = message,
                isPlaying = false
            )
        }
        if (settings.value.spokenGuidanceEnabled) {
            speechEngine.speak(message)
        }
    }

    fun processCapturedImageForOcr(imageUri: Uri) {
        scanJob?.cancel()
        readingJob?.cancel()
        speechEngine.stop()

        val currentMode = _visionState.value.subMode
        _visionState.update {
            it.copy(
                selectedImageUri = imageUri,
                screenState = VisionScreenState.SCANNING,
                isPlaying = false
            )
        }

        scanJob = viewModelScope.launch {
            try {
                val rawOcr = ocrRecognizer.recognizeFromUri(imageUri)
                applyOcrOutcome(
                    raw = rawOcr,
                    mode = currentMode,
                    capturedUri = imageUri
                )
            } catch (_: Exception) {
                val fallbackMsg = "Could not read text clearly. Move closer and try again"
                _visionState.update {
                    it.copy(
                        screenState = VisionScreenState.BLURRY_ERROR,
                        errorMessage = fallbackMsg,
                        isPlaying = false
                    )
                }
                if (settings.value.spokenGuidanceEnabled) {
                    speechEngine.speak(fallbackMsg)
                }
            }
        }
    }

    private fun applyOcrOutcome(
        raw: RawOcrOutput,
        mode: VisionSubMode,
        capturedUri: Uri?
    ) {
        when (
            val outcome = VisionOcrParser.parse(
                raw = raw,
                mode = mode,
                capturedUri = capturedUri,
                speechRate = settings.value.speechRate
            )
        ) {
            is VisionOcrOutcome.BlurryOrEmpty -> {
                _visionState.update {
                    it.copy(
                        screenState = VisionScreenState.BLURRY_ERROR,
                        errorMessage = outcome.message,
                        isPlaying = false
                    )
                }
                if (settings.value.spokenGuidanceEnabled) {
                    speechEngine.speak(outcome.message)
                }
            }

            is VisionOcrOutcome.Success -> {
                val result = outcome.result
                val firstSentence = result.sentences.firstOrNull().orEmpty()
                val initialRange = findFirstWordRange(firstSentence)
                _visionState.update {
                    it.copy(
                        screenState = VisionScreenState.RESULT,
                        readingResult = result,
                        activeSentenceIndex = 0,
                        activeWordStart = initialRange.first,
                        activeWordEnd = initialRange.last,
                        highlightedWord = result.defaultHighlightWord,
                        isPlaying = true,
                        savedToMemory = false
                    )
                }
                viewModelScope.launch {
                    repository.logActivity(
                        title = "${mode.label} OCR scan completed",
                        subtitle = firstSentence,
                        category = "vision"
                    )
                }
                speakCurrentVisionSentence(autoAdvance = true)
            }
        }
    }

    fun resetVisionToCamera() {
        scanJob?.cancel()
        readingJob?.cancel()
        speechEngine.stop()
        lastLiveSpokenText = ""
        _visionState.update {
            it.copy(
                screenState = VisionScreenState.CAMERA,
                selectedImageUri = null,
                isPlaying = false,
                activeWordStart = -1,
                activeWordEnd = -1,
                savedToMemory = false
            )
        }
    }

    fun cycleSpeechRate() {
        val rates = listOf(0.75f, 1.0f, 1.25f, 1.5f)
        val current = settings.value.speechRate
        val nextIdx = (rates.indexOfFirst { kotlin.math.abs(it - current) < 0.05f } + 1) % rates.size
        val nextRate = rates[nextIdx]
        speechEngine.setSpeechRate(nextRate)
        viewModelScope.launch {
            repository.setSpeechRate(nextRate)
        }
        if (_visionState.value.screenState == VisionScreenState.RESULT && _visionState.value.isPlaying) {
            speakCurrentVisionSentence(autoAdvance = true)
        }
    }

    fun toggleVisionPlayback() {
        val nowPlaying = !_visionState.value.isPlaying
        _visionState.update { it.copy(isPlaying = nowPlaying) }
        if (nowPlaying) {
            speakCurrentVisionSentence(autoAdvance = true)
        } else {
            readingJob?.cancel()
            speechEngine.stop()
        }
    }

    fun selectVisionSentence(index: Int) {
        val state = _visionState.value
        if (state.readingResult.sentences.isEmpty()) return
        val clamped = index.coerceIn(0, state.readingResult.sentences.lastIndex)
        val sentence = state.readingResult.sentences[clamped]
        val range = findFirstWordRange(sentence)
        _visionState.update {
            it.copy(
                activeSentenceIndex = clamped,
                activeWordStart = range.first,
                activeWordEnd = range.last,
                highlightedWord = extractWordAt(sentence, range),
                isPlaying = true
            )
        }
        speakCurrentVisionSentence(autoAdvance = true)
    }

    fun nextVisionSentence() {
        val state = _visionState.value
        val maxIndex = (state.readingResult.sentences.size - 1).coerceAtLeast(0)
        selectVisionSentence((state.activeSentenceIndex + 1).coerceAtMost(maxIndex))
    }

    fun previousVisionSentence() {
        val state = _visionState.value
        selectVisionSentence((state.activeSentenceIndex - 1).coerceAtLeast(0))
    }

    fun replayVisionReading() {
        selectVisionSentence(0)
    }

    private fun speakCurrentVisionSentence(autoAdvance: Boolean) {
        readingJob?.cancel()
        val state = _visionState.value
        val sentenceIndex = state.activeSentenceIndex
        val sentence = state.readingResult.sentences.getOrNull(sentenceIndex) ?: return

        val initialRange = findFirstWordRange(sentence)
        _visionState.update {
            it.copy(
                activeWordStart = initialRange.first,
                activeWordEnd = initialRange.last,
                highlightedWord = extractWordAt(sentence, initialRange)
            )
        }

        val rate = settings.value.speechRate
        speechEngine.setSpeechRate(rate)

        if (!speechEngine.isReady.value) {
            // If the device TTS service is unavailable, still provide timed visual word-by-word reading
            startVisualWordWalkFallback(sentenceIndex, sentence, rate, autoAdvance)
            return
        }

        var receivedNativeRange = false
        speechEngine.speak(
            text = sentence,
            onWordHighlight = { start, end ->
                receivedNativeRange = true
                readingJob?.cancel()
                if (start >= 0 && end <= sentence.length && end > start) {
                    val word = sentence.substring(start, end).trim('.', ',', ';', ':')
                    _visionState.update {
                        it.copy(
                            activeWordStart = start,
                            activeWordEnd = end,
                            highlightedWord = if (word.isNotBlank()) word else it.highlightedWord
                        )
                    }
                }
            },
            onComplete = {
                readingJob?.cancel()
                if (autoAdvance) {
                    advanceAfterSentence(sentenceIndex)
                } else {
                    _visionState.update { it.copy(isPlaying = false) }
                }
            }
        )

        // Fallback highlight progression if platform TTS voice doesn't emit onRangeStart callbacks
        readingJob = viewModelScope.launch {
            delay(650L)
            if (!receivedNativeRange && _visionState.value.isPlaying && _visionState.value.activeSentenceIndex == sentenceIndex) {
                walkSentenceWordsVisually(sentenceIndex, sentence, rate)
            }
        }
    }

    private fun startVisualWordWalkFallback(
        sentenceIndex: Int,
        sentence: String,
        rate: Float,
        autoAdvance: Boolean
    ) {
        readingJob = viewModelScope.launch {
            walkSentenceWordsVisually(sentenceIndex, sentence, rate)
            if (autoAdvance && _visionState.value.isPlaying && _visionState.value.activeSentenceIndex == sentenceIndex) {
                advanceAfterSentence(sentenceIndex)
            } else {
                _visionState.update { it.copy(isPlaying = false) }
            }
        }
    }

    private suspend fun walkSentenceWordsVisually(
        sentenceIndex: Int,
        sentence: String,
        rate: Float
    ) {
        val wordMatches = Regex("""\S+""").findAll(sentence).toList()
        val msPerWord = (380f / rate.coerceIn(0.5f, 2.0f)).toLong().coerceAtLeast(160L)
        for (match in wordMatches) {
            if (!_visionState.value.isPlaying || _visionState.value.activeSentenceIndex != sentenceIndex) {
                return
            }
            val start = match.range.first
            val end = match.range.last + 1
            _visionState.update {
                it.copy(
                    activeWordStart = start,
                    activeWordEnd = end,
                    highlightedWord = match.value.trim('.', ',', ';', ':')
                )
            }
            delay(msPerWord)
        }
    }

    private fun advanceAfterSentence(finishedSentenceIndex: Int) {
        val latest = _visionState.value
        if (latest.isPlaying &&
            latest.activeSentenceIndex == finishedSentenceIndex &&
            finishedSentenceIndex + 1 < latest.readingResult.sentences.size
        ) {
            _visionState.update {
                it.copy(activeSentenceIndex = finishedSentenceIndex + 1)
            }
            speakCurrentVisionSentence(autoAdvance = true)
        } else if (latest.activeSentenceIndex == finishedSentenceIndex) {
            _visionState.update { it.copy(isPlaying = false) }
        }
    }

    private fun findFirstWordRange(sentence: String): IntRange {
        val match = Regex("""\S+""").find(sentence)
        return if (match != null) match.range.first..(match.range.last + 1) else -1..-1
    }

    private fun extractWordAt(sentence: String, range: IntRange): String {
        return if (range.first >= 0 && range.last <= sentence.length && range.last > range.first) {
            sentence.substring(range.first, range.last).trim('.', ',', ';', ':')
        } else {
            ""
        }
    }

    // --- Face Control & Hands-Free Navigation Actions ---

    private fun currentFaceGestureConfig(): FaceGestureConfig {
        val s = settings.value
        return FaceGestureConfig(
            eyebrowEnabled = s.eyebrowEnabled,
            eyebrowSensitivity = s.eyebrowSensitivity,
            mouthEnabled = s.mouthEnabled,
            mouthSensitivity = s.mouthSensitivity,
            headTurnEnabled = s.headTurnEnabled,
            headTurnSensitivity = s.headTurnSensitivity
        )
    }

    private fun flashGestureBadge(label: String) {
        gestureBadgeJob?.cancel()
        _faceState.update { it.copy(activeGestureBadge = label) }
        gestureBadgeJob = viewModelScope.launch {
            delay(1_100L)
            _faceState.update { it.copy(activeGestureBadge = null) }
        }
    }

    fun setFaceCameraActive(active: Boolean) {
        _faceState.update {
            it.copy(
                cameraActive = active,
                faceDetected = if (!active) false else it.faceDetected,
                liveLandmarks = if (!active) emptyList() else it.liveLandmarks,
                sosHoldProgress = if (!active) 0f else it.sosHoldProgress
            )
        }
    }

    fun selectFaceBoardMode(mode: FaceBoardMode) {
        _faceState.update { it.copy(boardMode = mode) }
        if (settings.value.spokenGuidanceEnabled) {
            speechEngine.speak(
                if (mode == FaceBoardMode.RESPONSES) "Quick responses mode" else "Hands-free navigation mode"
            )
        }
    }

    fun toggleHandsFreeHomeNavigation() {
        val next = !_faceState.value.handsFreeHomeEnabled
        homeFaceGestureEngine.reset()
        _faceState.update { it.copy(handsFreeHomeEnabled = next) }
        if (settings.value.spokenGuidanceEnabled) {
            speechEngine.speak(
                if (next) {
                    "Hands-free navigation on. Raise eyebrows to switch modes. Open mouth to start."
                } else {
                    "Hands-free navigation off"
                }
            )
        }
    }

    fun setHomeFocusedIndex(index: Int) {
        _faceState.update { it.copy(homeFocusedIndex = index.coerceIn(0, 2)) }
    }

    fun onFaceControlObservation(
        observation: FaceGestureObservation,
        onTriggerSos: () -> Unit,
        onNavigateDestination: (FaceNavDestination) -> Unit
    ) {
        val currentState = _faceState.value
        val result = faceGestureEngine.processFrame(
            observation = observation,
            config = currentFaceGestureConfig(),
            isPaused = currentState.isPaused
        )

        _faceState.update {
            it.copy(
                faceDetected = result.faceDetected,
                liveLandmarks = result.normalizedLandmarks,
                imageAspectRatio = result.imageAspectRatio,
                sosHoldProgress = result.sosHoldProgress
            )
        }

        when (result.triggeredEvent) {
            FaceGestureEvent.BrowRaiseNext -> {
                flashGestureBadge("Brow Raise: Next")
                cycleNextFaceFocus()
            }

            FaceGestureEvent.MouthOpenSpeak -> {
                flashGestureBadge(
                    if (_faceState.value.boardMode == FaceBoardMode.RESPONSES) {
                        "Mouth Open: Speak"
                    } else {
                        "Mouth Open: Open"
                    }
                )
                activateFocusedFaceItem(
                    onTriggerSos = onTriggerSos,
                    onNavigateDestination = onNavigateDestination
                )
            }

            FaceGestureEvent.HeadTurnSos -> {
                flashGestureBadge("Head Turn: SOS")
                onTriggerSos()
            }

            FaceGestureEvent.PausedLookLeft -> {
                onPausedLookLeft()
            }

            FaceGestureEvent.PausedResume -> {
                resumeFaceControl()
            }

            null -> Unit
        }
    }

    fun onHomeFaceObservation(
        observation: FaceGestureObservation,
        onLaunchHomeMode: (Int) -> Unit,
        onTriggerSos: () -> Unit
    ) {
        if (!_faceState.value.handsFreeHomeEnabled) return
        val result = homeFaceGestureEngine.processFrame(
            observation = observation,
            config = currentFaceGestureConfig(),
            isPaused = false
        )
        _faceState.update {
            it.copy(
                faceDetected = result.faceDetected,
                sosHoldProgress = result.sosHoldProgress
            )
        }

        val modeNames = listOf("Vision", "Face Control", "Memory")
        when (result.triggeredEvent) {
            FaceGestureEvent.BrowRaiseNext -> {
                val nextIdx = (_faceState.value.homeFocusedIndex + 1) % modeNames.size
                _faceState.update { it.copy(homeFocusedIndex = nextIdx) }
                speakAnnouncement("${modeNames[nextIdx]} focused")
            }

            FaceGestureEvent.MouthOpenSpeak -> {
                val idx = _faceState.value.homeFocusedIndex
                speakAnnouncement("Starting ${modeNames[idx]}")
                onLaunchHomeMode(idx)
            }

            FaceGestureEvent.HeadTurnSos -> {
                onTriggerSos()
            }

            else -> Unit
        }
    }

    fun selectFacePhrase(index: Int, speakImmediately: Boolean = true) {
        val phrases = _faceState.value.phrases
        val safeIdx = index.coerceIn(0, phrases.lastIndex)
        val phrase = phrases[safeIdx]
        _faceState.update {
            it.copy(
                focusedIndex = safeIdx,
                lastSpokenPhrase = if (speakImmediately) phrase.label else it.lastSpokenPhrase
            )
        }
        if (speakImmediately) {
            speechEngine.setSpeechRate(settings.value.speechRate)
            speechEngine.speak(phrase.spokenText)
            viewModelScope.launch {
                repository.logActivity(
                    title = "Face phrase spoken: ${phrase.label}",
                    subtitle = phrase.spokenText,
                    category = "face"
                )
            }
        }
    }

    fun cycleNextFaceFocus() {
        val state = _faceState.value
        if (state.boardMode == FaceBoardMode.RESPONSES) {
            val nextIdx = (state.focusedIndex + 1) % state.phrases.size
            _faceState.update { it.copy(focusedIndex = nextIdx) }
            val phrase = state.phrases[nextIdx]
            if (settings.value.spokenGuidanceEnabled) {
                speechEngine.speak(phrase.label)
            }
        } else {
            val nextIdx = (state.navFocusedIndex + 1) % state.navDestinations.size
            _faceState.update { it.copy(navFocusedIndex = nextIdx) }
            val dest = state.navDestinations[nextIdx]
            if (settings.value.spokenGuidanceEnabled) {
                speechEngine.speak(dest.label)
            }
        }
    }

    fun activateFocusedFaceItem(
        onTriggerSos: () -> Unit,
        onNavigateDestination: (FaceNavDestination) -> Unit
    ) {
        val state = _faceState.value
        if (state.boardMode == FaceBoardMode.RESPONSES) {
            val phrase = state.phrases.getOrNull(state.focusedIndex) ?: return
            selectFacePhrase(state.focusedIndex, speakImmediately = true)
            if (phrase.id == "caregiver") {
                onTriggerSos()
            }
        } else {
            val dest = state.navDestinations.getOrNull(state.navFocusedIndex) ?: return
            activateFaceNavDestination(dest, onNavigateDestination)
        }
    }

    fun activateFaceNavDestination(
        dest: FaceNavDestination,
        onNavigateDestination: (FaceNavDestination) -> Unit
    ) {
        val idx = _faceState.value.navDestinations.indexOf(dest).coerceAtLeast(0)
        _faceState.update { it.copy(navFocusedIndex = idx) }
        if (settings.value.spokenGuidanceEnabled) {
            speechEngine.speak(dest.spokenLabel)
        }
        viewModelScope.launch {
            repository.logActivity(
                title = "Hands-free navigation: ${dest.label}",
                subtitle = "Selected via Face Control",
                category = "face"
            )
        }
        if (dest == FaceNavDestination.PAUSE) {
            pauseFaceControl()
        } else {
            if (dest == FaceNavDestination.HOME) {
                _faceState.update { it.copy(handsFreeHomeEnabled = true) }
            }
            onNavigateDestination(dest)
        }
    }

    fun pauseFaceControl() {
        speechEngine.stop()
        faceGestureEngine.reset()
        _faceState.update {
            it.copy(
                isPaused = true,
                resumeLeftSeen = false,
                sosHoldProgress = 0f,
                activeGestureBadge = null
            )
        }
    }

    fun onPausedLookLeft() {
        _faceState.update { it.copy(resumeLeftSeen = true) }
        if (settings.value.spokenGuidanceEnabled) {
            speechEngine.speak("Now look right to resume")
        }
    }

    fun resumeFaceControl() {
        faceGestureEngine.reset()
        _faceState.update {
            it.copy(
                isPaused = false,
                resumeLeftSeen = false,
                sosHoldProgress = 0f,
                activeGestureBadge = null
            )
        }
        if (settings.value.spokenGuidanceEnabled) {
            speechEngine.speak("Face control active")
        }
    }

    fun saveGestureSettings(
        eyebrowEnabled: Boolean,
        eyebrowSensitivity: Int,
        mouthEnabled: Boolean,
        mouthSensitivity: Int,
        headTurnEnabled: Boolean,
        headTurnSensitivity: Int
    ) {
        viewModelScope.launch {
            repository.updateGestureSettings(
                eyebrowEnabled = eyebrowEnabled,
                eyebrowSensitivity = eyebrowSensitivity,
                mouthEnabled = mouthEnabled,
                mouthSensitivity = mouthSensitivity,
                headTurnEnabled = headTurnEnabled,
                headTurnSensitivity = headTurnSensitivity
            )
            repository.logActivity(
                title = "Face gesture setup saved",
                subtitle = "Eyebrow $eyebrowSensitivity/5 • Mouth $mouthSensitivity/5 • Head $headTurnSensitivity/5",
                category = "face"
            )
        }
    }

    // --- Memory, Reminders & Caregiver Voice Notes Actions ---

    fun focusMemoryItemById(itemId: Long, autoPlayReminder: Boolean = false) {
        viewModelScope.launch {
            val items = savedItems.value.ifEmpty { repository.getAllItemsSync() }
            val index = items.indexOfFirst { it.id == itemId }
            if (index >= 0) {
                val item = items[index]
                _memoryState.update {
                    it.copy(
                        currentItemIndex = index,
                        statusPillText = "Reminder: ${item.name}"
                    )
                }
                if (autoPlayReminder) {
                    playOrStopMemoryItemAudio(item, forcePlay = true)
                }
            }
        }
    }

    fun selectMemoryItemIndex(index: Int) {
        val items = savedItems.value
        if (items.isEmpty()) return
        val wrapped = ((index % items.size) + items.size) % items.size
        voiceNoteEngine.stopPlayback()
        speechEngine.stop()
        _memoryState.update {
            it.copy(
                currentItemIndex = wrapped,
                statusPillText = items[wrapped].name
            )
        }
    }

    fun identifyNextMemoryItem() {
        val items = savedItems.value
        if (items.isEmpty()) return

        viewModelScope.launch {
            voiceNoteEngine.stopPlayback()
            speechEngine.stop()
            _memoryState.update {
                it.copy(isIdentifying = true, statusPillText = "Recognising item…")
            }
            delay(450L)
            val nextIndex = (_memoryState.value.currentItemIndex + 1) % items.size
            val item = items[nextIndex]
            val hasVoice = voiceNoteEngine.hasRecordedFile(item.voiceNotePath)
            _memoryState.update {
                it.copy(
                    currentItemIndex = nextIndex,
                    isIdentifying = false,
                    statusPillText = if (hasVoice) {
                        "Playing caregiver voice note"
                    } else {
                        "Matched: ${item.name}"
                    }
                )
            }
            playOrStopMemoryItemAudio(item, forcePlay = true)
            repository.logActivity(
                title = "${item.name} recognised",
                subtitle = if (hasVoice) "Caregiver voice note played" else item.note,
                category = "memory"
            )
            delay(2_600L)
            _memoryState.update { it.copy(statusPillText = "Point at an item") }
        }
    }

    fun playOrStopMemoryItemAudio(item: SavedItemEntity, forcePlay: Boolean = false) {
        val currentAudio = voiceNoteEngine.state.value
        if (!forcePlay && currentAudio.isPlaying && currentAudio.playingItemId == item.id) {
            voiceNoteEngine.stopPlayback()
            _memoryState.update { it.copy(statusPillText = "Point at an item") }
            return
        }

        val voicePath = item.voiceNotePath
        if (voiceNoteEngine.hasRecordedFile(voicePath)) {
            speechEngine.stop()
            val started = voiceNoteEngine.playVoiceNote(
                filePath = voicePath!!,
                itemId = item.id,
                onCompleted = {
                    _memoryState.update { it.copy(statusPillText = "Point at an item") }
                }
            )
            if (started) {
                _memoryState.update { it.copy(statusPillText = "Playing caregiver voice note") }
                return
            }
        }

        // Graceful offline TTS fallback when no caregiver recording is attached
        voiceNoteEngine.stopPlayback()
        speakMemoryItem(item)
    }

    fun speakMemoryItem(item: SavedItemEntity) {
        speechEngine.setSpeechRate(settings.value.speechRate)
        speechEngine.speak("${item.name}. ${item.note}")
    }

    fun stopAllAudio() {
        speechEngine.stop()
        voiceNoteEngine.stopPlayback()
    }

    fun startCaregiverVoiceRecording(): Boolean {
        speechEngine.stop()
        return voiceNoteEngine.startRecording()
    }

    fun stopCaregiverVoiceRecording(): RecordedVoiceNote? = voiceNoteEngine.stopRecording()

    fun cancelCaregiverVoiceRecording() {
        voiceNoteEngine.cancelRecording()
    }

    fun togglePreviewVoiceNote(filePath: String, itemId: Long? = null) {
        val current = voiceNoteEngine.state.value
        if (current.isPlaying && current.playingFilePath == filePath) {
            voiceNoteEngine.stopPlayback()
        } else {
            speechEngine.stop()
            voiceNoteEngine.playVoiceNote(filePath = filePath, itemId = itemId)
        }
    }

    fun deleteVoiceNoteFile(filePath: String?) {
        voiceNoteEngine.deleteVoiceNoteFile(filePath)
    }

    fun clearVoiceNoteError() {
        voiceNoteEngine.clearError()
    }

    fun triggerTestReminder(item: SavedItemEntity): Boolean {
        val posted = reminderScheduler.postReminderNotification(item)
        playOrStopMemoryItemAudio(item, forcePlay = true)
        viewModelScope.launch {
            repository.logActivity(
                title = "Reminder tested: ${item.name}",
                subtitle = if (posted) {
                    "Notification sent (${ReminderScheduleCalculator.formatReminderTime(item.reminderHour, item.reminderMinute)})"
                } else {
                    "Played reminder aloud (notifications permission off)"
                },
                category = "memory"
            )
        }
        return posted
    }

    fun toggleMemoryDay(item: SavedItemEntity, dayIndex: Int) {
        viewModelScope.launch {
            repository.toggleTakenDay(item, dayIndex)
            val bit = 1 shl dayIndex
            val nowTaken = ((item.takenDaysMask xor bit) and bit) != 0
            if (nowTaken && dayIndex == ReminderScheduleCalculator.currentDayOfWeekIndex()) {
                reminderScheduler.dismissNotification(item.id)
            }
        }
    }

    fun toggleMemoryLiveCamera() {
        _memoryState.update { it.copy(useLiveCamera = !it.useLiveCamera) }
    }

    fun saveCaregiverItem(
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
    ) {
        val trimmedName = name.trim()
        val trimmedNote = note.trim()
        if (trimmedName.isBlank()) return

        viewModelScope.launch {
            val previous = if (id > 0L) repository.getItemById(id) else null
            val entity = SavedItemEntity(
                id = id,
                name = trimmedName,
                note = trimmedNote.ifBlank { "No reminder note added yet." },
                iconType = iconType,
                colorSlot = colorSlot,
                takenDaysMask = takenDaysMask,
                voiceNotePath = voiceNotePath,
                voiceNoteDurationMs = if (voiceNotePath.isNullOrBlank()) 0L else voiceNoteDurationMs,
                reminderEnabled = reminderEnabled,
                reminderHour = reminderHour.coerceIn(0, 23),
                reminderMinute = reminderMinute.coerceIn(0, 59),
                reminderDaysMask = reminderDaysMask and 0b1111111
            )
            val savedId = repository.saveItem(entity)
            val persisted = entity.copy(id = savedId)

            // Clean up replaced/deleted old recording file
            val oldPath = previous?.voiceNotePath
            if (!oldPath.isNullOrBlank() && oldPath != voiceNotePath) {
                voiceNoteEngine.deleteVoiceNoteFile(oldPath)
            }

            // Sync offline AlarmManager schedule
            if (persisted.reminderEnabled) {
                reminderScheduler.scheduleReminder(persisted)
                val timeText = ReminderScheduleCalculator.formatReminderTime(
                    persisted.reminderHour,
                    persisted.reminderMinute
                )
                val daysText = ReminderScheduleCalculator.formatReminderDaysSummary(persisted.reminderDaysMask)
                repository.logActivity(
                    title = "Reminder scheduled: ${persisted.name}",
                    subtitle = "$timeText • $daysText",
                    category = "memory"
                )
            } else {
                reminderScheduler.cancelReminder(savedId)
            }
        }
    }

    fun deleteCaregiverItem(item: SavedItemEntity) {
        viewModelScope.launch {
            reminderScheduler.cancelReminder(item.id)
            reminderScheduler.dismissNotification(item.id)
            voiceNoteEngine.deleteVoiceNoteFile(item.voiceNotePath)
            repository.deleteItem(item.id)
            repository.logActivity(
                title = "Removed ${item.name}",
                subtitle = "Deleted saved item and reminder",
                category = "caregiver"
            )
        }
    }

    fun updateCaregiverContact(
        name: String,
        phone: String,
        autoShareLocation: Boolean
    ) {
        viewModelScope.launch {
            repository.updateCaregiverContact(
                name = name,
                phone = phone,
                autoShareLocation = autoShareLocation
            )
            repository.logActivity(
                title = "SOS contact updated",
                subtitle = "$name • $phone",
                category = "caregiver"
            )
        }
    }

    fun logSosEvent(cancelled: Boolean) {
        val name = settings.value.caregiverName
        viewModelScope.launch {
            repository.logActivity(
                title = if (cancelled) "Emergency SOS cancelled" else "Emergency SOS dialled",
                subtitle = if (cancelled) {
                    "Stopped before calling $name"
                } else {
                    "Opened cellular dialer for $name (${settings.value.caregiverPhone})"
                },
                category = "sos"
            )
        }
    }

    fun logSosLocationShared(viaSms: Boolean, hasCoordinates: Boolean) {
        val name = settings.value.caregiverName
        viewModelScope.launch {
            repository.logActivity(
                title = if (viaSms) "SOS location texted" else "SOS location shared",
                subtitle = if (hasCoordinates) {
                    "Shared live GPS coordinates with $name"
                } else {
                    "Prepared emergency alert for $name"
                },
                category = "sos"
            )
        }
    }

    fun speakAnnouncement(text: String) {
        if (settings.value.spokenGuidanceEnabled) {
            speechEngine.setSpeechRate(settings.value.speechRate)
            speechEngine.speak(text)
        }
    }

    override fun onCleared() {
        super.onCleared()
        scanJob?.cancel()
        readingJob?.cancel()
        gestureBadgeJob?.cancel()
        speechEngine.shutdown()
        ocrRecognizer.close()
        faceAnalyzer.close()
        voiceNoteEngine.release()
    }

    companion object {
        fun defaultFacePhrases(): List<FacePhrase> = listOf(
            FacePhrase("water", "Water", "I would like some water please.", "water_drop", 0),
            FacePhrase("medicine", "Medicine", "I need my medicine please.", "medication", 1),
            FacePhrase("pain", "Pain", "I am feeling pain and need assistance.", "healing", 2),
            FacePhrase("caregiver", "Call caregiver", "Please call my caregiver now.", "call", 3),
            FacePhrase("yes", "Yes", "Yes.", "check_circle", 4),
            FacePhrase("no", "No", "No.", "cancel", 5)
        )

        fun defaultReadingResultFor(
            mode: VisionSubMode,
            capturedUri: Uri? = null
        ): VisionReadingResult {
            return VisionReadingResult(
                mode = mode,
                sentences = listOf(
                    "Paracetamol 650 mg.",
                    "Take 1 tablet after meals.",
                    "Do not exceed 4 doses in 24 hours."
                ),
                defaultHighlightWord = "tablet",
                advisoryText = "Confirm with a pharmacist",
                stats = listOf(
                    VisionStatTile("Medicine", "Paracetamol", "medication", 0),
                    VisionStatTile("Strength", "650 mg", "science", 1),
                    VisionStatTile("Dose", "1 tablet", "pill", 2),
                    VisionStatTile("Max per day", "4", "schedule", 3)
                ),
                capturedImageUri = capturedUri
            )
        }
    }
}
