package com.example.assistentevoz.orchestration

import com.example.assistentevoz.llm.LlmClient
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeout

class LlmOrchestrator(
    private val clients: List<LlmClient>,
    private val voteAggregator: VoteAggregator = VoteAggregator(),
    private val minervaVoter: MinervaVoter = MinervaVoter()
) {

    companion object {
        private const val PER_MODEL_TIMEOUT_MS = 12_000L
    }

    suspend fun ask(prompt: String, expectedIntent: String): VoteDecision {

        val candidates = supervisorScope {
            val jobs = clients.map { client ->
                async {
                    if (LlmCircuitBreaker.isBlocked(client.name)) {
                        Candidate(model = client.name, text = "")
                    } else {
                        val result = runCatching {
                            withTimeout(PER_MODEL_TIMEOUT_MS) {
                                client.chat(prompt)
                            }
                        }

                        result.fold(
                            onSuccess = { text ->
                                LlmCircuitBreaker.recordSuccess(client.name)
                                Candidate(model = client.name, text = text)
                            },
                            onFailure = {
                                LlmCircuitBreaker.recordFailure(client.name)
                                Candidate(model = client.name, text = "")
                            }
                        )
                    }
                }
            }
            jobs.map { it.await() }
        }

        val valid = candidates
            .map { it.copy(text = it.text.trim()) }
            .filter { it.text.isNotBlank() }

        if (valid.isEmpty()) {
            return VoteDecision(
                finalText = "Desculpa, tive um problema ao consultar os modelos.",
                finalModel = "LLM_ALL_FAILED",
                usedMinerva = false,
                candidates = candidates
            )
        }

        val voteResult = voteAggregator.aggregate(valid)

        return if (!voteResult.isTie) {
            VoteDecision(
                finalText = voteResult.winnerText,
                finalModel = voteResult.winnerModel,
                usedMinerva = false,
                candidates = candidates
            )
        } else {
            val minervaDecision = minervaVoter.breakTie(valid, expectedIntent)
            minervaDecision.copy(candidates = candidates)
        }
    }

    suspend fun ask(prompt: String): VoteDecision {
        return ask(prompt, expectedIntent = "UNKNOWN")
    }
}
