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

    @Test
    fun `parses incoming Plin notifications and ignores non-Plin bank alerts`() {
        val plin1 = YapeNotificationParser.parse(
            title = "Plin",
            body = "Recibiste S/ 32.50 de Rosa Chávez por Plin",
            source = com.yapevoz.app.data.PaymentSource.PLIN
        )
        assertNotNull(plin1)
        assertEquals("Rosa Chávez", plin1!!.senderName)
        assertEquals(3250L, plin1.amountCents)
        assertEquals(com.yapevoz.app.data.PaymentSource.PLIN, plin1.source)
        assertEquals(
            "Rosa Chávez te plineó 32 soles con 50 céntimos",
            YapeNotificationParser.buildAnnouncementText(plin1.senderName, plin1.amountCents, plin1.source)
        )

        val plin2 = YapeNotificationParser.parse(
            title = "Interbank",
            body = "Diego Quispe te plineó S/ 18.00",
            source = com.yapevoz.app.data.PaymentSource.PLIN
        )
        assertNotNull(plin2)
        assertEquals("Diego Quispe", plin2!!.senderName)
        assertEquals(1800L, plin2.amountCents)

        // Unrelated bank notification without "Plin" must be ignored
        assertNull(
            YapeNotificationParser.parse(
                title = "Interbank",
                body = "Recibiste S/ 500.00 en tu cuenta de ahorros",
                source = com.yapevoz.app.data.PaymentSource.PLIN
            )
        )
    }

    @Test
    fun `parses small centimos amounts with dot or comma and fallback`() {
        val dotTen = YapeNotificationParser.parse(
            title = "Confirmación de Pago",
            body = "Yape! Keyla Perez te envió un pago por S/ 0.10. El cód. de seguridad es: 412"
        )
        assertNotNull(dotTen)
        assertEquals("Keyla Perez", dotTen!!.senderName)
        assertEquals(10L, dotTen.amountCents)
        assertEquals(
            "Keyla Perez te yapeó 10 céntimos",
            YapeNotificationParser.buildAnnouncementText(dotTen.senderName, dotTen.amountCents)
        )

        val commaTen = YapeNotificationParser.parse(
            title = "Yape!",
            body = "Keyla Perez te envió S/ 0,10"
        )
        assertNotNull(commaTen)
        assertEquals("Keyla Perez", commaTen!!.senderName)
        assertEquals(10L, commaTen.amountCents)

        val fallback = YapeNotificationParser.parse(
            title = "Confirmación de Pago",
            body = "¡Nuevo ingreso recibido! Pago por S/ 0.10 confirmado."
        )
        assertNotNull(fallback)
        assertEquals(10L, fallback!!.amountCents)

        val maskedYape = YapeNotificationParser.parse(
            title = "Confirmación de Pago",
            body = "Yape! Neisser Calla* te envió un pago por S/ 0.10. El cód. de seguridad es: 721"
        )
        assertNotNull(maskedYape)
        assertEquals("Neisser Calla", maskedYape!!.senderName)
        assertEquals(
            "Neisser Calla te yapeó 10 céntimos",
            YapeNotificationParser.buildAnnouncementText(maskedYape.senderName, maskedYape.amountCents, maskedYape.source)
        )

        val emojiYape = YapeNotificationParser.parse(
            title = "Confirmación de Pago",
            body = "🎉 Yape! Neisser Calla te envió un pago de S/ 0.10"
        )
        assertNotNull(emojiYape)
        assertEquals("Neisser Calla", emojiYape!!.senderName)
        assertEquals(10L, emojiYape.amountCents)

        val plinTen = YapeNotificationParser.parse(
            title = "Plin",
            body = "Neisser Calla te plineó S/ 0.10",
            source = com.yapevoz.app.data.PaymentSource.PLIN
        )
        assertNotNull(plinTen)
        assertEquals(
            "Neisser Calla te plineó 10 céntimos",
            YapeNotificationParser.buildAnnouncementText(plinTen!!.senderName, plinTen.amountCents, plinTen.source)
        )

        val midAsterisk = YapeNotificationParser.parse(
            title = "Confirmación de Pago",
            body = "Yape! Keyla P.* Mendoza te envió un pago por S/ 0.10"
        )
        assertNotNull(midAsterisk)
        assertEquals("Keyla P", midAsterisk!!.senderName)
        assertEquals(
            "Keyla P te yapeó 10 céntimos",
            YapeNotificationParser.buildAnnouncementText(midAsterisk.senderName, midAsterisk.amountCents)
        )
    }
}
