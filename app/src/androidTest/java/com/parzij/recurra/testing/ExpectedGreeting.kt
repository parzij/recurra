package com.parzij.recurra.testing

import java.time.LocalTime

internal fun expectedGreeting(name: String = ""): String {
    val greeting = when (LocalTime.now().hour) {
        in 5..11 -> "Доброе утро"
        in 12..17 -> "Добрый день"
        in 18..22 -> "Добрый вечер"
        else -> "Доброй ночи"
    }
    return if (name.isBlank()) greeting else "$greeting, $name"
}
