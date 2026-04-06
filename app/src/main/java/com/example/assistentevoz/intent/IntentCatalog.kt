package com.example.assistentevoz.intent

object IntentCatalog {

    val intents = listOf(

        IntentDefinition(
            name = "GET_TIME",
            keywords = listOf(
                "hora",
                "horario",
                "agora",
                "time",
                "tempo",
                "relogio",
                "horas"
            ),
            patterns = listOf(
                "que horas",
                "qual o horario",
                "qual e o horario",
                "me diga a hora",
                "me diz a hora",
                "me diz o horario",
                "me fala a hora",
                "pode me dizer a hora",
                "pode me dizer o horario",
                "sabe me dizer a hora",
                "hora agora",
                "horario agora",
                "what time",
                "time now"
            )
        )

    )
}
