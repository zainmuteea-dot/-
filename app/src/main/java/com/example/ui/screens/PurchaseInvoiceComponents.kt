package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.ProductEntity
import com.example.data.model.PurchaseInvoiceCalculator
import com.example.data.model.PurchaseInvoiceLineDraft
import com.example.data.model.PurchaseInvoiceRecord
import com.example.data.model.PurchaseUnit
import com.example.ui.components.LocalProductImagePreview
import com.example.ui.components.rememberDecodedBase64Bitmap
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
fun PurchaseInvoiceLineCard(
    index: Int,
    draft: PurchaseInvoiceLineDraft,
    matchedProduct: ProductEntity?,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onConfirmClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val needsReview = draft.requiresReview
    val cardBg = if (needsReview) InvoiceReviewYellowBg else BrandSurface
    val cardBorder = if (needsReview) {
        BorderStroke(1.5.dp, InvoiceReviewYellowBorder)
    } else {
        BorderStroke(1.dp, BrandOutline)
    }
    val formulaText = remember(
        draft.quantity,
        draft.purchaseUnit,
        draft.unitsPerPack,
        draft.purchaseUnitPrice
    ) {
        PurchaseInvoiceCalculator.buildWholesaleFormulaExplanation(draft)
    }
    val hasRetail = draft.retailPrice > 0.0
    val unitProfit = draft.unitProfit
    val isMissingRequired = draft.name.isBlank() ||
        draft.purchaseUnitPrice <= 0.0 ||
        draft.retailPrice <= 0.0 ||
        draft.category.isBlank()

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("invoice_line_card_$index"),
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = cardBorder,
        shadowElevation = if (needsReview) 2.dp else 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header row: index badge + product name + action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (needsReview) InvoiceReviewYellowBorder else BrandBlueTint
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (needsReview) Color.White else BrandNavy,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = draft.name.ifBlank { "صنف بدون اسم — اضغط تعديل" },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = BrandNavy,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (draft.category.isNotBlank()) {
                            Text(
                                text = draft.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = BrandBlue,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = "بدون قسم",
                                style = MaterialTheme.typography.labelSmall,
                                color = InvoiceMismatchRedInk,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (draft.isFromOcr) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = BrandBlueTint
                            ) {
                                Text(
                                    text = "OCR",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = BrandNavy,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onEditClick,
                    modifier = Modifier.testTag("invoice_line_edit_$index")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "تعديل الصنف",
                        tint = BrandBlue
                    )
                }
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier.testTag("invoice_line_delete_$index")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "حذف الصنف",
                        tint = InvoiceMismatchRedInk
                    )
                }
            }

            // Yellow uncertain OCR warning banner + explicit confirm action
            if (needsReview) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, InvoiceReviewYellowBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WarningAmber,
                                contentDescription = "تحتاج مراجعة",
                                tint = InvoiceReviewYellowInk,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "تحتاج مراجعة",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = InvoiceReviewYellowInk
                            )
                        }
                        if (draft.uncertainReason.isNotBlank()) {
                            Text(
                                text = draft.uncertainReason,
                                style = MaterialTheme.typography.bodySmall,
                                color = BrandNavy
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onEditClick,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, InvoiceReviewYellowBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = "تعديل",
                                    color = InvoiceReviewYellowInk,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Button(
                                onClick = onConfirmClick,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = InvoiceReviewYellowBorder,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("invoice_line_confirm_$index")
                            ) {
                                Text(
                                    text = "تأكيد القراءة",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Formula explanation strip
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (needsReview) Color.White.copy(alpha = 0.7f) else BrandBlueTint.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = formulaText,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = BrandNavy,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }

            // Pricing grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InvoiceMetricChip(
                    label = "إجمالي السطر",
                    value = FormatUtils.formatCurrency(draft.effectiveLineTotal),
                    valueColor = BrandNavy,
                    modifier = Modifier.weight(1f)
                )
                InvoiceMetricChip(
                    label = "سعر البيع",
                    value = if (hasRetail) FormatUtils.formatCurrency(draft.retailPrice) else "غير محدد",
                    valueColor = if (hasRetail) BrandBlue else InvoiceMismatchRedInk,
                    modifier = Modifier.weight(1f)
                )
                InvoiceMetricChip(
                    label = "ربح الحبة",
                    value = if (hasRetail) FormatUtils.formatCurrency(unitProfit) else "—",
                    valueColor = when {
                        !hasRetail -> BrandMutedText
                        unitProfit < 0.0 -> InvoiceMismatchRedInk
                        else -> InvoiceMatchGreenInk
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // Existing match vs new auto-barcode indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (matchedProduct != null) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = BrandBlue,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "موجود مسبقًا (${matchedProduct.stockQuantity} ← ${matchedProduct.stockQuantity + draft.stockUnitsToAdd}) • ستُزاد الكمية ويُحدّث الجملة",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = BrandBlue,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.QrCode2,
                        contentDescription = null,
                        tint = BrandMutedText,
                        modifier = Modifier.size(16.dp)
                    )
                    val barcodeText = if (draft.barcode.isNotBlank()) {
                        "منتج جديد • الباركود: ${draft.barcode}"
                    } else {
                        "منتج جديد • سيُولّد باركود تلقائيًا عند الحفظ"
                    }
                    Text(
                        text = barcodeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = BrandMutedText,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (isMissingRequired && !needsReview) {
                Text(
                    text = "أكمل الحقول المطلوبة (الاسم، سعر الشراء، سعر البيع، والقسم) عبر زر التعديل.",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = InvoiceMismatchRedInk
                )
            }
        }
    }
}

@Composable
private fun InvoiceMetricChip(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = Color.White,
        border = BorderStroke(1.dp, BrandOutline)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = BrandMutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PurchaseInvoiceLineEditorDialog(
    initialDraft: PurchaseInvoiceLineDraft?,
    shopCategories: List<String>,
    onAddShopCategory: (String, (Result<String>) -> Unit) -> Unit,
    onSave: (PurchaseInvoiceLineDraft) -> Unit,
    onDismiss: () -> Unit
) {
    val isNew = initialDraft == null
    var name by remember(initialDraft?.id) { mutableStateOf(initialDraft?.name.orEmpty()) }
    var quantityText by remember(initialDraft?.id) {
        mutableStateOf((initialDraft?.quantity ?: 1).coerceAtLeast(1).toString())
    }
    var selectedUnit by remember(initialDraft?.id) {
        mutableStateOf(initialDraft?.purchaseUnit ?: PurchaseUnit.PIECE)
    }
    var unitsPerPackText by remember(initialDraft?.id) {
        mutableStateOf((initialDraft?.unitsPerPack ?: 12).coerceAtLeast(1).toString())
    }
    var purchasePriceText by remember(initialDraft?.id) {
        val initial = initialDraft?.purchaseUnitPrice ?: 0.0
        mutableStateOf(if (initial > 0.0) FormatUtils.formatPlainDecimal(initial) else "")
    }
    var lineTotalText by remember(initialDraft?.id) {
        val initial = initialDraft?.lineTotal ?: 0.0
        mutableStateOf(if (initial > 0.0) FormatUtils.formatPlainDecimal(initial) else "")
    }
    var lineTotalManuallyEdited by remember(initialDraft?.id) {
        mutableStateOf(initialDraft != null && initialDraft.isFromOcr && initialDraft.lineTotal > 0.0)
    }
    var retailPriceText by remember(initialDraft?.id) {
        val initial = initialDraft?.retailPrice ?: 0.0
        mutableStateOf(if (initial > 0.0) FormatUtils.formatPlainDecimal(initial) else "")
    }
    var selectedCategory by remember(initialDraft?.id) {
        mutableStateOf(initialDraft?.category?.ifBlank { shopCategories.firstOrNull().orEmpty() }
            ?: shopCategories.firstOrNull().orEmpty())
    }
    var barcode by remember(initialDraft?.id) { mutableStateOf(initialDraft?.barcode.orEmpty()) }
    var confirmedByManager by remember(initialDraft?.id) {
        mutableStateOf(initialDraft?.confirmedByManager ?: false)
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var showNewCategoryDialog by remember { mutableStateOf(false) }
    var newCategoryInput by remember { mutableStateOf("") }
    var newCategoryError by remember { mutableStateOf<String?>(null) }

    val qtyParsed = quantityText.trim().toIntOrNull()?.coerceAtLeast(0) ?: 0
    val packParsed = when (selectedUnit) {
        PurchaseUnit.PIECE -> 1
        PurchaseUnit.DOZEN -> 12
        PurchaseUnit.CARTON -> unitsPerPackText.trim().toIntOrNull()?.coerceAtLeast(1) ?: 1
    }
    val unitPriceParsed = purchasePriceText.trim().replace(',', '.').toDoubleOrNull() ?: 0.0
    val retailPriceParsed = retailPriceText.trim().replace(',', '.').toDoubleOrNull() ?: 0.0
    val computedLineTotal = qtyParsed * unitPriceParsed
    val lineTotalParsed = if (lineTotalManuallyEdited) {
        lineTotalText.trim().replace(',', '.').toDoubleOrNull() ?: computedLineTotal
    } else {
        computedLineTotal
    }

    val previewDraft = PurchaseInvoiceLineDraft(
        id = initialDraft?.id ?: "preview",
        name = name.trim(),
        quantity = qtyParsed,
        purchaseUnit = selectedUnit,
        unitsPerPack = packParsed,
        purchaseUnitPrice = unitPriceParsed,
        lineTotal = lineTotalParsed,
        retailPrice = retailPriceParsed,
        category = selectedCategory.trim(),
        barcode = barcode.trim(),
        isUncertain = initialDraft?.isUncertain ?: false,
        uncertainReason = initialDraft?.uncertainReason.orEmpty(),
        confirmedByManager = confirmedByManager,
        isFromOcr = initialDraft?.isFromOcr ?: false
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = BrandSurface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isNew) "إضافة صنف يدويًا للفاتورة" else "تعديل بيانات الصنف",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = BrandNavy
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "إغلاق",
                            tint = BrandMutedText
                        )
                    }
                }

                if (initialDraft?.isUncertain == true) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = InvoiceReviewYellowBg,
                        border = BorderStroke(1.dp, InvoiceReviewYellowBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "ملاحظة OCR: ${initialDraft.uncertainReason.ifBlank { "القراءة تحتاج مراجعة" }}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = InvoiceReviewYellowInk
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { confirmedByManager = !confirmedByManager }
                            ) {
                                Checkbox(
                                    checked = confirmedByManager,
                                    onCheckedChange = { confirmedByManager = it }
                                )
                                Text(
                                    text = "تمت مراجعة البيانات وتأكيد صحتها",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = BrandNavy
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorMessage = null
                    },
                    label = { Text("اسم المنتج *") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_line_name_input")
                )

                // Quantity & Purchase Unit
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = quantityText,
                        onValueChange = { v ->
                            quantityText = v.filter { it.isDigit() }
                            errorMessage = null
                        },
                        label = { Text("الكمية *") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_line_qty_input")
                    )

                    if (selectedUnit == PurchaseUnit.CARTON) {
                        OutlinedTextField(
                            value = unitsPerPackText,
                            onValueChange = { v ->
                                unitsPerPackText = v.filter { it.isDigit() }
                                errorMessage = null
                            },
                            label = { Text("حبات الكرتون *") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("editor_line_pack_size_input")
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "وحدة الشراء",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = BrandNavy
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PurchaseUnit.entries.forEach { unit ->
                            val selected = selectedUnit == unit
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedUnit = unit
                                    if (unit == PurchaseUnit.DOZEN) {
                                        unitsPerPackText = "12"
                                    } else if (unit == PurchaseUnit.PIECE) {
                                        unitsPerPackText = "1"
                                    } else if (unitsPerPackText.toIntOrNull().let { it == null || it <= 1 }) {
                                        unitsPerPackText = "24"
                                    }
                                },
                                label = { Text(unit.arabicLabel, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BrandBlue,
                                    selectedLabelColor = Color.White,
                                    containerColor = BrandSurface,
                                    labelColor = BrandNavy
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("editor_unit_${unit.storageKey}")
                            )
                        }
                    }
                }

                // Purchase Unit Price & Line Total
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = purchasePriceText,
                        onValueChange = { v ->
                            purchasePriceText = v.filter { it.isDigit() || it == '.' || it == ',' }
                            errorMessage = null
                        },
                        label = { Text("سعر ${selectedUnit.shortLabel} *") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_line_purchase_price_input")
                    )

                    OutlinedTextField(
                        value = if (lineTotalManuallyEdited) lineTotalText else {
                            if (computedLineTotal > 0.0) FormatUtils.formatPlainDecimal(computedLineTotal) else ""
                        },
                        onValueChange = { v ->
                            lineTotalManuallyEdited = true
                            lineTotalText = v.filter { it.isDigit() || it == '.' || it == ',' }
                        },
                        label = { Text("إجمالي السطر") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Live wholesale cost & rounding calculation box
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BrandBlueTint,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = PurchaseInvoiceCalculator.buildWholesaleFormulaExplanation(previewDraft),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = BrandNavy
                        )
                        if (previewDraft.isCostRounded) {
                            Text(
                                text = "القيمة الدقيقة قبل التقريب: ${FormatUtils.formatPlainDecimal(previewDraft.wholesaleUnitCostExact)} ${FormatUtils.currencyLabel()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = BrandBlue
                            )
                        }
                    }
                }

                // Retail Selling Price + Live Profit Preview
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = retailPriceText,
                        onValueChange = { v ->
                            retailPriceText = v.filter { it.isDigit() || it == '.' || it == ',' }
                            errorMessage = null
                        },
                        label = { Text("سعر البيع للحبة *") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_line_retail_price_input")
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = when {
                            retailPriceParsed <= 0.0 -> BrandBlueTint.copy(alpha = 0.5f)
                            previewDraft.unitProfit < 0.0 -> InvoiceMismatchRedBg
                            else -> InvoiceMatchGreenBg
                        },
                        modifier = Modifier.weight(0.9f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "ربح الحبة",
                                style = MaterialTheme.typography.labelSmall,
                                color = BrandMutedText
                            )
                            Text(
                                text = if (retailPriceParsed > 0.0) {
                                    FormatUtils.formatCurrency(previewDraft.unitProfit)
                                } else "—",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = when {
                                    retailPriceParsed <= 0.0 -> BrandMutedText
                                    previewDraft.unitProfit < 0.0 -> InvoiceMismatchRedInk
                                    else -> InvoiceMatchGreenInk
                                }
                            )
                        }
                    }
                }

                // Category selector with all real shop categories + "جديد +"
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "القسم *",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = BrandNavy
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        shopCategories.forEach { cat ->
                            val selected = selectedCategory.equals(cat, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedCategory = cat
                                    errorMessage = null
                                },
                                label = { Text(cat) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BrandBlue,
                                    selectedLabelColor = Color.White,
                                    containerColor = BrandSurface,
                                    labelColor = BrandNavy
                                ),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                        FilterChip(
                            selected = false,
                            onClick = {
                                newCategoryInput = ""
                                newCategoryError = null
                                showNewCategoryDialog = true
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "قسم جديد",
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("جديد +", fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = BrandOrangeTint,
                                labelColor = BrandNavy,
                                iconColor = BrandOrange
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = barcode,
                    onValueChange = { barcode = it.trim() },
                    label = { Text("الباركود (اختياري — يُولّد تلقائيًا إن تُرك فارغًا)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorMessage != null) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = InvoiceMismatchRedInk
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("إلغاء", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            when {
                                name.trim().isEmpty() -> errorMessage = "أدخل اسم المنتج"
                                qtyParsed <= 0 -> errorMessage = "أدخل كمية صحيحة أكبر من صفر"
                                selectedUnit == PurchaseUnit.CARTON && packParsed <= 0 ->
                                    errorMessage = "أدخل عدد الحبات داخل الكرتون"
                                unitPriceParsed <= 0.0 -> errorMessage = "أدخل سعر الشراء"
                                retailPriceParsed <= 0.0 -> errorMessage = "أدخل سعر البيع"
                                selectedCategory.trim().isEmpty() -> errorMessage = "اختر قسمًا للمنتج"
                                else -> {
                                    onSave(
                                        PurchaseInvoiceLineDraft(
                                            id = initialDraft?.id ?: java.util.UUID.randomUUID().toString(),
                                            name = name.trim(),
                                            quantity = qtyParsed,
                                            purchaseUnit = selectedUnit,
                                            unitsPerPack = packParsed,
                                            purchaseUnitPrice = unitPriceParsed,
                                            lineTotal = if (lineTotalParsed > 0.0) lineTotalParsed else computedLineTotal,
                                            retailPrice = retailPriceParsed,
                                            category = selectedCategory.trim(),
                                            barcode = barcode.trim(),
                                            isUncertain = initialDraft?.isUncertain ?: false,
                                            uncertainReason = initialDraft?.uncertainReason.orEmpty(),
                                            confirmedByManager = if (initialDraft?.isUncertain == true) true else confirmedByManager,
                                            isFromOcr = initialDraft?.isFromOcr ?: false
                                        )
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BrandBlue,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("editor_line_save_button")
                    ) {
                        Text(if (isNew) "إضافة للفاتورة" else "حفظ التعديل", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showNewCategoryDialog) {
        AlertDialog(
            onDismissRequest = { showNewCategoryDialog = false },
            title = { Text("إضافة قسم جديد", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newCategoryInput,
                        onValueChange = {
                            newCategoryInput = it
                            newCategoryError = null
                        },
                        label = { Text("اسم القسم") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (newCategoryError != null) {
                        Text(
                            text = newCategoryError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = InvoiceMismatchRedInk
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = newCategoryInput.trim()
                        if (trimmed.isEmpty()) {
                            newCategoryError = "أدخل اسم القسم"
                        } else {
                            onAddShopCategory(trimmed) { result ->
                                result.onSuccess { created ->
                                    selectedCategory = created
                                    showNewCategoryDialog = false
                                }.onFailure { err ->
                                    newCategoryError = err.message ?: "تعذر إضافة القسم"
                                }
                            }
                        }
                    }
                ) {
                    Text("إضافة")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewCategoryDialog = false }) {
                    Text("إلغاء")
                }
            }
        )
    }
}

@Composable
fun PurchaseInvoiceHistoryCard(
    record: PurchaseInvoiceRecord,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val previewController = LocalProductImagePreview.current
    val thumbBitmap = rememberDecodedBase64Bitmap(record.resolvedImageBase64)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("invoice_history_card_${record.id}"),
        shape = RoundedCornerShape(16.dp),
        color = BrandSurface,
        border = BorderStroke(1.dp, BrandOutline),
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(BrandBlueTint)
                    .then(
                        if (record.resolvedImageBase64 != null) {
                            Modifier.clickable {
                                previewController?.openIfValid(
                                    imageSource = record.resolvedImageBase64,
                                    productName = record.supplierName.ifBlank { "فاتورة شراء" }
                                )
                            }
                        } else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (thumbBitmap != null) {
                    Image(
                        bitmap = thumbBitmap,
                        contentDescription = "صورة الفاتورة",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.ReceiptLong,
                        contentDescription = "فاتورة شراء",
                        tint = BrandBlue,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = record.supplierName.ifBlank { "فاتورة شراء" },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = BrandNavy,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${FormatUtils.formatDate(record.invoiceDateMillis)} • ${record.itemsCount} صنف (+${record.totalUnitsAdded} حبة)",
                    style = MaterialTheme.typography.bodySmall,
                    color = BrandMutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = FormatUtils.formatCurrency(record.computedTotal),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = BrandBlue
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (record.totalsMatched) InvoiceMatchGreenBg else InvoiceMismatchRedBg
                    ) {
                        Text(
                            text = if (record.totalsMatched) "مطابق" else "فرق مؤكد",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (record.totalsMatched) InvoiceMatchGreenInk else InvoiceMismatchRedInk,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = BrandOrangeTint
                    ) {
                        Text(
                            text = record.entryModeEnum.arabicLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = BrandNavy,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier.testTag("invoice_history_delete_${record.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "حذف الفاتورة",
                    tint = InvoiceMismatchRedInk
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurchaseInvoiceDetailSheet(
    record: PurchaseInvoiceRecord,
    onDismiss: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val previewController = LocalProductImagePreview.current
    val invoiceBitmap = rememberDecodedBase64Bitmap(record.resolvedImageBase64)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BrandSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.supplierName.ifBlank { "فاتورة شراء" },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = BrandNavy
                    )
                    Text(
                        text = "${FormatUtils.formatDate(record.invoiceDateMillis)} • ${record.entryModeEnum.arabicLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandMutedText
                    )
                }
                IconButton(onClick = onDeleteClick) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "حذف الفاتورة",
                        tint = InvoiceMismatchRedInk
                    )
                }
            }

            if (invoiceBitmap != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, BrandOutline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clickable {
                            previewController?.openIfValid(
                                imageSource = record.resolvedImageBase64,
                                productName = record.supplierName.ifBlank { "صورة الفاتورة" }
                            )
                        }
                ) {
                    Image(
                        bitmap = invoiceBitmap,
                        contentDescription = "صورة فاتورة الشراء",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(
                    text = "اضغط على صورة الفاتورة لتكبيرها ومعاينتها بالكامل.",
                    style = MaterialTheme.typography.labelSmall,
                    color = BrandMutedText
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InvoiceMetricChip(
                    label = "إجمالي الأصناف",
                    value = FormatUtils.formatCurrency(record.computedTotal),
                    valueColor = BrandNavy,
                    modifier = Modifier.weight(1f)
                )
                InvoiceMetricChip(
                    label = "إجمالي الفاتورة",
                    value = FormatUtils.formatCurrency(record.declaredTotal),
                    valueColor = if (record.totalsMatched) InvoiceMatchGreenInk else InvoiceMismatchRedInk,
                    modifier = Modifier.weight(1f)
                )
                InvoiceMetricChip(
                    label = "الحبات المضافة",
                    value = "+${record.totalUnitsAdded}",
                    valueColor = BrandBlue,
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = BrandOutline)

            Text(
                text = "أصناف الفاتورة (${record.items.size})",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = BrandNavy
            )

            record.items.forEachIndexed { idx, line ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BrandBlueTint.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, BrandOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}. ${line.name}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = BrandNavy,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (line.matchedExisting) "تحديث موجود" else "منتج جديد",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (line.matchedExisting) BrandBlue else InvoiceMatchGreenInk
                            )
                        }
                        Text(
                            text = "${line.quantity} ${line.purchaseUnitLabel} ← +${line.addedUnits} حبة • جملة الحبة: ${FormatUtils.formatCurrency(line.wholesaleUnitCost)} • البيع: ${FormatUtils.formatCurrency(line.retailPrice)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = BrandNavy
                        )
                        if (line.barcode.isNotBlank()) {
                            Text(
                                text = "القسم: ${line.category} • الباركود: ${line.barcode}",
                                style = MaterialTheme.typography.labelSmall,
                                color = BrandMutedText
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text("إغلاق", fontWeight = FontWeight.Bold)
            }
        }
    }
}
