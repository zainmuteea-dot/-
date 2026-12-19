package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SoldPeriodFilter
import com.example.data.model.SoldProductSummary
import com.example.data.model.SoldProductsCalculator
import com.example.ui.StoreUiState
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
import com.example.ui.theme.BrandOutline
import com.example.ui.theme.BrandSurface
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.WarningAmber
import com.example.ui.util.FormatUtils

@Composable
fun SoldProductsScreen(
    uiState: StoreUiState,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBackClick)

    var selectedPeriod by remember { mutableStateOf(SoldPeriodFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }

    val report = remember(uiState.shopSales, uiState.allProducts, selectedPeriod, searchQuery) {
        SoldProductsCalculator.calculate(
            sales = uiState.shopSales,
            products = uiState.allProducts,
            period = selectedPeriod,
            searchQuery = searchQuery
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(BrandBackground)
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .testTag("sold_products_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
        ) {
            // Top Bar
            Surface(
                color = BrandSurface,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier.testTag("sold_products_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "رجوع",
                            tint = BrandNavy
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "المباعة",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = BrandNavy,
                            maxLines = 1
                        )
                        Text(
                            text = "مرتبة من الأكثر مبيعًا • ${report.items.size} صنف",
                            style = MaterialTheme.typography.labelSmall,
                            color = BrandMutedText,
                            maxLines = 1
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Summary Strip (Quantity Sold, Total Sales Amount, Total Profit)
                item(key = "sold_summary") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sold_products_summary_row"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SoldSummaryMetricCard(
                            label = "الكمية المباعة",
                            value = "${report.totalQuantitySold}",
                            icon = Icons.Filled.ShoppingBag,
                            accentColor = BrandNavy,
                            containerColor = BrandSurface,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sold_total_qty_card")
                        )
                        SoldSummaryMetricCard(
                            label = "إجمالي المبيعات",
                            value = FormatUtils.formatCurrency(report.totalSalesAmount),
                            icon = Icons.Filled.Payments,
                            accentColor = BrandOrange,
                            containerColor = BrandOrangeTint,
                            modifier = Modifier
                                .weight(1.15f)
                                .testTag("sold_total_amount_card")
                        )
                        SoldSummaryMetricCard(
                            label = "إجمالي الربح",
                            value = FormatUtils.formatCurrency(report.totalProfit),
                            icon = Icons.AutoMirrored.Filled.TrendingUp,
                            accentColor = if (report.totalProfit < 0.0) AlertError else BrandBlue,
                            containerColor = if (report.totalProfit < 0.0) AlertError.copy(alpha = 0.1f) else BrandBlueTint,
                            modifier = Modifier
                                .weight(1.15f)
                                .testTag("sold_total_profit_card")
                        )
                    }
                }

                // Period Filter Chips: Today / This Week / This Month / All
                item(key = "sold_period_filters") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sold_period_filter_row")
                    ) {
                        items(SoldPeriodFilter.entries, key = { it.name }) { period ->
                            val isSelected = selectedPeriod == period
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedPeriod = period },
                                label = {
                                    Text(
                                        text = period.arabicLabel,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        maxLines = 1
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = BrandSurface,
                                    labelColor = BrandNavy,
                                    selectedContainerColor = BrandOrange,
                                    selectedLabelColor = Color.White
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = SoftBorder,
                                    selectedBorderColor = BrandOrange
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("sold_period_${period.name.lowercase()}")
                            )
                        }
                    }
                }

                // Search by Name or Barcode
                item(key = "sold_search_box") {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                text = "بحث بالاسم أو الباركود...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = BrandMutedText
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                tint = BrandBlue
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Filled.Clear,
                                        contentDescription = "مسح البحث",
                                        tint = BrandMutedText
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = BrandSurface,
                            unfocusedContainerColor = BrandSurface,
                            focusedBorderColor = BrandBlue,
                            unfocusedBorderColor = BrandOutline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sold_products_search_input")
                    )
                }

                if (report.items.isEmpty()) {
                    item(key = "sold_empty_state") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = BrandSurface,
                            border = BorderStroke(1.dp, SoftBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Inventory2,
                                    contentDescription = null,
                                    tint = BrandBlue.copy(alpha = 0.6f),
                                    modifier = Modifier.size(46.dp)
                                )
                                Text(
                                    text = if (searchQuery.isNotBlank()) {
                                        "لا توجد أصناف مباعة تطابق البحث"
                                    } else {
                                        "لا توجد مبيعات مسجلة في (${selectedPeriod.arabicLabel})"
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = BrandNavy,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "أي عملية بيع مكتملة ستظهر هنا مباشرة مع الكمية والربح.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrandMutedText,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = report.items,
                        key = { idx, item -> "${item.productId}_${item.productName}_$idx" }
                    ) { index, item ->
                        SoldProductCard(
                            rank = index + 1,
                            item = item
                        )
                    }
                }

                item(key = "sold_bottom_spacer") {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun SoldSummaryMetricCard(
    label: String,
    value: String,
    icon: ImageVector,
    accentColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = BrandMutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp
                ),
                color = BrandNavy,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun SoldProductCard(
    rank: Int,
    item: SoldProductSummary
) {
    val isOutOfStock = item.remainingStock <= 0
    val isLowStock = item.remainingStock in 1..4
    val stockColor = when {
        isOutOfStock -> AlertError
        isLowStock -> WarningAmber
        else -> BrandBlue
    }
    val stockBg = when {
        isOutOfStock -> AlertError.copy(alpha = 0.12f)
        isLowStock -> WarningAmber.copy(alpha = 0.14f)
        else -> BrandBlueTint
    }
    val isUnitProfitNeg = item.unitProfit < 0.0
    val isTotalProfitNeg = item.totalProfit < 0.0

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = BrandSurface,
        border = BorderStroke(1.dp, SoftBorder),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sold_product_card_${item.productId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Row: Thumbnail + Name + Category + Rank Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ProductThumbnail(
                    imageUrl = item.imageSource,
                    category = item.category,
                    productName = item.productName,
                    size = 54.dp,
                    imageVersion = item.imageVersion
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = item.productName,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = BrandNavy,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (rank == 1) BrandOrange else BrandBlueTint
                        ) {
                            Text(
                                text = "#$rank",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = if (rank == 1) Color.White else BrandNavy,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CategoryBadge(categoryLabel = item.categoryLabel)
                        if (item.barcode.isNotBlank()) {
                            Text(
                                text = item.barcode,
                                style = MaterialTheme.typography.labelSmall,
                                color = BrandMutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Sold Quantity & Remaining Stock Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = BrandOrangeTint,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "انباع",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = BrandMutedText
                        )
                        Text(
                            text = "${item.quantitySold}",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = BrandOrange
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = stockBg,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "باقي",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = stockColor
                        )
                        Text(
                            text = if (isOutOfStock) "نفد (0)" else "${item.remainingStock}",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = stockColor
                        )
                    }
                }
            }

            // Retail & Wholesale Price Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "سعر البيع: ${FormatUtils.formatCurrency(item.retailPrice)}",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = BrandNavy,
                    maxLines = 1
                )
                Text(
                    text = "سعر الجملة: ${FormatUtils.formatCurrency(item.wholesalePrice)}",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = BrandBlue,
                    maxLines = 1
                )
            }

            // Unit Profit & Total Profit Row
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = BrandBackground,
                border = BorderStroke(1.dp, SoftBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ربح الحبة: ${FormatUtils.formatCurrency(item.unitProfit)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (isUnitProfitNeg) AlertError else BrandNavy,
                        maxLines = 1
                    )
                    Text(
                        text = "إجمالي الربح: ${FormatUtils.formatCurrency(item.totalProfit)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = if (isTotalProfitNeg) AlertError else BrandBlue,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
