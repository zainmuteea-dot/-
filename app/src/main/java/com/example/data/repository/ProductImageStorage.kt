package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.google.firebase.Firebase
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.storage
import com.google.firebase.storage.storageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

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
 * Compresses product photos to JPEG (max 1024px, quality 80%) and uploads them to
 * Firebase Storage at:
 *   shops/{shopId}/products/{productId}.jpg
 * Returns the HTTPS download URL for storing in Firestore `imageUrl`.
 * NEVER returns local device file paths or content:// URIs for Firestore persistence.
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
            val jpegBytes = compressImageFromStream {
                context.contentResolver.openInputStream(sourceUri)
            } ?: return@withContext Result.failure(
                IllegalArgumentException("تعذر قراءة الصورة المختارة، يرجى اختيار صورة أخرى")
            )
            uploadCompressedBytes(shopId = shopId, productId = productId, jpegBytes = jpegBytes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed uploading product image for shops/$shopId/products/$productId.jpg", e)
            Result.failure(
                IllegalStateException("فشل رفع صورة المنتج إلى التخزين السحابي: ${e.localizedMessage ?: "تحقق من الاتصال"}")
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
                    IllegalStateException("ملف الصورة المحلي غير موجود على هذا الجهاز")
                )
            }
            val jpegBytes = compressImageFromStream {
                FileInputStream(file)
            } ?: return@withContext Result.failure(
                IllegalStateException("تعذر قراءة ملف الصورة المحلي")
            )
            uploadCompressedBytes(shopId = shopId, productId = productId, jpegBytes = jpegBytes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed migrating local image $localFilePath to shops/$shopId/products/$productId.jpg", e)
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
                Log.w(TAG, "Non-fatal deleteProductImage for shops/$shopId/products/$productId.jpg", ex)
            }
        }
    }

    override suspend fun deleteLocalImageIfOwned(path: String?) {
        if (path.isNullOrBlank()) return
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(path)
                if (file.exists() && file.parentFile?.absolutePath == legacyImagesDir.absolutePath) {
                    file.delete()
                }
            }
        }
    }

    private suspend fun uploadCompressedBytes(
        shopId: String,
        productId: String,
        jpegBytes: ByteArray
    ): Result<String> {
        val safeShopId = shopId.trim()
        val safeProductId = productId.trim()
        if (safeShopId.isEmpty() || safeProductId.isEmpty()) {
            return Result.failure(IllegalArgumentException("معرف المتجر أو المنتج غير صالح"))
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
            return Result.failure(IllegalStateException("رابط الصورة السحابي غير صالح"))
        }
        Log.i(TAG, "Uploaded compressed product image (${jpegBytes.size} bytes) -> $storagePath")
        return Result.success(downloadUrl)
    }

    private fun compressImageFromStream(openStream: () -> InputStream?): ByteArray? {
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        openStream()?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        } ?: return null

        val rawWidth = boundsOptions.outWidth
        val rawHeight = boundsOptions.outHeight
        if (rawWidth <= 0 || rawHeight <= 0) return null

        var inSampleSize = 1
        while ((rawWidth / inSampleSize) > MAX_DIMENSION_PX * 2 ||
            (rawHeight / inSampleSize) > MAX_DIMENSION_PX * 2
        ) {
            inSampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = openStream()?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: return null

        var finalBitmap: Bitmap = decoded
        try {
            val maxSide = max(decoded.width, decoded.height)
            if (maxSide > MAX_DIMENSION_PX) {
                val scale = MAX_DIMENSION_PX.toFloat() / maxSide.toFloat()
                val targetWidth = (decoded.width * scale).roundToInt().coerceAtLeast(1)
                val targetHeight = (decoded.height * scale).roundToInt().coerceAtLeast(1)
                finalBitmap = Bitmap.createScaledBitmap(decoded, targetWidth, targetHeight, true)
            }
            val output = ByteArrayOutputStream()
            val ok = finalBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
            if (!ok) return null
            val bytes = output.toByteArray()
            return bytes.takeIf { it.isNotEmpty() }
        } finally {
            if (finalBitmap !== decoded && !finalBitmap.isRecycled) {
                finalBitmap.recycle()
            }
            if (!decoded.isRecycled) {
                decoded.recycle()
            }
        }
    }

    companion object {
        private const val TAG = "ProductImageStorage"
        private const val MAX_DIMENSION_PX = 1024
        private const val JPEG_QUALITY = 80

        fun buildStoragePath(shopId: String, productId: String): String =
            "shops/$shopId/products/$productId.jpg"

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
