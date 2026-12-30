package com.yapevoz.app.tts

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Log
import com.yapevoz.app.domain.YapeNotificationParser
import java.util.Locale
import java.util.UUID

/**
 * Wraps Android's TextToSpeech engine to reliably announce Yape payments in Peruvian Spanish.
 * Queues utterances if called before TTS finishes initializing.
 */
class YapeVoiceAnnouncer(context: Context) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var isReady = false
    private val pendingQueue = ArrayDeque<String>()
    private val lock = Any()

    init {
        initTts()
    }

    private fun initTts() {
        synchronized(lock) {
            if (tts != null) return
            tts = TextToSpeech(appContext, this)
        }
    }

    override fun onInit(status: Int) {
        synchronized(lock) {
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return
                configureSpanishLocale(engine)
                engine.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                engine.setSpeechRate(1.0f)
                engine.setPitch(1.0f)
                isReady = true

                while (pendingQueue.isNotEmpty()) {
                    val text = pendingQueue.removeFirst()
                    speakInternal(engine, text)
                }
            } else {
                Log.e(TAG, "TextToSpeech initialization failed with status=$status")
                isReady = false
            }
        }
    }

    fun announceYape(senderName: String, amountCents: Long) {
        val message = YapeNotificationParser.buildAnnouncementText(senderName, amountCents)
        speak(message)
    }

    fun speak(text: String) {
        synchronized(lock) {
            if (tts == null) {
                initTts()
            }
            val engine = tts
            if (isReady && engine != null) {
                speakInternal(engine, text)
            } else {
                pendingQueue.addLast(text)
            }
        }
    }

    private fun speakInternal(engine: TextToSpeech, text: String) {
        val params = Bundle()
        val utteranceId = UUID.randomUUID().toString()
        engine.speak(text, TextToSpeech.QUEUE_ADD, params, utteranceId)
    }

    private fun configureSpanishLocale(engine: TextToSpeech) {
        val preferredLocales = listOf(
            Locale("es", "PE"),
            Locale("es", "419"),
            Locale("es", "MX"),
            Locale("es", "ES"),
            Locale("es")
        )
        for (locale in preferredLocales) {
            val result = engine.setLanguage(locale)
            if (result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED) {
                return
            }
        }
    }

    fun shutdown() {
        synchronized(lock) {
            pendingQueue.clear()
            tts?.stop()
            tts?.shutdown()
            tts = null
            isReady = false
        }
    }

    companion object {
        private const val TAG = "YapeVoiceAnnouncer"
    }
}
