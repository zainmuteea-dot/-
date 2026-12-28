package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.firebase.FirestoreErrorHandler
import com.example.data.local.ProductEntity
import com.example.data.model.CategoryFilter
import com.example.data.model.InventoryViewMode
import com.example.data.repository.SaleResult
import com.example.ui.StoreUiState
import com.example.ui.theme.WarningAmber
import com.example.ui.components.BarcodeBadge
import com.example.ui.components.CategoryBadge
import com.example.ui.components.ProductThumbnail
import com.example.ui.components.ProductsProfitTable
import com.example.ui.components.StockBadge
import com.example.ui.components.StoreDashboardHeader
import com.example.ui.util.FormatUtils

@Composable
fun InventoryScreen(
    uiState: StoreUiState,
    lastSaleResult: SaleResult?,
    onDismissSaleBanner: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onCategoryFilterSelected: (CategoryFilter) -> Unit,
    onCategoryNameSelected: (String?) -> Unit = {},
    onViewModeChange: (InventoryViewMode) -> Unit,
    onAddProductClick: () -> Unit,
    onEditProductClick: (ProductEntity) -> Unit,
    onDeleteProductClick: (ProductEntity) -> Unit,
    onSellProductClick: (ProductEntity) -> Unit,
    onOpenSoldProductsClick: () -> Unit = {},
    onAddFromInvoiceClick: (() -> Unit)? = null,
    onOpenReconciliationClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                StoreDashboardHeader(
                    uiState = uiState,
                    lastSaleResult = lastSaleResult,
                    onDismissSaleBanner = onDismissSaleBanner,
                    onLowStockClick = { onCategoryFilterSelected(CategoryFilter.LOW_STOCK) }
                )
            }

            // Search Field
            item {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = {
                        Text(
                            text = "ابحث باسم الصنف أو الباركود...",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "بحث",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Filled.Clear,
                                    contentDescription = "مسح البحث"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_products_input")
                )
            }

            if (onAddFromInvoiceClick != null || onOpenReconciliationClick != null) {
                item(key = "manager_inventory_actions_entry") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onAddFromInvoiceClick != null) {
                            Surface(
                                onClick = onAddFromInvoiceClick,
                                shape = RoundedCornerShape(14.dp),
                                color = com.example.ui.theme.BrandBlue,
                                shadowElevation = 2.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("open_purchase_invoice_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DocumentScanner,
                                        contentDescription = "إضافة من فاتورة",
                                        tint = androidx.compose.ui.graphics.Color.White,
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "إضافة من فاتورة",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = androidx.compose.ui.graphics.Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (onOpenReconciliationClick != null) {
                            Surface(
                                onClick = onOpenReconciliationClick,
                                shape = RoundedCornerShape(14.dp),
                                color = com.example.ui.theme.BrandNavy,
                                shadowElevation = 2.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("open_reconciliation_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.FactCheck,
                                        contentDescription = "المطابقة والجرد",
                                        tint = androidx.compose.ui.graphics.Color.White,
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "المطابقة والجرد",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = androidx.compose.ui.graphics.Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Category Filter Chips + "المباعة" Button right alongside categories
            item {
                val allSelected = uiState.selectedCategoryFilterName == null &&
                    uiState.selectedFilter == CategoryFilter.ALL
                val lowStockSelected = uiState.selectedCategoryFilterName == null &&
                    uiState.selectedFilter == CategoryFilter.LOW_STOCK
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = onOpenSoldProductsClick,
                        shape = RoundedCornerShape(12.dp),
                        color = com.example.ui.theme.BrandOrange,
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("open_sold_products_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                                contentDescription = "المباعة",
                                tint = androidx.compose.ui.graphics.Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "المباعة",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = androidx.compose.ui.graphics.Color.White,
                                maxLines = 1
                            )
                        }
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("inventory_category_filter_row")
                    ) {
                    item(key = "inv_filter_all") {
                        FilterChip(
                            selected = allSelected,
                            onClick = { onCategoryNameSelected(null) },
                            label = {
                                Text(
                                    text = CategoryFilter.ALL.arabicLabel,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.onSurface
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = allSelected,
                                borderColor = MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier.testTag("filter_all")
                        )
                    }

                    items(uiState.shopCategories, key = { "inv_cat_$it" }) { catName ->
                        val isSelected = uiState.selectedCategoryFilterName.equals(catName, ignoreCase = true)
                        FilterChip(
                            selected = isSelected,
                            onClick = { onCategoryNameSelected(catName) },
                            label = {
                                Text(
                                    text = catName,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.onSurface
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier.testTag("inventory_filter_cat_$catName")
                        )
                    }

                    item(key = "inv_filter_low_stock") {
                        val labelText = if (uiState.lowStockProducts.isNotEmpty()) {
                            "${CategoryFilter.LOW_STOCK.arabicLabel} (${uiState.lowStockProducts.size})"
                        } else {
                            CategoryFilter.LOW_STOCK.arabicLabel
                        }
                        FilterChip(
                            selected = lowStockSelected,
                            onClick = { onCategoryFilterSelected(CategoryFilter.LOW_STOCK) },
                            label = {
                                Text(
                                    text = labelText,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = com.example.ui.theme.WarningAmber,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.onSurface
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = lowStockSelected,
                                borderColor = MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier.testTag("filter_low_stock")
                        )
                    }
                    }
                }
            }

            // Section Header + Cards/Table Switcher
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "الأصناف (${uiState.filteredProducts.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ViewModeChip(
                            selected = uiState.inventoryViewMode == InventoryViewMode.CARDS,
                            icon = Icons.Filled.GridView,
                            label = "بطاقات",
                            onClick = { onViewModeChange(InventoryViewMode.CARDS) }
                        )
                        ViewModeChip(
                            selected = uiState.inventoryViewMode == InventoryViewMode.TABLE,
                            icon = Icons.Filled.TableChart,
                            label = "جدول",
                            onClick = { onViewModeChange(InventoryViewMode.TABLE) }
                        )
                    }
                }
            }

            if (uiState.filteredProducts.isEmpty()) {
                item {
                    EmptyInventoryCard(
                        hasAnyProducts = uiState.allProducts.isNotEmpty(),
                        onAddProductClick = onAddProductClick,
                        onResetFilters = {
                            onSearchQueryChange("")
                            onCategoryFilterSelected(CategoryFilter.ALL)
                        }
                    )
                }
            } else if (uiState.inventoryViewMode == InventoryViewMode.TABLE) {
                item {
                    ProductsProfitTable(
                        products = uiState.filteredProducts,
                        onSellClick = onSellProductClick,
                        onEditClick = onEditProductClick
                    )
                }
            } else {
                items(
                    items = uiState.filteredProducts,
                    key = { it.id }
                ) { product ->
                    ProductInventoryCard(
                        product = product,
                        onSellClick = { onSellProductClick(product) },
                        onEditClick = { onEditProductClick(product) },
                        onDeleteClick = { onDeleteProductClick(product) },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
    }
}

@Composable
private fun ViewModeChip(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ProductInventoryCard(
    product: ProductEntity,
    onSellClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = when {
        product.stockQuantity <= 0 -> MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
        product.isLowStock -> com.example.ui.theme.WarningAmber.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.outline
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 3.dp,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("product_card_${product.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Row: Photo + Name + Badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                ProductThumbnail(
                    imageUrl = product.resolvedDisplayImage,
                    category = product.categoryEnum,
                    productName = product.name,
                    size = 68.dp,
                    imageVersion = product.updatedAt,
                    previewRetailPrice = product.retailPrice,
                    previewStockQuantity = product.stockQuantity,
                    enableImagePreview = true
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = product.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryBadge(categoryLabel = product.categoryDisplayLabel)
                        StockBadge(stockQuantity = product.stockQuantity)
                        if (!product.isAvailableForSale) {
                            Surface(
                                color = com.example.ui.theme.BrandOrangeTint,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "مخفي",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = com.example.ui.theme.BrandOrange,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (product.barcode.isNotBlank()) {
                        BarcodeBadge(barcode = product.barcode)
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))

            // Financial Metrics Strip: Wholesale, Selling, Profit, Profit Margin %
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile(
                    label = "الجملة",
                    value = FormatUtils.formatCurrency(product.wholesalePrice),
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "البيع",
                    value = FormatUtils.formatCurrency(product.retailPrice),
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "الربح",
                    value = FormatUtils.formatCurrency(product.unitProfit),
                    valueColor = if (product.unitProfit >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "نسبة الربح",
                    value = FormatUtils.formatPercent(product.profitMarginPercent),
                    valueColor = if (product.profitMarginPercent >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(0.9f)
                )
            }

            // Action Row: Sell + Edit + Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onSellClick,
                    enabled = product.stockQuantity > 0,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("sell_button_${product.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PointOfSale,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (product.stockQuantity > 0) "بيع سريع" else "نفد من المخزون",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                OutlinedButton(
                    onClick = onEditClick,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("edit_button_${product.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "تعديل الصنف",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "تعديل",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier.testTag("delete_button_${product.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "حذف الصنف",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EmptyInventoryCard(
    hasAnyProducts: Boolean,
    onAddProductClick: () -> Unit,
    onResetFilters: () -> Unit
) {
    val isQuotaExceeded by FirestoreErrorHandler.isQuotaExceeded.collectAsStateWithLifecycle()
    val showQuotaEmpty = !hasAnyProducts && isQuotaExceeded

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (showQuotaEmpty) WarningAmber.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(if (showQuotaEmpty) "inventory_quota_empty_card" else "inventory_empty_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                color = if (showQuotaEmpty) {
                    WarningAmber.copy(alpha = 0.16f)
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (showQuotaEmpty) Icons.Filled.CloudOff else Icons.Filled.Inventory,
                        contentDescription = if (showQuotaEmpty) "تجاوز الحد اليومي" else null,
                        tint = if (showQuotaEmpty) WarningAmber else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            Text(
                text = when {
                    showQuotaEmpty -> "تعذّر قراءة المنتجات (تجاوز الحد اليومي)"
                    hasAnyProducts -> "لا توجد أصناف مطابقة للبحث"
                    else -> "مخزون متجر المصنعة فارغ حالياً"
                },
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = when {
                    showQuotaEmpty ->
                        "قاعدة البيانات في Firebase تجاوزت الحد المجاني/المشترك حالياً ولا توجد نسخة محلية للمنتجات على هذا الجهاز بعد. ستظهر المنتجات تلقائياً بعد تجدد الحصة اليومية أو ترقية الخطة في Firebase Console."
                    hasAnyProducts -> "جرّب تغيير كلمة البحث أو اختيار قسم آخر"
                    else -> "أضف أول صنف في قسم الأدوات المكتبية أو الإلكترونيات أو ألعاب الأطفال لبدء حساب الأرباح والمبيعات."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            when {
                showQuotaEmpty -> {
                    Button(
                        onClick = { FirestoreErrorHandler.clearQuotaExceeded() },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("inventory_quota_retry_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("إعادة المحاولة الآن")
                    }
                    OutlinedButton(
                        onClick = onAddProductClick,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("إضافة صنف جديد")
                    }
                }
                hasAnyProducts -> {
                    OutlinedButton(
                        onClick = onResetFilters,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("إظهار جميع الأصناف")
                    }
                }
                else -> {
                    Button(
                        onClick = onAddProductClick,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("إضافة صنف جديد")
                    }
                }
            }
        }
    }
}
