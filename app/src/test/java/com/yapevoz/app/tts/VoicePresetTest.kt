package com.yapevoz.app.tts

import org.junit.Assert.assertEquals
import org.junit.Test

class VoicePresetTest {

    @Test
    fun `has exactly two female and two male voice presets`() {
        assertEquals(2, VoicePreset.byGender(VoiceGender.FEMALE).size)
        assertEquals(2, VoicePreset.byGender(VoiceGender.MALE).size)
        assertEquals(4, VoicePreset.entries.size)
    }

    @Test
    fun `restores preset by id and defaults safely`() {
        assertEquals(VoicePreset.MALE_DEEP, VoicePreset.fromId("male_deep"))
        assertEquals(VoicePreset.FEMALE_BRIGHT, VoicePreset.fromId("female_bright"))
        assertEquals(VoicePreset.FEMALE_WARM, VoicePreset.fromId("unknown_id"))
        assertEquals(VoicePreset.FEMALE_WARM, VoicePreset.fromId(null))
    }

    @Test
    fun `classifies known Google Spanish TTS voices by gender`() {
        assertEquals(VoiceGender.FEMALE, YapeVoiceAnnouncer.classifyVoiceGender("es-us-x-sfb-local"))
        assertEquals(VoiceGender.FEMALE, YapeVoiceAnnouncer.classifyVoiceGender("es-es-x-eea-local"))
        assertEquals(VoiceGender.MALE, YapeVoiceAnnouncer.classifyVoiceGender("es-us-x-esd-local"))
        assertEquals(VoiceGender.MALE, YapeVoiceAnnouncer.classifyVoiceGender("es-es-x-eed-local"))
    }
}
