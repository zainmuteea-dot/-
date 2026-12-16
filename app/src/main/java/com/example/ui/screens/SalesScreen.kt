package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.ShoppingCartCheckout
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.InvoiceWithItems
import com.example.data.local.ProductEntity
import com.example.data.model.CashierUser
import com.example.data.model.ProductCategory
import com.example.data.repository.InvoiceResult
import com.example.ui.CartLineUi
import com.example.ui.StoreUiState
import com.example.ui.components.CashierLockCard
import com.example.ui.components.CashierOperatorStrip
import com.example.ui.components.CategoryBadge
import com.example.ui.components.ProductThumbnail
import com.example.ui.components.ShimmeringSheenOverlay
import com.example.ui.components.StockBadge
import com.example.ui.dialogs.ConfirmDeleteDialog
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldVibrant
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.theme.WarningAmberOnContainer
import com.example.ui.util.FormatUtils

private enum class SalesTabMode(val label: String) {
    NEW_INVOICE("فاتورة جديدة"),
    INVOICES_HISTORY("سجل الفواتير")
}

private enum class PosCategoryFilter(val label: String) {
    ALL("الكل"),
    STATIONERY("أدوات مكتبية"),
    ELECTRONICS("إلكترونيات"),
    TOYS("ألعاب أطفال");

    fun matches(category: ProductCategory): Boolean = when (this) {
        ALL -> true
        STATIONERY -> category == ProductCategory.STATIONERY
        ELECTRONICS -> category == ProductCategory.ELECTRONICS
        TOYS -> category == ProductCategory.TOYS
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SalesScreen(
    uiState: StoreUiState,
    lastInvoiceResult: InvoiceResult?,
    onDismissInvoiceBanner: () -> Unit,
    onAddToCart: (ProductEntity) -> Unit,
    onDecrementCartItem: (Long) -> Unit,
    onRemoveFromCart: (Long) -> Unit,
    onDiscountChange: (Double) -> Unit,
    onClearCart: () -> Unit,
    onSubmitInvoice: (
        customerName: String,
        recordAsDebt: Boolean,
        dueDateMillis: Long?,
        notes: String
    ) -> Unit,
    onDeleteInvoice: (Long) -> Unit,
    onQuickCashierSell: (ProductEntity) -> Unit = {},
    onOpenCashierLogin: () -> Unit = {},
    onLockCashier: () -> Unit = {},
    onUnlockCashier: (CashierUser, String) -> Boolean = { _, _ -> true },
    modifier: Modifier = Modifier
) {
    var mode by rememberSaveable { mutableStateOf(SalesTabMode.NEW_INVOICE) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var categoryFilter by rememberSaveable { mutableStateOf(PosCategoryFilter.ALL) }

    var showCheckoutSheet by remember { mutableStateOf(false) }
    var discountText by rememberSaveable { mutableStateOf("") }
    var customerName by rememberSaveable { mutableStateOf("") }
    var recordAsDebt by rememberSaveable { mutableStateOf(false) }
    var dueDateMillis by rememberSaveable {
        mutableLongStateOf(System.currentTimeMillis() + 7L * 24L * 60L * 60L * 1000L)
    }
    var invoiceNotes by rememberSaveable { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    var checkoutError by remember { mutableStateOf<String?>(null) }

    var deletingInvoice by remember { mutableStateOf<InvoiceWithItems?>(null) }

    val cartQtyByProductId = remember(uiState.cartLines) {
        uiState.cartLines.associate { it.product.id to it.quantity }
    }

    val catalogProducts = remember(uiState.allProducts, searchQuery, categoryFilter) {
        val q = searchQuery.trim()
        uiState.allProducts.filter { product ->
            val matchesCat = categoryFilter.matches(product.categoryEnum)
            val matchesQuery = q.isEmpty() ||
                product.name.contains(q, ignoreCase = true) ||
                product.barcode.contains(q, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = dueDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { dueDateMillis = it }
                        showDatePicker = false
                    }
                ) {
                    Text("تأكيد")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("إلغاء")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    deletingInvoice?.let { target ->
        ConfirmDeleteDialog(
            title = "حذف الفاتورة",
            message = "هل تريد حذف الفاتورة \"${target.invoice.invoiceNumber}\" من السجل؟",
            onDismiss = { deletingInvoice = null },
            onConfirm = {
                onDeleteInvoice(target.invoice.id)
                deletingInvoice = null
            }
        )
    }

    val resetCheckoutInputs: () -> Unit = {
        discountText = ""
        customerName = ""
        recordAsDebt = false
        invoiceNotes = ""
        checkoutError = null
    }

    val handleSubmitInvoice: () -> Unit = {
        when {
            uiState.cartLines.isEmpty() -> {
                checkoutError = "السلة فارغة، أضف صنفاً واحداً على الأقل"
            }
            recordAsDebt && customerName.isBlank() -> {
                checkoutError = "يرجى إدخال اسم الزبون لتسجيل الفاتورة الآجلة"
            }
            else -> {
                onSubmitInvoice(
                    customerName,
                    recordAsDebt,
                    if (recordAsDebt) dueDateMillis else null,
                    invoiceNotes
                )
                resetCheckoutInputs()
                showCheckoutSheet = false
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWidePane = maxWidth >= 840.dp && mode == SalesTabMode.NEW_INVOICE

        if (isWidePane) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                LazyColumn(
                    modifier = Modifier
                        .weight(1.3f)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        SalesHeaderCard(
                            invoicesCount = uiState.invoicesCount,
                            totalRevenue = uiState.totalInvoicesRevenue,
                            lastInvoiceResult = lastInvoiceResult,
                            onDismissInvoiceBanner = onDismissInvoiceBanner
                        )
                    }
                    item {
                        val activeCashierTotal = uiState.invoices
                            .filter { it.invoice.cashierName == uiState.activeCashier.arabicName }
                            .sumOf { it.invoice.totalAmount }
                        CashierOperatorStrip(
                            activeCashier = uiState.activeCashier,
                            cashierInvoicesTotal = activeCashierTotal,
                            onSwitchCashierClick = onOpenCashierLogin,
                            onLockCashierClick = onLockCashier
                        )
                    }
                    if (uiState.isCashierLocked) {
                        item {
                            CashierLockCard(
                                currentCashier = uiState.activeCashier,
                                onUnlock = onUnlockCashier
                            )
                        }
                    } else {
                        item {
                            SalesModeSelector(
                                selectedMode = mode,
                                invoicesCount = uiState.invoicesCount,
                                onModeSelected = { mode = it }
                            )
                        }
                        item {
                            PosSearchAndFilterBar(
                                searchQuery = searchQuery,
                                onSearchChange = { searchQuery = it },
                                selectedFilter = categoryFilter,
                                onFilterChange = { categoryFilter = it }
                            )
                        }
                        if (catalogProducts.isEmpty()) {
                            item {
                                EmptyPosCatalogCard(hasAnyProducts = uiState.allProducts.isNotEmpty())
                            }
                        } else {
                            items(catalogProducts, key = { it.id }) { product ->
                                PosProductCard(
                                    product = product,
                                    quantityInCart = cartQtyByProductId[product.id] ?: 0,
                                    onAddClick = { onAddToCart(product) },
                                    onDecrementClick = { onDecrementCartItem(product.id) },
                                    onQuickCashierSell = { onQuickCashierSell(product) },
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }
                    }
                }

                // Persistent Cart & Invoice Side Panel on Tablets
                if (!uiState.isCashierLocked) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        CartCheckoutContent(
                            uiState = uiState,
                            discountText = discountText,
                            onDiscountTextChange = { text ->
                                val clean = text.filter { ch -> ch.isDigit() || ch == '.' }
                                discountText = clean
                                onDiscountChange(clean.toDoubleOrNull() ?: 0.0)
                            },
                            customerName = customerName,
                            onCustomerNameChange = {
                                customerName = it
                                checkoutError = null
                            },
                            recordAsDebt = recordAsDebt,
                            onRecordAsDebtChange = {
                                recordAsDebt = it
                                checkoutError = null
                            },
                            dueDateMillis = dueDateMillis,
                            onPickDueDate = { showDatePicker = true },
                            notes = invoiceNotes,
                            onNotesChange = { invoiceNotes = it },
                            errorText = checkoutError,
                            onIncrementItem = onAddToCart,
                            onDecrementItem = onDecrementCartItem,
                            onRemoveItem = onRemoveFromCart,
                            onClearCart = {
                                onClearCart()
                                resetCheckoutInputs()
                            },
                            onSubmit = handleSubmitInvoice,
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp)
                        )
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 840.dp)
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 12.dp,
                            bottom = 16.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            SalesHeaderCard(
                                invoicesCount = uiState.invoicesCount,
                                totalRevenue = uiState.totalInvoicesRevenue,
                                lastInvoiceResult = lastInvoiceResult,
                                onDismissInvoiceBanner = onDismissInvoiceBanner
                            )
                        }

                        item {
                            val activeCashierTotal = uiState.invoices
                                .filter { it.invoice.cashierName == uiState.activeCashier.arabicName }
                                .sumOf { it.invoice.totalAmount }
                            CashierOperatorStrip(
                                activeCashier = uiState.activeCashier,
                                cashierInvoicesTotal = activeCashierTotal,
                                onSwitchCashierClick = onOpenCashierLogin,
                                onLockCashierClick = onLockCashier
                            )
                        }

                        if (uiState.isCashierLocked) {
                            item {
                                CashierLockCard(
                                    currentCashier = uiState.activeCashier,
                                    onUnlock = onUnlockCashier
                                )
                            }
                        } else {
                            item {
                                SalesModeSelector(
                                    selectedMode = mode,
                                    invoicesCount = uiState.invoicesCount,
                                    onModeSelected = { mode = it }
                                )
                            }

                            if (mode == SalesTabMode.NEW_INVOICE) {
                                item {
                                    PosSearchAndFilterBar(
                                        searchQuery = searchQuery,
                                        onSearchChange = { searchQuery = it },
                                        selectedFilter = categoryFilter,
                                        onFilterChange = { categoryFilter = it }
                                    )
                                }

                                if (catalogProducts.isEmpty()) {
                                    item {
                                        EmptyPosCatalogCard(hasAnyProducts = uiState.allProducts.isNotEmpty())
                                    }
                                } else {
                                    items(catalogProducts, key = { it.id }) { product ->
                                        PosProductCard(
                                            product = product,
                                            quantityInCart = cartQtyByProductId[product.id] ?: 0,
                                            onAddClick = { onAddToCart(product) },
                                            onDecrementClick = { onDecrementCartItem(product.id) },
                                            onQuickCashierSell = { onQuickCashierSell(product) },
                                            modifier = Modifier.animateItem()
                                        )
                                    }
                                }
                            } else {
                                if (uiState.invoices.isEmpty()) {
                                    item {
                                        EmptyInvoicesHistoryCard(
                                            onStartNewInvoice = { mode = SalesTabMode.NEW_INVOICE }
                                        )
                                    }
                                } else {
                                    items(uiState.invoices, key = { it.invoice.id }) { invoiceWithItems ->
                                        InvoiceHistoryCard(
                                            invoiceWithItems = invoiceWithItems,
                                            onDeleteClick = { deletingInvoice = invoiceWithItems },
                                            modifier = Modifier.animateItem()
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Sticky Bottom Cart Summary Bar on Phone in New Invoice Mode
                    AnimatedVisibility(
                        visible = !uiState.isCashierLocked &&
                            mode == SalesTabMode.NEW_INVOICE &&
                            uiState.cartLines.isNotEmpty(),
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        CartSummaryBottomBar(
                            totalUnits = uiState.cartTotalUnits,
                            lineCount = uiState.cartLines.size,
                            totalAmount = uiState.cartTotalAmount,
                            expectedProfit = uiState.cartExpectedProfit,
                            onOpenCheckout = { showCheckoutSheet = true }
                        )
                    }
                }
            }
        }
    }

    if (showCheckoutSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showCheckoutSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            CartCheckoutContent(
                uiState = uiState,
                discountText = discountText,
                onDiscountTextChange = { text ->
                    val clean = text.filter { ch -> ch.isDigit() || ch == '.' }
                    discountText = clean
                    onDiscountChange(clean.toDoubleOrNull() ?: 0.0)
                },
                customerName = customerName,
                onCustomerNameChange = {
                    customerName = it
                    checkoutError = null
                },
                recordAsDebt = recordAsDebt,
                onRecordAsDebtChange = {
                    recordAsDebt = it
                    checkoutError = null
                },
                dueDateMillis = dueDateMillis,
                onPickDueDate = { showDatePicker = true },
                notes = invoiceNotes,
                onNotesChange = { invoiceNotes = it },
                errorText = checkoutError,
                onIncrementItem = onAddToCart,
                onDecrementItem = onDecrementCartItem,
                onRemoveItem = onRemoveFromCart,
                onClearCart = {
                    onClearCart()
                    resetCheckoutInputs()
                    showCheckoutSheet = false
                },
                onSubmit = handleSubmitInvoice,
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, bottom = 28.dp)
            )
        }
    }
}

@Composable
private fun SalesHeaderCard(
    invoicesCount: Int,
    totalRevenue: Double,
    lastInvoiceResult: InvoiceResult?,
    onDismissInvoiceBanner: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = Color.White,
                            shape = CircleShape,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.PointOfSale,
                                    contentDescription = "نقطة البيع",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "نقطة البيع والفواتير",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            Text(
                                text = "إضافة الأصناف للسلة وحساب الإجمالي وتسجيل الفاتورة",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.88f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SalesStatPill(
                            label = "الفواتير المسجلة",
                            value = "$invoicesCount فاتورة",
                            modifier = Modifier.weight(1f)
                        )
                        SalesStatPill(
                            label = "إجمالي الفواتير",
                            value = FormatUtils.formatCurrency(totalRevenue),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = lastInvoiceResult != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            lastInvoiceResult?.let { result ->
                Surface(
                    color = Color.White,
                    border = BorderStroke(1.5.dp, EmeraldVibrant),
                    shadowElevation = 3.dp,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("invoice_success_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    text = "تم تسجيل الفاتورة ${result.invoiceNumber}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val debtSuffix = if (result.addedAsDebt) " • آجل على الزبون" else " • نقدي"
                                Text(
                                    text = "الإجمالي: ${FormatUtils.formatCurrency(result.totalAmount)} | الربح: +${FormatUtils.formatCurrency(result.totalProfit)}$debtSuffix",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = EmeraldPrimary
                                )
                            }
                        }
                        IconButton(onClick = onDismissInvoiceBanner, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Filled.Close, contentDescription = "إغلاق")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SalesStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SalesModeSelector(
    selectedMode: SalesTabMode,
    invoicesCount: Int,
    onModeSelected: (SalesTabMode) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SalesTabMode.entries.forEach { tabMode ->
            val selected = selectedMode == tabMode
            val title = if (tabMode == SalesTabMode.INVOICES_HISTORY && invoicesCount > 0) {
                "${tabMode.label} ($invoicesCount)"
            } else {
                tabMode.label
            }
            FilterChip(
                selected = selected,
                onClick = { onModeSelected(tabMode) },
                label = { Text(text = title, style = MaterialTheme.typography.labelLarge) },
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
                modifier = Modifier.testTag("sales_mode_${tabMode.name.lowercase()}")
            )
        }
    }
}

@Composable
private fun PosSearchAndFilterBar(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    selectedFilter: PosCategoryFilter,
    onFilterChange: (PosCategoryFilter) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("ابحث لإضافة صنف للفاتورة (الاسم أو الباركود)...") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = "بحث",
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Filled.Clear, contentDescription = "مسح البحث")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pos_search_input")
        )

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(PosCategoryFilter.entries) { filter ->
                val isSelected = selectedFilter == filter
                FilterChip(
                    selected = isSelected,
                    onClick = { onFilterChange(filter) },
                    label = { Text(filter.label, style = MaterialTheme.typography.labelLarge) },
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
}

@Composable
private fun PosProductCard(
    product: ProductEntity,
    quantityInCart: Int,
    onAddClick: () -> Unit,
    onDecrementClick: () -> Unit,
    onQuickCashierSell: () -> Unit,
    modifier: Modifier = Modifier
) {
    val inStock = product.stockQuantity > 0
    val isInCart = quantityInCart > 0

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isInCart) 1.5.dp else 1.dp,
            color = if (isInCart) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        shadowElevation = if (isInCart) 4.dp else 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("pos_product_card_${product.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ProductThumbnail(
                imagePath = product.imagePath,
                category = product.categoryEnum,
                productName = product.name,
                size = 56.dp
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = product.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CategoryBadge(category = product.categoryEnum)
                    StockBadge(stockQuantity = product.stockQuantity)
                }
                Text(
                    text = FormatUtils.formatCurrency(product.retailPrice),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isInCart) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = onDecrementClick,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("pos_dec_${product.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Remove,
                                    contentDescription = "إنقاص ${product.name}",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = "$quantityInCart",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            IconButton(
                                onClick = onAddClick,
                                enabled = quantityInCart < product.stockQuantity,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("pos_inc_${product.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "زيادة ${product.name}",
                                    tint = if (quantityInCart < product.stockQuantity) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                    }
                                )
                            }
                        }
                    }
                } else {
                    Button(
                        onClick = onAddClick,
                        enabled = inStock,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("pos_add_${product.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddShoppingCart,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (inStock) "إضافة" else "نفد",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                if (inStock) {
                    OutlinedButton(
                        onClick = onQuickCashierSell,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("pos_quick_sell_${product.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PointOfSale,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "بيع كاشير",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CartSummaryBottomBar(
    totalUnits: Int,
    lineCount: Int,
    totalAmount: Double,
    expectedProfit: Double,
    onOpenCheckout: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cart_summary_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "إجمالي السلة ($lineCount صنف • $totalUnits قطعة)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = FormatUtils.formatCurrency(totalAmount),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "الربح المتوقع: +${FormatUtils.formatCurrency(expectedProfit)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Button(
                onClick = onOpenCheckout,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("open_checkout_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.ShoppingCartCheckout,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("إصدار الفاتورة", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun CartCheckoutContent(
    uiState: StoreUiState,
    discountText: String,
    onDiscountTextChange: (String) -> Unit,
    customerName: String,
    onCustomerNameChange: (String) -> Unit,
    recordAsDebt: Boolean,
    onRecordAsDebtChange: (Boolean) -> Unit,
    dueDateMillis: Long,
    onPickDueDate: () -> Unit,
    notes: String,
    onNotesChange: (String) -> Unit,
    errorText: String?,
    onIncrementItem: (ProductEntity) -> Unit,
    onDecrementItem: (Long) -> Unit,
    onRemoveItem: (Long) -> Unit,
    onClearCart: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ShoppingCart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "سلة الفاتورة (${uiState.cartTotalUnits})",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (uiState.cartLines.isNotEmpty()) {
                TextButton(onClick = onClearCart) {
                    Text("إفراغ السلة", color = MaterialTheme.colorScheme.error)
                }
            }
        }

        if (uiState.cartLines.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ShoppingCart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = "السلة فارغة حالياً",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "اختر الأصناف من القائمة لحساب الإجمالي وتسجيل الفاتورة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            uiState.cartLines.forEach { line ->
                CartLineRow(
                    line = line,
                    onIncrement = { onIncrementItem(line.product) },
                    onDecrement = { onDecrementItem(line.product.id) },
                    onRemove = { onRemoveItem(line.product.id) }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

            OutlinedTextField(
                value = discountText,
                onValueChange = onDiscountTextChange,
                label = { Text("الخصم (ر.ي - اختياري)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cart_discount_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "تسجيل الفاتورة كدين (آجل)",
                    style = MaterialTheme.typography.bodyMedium
                )
                Switch(
                    checked = recordAsDebt,
                    onCheckedChange = onRecordAsDebtChange,
                    modifier = Modifier.testTag("cart_debt_switch")
                )
            }

            OutlinedTextField(
                value = customerName,
                onValueChange = onCustomerNameChange,
                label = {
                    Text(if (recordAsDebt) "اسم الزبون *" else "اسم الزبون (اختياري)")
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cart_customer_input")
            )

            if (recordAsDebt) {
                OutlinedButton(
                    onClick = onPickDueDate,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Filled.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("تاريخ السداد: ${FormatUtils.formatDate(dueDateMillis)}")
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = onNotesChange,
                label = { Text("ملاحظات الفاتورة (اختياري)") },
                maxLines = 2,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // Totals Breakdown Box
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SummaryAmountRow("المجموع الفرعي:", FormatUtils.formatCurrency(uiState.cartSubtotal))
                    if (uiState.cartDiscount > 0.0) {
                        SummaryAmountRow(
                            "الخصم:",
                            "-${FormatUtils.formatCurrency(uiState.cartDiscount)}",
                            valueColor = MaterialTheme.colorScheme.error
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                    SummaryAmountRow(
                        label = "إجمالي الفاتورة:",
                        value = FormatUtils.formatCurrency(uiState.cartTotalAmount),
                        bold = true,
                        valueColor = MaterialTheme.colorScheme.primary
                    )
                    SummaryAmountRow(
                        label = "صافي الربح المتوقع:",
                        value = "+${FormatUtils.formatCurrency(uiState.cartExpectedProfit)}",
                        valueColor = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (errorText != null) {
                Text(
                    text = errorText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = onSubmit,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("submit_invoice_button")
            ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "تسجيل الفاتورة (${FormatUtils.formatCurrency(uiState.cartTotalAmount)})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

@Composable
private fun CartLineRow(
    line: CartLineUi,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.8f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = line.product.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${FormatUtils.formatCurrency(line.product.retailPrice)} × ${line.quantity} = ${FormatUtils.formatCurrency(line.lineTotal)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            IconButton(onClick = onDecrement, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.Remove, contentDescription = "إنقاص الكمية")
            }
            Text(
                text = "${line.quantity}",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
            )
            IconButton(
                onClick = onIncrement,
                enabled = line.quantity < line.product.stockQuantity,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = "زيادة الكمية")
            }
            IconButton(onClick = onRemove, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "إزالة الصنف",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun SummaryAmountRow(
    label: String,
    value: String,
    bold: Boolean = false,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (bold) {
                MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
            } else {
                MaterialTheme.typography.bodyMedium
            }
        )
        Text(
            text = value,
            style = if (bold) {
                MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            } else {
                MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
            },
            color = valueColor
        )
    }
}

@Composable
private fun InvoiceHistoryCard(
    invoiceWithItems: InvoiceWithItems,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val invoice = invoiceWithItems.invoice
    var expanded by remember { mutableStateOf(false) }
    val isDebt = invoice.paymentMethod == "DEBT"

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .testTag("invoice_card_${invoice.id}")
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
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = invoice.invoiceNumber,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            color = if (isDebt) WarningAmberContainer else MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = if (isDebt) "آجل" else "نقدي",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isDebt) WarningAmberOnContainer else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    val customerLabel = if (invoice.customerName.isNotBlank()) {
                        "الزبون: ${invoice.customerName} • "
                    } else {
                        ""
                    }
                    Text(
                        text = "$customerLabel${invoice.cashierName} • ${FormatUtils.formatDate(invoice.createdAt)} • ${invoice.itemCount} قطعة",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = FormatUtils.formatCurrency(invoice.totalAmount),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "ربح: +${FormatUtils.formatCurrency(invoice.totalProfit)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (expanded) "إخفاء التفاصيل" else "عرض الأصناف (${invoiceWithItems.items.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                IconButton(onClick = onDeleteClick, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "حذف الفاتورة",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    invoiceWithItems.items.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${item.productName} (×${item.quantity})",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = FormatUtils.formatCurrency(item.lineTotal),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                    if (invoice.discount > 0.0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("الخصم", style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = "-${FormatUtils.formatCurrency(invoice.discount)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    if (invoice.notes.isNotBlank()) {
                        Text(
                            text = "ملاحظات: ${invoice.notes}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyPosCatalogCard(hasAnyProducts: Boolean) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.PointOfSale,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp)
            )
            Text(
                text = if (hasAnyProducts) "لا توجد أصناف مطابقة للبحث" else "أضف أصنافاً للمخزون أولاً",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (hasAnyProducts) {
                    "جرّب البحث باسم آخر أو اختيار قسم مختلف."
                } else {
                    "انتقل لتبويب المخزون لإضافة المنتجات ثم ارجع هنا لإصدار الفواتير."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun EmptyInvoicesHistoryCard(onStartNewInvoice: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = "لا توجد فواتير مسجلة بعد",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Text(
                text = "أضف الأصناف إلى السلة في شاشة الفاتورة الجديدة لحفظ أول فاتورة في قاعدة البيانات.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onStartNewInvoice,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Text("إنشاء فاتورة جديدة")
            }
        }
    }
}
