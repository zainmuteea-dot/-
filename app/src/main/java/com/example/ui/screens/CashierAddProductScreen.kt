package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.local.ProductEntity
import com.example.data.repository.ProductImageStorage
import com.example.ui.StoreUiState
import com.example.ui.components.CategoryBadge
import com.example.ui.components.ProductThumbnail
import com.example.ui.components.SaveFeedbackBanner
import com.example.ui.components.SaveFeedbackData
import com.example.ui.theme.AlertError
import com.example.ui.theme.BrandBackground
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandBlueTint
import com.example.ui.theme.BrandNavy
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.BrandOrangeTint
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.WarningAmber
import com.example.ui.util.FormatUtils
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun CashierAddProductScreen(
    uiState: StoreUiState,
    cashierName: String,
    onAddProduct: (
        name: String,
        categoryName: String,
        retailPrice: Double,
        stockQuantity: Int,
        barcode: String,
        pickedPhotoUri: Uri?,
        packSize: Int,
        packPrice: Double,
        onResult: (Result<Unit>) -> Unit
    ) -> Unit,
    onUpdateOwnStock: (
        product: ProductEntity,
        newStockQuantity: Int,
        onResult: (Result<Unit>) -> Unit
    ) -> Unit,
    onAddShopCategory: (String, (Result<String>) -> Unit) -> Unit = { _, _ -> },
    onAddProductWithWholesale: ((
        name: String,
        categoryName: String,
        wholesalePrice: Double,
        retailPrice: Double,
        stockQuantity: Int,
        barcode: String,
        pickedPhotoUri: Uri?,
        packSize: Int,
        packPrice: Double,
        onResult: (Result<Unit>) -> Unit
    ) -> Unit)? = null
) {
    val context = LocalContext.current

    // Single unified source of truth (never hardcoded; "الكل" is filter-only in SalesScreen)
    val availableCategories = remember(uiState.shopCategories) {
        uiState.shopCategories
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals("الكل", ignoreCase = true) }
            .distinct()
    }

    var name by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("") }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var wholesaleText by remember { mutableStateOf("") }
    var retailText by remember { mutableStateOf("") }
    var stockText by remember { mutableStateOf("") }
    var barcode by remember { mutableStateOf("") }
    var pickedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var photoStatusMessage by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var showAdminStockOnlyDialog by remember { mutableStateOf(false) }
    var isOwnProductsExpanded by remember { mutableStateOf(false) }
    var saveFeedback by remember { mutableStateOf<SaveFeedbackData?>(null) }

    val coroutineScope = rememberCoroutineScope()

    fun preparePickedImage(rawUri: Uri) {
        coroutineScope.launch {
            val prepared = ProductImageStorage.preparePickedImageToCache(context, rawUri)
            prepared.onSuccess { img ->
                pickedPhotoUri = img.previewUri
                photoStatusMessage = null
            }.onFailure { err ->
                pickedPhotoUri = null
                photoStatusMessage = err.message ?: "تعذر معالجة الصورة المختارة"
            }
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) preparePickedImage(uri)
    }

    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val capturedUri = pendingCameraUri
        val capturedFile = pendingCameraFile
        if (success && capturedUri != null) {
            preparePickedImage(capturedUri)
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
        }.onFailure { err ->
            pendingCameraFile = null
            pendingCameraUri = null
            photoStatusMessage = "تعذر فتح الكاميرا: ${err.localizedMessage ?: err.javaClass.simpleName}"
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
            filePickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }.onFailure { err ->
            photoStatusMessage = "تعذر فتح منتقي الصور: ${err.localizedMessage ?: err.javaClass.simpleName}"
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Compact single-screen form; verticalScroll kept strictly as fallback for keyboard / tiny screens / own-products list
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("cashier_add_product_screen"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
            tonalElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Compact Header (~36dp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.AddBox,
                                contentDescription = null,
                                tint = BrandBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "إضافة منتج جديد للمخزون",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "المُضيف: $cashierName",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Row 1: Small Photo Square beside Product Name + Compact Action Pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                                RoundedCornerShape(14.dp)
                            )
                            .clickable { launchFilePicker() },
                        contentAlignment = Alignment.Center
                    ) {
                        if (pickedPhotoUri != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(pickedPhotoUri)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = "صورة المنتج",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.AddAPhoto,
                                contentDescription = "إضافة صورة اختيارية",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        CompactLabeledField(
                            value = name,
                            onValueChange = { name = it; validationError = null },
                            label = "اسم المنتج",
                            placeholder = "مثال: دفتر سلك",
                            required = true,
                            height = 48.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cashier_product_name_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompactActionPill(
                                label = "تصوير",
                                icon = Icons.Filled.PhotoCamera,
                                tint = BrandNavy,
                                bgColor = BrandBackground,
                                borderColor = SoftBorder,
                                onClick = { requestCameraAndCapture() },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cashier_product_camera_button")
                            )
                            CompactActionPill(
                                label = "ملف",
                                icon = Icons.Filled.FolderOpen,
                                tint = BrandBlue,
                                bgColor = BrandBlueTint.copy(alpha = 0.65f),
                                borderColor = BrandBlue.copy(alpha = 0.25f),
                                onClick = { launchFilePicker() },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cashier_product_file_button")
                            )
                            if (pickedPhotoUri != null) {
                                IconButton(
                                    onClick = { pickedPhotoUri = null }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(BrandOrangeTint)
                                            .border(1.dp, AlertError.copy(alpha = 0.4f), RoundedCornerShape(8.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "إزالة الصورة",
                                            tint = AlertError,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (photoStatusMessage != null) {
                    Text(
                        text = photoStatusMessage!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = WarningAmber
                    )
                }

                // Row 2: Unified Shop Categories in ONE Horizontally Scrollable Row + "+ جديد"
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cashier_category_row"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item(key = "cashier_add_new_cat") {
                        FilterChip(
                            selected = false,
                            onClick = { showAddCategoryDialog = true },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "إضافة قسم جديد",
                                    tint = BrandOrange,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = "جديد",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = BrandOrangeTint,
                                labelColor = BrandOrange
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = false,
                                borderColor = BrandOrange.copy(alpha = 0.45f)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("cashier_add_category_button")
                        )
                    }
                    itemsIndexed(availableCategories, key = { idx, c -> "$idx-$c" }) { index, catName ->
                        val isSelected = selectedCategory.equals(catName, ignoreCase = true)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedCategory = catName
                                validationError = null
                            },
                            leadingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            } else null,
                            label = {
                                Text(
                                    text = catName,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = BrandBackground,
                                labelColor = BrandNavy,
                                selectedContainerColor = BrandOrange,
                                selectedLabelColor = Color.White
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = SoftBorder,
                                selectedBorderColor = BrandOrange
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("cashier_cat_$index")
                        )
                    }
                }

                // Row 3: Wholesale Price & Retail Price Side-by-Side (<= 56dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactLabeledField(
                        value = wholesaleText,
                        onValueChange = { wholesaleText = it; validationError = null },
                        label = "سعر الجملة",
                        placeholder = "0",
                        suffixText = FormatUtils.currencyLabel(),
                        suffixColor = BrandBlue,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        height = 48.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cashier_product_wholesale_input")
                    )
                    CompactLabeledField(
                        value = retailText,
                        onValueChange = { retailText = it; validationError = null },
                        label = "سعر البيع",
                        placeholder = "0",
                        required = true,
                        suffixText = FormatUtils.currencyLabel(),
                        suffixColor = BrandOrange,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        height = 48.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cashier_product_price_input")
                    )
                }

                // Row 4: Stock Quantity
                CompactLabeledField(
                    value = stockText,
                    onValueChange = { stockText = it.filter { ch -> ch.isDigit() }; validationError = null },
                    label = "الكمية المتوفرة",
                    placeholder = "0",
                    required = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    height = 48.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cashier_product_stock_input")
                )

                // Row 4: Barcode + Generate Button (<= 56dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactLabeledField(
                        value = barcode,
                        onValueChange = { barcode = it },
                        label = "الباركود (اختياري)",
                        placeholder = "629...",
                        fontFamily = FontFamily.Monospace,
                        textDirection = TextDirection.Ltr,
                        height = 48.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cashier_product_barcode_input")
                    )
                    FilledTonalButton(
                        onClick = { barcode = FormatUtils.generateBarcode() },
                        shape = RoundedCornerShape(11.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("cashier_generate_barcode_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = "توليد باركود",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "توليد",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = AlertError
                    )
                }

                // Save Button immediately visible with form
                Button(
                    onClick = {
                        val trimmedName = name.trim()
                        val trimmedCategory = selectedCategory.trim()
                        val parsedWholesale = wholesaleText.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull() ?: 0.0
                        val parsedRetail = retailText.trim().toDoubleOrNull()
                        val parsedStock = stockText.trim().toIntOrNull()

                        when {
                            trimmedName.isEmpty() -> validationError = "يرجى إدخال اسم المنتج"
                            trimmedCategory.isEmpty() -> validationError = "يرجى اختيار القسم أو إضافة قسم جديد"
                            parsedWholesale < 0.0 -> validationError = "سعر الجملة لا يمكن أن يكون سالباً"
                            parsedRetail == null || parsedRetail <= 0.0 -> validationError = "يرجى إدخال سعر بيع صحيح أكبر من صفر"
                            parsedStock == null || parsedStock < 0 -> validationError = "يرجى إدخال كمية صحيحة"
                            else -> {
                                validationError = null
                                isSaving = true
                                val handleResult: (Result<Unit>) -> Unit = { result ->
                                    isSaving = false
                                    if (result.isSuccess) {
                                        val savedName = trimmedName
                                        name = ""
                                        selectedCategory = ""
                                        wholesaleText = ""
                                        retailText = ""
                                        stockText = ""
                                        barcode = ""
                                        pickedPhotoUri = null
                                        photoStatusMessage = null
                                        validationError = null
                                        isOwnProductsExpanded = false
                                        saveFeedback = SaveFeedbackData(
                                            isSuccess = true,
                                            title = "تمت إضافة المنتج بنجاح",
                                            subtitle = savedName
                                        )
                                    } else {
                                        val errMsg = result.exceptionOrNull()?.message ?: "تعذر إضافة المنتج"
                                        validationError = errMsg
                                        saveFeedback = SaveFeedbackData(
                                            isSuccess = false,
                                            title = "فشل حفظ المنتج",
                                            subtitle = errMsg
                                        )
                                    }
                                }
                                if (onAddProductWithWholesale != null) {
                                    onAddProductWithWholesale(
                                        trimmedName,
                                        trimmedCategory,
                                        parsedWholesale,
                                        parsedRetail,
                                        parsedStock,
                                        barcode.trim(),
                                        pickedPhotoUri,
                                        1,
                                        0.0,
                                        handleResult
                                    )
                                } else {
                                    onAddProduct(
                                        trimmedName,
                                        trimmedCategory,
                                        parsedRetail,
                                        parsedStock,
                                        barcode.trim(),
                                        pickedPhotoUri,
                                        1,
                                        0.0,
                                        handleResult
                                    )
                                }
                            }
                        }
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandOrange,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("cashier_save_product_button")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "إضافة المنتج للمخزون المشترك",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Collapsible own added products section (collapsed by default)
        val arrowRotation by animateFloatAsState(
            targetValue = if (isOwnProductsExpanded) 180f else 0f,
            animationSpec = tween(220),
            label = "cashier_own_products_arrow_rotation"
        )
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    onClick = { isOwnProductsExpanded = !isOwnProductsExpanded },
                    color = Color.Transparent,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("cashier_own_products_toggle")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "المنتجات التي أضفتها (${uiState.cashierAddedProducts.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = if (isOwnProductsExpanded) "طي القائمة" else "توسيع القائمة",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .size(22.dp)
                                .rotate(arrowRotation)
                        )
                    }
                }

                AnimatedVisibility(
                    visible = isOwnProductsExpanded,
                    enter = expandVertically(animationSpec = tween(240)) + fadeIn(animationSpec = tween(180)),
                    exit = shrinkVertically(animationSpec = tween(200)) + fadeOut(animationSpec = tween(140))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (uiState.cashierAddedProducts.isEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Inventory2,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(28.dp)
                                )
                                Column {
                                    Text(
                                        text = "لم تضف أي منتجات بعد",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "أي منتج تضيفه سيظهر هنا وفي شاشة البيع فوراً.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            uiState.cashierAddedProducts.forEach { product ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = BrandBackground,
                                    border = BorderStroke(1.dp, SoftBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cashier_added_product_${product.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        ProductThumbnail(
                                            imageUrl = product.resolvedDisplayImage,
                                            category = product.categoryEnum,
                                            productName = product.name,
                                            size = 48.dp,
                                            imageVersion = product.updatedAt
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = product.name,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                CategoryBadge(category = product.categoryEnum)
                                                Text(
                                                    text = FormatUtils.formatCurrency(product.retailPrice),
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = BrandOrange
                                                )
                                            }
                                            Text(
                                                text = "الجملة: ${FormatUtils.formatCurrency(product.wholesalePrice)} • الربح: ${FormatUtils.formatCurrency(product.unitProfit)}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = if (product.unitProfit < 0.0) AlertError else BrandBlue,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val stockLabel = if (product.stockQuantity <= 0) "نفد" else "المتوفر: ${product.stockQuantity}"
                                            val stockColor = when {
                                                product.stockQuantity <= 0 -> AlertError
                                                product.stockQuantity < 5 -> WarningAmber
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                            Text(
                                                text = stockLabel,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = stockColor,
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .clickable { showAdminStockOnlyDialog = true }
                                                    .padding(top = 4.dp)
                                            )
                                        }
                                        FilledTonalButton(
                                            onClick = { showAdminStockOnlyDialog = true },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("edit_own_stock_button_${product.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Edit,
                                                contentDescription = "تعديل الكمية من صلاحيات الإدارة",
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("الكمية")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        }

        SaveFeedbackBanner(
            feedback = saveFeedback,
            onDismiss = { saveFeedback = null },
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    if (showAdminStockOnlyDialog) {
        AdminOnlyStockAdjustmentDialog(
            onDismiss = { showAdminStockOnlyDialog = false }
        )
    }

    if (showAddCategoryDialog) {
        AddShopCategoryDialog(
            onDismiss = { showAddCategoryDialog = false },
            onConfirm = { newCategoryName ->
                onAddShopCategory(newCategoryName) { result ->
                    result.onSuccess { savedName ->
                        selectedCategory = savedName
                        validationError = null
                        showAddCategoryDialog = false
                    }
                }
            }
        )
    }
}
