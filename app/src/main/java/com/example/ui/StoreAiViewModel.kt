package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.ui.util.FormatUtils
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.net.ConnectException
import java.net.UnknownHostException

private const val TAG = "StoreAiViewModel"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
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

    private val managerSystemInstructionText =
        "أنت المساعد الذكي لمتجر المصنعة في اليمن (متخصص في الأدوات المكتبية والإلكترونيات وألعاب الأطفال). " +
            "تعمل بعملة الريال اليمني (ر.ي). قدّم إجابات عملية، منظمة بنقاط قصيرة وواضحة باللغة العربية، " +
            "واعتمد على بيانات المخزون والمبيعات والديون المرفقة في السؤال عند توفرها دون اختلاق أرقام غير موجودة."

    private val cashierSystemInstructionText =
        "أنت المساعد الذكي لكاشير متجر المصنعة في اليمن (متخصص في الأدوات المكتبية والإلكترونيات وألعاب الأطفال). " +
            "تعمل بعملة الريال اليمني (ر.ي). ساعد الكاشير في معرفة أسعار البيع بالتجزئة، توفر الأصناف والنواقص، " +
            "متابعة ديون العملاء، واقتراح بدائل وحزم بيعية لزيادة المبيعات بإجابات عربية قصيرة وعملية. " +
            "لا تخترع أرقاماً غير موجودة، ولا تذكر أو تناقش أسعار التكلفة/الجملة أو الأرباح أو بيانات الموردين لأنها خاصة بالإدارة فقط."

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: String
    ): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(systemInstruction) },
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val managerPrimaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW minimizes latency safely.
        createModel(PRIMARY_MODEL, ThinkingLevel.LOW, managerSystemInstructionText)
    }

    private val managerFallbackModel by lazy {
        createModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, managerSystemInstructionText)
    }

    private val cashierPrimaryModel by lazy {
        createModel(PRIMARY_MODEL, ThinkingLevel.LOW, cashierSystemInstructionText)
    }

    private val cashierFallbackModel by lazy {
        createModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, cashierSystemInstructionText)
    }

    private fun modelsForRole(canViewProfits: Boolean): Pair<GenerativeModel, GenerativeModel> =
        if (canViewProfits) {
            managerPrimaryModel to managerFallbackModel
        } else {
            cashierPrimaryModel to cashierFallbackModel
        }

    private val _uiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val uiState: StateFlow<AiUiState> = _uiState.asStateFlow()

    private val _messages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val messages: StateFlow<List<AiChatMessage>> = _messages.asStateFlow()

    private val chatHistory = mutableListOf<Content>()
    private var nextMessageId = 1L
    private var lastCanViewProfits: Boolean? = null
    private var lastUserId: String? = null

    fun syncSession(userId: String, canViewProfits: Boolean) {
        val roleChanged = lastCanViewProfits != null && lastCanViewProfits != canViewProfits
        val userChanged = lastUserId != null && lastUserId != userId
        if (roleChanged || userChanged) {
            clearConversation()
        }
        lastUserId = userId
        lastCanViewProfits = canViewProfits
    }

    fun syncRole(canViewProfits: Boolean) {
        if (lastCanViewProfits != null && lastCanViewProfits != canViewProfits) {
            clearConversation()
        }
        lastCanViewProfits = canViewProfits
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        canViewProfits: Boolean,
        block: suspend (GenerativeModel) -> T
    ): T {
        val (primary, fallback) = modelsForRole(canViewProfits)
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }

        _uiState.value = AiUiState.Loading
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    internal fun mapAiErrorMessage(e: Exception): String {
        val raw = listOfNotNull(
            e.message,
            e.cause?.message,
            e.localizedMessage
        ).joinToString(" ").lowercase()

        val isAppCheckFailure =
            "app check" in raw ||
                "appcheck" in raw ||
                "token is invalid" in raw ||
                ("403" in raw && ("token" in raw || "firebase" in raw))

        if (isAppCheckFailure) {
            return if (BuildConfig.DEBUG) {
                "رمز التحقق (App Check) غير مسجل في Firebase. افتح الإعدادات ← App Check Debug Token وانسخ الرمز، ثم أضفه في Firebase Console ← App Check ← Apps ← Manage debug tokens وأعد المحاولة."
            } else {
                "رمز التحقق (App Check) غير صالح أو غير مفعّل لهذا التطبيق. يرجى التحقق من إعدادات App Check في Firebase Console ثم المحاولة مرة أخرى."
            }
        }

        val isNetworkFailure =
            e is UnknownHostException ||
                e is ConnectException ||
                "unknown host" in raw ||
                "unable to resolve host" in raw ||
                "no address associated" in raw ||
                "network is unreachable" in raw ||
                "failed to connect" in raw ||
                "no internet" in raw

        if (isNetworkFailure) {
            return "المساعد يحتاج اتصال بالإنترنت"
        }

        val isQuotaFailure =
            e is QuotaExceededException ||
                "resource_exhausted" in raw ||
                "resource exhausted" in raw ||
                "quota" in raw ||
                "rate limit" in raw ||
                "too many requests" in raw ||
                "429" in raw

        if (isQuotaFailure) {
            return "تم تجاوز الحد اليومي المجاني للمساعد الذكي — تتجدد الحصة غداً تلقائياً (البيانات المحلية محفوظة كما هي)."
        }

        if ("403" in raw || "permission_denied" in raw || "permission denied" in raw) {
            return "تعذر التحقق من صلاحية الوصول للمساعد الذكي. تحقق من إعدادات App Check وFirebase AI Logic في Firebase Console."
        }

        return "تعذر الاتصال بالمساعد الذكي حالياً. يرجى التحقق من الإنترنت والمحاولة مرة أخرى."
    }

    fun sendMessage(
        userPrompt: String,
        storeState: StoreUiState,
        isNetworkAvailable: Boolean = true,
        canViewProfits: Boolean = true
    ) {
        val trimmed = userPrompt.trim()
        if (trimmed.isEmpty()) return
        if (_uiState.value is AiUiState.Loading || _uiState.value is AiUiState.Streaming) return

        syncRole(canViewProfits)

        if (!isNetworkAvailable) {
            _uiState.value = AiUiState.Error("المساعد يحتاج اتصال بالإنترنت")
            return
        }

        val userMsg = AiChatMessage(
            id = nextMessageId++,
            isUser = true,
            text = trimmed
        )
        _messages.value = _messages.value + userMsg

        val groundedPrompt = buildGroundedPrompt(trimmed, storeState, canViewProfits)
        val snapshotHistory = chatHistory.toList()

        viewModelScope.launch {
            _uiState.value = AiUiState.Loading
            try {
                val replyText = runWithFallback(canViewProfits = canViewProfits) { model ->
                    val chat = model.startChat(history = snapshotHistory)
                    val accumulatedText = StringBuilder()
                    chat.sendMessageStream(groundedPrompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            accumulatedText.append(delta)
                            _uiState.value = AiUiState.Streaming(accumulatedText.toString())
                        }
                    }
                    accumulatedText.toString()
                }

                if (replyText.isNotBlank()) {
                    chatHistory.add(content("user") { text(groundedPrompt) })
                    chatHistory.add(content("model") { text(replyText) })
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
                Log.e(TAG, "Firebase AI generation failed", e)
                _uiState.value = AiUiState.Error(mapAiErrorMessage(e))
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

    internal fun buildGroundedPrompt(
        userQuestion: String,
        state: StoreUiState,
        canViewProfits: Boolean
    ): String {
        val lowStockPreview = state.lowStockProducts
            .take(8)
            .joinToString("، ") { "${it.name} (${it.stockQuantity} قطعة)" }
            .ifBlank { "لا توجد نواقص حالياً" }

        val unpaidDebtsPreview = state.debts
            .filter { !it.isPaid }
            .take(6)
            .joinToString("، ") {
                "${it.customerName}: ${FormatUtils.formatCurrency(it.amount)} (سداد ${FormatUtils.formatDate(it.dueDateMillis)})"
            }
            .ifBlank { "لا توجد ديون غير مسددة" }

        return if (canViewProfits) {
            val topProfitPreview = state.allProducts
                .sortedByDescending { it.totalExpectedProfit }
                .take(6)
                .joinToString("، ") {
                    "${it.name}: جملة ${FormatUtils.formatNumber(it.wholesalePrice)} / تجزئة ${FormatUtils.formatNumber(it.retailPrice)} / ربح القطعة ${FormatUtils.formatNumber(it.unitProfit)}"
                }
                .ifBlank { "لا توجد أصناف مسجلة بعد" }

            buildString {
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
        } else {
            val retailProductsPreview = state.allProducts
                .take(12)
                .joinToString("، ") {
                    "${it.name}: سعر البيع ${FormatUtils.formatNumber(it.retailPrice)} ر.ي (المتوفر: ${it.stockQuantity} ${it.unit})"
                }
                .ifBlank { "لا توجد أصناف مسجلة بعد" }

            buildString {
                appendLine("[ملخص بيانات الكاشير - أسعار البيع والتوفر والديون فقط بدون أي تكاليف أو أرباح]")
                appendLine("- عدد الأصناف: ${state.totalProductsCount} | إجمالي القطع: ${state.totalUnitsInStock}")
                appendLine("- النواقص (< 5 قطع): $lowStockPreview")
                appendLine("- عينة أسعار البيع بالتجزئة: $retailProductsPreview")
                appendLine("- ديون العملاء غير المسددة: ${FormatUtils.formatCurrency(state.totalUnpaidDebts)} (${state.unpaidDebtsCount} غير مسدد، ${state.overdueDebtsCount} متأخر) | تفاصيل: $unpaidDebtsPreview")
                appendLine()
                append("سؤال الكاشير: ")
                append(userQuestion)
            }
        }
    }
}
