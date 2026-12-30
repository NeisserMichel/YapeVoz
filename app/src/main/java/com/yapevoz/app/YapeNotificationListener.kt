package com.yapevoz.app

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID
import java.util.regex.Pattern

class YapeNotificationListener : NotificationListenerService(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ttsListo = false
    private var ultimoTextoLeido = ""
    private var ultimoTiempo = 0L
    private var volumenPrevio: Int? = null

    private val patrones = listOf(
        Pattern.compile("(.+?)\s+te envió un pago por S/\s*([0-9]+(?:\.[0-9]{1,2})?)", Pattern.CASE_INSENSITIVE),
        Pattern.compile("(.+?)\s+te yape[oó]\s+S/\s*([0-9]+(?:\.[0-9]{1,2})?)", Pattern.CASE_INSENSITIVE),
        Pattern.compile("Recibiste\s+S/\s*([0-9]+(?:\.[0-9]{1,2})?)\s+de\s+(.+)", Pattern.CASE_INSENSITIVE)
    )

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val res = tts?.setLanguage(Locale("es", "PE"))
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale("es", "ES"))
            }
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    restaurarVolumen()
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    restaurarVolumen()
                }
            })
            ttsListo = true
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!YapePrefs.estaActivo(this)) return
        if (sbn.packageName != "com.bcp.innovacxion.yapeapp") return

        val extras = sbn.notification.extras
        val texto = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: return

        val ahora = System.currentTimeMillis()
        if (texto == ultimoTextoLeido && (ahora - ultimoTiempo) < 4000) return

        val resultado = extraerDatos(texto) ?: return
        val (nombre, montoStr) = resultado
        val montoNum = montoStr.toDoubleOrNull() ?: return

        ultimoTextoLeido = texto
        ultimoTiempo = ahora

        YapePrefs.agregarRegistro(this, nombre, montoNum)
        val intent = Intent(YapePrefs.ACTION_NUEVO_YAPE).setPackage(packageName)
        sendBroadcast(intent)

        val mensajeVoz = "Yape recibido de $nombre, por ${formatearMonto(montoStr)}"
        hablar(mensajeVoz)
    }

    private fun extraerDatos(texto: String): Pair<String, String>? {
        val m0 = patrones[0].matcher(texto)
        if (m0.find()) {
            val nombre = limpiarNombre(m0.group(1))
            val monto = m0.group(2) ?: return null
            return nombre to monto
        }
        val m1 = patrones[1].matcher(texto)
        if (m1.find()) {
            val nombre = limpiarNombre(m1.group(1))
            val monto = m1.group(2) ?: return null
            return nombre to monto
        }
        val m2 = patrones[2].matcher(texto)
        if (m2.find()) {
            val monto = m2.group(1) ?: return null
            val nombre = limpiarNombre(m2.group(2))
            return nombre to monto
        }
        return null
    }

    private fun limpiarNombre(raw: String?): String {
        return raw
            ?.replace("Yape!", "", ignoreCase = true)
            ?.replace("¡Yape!", "", ignoreCase = true)
            ?.replace(".", "")
            ?.trim()
            ?.ifEmpty { "Alguien" }
            ?: "Alguien"
    }

    private fun formatearMonto(monto: String): String {
        val partes = monto.split(".")
        val soles = partes[0].toIntOrNull() ?: 0
        val centimos = if (partes.size > 1) partes[1].padEnd(2, '0').take(2).toIntOrNull() ?: 0 else 0

        val textoSoles = if (soles == 1) "un sol" else "$soles soles"
        return if (centimos > 0) {
            "$textoSoles con $centimos céntimos"
        } else {
            textoSoles
        }
    }

    private fun subirVolumenSiAplica() {
        if (!YapePrefs.subirVolumen(this)) return
        val audio = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (volumenPrevio == null) {
            volumenPrevio = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        }
        val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val objetivo = (maxVol * 0.85).toInt().coerceAtLeast(1)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, objetivo, 0)
    }

    private fun restaurarVolumen() {
        val previo = volumenPrevio ?: return
        val audio = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, previo, 0)
        volumenPrevio = null
    }

    private fun hablar(mensaje: String) {
        if (!ttsListo) return
        subirVolumenSiAplica()
        tts?.setSpeechRate(YapePrefs.getVelocidad(this))
        tts?.speak(mensaje, TextToSpeech.QUEUE_ADD, null, UUID.randomUUID().toString())
    }

    override fun onDestroy() {
        restaurarVolumen()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
