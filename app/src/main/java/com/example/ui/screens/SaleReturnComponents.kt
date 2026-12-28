package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.InvoiceWithItems
import com.example.data.model.ReturnItemCondition
import com.example.data.model.ReturnReason
import com.example.data.model.ReturnRefundMethod
import com.example.data.model.SaleReturnCalculator
import com.example.data.model.SaleReturnLineItem
import com.example.data.model.SaleReturnRecord
import com.example.data.model.SaleReturnReplacementItem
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

@Composable
internal fun ReturnStepSectionCard(
    stepNumber: String,
    title: String,
    subtitle: String? = null,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = BrandSurface,
        border = BorderStroke(1.dp, BrandOutline),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = BrandNavy,
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = stepNumber,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = Color.White
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = BrandNavy
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = BrandMutedText
                        )
                    }
                }
            }
            content()
        }
    }
}

@Composable
internal fun ReturnInvoicePickerRow(
    entry: InvoiceWithItems,
    selected: Boolean,
    hasActiveReturn: Boolean,
    alreadyReturnedTotal: Double,
    onClick: () -> Unit
) {
    val inv = entry.invoice
    val isDebt = inv.isDebtInvoice
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) BrandBlueTint else BrandSurface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) BrandBlue else BrandOutline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("return_invoice_option_${inv.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = inv.invoiceNumber,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = BrandNavy
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (hasActiveReturn) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = InvoiceMismatchRedBg,
                            border = BorderStroke(1.dp, InvoiceMismatchRedBorder)
                        ) {
                            Text(
                                text = "فيها مرتجع",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = InvoiceMismatchRedInk,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isDebt) BrandOrangeTint else BrandBlueTint
                    ) {
                        Text(
                            text = if (isDebt) "دين" else "كاش",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (isDebt) BrandOrange else BrandBlue,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(
                text = buildString {
                    append(FormatUtils.formatDateTime(inv.createdAt))
                    if (inv.cashierName.isNotBlank()) append(" • ${inv.cashierName}")
                    if (inv.customerName.isNotBlank()) append(" • العميل: ${inv.customerName}")
                },
                style = MaterialTheme.typography.labelSmall,
                color = BrandMutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${entry.items.sumOf { it.quantity }} قطعة • ${entry.items.size} صنف" +
                        if (alreadyReturnedTotal > 0.01) " • مرتجع سابق: ${FormatUtils.formatNumber(alreadyReturnedTotal)}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = BrandMutedText
                )
                Text(
                    text = FormatUtils.formatCurrency(inv.totalAmount),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = BrandNavy
                )
            }
        }
    }
}

@Composable
internal fun ReturnLineItemEditorCard(
    line: SaleReturnLineItem,
    enforceInvoiceCap: Boolean,
    onQuantityChange: (Int) -> Unit,
    onConditionChange: (ReturnItemCondition) -> Unit,
    onRemove: () -> Unit
) {
    val isDamaged = !line.conditionEnum.restocksInventory
    val canIncrement = !enforceInvoiceCap || line.quantity < line.maxReturnableQty

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isDamaged) InvoiceMismatchRedBg.copy(alpha = 0.65f) else InvoiceMatchGreenBg.copy(alpha = 0.45f),
        border = BorderStroke(
            1.dp,
            if (isDamaged) InvoiceMismatchRedBorder.copy(alpha = 0.65f) else InvoiceMatchGreenBorder.copy(alpha = 0.55f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("return_line_card_${line.productId}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = line.productName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = BrandNavy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("السعر: ${FormatUtils.formatCurrency(line.unitPrice)}")
                            if (enforceInvoiceCap) append(" • الحد المتاح: ${line.maxReturnableQty}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = BrandMutedText
                    )
                }
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.testTag("return_line_remove_${line.productId}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "إزالة الصنف من المرتجع",
                        tint = InvoiceMismatchRedInk
                    )
                }
            }

            // Quantity stepper + line total
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { if (line.quantity > 1) onQuantityChange(line.quantity - 1) },
                        enabled = line.quantity > 1,
                        modifier = Modifier.testTag("return_line_dec_${line.productId}")
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = BrandSurface,
                            border = BorderStroke(1.dp, BrandOutline),
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Remove, contentDescription = "إنقاص الكمية", tint = BrandNavy, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    Text(
                        text = "${line.quantity}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = BrandNavy,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    IconButton(
                        onClick = { if (canIncrement) onQuantityChange(line.quantity + 1) },
                        enabled = canIncrement,
                        modifier = Modifier.testTag("return_line_inc_${line.productId}")
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (canIncrement) BrandBlue else BrandOutline,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Add, contentDescription = "زيادة الكمية", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                Text(
                    text = FormatUtils.formatCurrency(line.lineTotal),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = InvoiceMismatchRedInk
                )
            }

            // Condition selector: Resellable vs Damaged
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = { onConditionChange(ReturnItemCondition.RESELLABLE) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (!isDamaged) InvoiceMatchGreenInk else BrandSurface,
                    border = BorderStroke(1.dp, InvoiceMatchGreenBorder),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("return_cond_resellable_${line.productId}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = if (!isDamaged) Color.White else InvoiceMatchGreenInk,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "صالح (يرجع للمخزون)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (!isDamaged) Color.White else InvoiceMatchGreenInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    onClick = { onConditionChange(ReturnItemCondition.DAMAGED) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isDamaged) InvoiceMismatchRedInk else BrandSurface,
                    border = BorderStroke(1.dp, InvoiceMismatchRedBorder),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("return_cond_damaged_${line.productId}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ReportProblem,
                            contentDescription = null,
                            tint = if (isDamaged) Color.White else InvoiceMismatchRedInk,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "تالف (خسارة)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (isDamaged) Color.White else InvoiceMismatchRedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SaleReturnConfirmDialog(
    invoiceNumber: String,
    customerName: String,
    actorName: String,
    reason: ReturnReason,
    notes: String,
    refundMethod: ReturnRefundMethod,
    items: List<SaleReturnLineItem>,
    replacementItems: List<SaleReturnReplacementItem>,
    breakdown: SaleReturnCalculator.ReturnFinancialBreakdown,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        containerColor = BrandSurface,
        icon = {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.AssignmentReturn,
                contentDescription = null,
                tint = InvoiceMismatchRedInk
            )
        },
        title = {
            Text(
                text = "تأكيد حفظ المرتجع",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = BrandNavy
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BrandBlueTint.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (invoiceNumber.isNotBlank()) "الفاتورة: $invoiceNumber" else "مرتجع بدون فاتورة",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = BrandNavy
                        )
                        if (customerName.isNotBlank()) {
                            Text("العميل: $customerName", style = MaterialTheme.typography.bodySmall, color = BrandNavy)
                        }
                        Text("المنفذ: $actorName", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                        Text("السبب: ${reason.arabicLabel}", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                        if (notes.isNotBlank()) {
                            Text("ملاحظة: $notes", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                        }
                    }
                }

                Text(
                    text = "الأصناف المرتجعة (${items.sumOf { it.quantity }} قطعة)",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = BrandNavy
                )
                items.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${item.productName} ×${item.quantity} (${item.conditionEnum.arabicLabel})",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (item.conditionEnum.restocksInventory) BrandNavy else InvoiceMismatchRedInk,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = FormatUtils.formatCurrency(item.lineTotal),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = BrandNavy
                        )
                    }
                }

                if (refundMethod == ReturnRefundMethod.EXCHANGE && replacementItems.isNotEmpty()) {
                    HorizontalDivider(color = BrandOutline)
                    Text(
                        text = "الأصناف البديلة",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = BrandBlue
                    )
                    replacementItems.forEach { rep ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${rep.productName} ×${rep.quantity}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(FormatUtils.formatCurrency(rep.lineTotal), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }

                HorizontalDivider(color = BrandOutline)

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = InvoiceMismatchRedBg,
                    border = BorderStroke(1.dp, InvoiceMismatchRedBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("إجمالي المرتجع", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = BrandNavy)
                            Text(FormatUtils.formatCurrency(breakdown.totalReturnAmount), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold), color = InvoiceMismatchRedInk)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("طريقة الرد", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                            Text(refundMethod.arabicLabel, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = BrandNavy)
                        }
                        when (refundMethod) {
                            ReturnRefundMethod.CASH -> {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("يُرد للعميل نقدًا", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = InvoiceMismatchRedInk)
                                    Text(FormatUtils.formatCurrency(breakdown.cashRefundAmount), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.ExtraBold), color = InvoiceMismatchRedInk)
                                }
                            }
                            ReturnRefundMethod.DEBT_DEDUCTION -> {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("يُخصم من دين العميل", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = BrandOrange)
                                    Text(FormatUtils.formatCurrency(breakdown.debtDeductedAmount), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.ExtraBold), color = BrandOrange)
                                }
                            }
                            ReturnRefundMethod.EXCHANGE -> {
                                val diffLabel = when {
                                    breakdown.exchangeCashPaidByCustomer > 0.01 -> "يدفع العميل الفرق: ${FormatUtils.formatCurrency(breakdown.exchangeCashPaidByCustomer)}"
                                    breakdown.cashRefundAmount > 0.01 -> "يُرد للعميل الفرق: ${FormatUtils.formatCurrency(breakdown.cashRefundAmount)}"
                                    else -> "استبدال متعادل بدون فرق"
                                }
                                Text(diffLabel, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.ExtraBold), color = BrandBlue)
                            }
                        }
                        if (breakdown.totalCostLoss > 0.01) {
                            Text(
                                text = "خسارة تالف مسجلة بالتكلفة: ${FormatUtils.formatCurrency(breakdown.totalCostLoss)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = InvoiceMismatchRedInk
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !isSaving,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = InvoiceMismatchRedInk, contentColor = Color.White),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("confirm_save_return_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text("تأكيد وحفظ المرتجع", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSaving,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("dismiss_save_return_button")
            ) {
                Text("تراجع", fontWeight = FontWeight.Bold, color = BrandNavy)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SaleReturnHistoryCard(
    record: SaleReturnRecord,
    isManager: Boolean,
    onVoidClick: () -> Unit
) {
    val isVoided = record.isVoided
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = BrandSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isVoided) BrandOutline else InvoiceMismatchRedBorder.copy(alpha = 0.55f)
        ),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("return_history_card_${record.id}")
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
                    Text(
                        text = record.returnNumber.ifBlank { "مرتجع" },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = BrandNavy
                    )
                    Text(
                        text = FormatUtils.formatDateTime(record.createdAtMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = BrandMutedText
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isVoided) BrandBlueTint else InvoiceMismatchRedBg,
                    border = BorderStroke(1.dp, if (isVoided) BrandBlue else InvoiceMismatchRedBorder)
                ) {
                    Text(
                        text = if (isVoided) "ملغي" else "ساري",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isVoided) BrandBlue else InvoiceMismatchRedInk,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(shape = RoundedCornerShape(8.dp), color = BrandBlueTint) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Filled.Person, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(13.dp))
                        Text(record.createdByName.ifBlank { "الكاشير" }, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = BrandNavy)
                    }
                }
                Surface(shape = RoundedCornerShape(8.dp), color = BrandOrangeTint) {
                    Text(
                        text = record.refundMethodEnum.shortLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = BrandOrange,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                Surface(shape = RoundedCornerShape(8.dp), color = InvoiceReviewYellowBg) {
                    Text(
                        text = record.reasonEnum.arabicLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = InvoiceReviewYellowInk,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = buildString {
                    append(if (record.invoiceNumber.isNotBlank()) "فاتورة: ${record.invoiceNumber}" else "بدون فاتورة")
                    if (record.customerName.isNotBlank()) append(" • العميل: ${record.customerName}")
                },
                style = MaterialTheme.typography.labelSmall,
                color = BrandMutedText
            )

            HorizontalDivider(color = BrandOutline.copy(alpha = 0.6f))

            record.items.forEach { line ->
                val isDamaged = !line.conditionEnum.restocksInventory
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${line.productName} ×${line.quantity} [${if (isDamaged) "تالف" else "صالح"}]",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = if (isDamaged) InvoiceMismatchRedInk else BrandNavy,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = FormatUtils.formatCurrency(line.lineTotal),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = BrandNavy
                    )
                }
            }

            if (record.replacementItems.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = BrandBlueTint.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(15.dp))
                            Text("بديل الاستبدال:", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = BrandBlue)
                        }
                        record.replacementItems.forEach { rep ->
                            Text(
                                text = "• ${rep.productName} ×${rep.quantity} (${FormatUtils.formatCurrency(rep.lineTotal)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = BrandNavy
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "إجمالي المرتجع: ${FormatUtils.formatCurrency(record.totalReturnAmount)}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = InvoiceMismatchRedInk
                    )
                    if (record.totalCostLoss > 0.01) {
                        Text(
                            text = "خسارة تالف: ${FormatUtils.formatCurrency(record.totalCostLoss)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = InvoiceMismatchRedInk
                        )
                    }
                }
                val effectText = when (record.refundMethodEnum) {
                    ReturnRefundMethod.CASH -> "رد نقدي: ${FormatUtils.formatCurrency(record.cashRefundAmount)}"
                    ReturnRefundMethod.DEBT_DEDUCTION -> "خصم دين: ${FormatUtils.formatCurrency(record.debtDeductedAmount)}"
                    ReturnRefundMethod.EXCHANGE -> when {
                        record.exchangeCashPaidByCustomer > 0.01 -> "دفع العميل: ${FormatUtils.formatCurrency(record.exchangeCashPaidByCustomer)}"
                        record.cashRefundAmount > 0.01 -> "رد للعميل: ${FormatUtils.formatCurrency(record.cashRefundAmount)}"
                        else -> "متعادل"
                    }
                }
                Text(
                    text = effectText,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = BrandBlue
                )
            }

            if (record.notes.isNotBlank()) {
                Text("ملاحظة: ${record.notes}", style = MaterialTheme.typography.labelSmall, color = BrandMutedText)
            }

            if (isVoided) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = InvoiceReviewYellowBg,
                    border = BorderStroke(1.dp, InvoiceReviewYellowBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "أُلغي بواسطة ${record.voidedByName.ifBlank { "المدير" }} • السبب: ${record.voidedReason.ifBlank { "—" }}" +
                            if (record.voidedAtMillis > 0L) " • ${FormatUtils.formatDateTime(record.voidedAtMillis)}" else "",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = InvoiceReviewYellowInk,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            } else if (isManager) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onVoidClick,
                        colors = ButtonDefaults.textButtonColors(contentColor = InvoiceMismatchRedInk),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("void_return_button_${record.id}")
                    ) {
                        Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("إلغاء المرتجع", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Text(
                    text = "إلغاء المرتجع المحفوظ متاح للمدير فقط.",
                    style = MaterialTheme.typography.labelSmall,
                    color = BrandMutedText
                )
            }
        }
    }
}

@Composable
internal fun VoidSaleReturnDialog(
    record: SaleReturnRecord,
    isVoiding: Boolean,
    onDismiss: () -> Unit,
    onConfirmVoid: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isVoiding) onDismiss() },
        containerColor = BrandSurface,
        icon = {
            Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = InvoiceMismatchRedInk)
        },
        title = {
            Text(
                text = "إلغاء المرتجع ${record.returnNumber}",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = BrandNavy
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "سيتم عكس الكميات الصالحة التي أُعيدت للمخزون وتوثيق سبب الإلغاء في السجل.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BrandMutedText
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = {
                        reason = it
                        error = null
                    },
                    label = { Text("سبب الإلغاء *") },
                    placeholder = { Text("مثال: تم تسجيل المرتجع بالخطأ") },
                    singleLine = false,
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("void_return_reason_input")
                )
                if (error != null) {
                    Text(
                        text = error.orEmpty(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = InvoiceMismatchRedInk
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = reason.trim()
                    if (clean.isEmpty()) {
                        error = "يرجى كتابة سبب إلغاء المرتجع"
                    } else {
                        onConfirmVoid(clean)
                    }
                },
                enabled = !isVoiding,
                colors = ButtonDefaults.buttonColors(containerColor = InvoiceMismatchRedInk, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("confirm_void_return_button")
            ) {
                if (isVoiding) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text("تأكيد الإلغاء", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isVoiding,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("تراجع", fontWeight = FontWeight.Bold, color = BrandNavy)
            }
        }
    )
}
