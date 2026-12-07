package com.example.engine

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VoiceListenState(
    val isAvailable: Boolean = true,
    val isListening: Boolean = false,
    val partialText: String = "",
    val recognizedText: String = "",
    val rmsDb: Float = 0f,
    val errorMessage: String? = null
)

/**
 * Self-contained on-device Bengali voice recognition wrapper powered by Android's
 * built-in SpeechRecognizer — zero external cloud API keys required.
 */
class VoiceRecognitionController(
    private val context: Context,
    private val onFinalSpeech: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var prefixToAppend: String = ""

    private val _state = MutableStateFlow(
        VoiceListenState(isAvailable = SpeechRecognizer.isRecognitionAvailable(context))
    )
    val state: StateFlow<VoiceListenState> = _state.asStateFlow()

    fun refreshAvailability(): Boolean {
        val available = SpeechRecognizer.isRecognitionAvailable(context)
        _state.value = _state.value.copy(isAvailable = available)
        return available
    }

    fun updateTranscriptDraft(text: String) {
        _state.value = _state.value.copy(recognizedText = text, partialText = "", errorMessage = null)
    }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null)
    }

    fun startListening(appendToExisting: String = "") {
        mainHandler.post {
            val available = SpeechRecognizer.isRecognitionAvailable(context)
            if (!available) {
                _state.value = _state.value.copy(
                    isAvailable = false,
                    isListening = false,
                    errorMessage = "এই ডিভাইসে ভয়েস রেকগনিশন সার্ভিস নেই — নিচের বক্সে বাংলায় লিখে নির্দেশ দিন।"
                )
                return@post
            }

            prefixToAppend = appendToExisting.trim()
            runCatching { recognizer?.destroy() }
            recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _state.value = _state.value.copy(
                            isAvailable = true,
                            isListening = true,
                            partialText = "",
                            errorMessage = null
                        )
                    }

                    override fun onBeginningOfSpeech() = Unit

                    override fun onRmsChanged(rmsdB: Float) {
                        val norm = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        _state.value = _state.value.copy(rmsDb = norm)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        _state.value = _state.value.copy(isListening = false, rmsDb = 0f)
                    }

                    override fun onError(error: Int) {
                        val msg = when (error) {
                            SpeechRecognizer.ERROR_AUDIO -> "অডিও গ্রহণে সমস্যা হয়েছে"
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "মাইক্রোফোন অনুমতি (RECORD_AUDIO) প্রয়োজন"
                            SpeechRecognizer.ERROR_NO_MATCH -> "কোনো স্পষ্ট কথা শোনা যায়নি — আবার বলুন বা লিখে দিন"
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "কথা বলার সময় শেষ হয়েছে — আবার মাইকে ট্যাপ করুন"
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                                "ভয়েস-টু-টেক্সট ইঞ্জিনে সমস্যা — নিচে লিখেও নির্দেশ দিতে পারবেন"
                            else -> "ভয়েস শনাক্ত করা যায়নি (কোড $error) — লিখে নির্দেশ দিতে পারেন"
                        }
                        _state.value = _state.value.copy(
                            isListening = false,
                            rmsDb = 0f,
                            partialText = "",
                            errorMessage = if (error == SpeechRecognizer.ERROR_CLIENT) null else msg
                        )
                    }

                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val spoken = matches?.firstOrNull()?.trim().orEmpty()
                        val combined = if (prefixToAppend.isNotBlank() && spoken.isNotBlank()) {
                            "$prefixToAppend। $spoken"
                        } else {
                            spoken.ifBlank { prefixToAppend }
                        }
                        _state.value = _state.value.copy(
                            isListening = false,
                            rmsDb = 0f,
                            partialText = "",
                            recognizedText = combined,
                            errorMessage = null
                        )
                        if (spoken.isNotBlank()) {
                            onFinalSpeech(combined)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val partial = matches?.firstOrNull()?.trim().orEmpty()
                        if (partial.isNotBlank()) {
                            val combined = if (prefixToAppend.isNotBlank()) "$prefixToAppend। $partial" else partial
                            _state.value = _state.value.copy(partialText = combined)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bn-BD")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            _state.value = _state.value.copy(isListening = true, errorMessage = null, partialText = "")
            runCatching {
                recognizer?.startListening(intent)
            }.onFailure { err ->
                _state.value = _state.value.copy(
                    isListening = false,
                    errorMessage = err.localizedMessage ?: "ভয়েস লিসেনার চালু করা যায়নি"
                )
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            runCatching { recognizer?.stopListening() }
            _state.value = _state.value.copy(isListening = false, rmsDb = 0f)
        }
    }

    fun release() {
        mainHandler.post {
            runCatching {
                recognizer?.cancel()
                recognizer?.destroy()
            }
            recognizer = null
        }
    }
}
