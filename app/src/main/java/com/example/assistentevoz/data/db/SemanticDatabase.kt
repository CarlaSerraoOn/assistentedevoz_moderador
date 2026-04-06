package com.example.assistentevoz.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [SemanticEntity::class],
    version = 4,
    exportSchema = false
)
abstract class SemanticDatabase : RoomDatabase() {

    abstract fun semanticDao(): SemanticDao

    companion object {

        @Volatile
        private var INSTANCE: SemanticDatabase? = null

        private fun createSemanticLogSchema(db: SupportSQLiteDatabase, tableName: String) {
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS $tableName (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    originalText TEXT NOT NULL,
                    normalizedText TEXT NOT NULL,
                    predictedIntent TEXT NOT NULL,
                    confidence REAL NOT NULL,
                    trueIntent TEXT,
                    decision TEXT NOT NULL,
                    usedLlm INTEGER NOT NULL,
                    usedMinerva INTEGER,
                    finalModel TEXT,
                    finalAnswer TEXT,
                    responseOk INTEGER,

                    -- ✅ NOVAS COLUNAS (inspeção / auditoria)
                    llmCandidatesJson TEXT,
                    voteMode TEXT,
                    llmMetaText TEXT,
                    llmQwenText TEXT,
                    llmDeepseekText TEXT,

                    timestamp INTEGER NOT NULL
                )
            """.trimIndent())
        }

        private fun tableHasColumn(db: SupportSQLiteDatabase, table: String, column: String): Boolean {
            val cursor = db.query("SELECT 1 FROM pragma_table_info('$table') WHERE name = '$column' LIMIT 1")
            cursor.use { return it.moveToFirst() }
        }

        private fun colOrFallback(
            db: SupportSQLiteDatabase,
            table: String,
            preferred: String,
            fallback: String? = null,
            literalIfMissing: String
        ): String {
            return when {
                tableHasColumn(db, table, preferred) -> preferred
                fallback != null && tableHasColumn(db, table, fallback) -> fallback
                else -> literalIfMissing
            }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // mantém seu código existente (igual ao seu)
                createSemanticLogSchema(db, "semantic_log_new")
                db.execSQL("""
                    INSERT INTO semantic_log_new (
                        id, originalText, normalizedText,
                        predictedIntent, confidence,
                        trueIntent, decision, usedLlm,
                        usedMinerva, finalModel, finalAnswer, responseOk,
                        llmCandidatesJson, voteMode, llmMetaText, llmQwenText, llmDeepseekText,
                        timestamp
                    )
                    SELECT
                        id,
                        originalText,
                        normalizedText,
                        intent AS predictedIntent,
                        confidence,
                        NULL AS trueIntent,
                        CASE
                            WHEN confidence >= 0.75 THEN 'DIRECT_ACTION'
                            WHEN confidence >= 0.60 THEN 'DELEGATE_TO_LLM'
                            ELSE 'ASK_USER_REPEAT'
                        END AS decision,
                        CASE
                            WHEN confidence >= 0.75 THEN 0
                            ELSE 1
                        END AS usedLlm,
                        NULL AS usedMinerva,
                        NULL AS finalModel,
                        NULL AS finalAnswer,
                        NULL AS responseOk,

                        NULL AS llmCandidatesJson,
                        NULL AS voteMode,
                        NULL AS llmMetaText,
                        NULL AS llmQwenText,
                        NULL AS llmDeepseekText,

                        timestamp
                    FROM semantic_log
                """.trimIndent())

                db.execSQL("DROP TABLE semantic_log")
                db.execSQL("ALTER TABLE semantic_log_new RENAME TO semantic_log")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // mantém seu código existente (igual ao seu), mas agora copiando também as novas colunas como NULL
                createSemanticLogSchema(db, "semantic_log_new")

                val table = "semantic_log"

                val predictedIntentExpr = colOrFallback(db, table, "predictedIntent", "intent", "'UNKNOWN'")
                val confidenceExpr = colOrFallback(db, table, "confidence", null, "0.0")
                val trueIntentExpr = colOrFallback(db, table, "trueIntent", null, "NULL")

                val decisionExpr = colOrFallback(
                    db, table, "decision", null,
                    """
                        CASE
                            WHEN $confidenceExpr >= 0.75 THEN 'DIRECT_ACTION'
                            WHEN $confidenceExpr >= 0.60 THEN 'DELEGATE_TO_LLM'
                            ELSE 'ASK_USER_REPEAT'
                        END
                    """.trimIndent()
                )

                val usedLlmExpr = colOrFallback(
                    db, table, "usedLlm", null,
                    """
                        CASE
                            WHEN $confidenceExpr >= 0.75 THEN 0
                            ELSE 1
                        END
                    """.trimIndent()
                )

                val usedMinervaExpr = colOrFallback(db, table, "usedMinerva", null, "NULL")
                val finalModelExpr = colOrFallback(db, table, "finalModel", null, "NULL")
                val finalAnswerExpr = colOrFallback(db, table, "finalAnswer", null, "NULL")
                val responseOkExpr = colOrFallback(db, table, "responseOk", null, "NULL")
                val idExpr = colOrFallback(db, table, "id", null, "NULL")
                val originalTextExpr = colOrFallback(db, table, "originalText", null, "''")
                val normalizedTextExpr = colOrFallback(db, table, "normalizedText", null, "''")
                val timestampExpr = colOrFallback(db, table, "timestamp", null, "0")

                // novas colunas (se não existirem nos estados antigos, copia NULL)
                val llmCandidatesExpr = colOrFallback(db, table, "llmCandidatesJson", null, "NULL")
                val voteModeExpr = colOrFallback(db, table, "voteMode", null, "NULL")
                val metaExpr = colOrFallback(db, table, "llmMetaText", null, "NULL")
                val qwenExpr = colOrFallback(db, table, "llmQwenText", null, "NULL")
                val deepExpr = colOrFallback(db, table, "llmDeepseekText", null, "NULL")

                db.execSQL("""
                    INSERT INTO semantic_log_new (
                        id, originalText, normalizedText,
                        predictedIntent, confidence,
                        trueIntent, decision, usedLlm,
                        usedMinerva, finalModel, finalAnswer, responseOk,
                        llmCandidatesJson, voteMode, llmMetaText, llmQwenText, llmDeepseekText,
                        timestamp
                    )
                    SELECT
                        $idExpr,
                        $originalTextExpr,
                        $normalizedTextExpr,
                        $predictedIntentExpr,
                        $confidenceExpr,
                        $trueIntentExpr,
                        $decisionExpr,
                        $usedLlmExpr,
                        $usedMinervaExpr,
                        $finalModelExpr,
                        $finalAnswerExpr,
                        $responseOkExpr,
                        $llmCandidatesExpr,
                        $voteModeExpr,
                        $metaExpr,
                        $qwenExpr,
                        $deepExpr,
                        $timestampExpr
                    FROM semantic_log
                """.trimIndent())

                db.execSQL("DROP TABLE semantic_log")
                db.execSQL("ALTER TABLE semantic_log_new RENAME TO semantic_log")
            }
        }

        // ✅ MIGRATION opcional (3->4): se você quiser manter dados sem destructive
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // se a tabela já existe, só adiciona colunas faltantes
                if (!tableHasColumn(db, "semantic_log", "llmCandidatesJson")) {
                    db.execSQL("ALTER TABLE semantic_log ADD COLUMN llmCandidatesJson TEXT")
                }
                if (!tableHasColumn(db, "semantic_log", "voteMode")) {
                    db.execSQL("ALTER TABLE semantic_log ADD COLUMN voteMode TEXT")
                }
                if (!tableHasColumn(db, "semantic_log", "llmMetaText")) {
                    db.execSQL("ALTER TABLE semantic_log ADD COLUMN llmMetaText TEXT")
                }
                if (!tableHasColumn(db, "semantic_log", "llmQwenText")) {
                    db.execSQL("ALTER TABLE semantic_log ADD COLUMN llmQwenText TEXT")
                }
                if (!tableHasColumn(db, "semantic_log", "llmDeepseekText")) {
                    db.execSQL("ALTER TABLE semantic_log ADD COLUMN llmDeepseekText TEXT")
                }
            }
        }

        fun getInstance(context: Context): SemanticDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SemanticDatabase::class.java,
                    "semantic.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    // para protótipo, é ok:
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}