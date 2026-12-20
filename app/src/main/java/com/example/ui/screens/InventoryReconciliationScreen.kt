package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.InventoryReconciliationCalculator
import com.example.data.model.InventoryReconciliationRecord
import com.example.data.model.ReconciliationLineItem
import com.example.data.model.ReconciliationPeriodType
import com.example.data.model.ReconciliationStatus
import com.example.data.model.ShopCategoryMatcher
import com.example.ui.StoreUiState
import com.example.ui.theme.BrandBackground
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandBlueTint
import com.example.ui.theme.BrandMutedText
import com.example.ui.theme.BrandNavy
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.BrandOutline
import com.example.ui.theme.BrandSurface
import com.example.ui.theme.InvoiceMatchGreenInk
import com.example.ui.theme.InvoiceMismatchRedBorder
import com.example.ui.theme.InvoiceMismatchRedInk
import com.example.ui.theme.InvoiceReviewYellowBg
import com.example.ui.theme.InvoiceReviewYellowBorder
import com.example.ui.theme.InvoiceReviewYellowInk
import com.example.ui.util.FormatUtils
import com.example.ui.util.InventoryReconciliationExporter
import java.util.Calendar
import kotlin.math.abs

private enum class ReconciliationScreenTab {
    COUNTING,
    HISTORY
}

private enum class ReconciliationHistoryFilter(val label: String) {
    ALL("الكل"),
    MONTHLY("شهرية"),
    ANNUAL("سنوية")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventoryReconciliationScreen(
    uiState: StoreUiState,
    shopName: String,
    isManager: Boolean,
    onSaveDraft: (ReconciliationPeriodType, Int, Int, List<ReconciliationLineItem>, (Result<InventoryReconciliationRecord>) -> Unit) -> Unit,
    onDeleteDraft: (String, (Result<Unit>) -> Unit) -> Unit,
    onApprove: (ReconciliationPeriodType, Int, Int, List<ReconciliationLineItem>, (Result<InventoryReconciliationRecord>) -> Unit) -> Unit,
    onShowMessage: (String) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val nowCal = remember { Calendar.getInstance() }
    var activeTab by remember { mutableStateOf(ReconciliationScreenTab.COUNTING) }

    var periodType by remember { mutableStateOf(ReconciliationPeriodType.MONTHLY) }
    var selectedYear by remember { mutableIntStateOf(nowCal.get(Calendar.YEAR)) }
    var selectedMonth by remember { mutableIntStateOf(nowCal.get(Calendar.MONTH) + 1) }

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var differencesOnly by remember { mutableStateOf(false) }

    var isBusy by remember { mutableStateOf(false) }
    var showApproveConfirm by remember { mutableStateOf(false) }
    var showDiscardDraftConfirm by remember { mutableStateOf(false) }

    var historyFilter by remember { mutableStateOf(ReconciliationHistoryFilter.ALL) }
    var selectedHistoryRecord by remember { mutableStateOf<InventoryReconciliationRecord?>(null) }

    val draftDocId = remember(periodType, selectedYear, selectedMonth) {
        InventoryReconciliationCalculator.buildDraftDocId(periodType, selectedYear, selectedMonth)
    }
    val matchingDraft = remember(uiState.inventoryReconciliations, draftDocId) {
        uiState.inventoryReconciliations.firstOrNull { it.id == draftDocId && it.isDraft }
    }

    // Track entered actual counts per product ID; hydrate automatically from saved draft for selected period
    val actualTextMap = remember { mutableStateMapOf<Long, String>() }
    var loadedDraftKey by remember { mutableStateOf("") }
    LaunchedEffect(draftDocId, matchingDraft?.updatedAtMillis) {
        val nextKey = "$draftDocId|${matchingDraft?.updatedAtMillis ?: 0L}"
        if (nextKey != loadedDraftKey) {
            loadedDraftKey = nextKey
            actualTextMap.clear()
            matchingDraft?.items?.forEach { item ->
                if (item.actualQuantity != null) {
                    actualTextMap[item.productId] = item.actualQuantity.toString()
                }
            }
        }
    }

    val actualInts: Map<Long, Int> = actualTextMap.mapNotNull { (pid, raw) ->
        raw.trim().toIntOrNull()?.let { pid to it.coerceAtLeast(0) }
    }.toMap()

    val allLines = remember(uiState.allProducts, uiState.shopCategoryEntities, actualInts.toMap()) {
        InventoryReconciliationCalculator.buildLiveLines(
            products = uiState.allProducts,
            shopCategories = uiState.shopCategoryEntities,
            actualCountsByProductId = actualInts
        )
    }
    val summary = remember(allLines) {
        InventoryReconciliationCalculator.summarize(allLines)
    }
    val categorySections = remember(uiState.allProducts, uiState.shopCategoryEntities) {
        ShopCategoryMatcher.buildTableSections(
            productCategories = uiState.allProducts.map { it.categoryId to it.category },
            shopCategories = uiState.shopCategoryEntities
        )
    }
    val filteredLines = remember(allLines, searchQuery, selectedCategoryId, differencesOnly) {
        InventoryReconciliationCalculator.filterLines(
            lines = allLines,
            searchQuery = searchQuery,
            selectedCategoryId = selectedCategoryId,
            differencesOnly = differencesOnly
        )
    }

    val approvedHistory = remember(uiState.inventoryReconciliations, historyFilter) {
        uiState.inventoryReconciliations
            .filter { it.isApproved }
            .filter {
                when (historyFilter) {
                    ReconciliationHistoryFilter.ALL -> true
                    ReconciliationHistoryFilter.MONTHLY -> it.periodTypeEnum == ReconciliationPeriodType.MONTHLY
                    ReconciliationHistoryFilter.ANNUAL -> it.periodTypeEnum == ReconciliationPeriodType.ANNUAL
                }
            }
    }

    fun buildExportRecordSnapshot(): InventoryReconciliationRecord =
        InventoryReconciliationRecord(
            id = draftDocId,
            periodType = periodType.storageKey,
            year = selectedYear,
            month = if (periodType == ReconciliationPeriodType.ANNUAL) 0 else selectedMonth,
            status = ReconciliationStatus.DRAFT.storageKey,
            summary = summary,
            items = allLines,
            createdByName = if (isManager) "المدير" else "مستخدم",
            updatedAtMillis = System.currentTimeMillis()
        )

    fun exportPdf(record: InventoryReconciliationRecord) {
        InventoryReconciliationExporter.createPdfUri(context, record, shopName)
            .onSuccess { uri ->
                InventoryReconciliationExporter.shareFile(
                    context = context,
                    uri = uri,
                    mimeType = "application/pdf",
                    title = "${record.periodTypeEnum.arabicTitle} - ${record.periodLabel}"
                )
            }
            .onFailure { onShowMessage("تعذر إنشاء ملف PDF") }
    }

    fun exportExcel(record: InventoryReconciliationRecord) {
        InventoryReconciliationExporter.createExcelCsvUri(context, record, shopName)
            .onSuccess { uri ->
                InventoryReconciliationExporter.shareFile(
                    context = context,
                    uri = uri,
                    mimeType = "text/csv",
                    title = "${record.periodTypeEnum.arabicTitle} - ${record.periodLabel}"
                )
            }
            .onFailure { onShowMessage("تعذر إنشاء ملف Excel") }
    }

    fun shareWhatsApp(record: InventoryReconciliationRecord) {
        InventoryReconciliationExporter.shareWhatsAppSummary(context, record, shopName)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = BrandBackground,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = "المطابقة والجرد",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = BrandNavy
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBackClick,
                            modifier = Modifier.testTag("reconciliation_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "رجوع",
                                tint = BrandNavy
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = BrandSurface)
                )

                Surface(color = BrandSurface, shadowElevation = 2.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ReconciliationTopTab(
                            text = "جرد ومطابقة",
                            icon = Icons.Filled.Inventory2,
                            selected = activeTab == ReconciliationScreenTab.COUNTING,
                            onClick = { activeTab = ReconciliationScreenTab.COUNTING },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("reconciliation_tab_counting")
                        )
                        ReconciliationTopTab(
                            text = "السجل السابق (${approvedHistory.size})",
                            icon = Icons.Filled.History,
                            selected = activeTab == ReconciliationScreenTab.HISTORY,
                            onClick = { activeTab = ReconciliationScreenTab.HISTORY },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("reconciliation_tab_history")
                        )
                    }
                }
            }
        },
        bottomBar = {
            if (activeTab == ReconciliationScreenTab.COUNTING) {
                Surface(
                    color = BrandSurface,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, BrandOutline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (isBusy) return@OutlinedButton
                                    isBusy = true
                                    onSaveDraft(periodType, selectedYear, selectedMonth, allLines) {
                                        isBusy = false
                                    }
                                },
                                enabled = !isBusy && isManager,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, BrandBlue),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("reconciliation_save_draft_button")
                            ) {
                                Icon(Icons.Filled.Save, contentDescription = "حفظ كمسودة", tint = BrandBlue, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("حفظ مسودة", color = BrandBlue, fontWeight = FontWeight.Bold, maxLines = 1)
                            }

                            if (matchingDraft != null) {
                                OutlinedButton(
                                    onClick = { showDiscardDraftConfirm = true },
                                    enabled = !isBusy && isManager,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, InvoiceMismatchRedBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("reconciliation_discard_draft_button")
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "إلغاء المسودة", tint = InvoiceMismatchRedInk, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("إلغاء المسودة", color = InvoiceMismatchRedInk, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }

                        Button(
                            onClick = { showApproveConfirm = true },
                            enabled = isManager && !isBusy && summary.countedProductsCount > 0,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BrandBlue,
                                contentColor = Color.White,
                                disabledContainerColor = BrandOutline,
                                disabledContentColor = BrandMutedText
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("reconciliation_approve_button")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("جارٍ المعالجة...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Filled.CheckCircle, contentDescription = "اعتماد الجرد", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (!isManager) {
                                        "اعتماد الجرد (للمدير فقط)"
                                    } else {
                                        "اعتماد الجرد (${summary.countedProductsCount}/${summary.totalProductsCount})"
                                    },
                                    fontWeight = FontWeight.Bold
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
            if (activeTab == ReconciliationScreenTab.COUNTING) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 900.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Period selector card: Monthly / Annual + Month & Year
                    item(key = "period_selector") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = BrandSurface,
                            border = BorderStroke(1.dp, BrandOutline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ReconciliationPeriodType.entries.forEach { type ->
                                        val selected = periodType == type
                                        FilterChip(
                                            selected = selected,
                                            onClick = { periodType = type },
                                            label = { Text(type.arabicTitle, fontWeight = FontWeight.Bold) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = BrandBlue,
                                                selectedLabelColor = Color.White,
                                                containerColor = BrandSurface,
                                                labelColor = BrandNavy
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("reconciliation_period_${type.storageKey}")
                                        )
                                    }
                                }

                                // Year stepper
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "السنة:",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = BrandNavy
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        IconButton(onClick = { selectedYear = (selectedYear - 1).coerceAtLeast(2020) }) {
                                            Icon(Icons.Filled.Remove, contentDescription = "السنة السابقة", tint = BrandBlue)
                                        }
                                        Text(
                                            text = "$selectedYear",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = BrandNavy
                                        )
                                        IconButton(onClick = { selectedYear = (selectedYear + 1).coerceAtMost(2100) }) {
                                            Icon(Icons.Filled.Add, contentDescription = "السنة التالية", tint = BrandBlue)
                                        }
                                    }
                                }

                                if (periodType == ReconciliationPeriodType.MONTHLY) {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        items(InventoryReconciliationCalculator.allArabicMonths()) { (mNum, mLabel) ->
                                            val selected = selectedMonth == mNum
                                            FilterChip(
                                                selected = selected,
                                                onClick = { selectedMonth = mNum },
                                                label = { Text(mLabel) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = BrandOrange,
                                                    selectedLabelColor = Color.White,
                                                    containerColor = BrandSurface,
                                                    labelColor = BrandNavy
                                                ),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Draft resumed notice
                    if (matchingDraft != null) {
                        item(key = "draft_banner") {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = InvoiceReviewYellowBg,
                                border = BorderStroke(1.dp, InvoiceReviewYellowBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.CloudDone, contentDescription = null, tint = InvoiceReviewYellowInk, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "تم تحميل المسودة المحفوظة (${FormatUtils.formatDateTime(matchingDraft.updatedAtMillis)}) — يمكنك متابعة الجرد دون تغيير المخزون.",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = InvoiceReviewYellowInk
                                    )
                                }
                            }
                        }
                    }

                    // Inventory-only Summary Grid
                    item(key = "summary_grid") {
                        ReconciliationSummaryGrid(summary = summary)
                    }

                    // Export Row (PDF / Excel / WhatsApp)
                    item(key = "export_row") {
                        ReconciliationExportRow(
                            onExportPdf = { exportPdf(buildExportRecordSnapshot()) },
                            onExportExcel = { exportExcel(buildExportRecordSnapshot()) },
                            onShareWhatsApp = { shareWhatsApp(buildExportRecordSnapshot()) }
                        )
                    }

                    // Search + Diff Filter + Category Chips
                    item(key = "filters_block") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("ابحث باسم المنتج أو الباركود...") },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "بحث", tint = BrandBlue) },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Filled.Clear, contentDescription = "مسح")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = BrandSurface,
                                    unfocusedContainerColor = BrandSurface
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reconciliation_search_input")
                            )

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                item(key = "diff_only_chip") {
                                    FilterChip(
                                        selected = differencesOnly,
                                        onClick = { differencesOnly = !differencesOnly },
                                        leadingIcon = { Icon(Icons.Filled.FilterAlt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        label = { Text("إظهار الفروقات فقط", fontWeight = FontWeight.Bold) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = BrandOrange,
                                            selectedLabelColor = Color.White,
                                            selectedLeadingIconColor = Color.White,
                                            containerColor = BrandSurface
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("reconciliation_diff_only_chip")
                                    )
                                }
                                item(key = "cat_all_chip") {
                                    FilterChip(
                                        selected = selectedCategoryId == null,
                                        onClick = { selectedCategoryId = null },
                                        label = { Text("كل الأقسام") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = BrandBlue,
                                            selectedLabelColor = Color.White,
                                            containerColor = BrandSurface
                                        ),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                                items(categorySections, key = { "rec_cat_${it.id}" }) { section ->
                                    val selected = selectedCategoryId == section.id
                                    FilterChip(
                                        selected = selected,
                                        onClick = { selectedCategoryId = section.id },
                                        label = { Text(section.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = BrandBlue,
                                            selectedLabelColor = Color.White,
                                            containerColor = BrandSurface
                                        ),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (filteredLines.isEmpty()) {
                        item(key = "empty_lines") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = BrandSurface,
                                border = BorderStroke(1.dp, BrandOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (differencesOnly) "لا توجد فروقات مسجلة حتى الآن." else "لا توجد أصناف مطابقة للبحث.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = BrandMutedText,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(24.dp)
                                )
                            }
                        }
                    } else {
                        items(filteredLines, key = { it.productId }) { item ->
                            ReconciliationProductRowCard(
                                item = item,
                                actualText = actualTextMap[item.productId].orEmpty(),
                                readOnly = !isManager,
                                onActualChange = { value ->
                                    if (value.isEmpty()) {
                                        actualTextMap.remove(item.productId)
                                    } else {
                                        actualTextMap[item.productId] = value
                                    }
                                }
                            )
                        }
                    }
                }
            } else {
                // History tab: strictly read-only approved monthly & annual reconciliations
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 900.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "history_filters") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ReconciliationHistoryFilter.entries.forEach { filter ->
                                val selected = historyFilter == filter
                                FilterChip(
                                    selected = selected,
                                    onClick = { historyFilter = filter },
                                    label = { Text(filter.label, fontWeight = FontWeight.Bold) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = BrandBlue,
                                        selectedLabelColor = Color.White,
                                        containerColor = BrandSurface
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }

                    if (approvedHistory.isEmpty()) {
                        item(key = "empty_history") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = BrandSurface,
                                border = BorderStroke(1.dp, BrandOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.History, contentDescription = null, tint = BrandBlue.copy(alpha = 0.5f), modifier = Modifier.size(44.dp))
                                    Text(
                                        text = "لا توجد مطابقات معتمدة سابقة",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = BrandNavy
                                    )
                                }
                            }
                        }
                    } else {
                        items(approvedHistory, key = { it.id }) { record ->
                            ReconciliationHistoryCard(
                                record = record,
                                onClick = { selectedHistoryRecord = record }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showApproveConfirm) {
        val diffCount = summary.shortageCount + summary.surplusCount
        AlertDialog(
            onDismissRequest = { showApproveConfirm = false },
            title = { Text("تأكيد اعتماد الجرد؟", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("الفترة: ${periodType.arabicTitle} - ${InventoryReconciliationCalculator.formatPeriodLabel(periodType, selectedYear, selectedMonth)}")
                    Text("الأصناف المعدودة: ${summary.countedProductsCount} من ${summary.totalProductsCount}")
                    Text("الأصناف التي ستُعدّل كميتها: $diffCount صنف")
                    if (summary.shortageCount > 0) {
                        Text(
                            text = "نقص: ${summary.shortageCount} (${FormatUtils.formatCurrency(summary.shortageValue)})",
                            color = InvoiceMismatchRedInk,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (summary.surplusCount > 0) {
                        Text(
                            text = "زيادة: ${summary.surplusCount} (+${FormatUtils.formatCurrency(abs(summary.surplusValue))})",
                            color = InvoiceMatchGreenInk,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "تنبيه: اعتماد الجرد يعدّل الكمية الحالية فقط ويسجل الفرق في حركة المخزون، ولا يحذف أو يغيّر المبيعات والفواتير القديمة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandMutedText
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showApproveConfirm = false
                        isBusy = true
                        onApprove(periodType, selectedYear, selectedMonth, allLines) { result ->
                            isBusy = false
                            result.onSuccess {
                                actualTextMap.clear()
                                activeTab = ReconciliationScreenTab.HISTORY
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color.White)
                ) {
                    Text("تأكيد الاعتماد", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showApproveConfirm = false }) {
                    Text("إلغاء")
                }
            }
        )
    }

    if (showDiscardDraftConfirm && matchingDraft != null) {
        AlertDialog(
            onDismissRequest = { showDiscardDraftConfirm = false },
            title = { Text("إلغاء مسودة الجرد؟", fontWeight = FontWeight.Bold) },
            text = { Text("سيتم حذف المسودة الحالية فقط ولن تتغير أي كمية في المخزون.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscardDraftConfirm = false
                        isBusy = true
                        onDeleteDraft(matchingDraft.id) { result ->
                            isBusy = false
                            result.onSuccess {
                                actualTextMap.clear()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = InvoiceMismatchRedBorder, contentColor = Color.White)
                ) {
                    Text("حذف المسودة", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDraftConfirm = false }) {
                    Text("تراجع")
                }
            }
        )
    }

    val historyToOpen = selectedHistoryRecord
    if (historyToOpen != null) {
        ReconciliationReadOnlyDetailSheet(
            record = historyToOpen,
            onExportPdf = { exportPdf(historyToOpen) },
            onExportExcel = { exportExcel(historyToOpen) },
            onShareWhatsApp = { shareWhatsApp(historyToOpen) },
            onDismiss = { selectedHistoryRecord = null }
        )
    }
}

@Composable
private fun ReconciliationTopTab(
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
            modifier = Modifier.padding(horizontal = 8.dp),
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
