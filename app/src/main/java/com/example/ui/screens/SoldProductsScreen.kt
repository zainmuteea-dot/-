package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.RemainingProductSummary
import com.example.data.model.RemainingProductsCalculator
import com.example.data.model.SoldPeriodFilter
import com.example.data.model.SoldProductSummary
import com.example.data.model.SoldProductsCalculator
import com.example.data.model.SoldScreenTab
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
import com.example.ui.util.SoldProductsExporter

@Composable
fun SoldProductsScreen(
    uiState: StoreUiState,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    isManager: Boolean = true,
    currentUserDisplayName: String = "",
    shopName: String = "متجر المصنعة"
) {
    BackHandler(onBack = onBackClick)
    val context = LocalContext.current

    var activeTab by remember { mutableStateOf(SoldScreenTab.SOLD) }
    var selectedPeriod by remember { mutableStateOf(SoldPeriodFilter.ALL) }
    var selectedCashierKey by remember { mutableStateOf<String?>(null) }
    var showOutOfStockRemaining by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedProductForDetails by remember { mutableStateOf<SoldProductSummary?>(null) }

    val fallbackSeller = if (isManager) "المدير" else "الكاشير"
    val effectiveCurrentName = currentUserDisplayName.trim().ifBlank { fallbackSeller }
    val currentCashierKey = remember(effectiveCurrentName) {
        SoldProductsCalculator.normalizeCashierKey(effectiveCurrentName)
    }

    val cashierFilterOptions = remember(uiState.shopSales, isManager, effectiveCurrentName) {
        SoldProductsCalculator.buildCashierFilterOptions(
            sales = uiState.shopSales,
            isManager = isManager,
            currentUserDisplayName = effectiveCurrentName,
            currentUserSellerLabel = fallbackSeller
        )
    }

    val soldReport = remember(
        uiState.shopSales,
        uiState.allProducts,
        selectedPeriod,
        searchQuery,
        selectedCashierKey,
        isManager,
        currentCashierKey
    ) {
        SoldProductsCalculator.calculate(
            sales = uiState.shopSales,
            products = uiState.allProducts,
            period = selectedPeriod,
            searchQuery = searchQuery,
            cashierFilterKey = selectedCashierKey,
            isManager = isManager,
            currentCashierKey = currentCashierKey
        )
    }

    val remainingReport = remember(uiState.allProducts, searchQuery, showOutOfStockRemaining) {
        RemainingProductsCalculator.calculate(
            products = uiState.allProducts,
            searchQuery = searchQuery,
            includeOutOfStock = showOutOfStockRemaining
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
            // Top Bar + Two-Tab Segmented Switcher
            Surface(
                color = BrandSurface,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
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
                                text = activeTab.arabicLabel,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                                color = BrandNavy,
                                maxLines = 1
                            )
                            Text(
                                text = if (activeTab == SoldScreenTab.SOLD) {
                                    "مرتبة من الأكثر مبيعًا • ${soldReport.items.size} صنف"
                                } else {
                                    "مرتبة من الأقل كمية للأكثر • ${remainingReport.inStockProductCount} صنف متوفر"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = BrandMutedText,
                                maxLines = 1
                            )
                        }
                    }

                    // Two-button tab switcher: "الأصناف المباعة" / "الأصناف المتبقية"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SoldScreenTab.entries.forEach { tab ->
                            val isSelected = activeTab == tab
                            val tag = if (tab == SoldScreenTab.SOLD) {
                                "sold_tab_sold"
                            } else {
                                "sold_tab_remaining"
                            }
                            Surface(
                                onClick = { activeTab = tab },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) BrandOrange else BrandBackground,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isSelected) BrandOrange else SoftBorder
                                ),
                                shadowElevation = if (isSelected) 2.dp else 0.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag(tag)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = if (tab == SoldScreenTab.SOLD) {
                                            Icons.Filled.ShoppingBag
                                        } else {
                                            Icons.Filled.Inventory2
                                        },
                                        contentDescription = null,
                                        tint = if (isSelected) Color.White else BrandNavy,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = tab.arabicLabel,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                            fontSize = 13.sp
                                        ),
                                        color = if (isSelected) Color.White else BrandNavy,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Export & Share Action Row (PDF / Excel CSV / Text)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val result = if (activeTab == SoldScreenTab.SOLD) {
                                    SoldProductsExporter.createSoldPdfUri(context, soldReport, shopName, selectedPeriod.arabicLabel)
                                } else {
                                    SoldProductsExporter.createRemainingPdfUri(context, remainingReport, shopName)
                                }
                                result.onSuccess { uri ->
                                    SoldProductsExporter.shareFile(
                                        context = context,
                                        uri = uri,
                                        mimeType = "application/pdf",
                                        title = "تصدير ${activeTab.arabicLabel} (PDF)"
                                    )
                                }.onFailure { err ->
                                    Toast.makeText(context, "تعذّر التصدير: ${err.message ?: "خطأ"}", Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_sold_pdf_button")
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = {
                                val (prefix, csv) = if (activeTab == SoldScreenTab.SOLD) {
                                    "sold_products" to SoldProductsExporter.buildSoldCsvContent(soldReport, shopName, selectedPeriod.arabicLabel)
                                } else {
                                    "remaining_products" to SoldProductsExporter.buildRemainingCsvContent(remainingReport, shopName)
                                }
                                SoldProductsExporter.createCsvUri(context, prefix, csv).onSuccess { uri ->
                                    SoldProductsExporter.shareFile(
                                        context = context,
                                        uri = uri,
                                        mimeType = "text/csv",
                                        title = "تصدير ${activeTab.arabicLabel} (Excel)"
                                    )
                                }.onFailure { err ->
                                    Toast.makeText(context, "تعذّر التصدير: ${err.message ?: "خطأ"}", Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_sold_csv_button")
                        ) {
                            Icon(Icons.Filled.TableView, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Excel", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = {
                                val text = if (activeTab == SoldScreenTab.SOLD) {
                                    SoldProductsExporter.buildSoldShareText(soldReport, shopName, selectedPeriod.arabicLabel)
                                } else {
                                    SoldProductsExporter.buildRemainingShareText(remainingReport, shopName)
                                }
                                SoldProductsExporter.shareText(context, text, "مشاركة ${activeTab.arabicLabel}")
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("share_sold_text_button")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("مشاركة", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (activeTab == SoldScreenTab.SOLD) {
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
                                value = "${soldReport.totalQuantitySold}",
                                icon = Icons.Filled.ShoppingBag,
                                accentColor = BrandNavy,
                                containerColor = BrandSurface,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sold_total_qty_card")
                            )
                            SoldSummaryMetricCard(
                                label = "إجمالي المبيعات",
                                value = FormatUtils.formatCurrency(soldReport.totalSalesAmount),
                                icon = Icons.Filled.Payments,
                                accentColor = BrandOrange,
                                containerColor = BrandOrangeTint,
                                modifier = Modifier
                                    .weight(1.15f)
                                    .testTag("sold_total_amount_card")
                            )
                            SoldSummaryMetricCard(
                                label = "إجمالي الربح",
                                value = FormatUtils.formatCurrency(soldReport.totalProfit),
                                icon = Icons.AutoMirrored.Filled.TrendingUp,
                                accentColor = if (soldReport.totalProfit < 0.0) AlertError else BrandBlue,
                                containerColor = if (soldReport.totalProfit < 0.0) AlertError.copy(alpha = 0.1f) else BrandBlueTint,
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

                    // Cashier Filter Chips: "الكل" + cashiers (Manager sees all; Cashier sees own name)
                    item(key = "sold_cashier_filters") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sold_cashier_filter_row")
                        ) {
                            item(key = "cashier_all") {
                                val isSelected = selectedCashierKey == null
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedCashierKey = null },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Person,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = "الكل",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            maxLines = 1
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = BrandSurface,
                                        labelColor = BrandNavy,
                                        iconColor = BrandBlue,
                                        selectedContainerColor = BrandBlue,
                                        selectedLabelColor = Color.White,
                                        selectedLeadingIconColor = Color.White
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = SoftBorder,
                                        selectedBorderColor = BrandBlue
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("sold_cashier_filter_all")
                                )
                            }
                            items(cashierFilterOptions, key = { it.key }) { option ->
                                val isSelected = selectedCashierKey == option.key
                                val labelText = if (!isManager && option.isCurrentUser) {
                                    "${option.displayName} (مبيعاتي)"
                                } else {
                                    option.displayName
                                }
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedCashierKey = option.key },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Person,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = labelText,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            maxLines = 1
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = BrandSurface,
                                        labelColor = BrandNavy,
                                        iconColor = BrandBlue,
                                        selectedContainerColor = BrandBlue,
                                        selectedLabelColor = Color.White,
                                        selectedLeadingIconColor = Color.White
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = SoftBorder,
                                        selectedBorderColor = BrandBlue
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("sold_cashier_filter_${option.key}")
                                )
                            }
                        }
                    }
                } else {
                    // Remaining Products Summary Strip
                    item(key = "remaining_summary") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("remaining_products_summary_row"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SoldSummaryMetricCard(
                                label = "الأصناف المتبقية",
                                value = "${remainingReport.inStockProductCount}",
                                icon = Icons.Filled.Inventory2,
                                accentColor = BrandNavy,
                                containerColor = BrandSurface,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("remaining_count_card")
                            )
                            SoldSummaryMetricCard(
                                label = "إجمالي الكمية",
                                value = "${remainingReport.totalRemainingQuantity}",
                                icon = Icons.Filled.ShoppingBag,
                                accentColor = BrandOrange,
                                containerColor = BrandOrangeTint,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("remaining_qty_card")
                            )
                            SoldSummaryMetricCard(
                                label = "القيمة بالجملة",
                                value = FormatUtils.formatCurrency(remainingReport.totalRemainingWholesaleValue),
                                icon = Icons.Filled.Payments,
                                accentColor = BrandBlue,
                                containerColor = BrandBlueTint,
                                modifier = Modifier
                                    .weight(1.25f)
                                    .testTag("remaining_value_card")
                            )
                        }
                    }

                    // Toggle chip to show / hide out-of-stock (0 qty) items at the end of list
                    if (remainingReport.outOfStockProductCount > 0) {
                        item(key = "remaining_out_of_stock_toggle") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Start
                            ) {
                                FilterChip(
                                    selected = showOutOfStockRemaining,
                                    onClick = { showOutOfStockRemaining = !showOutOfStockRemaining },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (showOutOfStockRemaining) {
                                                Icons.Filled.Visibility
                                            } else {
                                                Icons.Filled.VisibilityOff
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = if (showOutOfStockRemaining) {
                                                "إخفاء النافدة (${remainingReport.outOfStockProductCount})"
                                            } else {
                                                "إظهار النافدة (${remainingReport.outOfStockProductCount})"
                                            },
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = BrandSurface,
                                        labelColor = AlertError,
                                        iconColor = AlertError,
                                        selectedContainerColor = AlertError.copy(alpha = 0.14f),
                                        selectedLabelColor = AlertError,
                                        selectedLeadingIconColor = AlertError
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = showOutOfStockRemaining,
                                        borderColor = AlertError.copy(alpha = 0.35f),
                                        selectedBorderColor = AlertError
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("remaining_toggle_out_of_stock")
                                )
                            }
                        }
                    }
                }

                // Shared Search Box (by Name or Barcode)
                item(key = "shared_search_box") {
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

                if (activeTab == SoldScreenTab.SOLD) {
                    if (soldReport.items.isEmpty()) {
                        item(key = "sold_empty_state") {
                            EmptyStateCard(
                                title = when {
                                    searchQuery.isNotBlank() -> "لا توجد أصناف مباعة تطابق البحث"
                                    selectedCashierKey != null -> "لا توجد مبيعات لهذا الكاشير في (${selectedPeriod.arabicLabel})"
                                    else -> "لا توجد مبيعات مسجلة في (${selectedPeriod.arabicLabel})"
                                },
                                subtitle = "أي عملية بيع مكتملة ستظهر هنا مباشرة مع اسم الكاشير والكمية والربح."
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = soldReport.items,
                            key = { idx, item -> "sold_${item.productId}_${item.productName}_$idx" }
                        ) { index, item ->
                            SoldProductCard(
                                rank = index + 1,
                                item = item,
                                isManager = isManager,
                                currentCashierKey = currentCashierKey,
                                onClick = { selectedProductForDetails = item }
                            )
                        }
                    }
                } else {
                    if (remainingReport.items.isEmpty()) {
                        item(key = "remaining_empty_state") {
                            EmptyStateCard(
                                title = if (searchQuery.isNotBlank()) {
                                    "لا توجد أصناف متبقية تطابق البحث"
                                } else {
                                    "لا توجد أصناف متوفرة في المخزون حاليًا"
                                },
                                subtitle = if (remainingReport.outOfStockProductCount > 0 && !showOutOfStockRemaining) {
                                    "يمكنك الضغط على «إظهار النافدة» لعرض الأصناف التي وصل مخزونها إلى صفر."
                                } else {
                                    "الأصناف المتوفرة ستظهر هنا مرتبة من الأقل كمية للأكثر."
                                }
                            )
                        }
                    } else {
                        items(
                            items = remainingReport.items,
                            key = { item -> "rem_${item.productId}_${item.productName}" }
                        ) { item ->
                            RemainingProductCard(item = item)
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    selectedProductForDetails?.let { summary ->
        SoldProductDetailsSheet(
            summary = summary,
            isManager = isManager,
            currentCashierKey = currentCashierKey,
            onDismiss = { selectedProductForDetails = null }
        )
    }
}

@Composable
private fun EmptyStateCard(
    title: String,
    subtitle: String
) {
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
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = BrandNavy,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = BrandMutedText,
                textAlign = TextAlign.Center
            )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SoldProductCard(
    rank: Int,
    item: SoldProductSummary,
    isManager: Boolean,
    currentCashierKey: String,
    onClick: () -> Unit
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
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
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
                    imageVersion = item.imageVersion,
                    previewRetailPrice = item.retailPrice,
                    previewStockQuantity = item.remainingStock,
                    enableImagePreview = true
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

            // Cashier Breakdown Chips (e.g., "أحمد باع 3", "محمد باع 2")
            if (item.cashierBreakdown.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item.cashierBreakdown.forEach { entry ->
                        val isSelf = !isManager &&
                            !entry.isOtherCashierGroup &&
                            entry.cashierKey == currentCashierKey
                        val text = when {
                            entry.isOtherCashierGroup -> "${entry.displayName} باعوا ${entry.quantitySold}"
                            isSelf -> "${entry.displayName} (أنت) باع ${entry.quantitySold}"
                            else -> "${entry.displayName} باع ${entry.quantitySold}"
                        }
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = if (entry.isOtherCashierGroup) BrandBackground else BrandBlueTint.copy(alpha = 0.7f),
                            border = BorderStroke(
                                1.dp,
                                if (entry.isOtherCashierGroup) SoftBorder else BrandBlue.copy(alpha = 0.2f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Person,
                                    contentDescription = null,
                                    tint = if (entry.isOtherCashierGroup) BrandMutedText else BrandBlue,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = text,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (entry.isOtherCashierGroup) BrandMutedText else BrandNavy,
                                    maxLines = 1
                                )
                            }
                        }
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

            // Unit Profit & Total Profit Row + Tap-for-Details hint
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "إجمالي الربح: ${FormatUtils.formatCurrency(item.totalProfit)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = if (isTotalProfitNeg) AlertError else BrandBlue,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = Icons.Filled.ChevronLeft,
                            contentDescription = "عرض تفاصيل المبيعات",
                            tint = BrandMutedText,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RemainingProductCard(
    item: RemainingProductSummary
) {
    val isOutOfStock = item.isOutOfStock
    val isLowStock = item.stockQuantity in 1..4
    val cardColor = if (isOutOfStock) AlertError.copy(alpha = 0.06f) else BrandSurface
    val cardBorder = when {
        isOutOfStock -> AlertError.copy(alpha = 0.40f)
        isLowStock -> WarningAmber.copy(alpha = 0.45f)
        else -> SoftBorder
    }
    val stockBadgeBg = when {
        isOutOfStock -> AlertError
        isLowStock -> WarningAmber.copy(alpha = 0.16f)
        else -> BrandBlueTint
    }
    val stockBadgeTextColor = when {
        isOutOfStock -> Color.White
        isLowStock -> WarningAmber
        else -> BrandBlue
    }
    val isUnitProfitNeg = item.unitProfit < 0.0

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardColor,
        border = BorderStroke(1.dp, cardBorder),
        shadowElevation = if (isOutOfStock) 0.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("remaining_product_card_${item.productId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Row: Thumbnail + Name + Category + Barcode + Stock Badge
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
                    imageVersion = item.imageVersion,
                    previewRetailPrice = item.retailPrice,
                    previewStockQuantity = item.stockQuantity,
                    enableImagePreview = true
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
                            color = if (isOutOfStock) AlertError else BrandNavy,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = stockBadgeBg
                        ) {
                            Text(
                                text = if (isOutOfStock) "نفد" else "باقي ${item.stockQuantity}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = stockBadgeTextColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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

            // Unit Profit & Remaining Wholesale Value Row
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isOutOfStock) AlertError.copy(alpha = 0.08f) else BrandBackground,
                border = BorderStroke(1.dp, if (isOutOfStock) AlertError.copy(alpha = 0.25f) else SoftBorder),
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
                        text = "قيمة الباقي: ${FormatUtils.formatCurrency(item.remainingWholesaleValue)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = if (isOutOfStock) AlertError else BrandBlue,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
