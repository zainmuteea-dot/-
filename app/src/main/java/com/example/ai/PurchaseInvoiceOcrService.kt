package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import com.example.data.model.ParsedInvoiceOcrResult
import com.example.data.model.PurchaseInvoiceCalculator
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.ConnectException
import java.net.UnknownHostException
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Extracts structured purchase invoice items from printed or handwritten Arabic invoice photos.
 * Uses Firebase AI Logic (gemini-4-hydrogen LOW -> gemini-3.5-flash-lite MINIMAL failover) with
 * structured JSON responseSchema and EXIF-corrected bitmaps.
 */
class PurchaseInvoiceOcrService {

    private val responseSchema by lazy { buildResponseSchema() }
    private val systemInstructionContent by lazy { content { text(buildSystemInstruction()) } }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemInstructionContent,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = this@PurchaseInvoiceOcrService.responseSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW minimizes latency safely.
        createModel(modelName = PRIMARY_MODEL, level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = FALLBACK_MODEL, level = ThinkingLevel.MINIMAL)
    }

    suspend fun scanInvoice(
        context: Context,
        imageUri: Uri,
        defaultCategory: String
    ): Result<ParsedInvoiceOcrResult> = withContext(Dispatchers.IO) {
        val bitmap = prepareInvoiceBitmap(context, imageUri)
            ?: return@withContext Result.failure(
                IllegalStateException("تعذر قراءة صورة الفاتورة المختارة. جرّب اختيار صورة أخرى واضحة.")
            )
        try {
            val rawJson = executeWithFallback(bitmap)
            if (rawJson.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("لم يرجع محرك قراءة الفواتير بيانات نصية صالحة.")
                )
            }
            val parsed = PurchaseInvoiceCalculator.parseOcrJson(
                rawJson = rawJson,
                defaultCategory = defaultCategory
            )
            if (parsed.items.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("لم يتم العثور على أصناف واضحة في الصورة. تأكد من إضاءة الفاتورة أو أضف الأصناف يدويًا.")
                )
            }
            Result.success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Invoice OCR timed out", e)
            Result.failure(IllegalStateException("انتهت مهلة قراءة الفاتورة. تحقق من الإنترنت وحاول مجددًا."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Invoice OCR failed", e)
            Result.failure(IllegalStateException(mapOcrErrorMessage(e)))
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    private fun mapOcrErrorMessage(e: Exception): String {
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
                "رمز التحقق (App Check) غير مسجل في Firebase. افتح الإعدادات ← App Check Debug Token وانسخ الرمز، ثم أضفه في Firebase Console ← App Check ← Apps ← Manage debug tokens."
            } else {
                "رمز التحقق (App Check) غير صالح أو غير مفعّل. تحقق من إعدادات App Check في Firebase Console."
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
            return "قراءة الفاتورة بالذكاء الاصطناعي تحتاج اتصال بالإنترنت."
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
            return "تم تجاوز الحد اليومي المجاني لخدمة الذكاء الاصطناعي — تتجدد الحصة غداً تلقائياً."
        }

        if ("403" in raw || "permission_denied" in raw || "permission denied" in raw) {
            return "تعذر التحقق من صلاحية الوصول لخدمة قراءة الفواتير. تحقق من إعدادات Firebase Console."
        }

        return "تعذر قراءة صورة الفاتورة حالياً. تحقق من الإنترنت والمحاولة مرة أخرى."
    }

    private suspend fun executeWithFallback(bitmap: Bitmap): String {
        val userPrompt =
            "اقرأ كل سطر في فاتورة الشراء العربية (مطبوعة أو مكتوبة بخط اليد) بدقة كاملة. " +
                "استخرج كل صنف منفصلًا كما هو دون دمج: الاسم، الكمية، الوحدة (piece للحبة، dozen للدرزن، carton للكرتون)، " +
                "عدد الحبات في الكرتون إذا ظهر، سعر الوحدة، إجمالي السطر، الباركود إن وجد. " +
                "اقرأ اسم المورد وإجمالي الفاتورة النهائي المكتوب أسفل الفاتورة. " +
                "إذا كان أي رقم أو كلمة غير واضحة أو مشطوبة أو بخط يد غير مؤكد، ضع isUncertain = true واكتب السبب بالعربية في uncertainReason. " +
                "حوّل الأرقام العربية الهندية (٠١٢٣٤٥٦٧٨٩) إلى أرقام قياسية."

        val prompt = content {
            image(bitmap)
            text(userPrompt)
        }

        return runWithFallback(primaryModel, fallbackModel, prompt)
    }

    private suspend fun runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: Content
    ): String {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { streamJson(primary, prompt) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary OCR model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary OCR model hit transient failure; failing over to $FALLBACK_MODEL", e)
        }

        return withTimeout(FALLBACK_TIMEOUT_MS) { streamJson(fallback, prompt) }
    }

    private suspend fun streamJson(model: GenerativeModel, prompt: Content): String {
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
            }
        }
        return buffer.toString()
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

    private fun buildSystemInstruction(): String =
        "أنت محرك OCR متخصص في قراءة فواتير الشراء التجارية العربية (المطبوعة والمكتوبة بخط اليد) في اليمن. " +
            "أرجع JSON خام فقط مطابق للمخطط المحدد. " +
            "كل سطر في جدول الفاتورة يُرجع كعنصر مستقل في مصفوفة items بدون دمج أو اختصار. " +
            "لا تخمن الأرقام الغامضة دون الإشارة إليها: أي قراءة غير واضحة يجب تمييزها بـ isUncertain = true."

    private fun buildResponseSchema(): Schema {
        val itemSchema = Schema.obj(
            properties = mapOf(
                "name" to Schema.string(description = "Product name in Arabic or English"),
                "quantity" to Schema.double(description = "Purchased quantity as written"),
                "unit" to Schema.enumeration(
                    values = listOf("piece", "dozen", "carton"),
                    description = "Purchase unit: piece, dozen, or carton"
                ),
                "unitsPerPack" to Schema.integer(description = "Pieces per pack: 1 for piece, 12 for dozen, or carton count"),
                "unitPrice" to Schema.double(description = "Unit price written on invoice"),
                "lineTotal" to Schema.double(description = "Line total written on invoice"),
                "barcode" to Schema.string(description = "Barcode if visible, otherwise empty string"),
                "isUncertain" to Schema.boolean(description = "True if handwriting or numbers are unclear or ambiguous"),
                "uncertainReason" to Schema.string(description = "Short Arabic reason why reading is uncertain")
            ),
            optionalProperties = listOf("unitsPerPack", "barcode", "uncertainReason")
        )

        return Schema.obj(
            properties = mapOf(
                "supplierName" to Schema.string(description = "Supplier/store name if shown"),
                "invoiceTotal" to Schema.double(
                    description = "Grand total printed/written at bottom of invoice",
                    nullable = true
                ),
                "items" to Schema.array(
                    items = itemSchema,
                    description = "Extracted purchase invoice line items"
                )
            ),
            optionalProperties = listOf("invoiceTotal")
        )
    }

    private fun prepareInvoiceBitmap(context: Context, sourceUri: Uri): Bitmap? {
        val tempFile = File(context.cacheDir, "ocr_invoice_${UUID.randomUUID()}.tmp")
        return try {
            val input = if (sourceUri.scheme.equals("file", ignoreCase = true)) {
                FileInputStream(File(sourceUri.path.orEmpty()))
            } else {
                context.contentResolver.openInputStream(sourceUri) ?: return null
            }
            input.use { inStream ->
                FileOutputStream(tempFile).use { outStream ->
                    inStream.copyTo(outStream, bufferSize = 16 * 1024)
                    outStream.flush()
                }
            }
            if (!tempFile.exists() || tempFile.length() <= 0L) return null

            val decoded = decodeForOcr(tempFile) ?: return null
            if (decoded.hasAlpha() || decoded.config != Bitmap.Config.RGB_565) {
                val flattened = Bitmap.createBitmap(decoded.width, decoded.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(flattened)
                canvas.drawColor(Color.WHITE)
                canvas.drawBitmap(decoded, 0f, 0f, null)
                if (!decoded.isRecycled) decoded.recycle()
                flattened
            } else {
                decoded
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed preparing OCR bitmap", t)
            null
        } finally {
            runCatching { if (tempFile.exists()) tempFile.delete() }
        }
    }

    private fun decodeForOcr(rawFile: File): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val source = ImageDecoder.createSource(rawFile)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                    val maxSide = max(info.size.width, info.size.height)
                    if (maxSide > MAX_OCR_SIDE_PX && info.size.width > 0 && info.size.height > 0) {
                        val scale = MAX_OCR_SIDE_PX.toFloat() / maxSide.toFloat()
                        decoder.setTargetSize(
                            (info.size.width * scale).roundToInt().coerceAtLeast(1),
                            (info.size.height * scale).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
            }.getOrNull()?.let { return it }
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(rawFile.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_OCR_SIDE_PX * 2) {
            sample *= 2
        }
        val decoded = BitmapFactory.decodeFile(
            rawFile.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
        ) ?: return null
        val oriented = applyExifOrientation(rawFile, decoded)
        val maxSide = max(oriented.width, oriented.height)
        if (maxSide <= MAX_OCR_SIDE_PX) return oriented
        val scale = MAX_OCR_SIDE_PX.toFloat() / maxSide.toFloat()
        val scaled = Bitmap.createScaledBitmap(
            oriented,
            (oriented.width * scale).roundToInt().coerceAtLeast(1),
            (oriented.height * scale).roundToInt().coerceAtLeast(1),
            true
        )
        if (scaled !== oriented && !oriented.isRecycled) oriented.recycle()
        return scaled
    }

    private fun applyExifOrientation(rawFile: File, source: Bitmap): Bitmap {
        val orientation = runCatching {
            ExifInterface(rawFile.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            else -> return source
        }
        val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (rotated !== source && !source.isRecycled) source.recycle()
        return rotated
    }

    companion object {
        private const val TAG = "PurchaseInvoiceOcr"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val MAX_OCR_SIDE_PX = 1600
        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_ERROR_PHRASES = listOf(
            "unavailable", "overloaded", "high demand",
            "resource exhausted", "resource_exhausted",
            "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
