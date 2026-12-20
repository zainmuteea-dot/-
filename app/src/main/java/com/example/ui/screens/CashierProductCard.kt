package com.example.ui.screens

import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.local.ProductEntity
import com.example.data.model.ProductCategory
import com.example.ui.CartLineUi
import com.example.ui.theme.AlertError
import com.example.ui.theme.BrandBackground
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandBlueTint
import com.example.ui.theme.BrandMutedText
import com.example.ui.theme.BrandNavy
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.BrandOrangeTint
import com.example.ui.theme.BrandOutline
import com.example.ui.theme.BrandSurface
import com.example.ui.theme.WarningAmber
import com.example.ui.util.FormatUtils

enum class CashierFilterCategory(val label: String) {
    ALL("الكل"),
    STATIONERY("أدوات مكتبية"),
    ELECTRONICS("إلكترونيات"),
    TOYS("ألعاب");

    fun matches(product: ProductEntity): Boolean = when (this) {
        ALL -> true
        STATIONERY -> ProductCategory.fromStorageKeyOrNull(product.category) == ProductCategory.STATIONERY
        ELECTRONICS -> ProductCategory.fromStorageKeyOrNull(product.category) == ProductCategory.ELECTRONICS
        TOYS -> ProductCategory.fromStorageKeyOrNull(product.category) == ProductCategory.TOYS
    }
}

private val CompactCardHeight = 196.dp
private val CompactImageHeight = 76.dp
private val CompactButtonHeight = 38.dp

@Composable
fun CashierProductCard(
    product: ProductEntity,
    cartLine: CartLineUi?,
    onAddClick: () -> Unit,
    onDecrementClick: () -> Unit,
    onDirectSellClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isOutOfStock = product.stockQuantity <= 0
    val isInCart = cartLine != null && cartLine.quantity > 0
    val cardBorderColor = if (isInCart) BrandOrange else BrandOutline

    val effectiveWholesale = if (product.wholesalePrice > 0.0) {
        product.wholesalePrice
    } else {
        product.wholesaleSalePrice
    }
    val unitProfit = product.retailPrice - effectiveWholesale
    val isNegativeProfit = unitProfit < 0.0

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = BrandSurface,
        border = BorderStroke(if (isInCart) 1.5.dp else 1.dp, cardBorderColor),
        shadowElevation = if (isOutOfStock) 0.dp else if (isInCart) 4.dp else 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(CompactCardHeight)
            .alpha(if (isOutOfStock) 0.56f else 1f)
            .testTag("cashier_product_card_${product.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(7.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Short fixed-height cropped photo + overlaid stock & cart badges
            val previewController = com.example.ui.components.LocalProductImagePreview.current
            val base64Bitmap = com.example.ui.components.rememberDecodedBase64Bitmap(
                product.resolvedImageBase64
            )
            val cloudImageUrl = product.resolvedImageUrl
            val previewSource = product.resolvedDisplayImage?.trim()?.takeIf { it.isNotEmpty() }
            val hasRealImage = base64Bitmap != null || cloudImageUrl != null
            val imageClickModifier = if (hasRealImage && previewController != null && previewSource != null) {
                Modifier.clickable {
                    previewController.openIfValid(
                        imageSource = previewSource,
                        imageVersion = product.updatedAt,
                        productName = product.name,
                        retailPrice = product.retailPrice,
                        stockQuantity = product.stockQuantity
                    )
                }
            } else {
                Modifier
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(CompactImageHeight)
                    .clip(RoundedCornerShape(12.dp))
                    .background(BrandBackground)
                    .then(imageClickModifier)
                    .testTag("cashier_card_image_${product.id}"),
                contentAlignment = Alignment.Center
            ) {
                val fallbackIcon = when (product.categoryEnum) {
                    ProductCategory.STATIONERY -> Icons.Filled.EditNote
                    ProductCategory.ELECTRONICS -> Icons.Filled.Devices
                    ProductCategory.TOYS -> Icons.Filled.ChildCare
                }
                if (base64Bitmap != null) {
                    Image(
                        bitmap = base64Bitmap,
                        contentDescription = product.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (cloudImageUrl != null) {
                    SubcomposeAsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(cloudImageUrl)
                            .memoryCacheKey(
                                com.example.ui.components.productImageCacheKey(cloudImageUrl, product.updatedAt)
                            )
                            .diskCacheKey(
                                com.example.ui.components.productImageCacheKey(cloudImageUrl, product.updatedAt)
                            )
                            .crossfade(true)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .build(),
                        contentDescription = product.name,
                        contentScale = ContentScale.Crop,
                        onError = { state ->
                            Log.e(
                                "CashierProductCard",
                                "Failed loading image for product ${product.id} '${product.name}'",
                                state.result.throwable
                            )
                        },
                        loading = {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Surface(
                                    shape = CircleShape,
                                    color = BrandBlueTint.copy(alpha = 0.6f),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = fallbackIcon,
                                            contentDescription = null,
                                            tint = BrandBlue.copy(alpha = 0.5f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        },
                        error = {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Surface(
                                    shape = CircleShape,
                                    color = BrandBlueTint,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = fallbackIcon,
                                            contentDescription = product.name,
                                            tint = BrandBlue,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Surface(
                        shape = CircleShape,
                        color = BrandBlueTint,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = fallbackIcon,
                                contentDescription = product.name,
                                tint = BrandBlue,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Overlaid Stock Pill (bottom-end corner of the image)
                CashierStockPill(
                    stockQuantity = product.stockQuantity,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                )

                // Floating Cart Count Badge (Orange, top-start corner)
                if (isInCart && cartLine != null) {
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = BrandOrange,
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(4.dp)
                            .testTag("cashier_card_badge_${product.id}")
                    ) {
                        val badgeLabel = when {
                            cartLine.isPack -> "${cartLine.quantity} باكت"
                            cartLine.isWholesalePrice -> "${cartLine.quantity} جملة"
                            else -> "${cartLine.quantity}"
                        }
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 10.sp
                            ),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // 2. Single-line Product Title (uniform height, ellipsized)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = product.name,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        lineHeight = 15.sp
                    ),
                    color = BrandNavy,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 3. Prominent Retail Price + compact single-line Wholesale & Profit below it
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = FormatUtils.formatCurrency(product.retailPrice),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            lineHeight = 16.sp
                        ),
                        color = BrandOrange,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "جملة ${FormatUtils.formatNumber(effectiveWholesale)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            lineHeight = 12.sp
                        ),
                        color = BrandBlue,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cashier_card_wholesale_price_${product.id}")
                    )
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = BrandMutedText
                    )
                    Text(
                        text = "ربح ${FormatUtils.formatNumber(unitProfit)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            lineHeight = 12.sp
                        ),
                        color = if (isNegativeProfit) AlertError else BrandNavy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cashier_card_profit_${product.id}")
                    )
                }
            }

            // 4. Compact 50/50 Action Row: "إضافة" (or Stepper) & "بيع" (Direct Single-Unit Sale)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(CompactButtonHeight),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when {
                    isOutOfStock -> {
                        Button(
                            onClick = {},
                            enabled = false,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                disabledContainerColor = AlertError.copy(alpha = 0.14f),
                                disabledContentColor = AlertError
                            ),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("cashier_out_of_stock_${product.id}")
                        ) {
                            Text(
                                text = "نفد",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp
                                ),
                                maxLines = 1
                            )
                        }
                    }

                    isInCart && cartLine != null -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = BrandOrangeTint,
                            border = BorderStroke(1.dp, BrandOrange.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = onDecrementClick,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .testTag("cashier_card_dec_${product.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Remove,
                                        contentDescription = "إنقاص الكمية",
                                        tint = BrandNavy,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Text(
                                    text = "${cartLine.quantity}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.sp
                                    ),
                                    color = BrandNavy,
                                    maxLines = 1
                                )
                                IconButton(
                                    onClick = onAddClick,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .testTag("cashier_card_inc_${product.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = "زيادة الكمية",
                                        tint = BrandOrange,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        Button(
                            onClick = onAddClick,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BrandOrange,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("cashier_sell_button_${product.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ShoppingCart,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "إضافة",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }

                Button(
                    onClick = onDirectSellClick,
                    enabled = !isOutOfStock,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandBlue,
                        contentColor = Color.White,
                        disabledContainerColor = BrandBlueTint,
                        disabledContentColor = BrandMutedText
                    ),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("cashier_direct_sell_button_${product.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PointOfSale,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = "بيع",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun CashierStockPill(
    stockQuantity: Int,
    modifier: Modifier = Modifier
) {
    val isOut = stockQuantity <= 0
    val isLow = stockQuantity in 1..4
    val bgColor = when {
        isOut -> AlertError.copy(alpha = 0.94f)
        isLow -> WarningAmber.copy(alpha = 0.95f)
        else -> BrandNavy.copy(alpha = 0.86f)
    }

    Surface(
        shape = RoundedCornerShape(99.dp),
        color = bgColor,
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.65f)),
        shadowElevation = 2.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Inventory2,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(10.dp)
            )
            Text(
                text = if (isOut) "نفد" else "متوفر: $stockQuantity",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.5.sp,
                    lineHeight = 11.sp
                ),
                color = Color.White,
                maxLines = 1
            )
        }
    }
}
