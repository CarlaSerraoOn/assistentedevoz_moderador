package com.example.assistentevoz.semantic.preprocessing

data class SemanticRequest(
    val intent: String,
    val originalText: String,
    val confidence: Double,
    val timestamp: Long = System.currentTimeMillis()
)
