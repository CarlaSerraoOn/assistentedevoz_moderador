package com.example.assistentevoz.llm

import android.util.Log
import com.example.assistentevoz.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

class HuggingFaceRouterLlmClient(
    override val name: String,
    private val model: String,
    private val hfToken: String,
    private val http: OkHttpClient = OkHttpClient()
) : LlmClient {

    companion object {
        private const val BASE_URL = "https://router.huggingface.co/v1/chat/completions"
        private const val TAG = "LLM_TRACE"
    }

    override suspend fun chat(prompt: String): String = withContext(Dispatchers.IO) {

        val start = System.currentTimeMillis()

        if (BuildConfig.DEBUG) {
            Log.d(TAG, "==============================")
            Log.d(TAG, "HF ROUTER CALL")
            Log.d(TAG, "Client name : $name")
            Log.d(TAG, "Model       : $model")
            Log.d(TAG, "Prompt      : $prompt")
        } else {
            Log.d(TAG, "HF ROUTER CALL client=$name model=$model")
        }

        val payload = JSONObject().apply {
            put("model", model)
            put(
                "messages",
                JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("role", "system")
                            put(
                                "content",
                                "Você é um assistente de voz no Android. Responda curto, direto e em português."
                            )
                        }
                    )
                    put(
                        JSONObject().apply {
                            put("role", "user")
                            put("content", prompt)
                        }
                    )
                }
            )

            // Parâmetros conservadores e compatíveis
            put("max_tokens", 120)
            put("temperature", 0.2)
            put("stream", false)
        }

        val body = payload
            .toString()
            .toRequestBody("application/json".toMediaType())

        val request = Request.Builder()
            .url(BASE_URL)
            .addHeader("Authorization", "Bearer $hfToken")
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "application/json")
            .post(body)
            .build()

        val response = http.newCall(request).execute()
        val raw = response.body?.string().orEmpty()

        val elapsed = System.currentTimeMillis() - start

        if (BuildConfig.DEBUG) {
            Log.d(TAG, "HF HTTP STATUS : ${response.code}")
            Log.d(TAG, "HF LATENCY MS  : $elapsed")
            Log.d(TAG, "HF RAW BODY    : $raw")
        } else {
            Log.d(TAG, "HF status=${response.code} latencyMs=$elapsed")
        }

        if (!response.isSuccessful) {
            throw IOException("HuggingFace Router error ${response.code}")
        }

        val json = JSONObject(raw)
        val choices = json.optJSONArray("choices")

        val content = choices
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            ?.trim()
            .orEmpty()

        if (content.isBlank()) {
            if (BuildConfig.DEBUG) {
                Log.w(TAG, "Empty content from model, returning raw response")
            }
            return@withContext raw
        }

        if (BuildConfig.DEBUG) {
            Log.d(TAG, "HF FINAL ANSWER: $content")
            Log.d(TAG, "==============================")
        }

        content
    }
}
