package com.example.assistentevoz.intent

enum class Decision {
    DIRECT_ACTION,
    DELEGATE_TO_LLM,
    ASK_USER_REPEAT
}

data class IntentResult(
    val intent: String,
    val confidence: Double,
    val decision: Decision
)
