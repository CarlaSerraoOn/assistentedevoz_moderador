package com.example.assistentevoz.response

object OutputValidator {

    private const val MAX_LEN = 300
    private val TIME_REGEX = Regex("\\b\\d{1,2}:\\d{2}\\b")

    fun sanitizeLlm(expectedIntent: String, textRaw: String): String {
        val t = textRaw.trim()
        if (t.isBlank()) return safeAskRepeat()

        val s = t.lowercase()

        // Bloqueios de baixa utilidade
        if (containsAny(s, listOf("pode repetir", "repita", "pode reformular", "reformule"))) {
            return safeAskRepeat()
        }
        if (containsAny(s, listOf("como uma ia", "como um modelo", "nao posso", "não posso"))) {
            return safeAskRepeat()
        }

        // Guardrail: se não é GET_TIME, não aceitar respostas "time-like"
        if (expectedIntent != "GET_TIME" && looksLikeTimeAnswer(s)) {
            return safeFallback()
        }

        // Evita respostas enormes no TTS
        if (t.length > MAX_LEN) {
            return t.take(MAX_LEN).trim()
        }

        return t
    }

    fun safeAskRepeat(): String = "Pode repetir, por favor?"
    fun safeFallback(): String = "Desculpa, ainda não sei responder isso."

    private fun looksLikeTimeAnswer(s: String): Boolean {
        if (TIME_REGEX.containsMatchIn(s)) return true

        if (containsAny(
                s,
                listOf(
                    "horario atual",
                    "horário atual",
                    "agora sao",
                    "agora são",
                    "o horario",
                    "o horário",
                    "sao exatamente",
                    "são exatamente",
                    "no momento"
                )
            )
        ) {
            return true
        }

        return false
    }

    private fun containsAny(text: String, parts: List<String>): Boolean {
        return parts.any { text.contains(it) }
    }
}
