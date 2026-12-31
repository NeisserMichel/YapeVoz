package com.yapevoz.app.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.yapevoz.app.YapeVozApplication
import com.yapevoz.app.domain.YapeNotificationParser

/**
 * Listens for official Yape notifications, parses incoming payments,
 * saves them to the local SQLite history, and speaks them aloud.
 */
class YapeNotificationListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return

        // Only process notifications from the official Yape app
        if (!YapeNotificationParser.isYapePackage(sbn.packageName)) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()

        // Prefer bigText because Yape often puts the complete message there
        val body = if (!bigText.isNullOrBlank()) bigText else text
        val parsed = YapeNotificationParser.parse(title = title, body = body) ?: return

        val app = application as? YapeVozApplication ?: return
        val rawText = listOfNotNull(title, body).joinToString(" - ")
        val saved = app.repository.recordPaymentIfNotDuplicate(
            senderName = parsed.senderName,
            amountCents = parsed.amountCents,
            rawText = rawText
        ) ?: return

        Log.d(TAG, "Yape recibido: ${saved.senderName} - ${saved.formattedCurrency()}")

        if (app.repository.isVoiceEnabled.value) {
            app.voiceAnnouncer.announceYape(
                senderName = saved.senderName,
                amountCents = saved.amountCents,
                preset = app.repository.selectedVoicePreset.value
            )
        }
    }

    companion object {
        private const val TAG = "YapeNotifListener"
    }
}
