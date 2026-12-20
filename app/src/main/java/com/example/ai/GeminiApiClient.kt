package com.example.ai

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class GeminiChatTurn(
    val role: String,
    val text: String
)

class GeminiApiException(
    val statusCode: Int,
    override val message: String
) : IOException(message)

class GeminiApiClient(
    private val apiKeyProvider: () -> String = { BuildConfig.GEMINI_API_KEY }
) {
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    fun streamChatReply(
        modelName: String,
        thinkingLevel: String,
        systemInstruction: String,
        history: List<GeminiChatTurn>,
        userPrompt: String
    ): Flow<String> = flow {
        val apiKey = apiKeyProvider().trim()
        validateApiKey(apiKey)

        val requestPayload = buildRequestJson(
            thinkingLevel = thinkingLevel,
            systemInstruction = systemInstruction,
            history = history,
            userPrompt = userPrompt
        )

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelName:streamGenerateContent?alt=sse"
        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .header("Accept", "text/event-stream")
            .post(requestPayload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val call = httpClient.newCall(request)
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val errorBody = response.body?.string().orEmpty()
                    val serverMessage = extractErrorMessage(errorBody)
                        ?: "خطأ من خادم Gemini (HTTP ${response.code})"
                    throw GeminiApiException(response.code, serverMessage)
                }

                val body = response.body
                    ?: throw GeminiApiException(response.code, "استجابة فارغة من خادم Gemini.")

                body.charStream().buffered().use { reader ->
                    val dataBuffer = StringBuilder()
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val line = reader.readLine() ?: break
                        when {
                            line.startsWith("data:") -> {
                                val content = line.removePrefix("data:").trim()
                                if (content.isNotEmpty() && content != "[DONE]") {
                                    dataBuffer.append(content)
                                }
                            }
                            line.isBlank() -> {
                                if (dataBuffer.isNotEmpty()) {
                                    val chunkText = extractTextDelta(dataBuffer.toString())
                                    dataBuffer.setLength(0)
                                    if (!chunkText.isNullOrEmpty()) {
                                        emit(chunkText)
                                    }
                                }
                            }
                        }
                    }
                    if (dataBuffer.isNotEmpty()) {
                        val chunkText = extractTextDelta(dataBuffer.toString())
                        if (!chunkText.isNullOrEmpty()) {
                            emit(chunkText)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            if (call.isExecuted() && !call.isCanceled()) {
                call.cancel()
            }
            throw e
        }
    }.flowOn(Dispatchers.IO)

    fun generateStructuredJsonWithImage(
        modelName: String,
        thinkingLevel: String,
        systemInstruction: String,
        userPrompt: String,
        imageBase64: String,
        mimeType: String,
        responseSchema: JSONObject,
        maxOutputTokens: Int = 8192
    ): String {
        val apiKey = apiKeyProvider().trim()
        validateApiKey(apiKey)

        val requestPayload = JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemInstruction))
                )
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put(
                            "parts",
                            JSONArray()
                                .put(
                                    JSONObject().put(
                                        "inlineData",
                                        JSONObject()
                                            .put("mimeType", mimeType)
                                            .put("data", imageBase64)
                                    )
                                )
                                .put(JSONObject().put("text", userPrompt))
                        )
                    }
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("responseMimeType", "application/json")
                    put("responseSchema", responseSchema)
                    put("maxOutputTokens", maxOutputTokens)
                    put("thinkingConfig", JSONObject().put("thinkingLevel", thinkingLevel))
                }
            )
        }.toString()

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent"
        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .post(requestPayload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val call = httpClient.newCall(request)
        call.execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val serverMessage = extractErrorMessage(rawBody)
                    ?: "خطأ من خادم Gemini (HTTP ${response.code})"
                throw GeminiApiException(response.code, serverMessage)
            }
            val text = extractTextDelta(rawBody)
            if (text.isNullOrBlank()) {
                throw GeminiApiException(502, "لم يرجع محرك قراءة الفواتير بيانات نصية صالحة.")
            }
            return text
        }
    }

    private fun validateApiKey(apiKey: String) {
        if (apiKey.isBlank() || apiKey == PLACEHOLDER_KEY) {
            throw GeminiApiException(
                statusCode = 400,
                message = "مفتاح GEMINI_API_KEY غير مضاف. أضفه في Secrets في AI Studio أو في GitHub Actions Secrets ثم أعد البناء."
            )
        }
        if (apiKey.startsWith("AQ.")) {
            throw GeminiApiException(
                statusCode = 400,
                message = "هذا توكن متصفح مؤقت (AQ...) ولا يعمل داخل التطبيق. أنشئ مفتاح API يبدأ بـ AIzaSy من Google AI Studio > API Keys."
            )
        }
    }

    private fun buildRequestJson(
        thinkingLevel: String,
        systemInstruction: String,
        history: List<GeminiChatTurn>,
        userPrompt: String
    ): String {
        val contentsArray = JSONArray()
        history.forEach { turn ->
            contentsArray.put(
                JSONObject().apply {
                    put("role", turn.role)
                    put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", turn.text))
                    )
                }
            )
        }
        contentsArray.put(
            JSONObject().apply {
                put("role", "user")
                put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", userPrompt))
                )
            }
        )

        val root = JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemInstruction))
                )
            )
            put("contents", contentsArray)
            put(
                "generationConfig",
                JSONObject().put(
                    "thinkingConfig",
                    JSONObject().put("thinkingLevel", thinkingLevel)
                )
            )
        }
        return root.toString()
    }

    private fun extractTextDelta(rawJson: String): String? {
        return try {
            val json = JSONObject(rawJson)
            val candidates = json.optJSONArray("candidates") ?: return null
            if (candidates.length() == 0) return null
            val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return null
            val parts = content.optJSONArray("parts") ?: return null
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                if (part.optBoolean("thought", false)) continue
                val text = part.optString("text", "")
                if (text.isNotEmpty()) {
                    sb.append(text)
                }
            }
            sb.toString().takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractErrorMessage(rawBody: String): String? {
        if (rawBody.isBlank()) return null
        return try {
            val json = JSONObject(rawBody)
            json.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val PLACEHOLDER_KEY = "GEMINI_API_KEY_DEFAULT_VALUE"
    }
}
