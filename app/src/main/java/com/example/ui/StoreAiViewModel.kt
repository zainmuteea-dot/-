package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.GeminiApiClient
import com.example.ai.GeminiApiException
import com.example.ai.GeminiChatTurn
import com.example.ui.util.FormatUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.net.SocketTimeoutException

private const val TAG = "StoreAiViewModel"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val PRIMARY_THINKING_LEVEL = "LOW"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val FALLBACK_THINKING_LEVEL = "MINIMAL"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AiChatMessage(
    val id: Long,
    val isUser: Boolean,
    val text: String
)

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class Streaming(val text: String) : AiUiState
    data class Success(val text: String) : AiUiState
    data class Error(val message: String) : AiUiState
}

class StoreAiViewModel : ViewModel() {

    private val geminiClient = GeminiApiClient()

    private val systemInstruction =
        "أنت المساعد الذكي لمتجر المصنعة في اليمن (متخصص في الأدوات المكتبية والإلكترونيات وألعاب الأطفال). " +
            "تعمل بعملة الريال اليمني (ر.ي). قدّم إجابات عملية، منظمة بنقاط قصيرة وواضحة باللغة العربية، " +
            "واعتمد على بيانات المخزون والمبيعات والديون المرفقة في السؤال عند توفرها دون اختلاق أرقام غير موجودة."

    private val _uiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val uiState: StateFlow<AiUiState> = _uiState.asStateFlow()

    private val _messages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val messages: StateFlow<List<AiChatMessage>> = _messages.asStateFlow()

    private val chatHistory = mutableListOf<GeminiChatTurn>()
    private var nextMessageId = 1L

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is SocketTimeoutException) return true
        if (e is GeminiApiException) {
            if (e.statusCode in listOf(400, 401, 403)) return false
            if (e.statusCode in listOf(429, 503, 504)) return true
            val lower = e.message.lowercase()
            return TRANSIENT_ERROR_PHRASES.any { phrase -> phrase in lower }
        }
        return false
    }

    private suspend fun streamWithFallback(groundedPrompt: String): String {
        val snapshotHistory = chatHistory.toList()
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                val accumulatedText = StringBuilder()
                geminiClient.streamChatReply(
                    modelName = PRIMARY_MODEL,
                    thinkingLevel = PRIMARY_THINKING_LEVEL,
                    systemInstruction = systemInstruction,
                    history = snapshotHistory,
                    userPrompt = groundedPrompt
                ).collect { delta ->
                    accumulatedText.append(delta)
                    _uiState.value = AiUiState.Streaming(accumulatedText.toString())
                }
                accumulatedText.toString()
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }

        _uiState.value = AiUiState.Loading
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            val accumulatedText = StringBuilder()
            geminiClient.streamChatReply(
                modelName = FALLBACK_MODEL,
                thinkingLevel = FALLBACK_THINKING_LEVEL,
                systemInstruction = systemInstruction,
                history = snapshotHistory,
                userPrompt = groundedPrompt
            ).collect { delta ->
                accumulatedText.append(delta)
                _uiState.value = AiUiState.Streaming(accumulatedText.toString())
            }
            accumulatedText.toString()
        }
    }

    fun sendMessage(userPrompt: String, storeState: StoreUiState) {
        val trimmed = userPrompt.trim()
        if (trimmed.isEmpty()) return
        if (_uiState.value is AiUiState.Loading || _uiState.value is AiUiState.Streaming) return

        val userMsg = AiChatMessage(
            id = nextMessageId++,
            isUser = true,
            text = trimmed
        )
        _messages.value = _messages.value + userMsg

        val groundedPrompt = buildGroundedPrompt(trimmed, storeState)

        viewModelScope.launch {
            _uiState.value = AiUiState.Loading
            try {
                val replyText = streamWithFallback(groundedPrompt)

                if (replyText.isNotBlank()) {
                    chatHistory.add(GeminiChatTurn(role = "user", text = groundedPrompt))
                    chatHistory.add(GeminiChatTurn(role = "model", text = replyText))
                    _messages.value = _messages.value + AiChatMessage(
                        id = nextMessageId++,
                        isUser = false,
                        text = replyText
                    )
                    _uiState.value = AiUiState.Success(replyText)
                } else {
                    _uiState.value = AiUiState.Error("أرجع النموذج رداً فارغاً، يرجى المحاولة مرة أخرى.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI generation timed out after fallback attempt", e)
                _uiState.value = AiUiState.Error("انتهت مهلة الاتصال بالنموذج. يرجى التحقق من الإنترنت والمحاولة مرة أخرى.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini API generation failed", e)
                _uiState.value = AiUiState.Error(
                    e.localizedMessage ?: "تعذر الاتصال بمساعد Gemini. تحقق من مفتاح GEMINI_API_KEY والإنترنت."
                )
            }
        }
    }

    fun clearConversation() {
        chatHistory.clear()
        _messages.value = emptyList()
        _uiState.value = AiUiState.Idle
    }

    fun dismissError() {
        if (_uiState.value is AiUiState.Error) {
            _uiState.value = AiUiState.Idle
        }
    }

    private fun buildGroundedPrompt(userQuestion: String, state: StoreUiState): String {
        val lowStockPreview = state.lowStockProducts
            .take(8)
            .joinToString("، ") { "${it.name} (${it.stockQuantity} قطعة)" }
            .ifBlank { "لا توجد نواقص حالياً" }

        val topProfitPreview = state.allProducts
            .sortedByDescending { it.totalExpectedProfit }
            .take(6)
            .joinToString("، ") {
                "${it.name}: جملة ${FormatUtils.formatNumber(it.wholesalePrice)} / تجزئة ${FormatUtils.formatNumber(it.retailPrice)} / ربح القطعة ${FormatUtils.formatNumber(it.unitProfit)}"
            }
            .ifBlank { "لا توجد أصناف مسجلة بعد" }

        val unpaidDebtsPreview = state.debts
            .filter { !it.isPaid }
            .take(6)
            .joinToString("، ") {
                "${it.customerName}: ${FormatUtils.formatCurrency(it.amount)} (سداد ${FormatUtils.formatDate(it.dueDateMillis)})"
            }
            .ifBlank { "لا توجد ديون غير مسددة" }

        return buildString {
            appendLine("[ملخص بيانات متجر المصنعة الحالية]")
            appendLine("- عدد الأصناف: ${state.totalProductsCount} | إجمالي القطع: ${state.totalUnitsInStock}")
            appendLine("- قيمة المخزون بسعر الجملة: ${FormatUtils.formatCurrency(state.totalStockValue)}")
            appendLine("- الربح المتوقع من المخزون: ${FormatUtils.formatCurrency(state.totalExpectedProfit)}")
            appendLine("- المبيعات المسجلة: ${state.totalSalesCount} عملية | الأرباح المحققة: ${FormatUtils.formatCurrency(state.totalRealizedProfit)}")
            appendLine("- النواقص (< 5 قطع): $lowStockPreview")
            appendLine("- أبرز الأصناف: $topProfitPreview")
            appendLine("- الديون المستحقة: ${FormatUtils.formatCurrency(state.totalUnpaidDebts)} (${state.unpaidDebtsCount} غير مسدد، ${state.overdueDebtsCount} متأخر) | تفاصيل: $unpaidDebtsPreview")
            appendLine()
            append("سؤال التاجر: ")
            append(userQuestion)
        }
    }
}
