package com.sonora.player.domain

enum class PlayerButton(val id: String, val label: String) {
    EQUALIZER("eq", "Ecualizador"),
    TIMER("timer", "Temporizador"),
    LYRICS("lyrics", "Letras"),
    SHARE("share", "Compartir"),
    QUEUE("queue", "Cola"),
    VOICE("voice", "Control por voz"),
    CAR("car", "Modo carro"),
    ALARM("alarm", "Despertador"),
}

val defaultPlayerButtons: List<PlayerButton> =
    listOf(
        PlayerButton.EQUALIZER,
        PlayerButton.TIMER,
        PlayerButton.LYRICS,
        PlayerButton.SHARE,
        PlayerButton.QUEUE,
        PlayerButton.VOICE,
        PlayerButton.CAR,
        PlayerButton.ALARM,
    )

fun decodePlayerButtons(raw: String?): List<PlayerButton> {
    if (raw == null) return defaultPlayerButtons
    val selected = mutableListOf<PlayerButton>()
    for (id in raw.split(',').map(String::trim)) {
        val button = PlayerButton.entries.firstOrNull { it.id == id } ?: continue
        if (button !in selected) selected += button
    }
    return selected
}

fun encodePlayerButtons(buttons: List<PlayerButton>): String =
    buttons.distinct().joinToString(",") { it.id }
