package com.example.assistentevoz.intent

import java.text.Normalizer

class IntentMatcher {

    fun match(text: String): IntentResult {

        val normalized = normalize(text)

        // Se STT veio vazio ou quase vazio, pede repetição
        if (normalized.isBlank() || normalized.length < 4) {
            return IntentResult(
                intent = "UNKNOWN",
                confidence = 0.0,
                decision = Decision.ASK_USER_REPEAT
            )
        }

        // Regra forte: hora só com padrões fortes / palavra inteira
        if (isTimeQuestion(normalized)) {
            return IntentResult(
                intent = "GET_TIME",
                confidence = 1.0,
                decision = Decision.DIRECT_ACTION
            )
        }

        var bestIntent = "UNKNOWN"
        var bestScore = 0.0

        for (intent in IntentCatalog.intents) {
            val score = DeterministicScorer.score(normalized, intent)
            if (score > bestScore) {
                bestScore = score
                bestIntent = intent.name
            }
        }

        // Decisão: se não reconheceu intent, delega para LLM
        val decision = when {
            bestIntent != "UNKNOWN" && bestScore >= 0.75 -> Decision.DIRECT_ACTION
            bestIntent != "UNKNOWN" && bestScore >= 0.60 -> Decision.DELEGATE_TO_LLM
            bestIntent == "UNKNOWN" -> Decision.DELEGATE_TO_LLM
            else -> Decision.ASK_USER_REPEAT
        }

        return IntentResult(
            intent = bestIntent,
            confidence = bestScore,
            decision = decision
        )
    }

    private fun normalize(input: String): String {
        val noAccents = Normalizer.normalize(input, Normalizer.Form.NFD)
            .replace("\\p{Mn}+".toRegex(), "")

        return noAccents
            .lowercase()
            .replace("[^a-z0-9\\s]".toRegex(), " ")
            .replace("\\s+".toRegex(), " ")
            .trim()
    }

    private fun isTimeQuestion(t: String): Boolean {

        val strongPatterns = listOf(
            "que horas",
            "qual o horario",
            "qual horario",
            "me diga a hora",
            "me diz a hora",
            "me fala a hora",
            "horario agora",
            "hora agora",
            "agora sao",
            "horario atual",
            "what time",
            "time now"
        )

        if (strongPatterns.any { t.contains(it) }) return true

        val tokens = t.split(" ").filter { it.isNotBlank() }

        val hourWords = setOf(
            "hora",
            "horas",
            "horario",
            "relogio",
            "time"
        )

        val questionAnchors = setOf(
            "qual",
            "que",
            "agora",
            "pode",
            "diga",
            "diz",
            "fala"
        )

        val hasHourWord = tokens.any { it in hourWords }
        val hasQuestionAnchor = tokens.any { it in questionAnchors }

        return hasHourWord && hasQuestionAnchor
    }
}
