package com.yapevoz.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RegistroYape(
    val nombre: String,
    val monto: Double,
    val hora: String
)

object YapePrefs {
    private const val PREF_NAME = "yapevoz_prefs"
    private const val KEY_ACTIVO = "activo"
    private const val KEY_SUBIR_VOLUMEN = "subir_volumen"
    private const val KEY_VELOCIDAD = "velocidad"
    private const val KEY_HISTORIAL = "historial"

    const val ACTION_NUEVO_YAPE = "com.yapevoz.app.NUEVO_YAPE"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun estaActivo(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ACTIVO, true)

    fun setActivo(context: Context, valor: Boolean) {
        prefs(context).edit().putBoolean(KEY_ACTIVO, valor).apply()
    }

    fun subirVolumen(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SUBIR_VOLUMEN, true)

    fun setSubirVolumen(context: Context, valor: Boolean) {
        prefs(context).edit().putBoolean(KEY_SUBIR_VOLUMEN, valor).apply()
    }

    fun getVelocidad(context: Context): Float =
        prefs(context).getFloat(KEY_VELOCIDAD, 1.0f)

    fun setVelocidad(context: Context, valor: Float) {
        prefs(context).edit().putFloat(KEY_VELOCIDAD, valor).apply()
    }

    fun agregarRegistro(context: Context, nombre: String, monto: Double) {
        val lista = obtenerHistorial(context).toMutableList()
        val hora = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
        lista.add(0, RegistroYape(nombre, monto, hora))
        val recortada = lista.take(30)

        val arr = JSONArray()
        for (item in recortada) {
            val obj = JSONObject()
            obj.put("nombre", item.nombre)
            obj.put("monto", item.monto)
            obj.put("hora", item.hora)
            arr.put(obj)
        }
        prefs(context).edit().putString(KEY_HISTORIAL, arr.toString()).apply()
    }

    fun obtenerHistorial(context: Context): List<RegistroYape> {
        val raw = prefs(context).getString(KEY_HISTORIAL, "[]") ?: "[]"
        val resultado = mutableListOf<RegistroYape>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                resultado.add(
                    RegistroYape(
                        nombre = obj.optString("nombre", "Alguien"),
                        monto = obj.optDouble("monto", 0.0),
                        hora = obj.optString("hora", "")
                    )
                )
            }
        } catch (_: Exception) {
        }
        return resultado
    }

    fun limpiarHistorial(context: Context) {
        prefs(context).edit().putString(KEY_HISTORIAL, "[]").apply()
    }
}
