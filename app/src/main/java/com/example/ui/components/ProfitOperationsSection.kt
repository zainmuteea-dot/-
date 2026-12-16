package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.FinancialReportSnapshot
import com.example.data.model.ProfitLogFilter
import com.example.data.model.ProfitOperationDetail
import com.example.ui.theme.AlertError
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldVibrant
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.theme.WarningAmberOnContainer
import com.example.ui.util.FormatUtils
import java.util.Calendar

/**
 * Clearly explains HOW net profit is calculated in Almasnaa Store:
 * Gross Retail Sales - Wholesale Cost - Discounts = Net Realized Profit,
 * alongside capital recovery, profit margin %, markup %, and expected inventory profit.
 */
@Composable
fun ProfitFormulaClarityCard(
    report: FinancialReportSnapshot,
    expectedInventoryProfit: Double,
    inventoryWholesaleValue: Double,
    modifier: Modifier = Modifier
) {
    val totalVolume = (report.allTimeCost + report.allTimeProfit.coerceAtLeast(0.0)).coerceAtLeast(1.0)
    val costRatio = (report.allTimeCost / totalVolume).toFloat().coerceIn(0f, 1f)
    val profitRatio = (report.allTimeProfit.coerceAtLeast(0.0) / totalVolume).toFloat().coerceIn(0f, 1f)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("profit_formula_clarity_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Calculate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = "توضيح معادلة وعمليات الأرباح",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "صافي الربح = (سعر البيع × الكمية) − (تكلفة الجملة × الكمية) − الخصومات",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Formula Steps Box
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FormulaRow(
                        stepTag = "1",
                        label = "إجمالي المبيعات (بسعر التجزئة)",
                        value = FormatUtils.formatCurrency(report.allTimeGrossRetail),
                        valueColor = MaterialTheme.colorScheme.onSurface
                    )
                    FormulaRow(
                        stepTag = "−",
                        label = "تكلفة البضاعة المباعة (رأس المال / الجملة)",
                        value = "− ${FormatUtils.formatCurrency(report.allTimeCost)}",
                        valueColor = WarningAmber
                    )
                    if (report.allTimeDiscounts > 0.0) {
                        FormulaRow(
                            stepTag = "−",
                            label = "إجمالي الخصومات الممنوحة",
                            value = "− ${FormatUtils.formatCurrency(report.allTimeDiscounts)}",
                            valueColor = AlertError
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
                    FormulaRow(
                        stepTag = "=",
                        label = "صافي الربح المحقق الفعلي",
                        value = "+ ${FormatUtils.formatCurrency(report.allTimeProfit)}",
                        valueColor = MaterialTheme.colorScheme.primary,
                        isHighlighted = true
                    )
                }
            }

            // Visual Cost vs Profit Stacked Bar
            if (report.allTimeRevenue > 0.0) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "رأس المال المسترد (التكلفة): ${FormatUtils.formatPercent(costRatio * 100.0)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = WarningAmber
                        )
                        Text(
                            text = "نسبة الربح الصافي: ${FormatUtils.formatPercent(profitRatio * 100.0)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        if (costRatio > 0f) {
                            Box(
                                modifier = Modifier
                                    .weight(costRatio.coerceAtLeast(0.01f))
                                    .height(10.dp)
                                    .background(WarningAmber.copy(alpha = 0.85f))
                            )
                        }
                        if (profitRatio > 0f) {
                            Box(
                                modifier = Modifier
                                    .weight(profitRatio.coerceAtLeast(0.01f))
                                    .height(10.dp)
                                    .background(EmeraldVibrant)
                            )
                        }
                    }
                }
            }

            // Key Profit Ratios + Expected vs Realized comparison
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProfitInsightPill(
                    label = "هامش الربح من البيع",
                    value = FormatUtils.formatPercent(report.profitMarginPercent),
                    hint = "الربح ÷ المبيعات",
                    modifier = Modifier.weight(1f)
                )
                ProfitInsightPill(
                    label = "العائد على الجملة",
                    value = FormatUtils.formatPercent(report.markupOverCostPercent),
                    hint = "الربح ÷ التكلفة",
                    modifier = Modifier.weight(1f)
                )
                ProfitInsightPill(
                    label = "متوسط ربح العملية",
                    value = FormatUtils.formatCurrency(report.averageProfitPerSale),
                    hint = "${report.allTimeSalesCount} عملية",
                    modifier = Modifier.weight(1f)
                )
            }

            // Realized vs Expected Inventory Profit Comparison
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Inventory2,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "الربح المتوقع في المخزون المتبقي حالياً",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "رأس مال البضاعة الحالية: ${FormatUtils.formatCurrency(inventoryWholesaleValue)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "+${FormatUtils.formatCurrency(expectedInventoryProfit)}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun FormulaRow(
    stepTag: String,
    label: String,
    value: String,
    valueColor: Color,
    isHighlighted: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isHighlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (isHighlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            ) {
                Text(
                    text = stepTag,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (isHighlighted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
            Text(
                text = label,
                style = if (isHighlighted) {
                    MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                } else {
                    MaterialTheme.typography.bodySmall
                },
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = value,
            style = if (isHighlighted) {
                MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold)
            } else {
                MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
            },
            color = valueColor
        )
    }
}

@Composable
private fun ProfitInsightPill(
    label: String,
    value: String,
    hint: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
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
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                maxLines = 1
            )
        }
    }
}

/**
 * Detailed per-sale profit operations list showing wholesale cost, retail amount,
 * unit profit, net profit, margin %, and cashier for each sale.
 */
@Composable
fun ProfitOperationsLogCard(
    operations: List<ProfitOperationDetail>,
    modifier: Modifier = Modifier
) {
    var selectedFilter by remember { mutableStateOf(ProfitLogFilter.ALL) }
    var showAll by remember { mutableStateOf(false) }

    val filteredOps = remember(operations, selectedFilter) {
        val now = System.currentTimeMillis()
        val startOfToday = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val startOfMonth = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        when (selectedFilter) {
            ProfitLogFilter.ALL -> operations
            ProfitLogFilter.TODAY -> operations.filter { it.soldAt >= startOfToday }
            ProfitLogFilter.THIS_MONTH -> operations.filter { it.soldAt >= startOfMonth }
        }
    }

    val displayedOps = if (showAll) filteredOps else filteredOps.take(6)
    val periodRevenue = filteredOps.sumOf { it.netSaleAmount }
    val periodCost = filteredOps.sumOf { it.totalWholesaleCost }
    val periodProfit = filteredOps.sumOf { it.netProfit }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("profit_operations_log_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ReceiptLong,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = "سجل عمليات الأرباح التفصيلي",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "تفصيل كل عملية بيع: سعر الجملة مقابل البيع وصافي ربحها",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Filter Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProfitLogFilter.entries.forEach { filter ->
                    val selected = selectedFilter == filter
                    FilterChip(
                        selected = selected,
                        onClick = {
                            selectedFilter = filter
                            showAll = false
                        },
                        label = { Text(filter.arabicLabel, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("profit_log_filter_${filter.name.lowercase()}")
                    )
                }
            }

            // Filtered Period Totals Ribbon
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MiniTotalColumn("العمليات", "${filteredOps.size}")
                    MiniTotalColumn("التكلفة", FormatUtils.formatNumber(periodCost))
                    MiniTotalColumn("المبيعات", FormatUtils.formatNumber(periodRevenue))
                    MiniTotalColumn(
                        label = "صافي الربح",
                        value = "+${FormatUtils.formatNumber(periodProfit)}",
                        valueColor = EmeraldPrimary
                    )
                }
            }

            if (filteredOps.isEmpty()) {
                Text(
                    text = "لا توجد عمليات بيع مسجلة في هذه الفترة حتى الآن. بمجرد إتمام أي بيع سيظهر تفصيل تكلفته وربحه هنا.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    displayedOps.forEach { op ->
                        ProfitOperationRowItem(op = op)
                    }
                }

                if (filteredOps.size > 6) {
                    OutlinedButton(
                        onClick = { showAll = !showAll },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("toggle_all_profit_operations")
                    ) {
                        Icon(
                            imageVector = if (showAll) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (showAll) {
                                "عرض أحدث 6 عمليات فقط"
                            } else {
                                "عرض جميع عمليات الأرباح (${filteredOps.size})"
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniTotalColumn(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = valueColor
        )
    }
}

@Composable
private fun ProfitOperationRowItem(op: ProfitOperationDetail) {
    val isLoss = op.netProfit < 0.0
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(
            width = 1.dp,
            color = if (isLoss) AlertError.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header: Product Name + Qty + Profit Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${op.productName} (×${op.quantitySold})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "${op.cashierName} • ${FormatUtils.formatDateTime(op.soldAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isLoss) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.TrendingUp,
                            contentDescription = null,
                            tint = if (isLoss) AlertError else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${if (op.netProfit >= 0) "+" else ""}${FormatUtils.formatCurrency(op.netProfit)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = if (isLoss) AlertError else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Explicit Math Grid: Cost vs Sale vs Unit Profit & Margin
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OperationMathBox(
                    title = "تكلفة الجملة",
                    mainText = FormatUtils.formatCurrency(op.totalWholesaleCost),
                    subText = "${FormatUtils.formatNumber(op.unitWholesalePrice)} × ${op.quantitySold}",
                    modifier = Modifier.weight(1f)
                )
                OperationMathBox(
                    title = "إجمالي البيع",
                    mainText = FormatUtils.formatCurrency(op.netSaleAmount),
                    subText = "${FormatUtils.formatNumber(op.unitRetailPrice)} × ${op.quantitySold}",
                    modifier = Modifier.weight(1f)
                )
                OperationMathBox(
                    title = "ربح القطعة / الهامش",
                    mainText = "${FormatUtils.formatNumber(op.unitProfit)} ر.ي",
                    subText = "هامش ${FormatUtils.formatPercent(op.marginPercent)}",
                    highlightColor = if (isLoss) AlertError else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }

            if (op.discountAmount > 0.01) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = WarningAmberContainer
                ) {
                    Text(
                        text = "خصم مخصوم من الربح: −${FormatUtils.formatCurrency(op.discountAmount)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = WarningAmberOnContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun OperationMathBox(
    title: String,
    mainText: String,
    subText: String,
    modifier: Modifier = Modifier,
    highlightColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = mainText,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = highlightColor,
                maxLines = 1
            )
            Text(
                text = subText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                maxLines = 1
            )
        }
    }
}
