package com.example.ui.components

import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.local.ProductEntity
import com.example.ui.theme.AlertError
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.WarningAmber
import com.example.ui.util.FormatUtils
import kotlinx.coroutines.launch

data class ProductImagePreviewData(
    val imageSource: String,
    val imageVersion: Long = 0L,
    val productName: String,
    val retailPrice: Double? = null,
    val stockQuantity: Int? = null
)

fun hasValidProductImageSource(imageSource: String?): Boolean {
    val trimmed = imageSource?.trim().orEmpty()
    if (trimmed.isEmpty()) return false
    return ProductEntity.isValidBase64Image(trimmed) || ProductEntity.isCloudImageUrl(trimmed)
}

@Stable
class ProductImagePreviewController {
    var activePreview by mutableStateOf<ProductImagePreviewData?>(null)
        private set

    fun open(data: ProductImagePreviewData) {
        if (!hasValidProductImageSource(data.imageSource)) return
        activePreview = data
    }

    fun openIfValid(
        imageSource: String?,
        imageVersion: Long = 0L,
        productName: String,
        retailPrice: Double? = null,
        stockQuantity: Int? = null
    ) {
        val trimmed = imageSource?.trim().orEmpty()
        if (!hasValidProductImageSource(trimmed)) return
        activePreview = ProductImagePreviewData(
            imageSource = trimmed,
            imageVersion = imageVersion,
            productName = productName,
            retailPrice = retailPrice,
            stockQuantity = stockQuantity
        )
    }

    fun close() {
        activePreview = null
    }
}

val LocalProductImagePreview = compositionLocalOf<ProductImagePreviewController?> { null }

@Composable
fun ProductImagePreviewDialog(
    data: ProductImagePreviewData,
    onDismiss: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    var scale by remember(data.imageSource) { mutableFloatStateOf(1f) }
    var offset by remember(data.imageSource) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val scaleAnim = remember(data.imageSource) { Animatable(1f) }

    val decodedBase64 = rememberDecodedBase64Bitmap(
        data.imageSource.takeIf { ProductEntity.isValidBase64Image(it) }
    )
    val cloudUrl = remember(data.imageSource) {
        data.imageSource.takeIf { ProductEntity.isCloudImageUrl(it) }
    }

    fun clampOffset(targetOffset: Offset, targetScale: Float): Offset {
        if (targetScale <= 1.01f || containerSize.width == 0 || containerSize.height == 0) {
            return Offset.Zero
        }
        val maxX = ((containerSize.width * (targetScale - 1f)) / 2f).coerceAtLeast(0f)
        val maxY = ((containerSize.height * (targetScale - 1f)) / 2f).coerceAtLeast(0f)
        return Offset(
            x = targetOffset.x.coerceIn(-maxX, maxX),
            y = targetOffset.y.coerceIn(-maxY, maxY)
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        BackHandler(onBack = onDismiss)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.96f))
                .testTag("product_image_preview_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Bar with Close X button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.16f)
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("image_preview_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "إغلاق المعاينة",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    if (scale > 1.05f) {
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = Color.White.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "${String.format(java.util.Locale.US, "%.1f", scale)}×",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Full-screen zoomable, pannable, double-tappable image viewport (NO cropping)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds()
                        .onSizeChanged { containerSize = it }
                        .pointerInput(data.imageSource) {
                            detectTapGestures(
                                onDoubleTap = {
                                    coroutineScope.launch {
                                        val target = if (scale > 1.05f) 1f else 2.5f
                                        scaleAnim.snapTo(scale)
                                        if (target <= 1f) {
                                            offset = Offset.Zero
                                        }
                                        scaleAnim.animateTo(
                                            targetValue = target,
                                            animationSpec = tween(durationMillis = 220)
                                        ) {
                                            scale = value
                                            offset = clampOffset(offset, value)
                                        }
                                    }
                                }
                            )
                        }
                        .pointerInput(data.imageSource) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (scale * zoom).coerceIn(1f, 5f)
                                val newOffset = if (newScale > 1.01f) {
                                    clampOffset(offset + pan, newScale)
                                } else {
                                    Offset.Zero
                                }
                                scale = newScale
                                offset = newOffset
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val imageModifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                        .testTag("image_preview_image")

                    when {
                        decodedBase64 != null -> {
                            Image(
                                bitmap = decodedBase64,
                                contentDescription = data.productName,
                                contentScale = ContentScale.Fit,
                                modifier = imageModifier
                            )
                        }
                        cloudUrl != null -> {
                            SubcomposeAsyncImage(
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(cloudUrl)
                                    .memoryCacheKey(productImageCacheKey(cloudUrl, data.imageVersion))
                                    .diskCacheKey(productImageCacheKey(cloudUrl, data.imageVersion))
                                    .crossfade(true)
                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                    .diskCachePolicy(CachePolicy.ENABLED)
                                    .build(),
                                contentDescription = data.productName,
                                contentScale = ContentScale.Fit,
                                onError = { state ->
                                    Log.e(
                                        "ProductImagePreview",
                                        "Failed loading full-screen preview for '${data.productName}'",
                                        state.result.throwable
                                    )
                                },
                                loading = {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(color = Color.White)
                                    }
                                },
                                modifier = imageModifier
                            )
                        }
                    }
                }

                // Bottom Product Details Bar (Name + Sale Price + Available Stock)
                Surface(
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                    color = Color(0xCC121826),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = data.productName,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("image_preview_product_name")
                        )

                        if (data.retailPrice != null || data.stockQuantity != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (data.retailPrice != null) {
                                    Text(
                                        text = "سعر البيع: ${FormatUtils.formatCurrency(data.retailPrice)}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                        color = BrandOrange,
                                        modifier = Modifier.testTag("image_preview_price")
                                    )
                                }
                                if (data.stockQuantity != null) {
                                    val isOut = data.stockQuantity <= 0
                                    val isLow = data.stockQuantity in 1..4
                                    val badgeBg = when {
                                        isOut -> AlertError
                                        isLow -> WarningAmber
                                        else -> Color.White.copy(alpha = 0.18f)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(99.dp),
                                        color = badgeBg,
                                        modifier = Modifier.testTag("image_preview_stock")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Inventory2,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = if (isOut) "نفد" else "المتوفر: ${data.stockQuantity}",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = Color.White,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
