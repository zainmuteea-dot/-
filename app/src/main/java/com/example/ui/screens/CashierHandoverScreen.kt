package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CashHandover
import com.example.data.model.CashHandoverStatus
import com.example.ui.StoreUiState
import com.example.ui.theme.AlertError
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandNavy
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.WarningAmber
import com.example.ui.util.FormatUtils

@Composable
fun CashierHandoverScreen(
    uiState: StoreUiState,
    onSubmitHandover: (amount: Double, notes: String, onResult: (Result<Unit>) -> Unit) -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    val remainingCash = uiState.cashierRemainingCash
    val pendingTotal = uiState.cashierPendingHandoversTotal
    val confirmedTotal = uiState.cashierConfirmedHandoversTotal
    val availableToSubmit = (remainingCash - pendingTotal).coerceAtLeast(0.0)

    val parsedAmount = amountText.trim().toDoubleOrNull()
    val liveError: String? = when {
        amountText.isBlank() -> null
        parsedAmount == null || parsedAmount <= 0.0 -> "يرجى إدخال مبلغ صحيح أكبر من صفر"
        parsedAmount > remainingCash + 0.001 -> "ممنوع تسليم مبلغ أكبر من المتبقي عندك (${FormatUtils.formatCurrency(remainingCash)})"
        parsedAmount > availableToSubmit + 0.001 -> "لديك طلبات معلقة بقيمة ${FormatUtils.formatCurrency(pendingTotal)} • المتاح لإرسال طلب جديد: ${FormatUtils.formatCurrency(availableToSubmit)}"
        else -> null
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("cashier_handover_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Balance Summary Row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HandoverBalanceTile(
                    title = "المتبقي عندك الآن",
                    value = FormatUtils.formatCurrency(remainingCash),
                    accentColor = BrandNavy,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("handover_remaining_cash_tile")
                )
                HandoverBalanceTile(
                    title = "بانتظار التأكيد",
                    value = FormatUtils.formatCurrency(pendingTotal),
                    accentColor = BrandOrange,
                    modifier = Modifier.weight(1f)
                )
                HandoverBalanceTile(
                    title = "تم تأكيده",
                    value = FormatUtils.formatCurrency(confirmedTotal),
                    accentColor = BrandBlue,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Submit Cash Handover Form
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                tonalElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.AccountBalance,
                                    contentDescription = null,
                                    tint = BrandBlue,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "تسليم نقدية للمدير",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "المتاح لإرسال طلب تسليم جديد: ${FormatUtils.formatCurrency(availableToSubmit)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("المبلغ المسلّم (ر.ي) *") },
                        singleLine = true,
                        isError = liveError != null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("handover_amount_input")
                    )

                    if (availableToSubmit > 0.0) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AssistChip(
                                onClick = {
                                    amountText = FormatUtils.formatNumber(availableToSubmit).replace(",", "")
                                },
                                label = { Text("كامل المتاح (${FormatUtils.formatNumber(availableToSubmit)})") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("handover_fill_full_chip")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        label = { Text("ملاحظة اختيارية (مثال: تسليم وردية المساء)") },
                        maxLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("handover_notes_input")
                    )

                    if (liveError != null) {
                        Text(
                            text = liveError,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = AlertError,
                            modifier = Modifier.testTag("handover_error_text")
                        )
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = BrandBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "سيبقى الطلب بحالة \"بانتظار تأكيد المدير\"، ولا ينقص رصيدك المتبقي إلا بعد تأكيد المدير الاستلام.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Button(
                        onClick = {
                            val amount = parsedAmount ?: return@Button
                            isSubmitting = true
                            onSubmitHandover(amount, notesText.trim()) { result ->
                                isSubmitting = false
                                if (result.isSuccess) {
                                    amountText = ""
                                    notesText = ""
                                }
                            }
                        },
                        enabled = !isSubmitting && parsedAmount != null && parsedAmount > 0.0 && liveError == null,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BrandOrange,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("submit_handover_button")
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "إرسال طلب التسليم للمدير",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }

        // Handover History Log
        item {
            Text(
                text = "سجل التسليمات (${uiState.cashHandovers.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
            )
        }

        if (uiState.cashHandovers.isEmpty()) {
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
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountBalance,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "لا توجد عمليات تسليم نقدية بعد",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        } else {
            items(uiState.cashHandovers, key = { it.id }) { handover ->
                CashHandoverLogCard(
                    handover = handover,
                    showCashierName = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun HandoverBalanceTile(
    title: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun CashHandoverLogCard(
    handover: CashHandover,
    showCashierName: Boolean,
    modifier: Modifier = Modifier
) {
    val (statusColor, statusIcon) = when (handover.status) {
        CashHandoverStatus.PENDING -> BrandOrange to Icons.Filled.HourglassTop
        CashHandoverStatus.CONFIRMED -> BrandBlue to Icons.Filled.CheckCircle
        CashHandoverStatus.REJECTED -> AlertError to Icons.Filled.Cancel
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
        modifier = modifier.testTag("handover_card_${handover.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = FormatUtils.formatCurrency(handover.amount),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = BrandNavy
                    )
                    if (showCashierName) {
                        Text(
                            text = "الكاشير: ${handover.cashierName}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = BrandBlue
                        )
                    }
                    Text(
                        text = FormatUtils.formatDateTime(handover.createdAtMillis),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    color = statusColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(99.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = handover.status.arabicLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = statusColor
                        )
                    }
                }
            }

            if (handover.notes.isNotBlank()) {
                Text(
                    text = "ملاحظة: ${handover.notes}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (handover.status == CashHandoverStatus.CONFIRMED) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                Text(
                    text = buildString {
                        append("تم التأكيد بواسطة ${handover.reviewedByName.ifBlank { "المدير" }}")
                        handover.reviewedAtMillis?.let { append(" • ${FormatUtils.formatDateTime(it)}") }
                        append(" • سجل موثق غير قابل للتعديل")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = BrandBlue
                )
            } else if (handover.status == CashHandoverStatus.REJECTED) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                Text(
                    text = "سبب الرفض: ${handover.rejectionReason.ifBlank { "غير محدد" }}",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = AlertError
                )
            }
        }
    }
}
