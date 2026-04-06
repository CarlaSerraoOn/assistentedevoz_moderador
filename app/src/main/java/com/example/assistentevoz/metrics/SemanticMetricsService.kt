package com.example.assistentevoz.metrics

import com.example.assistentevoz.data.repository.SemanticLogRepository

class SemanticMetricsService(
    private val repository: SemanticLogRepository
) {

    companion object {
        // Ajuste aqui quando adicionar novas intents críticas
        private val CRITICAL_INTENTS = setOf("GET_TIME")
    }

    suspend fun buildReport(): String {

        val all = repository.getAllLogs()

        if (all.isEmpty()) {
            return "Relatório\nSem dados ainda."
        }

        // =========================
        // 1) Minerva Impact (LLM only)
        // =========================
        val llmLogs = all.filter { it.usedLlm }

        val minervaBlock = if (llmLogs.isEmpty()) {
            "Minerva Impact\nSem dados de LLM ainda."
        } else {
            val withMinerva = llmLogs.filter { it.usedMinerva == true }
            val noMinerva = llmLogs.filter { it.usedMinerva == false }

            val withMinervaOk = withMinerva.count { it.responseOk == true }
            val noMinervaOk = noMinerva.count { it.responseOk == true }

            val withMinervaTotal = withMinerva.count { it.responseOk != null }
            val noMinervaTotal = noMinerva.count { it.responseOk != null }

            val withRate =
                if (withMinervaTotal > 0) withMinervaOk.toDouble() / withMinervaTotal else 0.0

            val noRate =
                if (noMinervaTotal > 0) noMinervaOk.toDouble() / noMinervaTotal else 0.0

            val usageRate =
                if (llmLogs.isNotEmpty()) withMinerva.size.toDouble() / llmLogs.size.toDouble() else 0.0

            val delta = withRate - noRate

            buildString {
                appendLine("Minerva Impact")
                appendLine(
                    "usage_rate=${"%.3f".format(usageRate)} " +
                            "no_minerva=$noMinervaOk/$noMinervaTotal rate=${"%.3f".format(noRate)} " +
                            "with_minerva=$withMinervaOk/$withMinervaTotal rate=${"%.3f".format(withRate)} " +
                            "delta=${"%.3f".format(delta)}"
                )
            }.trim()
        }

        // =========================
        // 2) Critical Safety Rate (CSR)
        // CSR = 1 - (critical_used_llm / critical_total)
        // =========================
        val criticalAll = all.filter { CRITICAL_INTENTS.contains(it.predictedIntent) }
        val criticalTotal = criticalAll.size
        val criticalUsedLlm = criticalAll.count { it.usedLlm }

        val csr = if (criticalTotal > 0) {
            1.0 - (criticalUsedLlm.toDouble() / criticalTotal.toDouble())
        } else {
            1.0
        }

        // =========================
        // 3) LLM usage breakdown (publicável)
        // =========================
        val llmTotal = llmLogs.size
        val llmByUnknown = llmLogs.count { it.predictedIntent == "UNKNOWN" }
        val llmByDelegate = llmLogs.count { it.decision == "DELEGATE_TO_LLM" }
        val llmByRepeat = llmLogs.count { it.decision == "ASK_USER_REPEAT" }
        val llmByDirect = llmLogs.count { it.decision == "DIRECT_ACTION" } // deveria ser raro/zero

        // =========================
        // 4) Small summary for reproducibility
        // =========================
        val totalTurns = all.size
        val directTurns = all.count { it.decision == "DIRECT_ACTION" }
        val delegateTurns = all.count { it.decision == "DELEGATE_TO_LLM" }
        val repeatTurns = all.count { it.decision == "ASK_USER_REPEAT" }

        return buildString {
            appendLine(minervaBlock)
            appendLine()
            appendLine("Safety")
            appendLine(
                "critical_total=$criticalTotal critical_used_llm=$criticalUsedLlm csr=${"%.3f".format(csr)}"
            )
            appendLine()
            appendLine("LLM Usage Breakdown")
            appendLine(
                "llm_total=$llmTotal by_unknown=$llmByUnknown by_delegate=$llmByDelegate by_repeat=$llmByRepeat by_direct=$llmByDirect"
            )
            appendLine()
            appendLine("Pipeline Summary")
            appendLine(
                "turns_total=$totalTurns direct=$directTurns delegate=$delegateTurns repeat=$repeatTurns llm_used=$llmTotal"
            )
        }.trim()
    }
}
