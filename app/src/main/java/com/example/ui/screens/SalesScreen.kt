package com.example.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CreditScore
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.data.local.InvoiceWithItems
import com.example.data.local.ProductEntity
import com.example.data.model.CloudSyncStatus
import com.example.data.repository.InvoiceResult
import com.example.ui.StoreUiState
import com.example.ui.dialogs.BarcodeScannerDialog
import com.example.ui.theme.AlertError
import com.example.ui.theme.BrandBackground
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandBlueTint
import com.example.ui.components.ProductThumbnail
import com.example.ui.components.SaveFeedbackBanner
import com.example.ui.components.SaveFeedbackData
import com.example.ui.theme.BrandMutedText
import com.example.ui.theme.BrandNavy
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.BrandOrangeTint
import com.example.ui.theme.BrandOutline
import com.example.ui.theme.BrandSurface
import com.example.ui.theme.InvoiceMismatchRedBg
import com.example.ui.theme.InvoiceMismatchRedBorder
import com.example.ui.theme.InvoiceMismatchRedInk
import com.example.ui.util.FormatUtils

@Composable
fun SalesScreen(
    uiState: StoreUiState,
    shopName: String = "متجر المصنعة",
    cashierName: String = "الكاشير",
    lastInvoiceResult: InvoiceResult?,
    onDismissInvoiceBanner: () -> Unit,
    onAddToCart: (ProductEntity) -> Boolean,
    onDecrementCartItem: (Long) -> Unit,
    onRemoveFromCart: (Long) -> Unit,
    onToggleCartPackMode: (productId: Long, toPack: Boolean) -> Unit,
    onSetCartItemPriceType: (productId: Long, priceType: String) -> Unit = { _, _ -> },
    onScanBarcode: (String) -> Boolean,
    onDiscountChange: (Double) -> Unit,
    onClearCart: () -> Unit,
    onCancelOrder: () -> Unit = onClearCart,
    onSubmitInvoice: (
        customerName: String,
        recordAsDebt: Boolean,
        dueDateMillis: Long?,
        notes: String
    ) -> Unit,
    onOpenReceipt: (InvoiceWithItems) -> Unit = {},
    onDeleteInvoice: (Long) -> Unit,
    canDeleteRecords: Boolean = true,
    onOpenSoldProductsClick: () -> Unit = {},
    onOpenReturnScreen: (InvoiceWithItems?) -> Unit = {},
    onDirectSellProduct: (ProductEntity, (Result<Unit>) -> Unit) -> Unit = { _, cb -> cb(Result.success(Unit)) },
    onDirectSellProductWithPayment: (
        product: ProductEntity,
        debtCustomerName: String?,
        debtCustomerPhone: String,
        cashPaidNow: Double,
        onResult: (Result<Unit>) -> Unit
    ) -> Unit = { p, _, _, _, cb -> onDirectSellProduct(p, cb) },
    onSubmitInvoiceWithPayment: (
        customerName: String,
        recordAsDebt: Boolean,
        dueDateMillis: Long?,
        notes: String,
        customerPhone: String,
        cashPaidNow: Double
    ) -> Unit = { c, d, due, notes, _, _ -> onSubmitInvoice(c, d, due, notes) }
) {
    val view = LocalView.current
    // Always start collapsed when SalesScreen opens; do NOT persist previous state.
    var isSalesCollapsed by remember { mutableStateOf(true) }
    val showCheckoutBar = uiState.cartTotalUnits > 0

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryName by remember { mutableStateOf<String?>(null) }
    var pendingDirectSellProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var directSellIsDebt by remember { mutableStateOf(false) }
    var directSellCustomerName by remember { mutableStateOf("") }
    var directSellCustomerPhone by remember { mutableStateOf("") }
    var directSellCashPaidText by remember { mutableStateOf("") }
    var directSellValidationError by remember { mutableStateOf<String?>(null) }
    var isDirectSelling by remember { mutableStateOf(false) }
    var directSellFeedback by remember { mutableStateOf<SaveFeedbackData?>(null) }
    var lowStockOnly by remember { mutableStateOf(false) }
    var showInvoiceSheet by remember { mutableStateOf(false) }
    var showBarcodeScanner by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var showCancelOrderConfirm by remember { mutableStateOf(false) }

    val cartMap = remember(uiState.cartLines) {
        uiState.cartLines.associateBy { it.product.id }
    }

    val sellableProducts = remember(uiState.allProducts) {
        uiState.allProducts.filter { it.isAvailableForSale }
    }

    // Single unified source of truth: show "الكل" (filter-only) + uiState.shopCategories
    val availableCategoryLabels = remember(uiState.shopCategories) {
        uiState.shopCategories
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals("الكل", ignoreCase = true) }
            .distinct()
    }

    val filteredProducts = remember(sellableProducts, searchQuery, selectedCategoryName, lowStockOnly) {
        val q = searchQuery.trim()
        sellableProducts.filter { product ->
            val matchesCat = selectedCategoryName == null ||
                product.categoryDisplayLabel.equals(selectedCategoryName, ignoreCase = true) ||
                product.category.equals(selectedCategoryName, ignoreCase = true)
            val matchesLow = if (lowStockOnly) product.stockQuantity in 1..4 else true
            val matchesSearch = if (q.isEmpty()) true else {
                product.name.contains(q, ignoreCase = true) ||
                    product.barcode.contains(q, ignoreCase = true) ||
                    product.categoryDisplayLabel.contains(q, ignoreCase = true)
            }
            matchesCat && matchesLow && matchesSearch
        }
    }

    val triggerLightHaptic = {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BrandBackground)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Collapsible Full Header (Shop Name, Today Profit/Sales, Search, Categories)
            AnimatedVisibility(
                visible = !isSalesCollapsed,
                enter = expandVertically(
                    animationSpec = tween(durationMillis = 280),
                    expandFrom = Alignment.Top
                ) + fadeIn(animationSpec = tween(durationMillis = 220)),
                exit = shrinkVertically(
                    animationSpec = tween(durationMillis = 240),
                    shrinkTowards = Alignment.Top
                ) + fadeOut(animationSpec = tween(durationMillis = 180))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // 1. Top Header (Navy Bag Icon + Shop Name + Cashier Name + Sync Status + Quick Actions)
                    CashierTopHeader(
                        shopName = shopName,
                        cashierName = cashierName,
                        syncStatus = uiState.syncStatus,
                        lowStockCount = uiState.lowStockProducts.size,
                        lowStockOnly = lowStockOnly,
                        invoicesCount = uiState.invoicesCount,
                        onToggleLowStockFilter = { lowStockOnly = !lowStockOnly },
                        onOpenHistory = { showHistoryDialog = true }
                    )

            // 1.5 Unified Shop-Wide Today's Profit & Sales Strip + "المباعة" Shortcut (Identical for Manager & ALL Cashiers)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onOpenSoldProductsClick,
                    shape = RoundedCornerShape(14.dp),
                    color = BrandBlueTint,
                    border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sales_today_profit_card")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                            contentDescription = "ربح اليوم",
                            tint = BrandBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "ربح اليوم: ${FormatUtils.formatCurrency(uiState.financialReport.todayProfit)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = BrandNavy,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    onClick = onOpenSoldProductsClick,
                    shape = RoundedCornerShape(14.dp),
                    color = BrandOrangeTint,
                    border = BorderStroke(1.dp, BrandOrange.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sales_today_revenue_card")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Payments,
                            contentDescription = "مبيعات اليوم",
                            tint = BrandOrange,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "مبيعات اليوم: ${FormatUtils.formatCurrency(uiState.financialReport.todayRevenue)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = BrandNavy,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    onClick = onOpenSoldProductsClick,
                    shape = RoundedCornerShape(14.dp),
                    color = BrandNavy,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("sales_open_sold_products_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                            contentDescription = "المباعة",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "المباعة",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    onClick = { onOpenReturnScreen(null) },
                    shape = RoundedCornerShape(14.dp),
                    color = InvoiceMismatchRedBg,
                    border = BorderStroke(1.dp, InvoiceMismatchRedBorder),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("sales_open_return_button_expanded")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.AssignmentReturn,
                            contentDescription = "مرتجع",
                            tint = InvoiceMismatchRedInk,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "مرتجع",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = InvoiceMismatchRedInk,
                            maxLines = 1
                        )
                    }
                }
            }

            // 2. Quick Search + Bold Orange Barcode Scanner Button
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
                            color = BrandMutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Surface(
                            shape = CircleShape,
                            color = BrandOrangeTint,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = null,
                                    tint = BrandNavy,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "مسح البحث",
                                    tint = BrandMutedText
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = BrandSurface,
                        unfocusedContainerColor = BrandSurface,
                        focusedBorderColor = BrandBlue,
                        unfocusedBorderColor = BrandOutline
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cashier_search_input")
                )

                Surface(
                    onClick = { showBarcodeScanner = true },
                    shape = RoundedCornerShape(16.dp),
                    color = BrandOrange,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .size(54.dp)
                        .testTag("cashier_barcode_scan_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.QrCodeScanner,
                            contentDescription = "مسح باركود بالكاميرا",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            // 3. Horizontal Real Shop Category Chips (Selected = Orange #FF7A00)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item(key = "cat_all") {
                    val isSelected = selectedCategoryName == null
                    Surface(
                        onClick = {
                            selectedCategoryName = null
                            lowStockOnly = false
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) BrandOrange else BrandSurface,
                        border = if (isSelected) null else BorderStroke(1.dp, BrandOutline),
                        shadowElevation = if (isSelected) 4.dp else 1.dp,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("cashier_filter_all")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.GridView,
                                contentDescription = null,
                                tint = if (isSelected) Color.White else BrandBlue,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = "الكل",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                ),
                                color = if (isSelected) Color.White else BrandNavy,
                                maxLines = 1
                            )
                        }
                    }
                }

                items(availableCategoryLabels, key = { it }) { catLabel ->
                    val isSelected = selectedCategoryName.equals(catLabel, ignoreCase = true)
                    val chipIcon = when (catLabel) {
                        "أدوات مكتبية" -> Icons.Filled.EditNote
                        "إلكترونيات" -> Icons.Filled.Devices
                        "ألعاب أطفال" -> Icons.Filled.ChildCare
                        else -> Icons.Filled.ShoppingBag
                    }
                    Surface(
                        onClick = {
                            selectedCategoryName = catLabel
                            lowStockOnly = false
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) BrandOrange else BrandSurface,
                        border = if (isSelected) null else BorderStroke(1.dp, BrandOutline),
                        shadowElevation = if (isSelected) 4.dp else 1.dp,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("cashier_filter_cat_$catLabel")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = chipIcon,
                                contentDescription = null,
                                tint = if (isSelected) Color.White else BrandBlue,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = catLabel,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                ),
                                color = if (isSelected) Color.White else BrandNavy,
                                maxLines = 1
                            )
                        }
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
                                tint = BrandBlue.copy(alpha = 0.65f),
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = if (uiState.allProducts.isEmpty()) {
                                    "لا توجد منتجات في المخزون بعد"
                                } else {
                                    "لا توجد أصناف مطابقة للبحث أو التصنيف"
                                },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = BrandNavy,
                                textAlign = TextAlign.Center
                            )
                            if (selectedCategoryName != null || searchQuery.isNotBlank() || lowStockOnly) {
                                Button(
                                    onClick = {
                                        selectedCategoryName = null
                                        searchQuery = ""
                                        lowStockOnly = false
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = BrandOrange,
                                        contentColor = Color.White
                                    ),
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
                            start = 10.dp,
                            end = 10.dp,
                            top = 6.dp,
                            bottom = 12.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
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
                                },
                                onDirectSellClick = {
                                    if (product.stockQuantity > 0) {
                                        directSellIsDebt = false
                                        directSellCustomerName = ""
                                        directSellCustomerPhone = ""
                                        directSellCashPaidText = ""
                                        directSellValidationError = null
                                        pendingDirectSellProduct = product
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // 5. Sticky Bottom Cart Bar (Hides when collapsed ONLY if cart is empty)
            AnimatedVisibility(
                visible = showCheckoutBar,
                enter = expandVertically(
                    animationSpec = tween(durationMillis = 280),
                    expandFrom = Alignment.Bottom
                ) + fadeIn(animationSpec = tween(durationMillis = 220)),
                exit = shrinkVertically(
                    animationSpec = tween(durationMillis = 240),
                    shrinkTowards = Alignment.Bottom
                ) + fadeOut(animationSpec = tween(durationMillis = 180))
            ) {
                CashierStickyInvoiceBar(
                    itemsCount = uiState.cartTotalUnits,
                    totalAmount = uiState.cartTotalAmount,
                    onOpenDetails = { showInvoiceSheet = true },
                    onCancelOrderClick = {
                        if (uiState.cartTotalUnits > 0) {
                            showCancelOrderConfirm = true
                        }
                    }
                )
            }
        }

        // Single Persistent Arrow Toggle Button — ALWAYS visible in the exact same position
        val arrowRotation by animateFloatAsState(
            targetValue = if (isSalesCollapsed) 0f else 180f,
            animationSpec = tween(durationMillis = 240),
            label = "sales_toggle_arrow_rotation"
        )
        val toggleContainerColor by animateColorAsState(
            targetValue = if (isSalesCollapsed) BrandNavy.copy(alpha = 0.90f) else BrandSurface,
            animationSpec = tween(durationMillis = 220),
            label = "sales_toggle_container_color"
        )
        val toggleBorderColor by animateColorAsState(
            targetValue = if (isSalesCollapsed) Color.White.copy(alpha = 0.45f) else BrandOutline,
            animationSpec = tween(durationMillis = 220),
            label = "sales_toggle_border_color"
        )
        val toggleIconColor by animateColorAsState(
            targetValue = if (isSalesCollapsed) Color.White else BrandNavy,
            animationSpec = tween(durationMillis = 220),
            label = "sales_toggle_icon_color"
        )
        val toggleElevation by animateDpAsState(
            targetValue = if (isSalesCollapsed) 6.dp else 2.dp,
            animationSpec = tween(durationMillis = 220),
            label = "sales_toggle_elevation"
        )

        if (isSalesCollapsed) {
            Surface(
                onClick = { onOpenReturnScreen(null) },
                shape = RoundedCornerShape(20.dp),
                color = InvoiceMismatchRedBg,
                border = BorderStroke(1.dp, InvoiceMismatchRedBorder),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp, end = 64.dp)
                    .zIndex(2f)
                    .minimumInteractiveComponentSize()
                    .testTag("sales_open_return_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.AssignmentReturn,
                        contentDescription = "مرتجع",
                        tint = InvoiceMismatchRedInk,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "مرتجع",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = InvoiceMismatchRedInk,
                        maxLines = 1
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 8.dp, end = 10.dp)
                .zIndex(2f)
                .minimumInteractiveComponentSize()
                .size(48.dp)
                .clip(CircleShape)
                .clickable {
                    triggerLightHaptic()
                    isSalesCollapsed = !isSalesCollapsed
                }
                .testTag("sales_toggle_header_button"),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = CircleShape,
                color = toggleContainerColor,
                border = BorderStroke(1.dp, toggleBorderColor),
                shadowElevation = toggleElevation,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (isSalesCollapsed) "إظهار الشريط العلوي" else "طي الشريط العلوي",
                        tint = toggleIconColor,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer { rotationZ = arrowRotation }
                    )
                }
            }
        }

        SaveFeedbackBanner(
            feedback = directSellFeedback,
            onDismiss = { directSellFeedback = null },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(3f)
        )
    }

    pendingDirectSellProduct?.let { productToSell ->
        val partialCash = directSellCashPaidText.toDoubleOrNull() ?: 0.0
        val remainingDebt = (productToSell.retailPrice - partialCash).coerceAtLeast(0.0)
        AlertDialog(
            onDismissRequest = {
                if (!isDirectSelling) {
                    pendingDirectSellProduct = null
                }
            },
            title = {
                Text(
                    text = "تأكيد البيع المباشر",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = BrandNavy
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProductThumbnail(
                        imageUrl = productToSell.resolvedDisplayImage,
                        category = productToSell.category,
                        productName = productToSell.name,
                        size = 76.dp,
                        imageVersion = productToSell.updatedAt,
                        previewRetailPrice = productToSell.retailPrice,
                        previewStockQuantity = productToSell.stockQuantity,
                        enableImagePreview = true
                    )
                    Text(
                        text = productToSell.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = BrandNavy,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = FormatUtils.formatCurrency(productToSell.retailPrice),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = BrandOrange
                    )

                    // Cash / Debt selector (default Cash)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = {
                                directSellIsDebt = false
                                directSellValidationError = null
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (!directSellIsDebt) BrandBlue else BrandSurface,
                            border = if (!directSellIsDebt) null else BorderStroke(1.dp, BrandOutline),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .testTag("direct_sell_mode_cash")
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Payments,
                                    contentDescription = null,
                                    tint = if (!directSellIsDebt) Color.White else BrandBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "كاش",
                                    color = if (!directSellIsDebt) Color.White else BrandNavy,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Surface(
                            onClick = {
                                directSellIsDebt = true
                                directSellValidationError = null
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (directSellIsDebt) BrandOrange else BrandSurface,
                            border = if (directSellIsDebt) null else BorderStroke(1.dp, BrandOutline),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .testTag("direct_sell_mode_debt")
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CreditScore,
                                    contentDescription = null,
                                    tint = if (directSellIsDebt) Color.White else BrandOrange,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "دين",
                                    color = if (directSellIsDebt) Color.White else BrandNavy,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (directSellIsDebt) {
                        OutlinedTextField(
                            value = directSellCustomerName,
                            onValueChange = {
                                directSellCustomerName = it
                                directSellValidationError = null
                            },
                            label = { Text("اسم الزبون *") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("direct_sell_customer_name_input")
                        )
                        OutlinedTextField(
                            value = directSellCustomerPhone,
                            onValueChange = { directSellCustomerPhone = it },
                            label = { Text("رقم الجوال (اختياري)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("direct_sell_customer_phone_input")
                        )
                        OutlinedTextField(
                            value = directSellCashPaidText,
                            onValueChange = { raw ->
                                directSellCashPaidText = raw.filter { ch -> ch.isDigit() || ch == '.' }
                                directSellValidationError = null
                            },
                            label = { Text("المدفوع كاش الآن (اختياري)") },
                            placeholder = { Text("0") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("direct_sell_partial_cash_input")
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = BrandOrangeTint,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "المتبقي دين",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = BrandNavy
                                )
                                Text(
                                    text = FormatUtils.formatCurrency(remainingDebt),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = BrandOrange
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "سيتم بيع حبة واحدة كاش وخصمها من المخزون.",
                            style = MaterialTheme.typography.bodySmall,
                            color = BrandMutedText,
                            textAlign = TextAlign.Center
                        )
                    }

                    if (directSellValidationError != null) {
                        Text(
                            text = directSellValidationError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = AlertError,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!isDirectSelling) {
                            val trimmedCustomer = directSellCustomerName.trim()
                            val safePartialCash = (directSellCashPaidText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                            if (directSellIsDebt && trimmedCustomer.isEmpty()) {
                                directSellValidationError = "يرجى كتابة اسم الزبون للبيع بالدين"
                                return@Button
                            }
                            if (directSellIsDebt && safePartialCash >= productToSell.retailPrice - 0.001) {
                                directSellValidationError = "المدفوع كاش يغطي كامل السعر؛ اختر كاش بدلاً من الدين"
                                return@Button
                            }
                            isDirectSelling = true
                            onDirectSellProductWithPayment(
                                productToSell,
                                if (directSellIsDebt) trimmedCustomer else null,
                                if (directSellIsDebt) directSellCustomerPhone.trim() else "",
                                if (directSellIsDebt) safePartialCash else 0.0
                            ) { result ->
                                isDirectSelling = false
                                pendingDirectSellProduct = null
                                if (result.isSuccess) {
                                    triggerLightHaptic()
                                    directSellFeedback = SaveFeedbackData(
                                        isSuccess = true,
                                        title = if (directSellIsDebt) "تم البيع وتسجيل الدين" else "تم البيع",
                                        subtitle = productToSell.name
                                    )
                                } else {
                                    directSellFeedback = SaveFeedbackData(
                                        isSuccess = false,
                                        title = "فشل إتمام البيع",
                                        subtitle = result.exceptionOrNull()?.message ?: "تعذر تنفيذ البيع"
                                    )
                                }
                            }
                        }
                    },
                    enabled = !isDirectSelling,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (directSellIsDebt) BrandOrange else BrandBlue,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("direct_sell_confirm_button")
                ) {
                    if (isDirectSelling) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = "موافق",
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        if (!isDirectSelling) {
                            pendingDirectSellProduct = null
                        }
                    },
                    enabled = !isDirectSelling,
                    modifier = Modifier.testTag("direct_sell_cancel_button")
                ) {
                    Text(
                        text = "إلغاء",
                        color = BrandNavy,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        )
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
            onSetPriceType = onSetCartItemPriceType,
            onDiscountChange = onDiscountChange,
            onClearCartConfirmed = onClearCart,
            onSubmitInvoice = onSubmitInvoice,
            onSubmitInvoiceWithPayment = onSubmitInvoiceWithPayment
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

    // Past Invoices History Dialog (can open any past receipt!)
    if (showHistoryDialog) {
        CashierInvoiceHistoryDialog(
            invoices = uiState.invoices,
            saleReturns = uiState.saleReturns,
            canDeleteRecords = canDeleteRecords,
            onDismiss = { showHistoryDialog = false },
            onOpenReceipt = { invoice ->
                showHistoryDialog = false
                onOpenReceipt(invoice)
            },
            onReturnInvoice = { invoice ->
                showHistoryDialog = false
                onOpenReturnScreen(invoice)
            },
            onDeleteInvoice = onDeleteInvoice
        )
    }

    // Cancel Order Confirmation Dialog
    if (showCancelOrderConfirm) {
        AlertDialog(
            onDismissRequest = { showCancelOrderConfirm = false },
            containerColor = BrandSurface,
            title = {
                Text(
                    text = "إلغاء الطلب كامل؟",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = BrandNavy
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "عدد الأصناف ${uiState.cartTotalUnits} والإجمالي ${FormatUtils.formatCurrency(uiState.cartTotalAmount)}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = InvoiceMismatchRedInk
                    )
                    Text(
                        text = "لن يُخصم شيء من المخزون ولن تُسجل عملية بيع أو إشعار.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandMutedText
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCancelOrderConfirm = false
                        showInvoiceSheet = false
                        triggerLightHaptic()
                        onCancelOrder()
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = InvoiceMismatchRedInk,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("confirm_cancel_order_button")
                ) {
                    Text(
                        text = "نعم إلغاء",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCancelOrderConfirm = false },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("dismiss_cancel_order_button")
                ) {
                    Text(
                        text = "تراجع",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = BrandNavy
                    )
                }
            }
        )
    }
}

@Composable
private fun CashierTopHeader(
    shopName: String,
    cashierName: String,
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
        CloudSyncStatus.SYNCED, CloudSyncStatus.SYNCING -> BrandBlue
        CloudSyncStatus.OFFLINE -> BrandOrange
        CloudSyncStatus.ERROR -> AlertError
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 62.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Brand Bag Badge (Navy #0B2A5B + Orange accent dot) + Shop Name + Cashier Name
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(15.dp),
                color = BrandNavy,
                shadowElevation = 4.dp,
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.ShoppingBag,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .align(Alignment.BottomEnd)
                            .padding(end = 1.dp, bottom = 1.dp)
                            .clip(CircleShape)
                            .background(BrandOrange)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = shopName.ifBlank { "متجر المصنعة" },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = BrandNavy,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = cashierName.ifBlank { "الكاشير" },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = BrandBlue,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = syncIcon,
                        contentDescription = syncStatus.shortLabel,
                        tint = syncTint,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        // Action Circles: Invoice History + Low Stock Filter Bell (space reserved on end for persistent arrow toggle)
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = BrandSurface,
                border = BorderStroke(1.dp, BrandOutline),
                shadowElevation = 2.dp
            ) {
                IconButton(
                    onClick = onOpenHistory,
                    modifier = Modifier.testTag("cashier_history_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                        contentDescription = "سجل السندات ($invoicesCount)",
                        tint = BrandBlue,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = if (lowStockOnly) BrandOrangeTint else BrandSurface,
                border = BorderStroke(1.dp, if (lowStockOnly) BrandOrange else BrandOutline),
                shadowElevation = 2.dp
            ) {
                IconButton(
                    onClick = onToggleLowStockFilter,
                    modifier = Modifier.testTag("cashier_low_stock_bell")
                ) {
                    Box {
                        Icon(
                            imageVector = Icons.Filled.NotificationsNone,
                            contentDescription = "تنبيهات الأصناف القريبة من النفاد",
                            tint = BrandNavy,
                            modifier = Modifier.size(22.dp)
                        )
                        if (lowStockCount > 0) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .align(Alignment.TopEnd)
                                    .clip(CircleShape)
                                    .background(BrandOrange)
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
    onOpenDetails: () -> Unit,
    onCancelOrderClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        color = BrandSurface,
        border = BorderStroke(1.dp, BrandOutline),
        shadowElevation = 10.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenDetails)
            .testTag("cart_summary_bar")
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val useSingleRow = maxWidth >= 460.dp || itemsCount <= 0
            if (useSingleRow) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StickyBarSummaryItems(
                        itemsCount = itemsCount,
                        totalAmount = totalAmount,
                        showDivider = true
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onOpenDetails,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BrandOrange,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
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

                        if (itemsCount > 0) {
                            CancelOrderButton(onClick = onCancelOrderClick)
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StickyBarSummaryItems(
                            itemsCount = itemsCount,
                            totalAmount = totalAmount,
                            showDivider = false,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onOpenDetails,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BrandOrange,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1.3f)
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
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        CancelOrderButton(
                            onClick = onCancelOrderClick,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StickyBarSummaryItems(
    itemsCount: Int,
    totalAmount: Double,
    showDivider: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = if (showDivider) Arrangement.spacedBy(12.dp) else Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Items count + Blue receipt icon
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(horizontalAlignment = Alignment.Start) {
                Text(
                    text = "عدد الأصناف",
                    style = MaterialTheme.typography.labelSmall,
                    color = BrandMutedText,
                    maxLines = 1
                )
                Text(
                    text = "$itemsCount",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = BrandNavy
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = BrandBlueTint,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                        contentDescription = null,
                        tint = BrandBlue,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (showDivider) {
            VerticalDivider(
                modifier = Modifier.height(32.dp),
                color = BrandOutline
            )
        }

        // Total Amount (Orange #FF7A00 accent)
        Column(
            horizontalAlignment = if (showDivider) Alignment.CenterHorizontally else Alignment.End
        ) {
            Text(
                text = "الإجمالي",
                style = MaterialTheme.typography.labelSmall,
                color = BrandMutedText,
                maxLines = 1
            )
            Text(
                text = FormatUtils.formatCurrency(totalAmount),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = BrandOrange,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .width(42.dp)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(BrandOrange)
            )
        }
    }
}

@Composable
private fun CancelOrderButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = InvoiceMismatchRedBg,
            contentColor = InvoiceMismatchRedInk
        ),
        border = BorderStroke(1.dp, InvoiceMismatchRedBorder),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
        modifier = modifier
            .height(48.dp)
            .testTag("cancel_order_button")
    ) {
        Icon(
            imageVector = Icons.Filled.DeleteOutline,
            contentDescription = null,
            tint = InvoiceMismatchRedInk,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = "إلغاء الطلب",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = InvoiceMismatchRedInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
