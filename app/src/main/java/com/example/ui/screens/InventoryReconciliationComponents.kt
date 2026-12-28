package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.InventoryReconciliationRecord
import com.example.data.model.ReconciliationLineItem
import com.example.data.model.ReconciliationSummary
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandBlueTint
import com.example.ui.theme.BrandMutedText
import com.example.ui.theme.BrandNavy
import com.example.ui.theme.BrandOrangeTint
import com.example.ui.theme.BrandOutline
import com.example.ui.theme.BrandSurface
import com.example.ui.theme.InvoiceMatchGreenBg
import com.example.ui.theme.InvoiceMatchGreenBorder
import com.example.ui.theme.InvoiceMatchGreenInk
import com.example.ui.theme.InvoiceMismatchRedBg
import com.example.ui.theme.InvoiceMismatchRedBorder
import com.example.ui.theme.InvoiceMismatchRedInk
import com.example.ui.util.FormatUtils
import kotlin.math.abs

/**
 * Strictly inventory-only summary grid (no cash, no debts, no sales, no expenses).
 */
@Composable
fun ReconciliationSummaryGrid(
    summary: ReconciliationSummary,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReconciliationMetricCard(
                label = "عدد الأصناف",
                value = "${summary.totalProductsCount}",
                subValue = "تم عد: ${summary.countedProductsCount}",
                accent = BrandNavy,
                bgColor = BrandSurface,
                borderColor = BrandOutline,
                modifier = Modifier.weight(1f)
            )
            ReconciliationMetricCard(
                label = "قيمة المخزون بالتكلفة",
                value = FormatUtils.formatCurrency(summary.totalInventoryCostValue),
                subValue = "بناءً على سعر التكلفة",
                accent = BrandBlue,
                bgColor = BrandBlueTint.copy(alpha = 0.5f),
                borderColor = BrandOutline,
                modifier = Modifier.weight(1.3f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReconciliationMetricCard(
                label = "الأصناف الناقصة",
                value = "${summary.shortageCount} صنف",
                subValue = FormatUtils.formatCurrency(summary.shortageValue),
                accent = InvoiceMismatchRedInk,
                bgColor = InvoiceMismatchRedBg,
                borderColor = InvoiceMismatchRedBorder.copy(alpha = 0.55f),
                modifier = Modifier.weight(1f)
            )
            ReconciliationMetricCard(
                label = "الأصناف الزائدة",
                value = "${summary.surplusCount} صنف",
                subValue = "+${FormatUtils.formatCurrency(abs(summary.surplusValue))}",
                accent = InvoiceMatchGreenInk,
                bgColor = InvoiceMatchGreenBg,
                borderColor = InvoiceMatchGreenBorder.copy(alpha = 0.55f),
                modifier = Modifier.weight(1f)
            )
            ReconciliationMetricCard(
                label = "المطابقة",
                value = "${summary.matchedCount}",
                subValue = if (summary.uncountedProductsCount > 0) "متبقي: ${summary.uncountedProductsCount}" else "مكتمل",
                accent = BrandNavy,
                bgColor = BrandSurface,
                borderColor = BrandOutline,
                modifier = Modifier.weight(0.85f)
            )
        }
    }
}

@Composable
private fun ReconciliationMetricCard(
    label: String,
    value: String,
    subValue: String,
    accent: Color,
    bgColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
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
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subValue,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = accent.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ReconciliationProductRowCard(
    item: ReconciliationLineItem,
    actualText: String,
    readOnly: Boolean,
    onActualChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val diff = item.difference
    val (diffText, diffValText, diffColor, rowBorder) = when {
        diff == null -> Quadruple("—", "—", BrandMutedText, BrandOutline)
        diff < 0 -> Quadruple(
            "$diff",
            FormatUtils.formatCurrency(item.differenceValue),
            InvoiceMismatchRedInk,
            InvoiceMismatchRedBorder.copy(alpha = 0.7f)
        )
        diff > 0 -> Quadruple(
            "+$diff",
            "+${FormatUtils.formatCurrency(abs(item.differenceValue))}",
            InvoiceMatchGreenInk,
            InvoiceMatchGreenBorder.copy(alpha = 0.7f)
        )
        else -> Quadruple("0", FormatUtils.formatCurrency(0.0), BrandBlue, BrandOutline)
    }

    val rowBg = when {
        diff != null && diff < 0 -> InvoiceMismatchRedBg.copy(alpha = 0.45f)
        diff != null && diff > 0 -> InvoiceMatchGreenBg.copy(alpha = 0.45f)
        else -> BrandSurface
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("reconciliation_row_${item.productId}"),
        shape = RoundedCornerShape(14.dp),
        color = rowBg,
        border = BorderStroke(if (item.hasDifference) 1.5.dp else 1.dp, rowBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Product Name, Barcode, Category
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.productName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = BrandNavy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = BrandBlueTint
                        ) {
                            Text(
                                text = item.categoryLabel.ifBlank { "بدون قسم" },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = BrandNavy,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                maxLines = 1
                            )
                        }
                        if (item.barcode.isNotBlank()) {
                            Text(
                                text = item.barcode,
                                style = MaterialTheme.typography.labelSmall,
                                color = BrandMutedText,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Cost badge
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "سعر التكلفة",
                        style = MaterialTheme.typography.labelSmall,
                        color = BrandMutedText
                    )
                    Text(
                        text = FormatUtils.formatCurrency(item.unitCost),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = BrandNavy
                    )
                }
            }

            // Quantities + Diff + Diff Value
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // System qty
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, BrandOutline),
                    modifier = Modifier.weight(0.85f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("النظام", style = MaterialTheme.typography.labelSmall, color = BrandMutedText)
                        Text(
                            text = "${item.systemQuantity}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = BrandNavy
                        )
                    }
                }

                // Actual qty (editable when not read-only)
                if (readOnly) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, BrandOutline),
                        modifier = Modifier.weight(0.95f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("الفعلي", style = MaterialTheme.typography.labelSmall, color = BrandMutedText)
                            Text(
                                text = item.actualQuantity?.toString() ?: "—",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = BrandBlue
                            )
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = actualText,
                        onValueChange = { raw ->
                            onActualChange(raw.filter { it.isDigit() })
                        },
                        label = { Text("الفعلي", maxLines = 1) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White,
                            focusedBorderColor = BrandBlue,
                            unfocusedBorderColor = BrandOutline
                        ),
                        modifier = Modifier
                            .weight(1.05f)
                            .testTag("reconciliation_actual_input_${item.productId}")
                    )
                }

                // Diff
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, rowBorder),
                    modifier = Modifier.weight(0.75f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("الفرق", style = MaterialTheme.typography.labelSmall, color = BrandMutedText)
                        Text(
                            text = diffText,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = diffColor,
                            maxLines = 1
                        )
                    }
                }

                // Diff Value
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, rowBorder),
                    modifier = Modifier.weight(1.1f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("قيمة الفرق", style = MaterialTheme.typography.labelSmall, color = BrandMutedText)
                        Text(
                            text = diffValText,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = diffColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
fun ReconciliationExportRow(
    onExportPdf: () -> Unit,
    onExportExcel: () -> Unit,
    onShareWhatsApp: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = onExportPdf,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, BrandBlue),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("reconciliation_export_pdf")
        ) {
            Icon(Icons.Filled.PictureAsPdf, contentDescription = "PDF", tint = BrandBlue, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("PDF", color = BrandBlue, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        OutlinedButton(
            onClick = onExportExcel,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, InvoiceMatchGreenBorder),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("reconciliation_export_excel")
        ) {
            Icon(Icons.Filled.TableView, contentDescription = "Excel", tint = InvoiceMatchGreenInk, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Excel", color = InvoiceMatchGreenInk, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        OutlinedButton(
            onClick = onShareWhatsApp,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, InvoiceMatchGreenBorder),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("reconciliation_share_whatsapp")
        ) {
            Icon(Icons.Filled.Share, contentDescription = "واتساب", tint = InvoiceMatchGreenInk, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("واتساب", color = InvoiceMatchGreenInk, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
fun ReconciliationHistoryCard(
    record: InventoryReconciliationRecord,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("reconciliation_history_card_${record.id}"),
        shape = RoundedCornerShape(16.dp),
        color = BrandSurface,
        border = BorderStroke(1.dp, BrandOutline),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(BrandBlueTint, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (record.isApproved) Icons.Filled.CheckCircle else Icons.Filled.History,
                            contentDescription = null,
                            tint = if (record.isApproved) InvoiceMatchGreenInk else BrandBlue,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "${record.periodTypeEnum.arabicTitle} - ${record.periodLabel}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = BrandNavy
                        )
                        Text(
                            text = if (record.isApproved) {
                                "اعتمده: ${record.approvedByName} • ${FormatUtils.formatDateTime(record.approvedAtMillis)}"
                            } else {
                                "مسودة محفوظة • ${FormatUtils.formatDateTime(record.updatedAtMillis)}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = BrandMutedText
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (record.isApproved) InvoiceMatchGreenBg else BrandOrangeTint
                ) {
                    Text(
                        text = if (record.isApproved) "معتمد" else "مسودة",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (record.isApproved) InvoiceMatchGreenInk else BrandNavy,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "الأصناف: ${record.summary.totalProductsCount}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = BrandNavy
                )
                Text(
                    text = "ناقص: ${record.summary.shortageCount} (${FormatUtils.formatCurrency(record.summary.shortageValue)})",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = InvoiceMismatchRedInk
                )
                Text(
                    text = "زائد: ${record.summary.surplusCount} (+${FormatUtils.formatCurrency(abs(record.summary.surplusValue))})",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = InvoiceMatchGreenInk
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReconciliationReadOnlyDetailSheet(
    record: InventoryReconciliationRecord,
    onExportPdf: () -> Unit,
    onExportExcel: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
                        text = "${record.periodTypeEnum.arabicTitle} - ${record.periodLabel}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = BrandNavy
                    )
                    Text(
                        text = "للعرض فقط • اعتمده: ${record.approvedByName.ifBlank { record.createdByName }} • ${FormatUtils.formatDateTime(if (record.approvedAtMillis > 0) record.approvedAtMillis else record.updatedAtMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandMutedText
                    )
                }
                Icon(
                    imageVector = Icons.Filled.Description,
                    contentDescription = null,
                    tint = BrandBlue
                )
            }

            ReconciliationSummaryGrid(summary = record.summary)

            ReconciliationExportRow(
                onExportPdf = onExportPdf,
                onExportExcel = onExportExcel,
                onShareWhatsApp = onShareWhatsApp
            )

            HorizontalDivider(color = BrandOutline)

            Text(
                text = "تفاصيل الأصناف (${record.items.size})",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = BrandNavy
            )

            record.items.forEach { item ->
                ReconciliationProductRowCard(
                    item = item,
                    actualText = item.actualQuantity?.toString().orEmpty(),
                    readOnly = true,
                    onActualChange = {}
                )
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
