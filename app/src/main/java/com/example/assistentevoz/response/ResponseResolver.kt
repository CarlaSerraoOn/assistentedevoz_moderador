package com.example.assistentevoz.response

object ResponseResolver {

    fun resolve(intent: String): AssistantResponse {
        return when (intent) {
            "GET_TIME" -> ResponseCatalog.getTimeResponse()
            else -> ResponseCatalog.fallback()
        }
    }
}
