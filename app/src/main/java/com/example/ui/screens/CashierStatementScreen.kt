package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.InvoiceWithItems
import com.example.data.model.CashVarianceStatus
import com.example.data.model.CashierIdentity
import com.example.data.model.CashierStatementCalculator
import com.example.data.model.CashierStatementPeriod
import com.example.data.model.CashierStatementSnapshot
import com.example.data.model.ClosedCashierStatement
import com.example.ui.StoreUiState
import com.example.ui.components.emeraldAmbientBackdrop
import com.example.ui.theme.AlertError
import com.example.ui.theme.AlertErrorContainer
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandBlueTint
import com.example.ui.theme.BrandMutedText
import com.example.ui.theme.BrandNavy
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.BrandOrangeTint
import com.example.ui.theme.BrandOutline
import com.example.ui.theme.BrandSurface
import com.example.ui.util.CashierStatementExporter
import com.example.ui.util.FormatUtils

private enum class StatementScreenTab(val label: String) {
    LIVE("كشف الحساب"),
    CLOSED_HISTORY("السجل المغلق")
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CashierStatementScreen(
    uiState: StoreUiState,
    cashierName: String,
    isManager: Boolean = false,
    shopName: String = "متجر المصنعة",
    currentUserId: String = "",
    showBackButton: Boolean = false,
    snackbarHostState: SnackbarHostState? = null,
    onBackClick: () -> Unit = {},
    onOpenReceipt: (InvoiceWithItems) -> Unit = {},
    onCloseStatement: (
        snapshot: CashierStatementSnapshot,
        actualReceivedCash: Double,
        notes: String,
        onResult: (Result<ClosedCashierStatement>) -> Unit
    ) -> Unit = { _, _, _, cb -> cb(Result.failure(UnsupportedOperationException("غير متاح"))) }
) {
    if (showBackButton) {
        BackHandler { onBackClick() }
    }
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(StatementScreenTab.LIVE) }
    var selectedPeriod by remember { mutableStateOf(CashierStatementPeriod.TODAY) }
    val todayStart = remember { CashierStatementCalculator.startOfDayMillis(System.currentTimeMillis()) }
    val todayEnd = remember { CashierStatementCalculator.endOfDayMillis(System.currentTimeMillis()) }
    var customStartMillis by remember { mutableLongStateOf(todayStart) }
    var customEndMillis by remember { mutableLongStateOf(todayEnd) }
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }

    val availableCashiers = remember(uiState.availableCashiers, currentUserId, cashierName, isManager) {
        if (!isManager) {
            listOf(CashierIdentity(uid = currentUserId, name = cashierName.ifBlank { "الكاشير" }))
        } else if (uiState.availableCashiers.isNotEmpty()) {
            uiState.availableCashiers
        } else {
            listOf(CashierIdentity(uid = currentUserId, name = cashierName.ifBlank { "المدير" }))
        }
    }

    var selectedCashierKey by remember(availableCashiers, isManager) {
        mutableStateOf(
            if (isManager) {
                availableCashiers.firstOrNull()?.let { it.uid.ifBlank { it.name } }.orEmpty()
            } else {
                currentUserId.ifBlank { cashierName }
            }
        )
    }

    val activeCashier = remember(availableCashiers, selectedCashierKey, currentUserId, cashierName) {
        availableCashiers.firstOrNull { it.uid.ifBlank { it.name } == selectedCashierKey }
            ?: availableCashiers.firstOrNull()
            ?: CashierIdentity(uid = currentUserId, name = cashierName.ifBlank { "الكاشير" })
    }

    val salesSource = remember(uiState.allSalesIncludingReturns, uiState.shopSales) {
        if (uiState.allSalesIncludingReturns.isNotEmpty()) uiState.allSalesIncludingReturns else uiState.shopSales
    }

    val snapshot = remember(
        activeCashier,
        selectedPeriod,
        salesSource,
        uiState.debtPayments,
        uiState.closedCashierStatements,
        uiState.saleReturns,
        customStartMillis,
        customEndMillis
    ) {
        CashierStatementCalculator.calculate(
            cashierUid = activeCashier.uid,
            cashierName = activeCashier.name,
            period = selectedPeriod,
            allSalesIncludingReturns = salesSource,
            allDebtPayments = uiState.debtPayments,
            closedStatements = uiState.closedCashierStatements,
            customStartMillis = customStartMillis,
            customEndMillis = customEndMillis,
            saleReturns = uiState.saleReturns
        )
    }

    var actualCashText by remember(activeCashier.uid, activeCashier.name, selectedPeriod) { mutableStateOf("") }
    var closingNotes by remember { mutableStateOf("") }
    var showCloseConfirm by remember { mutableStateOf(false) }
    var isClosing by remember { mutableStateOf(false) }
    var localFeedback by remember { mutableStateOf<String?>(null) }

    val actualCashValue = actualCashText.toDoubleOrNull()
    val varianceResult = actualCashValue?.let {
        CashierStatementCalculator.calculateVariance(snapshot.expectedHandoverCash, it)
    }

    val visibleClosedStatements = remember(uiState.closedCashierStatements, isManager, activeCashier, currentUserId, cashierName) {
        if (isManager) {
            uiState.closedCashierStatements
        } else {
            uiState.closedCashierStatements.filter {
                CashierStatementCalculator.matchesCashier(it.cashierUid, it.cashierName, currentUserId, cashierName)
            }
        }
    }

    fun shareUri(uri: android.net.Uri, mimeType: String, chooserTitle: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { context.startActivity(Intent.createChooser(intent, chooserTitle)) }
            .onFailure { localFeedback = "تعذرت المشاركة: ${it.localizedMessage}" }
    }

    if (showStartPicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = customStartMillis)
        DatePickerDialog(
            onDismissRequest = { showStartPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { customStartMillis = it }
                    showStartPicker = false
                }) { Text("اختيار") }
            },
            dismissButton = { TextButton(onClick = { showStartPicker = false }) { Text("إلغاء") } }
        ) { DatePicker(state = state) }
    }

    if (showEndPicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = customEndMillis)
        DatePickerDialog(
            onDismissRequest = { showEndPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { customEndMillis = it }
                    showEndPicker = false
                }) { Text("اختيار") }
            },
            dismissButton = { TextButton(onClick = { showEndPicker = false }) { Text("إلغاء") } }
        ) { DatePicker(state = state) }
    }

    if (showCloseConfirm) {
        val finalActual = actualCashValue ?: snapshot.expectedHandoverCash
        val v = CashierStatementCalculator.calculateVariance(snapshot.expectedHandoverCash, finalActual)
        AlertDialog(
            onDismissRequest = { if (!isClosing) showCloseConfirm = false },
            icon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = BrandOrange) },
            title = { Text("تأكيد إغلاق الوردية وتسليم") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("الكاشير: ${activeCashier.name}", fontWeight = FontWeight.Bold)
                    Text("الفترة: ${selectedPeriod.arabicLabel}")
                    Text("المفروض تسليمه: ${FormatUtils.formatCurrency(snapshot.expectedHandoverCash)}")
                    Text("المستلم فعليًا: ${FormatUtils.formatCurrency(finalActual)}", fontWeight = FontWeight.Bold)
                    val vLabel = if (v.status == CashVarianceStatus.MATCHED) {
                        "مطابق تمامًا"
                    } else {
                        "${v.status.arabicLabel}: ${FormatUtils.formatCurrency(v.absDifference)}"
                    }
                    Text("الفرق: $vLabel", color = when (v.status) {
                        CashVarianceStatus.MATCHED -> BrandBlue
                        CashVarianceStatus.SHORTAGE -> AlertError
                        CashVarianceStatus.SURPLUS -> BrandOrange
                    }, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "بعد الإغلاق يتم تثبيت الكشف نهائيًا ولا يقبل التعديل.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandMutedText
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!isClosing) {
                            isClosing = true
                            onCloseStatement(snapshot, finalActual, closingNotes) { result ->
                                isClosing = false
                                showCloseConfirm = false
                                result.onSuccess {
                                    actualCashText = ""
                                    closingNotes = ""
                                    activeTab = StatementScreenTab.CLOSED_HISTORY
                                }.onFailure { err ->
                                    localFeedback = err.message ?: "تعذر إغلاق الوردية"
                                }
                            }
                        }
                    },
                    enabled = !isClosing,
                    colors = ButtonDefaults.buttonColors(containerColor = BrandOrange, contentColor = Color.White),
                    modifier = Modifier.testTag("confirm_close_shift_button")
                ) {
                    Text("تثبيت وإغلاق", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { if (!isClosing) showCloseConfirm = false },
                    enabled = !isClosing
                ) { Text("إلغاء") }
            }
        )
    }

    val content: @Composable (Modifier) -> Unit = { listModifier ->
        LazyColumn(
            modifier = listModifier
                .fillMaxSize()
                .testTag("cashier_statement_screen"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Switcher: Live Statement / Closed History
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatementScreenTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        Surface(
                            onClick = { activeTab = tab },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) BrandNavy else BrandSurface,
                            border = if (selected) null else BorderStroke(1.dp, BrandOutline),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("statement_tab_${tab.name.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (tab == StatementScreenTab.CLOSED_HISTORY) {
                                        "${tab.label} (${visibleClosedStatements.size})"
                                    } else {
                                        tab.label
                                    },
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (selected) Color.White else BrandNavy
                                )
                            }
                        }
                    }
                }
            }

            if (localFeedback != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BrandOrangeTint,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp)
                    ) {
                        Text(
                            text = localFeedback.orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = BrandNavy,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            if (activeTab == StatementScreenTab.CLOSED_HISTORY) {
                if (visibleClosedStatements.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = BrandSurface,
                            border = BorderStroke(1.dp, BrandOutline),
                            modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(34.dp))
                                Text("لا توجد كشوف مغلقة بعد", fontWeight = FontWeight.Bold, color = BrandNavy)
                                Text(
                                    "عند إغلاق الوردية وتسليم المبلغ سيظهر الكشف المثبّت هنا.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrandMutedText,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(visibleClosedStatements, key = { it.id }) { closed ->
                        Box(modifier = Modifier.widthIn(max = 680.dp)) {
                            ClosedCashierStatementCard(
                                statement = closed,
                                onShareImage = {
                                    CashierStatementExporter.createClosedImageUri(
                                        context, closed, shopName, includeProfit = true
                                    ).onSuccess { shareUri(it, "image/png", "مشاركة كشف الوردية") }
                                        .onFailure { localFeedback = it.localizedMessage }
                                },
                                onSharePdf = {
                                    CashierStatementExporter.createClosedPdfUri(
                                        context, closed, shopName, includeProfit = true
                                    ).onSuccess { shareUri(it, "application/pdf", "مشاركة كشف الوردية PDF") }
                                        .onFailure { localFeedback = it.localizedMessage }
                                },
                                onPrint = {
                                    CashierStatementExporter.printClosed(
                                        context, closed, shopName, includeProfit = true
                                    ).onFailure { localFeedback = it.localizedMessage }
                                }
                            )
                        }
                    }
                }
            } else {
                // Manager-only cashier selector
                if (isManager && availableCashiers.size > 1) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "اختر الكاشير",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = BrandNavy
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                availableCashiers.forEach { cashier ->
                                    val key = cashier.uid.ifBlank { cashier.name }
                                    val selected = key == (activeCashier.uid.ifBlank { activeCashier.name })
                                    FilterChip(
                                        selected = selected,
                                        onClick = { selectedCashierKey = key },
                                        leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        label = { Text(cashier.name) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = BrandNavy,
                                            selectedLabelColor = Color.White,
                                            selectedLeadingIconColor = Color.White
                                        ),
                                        modifier = Modifier.height(48.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Period selector chips
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CashierStatementPeriod.entries.forEach { period ->
                                FilterChip(
                                    selected = selectedPeriod == period,
                                    onClick = { selectedPeriod = period },
                                    label = { Text(period.arabicLabel) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = BrandBlue,
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("statement_period_${period.name.lowercase()}")
                                )
                            }
                        }
                        if (selectedPeriod == CashierStatementPeriod.CUSTOM) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showStartPicker = true },
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(Icons.Filled.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("من: ${FormatUtils.formatDate(customStartMillis)}", style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(
                                    onClick = { showEndPicker = true },
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(Icons.Filled.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("إلى: ${FormatUtils.formatDate(customEndMillis)}", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                // Main Summary Card
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp)
                            .testTag("cashier_statement_summary_card")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Brush.linearGradient(listOf(BrandNavy, BrandBlue)))
                                .padding(16.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "كشف حساب: ${activeCashier.name}",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                            color = Color.White
                                        )
                                        Text(
                                            text = "${selectedPeriod.arabicLabel} • ${FormatUtils.formatDate(snapshot.periodStartMillis)} - ${FormatUtils.formatDate(snapshot.periodEndMillis)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.85f)
                                        )
                                    }
                                    Surface(color = Color.White.copy(alpha = 0.16f), shape = RoundedCornerShape(12.dp)) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.padding(8.dp).size(22.dp)
                                        )
                                    }
                                }

                                // Highlighted Expected Handover Cash
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = BrandOrange.copy(alpha = 0.92f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "المبلغ المفروض تسليمه",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White
                                        )
                                        Text(
                                            text = FormatUtils.formatCurrency(snapshot.expectedHandoverCash),
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                                            color = Color.White,
                                            modifier = Modifier.testTag("statement_expected_handover_cash")
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StatementMetricTile("عدد العمليات", "${snapshot.operationsCount}", modifier = Modifier.weight(1f))
                                    StatementMetricTile("إجمالي المبيعات", FormatUtils.formatCurrency(snapshot.totalSalesAmount), modifier = Modifier.weight(1f))
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StatementMetricTile("إجمالي الربح", FormatUtils.formatCurrency(snapshot.totalProfitAmount), modifier = Modifier.weight(1f))
                                    StatementMetricTile("المرتجعات والملغي (${snapshot.returnsCount})", FormatUtils.formatCurrency(snapshot.returnsAmount), modifier = Modifier.weight(1f))
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StatementMetricTile("صافي المبيعات", FormatUtils.formatCurrency(snapshot.netSalesAmount), modifier = Modifier.weight(1f))
                                    StatementMetricTile("تحصيل ديون كاش", FormatUtils.formatCurrency(snapshot.collectedDebtPaymentsTotal), modifier = Modifier.weight(1f))
                                }
                                if (snapshot.cashRefundsFromReturns > 0.01) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        StatementMetricTile(
                                            "مرتجع نقدي (${snapshot.activeSaleReturns.size})",
                                            "- ${FormatUtils.formatCurrency(snapshot.cashRefundsFromReturns)}",
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (snapshot.exchangeCashPaidByCustomers > 0.01) {
                                            StatementMetricTile(
                                                "فرق استبدال مستلم",
                                                FormatUtils.formatCurrency(snapshot.exchangeCashPaidByCustomers),
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Cash vs Debt Separation Cards
                item {
                    CashDebtSeparationCard(
                        snapshot = snapshot,
                        modifier = Modifier.widthIn(max = 680.dp)
                    )
                }

                // Actual Received Cash + Variance + Close Shift
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = BrandSurface,
                        border = BorderStroke(1.dp, BrandOutline),
                        modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "تسوية وإغلاق الوردية",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = BrandNavy
                            )
                            OutlinedTextField(
                                value = actualCashText,
                                onValueChange = { raw -> actualCashText = raw.filter { it.isDigit() || it == '.' } },
                                label = { Text("المبلغ المستلم فعليًا (ر.ي)") },
                                placeholder = { Text(FormatUtils.formatNumber(snapshot.expectedHandoverCash)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("statement_actual_received_input")
                            )

                            if (varianceResult != null) {
                                val varColor = when (varianceResult.status) {
                                    CashVarianceStatus.MATCHED -> BrandBlue
                                    CashVarianceStatus.SHORTAGE -> AlertError
                                    CashVarianceStatus.SURPLUS -> BrandOrange
                                }
                                val varBg = when (varianceResult.status) {
                                    CashVarianceStatus.MATCHED -> BrandBlueTint
                                    CashVarianceStatus.SHORTAGE -> AlertErrorContainer
                                    CashVarianceStatus.SURPLUS -> BrandOrangeTint
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = varBg,
                                    modifier = Modifier.fillMaxWidth().testTag("statement_variance_badge")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = varianceResult.status.arabicLabel,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                            color = varColor
                                        )
                                        Text(
                                            text = if (varianceResult.status == CashVarianceStatus.MATCHED) {
                                                "مطابق تمامًا"
                                            } else {
                                                FormatUtils.formatCurrency(varianceResult.absDifference)
                                            },
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                            color = varColor
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = closingNotes,
                                onValueChange = { closingNotes = it },
                                label = { Text("ملاحظات الإغلاق (اختياري)") },
                                maxLines = 2,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Button(
                                onClick = { showCloseConfirm = true },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = BrandOrange, contentColor = Color.White),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("close_shift_button")
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("إغلاق الوردية وتسليم", fontWeight = FontWeight.Bold)
                            }

                            StatementExportActionsRow(
                                onShareImage = {
                                    CashierStatementExporter.createSnapshotImageUri(
                                        context, snapshot, shopName, actualCashValue, closingNotes, includeProfit = true
                                    ).onSuccess { shareUri(it, "image/png", "مشاركة كشف حساب الكاشير") }
                                        .onFailure { localFeedback = it.localizedMessage }
                                },
                                onSharePdf = {
                                    CashierStatementExporter.createSnapshotPdfUri(
                                        context, snapshot, shopName, actualCashValue, closingNotes, includeProfit = true
                                    ).onSuccess { shareUri(it, "application/pdf", "مشاركة كشف حساب الكاشير PDF") }
                                        .onFailure { localFeedback = it.localizedMessage }
                                },
                                onPrint = {
                                    CashierStatementExporter.printSnapshot(
                                        context, snapshot, shopName, actualCashValue, closingNotes, includeProfit = true
                                    ).onFailure { localFeedback = it.localizedMessage }
                                },
                                tagPrefix = "active_stmt"
                            )
                        }
                    }
                }

                // Detailed Operations Header
                item {
                    Text(
                        text = "العمليات التفصيلية (${snapshot.completedSales.size + snapshot.collectedDebtPayments.size + snapshot.returnedSales.size + snapshot.activeSaleReturns.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = BrandNavy,
                        modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
                    )
                }

                if (snapshot.completedSales.isEmpty() && snapshot.collectedDebtPayments.isEmpty() && snapshot.returnedSales.isEmpty() && snapshot.activeSaleReturns.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = BrandSurface,
                            border = BorderStroke(1.dp, BrandOutline),
                            modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
                        ) {
                            Text(
                                text = "لا توجد عمليات مسجلة لهذا الكاشير في الفترة المحددة.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = BrandMutedText,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    }
                } else {
                    items(snapshot.completedSales, key = { "sale_${it.id}_${it.soldAt}" }) { sale ->
                        Box(modifier = Modifier.widthIn(max = 680.dp)) {
                            StatementOperationSaleRow(sale = sale, isReturn = false)
                        }
                    }
                    items(snapshot.collectedDebtPayments, key = { "pay_${it.id}_${it.paidAt}" }) { pay ->
                        Box(modifier = Modifier.widthIn(max = 680.dp)) {
                            StatementDebtCollectionRow(payment = pay)
                        }
                    }
                    items(snapshot.activeSaleReturns, key = { "sret_${it.id}_${it.createdAtMillis}" }) { ret ->
                        Box(modifier = Modifier.widthIn(max = 680.dp)) {
                            StatementSaleReturnRow(record = ret)
                        }
                    }
                    items(snapshot.returnedSales, key = { "ret_${it.id}_${it.soldAt}" }) { sale ->
                        Box(modifier = Modifier.widthIn(max = 680.dp)) {
                            StatementOperationSaleRow(sale = sale, isReturn = true)
                        }
                    }
                }
            }
        }
    }

    if (showBackButton) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { snackbarHostState?.let { SnackbarHost(hostState = it) } },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "كشف حساب الكاشير",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBackClick,
                            modifier = Modifier.testTag("cashier_statement_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                        }
                    }
                )
            }
        ) { innerPadding ->
            content(
                Modifier
                    .emeraldAmbientBackdrop()
                    .padding(innerPadding)
            )
        }
    } else {
        content(Modifier)
    }
}
