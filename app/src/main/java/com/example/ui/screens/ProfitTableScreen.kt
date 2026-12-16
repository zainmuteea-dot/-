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
import com.example.data.model.ProductCategory
import com.example.ui.StoreUiState
import com.example.ui.components.ProductsProfitTable
import com.example.ui.util.FormatUtils

private enum class ProfitTabMode(val label: String) {
    REPORTS("التقرير والأرباح"),
    STATEMENT("كشف الحساب"),
    TABLE("جدول الأصناف")
}

private enum class TableSectionFilter(val label: String) {
    ALL("الكل"),
    STATIONERY("أدوات مكتبية"),
    ELECTRONICS("إلكترونيات"),
    TOYS("ألعاب أطفال")
}

@Composable
fun ProfitTableScreen(
    uiState: StoreUiState,
    onAddProductClick: () -> Unit,
    onSellProductClick: (ProductEntity) -> Unit,
    onEditProductClick: (ProductEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var tabMode by remember { mutableStateOf(ProfitTabMode.REPORTS) }
    var selectedSection by remember { mutableStateOf(TableSectionFilter.ALL) }

    BackHandler(enabled = tabMode != ProfitTabMode.REPORTS) {
        tabMode = ProfitTabMode.REPORTS
    }

    if (tabMode == ProfitTabMode.REPORTS) {
        FinancialReportsScreen(
            uiState = uiState,
            modifier = modifier,
            onOpenAccountStatement = { tabMode = ProfitTabMode.STATEMENT },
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
            topHeaderContent = {
                ProfitModeSwitcher(
                    currentMode = tabMode,
                    onModeSelected = { tabMode = it }
                )
            }
        )
        return
    }

    val tableProducts = remember(uiState.allProducts, selectedSection) {
        when (selectedSection) {
            TableSectionFilter.ALL -> uiState.allProducts
            TableSectionFilter.STATIONERY -> uiState.allProducts.filter { it.categoryEnum == ProductCategory.STATIONERY }
            TableSectionFilter.ELECTRONICS -> uiState.allProducts.filter { it.categoryEnum == ProductCategory.ELECTRONICS }
            TableSectionFilter.TOYS -> uiState.allProducts.filter { it.categoryEnum == ProductCategory.TOYS }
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

            // 3 Department Cards: Stationery, Electronics, Toys
            item {
                val stationeryItems = uiState.allProducts.filter { it.categoryEnum == ProductCategory.STATIONERY }
                val electronicsItems = uiState.allProducts.filter { it.categoryEnum == ProductCategory.ELECTRONICS }
                val toysItems = uiState.allProducts.filter { it.categoryEnum == ProductCategory.TOYS }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SectionSummaryCard(
                        title = "أدوات مكتبية",
                        count = stationeryItems.size,
                        expectedProfit = stationeryItems.sumOf { it.totalExpectedProfit },
                        icon = Icons.Filled.EditNote,
                        selected = selectedSection == TableSectionFilter.STATIONERY,
                        onClick = {
                            selectedSection = if (selectedSection == TableSectionFilter.STATIONERY) {
                                TableSectionFilter.ALL
                            } else {
                                TableSectionFilter.STATIONERY
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    SectionSummaryCard(
                        title = "إلكترونيات",
                        count = electronicsItems.size,
                        expectedProfit = electronicsItems.sumOf { it.totalExpectedProfit },
                        icon = Icons.Filled.Devices,
                        selected = selectedSection == TableSectionFilter.ELECTRONICS,
                        onClick = {
                            selectedSection = if (selectedSection == TableSectionFilter.ELECTRONICS) {
                                TableSectionFilter.ALL
                            } else {
                                TableSectionFilter.ELECTRONICS
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    SectionSummaryCard(
                        title = "ألعاب أطفال",
                        count = toysItems.size,
                        expectedProfit = toysItems.sumOf { it.totalExpectedProfit },
                        icon = Icons.Filled.ChildCare,
                        selected = selectedSection == TableSectionFilter.TOYS,
                        onClick = {
                            selectedSection = if (selectedSection == TableSectionFilter.TOYS) {
                                TableSectionFilter.ALL
                            } else {
                                TableSectionFilter.TOYS
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Filter Chips
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(TableSectionFilter.entries) { section ->
                        val isSelected = selectedSection == section
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedSection = section },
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
                                text = "لا توجد أصناف في قسم ${selectedSection.label}",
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
                        onEditClick = onEditProductClick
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
