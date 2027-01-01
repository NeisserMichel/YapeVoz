package com.yapevoz.app.data

import java.util.Locale

enum class PaymentSource(val label: String) {
    YAPE("Yape"),
    PLIN("Plin");

    companion object {
        fun fromName(name: String?): PaymentSource {
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) || it.label.equals(name, ignoreCase = true) }
                ?: YAPE
        }
    }
}

/**
 * Represents a received Yape or Plin payment stored in local history.
 * Amounts are stored in integer cents ([amountCents]) to avoid floating-point rounding errors.
 */
data class YapePayment(
    val id: Long = 0L,
    val senderName: String,
    val amountCents: Long,
    val timestampMillis: Long,
    val rawText: String = "",
    val source: PaymentSource = PaymentSource.YAPE
) {
    val amountSoles: Double
        get() = amountCents / 100.0

    fun formattedCurrency(): String {
        return String.format(Locale.US, "S/ %.2f", amountSoles)
    }
}
