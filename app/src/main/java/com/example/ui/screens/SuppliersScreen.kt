package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.SupplierDebtEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.SupplierPaymentEntity
import com.example.data.model.DebtPaymentMethod
import com.example.ui.StoreUiState
import com.example.ui.components.ShimmeringSheenOverlay
import com.example.ui.components.emeraldAmbientBackdrop
import com.example.ui.dialogs.paymentMethodIcon
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldVibrant
import com.example.ui.util.FormatUtils
import java.util.Calendar

private enum class SuppliersTabMode(val label: String) {
    SUPPLIERS("حسابات الموردين"),
    SUPPLIER_DEBTS("الديون المستحقة للموردين"),
    SUPPLIER_PAYMENTS("سجل المدفوعات")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuppliersScreen(
    uiState: StoreUiState,
    onBackClick: () -> Unit,
    onAddSupplierClick: () -> Unit,
    onEditSupplierClick: (SupplierEntity) -> Unit,
    onDeleteSupplierClick: (SupplierEntity) -> Unit,
    onAddSupplierDebtClick: (SupplierEntity?) -> Unit,
    onEditSupplierDebtClick: (SupplierDebtEntity) -> Unit,
    onDeleteSupplierDebtClick: (SupplierDebtEntity) -> Unit,
    onRecordSupplierPaymentClick: (SupplierDebtEntity) -> Unit,
    onDeleteSupplierPaymentClick: (SupplierPaymentEntity) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    modifier: Modifier = Modifier
) {
    var mode by remember { mutableStateOf(SuppliersTabMode.SUPPLIERS) }
    var searchQuery by remember { mutableStateOf("") }
    var showSettledDebts by remember { mutableStateOf(false) }
    var onlyOverdue by remember { mutableStateOf(false) }
    var selectedMethodFilter by remember { mutableStateOf<DebtPaymentMethod?>(null) }

    val startOfToday = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val normalizedQuery = searchQuery.trim()
    val filteredSuppliers = remember(uiState.suppliersWithDebts, normalizedQuery) {
        if (normalizedQuery.isBlank()) {
            uiState.suppliersWithDebts
        } else {
            uiState.suppliersWithDebts.filter {
                it.supplier.name.contains(normalizedQuery, ignoreCase = true) ||
                    it.supplier.phone.contains(normalizedQuery, ignoreCase = true) ||
                    it.supplier.category.contains(normalizedQuery, ignoreCase = true)
            }
        }
    }

    val filteredDebts = remember(
        uiState.supplierDebtsWithPayments,
        normalizedQuery,
        showSettledDebts,
        onlyOverdue,
        startOfToday
    ) {
        uiState.supplierDebtsWithPayments.filter { entry ->
            val debt = entry.debt
            val matchesSettled = showSettledDebts || !debt.isSettled
            val matchesOverdue = !onlyOverdue || (!debt.isSettled && debt.dueDateMillis < startOfToday)
            val matchesQuery = normalizedQuery.isBlank() ||
                debt.supplierName.contains(normalizedQuery, ignoreCase = true) ||
                debt.description.contains(normalizedQuery, ignoreCase = true) ||
                debt.notes.contains(normalizedQuery, ignoreCase = true)
            matchesSettled && matchesOverdue && matchesQuery
        }
    }

    val filteredPayments = remember(uiState.supplierPayments, normalizedQuery, selectedMethodFilter) {
        uiState.supplierPayments.filter { payment ->
            val matchesMethod = selectedMethodFilter == null ||
                DebtPaymentMethod.fromStorageKey(payment.paymentMethod) == selectedMethodFilter
            val matchesQuery = normalizedQuery.isBlank() ||
                payment.supplierName.contains(normalizedQuery, ignoreCase = true) ||
                payment.referenceNumber.contains(normalizedQuery, ignoreCase = true) ||
                payment.notes.contains(normalizedQuery, ignoreCase = true)
            matchesMethod && matchesQuery
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "إدارة الموردين وحساباتهم",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("suppliers_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "رجوع"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .emeraldAmbientBackdrop()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Hero Card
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
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "حسابات الموردين والالتزامات",
                                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White
                                    )
                                    Text(
                                        text = "متابعة الموردين، فواتير التوريد الآجلة، وتسجيل الدفعات",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.88f)
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    SummaryStatBox(
                                        label = "الديون المستحقة للموردين",
                                        value = FormatUtils.formatCurrency(uiState.totalSupplierDebtsRemaining),
                                        subtitle = "${uiState.unsettledSupplierDebtsCount} فاتورة مستحقة",
                                        modifier = Modifier.weight(1f)
                                    )
                                    SummaryStatBox(
                                        label = "إجمالي المدفوع للموردين",
                                        value = FormatUtils.formatCurrency(uiState.totalPaidToSuppliers),
                                        subtitle = "${uiState.suppliersWithDebts.size} مورد مسجل",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Search Bar
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("ابحث باسم المورد أو رقم الهاتف أو الفاتورة...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "مسح البحث")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_suppliers_input")
                    )
                }

                // Mode Switcher
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SuppliersTabMode.entries.forEach { tabMode ->
                            val selected = mode == tabMode
                            FilterChip(
                                selected = selected,
                                onClick = { mode = tabMode },
                                label = { Text(tabMode.label) },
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
                                    .height(48.dp)
                                    .testTag("suppliers_tab_${tabMode.name.lowercase()}")
                            )
                        }
                    }
                }

                when (mode) {
                    SuppliersTabMode.SUPPLIERS -> {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "قائمة الموردين (${filteredSuppliers.size})",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                Button(
                                    onClick = onAddSupplierClick,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("add_supplier_button")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("إضافة مورد")
                                }
                            }
                        }

                        if (filteredSuppliers.isEmpty()) {
                            item {
                                EmptySuppliersCard(
                                    icon = Icons.Filled.LocalShipping,
                                    title = "لا يوجد موردون مسجلون حالياً",
                                    message = "أضف الموردين لمتابعة حساباتهم والفواتير الآجلة والمبالغ المستحقة لهم."
                                )
                            }
                        } else {
                            items(filteredSuppliers, key = { it.supplier.id }) { account ->
                                SupplierAccountCard(
                                    account = account,
                                    onAddDebtClick = { onAddSupplierDebtClick(account.supplier) },
                                    onPayFirstUnsettledClick = { debt -> onRecordSupplierPaymentClick(debt) },
                                    onEditClick = { onEditSupplierClick(account.supplier) },
                                    onDeleteClick = { onDeleteSupplierClick(account.supplier) },
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }
                    }

                    SuppliersTabMode.SUPPLIER_DEBTS -> {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(
                                        selected = showSettledDebts,
                                        onClick = { showSettledDebts = !showSettledDebts },
                                        label = { Text(if (showSettledDebts) "عرض الكل" else "المستحقة فقط") },
                                        modifier = Modifier.height(48.dp)
                                    )
                                    FilterChip(
                                        selected = onlyOverdue,
                                        onClick = { onlyOverdue = !onlyOverdue },
                                        label = { Text("المتأخرة") },
                                        modifier = Modifier.height(48.dp)
                                    )
                                }

                                Button(
                                    onClick = { onAddSupplierDebtClick(null) },
                                    enabled = uiState.suppliersWithDebts.isNotEmpty(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("add_supplier_debt_button")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("تسجيل دين")
                                }
                            }
                        }

                        if (filteredDebts.isEmpty()) {
                            item {
                                EmptySuppliersCard(
                                    icon = Icons.Filled.ReceiptLong,
                                    title = "لا توجد ديون مستحقة للموردين",
                                    message = if (uiState.suppliersWithDebts.isEmpty()) {
                                        "أضف مورداً أولاً ثم سجّل فواتير التوريد الآجلة لمتابعتها."
                                    } else {
                                        "جميع المستحقات مسددة أو لا توجد فواتير مطابقة للتصفية."
                                    }
                                )
                            }
                        } else {
                            items(filteredDebts, key = { it.debt.id }) { item ->
                                val isOverdue = !item.debt.isSettled && item.debt.dueDateMillis < startOfToday
                                SupplierDebtCard(
                                    item = item,
                                    isOverdue = isOverdue,
                                    onRecordPaymentClick = { onRecordSupplierPaymentClick(item.debt) },
                                    onEditClick = { onEditSupplierDebtClick(item.debt) },
                                    onDeleteClick = { onDeleteSupplierDebtClick(item.debt) },
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }
                    }

                    SuppliersTabMode.SUPPLIER_PAYMENTS -> {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = selectedMethodFilter == null,
                                    onClick = { selectedMethodFilter = null },
                                    label = { Text("الكل (${uiState.supplierPayments.size})") },
                                    modifier = Modifier.height(48.dp)
                                )
                                DebtPaymentMethod.entries.forEach { method ->
                                    val selected = selectedMethodFilter == method
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            selectedMethodFilter = if (selected) null else method
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = paymentMethodIcon(method),
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text(method.arabicLabel) },
                                        modifier = Modifier.height(48.dp)
                                    )
                                }
                            }
                        }

                        if (filteredPayments.isEmpty()) {
                            item {
                                EmptySuppliersCard(
                                    icon = Icons.Filled.Payments,
                                    title = "لا توجد مدفوعات مسجلة للموردين",
                                    message = "عند سداد أي دفعة لأحد الموردين ستظهر تفاصيلها هنا."
                                )
                            }
                        } else {
                            items(filteredPayments, key = { it.id }) { payment ->
                                SupplierPaymentCard(
                                    payment = payment,
                                    onDeleteClick = { onDeleteSupplierPaymentClick(payment) },
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptySuppliersCard(
    icon: ImageVector,
    title: String,
    message: String
) {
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
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(38.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
