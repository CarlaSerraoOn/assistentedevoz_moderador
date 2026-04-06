package com.example.assistentevoz.intent

object DeterministicScorer {

    fun score(text: String, intent: IntentDefinition): Double {

        val keywordHits = intent.keywords.count { kw ->
            containsWord(text, kw)
        }

        // patterns são frases; aqui contains é aceitável
        val patternHits = intent.patterns.count { p ->
            text.contains(p)
        }

        return (keywordHits * 0.2 + patternHits * 0.6).coerceIn(0.0, 1.0)
    }

    private fun containsWord(text: String, word: String): Boolean {
        val w = word.trim()
        if (w.isBlank()) return false
        val re = Regex("\\b${Regex.escape(w)}\\b")
        return re.containsMatchIn(text)
    }
}
