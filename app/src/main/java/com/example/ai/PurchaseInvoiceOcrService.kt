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
import android.util.Base64
import android.util.Log
import com.example.data.model.ParsedInvoiceOcrResult
import com.example.data.model.PurchaseInvoiceCalculator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.SocketTimeoutException
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Extracts structured purchase invoice items from printed or handwritten Arabic invoice photos.
 * Uses the project's existing GeminiApiClient (BuildConfig.GEMINI_API_KEY) with high-res EXIF-corrected
 * JPEG payloads and automatic transient failover (gemini-4-hydrogen LOW -> gemini-3.5-flash-lite MINIMAL).
 */
class PurchaseInvoiceOcrService(
    private val geminiClient: GeminiApiClient = GeminiApiClient()
) {
    suspend fun scanInvoice(
        context: Context,
        imageUri: Uri,
        defaultCategory: String
    ): Result<ParsedInvoiceOcrResult> = withContext(Dispatchers.IO) {
        try {
            val jpegBytes = prepareHighResInvoiceJpeg(context, imageUri)
                ?: return@withContext Result.failure(
                    IllegalStateException("تعذر قراءة صورة الفاتورة المختارة. جرّب اختيار صورة أخرى واضحة.")
                )
            val base64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
            val rawJson = executeWithFallback(base64)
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
            Result.failure(
                IllegalStateException(
                    e.localizedMessage ?: "تعذر قراءة صورة الفاتورة حاليًا."
                )
            )
        }
    }

    private suspend fun executeWithFallback(imageBase64: String): String {
        val schema = buildResponseSchema()
        val systemInstruction = buildSystemInstruction()
        val userPrompt =
            "اقرأ كل سطر في فاتورة الشراء العربية (مطبوعة أو مكتوبة بخط اليد) بدقة كاملة. " +
                "استخرج كل صنف منفصلًا كما هو دون دمج: الاسم، الكمية، الوحدة (piece للحبة، dozen للدرزن، carton للكرتون)، " +
                "عدد الحبات في الكرتون إذا ظهر، سعر الوحدة، إجمالي السطر، الباركود إن وجد. " +
                "اقرأ اسم المورد وإجمالي الفاتورة النهائي المكتوب أسفل الفاتورة. " +
                "إذا كان أي رقم أو كلمة غير واضحة أو مشطوبة أو بخط يد غير مؤكد، ضع isUncertain = true واكتب السبب بالعربية في uncertainReason. " +
                "حوّل الأرقام العربية الهندية (٠١٢٣٤٥٦٧٨٩) إلى أرقام قياسية."

        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                geminiClient.generateStructuredJsonWithImage(
                    modelName = PRIMARY_MODEL,
                    thinkingLevel = PRIMARY_THINKING_LEVEL,
                    systemInstruction = systemInstruction,
                    userPrompt = userPrompt,
                    imageBase64 = imageBase64,
                    mimeType = "image/jpeg",
                    responseSchema = schema,
                    maxOutputTokens = 8192
                )
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary OCR model timed out; failing over to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary OCR model hit transient failure; failing over to $FALLBACK_MODEL", e)
        }

        return withTimeout(FALLBACK_TIMEOUT_MS) {
            geminiClient.generateStructuredJsonWithImage(
                modelName = FALLBACK_MODEL,
                thinkingLevel = FALLBACK_THINKING_LEVEL,
                systemInstruction = systemInstruction,
                userPrompt = userPrompt,
                imageBase64 = imageBase64,
                mimeType = "image/jpeg",
                responseSchema = schema,
                maxOutputTokens = 8192
            )
        }
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is SocketTimeoutException) return true
        if (e is GeminiApiException) {
            if (e.statusCode in listOf(400, 401, 403)) return false
            if (e.statusCode in listOf(429, 503, 504)) return true
            val lower = e.message.lowercase()
            return TRANSIENT_ERROR_PHRASES.any { it in lower }
        }
        return false
    }

    private fun buildSystemInstruction(): String =
        "أنت محرك OCR متخصص في قراءة فواتير الشراء التجارية العربية (المطبوعة والمكتوبة بخط اليد) في اليمن. " +
            "أرجع JSON خام فقط مطابق للمخطط المحدد. " +
            "كل سطر في جدول الفاتورة يُرجع كعنصر مستقل في مصفوفة items بدون دمج أو اختصار. " +
            "لا تخمن الأرقام الغامضة دون الإشارة إليها: أي قراءة غير واضحة يجب تمييزها بـ isUncertain = true."

    private fun buildResponseSchema(): JSONObject {
        val itemProps = JSONObject()
            .put("name", JSONObject().put("type", "STRING").put("description", "Product name in Arabic or English"))
            .put("quantity", JSONObject().put("type", "NUMBER").put("description", "Purchased quantity as written"))
            .put(
                "unit",
                JSONObject()
                    .put("type", "STRING")
                    .put("enum", JSONArray().put("piece").put("dozen").put("carton"))
                    .put("description", "Purchase unit: piece, dozen, or carton")
            )
            .put("unitsPerPack", JSONObject().put("type", "INTEGER").put("description", "Pieces per pack: 1 for piece, 12 for dozen, or carton count"))
            .put("unitPrice", JSONObject().put("type", "NUMBER").put("description", "Unit price written on invoice"))
            .put("lineTotal", JSONObject().put("type", "NUMBER").put("description", "Line total written on invoice"))
            .put("barcode", JSONObject().put("type", "STRING").put("description", "Barcode if visible, otherwise empty string"))
            .put("isUncertain", JSONObject().put("type", "BOOLEAN").put("description", "True if handwriting or numbers are unclear or ambiguous"))
            .put("uncertainReason", JSONObject().put("type", "STRING").put("description", "Short Arabic reason why reading is uncertain"))

        val itemSchema = JSONObject()
            .put("type", "OBJECT")
            .put("properties", itemProps)
            .put(
                "required",
                JSONArray().put("name").put("quantity").put("unit").put("unitPrice").put("lineTotal").put("isUncertain")
            )

        val rootProps = JSONObject()
            .put("supplierName", JSONObject().put("type", "STRING").put("description", "Supplier/store name if shown"))
            .put("invoiceTotal", JSONObject().put("type", "NUMBER").put("nullable", true).put("description", "Grand total printed/written at bottom of invoice"))
            .put("items", JSONObject().put("type", "ARRAY").put("items", itemSchema))

        return JSONObject()
            .put("type", "OBJECT")
            .put("properties", rootProps)
            .put("required", JSONArray().put("supplierName").put("items"))
    }

    private fun prepareHighResInvoiceJpeg(context: Context, sourceUri: Uri): ByteArray? {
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
            val flattened = if (decoded.hasAlpha() || decoded.config != Bitmap.Config.RGB_565) {
                Bitmap.createBitmap(decoded.width, decoded.height, Bitmap.Config.ARGB_8888).also { bmp ->
                    val canvas = Canvas(bmp)
                    canvas.drawColor(Color.WHITE)
                    canvas.drawBitmap(decoded, 0f, 0f, null)
                }
            } else {
                decoded
            }
            try {
                var quality = 85
                var bytes = ByteArray(0)
                while (quality >= 55) {
                    val baos = ByteArrayOutputStream()
                    flattened.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                    bytes = baos.toByteArray()
                    if (bytes.size <= MAX_OCR_JPEG_BYTES) break
                    quality -= 10
                }
                bytes.takeIf { it.isNotEmpty() }
            } finally {
                if (flattened !== decoded && !flattened.isRecycled) flattened.recycle()
                if (!decoded.isRecycled) decoded.recycle()
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed preparing high-res OCR JPEG", t)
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
        private const val PRIMARY_THINKING_LEVEL = "LOW"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val FALLBACK_THINKING_LEVEL = "MINIMAL"
        private const val PRIMARY_TIMEOUT_MS = 35_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val MAX_OCR_SIDE_PX = 1600
        private const val MAX_OCR_JPEG_BYTES = 3 * 1024 * 1024
        private val TRANSIENT_ERROR_PHRASES = listOf(
            "unavailable", "overloaded", "high demand",
            "resource exhausted", "resource_exhausted",
            "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
