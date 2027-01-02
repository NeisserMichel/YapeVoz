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
 * saves them to the local SQLite history, and speaks them aloud.
 */
class YapeNotificationListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return

        val source = YapeNotificationParser.resolvePaymentSource(sbn.packageName) ?: return
        val app = application as? YapeVozApplication ?: return

        if (source == PaymentSource.PLIN && !app.repository.isPlinEnabled.value) {
            return
        }

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()

        // Prefer bigText because Yape and Peruvian bank apps often put the complete text there
        val body = if (!bigText.isNullOrBlank()) bigText else text
        val parsed = YapeNotificationParser.parse(title = title, body = body, source = source) ?: return

        val rawText = listOfNotNull(title, body).joinToString(" - ")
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
