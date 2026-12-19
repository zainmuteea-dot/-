package com.example.ui.components

import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.data.local.ProductEntity
import com.example.data.model.ProductCategory
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.theme.WarningAmberOnContainer

private object Base64ImageMemoryCache {
    // Cache up to 48 decoded product ImageBitmaps in RAM to keep scrolling instant and flicker-free
    private val cache = object : LruCache<String, ImageBitmap>(48) {}

    fun getOrDecode(base64: String): ImageBitmap? {
        val pure = ProductEntity.stripBase64DataPrefix(base64)
        if (!ProductEntity.isValidBase64Image(pure)) return null
        val key = "${pure.length}_${pure.hashCode()}"
        cache.get(key)?.let { return it }
        val bytes = ProductEntity.decodeBase64ImageBytes(pure) ?: return null
        val bmp = runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull() ?: return null
        cache.put(key, bmp)
        return bmp
    }
}

@Composable
fun rememberDecodedBase64Bitmap(source: String?): ImageBitmap? =
    remember(source) {
        if (source.isNullOrBlank()) null else Base64ImageMemoryCache.getOrDecode(source)
    }

internal fun productImageCacheKey(imageUrl: String, imageVersion: Long): String =
    "$imageUrl#imageVersion=$imageVersion"

@Composable
fun ProductThumbnail(
    imageUrl: String?,
    category: ProductCategory,
    productName: String,
    size: Dp = 64.dp,
    modifier: Modifier = Modifier,
    imageVersion: Long = 0L,
    previewRetailPrice: Double? = null,
    previewStockQuantity: Int? = null,
    enableImagePreview: Boolean = false
) {
    val startColor = when (category) {
        ProductCategory.STATIONERY -> MaterialTheme.colorScheme.primaryContainer
        ProductCategory.ELECTRONICS -> MaterialTheme.colorScheme.secondaryContainer
        ProductCategory.TOYS -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val endColor = MaterialTheme.colorScheme.surface
    val iconTint = when (category) {
        ProductCategory.STATIONERY -> MaterialTheme.colorScheme.primary
        ProductCategory.ELECTRONICS -> MaterialTheme.colorScheme.secondary
        ProductCategory.TOYS -> MaterialTheme.colorScheme.tertiary
    }
    val icon = when (category) {
        ProductCategory.STATIONERY -> Icons.Filled.EditNote
        ProductCategory.ELECTRONICS -> Icons.Filled.Devices
        ProductCategory.TOYS -> Icons.Filled.ChildCare
    }
    val trimmedSource = imageUrl?.trim()?.takeIf { it.isNotEmpty() }
    val decodedBase64Bitmap = rememberDecodedBase64Bitmap(
        trimmedSource?.takeIf { ProductEntity.isValidBase64Image(it) }
    )
    val validCloudUrl = trimmedSource?.takeIf { ProductEntity.isCloudImageUrl(it) }
    val hasPreviewableImage = decodedBase64Bitmap != null || validCloudUrl != null
    val previewController = LocalProductImagePreview.current
    val previewClickModifier = if (enableImagePreview && hasPreviewableImage && previewController != null && trimmedSource != null) {
        Modifier.clickable {
            previewController.openIfValid(
                imageSource = trimmedSource,
                imageVersion = imageVersion,
                productName = productName,
                retailPrice = previewRetailPrice,
                stockQuantity = previewStockQuantity
            )
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(startColor, endColor)))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
            .then(previewClickModifier),
        contentAlignment = Alignment.Center
    ) {
        when {
            decodedBase64Bitmap != null -> {
                Image(
                    bitmap = decodedBase64Bitmap,
                    contentDescription = productName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            validCloudUrl != null -> {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(validCloudUrl)
                        .memoryCacheKey(productImageCacheKey(validCloudUrl, imageVersion))
                        .diskCacheKey(productImageCacheKey(validCloudUrl, imageVersion))
                        .crossfade(true)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .build(),
                    contentDescription = productName,
                    contentScale = ContentScale.Crop,
                    onError = { state ->
                        Log.e(
                            "ProductThumbnail",
                            "Failed loading product image for '$productName'",
                            state.result.throwable
                        )
                    },
                    loading = {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = iconTint.copy(alpha = 0.4f),
                                modifier = Modifier.size(size * 0.42f)
                            )
                        }
                    },
                    error = {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = icon,
                                contentDescription = category.arabicLabel,
                                tint = iconTint,
                                modifier = Modifier.size(size * 0.45f)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Icon(
                    imageVector = icon,
                    contentDescription = category.arabicLabel,
                    tint = iconTint,
                    modifier = Modifier.size(size * 0.45f)
                )
            }
        }
    }
}

@Composable
fun ProductThumbnail(
    imageUrl: String?,
    category: String,
    productName: String = "",
    size: Dp = 64.dp,
    modifier: Modifier = Modifier,
    imageVersion: Long = 0L,
    previewRetailPrice: Double? = null,
    previewStockQuantity: Int? = null,
    enableImagePreview: Boolean = false
) {
    ProductThumbnail(
        imageUrl = imageUrl,
        category = ProductCategory.fromStorageKey(category),
        productName = productName,
        size = size,
        modifier = modifier,
        imageVersion = imageVersion,
        previewRetailPrice = previewRetailPrice,
        previewStockQuantity = previewStockQuantity,
        enableImagePreview = enableImagePreview
    )
}

@Composable
fun CategoryBadge(
    category: ProductCategory,
    modifier: Modifier = Modifier
) {
    CategoryBadge(
        categoryLabel = category.arabicLabel,
        modifier = modifier
    )
}

@Composable
fun CategoryBadge(
    categoryLabel: String,
    modifier: Modifier = Modifier
) {
    val label = ProductCategory.displayLabelFor(categoryLabel)
    val resolvedEnum = ProductCategory.fromStorageKey(categoryLabel)
    val bgColor = when (resolvedEnum) {
        ProductCategory.STATIONERY -> MaterialTheme.colorScheme.primaryContainer
        ProductCategory.ELECTRONICS -> MaterialTheme.colorScheme.secondaryContainer
        ProductCategory.TOYS -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val textColor = when (resolvedEnum) {
        ProductCategory.STATIONERY -> MaterialTheme.colorScheme.onPrimaryContainer
        ProductCategory.ELECTRONICS -> MaterialTheme.colorScheme.onSecondaryContainer
        ProductCategory.TOYS -> MaterialTheme.colorScheme.onTertiaryContainer
    }
    val icon = when (resolvedEnum) {
        ProductCategory.STATIONERY -> Icons.Filled.EditNote
        ProductCategory.ELECTRONICS -> Icons.Filled.Devices
        ProductCategory.TOYS -> Icons.Filled.ChildCare
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(50),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StockBadge(
    stockQuantity: Int,
    modifier: Modifier = Modifier
) {
    val isOut = stockQuantity <= 0
    val isLow = stockQuantity in 1..4
    val bgColor = when {
        isOut -> MaterialTheme.colorScheme.errorContainer
        isLow -> WarningAmberContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val textColor = when {
        isOut -> MaterialTheme.colorScheme.error
        isLow -> WarningAmberOnContainer
        else -> MaterialTheme.colorScheme.primary
    }
    val iconTint = when {
        isOut -> MaterialTheme.colorScheme.error
        isLow -> WarningAmber
        else -> MaterialTheme.colorScheme.primary
    }
    val label = when {
        isOut -> "نفد المخزون"
        isLow -> "نقص: $stockQuantity"
        else -> "المتوفر: $stockQuantity"
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(50),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (isOut || isLow) Icons.Filled.WarningAmber else Icons.Filled.Inventory2,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = textColor,
                maxLines = 1
            )
        }
    }
}

@Composable
fun BarcodeBadge(
    barcode: String,
    modifier: Modifier = Modifier
) {
    if (barcode.isBlank()) return
    val barColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .width(26.dp)
                    .height(14.dp)
            ) {
                val pattern = listOf(2f, 1f, 3f, 1f, 2f, 2f, 1f, 3f)
                val totalUnits = pattern.sum() + pattern.size
                val unitWidth = size.width / totalUnits
                var x = 0f
                pattern.forEachIndexed { index, widthUnits ->
                    val w = widthUnits * unitWidth
                    if (index % 2 == 0) {
                        drawRect(
                            color = barColor,
                            topLeft = Offset(x, 0f),
                            size = Size(w, size.height)
                        )
                    } else {
                        drawRect(
                            color = barColor.copy(alpha = 0.45f),
                            topLeft = Offset(x, 0f),
                            size = Size(w * 0.7f, size.height)
                        )
                    }
                    x += w + unitWidth
                }
            }
            Text(
                text = barcode,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
