package com.example.beeper

enum class BeepTone(
    val id: String,
    val label: String,
    val subtitle: String,
) {
    CLASSIC_BEEP(
        id = "classic_beep",
        label = "Classic Beep",
        subtitle = "Crisp 880 Hz double-pip",
    ),
    SOFT_CHIME(
        id = "soft_chime",
        label = "Soft Chime",
        subtitle = "Warm harmonic bell",
    ),
    DIGITAL_PULSE(
        id = "digital_pulse",
        label = "Digital Pulse",
        subtitle = "Bright triple-blip",
    );

    companion object {
        fun fromId(id: String?): BeepTone =
            entries.firstOrNull { it.id == id } ?: CLASSIC_BEEP
    }
}
