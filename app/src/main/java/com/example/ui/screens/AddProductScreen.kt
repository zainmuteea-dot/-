package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.ui.dialogs.BarcodeScannerDialog
import com.example.ui.theme.AlertError
import com.example.ui.theme.BrandBackground
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandBlueTint
import com.example.ui.theme.BrandNavy
import kotlinx.coroutines.launch
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.BrandOrangeTint
import com.example.ui.theme.BrandSurface
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.TextMuted
import com.example.ui.util.FormatUtils
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddProductScreen(
    existingProduct: ProductEntity? = null,
    canEditWholesaleCost: Boolean,
    allProducts: List<ProductEntity>,
    shopCategories: List<String>,
    cashierAddedProducts: List<ProductEntity> = emptyList(),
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

    val availableCategories = remember(shopCategories) {
        if (shopCategories.isNotEmpty()) {
            shopCategories
        } else {
            ProductCategory.entries.map { it.arabicLabel }
        }
    }

    var name by remember(existingProduct?.id) { mutableStateOf(existingProduct?.name.orEmpty()) }
    var selectedCategory by remember(existingProduct?.id) {
        mutableStateOf(
            existingProduct?.categoryDisplayLabel
                ?.takeIf { it.isNotBlank() }
                ?: ""
        )
    }
    var categoryDropdownExpanded by remember { mutableStateOf(false) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }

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
    var preparedImageMeta by remember(existingProduct?.id) { mutableStateOf<String?>(null) }

    var showScanner by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    // Immediately copy picked/captured Uri from InputStream -> app cache -> decode & compress JPEG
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
                val kb = (prepared.sizeBytes / 1024L).coerceAtLeast(1L)
                preparedImageMeta = "${prepared.width}×${prepared.height} • $kb KB"
            }.onFailure { err ->
                pickedPhotoUri = null
                preparedImageMeta = null
                val reason = err.message ?: "تعذر معالجة الصورة المختارة: ${err.javaClass.simpleName}"
                imageError = reason
                validationError = reason
                onShowMessage(reason)
            }
        }
    }

    // Ensure auto-generated barcode never collides when allProducts arrives asynchronously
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

    // Zero-permission Android Photo Picker (Google Play policy compliant)
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            processSelectedImage(uri)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val captured = pendingCameraUri
        if (success && captured != null) {
            processSelectedImage(captured)
        }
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
        if (granted) {
            launchCameraCapture()
        } else {
            onShowMessage("يجب منح إذن الكاميرا لالتقاط صورة المنتج")
        }
    }

    fun requestCameraPhoto() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchCameraCapture()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val existingBase64Bitmap = com.example.ui.components.rememberDecodedBase64Bitmap(
        if (!removeExistingPhoto) existingProduct?.resolvedImageBase64 else null
    )
    val previewModel: Any? = when {
        pickedPhotoUri != null -> pickedPhotoUri
        existingBase64Bitmap != null -> existingBase64Bitmap
        !removeExistingPhoto && !existingProduct?.resolvedImageUrl.isNullOrBlank() -> existingProduct?.resolvedImageUrl
        else -> null
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = BrandBlue,
        unfocusedBorderColor = SoftBorder,
        focusedContainerColor = BrandBackground.copy(alpha = 0.55f),
        unfocusedContainerColor = BrandBackground.copy(alpha = 0.55f),
        focusedTextColor = BrandNavy,
        unfocusedTextColor = BrandNavy,
        cursorColor = BrandBlue
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BrandBackground)
            .testTag("add_product_screen")
    ) {
        // Top Header Bar matching screenshot
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = CircleShape,
                color = BrandSurface,
                shadowElevation = 2.dp,
                border = BorderStroke(1.dp, SoftBorder)
            ) {
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("add_product_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "رجوع",
                        tint = BrandNavy
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = if (isEditMode) "تعديل بيانات المنتج" else "إضافة منتج جديد",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = BrandNavy,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isEditMode) {
                        "حدّث تفاصيل المنتج في مخزون المتجر"
                    } else {
                        "املأ بيانات المنتج لإضافته إلى المتجر"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(BrandOrange)
                )
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(BrandNavy),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.ShoppingBag,
                    contentDescription = "المتجر",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(BrandOrange)
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Card 1: Product Photo
            item(key = "photo_card") {
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Dashed image preview area
                        Box(
                            modifier = Modifier
                                .weight(1.25f)
                                .height(152.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(BrandBackground.copy(alpha = 0.65f))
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
                                    cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                                    style = Stroke(
                                        width = 1.5.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                                    )
                                )
                            }
                            if (isPreparingImage) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = BrandOrange,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Text(
                                        text = "جاري تجهيز الصورة...",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = BrandNavy
                                    )
                                }
                            } else if (pickedPhotoUri == null && existingBase64Bitmap != null) {
                                Image(
                                    bitmap = existingBase64Bitmap,
                                    contentDescription = "صورة المنتج",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else if (previewModel != null) {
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
                                        .padding(4.dp)
                                        .clip(RoundedCornerShape(15.dp))
                                )
                                if (preparedImageMeta != null) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = BrandNavy.copy(alpha = 0.82f),
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = 8.dp)
                                    ) {
                                        Text(
                                            text = "JPEG • $preparedImageMeta",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(CircleShape)
                                            .background(BrandBlueTint),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Image,
                                            contentDescription = "صورة افتراضية للمنتج",
                                            tint = BrandNavy,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                    Text(
                                        text = "إضافة صورة",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = BrandNavy
                                    )
                                    Text(
                                        text = "JPG • PNG • HEIC",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                }
                            }
                        }

                        // Stacked Camera / Gallery / Remove buttons
                        Column(
                            modifier = Modifier.weight(0.95f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                onClick = { requestCameraPhoto() },
                                shape = RoundedCornerShape(14.dp),
                                color = BrandSurface,
                                border = BorderStroke(1.dp, SoftBorder),
                                shadowElevation = 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("capture_product_photo_button")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CameraAlt,
                                        contentDescription = "التقاط بالكاميرا",
                                        tint = BrandNavy,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "التقاط",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = BrandNavy
                                    )
                                }
                            }

                            Surface(
                                onClick = {
                                    galleryLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = BrandSurface,
                                border = BorderStroke(1.dp, SoftBorder),
                                shadowElevation = 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("pick_product_gallery_button")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PhotoLibrary,
                                        contentDescription = "اختيار من المعرض",
                                        tint = BrandBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "من المعرض",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = BrandNavy
                                    )
                                }
                            }

                            if (previewModel != null) {
                                Surface(
                                    onClick = {
                                        pickedPhotoUri = null
                                        preparedImageMeta = null
                                        imageError = null
                                        removeExistingPhoto = true
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = BrandOrangeTint,
                                    border = BorderStroke(1.dp, BrandOrange.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("remove_product_photo_button")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "إزالة الصورة",
                                            tint = BrandOrange,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "إزالة",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = BrandOrange
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (imageError != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = BrandOrangeTint,
                            border = BorderStroke(1.dp, BrandOrange),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("product_image_error_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Warning,
                                    contentDescription = "خطأ في الصورة",
                                    tint = BrandOrange,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = imageError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandNavy
                                )
                            }
                        }
                    }
                }
            }

            // Card 2: Product Name + Category Dropdown (Required)
            item(key = "identity_card") {
                SectionCard {
                    // 2. Product Name (Required)
                    FieldLabel(
                        icon = Icons.Outlined.LocalOffer,
                        label = "اسم المنتج",
                        required = true
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            validationError = null
                        },
                        placeholder = {
                            Text("مثال: نوتة", color = TextMuted)
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = null,
                                tint = BrandBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("product_name_input")
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // 3. Category Dropdown (Required) + Add New Category
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        FieldLabel(
                            icon = Icons.Outlined.Category,
                            label = "التصنيف",
                            required = true
                        )
                        Surface(
                            onClick = { showAddCategoryDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            color = BrandBlueTint,
                            modifier = Modifier.testTag("inline_add_category_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "إضافة تصنيف جديد",
                                    tint = BrandBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "تصنيف جديد",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandBlue
                                )
                            }
                        }
                    }

                    ExposedDropdownMenuBox(
                        expanded = categoryDropdownExpanded,
                        onExpandedChange = { categoryDropdownExpanded = it },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = selectedCategory,
                            onValueChange = {},
                            readOnly = true,
                            placeholder = {
                                Text("اختر التصنيف من أقسام المتجر", color = TextMuted)
                            },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryDropdownExpanded)
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .testTag("product_category_dropdown")
                        )
                        ExposedDropdownMenu(
                            expanded = categoryDropdownExpanded,
                            onDismissRequest = { categoryDropdownExpanded = false },
                            containerColor = BrandSurface
                        ) {
                            availableCategories.forEach { catName ->
                                val isSelected = selectedCategory.equals(catName, ignoreCase = true)
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = catName,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) BrandBlue else BrandNavy
                                            )
                                        }
                                    },
                                    trailingIcon = if (isSelected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = null,
                                                tint = BrandOrange,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        selectedCategory = catName
                                        categoryDropdownExpanded = false
                                        validationError = null
                                    }
                                )
                            }
                            HorizontalDivider(color = SoftBorder)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "+ إضافة تصنيف جديد",
                                        fontWeight = FontWeight.Bold,
                                        color = BrandOrange
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = null,
                                        tint = BrandOrange
                                    )
                                },
                                onClick = {
                                    categoryDropdownExpanded = false
                                    showAddCategoryDialog = true
                                },
                                modifier = Modifier.testTag("dropdown_add_category_item")
                            )
                        }
                    }
                }
            }

            // Card 3: Wholesale -> Retail -> Auto-calculated Read-only Profit -> Stock Quantity
            item(key = "pricing_card") {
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

                SectionCard {
                    // 4. Wholesale price per unit (Editable by BOTH Manager & Cashier)
                    FieldLabel(
                        icon = Icons.Outlined.LocalOffer,
                        label = "سعر الجملة للحبة",
                        required = false
                    )
                    OutlinedTextField(
                        value = wholesalePriceText,
                        onValueChange = {
                            wholesalePriceText = it
                            validationError = null
                        },
                        placeholder = { Text("0", color = TextMuted) },
                        suffix = {
                            Text(
                                text = FormatUtils.currencyLabel(),
                                color = BrandBlue,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("product_wholesale_price_input")
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // 5. Retail/Selling price per unit (Required > 0)
                    FieldLabel(
                        icon = Icons.Outlined.Sell,
                        label = "سعر البيع للحبة",
                        required = true
                    )
                    OutlinedTextField(
                        value = retailPriceText,
                        onValueChange = {
                            retailPriceText = it
                            validationError = null
                        },
                        placeholder = { Text("0", color = TextMuted) },
                        suffix = {
                            Text(
                                text = FormatUtils.currencyLabel(),
                                color = BrandOrange,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("product_retail_price_input")
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // 6. Auto-calculated Profit per unit (READ-ONLY: retail - wholesale)
                    FieldLabel(
                        icon = Icons.Outlined.Sell,
                        label = "الربح للحبة",
                        required = false
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (hasNegativeProfit) {
                            AlertError.copy(alpha = 0.10f)
                        } else {
                            BrandBlueTint.copy(alpha = 0.65f)
                        },
                        border = BorderStroke(
                            width = if (hasNegativeProfit) 1.5.dp else 1.dp,
                            color = if (hasNegativeProfit) AlertError else BrandBlue.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("product_profit_display")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "يُحسب تلقائياً (سعر البيع − سعر الجملة)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (hasNegativeProfit) AlertError else TextMuted
                                    )
                                    Text(
                                        text = FormatUtils.formatCurrency(liveProfit),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (hasNegativeProfit) AlertError else BrandBlue
                                    )
                                }
                                if (parsedWholesaleLive > 0.0) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (hasNegativeProfit) AlertError.copy(alpha = 0.15f) else BrandSurface
                                    ) {
                                        Text(
                                            text = FormatUtils.formatPercent(profitPercent),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (hasNegativeProfit) AlertError else BrandNavy,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }

                            if (hasNegativeProfit) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.testTag("negative_profit_warning")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Warning,
                                        contentDescription = "تحذير ربح سالب",
                                        tint = AlertError,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "تحذير: الربح سالب — سعر البيع أقل من سعر الجملة قبل الحفظ!",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = AlertError
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // 7. Available Stock Quantity with - / + Steppers
                    FieldLabel(
                        icon = Icons.Outlined.Inventory2,
                        label = "الكمية",
                        required = true
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = stockText,
                            onValueChange = { next ->
                                stockText = next.filter { it.isDigit() }.take(6)
                                validationError = null
                            },
                            placeholder = { Text("0", color = TextMuted) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(14.dp),
                            colors = fieldColors,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("product_stock_input")
                        )

                        Surface(
                            onClick = {
                                val current = stockText.toIntOrNull() ?: 0
                                stockText = (current - 1).coerceAtLeast(0).toString()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = BrandBackground,
                            border = BorderStroke(1.dp, SoftBorder),
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("stock_decrement_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Remove,
                                    contentDescription = "إنقاص الكمية",
                                    tint = BrandNavy
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                val current = stockText.toIntOrNull() ?: 0
                                stockText = (current + 1).toString()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = BrandOrangeTint,
                            border = BorderStroke(1.dp, BrandOrange.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("stock_increment_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "زيادة الكمية",
                                    tint = BrandOrange
                                )
                            }
                        }
                    }
                }
            }

            // Card 4: 8. Auto-Generated 13-Digit Barcode Block
            item(key = "barcode_card") {
                SectionCard {
                    FieldLabel(
                        icon = Icons.Outlined.QrCode2,
                        label = "الباركود (13 رقماً تلقائياً)",
                        required = true
                    )

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = BrandSurface,
                        border = BorderStroke(
                            width = if (duplicateProduct != null) 1.5.dp else 1.dp,
                            color = if (duplicateProduct != null) BrandOrange else SoftBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (duplicateProduct != null) BrandOrangeTint else BrandBlueTint
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (duplicateProduct != null) {
                                                Icons.Filled.Warning
                                            } else {
                                                Icons.Filled.CheckCircle
                                            },
                                            contentDescription = null,
                                            tint = if (duplicateProduct != null) BrandOrange else BrandBlue,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = when {
                                                duplicateProduct != null -> "باركود مكرر"
                                                isBarcodeAutoGenerated -> "تم إنشاء الباركود تلقائياً"
                                                else -> "باركود المنتج"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (duplicateProduct != null) BrandOrange else BrandBlue
                                        )
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        onClick = {
                                            barcode = FormatUtils.generateUniqueBarcode(
                                                existingBarcodes + barcode.trim()
                                            )
                                            isBarcodeAutoGenerated = true
                                            validationError = null
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = BrandBlueTint,
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("regenerate_barcode_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Refresh,
                                                contentDescription = "توليد رقم جديد",
                                                tint = BrandBlue,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "توليد رقم جديد",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = BrandBlue
                                            )
                                        }
                                    }

                                    Surface(
                                        onClick = { showScanner = true },
                                        shape = RoundedCornerShape(12.dp),
                                        color = BrandOrangeTint,
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("scan_product_barcode_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.QrCodeScanner,
                                                contentDescription = "مسح بالكاميرا",
                                                tint = BrandOrange,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "مسح",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = BrandOrange
                                            )
                                        }
                                    }
                                }
                            }

                            // Visual Barcode Preview
                            BarcodeVisualStrip(
                                code = barcode.trim().ifEmpty { "6290000000000" },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(64.dp)
                            )

                            OutlinedTextField(
                                value = barcode,
                                onValueChange = { next ->
                                    barcode = next.filter { !it.isWhitespace() }.take(32)
                                    isBarcodeAutoGenerated = false
                                    validationError = null
                                },
                                label = { Text("رقم الباركود (يمكن التعديل أو المسح)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(12.dp),
                                colors = fieldColors,
                                isError = duplicateProduct != null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("product_barcode_input")
                            )

                            if (duplicateProduct != null) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = BrandOrangeTint,
                                    border = BorderStroke(1.dp, BrandOrange),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("duplicate_barcode_warning")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Warning,
                                            contentDescription = "تحذير تكرار الباركود",
                                            tint = BrandOrange,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = "هذا الباركود مستخدم بالفعل للمنتج \"${duplicateProduct.name}\" — لا يمكن الحفظ قبل تغييره أو توليد رقم جديد.",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = BrandNavy
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Card 4: Unit + Optional Description + Orange Availability Switch
            item(key = "details_card") {
                SectionCard {
                    FieldLabel(
                        icon = Icons.Outlined.Inventory2,
                        label = "الوحدة",
                        required = false
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = BrandBackground,
                        border = BorderStroke(1.dp, SoftBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ProductUnit.entries.forEach { unitOption ->
                                val isSelected = selectedUnit == unitOption.arabicLabel
                                Surface(
                                    onClick = { selectedUnit = unitOption.arabicLabel },
                                    shape = RoundedCornerShape(11.dp),
                                    color = if (isSelected) BrandNavy else Color.Transparent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("unit_option_${unitOption.name.lowercase()}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = unitOption.arabicLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) Color.White else BrandNavy,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    FieldLabel(
                        icon = Icons.Outlined.Description,
                        label = "وصف المنتج (اختياري)",
                        required = false
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it.take(200) },
                        placeholder = { Text("اكتب وصفاً قصيراً للمنتج...", color = TextMuted) },
                        minLines = 2,
                        maxLines = 3,
                        supportingText = {
                            Text(
                                text = "${description.length} / 200",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("product_description_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = SoftBorder)
                    Spacer(modifier = Modifier.height(10.dp))

                    // Availability for Sale Row — STRICT ORANGE switch when active (NEVER green!)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isAvailableForSale) BrandOrangeTint.copy(alpha = 0.65f) else BrandBackground)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (isAvailableForSale) BrandOrange else BrandBlueTint),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isAvailableForSale) Icons.Filled.Check else Icons.Filled.Close,
                                    contentDescription = null,
                                    tint = if (isAvailableForSale) Color.White else BrandNavy,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "المنتج متاح للبيع",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandNavy
                                )
                                Text(
                                    text = "سيظهر المنتج في شاشة المبيعات",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }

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
            }

            if (validationError != null) {
                item(key = "validation_error") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = BrandOrangeTint,
                        border = BorderStroke(1.dp, BrandOrange),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_product_validation_error")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = "خطأ في الإدخال",
                                tint = BrandOrange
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
                                                textDirection = androidx.compose.ui.text.style.TextDirection.Ltr
                                            )
                                        } else {
                                            MaterialTheme.typography.bodyMedium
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
            }

            // Cashier's own added products quick stock adjustment section (NO delete, NO price edit)
            if (!canEditWholesaleCost && cashierAddedProducts.isNotEmpty()) {
                item(key = "cashier_own_products_section") {
                    SectionCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "المنتجات التي أضفتها (${cashierAddedProducts.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = BrandNavy
                                )
                                Text(
                                    text = "يمكنك تعديل الكمية فقط للمنتجات التي أضفتها",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            cashierAddedProducts.forEach { product ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = BrandBackground,
                                    border = BorderStroke(1.dp, SoftBorder),
                                    modifier = Modifier.fillMaxWidth()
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
                                            category = product.category,
                                            size = 46.dp,
                                            imageVersion = product.updatedAt
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = product.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = BrandNavy,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = buildString {
                                                    append(product.categoryDisplayLabel)
                                                    if (product.wholesalePrice > 0.0) {
                                                        append(" • جملة: ")
                                                        append(FormatUtils.formatCurrency(product.wholesalePrice))
                                                    }
                                                    append(" • بيع: ")
                                                    append(FormatUtils.formatCurrency(product.retailPrice))
                                                    if (product.wholesalePrice > 0.0) {
                                                        append(" • ربح: ")
                                                        append(FormatUtils.formatCurrency(product.unitProfit))
                                                    }
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (product.wholesalePrice > 0.0 && product.unitProfit < 0.0) {
                                                    AlertError
                                                } else {
                                                    TextMuted
                                                }
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            IconButton(
                                                onClick = {
                                                    if (product.stockQuantity > 0) {
                                                        onUpdateCashierOwnStock(product, product.stockQuantity - 1)
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Remove,
                                                    contentDescription = "إنقاص الكمية",
                                                    tint = BrandNavy
                                                )
                                            }
                                            Text(
                                                text = "${product.stockQuantity}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = BrandBlue
                                            )
                                            IconButton(
                                                onClick = {
                                                    onUpdateCashierOwnStock(product, product.stockQuantity + 1)
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Add,
                                                    contentDescription = "زيادة الكمية",
                                                    tint = BrandOrange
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

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }

        // Bottom Sticky Save / Cancel Bar
        Surface(
            color = BrandSurface,
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, SoftBorder),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.2.dp, SoftBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandNavy),
                    modifier = Modifier
                        .weight(0.38f)
                        .height(54.dp)
                        .testTag("cancel_add_product_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "إلغاء",
                        fontWeight = FontWeight.Bold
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
                                    result.onFailure { err ->
                                        validationError = err.message ?: "تعذر حفظ المنتج"
                                    }
                                }
                            }
                        }
                    },
                    enabled = !isSubmitting && !isPreparingImage && duplicateProduct == null,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandOrange,
                        contentColor = Color.White,
                        disabledContainerColor = BrandOrange.copy(alpha = 0.4f),
                        disabledContentColor = Color.White
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp),
                    modifier = Modifier
                        .weight(0.62f)
                        .height(54.dp)
                        .testTag("save_product_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            isSubmitting -> "جاري الحفظ..."
                            isEditMode -> "حفظ التعديلات"
                            else -> "حفظ المنتج"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }

    // Optional Camera Barcode Scanner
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

    // Inline Add New Shop Category Dialog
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

@Composable
private fun SectionCard(
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = BrandSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, SoftBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun FieldLabel(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    required: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(bottom = 6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = BrandBlue,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = BrandNavy
        )
        if (required) {
            Text(
                text = "*",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = BrandOrange
            )
        }
    }
}

@Composable
private fun BarcodeVisualStrip(
    code: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(BrandSurface)
            .border(1.dp, SoftBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val digits = code.ifEmpty { "6290000000000" }
            val bars = buildList {
                add(2); add(1); add(2) // start guard
                digits.forEachIndexed { idx, ch ->
                    val v = (ch.code + idx * 7) % 10
                    add(if (v % 2 == 0) 2 else 1)
                    add(if ((v / 2) % 2 == 0) 1 else 2)
                    add(if ((v / 3) % 2 == 0) 3 else 1)
                }
                add(2); add(1); add(2) // end guard
            }
            val totalUnits = bars.sum() + bars.size
            val unitWidth = size.width / totalUnits.coerceAtLeast(1)
            var x = 0f
            bars.forEachIndexed { i, w ->
                val barW = w * unitWidth
                if (i % 2 == 0) {
                    drawRect(
                        color = BrandNavy,
                        topLeft = Offset(x, 0f),
                        size = Size(barW.coerceAtLeast(1.2f), size.height)
                    )
                }
                x += barW + unitWidth * 0.65f
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = code,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = FontFamily.Monospace,
                letterSpacing = 2.sp
            ),
            fontWeight = FontWeight.ExtraBold,
            color = BrandNavy,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
private fun AddShopCategoryDialog(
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
                modifier = Modifier.testTag("confirm_add_category_button")
            ) {
                Text("حفظ القسم", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء", color = BrandNavy, fontWeight = FontWeight.Bold)
            }
        }
    )
}
