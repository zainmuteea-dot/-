package com.example.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CurrencyCode
import com.example.data.model.CurrencyConfig
import com.example.data.model.CurrencyPreferences
import com.example.ui.util.AppNotificationManager
import com.example.ui.util.BluetoothThermalPrinter
import com.example.ui.util.PairedPrinterInfo
import com.example.ui.util.ThermalPaperWidth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MultiCurrencySettingsCard(
    onCurrencyChanged: (CurrencyConfig) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var config by remember { mutableStateOf(CurrencyPreferences.load(context)) }
    var sarRateText by remember { mutableStateOf(config.sarToYerRate.toInt().toString()) }
    var usdRateText by remember { mutableStateOf(config.usdToYerRate.toInt().toString()) }
    var quickAmountText by remember { mutableStateOf("1000") }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CurrencyExchange,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = "العملة وأسعار الصرف",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "تغيير عملة العرض مع حاسبة صرف فورية (التخزين الأساسي بالريال اليمني)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CurrencyCode.entries.forEach { code ->
                    FilterChip(
                        selected = config.activeCurrency == code,
                        onClick = {
                            val updated = CurrencyPreferences.save(context, config.copy(activeCurrency = code))
                            config = updated
                            onCurrencyChanged(updated)
                            onShowMessage("تم تغيير عملة العرض إلى ${code.displayNameArabic}")
                        },
                        label = { Text("${code.displayNameArabic} (${code.symbolArabic})") },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("currency_chip_${code.code.lowercase()}")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = sarRateText,
                    onValueChange = { sarRateText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("1 ر.س = كم ر.ي") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("currency_sar_rate_input")
                )
                OutlinedTextField(
                    value = usdRateText,
                    onValueChange = { usdRateText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("1 $ = كم ر.ي") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("currency_usd_rate_input")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "إظهار المعادل في سندات البيع",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        text = "يعرض السعر المقابل بالعملة الثانوية (${config.secondaryCurrency.symbolArabic})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = config.showSecondaryCurrency,
                    onCheckedChange = { checked ->
                        val updated = CurrencyPreferences.save(
                            context,
                            config.copy(showSecondaryCurrency = checked)
                        )
                        config = updated
                        onCurrencyChanged(updated)
                    },
                    modifier = Modifier.testTag("currency_secondary_switch")
                )
            }

            if (config.showSecondaryCurrency) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CurrencyCode.entries.filter { it != config.activeCurrency }.forEach { sec ->
                        FilterChip(
                            selected = config.secondaryCurrency == sec,
                            onClick = {
                                val updated = CurrencyPreferences.save(context, config.copy(secondaryCurrency = sec))
                                config = updated
                                onCurrencyChanged(updated)
                            },
                            label = { Text("ثانوية: ${sec.displayNameArabic}") },
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }
            }

            Button(
                onClick = {
                    val sar = sarRateText.toDoubleOrNull()?.takeIf { it > 0.0 } ?: config.sarToYerRate
                    val usd = usdRateText.toDoubleOrNull()?.takeIf { it > 0.0 } ?: config.usdToYerRate
                    val updated = CurrencyPreferences.save(
                        context,
                        config.copy(sarToYerRate = sar, usdToYerRate = usd)
                    )
                    config = updated
                    onCurrencyChanged(updated)
                    onShowMessage("تم حفظ أسعار الصرف")
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_currency_rates_button")
            ) {
                Text("حفظ أسعار الصرف")
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            // Quick currency converter preview
            val quickYer = quickAmountText.toDoubleOrNull() ?: 0.0
            OutlinedTextField(
                value = quickAmountText,
                onValueChange = { quickAmountText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("محول سريع (المبلغ بالريال اليمني)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "يساوي: ${config.format(quickYer, CurrencyCode.SAR)}  •  ${config.format(quickYer, CurrencyCode.USD)}",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
fun BluetoothPrinterSettingsCard(
    shopName: String,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var prefs by remember { mutableStateOf(BluetoothThermalPrinter.loadPreferences(context)) }
    var showPicker by remember { mutableStateOf(false) }
    var pairedPrinters by remember { mutableStateOf<List<PairedPrinterInfo>>(emptyList()) }
    var isTesting by remember { mutableStateOf(false) }

    fun loadPrintersAndShow() {
        BluetoothThermalPrinter.listPairedPrinters(context)
            .onSuccess { list ->
                pairedPrinters = list
                showPicker = true
            }
            .onFailure { err ->
                onShowMessage(err.message ?: "تعذر قراءة طابعات البلوتوث")
            }
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.values.all { it }
        if (granted) {
            loadPrintersAndShow()
        } else {
            onShowMessage("تم رفض صلاحية البلوتوث. لا يمكن الاتصال بالطابعة الحرارية.")
        }
    }

    if (showPicker) {
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text("اختر الطابعة الحرارية المقترنة") },
            text = {
                if (pairedPrinters.isEmpty()) {
                    Text("لا توجد أجهزة بلوتوث مقترنة. قم بإقران الطابعة الحرارية من إعدادات البلوتوث في الهاتف أولاً.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        pairedPrinters.forEach { printer ->
                            Surface(
                                onClick = {
                                    val updated = prefs.copy(
                                        defaultAddress = printer.address,
                                        defaultName = printer.name
                                    )
                                    BluetoothThermalPrinter.savePreferences(context, updated)
                                    prefs = updated
                                    showPicker = false
                                    onShowMessage("تم حفظ الطابعة الافتراضية: ${printer.name}")
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (prefs.defaultAddress == printer.address) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(printer.name, fontWeight = FontWeight.Bold)
                                    Text(
                                        printer.address,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPicker = false }) { Text("إغلاق") }
            }
        )
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Print,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = "الطابعة الحرارية (بلوتوث ESC/POS)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = if (prefs.defaultName.isNotBlank()) {
                            "الافتراضية: ${prefs.defaultName}"
                        } else {
                            "لم يتم اختيار طابعة حرارية افتراضية بعد"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThermalPaperWidth.entries.forEach { width ->
                    FilterChip(
                        selected = prefs.paperWidth == width,
                        onClick = {
                            val updated = prefs.copy(paperWidth = width)
                            BluetoothThermalPrinter.savePreferences(context, updated)
                            prefs = updated
                        },
                        label = { Text(width.labelArabic) },
                        modifier = Modifier.height(48.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val perms = BluetoothThermalPrinter.requiredPermissions()
                        if (perms.isEmpty() || BluetoothThermalPrinter.hasConnectPermission(context)) {
                            loadPrintersAndShow()
                        } else {
                            btPermissionLauncher.launch(perms)
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("select_bluetooth_printer_button")
                ) {
                    Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("اختيار طابعة", maxLines = 1)
                }

                Button(
                    enabled = prefs.defaultAddress.isNotBlank() && !isTesting,
                    onClick = {
                        isTesting = true
                        scope.launch {
                            val bytes = BluetoothThermalPrinter.buildEscPosTestPageBytes(shopName, prefs.paperWidth)
                            val result = withContext(Dispatchers.IO) {
                                BluetoothThermalPrinter.sendBytesToPrinter(context, prefs.defaultAddress, bytes)
                            }
                            isTesting = false
                            result.onSuccess {
                                onShowMessage("تم إرسال صفحة الاختبار إلى الطابعة بنجاح")
                            }.onFailure { err ->
                                onShowMessage("تعذرت الطباعة: ${err.message ?: "تأكد من تشغيل الطابعة"}")
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("test_bluetooth_printer_button")
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    } else {
                        Text("طباعة تجريبية", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun SmartNotificationsSettingsCard(
    shopName: String,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var prefs by remember { mutableStateOf(AppNotificationManager.loadPreferences(context)) }
    var hasPermission by remember { mutableStateOf(AppNotificationManager.hasNotificationPermission(context)) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) {
            AppNotificationManager.sendTestNotification(context, shopName)
            onShowMessage("تم تفعيل إشعارات الجهاز وإرسال تنبيه تجريبي")
        } else {
            onShowMessage("تم رفض صلاحية الإشعارات.")
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = "التنبيهات وإشعارات الجهاز",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "إشعارات محلية لانخفاض المخزون والديون المتأخرة",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("تفعيل تنبيهات الجهاز")
                Switch(
                    checked = prefs.enabled,
                    onCheckedChange = { checked ->
                        val updated = prefs.copy(enabled = checked)
                        AppNotificationManager.savePreferences(context, updated)
                        prefs = updated
                    },
                    modifier = Modifier.testTag("notif_enabled_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("تنبيه الأصناف المنخفضة والنافدة")
                Switch(
                    checked = prefs.lowStockAlerts,
                    enabled = prefs.enabled,
                    onCheckedChange = { checked ->
                        val updated = prefs.copy(lowStockAlerts = checked)
                        AppNotificationManager.savePreferences(context, updated)
                        prefs = updated
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("تنبيه الديون المتأخرة عن الاستحقاق")
                Switch(
                    checked = prefs.overdueDebtAlerts,
                    enabled = prefs.enabled,
                    onCheckedChange = { checked ->
                        val updated = prefs.copy(overdueDebtAlerts = checked)
                        AppNotificationManager.savePreferences(context, updated)
                        prefs = updated
                    }
                )
            }

            OutlinedButton(
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasPermission) {
                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        val sent = AppNotificationManager.sendTestNotification(context, shopName)
                        onShowMessage(
                            if (sent) "تم إرسال إشعار تجريبي" else "يرجى تفعيل صلاحية الإشعارات من إعدادات الهاتف"
                        )
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("send_test_notification_button")
            ) {
                Text("إرسال إشعار تجريبي")
            }

            Text(
                text = "ملاحظة: التنبيهات الفورية عند إغلاق التطبيق بالكامل (FCM Push) تتطلب تفعيل Cloud Messaging ووظيفة خادم في وحدة تحكم Firebase.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
