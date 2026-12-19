package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.SaleEntity
import com.example.data.model.SoldProductSummary
import com.example.data.model.SoldProductsCalculator
import com.example.ui.components.CategoryBadge
import com.example.ui.components.ProductThumbnail
import com.example.ui.theme.AlertError
import com.example.ui.theme.BrandBackground
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandBlueTint
import com.example.ui.theme.BrandMutedText
import com.example.ui.theme.BrandNavy
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.BrandOrangeTint
import com.example.ui.theme.BrandSurface
import com.example.ui.theme.SoftBorder
import com.example.ui.util.FormatUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoldProductDetailsSheet(
    summary: SoldProductSummary,
    isManager: Boolean,
    currentCashierKey: String,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BrandSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("sold_product_details_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Product Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ProductThumbnail(
                    imageUrl = summary.imageSource,
                    category = summary.category,
                    productName = summary.productName,
                    size = 54.dp,
                    imageVersion = summary.imageVersion,
                    previewRetailPrice = summary.retailPrice,
                    previewStockQuantity = summary.remainingStock,
                    enableImagePreview = true
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = summary.productName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = BrandNavy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CategoryBadge(categoryLabel = summary.categoryLabel)
                        Text(
                            text = "${summary.sales.size} عملية",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = BrandMutedText
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("sold_details_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "إغلاق",
                        tint = BrandNavy
                    )
                }
            }

            // Summary strip for this product
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SheetStatPill(
                    label = "الكمية المباعة",
                    value = "${summary.quantitySold}",
                    containerColor = BrandOrangeTint,
                    valueColor = BrandOrange,
                    modifier = Modifier.weight(1f)
                )
                SheetStatPill(
                    label = "المبيعات",
                    value = FormatUtils.formatCurrency(summary.totalSalesAmount),
                    containerColor = BrandBackground,
                    valueColor = BrandNavy,
                    modifier = Modifier.weight(1.2f)
                )
                SheetStatPill(
                    label = "الربح",
                    value = FormatUtils.formatCurrency(summary.totalProfit),
                    containerColor = if (summary.totalProfit < 0.0) AlertError.copy(alpha = 0.1f) else BrandBlueTint,
                    valueColor = if (summary.totalProfit < 0.0) AlertError else BrandBlue,
                    modifier = Modifier.weight(1.2f)
                )
            }

            HorizontalDivider(color = SoftBorder)

            Text(
                text = "تفاصيل عمليات البيع",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = BrandNavy
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .testTag("sold_details_transactions_list"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                items(
                    items = summary.sales,
                    key = { "${it.id}_${it.soldAt}_${it.quantitySold}" }
                ) { sale ->
                    val rawKey = SoldProductsCalculator.normalizeCashierKey(sale.cashierName)
                    val isSelf = currentCashierKey.isNotBlank() && rawKey == currentCashierKey
                    val displayCashier = if (isManager || isSelf) {
                        val base = SoldProductsCalculator.formatCashierDisplayName(sale.cashierName)
                        if (!isManager && isSelf) "$base (أنت)" else base
                    } else {
                        "كاشير آخر"
                    }
                    SaleTransactionRow(
                        sale = sale,
                        cashierDisplayName = displayCashier
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetStatPill(
    label: String,
    value: String,
    containerColor: Color,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = BrandMutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SaleTransactionRow(
    sale: SaleEntity,
    cashierDisplayName: String
) {
    val isReturn = sale.quantitySold < 0
    val isProfitNeg = sale.totalProfit < 0.0
    val rowBg = if (isReturn) AlertError.copy(alpha = 0.07f) else BrandBackground
    val rowBorder = if (isReturn) AlertError.copy(alpha = 0.30f) else SoftBorder

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = rowBg,
        border = BorderStroke(1.dp, rowBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Line 1: Cashier Name + Date & Time
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = null,
                        tint = if (isReturn) AlertError else BrandBlue,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = cashierDisplayName,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = BrandNavy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = BrandMutedText,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = FormatUtils.formatDateTime(sale.soldAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = BrandMutedText,
                        maxLines = 1
                    )
                }
            }

            // Line 2: Quantity + Sale Price + Profit
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isReturn) {
                        "مرتجع: ${sale.quantitySold}"
                    } else {
                        "الكمية: ${sale.quantitySold}"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isReturn) AlertError else BrandOrange,
                    maxLines = 1
                )
                Text(
                    text = "سعر البيع: ${FormatUtils.formatCurrency(sale.unitRetailPrice)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = BrandNavy,
                    maxLines = 1
                )
                Text(
                    text = "الربح: ${FormatUtils.formatCurrency(sale.totalProfit)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = if (isProfitNeg) AlertError else BrandBlue,
                    maxLines = 1
                )
            }
        }
    }
}
