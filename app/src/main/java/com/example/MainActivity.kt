package com.example

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.configureAppCheck
import com.example.data.firebase.EmailAuthHelper
import com.example.data.firebase.FirestoreErrorHandler
import com.example.data.firebase.FirestoreProvider
import com.example.data.firebase.NetworkSyncMonitor
import com.example.data.firebase.authStateFlow
import com.example.data.local.DebtEntity
import com.example.data.local.DebtPaymentEntity
import com.example.data.local.InvoiceWithItems
import com.example.data.local.OfflineProductsCache
import com.example.data.local.ProductEntity
import com.example.data.local.StoreDatabase
import com.example.data.local.SupplierDebtEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.SupplierPaymentEntity
import com.example.data.model.AppTab
import com.example.data.model.CloudSyncStatus
import com.example.data.model.CurrencyPreferences
import com.example.data.model.DevicePinLockStorage
import com.example.data.model.SaleNotificationPrefsStore
import com.example.data.model.SaleNotificationsMapper
import com.example.data.model.ShopResolutionState
import com.example.data.model.ShopSession
import com.example.data.model.UserRole
import com.example.data.repository.FirestoreExpensesRepository
import com.example.data.repository.FirestoreStoreRepository
import com.example.data.repository.ProductImageStorage
import com.example.data.repository.ShopMembershipRepository
import com.example.ui.StoreAiViewModel
import com.example.ui.StoreUiState
import com.example.ui.StoreViewModel
import com.example.ui.UndoEventType
import com.example.ui.components.LocalProductImagePreview
import com.example.ui.components.ProductImagePreviewController
import com.example.ui.components.ProductImagePreviewDialog
import com.example.ui.components.StoreBottomBar
import com.example.ui.components.StoreNavigationRail
import com.example.ui.components.StoreRoleTopBar
import com.example.ui.components.emeraldAmbientBackdrop
import com.example.ui.dialogs.ConfirmDeleteDialog
import com.example.ui.dialogs.DebtFormDialog
import com.example.ui.dialogs.ProductFormDialog
import com.example.ui.dialogs.RecordDebtPaymentDialog
import com.example.ui.dialogs.RecordSupplierPaymentDialog
import com.example.ui.dialogs.SaleNotificationsSheet
import com.example.ui.dialogs.SellProductDialog
import com.example.ui.dialogs.SupplierDebtFormDialog
import com.example.ui.dialogs.SupplierFormDialog
import com.example.ui.screens.AddProductScreen
import com.example.ui.screens.SoldProductsScreen
import com.example.ui.screens.AiAssistantScreen
import com.example.ui.screens.CashierHandoverScreen
import com.example.ui.screens.CashierStatementScreen
import com.example.ui.screens.DebtsScreen
import com.example.ui.screens.EmailAuthScreen
import com.example.ui.screens.ExpensesScreen
import com.example.ui.screens.InventoryReconciliationScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.ManagerCashHandoversScreen
import com.example.ui.screens.PinLoginScreen
import com.example.ui.screens.ProfitTableScreen
import com.example.ui.screens.PurchaseInvoiceScreen
import com.example.ui.screens.SaleReceiptScreen
import com.example.ui.screens.SaleReturnScreen
import com.example.ui.screens.SalesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SuppliersScreen
import com.example.ui.theme.AlertError
import com.example.ui.theme.AlmasnaaStoreTheme
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.WarningAmber
import com.example.ui.util.AppNotificationManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        CurrencyPreferences.load(this)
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

    val membershipRepository = remember(user.uid) {
        ShopMembershipRepository(FirestoreProvider.getDatabase(appContext), appContext)
    }

    var resolutionState by remember(user.uid) {
        mutableStateOf<ShopResolutionState>(ShopResolutionState.Loading)
    }
    var retryTrigger by remember(user.uid) { mutableIntStateOf(0) }
    var isCreatingShop by remember(user.uid) { mutableStateOf(false) }

    LaunchedEffect(user.uid, retryTrigger) {
        resolutionState = ShopResolutionState.Loading
        resolutionState = membershipRepository.resolveOrBootstrapSession(user)
    }

    when (val state = resolutionState) {
        ShopResolutionState.Loading -> {
            ShopResolutionCardShell {
                CircularProgressIndicator(color = EmeraldPrimary)
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "جاري التحقق من صلاحيات الحساب والمزامنة...",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = user.email.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        is ShopResolutionState.NeedsOnboarding -> {
            ShopResolutionCardShell {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = CircleShape,
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Storefront,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
                Text(
                    text = "ربط الحساب بالمتجر",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = state.infoMessage ?: "لم يتم ربط هذا البريد بمتجر بعد.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.email,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }

                Button(
                    onClick = { retryTrigger++ },
                    enabled = !isCreatingShop,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("retry_check_invite_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = "إعادة التحقق من دعوة المدير (كاشير)",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }

                OutlinedButton(
                    onClick = {
                        isCreatingShop = true
                        scope.launch {
                            val result = membershipRepository.createNewShopAsManager(user)
                            isCreatingShop = false
                            resolutionState = result.fold(
                                onSuccess = { ShopResolutionState.Active(it) },
                                onFailure = { ShopResolutionState.Error(it.message ?: "تعذر إنشاء المتجر") }
                            )
                        }
                    },
                    enabled = !isCreatingShop,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("create_new_shop_button")
                ) {
                    if (isCreatingShop) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    } else {
                        Text(
                            text = "إنشاء متجر جديد كمدير",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }

                TextButton(
                    onClick = { scope.launch { EmailAuthHelper.signOut() } },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("تسجيل الخروج", color = WarningAmber)
                }
            }
        }

        is ShopResolutionState.Revoked -> {
            ShopResolutionCardShell {
                Icon(
                    imageVector = Icons.Filled.Block,
                    contentDescription = null,
                    tint = AlertError,
                    modifier = Modifier.size(48.dp)
                )
                Text(
                    text = "تم إيقاف صلاحية الحساب",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = AlertError
                )
                Text(
                    text = state.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = { retryTrigger++ },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("إعادة التحقق")
                }
                OutlinedButton(
                    onClick = { scope.launch { EmailAuthHelper.signOut() } },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("تسجيل الخروج", color = AlertError)
                }
            }
        }

        is ShopResolutionState.Error -> {
            val isQuotaError = state.message == FirestoreErrorHandler.QUOTA_EXCEEDED_MESSAGE_AR
            val offlineFallbackSession = remember(user.uid, state.message) {
                if (isQuotaError) membershipRepository.loadOfflineFallbackSession(user) else null
            }
            ShopResolutionCardShell {
                Icon(
                    imageVector = if (isQuotaError) Icons.Filled.CloudOff else Icons.Filled.ErrorOutline,
                    contentDescription = if (isQuotaError) "تجاوز الحد اليومي" else "خطأ في التحميل",
                    tint = if (isQuotaError) WarningAmber else AlertError,
                    modifier = Modifier.size(48.dp)
                )
                Text(
                    text = if (isQuotaError) "تم تجاوز الحد اليومي المجاني" else "تعذر تحميل بيانات المتجر",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = when {
                        isQuotaError && offlineFallbackSession != null ->
                            "يمكنك المتابعة الآن لتصفح البيانات المحفوظة محلياً على هذا الجهاز، وستتم المزامنة تلقائياً بعد تجدد الحصة."
                        isQuotaError ->
                            "لا توجد بيانات متجر محفوظة محلياً لهذا الحساب على هذا الجهاز بعد. يرجى إعادة المحاولة بعد تجدد الحصة اليومية."
                        else -> state.message
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (offlineFallbackSession != null) {
                    Button(
                        onClick = {
                            FirestoreErrorHandler.markQuotaExceeded()
                            resolutionState = ShopResolutionState.Active(offlineFallbackSession)
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("browse_offline_cache_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudOff,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = "التصفح من الذاكرة المحلية",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            FirestoreErrorHandler.clearQuotaExceeded()
                            retryTrigger++
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("quota_retry_button")
                    ) {
                        Text("إعادة المحاولة")
                    }
                } else {
                    Button(
                        onClick = {
                            FirestoreErrorHandler.clearQuotaExceeded()
                            retryTrigger++
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("quota_retry_button")
                    ) {
                        Text("إعادة المحاولة")
                    }
                }
                TextButton(
                    onClick = { scope.launch { EmailAuthHelper.signOut() } },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("تسجيل الخروج", color = WarningAmber)
                }
            }
        }

        is ShopResolutionState.Active -> {
            val session = state.session
            key("${session.userId}:${session.shopId}:${session.role}") {
                ShopWorkspaceHost(
                    shopSession = session,
                    membershipRepository = membershipRepository,
                    aiViewModel = aiViewModel
                )
            }
        }
    }
}

@Composable
private fun ShopResolutionCardShell(
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .emeraldAmbientBackdrop()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun ShopWorkspaceHost(
    shopSession: ShopSession,
    membershipRepository: ShopMembershipRepository,
    aiViewModel: StoreAiViewModel
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val scope = rememberCoroutineScope()

    val viewModel: StoreViewModel = viewModel(
        key = "${shopSession.userId}:${shopSession.shopId}:${shopSession.role}",
        factory = viewModelFactory {
            initializer {
                val networkMonitor = NetworkSyncMonitor(appContext)
                val imageStorage = ProductImageStorage(appContext)
                val devicePinLock = DevicePinLockStorage(appContext)
                val repository = FirestoreStoreRepository(
                    db = FirestoreProvider.getDatabase(appContext),
                    shopId = shopSession.shopId,
                    userId = shopSession.userId,
                    userRole = shopSession.role,
                    imageStorage = imageStorage,
                    isOnlineProvider = { networkMonitor.isOnline.value },
                    offlineProductsCache = OfflineProductsCache(appContext.filesDir),
                    offlineProductsFallbackProvider = if (shopSession.role == UserRole.MANAGER && shopSession.shopId == shopSession.userId) {
                        {
                            withContext(Dispatchers.IO) {
                                runCatching {
                                    StoreDatabase.getInstance(appContext).productDao().getAllProducts().first()
                                }.getOrDefault(emptyList())
                            }
                        }
                    } else null
                )
                StoreViewModel(
                    repository = repository,
                    shopSession = shopSession,
                    imageStorage = imageStorage,
                    networkMonitor = networkMonitor,
                    devicePinLock = devicePinLock,
                    membershipRepository = membershipRepository,
                    legacyLocalProductsProvider = {
                        withContext(Dispatchers.IO) {
                            runCatching {
                                StoreDatabase.getInstance(appContext).productDao().getAllProducts().first()
                            }.getOrDefault(emptyList())
                        }
                    },
                    localProductDeleter = { deleted ->
                        withContext(Dispatchers.IO) {
                            val dao = StoreDatabase.getInstance(appContext).productDao()
                            dao.deleteProductById(deleted.id)
                            dao.deleteProductByBarcodeOrName(
                                barcode = deleted.barcode.trim(),
                                name = deleted.name.trim()
                            )
                        }
                    },
                    localClearAllCallback = {
                        StoreDatabase.getInstance(appContext).clearAllData()
                    }
                )
            }
        }
    )

    val needsPinSetup by viewModel.needsPinSetup.collectAsStateWithLifecycle()
    val isDeviceUnlocked by viewModel.isDeviceUnlocked.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    if (needsPinSetup || !isDeviceUnlocked) {
        PinLoginScreen(
            shopSession = shopSession,
            needsPinSetup = needsPinSetup,
            syncStatus = uiState.syncStatus,
            onSetupPersonalPin = viewModel::setupPersonalPin,
            onUnlockWithPersonalPin = viewModel::unlockWithPersonalPin,
            onSignOutAccount = {
                scope.launch {
                    viewModel.lockDevice()
                    EmailAuthHelper.signOut()
                }
            }
        )
    } else {
        AlmasnaaStoreApp(
            shopSession = shopSession,
            viewModel = viewModel,
            aiViewModel = aiViewModel,
            onSignOutAccount = {
                scope.launch {
                    viewModel.lockDevice()
                    EmailAuthHelper.signOut()
                }
            }
        )
    }
}

@Composable
fun AlmasnaaStoreApp(
    shopSession: ShopSession,
    viewModel: StoreViewModel,
    aiViewModel: StoreAiViewModel,
    onSignOutAccount: () -> Unit
) {
    val activeRole = shopSession.role
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val shopMembers by viewModel.shopMembers.collectAsStateWithLifecycle()
    val shopInvites by viewModel.shopInvites.collectAsStateWithLifecycle()
    val lastSaleResult by viewModel.lastSaleResult.collectAsStateWithLifecycle()
    val lastInvoiceResult by viewModel.lastInvoiceResult.collectAsStateWithLifecycle()
    val activeReceipt by viewModel.activeReceipt.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val undoEvent by viewModel.undoEvent.collectAsStateWithLifecycle()
    val isResettingData by viewModel.isResettingData.collectAsStateWithLifecycle()
    val resetProgress by viewModel.resetProgress.collectAsStateWithLifecycle()
    val aiUiState by aiViewModel.uiState.collectAsStateWithLifecycle()
    val aiMessages by aiViewModel.messages.collectAsStateWithLifecycle()
    val isQuotaExceeded by FirestoreErrorHandler.isQuotaExceeded.collectAsStateWithLifecycle()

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

    LaunchedEffect(undoEvent?.id) {
        val event = undoEvent ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = event.message,
            actionLabel = event.actionLabel,
            duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed) {
            when (event.type) {
                UndoEventType.DELETE_PRODUCT -> viewModel.undoDeleteProduct()
                UndoEventType.CANCEL_ORDER -> viewModel.undoCancelOrder()
            }
        }
        viewModel.dismissUndoEvent()
    }

    val context = LocalContext.current
    val notificationPrefs = remember(context) { SaleNotificationPrefsStore(context) }
    var notificationsInitialized by remember(shopSession.shopId, shopSession.userId) {
        mutableStateOf(notificationPrefs.isInitialized(shopSession.shopId, shopSession.userId))
    }
    var readNotificationKeys by remember(shopSession.shopId, shopSession.userId) {
        mutableStateOf(notificationPrefs.loadReadKeys(shopSession.shopId, shopSession.userId))
    }
    var clearedNotificationKeys by remember(shopSession.shopId, shopSession.userId) {
        mutableStateOf(notificationPrefs.loadClearedKeys(shopSession.shopId, shopSession.userId))
    }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var highlightedUnreadKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    val visibleReturnNotifications = if (activeRole == UserRole.MANAGER) uiState.saleReturns else emptyList()
    val saleNotifications = remember(uiState.shopSales, uiState.allProducts, clearedNotificationKeys, visibleReturnNotifications) {
        SaleNotificationsMapper.buildNotifications(
            sales = uiState.shopSales,
            products = uiState.allProducts,
            clearedKeys = clearedNotificationKeys,
            saleReturns = visibleReturnNotifications
        )
    }

    LaunchedEffect(uiState.shopSales, uiState.saleReturns, notificationsInitialized, uiState.syncStatus) {
        if (!notificationsInitialized && (uiState.shopSales.isNotEmpty() || uiState.saleReturns.isNotEmpty() || uiState.syncStatus == CloudSyncStatus.SYNCED)) {
            val initialRead = uiState.shopSales
                .asSequence()
                .filter { it.quantitySold > 0 }
                .map { SaleNotificationsMapper.notificationKey(it) }
                .toSet() + uiState.saleReturns
                .asSequence()
                .map { SaleNotificationsMapper.returnNotificationKey(it) }
                .toSet()
            readNotificationKeys = readNotificationKeys + initialRead
            notificationsInitialized = true
            notificationPrefs.saveReadKeys(
                shopId = shopSession.shopId,
                userId = shopSession.userId,
                keys = readNotificationKeys,
                initialized = true
            )
        }
    }

    val unreadNotificationsCount = remember(saleNotifications, readNotificationKeys, notificationsInitialized) {
        if (!notificationsInitialized) 0 else SaleNotificationsMapper.countUnread(saleNotifications, readNotificationKeys)
    }

    val openNotificationsSheet: () -> Unit = {
        val currentKeys = saleNotifications.map { it.key }.toSet()
        highlightedUnreadKeys = currentKeys - readNotificationKeys
        val mergedRead = readNotificationKeys + currentKeys
        readNotificationKeys = mergedRead
        notificationsInitialized = true
        notificationPrefs.saveReadKeys(
            shopId = shopSession.shopId,
            userId = shopSession.userId,
            keys = mergedRead,
            initialized = true
        )
        showNotificationsSheet = true
    }

    var showSettingsScreen by remember { mutableStateOf(false) }
    var showExpensesScreen by remember { mutableStateOf(false) }
    var isSavingExpense by remember { mutableStateOf(false) }
    var showCashierAiScreen by remember { mutableStateOf(false) }
    var showManagerHandoversScreen by remember { mutableStateOf(false) }
    val appScope = rememberCoroutineScope()

    val expensesRepository = remember(shopSession.shopId, shopSession.userId, activeRole) {
        FirestoreExpensesRepository(
            context = context.applicationContext,
            db = FirestoreProvider.getDatabase(context.applicationContext),
            shopId = shopSession.shopId,
            userId = shopSession.userId,
            userDisplayName = shopSession.displayName.ifBlank { shopSession.email },
            isManager = activeRole == UserRole.MANAGER
        )
    }
    val shouldObserveExpensesLive = activeRole == UserRole.MANAGER &&
        (showExpensesScreen || selectedTab == AppTab.PROFIT_TABLE)
    val expenses by remember(expensesRepository, shouldObserveExpensesLive) {
        if (shouldObserveExpensesLive) {
            expensesRepository.observeExpenses()
        } else {
            flowOf(expensesRepository.loadCachedExpenses())
        }
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    LaunchedEffect(uiState.allProducts.size, uiState.overdueDebtsCount, uiState.syncStatus) {
        if (uiState.allProducts.isNotEmpty() || uiState.overdueDebtsCount > 0 || uiState.syncStatus == CloudSyncStatus.SYNCED) {
            val notifPrefs = AppNotificationManager.loadPreferences(context)
            val lowCount = uiState.allProducts.count { it.stockQuantity <= notifPrefs.lowStockThreshold }
            val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            AppNotificationManager.notifyDailySummaryIfNeeded(
                context = context.applicationContext,
                shopName = shopSession.shopName,
                lowStockCount = lowCount,
                overdueDebtsCount = uiState.overdueDebtsCount,
                todayKey = todayKey
            )
        }
    }

    LaunchedEffect(shopSession.userId, activeRole.canViewProfits) {
        aiViewModel.syncSession(shopSession.userId, activeRole.canViewProfits)
    }
    var showCashierStatementScreen by remember { mutableStateOf(false) }
    var showSoldProductsScreen by remember { mutableStateOf(false) }
    var showPurchaseInvoiceScreen by remember { mutableStateOf(false) }
    var showReconciliationScreen by remember { mutableStateOf(false) }
    var showSaleReturnScreen by remember { mutableStateOf(false) }
    var preselectedReturnInvoice by remember { mutableStateOf<InvoiceWithItems?>(null) }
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

    BackHandler(enabled = showExpensesScreen && !showSettingsScreen) {
        showExpensesScreen = false
    }

    BackHandler(enabled = showSaleReturnScreen && !showSettingsScreen && !showExpensesScreen) {
        showSaleReturnScreen = false
        preselectedReturnInvoice = null
    }

    BackHandler(enabled = showReconciliationScreen && !showSettingsScreen && !showExpensesScreen && !showSaleReturnScreen) {
        showReconciliationScreen = false
    }

    BackHandler(enabled = showPurchaseInvoiceScreen && !showSettingsScreen && !showExpensesScreen && !showReconciliationScreen && !showSaleReturnScreen) {
        showPurchaseInvoiceScreen = false
    }

    BackHandler(enabled = showCashierStatementScreen && !showSettingsScreen && !showExpensesScreen && !showPurchaseInvoiceScreen && !showReconciliationScreen && !showSaleReturnScreen) {
        showCashierStatementScreen = false
    }

    BackHandler(enabled = showSoldProductsScreen && !showSettingsScreen && !showExpensesScreen && !showCashierStatementScreen && !showPurchaseInvoiceScreen && !showReconciliationScreen && !showSaleReturnScreen) {
        showSoldProductsScreen = false
    }

    BackHandler(enabled = showManagerHandoversScreen && !showSettingsScreen && !showExpensesScreen && !showSoldProductsScreen && !showCashierStatementScreen && !showPurchaseInvoiceScreen && !showReconciliationScreen && !showSaleReturnScreen) {
        showManagerHandoversScreen = false
    }

    BackHandler(enabled = showSuppliersScreen && !showSettingsScreen && !showExpensesScreen && !showManagerHandoversScreen && !showSoldProductsScreen && !showCashierStatementScreen && !showPurchaseInvoiceScreen && !showReconciliationScreen && !showSaleReturnScreen) {
        showSuppliersScreen = false
    }

    BackHandler(enabled = showCashierAiScreen && !showSettingsScreen && !showExpensesScreen && !showSaleReturnScreen && !showReconciliationScreen && !showPurchaseInvoiceScreen && !showCashierStatementScreen && !showSoldProductsScreen && !showManagerHandoversScreen && !showSuppliersScreen) {
        showCashierAiScreen = false
    }

    BackHandler(
        enabled = !showSettingsScreen && !showExpensesScreen && !showCashierAiScreen && !showSuppliersScreen && !showManagerHandoversScreen && !showSoldProductsScreen && !showCashierStatementScreen && !showPurchaseInvoiceScreen && !showReconciliationScreen && !showSaleReturnScreen &&
            allowedTabs.isNotEmpty() && selectedTab != allowedTabs.first()
    ) {
        viewModel.selectTab(allowedTabs.first())
    }

    val imagePreviewController = remember { ProductImagePreviewController() }

    CompositionLocalProvider(LocalProductImagePreview provides imagePreviewController) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 840.dp

        val receiptToShow = activeReceipt
        when {
            receiptToShow != null -> {
                val productsById = remember(uiState.allProducts) {
                    uiState.allProducts.associateBy { it.id }
                }
                SaleReceiptScreen(
                    invoiceWithItems = receiptToShow,
                    shopName = shopSession.shopName,
                    productsById = productsById,
                    saleReturns = uiState.saleReturns,
                    onClose = viewModel::closeReceipt,
                    onStatusMessage = viewModel::showStatusMessage
                )
            }

            showProductForm && activeRole.canManageInventory -> {
                AddProductScreen(
                    existingProduct = editingProduct,
                    canEditWholesaleCost = true,
                    allProducts = uiState.allProducts,
                    shopCategories = uiState.shopCategories,
                    onAddShopCategory = viewModel::addShopCategory,
                    onSaveProduct = { name, categoryName, wholesale, retail, wholesaleSalePrice, stock, barcode, pickedUri, removeExisting, packSize, packPrice, unit, description, isAvailable, onResult ->
                        viewModel.saveProduct(
                            existingProduct = editingProduct,
                            name = name,
                            categoryName = categoryName,
                            wholesalePrice = wholesale,
                            retailPrice = retail,
                            stockQuantity = stock,
                            barcode = barcode,
                            pickedPhotoUri = pickedUri,
                            removeExistingPhoto = removeExisting,
                            packSize = packSize,
                            packPrice = packPrice,
                            wholesaleSalePrice = wholesaleSalePrice,
                            unit = unit,
                            description = description,
                            isAvailableForSale = isAvailable,
                            navigateToSalesOnCreate = false,
                            onResult = { result ->
                                onResult(result)
                                if (result.isSuccess && editingProduct != null) {
                                    showProductForm = false
                                    editingProduct = null
                                }
                            }
                        )
                    },
                    onCancel = {
                        showProductForm = false
                        editingProduct = null
                    },
                    onShowMessage = viewModel::showStatusMessage
                )
            }

            showPurchaseInvoiceScreen && activeRole.canManageInventory -> {
                PurchaseInvoiceScreen(
                    uiState = uiState,
                    onAddShopCategory = viewModel::addShopCategory,
                    onImportInvoice = viewModel::importPurchaseInvoice,
                    onDeleteInvoice = viewModel::deletePurchaseInvoice,
                    onBackClick = { showPurchaseInvoiceScreen = false }
                )
            }

            showReconciliationScreen && activeRole.canManageInventory -> {
                InventoryReconciliationScreen(
                    uiState = uiState,
                    shopName = shopSession.shopName,
                    isManager = activeRole == UserRole.MANAGER && activeRole.canManageInventory,
                    onSaveDraft = viewModel::saveReconciliationDraft,
                    onDeleteDraft = viewModel::deleteReconciliationDraft,
                    onApprove = viewModel::approveReconciliation,
                    onShowMessage = viewModel::showStatusMessage,
                    onBackClick = { showReconciliationScreen = false }
                )
            }

            showSaleReturnScreen -> {
                SaleReturnScreen(
                    uiState = uiState,
                    actorName = shopSession.displayName.ifBlank { shopSession.email },
                    isManager = activeRole == UserRole.MANAGER,
                    initialInvoice = preselectedReturnInvoice,
                    snackbarHostState = snackbarHostState,
                    onCreateReturn = viewModel::createSaleReturn,
                    onVoidReturn = viewModel::voidSaleReturn,
                    onShowMessage = viewModel::showStatusMessage,
                    onBackClick = {
                        showSaleReturnScreen = false
                        preselectedReturnInvoice = null
                    }
                )
            }

            showSoldProductsScreen -> {
                SoldProductsScreen(
                    uiState = uiState,
                    isManager = activeRole == UserRole.MANAGER,
                    currentUserDisplayName = shopSession.displayName.ifBlank { shopSession.email },
                    shopName = shopSession.shopName,
                    onBackClick = { showSoldProductsScreen = false }
                )
            }

            showExpensesScreen && activeRole == UserRole.MANAGER -> {
                ExpensesScreen(
                    expenses = expenses,
                    shopName = shopSession.shopName,
                    isSaving = isSavingExpense,
                    onAddExpense = { title, category, amount, notes, onDone ->
                        isSavingExpense = true
                        appScope.launch {
                            val result = expensesRepository.addExpense(
                                title = title,
                                category = category,
                                amount = amount,
                                notes = notes
                            )
                            isSavingExpense = false
                            result.onSuccess {
                                viewModel.showStatusMessage("تم تسجيل المصروف بنجاح")
                            }.onFailure { err ->
                                viewModel.showStatusMessage(err.message ?: "تعذّر حفظ المصروف")
                            }
                            onDone(result)
                        }
                    },
                    onDeleteExpense = { expenseId, onDone ->
                        appScope.launch {
                            val result = expensesRepository.deleteExpense(expenseId)
                            result.onSuccess {
                                viewModel.showStatusMessage("تم حذف المصروف")
                            }.onFailure { err ->
                                viewModel.showStatusMessage(err.message ?: "تعذّر حذف المصروف")
                            }
                            onDone(result)
                        }
                    },
                    onBackClick = { showExpensesScreen = false }
                )
            }

            showSettingsScreen && activeRole.canAccessSettings -> {
                SettingsScreen(
                    shopSession = shopSession,
                    syncStatus = uiState.syncStatus,
                    shopMembers = shopMembers,
                    shopInvites = shopInvites,
                    snackbarHostState = snackbarHostState,
                    onBackClick = { showSettingsScreen = false },
                    onLockDeviceClick = {
                        showSettingsScreen = false
                        viewModel.lockDevice()
                    },
                    onChangePersonalPin = viewModel::changePersonalPin,
                    onInviteCashier = viewModel::inviteCashier,
                    onRevokeInvite = viewModel::revokeInvite,
                    onRemoveMember = viewModel::removeMember,
                    onSignOutAccountClick = {
                        showSettingsScreen = false
                        onSignOutAccount()
                    },
                    isOwner = viewModel.isOwner,
                    dataCounts = viewModel.currentDataCounts(),
                    isResettingData = isResettingData,
                    resetProgress = resetProgress,
                    onExportBackupJson = viewModel::exportBackupJson,
                    onImportBackupJson = viewModel::importBackupJson,
                    onResetAllData = viewModel::resetAllShopData,
                    stockAdjustments = uiState.stockAdjustments,
                    onShowMessage = viewModel::showStatusMessage
                )
            }

            showSuppliersScreen && activeRole.canManageSuppliers -> {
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

            showCashierStatementScreen -> {
                CashierStatementScreen(
                    uiState = uiState,
                    cashierName = shopSession.displayName.ifBlank { shopSession.email },
                    isManager = activeRole == UserRole.MANAGER,
                    shopName = shopSession.shopName,
                    currentUserId = shopSession.userId,
                    showBackButton = true,
                    snackbarHostState = snackbarHostState,
                    onBackClick = { showCashierStatementScreen = false },
                    onOpenReceipt = viewModel::openReceipt,
                    onCloseStatement = viewModel::closeCashierStatement
                )
            }

            showManagerHandoversScreen && activeRole.canManageTeam -> {
                ManagerCashHandoversScreen(
                    uiState = uiState,
                    snackbarHostState = snackbarHostState,
                    onBackClick = { showManagerHandoversScreen = false },
                    onConfirmHandover = viewModel::confirmCashHandover,
                    onRejectHandover = viewModel::rejectCashHandover,
                    onOpenCashierStatementClick = { showCashierStatementScreen = true }
                )
            }

            showCashierAiScreen -> {
                AiAssistantScreen(
                    storeState = uiState,
                    aiUiState = aiUiState,
                    messages = aiMessages,
                    onSendPrompt = { prompt ->
                        aiViewModel.sendMessage(
                            userPrompt = prompt,
                            storeState = uiState,
                            isNetworkAvailable = isInternetAvailable(context.applicationContext),
                            canViewProfits = activeRole.canViewProfits
                        )
                    },
                    onClearChat = aiViewModel::clearConversation,
                    onDismissError = aiViewModel::dismissError,
                    canViewProfits = activeRole.canViewProfits,
                    showBackButton = true,
                    onBackClick = { showCashierAiScreen = false }
                )
            }

            else -> {
                val showFab = when (selectedTab) {
                    AppTab.INVENTORY, AppTab.PROFIT_TABLE -> activeRole.canManageInventory
                    AppTab.DEBTS -> activeRole.canManageDebts
                    AppTab.SALES,
                    AppTab.AI_ASSISTANT,
                    AppTab.CASHIER_ADD_PRODUCT,
                    AppTab.CASHIER_STATEMENT,
                    AppTab.CASHIER_HANDOVER -> false
                }

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    topBar = {
                        StoreRoleTopBar(
                            activeRole = activeRole,
                            syncStatus = uiState.syncStatus,
                            onOpenSettingsClick = {
                                if (activeRole.canAccessSettings) {
                                    showSettingsScreen = true
                                }
                            },
                            onLockDeviceClick = { viewModel.lockDevice() },
                            onSignOutClick = onSignOutAccount,
                            pendingHandoversCount = uiState.pendingCashHandoversCount,
                            onOpenHandoversClick = {
                                if (activeRole.canManageTeam) {
                                    showManagerHandoversScreen = true
                                }
                            },
                            unreadNotificationsCount = unreadNotificationsCount,
                            onOpenNotificationsClick = openNotificationsSheet,
                            onOpenAiAssistantClick = { showCashierAiScreen = true }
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
                                pendingHandoversCount = uiState.pendingCashHandoversCount,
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
                                    } else if (activeRole.canManageInventory) {
                                        editingProduct = null
                                        showProductForm = true
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                containerColor = BrandOrange,
                                contentColor = Color.White,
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
                                pendingHandoversCount = uiState.pendingCashHandoversCount,
                                onSelectTab = viewModel::selectTab
                            )
                        }

                        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            if (isQuotaExceeded) {
                                Surface(
                                    color = WarningAmber.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 6.dp)
                                        .testTag("quota_exceeded_browse_banner")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CloudOff,
                                            contentDescription = "تجاوز الحد اليومي",
                                            tint = WarningAmber,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = if (uiState.allProducts.isEmpty()) {
                                                "تم تجاوز الحد اليومي في Firebase — لا توجد نسخة محلية للمنتجات على هذا الجهاز بعد"
                                            } else {
                                                "تجاوز الحد اليومي — يتم التصفح من البيانات المحفوظة محلياً"
                                            },
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = { FirestoreErrorHandler.clearQuotaExceeded() },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("quota_banner_retry_button")
                                        ) {
                                            Text(
                                                text = "تحديث",
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                color = WarningAmber
                                            )
                                        }
                                    }
                                }
                            }

                            if (activeRole == UserRole.MANAGER && uiState.pendingCashHandoversCount > 0) {
                                Surface(
                                    onClick = { showManagerHandoversScreen = true },
                                    color = WarningAmber.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.55f)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                        .heightIn(min = 48.dp)
                                        .testTag("manager_pending_handovers_banner")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AccountBalance,
                                            contentDescription = null,
                                            tint = WarningAmber,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = "لديك ${uiState.pendingCashHandoversCount} طلب تسليم نقدية بانتظار تأكيد الاستلام — اضغط للمراجعة",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
                                        if (activeRole.canManageInventory) {
                                            InventoryScreen(
                                                uiState = uiState,
                                                lastSaleResult = lastSaleResult,
                                                onDismissSaleBanner = viewModel::dismissSaleBanner,
                                                onSearchQueryChange = viewModel::updateSearchQuery,
                                                onCategoryFilterSelected = viewModel::selectCategoryFilter,
                                                onCategoryNameSelected = viewModel::selectInventoryCategoryName,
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
                                                },
                                                onOpenSoldProductsClick = {
                                                    showSoldProductsScreen = true
                                                },
                                                onAddFromInvoiceClick = {
                                                    showPurchaseInvoiceScreen = true
                                                },
                                                onOpenReconciliationClick = {
                                                    showReconciliationScreen = true
                                                }
                                            )
                                        }
                                    }

                                    AppTab.SALES -> {
                                        SalesScreen(
                                            uiState = uiState,
                                            shopName = shopSession.shopName,
                                            cashierName = shopSession.displayName.ifBlank { shopSession.email },
                                            lastInvoiceResult = lastInvoiceResult,
                                            onDismissInvoiceBanner = viewModel::dismissInvoiceBanner,
                                            onAddToCart = viewModel::addToCart,
                                            onDecrementCartItem = viewModel::decrementCartItem,
                                            onRemoveFromCart = viewModel::removeFromCart,
                                            onToggleCartPackMode = viewModel::toggleCartItemPackMode,
                                            onSetCartItemPriceType = viewModel::setCartItemPriceType,
                                            onScanBarcode = viewModel::addByBarcode,
                                            onDiscountChange = viewModel::updateCartDiscount,
                                            onClearCart = viewModel::clearCart,
                                            onCancelOrder = viewModel::cancelOrderWithUndo,
                                            onSubmitInvoice = viewModel::submitCartInvoice,
                                            onOpenReceipt = viewModel::openReceipt,
                                            onDeleteInvoice = { invoiceId ->
                                                if (activeRole.canDeleteRecords) {
                                                    viewModel.deleteInvoice(invoiceId)
                                                } else {
                                                    viewModel.showStatusMessage("الحذف متاح للمدير فقط")
                                                }
                                            },
                                            canDeleteRecords = activeRole.canDeleteRecords,
                                            onOpenSoldProductsClick = {
                                                showSoldProductsScreen = true
                                            },
                                            onOpenReturnScreen = { invoice ->
                                                preselectedReturnInvoice = invoice
                                                showSaleReturnScreen = true
                                            },
                                            onDirectSellProduct = { product, cb ->
                                                viewModel.directSellOneUnit(product = product, onResult = cb)
                                            },
                                            onDirectSellProductWithPayment = { product, customerName, customerPhone, cashPaidNow, cb ->
                                                viewModel.directSellOneUnit(
                                                    product = product,
                                                    debtCustomerName = customerName,
                                                    debtCustomerPhone = customerPhone,
                                                    cashPaidNow = cashPaidNow,
                                                    onResult = cb
                                                )
                                            },
                                            onSubmitInvoiceWithPayment = { customerName, recordAsDebt, dueDateMillis, notes, customerPhone, cashPaidNow ->
                                                viewModel.submitCartInvoice(
                                                    customerName = customerName,
                                                    recordAsDebt = recordAsDebt,
                                                    dueDateMillis = dueDateMillis,
                                                    notes = notes,
                                                    customerPhone = customerPhone,
                                                    cashPaidNow = cashPaidNow
                                                )
                                            }
                                        )
                                    }

                                    AppTab.PROFIT_TABLE -> {
                                        if (activeRole.canViewProfits) {
                                            ProfitTableScreen(
                                                uiState = uiState,
                                                shopName = shopSession.shopName,
                                                expenses = expenses,
                                                onOpenExpenses = if (activeRole == UserRole.MANAGER) {
                                                    { showExpensesScreen = true }
                                                } else null,
                                                onAddProductClick = {
                                                    editingProduct = null
                                                    showProductForm = true
                                                },
                                                onSellProductClick = { sellingProduct = it },
                                                onEditProductClick = { product ->
                                                    editingProduct = product
                                                    showProductForm = true
                                                },
                                                onOpenCashierStatement = {
                                                    showCashierStatementScreen = true
                                                }
                                            )
                                        }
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
                                                if (activeRole.canManageInventory) {
                                                    editingDebt = debt
                                                    showDebtForm = true
                                                } else {
                                                    viewModel.showStatusMessage("تعديل أصل الدين متاح للمدير فقط")
                                                }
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
                                            onOpenSuppliersClick = {
                                                if (activeRole.canManageSuppliers) {
                                                    showSuppliersScreen = true
                                                }
                                            },
                                            onOpenCashierStatementClick = {
                                                showCashierStatementScreen = true
                                            },
                                            canViewProfits = activeRole.canViewProfits,
                                            canManageSuppliers = activeRole.canManageSuppliers,
                                            canDeleteRecords = activeRole.canDeleteRecords,
                                            canEditDebt = activeRole.canManageInventory,
                                            shopName = shopSession.shopName
                                        )
                                    }

                                    AppTab.AI_ASSISTANT -> {
                                        AiAssistantScreen(
                                            storeState = uiState,
                                            aiUiState = aiUiState,
                                            messages = aiMessages,
                                            onSendPrompt = { prompt ->
                                                aiViewModel.sendMessage(
                                                    userPrompt = prompt,
                                                    storeState = uiState,
                                                    isNetworkAvailable = isInternetAvailable(context.applicationContext),
                                                    canViewProfits = activeRole.canViewProfits
                                                )
                                            },
                                            onClearChat = aiViewModel::clearConversation,
                                            onDismissError = aiViewModel::dismissError,
                                            canViewProfits = activeRole.canViewProfits
                                        )
                                    }

                                    AppTab.CASHIER_ADD_PRODUCT -> {
                                        AddProductScreen(
                                            existingProduct = null,
                                            canEditWholesaleCost = false,
                                            allProducts = uiState.allProducts,
                                            shopCategories = uiState.shopCategories,
                                            cashierAddedProducts = uiState.cashierAddedProducts,
                                            applySystemBarPadding = false,
                                            onAddShopCategory = viewModel::addShopCategory,
                                            onSaveProduct = { name, categoryName, wholesale, retail, wholesaleSalePrice, stock, barcode, pickedUri, _, packSize, packPrice, unit, description, isAvailable, onResult ->
                                                val unifiedWholesale = maxOf(wholesale, wholesaleSalePrice)
                                                viewModel.addProductByCashier(
                                                    name = name,
                                                    categoryName = categoryName,
                                                    retailPrice = retail,
                                                    stockQuantity = stock,
                                                    barcode = barcode,
                                                    pickedPhotoUri = pickedUri,
                                                    packSize = packSize,
                                                    packPrice = packPrice,
                                                    wholesaleSalePrice = unifiedWholesale,
                                                    wholesalePrice = unifiedWholesale,
                                                    unit = unit,
                                                    description = description,
                                                    isAvailableForSale = isAvailable,
                                                    navigateToSalesOnSuccess = false,
                                                    onResult = onResult
                                                )
                                            },
                                            onUpdateCashierOwnStock = { product, newStock ->
                                                viewModel.updateCashierOwnProductStock(product, newStock)
                                            },
                                            onCancel = {
                                                viewModel.selectTab(AppTab.SALES)
                                            },
                                            onShowMessage = viewModel::showStatusMessage
                                        )
                                    }

                                    AppTab.CASHIER_STATEMENT -> {
                                        CashierStatementScreen(
                                            uiState = uiState,
                                            cashierName = shopSession.displayName.ifBlank { shopSession.email },
                                            isManager = activeRole == UserRole.MANAGER,
                                            shopName = shopSession.shopName,
                                            currentUserId = shopSession.userId,
                                            showBackButton = false,
                                            onOpenReceipt = viewModel::openReceipt,
                                            onCloseStatement = viewModel::closeCashierStatement
                                        )
                                    }

                                    AppTab.CASHIER_HANDOVER -> {
                                        CashierHandoverScreen(
                                            uiState = uiState,
                                            onSubmitHandover = viewModel::submitCashHandover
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

    // Dialogs (strictly gated by role permissions)

    if (showNotificationsSheet) {
        SaleNotificationsSheet(
            notifications = saleNotifications,
            highlightedUnreadKeys = highlightedUnreadKeys,
            onClearAll = {
                val currentKeys = saleNotifications.map { it.key }.toSet()
                val mergedCleared = clearedNotificationKeys + currentKeys
                val mergedRead = readNotificationKeys + currentKeys
                clearedNotificationKeys = mergedCleared
                readNotificationKeys = mergedRead
                highlightedUnreadKeys = emptySet()
                notificationPrefs.saveClearedKeys(
                    shopId = shopSession.shopId,
                    userId = shopSession.userId,
                    clearedKeys = mergedCleared,
                    readKeys = mergedRead
                )
            },
            onDismiss = {
                val currentKeys = saleNotifications.map { it.key }.toSet()
                val mergedRead = readNotificationKeys + currentKeys
                readNotificationKeys = mergedRead
                notificationPrefs.saveReadKeys(
                    shopId = shopSession.shopId,
                    userId = shopSession.userId,
                    keys = mergedRead,
                    initialized = true
                )
                highlightedUnreadKeys = emptySet()
                showNotificationsSheet = false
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
            title = "حذف المنتج",
            message = "هل أنت متأكد من حذف هذا المنتج؟\n\"${product.name}\"",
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

    if (showSupplierForm && activeRole.canManageSuppliers) {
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

    if (showSupplierDebtForm && activeRole.canManageSuppliers) {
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

    imagePreviewController.activePreview?.let { previewData ->
        ProductImagePreviewDialog(
            data = previewData,
            onDismiss = imagePreviewController::close
        )
    }
    }
}

private fun isInternetAvailable(context: Context): Boolean = runCatching {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return@runCatching false
    val network = cm.activeNetwork ?: return@runCatching false
    val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}.getOrDefault(false)
