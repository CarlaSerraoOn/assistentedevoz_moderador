package com.example.assistentevoz.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "semantic_log")
data class SemanticEntity(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val originalText: String,
    val normalizedText: String,

    val predictedIntent: String,
    val confidence: Double,

    val trueIntent: String? = null,

    val decision: String,
    val usedLlm: Boolean,

    val usedMinerva: Boolean? = null,
    val finalModel: String? = null,
    val finalAnswer: String? = null,

    // ✅ NOVO: respostas por modelo (colunas separadas)
    val llmMetaText: String? = null,
    val llmQwenText: String? = null,
    val llmDeepseekText: String? = null,

    // ✅ NOVO: modo do voto
    val voteMode: String? = null, // "MAJORITY" | "MINERVA"

    val responseOk: Boolean? = null,

    val timestamp: Long
)
