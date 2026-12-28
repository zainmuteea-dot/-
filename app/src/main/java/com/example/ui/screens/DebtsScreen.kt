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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.DebtEntity
import com.example.data.local.DebtPaymentEntity
import com.example.data.model.DebtPaymentMethod
import com.example.ui.StoreUiState
import com.example.ui.components.ShimmeringSheenOverlay
import com.example.ui.dialogs.paymentMethodIcon
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldVibrant
import com.example.ui.util.FormatUtils
import java.util.Calendar

private enum class DebtsTabMode(val label: String) {
    DEBTS("ديون العملاء"),
    PAYMENTS_LOG("سجل السدادات"),
    SALES_LOG("سجل المبيعات")
}

@Composable
fun DebtsScreen(
    uiState: StoreUiState,
    onShowPaidToggle: (Boolean) -> Unit,
    onAddDebtClick: () -> Unit,
    onEditDebtClick: (DebtEntity) -> Unit,
    onRecordPaymentClick: (DebtEntity) -> Unit,
    onToggleDebtPaid: (DebtEntity) -> Unit,
    onDeleteDebtClick: (DebtEntity) -> Unit,
    onDeletePaymentClick: (DebtPaymentEntity) -> Unit,
    onOpenSuppliersClick: () -> Unit,
    onOpenCashierStatementClick: () -> Unit = {},
    canViewProfits: Boolean = true,
    canManageSuppliers: Boolean = true,
    canDeleteRecords: Boolean = true,
    canEditDebt: Boolean = true,
    shopName: String = "متجر المصنعة",
    modifier: Modifier = Modifier
) {
    var mode by remember { mutableStateOf(DebtsTabMode.DEBTS) }
    var searchQuery by remember { mutableStateOf("") }
    var onlyOverdue by remember { mutableStateOf(false) }
    var selectedMethodFilter by remember { mutableStateOf<DebtPaymentMethod?>(null) }

    LaunchedEffect(canViewProfits) {
        if (!canViewProfits && mode == DebtsTabMode.SALES_LOG) {
            mode = DebtsTabMode.DEBTS
        }
    }

    val startOfToday = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val normalizedQuery = searchQuery.trim()
    val filteredDebts = remember(uiState.visibleDebtsWithPayments, normalizedQuery, onlyOverdue, startOfToday) {
        uiState.visibleDebtsWithPayments.filter { entry ->
            val debt = entry.debt
            val matchesQuery = normalizedQuery.isBlank() ||
                debt.customerName.contains(normalizedQuery, ignoreCase = true) ||
                debt.customerPhone.contains(normalizedQuery, ignoreCase = true) ||
                debt.itemsSummary.contains(normalizedQuery, ignoreCase = true) ||
                debt.notes.contains(normalizedQuery, ignoreCase = true) ||
                entry.payments.any { p -> p.referenceNumber.contains(normalizedQuery, ignoreCase = true) }
            val matchesOverdue = !onlyOverdue || (!debt.isPaid && debt.dueDateMillis < startOfToday)
            matchesQuery && matchesOverdue
        }.sortedWith(
            compareBy<com.example.data.local.DebtWithPayments> { it.debt.isPaid }
                .thenBy { it.debt.createdAt }
        )
    }

    val filteredPayments = remember(uiState.debtPayments, normalizedQuery, selectedMethodFilter) {
        uiState.debtPayments.filter { payment ->
            val isReturnCredit = payment.paymentMethod.equals("RETURN", ignoreCase = true)
            val matchesMethod = selectedMethodFilter == null ||
                (!isReturnCredit && DebtPaymentMethod.fromStorageKey(payment.paymentMethod) == selectedMethodFilter)
            val matchesQuery = normalizedQuery.isBlank() ||
                payment.customerName.contains(normalizedQuery, ignoreCase = true) ||
                payment.referenceNumber.contains(normalizedQuery, ignoreCase = true) ||
                payment.notes.contains(normalizedQuery, ignoreCase = true)
            matchesMethod && matchesQuery
        }
    }

    val filteredSales = remember(uiState.recentSales, normalizedQuery) {
        if (normalizedQuery.isBlank()) {
            uiState.recentSales
        } else {
            uiState.recentSales.filter { it.productName.contains(normalizedQuery, ignoreCase = true) }
        }
    }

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
            // Top Summary Card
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
                                    text = if (canViewProfits) "قسم الديون والمبيعات" else "ديون العملاء والسدادات",
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                                Text(
                                    text = "مرتبة من الأقدم للأحدث مع تفاصيل المشتريات والكاشير البائع",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.88f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SummaryStatBox(
                                    label = "إجمالي الديون المستحقة",
                                    value = FormatUtils.formatCurrency(uiState.totalUnpaidDebts),
                                    subtitle = "${uiState.unpaidDebtsCount} عميل غير مسدد",
                                    modifier = Modifier.weight(1f)
                                )
                                SummaryStatBox(
                                    label = "السدادات المحصلة",
                                    value = FormatUtils.formatCurrency(uiState.totalCollectedDebtPayments),
                                    subtitle = "${uiState.debtPayments.size} دفعة مسجلة",
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            if (canViewProfits) {
                                Surface(
                                    color = Color.White.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "أرباح المبيعات المسجلة (${uiState.totalSalesCount} عملية)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White
                                        )
                                        Text(
                                            text = FormatUtils.formatCurrency(uiState.totalRealizedProfit),
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Dedicated Suppliers Management Entry Card (Manager-only)
            if (canManageSuppliers) {
                item {
                    Surface(
                        onClick = onOpenSuppliersClick,
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_suppliers_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.LocalShipping,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "إدارة الموردين وحساباتهم",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${uiState.suppliersWithDebts.size} مورد • المستحق: ${FormatUtils.formatCurrency(uiState.totalSupplierDebtsRemaining)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "فتح شاشة الموردين",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // Manager shortcut to Cashier Statement & Shift Closing
                item {
                    Surface(
                        onClick = onOpenCashierStatementClick,
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("debts_open_cashier_statement_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "كشف حساب الكاشير وإغلاق الوردية",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "فصل الكاش والدين • مراجعة العجز والزيادة • طباعة ومشاركة",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "فتح كشف حساب الكاشير",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Search Bar
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("ابحث باسم الزبون أو الجوال أو الصنف...") },
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = null)
                    },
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
                        .testTag("search_debts_input")
                )
            }

            // Mode Switcher: Debts vs Payments Log vs Sales Log
            item {
                val visibleTabs = if (canViewProfits) {
                    DebtsTabMode.entries
                } else {
                    listOf(DebtsTabMode.DEBTS, DebtsTabMode.PAYMENTS_LOG)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    visibleTabs.forEach { tabMode ->
                        val selected = mode == tabMode
                        FilterChip(
                            selected = selected,
                            onClick = { mode = tabMode },
                            label = {
                                Text(
                                    text = tabMode.label,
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
                                .height(48.dp)
                                .testTag("debts_tab_${tabMode.name.lowercase()}")
                        )
                    }
                }
            }

            when (mode) {
                DebtsTabMode.DEBTS -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = uiState.showPaidDebts,
                                    onClick = { onShowPaidToggle(!uiState.showPaidDebts) },
                                    label = {
                                        Text(
                                            text = if (uiState.showPaidDebts) "عرض الكل" else "غير المسددة فقط",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    modifier = Modifier.height(48.dp)
                                )
                                FilterChip(
                                    selected = onlyOverdue,
                                    onClick = { onlyOverdue = !onlyOverdue },
                                    label = {
                                        Text(
                                            text = "المتأخرة",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("filter_overdue_debts")
                                )
                            }

                            Button(
                                onClick = onAddDebtClick,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("add_debt_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("تسجيل دين")
                            }
                        }
                    }

                    if (filteredDebts.isEmpty()) {
                        item {
                            EmptyDebtsPlaceholder(
                                icon = Icons.Filled.Person,
                                title = if (normalizedQuery.isNotBlank() || onlyOverdue) {
                                    "لا توجد ديون مطابقة للتصفية"
                                } else {
                                    "لا توجد ديون مسجلة حالياً"
                                },
                                message = "يمكنك تسجيل ديون العملاء ومتابعة السدادات عبر المحافظ الإلكترونية أو الحوالات."
                            )
                        }
                    } else {
                        items(filteredDebts, key = { it.debt.id }) { debtWithPayments ->
                            val debt = debtWithPayments.debt
                            val isOverdue = !debt.isPaid && debt.dueDateMillis < startOfToday
                            DebtCard(
                                debtWithPayments = debtWithPayments,
                                isOverdue = isOverdue,
                                canEdit = canEditDebt,
                                canDelete = canDeleteRecords,
                                onRecordPaymentClick = { onRecordPaymentClick(debt) },
                                onReopenClick = { onToggleDebtPaid(debt) },
                                onEditClick = { onEditDebtClick(debt) },
                                onDeleteClick = { onDeleteDebtClick(debt) },
                                shopName = shopName,
                                modifier = Modifier.animateItem()
                            )
                        }
                    }
                }

                DebtsTabMode.PAYMENTS_LOG -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = selectedMethodFilter == null,
                                    onClick = { selectedMethodFilter = null },
                                    label = { Text("الكل (${uiState.debtPayments.size})") },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("filter_payment_all")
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
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("filter_payment_${method.name.lowercase()}")
                                    )
                                }
                            }

                            val filteredSum = filteredPayments.sumOf { it.amountPaid }
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val activeMethod = selectedMethodFilter
                                    Text(
                                        text = if (activeMethod == null) {
                                            "إجمالي السدادات (${filteredPayments.size} دفعة)"
                                        } else {
                                            "${activeMethod.paidLabel} (${filteredPayments.size})"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = FormatUtils.formatCurrency(filteredSum),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    if (filteredPayments.isEmpty()) {
                        item {
                            EmptyDebtsPlaceholder(
                                icon = Icons.Filled.AccountBalanceWallet,
                                title = "لا توجد سدادات مسجلة",
                                message = "عند تسجيل أي دفعة عبر محفظة جيب أو محفظة جوالي أو ون كاش أو فلوسك أو حوالة ستظهر هنا."
                            )
                        }
                    } else {
                        items(filteredPayments, key = { it.id }) { payment ->
                            DebtPaymentCard(
                                payment = payment,
                                canDelete = canDeleteRecords,
                                onDeleteClick = { onDeletePaymentClick(payment) },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }
                }

                DebtsTabMode.SALES_LOG -> {
                    if (filteredSales.isEmpty()) {
                        item {
                            EmptyDebtsPlaceholder(
                                icon = Icons.AutoMirrored.Filled.ReceiptLong,
                                title = "لا توجد عمليات بيع مسجلة بعد",
                                message = "عند بيع أي صنف من المخزون سيتم خصم الكمية تلقائياً وتسجيل ربح العملية هنا."
                            )
                        }
                    } else {
                        items(filteredSales, key = { it.id }) { sale ->
                            SaleHistoryCard(
                                sale = sale,
                                modifier = Modifier.animateItem()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyDebtsPlaceholder(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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
