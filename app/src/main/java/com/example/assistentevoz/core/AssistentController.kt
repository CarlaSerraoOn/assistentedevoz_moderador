package com.example.assistentevoz.core

import com.example.assistentevoz.actions.ActionHandler
import com.example.assistentevoz.intent.Decision
import com.example.assistentevoz.intent.IntentMatcher

class AssistantController {

    private val matcher = IntentMatcher()
    private val actionHandler = ActionHandler()

    fun handleInput(text: String): String {
        val result = matcher.match(text)

        return when (result.decision) {

            Decision.DIRECT_ACTION -> {
                actionHandler.handle(result.intent)
            }

            Decision.DELEGATE_TO_LLM -> {
                "Ainda estou aprendendo a responder isso 😊"
            }

            Decision.ASK_USER_REPEAT -> {
                "Não entendi muito bem. Você pode repetir?"
            }
        }
    }
}
