package com.example.assistentevoz.intent

data class IntentDefinition(
    val name: String,
    val keywords: List<String>,
    val patterns: List<String>
)
