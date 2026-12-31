package com.yapevoz.app.tts

enum class VoiceGender(val label: String) {
    FEMALE("Mujer"),
    MALE("Varón")
}

/**
 * Four curated voice profiles (2 female, 2 male) for Yape announcements.
 * Each profile maps to a matching Spanish TTS voice when available on the device,
 * and falls back to distinct pitch/rate tuning so all 4 options always sound different.
 */
enum class VoicePreset(
    val id: String,
    val gender: VoiceGender,
    val title: String,
    val subtitle: String,
    val variantIndex: Int,
    val matchedPitch: Float,
    val matchedRate: Float,
    val fallbackPitch: Float,
    val fallbackRate: Float
) {
    FEMALE_WARM(
        id = "female_warm",
        gender = VoiceGender.FEMALE,
        title = "Cálida",
        subtitle = "Natural y amable",
        variantIndex = 0,
        matchedPitch = 1.02f,
        matchedRate = 0.98f,
        fallbackPitch = 1.14f,
        fallbackRate = 0.98f
    ),
    FEMALE_BRIGHT(
        id = "female_bright",
        gender = VoiceGender.FEMALE,
        title = "Clara",
        subtitle = "Ágil y expresiva",
        variantIndex = 1,
        matchedPitch = 1.12f,
        matchedRate = 1.07f,
        fallbackPitch = 1.28f,
        fallbackRate = 1.08f
    ),
    MALE_DEEP(
        id = "male_deep",
        gender = VoiceGender.MALE,
        title = "Grave",
        subtitle = "Firme y pausada",
        variantIndex = 0,
        matchedPitch = 0.94f,
        matchedRate = 0.95f,
        fallbackPitch = 0.76f,
        fallbackRate = 0.94f
    ),
    MALE_DYNAMIC(
        id = "male_dynamic",
        gender = VoiceGender.MALE,
        title = "Dinámico",
        subtitle = "Claro y rápido",
        variantIndex = 1,
        matchedPitch = 1.04f,
        matchedRate = 1.06f,
        fallbackPitch = 0.88f,
        fallbackRate = 1.06f
    );

    val displayName: String
        get() = "${gender.label} · $title"

    companion object {
        fun fromId(id: String?): VoicePreset {
            return entries.firstOrNull { it.id == id } ?: FEMALE_WARM
        }

        fun byGender(gender: VoiceGender): List<VoicePreset> {
            return entries.filter { it.gender == gender }
        }
    }
}
