package com.example.ui.screens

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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditScore
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.DebtEntity
import com.example.data.local.InvoiceWithItems
import com.example.data.local.ProductEntity
import com.example.data.model.ReturnItemCondition
import com.example.data.model.ReturnReason
import com.example.data.model.ReturnRefundMethod
import com.example.data.model.SaleReturnCalculator
import com.example.data.model.SaleReturnLineItem
import com.example.data.model.SaleReturnRecord
import com.example.data.model.SaleReturnReplacementItem
import com.example.data.model.SaleReturnStatus
import com.example.ui.StoreUiState
import com.example.ui.theme.BrandBackground
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandBlueTint
import com.example.ui.theme.BrandMutedText
import com.example.ui.theme.BrandNavy
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.BrandOrangeTint
import com.example.ui.theme.BrandOutline
import com.example.ui.theme.BrandSurface
import com.example.ui.theme.InvoiceMatchGreenBg
import com.example.ui.theme.InvoiceMatchGreenBorder
import com.example.ui.theme.InvoiceMatchGreenInk
import com.example.ui.theme.InvoiceMismatchRedBg
import com.example.ui.theme.InvoiceMismatchRedBorder
import com.example.ui.theme.InvoiceMismatchRedInk
import com.example.ui.theme.InvoiceReviewYellowBg
import com.example.ui.theme.InvoiceReviewYellowBorder
import com.example.ui.theme.InvoiceReviewYellowInk
import com.example.ui.util.FormatUtils

private enum class SaleReturnScreenTab(val label: String) {
    NEW_RETURN("مرتجع جديد"),
    HISTORY("سجل المرتجعات")
}

private enum class ReturnSourceMode(val label: String) {
    FROM_INVOICE("من فاتورة"),
    NO_INVOICE("بدون فاتورة")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SaleReturnScreen(
    uiState: StoreUiState,
    actorName: String,
    isManager: Boolean,
    initialInvoice: InvoiceWithItems? = null,
    snackbarHostState: SnackbarHostState? = null,
    onCreateReturn: (SaleReturnRecord, (Result<SaleReturnRecord>) -> Unit) -> Unit,
    onVoidReturn: (returnId: String, reason: String, onResult: (Result<Unit>) -> Unit) -> Unit,
    onShowMessage: (String) -> Unit = {},
    onBackClick: () -> Unit
) {
    var activeTab by remember { mutableStateOf(SaleReturnScreenTab.NEW_RETURN) }
    var sourceMode by remember { mutableStateOf(ReturnSourceMode.FROM_INVOICE) }
    var invoiceSearchQuery by remember { mutableStateOf("") }
    var todayInvoicesOnly by remember { mutableStateOf(true) }
    var selectedInvoice by remember { mutableStateOf<InvoiceWithItems?>(initialInvoice) }

    var manualProductSearch by remember { mutableStateOf("") }
    var returnLines by remember { mutableStateOf<List<SaleReturnLineItem>>(emptyList()) }
    var customerName by remember { mutableStateOf(initialInvoice?.invoice?.customerName.orEmpty()) }
    var customerPhone by remember { mutableStateOf("") }
    var selectedReason by remember { mutableStateOf(ReturnReason.CHANGED_MIND) }
    var notes by remember { mutableStateOf("") }
    var selectedRefundMethod by remember { mutableStateOf(ReturnRefundMethod.CASH) }
    var selectedDebtId by remember { mutableStateOf<Long?>(null) }

    var replacementSearch by remember { mutableStateOf("") }
    var replacementItems by remember { mutableStateOf<List<SaleReturnReplacementItem>>(emptyList()) }

    var validationError by remember { mutableStateOf<String?>(null) }
    var showConfirmDialog by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    var historySearchQuery by remember { mutableStateOf("") }
    var pendingVoidRecord by remember { mutableStateOf<SaleReturnRecord?>(null) }
    var isVoiding by remember { mutableStateOf(false) }

    val productsById = remember(uiState.allProducts) {
        uiState.allProducts.associateBy { it.id }
    }

    val unpaidDebts = remember(uiState.debts) {
        uiState.debts.filter { !it.isPaid && it.remainingAmount > 0.001 }
    }

    // Load initial preselected invoice lines when launched from invoice history
    LaunchedEffect(initialInvoice?.invoice?.id) {
        val inv = initialInvoice ?: return@LaunchedEffect
        sourceMode = ReturnSourceMode.FROM_INVOICE
        selectedInvoice = inv
        customerName = inv.invoice.customerName
        returnLines = SaleReturnCalculator.buildLinesFromInvoice(inv, productsById, uiState.saleReturns)
        validationError = null
    }

    val matchingDebt: DebtEntity? = remember(selectedInvoice, customerName, selectedDebtId, unpaidDebts) {
        val explicit = selectedDebtId?.let { id -> unpaidDebts.firstOrNull { it.id == id } }
        explicit ?: SaleReturnCalculator.findMatchingUnpaidDebt(selectedInvoice, customerName, unpaidDebts)
    }

    val refundRule = remember(selectedInvoice, matchingDebt, uiState.saleReturns) {
        SaleReturnCalculator.resolveAllowedRefundMethods(selectedInvoice, matchingDebt, uiState.saleReturns)
    }

    // Enforce critical debt rule immediately whenever invoice or debt changes
    LaunchedEffect(refundRule.forcedDebtDeduction) {
        if (refundRule.forcedDebtDeduction) {
            selectedRefundMethod = ReturnRefundMethod.DEBT_DEDUCTION
            replacementItems = emptyList()
        } else if (selectedRefundMethod !in refundRule.allowedMethods) {
            selectedRefundMethod = refundRule.allowedMethods.firstOrNull() ?: ReturnRefundMethod.CASH
        }
    }

    val maxDebtDeduction = when {
        matchingDebt != null -> matchingDebt.remainingAmount
        refundRule.forcedDebtDeduction -> refundRule.remainingInvoiceDebt
        else -> 0.0
    }

    val breakdown = remember(returnLines, replacementItems, selectedRefundMethod, maxDebtDeduction) {
        SaleReturnCalculator.computeBreakdown(
            items = returnLines,
            replacementItems = replacementItems,
            refundMethod = selectedRefundMethod,
            maxDebtDeduction = if (matchingDebt != null || refundRule.forcedDebtDeduction) maxDebtDeduction else Double.MAX_VALUE
        )
    }

    val filteredInvoices = remember(uiState.invoices, invoiceSearchQuery, todayInvoicesOnly) {
        SaleReturnCalculator.filterInvoices(
            invoices = uiState.invoices,
            query = invoiceSearchQuery,
            todayOnly = todayInvoicesOnly
        )
    }

    val filteredManualProducts = remember(uiState.allProducts, manualProductSearch) {
        val q = manualProductSearch.trim()
        uiState.allProducts
            .filter {
                if (q.isEmpty()) true else {
                    it.name.contains(q, ignoreCase = true) ||
                        it.barcode.contains(q, ignoreCase = true)
                }
            }
            .take(12)
    }

    val filteredReplacementProducts = remember(uiState.allProducts, replacementSearch) {
        val q = replacementSearch.trim()
        uiState.allProducts
            .filter { product ->
                product.isAvailableForSale && product.stockQuantity > 0 &&
                    (q.isEmpty() ||
                        product.name.contains(q, ignoreCase = true) ||
                        product.barcode.contains(q, ignoreCase = true))
            }
            .take(12)
    }

    val filteredHistory = remember(uiState.saleReturns, historySearchQuery) {
        val q = historySearchQuery.trim()
        if (q.isEmpty()) uiState.saleReturns else {
            uiState.saleReturns.filter { rec ->
                rec.returnNumber.contains(q, ignoreCase = true) ||
                    rec.invoiceNumber.contains(q, ignoreCase = true) ||
                    rec.customerName.contains(q, ignoreCase = true) ||
                    rec.createdByName.contains(q, ignoreCase = true) ||
                    rec.items.any { it.productName.contains(q, ignoreCase = true) }
            }
        }
    }

    val selectInvoice: (InvoiceWithItems) -> Unit = { inv ->
        selectedInvoice = inv
        customerName = inv.invoice.customerName
        selectedDebtId = null
        returnLines = SaleReturnCalculator.buildLinesFromInvoice(inv, productsById, uiState.saleReturns)
        validationError = null
        if (returnLines.isEmpty()) {
            onShowMessage("تم إرجاع كامل أصناف هذه الفاتورة مسبقًا")
        }
    }

    val addManualProduct: (ProductEntity) -> Unit = { product ->
        val existingIdx = returnLines.indexOfFirst { it.productId == product.id }
        returnLines = if (existingIdx >= 0) {
            returnLines.mapIndexed { idx, item ->
                if (idx == existingIdx) item.copy(quantity = item.quantity + 1) else item
            }
        } else {
            returnLines + SaleReturnLineItem(
                productId = product.id,
                productDocId = "",
                productName = product.name,
                quantity = 1,
                maxReturnableQty = 9999,
                unitPrice = product.retailPrice,
                unitCost = product.wholesalePrice,
                condition = ReturnItemCondition.RESELLABLE.storageKey
            )
        }
        validationError = null
    }

    val addReplacementProduct: (ProductEntity) -> Unit = { product ->
        val existingIdx = replacementItems.indexOfFirst { it.productId == product.id }
        val currentQty = if (existingIdx >= 0) replacementItems[existingIdx].quantity else 0
        if (currentQty >= product.stockQuantity) {
            onShowMessage("الكمية المطلوبة من \"${product.name}\" تتجاوز المتوفر بالمخزون (${product.stockQuantity})")
        } else {
            replacementItems = if (existingIdx >= 0) {
                replacementItems.mapIndexed { idx, item ->
                    if (idx == existingIdx) item.copy(quantity = item.quantity + 1) else item
                }
            } else {
                replacementItems + SaleReturnReplacementItem(
                    productId = product.id,
                    productDocId = "",
                    productName = product.name,
                    quantity = 1,
                    unitPrice = product.retailPrice,
                    unitCost = product.wholesalePrice
                )
            }
            validationError = null
        }
    }

    val validateBeforeConfirm: () -> Boolean = {
        when {
            returnLines.isEmpty() -> {
                validationError = "يرجى اختيار صنف واحد على الأقل للمرتجع"
                false
            }
            sourceMode == ReturnSourceMode.FROM_INVOICE && selectedInvoice == null -> {
                validationError = "يرجى اختيار الفاتورة الأصلية أو التحويل إلى مرتجع بدون فاتورة"
                false
            }
            selectedRefundMethod == ReturnRefundMethod.DEBT_DEDUCTION && matchingDebt == null && !refundRule.forcedDebtDeduction -> {
                validationError = "يرجى اختيار دين العميل الذي سيُخصم منه مبلغ المرتجع"
                false
            }
            selectedRefundMethod == ReturnRefundMethod.EXCHANGE && replacementItems.isEmpty() -> {
                validationError = "يرجى اختيار صنف بديل واحد على الأقل للاستبدال"
                false
            }
            else -> {
                validationError = null
                true
            }
        }
    }

    if (showConfirmDialog) {
        SaleReturnConfirmDialog(
            invoiceNumber = selectedInvoice?.invoice?.invoiceNumber.orEmpty(),
            customerName = customerName.trim(),
            actorName = actorName.ifBlank { "الكاشير" },
            reason = selectedReason,
            notes = notes.trim(),
            refundMethod = selectedRefundMethod,
            items = returnLines,
            replacementItems = if (selectedRefundMethod == ReturnRefundMethod.EXCHANGE) replacementItems else emptyList(),
            breakdown = breakdown,
            isSaving = isSaving,
            onDismiss = { showConfirmDialog = false },
            onConfirm = {
                if (!isSaving) {
                    isSaving = true
                    val now = System.currentTimeMillis()
                    val record = SaleReturnRecord(
                        returnNumber = SaleReturnCalculator.generateReturnNumber(now),
                        invoiceId = if (sourceMode == ReturnSourceMode.FROM_INVOICE) selectedInvoice?.invoice?.id ?: 0L else 0L,
                        invoiceNumber = if (sourceMode == ReturnSourceMode.FROM_INVOICE) selectedInvoice?.invoice?.invoiceNumber.orEmpty() else "",
                        customerName = customerName.trim(),
                        customerPhone = customerPhone.trim(),
                        reason = selectedReason.storageKey,
                        notes = notes.trim(),
                        refundMethod = selectedRefundMethod.storageKey,
                        items = returnLines,
                        replacementItems = if (selectedRefundMethod == ReturnRefundMethod.EXCHANGE) replacementItems else emptyList(),
                        totalReturnAmount = breakdown.totalReturnAmount,
                        replacementTotalAmount = breakdown.replacementTotalAmount,
                        totalCostLoss = breakdown.totalCostLoss,
                        totalProfitImpact = breakdown.totalProfitImpact,
                        cashRefundAmount = breakdown.cashRefundAmount,
                        exchangeCashPaidByCustomer = breakdown.exchangeCashPaidByCustomer,
                        debtId = if (selectedRefundMethod == ReturnRefundMethod.DEBT_DEDUCTION) matchingDebt?.id ?: 0L else 0L,
                        debtDeductedAmount = breakdown.debtDeductedAmount,
                        status = SaleReturnStatus.ACTIVE.storageKey,
                        createdByName = actorName.ifBlank { "الكاشير" },
                        createdAtMillis = now
                    )
                    onCreateReturn(record) { result ->
                        isSaving = false
                        showConfirmDialog = false
                        result.onSuccess {
                            selectedInvoice = null
                            returnLines = emptyList()
                            replacementItems = emptyList()
                            customerName = ""
                            customerPhone = ""
                            notes = ""
                            selectedDebtId = null
                            validationError = null
                            activeTab = SaleReturnScreenTab.HISTORY
                        }.onFailure { err ->
                            validationError = err.message ?: "تعذر حفظ المرتجع"
                        }
                    }
                }
            }
        )
    }

    pendingVoidRecord?.let { target ->
        VoidSaleReturnDialog(
            record = target,
            isVoiding = isVoiding,
            onDismiss = { pendingVoidRecord = null },
            onConfirmVoid = { reasonText ->
                isVoiding = true
                onVoidReturn(target.id, reasonText) {
                    isVoiding = false
                    pendingVoidRecord = null
                }
            }
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = BrandBackground,
        snackbarHost = { snackbarHostState?.let { SnackbarHost(hostState = it) } },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BrandSurface,
                    titleContentColor = BrandNavy
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.AssignmentReturn,
                            contentDescription = null,
                            tint = InvoiceMismatchRedInk,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "المرتجعات",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = BrandNavy
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier.testTag("sale_return_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = BrandNavy)
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("sale_return_screen"),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Tab Switcher
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SaleReturnScreenTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        Surface(
                            onClick = { activeTab = tab },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) BrandNavy else BrandSurface,
                            border = if (selected) null else BorderStroke(1.dp, BrandOutline),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("return_tab_${tab.name.lowercase()}")
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (tab == SaleReturnScreenTab.NEW_RETURN) {
                                        Icons.AutoMirrored.Filled.AssignmentReturn
                                    } else {
                                        Icons.Filled.History
                                    },
                                    contentDescription = null,
                                    tint = if (selected) Color.White else BrandNavy,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (tab == SaleReturnScreenTab.HISTORY) {
                                        "${tab.label} (${uiState.saleReturns.size})"
                                    } else {
                                        tab.label
                                    },
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (selected) Color.White else BrandNavy,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            if (activeTab == SaleReturnScreenTab.HISTORY) {
                item {
                    OutlinedTextField(
                        value = historySearchQuery,
                        onValueChange = { historySearchQuery = it },
                        placeholder = { Text("بحث برقم المرتجع أو الفاتورة أو العميل أو الصنف...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = BrandBlue) },
                        trailingIcon = {
                            if (historySearchQuery.isNotEmpty()) {
                                IconButton(onClick = { historySearchQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "مسح البحث")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = BrandSurface,
                            unfocusedContainerColor = BrandSurface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp)
                            .testTag("return_history_search_input")
                    )
                }

                if (filteredHistory.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = BrandSurface,
                            border = BorderStroke(1.dp, BrandOutline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 680.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.AssignmentReturn,
                                    contentDescription = null,
                                    tint = BrandBlue.copy(alpha = 0.6f),
                                    modifier = Modifier.size(38.dp)
                                )
                                Text("لا توجد مرتجعات مسجلة بعد", fontWeight = FontWeight.Bold, color = BrandNavy)
                                Text(
                                    "عند حفظ أي مرتجع سيظهر هنا مع رقمه وحالته واسم المنفذ.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrandMutedText,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(filteredHistory, key = { it.id.ifBlank { it.returnNumber } }) { record ->
                        Box(modifier = Modifier.widthIn(max = 680.dp)) {
                            SaleReturnHistoryCard(
                                record = record,
                                isManager = isManager,
                                onVoidClick = { pendingVoidRecord = record }
                            )
                        }
                    }
                }
            } else {
                // Step 1: Select original invoice OR no-invoice return
                item {
                    Box(modifier = Modifier.widthIn(max = 680.dp)) {
                        ReturnStepSectionCard(
                            stepNumber = "1",
                            title = "اختيار الفاتورة الأصلية",
                            subtitle = "اختر فاتورة برقمها أو اسم العميل أو من مبيعات اليوم، أو مرتجع بدون فاتورة"
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ReturnSourceMode.entries.forEach { mode ->
                                    val selected = sourceMode == mode
                                    Surface(
                                        onClick = {
                                            sourceMode = mode
                                            selectedInvoice = null
                                            returnLines = emptyList()
                                            selectedDebtId = null
                                            validationError = null
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) BrandBlue else BrandBackground,
                                        border = BorderStroke(1.dp, if (selected) BrandBlue else BrandOutline),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("return_source_${mode.name.lowercase()}")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = mode.label,
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                color = if (selected) Color.White else BrandNavy
                                            )
                                        }
                                    }
                                }
                            }

                            if (sourceMode == ReturnSourceMode.FROM_INVOICE) {
                                val currentInv = selectedInvoice
                                if (currentInv != null) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = BrandBlueTint,
                                        border = BorderStroke(1.dp, BrandBlue),
                                        modifier = Modifier.fillMaxWidth()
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
                                                    text = "مختارة: ${currentInv.invoice.invoiceNumber}",
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                                    color = BrandNavy
                                                )
                                                Text(
                                                    text = "${FormatUtils.formatDateTime(currentInv.invoice.createdAt)} • ${FormatUtils.formatCurrency(currentInv.invoice.totalAmount)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = BrandMutedText
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    selectedInvoice = null
                                                    returnLines = emptyList()
                                                    selectedDebtId = null
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Text("تغيير", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                } else {
                                    OutlinedTextField(
                                        value = invoiceSearchQuery,
                                        onValueChange = { invoiceSearchQuery = it },
                                        placeholder = { Text("ابحث برقم الفاتورة أو اسم العميل أو الصنف...") },
                                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = BrandBlue) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("return_invoice_search_input")
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChip(
                                            selected = todayInvoicesOnly,
                                            onClick = { todayInvoicesOnly = true },
                                            label = { Text("مبيعات اليوم") },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = BrandOrange,
                                                selectedLabelColor = Color.White
                                            ),
                                            modifier = Modifier.height(48.dp)
                                        )
                                        FilterChip(
                                            selected = !todayInvoicesOnly,
                                            onClick = { todayInvoicesOnly = false },
                                            label = { Text("كل الفواتير (${uiState.invoices.size})") },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = BrandOrange,
                                                selectedLabelColor = Color.White
                                            ),
                                            modifier = Modifier.height(48.dp)
                                        )
                                    }
                                    if (filteredInvoices.isEmpty()) {
                                        Text(
                                            text = if (todayInvoicesOnly) {
                                                "لا توجد فواتير اليوم. جرّب «كل الفواتير» أو «بدون فاتورة»."
                                            } else {
                                                "لا توجد فواتير مطابقة للبحث."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = BrandMutedText,
                                            modifier = Modifier.padding(vertical = 8.dp)
                                        )
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            filteredInvoices.take(15).forEach { entry ->
                                                val hasRet = SaleReturnCalculator.invoiceHasActiveReturn(entry.invoice.id, uiState.saleReturns)
                                                val retTotal = SaleReturnCalculator.returnedTotalForInvoice(entry.invoice.id, uiState.saleReturns)
                                                ReturnInvoicePickerRow(
                                                    entry = entry,
                                                    selected = selectedInvoice?.invoice?.id == entry.invoice.id,
                                                    hasActiveReturn = hasRet,
                                                    alreadyReturnedTotal = retTotal,
                                                    onClick = { selectInvoice(entry) }
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                // No-invoice product picker
                                OutlinedTextField(
                                    value = manualProductSearch,
                                    onValueChange = { manualProductSearch = it },
                                    placeholder = { Text("ابحث باسم المنتج أو الباركود لإضافته...") },
                                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = BrandBlue) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("return_manual_product_search")
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    filteredManualProducts.forEach { product ->
                                        Surface(
                                            onClick = { addManualProduct(product) },
                                            shape = RoundedCornerShape(12.dp),
                                            color = BrandBackground,
                                            border = BorderStroke(1.dp, BrandOutline),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .minimumInteractiveComponentSize()
                                                .testTag("return_manual_add_${product.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(product.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = BrandNavy, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text("${FormatUtils.formatCurrency(product.retailPrice)} • متوفر: ${product.stockQuantity}", style = MaterialTheme.typography.labelSmall, color = BrandMutedText)
                                                }
                                                Icon(Icons.Filled.Add, contentDescription = "إضافة للمرتجع", tint = BrandOrange)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Step 2 & 4: Returned items, capped quantities & resellable vs damaged condition
                item {
                    Box(modifier = Modifier.widthIn(max = 680.dp)) {
                        ReturnStepSectionCard(
                            stepNumber = "2",
                            title = "الأصناف المرتجعة وحالة كل صنف",
                            subtitle = "حدد الكمية (لا تتجاوز المباع في الفاتورة) واختر: صالح للبيع أو تالف"
                        ) {
                            if (returnLines.isEmpty()) {
                                Text(
                                    text = if (sourceMode == ReturnSourceMode.FROM_INVOICE) {
                                        "اختر فاتورة أعلاه لعرض أصنافها القابلة للإرجاع."
                                    } else {
                                        "اختر منتجًا واحدًا على الأقل من البحث أعلاه."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrandMutedText,
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    returnLines.forEach { line ->
                                        ReturnLineItemEditorCard(
                                            line = line,
                                            enforceInvoiceCap = sourceMode == ReturnSourceMode.FROM_INVOICE,
                                            onQuantityChange = { newQty ->
                                                returnLines = returnLines.map {
                                                    if (it.productId == line.productId) it.copy(quantity = newQty) else it
                                                }
                                            },
                                            onConditionChange = { newCond ->
                                                returnLines = returnLines.map {
                                                    if (it.productId == line.productId) it.copy(condition = newCond.storageKey) else it
                                                }
                                            },
                                            onRemove = {
                                                returnLines = returnLines.filterNot { it.productId == line.productId }
                                            }
                                        )
                                    }
                                }
                            }
                            if (sourceMode == ReturnSourceMode.FROM_INVOICE) {
                                selectedInvoice?.let { currentInvoice ->
                                    val availableToRestore = remember(currentInvoice, returnLines, uiState.saleReturns) {
                                        val full = SaleReturnCalculator.buildLinesFromInvoice(currentInvoice, productsById, uiState.saleReturns)
                                        full.filter { candidate -> returnLines.none { it.productId == candidate.productId } }
                                    }
                                if (availableToRestore.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = { returnLines = returnLines + availableToRestore },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("إرجاع الأصناف المحذوفة من القائمة (${availableToRestore.size})")
                                    }
                                }
                                }
                            }
                        }
                    }
                }

                // Step 3: Reason, notes & customer info
                item {
                    Box(modifier = Modifier.widthIn(max = 680.dp)) {
                        ReturnStepSectionCard(
                            stepNumber = "3",
                            title = "سبب المرتجع وبيانات العميل"
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ReturnReason.entries.forEach { reason ->
                                    val selected = selectedReason == reason
                                    FilterChip(
                                        selected = selected,
                                        onClick = { selectedReason = reason },
                                        label = { Text(reason.arabicLabel, fontWeight = FontWeight.Bold) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = BrandNavy,
                                            selectedLabelColor = Color.White
                                        ),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("return_reason_${reason.storageKey}")
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = customerName,
                                onValueChange = { customerName = it },
                                label = { Text("اسم العميل (اختياري للكاش، مطلوب للدين)") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("return_customer_name_input")
                            )
                            OutlinedTextField(
                                value = customerPhone,
                                onValueChange = { customerPhone = it },
                                label = { Text("رقم الجوال (اختياري)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = notes,
                                onValueChange = { notes = it },
                                label = { Text("ملاحظة إضافية (اختياري)") },
                                maxLines = 2,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("return_notes_input")
                            )
                        }
                    }
                }

                // Step 5: Refund method (with strict unpaid-debt rule enforcement)
                item {
                    Box(modifier = Modifier.widthIn(max = 680.dp)) {
                        ReturnStepSectionCard(
                            stepNumber = "4",
                            title = "طريقة رد الفلوس",
                            subtitle = "كاش / خصم من دين العميل / استبدال بصنف آخر"
                        ) {
                            if (refundRule.forcedDebtDeduction && !refundRule.explanation.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = InvoiceReviewYellowBg,
                                    border = BorderStroke(1.dp, InvoiceReviewYellowBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("return_forced_debt_warning")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = InvoiceReviewYellowInk)
                                        Text(
                                            text = refundRule.explanation.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                            color = InvoiceReviewYellowInk
                                        )
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ReturnRefundMethod.entries.forEach { method ->
                                    val enabled = method in refundRule.allowedMethods
                                    val selected = selectedRefundMethod == method
                                    val icon = when (method) {
                                        ReturnRefundMethod.CASH -> Icons.Filled.Payments
                                        ReturnRefundMethod.DEBT_DEDUCTION -> Icons.Filled.CreditScore
                                        ReturnRefundMethod.EXCHANGE -> Icons.Filled.SwapHoriz
                                    }
                                    Surface(
                                        onClick = {
                                            if (enabled) {
                                                selectedRefundMethod = method
                                                validationError = null
                                            }
                                        },
                                        enabled = enabled,
                                        shape = RoundedCornerShape(14.dp),
                                        color = when {
                                            selected -> BrandBlue
                                            !enabled -> BrandBackground.copy(alpha = 0.55f)
                                            else -> BrandBackground
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            when {
                                                selected -> BrandBlue
                                                !enabled -> BrandOutline.copy(alpha = 0.45f)
                                                else -> BrandOutline
                                            }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 50.dp)
                                            .testTag("return_refund_${method.storageKey.lowercase()}")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                tint = when {
                                                    selected -> Color.White
                                                    !enabled -> BrandMutedText.copy(alpha = 0.5f)
                                                    else -> BrandBlue
                                                }
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = method.arabicLabel,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = when {
                                                        selected -> Color.White
                                                        !enabled -> BrandMutedText.copy(alpha = 0.6f)
                                                        else -> BrandNavy
                                                    }
                                                )
                                                val hint = when (method) {
                                                    ReturnRefundMethod.CASH -> "يُخصم من رصيد الكاش عند الكاشير والمبلغ المفروض تسليمه"
                                                    ReturnRefundMethod.DEBT_DEDUCTION -> "يُخفض دين العميل بدون خروج نقدية"
                                                    ReturnRefundMethod.EXCHANGE -> "يدفع العميل الفرق أو يُرد له الفرق حسب السعر"
                                                }
                                                Text(
                                                    text = hint,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = when {
                                                        selected -> Color.White.copy(alpha = 0.9f)
                                                        else -> BrandMutedText
                                                    }
                                                )
                                            }
                                            if (selected) {
                                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color.White)
                                            }
                                        }
                                    }
                                }
                            }

                            // Debt picker when refunding via debt deduction
                            if (selectedRefundMethod == ReturnRefundMethod.DEBT_DEDUCTION) {
                                if (matchingDebt != null) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = BrandOrangeTint,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "سيُخصم من دين: ${matchingDebt.customerName} (المتبقي حاليًا: ${FormatUtils.formatCurrency(matchingDebt.remainingAmount)})",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                            color = BrandNavy,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                } else if (unpaidDebts.isNotEmpty()) {
                                    Text(
                                        text = "اختر دين العميل:",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = BrandNavy
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        unpaidDebts.take(8).forEach { debt ->
                                            FilterChip(
                                                selected = selectedDebtId == debt.id,
                                                onClick = {
                                                    selectedDebtId = debt.id
                                                    if (customerName.isBlank()) customerName = debt.customerName
                                                },
                                                label = { Text("${debt.customerName} (${FormatUtils.formatNumber(debt.remainingAmount)})") },
                                                modifier = Modifier.height(48.dp)
                                            )
                                        }
                                    }
                                } else {
                                    Text(
                                        text = "لا توجد ديون غير مسددة مسجلة حاليًا.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InvoiceMismatchRedInk
                                    )
                                }
                            }

                            // Replacement picker when refunding via exchange
                            if (selectedRefundMethod == ReturnRefundMethod.EXCHANGE) {
                                HorizontalDivider(color = BrandOutline)
                                Text(
                                    text = "اختر الأصناف البديلة للاستبدال",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = BrandNavy
                                )
                                OutlinedTextField(
                                    value = replacementSearch,
                                    onValueChange = { replacementSearch = it },
                                    placeholder = { Text("ابحث عن الصنف البديل...") },
                                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = BrandBlue) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("return_exchange_search_input")
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    filteredReplacementProducts.take(6).forEach { product ->
                                        Surface(
                                            onClick = { addReplacementProduct(product) },
                                            shape = RoundedCornerShape(10.dp),
                                            color = BrandBackground,
                                            border = BorderStroke(1.dp, BrandOutline),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .minimumInteractiveComponentSize()
                                                .testTag("return_exchange_add_${product.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    "${product.name} • ${FormatUtils.formatCurrency(product.retailPrice)} (متاح: ${product.stockQuantity})",
                                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = BrandNavy,
                                                    modifier = Modifier.weight(1f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Icon(Icons.Filled.Add, contentDescription = "إضافة بديل", tint = BrandBlue)
                                            }
                                        }
                                    }
                                }

                                if (replacementItems.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        replacementItems.forEach { rep ->
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = BrandBlueTint,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(rep.productName, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = BrandNavy)
                                                        Text(FormatUtils.formatCurrency(rep.lineTotal), style = MaterialTheme.typography.labelSmall, color = BrandBlue)
                                                    }
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        IconButton(
                                                            onClick = {
                                                                replacementItems = if (rep.quantity > 1) {
                                                                    replacementItems.map { if (it.productId == rep.productId) it.copy(quantity = it.quantity - 1) else it }
                                                                } else {
                                                                    replacementItems.filterNot { it.productId == rep.productId }
                                                                }
                                                            }
                                                        ) {
                                                            Icon(if (rep.quantity > 1) Icons.Filled.Remove else Icons.Filled.DeleteOutline, contentDescription = "إنقاص البديل", tint = BrandNavy)
                                                        }
                                                        Text("${rep.quantity}", fontWeight = FontWeight.ExtraBold, color = BrandNavy)
                                                        IconButton(
                                                            onClick = {
                                                                productsById[rep.productId]?.let { addReplacementProduct(it) }
                                                            }
                                                        ) {
                                                            Icon(Icons.Filled.Add, contentDescription = "زيادة البديل", tint = BrandBlue)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    val diffBg = when {
                                        breakdown.exchangeCashPaidByCustomer > 0.01 -> InvoiceMatchGreenBg
                                        breakdown.cashRefundAmount > 0.01 -> InvoiceMismatchRedBg
                                        else -> BrandBlueTint
                                    }
                                    val diffInk = when {
                                        breakdown.exchangeCashPaidByCustomer > 0.01 -> InvoiceMatchGreenInk
                                        breakdown.cashRefundAmount > 0.01 -> InvoiceMismatchRedInk
                                        else -> BrandBlue
                                    }
                                    val diffText = when {
                                        breakdown.exchangeCashPaidByCustomer > 0.01 -> "يدفع العميل الفرق: ${FormatUtils.formatCurrency(breakdown.exchangeCashPaidByCustomer)}"
                                        breakdown.cashRefundAmount > 0.01 -> "يُرد للعميل الفرق: ${FormatUtils.formatCurrency(breakdown.cashRefundAmount)}"
                                        else -> "استبدال متعادل — لا يوجد فرق"
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = diffBg,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = diffText,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                            color = diffInk,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Step 6: Summary & Review Action
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = BrandSurface,
                        border = BorderStroke(1.5.dp, InvoiceMismatchRedBorder.copy(alpha = 0.65f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("إجمالي مبلغ المرتجع", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = BrandNavy)
                                Text(
                                    text = FormatUtils.formatCurrency(breakdown.totalReturnAmount),
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = InvoiceMismatchRedInk,
                                    modifier = Modifier.testTag("return_total_amount_value")
                                )
                            }
                            if (breakdown.totalCostLoss > 0.01) {
                                Text(
                                    text = "خسارة التالف بالتكلفة (لا يرجع للمخزون): ${FormatUtils.formatCurrency(breakdown.totalCostLoss)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = InvoiceMismatchRedInk
                                )
                            }
                            if (validationError != null) {
                                Text(
                                    text = validationError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = InvoiceMismatchRedInk
                                )
                            }
                            Button(
                                onClick = {
                                    if (validateBeforeConfirm()) {
                                        showConfirmDialog = true
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = InvoiceMismatchRedInk,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("review_and_save_return_button")
                            ) {
                                Icon(Icons.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("مراجعة وتأكيد المرتجع", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                }
            }
        }
    }
}
