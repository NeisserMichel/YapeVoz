package com.yapevoz.app.tts

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.util.Log
import com.yapevoz.app.domain.YapeNotificationParser
import java.util.Locale
import java.util.UUID

/**
 * Wraps Android's TextToSpeech engine to reliably announce Yape payments in Spanish
 * using one of 4 curated voice profiles (2 female, 2 male).
 */
class YapeVoiceAnnouncer(context: Context) : TextToSpeech.OnInitListener {

    private data class QueuedSpeech(
        val text: String,
        val preset: VoicePreset,
        val flushQueue: Boolean
    )

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var isReady = false
    private val pendingQueue = ArrayDeque<QueuedSpeech>()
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
                isReady = true

                while (pendingQueue.isNotEmpty()) {
                    val item = pendingQueue.removeFirst()
                    speakInternal(engine, item)
                }
            } else {
                Log.e(TAG, "TextToSpeech initialization failed with status=$status")
                isReady = false
            }
        }
    }

    fun announceYape(
        senderName: String,
        amountCents: Long,
        preset: VoicePreset = VoicePreset.FEMALE_WARM,
        source: com.yapevoz.app.data.PaymentSource = com.yapevoz.app.data.PaymentSource.YAPE
    ) {
        val message = YapeNotificationParser.buildAnnouncementText(senderName, amountCents, source)
        speak(text = message, preset = preset, flushQueue = false)
    }

    fun previewPreset(preset: VoicePreset) {
        val message = YapeNotificationParser.buildAnnouncementText("Juan Pérez", 2500L)
        speak(text = message, preset = preset, flushQueue = true)
    }

    fun speak(
        text: String,
        preset: VoicePreset = VoicePreset.FEMALE_WARM,
        flushQueue: Boolean = false
    ) {
        synchronized(lock) {
            if (tts == null) {
                initTts()
            }
            val item = QueuedSpeech(text = text, preset = preset, flushQueue = flushQueue)
            val engine = tts
            if (isReady && engine != null) {
                speakInternal(engine, item)
            } else {
                if (flushQueue) {
                    pendingQueue.clear()
                }
                pendingQueue.addLast(item)
            }
        }
    }

    private fun speakInternal(engine: TextToSpeech, item: QueuedSpeech) {
        applyVoicePreset(engine, item.preset)
        val params = Bundle()
        val utteranceId = UUID.randomUUID().toString()
        val queueMode = if (item.flushQueue) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        engine.speak(item.text, queueMode, params, utteranceId)
    }

    private fun applyVoicePreset(engine: TextToSpeech, preset: VoicePreset) {
        val spanishVoices = try {
            engine.voices
                ?.filter { voice ->
                    voice.locale?.language.equals("es", ignoreCase = true)
                }
                ?.sortedWith(
                    compareBy<Voice>(
                        { it.isNetworkConnectionRequired },
                        { localePriority(it.locale) },
                        { it.name }
                    )
                )
                .orEmpty()
        } catch (_: Exception) {
            emptyList()
        }

        val matchingGenderVoices = spanishVoices.filter { voice ->
            classifyVoiceGender(voice.name) == preset.gender
        }

        val chosenVoice: Voice? = when {
            matchingGenderVoices.isNotEmpty() -> {
                matchingGenderVoices[preset.variantIndex % matchingGenderVoices.size]
            }
            spanishVoices.isNotEmpty() -> {
                val baseIndex = if (preset.gender == VoiceGender.FEMALE) 0 else 2
                spanishVoices[(baseIndex + preset.variantIndex) % spanishVoices.size]
            }
            else -> null
        }

        val hasExactGenderMatch = matchingGenderVoices.isNotEmpty()

        if (chosenVoice != null) {
            try {
                engine.voice = chosenVoice
            } catch (_: Exception) {
                configureSpanishLocale(engine)
            }
        } else {
            configureSpanishLocale(engine)
        }

        if (hasExactGenderMatch) {
            engine.setPitch(preset.matchedPitch)
            engine.setSpeechRate(preset.matchedRate)
        } else {
            engine.setPitch(preset.fallbackPitch)
            engine.setSpeechRate(preset.fallbackRate)
        }
    }

    private fun configureSpanishLocale(engine: TextToSpeech) {
        val preferredLocales = listOf(
            Locale("es", "PE"),
            Locale("es", "419"),
            Locale("es", "US"),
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

        // Known Google & Samsung Spanish TTS voice identifiers
        private val FEMALE_HINTS = listOf(
            "sfb", "esc", "esg", "eea", "eec", "eee",
            "female", "mujer", "femenin", "-f-", "_f_"
        )
        private val MALE_HINTS = listOf(
            "esd", "esf", "esh", "eed", "eef", "eeg",
            "male", "hombre", "varon", "masculin", "-m-", "_m_"
        )

        internal fun classifyVoiceGender(voiceName: String): VoiceGender? {
            val lower = voiceName.lowercase(Locale.ROOT)
            if (FEMALE_HINTS.any { lower.contains(it) }) return VoiceGender.FEMALE
            if (MALE_HINTS.any { lower.contains(it) }) return VoiceGender.MALE
            return null
        }

        private fun localePriority(locale: Locale?): Int {
            return when (locale?.country?.uppercase(Locale.ROOT)) {
                "PE" -> 0
                "419" -> 1
                "US" -> 2
                "MX" -> 3
                "CO", "CL", "AR" -> 4
                "ES" -> 5
                else -> 6
            }
        }
    }
}
