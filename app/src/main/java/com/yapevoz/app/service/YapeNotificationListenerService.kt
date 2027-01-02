package com.yapevoz.app.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.yapevoz.app.YapeVozApplication
import com.yapevoz.app.data.PaymentSource
import com.yapevoz.app.domain.YapeNotificationParser

/**
 * Listens for official Yape and Plin notifications, parses incoming payments,
 * saves them to the local SQLite history, syncs to Cloud Firestore, and speaks them aloud.
 */
class YapeNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        (application as? YapeVozApplication)?.repository?.setListenerConnected(true)
        Log.d(TAG, "NotificationListener connected")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        (application as? YapeVozApplication)?.repository?.setListenerConnected(false)
        Log.w(TAG, "NotificationListener disconnected")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val app = application as? YapeVozApplication ?: return
        app.repository.setListenerConnected(true)

        val pkg = sbn.packageName.orEmpty()
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()

        val source = YapeNotificationParser.resolvePaymentSource(pkg)

        // Capture diagnostic snippet for Yape/Plin-related notifications (even if unparsed)
        val previewBody = bigText.ifBlank { text }.ifBlank { textLines.lastOrNull().orEmpty() }
        val combinedLower = "$pkg $title $previewBody".lowercase()
        if (source != null || combinedLower.contains("yape") || combinedLower.contains("plin")) {
            app.repository.recordNotificationDiagnostic("[$pkg] $title | $previewBody")
        }

        if (source == null) return

        if (source == PaymentSource.PLIN && !app.repository.isPlinEnabled.value) {
            return
        }

        // Try primary body (bigText -> text) first, then fall back to InboxStyle text lines (newest first)
        val candidates = buildList {
            if (bigText.isNotBlank()) add(bigText)
            if (text.isNotBlank() && text != bigText) add(text)
            addAll(textLines.reversed())
        }

        val parsed = candidates.firstNotNullOfOrNull { bodyCandidate ->
            YapeNotificationParser.parse(title = title, body = bodyCandidate, source = source)
        } ?: return

        val rawText = listOf(title, candidates.firstOrNull().orEmpty())
            .filter { it.isNotBlank() }
            .joinToString(" - ")
        val saved = app.repository.recordPaymentIfNotDuplicate(
            senderName = parsed.senderName,
            amountCents = parsed.amountCents,
            rawText = rawText,
            source = parsed.source
        ) ?: return

        Log.d(TAG, "${saved.source.label} recibido: ${saved.senderName} - ${saved.formattedCurrency()}")

        // Sync to Cloud Firestore in real time when Owner Mode / Cloud Backup is active
        app.cloudSyncManager.uploadPayment(saved)

        if (app.repository.isVoiceEnabled.value) {
            app.voiceAnnouncer.announceYape(
                senderName = saved.senderName,
                amountCents = saved.amountCents,
                preset = app.repository.selectedVoicePreset.value,
                source = saved.source
            )
        }
    }

    companion object {
        private const val TAG = "YapeNotifListener"
    }
}
