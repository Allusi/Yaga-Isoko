package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiChatTurn
import com.example.data.GeminiRestService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.UUID

private const val TAG = "YagaAiViewModel"

data class YagaAiMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val imageUri: String? = null,
    val tokenUsage: String? = null
)

sealed interface YagaAiUiState {
    data object Idle : YagaAiUiState
    data object Loading : YagaAiUiState
    data class Streaming(val partialText: String) : YagaAiUiState
    data class Success(val text: String) : YagaAiUiState
    data class Error(val message: String) : YagaAiUiState
}

class YagaAiViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val SYSTEM_PROMPT =
            "You are Yaga AI, the smart built-in assistant for Yaga Isoko Burundi. " +
                "You help users write and reply to messages, translate naturally between Kirundi, French, English, and Swahili, " +
                "craft compelling Isoko marketplace listings, suggest fair BIF prices and negotiation tips, " +
                "analyze product photos, and answer everyday questions clearly and concisely. " +
                "Keep responses helpful, structured, and direct."
    }

    private val aiService = GeminiRestService()
    private val conversationHistory = mutableListOf<AiChatTurn>()

    private var activeGenerationJob: Job? = null
    private var lastSubmittedPrompt: String = ""
    private var lastSubmittedImageUri: String? = null

    private val _messages = MutableStateFlow<List<YagaAiMessage>>(emptyList())
    val messages: StateFlow<List<YagaAiMessage>> = _messages.asStateFlow()

    private val _uiState = MutableStateFlow<YagaAiUiState>(YagaAiUiState.Idle)
    val uiState: StateFlow<YagaAiUiState> = _uiState.asStateFlow()

    fun sendMessage(prompt: String, imageUriString: String? = null) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty() && imageUriString.isNullOrBlank()) return
        if (_uiState.value is YagaAiUiState.Loading || _uiState.value is YagaAiUiState.Streaming) return

        val effectivePrompt = cleanPrompt.ifBlank { "Please analyze this image and tell me what you notice." }
        lastSubmittedPrompt = effectivePrompt
        lastSubmittedImageUri = imageUriString

        val userMsg = YagaAiMessage(
            isUser = true,
            text = effectivePrompt,
            imageUri = imageUriString
        )
        _messages.value = _messages.value + userMsg
        generateReply(effectivePrompt, imageUriString)
    }

    fun retryLastPrompt() {
        if (lastSubmittedPrompt.isBlank() && lastSubmittedImageUri.isNullOrBlank()) return
        if (_uiState.value is YagaAiUiState.Loading || _uiState.value is YagaAiUiState.Streaming) return
        generateReply(lastSubmittedPrompt, lastSubmittedImageUri)
    }

    fun cancelGeneration() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        if (_uiState.value is YagaAiUiState.Loading || _uiState.value is YagaAiUiState.Streaming) {
            val partial = (_uiState.value as? YagaAiUiState.Streaming)?.partialText?.trim().orEmpty()
            if (partial.isNotEmpty()) {
                conversationHistory.add(AiChatTurn(role = "user", text = lastSubmittedPrompt))
                conversationHistory.add(AiChatTurn(role = "assistant", text = partial))
                _messages.value = _messages.value + YagaAiMessage(
                    isUser = false,
                    text = partial
                )
            }
            _uiState.value = YagaAiUiState.Idle
        }
    }

    fun clearConversation() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        conversationHistory.clear()
        lastSubmittedPrompt = ""
        lastSubmittedImageUri = null
        _messages.value = emptyList()
        _uiState.value = YagaAiUiState.Idle
    }

    private fun generateReply(promptText: String, imageUriString: String?) {
        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            _uiState.value = YagaAiUiState.Loading
            val accumulatedText = StringBuilder()
            try {
                val attachedBitmap = if (!imageUriString.isNullOrBlank()) {
                    loadScaledBitmap(imageUriString)
                } else {
                    null
                }

                val historySnapshot = conversationHistory.toList()

                val completionResult = withTimeout(45_000L) {
                    aiService.streamChatCompletion(
                        systemPrompt = SYSTEM_PROMPT,
                        history = historySnapshot,
                        userPrompt = promptText,
                        attachedBitmap = attachedBitmap
                    ) { delta ->
                        accumulatedText.append(delta)
                        _uiState.value = YagaAiUiState.Streaming(accumulatedText.toString())
                    }
                }

                val finalReply = accumulatedText.toString().ifBlank { completionResult.text }.trim()
                if (finalReply.isNotEmpty()) {
                    conversationHistory.add(AiChatTurn(role = "user", text = promptText))
                    conversationHistory.add(AiChatTurn(role = "assistant", text = finalReply))
                    _messages.value = _messages.value + YagaAiMessage(
                        isUser = false,
                        text = finalReply,
                        tokenUsage = completionResult.formatUsageSummary()
                    )
                    _uiState.value = YagaAiUiState.Success(finalReply)
                } else {
                    _uiState.value = YagaAiUiState.Error("Yaga AI returned an empty response. Please try again.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Yaga AI generation timed out", e)
                val partial = accumulatedText.toString().trim()
                if (partial.isNotEmpty()) {
                    conversationHistory.add(AiChatTurn(role = "user", text = promptText))
                    conversationHistory.add(AiChatTurn(role = "assistant", text = partial))
                    _messages.value = _messages.value + YagaAiMessage(isUser = false, text = partial)
                }
                _uiState.value = YagaAiUiState.Error("Request timed out after 45 seconds. Check your connection and retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Yaga AI generation failed", e)
                val partial = accumulatedText.toString().trim()
                if (partial.isNotEmpty()) {
                    conversationHistory.add(AiChatTurn(role = "user", text = promptText))
                    conversationHistory.add(AiChatTurn(role = "assistant", text = partial))
                    _messages.value = _messages.value + YagaAiMessage(isUser = false, text = partial)
                    _uiState.value = YagaAiUiState.Success(partial)
                } else {
                    _uiState.value = YagaAiUiState.Error(
                        e.localizedMessage ?: "Unable to connect to Yaga AI right now."
                    )
                }
            }
        }
    }

    private suspend fun loadScaledBitmap(uriString: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val ctx = getApplication<Application>()
            val uri = Uri.parse(uriString)
            val rawBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(ctx.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                    decoder.isMutableRequired = false
                }
            } else {
                ctx.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            } ?: return@withContext null

            val maxDimension = 1280
            val width = rawBitmap.width
            val height = rawBitmap.height
            if (width <= maxDimension && height <= maxDimension) {
                rawBitmap
            } else {
                val scale = maxDimension.toFloat() / maxOf(width, height).toFloat()
                Bitmap.createScaledBitmap(
                    rawBitmap,
                    (width * scale).toInt().coerceAtLeast(1),
                    (height * scale).toInt().coerceAtLeast(1),
                    true
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode attached image for Yaga AI", e)
            null
        }
    }
}
