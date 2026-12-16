package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountStatementBuilder
import com.example.data.model.ReportPeriodMode
import com.example.ui.StoreUiState
import com.example.ui.components.CategoryBreakdownDonutChart
import com.example.ui.components.DebtCollectionsBarList
import com.example.ui.components.ProfitFormulaClarityCard
import com.example.ui.components.ProfitOperationsLogCard
import com.example.ui.components.SalesAndProfitChart
import com.example.ui.components.ShimmeringSheenOverlay
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldVibrant
import com.example.ui.util.FormatUtils

@Composable
fun FinancialReportsScreen(
    uiState: StoreUiState,
    modifier: Modifier = Modifier,
    onOpenAccountStatement: (() -> Unit)? = null,
    topHeaderContent: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    val report = uiState.financialReport
    var periodMode by remember { mutableStateOf(ReportPeriodMode.DAILY) }
    val activeBuckets = remember(report, periodMode) {
        when (periodMode) {
            ReportPeriodMode.DAILY -> report.dailyBuckets
            ReportPeriodMode.MONTHLY -> report.monthlyBuckets
        }
    }
    var selectedBucketIndex by remember(periodMode, activeBuckets.size) {
        mutableIntStateOf((activeBuckets.lastIndex).coerceAtLeast(0))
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
            if (topHeaderContent != null) {
                item { topHeaderContent() }
            }

            // Hero Summary Banner
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = EmeraldPrimary,
                    shadowElevation = 5.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(EmeraldDeep, EmeraldPrimary, EmeraldVibrant)
                                    )
                                )
                        )
                        ShimmeringSheenOverlay(modifier = Modifier.matchParentSize())
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Assessment,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "التقرير المالي وعمليات الأرباح",
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White
                                        )
                                        Text(
                                            text = "الأرباح اليومية والشهرية وتفصيل كل عملية ربح",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.88f)
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        val shareText = AccountStatementBuilder.formatShareableFinancialReport(
                                            report = report,
                                            totalExpectedInventoryProfit = uiState.totalExpectedProfit,
                                            totalUnpaidCustomerDebts = uiState.totalUnpaidDebts,
                                            totalUnpaidSupplierDebts = uiState.totalSupplierDebtsRemaining
                                        )
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "التقرير المالي — متجر المصنعة")
                                            putExtra(Intent.EXTRA_TEXT, shareText)
                                        }
                                        context.startActivity(
                                            Intent.createChooser(sendIntent, "مشاركة التقرير المالي")
                                        )
                                    },
                                    modifier = Modifier.testTag("share_financial_report_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Share,
                                        contentDescription = "مشاركة التقرير المالي",
                                        tint = Color.White
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ReportHeroBox(
                                    icon = Icons.Filled.Today,
                                    label = "أرباح اليوم",
                                    value = FormatUtils.formatCurrency(report.todayProfit),
                                    subtitle = "بيع: ${FormatUtils.formatNumber(report.todayRevenue)} • تكلفة: ${FormatUtils.formatNumber(report.todayCost)}",
                                    modifier = Modifier.weight(1f)
                                )
                                ReportHeroBox(
                                    icon = Icons.Filled.CalendarMonth,
                                    label = "أرباح الشهر الحالي",
                                    value = FormatUtils.formatCurrency(report.thisMonthProfit),
                                    subtitle = "بيع: ${FormatUtils.formatNumber(report.thisMonthRevenue)} • تكلفة: ${FormatUtils.formatNumber(report.thisMonthCost)}",
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ReportHeroBox(
                                    icon = Icons.Filled.ShowChart,
                                    label = "صافي الأرباح التراكمية",
                                    value = FormatUtils.formatCurrency(report.allTimeProfit),
                                    subtitle = "هامش الربح: ${FormatUtils.formatPercent(report.profitMarginPercent)}",
                                    modifier = Modifier.weight(1f)
                                )
                                ReportHeroBox(
                                    icon = Icons.Filled.AccountBalanceWallet,
                                    label = "إجمالي حركة المبيعات",
                                    value = FormatUtils.formatCurrency(report.allTimeRevenue),
                                    subtitle = "${report.allTimeUnitsSold} قطعة • ${report.allTimeSalesCount} عملية",
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            if (onOpenAccountStatement != null) {
                                FilledTonalButton(
                                    onClick = onOpenAccountStatement,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("open_statement_from_report_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AccountBalance,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "فتح كشف الحساب التفصيلي (الصندوق / العملاء / الموردين)",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Profit Formula & Operations Clarity Card
            item {
                ProfitFormulaClarityCard(
                    report = report,
                    expectedInventoryProfit = uiState.totalExpectedProfit,
                    inventoryWholesaleValue = uiState.totalStockValue
                )
            }

            // Detailed Per-Operation Profit Ledger
            item {
                ProfitOperationsLogCard(operations = report.profitOperations)
            }

            // Period Mode Selector
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReportPeriodMode.entries.forEach { mode ->
                        val selected = periodMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { periodMode = mode },
                            label = {
                                Text(
                                    text = mode.arabicLabel,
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
                                selected = selected,
                                borderColor = MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("report_period_${mode.name.lowercase()}")
                        )
                    }
                }
            }

            // Interactive Sales & Profit Chart Card
            item {
                ReportSectionCard(
                    title = if (periodMode == ReportPeriodMode.DAILY) {
                        "الرسم البياني اليومي للمبيعات والأرباح"
                    } else {
                        "الرسم البياني الشهري للمبيعات والأرباح"
                    },
                    icon = Icons.Filled.ShowChart
                ) {
                    SalesAndProfitChart(
                        buckets = activeBuckets,
                        selectedIndex = selectedBucketIndex,
                        onSelectIndex = { selectedBucketIndex = it }
                    )
                }
            }

            // Detailed Daily / Monthly Movement Breakdown (with Cost & Margin!)
            item {
                ReportSectionCard(
                    title = if (periodMode == ReportPeriodMode.DAILY) {
                        "تفاصيل الحركة اليومية (بيع / تكلفة / ربح)"
                    } else {
                        "تفاصيل الحركة الشهرية (بيع / تكلفة / ربح)"
                    },
                    icon = Icons.Filled.CalendarMonth
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        activeBuckets.reversed().forEachIndexed { revIdx, bucket ->
                            val originalIndex = activeBuckets.lastIndex - revIdx
                            val isSelected = originalIndex == selectedBucketIndex
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedBucketIndex = originalIndex }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = bucket.fullLabel,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${bucket.salesCount} عملية • ${bucket.unitsSold} قطعة • تكلفة ${FormatUtils.formatNumber(bucket.cost)} ر.ي",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = FormatUtils.formatCurrency(bucket.revenue),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "ربح: +${FormatUtils.formatCurrency(bucket.profit)} (${FormatUtils.formatPercent(bucket.marginPercent)})",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Category Breakdown Donut Chart Card
            item {
                ReportSectionCard(
                    title = "تحليل المبيعات والأرباح حسب القسم",
                    icon = Icons.Filled.PieChart
                ) {
                    CategoryBreakdownDonutChart(categories = report.categoryBreakdown)
                }
            }

            // Top Selling Products Card
            item {
                ReportSectionCard(
                    title = "الأصناف الأعلى ربحاً ومبيعاً",
                    icon = Icons.Filled.Star
                ) {
                    if (report.topProducts.isEmpty()) {
                        Text(
                            text = "ستظهر قائمة الأصناف الأكثر مبيعاً وربحاً بعد إتمام عمليات البيع.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val maxProfit = report.topProducts.maxOf { it.profit }.coerceAtLeast(1.0)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            report.topProducts.forEachIndexed { index, item ->
                                val progress = (item.profit / maxProfit).toFloat().coerceIn(0f, 1f)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${index + 1}. ${item.productName} (${item.unitsSold} قطعة)",
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "بيع: ${FormatUtils.formatNumber(item.revenue)} • تكلفة: ${FormatUtils.formatNumber(item.cost)} • هامش ${FormatUtils.formatPercent(item.marginPercent)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = "+${FormatUtils.formatCurrency(item.profit)}",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(7.dp)),
                                        color = EmeraldVibrant,
                                        trackColor = MaterialTheme.colorScheme.primaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Invoices Cash vs Credit & Debt Collections Breakdown
            item {
                ReportSectionCard(
                    title = "ملخص التحصيل والفواتير (نقدي / آجل / محافظ)",
                    icon = Icons.Filled.AccountBalanceWallet
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "فواتير نقدية",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = FormatUtils.formatCurrency(report.cashInvoicesTotal),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "فواتير آجلة",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = FormatUtils.formatCurrency(report.creditInvoicesTotal),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                        Text(
                            text = "تحصيلات الديون حسب وسيلة الدفع",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        DebtCollectionsBarList(collections = report.paymentCollections)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportHeroBox(
    icon: ImageVector,
    label: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ReportSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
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
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            content()
        }
    }
}
