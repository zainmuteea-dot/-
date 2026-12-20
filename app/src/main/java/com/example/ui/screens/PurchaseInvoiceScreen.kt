package com.example.ui.screens

import android.Manifest
import android.app.DatePickerDialog
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.ai.PurchaseInvoiceOcrService
import com.example.data.model.CloudSyncStatus
import com.example.data.model.PurchaseInvoiceCalculator
import com.example.data.model.PurchaseInvoiceEntryMode
import com.example.data.model.PurchaseInvoiceImportResult
import com.example.data.model.PurchaseInvoiceLineDraft
import com.example.data.model.PurchaseInvoiceRecord
import com.example.data.repository.ProductImageStorage
import com.example.ui.StoreUiState
import com.example.ui.theme.BrandBackground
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
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar

private enum class PurchaseInvoiceTab {
    ENTRY,
    HISTORY
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurchaseInvoiceScreen(
    uiState: StoreUiState,
    onAddShopCategory: (String, (Result<String>) -> Unit) -> Unit,
    onImportInvoice: (
        supplierName: String,
        invoiceDateMillis: Long,
        entryMode: PurchaseInvoiceEntryMode,
        declaredTotal: Double,
        totalMismatchConfirmed: Boolean,
        invoiceImageUri: Uri?,
        lines: List<PurchaseInvoiceLineDraft>,
        onResult: (Result<PurchaseInvoiceImportResult>) -> Unit
    ) -> Unit,
    onDeleteInvoice: (String) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ocrService = remember { PurchaseInvoiceOcrService() }

    var activeTab by remember { mutableStateOf(PurchaseInvoiceTab.ENTRY) }

    // Draft state
    var supplierName by remember { mutableStateOf("") }
    var invoiceDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var declaredTotalText by remember { mutableStateOf("") }
    var totalMismatchConfirmed by remember { mutableStateOf(false) }
    var invoiceImageUri by remember { mutableStateOf<Uri?>(null) }
    var tempCameraFile by remember { mutableStateOf<File?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var previewUnsavedImage by remember { mutableStateOf(false) }

    var lines by remember { mutableStateOf<List<PurchaseInvoiceLineDraft>>(emptyList()) }
    var editingLine by remember { mutableStateOf<PurchaseInvoiceLineDraft?>(null) }
    var showLineEditor by remember { mutableStateOf(false) }

    var isScanning by remember { mutableStateOf(false) }
    var ocrError by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }
    var submitError by remember { mutableStateOf<String?>(null) }

    // History state
    var selectedHistoryRecord by remember { mutableStateOf<PurchaseInvoiceRecord?>(null) }
    var deletingHistoryRecord by remember { mutableStateOf<PurchaseInvoiceRecord?>(null) }

    val defaultCategory = uiState.shopCategories.firstOrNull().orEmpty()

    fun runOcrScan(uri: Uri) {
        if (isScanning) return
        ocrError = null
        submitError = null
        isScanning = true
        scope.launch {
            val result = ocrService.scanInvoice(
                context = context,
                imageUri = uri,
                defaultCategory = defaultCategory
            )
            isScanning = false
            result.onSuccess { parsed ->
                if (parsed.supplierName.isNotBlank() && supplierName.isBlank()) {
                    supplierName = parsed.supplierName
                }
                if (parsed.declaredTotal != null && parsed.declaredTotal > 0.0) {
                    declaredTotalText = FormatUtils.formatPlainDecimal(parsed.declaredTotal)
                    totalMismatchConfirmed = false
                }
                // Keep any existing manual lines and append OCR lines cleanly as standalone items
                lines = lines + parsed.items
            }.onFailure { err ->
                ocrError = err.message ?: "تعذر قراءة الفاتورة حاليًا. يمكنك المحاولة مجددًا أو إضافة الأصناف يدويًا."
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            invoiceImageUri = uri
            runOcrScan(uri)
        } else {
            runCatching { tempCameraFile?.delete() }
            tempCameraFile = null
            pendingCameraUri = null
        }
    }

    fun launchCameraCapture() {
        runCatching {
            val (file, uri) = ProductImageStorage.createTempCameraCapture(context)
            tempCameraFile = file
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        }.onFailure {
            ocrError = "تعذر فتح الكاميرا على هذا الجهاز. يمكنك اختيار صورة من المعرض."
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            ocrError = "تم رفض إذن الكاميرا. يمكنك اختيار صورة من المعرض أو الإضافة يدويًا."
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            invoiceImageUri = uri
            runOcrScan(uri)
        }
    }

    val declaredTotalParsed = declaredTotalText.trim().replace(',', '.').toDoubleOrNull()
    val totalComparison = remember(declaredTotalParsed, lines) {
        PurchaseInvoiceCalculator.compareTotals(declaredTotalParsed, lines)
    }
    val submitGate = remember(lines, totalComparison, totalMismatchConfirmed) {
        PurchaseInvoiceCalculator.canSubmitAll(lines, totalComparison, totalMismatchConfirmed)
    }
    val entryMode = remember(lines) {
        val hasOcr = lines.any { it.isFromOcr }
        val hasManual = lines.any { !it.isFromOcr }
        when {
            hasOcr && hasManual -> PurchaseInvoiceEntryMode.MIXED
            hasOcr -> PurchaseInvoiceEntryMode.OCR
            else -> PurchaseInvoiceEntryMode.MANUAL
        }
    }
    val uncertainCount = remember(lines) { lines.count { it.requiresReview } }
    val totalStockUnits = remember(lines) { lines.sumOf { it.stockUnitsToAdd } }

    fun openDatePicker() {
        val cal = Calendar.getInstance().apply { timeInMillis = invoiceDateMillis }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val chosen = Calendar.getInstance().apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, dayOfMonth)
                }
                invoiceDateMillis = chosen.timeInMillis
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = BrandBackground,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = "إضافة من فاتورة",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = BrandNavy
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBackClick,
                            modifier = Modifier.testTag("purchase_invoice_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "رجوع",
                                tint = BrandNavy
                            )
                        }
                    },
                    actions = {
                        val (syncIcon, syncLabel, syncTint) = when (uiState.syncStatus) {
                            CloudSyncStatus.SYNCED -> Triple(Icons.Filled.CloudDone, "مزامن", InvoiceMatchGreenInk)
                            CloudSyncStatus.SYNCING -> Triple(Icons.Filled.CloudSync, "جارٍ...", BrandBlue)
                            CloudSyncStatus.OFFLINE -> Triple(Icons.Filled.CloudOff, "أوفلاين", InvoiceReviewYellowInk)
                            CloudSyncStatus.ERROR -> Triple(Icons.Filled.CloudOff, "تعذر", InvoiceMismatchRedInk)
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = syncTint.copy(alpha = 0.12f),
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .testTag("purchase_invoice_sync_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = syncIcon,
                                    contentDescription = uiState.syncStatus.shortLabel,
                                    tint = syncTint,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = syncLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = syncTint,
                                    maxLines = 1
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = BrandSurface)
                )

                // Clean 2-tab switcher
                Surface(color = BrandSurface, shadowElevation = 2.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        InvoiceTabButton(
                            text = "إدخال فاتورة",
                            icon = Icons.Filled.DocumentScanner,
                            selected = activeTab == PurchaseInvoiceTab.ENTRY,
                            onClick = { activeTab = PurchaseInvoiceTab.ENTRY },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("purchase_invoice_tab_entry")
                        )
                        InvoiceTabButton(
                            text = "سجل الفواتير (${uiState.purchaseInvoices.size})",
                            icon = Icons.Filled.History,
                            selected = activeTab == PurchaseInvoiceTab.HISTORY,
                            onClick = { activeTab = PurchaseInvoiceTab.HISTORY },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("purchase_invoice_tab_history")
                        )
                    }
                }
            }
        },
        bottomBar = {
            if (activeTab == PurchaseInvoiceTab.ENTRY) {
                Surface(
                    color = BrandSurface,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, BrandOutline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val hintText = submitError ?: submitGate.blockerMessage
                        if (hintText != null && (!submitGate.canSubmit || submitError != null)) {
                            Text(
                                text = hintText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (uncertainCount > 0 && submitError == null) {
                                    InvoiceReviewYellowInk
                                } else {
                                    InvoiceMismatchRedInk
                                },
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Button(
                            onClick = {
                                if (!submitGate.canSubmit || isSubmitting || isScanning) return@Button
                                submitError = null
                                isSubmitting = true
                                val finalDeclared = declaredTotalParsed?.takeIf { it > 0.0 }
                                    ?: totalComparison.itemsSum
                                onImportInvoice(
                                    supplierName.trim(),
                                    invoiceDateMillis,
                                    entryMode,
                                    finalDeclared,
                                    totalMismatchConfirmed,
                                    invoiceImageUri,
                                    lines
                                ) { result ->
                                    isSubmitting = false
                                    result.onSuccess {
                                        // Reset draft and jump to saved history
                                        supplierName = ""
                                        declaredTotalText = ""
                                        totalMismatchConfirmed = false
                                        invoiceImageUri = null
                                        lines = emptyList()
                                        ocrError = null
                                        activeTab = PurchaseInvoiceTab.HISTORY
                                    }.onFailure { err ->
                                        submitError = err.message ?: "تعذر حفظ الفاتورة"
                                    }
                                }
                            },
                            enabled = submitGate.canSubmit && !isSubmitting && !isScanning,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BrandBlue,
                                contentColor = Color.White,
                                disabledContainerColor = BrandOutline,
                                disabledContentColor = BrandMutedText
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("purchase_invoice_submit_all_button")
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("جارٍ حفظ الفاتورة والمنتجات...", fontWeight = FontWeight.Bold)
                            } else {
                                Text(
                                    text = if (lines.isEmpty()) {
                                        "إضافة الكل"
                                    } else {
                                        "إضافة الكل (${lines.size} منتج • +$totalStockUnits حبة)"
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (activeTab == PurchaseInvoiceTab.ENTRY) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 840.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Entry options card: OCR photo (Camera + Gallery) AND Manual entry together
                    item(key = "entry_actions_card") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = BrandSurface,
                            border = BorderStroke(1.dp, BrandOutline),
                            shadowElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "طريقة إدخال الفاتورة",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = BrandNavy
                                )
                                Text(
                                    text = "صوّر الفاتورة لاستخراج الأصناف تلقائيًا (مطبوعة أو بخط اليد)، أو أضف الأصناف يدويًا مباشرة.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrandMutedText
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            val hasPerm = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.CAMERA
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (hasPerm) launchCameraCapture()
                                            else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                        },
                                        enabled = !isScanning,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = BrandBlue,
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("purchase_invoice_camera_button")
                                    ) {
                                        Icon(Icons.Filled.CameraAlt, contentDescription = "تصوير الفاتورة", modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("تصوير", fontWeight = FontWeight.Bold)
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            galleryLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        enabled = !isScanning,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, BrandBlue),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("purchase_invoice_gallery_button")
                                    ) {
                                        Icon(Icons.Filled.PhotoLibrary, contentDescription = "رفع صورة", tint = BrandBlue, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("المعرض", color = BrandBlue, fontWeight = FontWeight.Bold)
                                    }
                                }

                                // Manual entry always visible alongside OCR
                                Button(
                                    onClick = {
                                        editingLine = null
                                        showLineEditor = true
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = BrandOrange,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("purchase_invoice_add_manual_button")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = "إضافة صنف يدوياً", modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("إضافة صنف يدويًا", fontWeight = FontWeight.Bold)
                                }

                                // Selected invoice photo preview + rescan
                                val currentUri = invoiceImageUri
                                if (currentUri != null) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(BrandBlueTint.copy(alpha = 0.5f))
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        AsyncImage(
                                            model = currentUri,
                                            contentDescription = "صورة الفاتورة المختارة",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(64.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { previewUnsavedImage = true }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "تم إرفاق صورة الفاتورة",
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                color = BrandNavy
                                            )
                                            Text(
                                                text = "اضغط الصورة للمعاينة كاملة",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = BrandMutedText
                                            )
                                        }
                                        IconButton(
                                            onClick = { runOcrScan(currentUri) },
                                            enabled = !isScanning
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Refresh,
                                                contentDescription = "إعادة قراءة الفاتورة",
                                                tint = BrandBlue
                                            )
                                        }
                                    }
                                }

                                if (isScanning) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = BrandBlueTint,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                color = BrandBlue,
                                                strokeWidth = 2.5.dp,
                                                modifier = Modifier.size(22.dp)
                                            )
                                            Text(
                                                text = "جارٍ قراءة الفاتورة العربية واستخراج الأصناف...",
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                                color = BrandNavy
                                            )
                                        }
                                    }
                                }

                                if (ocrError != null) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = InvoiceMismatchRedBg,
                                        border = BorderStroke(1.dp, InvoiceMismatchRedBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.ErrorOutline,
                                                contentDescription = null,
                                                tint = InvoiceMismatchRedInk,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Text(
                                                text = ocrError.orEmpty(),
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = InvoiceMismatchRedInk,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Invoice metadata card (supplier, date, declared total)
                    item(key = "invoice_meta_card") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = BrandSurface,
                            border = BorderStroke(1.dp, BrandOutline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "بيانات الفاتورة",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = BrandNavy
                                )

                                OutlinedTextField(
                                    value = supplierName,
                                    onValueChange = { supplierName = it },
                                    label = { Text("اسم المورد (اختياري)") },
                                    leadingIcon = { Icon(Icons.Filled.Storefront, contentDescription = null, tint = BrandBlue) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("purchase_invoice_supplier_input")
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { openDatePicker() },
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, BrandOutline),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 56.dp)
                                    ) {
                                        Icon(Icons.Filled.CalendarMonth, contentDescription = "تاريخ الفاتورة", tint = BrandBlue, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = FormatUtils.formatDate(invoiceDateMillis),
                                            color = BrandNavy,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    OutlinedTextField(
                                        value = declaredTotalText,
                                        onValueChange = { v ->
                                            declaredTotalText = v.filter { it.isDigit() || it == '.' || it == ',' }
                                            totalMismatchConfirmed = false
                                        },
                                        label = { Text("إجمالي الفاتورة") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("purchase_invoice_declared_total_input")
                                    )
                                }
                            }
                        }
                    }

                    // Live total comparison banner
                    if (lines.isNotEmpty() || totalComparison.hasDeclaredTotal) {
                        item(key = "total_comparison_banner") {
                            TotalComparisonCard(
                                comparison = totalComparison,
                                mismatchConfirmed = totalMismatchConfirmed,
                                onMismatchConfirmedChange = { totalMismatchConfirmed = it }
                            )
                        }
                    }

                    // Review header
                    if (lines.isNotEmpty()) {
                        item(key = "review_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "الأصناف للمراجعة (${lines.size})",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = BrandNavy
                                )
                                if (uncertainCount > 0) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = InvoiceReviewYellowBg,
                                        border = BorderStroke(1.dp, InvoiceReviewYellowBorder)
                                    ) {
                                        Text(
                                            text = "$uncertainCount تحتاج مراجعة",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = InvoiceReviewYellowInk,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        itemsIndexed(
                            items = lines,
                            key = { _, item -> item.id }
                        ) { index, draft ->
                            val matched = remember(draft.name, draft.barcode, uiState.allProducts) {
                                PurchaseInvoiceCalculator.findMatchingProduct(draft, uiState.allProducts)
                            }
                            PurchaseInvoiceLineCard(
                                index = index,
                                draft = draft,
                                matchedProduct = matched,
                                onEditClick = {
                                    editingLine = draft
                                    showLineEditor = true
                                },
                                onDeleteClick = {
                                    lines = lines.filterNot { it.id == draft.id }
                                },
                                onConfirmClick = {
                                    lines = lines.map { item ->
                                        if (item.id == draft.id) item.copy(confirmedByManager = true) else item
                                    }
                                }
                            )
                        }
                    } else {
                        item(key = "empty_draft_hint") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = BrandSurface,
                                border = BorderStroke(1.dp, BrandOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ReceiptLong,
                                        contentDescription = null,
                                        tint = BrandBlue.copy(alpha = 0.65f),
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Text(
                                        text = "لا توجد أصناف بعد",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = BrandNavy
                                    )
                                    Text(
                                        text = "كل سطر في الفاتورة سيُضاف كمنتج مستقل في المخزون، مع توليد باركود تلقائي لأي منتج جديد.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = BrandMutedText,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // History tab
                if (uiState.purchaseInvoices.isEmpty()) {
                    Column(
                        modifier = Modifier.padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = null,
                            tint = BrandBlue.copy(alpha = 0.55f),
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "سجل فواتير الشراء فارغ",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = BrandNavy
                        )
                        Text(
                            text = "ستظهر هنا جميع فواتير الشراء المحفوظة مع صورها وإجمالياتها وأصنافها.",
                            style = MaterialTheme.typography.bodySmall,
                            color = BrandMutedText,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            items = uiState.purchaseInvoices,
                            key = { it.id }
                        ) { record ->
                            PurchaseInvoiceHistoryCard(
                                record = record,
                                onClick = { selectedHistoryRecord = record },
                                onDeleteClick = { deletingHistoryRecord = record }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLineEditor) {
        PurchaseInvoiceLineEditorDialog(
            initialDraft = editingLine,
            shopCategories = uiState.shopCategories,
            onAddShopCategory = onAddShopCategory,
            onSave = { updated ->
                lines = if (editingLine == null) {
                    lines + updated
                } else {
                    lines.map { if (it.id == updated.id) updated else it }
                }
                showLineEditor = false
                editingLine = null
            },
            onDismiss = {
                showLineEditor = false
                editingLine = null
            }
        )
    }

    val recordToShow = selectedHistoryRecord
    if (recordToShow != null) {
        PurchaseInvoiceDetailSheet(
            record = recordToShow,
            onDismiss = { selectedHistoryRecord = null },
            onDeleteClick = {
                deletingHistoryRecord = recordToShow
                selectedHistoryRecord = null
            }
        )
    }

    val recordToDelete = deletingHistoryRecord
    if (recordToDelete != null) {
        AlertDialog(
            onDismissRequest = { deletingHistoryRecord = null },
            title = { Text("حذف سجل الفاتورة؟", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "سيُحذف سجل الفاتورة \"${recordToDelete.supplierName.ifBlank { "فاتورة شراء" }}\" فقط، ولن تُحذف المنتجات التي سبق إضافتها للمخزون."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteInvoice(recordToDelete.id)
                        deletingHistoryRecord = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = InvoiceMismatchRedBorder,
                        contentColor = Color.White
                    )
                ) {
                    Text("حذف", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingHistoryRecord = null }) {
                    Text("إلغاء")
                }
            }
        )
    }

    if (previewUnsavedImage && invoiceImageUri != null) {
        Dialog(
            onDismissRequest = { previewUnsavedImage = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
            ) {
                AsyncImage(
                    model = invoiceImageUri,
                    contentDescription = "معاينة صورة الفاتورة",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                IconButton(
                    onClick = { previewUnsavedImage = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "إغلاق المعاينة",
                        tint = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun InvoiceTabButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) BrandBlue else BrandBlueTint.copy(alpha = 0.6f),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = text,
                tint = if (selected) Color.White else BrandNavy,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (selected) Color.White else BrandNavy,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TotalComparisonCard(
    comparison: com.example.data.model.InvoiceTotalComparison,
    mismatchConfirmed: Boolean,
    onMismatchConfirmedChange: (Boolean) -> Unit
) {
    when {
        !comparison.hasDeclaredTotal -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = BrandBlueTint,
                border = BorderStroke(1.dp, BrandOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "مجموع الأصناف الحالي:",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = BrandNavy
                    )
                    Text(
                        text = FormatUtils.formatCurrency(comparison.itemsSum),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = BrandBlue
                    )
                }
            }
        }

        comparison.isMatched -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = InvoiceMatchGreenBg,
                border = BorderStroke(1.5.dp, InvoiceMatchGreenBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("invoice_total_matched_banner")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "إجمالي مطابق",
                        tint = InvoiceMatchGreenInk,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "إجمالي الفاتورة مطابق لمجموع الأصناف",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = InvoiceMatchGreenInk
                        )
                        Text(
                            text = "${FormatUtils.formatCurrency(comparison.itemsSum)} = ${FormatUtils.formatCurrency(comparison.declaredTotal ?: 0.0)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = InvoiceMatchGreenInk
                        )
                    }
                }
            }
        }

        else -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = InvoiceMismatchRedBg,
                border = BorderStroke(1.5.dp, InvoiceMismatchRedBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("invoice_total_mismatch_banner")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = "فرق في الإجمالي",
                            tint = InvoiceMismatchRedInk,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "تنبيه: الإجمالي غير مطابق! الفرق: ${FormatUtils.formatCurrency(comparison.absDifference)}",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = InvoiceMismatchRedInk
                        )
                    }
                    Text(
                        text = "مجموع الأصناف: ${FormatUtils.formatCurrency(comparison.itemsSum)} • إجمالي الفاتورة: ${FormatUtils.formatCurrency(comparison.declaredTotal ?: 0.0)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandNavy
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { onMismatchConfirmedChange(!mismatchConfirmed) }
                            .testTag("invoice_confirm_mismatch_checkbox")
                    ) {
                        Checkbox(
                            checked = mismatchConfirmed,
                            onCheckedChange = onMismatchConfirmedChange
                        )
                        Text(
                            text = "تأكيد الإجمالي رغم الفرق",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = InvoiceMismatchRedInk
                        )
                    }
                }
            }
        }
    }
}
