package com.example.assistentevoz.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface SemanticDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: SemanticEntity): Long

    @Query("SELECT * FROM semantic_log ORDER BY timestamp DESC")
    suspend fun getAll(): List<SemanticEntity>

    @Query("SELECT * FROM semantic_log WHERE predictedIntent = :intent")
    suspend fun getByPredictedIntent(intent: String): List<SemanticEntity>

    @Query("""
        SELECT predictedIntent as intent, COUNT(*) as total
        FROM semantic_log
        GROUP BY predictedIntent
        ORDER BY total DESC
    """)
    suspend fun countByPredictedIntent(): List<IntentCount>

    @Query("""
        SELECT predictedIntent as intent, AVG(confidence) as avgConfidence
        FROM semantic_log
        GROUP BY predictedIntent
        ORDER BY avgConfidence DESC
    """)
    suspend fun avgConfidenceByPredictedIntent(): List<IntentAvgConfidence>

    // ✅ ATUALIZADO (agora salva também os candidatos e modo do voto)
    @Query("""
    UPDATE semantic_log
    SET usedMinerva = :usedMinerva,
        finalModel = :finalModel,
        finalAnswer = :finalAnswer,
        llmMetaText = :llmMetaText,
        llmQwenText = :llmQwenText,
        llmDeepseekText = :llmDeepseekText,
        voteMode = :voteMode
    WHERE id = :id
""")
    suspend fun updateLlmResult(
        id: Long,
        usedMinerva: Boolean,
        finalModel: String,
        finalAnswer: String,
        llmMetaText: String?,
        llmQwenText: String?,
        llmDeepseekText: String?,
        voteMode: String?
    )


    @Query("""
        UPDATE semantic_log
        SET trueIntent = :trueIntent
        WHERE id = :id
    """)
    suspend fun updateTrueIntent(id: Long, trueIntent: String)

    // Aceita null para limpar avaliação
    @Query("""
        UPDATE semantic_log
        SET responseOk = :responseOk
        WHERE id = :id
    """)
    suspend fun updateResponseOk(id: Long, responseOk: Boolean?)

    @Query("""
        SELECT 
            usedMinerva as usedMinerva,
            COUNT(*) as totalEvaluated,
            SUM(CASE WHEN responseOk = 1 THEN 1 ELSE 0 END) as totalApproved
        FROM semantic_log
        WHERE usedLlm = 1
          AND responseOk IS NOT NULL
          AND usedMinerva IS NOT NULL
        GROUP BY usedMinerva
        ORDER BY usedMinerva ASC
    """)
    suspend fun minervaImpact(): List<MinervaImpactRow>

    @Query("""
        SELECT COUNT(*)
        FROM semantic_log
        WHERE usedLlm = 1
          AND usedMinerva IS NOT NULL
    """)
    suspend fun countLlmWithMinervaFlag(): Int

    @Query("""
        SELECT COUNT(*)
        FROM semantic_log
        WHERE usedLlm = 1
          AND usedMinerva = 1
    """)
    suspend fun countLlmUsedMinervaTrue(): Int
}
