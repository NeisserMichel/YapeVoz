package com.yapevoz.app.domain

import com.yapevoz.app.data.PaymentSource
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

/**
 * Result of parsing an incoming Yape or Plin notification.
 */
data class ParsedYape(
    val senderName: String,
    val amountCents: Long,
    val source: PaymentSource = PaymentSource.YAPE
)

/**
 * Pure Kotlin parser for official Yape and Plin (Peru) Android notifications
 * and natural Spanish TTS formatter.
 */
object YapeNotificationParser {

    const val YAPE_PACKAGE_NAME = "com.bcp.innovacxion.yapeapp"

    // Official Peruvian bank apps that deliver Plin payment notifications
    val PLIN_PACKAGE_NAMES: Set<String> = setOf(
        "pe.com.interbank.mobilebanking",
        "com.bbva.nxt_peru",
        "pe.com.scotiabank.blpm.android.client",
        "com.banbif.bancamovil"
    )

    private val OUTGOING_KEYWORDS = listOf(
        "yapeaste",
        "plineaste",
        "enviaste",
        "pagaste",
        "tu pago",
        "has yapeado",
        "has plineado",
        "realizaste un pago",
        "transferiste",
        "compra con"
    )

    private const val AMOUNT_PATTERN = """([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""

    // Yape Pattern 1: "[Yape! ]<Nombre> te envió un pago por S/ <monto>..."
    private val SENT_PAYMENT_REGEX = Regex(
        pattern = """^(?:¡?yape!?\s*[-:]*\s*)?(.+?)\s+te\s+envi[oó]\s+(?:un\s+)?(?:pago|plin)\s+por\s+s/\.?\s*$AMOUNT_PATTERN""",
        option = RegexOption.IGNORE_CASE
    )

    // Yape Pattern 2: "[Yape! ]<Nombre> te yapeó S/ <monto>..."
    private val DIRECT_YAPEO_REGEX = Regex(
        pattern = """^(?:¡?yape!?\s*[-:]*\s*)?(.+?)\s+te\s+yape[oó]\s+(?:por\s+)?s/\.?\s*$AMOUNT_PATTERN""",
        option = RegexOption.IGNORE_CASE
    )

    // Plin Pattern 1: "<Nombre> te plineó S/ <monto>" / "<Nombre> te ha plineado S/ <monto>"
    private val DIRECT_PLIN_REGEX = Regex(
        pattern = """^(?:¡?plin!?\s*[-:]*\s*)?(.+?)\s+te\s+(?:pline[oó]|ha\s+plineado|envi[oó]\s+s/\.?\s*)\s*(?:por\s+)?(?:s/\.?\s*)?$AMOUNT_PATTERN""",
        option = RegexOption.IGNORE_CASE
    )

    // Pattern 3: "Recibiste un yapeo/plin/pago de <Nombre> por S/ <monto>..."
    private val RECEIVED_FROM_REGEX = Regex(
        pattern = """recibiste\s+(?:un\s+)?(?:yapeo|plin|pago)\s+de\s+(.+?)\s+por\s+s/\.?\s*$AMOUNT_PATTERN""",
        option = RegexOption.IGNORE_CASE
    )

    // Pattern 4: "Recibiste S/ <monto> de <Nombre>..." or "Te yapearon S/ <monto> de <Nombre>"
    private val RECEIVED_AMOUNT_FIRST_REGEX = Regex(
        pattern = """(?:recibiste|te\s+yapearon|te\s+plinearon)\s+s/\.?\s*$AMOUNT_PATTERN\s+(?:por\s+(?:yape|plin)\s+)?de\s+([^.\n!]+)""",
        option = RegexOption.IGNORE_CASE
    )

    // Pattern 5: "<Nombre> te envió S/ <monto>" (covers both Yape and Plin short formats)
    private val SENT_AMOUNT_DIRECT_REGEX = Regex(
        pattern = """^(?:¡?(?:yape|plin)!?\s*[-:]*\s*)?(.+?)\s+te\s+envi[oó]\s+s/\.?\s*$AMOUNT_PATTERN""",
        option = RegexOption.IGNORE_CASE
    )

    fun isYapePackage(packageName: String?): Boolean {
        return packageName == YAPE_PACKAGE_NAME
    }

    fun isPlinPackage(packageName: String?): Boolean {
        return packageName != null && packageName in PLIN_PACKAGE_NAMES
    }

    fun resolvePaymentSource(packageName: String?): PaymentSource? {
        return when {
            isYapePackage(packageName) -> PaymentSource.YAPE
            isPlinPackage(packageName) -> PaymentSource.PLIN
            else -> null
        }
    }

    /**
     * Parses the title and body of a Yape or Plin notification.
     * Returns null if it is not an incoming payment (e.g. promo or outgoing transfer).
     */
    fun parse(
        title: String?,
        body: String?,
        source: PaymentSource = PaymentSource.YAPE
    ): ParsedYape? {
        val cleanBody = body?.replace('\u00A0', ' ')?.trim().orEmpty()
        val cleanTitle = title?.replace('\u00A0', ' ')?.trim().orEmpty()
        if (cleanBody.isEmpty() && cleanTitle.isEmpty()) return null

        val combinedForCheck = "$cleanTitle $cleanBody".lowercase(Locale.ROOT)
        if (OUTGOING_KEYWORDS.any { combinedForCheck.contains(it) }) {
            return null
        }

        // For bank apps (Plin), require "plin" mention so we ignore unrelated bank alerts
        if (source == PaymentSource.PLIN && !combinedForCheck.contains("plin")) {
            return null
        }

        val candidates = listOf(cleanBody, "$cleanTitle $cleanBody".trim()).filter { it.isNotEmpty() }

        for (candidate in candidates) {
            val normalized = candidate.replace(Regex("""\s+"""), " ").trim()

            SENT_PAYMENT_REGEX.find(normalized)?.let { match ->
                val sender = normalizeSenderName(match.groupValues[1])
                val cents = parseAmountToCents(match.groupValues[2])
                if (sender.isNotEmpty() && cents != null && cents > 0L) {
                    return ParsedYape(senderName = sender, amountCents = cents, source = source)
                }
            }

            DIRECT_YAPEO_REGEX.find(normalized)?.let { match ->
                val sender = normalizeSenderName(match.groupValues[1])
                val cents = parseAmountToCents(match.groupValues[2])
                if (sender.isNotEmpty() && cents != null && cents > 0L) {
                    return ParsedYape(senderName = sender, amountCents = cents, source = source)
                }
            }

            SENT_AMOUNT_DIRECT_REGEX.find(normalized)?.let { match ->
                val sender = normalizeSenderName(match.groupValues[1])
                val cents = parseAmountToCents(match.groupValues[2])
                if (sender.isNotEmpty() && cents != null && cents > 0L) {
                    return ParsedYape(senderName = sender, amountCents = cents, source = source)
                }
            }

            if (source == PaymentSource.PLIN) {
                DIRECT_PLIN_REGEX.find(normalized)?.let { match ->
                    val sender = normalizeSenderName(match.groupValues[1])
                    val cents = parseAmountToCents(match.groupValues[2])
                    if (sender.isNotEmpty() && cents != null && cents > 0L) {
                        return ParsedYape(senderName = sender, amountCents = cents, source = source)
                    }
                }
            }

            RECEIVED_FROM_REGEX.find(normalized)?.let { match ->
                val sender = normalizeSenderName(match.groupValues[1])
                val cents = parseAmountToCents(match.groupValues[2])
                if (sender.isNotEmpty() && cents != null && cents > 0L) {
                    return ParsedYape(senderName = sender, amountCents = cents, source = source)
                }
            }

            RECEIVED_AMOUNT_FIRST_REGEX.find(normalized)?.let { match ->
                val cents = parseAmountToCents(match.groupValues[1])
                val rawSender = match.groupValues[2]
                    .replace(Regex("""\s+(?:por|v[ií]a|con)\s+(?:yape|plin).*$""", RegexOption.IGNORE_CASE), "")
                val sender = normalizeSenderName(rawSender)
                if (sender.isNotEmpty() && cents != null && cents > 0L) {
                    return ParsedYape(senderName = sender, amountCents = cents, source = source)
                }
            }
        }

        return null
    }

    /**
     * Builds the natural Spanish spoken announcement:
     * - Yape: "Juan Pérez te yapeó 25 soles"
     * - Plin: "Juan Pérez te plineó 25 soles"
     */
    fun buildAnnouncementText(
        senderName: String,
        amountCents: Long,
        source: PaymentSource = PaymentSource.YAPE
    ): String {
        val cleanName = normalizeSenderName(senderName).ifEmpty { "Alguien" }
        val amountText = formatAmountForSpeech(amountCents)
        val verb = when (source) {
            PaymentSource.YAPE -> "te yapeó"
            PaymentSource.PLIN -> "te plineó"
        }
        return "$cleanName $verb $amountText"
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
            .replace(Regex("""^(?:¡?(?:yape|plin)!?\s*[-:]*\s*)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^(?:interbank|bbva|scotiabank|banbif)\s*[-:]*\s*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '-', ':', '.', ',', '¡', '!')

        if (stripped.isEmpty()) return ""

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
