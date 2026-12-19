package com.example.ui.screens

import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
        STATIONERY -> product.categoryEnum == ProductCategory.STATIONERY
        ELECTRONICS -> product.categoryEnum == ProductCategory.ELECTRONICS
        TOYS -> product.categoryEnum == ProductCategory.TOYS
    }
}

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
    val cardBorderColor = when {
        isInCart -> BrandOrange
        else -> BrandOutline
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = BrandSurface,
        border = BorderStroke(if (isInCart) 1.5.dp else 1.dp, cardBorderColor),
        shadowElevation = if (isOutOfStock) 0.dp else if (isInCart) 5.dp else 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (isOutOfStock) 0.52f else 1f)
            .testTag("cashier_product_card_${product.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Product Photo Area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(114.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(BrandBackground),
                contentAlignment = Alignment.Center
            ) {
                val base64Bitmap = com.example.ui.components.rememberDecodedBase64Bitmap(
                    product.resolvedImageBase64
                )
                val cloudImageUrl = product.resolvedImageUrl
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
                                    modifier = Modifier.size(52.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = fallbackIcon,
                                            contentDescription = null,
                                            tint = BrandBlue.copy(alpha = 0.5f),
                                            modifier = Modifier.size(26.dp)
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
                                    modifier = Modifier.size(56.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = fallbackIcon,
                                            contentDescription = product.name,
                                            tint = BrandBlue,
                                            modifier = Modifier.size(30.dp)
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
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = fallbackIcon,
                                contentDescription = product.name,
                                tint = BrandBlue,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                }

                // Floating Cart Count Badge (Orange)
                if (isInCart && cartLine != null) {
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = BrandOrange,
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .testTag("cashier_card_badge_${product.id}")
                    ) {
                        val badgeLabel = when {
                            cartLine.isPack -> "${cartLine.quantity} باكت"
                            cartLine.isWholesalePrice -> "${cartLine.quantity} جملة"
                            else -> "${cartLine.quantity}"
                        }
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Product Title (Navy #0B2A5B)
            Text(
                text = product.name,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = BrandNavy,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Selling Price, Wholesale Price & Profit (visible to BOTH Manager & Cashier)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "سعر البيع",
                        style = MaterialTheme.typography.labelSmall,
                        color = BrandMutedText,
                        maxLines = 1
                    )
                    Text(
                        text = FormatUtils.formatCurrency(product.retailPrice),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = BrandOrange,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val effectiveWholesale = if (product.wholesalePrice > 0.0) {
                    product.wholesalePrice
                } else {
                    product.wholesaleSalePrice
                }
                val unitProfit = product.retailPrice - effectiveWholesale
                val isNegativeProfit = unitProfit < 0.0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cashier_card_wholesale_price_${product.id}"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "الجملة:",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = BrandMutedText,
                        maxLines = 1
                    )
                    Text(
                        text = FormatUtils.formatCurrency(effectiveWholesale),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = BrandBlue,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cashier_card_profit_${product.id}"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "الربح:",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isNegativeProfit) AlertError else BrandMutedText,
                        maxLines = 1
                    )
                    Text(
                        text = FormatUtils.formatCurrency(unitProfit),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isNegativeProfit) AlertError else BrandNavy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Available Stock Badge Pill
            CashierStockPill(stockQuantity = product.stockQuantity)

            // Bottom Action Area: 50/50 Row — "إضافة" (or Stepper) & "بيع" (Direct Single-Unit Sale)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when {
                    isOutOfStock -> {
                        Button(
                            onClick = {},
                            enabled = false,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                disabledContainerColor = AlertError.copy(alpha = 0.14f),
                                disabledContentColor = AlertError
                            ),
                            contentPadding = PaddingValues(horizontal = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("cashier_out_of_stock_${product.id}")
                        ) {
                            Text(
                                text = "نفد",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1
                            )
                        }
                    }

                    isInCart && cartLine != null -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = BrandOrangeTint,
                            border = BorderStroke(1.dp, BrandOrange.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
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
                                        .testTag("cashier_card_dec_${product.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Remove,
                                        contentDescription = "إنقاص الكمية",
                                        tint = BrandNavy,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = "${cartLine.quantity}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                                    color = BrandNavy,
                                    maxLines = 1
                                )
                                IconButton(
                                    onClick = onAddClick,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("cashier_card_inc_${product.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = "زيادة الكمية",
                                        tint = BrandOrange,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        Button(
                            onClick = onAddClick,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BrandOrange,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("cashier_sell_button_${product.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ShoppingCart,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "إضافة",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1
                            )
                        }
                    }
                }

                Button(
                    onClick = onDirectSellClick,
                    enabled = !isOutOfStock,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandBlue,
                        contentColor = Color.White,
                        disabledContainerColor = BrandBlueTint,
                        disabledContentColor = BrandMutedText
                    ),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("cashier_direct_sell_button_${product.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PointOfSale,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = "بيع",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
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
        isOut -> AlertError.copy(alpha = 0.14f)
        isLow -> WarningAmber.copy(alpha = 0.16f)
        else -> BrandBlueTint
    }
    val contentColor = when {
        isOut -> AlertError
        isLow -> WarningAmber
        else -> BrandNavy
    }

    Surface(
        shape = RoundedCornerShape(99.dp),
        color = bgColor,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Inventory2,
                contentDescription = null,
                tint = if (isOut) AlertError else if (isLow) WarningAmber else BrandBlue,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = if (isOut) "نفد" else "المتوفر: $stockQuantity",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = contentColor,
                maxLines = 1
            )
        }
    }
}
