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
import android.util.Log
import androidx.core.content.FileProvider
import com.google.firebase.Firebase
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.storage
import com.google.firebase.storage.storageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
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
 * Reliable product image pipeline:
 * 1) Immediately copies picked/captured Uri from InputStream ONCE into app cache
 * 2) Decodes JPG, PNG, HEIC/HEIF, WebP, and screenshots (ImageDecoder API 28+ with
 *    BitmapFactory + ExifInterface fallback), downscales to max 1024px, composites
 *    alpha onto white, and compresses to cached JPEG (quality 80%)
 * 3) Uploads compressed JPEG to Firebase Storage at:
 *      shops/{shopId}/products/{productId}.jpg
 *    and returns ONLY the HTTPS download URL for Firestore `imageUrl`.
 * 4) Logs and propagates real root-cause errors on any failure — never silently masks
 *    errors or persists local/broken paths.
 */
class ProductImageStorage(
    private val context: Context,
    private val storageProvider: () -> FirebaseStorage = { Firebase.storage }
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
                Log.e(TAG, "Image preparation failed before upload for uri=$sourceUri", err)
                return@withContext Result.failure(err)
            }
            val jpegBytes = preparedFile.readBytes()
            if (jpegBytes.isEmpty()) {
                val emptyErr = IllegalStateException("ملف الصورة المضغوطة فارغ (0 بايت) قبل الرفع")
                Log.e(TAG, "Empty compressed JPEG file: ${preparedFile.absolutePath}", emptyErr)
                return@withContext Result.failure(emptyErr)
            }
            uploadCompressedBytes(shopId = shopId, productId = productId, jpegBytes = jpegBytes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: StorageException) {
            val detail = "StorageException(code=${e.errorCode}, http=${e.httpResultCode})"
            Log.e(
                TAG,
                "Firebase Storage upload failed [$detail] path=${buildStoragePath(shopId, productId)}",
                e
            )
            Result.failure(
                IllegalStateException(
                    "فشل رفع الصورة إلى التخزين السحابي ($detail): ${e.localizedMessage ?: e.message ?: "تحقق من الصلاحيات والاتصال"}",
                    e
                )
            )
        } catch (e: Exception) {
            val detail = e.javaClass.simpleName
            Log.e(
                TAG,
                "Failed uploading product image for ${buildStoragePath(shopId, productId)} [$detail]",
                e
            )
            Result.failure(
                IllegalStateException(
                    "فشل رفع صورة المنتج إلى التخزين السحابي ($detail): ${e.localizedMessage ?: e.message ?: "خطأ غير معروف"}",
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
            if (!file.exists() || !file.isFile || file.length() <= 0L) {
                return@withContext Result.failure(
                    IllegalStateException("ملف الصورة المحلي غير موجود أو فارغ على هذا الجهاز: $localFilePath")
                )
            }
            val prepared = preparePickedImageToCache(context, Uri.fromFile(file)).getOrElse { err ->
                return@withContext Result.failure(err)
            }
            val jpegBytes = prepared.cachedFile.readBytes()
            uploadCompressedBytes(shopId = shopId, productId = productId, jpegBytes = jpegBytes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed migrating local image $localFilePath to ${buildStoragePath(shopId, productId)}", e)
            Result.failure(e)
        }
    }

    override suspend fun deleteProductImage(shopId: String, productId: String) {
        withContext(Dispatchers.IO) {
            runCatching {
                val safeShopId = shopId.trim()
                val safeProductId = productId.trim()
                if (safeShopId.isEmpty() || safeProductId.isEmpty()) return@runCatching
                storageProvider()
                    .reference
                    .child(buildStoragePath(safeShopId, safeProductId))
                    .delete()
                    .await()
            }.onFailure { ex ->
                Log.w(TAG, "Non-fatal deleteProductImage for ${buildStoragePath(shopId, productId)}", ex)
            }
        }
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
                existingFile.length() in 1L..MAX_UPLOAD_BYTES &&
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
        }
        return preparePickedImageToCache(context, sourceUri).map { it.cachedFile }
    }

    private suspend fun uploadCompressedBytes(
        shopId: String,
        productId: String,
        jpegBytes: ByteArray
    ): Result<String> {
        val safeShopId = shopId.trim()
        val safeProductId = productId.trim()
        if (safeShopId.isEmpty() || safeProductId.isEmpty()) {
            return Result.failure(IllegalArgumentException("معرف المتجر أو المنتج غير صالح للرفع السحابي"))
        }
        val storagePath = buildStoragePath(safeShopId, safeProductId)
        val ref = storageProvider().reference.child(storagePath)
        val metadata = storageMetadata {
            contentType = "image/jpeg"
            setCustomMetadata("shopId", safeShopId)
            setCustomMetadata("productId", safeProductId)
        }
        ref.putBytes(jpegBytes, metadata).await()
        val downloadUrl = ref.downloadUrl.await().toString().trim()
        if (!downloadUrl.startsWith("https://", ignoreCase = true)) {
            return Result.failure(
                IllegalStateException("رابط الصورة السحابي المستلم غير صالح: $downloadUrl")
            )
        }
        Log.i(TAG, "Uploaded compressed product image (${jpegBytes.size} bytes) -> $storagePath")
        return Result.success(downloadUrl)
    }

    companion object {
        private const val TAG = "ProductImageStorage"
        private const val MAX_DIMENSION_PX = 1024
        private const val JPEG_QUALITY = 80
        private const val MAX_UPLOAD_BYTES = 5L * 1024L * 1024L
        private const val CACHE_SUBDIR = "picked_product_images"
        private const val COMPRESSED_PREFIX = "picked_compressed_"
        private const val STALE_CACHE_MS = 24L * 60L * 60L * 1000L

        fun buildStoragePath(shopId: String, productId: String): String =
            "shops/$shopId/products/$productId.jpg"

        private fun pickedImagesCacheDir(context: Context): File =
            File(context.cacheDir, CACHE_SUBDIR).apply {
                if (!exists()) mkdirs()
            }

        /**
         * Immediately copies a picked or captured image Uri from InputStream ONCE into app cache,
         * decodes it (supporting JPG, PNG, HEIC/HEIF, WebP, and screenshots), resizes to max 1024px,
         * handles EXIF orientation, and compresses to a cached JPEG ready for instant preview and
         * subsequent Firebase Storage upload.
         *
         * Any error is logged to Logcat with full exception details and returned verbatim in Result.failure.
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
                Log.d(
                    TAG,
                    "Copied picked image to cache: ${rawTempFile.name} ($copiedBytes bytes, mime=$mimeHint)"
                )

                // Step 2: Decode (ImageDecoder API 28+ with BitmapFactory + EXIF fallback) & scale
                currentStep = "فك ترميز وتصغير الصورة ($mimeHint)"
                val decodedBitmap = decodeFileToBoundedBitmap(rawTempFile)

                // Step 3: Composite alpha (PNG/WebP screenshots) onto white and compress to JPEG
                currentStep = "تحويل وضغط الصورة إلى JPEG"
                val finalWidth = decodedBitmap.width
                val finalHeight = decodedBitmap.height
                try {
                    writeBitmapAsJpeg(decodedBitmap, compressedFile)
                } finally {
                    if (!decodedBitmap.isRecycled) {
                        decodedBitmap.recycle()
                    }
                }

                val outSize = compressedFile.length()
                if (!compressedFile.exists() || outSize <= 0L) {
                    val err = IllegalStateException(
                        "فشل $currentStep: ملف JPEG الناتج فارغ (size=$outSize)"
                    )
                    Log.e(TAG, "Step[$currentStep] produced empty file for uri=$sourceUri", err)
                    return@withContext Result.failure(err)
                }

                Log.i(
                    TAG,
                    "Prepared product image: ${compressedFile.name} (${finalWidth}x${finalHeight}, ${outSize} bytes, srcMime=$mimeHint)"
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
                        if (maxSide > MAX_DIMENSION_PX && srcW > 0 && srcH > 0) {
                            val scale = MAX_DIMENSION_PX.toFloat() / maxSide.toFloat()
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
            while ((rawW / inSampleSize) > MAX_DIMENSION_PX * 2 ||
                (rawH / inSampleSize) > MAX_DIMENSION_PX * 2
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
            if (maxSide <= MAX_DIMENSION_PX) {
                return oriented
            }

            val scale = MAX_DIMENSION_PX.toFloat() / maxSide.toFloat()
            val targetW = (oriented.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (oriented.height * scale).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(oriented, targetW, targetH, true)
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
                source,
                0,
                0,
                source.width,
                source.height,
                matrix,
                true
            )
            if (transformed !== source && !source.isRecycled) {
                source.recycle()
            }
            return transformed
        }

        private fun writeBitmapAsJpeg(bitmap: Bitmap, targetFile: File) {
            val needsWhiteBackdrop = bitmap.hasAlpha() || bitmap.config != Bitmap.Config.RGB_565
            val jpegReadyBitmap = if (needsWhiteBackdrop) {
                Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888).also { canvasBmp ->
                    val canvas = Canvas(canvasBmp)
                    canvas.drawColor(Color.WHITE)
                    canvas.drawBitmap(bitmap, 0f, 0f, null)
                }
            } else {
                bitmap
            }
            try {
                FileOutputStream(targetFile).use { out ->
                    val ok = jpegReadyBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                    out.flush()
                    if (!ok) {
                        throw IllegalStateException("Bitmap.compress(JPEG) أعاد false")
                    }
                }
            } finally {
                if (jpegReadyBitmap !== bitmap && !jpegReadyBitmap.isRecycled) {
                    jpegReadyBitmap.recycle()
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
