package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.EmailAuthHelper
import com.example.data.firebase.FirestoreProvider
import com.example.data.firebase.NetworkSyncMonitor
import com.example.data.firebase.authStateFlow
import com.example.data.local.DebtEntity
import com.example.data.local.DebtPaymentEntity
import com.example.data.local.ProductEntity
import com.example.data.local.StoreDatabase
import com.example.data.local.SupplierDebtEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.SupplierPaymentEntity
import com.example.data.model.AppTab
import com.example.data.model.PinSessionStorage
import com.example.data.model.UserRole
import com.example.data.repository.FirestoreStoreRepository
import com.example.data.repository.ProductImageStorage
import com.example.ui.StoreAiViewModel
import com.example.ui.StoreUiState
import com.example.ui.StoreViewModel
import com.example.ui.components.StoreBottomBar
import com.example.ui.components.StoreNavigationRail
import com.example.ui.components.StoreRoleTopBar
import com.example.ui.components.emeraldAmbientBackdrop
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
import com.example.ui.screens.EmailAuthScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.PinLoginScreen
import com.example.ui.screens.ProfitTableScreen
import com.example.ui.screens.SalesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SuppliersScreen
import com.example.ui.theme.AlmasnaaStoreTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AlmasnaaStoreTheme {
                AlmasnaaRootGate()
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun StoreAppPreview() {
    AlmasnaaStoreTheme {
        InventoryScreen(
            uiState = StoreUiState(),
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
fun AlmasnaaRootGate() {
    val currentUser by Firebase.auth.authStateFlow().collectAsStateWithLifecycle(
        initialValue = Firebase.auth.currentUser
    )

    val signedInUser = currentUser
    if (signedInUser == null) {
        EmailAuthScreen()
    } else {
        key(signedInUser.uid) {
            AuthenticatedStoreHost(user = signedInUser)
        }
    }
}

@Composable
private fun AuthenticatedStoreHost(
    user: FirebaseUser,
    aiViewModel: StoreAiViewModel = viewModel()
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val scope = rememberCoroutineScope()

    val viewModel: StoreViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val networkMonitor = NetworkSyncMonitor(appContext)
                val imageStorage = ProductImageStorage(appContext)
                val pinStorage = PinSessionStorage(appContext)
                val repository = FirestoreStoreRepository(
                    db = FirestoreProvider.getDatabase(appContext),
                    userId = user.uid,
                    imageStorage = imageStorage,
                    isOnlineProvider = { networkMonitor.isOnline.value }
                )
                StoreViewModel(
                    repository = repository,
                    currentUserId = user.uid,
                    imageStorage = imageStorage,
                    networkMonitor = networkMonitor,
                    pinSessionStorage = pinStorage,
                    legacyLocalProductsProvider = {
                        withContext(Dispatchers.IO) {
                            runCatching {
                                StoreDatabase.getInstance(appContext).productDao().getAllProducts().first()
                            }.getOrDefault(emptyList())
                        }
                    }
                )
            }
        }
    )

    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val pinConfig by viewModel.pinConfig.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val role = activeRole
    if (role == null) {
        PinLoginScreen(
            pinConfig = pinConfig,
            userEmail = user.email,
            syncStatus = uiState.syncStatus,
            onLoginWithPin = viewModel::loginWithPin,
            onSwitchStoreAccount = {
                scope.launch {
                    viewModel.logoutPinSession()
                    EmailAuthHelper.signOut()
                }
            }
        )
    } else {
        AlmasnaaStoreApp(
            user = user,
            activeRole = role,
            viewModel = viewModel,
            aiViewModel = aiViewModel,
            onSignOutAccount = {
                scope.launch {
                    viewModel.logoutPinSession()
                    EmailAuthHelper.signOut()
                }
            }
        )
    }
}

@Composable
fun AlmasnaaStoreApp(
    user: FirebaseUser,
    activeRole: UserRole,
    viewModel: StoreViewModel,
    aiViewModel: StoreAiViewModel,
    onSignOutAccount: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val pinConfig by viewModel.pinConfig.collectAsStateWithLifecycle()
    val lastSaleResult by viewModel.lastSaleResult.collectAsStateWithLifecycle()
    val lastInvoiceResult by viewModel.lastInvoiceResult.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val aiUiState by aiViewModel.uiState.collectAsStateWithLifecycle()
    val aiMessages by aiViewModel.messages.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val allowedTabs = activeRole.allowedTabs

    LaunchedEffect(activeRole, selectedTab) {
        if (selectedTab !in allowedTabs && allowedTabs.isNotEmpty()) {
            viewModel.selectTab(allowedTabs.first())
        }
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissStatusMessage()
        }
    }

    var showSettingsScreen by remember { mutableStateOf(false) }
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

    BackHandler(enabled = showSuppliersScreen && !showSettingsScreen) {
        showSuppliersScreen = false
    }

    BackHandler(
        enabled = !showSettingsScreen && !showSuppliersScreen &&
            allowedTabs.isNotEmpty() && selectedTab != allowedTabs.first()
    ) {
        viewModel.selectTab(allowedTabs.first())
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 840.dp

        when {
            showSettingsScreen -> {
                SettingsScreen(
                    activeRole = activeRole,
                    pinConfig = pinConfig,
                    userEmail = user.email,
                    userDisplayName = user.displayName,
                    syncStatus = uiState.syncStatus,
                    snackbarHostState = snackbarHostState,
                    onBackClick = { showSettingsScreen = false },
                    onLogoutPinClick = {
                        showSettingsScreen = false
                        viewModel.logoutPinSession()
                    },
                    onUpdatePinConfig = { newPins -> viewModel.updatePinConfig(newPins) },
                    onSignOutAccountClick = {
                        showSettingsScreen = false
                        onSignOutAccount()
                    }
                )
            }

            showSuppliersScreen -> {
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
                        if (activeRole.canDeleteRecords) {
                            deletingSupplier = supplier
                        } else {
                            viewModel.showStatusMessage("الحذف متاح للمدير فقط")
                        }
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
                        if (activeRole.canDeleteRecords) {
                            deletingSupplierDebt = debt
                        } else {
                            viewModel.showStatusMessage("الحذف متاح للمدير فقط")
                        }
                    },
                    onRecordSupplierPaymentClick = { payingSupplierDebt = it },
                    onDeleteSupplierPaymentClick = { payment ->
                        if (activeRole.canDeleteRecords) {
                            deletingSupplierPayment = payment
                        } else {
                            viewModel.showStatusMessage("الحذف متاح للمدير فقط")
                        }
                    },
                    snackbarHostState = snackbarHostState
                )
            }

            else -> {
                val showFab = when (selectedTab) {
                    AppTab.INVENTORY, AppTab.PROFIT_TABLE -> activeRole.canManageInventory
                    AppTab.DEBTS -> activeRole.canManageDebts
                    AppTab.SALES, AppTab.AI_ASSISTANT -> false
                }

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    topBar = {
                        StoreRoleTopBar(
                            activeRole = activeRole,
                            syncStatus = uiState.syncStatus,
                            onOpenSettingsClick = { showSettingsScreen = true }
                        )
                    },
                    bottomBar = {
                        if (!useNavigationRail) {
                            StoreBottomBar(
                                allowedTabs = allowedTabs,
                                selectedTab = selectedTab,
                                lowStockCount = uiState.lowStockProducts.size,
                                cartUnitsCount = uiState.cartTotalUnits,
                                unpaidDebtsCount = uiState.unpaidDebtsCount,
                                onSelectTab = viewModel::selectTab
                            )
                        }
                    },
                    floatingActionButton = {
                        if (showFab) {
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
                                allowedTabs = allowedTabs,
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
                                                if (activeRole.canDeleteRecords) {
                                                    deletingProduct = product
                                                } else {
                                                    viewModel.showStatusMessage("الحذف متاح للمدير فقط")
                                                }
                                            },
                                            onSellProductClick = { product ->
                                                if (activeRole.canSell) {
                                                    sellingProduct = product
                                                } else {
                                                    viewModel.showStatusMessage("البيع متاح للمدير أو الكاشير فقط")
                                                }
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
                                            onToggleCartPackMode = viewModel::toggleCartItemPackMode,
                                            onScanBarcode = viewModel::addByBarcode,
                                            onDiscountChange = viewModel::updateCartDiscount,
                                            onClearCart = viewModel::clearCart,
                                            onSubmitInvoice = viewModel::submitCartInvoice,
                                            onDeleteInvoice = { invoiceId ->
                                                if (activeRole.canDeleteRecords) {
                                                    viewModel.deleteInvoice(invoiceId)
                                                } else {
                                                    viewModel.showStatusMessage("الحذف متاح للمدير فقط")
                                                }
                                            },
                                            canDeleteRecords = activeRole.canDeleteRecords
                                        )
                                    }

                                    AppTab.PROFIT_TABLE -> {
                                        ProfitTableScreen(
                                            uiState = uiState,
                                            onAddProductClick = {
                                                editingProduct = null
                                                showProductForm = true
                                            },
                                            onSellProductClick = { sellingProduct = it },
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
                                            onRecordPaymentClick = { payingDebt = it },
                                            onToggleDebtPaid = viewModel::toggleDebtPaid,
                                            onDeleteDebtClick = { debt ->
                                                if (activeRole.canDeleteRecords) {
                                                    deletingDebt = debt
                                                } else {
                                                    viewModel.showStatusMessage("الحذف متاح للمدير فقط")
                                                }
                                            },
                                            onDeletePaymentClick = { payment ->
                                                if (activeRole.canDeleteRecords) {
                                                    deletingPayment = payment
                                                } else {
                                                    viewModel.showStatusMessage("الحذف متاح للمدير فقط")
                                                }
                                            },
                                            onOpenSuppliersClick = { showSuppliersScreen = true }
                                        )
                                    }

                                    AppTab.AI_ASSISTANT -> {
                                        AiAssistantScreen(
                                            storeState = uiState,
                                            aiUiState = aiUiState,
                                            messages = aiMessages,
                                            onSendPrompt = { aiViewModel.sendMessage(it, uiState) },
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
    }

    // Dialogs
    if (showProductForm) {
        ProductFormDialog(
            existingProduct = editingProduct,
            onDismiss = { showProductForm = false; editingProduct = null },
            onSave = { name, category, wholesale, retail, stock, barcode, pickedUri, removeExisting, packSize, packPrice ->
                viewModel.saveProduct(
                    existingProduct = editingProduct,
                    name = name,
                    category = category,
                    wholesalePrice = wholesale,
                    retailPrice = retail,
                    stockQuantity = stock,
                    barcode = barcode,
                    pickedPhotoUri = pickedUri,
                    removeExistingPhoto = removeExisting,
                    packSize = packSize,
                    packPrice = packPrice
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
                viewModel.sellProduct(product, qty, customerName, dueDate)
                sellingProduct = null
            }
        )
    }

    deletingProduct?.let { product ->
        ConfirmDeleteDialog(
            title = "حذف الصنف",
            message = "هل أنت متأكد من حذف \"${product.name}\" من المخزون؟",
            onDismiss = { deletingProduct = null },
            onConfirm = { viewModel.deleteProduct(product); deletingProduct = null }
        )
    }

    if (showDebtForm) {
        DebtFormDialog(
            existingDebt = editingDebt,
            onDismiss = { showDebtForm = false; editingDebt = null },
            onSave = { customerName, amount, dueDateMillis, notes ->
                viewModel.saveDebt(editingDebt, customerName, amount, dueDateMillis, notes)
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
                viewModel.recordDebtPayment(debt, amountPaid, method, referenceNumber, notes)
                payingDebt = null
            }
        )
    }

    deletingDebt?.let { debt ->
        ConfirmDeleteDialog(
            title = "حذف سجل الدين",
            message = "هل تريد حذف دين الزبون \"${debt.customerName}\"؟",
            onDismiss = { deletingDebt = null },
            onConfirm = { viewModel.deleteDebt(debt); deletingDebt = null }
        )
    }

    deletingPayment?.let { payment ->
        ConfirmDeleteDialog(
            title = "حذف دفعة السداد",
            message = "هل تريد حذف دفعة \"${payment.customerName}\" وإعادة إضافتها إلى المتبقي من الدين؟",
            onDismiss = { deletingPayment = null },
            onConfirm = { viewModel.deleteDebtPayment(payment); deletingPayment = null }
        )
    }

    if (showSupplierForm) {
        SupplierFormDialog(
            existingSupplier = editingSupplier,
            onDismiss = { showSupplierForm = false; editingSupplier = null },
            onSave = { name, phone, category, notes ->
                viewModel.saveSupplier(editingSupplier, name, phone, category, notes)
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
            onConfirm = { viewModel.deleteSupplier(supplier); deletingSupplier = null }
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
                viewModel.saveSupplierDebt(editingSupplierDebt, supplier, description, totalAmount, dueDateMillis, notes)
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
                viewModel.recordSupplierPayment(debt, amountPaid, method, referenceNumber, notes)
                payingSupplierDebt = null
            }
        )
    }

    deletingSupplierDebt?.let { debt ->
        ConfirmDeleteDialog(
            title = "حذف دين المورد",
            message = "هل تريد حذف مستحق المورد \"${debt.supplierName}\" (${debt.description})؟",
            onDismiss = { deletingSupplierDebt = null },
            onConfirm = { viewModel.deleteSupplierDebt(debt); deletingSupplierDebt = null }
        )
    }

    deletingSupplierPayment?.let { payment ->
        ConfirmDeleteDialog(
            title = "حذف دفعة المورد",
            message = "هل تريد حذف دفعة \"${payment.supplierName}\" وإعادة احتساب الرصيد المتبقي؟",
            onDismiss = { deletingSupplierPayment = null },
            onConfirm = { viewModel.deleteSupplierPayment(payment); deletingSupplierPayment = null }
        )
    }
}
