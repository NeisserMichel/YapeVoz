package com.yapevoz.app.data

import android.content.Context
import com.yapevoz.app.tts.VoicePreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single source of truth for Yape/Plin payment history and user preferences.
 */
class YapeRepository(context: Context) {

    private val dbHelper = YapeDatabaseHelper(context.applicationContext)
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _payments = MutableStateFlow<List<YapePayment>>(emptyList())
    val payments: StateFlow<List<YapePayment>> = _payments.asStateFlow()

    private val _isVoiceEnabled = MutableStateFlow(prefs.getBoolean(KEY_VOICE_ENABLED, true))
    val isVoiceEnabled: StateFlow<Boolean> = _isVoiceEnabled.asStateFlow()

    private val _isPlinEnabled = MutableStateFlow(prefs.getBoolean(KEY_PLIN_ENABLED, true))
    val isPlinEnabled: StateFlow<Boolean> = _isPlinEnabled.asStateFlow()

    private val _isBackgroundModeEnabled = MutableStateFlow(prefs.getBoolean(KEY_BACKGROUND_MODE, false))
    val isBackgroundModeEnabled: StateFlow<Boolean> = _isBackgroundModeEnabled.asStateFlow()

    private val _selectedVoicePreset = MutableStateFlow(
        VoicePreset.fromId(prefs.getString(KEY_VOICE_PRESET, VoicePreset.FEMALE_WARM.id))
    )
    val selectedVoicePreset: StateFlow<VoicePreset> = _selectedVoicePreset.asStateFlow()

    private val _isListenerConnected = MutableStateFlow(false)
    val isListenerConnected: StateFlow<Boolean> = _isListenerConnected.asStateFlow()

    private val _lastNotificationDiagnostic = MutableStateFlow(
        prefs.getString(KEY_LAST_DIAGNOSTIC, "").orEmpty()
    )
    val lastNotificationDiagnostic: StateFlow<String> = _lastNotificationDiagnostic.asStateFlow()

    private val _googleBackupAccount = MutableStateFlow(
        prefs.getString(KEY_GOOGLE_ACCOUNT, "").orEmpty()
    )
    val googleBackupAccount: StateFlow<String> = _googleBackupAccount.asStateFlow()

    private val lock = Any()
    private var lastSender: String? = null
    private var lastAmountCents: Long = -1L
    private var lastSource: PaymentSource? = null
    private var lastTimestampMillis: Long = 0L

    init {
        refresh()
    }

    fun setListenerConnected(connected: Boolean) {
        _isListenerConnected.value = connected
    }

    fun recordNotificationDiagnostic(summary: String) {
        val clean = summary.take(220)
        prefs.edit().putString(KEY_LAST_DIAGNOSTIC, clean).apply()
        _lastNotificationDiagnostic.value = clean
    }

    fun setGoogleBackupAccount(email: String) {
        val clean = email.trim()
        prefs.edit().putString(KEY_GOOGLE_ACCOUNT, clean).apply()
        _googleBackupAccount.value = clean
    }

    fun getLastSeenVersionCode(): Long = prefs.getLong(KEY_LAST_VERSION_CODE, 0L)

    fun setLastSeenVersionCode(versionCode: Long) {
        prefs.edit().putLong(KEY_LAST_VERSION_CODE, versionCode).apply()
    }

    fun refresh() {
        synchronized(lock) {
            _payments.value = dbHelper.getAllPayments()
        }
    }

    fun setVoiceEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VOICE_ENABLED, enabled).apply()
        _isVoiceEnabled.value = enabled
    }

    fun setPlinEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PLIN_ENABLED, enabled).apply()
        _isPlinEnabled.value = enabled
    }

    fun setBackgroundModeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BACKGROUND_MODE, enabled).apply()
        _isBackgroundModeEnabled.value = enabled
    }

    fun setVoicePreset(preset: VoicePreset) {
        prefs.edit().putString(KEY_VOICE_PRESET, preset.id).apply()
        _selectedVoicePreset.value = preset
    }

    /**
     * Records an incoming Yape or Plin payment if it is not a rapid duplicate notification.
     * Returns the saved [YapePayment], or null if ignored as a duplicate.
     */
    fun recordPaymentIfNotDuplicate(
        senderName: String,
        amountCents: Long,
        rawText: String,
        source: PaymentSource = PaymentSource.YAPE,
        timestampMillis: Long = System.currentTimeMillis()
    ): YapePayment? {
        synchronized(lock) {
            val isDuplicate = lastSender != null &&
                lastSender.equals(senderName, ignoreCase = true) &&
                lastAmountCents == amountCents &&
                lastSource == source &&
                (timestampMillis - lastTimestampMillis) in 0L..DUPLICATE_WINDOW_MS

            if (isDuplicate) {
                return null
            }

            lastSender = senderName
            lastAmountCents = amountCents
            lastSource = source
            lastTimestampMillis = timestampMillis

            val saved = dbHelper.insertPayment(
                YapePayment(
                    senderName = senderName,
                    amountCents = amountCents,
                    timestampMillis = timestampMillis,
                    rawText = rawText,
                    source = source
                )
            )
            _payments.value = listOf(saved) + _payments.value
            return saved
        }
    }

    /**
     * Imports a payment synced from Cloud Firestore if an identical payment
     * is not already stored locally. Returns true if inserted.
     */
    fun importCloudPayment(payment: YapePayment): Boolean {
        synchronized(lock) {
            val alreadyExists = _payments.value.any { existing ->
                existing.timestampMillis == payment.timestampMillis &&
                    existing.amountCents == payment.amountCents &&
                    existing.senderName.equals(payment.senderName, ignoreCase = true) &&
                    existing.source == payment.source
            }
            if (alreadyExists) return false

            val saved = dbHelper.insertPayment(payment.copy(id = 0L))
            _payments.value = (listOf(saved) + _payments.value)
                .sortedByDescending { it.timestampMillis }
            return true
        }
    }

    fun clearHistory() {
        synchronized(lock) {
            dbHelper.clearAll()
            _payments.value = emptyList()
        }
    }

    companion object {
        private const val PREFS_NAME = "yapevoz_prefs"
        private const val KEY_VOICE_ENABLED = "voice_enabled"
        private const val KEY_PLIN_ENABLED = "plin_enabled"
        private const val KEY_BACKGROUND_MODE = "background_mode_enabled"
        private const val KEY_VOICE_PRESET = "voice_preset"
        private const val KEY_LAST_DIAGNOSTIC = "last_notif_diagnostic"
        private const val KEY_GOOGLE_ACCOUNT = "google_backup_account"
        private const val KEY_LAST_VERSION_CODE = "last_seen_version_code"
        private const val DUPLICATE_WINDOW_MS = 10_000L
    }
}
