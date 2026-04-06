package com.example.assistentevoz.data.db

data class IntentCount(
    val intent: String,
    val total: Int
)

data class IntentAvgConfidence(
    val intent: String,
    val avgConfidence: Double
)

// Métricas de impacto do Minerva (para logs LLM com responseOk preenchido)
data class MinervaImpactRow(
    val usedMinerva: Int, // 0 ou 1
    val totalEvaluated: Int,
    val totalApproved: Int
)
