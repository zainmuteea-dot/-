package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.DebtPaymentEntity
import com.example.data.local.SaleEntity
import com.example.data.model.CashVarianceStatus
import com.example.data.model.CashierStatementSnapshot
import com.example.data.model.ClosedCashierStatement
import com.example.data.model.DebtPaymentMethod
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
import com.example.ui.util.FormatUtils

@Composable
internal fun StatementExportActionsRow(
    onShareImage: () -> Unit,
    onSharePdf: () -> Unit,
    onPrint: () -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = onShareImage,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("${tagPrefix}_share_image")
        ) {
            Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("صورة", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1)
        }
        OutlinedButton(
            onClick = onSharePdf,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("${tagPrefix}_share_pdf")
        ) {
            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("PDF", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1)
        }
        OutlinedButton(
            onClick = onPrint,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("${tagPrefix}_print")
        ) {
            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("طباعة", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1)
        }
    }
}

@Composable
internal fun StatementMetricTile(
    label: String,
    value: String,
    accentColor: Color = BrandNavy,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.14f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = if (accentColor == BrandNavy) Color.White else accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun CashDebtSeparationCard(
    snapshot: CashierStatementSnapshot,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Cash Sales Box (Included in Handover)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = BrandSurface,
            border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "مبيعات الكاش (تدخل في مبلغ التسليم)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = BrandNavy
                    )
                    Surface(color = BrandBlueTint, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = "تسليم نقدي",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = BrandBlue,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("صافي الكاش من المبيعات", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                    Text(
                        FormatUtils.formatCurrency(snapshot.cashSalesAmount),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = BrandBlue
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("تحصيل ديون كاش في الفترة", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                    Text(
                        FormatUtils.formatCurrency(snapshot.collectedDebtPaymentsTotal),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = BrandNavy
                    )
                }
            }
        }

        // Debt Sales Box (Excluded from Handover)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = BrandSurface,
            border = BorderStroke(1.dp, BrandOrange.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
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
                    Column {
                        Text(
                            text = "مبيعات الدين (${snapshot.debtSalesCount} عملية)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = BrandNavy
                        )
                        Text(
                            text = "لا تدخل في المبلغ المفروض تسليمه",
                            style = MaterialTheme.typography.labelSmall,
                            color = BrandMutedText
                        )
                    }
                    Text(
                        text = FormatUtils.formatCurrency(snapshot.debtSalesTotal),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = BrandOrange
                    )
                }

                if (snapshot.debtEntries.isNotEmpty()) {
                    HorizontalDivider(color = BrandOutline.copy(alpha = 0.6f))
                    snapshot.debtEntries.forEach { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.customerName,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = BrandNavy,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val detail = buildString {
                                    append(entry.productName)
                                    if (entry.cashPaid > 0.01) {
                                        append(" • دُفع كاش ${FormatUtils.formatNumber(entry.cashPaid)}")
                                    }
                                }
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BrandMutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = FormatUtils.formatCurrency(entry.debtAmount),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = BrandOrange
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StatementOperationSaleRow(
    sale: SaleEntity,
    isReturn: Boolean = false
) {
    val paymentLabel = when {
        isReturn -> "مرتجع/ملغي"
        sale.isDebtSale && sale.effectiveCashAmount > 0.01 -> "جزئي (كاش + دين)"
        sale.isDebtSale -> "دين"
        else -> "كاش"
    }
    val badgeBg = when {
        isReturn -> AlertErrorContainer
        sale.isDebtSale -> BrandOrangeTint
        else -> BrandBlueTint
    }
    val badgeText = when {
        isReturn -> AlertError
        sale.isDebtSale -> BrandOrange
        else -> BrandBlue
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = BrandSurface,
        border = BorderStroke(1.dp, if (isReturn) AlertError.copy(alpha = 0.35f) else BrandOutline),
        modifier = Modifier.fillMaxWidth()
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (isReturn) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = null,
                            tint = AlertError,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = sale.productName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = BrandNavy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(color = badgeBg, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = paymentLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = badgeText,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${FormatUtils.formatDateTime(sale.soldAt)} • ×${sale.quantitySold} • سعر ${FormatUtils.formatNumber(sale.unitRetailPrice)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = BrandMutedText
                )
                Text(
                    text = (if (isReturn) "- " else "") + FormatUtils.formatCurrency(sale.totalAmount),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = if (isReturn) AlertError else BrandNavy
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val extra = buildString {
                    if (sale.customerName.isNotBlank()) append("الزبون: ${sale.customerName}")
                    if (sale.isDebtSale && sale.effectiveCashAmount > 0.01) {
                        if (isNotEmpty()) append(" • ")
                        append("كاش ${FormatUtils.formatNumber(sale.effectiveCashAmount)} / دين ${FormatUtils.formatNumber(sale.effectiveDebtAmount)}")
                    }
                }
                Text(
                    text = extra,
                    style = MaterialTheme.typography.labelSmall,
                    color = BrandMutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "الربح: ${if (isReturn) "-" else ""}${FormatUtils.formatCurrency(sale.totalProfit)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isReturn) AlertError else BrandBlue
                )
            }
        }
    }
}

@Composable
internal fun StatementDebtCollectionRow(payment: DebtPaymentEntity) {
    val isReturnCredit = payment.paymentMethod.equals("RETURN", ignoreCase = true)
    val method = DebtPaymentMethod.fromStorageKey(payment.paymentMethod)
    val isCash = !isReturnCredit && method == DebtPaymentMethod.CASH
    val methodLabel = if (isReturnCredit) "خصم مرتجع" else method.arabicLabel
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = BrandSurface,
        border = BorderStroke(1.dp, if (isCash) BrandBlue.copy(alpha = 0.35f) else BrandOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = BrandBlueTint,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                    }
                }
                Column {
                    Text(
                        text = if (isReturnCredit) "خصم مرتجع من دين: ${payment.customerName}" else "تحصيل دين: ${payment.customerName}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = BrandNavy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${FormatUtils.formatDateTime(payment.paidAt)} • $methodLabel" +
                            if (!isCash) " (خارج الكاش)" else " (يدخل في التسليم)",
                        style = MaterialTheme.typography.labelSmall,
                        color = BrandMutedText
                    )
                }
            }
            Text(
                text = "+${FormatUtils.formatCurrency(payment.amountPaid)}",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = BrandBlue
            )
        }
    }
}

@Composable
internal fun StatementSaleReturnRow(record: com.example.data.model.SaleReturnRecord) {
    val isCashEffect = record.refundMethodEnum == com.example.data.model.ReturnRefundMethod.CASH ||
        (record.refundMethodEnum == com.example.data.model.ReturnRefundMethod.EXCHANGE && record.cashRefundAmount > 0.01)
    val badgeLabel = when (record.refundMethodEnum) {
        com.example.data.model.ReturnRefundMethod.CASH -> "مرتجع نقدي"
        com.example.data.model.ReturnRefundMethod.DEBT_DEDUCTION -> "مرتجع (خصم دين)"
        com.example.data.model.ReturnRefundMethod.EXCHANGE -> "مرتجع استبدال"
    }
    val displayAmount = when (record.refundMethodEnum) {
        com.example.data.model.ReturnRefundMethod.CASH -> record.cashRefundAmount
        else -> record.totalReturnAmount
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = com.example.ui.theme.InvoiceMismatchRedBg.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, com.example.ui.theme.InvoiceMismatchRedBorder.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("statement_return_row_${record.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$badgeLabel • ${record.returnNumber}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = com.example.ui.theme.InvoiceMismatchRedInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${FormatUtils.formatDateTime(record.createdAtMillis)} • ${record.itemsSummary}",
                        style = MaterialTheme.typography.labelSmall,
                        color = BrandMutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "-${FormatUtils.formatCurrency(displayAmount)}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = com.example.ui.theme.InvoiceMismatchRedInk
                )
            }
            Text(
                text = buildString {
                    append("السبب: ${record.reasonEnum.arabicLabel}")
                    if (record.customerName.isNotBlank()) append(" • العميل: ${record.customerName}")
                    append(if (isCashEffect) " (يُنقص التسليم)" else " (بدون نقد)")
                },
                style = MaterialTheme.typography.labelSmall,
                color = BrandMutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClosedCashierStatementCard(
    statement: ClosedCashierStatement,
    onShareImage: () -> Unit,
    onSharePdf: () -> Unit,
    onPrint: () -> Unit
) {
    val variance = statement.varianceStatusEnum
    val varColor = when (variance) {
        CashVarianceStatus.MATCHED -> BrandBlue
        CashVarianceStatus.SHORTAGE -> AlertError
        CashVarianceStatus.SURPLUS -> BrandOrange
    }
    val varBg = when (variance) {
        CashVarianceStatus.MATCHED -> BrandBlueTint
        CashVarianceStatus.SHORTAGE -> AlertErrorContainer
        CashVarianceStatus.SURPLUS -> BrandOrangeTint
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = BrandSurface,
        border = BorderStroke(1.dp, BrandOutline),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("closed_statement_card_${statement.id}")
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = BrandNavy, modifier = Modifier.size(18.dp))
                    Column {
                        Text(
                            text = "${statement.cashierName} • ${statement.periodLabel}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = BrandNavy,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "أُغلقت ${FormatUtils.formatDateTime(statement.closedAtMillis)} بواسطة ${statement.closedByName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = BrandMutedText
                        )
                    }
                }
                Surface(color = varBg, shape = RoundedCornerShape(10.dp)) {
                    val label = if (variance == CashVarianceStatus.MATCHED) {
                        "مطابق"
                    } else {
                        "${variance.arabicLabel} ${FormatUtils.formatNumber(kotlin.math.abs(statement.varianceAmount))}"
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = varColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            HorizontalDivider(color = BrandOutline.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("العمليات: ${statement.operationsCount}", style = MaterialTheme.typography.labelSmall, color = BrandMutedText)
                Text("المبيعات: ${FormatUtils.formatCurrency(statement.totalSalesAmount)}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = BrandNavy)
                Text("الربح: ${FormatUtils.formatCurrency(statement.totalProfitAmount)}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = BrandBlue)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "المفروض: ${FormatUtils.formatCurrency(statement.expectedHandoverCash)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = BrandNavy
                )
                Text(
                    "المستلم: ${FormatUtils.formatCurrency(statement.actualReceivedCash)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = BrandOrange
                )
            }
            if (statement.cashRefundsFromReturns > 0.01 || statement.exchangeCashPaidByCustomers > 0.01) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (statement.cashRefundsFromReturns > 0.01) {
                        Text(
                            text = "مرتجع نقدي: -${FormatUtils.formatCurrency(statement.cashRefundsFromReturns)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = AlertError
                        )
                    }
                    if (statement.exchangeCashPaidByCustomers > 0.01) {
                        Text(
                            text = "فرق استبدال نقدي: +${FormatUtils.formatCurrency(statement.exchangeCashPaidByCustomers)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = BrandBlue
                        )
                    }
                }
            }
            if (statement.debtSalesCount > 0) {
                Text(
                    text = "دين خارج التسليم: ${statement.debtSalesCount} عملية (${FormatUtils.formatCurrency(statement.debtSalesTotal)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = BrandOrange
                )
                if (statement.debtCustomerNames.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        statement.debtCustomerNames.take(10).forEach { name ->
                            Surface(color = BrandOrangeTint, shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BrandNavy,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
            if (statement.notes.isNotBlank()) {
                Text("ملاحظة: ${statement.notes}", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
            }

            StatementExportActionsRow(
                onShareImage = onShareImage,
                onSharePdf = onSharePdf,
                onPrint = onPrint,
                tagPrefix = "closed_stmt_${statement.id}"
            )
        }
    }
}
