package com.example.assistentevoz.data.repository

import android.content.Context
import com.example.assistentevoz.data.db.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SemanticLogRepository(context: Context) {

    private val dao = SemanticDatabase
        .getInstance(context)
        .semanticDao()

    suspend fun saveInitial(
        originalText: String,
        normalizedText: String,
        predictedIntent: String,
        confidence: Double,
        decision: String,
        usedLlm: Boolean
    ): Long = withContext(Dispatchers.IO) {
        dao.insert(
            SemanticEntity(
                originalText = originalText,
                normalizedText = normalizedText,
                predictedIntent = predictedIntent,
                confidence = confidence,
                decision = decision,
                usedLlm = usedLlm,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    // ✅ ATUALIZADO
    suspend fun updateLlmResult(
        id: Long,
        usedMinerva: Boolean,
        finalModel: String,
        finalAnswer: String,
        llmMetaText: String?,
        llmQwenText: String?,
        llmDeepseekText: String?,
        voteMode: String?
    ) = withContext(Dispatchers.IO) {
        dao.updateLlmResult(
            id = id,
            usedMinerva = usedMinerva,
            finalModel = finalModel,
            finalAnswer = finalAnswer,
            llmMetaText = llmMetaText,
            llmQwenText = llmQwenText,
            llmDeepseekText = llmDeepseekText,
            voteMode = voteMode
        )
    }

    suspend fun updateTrueIntent(id: Long, trueIntent: String) = withContext(Dispatchers.IO) {
        dao.updateTrueIntent(id, trueIntent)
    }

    suspend fun updateResponseOk(id: Long, responseOk: Boolean?) = withContext(Dispatchers.IO) {
        dao.updateResponseOk(id, responseOk)
    }

    suspend fun getAllLogs(): List<SemanticEntity> = withContext(Dispatchers.IO) {
        dao.getAll()
    }

    suspend fun getIntentCounts(): List<IntentCount> = withContext(Dispatchers.IO) {
        dao.countByPredictedIntent()
    }

    suspend fun getAvgConfidenceByIntent(): List<IntentAvgConfidence> = withContext(Dispatchers.IO) {
        dao.avgConfidenceByPredictedIntent()
    }

    suspend fun getMinervaImpactRows(): List<MinervaImpactRow> = withContext(Dispatchers.IO) {
        dao.minervaImpact()
    }

    suspend fun getMinervaUsageRate(): Double = withContext(Dispatchers.IO) {
        val totalWithFlag = dao.countLlmWithMinervaFlag()
        if (totalWithFlag == 0) return@withContext 0.0
        val usedTrue = dao.countLlmUsedMinervaTrue()
        usedTrue.toDouble() / totalWithFlag.toDouble()
    }
}
