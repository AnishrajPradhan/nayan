package com.example.memory

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.ln

data class RecordedVoiceNote(
    val filePath: String,
    val durationMs: Long
)

data class VoiceNoteAudioState(
    val isRecording: Boolean = false,
    val recordingElapsedMs: Long = 0L,
    val recordingAmplitude: Float = 0f,
    val isPlaying: Boolean = false,
    val playingFilePath: String? = null,
    val playingItemId: Long? = null,
    val playbackPositionMs: Long = 0L,
    val playbackDurationMs: Long = 0L,
    val errorMessage: String? = null
) {
    val playbackProgress: Float
        get() = if (playbackDurationMs > 0L) {
            (playbackPositionMs.toFloat() / playbackDurationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

/**
 * Offline on-device audio engine for caregiver voice note recording (MediaRecorder -> local .m4a)
 * and crisp accessibility-focused audio playback (MediaPlayer + AudioAttributes + AudioFocus).
 */
class CaregiverVoiceNoteEngine(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val voiceNotesDir = File(appContext.filesDir, "voice_notes").apply { mkdirs() }
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var mediaRecorder: MediaRecorder? = null
    private var activeRecordingFile: File? = null
    private var recordingStartElapsedRealtime: Long = 0L
    private var recordingPollJob: Job? = null

    private var mediaPlayer: MediaPlayer? = null
    private var playbackPollJob: Job? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    private val _state = MutableStateFlow(VoiceNoteAudioState())
    val state: StateFlow<VoiceNoteAudioState> = _state.asStateFlow()

    fun hasRecordedFile(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        val file = File(path)
        return file.exists() && file.length() > 0L
    }

    fun startRecording(): Boolean {
        stopPlayback()
        cancelRecording()

        val outputFile = File(voiceNotesDir, "caregiver_note_${System.currentTimeMillis()}.m4a")
        return try {
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(appContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44_100)
                setAudioEncodingBitRate(96_000)
                setOutputFile(outputFile.absolutePath)
                prepare()
                start()
            }
            mediaRecorder = recorder
            activeRecordingFile = outputFile
            recordingStartElapsedRealtime = SystemClock.elapsedRealtime()
            _state.update {
                it.copy(
                    isRecording = true,
                    recordingElapsedMs = 0L,
                    recordingAmplitude = 0f,
                    errorMessage = null
                )
            }
            startRecordingPolling()
            true
        } catch (e: Exception) {
            runCatching { outputFile.delete() }
            mediaRecorder = null
            activeRecordingFile = null
            _state.update {
                it.copy(
                    isRecording = false,
                    recordingElapsedMs = 0L,
                    recordingAmplitude = 0f,
                    errorMessage = "Could not start microphone recording."
                )
            }
            false
        }
    }

    fun stopRecording(): RecordedVoiceNote? {
        val recorder = mediaRecorder ?: return null
        val file = activeRecordingFile
        val elapsedMs = (SystemClock.elapsedRealtime() - recordingStartElapsedRealtime).coerceAtLeast(500L)

        recordingPollJob?.cancel()
        recordingPollJob = null
        mediaRecorder = null
        activeRecordingFile = null

        val stoppedCleanly = try {
            recorder.stop()
            true
        } catch (_: Exception) {
            false
        } finally {
            runCatching { recorder.reset() }
            runCatching { recorder.release() }
        }

        _state.update {
            it.copy(
                isRecording = false,
                recordingElapsedMs = 0L,
                recordingAmplitude = 0f,
                errorMessage = if (stoppedCleanly) null else "Recording was too short. Hold and speak clearly."
            )
        }

        if (!stoppedCleanly || file == null || !file.exists() || file.length() == 0L) {
            runCatching { file?.delete() }
            return null
        }

        return RecordedVoiceNote(
            filePath = file.absolutePath,
            durationMs = elapsedMs
        )
    }

    fun cancelRecording() {
        recordingPollJob?.cancel()
        recordingPollJob = null
        mediaRecorder?.let { recorder ->
            runCatching { recorder.stop() }
            runCatching { recorder.reset() }
            runCatching { recorder.release() }
        }
        mediaRecorder = null
        activeRecordingFile?.let { file -> runCatching { file.delete() } }
        activeRecordingFile = null
        _state.update {
            it.copy(
                isRecording = false,
                recordingElapsedMs = 0L,
                recordingAmplitude = 0f
            )
        }
    }

    fun playVoiceNote(
        filePath: String,
        itemId: Long? = null,
        onCompleted: (() -> Unit)? = null
    ): Boolean {
        val file = File(filePath)
        if (!file.exists() || file.length() == 0L) {
            _state.update {
                it.copy(
                    isPlaying = false,
                    playingFilePath = null,
                    playingItemId = null,
                    errorMessage = "Voice note audio file was not found."
                )
            }
            return false
        }

        if (_state.value.isRecording) {
            cancelRecording()
        }
        stopPlayback()

        return try {
            requestAudioFocus()
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()

            val player = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    stopPlayback()
                    onCompleted?.invoke()
                }
                setOnErrorListener { _, _, _ ->
                    stopPlayback()
                    _state.update { it.copy(errorMessage = "Could not play voice note.") }
                    true
                }
                start()
            }

            mediaPlayer = player
            val durationMs = player.duration.toLong().coerceAtLeast(1L)
            _state.update {
                it.copy(
                    isPlaying = true,
                    playingFilePath = file.absolutePath,
                    playingItemId = itemId,
                    playbackPositionMs = 0L,
                    playbackDurationMs = durationMs,
                    errorMessage = null
                )
            }
            startPlaybackPolling()
            true
        } catch (_: Exception) {
            stopPlayback()
            _state.update {
                it.copy(errorMessage = "Unable to play this voice recording.")
            }
            false
        }
    }

    fun stopPlayback() {
        playbackPollJob?.cancel()
        playbackPollJob = null
        mediaPlayer?.let { player ->
            runCatching {
                if (player.isPlaying) {
                    player.stop()
                }
            }
            runCatching { player.reset() }
            runCatching { player.release() }
        }
        mediaPlayer = null
        abandonAudioFocus()
        _state.update {
            it.copy(
                isPlaying = false,
                playingFilePath = null,
                playingItemId = null,
                playbackPositionMs = 0L,
                playbackDurationMs = 0L
            )
        }
    }

    fun deleteVoiceNoteFile(filePath: String?) {
        if (filePath.isNullOrBlank()) return
        if (_state.value.playingFilePath == filePath) {
            stopPlayback()
        }
        runCatching {
            val file = File(filePath)
            if (file.exists()) {
                file.delete()
            }
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun release() {
        cancelRecording()
        stopPlayback()
        engineScope.cancel()
    }

    private fun startRecordingPolling() {
        recordingPollJob?.cancel()
        recordingPollJob = engineScope.launch {
            while (isActive) {
                val recorder = mediaRecorder ?: break
                val elapsed = (SystemClock.elapsedRealtime() - recordingStartElapsedRealtime).coerceAtLeast(0L)
                val rawAmp = runCatching { recorder.maxAmplitude }.getOrDefault(0)
                // Logarithmic normalization for natural visual mic meter responsiveness
                val normalizedAmp = if (rawAmp <= 1) {
                    0.06f
                } else {
                    (ln(rawAmp.toDouble()) / ln(32767.0)).toFloat().coerceIn(0.08f, 1f)
                }
                _state.update {
                    it.copy(
                        recordingElapsedMs = elapsed,
                        recordingAmplitude = normalizedAmp
                    )
                }
                // Safety cap at 60 seconds per caregiver voice note
                if (elapsed >= MAX_RECORDING_DURATION_MS) {
                    break
                }
                delay(80L)
            }
        }
    }

    private fun startPlaybackPolling() {
        playbackPollJob?.cancel()
        playbackPollJob = engineScope.launch {
            while (isActive) {
                val player = mediaPlayer ?: break
                val playing = runCatching { player.isPlaying }.getOrDefault(false)
                if (!playing) break
                val pos = runCatching { player.currentPosition.toLong() }.getOrDefault(0L)
                val dur = runCatching { player.duration.toLong() }.getOrDefault(0L).coerceAtLeast(1L)
                _state.update {
                    it.copy(
                        playbackPositionMs = pos.coerceAtMost(dur),
                        playbackDurationMs = dur
                    )
                }
                delay(80L)
            }
        }
    }

    private fun requestAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs)
                .build()
            audioFocusRequest = req
            runCatching { audioManager.requestAudioFocus(req) }
        } else {
            @Suppress("DEPRECATION")
            runCatching {
                audioManager.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        }
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { req ->
                runCatching { audioManager.abandonAudioFocusRequest(req) }
            }
            audioFocusRequest = null
        }
    }

    companion object {
        const val MAX_RECORDING_DURATION_MS = 60_000L
    }
}
