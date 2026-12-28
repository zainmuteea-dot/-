package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.ProductEntity
import com.example.data.model.CategoryIdentity
import com.example.data.model.ExpenseRecord
import com.example.data.model.ProductCategory
import com.example.data.model.ShopCategoryMatcher
import com.example.ui.StoreUiState
import com.example.ui.components.ProductsProfitTable
import com.example.ui.util.FormatUtils

private enum class ProfitTabMode(val label: String) {
    REPORTS("التقرير والأرباح"),
    STATEMENT("كشف الحساب"),
    TABLE("جدول الأصناف")
}

@Composable
fun ProfitTableScreen(
    uiState: StoreUiState,
    onAddProductClick: () -> Unit,
    onSellProductClick: (ProductEntity) -> Unit,
    onEditProductClick: (ProductEntity) -> Unit,
    modifier: Modifier = Modifier,
    shopName: String = "متجر المصنعة",
    expenses: List<ExpenseRecord> = emptyList(),
    onOpenExpenses: (() -> Unit)? = null,
    onOpenCashierStatement: (() -> Unit)? = null
) {
    var tabMode by remember { mutableStateOf(ProfitTabMode.REPORTS) }
    var selectedSectionId by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = tabMode != ProfitTabMode.REPORTS) {
        tabMode = ProfitTabMode.REPORTS
    }

    if (tabMode == ProfitTabMode.REPORTS) {
        FinancialReportsScreen(
            uiState = uiState,
            modifier = modifier,
            shopName = shopName,
            expenses = expenses,
            onOpenExpenses = onOpenExpenses,
            onOpenAccountStatement = { tabMode = ProfitTabMode.STATEMENT },
            onOpenCashierStatement = onOpenCashierStatement,
            topHeaderContent = {
                ProfitModeSwitcher(
                    currentMode = tabMode,
                    onModeSelected = { tabMode = it }
                )
            }
        )
        return
    }

    if (tabMode == ProfitTabMode.STATEMENT) {
        AccountStatementScreen(
            uiState = uiState,
            modifier = modifier,
            shopName = shopName,
            topHeaderContent = {
                ProfitModeSwitcher(
                    currentMode = tabMode,
                    onModeSelected = { tabMode = it }
                )
            }
        )
        return
    }

    // Single source of truth: link every product to its own saved category ID (or safe legacy fallback).
    // Counts, expected profits, filter chips, table filtering, and displayed row badges all use this map.
    val categorySections = remember(uiState.allProducts, uiState.shopCategoryEntities) {
        ShopCategoryMatcher.buildTableSections(
            productCategories = uiState.allProducts.map { it.categoryId to it.category },
            shopCategories = uiState.shopCategoryEntities
        )
    }
    val sectionById = remember(categorySections) {
        categorySections.associateBy { it.id }
    }
    val productsBySectionId = remember(uiState.allProducts, uiState.shopCategoryEntities) {
        uiState.allProducts.groupBy { product ->
            ShopCategoryMatcher.resolveProductCategoryId(
                productCategoryId = product.categoryId,
                productCategoryRaw = product.category,
                shopCategories = uiState.shopCategoryEntities
            )
        }
    }
    val activeSectionId = selectedSectionId?.takeIf { sectionById.containsKey(it) }
    val selectedSectionLabel = activeSectionId?.let { sectionById[it]?.label } ?: "الكل"

    val tableProducts = remember(uiState.allProducts, productsBySectionId, activeSectionId) {
        if (activeSectionId == null) {
            uiState.allProducts
        } else {
            productsBySectionId[activeSectionId].orEmpty()
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                ProfitModeSwitcher(
                    currentMode = tabMode,
                    onModeSelected = { tabMode = it }
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "جدول الأصناف والأرباح",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "مقارنة أسعار الجملة والتجزئة وصافي الربح لكل قسم بما فيها قسم ألعاب الأطفال",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Department Cards computed strictly by stable category ID
            item {
                if (categorySections.size <= 3) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        categorySections.forEach { section ->
                            val itemsInSection = productsBySectionId[section.id].orEmpty()
                            SectionSummaryCard(
                                title = section.label,
                                count = itemsInSection.size,
                                expectedProfit = itemsInSection.sumOf { it.totalExpectedProfit },
                                icon = sectionIconFor(section),
                                selected = activeSectionId == section.id,
                                onClick = {
                                    selectedSectionId = if (activeSectionId == section.id) null else section.id
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profit_section_card_${section.id}")
                            )
                        }
                    }
                } else {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(categorySections, key = { "sec_card_${it.id}" }) { section ->
                            val itemsInSection = productsBySectionId[section.id].orEmpty()
                            SectionSummaryCard(
                                title = section.label,
                                count = itemsInSection.size,
                                expectedProfit = itemsInSection.sumOf { it.totalExpectedProfit },
                                icon = sectionIconFor(section),
                                selected = activeSectionId == section.id,
                                onClick = {
                                    selectedSectionId = if (activeSectionId == section.id) null else section.id
                                },
                                modifier = Modifier
                                    .widthIn(min = 120.dp)
                                    .testTag("profit_section_card_${section.id}")
                            )
                        }
                    }
                }
            }

            // Filter Chips (strictly keyed by category ID)
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item(key = "sec_chip_all") {
                        val isAllSelected = activeSectionId == null
                        FilterChip(
                            selected = isAllSelected,
                            onClick = { selectedSectionId = null },
                            label = {
                                Text(
                                    text = "الكل",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isAllSelected,
                                borderColor = MaterialTheme.colorScheme.outline
                            )
                        )
                    }
                    items(categorySections, key = { "sec_chip_${it.id}" }) { section ->
                        val isSelected = activeSectionId == section.id
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedSectionId = section.id },
                            label = {
                                Text(
                                    text = section.label,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = MaterialTheme.colorScheme.outline
                            )
                        )
                    }
                }
            }

            if (tableProducts.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.TableChart,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "لا توجد أصناف في قسم $selectedSectionLabel",
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = onAddProductClick,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("إضافة صنف")
                            }
                        }
                    }
                }
            } else {
                item {
                    ProductsProfitTable(
                        products = tableProducts,
                        onSellClick = onSellProductClick,
                        onEditClick = onEditProductClick,
                        categoryLabelResolver = { product ->
                            val resolvedId = ShopCategoryMatcher.resolveProductCategoryId(
                                productCategoryId = product.categoryId,
                                productCategoryRaw = product.category,
                                shopCategories = uiState.shopCategoryEntities
                            )
                            sectionById[resolvedId]?.label ?: ShopCategoryMatcher.resolveProductCategoryLabel(
                                productCategoryId = product.categoryId,
                                productCategoryRaw = product.category,
                                shopCategories = uiState.shopCategoryEntities
                            )
                        }
                    )
                }

                item {
                    Text(
                        text = "نصيحة: اسحب الجدول أفقياً لعرض جميع الأعمدة، واضغط على أي صف لتعديل السعر أو الضغط على أيقونة البيع.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun sectionIconFor(section: CategoryIdentity): ImageVector = when (section.builtIn) {
    ProductCategory.STATIONERY -> Icons.Filled.EditNote
    ProductCategory.ELECTRONICS -> Icons.Filled.Devices
    ProductCategory.TOYS -> Icons.Filled.ChildCare
    null -> Icons.Filled.Category
}

@Composable
private fun SectionSummaryCard(
    title: String,
    count: Int,
    expectedProfit: Double,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
            Text(
                text = "$count صنف",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "+${FormatUtils.formatNumber(expectedProfit)} ر.ي",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ProfitModeSwitcher(
    currentMode: ProfitTabMode,
    onModeSelected: (ProfitTabMode) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ProfitTabMode.entries.forEach { mode ->
            val selected = currentMode == mode
            FilterChip(
                selected = selected,
                onClick = { onModeSelected(mode) },
                leadingIcon = {
                    Icon(
                        imageVector = when (mode) {
                            ProfitTabMode.REPORTS -> Icons.Filled.Assessment
                            ProfitTabMode.STATEMENT -> Icons.Filled.AccountBalance
                            ProfitTabMode.TABLE -> Icons.Filled.TableChart
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                label = {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelLarge
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("profit_mode_${mode.name.lowercase()}")
            )
        }
    }
}
