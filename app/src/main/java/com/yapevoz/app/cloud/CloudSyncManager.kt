package com.yapevoz.app.cloud

import android.content.Context
import android.util.Log
import com.yapevoz.app.data.PaymentSource
import com.yapevoz.app.data.YapePayment
import com.yapevoz.app.data.YapeRepository
import com.yapevoz.app.tts.YapeVoiceAnnouncer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.util.Locale

enum class DeviceRole(val label: String) {
    SOLO("Solo este celular"),
    OWNER("Modo Dueño (Emisor + Respaldo)"),
    EMPLOYEE("Modo Empleado (Receptor en vivo)");

    companion object {
        fun fromName(name: String?): DeviceRole {
            return entries.firstOrNull { it.name == name } ?: SOLO
        }
    }
}

data class CloudSyncState(
    val role: DeviceRole = DeviceRole.SOLO,
    val businessCode: String = "",
    val businessName: String = "",
    val connectedDevices: Int = 1,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

/**
 * Lightweight, zero-dependency Cloud Firestore + Firebase Auth REST client
 * for Multi-Device Employee Mode and Cloud Backup on database "yacobre-db".
 * Works on all Android devices (even without Google Play Services) and keeps the APK < 1 MB.
 */
class CloudSyncManager(
    context: Context,
    private val repository: YapeRepository,
    private val voiceAnnouncer: YapeVoiceAnnouncer
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var pollingJob: Job? = null
    private var cachedIdToken: String? = prefs.getString(KEY_ID_TOKEN, null)
    private var cachedRefreshToken: String? = prefs.getString(KEY_REFRESH_TOKEN, null)
    private var cachedUid: String? = prefs.getString(KEY_UID, null)
    private var tokenExpiresAtMillis: Long = prefs.getLong(KEY_TOKEN_EXPIRES_AT, 0L)

    private val _state = MutableStateFlow(
        CloudSyncState(
            role = DeviceRole.fromName(prefs.getString(KEY_ROLE, DeviceRole.SOLO.name)),
            businessCode = prefs.getString(KEY_BUSINESS_CODE, "").orEmpty(),
            businessName = prefs.getString(KEY_BUSINESS_NAME, "").orEmpty()
        )
    )
    val state: StateFlow<CloudSyncState> = _state.asStateFlow()

    init {
        resumeActiveSyncIfNeeded()
    }

    private fun resumeActiveSyncIfNeeded() {
        val current = _state.value
        if (current.businessCode.isBlank() || current.role == DeviceRole.SOLO) return

        if (current.role == DeviceRole.EMPLOYEE) {
            startEmployeeSyncLoop(current.businessCode)
        } else if (current.role == DeviceRole.OWNER) {
            scope.launch {
                try {
                    val (token, _) = ensureAuthSession()
                    val biz = fetchBusiness(current.businessCode, token)
                    if (biz != null) {
                        _state.value = _state.value.copy(
                            connectedDevices = biz.memberIds.size,
                            businessName = biz.businessName.ifEmpty { _state.value.businessName }
                        )
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Owner resume check ignored: ${e.message}")
                }
            }
        }
    }

    fun activateOwnerMode(rawBusinessName: String) {
        val cleanName = rawBusinessName.trim().ifEmpty { "Mi Negocio" }.take(80)
        scope.launch {
            _state.value = _state.value.copy(isBusy = true, errorMessage = null, statusMessage = null)
            try {
                val (token, uid) = ensureAuthSession()
                val code = generateBusinessCode()
                val fields = JSONObject().apply {
                    put("businessCode", fsString(code))
                    put("businessName", fsString(cleanName))
                    put("ownerId", fsString(uid))
                    put("memberIds", fsStringArray(listOf(uid)))
                    put("createdAt", fsInt(System.currentTimeMillis()))
                }
                val body = JSONObject().put("fields", fields).toString()
                val url = "$FIRESTORE_BASE/businesses/$code"
                httpRequest("PATCH", url, body, token)

                saveSession(DeviceRole.OWNER, code, cleanName)
                val uploaded = uploadLocalPaymentsInternal(code, uid, token)

                _state.value = _state.value.copy(
                    role = DeviceRole.OWNER,
                    businessCode = code,
                    businessName = cleanName,
                    connectedDevices = 1,
                    isBusy = false,
                    statusMessage = "Modo Dueño activo. Código $code ($uploaded pagos respaldados)."
                )
            } catch (e: Exception) {
                Log.e(TAG, "activateOwnerMode failed", e)
                _state.value = _state.value.copy(
                    isBusy = false,
                    errorMessage = formatFriendlyError(e)
                )
            }
        }
    }

    fun joinAsEmployee(rawCode: String) {
        val code = normalizeCode(rawCode)
        if (code.length < 6) {
            _state.value = _state.value.copy(errorMessage = "Ingresa un código de negocio válido (ej. YC7K9M2P).")
            return
        }

        scope.launch {
            _state.value = _state.value.copy(isBusy = true, errorMessage = null, statusMessage = null)
            try {
                val (token, uid) = ensureAuthSession()
                val biz = fetchBusiness(code, token)
                if (biz == null) {
                    _state.value = _state.value.copy(
                        isBusy = false,
                        errorMessage = "No se encontró ningún negocio con el código $code."
                    )
                    return@launch
                }

                if (uid !in biz.memberIds) {
                    val updatedMembers = biz.memberIds + uid
                    val patchBody = JSONObject().put(
                        "fields",
                        JSONObject().put("memberIds", fsStringArray(updatedMembers))
                    ).toString()
                    httpRequest(
                        "PATCH",
                        "$FIRESTORE_BASE/businesses/$code?updateMask.fieldPaths=memberIds",
                        patchBody,
                        token
                    )
                }

                saveSession(DeviceRole.EMPLOYEE, code, biz.businessName)
                setLastAnnouncedTs(System.currentTimeMillis())
                _state.value = _state.value.copy(
                    role = DeviceRole.EMPLOYEE,
                    businessCode = code,
                    businessName = biz.businessName,
                    connectedDevices = (biz.memberIds + uid).distinct().size,
                    isBusy = false,
                    statusMessage = "Conectado en vivo a \"${biz.businessName}\". Los pagos del dueño sonarán aquí."
                )
                startEmployeeSyncLoop(code)
            } catch (e: Exception) {
                Log.e(TAG, "joinAsEmployee failed", e)
                _state.value = _state.value.copy(
                    isBusy = false,
                    errorMessage = formatFriendlyError(e)
                )
            }
        }
    }

    fun uploadPayment(payment: YapePayment) {
        val current = _state.value
        if (current.role != DeviceRole.OWNER || current.businessCode.isBlank()) return

        scope.launch {
            try {
                val (token, uid) = ensureAuthSession()
                uploadSinglePayment(current.businessCode, uid, payment, token)
                _state.value = _state.value.copy(
                    errorMessage = null,
                    statusMessage = "Enviado a la nube: ${payment.senderName} (${payment.formattedCurrency()})"
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to sync payment to Firestore", e)
                _state.value = _state.value.copy(
                    errorMessage = "Error al enviar pago a la nube: ${formatFriendlyError(e)}"
                )
            }
        }
    }

    fun sendTestPaymentToEmployees() {
        val current = _state.value
        if (current.role != DeviceRole.OWNER || current.businessCode.isBlank()) return

        scope.launch {
            _state.value = _state.value.copy(isBusy = true, errorMessage = null, statusMessage = null)
            try {
                val (token, uid) = ensureAuthSession()
                val testPayment = YapePayment(
                    senderName = "Prueba en vivo",
                    amountCents = 1000L,
                    timestampMillis = System.currentTimeMillis(),
                    source = PaymentSource.YAPE
                )
                uploadSinglePayment(current.businessCode, uid, testPayment, token)
                _state.value = _state.value.copy(
                    isBusy = false,
                    statusMessage = "Aviso de prueba enviado (S/ 10.00). Debe sonar en el celular empleado en ~3 segundos."
                )
            } catch (e: Exception) {
                Log.e(TAG, "sendTestPaymentToEmployees failed", e)
                _state.value = _state.value.copy(
                    isBusy = false,
                    errorMessage = formatFriendlyError(e)
                )
            }
        }
    }

    fun backupNow() {
        val current = _state.value
        if (current.role != DeviceRole.OWNER || current.businessCode.isBlank()) return

        scope.launch {
            _state.value = _state.value.copy(isBusy = true, errorMessage = null, statusMessage = null)
            try {
                val (token, uid) = ensureAuthSession()
                val count = uploadLocalPaymentsInternal(current.businessCode, uid, token)
                val biz = fetchBusiness(current.businessCode, token)
                _state.value = _state.value.copy(
                    connectedDevices = biz?.memberIds?.size ?: _state.value.connectedDevices,
                    isBusy = false,
                    statusMessage = "Respaldo completado: $count pagos guardados en la nube."
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isBusy = false,
                    errorMessage = formatFriendlyError(e)
                )
            }
        }
    }

    fun restoreFromCloud() {
        val current = _state.value
        if (current.businessCode.isBlank()) return

        scope.launch {
            _state.value = _state.value.copy(isBusy = true, errorMessage = null, statusMessage = null)
            try {
                val (token, _) = ensureAuthSession()
                val cloudPayments = queryRecentPayments(current.businessCode, token, limit = 300)
                var imported = 0
                for (payment in cloudPayments) {
                    if (repository.importCloudPayment(payment)) {
                        imported += 1
                    }
                }
                _state.value = _state.value.copy(
                    isBusy = false,
                    statusMessage = if (imported > 0) {
                        "Se restauraron $imported pagos desde la nube."
                    } else {
                        "Tu historial local ya está al día con la nube."
                    }
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isBusy = false,
                    errorMessage = formatFriendlyError(e)
                )
            }
        }
    }

    fun disconnect() {
        val current = _state.value
        pollingJob?.cancel()
        pollingJob = null

        scope.launch {
            try {
                if (current.role == DeviceRole.EMPLOYEE && current.businessCode.isNotBlank()) {
                    val (token, uid) = ensureAuthSession()
                    val biz = fetchBusiness(current.businessCode, token)
                    if (biz != null && uid in biz.memberIds && uid != biz.ownerId) {
                        val remaining = biz.memberIds.filter { it != uid }
                        val patchBody = JSONObject().put(
                            "fields",
                            JSONObject().put("memberIds", fsStringArray(remaining))
                        ).toString()
                        httpRequest(
                            "PATCH",
                            "$FIRESTORE_BASE/businesses/${current.businessCode}?updateMask.fieldPaths=memberIds",
                            patchBody,
                            token
                        )
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Leave business cleanup ignored: ${e.message}")
            } finally {
                saveSession(DeviceRole.SOLO, "", "")
                _state.value = CloudSyncState(
                    role = DeviceRole.SOLO,
                    statusMessage = "Desconectado de la nube."
                )
            }
        }
    }

    private fun startEmployeeSyncLoop(code: String) {
        pollingJob?.cancel()
        if (getLastAnnouncedTs() <= 0L) {
            setLastAnnouncedTs(System.currentTimeMillis())
        }

        pollingJob = scope.launch {
            while (isActive) {
                try {
                    val (token, _) = ensureAuthSession()
                    val payments = queryRecentPayments(code, token, limit = 30)
                    val lastTs = getLastAnnouncedTs()
                    var maxSeenTs = lastTs

                    // Process in chronological order so announcements play in exact arrival order
                    for (p in payments.sortedBy { it.timestampMillis }) {
                        val inserted = repository.importCloudPayment(p)
                        if (p.timestampMillis > lastTs) {
                            if (p.timestampMillis > maxSeenTs) {
                                maxSeenTs = p.timestampMillis
                            }
                            if (inserted && repository.isVoiceEnabled.value) {
                                voiceAnnouncer.announceYape(
                                    senderName = p.senderName,
                                    amountCents = p.amountCents,
                                    preset = repository.selectedVoicePreset.value,
                                    source = p.source
                                )
                            }
                        }
                    }

                    if (maxSeenTs > lastTs) {
                        setLastAnnouncedTs(maxSeenTs)
                    }

                    if (_state.value.errorMessage != null) {
                        _state.value = _state.value.copy(errorMessage = null)
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Employee sync poll error: ${e.message}")
                    _state.value = _state.value.copy(errorMessage = formatFriendlyError(e))
                }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private fun getLastAnnouncedTs(): Long = prefs.getLong(KEY_LAST_ANNOUNCED_TS, 0L)

    private fun setLastAnnouncedTs(ts: Long) {
        prefs.edit().putLong(KEY_LAST_ANNOUNCED_TS, ts).apply()
    }

    private suspend fun uploadLocalPaymentsInternal(code: String, uid: String, token: String): Int {
        val localPayments = repository.payments.value
        var uploaded = 0
        for (payment in localPayments) {
            uploadSinglePayment(code, uid, payment, token)
            uploaded += 1
        }
        return uploaded
    }

    private fun uploadSinglePayment(code: String, uid: String, payment: YapePayment, token: String) {
        val paymentId = buildPaymentId(payment)
        val fields = JSONObject().apply {
            put("paymentId", fsString(paymentId))
            put("senderName", fsString(payment.senderName.take(120)))
            put("amountCents", fsInt(payment.amountCents))
            put("source", fsString(payment.source.name))
            put("timestampMillis", fsInt(payment.timestampMillis))
            put("ownerId", fsString(uid))
        }
        val body = JSONObject().put("fields", fields).toString()
        val url = "$FIRESTORE_BASE/businesses/$code/payments/$paymentId"
        httpRequest("PATCH", url, body, token)
    }

    private data class BusinessDoc(
        val businessCode: String,
        val businessName: String,
        val ownerId: String,
        val memberIds: List<String>
    )

    private fun fetchBusiness(code: String, token: String): BusinessDoc? {
        val resp = httpRequestRaw("GET", "$FIRESTORE_BASE/businesses/$code", null, token)
        if (resp.code == 404) return null
        if (resp.code !in 200..299) {
            throw IllegalStateException("HTTP ${resp.code}: ${resp.body}")
        }
        val root = JSONObject(resp.body)
        val fields = root.optJSONObject("fields") ?: return null
        val name = fields.optJSONObject("businessName")?.optString("stringValue").orEmpty()
        val ownerId = fields.optJSONObject("ownerId")?.optString("stringValue").orEmpty()
        val values = fields.optJSONObject("memberIds")
            ?.optJSONObject("arrayValue")
            ?.optJSONArray("values")
        val members = mutableListOf<String>()
        if (values != null) {
            for (i in 0 until values.length()) {
                val uid = values.optJSONObject(i)?.optString("stringValue").orEmpty()
                if (uid.isNotBlank()) members.add(uid)
            }
        }
        return BusinessDoc(code, name.ifEmpty { "Negocio" }, ownerId, members)
    }

    private fun queryRecentPayments(code: String, token: String, limit: Int): List<YapePayment> {
        val query = JSONObject().put(
            "structuredQuery",
            JSONObject().apply {
                put("from", JSONArray().put(JSONObject().put("collectionId", "payments")))
                put(
                    "orderBy",
                    JSONArray().put(
                        JSONObject()
                            .put("field", JSONObject().put("fieldPath", "timestampMillis"))
                            .put("direction", "DESCENDING")
                    )
                )
                put("limit", limit)
            }
        ).toString()

        val responseText = httpRequest("POST", "$FIRESTORE_BASE/businesses/$code:runQuery", query, token)
        val arr = JSONArray(responseText)
        val result = mutableListOf<YapePayment>()
        for (i in 0 until arr.length()) {
            val doc = arr.optJSONObject(i)?.optJSONObject("document") ?: continue
            val fields = doc.optJSONObject("fields") ?: continue
            val sender = fields.optJSONObject("senderName")?.optString("stringValue") ?: continue
            val cents = readFsLong(fields.optJSONObject("amountCents")) ?: continue
            val ts = readFsLong(fields.optJSONObject("timestampMillis")) ?: continue
            val source = PaymentSource.fromName(fields.optJSONObject("source")?.optString("stringValue"))
            result.add(
                YapePayment(
                    senderName = sender,
                    amountCents = cents,
                    timestampMillis = ts,
                    source = source
                )
            )
        }
        return result
    }

    @Synchronized
    private fun ensureAuthSession(): Pair<String, String> {
        val now = System.currentTimeMillis()
        val existingToken = cachedIdToken
        val existingUid = cachedUid
        if (!existingToken.isNullOrBlank() && !existingUid.isNullOrBlank() && now < tokenExpiresAtMillis - 60_000L) {
            return existingToken to existingUid
        }

        val refresh = cachedRefreshToken
        if (!refresh.isNullOrBlank()) {
            try {
                val form = "grant_type=refresh_token&refresh_token=$refresh"
                val resp = httpRequestRaw(
                    method = "POST",
                    urlStr = "https://securetoken.googleapis.com/v1/token?key=$API_KEY",
                    body = form,
                    bearerToken = null,
                    contentType = "application/x-www-form-urlencoded"
                )
                if (resp.code in 200..299) {
                    val json = JSONObject(resp.body)
                    val newToken = json.getString("id_token")
                    val newRefresh = json.optString("refresh_token", refresh)
                    val uid = json.getString("user_id")
                    val expiresSec = json.optString("expires_in", "3600").toLongOrNull() ?: 3600L
                    saveAuthTokens(newToken, newRefresh, uid, now + expiresSec * 1000L)
                    return newToken to uid
                }
            } catch (e: Exception) {
                Log.w(TAG, "Refresh token failed, falling back to anonymous signUp: ${e.message}")
            }
        }

        val signUpResp = httpRequest(
            method = "POST",
            urlStr = "https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=$API_KEY",
            body = """{"returnSecureToken":true}""",
            bearerToken = null
        )
        val json = JSONObject(signUpResp)
        val idToken = json.getString("idToken")
        val refreshToken = json.getString("refreshToken")
        val uid = json.getString("localId")
        val expiresSec = json.optString("expiresIn", "3600").toLongOrNull() ?: 3600L
        saveAuthTokens(idToken, refreshToken, uid, now + expiresSec * 1000L)
        return idToken to uid
    }

    private fun saveAuthTokens(idToken: String, refreshToken: String, uid: String, expiresAt: Long) {
        cachedIdToken = idToken
        cachedRefreshToken = refreshToken
        cachedUid = uid
        tokenExpiresAtMillis = expiresAt
        prefs.edit()
            .putString(KEY_ID_TOKEN, idToken)
            .putString(KEY_REFRESH_TOKEN, refreshToken)
            .putString(KEY_UID, uid)
            .putLong(KEY_TOKEN_EXPIRES_AT, expiresAt)
            .apply()
    }

    private fun saveSession(role: DeviceRole, code: String, name: String) {
        prefs.edit()
            .putString(KEY_ROLE, role.name)
            .putString(KEY_BUSINESS_CODE, code)
            .putString(KEY_BUSINESS_NAME, name)
            .apply()
    }

    private data class HttpResp(val code: Int, val body: String)

    private fun httpRequest(
        method: String,
        urlStr: String,
        body: String?,
        bearerToken: String?
    ): String {
        val resp = httpRequestRaw(method, urlStr, body, bearerToken)
        if (resp.code !in 200..299) {
            throw IllegalStateException("HTTP ${resp.code}: ${resp.body}")
        }
        return resp.body
    }

    private fun httpRequestRaw(
        method: String,
        urlStr: String,
        body: String?,
        bearerToken: String?,
        contentType: String = "application/json; charset=UTF-8"
    ): HttpResp {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/json")
            if (!bearerToken.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $bearerToken")
            }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", contentType)
            }
        }
        try {
            if (body != null) {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let { s ->
                BufferedReader(InputStreamReader(s, Charsets.UTF_8)).use { it.readText() }
            }.orEmpty()
            return HttpResp(code, text)
        } finally {
            conn.disconnect()
        }
    }

    private fun fsString(value: String): JSONObject = JSONObject().put("stringValue", value)

    private fun fsInt(value: Long): JSONObject = JSONObject().put("integerValue", value.toString())

    private fun fsStringArray(values: List<String>): JSONObject {
        val arr = JSONArray()
        values.forEach { arr.put(fsString(it)) }
        return JSONObject().put("arrayValue", JSONObject().put("values", arr))
    }

    private fun readFsLong(obj: JSONObject?): Long? {
        if (obj == null) return null
        if (obj.has("integerValue")) return obj.optString("integerValue").toLongOrNull()
        if (obj.has("doubleValue")) return obj.optDouble("doubleValue").toLong()
        return null
    }

    private fun buildPaymentId(payment: YapePayment): String {
        val senderHash = payment.senderName.lowercase(Locale.ROOT).hashCode().toUInt().toString(16)
        return "${payment.timestampMillis}_${payment.amountCents}_${payment.source.name}_$senderHash".take(64)
    }

    private fun normalizeCode(raw: String): String {
        return raw.uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9]"), "").take(12)
    }

    private fun generateBusinessCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val random = SecureRandom()
        val sb = StringBuilder("YC")
        repeat(6) {
            sb.append(alphabet[random.nextInt(alphabet.length)])
        }
        return sb.toString()
    }

    private fun formatFriendlyError(e: Exception): String {
        val msg = e.message.orEmpty()
        return when {
            msg.contains("ADMIN_ONLY_OPERATION", ignoreCase = true) ->
                "Falta activar el acceso Anónimo en Firebase Console (Authentication → Sign-in method → Anónimo)."
            msg.contains("PERMISSION_DENIED", ignoreCase = true) ->
                "Permiso denegado en la nube. Verifica el código de negocio e intenta nuevamente."
            msg.contains("Unable to resolve host", ignoreCase = true) || msg.contains("timeout", ignoreCase = true) ->
                "Sin conexión a internet. Verifica tus datos o Wi-Fi."
            else -> "No se pudo conectar con la nube: ${msg.take(120)}"
        }
    }

    companion object {
        private const val TAG = "CloudSyncManager"
        private const val PREFS_NAME = "yacobre_cloud_prefs"
        private const val KEY_ROLE = "device_role"
        private const val KEY_BUSINESS_CODE = "business_code"
        private const val KEY_BUSINESS_NAME = "business_name"
        private const val KEY_ID_TOKEN = "auth_id_token"
        private const val KEY_REFRESH_TOKEN = "auth_refresh_token"
        private const val KEY_UID = "auth_uid"
        private const val KEY_TOKEN_EXPIRES_AT = "auth_token_expires_at"
        private const val KEY_LAST_ANNOUNCED_TS = "last_announced_ts"

        private const val POLL_INTERVAL_MS = 2_500L
        private const val PROJECT_ID = "tensile-advice-m3zd3"
        private const val FIRESTORE_DB_ID = "yacobre-db"
        private const val API_KEY = "AIzaSyBEYgKs4as1uZEhBxlKvocq94VhYUVsboQ"
        private const val FIRESTORE_BASE =
            "https://firestore.googleapis.com/v1/projects/$PROJECT_ID/databases/$FIRESTORE_DB_ID/documents"
    }
}
