package com.example.ui.dialogs

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.local.DebtEntity
import com.example.data.local.ProductEntity
import com.example.data.model.ProductCategory
import com.example.data.repository.ProductImageStorage
import com.example.ui.util.FormatUtils
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProductFormDialog(
    existingProduct: ProductEntity?,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        category: ProductCategory,
        wholesalePrice: Double,
        retailPrice: Double,
        stockQuantity: Int,
        barcode: String,
        pickedPhotoUri: Uri?,
        removeExistingPhoto: Boolean,
        packSize: Int,
        packPrice: Double
    ) -> Unit
) {
    var name by remember(existingProduct) { mutableStateOf(existingProduct?.name ?: "") }
    var category by remember(existingProduct) {
        mutableStateOf(existingProduct?.categoryEnum ?: ProductCategory.STATIONERY)
    }
    var wholesaleText by remember(existingProduct) {
        mutableStateOf(existingProduct?.wholesalePrice?.let { FormatUtils.formatNumber(it).replace(",", "") } ?: "")
    }
    var retailText by remember(existingProduct) {
        mutableStateOf(existingProduct?.retailPrice?.let { FormatUtils.formatNumber(it).replace(",", "") } ?: "")
    }
    var packSizeText by remember(existingProduct) {
        mutableStateOf(
            existingProduct?.packSize?.takeIf { it > 1 }?.toString() ?: ""
        )
    }
    var packPriceText by remember(existingProduct) {
        mutableStateOf(
            existingProduct?.packPrice?.takeIf { it > 0.0 }?.let { FormatUtils.formatNumber(it).replace(",", "") } ?: ""
        )
    }
    var stockText by remember(existingProduct) {
        mutableStateOf(existingProduct?.stockQuantity?.toString() ?: "")
    }
    var barcode by remember(existingProduct) { mutableStateOf(existingProduct?.barcode ?: "") }
    val context = LocalContext.current
    var pickedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var removeExistingPhoto by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var photoStatusMessage by remember { mutableStateOf<String?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pickedPhotoUri = uri
            removeExistingPhoto = false
            photoStatusMessage = null
        }
    }

    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val capturedUri = pendingCameraUri
        val capturedFile = pendingCameraFile
        if (success && capturedUri != null) {
            pickedPhotoUri = capturedUri
            removeExistingPhoto = false
            photoStatusMessage = null
        } else {
            runCatching { capturedFile?.delete() }
        }
        pendingCameraUri = null
        pendingCameraFile = null
    }

    fun launchDirectCamera() {
        runCatching {
            val (tempFile, tempUri) = ProductImageStorage.createTempCameraCapture(context)
            pendingCameraFile = tempFile
            pendingCameraUri = tempUri
            cameraCaptureLauncher.launch(tempUri)
        }.onFailure {
            pendingCameraFile = null
            pendingCameraUri = null
            photoStatusMessage = "تعذر فتح الكاميرا على هذا الجهاز"
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            photoStatusMessage = null
            launchDirectCamera()
        } else {
            photoStatusMessage = "يرجى السماح بإذن الكاميرا للتصوير المباشر"
        }
    }

    fun requestCameraAndCapture() {
        val hasCameraPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCameraPermission) {
            launchDirectCamera()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun launchFilePicker() {
        runCatching {
            filePickerLauncher.launch(arrayOf("image/*"))
        }.onFailure {
            photoStatusMessage = "تعذر فتح مدير الملفات لاختيار الصورة"
        }
    }

    val wholesale = wholesaleText.toDoubleOrNull() ?: 0.0
    val retail = retailText.toDoubleOrNull() ?: 0.0
    val liveProfit = retail - wholesale
    val liveMargin = if (wholesale > 0.0) (liveProfit / wholesale) * 100.0 else 0.0

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (existingProduct == null) "إضافة صنف جديد" else "تعديل الصنف",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "إغلاق")
                    }
                }

                // Product Image Section: Direct Camera Capture + Pick From Files
                val existingPath = if (!removeExistingPhoto) existingProduct?.imagePath else null
                val hasPreview = pickedPhotoUri != null || (!existingPath.isNullOrBlank() && File(existingPath).exists())
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                                .clickable { requestCameraAndCapture() }
                                .testTag("product_photo_preview_box"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (hasPreview) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(pickedPhotoUri ?: File(existingPath!!))
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = "صورة الصنف",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.AddAPhoto,
                                    contentDescription = "تصوير الصنف",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "صورة الصنف (اختياري)",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                if (hasPreview) {
                                    TextButton(
                                        onClick = {
                                            pickedPhotoUri = null
                                            removeExistingPhoto = true
                                            photoStatusMessage = null
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("product_remove_photo_button")
                                    ) {
                                        Text("إزالة", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                            Text(
                                text = "صوّر المنتج مباشرة بالكاميرا أو اختر صورة من الملفات",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { requestCameraAndCapture() },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("product_camera_capture_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PhotoCamera,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "تصوير مباشر",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = { launchFilePicker() },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("product_file_picker_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "اختيار من الملف",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (!photoStatusMessage.isNullOrBlank()) {
                        Text(
                            text = photoStatusMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        validationError = null
                    },
                    label = { Text("اسم الصنف *") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_name_input")
                )

                // Category Selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "القسم *",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ProductCategory.entries.forEach { cat ->
                            val selected = category == cat
                            FilterChip(
                                selected = selected,
                                onClick = { category = cat },
                                label = { Text(cat.arabicLabel) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                        }
                    }
                }

                // Prices Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = wholesaleText,
                        onValueChange = {
                            wholesaleText = it.filter { ch -> ch.isDigit() || ch == '.' }
                            validationError = null
                        },
                        label = { Text("سعر الجملة *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_wholesale_input")
                    )

                    OutlinedTextField(
                        value = retailText,
                        onValueChange = {
                            retailText = it.filter { ch -> ch.isDigit() || ch == '.' }
                            validationError = null
                        },
                        label = { Text("سعر التجزئة *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_retail_input")
                    )
                }

                // Auto-calculated Profit & Margin Preview
                Surface(
                    color = if (liveProfit >= 0) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "الربح التلقائي للقطعة",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = FormatUtils.formatCurrency(liveProfit),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (liveProfit >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "نسبة الربح %",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = FormatUtils.formatPercent(liveMargin),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (liveMargin >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                // Pack Size & Pack Price Row (Optional for Pack Sales)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = packSizeText,
                        onValueChange = {
                            packSizeText = it.filter { ch -> ch.isDigit() }
                            validationError = null
                        },
                        label = { Text("عدد حبات الباكت") },
                        placeholder = { Text("مثال: 12") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_pack_size_input")
                    )

                    OutlinedTextField(
                        value = packPriceText,
                        onValueChange = {
                            packPriceText = it.filter { ch -> ch.isDigit() || ch == '.' }
                            validationError = null
                        },
                        label = { Text("سعر الباكت (ر.ي)") },
                        placeholder = { Text("اختياري") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_pack_price_input")
                    )
                }

                // Stock Quantity & Barcode
                OutlinedTextField(
                    value = stockText,
                    onValueChange = {
                        stockText = it.filter { ch -> ch.isDigit() }
                        validationError = null
                    },
                    label = { Text("الكمية في المخزون (بالحبة) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_stock_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = barcode,
                        onValueChange = { barcode = it },
                        label = { Text("باركود الصنف") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_barcode_input")
                    )
                    OutlinedButton(
                        onClick = { barcode = FormatUtils.generateBarcode() },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(52.dp)
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("توليد")
                    }
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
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
                            .height(48.dp)
                    ) {
                        Text("إلغاء")
                    }

                    Button(
                        onClick = {
                            val parsedWholesale = wholesaleText.toDoubleOrNull()
                            val parsedRetail = retailText.toDoubleOrNull()
                            val parsedStock = stockText.toIntOrNull()
                            val parsedPackSize = if (packSizeText.isBlank()) 1 else packSizeText.toIntOrNull()
                            val parsedPackPrice = if (packPriceText.isBlank()) 0.0 else packPriceText.toDoubleOrNull()
                            when {
                                name.isBlank() -> validationError = "يرجى إدخال اسم الصنف"
                                parsedWholesale == null || parsedWholesale <= 0.0 ->
                                    validationError = "يرجى إدخال سعر جملة صحيح أكبر من 0"
                                parsedRetail == null || parsedRetail < 0.0 ->
                                    validationError = "يرجى إدخال سعر تجزئة صحيح"
                                parsedStock == null || parsedStock < 0 ->
                                    validationError = "يرجى إدخال كمية مخزون صحيحة"
                                parsedPackSize == null || parsedPackSize < 1 ->
                                    validationError = "عدد حبات الباكت يجب أن يكون 1 أو أكثر"
                                parsedPackPrice == null || parsedPackPrice < 0.0 ->
                                    validationError = "يرجى إدخال سعر باكت صحيح"
                                else -> onSave(
                                    name,
                                    category,
                                    parsedWholesale,
                                    parsedRetail,
                                    parsedStock,
                                    barcode,
                                    pickedPhotoUri,
                                    removeExistingPhoto,
                                    parsedPackSize,
                                    parsedPackPrice
                                )
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp)
                            .testTag("save_product_button")
                    ) {
                        Text(if (existingProduct == null) "حفظ الصنف" else "تحديث الصنف")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SellProductDialog(
    product: ProductEntity,
    onDismiss: () -> Unit,
    onConfirmSale: (quantity: Int, debtCustomerName: String?, debtDueDateMillis: Long?) -> Unit
) {
    var quantity by remember(product) { mutableIntStateOf(1) }
    var recordAsDebt by remember { mutableStateOf(false) }
    var customerName by remember { mutableStateOf("") }
    var dueDateMillis by remember {
        mutableLongStateOf(System.currentTimeMillis() + 7L * 24L * 60L * 60L * 1000L)
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val saleTotal = product.retailPrice * quantity
    val saleProfit = product.unitProfit * quantity
    val remaining = (product.stockQuantity - quantity).coerceAtLeast(0)

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = dueDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { dueDateMillis = it }
                        showDatePicker = false
                    }
                ) {
                    Text("تأكيد")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("إلغاء")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.PointOfSale,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "بيع: ${product.name}",
                    style = MaterialTheme.typography.titleLarge
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "المتوفر في المخزون: ${product.stockQuantity} قطعة • سعر القطعة: ${FormatUtils.formatCurrency(product.retailPrice)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Quantity Stepper
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { if (quantity > 1) quantity-- },
                            enabled = quantity > 1,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = "إنقاص الكمية")
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$quantity",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "الكمية المباعة",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { if (quantity < product.stockQuantity) quantity++ },
                            enabled = quantity < product.stockQuantity,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "زيادة الكمية")
                        }
                    }
                }

                // Live Profit Preview Box
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("إجمالي مبلغ البيع:", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = FormatUtils.formatCurrency(saleTotal),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("صافي ربح البيع:", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "+${FormatUtils.formatCurrency(saleProfit)}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("المتبقي في المخزون:", style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = "$remaining قطعة",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (remaining < 5) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Optional Credit/Debt Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "تسجيل كدين (آجل) على زبون",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Switch(
                        checked = recordAsDebt,
                        onCheckedChange = {
                            recordAsDebt = it
                            errorText = null
                        }
                    )
                }

                if (recordAsDebt) {
                    OutlinedTextField(
                        value = customerName,
                        onValueChange = {
                            customerName = it
                            errorText = null
                        },
                        label = { Text("اسم الزبون *") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Filled.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("تاريخ السداد: ${FormatUtils.formatDate(dueDateMillis)}")
                    }
                }

                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (recordAsDebt && customerName.isBlank()) {
                        errorText = "يرجى إدخال اسم الزبون لتسجيل الدين"
                    } else {
                        onConfirmSale(
                            quantity,
                            if (recordAsDebt) customerName else null,
                            if (recordAsDebt) dueDateMillis else null
                        )
                    }
                },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("confirm_sell_button")
            ) {
                Text("تأكيد البيع")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("إلغاء")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtFormDialog(
    existingDebt: DebtEntity?,
    onDismiss: () -> Unit,
    onSave: (customerName: String, amount: Double, dueDateMillis: Long, notes: String) -> Unit
) {
    var customerName by remember(existingDebt) { mutableStateOf(existingDebt?.customerName ?: "") }
    var amountText by remember(existingDebt) {
        mutableStateOf(existingDebt?.amount?.let { FormatUtils.formatNumber(it).replace(",", "") } ?: "")
    }
    var dueDateMillis by remember(existingDebt) {
        mutableLongStateOf(
            existingDebt?.dueDateMillis ?: (System.currentTimeMillis() + 7L * 24L * 60L * 60L * 1000L)
        )
    }
    var notes by remember(existingDebt) { mutableStateOf(existingDebt?.notes ?: "") }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = dueDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { dueDateMillis = it }
                        showDatePicker = false
                    }
                ) {
                    Text("تأكيد")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("إلغاء")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existingDebt == null) "تسجيل دين جديد" else "تعديل بيانات الدين",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = customerName,
                    onValueChange = {
                        customerName = it
                        errorText = null
                    },
                    label = { Text("اسم الزبون *") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("debt_customer_input")
                )

                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it.filter { ch -> ch.isDigit() || ch == '.' }
                        errorText = null
                    },
                    label = { Text("المبلغ (ر.ي) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("debt_amount_input")
                )

                OutlinedButton(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(Icons.Filled.CalendarToday, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("تاريخ السداد: ${FormatUtils.formatDate(dueDateMillis)}")
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات (اختياري)") },
                    maxLines = 2,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsedAmount = amountText.toDoubleOrNull()
                    when {
                        customerName.isBlank() -> errorText = "يرجى إدخال اسم الزبون"
                        parsedAmount == null || parsedAmount <= 0.0 ->
                            errorText = "يرجى إدخال مبلغ صحيح أكبر من 0"
                        else -> onSave(customerName, parsedAmount, dueDateMillis, notes)
                    }
                },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("save_debt_button")
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("إلغاء")
            }
        }
    )
}

@Composable
fun ConfirmDeleteDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = {
            Text(text = title, style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Text(text = message, style = MaterialTheme.typography.bodyMedium)
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.height(48.dp)
            ) {
                Text("حذف")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("إلغاء")
            }
        }
    )
}
