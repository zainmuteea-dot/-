package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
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
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountStatementBuilder
import com.example.data.model.AccountStatementEntry
import com.example.data.model.LedgerDirection
import com.example.data.model.StatementPeriodFilter
import com.example.data.model.StatementScope
import com.example.ui.StoreUiState
import com.example.ui.components.ShimmeringSheenOverlay
import com.example.ui.theme.AlertError
import com.example.ui.theme.AlertErrorContainer
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldVibrant
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.theme.WarningAmberOnContainer
import com.example.ui.util.AccountStatementExporter
import com.example.ui.util.FormatUtils

@Composable
fun AccountStatementScreen(
    uiState: StoreUiState,
    modifier: Modifier = Modifier,
    shopName: String = "متجر المصنعة",
    topHeaderContent: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current

    var selectedScope by remember { mutableStateOf(StatementScope.STORE_GENERAL) }
    var selectedPeriod by remember { mutableStateOf(StatementPeriodFilter.ALL) }
    var selectedCustomer by remember { mutableStateOf<String?>(null) }
    var selectedSupplier by remember { mutableStateOf<String?>(null) }

    val customerNames = remember(uiState.debtsWithPayments) {
        uiState.debtsWithPayments
            .map { it.debt.customerName.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
    }

    val supplierNames = remember(uiState.suppliersWithDebts, uiState.supplierDebtsWithPayments) {
        (uiState.suppliersWithDebts.map { it.supplier.name.trim() } +
            uiState.supplierDebtsWithPayments.map { it.debt.supplierName.trim() })
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
    }

    val statement = remember(
        selectedScope,
        selectedPeriod,
        selectedCustomer,
        selectedSupplier,
        uiState.invoices,
        uiState.allSales,
        uiState.debtPayments,
        uiState.supplierPayments,
        uiState.debtsWithPayments,
        uiState.supplierDebtsWithPayments
    ) {
        when (selectedScope) {
            StatementScope.STORE_GENERAL -> AccountStatementBuilder.buildGeneralStoreStatement(
                invoices = uiState.invoices,
                sales = uiState.allSales,
                debtPayments = uiState.debtPayments,
                supplierPayments = uiState.supplierPayments,
                periodFilter = selectedPeriod
            )

            StatementScope.CUSTOMERS -> AccountStatementBuilder.buildCustomerStatement(
                debtsWithPayments = uiState.debtsWithPayments,
                selectedCustomer = selectedCustomer,
                periodFilter = selectedPeriod
            )

            StatementScope.SUPPLIERS -> AccountStatementBuilder.buildSupplierStatement(
                supplierDebtsWithPayments = uiState.supplierDebtsWithPayments,
                selectedSupplierName = selectedSupplier,
                periodFilter = selectedPeriod
            )
        }
    }

    val creditTileTitle = when (selectedScope) {
        StatementScope.STORE_GENERAL -> "إجمالي الوارد (دائن)"
        StatementScope.CUSTOMERS -> "إجمالي المسدد (له)"
        StatementScope.SUPPLIERS -> "المدفوع للمورد"
    }
    val debitTileTitle = when (selectedScope) {
        StatementScope.STORE_GENERAL -> "إجمالي المنصرف (مدين)"
        StatementScope.CUSTOMERS -> "إجمالي الديون (عليه)"
        StatementScope.SUPPLIERS -> "المشتريات والمستحق"
    }
    val netTileTitle = when (selectedScope) {
        StatementScope.STORE_GENERAL -> "صافي رصيد الصندوق"
        StatementScope.CUSTOMERS -> "المتبقي على العميل"
        StatementScope.SUPPLIERS -> "المتبقي للمورد"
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

            // Hero Account Statement Summary Banner
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = EmeraldPrimary,
                    shadowElevation = 5.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_statement_hero")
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
                                        imageVector = Icons.Filled.AccountBalance,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "كشف الحساب التفصيلي",
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White
                                        )
                                        Text(
                                            text = "${statement.selectedEntityLabel} • ${selectedPeriod.arabicLabel}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.9f)
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        val shareText = AccountStatementBuilder.formatShareableStatementText(statement)
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "كشف حساب — ${statement.selectedEntityLabel}")
                                            putExtra(Intent.EXTRA_TEXT, shareText)
                                        }
                                        context.startActivity(
                                            Intent.createChooser(sendIntent, "مشاركة كشف الحساب")
                                        )
                                    },
                                    modifier = Modifier.testTag("share_account_statement_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Share,
                                        contentDescription = "مشاركة كشف الحساب",
                                        tint = Color.White
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatementSummaryTile(
                                    label = creditTileTitle,
                                    value = FormatUtils.formatCurrency(statement.totalInflowOrCredit),
                                    accentColor = EmeraldPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                StatementSummaryTile(
                                    label = debitTileTitle,
                                    value = FormatUtils.formatCurrency(statement.totalOutflowOrDebit),
                                    accentColor = WarningAmber,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Surface(
                                color = Color.White,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = netTileTitle,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "${statement.entries.size} حركة مسجلة",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = FormatUtils.formatCurrency(statement.netBalance),
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                                        color = if (selectedScope == StatementScope.STORE_GENERAL && statement.netBalance < 0.0) {
                                            AlertError
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        }
                                    )
                                }
                            }

                            if (selectedScope == StatementScope.STORE_GENERAL) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MiniBalanceBannerChip(
                                        label = "لنا عند العملاء",
                                        value = FormatUtils.formatCurrency(uiState.totalUnpaidDebts),
                                        modifier = Modifier.weight(1f)
                                    )
                                    MiniBalanceBannerChip(
                                        label = "علينا للموردين",
                                        value = FormatUtils.formatCurrency(uiState.totalSupplierDebtsRemaining),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        AccountStatementExporter.createPdfUri(
                                            context = context,
                                            summary = statement,
                                            shopName = shopName
                                        ).onSuccess { uri ->
                                            AccountStatementExporter.shareFile(
                                                context = context,
                                                uri = uri,
                                                mimeType = "application/pdf",
                                                title = "مشاركة كشف الحساب (PDF)"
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
                                        .testTag("export_statement_pdf_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PictureAsPdf,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("تصدير PDF", maxLines = 1)
                                }

                                FilledTonalButton(
                                    onClick = {
                                        AccountStatementExporter.createCsvUri(
                                            context = context,
                                            summary = statement,
                                            shopName = shopName
                                        ).onSuccess { uri ->
                                            AccountStatementExporter.shareFile(
                                                context = context,
                                                uri = uri,
                                                mimeType = "text/csv",
                                                title = "مشاركة كشف الحساب (Excel CSV)"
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
                                        .testTag("export_statement_csv_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.TableView,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("تصدير Excel", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // Statement Scope Switcher (Store / Customers / Suppliers)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatementScope.entries.forEach { scope ->
                        val selected = selectedScope == scope
                        val icon = when (scope) {
                            StatementScope.STORE_GENERAL -> Icons.Filled.AccountBalance
                            StatementScope.CUSTOMERS -> Icons.Filled.Person
                            StatementScope.SUPPLIERS -> Icons.Filled.LocalShipping
                        }
                        FilterChip(
                            selected = selected,
                            onClick = { selectedScope = scope },
                            leadingIcon = {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = scope.arabicLabel,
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
                                .testTag("statement_scope_${scope.name.lowercase()}")
                        )
                    }
                }
            }

            // Entity Picker when Customer or Supplier scope is active
            if (selectedScope == StatementScope.CUSTOMERS && customerNames.isNotEmpty()) {
                item {
                    EntitySelectorRow(
                        title = "اختر العميل:",
                        allLabel = "جميع العملاء (${customerNames.size})",
                        items = customerNames,
                        selectedItem = selectedCustomer,
                        onSelect = { selectedCustomer = it }
                    )
                }
            } else if (selectedScope == StatementScope.SUPPLIERS && supplierNames.isNotEmpty()) {
                item {
                    EntitySelectorRow(
                        title = "اختر المورد:",
                        allLabel = "جميع الموردين (${supplierNames.size})",
                        items = supplierNames,
                        selectedItem = selectedSupplier,
                        onSelect = { selectedSupplier = it }
                    )
                }
            }

            // Period Filter Row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatementPeriodFilter.entries.forEach { period ->
                        val selected = selectedPeriod == period
                        FilterChip(
                            selected = selected,
                            onClick = { selectedPeriod = period },
                            label = {
                                Text(
                                    text = period.arabicLabel,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("statement_period_${period.name.lowercase()}")
                        )
                    }
                }
            }

            // Ledger Entries Header
            item {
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
                            imageVector = Icons.Filled.ReceiptLong,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "حركات كشف الحساب والرصيد المتحرك",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "${statement.entries.size} حركة",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (statement.entries.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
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
                                imageVector = Icons.Filled.AccountBalance,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(38.dp)
                            )
                            Text(
                                text = "لا توجد حركات مالية في هذا الكشف",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "ستظهر هنا كل المبيعات وسدادات الديون ومدفوعات الموردين تلقائياً مع الرصيد بعد كل عملية.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(statement.entries, key = { it.id }) { entry ->
                    AccountStatementEntryCard(
                        entry = entry,
                        scope = selectedScope
                    )
                }
            }
        }
    }
}

@Composable
private fun StatementSummaryTile(
    label: String,
    value: String,
    accentColor: Color,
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
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = accentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MiniBalanceBannerChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.White.copy(alpha = 0.16f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.9f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White
            )
        }
    }
}

@Composable
private fun EntitySelectorRow(
    title: String,
    allLabel: String,
    items: List<String>,
    selectedItem: String?,
    onSelect: (String?) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedItem == null,
                onClick = { onSelect(null) },
                label = { Text(allLabel, style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier.height(48.dp)
            )
            items.forEach { name ->
                FilterChip(
                    selected = selectedItem == name,
                    onClick = { onSelect(name) },
                    label = { Text(name, style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier.height(48.dp)
                )
            }
        }
    }
}

@Composable
private fun AccountStatementEntryCard(
    entry: AccountStatementEntry,
    scope: StatementScope
) {
    val isPositiveCashOrPayment = entry.direction == LedgerDirection.CREDIT
    val directionLabel = when (scope) {
        StatementScope.STORE_GENERAL -> entry.direction.storeLabel
        StatementScope.CUSTOMERS -> entry.direction.customerLabel
        StatementScope.SUPPLIERS -> entry.direction.supplierLabel
    }
    val badgeBg = if (isPositiveCashOrPayment) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        AlertErrorContainer
    }
    val badgeText = if (isPositiveCashOrPayment) {
        MaterialTheme.colorScheme.primary
    } else {
        AlertError
    }
    val amountSign = when (scope) {
        StatementScope.STORE_GENERAL -> if (isPositiveCashOrPayment) "+" else "−"
        StatementScope.CUSTOMERS, StatementScope.SUPPLIERS -> if (isPositiveCashOrPayment) "−" else "+"
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = badgeBg
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPositiveCashOrPayment) {
                                        Icons.Filled.ArrowDownward
                                    } else {
                                        Icons.Filled.ArrowUpward
                                    },
                                    contentDescription = null,
                                    tint = badgeText,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = directionLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = badgeText
                                )
                            }
                        }

                        if (entry.paymentMethodLabel.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = entry.paymentMethodLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (entry.subtitle.isNotBlank()) {
                        Text(
                            text = entry.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "$amountSign${FormatUtils.formatCurrency(entry.amount)}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = badgeText
                    )
                    Text(
                        text = "الرصيد: ${FormatUtils.formatCurrency(entry.runningBalance)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = FormatUtils.formatDateTime(entry.timestampMillis),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (entry.referenceNumber.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = WarningAmberContainer
                        ) {
                            Text(
                                text = "مرجع: ${entry.referenceNumber}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = WarningAmberOnContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                    entry.profitContribution?.let { profit ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.TrendingUp,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "ربح: +${FormatUtils.formatCurrency(profit)}",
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
}
