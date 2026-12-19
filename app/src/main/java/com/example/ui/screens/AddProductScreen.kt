package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.local.ProductEntity
import com.example.data.model.ProductCategory
import com.example.data.model.ProductUnit
import com.example.data.repository.ProductImageStorage
import com.example.ui.components.ProductThumbnail
import com.example.ui.components.SaveFeedbackBanner
import com.example.ui.components.SaveFeedbackData
import com.example.ui.components.rememberDecodedBase64Bitmap
import com.example.ui.dialogs.BarcodeScannerDialog
import com.example.ui.theme.AlertError
import com.example.ui.theme.BrandBackground
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandBlueTint
import com.example.ui.theme.BrandNavy
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.BrandOrangeTint
import com.example.ui.theme.BrandSurface
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.TextMuted
import com.example.ui.theme.WarningAmber
import com.example.ui.util.FormatUtils
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun AddProductScreen(
    existingProduct: ProductEntity? = null,
    canEditWholesaleCost: Boolean,
    allProducts: List<ProductEntity>,
    shopCategories: List<String>,
    cashierAddedProducts: List<ProductEntity> = emptyList(),
    applySystemBarPadding: Boolean = true,
    onAddShopCategory: (String, (Result<String>) -> Unit) -> Unit,
    onSaveProduct: (
        name: String,
        categoryName: String,
        wholesalePrice: Double,
        retailPrice: Double,
        wholesaleSalePrice: Double,
        stockQuantity: Int,
        barcode: String,
        pickedPhotoUri: Uri?,
        removeExistingPhoto: Boolean,
        packSize: Int,
        packPrice: Double,
        unit: String,
        description: String,
        isAvailableForSale: Boolean,
        onResult: (Result<Unit>) -> Unit
    ) -> Unit,
    onUpdateCashierOwnStock: (ProductEntity, Int) -> Unit = { _, _ -> },
    onCancel: () -> Unit,
    onShowMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isEditMode = existingProduct != null

    BackHandler(onBack = onCancel)

    val existingBarcodes = remember(allProducts, existingProduct?.id) {
        allProducts
            .filter { it.id != existingProduct?.id }
            .map { it.barcode.trim() }
            .filter { it.isNotEmpty() }
    }

    // Single unified source of truth matching InventoryScreen & SalesScreen (never hardcoded; "الكل" is filter-only)
    val availableCategories = remember(shopCategories, existingProduct?.categoryDisplayLabel) {
        val merged = linkedMapOf<String, String>()
        shopCategories.forEach { raw ->
            val trimmed = raw.trim()
            if (trimmed.isNotBlank() && !trimmed.equals("الكل", ignoreCase = true)) {
                merged.putIfAbsent(trimmed.lowercase(), trimmed)
            }
        }
        val currentProductCat = existingProduct?.categoryDisplayLabel?.trim().orEmpty()
        if (currentProductCat.isNotBlank() && !currentProductCat.equals("الكل", ignoreCase = true)) {
            merged.putIfAbsent(currentProductCat.lowercase(), currentProductCat)
        }
        merged.values.toList()
    }

    var name by remember(existingProduct?.id) { mutableStateOf(existingProduct?.name.orEmpty()) }
    var selectedCategory by remember(existingProduct?.id) {
        mutableStateOf(
            existingProduct?.categoryDisplayLabel
                ?.takeIf { it.isNotBlank() }
                ?: ""
        )
    }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var showAdminStockOnlyDialog by remember { mutableStateOf(false) }

    var barcode by remember(existingProduct?.id) {
        mutableStateOf(
            existingProduct?.barcode?.trim()?.takeIf { it.isNotEmpty() }
                ?: FormatUtils.generateUniqueBarcode(existingBarcodes)
        )
    }
    var isBarcodeAutoGenerated by remember(existingProduct?.id) {
        mutableStateOf(existingProduct == null || existingProduct.barcode.isBlank())
    }

    var wholesalePriceText by remember(existingProduct?.id) {
        mutableStateOf(
            existingProduct?.let { prod ->
                val effective = if (prod.wholesalePrice > 0.0) prod.wholesalePrice else prod.wholesaleSalePrice
                effective.takeIf { it > 0.0 }?.let { FormatUtils.formatPlainDecimal(it) }
            }.orEmpty()
        )
    }
    var retailPriceText by remember(existingProduct?.id) {
        mutableStateOf(
            existingProduct?.retailPrice?.takeIf { it > 0.0 }?.let { FormatUtils.formatPlainDecimal(it) }.orEmpty()
        )
    }
    var stockText by remember(existingProduct?.id) {
        mutableStateOf(existingProduct?.stockQuantity?.toString() ?: "0")
    }
    var selectedUnit by remember(existingProduct?.id) {
        mutableStateOf(ProductUnit.fromLabel(existingProduct?.unit ?: ProductUnit.PIECE.arabicLabel).arabicLabel)
    }
    var description by remember(existingProduct?.id) {
        mutableStateOf(existingProduct?.description.orEmpty())
    }
    var isAvailableForSale by remember(existingProduct?.id) {
        mutableStateOf(existingProduct?.isAvailableForSale ?: true)
    }

    var pickedPhotoUri by remember(existingProduct?.id) { mutableStateOf<Uri?>(null) }
    var removeExistingPhoto by remember(existingProduct?.id) { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var isPreparingImage by remember { mutableStateOf(false) }
    var imageError by remember(existingProduct?.id) { mutableStateOf<String?>(null) }
    var preparedImageKb by remember(existingProduct?.id) { mutableStateOf<Long?>(null) }

    var showScanner by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var isOwnProductsExpanded by remember { mutableStateOf(false) }
    var saveFeedback by remember { mutableStateOf<SaveFeedbackData?>(null) }

    fun processSelectedImage(rawUri: Uri) {
        isPreparingImage = true
        imageError = null
        validationError = null
        scope.launch {
            val preparedResult = ProductImageStorage.preparePickedImageToCache(context, rawUri)
            isPreparingImage = false
            preparedResult.onSuccess { prepared ->
                pickedPhotoUri = prepared.previewUri
                removeExistingPhoto = false
                imageError = null
                preparedImageKb = (prepared.sizeBytes / 1024L).coerceAtLeast(1L)
            }.onFailure { err ->
                pickedPhotoUri = null
                preparedImageKb = null
                val reason = err.message ?: "تعذر معالجة الصورة المختارة: ${err.javaClass.simpleName}"
                imageError = reason
                validationError = reason
                onShowMessage(reason)
            }
        }
    }

    LaunchedEffect(existingBarcodes) {
        if (!isEditMode && isBarcodeAutoGenerated) {
            val trimmed = barcode.trim()
            if (trimmed.isEmpty() || existingBarcodes.any { it.equals(trimmed, ignoreCase = true) }) {
                barcode = FormatUtils.generateUniqueBarcode(existingBarcodes)
            }
        }
    }

    val duplicateProduct = remember(barcode, allProducts, existingProduct?.id) {
        val clean = barcode.trim()
        if (clean.isEmpty()) null else {
            allProducts.firstOrNull { product ->
                product.id != existingProduct?.id &&
                    product.barcode.trim().equals(clean, ignoreCase = true)
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) processSelectedImage(uri)
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val captured = pendingCameraUri
        if (success && captured != null) processSelectedImage(captured)
    }

    fun launchCameraCapture() {
        runCatching {
            val dir = File(context.cacheDir, "camera_captures").apply { mkdirs() }
            val photoFile = File(dir, "product_capture_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photoFile
            )
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        }.onFailure {
            onShowMessage("تعذر فتح الكاميرا: ${it.localizedMessage ?: ""}")
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchCameraCapture()
        else onShowMessage("يجب منح إذن الكاميرا لالتقاط صورة المنتج")
    }

    fun requestCameraPhoto() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) launchCameraCapture()
        else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    val existingBase64Bitmap = rememberDecodedBase64Bitmap(
        if (!removeExistingPhoto) existingProduct?.resolvedImageBase64 else null
    )
    val previewModel: Any? = when {
        pickedPhotoUri != null -> pickedPhotoUri
        existingBase64Bitmap != null -> existingBase64Bitmap
        !removeExistingPhoto && !existingProduct?.resolvedImageUrl.isNullOrBlank() -> existingProduct?.resolvedImageUrl
        else -> null
    }

    val parsedWholesaleLive = wholesalePriceText.trim().replace(',', '.').toDoubleOrNull() ?: 0.0
    val parsedRetailLive = retailPriceText.trim().replace(',', '.').toDoubleOrNull() ?: 0.0
    val liveProfit = parsedRetailLive - parsedWholesaleLive
    val hasNegativeProfit = (wholesalePriceText.isNotBlank() || retailPriceText.isNotBlank()) &&
        liveProfit < 0.0
    val profitPercent = if (parsedWholesaleLive > 0.0) {
        (liveProfit / parsedWholesaleLive) * 100.0
    } else {
        0.0
    }

    val rootInsetsModifier = if (applySystemBarPadding) {
        Modifier.statusBarsPadding()
    } else {
        Modifier
    }
    val bottomInsetsModifier = if (applySystemBarPadding) {
        Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BrandBackground)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(rootInsetsModifier)
                .testTag("add_product_screen")
        ) {
        // Compact Top Header (~48dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = BrandSurface,
                border = BorderStroke(1.dp, SoftBorder),
                shadowElevation = 1.dp
            ) {
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("add_product_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "رجوع",
                        tint = BrandNavy,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = if (isEditMode) "تعديل المنتج" else "إضافة منتج جديد",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp
                    ),
                    color = BrandNavy,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(2.5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(BrandOrange)
                )
            }

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(BrandNavy),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.ShoppingBag,
                    contentDescription = "المتجر",
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(BrandOrange)
                )
            }
        }

        // Compact Single-Screen Form (verticalScroll kept strictly as fallback for keyboard / tiny screens)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Main Compact Form Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = BrandSurface,
                    border = BorderStroke(1.dp, SoftBorder),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        // Row 1: Small Photo Square + Product Name & Compact Photo Actions
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(78.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(BrandBackground.copy(alpha = 0.7f))
                                    .clickable {
                                        galleryLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                    .testTag("product_photo_preview_box"),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawRoundRect(
                                        color = BrandBlue.copy(alpha = 0.35f),
                                        cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                                        style = Stroke(
                                            width = 1.2.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f)
                                        )
                                    )
                                }
                                when {
                                    isPreparingImage -> {
                                        CircularProgressIndicator(
                                            color = BrandOrange,
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    pickedPhotoUri == null && existingBase64Bitmap != null -> {
                                        Image(
                                            bitmap = existingBase64Bitmap,
                                            contentDescription = "صورة المنتج",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    previewModel != null -> {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(previewModel)
                                                .crossfade(true)
                                                .memoryCachePolicy(
                                                    if (pickedPhotoUri != null) CachePolicy.DISABLED else CachePolicy.ENABLED
                                                )
                                                .diskCachePolicy(
                                                    if (pickedPhotoUri != null) CachePolicy.DISABLED else CachePolicy.ENABLED
                                                )
                                                .build(),
                                            contentDescription = "صورة المنتج",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(2.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                        )
                                        preparedImageKb?.let { kb ->
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = BrandNavy.copy(alpha = 0.82f),
                                                modifier = Modifier
                                                    .align(Alignment.BottomCenter)
                                                    .padding(bottom = 3.dp)
                                            ) {
                                                Text(
                                                    text = "${kb}KB",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                    else -> {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Image,
                                                contentDescription = "إضافة صورة",
                                                tint = BrandBlue,
                                                modifier = Modifier.size(22.dp)
                                            )
                                            Text(
                                                text = "صورة",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = BrandNavy
                                            )
                                        }
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(0.dp)
                            ) {
                                CompactLabeledField(
                                    value = name,
                                    onValueChange = {
                                        name = it
                                        validationError = null
                                    },
                                    label = "اسم المنتج",
                                    placeholder = "مثال: نوتة أو كيبورد",
                                    required = true,
                                    height = 48.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("product_name_input")
                                )

                                // Compact photo action pills with full 48dp touch target height
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CompactActionPill(
                                        label = "كاميرا",
                                        icon = Icons.Filled.CameraAlt,
                                        tint = BrandNavy,
                                        bgColor = BrandBackground,
                                        borderColor = SoftBorder,
                                        onClick = { requestCameraPhoto() },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("capture_product_photo_button")
                                    )
                                    CompactActionPill(
                                        label = "معرض",
                                        icon = Icons.Filled.PhotoLibrary,
                                        tint = BrandBlue,
                                        bgColor = BrandBlueTint.copy(alpha = 0.65f),
                                        borderColor = BrandBlue.copy(alpha = 0.25f),
                                        onClick = {
                                            galleryLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("pick_product_gallery_button")
                                    )
                                    if (previewModel != null) {
                                        IconButton(
                                            onClick = {
                                                pickedPhotoUri = null
                                                preparedImageKb = null
                                                imageError = null
                                                removeExistingPhoto = true
                                            },
                                            modifier = Modifier.testTag("remove_product_photo_button")
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(BrandOrangeTint)
                                                    .border(1.dp, BrandOrange.copy(alpha = 0.4f), RoundedCornerShape(8.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.DeleteOutline,
                                                    contentDescription = "إزالة الصورة",
                                                    tint = BrandOrange,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (imageError != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = BrandOrangeTint,
                                border = BorderStroke(1.dp, BrandOrange),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("product_image_error_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Warning,
                                        contentDescription = "خطأ في الصورة",
                                        tint = BrandOrange,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = imageError.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = BrandNavy,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Row 2: ALL Inventory Categories wrapped automatically in rows + "+ جديد"
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("product_category_row"),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FilterChip(
                                selected = false,
                                onClick = { showAddCategoryDialog = true },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = "إضافة تصنيف جديد",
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
                                    .testTag("inline_add_category_button")
                            )
                            availableCategories.forEachIndexed { index, catName ->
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
                                        .testTag("product_category_chip_$index")
                                )
                            }
                        }

                        // Row 3: Wholesale Price & Retail Price Side-by-Side
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompactLabeledField(
                                value = wholesalePriceText,
                                onValueChange = {
                                    wholesalePriceText = it
                                    validationError = null
                                },
                                label = "سعر الجملة",
                                placeholder = "0",
                                suffixText = FormatUtils.currencyLabel(),
                                suffixColor = BrandBlue,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                height = 48.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("product_wholesale_price_input")
                            )
                            CompactLabeledField(
                                value = retailPriceText,
                                onValueChange = {
                                    retailPriceText = it
                                    validationError = null
                                },
                                label = "سعر البيع",
                                placeholder = "0",
                                required = true,
                                suffixText = FormatUtils.currencyLabel(),
                                suffixColor = BrandOrange,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                height = 48.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("product_retail_price_input")
                            )
                        }

                        // Compact single-line live profit strip
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (hasNegativeProfit) {
                                AlertError.copy(alpha = 0.12f)
                            } else {
                                BrandBlueTint.copy(alpha = 0.55f)
                            },
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (hasNegativeProfit) AlertError else BrandBlue.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("product_profit_display")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = if (hasNegativeProfit) {
                                        Modifier.testTag("negative_profit_warning")
                                    } else {
                                        Modifier
                                    }
                                ) {
                                    if (hasNegativeProfit) {
                                        Icon(
                                            imageVector = Icons.Filled.Warning,
                                            contentDescription = "تحذير ربح سالب",
                                            tint = AlertError,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = if (hasNegativeProfit) "ربح سالب (خسارة):" else "الربح للحبة:",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (hasNegativeProfit) AlertError else TextMuted,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = FormatUtils.formatCurrency(liveProfit),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (hasNegativeProfit) AlertError else BrandBlue,
                                        maxLines = 1
                                    )
                                }
                                if (parsedWholesaleLive > 0.0) {
                                    Text(
                                        text = FormatUtils.formatPercent(profitPercent),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (hasNegativeProfit) AlertError else BrandNavy,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // Row 4: Stock Quantity & Barcode Side-by-Side
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompactLabeledField(
                                value = stockText,
                                onValueChange = { next ->
                                    stockText = next.filter { it.isDigit() }.take(6)
                                    validationError = null
                                },
                                label = "الكمية",
                                placeholder = "0",
                                required = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                height = 48.dp,
                                modifier = Modifier
                                    .weight(0.38f)
                                    .testTag("product_stock_input")
                            )
                            CompactLabeledField(
                                value = barcode,
                                onValueChange = { next ->
                                    barcode = next.filter { !it.isWhitespace() }.take(32)
                                    isBarcodeAutoGenerated = false
                                    validationError = null
                                },
                                label = if (duplicateProduct != null) "باركود مكرر!" else "الباركود",
                                placeholder = "629...",
                                required = true,
                                isError = duplicateProduct != null,
                                fontFamily = FontFamily.Monospace,
                                textDirection = TextDirection.Ltr,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                height = 48.dp,
                                modifier = Modifier
                                    .weight(0.62f)
                                    .testTag("product_barcode_input")
                            )
                        }

                        // Compact 48dp micro-toolbar for Stock (-/+) and Barcode (Regenerate / Scan)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(0.38f),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        val current = stockText.toIntOrNull() ?: 0
                                        stockText = (current - 1).coerceAtLeast(0).toString()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("stock_decrement_button")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(30.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(BrandBackground)
                                            .border(1.dp, SoftBorder, RoundedCornerShape(8.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Remove,
                                            contentDescription = "إنقاص الكمية",
                                            tint = BrandNavy,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        val current = stockText.toIntOrNull() ?: 0
                                        stockText = (current + 1).toString()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("stock_increment_button")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(30.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(BrandOrangeTint)
                                            .border(1.dp, BrandOrange.copy(alpha = 0.4f), RoundedCornerShape(8.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = "زيادة الكمية",
                                            tint = BrandOrange,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.weight(0.62f),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CompactActionPill(
                                    label = "توليد",
                                    icon = Icons.Filled.Refresh,
                                    tint = BrandBlue,
                                    bgColor = BrandBlueTint.copy(alpha = 0.7f),
                                    borderColor = BrandBlue.copy(alpha = 0.25f),
                                    onClick = {
                                        barcode = FormatUtils.generateUniqueBarcode(
                                            existingBarcodes + barcode.trim()
                                        )
                                        isBarcodeAutoGenerated = true
                                        validationError = null
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("regenerate_barcode_button")
                                )
                                CompactActionPill(
                                    label = "مسح",
                                    icon = Icons.Filled.QrCodeScanner,
                                    tint = BrandOrange,
                                    bgColor = BrandOrangeTint,
                                    borderColor = BrandOrange.copy(alpha = 0.35f),
                                    onClick = { showScanner = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("scan_product_barcode_button")
                                )
                            }
                        }

                        if (duplicateProduct != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = BrandOrangeTint,
                                border = BorderStroke(1.dp, BrandOrange),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("duplicate_barcode_warning")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Warning,
                                        contentDescription = "تحذير تكرار الباركود",
                                        tint = BrandOrange,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "باركود مستخدم للمنتج \"${duplicateProduct.name}\" — غيّره أو ولّد جديداً.",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = BrandNavy,
                                        maxLines = 2
                                    )
                                }
                            }
                        }

                        // Row 5: Unit Segmented Row + Available Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = BrandBackground,
                                border = BorderStroke(1.dp, SoftBorder),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    ProductUnit.entries.forEach { unitOption ->
                                        val isSelected = selectedUnit == unitOption.arabicLabel
                                        Surface(
                                            onClick = { selectedUnit = unitOption.arabicLabel },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isSelected) BrandNavy else Color.Transparent,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("unit_option_${unitOption.name.lowercase()}")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = unitOption.arabicLabel,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isSelected) Color.White else BrandNavy,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "متاح",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isAvailableForSale) BrandOrange else TextMuted
                                )
                                Switch(
                                    checked = isAvailableForSale,
                                    onCheckedChange = { isAvailableForSale = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = BrandOrange,
                                        checkedBorderColor = BrandOrange,
                                        uncheckedThumbColor = Color.White,
                                        uncheckedTrackColor = BrandBlue.copy(alpha = 0.25f),
                                        uncheckedBorderColor = SoftBorder
                                    ),
                                    modifier = Modifier.testTag("product_available_switch")
                                )
                            }
                        }

                        // Row 6: Compact Single-Line Optional Description (<= 56dp)
                        CompactLabeledField(
                            value = description,
                            onValueChange = { description = it.take(200) },
                            label = "وصف مختصر (اختياري)",
                            placeholder = "ملاحظة قصيرة عن المنتج...",
                            suffixText = "${description.length}/200",
                            suffixColor = TextMuted,
                            height = 48.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("product_description_input")
                        )
                    }
                }

                // Validation Error Banner (only visible on error)
                if (validationError != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BrandOrangeTint,
                        border = BorderStroke(1.dp, BrandOrange),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_product_validation_error")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = "خطأ في الإدخال",
                                tint = BrandOrange,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                validationError.orEmpty().lines().forEach { line ->
                                    val trimmed = line.trim()
                                    val isTechLine = trimmed.startsWith("StorageException") ||
                                        trimmed.startsWith("bucket:") ||
                                        trimmed.startsWith("path:") ||
                                        trimmed.startsWith("url:") ||
                                        trimmed.startsWith("Object ")
                                    Text(
                                        text = line,
                                        style = if (isTechLine) {
                                            MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                textDirection = TextDirection.Ltr
                                            )
                                        } else {
                                            MaterialTheme.typography.bodySmall
                                        },
                                        fontWeight = if (isTechLine) FontWeight.SemiBold else FontWeight.Bold,
                                        color = BrandNavy,
                                        textAlign = if (isTechLine) TextAlign.Left else TextAlign.Start,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }

                // Collapsible cashier's own products section (collapsed by default)
                if (!canEditWholesaleCost && cashierAddedProducts.isNotEmpty()) {
                    val arrowRotation by animateFloatAsState(
                        targetValue = if (isOwnProductsExpanded) 180f else 0f,
                        animationSpec = tween(220),
                        label = "own_products_arrow_rotation"
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = BrandSurface,
                        border = BorderStroke(1.dp, SoftBorder),
                        modifier = Modifier.fillMaxWidth()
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
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "المنتجات التي أضفتها (${cashierAddedProducts.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = BrandNavy,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                        contentDescription = if (isOwnProductsExpanded) "طي القائمة" else "توسيع القائمة",
                                        tint = BrandNavy,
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
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    cashierAddedProducts.forEach { product ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = BrandBackground,
                                            border = BorderStroke(1.dp, SoftBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                ProductThumbnail(
                                                    imageUrl = product.resolvedDisplayImage,
                                                    category = product.category,
                                                    size = 42.dp,
                                                    imageVersion = product.updatedAt
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = product.name,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = BrandNavy,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = "${product.categoryDisplayLabel} • بيع: ${FormatUtils.formatCurrency(product.retailPrice)} • الجملة: ${FormatUtils.formatCurrency(product.wholesalePrice)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = TextMuted,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    val stockStatusText = if (product.stockQuantity <= 0) "نفد" else "المتوفر: ${product.stockQuantity}"
                                                    val stockStatusColor = when {
                                                        product.stockQuantity <= 0 -> AlertError
                                                        product.stockQuantity < 5 -> WarningAmber
                                                        else -> BrandBlue
                                                    }
                                                    Row(
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = "الربح: ${FormatUtils.formatCurrency(product.unitProfit)}",
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                            color = if (product.unitProfit < 0.0) AlertError else BrandNavy,
                                                            maxLines = 1
                                                        )
                                                        Text(
                                                            text = stockStatusText,
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                            color = stockStatusColor,
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    IconButton(
                                                        onClick = {
                                                            if (!canEditWholesaleCost) {
                                                                showAdminStockOnlyDialog = true
                                                            } else if (product.stockQuantity > 0) {
                                                                onUpdateCashierOwnStock(product, product.stockQuantity - 1)
                                                            }
                                                        },
                                                        modifier = Modifier.testTag("own_product_dec_${product.id}")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Remove,
                                                            contentDescription = "إنقاص الكمية",
                                                            tint = if (canEditWholesaleCost) BrandNavy else TextMuted,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier
                                                            .heightIn(min = 48.dp)
                                                            .clickable {
                                                                if (!canEditWholesaleCost) {
                                                                    showAdminStockOnlyDialog = true
                                                                }
                                                            }
                                                            .padding(horizontal = 6.dp)
                                                            .testTag("own_product_qty_${product.id}")
                                                    ) {
                                                        Text(
                                                            text = "${product.stockQuantity}",
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = BrandBlue
                                                        )
                                                    }
                                                    IconButton(
                                                        onClick = {
                                                            if (!canEditWholesaleCost) {
                                                                showAdminStockOnlyDialog = true
                                                            } else {
                                                                onUpdateCashierOwnStock(product, product.stockQuantity + 1)
                                                            }
                                                        },
                                                        modifier = Modifier.testTag("own_product_inc_${product.id}")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Add,
                                                            contentDescription = "زيادة الكمية",
                                                            tint = if (canEditWholesaleCost) BrandOrange else TextMuted,
                                                            modifier = Modifier.size(18.dp)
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
            }
        }

        // Sticky Compact Bottom Save / Cancel Bar (~60dp)
        Surface(
            color = BrandSurface,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, SoftBorder),
            modifier = Modifier
                .fillMaxWidth()
                .then(bottomInsetsModifier)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, SoftBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandNavy),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(0.35f)
                        .height(48.dp)
                        .testTag("cancel_add_product_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "إلغاء",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                Button(
                    onClick = {
                        val trimmedName = name.trim()
                        val trimmedCategory = selectedCategory.trim()
                        val trimmedBarcode = barcode.trim()
                        val retailVal = retailPriceText.trim().replace(',', '.').toDoubleOrNull()
                        val wholesaleRaw = wholesalePriceText.trim()
                        val wholesaleParsed = wholesaleRaw.replace(',', '.').toDoubleOrNull()
                        val wholesaleVal = if (wholesaleRaw.isNotEmpty()) wholesaleParsed else 0.0
                        val stockVal = stockText.trim().toIntOrNull()
                        val preservedPackSize = existingProduct?.packSize?.coerceAtLeast(1) ?: 1
                        val preservedPackPrice = existingProduct?.packPrice?.coerceAtLeast(0.0) ?: 0.0

                        when {
                            isPreparingImage -> {
                                validationError = "يرجى الانتظار حتى يكتمل تجهيز الصورة المختارة"
                            }
                            trimmedName.isEmpty() -> {
                                validationError = "يرجى إدخال اسم المنتج (حقل إجباري)"
                            }
                            trimmedCategory.isEmpty() -> {
                                validationError = "يرجى اختيار التصنيف أو إضافة تصنيف جديد (حقل إجباري)"
                            }
                            trimmedBarcode.isEmpty() -> {
                                validationError = "يرجى توليد باركود للمنتج أو مسحه"
                            }
                            duplicateProduct != null -> {
                                validationError =
                                    "الباركود ($trimmedBarcode) مستخدم بالفعل للمنتج \"${duplicateProduct.name}\"، يرجى توليد رقم جديد"
                            }
                            wholesaleRaw.isNotEmpty() && (wholesaleVal == null || wholesaleVal < 0.0) -> {
                                validationError = "سعر الجملة للحبة يجب أن يكون رقماً صحيحاً (0 أو أكثر)"
                            }
                            retailVal == null || retailVal <= 0.0 -> {
                                validationError = "سعر البيع للحبة إجباري ويجب أن يكون أكبر من صفر"
                            }
                            stockVal == null || stockVal < 0 -> {
                                validationError = "الكمية المتوفرة إجبارية ويجب أن تكون 0 أو أكثر"
                            }
                            else -> {
                                validationError = null
                                isSubmitting = true
                                val finalWholesale = wholesaleVal ?: 0.0
                                onSaveProduct(
                                    trimmedName,
                                    trimmedCategory,
                                    finalWholesale,
                                    retailVal,
                                    finalWholesale,
                                    stockVal,
                                    trimmedBarcode,
                                    pickedPhotoUri,
                                    removeExistingPhoto,
                                    preservedPackSize,
                                    preservedPackPrice,
                                    selectedUnit,
                                    description.trim(),
                                    isAvailableForSale
                                ) { result ->
                                    isSubmitting = false
                                    if (result.isSuccess) {
                                        isOwnProductsExpanded = false
                                        val savedName = trimmedName
                                        if (!isEditMode) {
                                            name = ""
                                            selectedCategory = ""
                                            wholesalePriceText = ""
                                            retailPriceText = ""
                                            stockText = "0"
                                            selectedUnit = ProductUnit.PIECE.arabicLabel
                                            description = ""
                                            isAvailableForSale = true
                                            pickedPhotoUri = null
                                            removeExistingPhoto = false
                                            preparedImageKb = null
                                            imageError = null
                                            validationError = null
                                            barcode = FormatUtils.generateUniqueBarcode(
                                                existingBarcodes + trimmedBarcode
                                            )
                                            isBarcodeAutoGenerated = true
                                        }
                                        saveFeedback = SaveFeedbackData(
                                            isSuccess = true,
                                            title = if (isEditMode) "تم تحديث المنتج بنجاح" else "تمت إضافة المنتج بنجاح",
                                            subtitle = savedName
                                        )
                                    } else {
                                        val errMsg = result.exceptionOrNull()?.message ?: "تعذر حفظ المنتج"
                                        validationError = errMsg
                                        saveFeedback = SaveFeedbackData(
                                            isSuccess = false,
                                            title = "فشل حفظ المنتج",
                                            subtitle = errMsg
                                        )
                                    }
                                }
                            }
                        }
                    },
                    enabled = !isSubmitting && !isPreparingImage && duplicateProduct == null,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandOrange,
                        contentColor = Color.White,
                        disabledContainerColor = BrandOrange.copy(alpha = 0.4f),
                        disabledContentColor = Color.White
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .weight(0.65f)
                        .height(48.dp)
                        .testTag("save_product_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    } else {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = when {
                            isSubmitting -> "جاري الحفظ..."
                            isEditMode -> "حفظ التعديلات"
                            else -> "حفظ المنتج"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
            }
        }
        }

        SaveFeedbackBanner(
            feedback = saveFeedback,
            onDismiss = { saveFeedback = null },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .then(rootInsetsModifier)
        )
    }

    if (showScanner) {
        BarcodeScannerDialog(
            onBarcodeScanned = { scannedCode ->
                barcode = scannedCode.trim()
                isBarcodeAutoGenerated = false
                validationError = null
                showScanner = false
            },
            onDismiss = { showScanner = false }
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

    if (showAdminStockOnlyDialog) {
        AdminOnlyStockAdjustmentDialog(
            onDismiss = { showAdminStockOnlyDialog = false }
        )
    }
}

/**
 * Compact stacked-label input field strictly capped at <= 56.dp (default 48.dp)
 * so Arabic labels remain visible without Material 3 floating-label vertical bloat.
 */
@Composable
internal fun CompactLabeledField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    required: Boolean = false,
    isError: Boolean = false,
    suffixText: String? = null,
    suffixColor: Color = TextMuted,
    fontFamily: FontFamily? = null,
    textDirection: TextDirection = TextDirection.ContentOrRtl,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    height: Dp = 48.dp
) {
    var isFocused by remember { mutableStateOf(false) }
    val clampedHeight = height.coerceAtMost(56.dp)
    val borderColor = when {
        isError -> AlertError
        isFocused -> BrandBlue
        else -> SoftBorder
    }
    val borderWidth = if (isFocused || isError) 1.5.dp else 1.dp

    Surface(
        shape = RoundedCornerShape(11.dp),
        color = BrandBackground.copy(alpha = 0.65f),
        border = BorderStroke(borderWidth, borderColor),
        modifier = modifier.height(clampedHeight)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = label,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            isError -> AlertError
                            isFocused -> BrandBlue
                            else -> TextMuted
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (required) {
                        Text(
                            text = "*",
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = BrandOrange
                        )
                    }
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    keyboardOptions = keyboardOptions,
                    cursorBrush = SolidColor(BrandBlue),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = BrandNavy,
                        fontFamily = fontFamily,
                        textDirection = textDirection
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isFocused = it.isFocused },
                    decorationBox = { innerTextField ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (value.isEmpty() && placeholder.isNotEmpty()) {
                                Text(
                                    text = placeholder,
                                    fontSize = 12.sp,
                                    color = TextMuted.copy(alpha = 0.7f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            innerTextField()
                        }
                    }
                )
            }
            if (!suffixText.isNullOrBlank()) {
                Text(
                    text = suffixText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = suffixColor,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Compact visual pill with a guaranteed 48.dp touch target height.
 */
@Composable
internal fun CompactActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    bgColor: Color,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(9.dp),
            color = bgColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = label,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = tint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun AdminOnlyStockAdjustmentDialog(
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = WarningAmber,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = "صلاحيات الإدارة",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = BrandNavy
            )
        },
        text = {
            Text(
                text = "تعديل الكمية من صلاحيات الإدارة، يرجى مراجعة المدير",
                style = MaterialTheme.typography.bodyMedium,
                color = BrandNavy
            )
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrandOrange,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("admin_only_stock_ok_button")
            ) {
                Text(
                    text = "حسنًا",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    )
}

@Composable
internal fun AddShopCategoryDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var categoryName by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BrandSurface,
        title = {
            Text(
                text = "إضافة قسم جديد",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = BrandNavy
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "سيُحفظ القسم في المتجر ويظهر فوراً لدى المدير والكاشير.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
                OutlinedTextField(
                    value = categoryName,
                    onValueChange = {
                        categoryName = it.take(60)
                        localError = null
                    },
                    label = { Text("اسم القسم") },
                    placeholder = { Text("مثال: دفاتر، عطور، حقائب") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandBlue,
                        unfocusedBorderColor = SoftBorder,
                        focusedTextColor = BrandNavy,
                        unfocusedTextColor = BrandNavy
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_category_name_input")
                )
                if (localError != null) {
                    Text(
                        text = localError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = BrandOrange
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = categoryName.trim()
                    if (trimmed.isEmpty()) {
                        localError = "يرجى كتابة اسم القسم"
                    } else {
                        onConfirm(trimmed)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrandOrange,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_add_category_button")
            ) {
                Text("حفظ القسم", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("إلغاء", color = BrandNavy, fontWeight = FontWeight.Bold)
            }
        }
    )
}
