package com.yapevoz.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class YapeNotificationParserTest {

    @Test
    fun `parses standard Yape notification with security code`() {
        val parsed = YapeNotificationParser.parse(
            title = "Confirmación de Pago",
            body = "Yape! Juan Pérez te envió un pago por S/ 25.00. El cód. de seguridad es: 482"
        )
        assertNotNull(parsed)
        assertEquals("Juan Pérez", parsed!!.senderName)
        assertEquals(2500L, parsed.amountCents)
        assertEquals(
            "Juan Pérez te yapeó 25 soles",
            YapeNotificationParser.buildAnnouncementText(parsed.senderName, parsed.amountCents)
        )
    }

    @Test
    fun `parses all-caps sender name and decimals`() {
        val parsed = YapeNotificationParser.parse(
            title = "Yape!",
            body = "MARIA LOPEZ GARCIA te envió un pago por S/ 15.50"
        )
        assertNotNull(parsed)
        assertEquals("Maria Lopez Garcia", parsed!!.senderName)
        assertEquals(1550L, parsed.amountCents)
        assertEquals(
            "Maria Lopez Garcia te yapeó 15 soles con 50 céntimos",
            YapeNotificationParser.buildAnnouncementText(parsed.senderName, parsed.amountCents)
        )
    }

    @Test
    fun `parses thousands separator and singular sol`() {
        val parsedLarge = YapeNotificationParser.parse(
            title = "Confirmación de Pago",
            body = "Carlos Ruiz te envió un pago por S/ 1,250.00"
        )
        assertNotNull(parsedLarge)
        assertEquals(125000L, parsedLarge!!.amountCents)
        assertEquals(
            "Carlos Ruiz te yapeó 1250 soles",
            YapeNotificationParser.buildAnnouncementText(parsedLarge.senderName, parsedLarge.amountCents)
        )

        assertEquals("1 sol", YapeNotificationParser.formatAmountForSpeech(100L))
        assertEquals("1 sol con 1 céntimo", YapeNotificationParser.formatAmountForSpeech(101L))
        assertEquals("50 céntimos", YapeNotificationParser.formatAmountForSpeech(50L))
    }

    @Test
    fun `parses alternative received formats`() {
        val parsed1 = YapeNotificationParser.parse(
            title = "Yape!",
            body = "Recibiste un yapeo de Ana Torres por S/ 8.20"
        )
        assertNotNull(parsed1)
        assertEquals("Ana Torres", parsed1!!.senderName)
        assertEquals(820L, parsed1.amountCents)

        val parsed2 = YapeNotificationParser.parse(
            title = "Yape!",
            body = "Luis Mendoza te yapeó S/ 40"
        )
        assertNotNull(parsed2)
        assertEquals("Luis Mendoza", parsed2!!.senderName)
        assertEquals(4000L, parsed2.amountCents)
    }

    @Test
    fun `ignores outgoing payments and promotional notifications`() {
        assertNull(
            YapeNotificationParser.parse(
                title = "Yape!",
                body = "Yapeaste S/ 20.00 a Pedro Gómez"
            )
        )
        assertNull(
            YapeNotificationParser.parse(
                title = "Promo Yape",
                body = "¡Aprovecha 50% de descuento en pollerías!"
            )
        )
    }
}
