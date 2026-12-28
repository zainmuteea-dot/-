package com.example.data.repository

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
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class PreparedProductImage(
    val cachedFile: File,
    val previewUri: Uri,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val mimeType: String
)

interface ProductImageUploader {
    /**
     * Compresses the product image strictly below 300 KB (target <= 250 KB)
     * and returns a pure Base64 JPEG string stored directly in Firestore (`imageBase64`).
     */
    suspend fun uploadProductImage(
        shopId: String,
        productId: String,
        sourceUri: Uri
    ): Result<String>

    suspend fun uploadLocalFileImage(
        shopId: String,
        productId: String,
        localFilePath: String
    ): Result<String>

    suspend fun deleteProductImage(shopId: String, productId: String)

    suspend fun deleteLocalImageIfOwned(path: String?)
}

/**
 * Spark-plan-compatible product image pipeline (zero Firebase Storage dependency):
 * 1) Immediately copies picked/captured Uri from InputStream ONCE into app cache.
 * 2) Decodes JPG, PNG, HEIC/HEIF, WebP, and screenshots (ImageDecoder API 28+ with
 *    BitmapFactory + ExifInterface fallback), composites alpha onto white, downscales,
 *    and adaptively compresses JPEG strictly below 300 KB (target <= 250 KB).
 * 3) Encodes the compressed JPEG bytes directly to Base64 (`NO_WRAP`) for storage inside
 *    Firestore `shops/{shopId}/products/{productId}.imageBase64`.
 */
class ProductImageStorage(
    private val context: Context
) : ProductImageUploader {

    private val legacyImagesDir: File
        get() = File(context.filesDir, "product_images")

    override suspend fun uploadProductImage(
        shopId: String,
        productId: String,
        sourceUri: Uri
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val preparedFile = resolveOrPrepareCompressedJpeg(sourceUri).getOrElse { err ->
                Log.e(TAG, "Image preparation failed before Base64 encoding uri=$sourceUri", err)
                return@withContext Result.failure(err)
            }
            val jpegBytes = ensureBytesUnderLimit(preparedFile)
            if (jpegBytes.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("ملف الصورة المضغوطة فارغ (0 بايت)")
                )
            }
            if (jpegBytes.size > MAX_JPEG_BYTES) {
                return@withContext Result.failure(
                    IllegalStateException(
                        "تعذر ضغط الصورة إلى أقل من 300KB (الحجم الحالي: ${jpegBytes.size / 1024}KB)"
                    )
                )
            }
            val encoded = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
            if (encoded.length > MAX_BASE64_CHARS) {
                return@withContext Result.failure(
                    IllegalStateException(
                        "حجم بيانات الصورة Base64 تجاوز الحد المسموح (${encoded.length} حرف)"
                    )
                )
            }
            Log.i(
                TAG,
                "Encoded product image to Base64 for $shopId/$productId: raw=${jpegBytes.size} bytes (${jpegBytes.size / 1024} KB), base64=${encoded.length} chars"
            )
            Result.success(encoded)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val detail = e.javaClass.simpleName
            Log.e(TAG, "Failed encoding product image to Base64 for $shopId/$productId [$detail]", e)
            Result.failure(
                IllegalStateException(
                    "فشل ضغط وتحويل الصورة إلى Base64 ($detail): ${e.localizedMessage ?: e.message ?: "خطأ غير معروف"}",
                    e
                )
            )
        }
    }

    override suspend fun uploadLocalFileImage(
        shopId: String,
        productId: String,
        localFilePath: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val sourceUri = Uri.parse(localFilePath)
            if (sourceUri.scheme.equals("content", ignoreCase = true)) {
                return@withContext uploadProductImage(shopId, productId, sourceUri)
            }
            val file = if (sourceUri.scheme.equals("file", ignoreCase = true)) {
                File(sourceUri.path.orEmpty())
            } else {
                File(localFilePath)
            }
            val canonicalFile = runCatching { file.canonicalFile }.getOrNull()
            val allowedRoots = listOfNotNull(
                context.filesDir,
                context.cacheDir,
                context.getExternalFilesDir(null),
                context.externalCacheDir
            ).mapNotNull { root ->
                runCatching {
                    root.canonicalPath.trimEnd(File.separatorChar) + File.separatorChar
                }.getOrNull()
            }
            if (canonicalFile == null || allowedRoots.none { canonicalFile.path.startsWith(it) }) {
                return@withContext Result.failure(
                    SecurityException("مسار الصورة المحلي خارج مجلدات التطبيق المسموحة")
                )
            }
            if (!canonicalFile.exists() || !canonicalFile.isFile || canonicalFile.length() <= 0L) {
                return@withContext Result.failure(
                    IllegalStateException("ملف الصورة المحلي غير موجود أو فارغ على هذا الجهاز: $localFilePath")
                )
            }
            val prepared = preparePickedImageToCache(context, Uri.fromFile(canonicalFile)).getOrElse { err ->
                return@withContext Result.failure(err)
            }
            uploadProductImage(shopId, productId, prepared.previewUri)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed migrating local image $localFilePath to Base64 for $shopId/$productId", e)
            Result.failure(e)
        }
    }

    override suspend fun deleteProductImage(shopId: String, productId: String) {
        // No-op: images live inline as imageBase64 inside the Firestore product document.
    }

    override suspend fun deleteLocalImageIfOwned(path: String?) {
        if (path.isNullOrBlank()) return
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(path)
                val parentPath = file.parentFile?.absolutePath
                val cacheDirPath = pickedImagesCacheDir(context).absolutePath
                if (file.exists() &&
                    (parentPath == legacyImagesDir.absolutePath || parentPath == cacheDirPath)
                ) {
                    file.delete()
                }
            }
        }
    }

    private suspend fun resolveOrPrepareCompressedJpeg(sourceUri: Uri): Result<File> {
        if (sourceUri.scheme.equals("file", ignoreCase = true)) {
            val rawPath = sourceUri.path
                ?: return Result.failure(
                    IllegalStateException("مسار ملف الصورة المؤقت غير صالح: $sourceUri")
                )
            val existingFile = File(rawPath)
            val cacheDirCanonical = runCatching { pickedImagesCacheDir(context).canonicalPath }
                .getOrElse { pickedImagesCacheDir(context).absolutePath }
            val parentCanonical = runCatching { existingFile.canonicalFile.parentFile?.canonicalPath }
                .getOrElse { existingFile.parentFile?.absolutePath }
            if (existingFile.exists() &&
                existingFile.isFile &&
                existingFile.length() in 1L..MAX_JPEG_BYTES.toLong() &&
                parentCanonical == cacheDirCanonical &&
                existingFile.name.startsWith(COMPRESSED_PREFIX) &&
                existingFile.name.endsWith(".jpg")
            ) {
                return Result.success(existingFile)
            }
            if (!existingFile.exists() || !existingFile.isFile || existingFile.length() <= 0L) {
                return Result.failure(
                    IllegalStateException(
                        "ملف الصورة المؤقت غير موجود أو فارغ (path=$rawPath, exists=${existingFile.exists()}, size=${existingFile.length()})"
                    )
                )
            }
            // File exists and is larger than 300KB — re-compress adaptively
            val recompressed = preparePickedImageToCache(context, sourceUri).getOrElse { return Result.failure(it) }
            return Result.success(recompressed.cachedFile)
        }
        return preparePickedImageToCache(context, sourceUri).map { it.cachedFile }
    }

    private fun ensureBytesUnderLimit(file: File): ByteArray {
        val currentBytes = file.readBytes()
        if (currentBytes.size <= MAX_JPEG_BYTES) {
            return currentBytes
        }
        val decoded = BitmapFactory.decodeByteArray(currentBytes, 0, currentBytes.size)
            ?: return currentBytes
        return try {
            compressBitmapUnderLimit(decoded).first
        } finally {
            if (!decoded.isRecycled) decoded.recycle()
        }
    }

    companion object {
        private const val TAG = "ProductImageStorage"
        private const val MAX_INITIAL_DIMENSION_PX = 960
        private const val TARGET_JPEG_BYTES = 250 * 1024 // Target <= 250 KB (~333 KB Base64)
        const val MAX_JPEG_BYTES = 300 * 1024 // Strict < 300 KB cap
        const val MAX_BASE64_CHARS = 450_000
        private const val CACHE_SUBDIR = "picked_product_images"
        private const val COMPRESSED_PREFIX = "picked_compressed_"
        private const val STALE_CACHE_MS = 24L * 60L * 60L * 1000L

        private val DIMENSION_STEPS = intArrayOf(960, 800, 640, 512, 400, 320)
        private val QUALITY_STEPS = intArrayOf(80, 70, 60, 50, 40, 30, 22)

        /**
         * Immediately copies a picked or captured image Uri from InputStream ONCE into app cache,
         * decodes it (supporting JPG, PNG, HEIC/HEIF, WebP, and screenshots), resizes and
         * adaptively compresses to a cached JPEG strictly under 300 KB ready for instant preview
         * and direct Base64 storage in Firestore.
         */
        suspend fun preparePickedImageToCache(
            context: Context,
            sourceUri: Uri
        ): Result<PreparedProductImage> = withContext(Dispatchers.IO) {
            var currentStep = "فتح مصدر الصورة"
            val mimeHint = runCatching { context.contentResolver.getType(sourceUri) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: "image/*"
            val cacheDir = pickedImagesCacheDir(context)
            cleanupStaleCacheFiles(cacheDir)

            val rawTempFile = File(cacheDir, "raw_pick_${UUID.randomUUID()}.tmp")
            val compressedFile = File(cacheDir, "${COMPRESSED_PREFIX}${UUID.randomUUID()}.jpg")

            try {
                // Step 1: Copy bytes ONCE from InputStream to local app cache file
                currentStep = "نسخ الصورة إلى الكاش المؤقت"
                val copiedBytes = copyUriOnceToFile(context, sourceUri, rawTempFile)
                if (copiedBytes <= 0L || !rawTempFile.exists() || rawTempFile.length() <= 0L) {
                    val err = IllegalStateException(
                        "فشل $currentStep: ملف الصورة فارغ أو تعذر فتح InputStream (scheme=${sourceUri.scheme}, mime=$mimeHint, bytes=$copiedBytes)"
                    )
                    Log.e(TAG, "Step[$currentStep] failed for uri=$sourceUri", err)
                    return@withContext Result.failure(err)
                }

                // Step 2: Decode (ImageDecoder API 28+ with BitmapFactory + EXIF fallback) & scale
                currentStep = "فك ترميز وتصغير الصورة ($mimeHint)"
                val decodedBitmap = decodeFileToBoundedBitmap(rawTempFile)

                // Step 3: Adaptively compress strictly below 300 KB (target <= 250 KB)
                currentStep = "ضغط الصورة لأقل من 300KB وتحويلها JPEG"
                val (jpegBytes, finalDims) = try {
                    compressBitmapUnderLimit(decodedBitmap)
                } finally {
                    if (!decodedBitmap.isRecycled) {
                        decodedBitmap.recycle()
                    }
                }
                val (finalWidth, finalHeight) = finalDims

                FileOutputStream(compressedFile).use { out ->
                    out.write(jpegBytes)
                    out.flush()
                }

                val outSize = compressedFile.length()
                if (!compressedFile.exists() || outSize <= 0L) {
                    return@withContext Result.failure(
                        IllegalStateException("فشل $currentStep: ملف JPEG الناتج فارغ (size=$outSize)")
                    )
                }
                if (outSize > MAX_JPEG_BYTES) {
                    return@withContext Result.failure(
                        IllegalStateException(
                            "فشل $currentStep: الحجم الناتج (${outSize / 1024}KB) ما زال أكبر من 300KB"
                        )
                    )
                }

                Log.i(
                    TAG,
                    "Prepared Base64-ready product image: ${compressedFile.name} (${finalWidth}x${finalHeight}, $outSize bytes / ${outSize / 1024} KB, srcMime=$mimeHint)"
                )
                Result.success(
                    PreparedProductImage(
                        cachedFile = compressedFile,
                        previewUri = Uri.fromFile(compressedFile),
                        sizeBytes = outSize,
                        width = finalWidth,
                        height = finalHeight,
                        mimeType = "image/jpeg"
                    )
                )
            } catch (e: CancellationException) {
                runCatching { compressedFile.delete() }
                throw e
            } catch (t: Throwable) {
                runCatching { compressedFile.delete() }
                val rootMsg = buildRealErrorReason(currentStep, mimeHint, t)
                Log.e(
                    TAG,
                    "preparePickedImageToCache FAILED at [$currentStep] uri=$sourceUri mime=$mimeHint",
                    t
                )
                Result.failure(IllegalStateException(rootMsg, t))
            } finally {
                runCatching {
                    if (rawTempFile.exists()) rawTempFile.delete()
                }
            }
        }

        private fun pickedImagesCacheDir(context: Context): File =
            File(context.cacheDir, CACHE_SUBDIR).apply {
                if (!exists()) mkdirs()
            }

        private fun copyUriOnceToFile(context: Context, sourceUri: Uri, targetFile: File): Long {
            val input = if (sourceUri.scheme.equals("file", ignoreCase = true)) {
                val path = sourceUri.path
                    ?: throw IllegalArgumentException("مسار الملف المحلي غير صالح: $sourceUri")
                FileInputStream(File(path))
            } else {
                context.contentResolver.openInputStream(sourceUri)
                    ?: throw IllegalStateException(
                        "ContentResolver.openInputStream أعاد null للمسار: $sourceUri"
                    )
            }
            return input.use { inStream ->
                FileOutputStream(targetFile).use { outStream ->
                    inStream.copyTo(outStream, bufferSize = 16 * 1024).also {
                        outStream.flush()
                    }
                }
            }
        }

        private fun decodeFileToBoundedBitmap(rawFile: File): Bitmap {
            var decoderError: Throwable? = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                try {
                    val source = ImageDecoder.createSource(rawFile)
                    val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        decoder.isMutableRequired = false
                        val srcW = info.size.width
                        val srcH = info.size.height
                        val maxSide = max(srcW, srcH)
                        if (maxSide > MAX_INITIAL_DIMENSION_PX && srcW > 0 && srcH > 0) {
                            val scale = MAX_INITIAL_DIMENSION_PX.toFloat() / maxSide.toFloat()
                            val targetW = (srcW * scale).roundToInt().coerceAtLeast(1)
                            val targetH = (srcH * scale).roundToInt().coerceAtLeast(1)
                            decoder.setTargetSize(targetW, targetH)
                        }
                    }
                    if (decoded.width > 0 && decoded.height > 0) {
                        return decoded
                    }
                } catch (t: Throwable) {
                    decoderError = t
                    Log.w(
                        TAG,
                        "ImageDecoder failed for ${rawFile.name}, falling back to BitmapFactory: ${t.javaClass.simpleName}: ${t.message}",
                        t
                    )
                }
            }
            return decodeWithBitmapFactoryFallback(rawFile, decoderError)
        }

        private fun decodeWithBitmapFactoryFallback(
            rawFile: File,
            previousError: Throwable?
        ): Bitmap {
            val boundsOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeFile(rawFile.absolutePath, boundsOptions)
            val rawW = boundsOptions.outWidth
            val rawH = boundsOptions.outHeight
            if (rawW <= 0 || rawH <= 0) {
                val prevDetail = previousError?.let {
                    " | ImageDecoder: ${it.javaClass.simpleName}: ${it.localizedMessage ?: it.message}"
                }.orEmpty()
                throw IllegalArgumentException(
                    "BitmapFactory لم يستطع قراءة أبعاد الملف (outWidth=$rawW, outHeight=$rawH, outMime=${boundsOptions.outMimeType})$prevDetail"
                )
            }

            var inSampleSize = 1
            while ((rawW / inSampleSize) > MAX_INITIAL_DIMENSION_PX * 2 ||
                (rawH / inSampleSize) > MAX_INITIAL_DIMENSION_PX * 2
            ) {
                inSampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(rawFile.absolutePath, decodeOptions)
                ?: throw IllegalStateException(
                    "BitmapFactory.decodeFile أعاد null رغم الأبعاد (${rawW}x${rawH})"
                )

            val oriented = applyExifOrientation(rawFile, decoded)
            val maxSide = max(oriented.width, oriented.height)
            if (maxSide <= MAX_INITIAL_DIMENSION_PX) {
                return oriented
            }
            val scaled = scaleBitmapToMaxSide(oriented, MAX_INITIAL_DIMENSION_PX)
            if (scaled !== oriented && !oriented.isRecycled) {
                oriented.recycle()
            }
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
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    matrix.postRotate(90f)
                    matrix.preScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    matrix.postRotate(270f)
                    matrix.preScale(-1f, 1f)
                }
                else -> return source
            }

            val transformed = Bitmap.createBitmap(
                source, 0, 0, source.width, source.height, matrix, true
            )
            if (transformed !== source && !source.isRecycled) {
                source.recycle()
            }
            return transformed
        }

        private fun scaleBitmapToMaxSide(source: Bitmap, maxSideLimit: Int): Bitmap {
            val maxSide = max(source.width, source.height)
            if (maxSide <= maxSideLimit || source.width <= 0 || source.height <= 0) return source
            val scale = maxSideLimit.toFloat() / maxSide.toFloat()
            val targetW = (source.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (source.height * scale).roundToInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(source, targetW, targetH, true)
        }

        private fun flattenOntoWhiteIfNeeded(bitmap: Bitmap): Bitmap {
            val needsWhiteBackdrop = bitmap.hasAlpha() || bitmap.config != Bitmap.Config.RGB_565
            if (!needsWhiteBackdrop) return bitmap
            return Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888).also { canvasBmp ->
                val canvas = Canvas(canvasBmp)
                canvas.drawColor(Color.WHITE)
                canvas.drawBitmap(bitmap, 0f, 0f, null)
            }
        }

        /**
         * Adaptively compresses a bitmap by stepping down JPEG quality and dimensions
         * until the output JPEG is strictly <= TARGET_JPEG_BYTES (250 KB, hard cap < 300 KB).
         */
        private fun compressBitmapUnderLimit(source: Bitmap): Pair<ByteArray, Pair<Int, Int>> {
            val whiteFlattened = flattenOntoWhiteIfNeeded(source)
            var bestBytes = ByteArray(0)
            var bestDims = whiteFlattened.width to whiteFlattened.height
            try {
                for (dim in DIMENSION_STEPS) {
                    val working = scaleBitmapToMaxSide(whiteFlattened, dim)
                    try {
                        for (quality in QUALITY_STEPS) {
                            val baos = ByteArrayOutputStream()
                            val ok = working.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                            if (!ok) continue
                            val bytes = baos.toByteArray()
                            bestBytes = bytes
                            bestDims = working.width to working.height
                            if (bytes.size <= TARGET_JPEG_BYTES) {
                                return bytes to bestDims
                            }
                        }
                        if (bestBytes.size <= MAX_JPEG_BYTES && bestBytes.isNotEmpty()) {
                            return bestBytes to bestDims
                        }
                    } finally {
                        if (working !== whiteFlattened && !working.isRecycled) {
                            working.recycle()
                        }
                    }
                }
                return bestBytes to bestDims
            } finally {
                if (whiteFlattened !== source && !whiteFlattened.isRecycled) {
                    whiteFlattened.recycle()
                }
            }
        }

        private fun buildRealErrorReason(step: String, mimeHint: String, t: Throwable): String {
            val excType = t.javaClass.simpleName
            val detail = t.localizedMessage?.takeIf { it.isNotBlank() }
                ?: t.message?.takeIf { it.isNotBlank() }
                ?: "خطأ غير معروف"
            return "فشل $step [$mimeHint] ($excType): $detail"
        }

        private fun cleanupStaleCacheFiles(cacheDir: File) {
            runCatching {
                val cutoff = System.currentTimeMillis() - STALE_CACHE_MS
                cacheDir.listFiles()?.forEach { file ->
                    if (file.isFile && file.lastModified() < cutoff) {
                        file.delete()
                    }
                }
            }
        }

        fun createTempCameraCapture(context: Context): Pair<File, Uri> {
            val capturesDir = File(context.cacheDir, "camera_captures").apply {
                if (!exists()) mkdirs()
            }
            val tempFile = File(capturesDir, "camera_product_${UUID.randomUUID()}.jpg")
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, tempFile)
            return tempFile to uri
        }
    }
}
