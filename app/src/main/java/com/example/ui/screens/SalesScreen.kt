package com.example.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ProductEntity
import com.example.data.model.CloudSyncStatus
import com.example.data.repository.InvoiceResult
import com.example.ui.StoreUiState
import com.example.ui.dialogs.BarcodeScannerDialog
import com.example.ui.theme.WarningAmber
import com.example.ui.util.FormatUtils

@Composable
fun SalesScreen(
    uiState: StoreUiState,
    lastInvoiceResult: InvoiceResult?,
    onDismissInvoiceBanner: () -> Unit,
    onAddToCart: (ProductEntity) -> Boolean,
    onDecrementCartItem: (Long) -> Unit,
    onRemoveFromCart: (Long) -> Unit,
    onToggleCartPackMode: (productId: Long, toPack: Boolean) -> Unit,
    onScanBarcode: (String) -> Boolean,
    onDiscountChange: (Double) -> Unit,
    onClearCart: () -> Unit,
    onSubmitInvoice: (
        customerName: String,
        recordAsDebt: Boolean,
        dueDateMillis: Long?,
        notes: String
    ) -> Unit,
    onDeleteInvoice: (Long) -> Unit,
    canDeleteRecords: Boolean = true
) {
    val view = LocalView.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(CashierFilterCategory.ALL) }
    var lowStockOnly by remember { mutableStateOf(false) }
    var showInvoiceSheet by remember { mutableStateOf(false) }
    var showBarcodeScanner by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }

    val cartMap = remember(uiState.cartLines) {
        uiState.cartLines.associateBy { it.product.id }
    }

    val filteredProducts = remember(uiState.allProducts, searchQuery, selectedCategory, lowStockOnly) {
        val q = searchQuery.trim()
        uiState.allProducts.filter { product ->
            val matchesCat = selectedCategory.matches(product)
            val matchesLow = if (lowStockOnly) product.stockQuantity in 1..4 else true
            val matchesSearch = if (q.isEmpty()) true else {
                product.name.contains(q, ignoreCase = true) ||
                    product.barcode.contains(q, ignoreCase = true)
            }
            matchesCat && matchesLow && matchesSearch
        }
    }

    val triggerLightHaptic = {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Cashier Top Header (Matches Mockup: Emerald Bag Icon + "الكاشير" + "متجر المصنعة" + Sync + Quick Actions)
            CashierTopHeader(
                syncStatus = uiState.syncStatus,
                lowStockCount = uiState.lowStockProducts.size,
                lowStockOnly = lowStockOnly,
                invoicesCount = uiState.invoicesCount,
                onToggleLowStockFilter = { lowStockOnly = !lowStockOnly },
                onOpenHistory = { showHistoryDialog = true }
            )

            // 2. Quick Search + Barcode Scanner Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "بحث سريع عن منتج...",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "مسح البحث",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cashier_search_input")
                )

                Surface(
                    onClick = { showBarcodeScanner = true },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("cashier_barcode_scan_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.QrCodeScanner,
                            contentDescription = "مسح باركود بالكاميرا",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(25.dp)
                        )
                    }
                }
            }

            // 3. Quick Category Filter Chips (Exact Order)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(CashierFilterCategory.entries) { filter ->
                    val isSelected = selectedCategory == filter
                    Surface(
                        onClick = {
                            selectedCategory = filter
                            lowStockOnly = false
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = if (isSelected) {
                            null
                        } else {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                        },
                        shadowElevation = if (isSelected) 2.dp else 0.dp,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("cashier_filter_${filter.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (filter == CashierFilterCategory.ALL) {
                                Icon(
                                    imageVector = Icons.Filled.GridView,
                                    contentDescription = null,
                                    tint = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                ),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Optional Last Invoice Success Banner
            AnimatedVisibility(visible = lastInvoiceResult != null) {
                lastInvoiceResult?.let { inv ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "تمت الفاتورة ${inv.invoiceNumber} • ${FormatUtils.formatCurrency(inv.totalAmount)}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = onDismissInvoiceBanner) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "إغلاق الإشعار",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 4. 2-Column Product Cards Grid (Adaptive 3-4 columns on tablets)
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val columns = when {
                    maxWidth >= 900.dp -> 4
                    maxWidth >= 600.dp -> 3
                    else -> 2
                }

                if (filteredProducts.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ShoppingBag,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = if (uiState.allProducts.isEmpty()) {
                                    "لا توجد منتجات في المخزون بعد"
                                } else {
                                    "لا توجد أصناف مطابقة للبحث أو التصنيف"
                                },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            if (selectedCategory != CashierFilterCategory.ALL || searchQuery.isNotBlank() || lowStockOnly) {
                                Button(
                                    onClick = {
                                        selectedCategory = CashierFilterCategory.ALL
                                        searchQuery = ""
                                        lowStockOnly = false
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("عرض جميع المنتجات")
                                }
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        contentPadding = PaddingValues(
                            start = 14.dp,
                            end = 14.dp,
                            top = 6.dp,
                            bottom = 16.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("cashier_products_grid")
                    ) {
                        items(filteredProducts, key = { it.id }) { product ->
                            CashierProductCard(
                                product = product,
                                cartLine = cartMap[product.id],
                                onAddClick = {
                                    if (onAddToCart(product)) {
                                        triggerLightHaptic()
                                    }
                                },
                                onDecrementClick = {
                                    onDecrementCartItem(product.id)
                                }
                            )
                        }
                    }
                }
            }

            // 5. Fixed Sticky Bottom Invoice Bar (Always Visible, Matches Mockup)
            CashierStickyInvoiceBar(
                itemsCount = uiState.cartTotalUnits,
                totalAmount = uiState.cartTotalAmount,
                onOpenDetails = { showInvoiceSheet = true }
            )
        }
    }

    // Invoice Details & Checkout Sheet
    if (showInvoiceSheet) {
        CashierInvoiceBottomSheet(
            uiState = uiState,
            onDismiss = { showInvoiceSheet = false },
            onAddToCart = { product ->
                if (onAddToCart(product)) {
                    triggerLightHaptic()
                }
            },
            onDecrementCartItem = onDecrementCartItem,
            onRemoveFromCart = onRemoveFromCart,
            onTogglePackMode = onToggleCartPackMode,
            onDiscountChange = onDiscountChange,
            onClearCartConfirmed = onClearCart,
            onSubmitInvoice = onSubmitInvoice
        )
    }

    // CameraX + ML Kit Barcode Scanner Dialog
    if (showBarcodeScanner) {
        BarcodeScannerDialog(
            onDismiss = { showBarcodeScanner = false },
            onBarcodeScanned = { scannedCode ->
                showBarcodeScanner = false
                if (onScanBarcode(scannedCode)) {
                    triggerLightHaptic()
                }
            }
        )
    }

    // Past Invoices History Dialog
    if (showHistoryDialog) {
        CashierInvoiceHistoryDialog(
            invoices = uiState.invoices,
            canDeleteRecords = canDeleteRecords,
            onDismiss = { showHistoryDialog = false },
            onDeleteInvoice = onDeleteInvoice
        )
    }
}

@Composable
private fun CashierTopHeader(
    syncStatus: CloudSyncStatus,
    lowStockCount: Int,
    lowStockOnly: Boolean,
    invoicesCount: Int,
    onToggleLowStockFilter: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val syncIcon = when (syncStatus) {
        CloudSyncStatus.SYNCED -> Icons.Filled.CloudDone
        CloudSyncStatus.SYNCING -> Icons.Filled.CloudSync
        CloudSyncStatus.OFFLINE, CloudSyncStatus.ERROR -> Icons.Filled.CloudOff
    }
    val syncTint = when (syncStatus) {
        CloudSyncStatus.SYNCED -> MaterialTheme.colorScheme.primary
        CloudSyncStatus.SYNCING -> WarningAmber
        CloudSyncStatus.OFFLINE, CloudSyncStatus.ERROR -> MaterialTheme.colorScheme.error
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Brand + Cashier Title
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary,
                shadowElevation = 3.dp,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.ShoppingBag,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Column {
                Text(
                    text = "الكاشير",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "متجر المصنعة",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    val syncDescription = when (syncStatus) {
                        CloudSyncStatus.SYNCED -> "متصل ومتزامن سحابياً"
                        CloudSyncStatus.SYNCING -> "جارٍ المزامنة السحابية"
                        CloudSyncStatus.OFFLINE -> "غير متصل بالإنترنت"
                        CloudSyncStatus.ERROR -> "خطأ في المزامنة السحابية"
                    }
                    Icon(
                        imageVector = syncIcon,
                        contentDescription = syncDescription,
                        tint = syncTint,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Right/End Action Circles: Invoice History + Low Stock Filter Bell
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                shadowElevation = 1.dp
            ) {
                IconButton(
                    onClick = onOpenHistory,
                    modifier = Modifier.testTag("cashier_history_button")
                ) {
                    Box {
                        Icon(
                            imageVector = Icons.Filled.ReceiptLong,
                            contentDescription = "سجل الفواتير ($invoicesCount)",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = if (lowStockOnly) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surface
                },
                border = BorderStroke(
                    1.dp,
                    if (lowStockOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                ),
                shadowElevation = 1.dp
            ) {
                IconButton(
                    onClick = onToggleLowStockFilter,
                    modifier = Modifier.testTag("cashier_low_stock_bell")
                ) {
                    Box {
                        Icon(
                            imageVector = Icons.Filled.NotificationsNone,
                            contentDescription = "تنبيهات الأصناف القريبة من النفاد",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                        if (lowStockCount > 0) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .align(Alignment.TopEnd)
                                    .clip(CircleShape)
                                    .background(WarningAmber)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CashierStickyInvoiceBar(
    itemsCount: Int,
    totalAmount: Double,
    onOpenDetails: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        shadowElevation = 10.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenDetails)
            .testTag("cart_summary_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Right (RTL start): Items count + Receipt icon
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(horizontalAlignment = Alignment.Start) {
                    Text(
                        text = "عدد الأصناف",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Text(
                        text = "$itemsCount",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.ReceiptLong,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            VerticalDivider(
                modifier = Modifier.height(34.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
            )

            // Center: Total Amount
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                Text(
                    text = "الإجمالي",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = "${FormatUtils.formatNumber(totalAmount)} ر.ي",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Left (RTL end): Complete Sale Button
            Button(
                onClick = onOpenDetails,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("complete_sale_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircleOutline,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "إتمام البيع",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
            }
        }
    }
}
