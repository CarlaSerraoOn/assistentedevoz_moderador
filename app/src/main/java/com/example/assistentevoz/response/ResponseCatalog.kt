package com.example.assistentevoz.response

import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.random.Random

object ResponseCatalog {

    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    private fun now(): String =
        LocalTime.now().format(timeFormatter)

    // Respostas possíveis para GET_TIME
    private val timeResponses: List<(String) -> String> = listOf(
        { time -> "Agora são $time." },
        { time -> "São exatamente $time." },
        { time -> "No momento, $time." },
        { time -> "O horário atual é $time." },
        { time -> "$time, esse é o horário agora." }
    )

    fun getTimeResponse(): AssistantResponse {
        val time = now()
        val template = timeResponses.random()
        return AssistantResponse(
            text = template(time)
        )
    }

    fun fallback(): AssistantResponse {
        return AssistantResponse(
            text = "Desculpa, ainda não sei responder isso."
        )
    }
}
