package com.example.assistentevoz.orchestration

class MinervaVoter {

    fun breakTie(candidates: List<Candidate>, expectedIntent: String): VoteDecision {
        if (candidates.isEmpty()) {
            return VoteDecision(
                finalText = "Pode repetir, por favor?",
                finalModel = "NONE",
                usedMinerva = true,
                candidates = emptyList()
            )
        }

        val best = candidates
            .map { c -> c to qualityScore(c.text, expectedIntent) }
            .sortedWith(
                compareByDescending<Pair<Candidate, Double>> { it.second } // maior score
                    .thenBy { it.first.text.trim().length }              // menor texto
                    .thenBy { it.first.model }                           // determinístico
            )
            .first()
            .first

        return VoteDecision(
            finalText = best.text,
            finalModel = best.model,
            usedMinerva = true,
            candidates = candidates
        )
    }

    // Overload para compatibilidade com chamadas antigas
    fun breakTie(candidates: List<Candidate>): VoteDecision {
        return breakTie(candidates, expectedIntent = "UNKNOWN")
    }

    private fun qualityScore(textRaw: String, expectedIntent: String): Double {
        val t = textRaw.trim()
        if (t.isBlank()) return -10.0

        val s = t.lowercase()
        var score = 0.0

        // Penaliza respostas fracas
        if (containsAny(s, listOf("nao entendi", "não entendi", "nao consegui entender", "não consegui entender"))) {
            score -= 5.0
        }
        if (containsAny(s, listOf("pode repetir", "repita", "pode reformular", "reformule"))) {
            score -= 4.0
        }
        if (containsAny(s, listOf("nao sei", "não sei", "nao posso", "não posso"))) {
            score -= 2.0
        }

        // Bônus de hora SOMENTE quando a intent esperada é GET_TIME
        if (expectedIntent == "GET_TIME") {
            if (Regex("\\b\\d{1,2}:\\d{2}\\b").containsMatchIn(s)) {
                score += 2.5
            }
        }

        // Preferência leve por resposta curta
        val len = t.length.coerceAtLeast(1)
        score += (120.0 / len.toDouble()).coerceIn(0.0, 0.8)

        return score
    }

    private fun containsAny(text: String, parts: List<String>): Boolean {
        return parts.any { text.contains(it) }
    }
}
