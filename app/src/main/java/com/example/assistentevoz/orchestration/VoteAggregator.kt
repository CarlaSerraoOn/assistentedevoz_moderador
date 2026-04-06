package com.example.assistentevoz.orchestration

data class VoteAggregationResult(
    val winnerText: String,
    val winnerModel: String,
    val isTie: Boolean
)

class VoteAggregator {

    fun aggregate(candidates: List<Candidate>): VoteAggregationResult {
        if (candidates.isEmpty()) {
            return VoteAggregationResult(
                winnerText = "Pode repetir, por favor?",
                winnerModel = "NONE",
                isTie = false
            )
        }

        val canonicalCounts = candidates
            .groupingBy { canonical(it.text) }
            .eachCount()

        val maxEntry = canonicalCounts.maxBy { it.value }
        val maxVotes = maxEntry.value
        val ties = canonicalCounts.values.count { it == maxVotes } > 1

        val winnerCanonical = maxEntry.key
        val winnerCandidate = candidates.firstOrNull { canonical(it.text) == winnerCanonical }

        val winnerText = winnerCandidate?.text?.trim().orEmpty()
        val winnerModel = winnerCandidate?.model ?: "UNKNOWN"

        return VoteAggregationResult(
            winnerText = if (winnerText.isBlank()) "Pode repetir, por favor?" else winnerText,
            winnerModel = winnerModel,
            isTie = ties
        )
    }

    private fun canonical(textRaw: String): String {
        val t = textRaw.trim().lowercase()
        if (t.isBlank()) return ""

        // Ordem correta: remover pontuação -> normalizar espaços
        return t
            .replace("[\\p{Punct}]".toRegex(), " ")
            .replace("\\s+".toRegex(), " ")
            .trim()
    }
}
