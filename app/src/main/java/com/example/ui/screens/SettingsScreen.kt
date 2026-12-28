package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.BuildConfig
import com.example.ai.getAppCheckDebugToken
import com.example.ai.isValidAppCheckDebugToken
import com.example.ai.saveAppCheckDebugToken
import com.example.data.firebase.EmailAuthHelper
import com.example.data.firebase.PasswordResetResult
import com.example.data.model.CloudSyncStatus
import com.example.data.model.CurrencyConfig
import com.example.data.model.ShopInvite
import com.example.data.model.ShopMember
import com.example.data.model.ShopSession
import com.example.data.model.StockAdjustment
import com.example.data.model.UserRole
import com.example.data.repository.InviteCashierResult
import com.example.data.repository.ResetProgress
import com.example.data.repository.StoreDataCounts
import com.example.ui.components.BluetoothPrinterSettingsCard
import com.example.ui.components.MultiCurrencySettingsCard
import com.example.ui.components.SmartNotificationsSettingsCard
import com.example.ui.components.emeraldAmbientBackdrop
import com.example.ui.theme.AlertError
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.WarningAmber
import kotlinx.coroutines.launch
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    shopSession: ShopSession,
    syncStatus: CloudSyncStatus,
    shopMembers: List<ShopMember>,
    shopInvites: List<ShopInvite>,
    snackbarHostState: SnackbarHostState,
    onBackClick: () -> Unit,
    onLockDeviceClick: () -> Unit,
    onChangePersonalPin: (currentPin: String, newPin: String) -> String?,
    onInviteCashier: (
        email: String,
        name: String,
        password: String,
        onDone: (Result<InviteCashierResult>) -> Unit
    ) -> Unit,
    onRevokeInvite: (email: String) -> Unit,
    onRemoveMember: (ShopMember) -> Unit,
    onSignOutAccountClick: () -> Unit,
    isOwner: Boolean = false,
    dataCounts: StoreDataCounts = StoreDataCounts(),
    isResettingData: Boolean = false,
    resetProgress: ResetProgress? = null,
    onExportBackupJson: ((Result<String>) -> Unit) -> Unit = {},
    onImportBackupJson: (jsonContent: String, onResult: (Result<Int>) -> Unit) -> Unit = { _, _ -> },
    onResetAllData: ((Result<StoreDataCounts>) -> Unit) -> Unit = {},
    stockAdjustments: List<StockAdjustment> = emptyList(),
    onCurrencyChanged: (CurrencyConfig) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = !isResettingData) { onBackClick() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeRole = shopSession.role
    var showResetDialog by remember { mutableStateOf(false) }
    var showStockAuditDialog by remember { mutableStateOf(false) }
    var resetConfirmText by remember { mutableStateOf("") }
    var isExportingBackup by remember { mutableStateOf(false) }
    var isImportingBackup by remember { mutableStateOf(false) }
    var pendingBackupJson by remember { mutableStateOf<String?>(null) }
    var pendingRestoreJson by remember { mutableStateOf<String?>(null) }
    var pendingRestoreSummary by remember { mutableStateOf<String?>(null) }
    var resettingEmail by remember { mutableStateOf<String?>(null) }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val json = pendingBackupJson
        pendingBackupJson = null
        if (uri == null || json == null) {
            isExportingBackup = false
            return@rememberLauncherForActivityResult
        }
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(json.toByteArray(Charsets.UTF_8))
            } ?: error("تعذر فتح ملف الحفظ")
        }.onSuccess {
            onShowMessage("تم حفظ النسخة الاحتياطية بنجاح")
        }.onFailure { err ->
            onShowMessage("فشل حفظ النسخة الاحتياطية: ${err.localizedMessage ?: "خطأ غير معروف"}")
        }
        isExportingBackup = false
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val content = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("تعذر قراءة الملف المختار")
            val root = JSONObject(content)
            val cols = root.optJSONObject("collections")
                ?: error("صيغة ملف النسخة الاحتياطية غير صالحة")
            var totalRecords = 0
            val keys = cols.keys()
            while (keys.hasNext()) {
                totalRecords += cols.optJSONArray(keys.next())?.length() ?: 0
            }
            if (totalRecords <= 0) error("الملف لا يحتوي على أي سجلات للاستعادة")
            pendingRestoreJson = content
            pendingRestoreSummary = "سيتم استعادة $totalRecords سجل من ملف النسخة الاحتياطية (تُحدّث السجلات المطابقة وتُضاف المفقودة دون مسح حسابات الموظفين)."
        }.onFailure { err ->
            pendingRestoreJson = null
            pendingRestoreSummary = null
            onShowMessage(err.localizedMessage ?: "تعذر فتح ملف النسخة الاحتياطية")
        }
    }

    // Invite Employee Form State
    var employeeName by remember { mutableStateOf("") }
    var employeeEmail by remember { mutableStateOf("") }
    var employeePassword by remember { mutableStateOf("") }
    var showEmployeePassword by remember { mutableStateOf(false) }
    var isInviting by remember { mutableStateOf(false) }
    var inviteValidationError by remember { mutableStateOf<String?>(null) }
    var lastCreatedCredentials by remember { mutableStateOf<Pair<String, String>?>(null) }
    var memberPendingRemoval by remember { mutableStateOf<ShopMember?>(null) }

    // Personal Local PIN Change State
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmNewPin by remember { mutableStateOf("") }
    var showPins by remember { mutableStateOf(false) }
    var pinValidationError by remember { mutableStateOf<String?>(null) }

    val pendingInvites = remember(shopInvites) {
        shopInvites.filter { it.status == "pending" }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "إعدادات المدير والفريق",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "رجوع"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = modifier
                .fillMaxSize()
                .emeraldAmbientBackdrop()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                MultiCurrencySettingsCard(
                    onCurrencyChanged = onCurrencyChanged,
                    onShowMessage = onShowMessage
                )

                BluetoothPrinterSettingsCard(
                    shopName = shopSession.shopName,
                    onShowMessage = onShowMessage
                )

                SmartNotificationsSettingsCard(
                    shopName = shopSession.shopName,
                    onShowMessage = onShowMessage
                )

                // 1. Manager Account & Device Lock Card
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = CircleShape,
                                modifier = Modifier.size(50.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.AdminPanelSettings,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${shopSession.shopName} • ${activeRole.arabicTitle}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = shopSession.email,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "معرّف المتجر الموحّد: ${shopSession.shopId}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("settings_unified_shop_id")
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            activeRole.allowedTabs.forEach { tab ->
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(99.dp)
                                ) {
                                    Text(
                                        text = "✓ ${tab.title}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = onLockDeviceClick,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = WarningAmber,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("pin_logout_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(imageVector = Icons.Filled.Lock, contentDescription = null)
                                Text(
                                    text = "قفل الجهاز الآن",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }
                }

                // 2. Manager-Only Team Management (Invite & Revoke Cashiers)
                if (activeRole.canManageTeam) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("team_management_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Group,
                                    contentDescription = null,
                                    tint = EmeraldPrimary
                                )
                                Text(
                                    text = "إدارة الموظفين (الكاشير)",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Text(
                                text = "أضف اسم الموظف وبريده الإلكتروني وكلمة المرور لإنشاء حسابه مباشرة والدخول فوراً بصلاحية كاشير فقط (بيع وديون بدون أرباح أو حذف أو تعديل أسعار). يمكنك أيضاً ترك كلمة المرور فارغة ليُنشئها الموظف بنفسه.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            OutlinedTextField(
                                value = employeeName,
                                onValueChange = {
                                    employeeName = it
                                    inviteValidationError = null
                                },
                                label = { Text("اسم الموظف (اختياري)") },
                                placeholder = { Text("مثال: أحمد الكاشير") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Person,
                                        contentDescription = null,
                                        tint = EmeraldPrimary
                                    )
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("employee_name_input")
                            )

                            OutlinedTextField(
                                value = employeeEmail,
                                onValueChange = {
                                    employeeEmail = it
                                    inviteValidationError = null
                                },
                                label = { Text("البريد الإلكتروني للموظف") },
                                placeholder = { Text("cashier@example.com") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Email,
                                        contentDescription = null,
                                        tint = EmeraldPrimary
                                    )
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("employee_email_input")
                            )

                            OutlinedTextField(
                                value = employeePassword,
                                onValueChange = {
                                    employeePassword = it
                                    inviteValidationError = null
                                },
                                label = { Text("كلمة المرور للكاشير (لإنشاء الحساب مباشرة)") },
                                placeholder = { Text("6 أحرف أو أكثر") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = null,
                                        tint = EmeraldPrimary
                                    )
                                },
                                supportingText = {
                                    Text("ينشئ المدير حساب الكاشير بهذه الكلمة فوراً — لا تُحفظ كلمة المرور في قاعدة البيانات (اختيارية إن كان للبريد حساب مسبق)")
                                },
                                singleLine = true,
                                visualTransformation = if (showEmployeePassword) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                val chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789"
                                                val rng = SecureRandom()
                                                employeePassword = buildString(8) {
                                                    repeat(8) { append(chars[rng.nextInt(chars.length)]) }
                                                }
                                                showEmployeePassword = true
                                                inviteValidationError = null
                                            },
                                            modifier = Modifier.testTag("generate_employee_password_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Key,
                                                contentDescription = "توليد كلمة مرور عشوائية",
                                                tint = EmeraldPrimary
                                            )
                                        }
                                        IconButton(
                                            onClick = { showEmployeePassword = !showEmployeePassword },
                                            modifier = Modifier.testTag("toggle_employee_password_visibility")
                                        ) {
                                            Icon(
                                                imageVector = if (showEmployeePassword) {
                                                    Icons.Filled.VisibilityOff
                                                } else {
                                                    Icons.Filled.Visibility
                                                },
                                                contentDescription = if (showEmployeePassword) {
                                                    "إخفاء كلمة المرور"
                                                } else {
                                                    "إظهار كلمة المرور"
                                                }
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("employee_password_input")
                            )

                            if (inviteValidationError != null) {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = inviteValidationError.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            lastCreatedCredentials?.let { (createdEmail, createdPassword) ->
                                Surface(
                                    color = EmeraldPrimary.copy(alpha = 0.1f),
                                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cashier_credentials_created_card")
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.CheckCircle,
                                                    contentDescription = null,
                                                    tint = EmeraldPrimary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = "تم إنشاء حساب الكاشير بنجاح",
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    color = EmeraldPrimary
                                                )
                                            }
                                            IconButton(
                                                onClick = { lastCreatedCredentials = null }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Close,
                                                    contentDescription = "إغلاق",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "البريد: $createdEmail",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "كلمة المرور: $createdPassword",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "انسخ البيانات الآن وسلّمها للموظف — لن تظهر كلمة المرور مرة أخرى.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        OutlinedButton(
                                            onClick = {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                val text = "بيانات دخول الكاشير:\nالبريد الإلكتروني: $createdEmail\nكلمة المرور: $createdPassword"
                                                cm?.setPrimaryClip(ClipData.newPlainText("cashier_credentials", text))
                                                onShowMessage("تم نسخ بيانات دخول الكاشير")
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("copy_cashier_credentials_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.ContentCopy,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.size(6.dp))
                                            Text("نسخ بيانات الدخول")
                                        }
                                    }
                                }
                            }

                            Button(
                                onClick = {
                                    val trimmedEmail = employeeEmail.trim()
                                    val enteredPassword = employeePassword
                                    if (!trimmedEmail.contains("@") || !trimmedEmail.contains(".")) {
                                        inviteValidationError = "أدخل بريداً إلكترونياً صحيحاً للموظف"
                                        return@Button
                                    }
                                    if (enteredPassword.isNotEmpty() && enteredPassword.length < 6) {
                                        inviteValidationError = "كلمة المرور يجب أن تكون 6 أحرف على الأقل"
                                        return@Button
                                    }
                                    isInviting = true
                                    inviteValidationError = null
                                    onInviteCashier(trimmedEmail, employeeName.trim(), enteredPassword) { result ->
                                        isInviting = false
                                        if (result.isSuccess) {
                                            val info = result.getOrNull()
                                            lastCreatedCredentials = if (
                                                info?.authAccountCreated == true && enteredPassword.isNotEmpty()
                                            ) {
                                                info.email to enteredPassword
                                            } else {
                                                null
                                            }
                                            employeeEmail = ""
                                            employeeName = ""
                                            employeePassword = ""
                                            showEmployeePassword = false
                                            inviteValidationError = null
                                        } else {
                                            inviteValidationError = result.exceptionOrNull()?.message
                                        }
                                    }
                                },
                                enabled = !isInviting && employeeEmail.isNotBlank(),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldPrimary,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("invite_cashier_button")
                            ) {
                                if (isInviting) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.PersonAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text(
                                        text = "إضافة موظف كاشير",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                            Text(
                                text = "أعضاء المتجر (${shopMembers.size})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            if (shopMembers.isEmpty()) {
                                Text(
                                    text = "جاري تحميل قائمة الأعضاء...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                shopMembers.forEach { member ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = member.displayName.ifBlank { member.email },
                                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Surface(
                                                        color = if (member.role == UserRole.MANAGER) {
                                                            MaterialTheme.colorScheme.primaryContainer
                                                        } else {
                                                            MaterialTheme.colorScheme.secondaryContainer
                                                        },
                                                        shape = RoundedCornerShape(8.dp)
                                                    ) {
                                                        Text(
                                                            text = if (member.role == UserRole.MANAGER) "المدير" else "كاشير",
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                            color = if (member.role == UserRole.MANAGER) {
                                                                EmeraldPrimary
                                                            } else {
                                                                MaterialTheme.colorScheme.onSecondaryContainer
                                                            },
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = member.email,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }

                                            if (member.role != UserRole.MANAGER && member.uid != shopSession.userId) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    IconButton(
                                                        onClick = {
                                                            if (resettingEmail != null) return@IconButton
                                                            resettingEmail = member.email
                                                            scope.launch {
                                                                val res = EmailAuthHelper.sendPasswordResetEmail(member.email)
                                                                resettingEmail = null
                                                                when (res) {
                                                                    PasswordResetResult.Sent ->
                                                                        onShowMessage("تم إرسال رابط إعادة تعيين كلمة المرور إلى ${member.email}")
                                                                    is PasswordResetResult.Failure ->
                                                                        onShowMessage(res.message)
                                                                }
                                                            }
                                                        },
                                                        enabled = resettingEmail == null,
                                                        modifier = Modifier
                                                            .size(48.dp)
                                                            .testTag("reset_password_member_${member.uid}")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Key,
                                                            contentDescription = "إرسال رابط إعادة تعيين كلمة المرور",
                                                            tint = EmeraldPrimary
                                                        )
                                                    }
                                                    IconButton(
                                                        onClick = { memberPendingRemoval = member },
                                                        modifier = Modifier
                                                            .size(48.dp)
                                                            .testTag("remove_member_${member.uid}")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.DeleteOutline,
                                                            contentDescription = "إزالة الموظف",
                                                            tint = AlertError
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (pendingInvites.isNotEmpty()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                                Text(
                                    text = "دعوات بانتظار دخول الموظف (${pendingInvites.size})",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                pendingInvites.forEach { invite ->
                                    Surface(
                                        color = WarningAmber.copy(alpha = 0.1f),
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.35f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = invite.employeeName.ifBlank { invite.email },
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${invite.email} • بانتظار تسجيل الدخول",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                IconButton(
                                                    onClick = {
                                                        if (resettingEmail != null) return@IconButton
                                                        resettingEmail = invite.email
                                                        scope.launch {
                                                            val res = EmailAuthHelper.sendPasswordResetEmail(invite.email)
                                                            resettingEmail = null
                                                            when (res) {
                                                                PasswordResetResult.Sent ->
                                                                    onShowMessage("تم إرسال رابط إعادة تعيين كلمة المرور إلى ${invite.email}")
                                                                is PasswordResetResult.Failure ->
                                                                    onShowMessage(res.message)
                                                            }
                                                        }
                                                    },
                                                    enabled = resettingEmail == null,
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .testTag("reset_password_invite_${invite.email}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Key,
                                                        contentDescription = "إرسال رابط إعادة تعيين كلمة المرور",
                                                        tint = EmeraldPrimary
                                                    )
                                                }
                                                TextButton(
                                                    onClick = { onRevokeInvite(invite.email) },
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("revoke_invite_${invite.email}")
                                                ) {
                                                    Text(
                                                        text = "إلغاء",
                                                        color = AlertError,
                                                        fontWeight = FontWeight.Bold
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

                // 3. Cloud Sync Status & Account Sign Out Card
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val statusColor = when (syncStatus) {
                            CloudSyncStatus.SYNCED -> EmeraldPrimary
                            CloudSyncStatus.SYNCING -> EmeraldPrimary
                            CloudSyncStatus.OFFLINE -> WarningAmber
                            CloudSyncStatus.ERROR -> AlertError
                        }
                        val statusIcon = when (syncStatus) {
                            CloudSyncStatus.SYNCED -> Icons.Filled.CloudDone
                            CloudSyncStatus.SYNCING -> Icons.Filled.CloudSync
                            CloudSyncStatus.OFFLINE, CloudSyncStatus.ERROR -> Icons.Filled.CloudOff
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = statusIcon,
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(26.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = syncStatus.shortLabel,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = statusColor
                                )
                                Text(
                                    text = syncStatus.detailLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                        OutlinedButton(
                            onClick = onSignOutAccountClick,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, AlertError.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertError),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("account_sign_out_button")
                        ) {
                            Text(
                                text = "تسجيل الخروج من الحساب",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }

                // 4. Personal Local Device PIN Change Card
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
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
                                    imageVector = Icons.Filled.Key,
                                    contentDescription = null,
                                    tint = EmeraldPrimary
                                )
                                Text(
                                    text = "تغيير رمز قفل جهازك الشخصي",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(
                                onClick = { showPins = !showPins },
                                modifier = Modifier.testTag("toggle_pins_visibility_button")
                            ) {
                                Icon(
                                    imageVector = if (showPins) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showPins) "إخفاء الرموز" else "إظهار الرموز"
                                )
                            }
                        }

                        Text(
                            text = "هذا الرمز محلي لقفل هاتفك فقط (4 إلى 8 أرقام قوية). الرموز الافتراضية مثل 1111 و 2222 و 1234 غير مسموحة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        val transformation = if (showPins) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        }

                        OutlinedTextField(
                            value = currentPin,
                            onValueChange = { input ->
                                currentPin = input.filter { it.isDigit() }.take(8)
                                pinValidationError = null
                            },
                            label = { Text("رمز القفل الحالي") },
                            singleLine = true,
                            visualTransformation = transformation,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("current_pin_input")
                        )

                        OutlinedTextField(
                            value = newPin,
                            onValueChange = { input ->
                                newPin = input.filter { it.isDigit() }.take(8)
                                pinValidationError = null
                            },
                            label = { Text("رمز القفل الجديد") },
                            singleLine = true,
                            visualTransformation = transformation,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("new_pin_input")
                        )

                        OutlinedTextField(
                            value = confirmNewPin,
                            onValueChange = { input ->
                                confirmNewPin = input.filter { it.isDigit() }.take(8)
                                pinValidationError = null
                            },
                            label = { Text("تأكيد رمز القفل الجديد") },
                            singleLine = true,
                            visualTransformation = transformation,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("confirm_new_pin_input")
                        )

                        if (pinValidationError != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = pinValidationError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Button(
                            onClick = {
                                if (newPin != confirmNewPin) {
                                    pinValidationError = "الرمز الجديد وتأكيده غير متطابقين"
                                    return@Button
                                }
                                val err = onChangePersonalPin(currentPin.trim(), newPin.trim())
                                if (err != null) {
                                    pinValidationError = err
                                } else {
                                    currentPin = ""
                                    newPin = ""
                                    confirmNewPin = ""
                                    pinValidationError = null
                                }
                            },
                            enabled = currentPin.length >= 4 && newPin.length >= 4 && confirmNewPin.length >= 4,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldPrimary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("save_pins_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Save,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                text = "حفظ رمز القفل الشخصي",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }

                // Manager-Only Stock Adjustment Audit Log Entry Point
                if (activeRole == UserRole.MANAGER) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stock_audit_log_card")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(18.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = EmeraldPrimary.copy(alpha = 0.12f),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.History,
                                            contentDescription = null,
                                            tint = EmeraldPrimary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "سجل تدقيق تعديلات الكمية",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "يُحفظ تلقائياً عند كل تعديل للكمية من الإدارة (${stockAdjustments.size} سجل)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { showStockAuditDialog = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("open_stock_audit_log_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.History,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(
                                    text = "عرض سجل تعديلات الكمية",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Strictly Owner-Only Backup & Restore Card
                if (isOwner && activeRole == UserRole.MANAGER && shopSession.userId == shopSession.shopId) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_restore_card")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(18.dp)
                        ) {
                            Text(
                                text = "النسخ الاحتياطي والاستعادة",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "احفظ نسخة JSON كاملة من بيانات المتجر أو استعدها عند الحاجة (لا تتأثر حسابات الموظفين أو الصلاحيات).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = {
                                    if (isExportingBackup || isImportingBackup || isResettingData) return@OutlinedButton
                                    isExportingBackup = true
                                    onExportBackupJson { result ->
                                        result.fold(
                                            onSuccess = { json ->
                                                pendingBackupJson = json
                                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                                createBackupLauncher.launch("shop_backup_$stamp.json")
                                            },
                                            onFailure = { err ->
                                                isExportingBackup = false
                                                onShowMessage(err.message ?: "تعذر تصدير النسخة الاحتياطية")
                                            }
                                        )
                                    }
                                },
                                enabled = !isExportingBackup && !isImportingBackup && !isResettingData,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("standalone_export_backup_button")
                            ) {
                                if (isExportingBackup) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                } else {
                                    Icon(imageVector = Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(
                                    text = if (isExportingBackup) "جاري تجهيز النسخة..." else "تصدير نسخة احتياطية JSON",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Button(
                                onClick = {
                                    if (isExportingBackup || isImportingBackup || isResettingData) return@Button
                                    openBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                enabled = !isExportingBackup && !isImportingBackup && !isResettingData,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldPrimary,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("import_backup_json_button")
                            ) {
                                if (isImportingBackup) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                } else {
                                    Icon(imageVector = Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(
                                    text = if (isImportingBackup) "جاري استعادة البيانات..." else "استعادة من نسخة احتياطية JSON",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Strictly Owner-Only Danger Zone (NEVER rendered for Cashiers or non-owner accounts)
                if (isOwner && activeRole == UserRole.MANAGER && shopSession.userId == shopSession.shopId) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.42f),
                        border = BorderStroke(1.2.dp, AlertError.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("danger_zone_section")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(18.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = AlertError.copy(alpha = 0.14f),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.Warning,
                                            contentDescription = null,
                                            tint = AlertError,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = "منطقة الخطر",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                        color = AlertError
                                    )
                                    Text(
                                        text = "إجراءات حساسة متاحة لمالك المتجر فقط",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Text(
                                text = "يمسح هذا الإجراء نهائياً من السحابة ومن هذا الجهاز معاً: المنتجات والمخزون، المبيعات والفواتير، المشتريات والموردين، الأرباح، العملاء والديون، والورديات. ويبقى حساب المتجر، المستخدمون والصلاحيات، والإعدادات والتصنيفات كما هي.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            Button(
                                onClick = {
                                    resetConfirmText = ""
                                    showResetDialog = true
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AlertError,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("reset_all_data_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteForever,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(
                                    text = "تصفير البيانات والبدء من جديد",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }
                }

                // Debug-only App Check Debug Token Card (NEVER rendered in Release builds)
                if (BuildConfig.DEBUG) {
                    Spacer(modifier = Modifier.height(6.dp))
                    AppCheckDebugTokenCard(
                        context = context,
                        onShowMessage = onShowMessage
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (pendingRestoreJson != null && pendingRestoreSummary != null) {
        AlertDialog(
            onDismissRequest = {
                if (!isImportingBackup) {
                    pendingRestoreJson = null
                    pendingRestoreSummary = null
                }
            },
            icon = {
                Icon(
                    imageVector = Icons.Filled.Upload,
                    contentDescription = null,
                    tint = EmeraldPrimary
                )
            },
            title = {
                Text(
                    text = "تأكيد استعادة النسخة الاحتياطية",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = pendingRestoreSummary.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val content = pendingRestoreJson ?: return@Button
                        isImportingBackup = true
                        onImportBackupJson(content) {
                            isImportingBackup = false
                            pendingRestoreJson = null
                            pendingRestoreSummary = null
                        }
                    },
                    enabled = !isImportingBackup,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldPrimary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_restore_backup_button")
                ) {
                    Text(if (isImportingBackup) "جاري الاستعادة..." else "نعم، استعادة الآن")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingRestoreJson = null
                        pendingRestoreSummary = null
                    },
                    enabled = !isImportingBackup
                ) {
                    Text("إلغاء")
                }
            }
        )
    }

    if (showResetDialog && isOwner && activeRole == UserRole.MANAGER && shopSession.userId == shopSession.shopId) {
        val canConfirmReset = resetConfirmText.trim() == "تصفير" && !isResettingData
        AlertDialog(
            onDismissRequest = {
                if (!isResettingData) {
                    showResetDialog = false
                    resetConfirmText = ""
                }
            },
            icon = {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = AlertError
                )
            },
            title = {
                Text(
                    text = "تصفير جميع البيانات نهائياً",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = AlertError
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "تحذير: هذا المسح نهائي ولا يمكن التراجع عنه، وسيحذف البيانات من Firestore ومن هذا الجهاز معاً.",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = AlertError
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Text(
                                text = "ما سيتم حذفه:",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text("• المنتجات والمخزون: ${dataCounts.products}", style = MaterialTheme.typography.bodySmall)
                            Text("• الفواتير: ${dataCounts.invoices}", style = MaterialTheme.typography.bodySmall)
                            Text("• سجل المبيعات والأرباح: ${dataCounts.sales}", style = MaterialTheme.typography.bodySmall)
                            Text("• المشتريات والموردون: ${dataCounts.purchases}", style = MaterialTheme.typography.bodySmall)
                            Text("• العملاء والديون: ${dataCounts.debts}", style = MaterialTheme.typography.bodySmall)
                            Text("• الورديات وتسليمات النقدية: ${dataCounts.shifts}", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    Text(
                        text = "ما سيبقى محفوظاً: حساب المتجر، المستخدمون والصلاحيات، والإعدادات والتصنيفات.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedButton(
                        onClick = {
                            if (isExportingBackup || isResettingData) return@OutlinedButton
                            isExportingBackup = true
                            onExportBackupJson { result ->
                                result.fold(
                                    onSuccess = { json ->
                                        pendingBackupJson = json
                                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                        createBackupLauncher.launch("shop_backup_$stamp.json")
                                    },
                                    onFailure = { err ->
                                        isExportingBackup = false
                                        onShowMessage(err.message ?: "تعذر تصدير النسخة الاحتياطية")
                                    }
                                )
                            }
                        },
                        enabled = !isExportingBackup && !isResettingData,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("export_backup_json_button")
                    ) {
                        if (isExportingBackup) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = if (isExportingBackup) "جاري تجهيز النسخة..." else "تصدير نسخة احتياطية JSON قبل التصفير",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }

                    if (isResettingData) {
                        val completed = resetProgress?.completedCollections ?: 0
                        val total = (resetProgress?.totalCollections ?: 10).coerceAtLeast(1)
                        val fraction = (completed.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinearProgressIndicator(
                                progress = { fraction },
                                color = AlertError,
                                trackColor = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .testTag("reset_progress_bar")
                            )
                            Text(
                                text = resetProgress?.stepLabel ?: "جاري التصفير...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        OutlinedTextField(
                            value = resetConfirmText,
                            onValueChange = { resetConfirmText = it },
                            label = { Text("اكتب كلمة: تصفير") },
                            placeholder = { Text("تصفير") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reset_confirm_word_input")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onResetAllData { result ->
                            if (result.isSuccess) {
                                showResetDialog = false
                                resetConfirmText = ""
                            }
                        }
                    },
                    enabled = canConfirmReset,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AlertError,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_reset_all_data_button")
                ) {
                    Text(if (isResettingData) "جاري التصفير..." else "تأكيد التصفير")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        resetConfirmText = ""
                    },
                    enabled = !isResettingData,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("إلغاء")
                }
            }
        )
    }

    memberPendingRemoval?.let { member ->
        AlertDialog(
            onDismissRequest = { memberPendingRemoval = null },
            title = { Text("إزالة الموظف من المتجر") },
            text = {
                Text("هل أنت متأكد من إزالة \"${member.displayName.ifBlank { member.email }}\"؟ سيتم إيقاف وصوله للمخزون فوراً.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRemoveMember(member)
                        memberPendingRemoval = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertError, contentColor = Color.White)
                ) {
                    Text("إزالة فوراً")
                }
            },
            dismissButton = {
                TextButton(onClick = { memberPendingRemoval = null }) {
                    Text("إلغاء")
                }
            }
        )
    }

    if (showStockAuditDialog && activeRole == UserRole.MANAGER) {
        val formatter = remember { SimpleDateFormat("yyyy/MM/dd hh:mm a", Locale("ar")) }
        AlertDialog(
            onDismissRequest = { showStockAuditDialog = false },
            title = {
                Text(
                    text = "سجل تدقيق تعديلات الكمية (${stockAdjustments.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                if (stockAdjustments.isEmpty()) {
                    Text(
                        text = "لا توجد تعديلات مسجلة على الكميات حتى الآن.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        stockAdjustments.forEach { adj ->
                            val deltaLabel = if (adj.delta >= 0) "+${adj.delta}" else "${adj.delta}"
                            val deltaColor = if (adj.delta >= 0) EmeraldPrimary else AlertError
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = adj.productName,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = deltaColor.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = deltaLabel,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                                color = deltaColor,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "الكمية: ${adj.previousQuantity} ← ${adj.newQuantity}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${adj.adjustedByName} • ${formatter.format(Date(adj.createdAtMillis))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (adj.reason.isNotBlank()) {
                                        Text(
                                            text = adj.reason,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showStockAuditDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("إغلاق", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun AppCheckDebugTokenCard(
    context: Context,
    onShowMessage: (String) -> Unit
) {
    var currentToken by remember { mutableStateOf(getAppCheckDebugToken(context)) }
    var customTokenInput by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("appcheck_debug_token_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Key,
                    contentDescription = null,
                    tint = WarningAmber,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "App Check Debug Token",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Text(
                text = "انسخ هذا الرمز وأضفه في Firebase Console ← App Check ← Apps ← Manage debug tokens لتفعيل المساعد الذكي في نسخة التجربة بدون Android Studio.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                SelectionContainer {
                    Text(
                        text = currentToken.ifBlank { "تعذر قراءة التوكن" },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            Button(
                onClick = {
                    val tokenToCopy = currentToken.ifBlank { getAppCheckDebugToken(context) }
                    currentToken = tokenToCopy
                    if (tokenToCopy.isNotBlank()) {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(
                            ClipData.newPlainText("App Check Debug Token", tokenToCopy)
                        )
                        onShowMessage("تم نسخ App Check Debug Token")
                    } else {
                        onShowMessage("لا يوجد توكن للنسخ حالياً")
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldPrimary,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("copy_appcheck_debug_token_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = "نسخ التوكن",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))

            Text(
                text = "أو الصق توكن تم إنشاؤه من Firebase Console:",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = customTokenInput,
                onValueChange = {
                    customTokenInput = it
                    validationError = null
                },
                label = { Text("Custom Debug Token (UUID)") },
                placeholder = { Text("xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx") },
                singleLine = true,
                isError = validationError != null,
                supportingText = validationError?.let { err -> { Text(err) } },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_appcheck_debug_token_input")
            )

            OutlinedButton(
                onClick = {
                    val trimmed = customTokenInput.trim()
                    if (!isValidAppCheckDebugToken(trimmed)) {
                        validationError = "يرجى إدخال رمز UUID صحيح (مثال: 123a4567-b89c-12d3-e456-789012345678)"
                        return@OutlinedButton
                    }
                    val saved = saveAppCheckDebugToken(context, trimmed)
                    if (saved) {
                        currentToken = trimmed
                        customTokenInput = ""
                        validationError = null
                        onShowMessage("تم حفظ التوكن — أعد تشغيل التطبيق لتفعيله")
                    } else {
                        validationError = "تعذر حفظ التوكن، حاول مرة أخرى."
                    }
                },
                enabled = customTokenInput.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("save_appcheck_debug_token_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Save,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = "حفظ التوكن",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }

            Text(
                text = "تنبيه: هذا القسم يظهر في نسخة التجربة (Debug) فقط — لا تشارك التوكن علناً.",
                style = MaterialTheme.typography.labelSmall,
                color = WarningAmber
            )
        }
    }
}

