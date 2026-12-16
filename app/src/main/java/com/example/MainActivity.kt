package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.DebtEntity
import com.example.data.local.DebtPaymentEntity
import com.example.data.local.ProductEntity
import com.example.data.local.SupplierDebtEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.SupplierPaymentEntity
import com.example.data.model.AppTab
import com.example.ui.StoreAiViewModel
import com.example.ui.StoreViewModel
import com.example.ui.components.emeraldAmbientBackdrop
import com.example.ui.dialogs.CashierLoginDialog
import com.example.ui.dialogs.ConfirmDeleteDialog
import com.example.ui.dialogs.DebtFormDialog
import com.example.ui.dialogs.ProductFormDialog
import com.example.ui.dialogs.RecordDebtPaymentDialog
import com.example.ui.dialogs.RecordSupplierPaymentDialog
import com.example.ui.dialogs.SellProductDialog
import com.example.ui.dialogs.SupplierDebtFormDialog
import com.example.ui.dialogs.SupplierFormDialog
import com.example.ui.screens.AiAssistantScreen
import com.example.ui.screens.DebtsScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.ProfitTableScreen
import com.example.ui.screens.SalesScreen
import com.example.ui.screens.SuppliersScreen
import com.example.ui.theme.AlmasnaaStoreTheme
import com.example.ui.theme.WarningAmber

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AlmasnaaStoreTheme {
                AlmasnaaStoreApp()
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun StoreAppPreview() {
    AlmasnaaStoreTheme {
        InventoryScreen(
            uiState = com.example.ui.StoreUiState(),
            lastSaleResult = null,
            onDismissSaleBanner = {},
            onSearchQueryChange = {},
            onCategoryFilterSelected = {},
            onViewModeChange = {},
            onAddProductClick = {},
            onEditProductClick = {},
            onDeleteProductClick = {},
            onSellProductClick = {}
        )
    }
}

@Composable
fun AlmasnaaStoreApp(
    viewModel: StoreViewModel = viewModel(),
    aiViewModel: StoreAiViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val lastSaleResult by viewModel.lastSaleResult.collectAsStateWithLifecycle()
    val lastInvoiceResult by viewModel.lastInvoiceResult.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val aiUiState by aiViewModel.uiState.collectAsStateWithLifecycle()
    val aiMessages by aiViewModel.messages.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissStatusMessage()
        }
    }

    var showProductForm by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var deletingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var sellingProduct by remember { mutableStateOf<ProductEntity?>(null) }

    var showDebtForm by remember { mutableStateOf(false) }
    var editingDebt by remember { mutableStateOf<DebtEntity?>(null) }
    var payingDebt by remember { mutableStateOf<DebtEntity?>(null) }
    var deletingDebt by remember { mutableStateOf<DebtEntity?>(null) }
    var deletingPayment by remember { mutableStateOf<DebtPaymentEntity?>(null) }

    var showSuppliersScreen by remember { mutableStateOf(false) }
    var showSupplierForm by remember { mutableStateOf(false) }
    var editingSupplier by remember { mutableStateOf<SupplierEntity?>(null) }
    var deletingSupplier by remember { mutableStateOf<SupplierEntity?>(null) }
    var showSupplierDebtForm by remember { mutableStateOf(false) }
    var preselectedSupplierForDebt by remember { mutableStateOf<SupplierEntity?>(null) }
    var editingSupplierDebt by remember { mutableStateOf<SupplierDebtEntity?>(null) }
    var deletingSupplierDebt by remember { mutableStateOf<SupplierDebtEntity?>(null) }
    var payingSupplierDebt by remember { mutableStateOf<SupplierDebtEntity?>(null) }
    var deletingSupplierPayment by remember { mutableStateOf<SupplierPaymentEntity?>(null) }

    var showCashierLoginDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = showSuppliersScreen) {
        showSuppliersScreen = false
    }

    BackHandler(enabled = !showSuppliersScreen && selectedTab != AppTab.INVENTORY) {
        viewModel.selectTab(AppTab.INVENTORY)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 840.dp

        if (showSuppliersScreen) {
            SuppliersScreen(
                uiState = uiState,
                onBackClick = { showSuppliersScreen = false },
                onAddSupplierClick = {
                    editingSupplier = null
                    showSupplierForm = true
                },
                onEditSupplierClick = { supplier ->
                    editingSupplier = supplier
                    showSupplierForm = true
                },
                onDeleteSupplierClick = { supplier ->
                    deletingSupplier = supplier
                },
                onAddSupplierDebtClick = { supplier ->
                    preselectedSupplierForDebt = supplier
                    editingSupplierDebt = null
                    showSupplierDebtForm = true
                },
                onEditSupplierDebtClick = { debt ->
                    preselectedSupplierForDebt = null
                    editingSupplierDebt = debt
                    showSupplierDebtForm = true
                },
                onDeleteSupplierDebtClick = { debt ->
                    deletingSupplierDebt = debt
                },
                onRecordSupplierPaymentClick = { debt ->
                    payingSupplierDebt = debt
                },
                onDeleteSupplierPaymentClick = { payment ->
                    deletingSupplierPayment = payment
                },
                snackbarHostState = snackbarHostState
            )
        } else {

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail) {
                    StoreBottomBar(
                        selectedTab = selectedTab,
                        lowStockCount = uiState.lowStockProducts.size,
                        cartUnitsCount = uiState.cartTotalUnits,
                        unpaidDebtsCount = uiState.unpaidDebtsCount,
                        onSelectTab = viewModel::selectTab
                    )
                }
            },
            floatingActionButton = {
                if (selectedTab != AppTab.AI_ASSISTANT && selectedTab != AppTab.SALES) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            if (selectedTab == AppTab.DEBTS) {
                                editingDebt = null
                                showDebtForm = true
                            } else {
                                editingProduct = null
                                showProductForm = true
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                        text = {
                            Text(
                                text = if (selectedTab == AppTab.DEBTS) "إضافة دين" else "إضافة صنف",
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        modifier = Modifier.testTag("main_fab")
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .emeraldAmbientBackdrop()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    StoreNavigationRail(
                        selectedTab = selectedTab,
                        lowStockCount = uiState.lowStockProducts.size,
                        cartUnitsCount = uiState.cartTotalUnits,
                        unpaidDebtsCount = uiState.unpaidDebtsCount,
                        onSelectTab = viewModel::selectTab
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = {
                            (fadeIn(animationSpec = tween(220)) +
                                slideInVertically(animationSpec = tween(220)) { it / 28 })
                                .togetherWith(fadeOut(animationSpec = tween(160)))
                        },
                        label = "tab_transition"
                    ) { tab ->
                        when (tab) {
                            AppTab.INVENTORY -> {
                                InventoryScreen(
                                    uiState = uiState,
                                    lastSaleResult = lastSaleResult,
                                    onDismissSaleBanner = viewModel::dismissSaleBanner,
                                    onSearchQueryChange = viewModel::updateSearchQuery,
                                    onCategoryFilterSelected = viewModel::selectCategoryFilter,
                                    onViewModeChange = viewModel::setInventoryViewMode,
                                    onAddProductClick = {
                                        editingProduct = null
                                        showProductForm = true
                                    },
                                    onEditProductClick = { product ->
                                        editingProduct = product
                                        showProductForm = true
                                    },
                                    onDeleteProductClick = { product ->
                                        deletingProduct = product
                                    },
                                    onSellProductClick = { product ->
                                        sellingProduct = product
                                    }
                                )
                            }

                            AppTab.SALES -> {
                                SalesScreen(
                                    uiState = uiState,
                                    lastInvoiceResult = lastInvoiceResult,
                                    onDismissInvoiceBanner = viewModel::dismissInvoiceBanner,
                                    onAddToCart = viewModel::addToCart,
                                    onDecrementCartItem = viewModel::decrementCartItem,
                                    onRemoveFromCart = viewModel::removeFromCart,
                                    onDiscountChange = viewModel::updateCartDiscount,
                                    onClearCart = viewModel::clearCart,
                                    onSubmitInvoice = viewModel::submitCartInvoice,
                                    onDeleteInvoice = viewModel::deleteInvoice,
                                    onQuickCashierSell = { product -> viewModel.quickCashierSell(product) },
                                    onOpenCashierLogin = { showCashierLoginDialog = true },
                                    onLockCashier = viewModel::lockCashier,
                                    onUnlockCashier = viewModel::loginCashier
                                )
                            }

                            AppTab.PROFIT_TABLE -> {
                                ProfitTableScreen(
                                    uiState = uiState,
                                    onAddProductClick = {
                                        editingProduct = null
                                        showProductForm = true
                                    },
                                    onSellProductClick = { product ->
                                        sellingProduct = product
                                    },
                                    onEditProductClick = { product ->
                                        editingProduct = product
                                        showProductForm = true
                                    }
                                )
                            }

                            AppTab.DEBTS -> {
                                DebtsScreen(
                                    uiState = uiState,
                                    onShowPaidToggle = viewModel::setShowPaidDebts,
                                    onAddDebtClick = {
                                        editingDebt = null
                                        showDebtForm = true
                                    },
                                    onEditDebtClick = { debt ->
                                        editingDebt = debt
                                        showDebtForm = true
                                    },
                                    onRecordPaymentClick = { debt ->
                                        payingDebt = debt
                                    },
                                    onToggleDebtPaid = viewModel::toggleDebtPaid,
                                    onDeleteDebtClick = { debt ->
                                        deletingDebt = debt
                                    },
                                    onDeletePaymentClick = { payment ->
                                        deletingPayment = payment
                                    },
                                    onOpenSuppliersClick = { showSuppliersScreen = true }
                                )
                            }

                            AppTab.AI_ASSISTANT -> {
                                AiAssistantScreen(
                                    storeState = uiState,
                                    aiUiState = aiUiState,
                                    messages = aiMessages,
                                    onSendPrompt = { prompt ->
                                        aiViewModel.sendMessage(prompt, uiState)
                                    },
                                    onClearChat = aiViewModel::clearConversation,
                                    onDismissError = aiViewModel::dismissError
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }

    if (showProductForm) {
        ProductFormDialog(
            existingProduct = editingProduct,
            onDismiss = {
                showProductForm = false
                editingProduct = null
            },
            onSave = { name, category, wholesale, retail, stock, barcode, pickedUri, removeExisting ->
                viewModel.saveProduct(
                    existingProduct = editingProduct,
                    name = name,
                    category = category,
                    wholesalePrice = wholesale,
                    retailPrice = retail,
                    stockQuantity = stock,
                    barcode = barcode,
                    pickedPhotoUri = pickedUri,
                    removeExistingPhoto = removeExisting
                )
                showProductForm = false
                editingProduct = null
            }
        )
    }

    sellingProduct?.let { product ->
        SellProductDialog(
            product = product,
            onDismiss = { sellingProduct = null },
            onConfirmSale = { qty, customerName, dueDate ->
                viewModel.sellProduct(
                    product = product,
                    quantitySold = qty,
                    debtCustomerName = customerName,
                    debtDueDateMillis = dueDate
                )
                sellingProduct = null
            }
        )
    }

    deletingProduct?.let { product ->
        ConfirmDeleteDialog(
            title = "حذف الصنف",
            message = "هل أنت متأكد من حذف \"${product.name}\" من المخزون؟",
            onDismiss = { deletingProduct = null },
            onConfirm = {
                viewModel.deleteProduct(product)
                deletingProduct = null
            }
        )
    }

    if (showDebtForm) {
        DebtFormDialog(
            existingDebt = editingDebt,
            onDismiss = {
                showDebtForm = false
                editingDebt = null
            },
            onSave = { customerName, amount, dueDateMillis, notes ->
                viewModel.saveDebt(
                    existingDebt = editingDebt,
                    customerName = customerName,
                    amount = amount,
                    dueDateMillis = dueDateMillis,
                    notes = notes
                )
                showDebtForm = false
                editingDebt = null
            }
        )
    }

    payingDebt?.let { debt ->
        RecordDebtPaymentDialog(
            debt = debt,
            onDismiss = { payingDebt = null },
            onConfirmPayment = { amountPaid, method, referenceNumber, notes ->
                viewModel.recordDebtPayment(
                    debt = debt,
                    amountPaid = amountPaid,
                    method = method,
                    referenceNumber = referenceNumber,
                    notes = notes
                )
                payingDebt = null
            }
        )
    }

    deletingDebt?.let { debt ->
        ConfirmDeleteDialog(
            title = "حذف سجل الدين",
            message = "هل تريد حذف دين الزبون \"${debt.customerName}\"؟",
            onDismiss = { deletingDebt = null },
            onConfirm = {
                viewModel.deleteDebt(debt)
                deletingDebt = null
            }
        )
    }

    deletingPayment?.let { payment ->
        ConfirmDeleteDialog(
            title = "حذف دفعة السداد",
            message = "هل تريد حذف دفعة \"${payment.customerName}\" وإعادة إضافتها إلى المتبقي من الدين؟",
            onDismiss = { deletingPayment = null },
            onConfirm = {
                viewModel.deleteDebtPayment(payment)
                deletingPayment = null
            }
        )
    }

    if (showCashierLoginDialog) {
        CashierLoginDialog(
            currentCashier = uiState.activeCashier,
            onDismiss = { showCashierLoginDialog = false },
            onLogin = { user, pin ->
                val ok = viewModel.loginCashier(user, pin)
                if (ok) {
                    showCashierLoginDialog = false
                }
                ok
            }
        )
    }

    if (showSupplierForm) {
        SupplierFormDialog(
            existingSupplier = editingSupplier,
            onDismiss = {
                showSupplierForm = false
                editingSupplier = null
            },
            onSave = { name, phone, category, notes ->
                viewModel.saveSupplier(
                    existingSupplier = editingSupplier,
                    name = name,
                    phone = phone,
                    category = category,
                    notes = notes
                )
                showSupplierForm = false
                editingSupplier = null
            }
        )
    }

    deletingSupplier?.let { supplier ->
        ConfirmDeleteDialog(
            title = "حذف المورد",
            message = "سيتم حذف المورد \"${supplier.name}\" مع جميع فواتيره ومدفوعاته المرتبطة. هل تريد المتابعة؟",
            onDismiss = { deletingSupplier = null },
            onConfirm = {
                viewModel.deleteSupplier(supplier)
                deletingSupplier = null
            }
        )
    }

    if (showSupplierDebtForm) {
        SupplierDebtFormDialog(
            suppliers = uiState.suppliersWithDebts.map { it.supplier },
            initialSupplier = preselectedSupplierForDebt,
            existingDebt = editingSupplierDebt,
            onDismiss = {
                showSupplierDebtForm = false
                preselectedSupplierForDebt = null
                editingSupplierDebt = null
            },
            onSave = { supplier, description, totalAmount, dueDateMillis, notes ->
                viewModel.saveSupplierDebt(
                    existingDebt = editingSupplierDebt,
                    supplier = supplier,
                    description = description,
                    totalAmount = totalAmount,
                    dueDateMillis = dueDateMillis,
                    notes = notes
                )
                showSupplierDebtForm = false
                preselectedSupplierForDebt = null
                editingSupplierDebt = null
            }
        )
    }

    payingSupplierDebt?.let { debt ->
        RecordSupplierPaymentDialog(
            debt = debt,
            onDismiss = { payingSupplierDebt = null },
            onConfirmPayment = { amountPaid, method, referenceNumber, notes ->
                viewModel.recordSupplierPayment(
                    debt = debt,
                    amountPaid = amountPaid,
                    method = method,
                    referenceNumber = referenceNumber,
                    notes = notes
                )
                payingSupplierDebt = null
            }
        )
    }

    deletingSupplierDebt?.let { debt ->
        ConfirmDeleteDialog(
            title = "حذف دين المورد",
            message = "هل تريد حذف مستحق المورد \"${debt.supplierName}\" (${debt.description})؟",
            onDismiss = { deletingSupplierDebt = null },
            onConfirm = {
                viewModel.deleteSupplierDebt(debt)
                deletingSupplierDebt = null
            }
        )
    }

    deletingSupplierPayment?.let { payment ->
        ConfirmDeleteDialog(
            title = "حذف دفعة المورد",
            message = "هل تريد حذف دفعة \"${payment.supplierName}\" وإعادة احتساب الرصيد المتبقي؟",
            onDismiss = { deletingSupplierPayment = null },
            onConfirm = {
                viewModel.deleteSupplierPayment(payment)
                deletingSupplierPayment = null
            }
        )
    }
}

@Composable
private fun StoreBottomBar(
    selectedTab: AppTab,
    lowStockCount: Int,
    cartUnitsCount: Int,
    unpaidDebtsCount: Int,
    onSelectTab: (AppTab) -> Unit
) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            windowInsets = WindowInsets.navigationBars,
            tonalElevation = 0.dp
        ) {
        AppTab.entries.forEach { tab ->
            val selected = selectedTab == tab
            val badgeCount = when (tab) {
                AppTab.INVENTORY -> lowStockCount
                AppTab.SALES -> cartUnitsCount
                AppTab.DEBTS -> unpaidDebtsCount
                AppTab.PROFIT_TABLE, AppTab.AI_ASSISTANT -> 0
            }
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = {
                    TabIconWithBadge(
                        icon = tabIcon(tab, selected),
                        label = tab.title,
                        badgeCount = badgeCount
                    )
                },
                label = {
                    Text(
                        text = tab.title,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
            )
        }
        }
    }
}

@Composable
private fun StoreNavigationRail(
    selectedTab: AppTab,
    lowStockCount: Int,
    cartUnitsCount: Int,
    unpaidDebtsCount: Int,
    onSelectTab: (AppTab) -> Unit
) {
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        AppTab.entries.forEach { tab ->
            val selected = selectedTab == tab
            val badgeCount = when (tab) {
                AppTab.INVENTORY -> lowStockCount
                AppTab.SALES -> cartUnitsCount
                AppTab.DEBTS -> unpaidDebtsCount
                AppTab.PROFIT_TABLE, AppTab.AI_ASSISTANT -> 0
            }
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = {
                    TabIconWithBadge(
                        icon = tabIcon(tab, selected),
                        label = tab.title,
                        badgeCount = badgeCount
                    )
                },
                label = {
                    Text(
                        text = tab.title,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
        }
    }
}

@Composable
private fun TabIconWithBadge(
    icon: ImageVector,
    label: String,
    badgeCount: Int
) {
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = WarningAmber,
                    contentColor = androidx.compose.ui.graphics.Color.White
                ) {
                    Text("$badgeCount")
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = label)
    }
}

private fun tabIcon(tab: AppTab, selected: Boolean): ImageVector {
    return when (tab) {
        AppTab.INVENTORY -> if (selected) Icons.Filled.Inventory2 else Icons.Outlined.Inventory2
        AppTab.SALES -> if (selected) Icons.Filled.PointOfSale else Icons.Outlined.PointOfSale
        AppTab.PROFIT_TABLE -> if (selected) Icons.Filled.TableChart else Icons.Outlined.TableChart
        AppTab.DEBTS -> if (selected) Icons.Filled.AccountBalanceWallet else Icons.Outlined.AccountBalanceWallet
        AppTab.AI_ASSISTANT -> if (selected) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome
    }
}
