package com.example.assistentevoz.actions

import java.text.SimpleDateFormat
import java.util.*

class ActionHandler {

    fun handle(intent: String): String {
        return when (intent) {

            "GET_TIME" -> {
                val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
                val now = formatter.format(Date())
                "Agora são $now"
            }

            else -> "Essa ação ainda não foi implementada."
        }
    }
}
