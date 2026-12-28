package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountStatementBuilder
import com.example.data.model.ExpenseCalculator
import com.example.data.model.ExpenseRecord
import com.example.data.model.FinancialReportCalculator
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
import com.example.ui.util.FinancialReportExporter
import com.example.ui.util.FormatUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinancialReportsScreen(
    uiState: StoreUiState,
    modifier: Modifier = Modifier,
    shopName: String = "متجر المصنعة",
    expenses: List<ExpenseRecord> = emptyList(),
    onOpenExpenses: (() -> Unit)? = null,
    onOpenAccountStatement: (() -> Unit)? = null,
    onOpenCashierStatement: (() -> Unit)? = null,
    topHeaderContent: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    val report = uiState.financialReport
    val expenseSummary = remember(expenses) { ExpenseCalculator.summarize(expenses) }
    val netProfitAfterExpenses = report.allTimeProfit - expenseSummary.allTimeTotal
    var periodMode by remember { mutableStateOf(ReportPeriodMode.DAILY) }

    val nowMillis = remember { System.currentTimeMillis() }
    var customStartMillis by remember { mutableLongStateOf(nowMillis - (29L * 86_400_000L)) }
    var customEndMillis by remember { mutableLongStateOf(nowMillis) }
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }

    val customReport = remember(
        uiState.allSales,
        uiState.allProducts,
        uiState.saleReturns,
        customStartMillis,
        customEndMillis,
        periodMode
    ) {
        if (periodMode == ReportPeriodMode.CUSTOM) {
            FinancialReportCalculator.buildCustomRangeReport(
                sales = uiState.allSales,
                products = uiState.allProducts,
                saleReturns = uiState.saleReturns,
                startMillis = customStartMillis,
                endMillis = customEndMillis
            )
        } else {
            null
        }
    }

    val activeBuckets = remember(report, periodMode, customReport) {
        when (periodMode) {
            ReportPeriodMode.DAILY -> report.dailyBuckets
            ReportPeriodMode.MONTHLY -> report.monthlyBuckets
            ReportPeriodMode.YEARLY -> report.yearlyBuckets
            ReportPeriodMode.CUSTOM -> customReport?.buckets.orEmpty()
        }
    }
    val activeCashierPerformance = remember(report, customReport, periodMode) {
        if (periodMode == ReportPeriodMode.CUSTOM && customReport != null) {
            customReport.cashierPerformance
        } else {
            report.cashierPerformance
        }
    }
    val activeCategories = remember(report, customReport, periodMode) {
        if (periodMode == ReportPeriodMode.CUSTOM && customReport != null) {
            customReport.categoryBreakdown
        } else {
            report.categoryBreakdown
        }
    }
    val activeTopProducts = remember(report, customReport, periodMode) {
        if (periodMode == ReportPeriodMode.CUSTOM && customReport != null) {
            customReport.topProducts
        } else {
            report.topProducts
        }
    }

    val exportPeriodLabel = if (periodMode == ReportPeriodMode.CUSTOM && customReport != null) {
        customReport.label
    } else {
        periodMode.arabicLabel
    }
    val exportSummaryRevenue = customReport?.revenue ?: report.allTimeRevenue
    val exportSummaryCost = customReport?.cost ?: report.allTimeCost
    val exportSummaryProfit = customReport?.profit ?: report.allTimeProfit
    val exportSummarySalesCount = customReport?.salesCount ?: report.allTimeSalesCount
    val exportSummaryUnitsSold = customReport?.unitsSold ?: report.allTimeUnitsSold

    var selectedBucketIndex by remember(periodMode, activeBuckets.size) {
        mutableIntStateOf((activeBuckets.lastIndex).coerceAtLeast(0))
    }

    if (showStartPicker) {
        val startPickerState = rememberDatePickerState(initialSelectedDateMillis = customStartMillis)
        DatePickerDialog(
            onDismissRequest = { showStartPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        startPickerState.selectedDateMillis?.let { picked ->
                            customStartMillis = picked
                            if (customEndMillis < picked) {
                                customEndMillis = picked
                            }
                        }
                        showStartPicker = false
                    }
                ) { Text("اختيار") }
            },
            dismissButton = {
                TextButton(onClick = { showStartPicker = false }) { Text("إلغاء") }
            }
        ) {
            DatePicker(state = startPickerState)
        }
    }

    if (showEndPicker) {
        val endPickerState = rememberDatePickerState(initialSelectedDateMillis = customEndMillis)
        DatePickerDialog(
            onDismissRequest = { showEndPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        endPickerState.selectedDateMillis?.let { picked ->
                            customEndMillis = picked
                            if (customStartMillis > picked) {
                                customStartMillis = picked
                            }
                        }
                        showEndPicker = false
                    }
                ) { Text("اختيار") }
            },
            dismissButton = {
                TextButton(onClick = { showEndPicker = false }) { Text("إلغاء") }
            }
        ) {
            DatePicker(state = endPickerState)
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
                                            text = "تقارير يومية وشهرية وسنوية وفترة مخصصة مع مقارنة الكاشيرية",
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
                                            putExtra(Intent.EXTRA_SUBJECT, "التقرير المالي — ${shopName.ifBlank { "متجر المصنعة" }}")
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

                            // PDF & Excel Export Actions
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        FinancialReportExporter.createPdfUri(
                                            context = context,
                                            report = report,
                                            shopName = shopName,
                                            periodModeKey = periodMode.name.lowercase(),
                                            periodLabel = exportPeriodLabel,
                                            buckets = activeBuckets,
                                            cashierPerformance = activeCashierPerformance,
                                            categories = activeCategories,
                                            topProducts = activeTopProducts,
                                            summaryRevenue = exportSummaryRevenue,
                                            summaryCost = exportSummaryCost,
                                            summaryProfit = exportSummaryProfit,
                                            summarySalesCount = exportSummarySalesCount,
                                            summaryUnitsSold = exportSummaryUnitsSold
                                        ).onSuccess { uri ->
                                            FinancialReportExporter.shareFile(
                                                context = context,
                                                uri = uri,
                                                mimeType = "application/pdf",
                                                title = "مشاركة التقرير المالي (PDF)"
                                            )
                                        }.onFailure { err ->
                                            Toast.makeText(
                                                context,
                                                "تعذّر إنشاء ملف PDF: ${err.message ?: "خطأ غير متوقع"}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("export_financial_report_pdf_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PictureAsPdf,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("تصدير PDF", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }

                                FilledTonalButton(
                                    onClick = {
                                        FinancialReportExporter.createCsvUri(
                                            context = context,
                                            report = report,
                                            shopName = shopName,
                                            periodModeKey = periodMode.name.lowercase(),
                                            periodLabel = exportPeriodLabel,
                                            buckets = activeBuckets,
                                            cashierPerformance = activeCashierPerformance,
                                            categories = activeCategories,
                                            topProducts = activeTopProducts,
                                            summaryRevenue = exportSummaryRevenue,
                                            summaryCost = exportSummaryCost,
                                            summaryProfit = exportSummaryProfit,
                                            summarySalesCount = exportSummarySalesCount,
                                            summaryUnitsSold = exportSummaryUnitsSold
                                        ).onSuccess { uri ->
                                            FinancialReportExporter.shareFile(
                                                context = context,
                                                uri = uri,
                                                mimeType = "text/csv",
                                                title = "مشاركة التقرير المالي (Excel CSV)"
                                            )
                                        }.onFailure { err ->
                                            Toast.makeText(
                                                context,
                                                "تعذّر إنشاء ملف Excel: ${err.message ?: "خطأ غير متوقع"}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("export_financial_report_csv_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.TableView,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("تصدير Excel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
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
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (onOpenCashierStatement != null) {
                                Surface(
                                    onClick = onOpenCashierStatement,
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color.White.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("open_cashier_statement_from_report_button")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 14.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ReceiptLong,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "كشف حساب الكاشير وإغلاق الوردية",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Operational Expenses & Real Net Profit Card (Manager only when callback provided or expenses present)
            if (onOpenExpenses != null || expenses.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("financial_expenses_summary_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                    Icon(
                                        imageVector = Icons.Filled.ReceiptLong,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "المصروفات التشغيلية وصافي الربح الحقيقي",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "الربح التراكمي بعد خصم إيجارات ورواتب وكهرباء ومصروفات المتجر",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ExpenseStatMiniBox(
                                    label = "مصروفات اليوم",
                                    value = FormatUtils.formatCurrency(expenseSummary.todayTotal),
                                    modifier = Modifier.weight(1f)
                                )
                                ExpenseStatMiniBox(
                                    label = "مصروفات الشهر",
                                    value = FormatUtils.formatCurrency(expenseSummary.thisMonthTotal),
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ExpenseStatMiniBox(
                                    label = "إجمالي المصروفات",
                                    value = FormatUtils.formatCurrency(expenseSummary.allTimeTotal),
                                    modifier = Modifier.weight(1f)
                                )
                                ExpenseStatMiniBox(
                                    label = "صافي الربح بعد المصروفات",
                                    value = FormatUtils.formatCurrency(netProfitAfterExpenses),
                                    isHighlight = true,
                                    isNegative = netProfitAfterExpenses < 0.0,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            if (onOpenExpenses != null) {
                                OutlinedButton(
                                    onClick = onOpenExpenses,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("open_expenses_from_report_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ReceiptLong,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "إدارة المصروفات التشغيلية (${expenseSummary.count})",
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

            // Period Mode Selector (Daily / Monthly / Yearly / Custom)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReportPeriodMode.entries.forEach { mode ->
                        val selected = periodMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { periodMode = mode },
                            leadingIcon = if (mode == ReportPeriodMode.CUSTOM) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.DateRange,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            label = {
                                Text(
                                    text = mode.arabicLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1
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
                                .testTag("report_period_${mode.name.lowercase()}")
                        )
                    }
                }
            }

            // Custom Date Range Picker + KPI Summary
            if (periodMode == ReportPeriodMode.CUSTOM && customReport != null) {
                item {
                    ReportSectionCard(
                        title = "تقرير الفترة المخصصة",
                        icon = Icons.Filled.DateRange
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showStartPicker = true },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("custom_range_start_button")
                                ) {
                                    Text(
                                        text = "من: ${FormatUtils.formatDate(customStartMillis)}",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(
                                    onClick = { showEndPicker = true },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("custom_range_end_button")
                                ) {
                                    Text(
                                        text = "إلى: ${FormatUtils.formatDate(customEndMillis)}",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MiniRangeStatBox(
                                    label = "المبيعات",
                                    value = FormatUtils.formatCurrency(customReport.revenue),
                                    accent = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                MiniRangeStatBox(
                                    label = "صافي الربح",
                                    value = FormatUtils.formatCurrency(customReport.profit),
                                    accent = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MiniRangeStatBox(
                                    label = "التكلفة",
                                    value = FormatUtils.formatCurrency(customReport.cost),
                                    accent = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                MiniRangeStatBox(
                                    label = "العمليات / القطع",
                                    value = "${customReport.salesCount} / ${customReport.unitsSold} • ${FormatUtils.formatPercent(customReport.marginPercent)}",
                                    accent = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Interactive Sales & Profit Chart Card
            item {
                val chartTitle = when (periodMode) {
                    ReportPeriodMode.DAILY -> "الرسم البياني اليومي للمبيعات والأرباح"
                    ReportPeriodMode.MONTHLY -> "الرسم البياني الشهري للمبيعات والأرباح (6 أشهر)"
                    ReportPeriodMode.YEARLY -> "الرسم البياني السنوي للمبيعات والأرباح (12 شهراً)"
                    ReportPeriodMode.CUSTOM -> "الرسم البياني للفترة المخصصة"
                }
                ReportSectionCard(
                    title = chartTitle,
                    icon = Icons.Filled.ShowChart
                ) {
                    SalesAndProfitChart(
                        buckets = activeBuckets,
                        selectedIndex = selectedBucketIndex,
                        onSelectIndex = { selectedBucketIndex = it }
                    )
                }
            }

            // Detailed Movement Breakdown
            item {
                val breakdownTitle = when (periodMode) {
                    ReportPeriodMode.DAILY -> "تفاصيل الحركة اليومية (بيع / تكلفة / ربح)"
                    ReportPeriodMode.MONTHLY -> "تفاصيل الحركة الشهرية (آخر 6 أشهر)"
                    ReportPeriodMode.YEARLY -> "تفاصيل الحركة السنوية (آخر 12 شهراً)"
                    ReportPeriodMode.CUSTOM -> "تفاصيل الحركة للفترة المخصصة"
                }
                ReportSectionCard(
                    title = breakdownTitle,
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

            // Cashier Performance Comparison Card
            item {
                ReportSectionCard(
                    title = if (periodMode == ReportPeriodMode.CUSTOM) {
                        "مقارنة أداء الكاشيرية (الفترة المخصصة)"
                    } else {
                        "مقارنة أداء الكاشيرية والمبيعات"
                    },
                    icon = Icons.Filled.Groups
                ) {
                    if (activeCashierPerformance.isEmpty()) {
                        Text(
                            text = "ستظهر مقارنة مبيعات وأرباح كل كاشير بعد إتمام عمليات البيع.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val maxRev = activeCashierPerformance.maxOf { it.revenue }.coerceAtLeast(1.0)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            activeCashierPerformance.forEachIndexed { idx, metric ->
                                val progress = (metric.revenue / maxRev).toFloat().coerceIn(0f, 1f)
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cashier_perf_row_${metric.cashierKey}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${idx + 1}. ${metric.displayName}",
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${metric.salesCount} عملية • ${metric.unitsSold} قطعة • حصة ${FormatUtils.formatPercent(metric.sharePercent)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    text = FormatUtils.formatCurrency(metric.revenue),
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "ربح: ${FormatUtils.formatCurrency(metric.profit)} (${FormatUtils.formatPercent(metric.marginPercent)})",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        LinearProgressIndicator(
                                            progress = { progress },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(7.dp)
                                                .clip(RoundedCornerShape(7.dp)),
                                            color = EmeraldPrimary,
                                            trackColor = MaterialTheme.colorScheme.primaryContainer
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
                    CategoryBreakdownDonutChart(categories = activeCategories)
                }
            }

            // Top Selling Products Card
            item {
                ReportSectionCard(
                    title = "الأصناف الأعلى ربحاً ومبيعاً",
                    icon = Icons.Filled.Star
                ) {
                    if (activeTopProducts.isEmpty()) {
                        Text(
                            text = "ستظهر قائمة الأصناف الأكثر مبيعاً وربحاً بعد إتمام عمليات البيع.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val maxProfit = activeTopProducts.maxOf { it.profit }.coerceAtLeast(1.0)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            activeTopProducts.forEachIndexed { index, item ->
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
private fun MiniRangeStatBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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

@Composable
private fun ExpenseStatMiniBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    isHighlight: Boolean = false,
    isNegative: Boolean = false
) {
    val bgColor = when {
        isNegative -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
        isHighlight -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    }
    val valueColor = when {
        isNegative -> MaterialTheme.colorScheme.error
        isHighlight -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

