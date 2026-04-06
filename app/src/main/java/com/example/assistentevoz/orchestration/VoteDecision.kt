package com.example.assistentevoz.orchestration

data class VoteDecision(
    val finalText: String,
    val finalModel: String,
    val usedMinerva: Boolean,
    val candidates: List<Candidate> = emptyList()
)
