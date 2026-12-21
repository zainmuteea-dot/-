package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.ProductEntity
import com.example.ui.util.FormatUtils

@Composable
fun ProductsProfitTable(
    products: List<ProductEntity>,
    onSellClick: (ProductEntity) -> Unit,
    onEditClick: (ProductEntity) -> Unit,
    categoryLabelResolver: (ProductEntity) -> String = { it.categoryDisplayLabel },
    modifier: Modifier = Modifier
) {
    val horizontalScrollState = rememberScrollState()

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(horizontalScrollState)
        ) {
            // Header Row
            Row(
                modifier = Modifier
                    .background(
                        androidx.compose.ui.graphics.Brush.horizontalGradient(
                            listOf(
                                com.example.ui.theme.EmeraldDeep,
                                com.example.ui.theme.EmeraldPrimary,
                                com.example.ui.theme.EmeraldVibrant
                            )
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TableHeaderCell(text = "الصنف", width = 148.dp, alignment = Alignment.CenterStart)
                TableHeaderCell(text = "القسم", width = 104.dp)
                TableHeaderCell(text = "الشراء", width = 88.dp)
                TableHeaderCell(text = "التجزئة", width = 88.dp)
                TableHeaderCell(text = "الربح", width = 88.dp)
                TableHeaderCell(text = "نسبة الربح", width = 86.dp)
                TableHeaderCell(text = "المخزون", width = 76.dp)
                TableHeaderCell(text = "إجراء", width = 92.dp)
            }

            products.forEachIndexed { index, product ->
                val rowBg = when {
                    product.stockQuantity == 0 -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
                    product.isLowStock -> com.example.ui.theme.WarningAmberContainer.copy(alpha = 0.35f)
                    index % 2 == 1 -> MaterialTheme.colorScheme.background
                    else -> MaterialTheme.colorScheme.surface
                }

                Row(
                    modifier = Modifier
                        .background(rowBg)
                        .clickable { onEditClick(product) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.width(148.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Column {
                            Text(
                                text = product.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (product.barcode.isNotBlank()) {
                                Text(
                                    text = product.barcode,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.width(104.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CategoryBadge(categoryLabel = categoryLabelResolver(product))
                    }

                    TableValueCell(
                        text = FormatUtils.formatNumber(product.wholesalePrice),
                        width = 88.dp
                    )
                    TableValueCell(
                        text = FormatUtils.formatNumber(product.retailPrice),
                        width = 88.dp,
                        fontWeight = FontWeight.SemiBold
                    )
                    TableValueCell(
                        text = FormatUtils.formatNumber(product.unitProfit),
                        width = 88.dp,
                        color = if (product.unitProfit >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        modifier = Modifier.width(86.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = if (product.profitMarginPercent >= 0) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.errorContainer
                            },
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = FormatUtils.formatPercent(product.profitMarginPercent),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (product.profitMarginPercent >= 0) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier.width(76.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val qtyColor = when {
                            product.stockQuantity <= 0 -> MaterialTheme.colorScheme.error
                            product.isLowStock -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                        Text(
                            text = "${product.stockQuantity}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = qtyColor
                        )
                    }

                    Row(
                        modifier = Modifier.width(96.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onSellClick(product) },
                            enabled = product.stockQuantity > 0,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PointOfSale,
                                contentDescription = "بيع ${product.name}",
                                tint = if (product.stockQuantity > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            )
                        }
                        IconButton(
                            onClick = { onEditClick(product) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "تعديل ${product.name}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            }

            // Summary Totals Footer Row
            if (products.isNotEmpty()) {
                val totalStockCost = products.sumOf { it.totalStockWholesaleValue }
                val totalRetailValue = products.sumOf { it.totalStockRetailValue }
                val totalExpectedProfit = products.sumOf { it.totalExpectedProfit }
                val totalUnits = products.sumOf { it.stockQuantity }
                val avgMargin = if (totalStockCost > 0.0) (totalExpectedProfit / totalStockCost) * 100.0 else 0.0

                Row(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.width(148.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = "إجمالي المخزون (${products.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    TableValueCell(
                        text = "—",
                        width = 104.dp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    TableValueCell(
                        text = FormatUtils.formatNumber(totalStockCost),
                        width = 88.dp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold
                    )
                    TableValueCell(
                        text = FormatUtils.formatNumber(totalRetailValue),
                        width = 88.dp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold
                    )
                    TableValueCell(
                        text = FormatUtils.formatNumber(totalExpectedProfit),
                        width = 88.dp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    TableValueCell(
                        text = FormatUtils.formatPercent(avgMargin),
                        width = 86.dp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    TableValueCell(
                        text = "$totalUnits",
                        width = 76.dp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold
                    )
                    Box(modifier = Modifier.width(92.dp))
                }
            }
        }
    }
}

@Composable
private fun TableHeaderCell(
    text: String,
    width: Dp,
    alignment: Alignment = Alignment.Center
) {
    Box(
        modifier = Modifier
            .width(width)
            .heightIn(min = 24.dp),
        contentAlignment = alignment
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TableValueCell(
    text: String,
    width: Dp,
    color: Color = MaterialTheme.colorScheme.onSurface,
    fontWeight: FontWeight = FontWeight.Normal
) {
    Box(
        modifier = Modifier.width(width),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = fontWeight),
            color = color,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
