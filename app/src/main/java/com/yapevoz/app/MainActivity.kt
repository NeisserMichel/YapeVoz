package com.yapevoz.app

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.switchmaterial.SwitchMaterial
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private var ttsPrueba: TextToSpeech? = null
    private var ttsListo = false

    private lateinit var tvEstado: TextView
    private lateinit var tvHistorial: TextView
    private lateinit var tvTotal: TextView
    private lateinit var tvVelocidad: TextView
    private lateinit var swActivo: SwitchMaterial
    private lateinit var swSubirVolumen: SwitchMaterial
    private lateinit var seekVelocidad: SeekBar

    private val yapeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            actualizarHistorialUI()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        ttsPrueba = TextToSpeech(this, this)

        tvEstado = findViewById(R.id.tvEstado)
        tvHistorial = findViewById(R.id.tvHistorial)
        tvTotal = findViewById(R.id.tvTotal)
        tvVelocidad = findViewById(R.id.tvVelocidad)
        swActivo = findViewById(R.id.swActivo)
        swSubirVolumen = findViewById(R.id.swSubirVolumen)
        seekVelocidad = findViewById(R.id.seekVelocidad)

        swActivo.isChecked = YapePrefs.estaActivo(this)
        swSubirVolumen.isChecked = YapePrefs.subirVolumen(this)

        val velGuardada = YapePrefs.getVelocidad(this)
        val progresoInicial = ((velGuardada - 0.7f) * 10).toInt().coerceIn(0, 8)
        seekVelocidad.progress = progresoInicial
        tvVelocidad.text = String.format(Locale.US, "Velocidad de voz: %.1fx", velGuardada)

        swActivo.setOnCheckedChangeListener { _, isChecked ->
            YapePrefs.setActivo(this, isChecked)
            actualizarEstadoUI()
        }

        swSubirVolumen.setOnCheckedChangeListener { _, isChecked ->
            YapePrefs.setSubirVolumen(this, isChecked)
        }

        seekVelocidad.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val velocidad = 0.7f + (progress * 0.1f)
                YapePrefs.setVelocidad(this@MainActivity, velocidad)
                tvVelocidad.text = String.format(Locale.US, "Velocidad de voz: %.1fx", velocidad)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        findViewById<MaterialButton>(R.id.btnPermisoNotificaciones).setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        findViewById<MaterialButton>(R.id.btnBateria).setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }

        findViewById<MaterialButton>(R.id.btnProbarVoz).setOnClickListener {
            if (ttsListo) {
                ttsPrueba?.setSpeechRate(YapePrefs.getVelocidad(this))
                ttsPrueba?.speak(
                    "Yape recibido de María López, por veinticinco soles con cincuenta céntimos",
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    "prueba_yape"
                )
            } else {
                Toast.makeText(this, "Motor de voz iniciando, intenta de nuevo.", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<MaterialButton>(R.id.btnLimpiar).setOnClickListener {
            YapePrefs.limpiarHistorial(this)
            actualizarHistorialUI()
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val res = ttsPrueba?.setLanguage(Locale("es", "PE"))
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                ttsPrueba?.setLanguage(Locale("es", "ES"))
            }
            ttsListo = true
        }
    }

    override fun onResume() {
        super.onResume()
        actualizarEstadoUI()
        actualizarHistorialUI()
        ContextCompat.registerReceiver(
            this,
            yapeReceiver,
            IntentFilter(YapePrefs.ACTION_NUEVO_YAPE),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onPause() {
        super.onPause()
        try {
            unregisterReceiver(yapeReceiver)
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        ttsPrueba?.stop()
        ttsPrueba?.shutdown()
        super.onDestroy()
    }

    private fun tienePermisoNotificaciones(): Boolean {
        val cn = ComponentName(this, YapeNotificationListener::class.java)
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        return enabled != null && enabled.contains(cn.flattenToString())
    }

    private fun actualizarEstadoUI() {
        val permiso = tienePermisoNotificaciones()
        val activo = YapePrefs.estaActivo(this)
        tvEstado.text = when {
            !permiso -> "Permiso pendiente: activa el acceso a notificaciones"
            !activo -> "Pausado manualmente"
            else -> "Activo y escuchando notificaciones de Yape"
        }
    }

    private fun actualizarHistorialUI() {
        val lista = YapePrefs.obtenerHistorial(this)
        if (lista.isEmpty()) {
            tvTotal.text = "Total: S/ 0.00"
            tvHistorial.text = "Aún no se han detectado yapeos."
            return
        }
        val total = lista.sumOf { it.monto }
        tvTotal.text = String.format(Locale.US, "Total: S/ %.2f", total)
        val texto = lista.joinToString("

") { item ->
            String.format(Locale.US, "• %s — S/ %.2f (%s)", item.nombre, item.monto, item.hora)
        }
        tvHistorial.text = texto
    }
}
