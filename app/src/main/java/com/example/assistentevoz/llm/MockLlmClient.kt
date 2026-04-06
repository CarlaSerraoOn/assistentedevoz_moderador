package com.example.assistentevoz.llm

import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.random.Random

class MockLlmClient(
    override val name: String,
    private val bias: Double
) : LlmClient {

    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    override suspend fun chat(prompt: String): String {
        val p = prompt.lowercase()

        // Simula entendimento de hora
        if (
            p.contains("hora") ||
            p.contains("horário") ||
            p.contains("horas") ||
            p.contains("time")
        ) {
            val now = LocalTime.now().format(timeFormatter)

            return when (name) {
                "LLM1" -> "Agora são $now."
                "LLM2" -> "O horário atual é $now."
                else -> "No momento, são $now."
            }
        }

        // Simula incerteza
        return when (name) {
            "LLM1" -> "Desculpa, não entendi. Pode repetir?"
            "LLM2" -> "Não consegui entender. Pode reformular?"
            else -> "Pode repetir de outra forma?"
        }
    }

    // Opcional: usado pelo Orchestrator para simular confiança
    fun confidence(): Double {
        return (bias + Random.nextDouble(-0.1, 0.1)).coerceIn(0.0, 1.0)
    }
}
