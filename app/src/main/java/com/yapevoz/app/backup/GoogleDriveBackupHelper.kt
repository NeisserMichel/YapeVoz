package com.yapevoz.app.backup

import android.content.Context
import android.net.Uri
import com.yapevoz.app.data.PaymentSource
import com.yapevoz.app.data.YapePayment
import com.yapevoz.app.data.YapeRepository
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupResult(
    val success: Boolean,
    val message: String
)

/**
 * Exports and restores the complete local payment history (daily, monthly, yearly)
 * to a JSON file in the user's chosen Google Drive account (via Android's native picker).
 */
object GoogleDriveBackupHelper {

    fun suggestedFileName(): String {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return "YaCobre_Respaldo_$date.json"
    }

    fun exportToUri(
        context: Context,
        uri: Uri,
        repository: YapeRepository,
        googleAccountEmail: String
    ): BackupResult {
        return try {
            val payments = repository.payments.value
            val arr = JSONArray()
            for (p in payments) {
                arr.put(
                    JSONObject().apply {
                        put("senderName", p.senderName)
                        put("amountCents", p.amountCents)
                        put("timestampMillis", p.timestampMillis)
                        put("source", p.source.name)
                        put("rawText", p.rawText)
                    }
                )
            }
            val root = JSONObject().apply {
                put("app", "Ya Cobré")
                put("schemaVersion", 1)
                put("exportedAtMillis", System.currentTimeMillis())
                put("googleAccount", googleAccountEmail)
                put("count", payments.size)
                put("payments", arr)
            }

            context.contentResolver.openOutputStream(uri)?.use { out ->
                OutputStreamWriter(out, Charsets.UTF_8).use { writer ->
                    writer.write(root.toString(2))
                }
            } ?: return BackupResult(false, "No se pudo abrir el destino para guardar el respaldo.")

            val accountNote = if (googleAccountEmail.isNotBlank()) " ($googleAccountEmail)" else ""
            BackupResult(
                success = true,
                message = "Respaldo guardado correctamente$accountNote: ${payments.size} pagos."
            )
        } catch (e: Exception) {
            BackupResult(false, "Error al guardar respaldo: ${e.message?.take(100)}")
        }
    }

    fun importFromUri(
        context: Context,
        uri: Uri,
        repository: YapeRepository
    ): BackupResult {
        return try {
            val text = context.contentResolver.openInputStream(uri)?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { it.readText() }
            } ?: return BackupResult(false, "No se pudo leer el archivo seleccionado.")

            val root = JSONObject(text)
            val arr = root.optJSONArray("payments")
                ?: return BackupResult(false, "El archivo no es un respaldo válido de Ya Cobré.")

            var imported = 0
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val sender = obj.optString("senderName").trim()
                val cents = obj.optLong("amountCents", 0L)
                val ts = obj.optLong("timestampMillis", 0L)
                if (sender.isEmpty() || cents <= 0L || ts <= 0L) continue

                val payment = YapePayment(
                    senderName = sender,
                    amountCents = cents,
                    timestampMillis = ts,
                    rawText = obj.optString("rawText", ""),
                    source = PaymentSource.fromName(obj.optString("source", "YAPE"))
                )
                if (repository.importCloudPayment(payment)) {
                    imported += 1
                }
            }

            BackupResult(
                success = true,
                message = if (imported > 0) {
                    "Se restauraron $imported pagos desde tu respaldo."
                } else {
                    "Tu historial ya tenía todos los pagos de ese respaldo."
                }
            )
        } catch (e: Exception) {
            BackupResult(false, "No se pudo restaurar el respaldo: ${e.message?.take(100)}")
        }
    }
}
