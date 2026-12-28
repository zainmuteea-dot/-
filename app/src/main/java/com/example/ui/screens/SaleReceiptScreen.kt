package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.InvoiceWithItems
import com.example.data.local.ProductEntity
import com.example.data.model.ProductCategory
import com.example.data.model.SaleReturnCalculator
import com.example.data.model.SaleReturnRecord
import com.example.ui.components.ProductThumbnail
import com.example.ui.theme.BrandBackground
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandBlueTint
import com.example.ui.theme.BrandMutedText
import com.example.ui.theme.BrandNavy
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.BrandOrangeTint
import com.example.ui.theme.BrandOutline
import com.example.ui.theme.BrandSurface
import com.example.ui.util.BluetoothThermalPrinter
import com.example.ui.util.FormatUtils
import com.example.ui.util.PairedPrinterInfo
import com.example.ui.util.ReceiptExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SaleReceiptScreen(
    invoiceWithItems: InvoiceWithItems,
    shopName: String,
    productsById: Map<Long, ProductEntity>,
    saleReturns: List<SaleReturnRecord> = emptyList(),
    onClose: () -> Unit,
    onStatusMessage: (String) -> Unit
) {
    BackHandler { onClose() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val invoice = invoiceWithItems.invoice
    val items = invoiceWithItems.items
    val displayShop = shopName.ifBlank { "متجر المصنعة" }
    val receiptCode = invoice.invoiceNumber.ifBlank { "INV-${invoice.id}" }
    val isDebt = invoice.paymentMethod.equals("DEBT", ignoreCase = true)
    val hasActiveReturn = remember(invoice.id, saleReturns) {
        SaleReturnCalculator.invoiceHasActiveReturn(invoice.id, saleReturns)
    }
    val returnedTotal = remember(invoice.id, saleReturns) {
        SaleReturnCalculator.returnedTotalForInvoice(invoice.id, saleReturns)
    }

    var isSavingPdf by remember { mutableStateOf(false) }
    var isSharingImage by remember { mutableStateOf(false) }
    var isThermalPrinting by remember { mutableStateOf(false) }
    var showPrinterPicker by remember { mutableStateOf(false) }
    var pairedPrinters by remember { mutableStateOf<List<PairedPrinterInfo>>(emptyList()) }

    fun sendToPrinter(address: String, name: String) {
        if (isThermalPrinting) return
        isThermalPrinting = true
        val prefs = BluetoothThermalPrinter.loadPreferences(context)
        scope.launch {
            val bytes = BluetoothThermalPrinter.buildEscPosReceiptBytes(
                invoiceWithItems = invoiceWithItems,
                shopName = displayShop,
                paperWidth = prefs.paperWidth
            )
            val result = withContext(Dispatchers.IO) {
                BluetoothThermalPrinter.sendBytesToPrinter(context, address, bytes)
            }
            isThermalPrinting = false
            result.onSuccess {
                onStatusMessage("تمت طباعة السند عبر $name")
            }.onFailure { err ->
                onStatusMessage("تعذرت الطباعة الحرارية: ${err.message ?: "تحقق من الطابعة"}")
            }
        }
    }

    fun startThermalPrintFlow() {
        val prefs = BluetoothThermalPrinter.loadPreferences(context)
        if (prefs.defaultAddress.isNotBlank()) {
            sendToPrinter(prefs.defaultAddress, prefs.defaultName.ifBlank { "الطابعة الافتراضية" })
            return
        }
        BluetoothThermalPrinter.listPairedPrinters(context)
            .onSuccess { list ->
                pairedPrinters = list
                showPrinterPicker = true
            }
            .onFailure { err ->
                onStatusMessage(err.message ?: "تعذر الوصول إلى طابعات البلوتوث")
            }
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.all { it }) {
            startThermalPrintFlow()
        } else {
            onStatusMessage("يرجى منح صلاحية البلوتوث للطباعة الحرارية.")
        }
    }

    if (showPrinterPicker) {
        AlertDialog(
            onDismissRequest = { showPrinterPicker = false },
            title = { Text("اختر الطابعة الحرارية") },
            text = {
                if (pairedPrinters.isEmpty()) {
                    Text("لا توجد طابعة بلوتوث مقترنة. قم بإقران الطابعة من إعدادات البلوتوث أولاً.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        pairedPrinters.forEach { printer ->
                            Surface(
                                onClick = {
                                    val oldPrefs = BluetoothThermalPrinter.loadPreferences(context)
                                    BluetoothThermalPrinter.savePreferences(
                                        context,
                                        oldPrefs.copy(defaultAddress = printer.address, defaultName = printer.name)
                                    )
                                    showPrinterPicker = false
                                    sendToPrinter(printer.address, printer.name)
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(printer.name, fontWeight = FontWeight.Bold)
                                    Text(printer.address, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrinterPicker = false }) { Text("إغلاق") }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BrandBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("sale_receipt_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Scrollable White Receipt Card matching Reference Image 2
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = BrandSurface,
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, BrandOutline),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 18.dp, vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Spacer(modifier = Modifier.height(6.dp))

                            // Blue Success Check Circle (Strict Navy/Blue/Orange palette — ZERO green)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(84.dp)
                                    .background(BrandBlueTint, CircleShape)
                            ) {
                                Surface(
                                    color = BrandBlue,
                                    shape = CircleShape,
                                    shadowElevation = 4.dp,
                                    modifier = Modifier.size(62.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = "تم البيع بنجاح",
                                            tint = Color.White,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }
                                }
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "تم البيع بنجاح",
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = BrandNavy,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "شكراً لثقتكم بـ $displayShop",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = BrandMutedText,
                                    textAlign = TextAlign.Center
                                )
                            }

                            // Shop + Receipt Metadata Band
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = BrandBackground,
                                border = BorderStroke(1.dp, BrandOutline.copy(alpha = 0.7f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Start: Shop Badge + Shop Name + سند بيع
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(50.dp)
                                                .background(
                                                    Brush.linearGradient(listOf(BrandNavy, BrandBlue)),
                                                    RoundedCornerShape(15.dp)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.ShoppingBag,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(25.dp)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(8.dp)
                                                    .size(9.dp)
                                                    .background(BrandOrange, CircleShape)
                                            )
                                        }
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = displayShop,
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontWeight = FontWeight.ExtraBold
                                                ),
                                                color = BrandNavy,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "سند بيع",
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = BrandBlue
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .width(44.dp)
                                                    .height(3.dp)
                                                    .background(BrandOrange, CircleShape)
                                            )
                                        }
                                    }

                                    // End: Sequential Receipt Number, Date/Time, Cashier
                                    Column(
                                        horizontalAlignment = Alignment.End,
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = "رقم السند",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = BrandMutedText
                                        )
                                        Text(
                                            text = "#$receiptCode",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.ExtraBold
                                            ),
                                            color = BrandNavy,
                                            modifier = Modifier.testTag("receipt_number_text")
                                        )
                                        Text(
                                            text = FormatUtils.formatDateTime(invoice.createdAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = BrandMutedText
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Person,
                                                contentDescription = null,
                                                tint = BrandBlue,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = invoice.cashierName.ifBlank { "الكاشير" },
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = BrandNavy,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            if (hasActiveReturn) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = com.example.ui.theme.InvoiceMismatchRedBg,
                                    border = BorderStroke(1.dp, com.example.ui.theme.InvoiceMismatchRedBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("receipt_has_return_badge")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "فيها مرتجع",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = com.example.ui.theme.InvoiceMismatchRedInk
                                        )
                                        if (returnedTotal > 0.001) {
                                            Text(
                                                text = "المرتجع: ${FormatUtils.formatCurrency(returnedTotal)}",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = com.example.ui.theme.InvoiceMismatchRedInk
                                            )
                                        }
                                    }
                                }
                            }

                            ReceiptDashedDivider()

                            // Items Section Header
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                                        contentDescription = null,
                                        tint = BrandBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "تفاصيل الأصناف",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = BrandNavy
                                    )
                                }
                                Surface(
                                    color = BrandBlueTint,
                                    shape = RoundedCornerShape(99.dp)
                                ) {
                                    Text(
                                        text = "عدد الأصناف: ${items.size}",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = BrandBlue,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            // Purchased Items List
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items.forEach { item ->
                                    val product = productsById[item.productId]
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = BrandSurface,
                                        border = BorderStroke(1.dp, BrandOutline.copy(alpha = 0.85f)),
                                        shadowElevation = 1.dp,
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
                                                imageUrl = product?.resolvedDisplayImage,
                                                category = product?.categoryEnum ?: ProductCategory.STATIONERY,
                                                productName = item.productName,
                                                size = 46.dp,
                                                imageVersion = product?.updatedAt ?: 0L
                                            )
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = item.productName,
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    color = BrandNavy,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "السعر: ${FormatUtils.formatCurrency(item.unitRetailPrice)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = BrandMutedText
                                                )
                                            }
                                            Surface(
                                                color = BrandBackground,
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Text(
                                                    text = "× ${item.quantity}",
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    color = BrandNavy,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                                )
                                            }
                                            Text(
                                                text = FormatUtils.formatCurrency(item.lineTotal),
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.ExtraBold
                                                ),
                                                color = BrandNavy
                                            )
                                        }
                                    }
                                }
                            }

                            ReceiptDashedDivider()

                            // Subtotal & Discount
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "المجموع الفرعي",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = BrandMutedText
                                    )
                                    Text(
                                        text = FormatUtils.formatCurrency(invoice.subtotal),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = BrandNavy
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "الخصم",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = BrandMutedText
                                    )
                                    Text(
                                        text = FormatUtils.formatCurrency(invoice.discount),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = BrandMutedText
                                    )
                                }
                            }

                            // Highlighted Orange Total Box
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = BrandOrangeTint,
                                border = BorderStroke(1.2.dp, BrandOrange.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "الإجمالي",
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = BrandNavy
                                    )
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = FormatUtils.formatCurrency(invoice.totalAmount),
                                            style = MaterialTheme.typography.headlineSmall.copy(
                                                fontWeight = FontWeight.ExtraBold
                                            ),
                                            color = BrandOrange,
                                            modifier = Modifier.testTag("receipt_total_amount")
                                        )
                                        FormatUtils.formatSecondaryEquivalentOrNull(invoice.totalAmount)?.let { eq ->
                                            Text(
                                                text = "≈ $eq",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = BrandMutedText
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .width(72.dp)
                                                .height(3.dp)
                                                .background(BrandOrange, CircleShape)
                                        )
                                    }
                                }
                            }

                            // Payment Method Card
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = BrandSurface,
                                border = BorderStroke(1.dp, BrandOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Surface(
                                            color = BrandBlueTint,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.size(42.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = if (isDebt) Icons.Filled.Schedule else Icons.Filled.AccountBalanceWallet,
                                                    contentDescription = null,
                                                    tint = if (isDebt) BrandOrange else BrandBlue,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                        Column {
                                            Text(
                                                text = "طريقة الدفع",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = BrandMutedText
                                            )
                                            Text(
                                                text = if (isDebt) "دين آجل" else "نقدي",
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.ExtraBold
                                                ),
                                                color = BrandNavy
                                            )
                                            if (invoice.customerName.isNotBlank()) {
                                                Text(
                                                    text = "العميل: ${invoice.customerName}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = BrandMutedText,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }

                                    Surface(
                                        color = if (isDebt) BrandOrangeTint else BrandBlueTint,
                                        shape = RoundedCornerShape(99.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isDebt) Icons.Filled.Schedule else Icons.Filled.Check,
                                                contentDescription = null,
                                                tint = if (isDebt) BrandOrange else BrandBlue,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = if (isDebt) "دين آجل" else "مدفوع",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = if (isDebt) BrandOrange else BrandBlue
                                            )
                                        }
                                    }
                                }
                            }

                            // Visual Barcode + Receipt Number + Thank-you Footer
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp)
                            ) {
                                ReceiptBarcodeVisual(
                                    seed = receiptCode,
                                    modifier = Modifier
                                        .width(210.dp)
                                        .height(44.dp)
                                )
                                Text(
                                    text = receiptCode,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        letterSpacing = 2.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = BrandMutedText
                                )
                                Text(
                                    text = "نتشرف بزيارتكم مرة أخرى",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = BrandMutedText,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        // Top-End Circular Navy X Close Button (48dp touch target)
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .testTag("receipt_close_button")
                        ) {
                            Surface(
                                color = BrandNavy,
                                shape = CircleShape,
                                shadowElevation = 4.dp,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "إغلاق سند البيع",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Bottom Action Buttons: Share (Solid Navy/Blue) & Save (Outlined Navy)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = {
                        if (isSharingImage) return@Button
                        isSharingImage = true
                        scope.launch {
                            val shareResult = withContext(Dispatchers.IO) {
                                ReceiptExporter.createShareableReceiptImageUri(
                                    context = context,
                                    invoiceWithItems = invoiceWithItems,
                                    shopName = displayShop
                                )
                            }
                            isSharingImage = false
                            shareResult.onSuccess { uri ->
                                val shareText = ReceiptExporter.buildReceiptShareText(
                                    invoiceWithItems = invoiceWithItems,
                                    shopName = displayShop
                                )
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "image/png"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                runCatching {
                                    context.startActivity(
                                        Intent.createChooser(sendIntent, "مشاركة سند البيع")
                                    )
                                }.onFailure {
                                    onStatusMessage("لا يوجد تطبيق متاح للمشاركة على هذا الجهاز")
                                }
                            }.onFailure {
                                onStatusMessage(it.message ?: "تعذر تجهيز سند البيع للمشاركة")
                            }
                        }
                    },
                    enabled = !isSharingImage && !isSavingPdf,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandNavy,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier
                        .weight(1.2f)
                        .heightIn(min = 54.dp)
                        .testTag("receipt_share_button")
                ) {
                    if (isSharingImage) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "مشاركة",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        if (isSavingPdf) return@OutlinedButton
                        isSavingPdf = true
                        scope.launch {
                            val saveResult = withContext(Dispatchers.IO) {
                                ReceiptExporter.saveReceiptPdfToDevice(
                                    context = context,
                                    invoiceWithItems = invoiceWithItems,
                                    shopName = displayShop
                                )
                            }
                            isSavingPdf = false
                            saveResult.onSuccess { fileName ->
                                onStatusMessage("تم حفظ سند البيع في التنزيلات: $fileName")
                            }.onFailure {
                                onStatusMessage(it.message ?: "تعذر حفظ سند البيع")
                            }
                        }
                    },
                    enabled = !isSavingPdf && !isSharingImage,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, BrandNavy),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = BrandSurface,
                        contentColor = BrandNavy
                    ),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 54.dp)
                        .testTag("receipt_save_button")
                ) {
                    if (isSavingPdf) {
                        CircularProgressIndicator(
                            color = BrandNavy,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "حفظ",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
                onClick = {
                    val perms = BluetoothThermalPrinter.requiredPermissions()
                    if (perms.isEmpty() || BluetoothThermalPrinter.hasConnectPermission(context)) {
                        startThermalPrintFlow()
                    } else {
                        btPermissionLauncher.launch(perms)
                    }
                },
                enabled = !isThermalPrinting,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.2.dp, BrandBlue),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = BrandBlueTint.copy(alpha = 0.45f),
                    contentColor = BrandBlue
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(min = 48.dp)
                    .testTag("receipt_thermal_print_button")
            ) {
                if (isThermalPrinting) {
                    CircularProgressIndicator(
                        color = BrandBlue,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Print,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "طباعة حرارية (بلوتوث ESC/POS)",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

@Composable
private fun ReceiptDashedDivider() {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.dp)
    ) {
        drawLine(
            color = BrandOutline,
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = 3f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
        )
    }
}

@Composable
private fun ReceiptBarcodeVisual(
    seed: String,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val code = seed.ifBlank { "INV-0001" }
        var x = 0f
        var index = 0
        while (x < size.width - 4f) {
            val ch = code[index % code.length].code
            val barWidth = when {
                (ch + index) % 5 == 0 -> 5.5f
                (ch + index) % 2 == 0 -> 3.5f
                else -> 2f
            }
            val gap = if ((ch + index * 3) % 4 == 0) 5f else 3f
            drawRect(
                color = BrandNavy,
                topLeft = Offset(x, 0f),
                size = androidx.compose.ui.geometry.Size(barWidth, size.height)
            )
            x += barWidth + gap
            index++
        }
    }
}
