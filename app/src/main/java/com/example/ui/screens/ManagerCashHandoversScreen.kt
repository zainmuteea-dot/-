package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CashHandover
import com.example.data.model.CashHandoverStatus
import com.example.ui.StoreUiState
import com.example.ui.components.emeraldAmbientBackdrop
import com.example.ui.theme.AlertError
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.WarningAmber
import com.example.ui.util.FormatUtils

private enum class HandoverFilter(val label: String) {
    PENDING("بانتظار التأكيد"),
    ALL("الكل"),
    CONFIRMED("مؤكدة"),
    REJECTED("مرفوضة")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ManagerCashHandoversScreen(
    uiState: StoreUiState,
    snackbarHostState: SnackbarHostState,
    onBackClick: () -> Unit,
    onConfirmHandover: (String) -> Unit,
    onRejectHandover: (handoverId: String, reason: String) -> Unit,
    onOpenCashierStatementClick: () -> Unit = {}
) {
    BackHandler { onBackClick() }

    var selectedFilter by remember { mutableStateOf(HandoverFilter.PENDING) }
    var rejectingHandover by remember { mutableStateOf<CashHandover?>(null) }

    val pendingList = remember(uiState.cashHandovers) {
        uiState.cashHandovers.filter { it.status == CashHandoverStatus.PENDING }
    }
    val confirmedTotal = remember(uiState.cashHandovers) {
        uiState.cashHandovers
            .filter { it.status == CashHandoverStatus.CONFIRMED }
            .sumOf { it.amount }
    }
    val pendingTotal = remember(pendingList) { pendingList.sumOf { it.amount } }

    val visibleList = remember(uiState.cashHandovers, selectedFilter) {
        when (selectedFilter) {
            HandoverFilter.PENDING -> uiState.cashHandovers.filter { it.status == CashHandoverStatus.PENDING }
            HandoverFilter.ALL -> uiState.cashHandovers
            HandoverFilter.CONFIRMED -> uiState.cashHandovers.filter { it.status == CashHandoverStatus.CONFIRMED }
            HandoverFilter.REJECTED -> uiState.cashHandovers.filter { it.status == CashHandoverStatus.REJECTED }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "تسليمات النقدية من الكاشيرين",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier.testTag("manager_handovers_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "رجوع"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .emeraldAmbientBackdrop()
                .padding(innerPadding)
                .testTag("manager_handovers_screen"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Prominent shortcut to full Cashier Statement & Shift Closing
            item {
                Surface(
                    onClick = onOpenCashierStatementClick,
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.45f)),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                        .testTag("handovers_open_cashier_statement_button")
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
                            Icon(
                                imageVector = Icons.Filled.ReceiptLong,
                                contentDescription = null,
                                tint = BrandBlue,
                                modifier = Modifier.size(26.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "كشف حساب الكاشير وإغلاق الوردية",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "مراجعة كل كاشير • فصل الكاش والدين • مشاركة PDF وصورة",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "فتح كشف حساب الكاشير",
                            tint = BrandBlue
                        )
                    }
                }
            }

            // Summary Row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.45f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "بانتظار التأكيد (${pendingList.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = WarningAmber
                            )
                            Text(
                                text = FormatUtils.formatCurrency(pendingTotal),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.45f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "إجمالي المستلم المؤكد",
                                style = MaterialTheme.typography.labelMedium,
                                color = BrandBlue
                            )
                            Text(
                                text = FormatUtils.formatCurrency(confirmedTotal),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Filter Chips
            item {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HandoverFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BrandOrange,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("manager_handover_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }

            if (visibleList.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 640.dp)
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
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = if (selectedFilter == HandoverFilter.PENDING) {
                                    "لا توجد طلبات تسليم معلقة حالياً"
                                } else {
                                    "لا توجد سجلات في هذا التصنيف"
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            } else {
                items(visibleList, key = { it.id }) { handover ->
                    if (handover.status == CashHandoverStatus.PENDING) {
                        ManagerPendingHandoverCard(
                            handover = handover,
                            onConfirm = { onConfirmHandover(handover.id) },
                            onReject = { rejectingHandover = handover },
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 640.dp)
                        )
                    } else {
                        CashHandoverLogCard(
                            handover = handover,
                            showCashierName = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 640.dp)
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    rejectingHandover?.let { handover ->
        RejectHandoverDialog(
            handover = handover,
            onDismiss = { rejectingHandover = null },
            onConfirmReject = { reason ->
                onRejectHandover(handover.id, reason)
                rejectingHandover = null
            }
        )
    }
}

@Composable
private fun ManagerPendingHandoverCard(
    handover: CashHandover,
    onConfirm: () -> Unit,
    onReject: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, WarningAmber.copy(alpha = 0.6f)),
        tonalElevation = 1.dp,
        modifier = modifier.testTag("pending_handover_card_${handover.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = handover.cashierName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = FormatUtils.formatDateTime(handover.createdAtMillis),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = FormatUtils.formatCurrency(handover.amount),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = BrandOrange
                )
            }

            if (handover.notes.isNotBlank()) {
                Text(
                    text = "ملاحظة الكاشير: ${handover.notes}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onConfirm,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandOrange,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("confirm_handover_button_${handover.id}")
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("تأكيد الاستلام", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onReject,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, AlertError.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("reject_handover_button_${handover.id}")
                ) {
                    Icon(Icons.Filled.Cancel, contentDescription = null, tint = AlertError, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("رفض", color = AlertError, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun RejectHandoverDialog(
    handover: CashHandover,
    onDismiss: () -> Unit,
    onConfirmReject: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "رفض طلب تسليم النقدية",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = AlertError
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "المبلغ: ${FormatUtils.formatCurrency(handover.amount)} من ${handover.cashierName}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it; error = null },
                    label = { Text("سبب الرفض *") },
                    placeholder = { Text("مثال: المبلغ المستلم ناقص أو غير مطابق") },
                    isError = error != null,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reject_handover_reason_input")
                )
                if (error != null) {
                    Text(text = error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = AlertError)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = reason.trim()
                    if (trimmed.isEmpty()) {
                        error = "يرجى كتابة سبب الرفض ليظهر للكاشير"
                    } else {
                        onConfirmReject(trimmed)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = AlertError, contentColor = Color.White),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_reject_handover_button")
            ) {
                Text("تأكيد الرفض")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("إلغاء")
            }
        }
    )
}
