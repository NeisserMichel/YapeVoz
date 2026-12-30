package com.yapevoz.app.data

import java.util.Locale

/**
 * Represents a received Yape payment stored in local history.
 * Amounts are stored in integer cents ([amountCents]) to avoid floating-point rounding errors.
 */
data class YapePayment(
    val id: Long = 0L,
    val senderName: String,
    val amountCents: Long,
    val timestampMillis: Long,
    val rawText: String = ""
) {
    val amountSoles: Double
        get() = amountCents / 100.0

    fun formattedCurrency(): String {
        return String.format(Locale.US, "S/ %.2f", amountSoles)
    }
}
