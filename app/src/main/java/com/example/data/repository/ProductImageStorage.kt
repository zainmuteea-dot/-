package com.example.data.repository

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class ProductImageStorage(private val context: Context) {

    private val imagesDir: File
        get() = File(context.filesDir, "product_images").apply {
            if (!exists()) mkdirs()
        }

    suspend fun copyImageToInternalStorage(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = "product_${UUID.randomUUID()}.jpg"
            val destination = File(imagesDir, fileName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                destination.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null
            destination.absolutePath
        }.getOrNull()
    }

    suspend fun deleteLocalImageIfOwned(path: String?) = withContext(Dispatchers.IO) {
        if (path.isNullOrBlank()) return@withContext
        runCatching {
            val file = File(path)
            if (file.exists() && file.parentFile?.absolutePath == imagesDir.absolutePath) {
                file.delete()
            }
        }
    }
}
