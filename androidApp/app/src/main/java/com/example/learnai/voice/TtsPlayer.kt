package com.example.learnai.voice

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import java.util.Locale
import java.util.UUID

class TtsPlayer(
    private val appContext: Context,
) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ready = false

    private val audioFocus = AudioFocusController(appContext)

    fun init() {
        if (tts != null) return
        tts = TextToSpeech(appContext, this)
    }

    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
        if (!ready) return

        tts?.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )

        // Best-effort default: Chinese.
        tts?.language = Locale.SIMPLIFIED_CHINESE
    }

    fun speak(text: String) {
        if (!ready) return
        if (text.isBlank()) return

        audioFocus.requestFocusForSpeech()

        val utteranceId = UUID.randomUUID().toString()
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun stop() {
        tts?.stop()
        audioFocus.abandonFocus()
    }

    fun shutdown() {
        tts?.stop()
        audioFocus.abandonFocus()
        tts?.shutdown()
        tts = null
        ready = false
    }
}
