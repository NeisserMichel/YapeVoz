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
        "compra con",
        "compraste",
        "recargaste",
        "retiraste"
    )

    private val PROMO_KEYWORDS = listOf(
        "descuento",
        "promoción",
        "promocion",
        "cuota",
        "préstamo",
        "prestamo",
        "crédito",
        "credito",
        "sorteo",
        "gana hasta",
        "cashback"
    )

    // Matches 1,250.00, 0.10, 0,10, 25, 25.50
    private const val AMOUNT_PATTERN = """([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:[.,][0-9]{1,2})?)"""

    // Pattern 1: "[Yape! ]<Nombre> te envió [un] [pago|yapeo|plin] [por|de] S/ <monto>"
    private val SENT_PAYMENT_REGEX = Regex(
        pattern = """(.+?)\s+te\s+(?:envi[oó]|ha\s+enviado)\s+(?:(?:un\s+)?(?:pago|yapeo|plin)\s+)?(?:(?:por|de)\s+)?s/\.?\s*$AMOUNT_PATTERN""",
        option = RegexOption.IGNORE_CASE
    )

    // Pattern 2: "[Yape! ]<Nombre> te yapeó / te ha yapeado [por|de] S/ <monto>"
    private val DIRECT_YAPEO_REGEX = Regex(
        pattern = """(.+?)\s+te\s+(?:yape[oó]|ha\s+yapeado)\s+(?:(?:por|de)\s+)?s/\.?\s*$AMOUNT_PATTERN""",
        option = RegexOption.IGNORE_CASE
    )

    // Pattern 3: Plin "<Nombre> te plineó / te ha plineado [por|de] S/ <monto>"
    private val DIRECT_PLIN_REGEX = Regex(
        pattern = """(.+?)\s+te\s+(?:pline[oó]|ha\s+plineado)\s+(?:(?:por|de)\s+)?s/\.?\s*$AMOUNT_PATTERN""",
        option = RegexOption.IGNORE_CASE
    )

    // Pattern 4: "Recibiste [un] [yapeo|plin|pago] de <Nombre> [por|de] S/ <monto>"
    private val RECEIVED_FROM_REGEX = Regex(
        pattern = """recibiste\s+(?:un\s+)?(?:yapeo|plin|pago)\s+de\s+(.+?)\s+(?:por|de)\s+s/\.?\s*$AMOUNT_PATTERN""",
        option = RegexOption.IGNORE_CASE
    )

    // Pattern 5: "Recibiste [un pago por] S/ <monto> de <Nombre>" or "Te yapearon S/ <monto> de <Nombre>"
    private val RECEIVED_AMOUNT_FIRST_REGEX = Regex(
        pattern = """(?:recibiste|te\s+yapearon|te\s+plinearon)\s+(?:(?:un\s+)?(?:pago|yapeo|plin)\s+(?:(?:por|de)\s+)?)?s/\.?\s*$AMOUNT_PATTERN\s+(?:(?:por|v[ií]a)\s+(?:yape|plin)\s+)?de\s+([^.\n!]+)""",
        option = RegexOption.IGNORE_CASE
    )

    // Fallback amount & sender extractors
    private val GENERIC_SOLES_AMOUNT_REGEX = Regex(
        pattern = """s/\.?\s*$AMOUNT_PATTERN""",
        option = RegexOption.IGNORE_CASE
    )
    private val FALLBACK_BEFORE_VERB_REGEX = Regex(
        pattern = """(.+?)\s+te\s+(?:envi[oó]|ha\s+enviado|yape[oó]|ha\s+yapeado|pline[oó]|ha\s+plineado)""",
        option = RegexOption.IGNORE_CASE
    )
    private val FALLBACK_AFTER_DE_REGEX = Regex(
        pattern = """\bde\s+([^.\n!]+?)(?:\s+(?:por|el\s+c[oó]d|c[oó]d\.|v[ií]a|con\s+plin)|$)""",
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
        if (PROMO_KEYWORDS.any { combinedForCheck.contains(it) }) {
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

        // Resilient fallback for official Yape notifications: try extracting sender before defaulting
        if (source == PaymentSource.YAPE) {
            val hasIncomingCue = listOf("te envi", "te yape", "recibiste", "confirmaci", "cód. de seguridad", "cod. de seguridad", "pago por", "pago de")
                .any { combinedForCheck.contains(it) }
            if (hasIncomingCue) {
                val amountMatch = GENERIC_SOLES_AMOUNT_REGEX.find(cleanBody)
                    ?: GENERIC_SOLES_AMOUNT_REGEX.find(cleanTitle)
                val cents = amountMatch?.let { parseAmountToCents(it.groupValues[1]) }
                if (cents != null && cents > 0L) {
                    val extractedSender = extractFallbackSender(cleanBody)
                        .ifEmpty { extractFallbackSender(cleanTitle) }
                        .ifEmpty { "Un cliente" }
                    return ParsedYape(senderName = extractedSender, amountCents = cents, source = source)
                }
            }
        }

        return null
    }

    private fun extractFallbackSender(text: String): String {
        val normalized = text.replace(Regex("""\s+"""), " ").trim()
        if (normalized.isEmpty()) return ""

        FALLBACK_BEFORE_VERB_REGEX.find(normalized)?.let { match ->
            val candidate = normalizeSenderName(match.groupValues[1])
            if (candidate.length >= 2) return candidate
        }
        FALLBACK_AFTER_DE_REGEX.find(normalized)?.let { match ->
            val candidate = normalizeSenderName(match.groupValues[1])
            if (candidate.length >= 2 && !candidate.lowercase(Locale.ROOT).startsWith("seguridad")) {
                return candidate
            }
        }
        return ""
    }

    /**
     * Builds the natural Spanish spoken announcement:
     * - Yape: "Neisser Calla te yapeó 10 céntimos"
     * - Plin: "Neisser Calla te plineó 10 céntimos"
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
        // Cut strictly before the first asterisk (*) and remove dots so Spanish TTS
        // never expands initials (like "P." or "C.") into unrelated words.
        var s = raw
            .substringBefore('*')
            .replace(".", " ")
            .replace(Regex("""[^\p{L}\p{N}\s'-]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        // Strip common leading notification headers repeatedly if chained
        val prefixRegexes = listOf(
            Regex("""^(?:confirmaci[oó]n\s+de\s+pago\s*)""", RegexOption.IGNORE_CASE),
            Regex("""^(?:recibiste\s+un\s+(?:pago|yapeo|plin)\s*)""", RegexOption.IGNORE_CASE),
            Regex("""^(?:yape|plin|interbank|bbva|scotiabank|banbif)\s+""", RegexOption.IGNORE_CASE)
        )
        var changed = true
        while (changed) {
            changed = false
            for (rx in prefixRegexes) {
                val updated = s.replace(rx, "").trim()
                if (updated != s) {
                    s = updated
                    changed = true
                }
            }
        }

        val stripped = s.trim(' ', '-', ':', '.', ',', '¡', '!')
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
        val trimmed = rawAmount.trim()
        // Handle both "0.10" / "1,250.50" and comma-decimal "0,10" / "25,50"
        val normalized = if (trimmed.contains(",") && !trimmed.contains(".")) {
            val parts = trimmed.split(",")
            if (parts.size == 2 && parts[1].length <= 2) {
                "${parts[0]}.${parts[1]}"
            } else {
                trimmed.replace(",", "")
            }
        } else {
            trimmed.replace(",", "")
        }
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
