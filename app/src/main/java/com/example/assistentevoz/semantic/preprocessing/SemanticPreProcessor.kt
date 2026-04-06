package com.example.assistentevoz.semantic.preprocessing

import com.example.assistentevoz.intent.IntentResult
import com.example.assistentevoz.intent.Decision

class SemanticPreProcessor {

    fun prepare(
        text: String,
        intentResult: IntentResult
    ): SemanticRequest? {

        return when (intentResult.decision) {

            Decision.DIRECT_ACTION,
            Decision.DELEGATE_TO_LLM -> {
                SemanticRequest(
                    intent = intentResult.intent,
                    originalText = text,
                    confidence = intentResult.confidence
                )
            }

            Decision.ASK_USER_REPEAT -> {
                null
            }
        }
    }
}
