package com.example.assistentevoz.llm

interface LlmClient {
    val name: String
    suspend fun chat(prompt: String): String
}
