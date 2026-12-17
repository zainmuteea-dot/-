package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.local.ProductEntity
import com.example.data.model.ProductCategory
import com.example.ui.CartLineUi
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.theme.WarningAmberOnContainer
import com.example.ui.util.FormatUtils
import java.io.File

enum class CashierFilterCategory(val label: String) {
    ALL("الكل"),
    NOTEBOOKS("دفاتر"),
    PENS("أقلام"),
    STATIONERY("أدوات مكتبية"),
    BAGS("حقائب"),
    TOYS_GIFTS("ألعاب وهدايا"),
    ELECTRONICS("إلكترونيات");

    fun matches(product: ProductEntity): Boolean {
        val nameLower = product.name.lowercase()
        return when (this) {
            ALL -> true
            NOTEBOOKS -> listOf("دفتر", "دفاتر", "كراس", "ملاحظات", "ورق", "مذكرة", "مذكره", "notebook")
                .any { nameLower.contains(it) }
            PENS -> listOf("قلم", "أقلام", "اقلام", "حبر", "رصاص", "تحديد", "ألوان", "الوان", "pen", "pencil")
                .any { nameLower.contains(it) }
            STATIONERY -> product.categoryEnum == ProductCategory.STATIONERY
            BAGS -> listOf("حقيبة", "حقيبه", "حقائب", "شنطة", "شنطه", "مقلمة", "مقلمه", "bag", "backpack")
                .any { nameLower.contains(it) }
            TOYS_GIFTS -> product.categoryEnum == ProductCategory.TOYS ||
                listOf("لعبة", "لعبه", "ألعاب", "العاب", "دمية", "دميه", "هدية", "هديه", "دب", "toy", "gift")
                    .any { nameLower.contains(it) }
            ELECTRONICS -> product.categoryEnum == ProductCategory.ELECTRONICS ||
                listOf("حاسبة", "حاسبه", "شاحن", "سماعة", "سماعه", "بطارية", "كابل", "إلكترون", "الكترون")
                    .any { nameLower.contains(it) }
        }
    }
}

@Composable
fun CashierProductCard(
    product: ProductEntity,
    cartLine: CartLineUi?,
    onAddClick: () -> Unit,
    onDecrementClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isOutOfStock = product.stockQuantity <= 0
    val isInCart = cartLine != null && cartLine.quantity > 0
    val cardBorderColor = when {
        isInCart -> MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (isInCart) 1.5.dp else 1.dp, cardBorderColor),
        shadowElevation = if (isInCart) 4.dp else 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("cashier_product_card_${product.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Product Photo Area + Added-Count Badge
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                val hasPhoto = !product.imagePath.isNullOrBlank() && File(product.imagePath).exists()
                if (hasPhoto) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(File(product.imagePath!!))
                            .crossfade(true)
                            .build(),
                        contentDescription = product.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    val icon = when (product.categoryEnum) {
                        ProductCategory.STATIONERY -> Icons.Filled.EditNote
                        ProductCategory.ELECTRONICS -> Icons.Filled.Devices
                        ProductCategory.TOYS -> Icons.Filled.ChildCare
                    }
                    val iconTint = when (product.categoryEnum) {
                        ProductCategory.STATIONERY -> MaterialTheme.colorScheme.primary
                        ProductCategory.ELECTRONICS -> MaterialTheme.colorScheme.secondary
                        ProductCategory.TOYS -> MaterialTheme.colorScheme.tertiary
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.size(54.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = product.name,
                                tint = iconTint,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                }

                // Floating Cart Count Badge
                if (isInCart && cartLine != null) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primary,
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .testTag("cashier_card_badge_${product.id}")
                    ) {
                        val badgeLabel = if (cartLine.isPack) {
                            "${cartLine.quantity} باكت"
                        } else {
                            "${cartLine.quantity}"
                        }
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Product Title (2-line fixed height for uniform 2-column grid alignment)
            Text(
                text = product.name,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Unit Price & Pack Price Rows
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "سعر المفرد",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Text(
                        text = "${FormatUtils.formatNumber(product.retailPrice)} ر.ي",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val packLabel = if (product.packSize > 1) {
                        "سعر الباكت (${product.packSize})"
                    } else {
                        "سعر الباكت"
                    }
                    Text(
                        text = packLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(4.dp))
                    val hasPackDisplay = product.packPrice > 0.0 || product.packSize > 1
                    Text(
                        text = if (hasPackDisplay) {
                            "${FormatUtils.formatNumber(product.effectivePackPrice)} ر.ي"
                        } else {
                            "—"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (hasPackDisplay) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        },
                        maxLines = 1
                    )
                }
            }

            // Stock Badge Pill (Mint = healthy, Orange = low 1..4, Gray = 0)
            CashierStockPill(stockQuantity = product.stockQuantity)

            // Bottom Action Area: Out-of-stock | Sell Button | In-Card +/- Stepper
            when {
                isOutOfStock -> {
                    Button(
                        onClick = {},
                        enabled = false,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("cashier_out_of_stock_${product.id}")
                    ) {
                        Text(
                            text = "نفد",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Filled.ShoppingCart,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }

                isInCart && cartLine != null -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onDecrementClick,
                                modifier = Modifier.testTag("cashier_card_dec_${product.id}")
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.Remove,
                                            contentDescription = "إنقاص الكمية",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "${cartLine.quantity}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (cartLine.isPack) {
                                    Text(
                                        text = "باكت",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            IconButton(
                                onClick = onAddClick,
                                modifier = Modifier.testTag("cashier_card_inc_${product.id}")
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = "زيادة الكمية",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    Button(
                        onClick = onAddClick,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("cashier_sell_button_${product.id}")
                    ) {
                        Text(
                            text = "بيع",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Filled.ShoppingCart,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                    }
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
        isOut -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
        isLow -> WarningAmberContainer
        else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    }
    val contentColor = when {
        isOut -> MaterialTheme.colorScheme.onSurfaceVariant
        isLow -> WarningAmberOnContainer
        else -> MaterialTheme.colorScheme.primary
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (isLow) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(WarningAmber)
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Inventory2,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = "متوفر: $stockQuantity",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = contentColor,
                maxLines = 1
            )
        }
    }
}
