package com.example.data

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val TAG = "GeminiRestService"

data class AiChatTurn(
    val role: String,
    val text: String
)

data class AiCompletionResult(
    val text: String,
    val promptTokens: Int? = null,
    val completionTokens: Int? = null,
    val totalTokens: Int? = null
) {
    fun formatUsageSummary(): String? {
        val total = totalTokens ?: return null
        return if (promptTokens != null && completionTokens != null) {
            "$total tokens ($promptTokens in / $completionTokens out)"
        } else {
            "$total tokens"
        }
    }
}

class GeminiRestService {

    companion object {
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
        private const val DEFAULT_MODEL_ID = "gemini-3.8-flash"
        private const val SECONDARY_MODEL_ID = "gemini-3.5-flash-lite"
        private const val FALLBACK_MODEL_ID = "gemini-2.5-flash"
        private const val DEFAULT_KEY_PLACEHOLDER = "GEMINI_API_KEY_DEFAULT_VALUE"
        private const val MAX_FALLBACK_MODELS = 4
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    private var preferredModelId: String = DEFAULT_MODEL_ID

    private fun resolveApiKey(): String {
        val cleaned = try {
            BuildConfig.GEMINI_API_KEY.trim()
        } catch (_: Throwable) {
            ""
        }.trim('"', '\'', ' ')

        if (cleaned.isBlank() || cleaned == DEFAULT_KEY_PLACEHOLDER) {
            throw IllegalStateException(
                "Gemini API key is missing. Add GEMINI_API_KEY in the AI Studio Secrets panel and rebuild."
            )
        }
        return cleaned
    }

    suspend fun streamChatCompletion(
        systemPrompt: String,
        history: List<AiChatTurn>,
        userPrompt: String,
        attachedBitmap: Bitmap?,
        onDelta: (String) -> Unit
    ): AiCompletionResult = withContext(Dispatchers.IO) {
        val apiKey = resolveApiKey()
        val imageBase64 = attachedBitmap?.let { bitmapToBase64(it) }

        val candidates = linkedSetOf(
            preferredModelId,
            DEFAULT_MODEL_ID,
            SECONDARY_MODEL_ID,
            FALLBACK_MODEL_ID
        ).toMutableList()

        var lastError: Exception? = null
        var discoveredExtra = false

        var index = 0
        while (index < candidates.size && index < MAX_FALLBACK_MODELS) {
            val modelId = candidates[index]
            index++
            try {
                val streamed = executeWithThinkingFallback(
                    apiKey = apiKey,
                    modelId = modelId,
                    streaming = true,
                    systemPrompt = systemPrompt,
                    history = history,
                    userPrompt = userPrompt,
                    imageBase64 = imageBase64,
                    onDelta = onDelta
                )
                if (streamed.text.isNotBlank()) {
                    preferredModelId = modelId
                    return@withContext streamed
                }
                Log.w(TAG, "Streaming on $modelId returned empty visible text; trying unary generateContent.")
                val unary = executeWithThinkingFallback(
                    apiKey = apiKey,
                    modelId = modelId,
                    streaming = false,
                    systemPrompt = systemPrompt,
                    history = history,
                    userPrompt = userPrompt,
                    imageBase64 = imageBase64,
                    onDelta = {}
                )
                if (unary.text.isNotBlank()) {
                    preferredModelId = modelId
                    onDelta(unary.text)
                    return@withContext unary
                }
                lastError = IOException("Model $modelId returned an empty response.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: GeminiNonRetryableException) {
                throw e
            } catch (e: GeminiModelNotFoundException) {
                Log.w(TAG, "Model $modelId unavailable on Gemini API: ${e.message}")
                lastError = e
                if (!discoveredExtra) {
                    discoveredExtra = true
                    fetchAvailableGeminiModels(apiKey).forEach { discovered ->
                        if (candidates.size < MAX_FALLBACK_MODELS && !candidates.contains(discovered)) {
                            candidates.add(discovered)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Streaming failed on $modelId (${e.message}), trying unary generateContent.")
                lastError = e
                try {
                    val unary = executeWithThinkingFallback(
                        apiKey = apiKey,
                        modelId = modelId,
                        streaming = false,
                        systemPrompt = systemPrompt,
                        history = history,
                        userPrompt = userPrompt,
                        imageBase64 = imageBase64,
                        onDelta = {}
                    )
                    if (unary.text.isNotBlank()) {
                        preferredModelId = modelId
                        onDelta(unary.text)
                        return@withContext unary
                    }
                    lastError = IOException("Model $modelId returned an empty response.")
                } catch (ce: CancellationException) {
                    throw ce
                } catch (ae: GeminiNonRetryableException) {
                    throw ae
                } catch (ue: GeminiModelNotFoundException) {
                    lastError = ue
                    if (!discoveredExtra) {
                        discoveredExtra = true
                        fetchAvailableGeminiModels(apiKey).forEach { discovered ->
                            if (candidates.size < MAX_FALLBACK_MODELS && !candidates.contains(discovered)) {
                                candidates.add(discovered)
                            }
                        }
                    }
                } catch (ue: Exception) {
                    lastError = ue
                }
            }
        }

        throw lastError ?: IOException("Unable to generate a response from Gemini API.")
    }

    private suspend fun executeWithThinkingFallback(
        apiKey: String,
        modelId: String,
        streaming: Boolean,
        systemPrompt: String,
        history: List<AiChatTurn>,
        userPrompt: String,
        imageBase64: String?,
        onDelta: (String) -> Unit
    ): AiCompletionResult {
        return try {
            if (streaming) {
                executeStreamRequest(
                    apiKey = apiKey,
                    modelId = modelId,
                    includeThinkingConfig = true,
                    systemPrompt = systemPrompt,
                    history = history,
                    userPrompt = userPrompt,
                    imageBase64 = imageBase64,
                    onDelta = onDelta
                )
            } else {
                executeUnaryRequest(
                    apiKey = apiKey,
                    modelId = modelId,
                    includeThinkingConfig = true,
                    systemPrompt = systemPrompt,
                    history = history,
                    userPrompt = userPrompt,
                    imageBase64 = imageBase64
                )
            }
        } catch (e: GeminiConfigException) {
            Log.w(TAG, "Retrying $modelId without thinkingConfig: ${e.message}")
            if (streaming) {
                executeStreamRequest(
                    apiKey = apiKey,
                    modelId = modelId,
                    includeThinkingConfig = false,
                    systemPrompt = systemPrompt,
                    history = history,
                    userPrompt = userPrompt,
                    imageBase64 = imageBase64,
                    onDelta = onDelta
                )
            } else {
                executeUnaryRequest(
                    apiKey = apiKey,
                    modelId = modelId,
                    includeThinkingConfig = false,
                    systemPrompt = systemPrompt,
                    history = history,
                    userPrompt = userPrompt,
                    imageBase64 = imageBase64
                )
            }
        }
    }

    private suspend fun executeStreamRequest(
        apiKey: String,
        modelId: String,
        includeThinkingConfig: Boolean,
        systemPrompt: String,
        history: List<AiChatTurn>,
        userPrompt: String,
        imageBase64: String?,
        onDelta: (String) -> Unit
    ): AiCompletionResult = withContext(Dispatchers.IO) {
        val cleanModel = modelId.removePrefix("models/")
        val payload = buildRequestPayload(
            modelId = cleanModel,
            includeThinkingConfig = includeThinkingConfig,
            systemPrompt = systemPrompt,
            history = history,
            userPrompt = userPrompt,
            imageBase64 = imageBase64
        )
        val url = "$BASE_URL/models/$cleanModel:streamGenerateContent?alt=sse"

        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "text/event-stream")
            .build()

        val call = client.newCall(request)
        val completionHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }

        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    throw mapHttpError(response.code, response.body?.string().orEmpty())
                }

                val body = response.body ?: throw IOException("Gemini returned an empty response body.")
                val accumulated = StringBuilder()
                var promptTokens: Int? = null
                var completionTokens: Int? = null
                var totalTokens: Int? = null
                var lastFinishReason: String? = null
                var blockReason: String? = null

                val source = body.source()
                while (currentCoroutineContext().isActive) {
                    val line = source.readUtf8Line() ?: break
                    val trimmed = line.trim()
                    if (trimmed.isEmpty() || trimmed.startsWith(":")) continue
                    if (!trimmed.startsWith("data:")) continue

                    val dataPayload = trimmed.removePrefix("data:").trim()
                    if (dataPayload == "[DONE]") break

                    val chunkJson = try {
                        JSONObject(dataPayload)
                    } catch (_: Exception) {
                        continue
                    }

                    val errorObj = chunkJson.optJSONObject("error")
                    if (errorObj != null) {
                        throw IOException(errorObj.optString("message").ifBlank { "Gemini stream error." })
                    }

                    chunkJson.optJSONObject("promptFeedback")
                        ?.optString("blockReason")
                        ?.takeIf { it.isNotBlank() }
                        ?.let { blockReason = it }

                    chunkJson.optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optString("finishReason")
                        ?.takeIf { it.isNotBlank() }
                        ?.let { lastFinishReason = it }

                    chunkJson.optJSONObject("usageMetadata")?.let { usage ->
                        if (usage.has("promptTokenCount")) promptTokens = usage.optInt("promptTokenCount")
                        if (usage.has("candidatesTokenCount")) completionTokens = usage.optInt("candidatesTokenCount")
                        if (usage.has("totalTokenCount")) totalTokens = usage.optInt("totalTokenCount")
                    }

                    val deltaText = extractVisibleText(chunkJson)
                    if (deltaText.isNotEmpty()) {
                        accumulated.append(deltaText)
                        onDelta(deltaText)
                    }
                }

                val finalText = accumulated.toString()
                if (finalText.isBlank()) {
                    throwIfBlockedOrFiltered(blockReason, lastFinishReason)
                }

                val result = AiCompletionResult(
                    text = finalText,
                    promptTokens = promptTokens,
                    completionTokens = completionTokens,
                    totalTokens = totalTokens
                )
                result.formatUsageSummary()?.let { Log.i(TAG, "Gemini usage ($cleanModel): $it") }
                return@withContext result
            }
        } finally {
            completionHandle?.dispose()
        }
    }

    private suspend fun executeUnaryRequest(
        apiKey: String,
        modelId: String,
        includeThinkingConfig: Boolean,
        systemPrompt: String,
        history: List<AiChatTurn>,
        userPrompt: String,
        imageBase64: String?
    ): AiCompletionResult = withContext(Dispatchers.IO) {
        val cleanModel = modelId.removePrefix("models/")
        val payload = buildRequestPayload(
            modelId = cleanModel,
            includeThinkingConfig = includeThinkingConfig,
            systemPrompt = systemPrompt,
            history = history,
            userPrompt = userPrompt,
            imageBase64 = imageBase64
        )
        val url = "$BASE_URL/models/$cleanModel:generateContent"

        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "application/json")
            .build()

        val call = client.newCall(request)
        val completionHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }

        try {
            call.execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw mapHttpError(response.code, rawBody)
                }

                val json = JSONObject(rawBody)
                val errorObj = json.optJSONObject("error")
                if (errorObj != null) {
                    throw IOException(errorObj.optString("message").ifBlank { "Gemini API error." })
                }

                val usage = json.optJSONObject("usageMetadata")
                val promptTokens = if (usage?.has("promptTokenCount") == true) usage.optInt("promptTokenCount") else null
                val completionTokens = if (usage?.has("candidatesTokenCount") == true) usage.optInt("candidatesTokenCount") else null
                val totalTokens = if (usage?.has("totalTokenCount") == true) usage.optInt("totalTokenCount") else null

                val text = extractVisibleText(json)
                if (text.isBlank()) {
                    val blockReason = json.optJSONObject("promptFeedback")?.optString("blockReason")?.takeIf { it.isNotBlank() }
                    val finishReason = json.optJSONArray("candidates")?.optJSONObject(0)?.optString("finishReason")?.takeIf { it.isNotBlank() }
                    throwIfBlockedOrFiltered(blockReason, finishReason)
                }

                val result = AiCompletionResult(
                    text = text,
                    promptTokens = promptTokens,
                    completionTokens = completionTokens,
                    totalTokens = totalTokens
                )
                result.formatUsageSummary()?.let { Log.i(TAG, "Gemini usage ($cleanModel): $it") }
                return@withContext result
            }
        } finally {
            completionHandle?.dispose()
        }
    }

    private suspend fun fetchAvailableGeminiModels(apiKey: String): List<String> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$BASE_URL/models")
            .get()
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Accept", "application/json")
            .build()

        val call = client.newCall(request)
        val completionHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val raw = response.body?.string().orEmpty()
                if (raw.isBlank()) return@withContext emptyList()
                val modelsArray = JSONObject(raw).optJSONArray("models") ?: return@withContext emptyList()
                val usable = mutableListOf<String>()
                for (i in 0 until modelsArray.length()) {
                    val m = modelsArray.optJSONObject(i) ?: continue
                    val name = m.optString("name").removePrefix("models/").trim()
                    if (name.isEmpty()) continue
                    val methods = m.optJSONArray("supportedGenerationMethods") ?: continue
                    val supportsGenerate = (0 until methods.length()).any {
                        methods.optString(it) == "generateContent"
                    }
                    val lower = name.lowercase()
                    val isExcluded = lower.contains("image") ||
                        lower.contains("tts") ||
                        lower.contains("embedding") ||
                        lower.contains("live") ||
                        lower.contains("robotics") ||
                        lower.contains("research") ||
                        lower.contains("computer-use") ||
                        lower.contains("aqa") ||
                        lower.contains("thinking")
                    if (supportsGenerate && lower.contains("gemini") && !isExcluded) {
                        usable.add(name)
                    }
                }
                usable.sortedWith(
                    compareByDescending<String> { it.contains("flash-lite", ignoreCase = true) || it.contains("flash", ignoreCase = true) }
                        .thenByDescending { !it.contains("pro", ignoreCase = true) }
                        .thenByDescending { it }
                ).take(3)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed to list Gemini models: ${e.message}")
            emptyList()
        } finally {
            completionHandle?.dispose()
        }
    }

    private fun buildRequestPayload(
        modelId: String,
        includeThinkingConfig: Boolean,
        systemPrompt: String,
        history: List<AiChatTurn>,
        userPrompt: String,
        imageBase64: String?
    ): JSONObject {
        val contentsArray = JSONArray().apply {
            history.forEach { turn ->
                val geminiRole = if (turn.role == "user") "user" else "model"
                put(
                    JSONObject().apply {
                        put("role", geminiRole)
                        put(
                            "parts",
                            JSONArray().apply {
                                put(JSONObject().apply { put("text", turn.text) })
                            }
                        )
                    }
                )
            }

            put(
                JSONObject().apply {
                    put("role", "user")
                    put(
                        "parts",
                        JSONArray().apply {
                            if (imageBase64 != null) {
                                put(
                                    JSONObject().apply {
                                        put(
                                            "inline_data",
                                            JSONObject().apply {
                                                put("mime_type", "image/jpeg")
                                                put("data", imageBase64)
                                            }
                                        )
                                    }
                                )
                            }
                            put(JSONObject().apply { put("text", userPrompt) })
                        }
                    )
                }
            )
        }

        val generationConfig = JSONObject().apply {
            put("temperature", 0.7)
            put("maxOutputTokens", 1024)
            if (includeThinkingConfig) {
                val lowerModel = modelId.lowercase()
                val thinkingConfig = JSONObject()
                if (lowerModel.startsWith("gemini-3")) {
                    thinkingConfig.put("thinkingLevel", "MINIMAL")
                } else {
                    thinkingConfig.put("thinkingBudget", 0)
                }
                put("thinkingConfig", thinkingConfig)
            }
        }

        return JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().apply {
                    put(
                        "parts",
                        JSONArray().apply {
                            put(JSONObject().apply { put("text", systemPrompt) })
                        }
                    )
                }
            )
            put("contents", contentsArray)
            put("generationConfig", generationConfig)
        }
    }

    private fun extractVisibleText(json: JSONObject): String {
        val candidates = json.optJSONArray("candidates") ?: return ""
        val first = candidates.optJSONObject(0) ?: return ""
        val content = first.optJSONObject("content") ?: return ""
        val parts = content.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            // Skip internal reasoning/thought chunks so only user-facing response text appears.
            if (part.optBoolean("thought", false)) continue
            val text = part.optString("text")
            if (text.isNotEmpty()) sb.append(text)
        }
        return sb.toString()
    }

    private fun throwIfBlockedOrFiltered(blockReason: String?, finishReason: String?) {
        if (!blockReason.isNullOrBlank()) {
            throw GeminiNonRetryableException(
                "Prompt was filtered by Gemini ($blockReason). Try rephrasing your message."
            )
        }
        when (finishReason) {
            "SAFETY", "RECITATION", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII" -> {
                throw GeminiNonRetryableException(
                    "Response was filtered by Gemini safety policy ($finishReason). Try rephrasing."
                )
            }
            "MAX_TOKENS" -> {
                throw IOException("Gemini hit its output token limit before generating visible text.")
            }
        }
    }

    private fun mapHttpError(code: Int, rawBody: String): Exception {
        val parsedMessage = parseErrorMessage(rawBody).ifBlank {
            "Gemini API request failed with HTTP $code"
        }
        if (code == 401 || code == 403 || parsedMessage.contains("API key", ignoreCase = true)) {
            return GeminiNonRetryableException(
                "Gemini API key error ($code): $parsedMessage. Check GEMINI_API_KEY in the AI Studio Secrets panel."
            )
        }
        if (code == 429) {
            return GeminiNonRetryableException(
                "Gemini rate limit or quota exceeded (429): $parsedMessage"
            )
        }
        if (code == 400 && (
                parsedMessage.contains("thinking", ignoreCase = true) ||
                    parsedMessage.contains("generationConfig", ignoreCase = true)
                )
        ) {
            return GeminiConfigException(parsedMessage)
        }
        if (code == 404 || parsedMessage.contains("not found", ignoreCase = true)) {
            return GeminiModelNotFoundException(parsedMessage)
        }
        return IOException(parsedMessage)
    }

    private fun parseErrorMessage(raw: String): String {
        if (raw.isBlank()) return ""
        return try {
            val json = JSONObject(raw)
            json.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: json.optString("message").takeIf { it.isNotBlank() }
                ?: raw.take(240)
        } catch (_: Exception) {
            raw.take(240)
        }
    }

    private fun bitmapToBase64(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private class GeminiNonRetryableException(message: String) : IOException(message)
    private class GeminiModelNotFoundException(message: String) : IOException(message)
    private class GeminiConfigException(message: String) : IOException(message)
}
