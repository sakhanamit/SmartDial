package com.smartdial.app.telecom

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.smartdial.app.domain.model.AnnouncementLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

/**
 * Announces incoming caller names via Android [TextToSpeech] in English (India) and
 * 10 major Indian languages (Hindi, Bengali, Telugu, Marathi, Tamil, Gujarati, Kannada,
 * Malayalam, Punjabi, Odia). Handles audio ducking, graceful fallback when a device voice
 * pack isn't installed, and immediate stop on answer/decline.
 */
class CallerAnnouncer(context: Context) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var pendingUtterance: (() -> Unit)? = null
    private var focusRequest: AudioFocusRequest? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _lastStatusNote = MutableStateFlow<String?>(null)
    val lastStatusNote: StateFlow<String?> = _lastStatusNote.asStateFlow()

    init {
        runCatching {
            tts = TextToSpeech(appContext, this).apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                        abandonAudioFocus()
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                        abandonAudioFocus()
                    }
                })
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isInitialized = true
            pendingUtterance?.invoke()
            pendingUtterance = null
        } else {
            isInitialized = false
            _lastStatusNote.value = "Text-to-Speech engine unavailable on this device."
        }
    }

    fun announce(
        callerName: String,
        language: AnnouncementLanguage,
        isSpam: Boolean = false
    ) {
        val speakAction = {
            val engine = tts
            if (engine != null && isInitialized) {
                val desiredLocale = Locale.forLanguageTag(language.languageTag)
                val availability = engine.isLanguageAvailable(desiredLocale)

                val effectiveLanguage = if (
                    availability >= TextToSpeech.LANG_AVAILABLE
                ) {
                    engine.language = desiredLocale
                    _lastStatusNote.value = null
                    language
                } else {
                    // Graceful fallback to English (India) or US English while notifying user
                    val fallback = Locale.forLanguageTag("en-IN")
                    engine.language = if (engine.isLanguageAvailable(fallback) >= TextToSpeech.LANG_AVAILABLE) {
                        fallback
                    } else {
                        Locale.ENGLISH
                    }
                    _lastStatusNote.value = "${language.displayName} voice pack not installed on device — using English fallback."
                    AnnouncementLanguage.ENGLISH_IN
                }

                val phrase = if (effectiveLanguage == language) {
                    language.formatAnnouncement(callerName, isSpam)
                } else {
                    effectiveLanguage.formatAnnouncement(callerName, isSpam)
                }

                requestAudioFocus()
                engine.setSpeechRate(0.95f)
                engine.setPitch(1.0f)
                val utteranceId = "smartdial_${UUID.randomUUID()}"
                _isSpeaking.value = true
                engine.speak(phrase, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            }
        }

        if (isInitialized) {
            speakAction()
        } else {
            pendingUtterance = speakAction
        }
    }

    fun isLanguageInstalled(language: AnnouncementLanguage): Boolean {
        val engine = tts ?: return false
        if (!isInitialized) return false
        return engine.isLanguageAvailable(Locale.forLanguageTag(language.languageTag)) >= TextToSpeech.LANG_AVAILABLE
    }

    fun stop() {
        pendingUtterance = null
        runCatching { tts?.stop() }
        _isSpeaking.value = false
        abandonAudioFocus()
    }

    fun shutdown() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
        isInitialized = false
    }

    private fun requestAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .build()
            focusRequest = req
            runCatching { audioManager.requestAudioFocus(req) }
        }
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { runCatching { audioManager.abandonAudioFocusRequest(it) } }
            focusRequest = null
        }
    }
}
