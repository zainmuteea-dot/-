package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditScore
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.InvoiceWithItems
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.ui.CartLineUi
import com.example.ui.StoreUiState
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandBlueTint
import com.example.ui.theme.BrandNavy
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.BrandOrangeTint
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.theme.WarningAmberOnContainer
import com.example.ui.util.FormatUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashierInvoiceBottomSheet(
    uiState: StoreUiState,
    onDismiss: () -> Unit,
    onAddToCart: (ProductEntity) -> Unit,
    onDecrementCartItem: (Long) -> Unit,
    onRemoveFromCart: (Long) -> Unit,
    onTogglePackMode: (productId: Long, toPack: Boolean) -> Unit,
    onSetPriceType: (productId: Long, priceType: String) -> Unit = { _, _ -> },
    onDiscountChange: (Double) -> Unit,
    onClearCartConfirmed: () -> Unit,
    onSubmitInvoice: (
        customerName: String,
        recordAsDebt: Boolean,
        dueDateMillis: Long?,
        notes: String
    ) -> Unit,
    onSubmitInvoiceWithPayment: (
        customerName: String,
        recordAsDebt: Boolean,
        dueDateMillis: Long?,
        notes: String,
        customerPhone: String,
        cashPaidNow: Double
    ) -> Unit = { c, d, due, notes, _, _ -> onSubmitInvoice(c, d, due, notes) }
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isDebtPayment by remember { mutableStateOf(false) }
    var customerName by remember { mutableStateOf("") }
    var customerPhone by remember { mutableStateOf("") }
    var debtCashPaidText by remember { mutableStateOf("") }
    var amountReceivedText by remember { mutableStateOf("") }
    var discountText by remember(uiState.cartDiscount) {
        mutableStateOf(
            if (uiState.cartDiscount > 0.0) {
                FormatUtils.formatNumber(uiState.cartDiscount).replace(",", "")
            } else {
                ""
            }
        )
    }
    var dueDateMillis by remember {
        mutableLongStateOf(System.currentTimeMillis() + 7L * 24L * 60L * 60L * 1000L)
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showCancelConfirm by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val receivedAmount = amountReceivedText.toDoubleOrNull()
    val changeAmount = if (receivedAmount != null) receivedAmount - uiState.cartTotalAmount else null
    val partialCashPaid = debtCashPaidText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val remainingDebtAmount = (uiState.cartTotalAmount - partialCashPaid).coerceAtLeast(0.0)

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

    if (showCancelConfirm) {
        AlertDialog(
            onDismissRequest = { showCancelConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("إلغاء الفاتورة الحالية؟") },
            text = {
                Text("سيتم مسح جميع الأصناف المضافة في الفاتورة الحالية دون تسجيل عملية بيع.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCancelConfirm = false
                        onClearCartConfirmed()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_cancel_invoice_button")
                ) {
                    Text("نعم، إلغاء الفاتورة")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelConfirm = false }) {
                    Text("تراجع")
                }
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Sheet Title Header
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
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "تفاصيل الفاتورة",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${uiState.cartLines.size} صنف • إجمالي ${uiState.cartTotalUnits} عنصر",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "إغلاق تفاصيل الفاتورة")
                }
            }

            if (uiState.cartLines.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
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
                            imageVector = Icons.Filled.ReceiptLong,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "الفاتورة فارغة حالياً",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "اضغط على زر \"بيع\" على أي منتج أو امسح الباركود لإضافته هنا.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                return@ModalBottomSheet
            }

            // Invoice Line Items with Unit / Pack Toggle + +/- Stepper
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                uiState.cartLines.forEach { line ->
                    InvoiceCartLineCard(
                        line = line,
                        onAdd = { onAddToCart(line.product) },
                        onDecrement = { onDecrementCartItem(line.product.id) },
                        onRemove = { onRemoveFromCart(line.product.id) },
                        onTogglePack = { toPack -> onTogglePackMode(line.product.id, toPack) },
                        onSetPriceType = { priceType -> onSetPriceType(line.product.id, priceType) }
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))

            // Optional Discount Input
            OutlinedTextField(
                value = discountText,
                onValueChange = { raw ->
                    val cleaned = raw.filter { ch -> ch.isDigit() || ch == '.' }
                    discountText = cleaned
                    onDiscountChange(cleaned.toDoubleOrNull() ?: 0.0)
                },
                label = { Text("خصم إضافي (ر.ي) — اختياري") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("invoice_discount_input")
            )

            // Payment Mode Selector: نقد vs دين
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "طريقة الدفع",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PaymentModeChipButton(
                        title = "كاش",
                        icon = Icons.Filled.Payments,
                        selected = !isDebtPayment,
                        onClick = {
                            isDebtPayment = false
                            validationError = null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("payment_mode_cash")
                    )
                    PaymentModeChipButton(
                        title = "دين",
                        icon = Icons.Filled.CreditScore,
                        selected = isDebtPayment,
                        onClick = {
                            isDebtPayment = true
                            validationError = null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("payment_mode_debt")
                    )
                }
            }

            // Cash Mode: Amount Received & Auto Change Calculation
            if (!isDebtPayment) {
                OutlinedTextField(
                    value = amountReceivedText,
                    onValueChange = { raw ->
                        amountReceivedText = raw.filter { ch -> ch.isDigit() || ch == '.' }
                        validationError = null
                    },
                    label = { Text("المبلغ المستلم (ر.ي)") },
                    placeholder = { Text(FormatUtils.formatNumber(uiState.cartTotalAmount)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cash_received_input")
                )

                if (changeAmount != null) {
                    val isEnough = changeAmount >= -0.001
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isEnough) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
                        } else {
                            WarningAmberContainer
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isEnough) "الباقي للزبون" else "المبلغ ناقص بمقدار",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isEnough) MaterialTheme.colorScheme.primary else WarningAmberOnContainer
                            )
                            Text(
                                text = FormatUtils.formatCurrency(kotlin.math.abs(changeAmount)),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = if (isEnough) MaterialTheme.colorScheme.primary else WarningAmber,
                                modifier = Modifier.testTag("cash_change_value")
                            )
                        }
                    }
                }
            } else {
                // Debt Mode: Customer Name (required), Phone (optional), Partial Cash Paid (optional) & Due Date
                OutlinedTextField(
                    value = customerName,
                    onValueChange = {
                        customerName = it
                        validationError = null
                    },
                    label = { Text("اسم الزبون *") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("invoice_customer_name_input")
                )

                OutlinedTextField(
                    value = customerPhone,
                    onValueChange = { customerPhone = it },
                    label = { Text("رقم الجوال (اختياري)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("invoice_customer_phone_input")
                )

                OutlinedTextField(
                    value = debtCashPaidText,
                    onValueChange = { raw ->
                        debtCashPaidText = raw.filter { ch -> ch.isDigit() || ch == '.' }
                        validationError = null
                    },
                    label = { Text("دفع جزء كاش الآن (اختياري)") },
                    placeholder = { Text("0") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("invoice_debt_partial_cash_input")
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = BrandOrangeTint,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (partialCashPaid > 0.0) "المتبقي دين" else "إجمالي الدين المسجل",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = BrandNavy
                        )
                        Text(
                            text = FormatUtils.formatCurrency(remainingDebtAmount),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = BrandOrange,
                            modifier = Modifier.testTag("invoice_debt_remaining_value")
                        )
                    }
                }

                OutlinedButton(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Filled.CalendarToday, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("تاريخ استحقاق الدين: ${FormatUtils.formatDate(dueDateMillis)}")
                }
            }

            // Summary Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (uiState.cartDiscount > 0.0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("المجموع قبل الخصم", style = MaterialTheme.typography.bodySmall)
                            Text(
                                FormatUtils.formatCurrency(uiState.cartSubtotal),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("الخصم", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            Text(
                                "- ${FormatUtils.formatCurrency(uiState.cartDiscount)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "الإجمالي النهائي",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = FormatUtils.formatCurrency(uiState.cartTotalAmount),
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (validationError != null) {
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.error
                )
            }

            // Bottom Buttons: Cancel Invoice (with confirmation) + Complete Sale
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { showCancelConfirm = true },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(50.dp)
                        .testTag("cancel_invoice_button")
                ) {
                    Text(
                        text = "إلغاء الفاتورة",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                }

                Button(
                    onClick = {
                        if (isDebtPayment && customerName.isBlank()) {
                            validationError = "يرجى إدخال اسم الزبون لتسجيل الدين"
                        } else if (isDebtPayment && partialCashPaid >= uiState.cartTotalAmount - 0.001) {
                            validationError = "المبلغ المدفوع كاش يغطي كامل الفاتورة؛ اختر كاش بدلاً من الدين"
                        } else if (!isDebtPayment && receivedAmount != null && receivedAmount < uiState.cartTotalAmount - 0.001) {
                            validationError = "المبلغ المستلم أقل من الإجمالي المطلوب"
                        } else {
                            val cashNotes = when {
                                !isDebtPayment && receivedAmount != null && changeAmount != null && changeAmount >= 0.0 ->
                                    "المستلم: ${FormatUtils.formatCurrency(receivedAmount)} | الباقي: ${FormatUtils.formatCurrency(changeAmount)}"
                                isDebtPayment && partialCashPaid > 0.0 ->
                                    "دفع جزئي كاش: ${FormatUtils.formatCurrency(partialCashPaid)} | دين: ${FormatUtils.formatCurrency(remainingDebtAmount)}"
                                else -> ""
                            }
                            onSubmitInvoiceWithPayment(
                                customerName.trim(),
                                isDebtPayment,
                                if (isDebtPayment) dueDateMillis else null,
                                cashNotes,
                                if (isDebtPayment) customerPhone.trim() else "",
                                if (isDebtPayment) partialCashPaid else 0.0
                            )
                            onDismiss()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandOrange,
                        contentColor = androidx.compose.ui.graphics.Color.White
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(50.dp)
                        .testTag("submit_invoice_button")
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isDebtPayment) "تسجيل كدين" else "تأكيد وإتمام البيع",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun InvoiceCartLineCard(
    line: CartLineUi,
    onAdd: () -> Unit,
    onDecrement: () -> Unit,
    onRemove: () -> Unit,
    onTogglePack: (Boolean) -> Unit,
    onSetPriceType: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(
            width = if (line.isWholesalePrice) 1.5.dp else 1.dp,
            color = if (line.isWholesalePrice) BrandBlue else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("invoice_line_${line.product.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Product Name + Delete Icon
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = line.product.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val unitDetail = when {
                        line.isPack -> "باكت (×${line.product.packSize} حبة) • يخصم ${line.totalBaseUnits} حبة من المخزون"
                        line.isWholesalePrice -> "سعر الجملة • ${FormatUtils.formatCurrency(line.unitSellingPrice)} للحبة"
                        else -> "سعر التجزئة • ${FormatUtils.formatCurrency(line.unitSellingPrice)} للحبة"
                    }
                    Text(
                        text = unitDetail,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (line.isWholesalePrice) FontWeight.Bold else FontWeight.Normal
                        ),
                        color = if (line.isWholesalePrice) BrandBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.testTag("invoice_line_remove_${line.product.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "حذف الصنف من الفاتورة",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Per-Item Retail vs Wholesale Price Selector (only shown when product has wholesaleSalePrice > 0)
            if (line.product.hasWholesaleSalePrice) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "نوع السعر:",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = BrandNavy
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UnitModePill(
                                label = "تجزئة (${FormatUtils.formatNumber(line.product.retailPrice)})",
                                selected = !line.isPack && !line.isWholesalePrice,
                                onClick = { onSetPriceType(SaleEntity.PRICE_TYPE_RETAIL) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("price_type_retail_${line.product.id}")
                            )
                            UnitModePill(
                                label = "جملة (${FormatUtils.formatNumber(line.product.wholesaleSalePrice)})",
                                selected = line.isWholesalePrice,
                                onClick = { onSetPriceType(SaleEntity.PRICE_TYPE_WHOLESALE) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("price_type_wholesale_${line.product.id}")
                            )
                        }
                    }
                }
            }

            // Unit/Pack Toggle + Stepper + Line Total
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // مفرد / باكت Segmented Switch
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        UnitModePill(
                            label = "مفرد",
                            selected = !line.isPack,
                            onClick = { onTogglePack(false) },
                            modifier = Modifier.testTag("unit_mode_single_${line.product.id}")
                        )
                        UnitModePill(
                            label = if (line.product.packSize > 1) "باكت (${line.product.packSize})" else "باكت",
                            selected = line.isPack,
                            onClick = { onTogglePack(true) },
                            modifier = Modifier.testTag("unit_mode_pack_${line.product.id}")
                        )
                    }
                }

                // Quantity Stepper
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onDecrement,
                        modifier = Modifier.testTag("invoice_line_dec_${line.product.id}")
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Remove,
                                    contentDescription = "إنقاص",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = "${line.quantity}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    IconButton(
                        onClick = onAdd,
                        modifier = Modifier.testTag("invoice_line_inc_${line.product.id}")
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "زيادة",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Line Total Footer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "المتوفر بالمخزون: ${line.product.stockQuantity} حبة",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = FormatUtils.formatCurrency(line.lineTotal),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun UnitModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PaymentModeChipButton(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 0.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        modifier = modifier.height(48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun CashierInvoiceHistoryDialog(
    invoices: List<InvoiceWithItems>,
    saleReturns: List<com.example.data.model.SaleReturnRecord> = emptyList(),
    canDeleteRecords: Boolean = true,
    onDismiss: () -> Unit,
    onOpenReceipt: (InvoiceWithItems) -> Unit = {},
    onReturnInvoice: ((InvoiceWithItems) -> Unit)? = null,
    onDeleteInvoice: (Long) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 580.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "سجل السندات (${invoices.size})",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = BrandNavy
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "إغلاق سجل السندات")
                    }
                }

                if (invoices.isEmpty()) {
                    Text(
                        text = "لا توجد فواتير مسجلة حتى الآن.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 8.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        items(invoices, key = { it.invoice.id }) { entry ->
                            val inv = entry.invoice
                            val isDebt = inv.paymentMethod == "DEBT"
                            val hasActiveReturn = com.example.data.model.SaleReturnCalculator.invoiceHasActiveReturn(inv.id, saleReturns)
                            Surface(
                                onClick = { onOpenReceipt(entry) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (hasActiveReturn) com.example.ui.theme.InvoiceMismatchRedBg.copy(alpha = 0.4f) else BrandBlueTint.copy(alpha = 0.35f),
                                border = BorderStroke(
                                    1.dp,
                                    if (hasActiveReturn) com.example.ui.theme.InvoiceMismatchRedBorder else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
                                ),
                                modifier = Modifier.fillMaxWidth()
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
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = inv.invoiceNumber,
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                                )
                                                if (hasActiveReturn) {
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = com.example.ui.theme.InvoiceMismatchRedBg,
                                                        border = BorderStroke(1.dp, com.example.ui.theme.InvoiceMismatchRedBorder)
                                                    ) {
                                                        Text(
                                                            text = "فيها مرتجع",
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                            color = com.example.ui.theme.InvoiceMismatchRedInk,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = "${FormatUtils.formatDateTime(inv.createdAt)} • ${inv.cashierName}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (canDeleteRecords) {
                                            IconButton(onClick = { onDeleteInvoice(inv.id) }) {
                                                Icon(
                                                    imageVector = Icons.Filled.DeleteOutline,
                                                    contentDescription = "حذف الفاتورة",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                        }
                                    }

                                    entry.items.forEach { item ->
                                        val priceBadge = if (item.isWholesalePrice) " [جملة]" else ""
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "${item.productName}$priceBadge ×${item.quantity}",
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = FormatUtils.formatCurrency(item.lineTotal),
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isDebt) "دين: ${inv.customerName}" else "دفع نقدي",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (isDebt) WarningAmber else MaterialTheme.colorScheme.primary
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (onReturnInvoice != null) {
                                                TextButton(
                                                    onClick = { onReturnInvoice(entry) },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                    modifier = Modifier.testTag("history_return_invoice_${inv.id}")
                                                ) {
                                                    Text(
                                                        text = "مرتجع",
                                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                        color = com.example.ui.theme.InvoiceMismatchRedInk
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "الإجمالي: ${FormatUtils.formatCurrency(inv.totalAmount)}",
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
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
        }
    }
}
