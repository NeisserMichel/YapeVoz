package com.yapevoz.app.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

/**
 * Result of parsing an incoming Yape notification.
 */
data class ParsedYape(
    val senderName: String,
    val amountCents: Long
)

/**
 * Pure Kotlin parser for official Yape (Peru) Android notifications and Spanish TTS formatter.
 */
object YapeNotificationParser {

    const val YAPE_PACKAGE_NAME = "com.bcp.innovacxion.yapeapp"

    private val OUTGOING_KEYWORDS = listOf(
        "yapeaste",
        "enviaste",
        "pagaste",
        "tu pago",
        "has yapeado",
        "realizaste un pago",
        "compra con"
    )

    // Pattern 1: "[Yape! ]<Nombre> te envió un pago por S/ <monto>..."
    private val SENT_PAYMENT_REGEX = Regex(
        pattern = """^(?:¡?yape!?\s*[-:]*\s*)?(.+?)\s+te\s+envi[oó]\s+un\s+pago\s+por\s+s/\.?\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)""",
        option = RegexOption.IGNORE_CASE
    )

    // Pattern 2: "[Yape! ]<Nombre> te yapeó S/ <monto>..."
    private val DIRECT_YAPEO_REGEX = Regex(
        pattern = """^(?:¡?yape!?\s*[-:]*\s*)?(.+?)\s+te\s+yape[oó]\s+(?:por\s+)?s/\.?\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)""",
        option = RegexOption.IGNORE_CASE
    )

    // Pattern 3: "Recibiste un yapeo de <Nombre> por S/ <monto>..." or "Recibiste S/ <monto> de <Nombre>"
    private val RECEIVED_FROM_REGEX = Regex(
        pattern = """recibiste\s+(?:un\s+)?(?:yapeo|pago)\s+de\s+(.+?)\s+por\s+s/\.?\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)""",
        option = RegexOption.IGNORE_CASE
    )

    private val RECEIVED_AMOUNT_FIRST_REGEX = Regex(
        pattern = """recibiste\s+s/\.?\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)\s+de\s+([^.\n!]+)""",
        option = RegexOption.IGNORE_CASE
    )

    fun isYapePackage(packageName: String?): Boolean {
        return packageName == YAPE_PACKAGE_NAME
    }

    /**
     * Parses the title and body of a Yape notification.
     * Returns null if it is not an incoming Yape payment (e.g. promo or outgoing payment).
     */
    fun parse(title: String?, body: String?): ParsedYape? {
        val cleanBody = body?.trim().orEmpty()
        val cleanTitle = title?.trim().orEmpty()
        if (cleanBody.isEmpty() && cleanTitle.isEmpty()) return null

        val combinedForCheck = "$cleanTitle $cleanBody".lowercase(Locale.ROOT)
        if (OUTGOING_KEYWORDS.any { combinedForCheck.contains(it) }) {
            return null
        }

        // Try parsing body first (standard Yape format puts sender + amount in text/bigText),
        // then fallback to title + body combined.
        val candidates = listOf(cleanBody, "$cleanTitle $cleanBody".trim()).filter { it.isNotEmpty() }

        for (candidate in candidates) {
            val normalized = candidate.replace(Regex("""\s+"""), " ").trim()

            SENT_PAYMENT_REGEX.find(normalized)?.let { match ->
                val sender = normalizeSenderName(match.groupValues[1])
                val cents = parseAmountToCents(match.groupValues[2])
                if (sender.isNotEmpty() && cents != null && cents > 0L) {
                    return ParsedYape(senderName = sender, amountCents = cents)
                }
            }

            DIRECT_YAPEO_REGEX.find(normalized)?.let { match ->
                val sender = normalizeSenderName(match.groupValues[1])
                val cents = parseAmountToCents(match.groupValues[2])
                if (sender.isNotEmpty() && cents != null && cents > 0L) {
                    return ParsedYape(senderName = sender, amountCents = cents)
                }
            }

            RECEIVED_FROM_REGEX.find(normalized)?.let { match ->
                val sender = normalizeSenderName(match.groupValues[1])
                val cents = parseAmountToCents(match.groupValues[2])
                if (sender.isNotEmpty() && cents != null && cents > 0L) {
                    return ParsedYape(senderName = sender, amountCents = cents)
                }
            }

            RECEIVED_AMOUNT_FIRST_REGEX.find(normalized)?.let { match ->
                val cents = parseAmountToCents(match.groupValues[1])
                val sender = normalizeSenderName(match.groupValues[2])
                if (sender.isNotEmpty() && cents != null && cents > 0L) {
                    return ParsedYape(senderName = sender, amountCents = cents)
                }
            }
        }

        return null
    }

    /**
     * Builds the natural Spanish spoken announcement requested by the user:
     * e.g. "Juan Pérez te yapeó 25 soles" or "Juan Pérez te yapeó 25 soles con 50 céntimos".
     */
    fun buildAnnouncementText(senderName: String, amountCents: Long): String {
        val cleanName = normalizeSenderName(senderName).ifEmpty { "Alguien" }
        val amountText = formatAmountForSpeech(amountCents)
        return "$cleanName te yapeó $amountText"
    }

    fun formatAmountForSpeech(amountCents: Long): String {
        val safeCents = amountCents.coerceAtLeast(0L)
        val soles = safeCents / 100L
        val centimos = safeCents % 100L

        val solesPart = when (soles) {
            0L -> ""
            1L -> "1 sol"
            else -> "$soles soles"
        }

        val centimosPart = when (centimos) {
            0L -> ""
            1L -> "1 céntimo"
            else -> "$centimos céntimos"
        }

        return when {
            solesPart.isNotEmpty() && centimosPart.isNotEmpty() -> "$solesPart con $centimosPart"
            solesPart.isNotEmpty() -> solesPart
            centimosPart.isNotEmpty() -> centimosPart
            else -> "0 soles"
        }
    }

    internal fun normalizeSenderName(raw: String): String {
        val stripped = raw
            .replace(Regex("""^(?:confirmaci[oó]n\s+de\s+pago\s*[-:]*\s*)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^(?:¡?yape!?\s*[-:]*\s*)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '-', ':', '.', ',', '¡', '!')

        if (stripped.isEmpty()) return ""

        // Convert ALL-CAPS names (common in Peruvian bank records) to Title Case so TTS reads them naturally.
        val localePe = Locale("es", "PE")
        val letters = stripped.filter { it.isLetter() }
        val isAllUpper = letters.isNotEmpty() && letters.all { it.isUpperCase() }
        return if (isAllUpper) {
            stripped.lowercase(localePe)
                .split(" ")
                .joinToString(" ") { word ->
                    word.replaceFirstChar { ch ->
                        if (ch.isLowerCase()) ch.titlecase(localePe) else ch.toString()
                    }
                }
        } else {
            stripped
        }
    }

    private fun parseAmountToCents(rawAmount: String): Long? {
        val normalized = rawAmount.replace(",", "").trim()
        return try {
            BigDecimal(normalized)
                .multiply(BigDecimal(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        } catch (_: Exception) {
            null
        }
    }
}
