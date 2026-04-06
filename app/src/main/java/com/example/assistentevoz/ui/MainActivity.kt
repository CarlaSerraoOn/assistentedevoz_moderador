package com.example.assistentevoz.ui

import android.Manifest
import android.content.pm.PackageManager
import android.media.*
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.*
import android.util.Log
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.RequiresPermission
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.assistentevoz.BuildConfig
import com.example.assistentevoz.R
import com.example.assistentevoz.data.repository.SemanticLogRepository
import com.example.assistentevoz.intent.Decision
import com.example.assistentevoz.intent.IntentMatcher
import com.example.assistentevoz.metrics.SemanticMetricsService
import com.example.assistentevoz.response.AssistantResponse
import com.example.assistentevoz.response.OutputValidator
import com.example.assistentevoz.response.ResponseResolver
import com.example.assistentevoz.voice.TtsManager
import com.example.assistentevoz.llm.HuggingFaceRouterLlmClient
import com.example.assistentevoz.orchestration.LlmOrchestrator
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.Normalizer
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.math.sqrt
import kotlinx.coroutines.*

class MainActivity : AppCompatActivity() {

    private lateinit var btnMic: ImageButton
    private lateinit var imgWave: ImageView
    private lateinit var tvStatus: TextView
    private lateinit var tvRecognizedText: TextView
    private lateinit var tvLevel: TextView

    private lateinit var semanticRepository: SemanticLogRepository
    private lateinit var metricsService: SemanticMetricsService
    private val intentMatcher = IntentMatcher()

    private lateinit var ttsManager: TtsManager
    private lateinit var llmOrchestrator: LlmOrchestrator

    private var audioRecord: AudioRecord? = null
    private var isRecording = false
    private lateinit var wavFile: File

    private val handler = Handler(Looper.getMainLooper())

    private var silenceStartTime: Long? = null
    private val toneGen = ToneGenerator(AudioManager.STREAM_MUSIC, 80)

    private var lastLogId: Long? = null
    private var lastUsedLlm: Boolean = false
    private var lastResponseOk: Boolean? = null

    private var lastNormalText: String = ""
    private var showingReport: Boolean = false

    private var tapCount = 0
    private var lastTapTime = 0L
    private val TAP_WINDOW_MS = 420L
    private val tapFinalizeRunnable = Runnable {
        when (tapCount) {
            2 -> showReport()
            3 -> restoreNormalView()
        }
        tapCount = 0
    }

    private val sttHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private val llmHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    companion object {
        private const val REQUEST_MIC = 100
        private const val SAMPLE_RATE = 16000
        private const val SILENCE_RMS_THRESHOLD = 200
        private const val SILENCE_DURATION_MS = 1500L

        private const val HF_STT_URL =
            "https://router.huggingface.co/hf-inference/models/openai/whisper-large-v3"

        private val HF_API_KEY = BuildConfig.HF_API_KEY
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        btnMic = findViewById(R.id.btnMic)
        imgWave = findViewById(R.id.imgWave)
        tvStatus = findViewById(R.id.tvStatus)
        tvRecognizedText = findViewById(R.id.tvRecognizedText)
        tvLevel = findViewById(R.id.tvLevel)

        semanticRepository = SemanticLogRepository(applicationContext)
        metricsService = SemanticMetricsService(semanticRepository)
        ttsManager = TtsManager(applicationContext)

        llmOrchestrator = LlmOrchestrator(
            clients = listOf(
                HuggingFaceRouterLlmClient(
                    name = "Meta-Lhama",
                    model = "meta-llama/Llama-3.1-8B-Instruct",
                    hfToken = HF_API_KEY,
                    http = llmHttp
                ),
                HuggingFaceRouterLlmClient(
                    name = "Qwen",
                    model = "Qwen/Qwen2.5-7B-Instruct",
                    hfToken = HF_API_KEY,
                    http = llmHttp
                ),
                HuggingFaceRouterLlmClient(
                    name = "Deepseek",
                    model = "deepseek-ai/DeepSeek-V3.2",
                    hfToken = HF_API_KEY,
                    http = llmHttp
                )
            )
        )

        checkPermission()

        btnMic.setOnClickListener {
            if (!isRecording) startRecording() else stopRecording(manual = true)
        }

        tvRecognizedText.setOnLongClickListener {
            val logId = lastLogId
            if (logId == null) {
                tvStatus.text = "Sem registro para avaliar"
                return@setOnLongClickListener true
            }
            if (!lastUsedLlm) {
                tvStatus.text = "Avaliação disponível apenas para respostas LLM"
                return@setOnLongClickListener true
            }

            val next = when (lastResponseOk) {
                null -> true
                true -> false
                false -> null
            }
            lastResponseOk = next

            CoroutineScope(Dispatchers.IO).launch {
                semanticRepository.updateResponseOk(logId, next)
                withContext(Dispatchers.Main) {
                    tvStatus.text = when (next) {
                        true -> "Avaliado: OK"
                        false -> "Avaliado: NOK"
                        null -> "Avaliação removida"
                    }
                }
            }
            true
        }

        tvStatus.setOnClickListener {
            val now = SystemClock.elapsedRealtime()
            if (now - lastTapTime > TAP_WINDOW_MS) {
                tapCount = 0
            }

            tapCount++
            lastTapTime = now

            handler.removeCallbacks(tapFinalizeRunnable)
            handler.postDelayed(tapFinalizeRunnable, TAP_WINDOW_MS)
        }
    }

    private fun showReport() {
        if (showingReport) return

        lastNormalText = tvRecognizedText.text.toString()
        showingReport = true

        CoroutineScope(Dispatchers.IO).launch {
            val report = metricsService.buildReport()
            withContext(Dispatchers.Main) {
                tvRecognizedText.text = report
                tvStatus.text = "Relatório (triplo clique para voltar)"
            }
        }
    }

    private fun restoreNormalView() {
        if (!showingReport) return

        showingReport = false
        tvRecognizedText.text = lastNormalText
        tvStatus.text = "Tela restaurada"
    }

    override fun onDestroy() {
        super.onDestroy()
        ttsManager.shutdown()
    }

    private fun checkPermission() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.RECORD_AUDIO),
                REQUEST_MIC
            )
        }
    }

    private fun hasInternet(): Boolean {
        val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    private fun startRecording() {
        if (!hasInternet()) {
            tvStatus.text = "Sem internet"
            return
        }

        toneGen.startTone(ToneGenerator.TONE_PROP_BEEP, 150)

        val bufferSize = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )

        wavFile = File(cacheDir, "audio.wav")

        audioRecord = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize
        )

        audioRecord?.startRecording()
        isRecording = true
        silenceStartTime = null

        tvStatus.text = "Ouvindo..."
        tvRecognizedText.text = ""
        imgWave.visibility = View.VISIBLE

        thread { recordLoop(bufferSize) }
    }

    private fun recordLoop(bufferSize: Int) {
        val buffer = ShortArray(bufferSize / 2)
        val out = FileOutputStream(wavFile)
        writeWavHeader(out)
        var totalBytes = 0

        while (isRecording) {
            val read = audioRecord?.read(buffer, 0, buffer.size) ?: 0
            if (read > 0) {

                var sum = 0.0
                for (i in 0 until read) sum += buffer[i] * buffer[i]
                val rms = sqrt(sum / read)

                handler.post {
                    tvLevel.text = "Nível: ${rms.toInt()}"
                    val scale = (1f + rms.toFloat() / 2000f).coerceIn(1f, 2.5f)
                    imgWave.scaleX = scale
                    imgWave.scaleY = scale
                }

                if (rms <= SILENCE_RMS_THRESHOLD) {
                    if (silenceStartTime == null) {
                        silenceStartTime = System.currentTimeMillis()
                    } else if (System.currentTimeMillis() - silenceStartTime!! >= SILENCE_DURATION_MS) {
                        handler.post { stopRecording(manual = false) }
                        break
                    }
                } else {
                    silenceStartTime = null
                }

                val bb = ByteBuffer.allocate(read * 2).order(ByteOrder.LITTLE_ENDIAN)
                for (i in 0 until read) bb.putShort(buffer[i])
                out.write(bb.array())
                totalBytes += read * 2
            }
        }

        out.close()
        fixWavHeader(wavFile, totalBytes)
    }

    private fun stopRecording(manual: Boolean) {
        if (!isRecording) return
        isRecording = false

        audioRecord?.stop()
        audioRecord?.release()
        audioRecord = null

        toneGen.startTone(ToneGenerator.TONE_PROP_BEEP2, 150)

        imgWave.visibility = View.INVISIBLE
        tvStatus.text = "Transcrevendo..."

        sendToHuggingFaceWhisper()
    }

    private fun sendToHuggingFaceWhisper() {

        val body = wavFile.readBytes()
            .toRequestBody("audio/wav".toMediaType())

        val request = Request.Builder()
            .url(HF_STT_URL)
            .addHeader("Authorization", "Bearer $HF_API_KEY")
            .post(body)
            .build()

        sttHttp.newCall(request).enqueue(object : Callback {

            override fun onFailure(call: Call, e: IOException) {
                Log.e("STT_FAIL", "Falha STT: ${e.message}", e)
                handler.post {
                    tvStatus.text = "Erro STT"
                    tvRecognizedText.text = "Falha de conexão"
                    ttsManager.speak("Desculpa, tive um problema ao transcrever o áudio.")
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val raw = response.body?.string() ?: ""

                handler.post {
                    if (response.code == 200) {

                        val recognizedText = extractTextFromSttRaw(raw).trim()

                        if (recognizedText.isBlank()) {
                            tvStatus.text = "STT vazio"
                            tvRecognizedText.text = "Pode repetir, por favor?"
                            ttsManager.speak("Pode repetir, por favor?")
                            return@post
                        }

                        val intentResult = intentMatcher.match(recognizedText)
                        val normalizedForLog = normalizeForLog(recognizedText)

                        // CORREÇÃO: GET_TIME só vira resposta determinística se a decisão for DIRECT_ACTION
                        if (intentResult.intent == "GET_TIME" && intentResult.decision == Decision.DIRECT_ACTION) {
                            CoroutineScope(Dispatchers.IO).launch {
                                val logId = semanticRepository.saveInitial(
                                    originalText = recognizedText,
                                    normalizedText = normalizedForLog,
                                    predictedIntent = intentResult.intent,
                                    confidence = intentResult.confidence,
                                    decision = Decision.DIRECT_ACTION.name,
                                    usedLlm = false
                                )

                                lastLogId = logId
                                lastUsedLlm = false
                                lastResponseOk = null

                                withContext(Dispatchers.Main) {
                                    showingReport = false
                                    val assistantResponse = ResponseResolver.resolve("GET_TIME")
                                    tvRecognizedText.text = assistantResponse.text
                                    tvStatus.text = "Resposta gerada"
                                    ttsManager.speak(assistantResponse.text)
                                }
                            }
                            return@post
                        }

                        val isUnknown = intentResult.intent == "UNKNOWN"
                        val usedLlm = isUnknown || intentResult.decision == Decision.DELEGATE_TO_LLM

                        CoroutineScope(Dispatchers.IO).launch {
                            val logId = semanticRepository.saveInitial(
                                originalText = recognizedText,
                                normalizedText = normalizedForLog,
                                predictedIntent = intentResult.intent,
                                confidence = intentResult.confidence,
                                decision = intentResult.decision.name,
                                usedLlm = usedLlm
                            )

                            lastLogId = logId
                            lastUsedLlm = usedLlm
                            lastResponseOk = null

                            withContext(Dispatchers.Main) {

                                if (intentResult.decision == Decision.ASK_USER_REPEAT) {
                                    showingReport = false
                                    val assistantResponse = AssistantResponse(
                                        text = "Pode repetir, por favor?"
                                    )
                                    tvRecognizedText.text = assistantResponse.text
                                    tvStatus.text = "Repetição solicitada"
                                    ttsManager.speak(assistantResponse.text)
                                    return@withContext
                                }

                                if (intentResult.decision == Decision.DIRECT_ACTION) {
                                    showingReport = false
                                    val assistantResponse =
                                        ResponseResolver.resolve(intentResult.intent)

                                    tvRecognizedText.text = assistantResponse.text
                                    tvStatus.text = "Resposta gerada"
                                    ttsManager.speak(assistantResponse.text)
                                    return@withContext
                                }

                                // DELEGATE_TO_LLM
                                handleLlmFallback(
                                    logId = logId,
                                    originalText = recognizedText,
                                    normalizedText = normalizedForLog,
                                    expectedIntent = intentResult.intent
                                )
                            }
                        }

                    } else {
                        val msg = when (response.code) {
                            429 -> "STT rate limit (429)"
                            in 500..599 -> "STT indisponível (${response.code})"
                            else -> "Erro STT (${response.code})"
                        }
                        tvStatus.text = msg
                        tvRecognizedText.text = "Falha ao transcrever"
                        ttsManager.speak("Desculpa, tive um problema ao transcrever o áudio.")
                    }
                }
            }
        })
    }

    private fun handleLlmFallback(
        logId: Long,
        originalText: String,
        normalizedText: String,
        expectedIntent: String
    ) {
        tvStatus.text = "Consultando LLMs..."

        val prompt = buildPrompt(
            originalText = originalText,
            normalizedText = normalizedText
        )

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val vote = llmOrchestrator.ask(prompt, expectedIntent)
                val finalText = OutputValidator.sanitizeLlm(expectedIntent, vote.finalText)

                // ✅ Extrai resposta por modelo (colunas separadas no banco)
                val metaText = vote.candidates.firstOrNull { it.model == "Meta-Lhama" }?.text
                val qwenText = vote.candidates.firstOrNull { it.model == "Qwen" }?.text
                val deepText = vote.candidates.firstOrNull { it.model == "Deepseek" }?.text

                val voteMode = if (vote.usedMinerva) "MINERVA" else "MAJORITY"

                // ✅ Atualiza resultado LLM + respostas individuais + modo do voto
                semanticRepository.updateLlmResult(
                    id = logId,
                    usedMinerva = vote.usedMinerva,
                    finalModel = vote.finalModel,
                    finalAnswer = finalText,
                    llmMetaText = metaText,
                    llmQwenText = qwenText,
                    llmDeepseekText = deepText,
                    voteMode = voteMode
                )

                lastLogId = logId
                lastUsedLlm = true
                lastResponseOk = null

                withContext(Dispatchers.Main) {
                    showingReport = false
                    tvRecognizedText.text = finalText

                    val models = vote.candidates.joinToString(" | ") { it.model }
                    val modeLabel = if (vote.usedMinerva) "Minerva" else "Maioria"
                    tvStatus.text = "LLMs: $models • Voto: $modeLabel"

                    ttsManager.speak(finalText)
                }

            } catch (e: Exception) {
                Log.e("LLM_TRACE", "Erro consultando LLMs", e)
                withContext(Dispatchers.Main) {
                    tvStatus.text = "Erro LLM"
                    tvRecognizedText.text = "Falha ao consultar LLMs"
                    ttsManager.speak("Desculpa, tive um problema ao consultar os modelos.")
                }
            }
        }
    }

    private fun buildPrompt(originalText: String, normalizedText: String): String {
        return """
Você é um assistente de voz no Android.
Texto do usuário: "$originalText"
Texto normalizado: "$normalizedText"

Responda em português, curto e direto.
""".trimIndent()
    }

    private fun extractTextFromSttRaw(raw: String): String {
        val t = raw.trim()
        if (t.isBlank()) return ""

        return try {
            when {
                t.startsWith("{") -> {
                    val obj = JSONObject(t)

                    val direct = obj.optString("text", "").trim()
                    if (direct.isNotBlank()) return direct

                    val alt1 = obj.optString("generated_text", "").trim()
                    if (alt1.isNotBlank()) return alt1

                    val alt2 = obj.optString("transcription", "").trim()
                    if (alt2.isNotBlank()) return alt2

                    val chunks = obj.optJSONArray("chunks") ?: obj.optJSONArray("segments")
                    if (chunks != null && chunks.length() > 0) {
                        val first = chunks.optJSONObject(0)
                        first?.optString("text", "")?.trim().orEmpty()
                    } else ""
                }

                t.startsWith("[") -> {
                    val arr = JSONArray(t)
                    if (arr.length() == 0) return ""

                    val first = arr.optJSONObject(0)
                    if (first != null) {
                        val v1 = first.optString("text", "").trim()
                        if (v1.isNotBlank()) return v1

                        val v2 = first.optString("generated_text", "").trim()
                        if (v2.isNotBlank()) return v2
                    }
                    ""
                }

                else -> ""
            }
        } catch (_: Exception) {
            ""
        }
    }

    private fun normalizeForLog(input: String): String {
        val noAccents = Normalizer.normalize(input, Normalizer.Form.NFD)
            .replace("\\p{Mn}+".toRegex(), "")

        return noAccents
            .lowercase()
            .replace("[^a-z0-9\\s]".toRegex(), " ")
            .replace("\\s+".toRegex(), " ")
            .trim()
    }

    private fun writeWavHeader(out: OutputStream) {
        val header = ByteArray(44)
        val byteRate = SAMPLE_RATE * 2

        fun i(v: Int, o: Int) {
            header[o] = (v and 0xff).toByte()
            header[o + 1] = (v shr 8).toByte()
            header[o + 2] = (v shr 16).toByte()
            header[o + 3] = (v shr 24).toByte()
        }

        fun s(v: Int, o: Int) {
            header[o] = (v and 0xff).toByte()
            header[o + 1] = (v shr 8).toByte()
        }

        "RIFF".forEachIndexed { idx, c -> header[idx] = c.code.toByte() }
        i(36, 4)
        "WAVEfmt ".forEachIndexed { idx, c -> header[8 + idx] = c.code.toByte() }
        i(16, 16)
        s(1, 20)
        s(1, 22)
        i(SAMPLE_RATE, 24)
        i(byteRate, 28)
        s(2, 32)
        s(16, 34)
        "data".forEachIndexed { idx, c -> header[36 + idx] = c.code.toByte() }
        i(0, 40)

        out.write(header)
    }

    private fun fixWavHeader(file: File, dataSize: Int) {
        val raf = RandomAccessFile(file, "rw")
        val buf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)

        raf.seek(4)
        raf.write(buf.putInt(36 + dataSize).array())
        buf.clear()

        raf.seek(40)
        raf.write(buf.putInt(dataSize).array())
        raf.close()
    }
}
