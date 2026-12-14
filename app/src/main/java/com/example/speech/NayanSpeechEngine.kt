package com.example.speech

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class NayanSpeechEngine(context: Context) {
    private var tts: TextToSpeech? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private var currentSpeechRate: Float = 1.0f
    @Volatile
    private var activeUtteranceId: String? = null
    private var onUtteranceDone: ((String) -> Unit)? = null
    private var onWordRange: ((Int, Int) -> Unit)? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
                tts?.setSpeechRate(currentSpeechRate)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        mainHandler.post {
                            if (utteranceId == activeUtteranceId) {
                                _isSpeaking.value = true
                            }
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post {
                            if (utteranceId == activeUtteranceId) {
                                _isSpeaking.value = false
                                utteranceId?.let { onUtteranceDone?.invoke(it) }
                            }
                        }
                    }

                    @Deprecated("Deprecated in API 21")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post {
                            if (utteranceId == activeUtteranceId) {
                                _isSpeaking.value = false
                            }
                        }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        mainHandler.post {
                            if (utteranceId == activeUtteranceId) {
                                _isSpeaking.value = false
                            }
                        }
                    }

                    override fun onRangeStart(
                        utteranceId: String?,
                        start: Int,
                        end: Int,
                        frame: Int
                    ) {
                        mainHandler.post {
                            if (utteranceId == activeUtteranceId) {
                                onWordRange?.invoke(start, end)
                            }
                        }
                    }
                })
                _isReady.value = true
            } else {
                _isReady.value = false
            }
        }
    }

    fun setSpeechRate(rate: Float) {
        currentSpeechRate = rate.coerceIn(0.5f, 2.0f)
        tts?.setSpeechRate(currentSpeechRate)
    }

    fun speak(
        text: String,
        utteranceId: String = "nayan_${System.nanoTime()}",
        onWordHighlight: ((Int, Int) -> Unit)? = null,
        onComplete: ((String) -> Unit)? = null
    ) {
        activeUtteranceId = utteranceId
        onWordRange = onWordHighlight
        onUtteranceDone = onComplete
        val engine = tts
        if (engine != null && _isReady.value) {
            engine.setSpeechRate(currentSpeechRate)
            val params = Bundle()
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        } else {
            _isSpeaking.value = false
        }
    }

    fun stop() {
        activeUtteranceId = null
        onWordRange = null
        onUtteranceDone = null
        tts?.stop()
        _isSpeaking.value = false
    }

    fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
    }
}
