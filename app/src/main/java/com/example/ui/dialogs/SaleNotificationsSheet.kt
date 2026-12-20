package com.example.ui.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SaleNotificationItem
import com.example.ui.components.CategoryBadge
import com.example.ui.components.ProductThumbnail
import com.example.ui.theme.AlertError
import com.example.ui.theme.BrandBackground
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandBlueTint
import com.example.ui.theme.BrandMutedText
import com.example.ui.theme.BrandNavy
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.BrandOrangeTint
import com.example.ui.theme.BrandSurface
import com.example.ui.theme.InvoiceMismatchRedBg
import com.example.ui.theme.InvoiceMismatchRedBorder
import com.example.ui.theme.InvoiceMismatchRedInk
import com.example.ui.theme.SoftBorder
import com.example.ui.util.FormatUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaleNotificationsSheet(
    notifications: List<SaleNotificationItem>,
    highlightedUnreadKeys: Set<String>,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedNotification by remember { mutableStateOf<SaleNotificationItem?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BrandSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("sale_notifications_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp)
                .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Sheet Header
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
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BrandOrangeTint,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsNone,
                                contentDescription = null,
                                tint = BrandOrange,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "إشعارات المبيعات",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = BrandNavy,
                            maxLines = 1
                        )
                        Text(
                            text = "${notifications.size} إشعار • تحديث لحظي",
                            style = MaterialTheme.typography.labelSmall,
                            color = BrandMutedText,
                            maxLines = 1
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (notifications.isNotEmpty()) {
                        TextButton(
                            onClick = onClearAll,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("clear_all_notifications_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = null,
                                tint = AlertError,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "مسح الكل",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = AlertError,
                                maxLines = 1
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_notifications_sheet_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "إغلاق",
                            tint = BrandNavy
                        )
                    }
                }
            }

            HorizontalDivider(color = SoftBorder)

            if (notifications.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.NotificationsNone,
                        contentDescription = null,
                        tint = BrandBlue.copy(alpha = 0.55f),
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = "لا توجد إشعارات مبيعات حاليًا",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = BrandNavy,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "ستظهر هنا كل عملية بيع جديدة من أي جهاز فور حدوثها.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandMutedText,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .testTag("sale_notifications_list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(
                        items = notifications,
                        key = { it.key }
                    ) { item ->
                        SaleNotificationCard(
                            item = item,
                            isJustReadUnread = item.key in highlightedUnreadKeys,
                            onClick = { selectedNotification = item }
                        )
                    }
                }
            }
        }
    }

    selectedNotification?.let { detail ->
        SaleNotificationDetailsDialog(
            item = detail,
            onDismiss = { selectedNotification = null }
        )
    }
}

@Composable
private fun SaleNotificationCard(
    item: SaleNotificationItem,
    isJustReadUnread: Boolean,
    onClick: () -> Unit
) {
    val isProfitNeg = item.totalProfit < 0.0
    val cardBg = when {
        item.isReturn && !item.isVoidedReturn -> InvoiceMismatchRedBg.copy(alpha = if (isJustReadUnread) 0.95f else 0.7f)
        isJustReadUnread -> BrandOrangeTint.copy(alpha = 0.55f)
        else -> BrandBackground
    }
    val cardBorder = when {
        item.isReturn && !item.isVoidedReturn -> InvoiceMismatchRedBorder.copy(alpha = 0.7f)
        isJustReadUnread -> BrandOrange.copy(alpha = 0.45f)
        else -> SoftBorder
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(if (item.isReturn) "return_notification_item_${item.returnNumber}" else "sale_notification_item_${item.saleId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box {
                ProductThumbnail(
                    imageUrl = item.imageSource,
                    category = item.category,
                    productName = item.productName,
                    size = 48.dp,
                    imageVersion = item.imageVersion,
                    previewRetailPrice = item.unitRetailPrice,
                    previewStockQuantity = item.remainingStock,
                    enableImagePreview = true
                )
                if (isJustReadUnread) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .align(Alignment.TopEnd)
                            .clip(CircleShape)
                            .background(AlertError)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Line 1: Product name + Time
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.productName,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp
                        ),
                        color = BrandNavy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = FormatUtils.formatDateTime(item.soldAt),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = BrandMutedText,
                        maxLines = 1
                    )
                }

                // Line 2: Cashier + Quantity
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = null,
                            tint = BrandBlue,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = item.cashierName,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = BrandNavy,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (item.isReturn) InvoiceMismatchRedBg else BrandBlueTint
                    ) {
                        Text(
                            text = if (item.isReturn) {
                                if (item.isVoidedReturn) "مرتجع ملغي" else item.returnMethodLabel.ifBlank { "مرتجع" }
                            } else {
                                "الكمية: ${item.quantitySold}"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = if (item.isReturn) InvoiceMismatchRedInk else BrandBlue,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            maxLines = 1
                        )
                    }
                }

                // Line 3: Unit Price/Reason, Total, Profit
                if (item.isReturn) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = buildString {
                                if (item.returnNumber.isNotBlank()) append(item.returnNumber)
                                if (item.returnReasonLabel.isNotBlank()) {
                                    if (isNotEmpty()) append(" • ")
                                    append(item.returnReasonLabel)
                                }
                                if (item.customerName.isNotBlank()) {
                                    if (isNotEmpty()) append(" • ")
                                    append(item.customerName)
                                }
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = BrandMutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "-${FormatUtils.formatCurrency(item.totalAmount)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = InvoiceMismatchRedInk,
                            maxLines = 1
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "السعر: ${FormatUtils.formatNumber(item.unitRetailPrice)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = BrandMutedText,
                            maxLines = 1
                        )
                        Text(
                            text = "الإجمالي: ${FormatUtils.formatCurrency(item.totalAmount)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = BrandOrange,
                            maxLines = 1
                        )
                        Text(
                            text = "الربح: ${FormatUtils.formatNumber(item.totalProfit)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = if (isProfitNeg) AlertError else BrandBlue,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SaleNotificationDetailsDialog(
    item: SaleNotificationItem,
    onDismiss: () -> Unit
) {
    val isProfitNeg = item.totalProfit < 0.0
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BrandSurface,
        title = {
            Text(
                text = if (item.isReturn) {
                    if (item.isVoidedReturn) "تفاصيل مرتجع (ملغي)" else "تفاصيل عملية المرتجع"
                } else {
                    "تفاصيل عملية البيع"
                },
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = if (item.isReturn) InvoiceMismatchRedInk else BrandNavy
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ProductThumbnail(
                        imageUrl = item.imageSource,
                        category = item.category,
                        productName = item.productName,
                        size = 64.dp,
                        imageVersion = item.imageVersion,
                        previewRetailPrice = item.unitRetailPrice,
                        previewStockQuantity = item.remainingStock,
                        enableImagePreview = true
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = item.productName,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = BrandNavy,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        CategoryBadge(categoryLabel = item.categoryLabel)
                    }
                }

                HorizontalDivider(color = SoftBorder)

                if (item.isReturn) {
                    if (item.returnNumber.isNotBlank()) {
                        DetailInfoRow(label = "رقم المرتجع", value = item.returnNumber, valueColor = InvoiceMismatchRedInk)
                    }
                    DetailInfoRow(label = "المنفذ", value = item.cashierName, valueColor = BrandNavy, leadingIcon = Icons.Filled.Person)
                    if (item.customerName.isNotBlank()) {
                        DetailInfoRow(label = "العميل", value = item.customerName, valueColor = BrandNavy)
                    }
                    DetailInfoRow(label = "الوقت والتاريخ", value = FormatUtils.formatDateTime(item.soldAt), valueColor = BrandMutedText, leadingIcon = Icons.Filled.Schedule)
                    DetailInfoRow(label = "طريقة الرد", value = item.returnMethodLabel.ifBlank { "—" }, valueColor = BrandOrange)
                    DetailInfoRow(label = "السبب", value = item.returnReasonLabel.ifBlank { "—" }, valueColor = BrandNavy)
                    DetailInfoRow(label = "الكمية المرتجعة", value = "${item.quantitySold}", valueColor = InvoiceMismatchRedInk)
                    DetailInfoRow(label = "مبلغ المرتجع", value = "-${FormatUtils.formatCurrency(item.totalAmount)}", valueColor = InvoiceMismatchRedInk)
                    DetailInfoRow(label = "الأثر على الربح", value = FormatUtils.formatCurrency(item.totalProfit), valueColor = InvoiceMismatchRedInk)
                } else {
                    DetailInfoRow(label = "الكاشير", value = item.cashierName, valueColor = BrandNavy, leadingIcon = Icons.Filled.Person)
                    DetailInfoRow(label = "الوقت والتاريخ", value = FormatUtils.formatDateTime(item.soldAt), valueColor = BrandMutedText, leadingIcon = Icons.Filled.Schedule)
                    DetailInfoRow(label = "الكمية المباعة", value = "${item.quantitySold}", valueColor = BrandOrange)
                    DetailInfoRow(label = "سعر البيع للحبة", value = FormatUtils.formatCurrency(item.unitRetailPrice), valueColor = BrandNavy)
                    DetailInfoRow(label = "الإجمالي", value = FormatUtils.formatCurrency(item.totalAmount), valueColor = BrandOrange)
                    DetailInfoRow(
                        label = "الربح",
                        value = FormatUtils.formatCurrency(item.totalProfit),
                        valueColor = if (isProfitNeg) AlertError else BrandBlue
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrandBlue,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("sale_notification_detail_close_button")
            ) {
                Text("حسنًا", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun DetailInfoRow(
    label: String,
    value: String,
    valueColor: Color,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = BrandBlue,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = BrandMutedText
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
