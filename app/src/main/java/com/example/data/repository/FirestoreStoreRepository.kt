package com.example.data.repository

import com.example.data.firebase.FirestoreErrorHandler
import com.example.data.firebase.FirestoreMappers.cashHandoverCreateMap
import com.example.data.firebase.FirestoreMappers.cashHandoverReviewUpdateMap
import com.example.data.firebase.FirestoreMappers.closedCashierStatementCreateMap
import com.example.data.firebase.FirestoreMappers.debtCreateMap
import com.example.data.firebase.FirestoreMappers.debtPaymentCreateMap
import com.example.data.firebase.FirestoreMappers.debtPaymentProgressUpdateMap
import com.example.data.firebase.FirestoreMappers.debtUpdateMap
import com.example.data.firebase.FirestoreMappers.invoiceCreateMap
import com.example.data.firebase.FirestoreMappers.productCostCreateMap
import com.example.data.firebase.FirestoreMappers.productCostUpdateMap
import com.example.data.firebase.FirestoreMappers.productCreateMap
import com.example.data.firebase.FirestoreMappers.productUpdateMap
import com.example.data.firebase.FirestoreMappers.purchaseInvoiceCreateMap
import com.example.data.firebase.FirestoreMappers.saleCreateMap
import com.example.data.firebase.FirestoreMappers.shopCategoryCreateMap
import com.example.data.firebase.FirestoreMappers.stockAdjustmentCreateMap
import com.example.data.firebase.FirestoreMappers.toCashHandover
import com.example.data.firebase.FirestoreMappers.toClosedCashierStatement
import com.example.data.firebase.FirestoreMappers.toDebtEntity
import com.example.data.firebase.FirestoreMappers.toDebtPaymentEntity
import com.example.data.firebase.FirestoreMappers.toInvoiceWithItems
import com.example.data.firebase.FirestoreMappers.toProductCostValue
import com.example.data.firebase.FirestoreMappers.toProductEntity
import com.example.data.firebase.FirestoreMappers.toPurchaseInvoiceRecord
import com.example.data.firebase.FirestoreMappers.toSaleEntity
import com.example.data.firebase.FirestoreMappers.inventoryReconciliationWriteMap
import com.example.data.firebase.FirestoreMappers.saleReturnCreateMap
import com.example.data.firebase.FirestoreMappers.saleReturnVoidMap
import com.example.data.firebase.FirestoreMappers.toInventoryReconciliationRecord
import com.example.data.firebase.FirestoreMappers.toSaleReturnRecord
import com.example.data.firebase.FirestoreMappers.toShopCategory
import com.example.data.firebase.FirestoreMappers.toStockAdjustment
import com.example.data.firebase.OperationType
import com.example.data.local.DebtEntity
import com.example.data.local.DebtPaymentEntity
import com.example.data.local.InvoiceEntity
import com.example.data.local.InvoiceItemEntity
import com.example.data.local.InvoiceWithItems
import com.example.data.local.OfflineProductsCache
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SupplierDebtEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.SupplierPaymentEntity
import android.net.Uri
import android.util.Log
import com.example.data.model.CashHandover
import com.example.data.model.CashHandoverStatus
import com.example.data.model.CashierStatementCalculator
import com.example.data.model.ClosedCashierStatement
import com.example.data.model.DebtPaymentMethod
import com.example.data.model.InventoryReconciliationCalculator
import com.example.data.model.InventoryReconciliationRecord
import com.example.data.model.ProductCategory
import com.example.data.model.ReconciliationLineItem
import com.example.data.model.ReconciliationPeriodType
import com.example.data.model.ReconciliationStatus
import com.example.data.model.PurchaseInvoiceCalculator
import com.example.data.model.PurchaseInvoiceEntryMode
import com.example.data.model.PurchaseInvoiceImportResult
import com.example.data.model.PurchaseInvoiceLineDraft
import com.example.data.model.PurchaseInvoiceRecord
import com.example.data.model.PurchaseInvoiceSavedLine
import com.example.data.model.ReturnRefundMethod
import com.example.data.model.SaleReturnCalculator
import com.example.data.model.SaleReturnRecord
import com.example.data.model.SaleReturnStatus
import com.example.data.model.ShopCategory
import com.example.data.model.ShopCategoryMatcher
import com.example.data.model.StockAdjustment
import com.example.data.model.UserRole
import com.example.ui.util.FormatUtils
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.Timestamp
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

class FirestoreStoreRepository(
    internal val db: FirebaseFirestore,
    internal val shopId: String,
    internal val userId: String,
    internal val userRole: UserRole,
    private val imageStorage: ProductImageUploader,
    internal val isOnlineProvider: () -> Boolean,
    private val offlineProductsCache: OfflineProductsCache? = null,
    private val offlineProductsFallbackProvider: (suspend () -> List<ProductEntity>)? = null
) : StoreDataSource {
    private val idCounter = AtomicLong(1L)
    private val productDocIds = ConcurrentHashMap<Long, String>()
    private val latestBarcodesByDocId = ConcurrentHashMap<String, Pair<String, String>>() // docId -> (barcode, name)
    private val latestCostsByDocId = ConcurrentHashMap<String, Double>()
    private val latestCostsByNumericId = ConcurrentHashMap<Long, Double>()

    private val _hasPendingWrites = MutableStateFlow(false)
    override val hasPendingWrites: StateFlow<Boolean> = _hasPendingWrites.asStateFlow()

    val suppliers = FirestoreSupplierDelegate(this)

    private fun resolveProductDocId(productId: Long): String =
        productDocIds[productId] ?: productId.toString()

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    internal suspend fun getDocCacheFirst(ref: DocumentReference): DocumentSnapshot {
        val cached = runCatching { ref.get(Source.CACHE).await() }.getOrNull()
        if (cached != null && cached.exists()) return cached
        if (FirestoreErrorHandler.isQuotaExceeded.value || !isOnlineProvider()) {
            return cached ?: ref.get(Source.CACHE).await()
        }
        return try {
            ref.get(Source.SERVER).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (FirestoreErrorHandler.isQuotaExceededError(e)) {
                FirestoreErrorHandler.markQuotaExceeded()
            }
            cached ?: ref.get(Source.DEFAULT).await()
        }
    }

    internal suspend fun getQueryCacheFirst(query: Query): QuerySnapshot {
        val cached = runCatching { query.get(Source.CACHE).await() }.getOrNull()
        if (cached != null && !cached.isEmpty) return cached
        if (FirestoreErrorHandler.isQuotaExceeded.value || !isOnlineProvider()) {
            return cached ?: query.get(Source.CACHE).await()
        }
        return try {
            query.get(Source.SERVER).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (FirestoreErrorHandler.isQuotaExceededError(e)) {
                FirestoreErrorHandler.markQuotaExceeded()
            }
            cached ?: query.get(Source.DEFAULT).await()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    internal fun Query.snapshotsWithCacheFallback(
        metadataChanges: MetadataChanges = MetadataChanges.EXCLUDE
    ): Flow<QuerySnapshot> = FirestoreErrorHandler.retryTick.flatMapLatest {
        flow {
            val cached = runCatching { get(Source.CACHE).await() }.getOrNull()
            if (cached != null && (!cached.isEmpty || FirestoreErrorHandler.isQuotaExceeded.value || !isOnlineProvider())) {
                emit(cached)
            }
            if (FirestoreErrorHandler.isQuotaExceeded.value) {
                return@flow
            }
            try {
                emitAll(snapshots(metadataChanges))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (FirestoreErrorHandler.isQuotaExceededError(e)) {
                    FirestoreErrorHandler.markQuotaExceeded()
                    val fallback = runCatching { get(Source.CACHE).await() }.getOrNull()
                    if (fallback != null && (!fallback.isEmpty || cached == null)) {
                        emit(fallback)
                    }
                    return@flow
                }
                throw e
            }
        }
    }

    internal suspend fun deleteDocsInBatches(
        docs: List<DocumentSnapshot>,
        extraDeleteRef: DocumentReference? = null,
        opPath: String
    ) {
        val allRefs = ArrayList<DocumentReference>(docs.size + if (extraDeleteRef != null) 1 else 0)
        docs.forEach { allRefs.add(it.reference) }
        if (extraDeleteRef != null) allRefs.add(extraDeleteRef)
        if (allRefs.isEmpty()) return
        for (chunk in allRefs.chunked(400)) {
            val batch = db.batch()
            chunk.forEach { ref -> batch.delete(ref) }
            batch.commit().awaitOrQueueOffline(OperationType.DELETE, opPath)
        }
    }

    internal fun requireUserId(): String {
        val activeUid = Firebase.auth.currentUser?.uid
            ?: throw IllegalStateException("المستخدم غير مسجل الدخول")
        if (activeUid != userId) {
            throw IllegalStateException("جلسة الحساب تغيرت، يرجى إعادة فتح التطبيق")
        }
        return activeUid
    }

    internal fun requireManager(actionArabic: String) {
        if (userRole != UserRole.MANAGER) {
            throw SecurityException("$actionArabic متاح للمدير فقط")
        }
    }

    internal fun requireOwner(actionArabic: String) {
        val activeUid = requireUserId()
        if (userRole != UserRole.MANAGER || activeUid != shopId) {
            throw SecurityException("$actionArabic متاح لمالك المتجر فقط")
        }
    }

    internal fun shopRoot(): DocumentReference = db.collection("shops").document(shopId)
    internal fun col(name: String): CollectionReference = shopRoot().collection(name)
    internal fun generateNumericId(): Long =
        (System.currentTimeMillis() * 1000L) + (idCounter.getAndIncrement() % 1000L)

    internal fun markPending(pending: Boolean) {
        _hasPendingWrites.value = pending
    }

    internal suspend fun Task<Void>.awaitOrQueueOffline(op: OperationType, path: String) {
        if (isOnlineProvider()) {
            await()
        } else {
            addOnFailureListener { ex ->
                FirestoreErrorHandler.handleFirestoreError(ex, op, path)
            }
        }
    }

    private fun parseProductSnapshots(
        documents: List<com.google.firebase.firestore.DocumentSnapshot>,
        costsByDocId: Map<String, Double>
    ): List<ProductEntity> {
        val freshBarcodes = HashMap<String, Pair<String, String>>(documents.size)
        val parsed = documents.mapNotNull { doc ->
            val legacyCost = costsByDocId[doc.id] ?: latestCostsByDocId[doc.id]
            doc.toProductEntity(wholesalePriceOverride = legacyCost)?.also { entity ->
                productDocIds[entity.id] = doc.id
                val cleanBc = entity.barcode.trim()
                if (cleanBc.isNotEmpty()) {
                    freshBarcodes[doc.id] = cleanBc to entity.name
                }
            }
        }.sortedBy { it.name.lowercase(Locale.getDefault()) }
        latestBarcodesByDocId.clear()
        latestBarcodesByDocId.putAll(freshBarcodes)
        return parsed
    }

    // -------------------------------------------------------------------------
    // Single Unified Real-time Product Stream (Scoped strictly to shops/{shopId}/products)
    // BOTH Manager and Cashier execute the EXACT same query path:
    //   db.collection("shops").document(shopId).collection("products")
    // Legacy product_costs is merged as a non-blocking enrichment stream
    // with onStart + catch so it can NEVER stall or hide products.
    // -------------------------------------------------------------------------
    // Aligned with firestore.rules: product_costs is readable by active shop members
    // (Manager & Cashier) and writable by Manager only. Non-blocking with onStart + catch
    // so it can never stall or hide products even when quota is exceeded.
    private val nonBlockingCostsFlow: Flow<Map<String, Double>> =
        col("product_costs")
            .snapshotsWithCacheFallback()
            .map { snap ->
                val map = HashMap<String, Double>(snap.documents.size)
                snap.documents.forEach { doc ->
                    val cost = doc.toProductCostValue()
                    map[doc.id] = cost
                    latestCostsByDocId[doc.id] = cost
                    doc.id.toLongOrNull()?.let { latestCostsByNumericId[it] = cost }
                }
                map as Map<String, Double>
            }
            .onStart { emit(latestCostsByDocId.toMap()) }
            .catch { ex ->
                Log.w(
                    "FirestoreStoreRepo",
                    "Non-fatal product_costs listener fallback for shopId=$shopId",
                    ex
                )
                emit(latestCostsByDocId.toMap())
            }
            .shareIn(
                scope = repoScope,
                started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000L),
                replay = 1
            )

    private fun observeShopProducts(): Flow<List<ProductEntity>> {
        val sharedProductsFlow = col("products")
            .snapshotsWithCacheFallback(MetadataChanges.INCLUDE)
            .onStart {
                Log.i(
                    "FirestoreStoreRepo",
                    "Observing unified products path=shops/$shopId/products role=${userRole.firestoreKey} uid=$userId"
                )
            }
            .map { snap ->
                markPending(snap.metadata.hasPendingWrites())
                Triple(snap.documents, snap.metadata.isFromCache, snap.metadata.hasPendingWrites())
            }

        return combine(
            sharedProductsFlow,
            nonBlockingCostsFlow
        ) { (docs, isFromCache, hasPendingWrites), costs ->
            val parsed = parseProductSnapshots(docs, costs)
            val cache = offlineProductsCache
            if (parsed.isNotEmpty()) {
                cache?.saveProducts(shopId, userRole, parsed)
                parsed
            } else if (!isFromCache && !hasPendingWrites && !FirestoreErrorHandler.isQuotaExceeded.value) {
                // Live server confirmed empty catalog (e.g. after owner reset or deleting all products).
                cache?.clearProducts(shopId)
                emptyList()
            } else {
                // Quota exceeded / offline / empty Firestore LRU cache: serve durable local product mirror,
                // and if empty, fall back to any legacy local Room catalog on this device.
                val mirrored = cache?.loadProducts(shopId, userRole).orEmpty()
                if (mirrored.isNotEmpty()) {
                    mirrored
                } else if (FirestoreErrorHandler.isQuotaExceeded.value || !isOnlineProvider()) {
                    offlineProductsFallbackProvider?.invoke().orEmpty()
                } else {
                    emptyList()
                }
            }
        }
            .onStart {
                val mirrored = offlineProductsCache?.loadProducts(shopId, userRole).orEmpty()
                if (mirrored.isNotEmpty()) {
                    emit(mirrored)
                } else if (FirestoreErrorHandler.isQuotaExceeded.value || !isOnlineProvider()) {
                    val legacy = offlineProductsFallbackProvider?.invoke().orEmpty()
                    if (legacy.isNotEmpty()) {
                        emit(legacy)
                    }
                }
            }
            .shareIn(
                scope = repoScope,
                started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000L),
                replay = 1
            )
    }

    override val products: Flow<List<ProductEntity>> = observeShopProducts()

    override val shopCategories: Flow<List<ShopCategory>> = col("categories")
        .snapshotsWithCacheFallback(MetadataChanges.INCLUDE)
        .map { snap ->
            val parsed = snap.documents.mapNotNull { it.toShopCategory() }
                .sortedBy { it.name.lowercase(Locale.getDefault()) }
            val cache = offlineProductsCache
            if (parsed.isNotEmpty()) {
                cache?.saveCategories(shopId, parsed)
                parsed
            } else if (snap.metadata.isFromCache || FirestoreErrorHandler.isQuotaExceeded.value) {
                cache?.loadCategories(shopId).orEmpty()
            } else {
                parsed
            }
        }
        .onStart {
            val cached = offlineProductsCache?.loadCategories(shopId).orEmpty()
            if (cached.isNotEmpty()) {
                emit(cached)
            }
        }

    // Immutable stock adjustment audit log — Manager-only read; Cashier never attaches a listener here.
    override val stockAdjustments: Flow<List<StockAdjustment>> =
        if (userRole == UserRole.MANAGER) {
            col("stock_adjustments")
                .snapshotsWithCacheFallback(MetadataChanges.INCLUDE)
                .map { snap ->
                    if (snap.metadata.hasPendingWrites()) markPending(true)
                    snap.documents.mapNotNull { it.toStockAdjustment() }
                        .sortedByDescending { it.createdAtMillis }
                }
        } else {
            flowOf(emptyList())
        }

    // Unified shop-wide sales ledger including cancelled/returned entries so cashier statements
    // can accurately display returns/cancelled deductions and net sales.
    override val allSalesIncludingReturns: Flow<List<SaleEntity>> =
        combine(
            col("sales").snapshotsWithCacheFallback(MetadataChanges.INCLUDE),
            nonBlockingCostsFlow,
            products
        ) { snap, costsByDoc, latestProducts ->
            if (snap.metadata.hasPendingWrites()) markPending(true)
            val productWholesaleById = latestProducts.associate { it.id to it.wholesalePrice }
            snap.documents.mapNotNull { doc ->
                val sale = doc.toSaleEntity() ?: return@mapNotNull null
                // Enrich legacy 0-cost sales using product_costs or unified product wholesalePrice.
                if (sale.unitWholesalePrice <= 0.0 && sale.totalProfit == 0.0) {
                    val docId = productDocIds[sale.productId] ?: sale.productId.toString()
                    val cost = (costsByDoc[docId] ?: latestCostsByNumericId[sale.productId] ?: 0.0)
                        .takeIf { it > 0.0 }
                        ?: productWholesaleById[sale.productId]
                        ?: 0.0
                    if (cost > 0.0) {
                        val realizedProfit = sale.totalAmount - (cost * sale.quantitySold)
                        sale.copy(
                            unitWholesalePrice = cost,
                            totalProfit = realizedProfit
                        )
                    } else {
                        sale
                    }
                } else {
                    sale
                }
            }.sortedByDescending { it.soldAt }
        }.shareIn(
            scope = repoScope,
            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000L),
            replay = 1
        )

    // Active (non-cancelled, non-returned) sales used by profit summaries, sold products, and notifications.
    override val allSales: Flow<List<SaleEntity>> =
        allSalesIncludingReturns.map { list -> list.filter { !it.isReturnedOrCancelled } }

    // Invoices: Manager reads all shop invoices; Cashier reads ONLY their own invoices (aligned with firestore.rules)
    override val invoicesWithItems: Flow<List<InvoiceWithItems>> =
        (if (userRole == UserRole.MANAGER) {
            col("invoices").snapshotsWithCacheFallback(MetadataChanges.INCLUDE)
        } else {
            col("invoices").whereEqualTo("cashierUid", userId).snapshotsWithCacheFallback(MetadataChanges.INCLUDE)
        }).map { snap ->
            if (snap.metadata.hasPendingWrites()) markPending(true)
            snap.documents.mapNotNull { it.toInvoiceWithItems() }
                .sortedByDescending { it.invoice.createdAt }
        }

    // Cash Handovers: Manager reads all shop handovers; Cashier reads ONLY their own handovers
    override val cashHandovers: Flow<List<CashHandover>> =
        (if (userRole == UserRole.MANAGER) {
            col("cash_handovers").snapshotsWithCacheFallback(MetadataChanges.INCLUDE)
        } else {
            col("cash_handovers").whereEqualTo("cashierUid", userId).snapshotsWithCacheFallback(MetadataChanges.INCLUDE)
        }).map { snap ->
            if (snap.metadata.hasPendingWrites()) markPending(true)
            snap.documents.mapNotNull { it.toCashHandover() }
                .sortedByDescending { it.createdAtMillis }
        }

    // Immutable Closed Cashier Statements: Manager reads all; Cashier reads ONLY own statements
    override val closedCashierStatements: Flow<List<ClosedCashierStatement>> =
        (if (userRole == UserRole.MANAGER) {
            col("closed_cashier_statements").snapshotsWithCacheFallback(MetadataChanges.INCLUDE)
        } else {
            col("closed_cashier_statements").whereEqualTo("cashierUid", userId).snapshotsWithCacheFallback(MetadataChanges.INCLUDE)
        }).map { snap ->
            if (snap.metadata.hasPendingWrites()) markPending(true)
            snap.documents.mapNotNull { it.toClosedCashierStatement() }
                .sortedByDescending { it.closedAtMillis }
        }

    // Manager-Only Purchase Invoices History (OCR + Manual)
    override val purchaseInvoices: Flow<List<PurchaseInvoiceRecord>> =
        if (userRole == UserRole.MANAGER) {
            col("purchase_invoices").snapshotsWithCacheFallback(MetadataChanges.INCLUDE).map { snap ->
                markPending(snap.metadata.hasPendingWrites())
                snap.documents.mapNotNull { it.toPurchaseInvoiceRecord() }
                    .sortedByDescending { it.invoiceDateMillis }
            }
        } else {
            flowOf(emptyList())
        }

    // Manager-Only Inventory Reconciliations (drafts + immutable approved history)
    override val inventoryReconciliations: Flow<List<InventoryReconciliationRecord>> =
        if (userRole == UserRole.MANAGER) {
            col("inventory_reconciliations").snapshotsWithCacheFallback(MetadataChanges.INCLUDE).map { snap ->
                markPending(snap.metadata.hasPendingWrites())
                snap.documents.mapNotNull { it.toInventoryReconciliationRecord() }
                    .sortedByDescending { if (it.isApproved) it.approvedAtMillis else it.updatedAtMillis }
            }
        } else {
            flowOf(emptyList())
        }

    // Sale Returns (Shared read for duplicate-return protection & statements; Manager-only void)
    override val saleReturns: Flow<List<SaleReturnRecord>> =
        col("sale_returns").snapshotsWithCacheFallback(MetadataChanges.INCLUDE).map { snap ->
            if (snap.metadata.hasPendingWrites()) markPending(true)
            snap.documents.mapNotNull { it.toSaleReturnRecord() }
                .sortedByDescending { it.createdAtMillis }
        }

    override val debts: Flow<List<DebtEntity>> = col("debts")
        .snapshotsWithCacheFallback(MetadataChanges.INCLUDE)
        .map { snap ->
            if (snap.metadata.hasPendingWrites()) markPending(true)
            snap.documents.mapNotNull { it.toDebtEntity() }
                .sortedWith(compareBy<DebtEntity> { it.isPaid }.thenBy { it.dueDateMillis })
        }

    override val debtPayments: Flow<List<DebtPaymentEntity>> = col("debt_payments")
        .snapshotsWithCacheFallback()
        .map { snap ->
            snap.documents.mapNotNull { it.toDebtPaymentEntity() }
                .sortedByDescending { it.paidAt }
        }

    override val suppliersList: Flow<List<SupplierEntity>>
        get() = suppliers.suppliersFlow

    override val supplierDebtsList: Flow<List<SupplierDebtEntity>>
        get() = suppliers.supplierDebtsFlow

    override val supplierPaymentsList: Flow<List<SupplierPaymentEntity>>
        get() = suppliers.supplierPayments

    // -------------------------------------------------------------------------
    // Shared Shop Categories (Manager & Cashier)
    // -------------------------------------------------------------------------
    override suspend fun addShopCategory(name: String): Result<ShopCategory> {
        val cleanName = name.trim().take(60)
        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("يرجى إدخال اسم القسم"))
        }
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "shops/$shopId/categories"
        return try {
            val categoriesSnap = runCatching { col("categories").get(Source.CACHE).await() }
                .getOrNull()?.takeIf { !it.isEmpty }
                ?: runCatching { col("categories").get(Source.DEFAULT).await() }.getOrNull()
            val existing = categoriesSnap?.documents
                ?.mapNotNull { it.toShopCategory() }
                ?.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
            if (existing != null) {
                return Result.success(existing)
            }
            val docId = generateNumericId().toString()
            col("categories").document(docId)
                .set(shopCategoryCreateMap(name = cleanName, createdBy = uid))
                .awaitOrQueueOffline(OperationType.CREATE, "$path/$docId")
            Result.success(
                ShopCategory(
                    id = docId,
                    name = cleanName,
                    createdBy = uid,
                    createdAtMillis = System.currentTimeMillis()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private suspend fun checkDuplicateBarcode(barcode: String, excludeDocId: String? = null) {
        val cleanBarcode = barcode.trim()
        if (cleanBarcode.isEmpty()) return

        // 1. Check in-memory map populated by the active products listener (0 Firestore reads!)
        if (latestBarcodesByDocId.isNotEmpty()) {
            val conflictEntry = latestBarcodesByDocId.entries.firstOrNull { (docId, pair) ->
                docId != excludeDocId && pair.first.equals(cleanBarcode, ignoreCase = true)
            }
            if (conflictEntry != null) {
                val existingName = conflictEntry.value.second.ifBlank { "منتج آخر" }
                throw IllegalArgumentException(
                    "الباركود ($cleanBarcode) مستخدم بالفعل للمنتج \"$existingName\"، يرجى توليد رقم جديد"
                )
            }
            return
        }

        // 2. Fallback to local Firestore cache first (0 billed server reads)
        val cachedMatches = runCatching {
            col("products").whereEqualTo("barcode", cleanBarcode).get(Source.CACHE).await()
        }.getOrNull()
        val matches = cachedMatches ?: runCatching {
            col("products").whereEqualTo("barcode", cleanBarcode).get(Source.DEFAULT).await()
        }.getOrNull()
        val conflict = matches?.documents?.firstOrNull { it.id != excludeDocId }
        if (conflict != null) {
            val existingName = conflict.getString("name").orEmpty().ifBlank { "منتج آخر" }
            throw IllegalArgumentException(
                "الباركود ($cleanBarcode) مستخدم بالفعل للمنتج \"$existingName\"، يرجى توليد رقم جديد"
            )
        }
    }

    // -------------------------------------------------------------------------
    // Products (Manager CRUD: uploads compressed photo to Storage + writes products & product_costs)
    // -------------------------------------------------------------------------
    override suspend fun saveProduct(
        product: ProductEntity,
        previousImagePath: String?,
        pickedPhotoUri: Uri?,
        removeExistingPhoto: Boolean,
        adjustedByName: String
    ): Result<Unit> {
        val managerUid = try {
            requireManager("إضافة أو تعديل الأصناف")
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanName = product.name.trim()
        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("يرجى إدخال اسم المنتج"))
        }
        val cleanCategory = product.category.trim().take(60)
        if (cleanCategory.isEmpty()) {
            return Result.failure(IllegalArgumentException("يرجى اختيار القسم"))
        }
        if (product.retailPrice <= 0.0) {
            return Result.failure(IllegalArgumentException("سعر البيع بالحبة يجب أن يكون أكبر من صفر"))
        }
        if (product.wholesaleSalePrice < 0.0) {
            return Result.failure(IllegalArgumentException("سعر الجملة للحبة يجب أن يكون 0 أو أكثر"))
        }
        if (product.stockQuantity < 0) {
            return Result.failure(IllegalArgumentException("الكمية المتوفرة يجب أن تكون 0 أو أكثر"))
        }
        val isCreate = product.id == 0L
        val docId = if (isCreate) generateNumericId().toString() else resolveProductDocId(product.id)
        val path = "shops/$shopId/products/$docId"
        return try {
            checkDuplicateBarcode(product.barcode, excludeDocId = if (isCreate) null else docId)

            val resolvedBase64: String?
            val resolvedCloudImageUrl: String?
            when {
                pickedPhotoUri != null -> {
                    val encoded = imageStorage.uploadProductImage(
                        shopId = shopId,
                        productId = docId,
                        sourceUri = pickedPhotoUri
                    ).getOrElse { err ->
                        return Result.failure(err)
                    }
                    if (ProductEntity.isCloudImageUrl(encoded)) {
                        resolvedBase64 = null
                        resolvedCloudImageUrl = encoded
                    } else {
                        val cleanedBase64 = ProductEntity.stripBase64DataPrefix(encoded)
                        if (!ProductEntity.isValidBase64Image(cleanedBase64) ||
                            ProductEntity.decodeBase64ImageBytes(cleanedBase64) == null
                        ) {
                            return Result.failure(
                                IllegalStateException("صورة المنتج المضغوطة Base64 غير صالحة للحفظ (length=${cleanedBase64.length})")
                            )
                        }
                        resolvedBase64 = cleanedBase64
                        resolvedCloudImageUrl = null
                        Log.i(
                            "FirestoreStoreRepo",
                            "Prepared imageBase64 for saveProduct docId=$docId length=${cleanedBase64.length} chars"
                        )
                    }
                }
                removeExistingPhoto -> {
                    resolvedBase64 = null
                    resolvedCloudImageUrl = null
                }
                else -> {
                    resolvedBase64 = product.resolvedImageBase64
                    resolvedCloudImageUrl = if (resolvedBase64 != null) null else product.resolvedImageUrl
                }
            }

            val normalizedProduct = product.copy(
                name = cleanName,
                category = cleanCategory,
                barcode = product.barcode.trim(),
                imagePath = null,
                imageUrl = resolvedCloudImageUrl,
                imageBase64 = resolvedBase64,
                unit = product.unit.trim().take(30).ifBlank { "حبة" },
                description = product.description.trim().take(200)
            )
            val productRef = col("products").document(docId)
            val costRef = col("product_costs").document(docId)
            val batch = db.batch()
            if (isCreate) {
                batch.set(
                    productRef,
                    productCreateMap(
                        product = normalizedProduct,
                        addedBy = userId,
                        addedByName = normalizedProduct.addedByName.ifBlank { "المدير" }
                    )
                )
                batch.set(costRef, productCostCreateMap(normalizedProduct.wholesalePrice))
            } else {
                val existingSnap = runCatching { productRef.get().await() }.getOrNull()
                val previousQty = existingSnap?.getLong("stockQuantity")?.toInt()
                batch.update(productRef, productUpdateMap(normalizedProduct))
                if (previousQty != null && previousQty != normalizedProduct.stockQuantity) {
                    val adjId = generateNumericId().toString()
                    batch.set(
                        col("stock_adjustments").document(adjId),
                        stockAdjustmentCreateMap(
                            productId = normalizedProduct.id,
                            productDocId = docId,
                            productName = normalizedProduct.name,
                            previousQuantity = previousQty,
                            newQuantity = normalizedProduct.stockQuantity,
                            adjustedByUid = managerUid,
                            adjustedByName = adjustedByName.ifBlank {
                                normalizedProduct.addedByName.ifBlank { "المدير" }
                            },
                            reason = "تعديل من شاشة تعديل المنتج",
                            createdAtMillis = System.currentTimeMillis()
                        )
                    )
                }
                val costExists = runCatching { costRef.get().await().exists() }.getOrDefault(false)
                if (costExists) {
                    batch.update(costRef, productCostUpdateMap(normalizedProduct.wholesalePrice))
                } else {
                    batch.set(costRef, productCostCreateMap(normalizedProduct.wholesalePrice))
                }
            }
            batch.commit().awaitOrQueueOffline(
                if (isCreate) OperationType.CREATE else OperationType.UPDATE,
                path
            )
            latestCostsByDocId[docId] = normalizedProduct.wholesalePrice.coerceAtLeast(0.0)
            docId.toLongOrNull()?.let { latestCostsByNumericId[it] = normalizedProduct.wholesalePrice.coerceAtLeast(0.0) }
            if (removeExistingPhoto && pickedPhotoUri == null) {
                imageStorage.deleteProductImage(shopId, docId)
            }
            if (!previousImagePath.isNullOrBlank()) {
                imageStorage.deleteLocalImageIfOwned(previousImagePath)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(
                e,
                if (isCreate) OperationType.CREATE else OperationType.UPDATE,
                path
            )
            Result.failure(e)
        }
    }

    /**
     * Cashier adds a product directly into the unified shops/{shopId}/products collection
     * WITHOUT wholesalePrice and WITHOUT touching product_costs.
     * Compresses & uploads optional photo to Firebase Storage at shops/{shopId}/products/{docId}.jpg
     * and saves HTTPS download URL in `imageUrl` so Manager & Cashier both see it immediately.
     */
    override suspend fun addProductByCashier(
        product: ProductEntity,
        addedByName: String,
        pickedPhotoUri: Uri?
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanName = product.name.trim()
        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("يرجى إدخال اسم المنتج"))
        }
        val cleanCategory = product.category.trim().take(60)
        if (cleanCategory.isEmpty()) {
            return Result.failure(IllegalArgumentException("يرجى اختيار القسم"))
        }
        if (product.retailPrice <= 0.0) {
            return Result.failure(IllegalArgumentException("سعر البيع بالحبة يجب أن يكون أكبر من صفر"))
        }
        val unifiedWholesale = maxOf(product.wholesalePrice, product.wholesaleSalePrice).coerceAtLeast(0.0)
        if (unifiedWholesale < 0.0) {
            return Result.failure(IllegalArgumentException("سعر الجملة للحبة يجب أن يكون 0 أو أكثر"))
        }
        if (product.stockQuantity < 0) {
            return Result.failure(IllegalArgumentException("الكمية غير صالحة"))
        }
        val docId = generateNumericId().toString()
        val path = "shops/$shopId/products/$docId"
        return try {
            checkDuplicateBarcode(product.barcode, excludeDocId = null)

            val resolvedBase64: String?
            val resolvedCloudImageUrl: String?
            if (pickedPhotoUri != null) {
                val encoded = imageStorage.uploadProductImage(
                    shopId = shopId,
                    productId = docId,
                    sourceUri = pickedPhotoUri
                ).getOrElse { err ->
                    return Result.failure(err)
                }
                if (ProductEntity.isCloudImageUrl(encoded)) {
                    resolvedBase64 = null
                    resolvedCloudImageUrl = encoded
                } else {
                    val cleanedBase64 = ProductEntity.stripBase64DataPrefix(encoded)
                    if (!ProductEntity.isValidBase64Image(cleanedBase64) ||
                        ProductEntity.decodeBase64ImageBytes(cleanedBase64) == null
                    ) {
                        return Result.failure(
                            IllegalStateException("صورة المنتج المضغوطة Base64 غير صالحة للحفظ (length=${cleanedBase64.length})")
                        )
                    }
                    resolvedBase64 = cleanedBase64
                    resolvedCloudImageUrl = null
                    Log.i(
                        "FirestoreStoreRepo",
                        "Prepared imageBase64 for addProductByCashier docId=$docId length=${cleanedBase64.length} chars"
                    )
                }
            } else {
                resolvedBase64 = product.resolvedImageBase64
                resolvedCloudImageUrl = if (resolvedBase64 != null) null else product.resolvedImageUrl
            }

            val cashierProduct = product.copy(
                id = 0L,
                name = cleanName,
                category = cleanCategory,
                wholesalePrice = unifiedWholesale,
                wholesaleSalePrice = unifiedWholesale,
                barcode = product.barcode.trim(),
                imagePath = null,
                imageUrl = resolvedCloudImageUrl,
                imageBase64 = resolvedBase64,
                unit = product.unit.trim().take(30).ifBlank { "حبة" },
                description = product.description.trim().take(200),
                addedBy = uid,
                addedByName = addedByName.trim().take(120).ifBlank { "الكاشير" }
            )
            col("products").document(docId)
                .set(
                    productCreateMap(
                        product = cashierProduct,
                        addedBy = uid,
                        addedByName = cashierProduct.addedByName
                    )
                )
                .awaitOrQueueOffline(OperationType.CREATE, path)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Manager-only stock adjustment. Atomically updates stockQuantity on the product
     * and writes an immutable audit log entry in shops/{shopId}/stock_adjustments.
     */
    override suspend fun adjustProductStock(
        productId: Long,
        newStockQuantity: Int,
        adjustedByName: String,
        reason: String
    ): Result<Unit> {
        if (newStockQuantity < 0) {
            return Result.failure(IllegalArgumentException("الكمية يجب أن تكون 0 أو أكثر"))
        }
        val uid = try {
            if (userRole != UserRole.MANAGER) {
                throw SecurityException("تعديل الكمية من صلاحيات الإدارة، يرجى مراجعة المدير")
            }
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docId = resolveProductDocId(productId)
        val path = "shops/$shopId/products/$docId"
        return try {
            val productRef = col("products").document(docId)
            val snap = productRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("الصنف غير موجود"))
            }
            val previousQuantity = snap.getLong("stockQuantity")?.toInt()
                ?: snap.getDouble("stockQuantity")?.toInt()
                ?: 0
            if (previousQuantity == newStockQuantity) {
                return Result.success(Unit)
            }
            val productName = snap.getString("name").orEmpty().ifBlank { "منتج" }
            val adjId = generateNumericId().toString()
            val batch = db.batch()
            batch.update(
                productRef,
                mapOf(
                    "stockQuantity" to newStockQuantity,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                col("stock_adjustments").document(adjId),
                stockAdjustmentCreateMap(
                    productId = productId,
                    productDocId = docId,
                    productName = productName,
                    previousQuantity = previousQuantity,
                    newQuantity = newStockQuantity,
                    adjustedByUid = uid,
                    adjustedByName = adjustedByName.ifBlank { "المدير" },
                    reason = reason.ifBlank { "تعديل سريع للكمية" },
                    createdAtMillis = System.currentTimeMillis()
                )
            )
            batch.commit().awaitOrQueueOffline(OperationType.UPDATE, path)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Direct stock editing is strictly forbidden for Cashier accounts (even on products they added).
     * Manager calls delegate to adjustProductStock so every adjustment is recorded in the audit log.
     */
    override suspend fun updateCashierOwnProductStock(
        productId: Long,
        newStockQuantity: Int
    ): Result<Unit> {
        if (userRole != UserRole.MANAGER) {
            return Result.failure(SecurityException("تعديل الكمية من صلاحيات الإدارة، يرجى مراجعة المدير"))
        }
        return adjustProductStock(
            productId = productId,
            newStockQuantity = newStockQuantity,
            adjustedByName = "المدير",
            reason = "تعديل سريع للكمية"
        )
    }

    override suspend fun deleteProduct(product: ProductEntity): Result<Unit> {
        try {
            requireManager("حذف الأصناف")
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isOnlineProvider()) {
            return Result.failure(
                IllegalStateException("لا يوجد اتصال بالإنترنت — تعذر حذف المنتج من السحابة، لم يتم حذفه من الجهاز")
            )
        }
        val initialDocId = resolveProductDocId(product.id)
        val initialPath = "shops/$shopId/products/$initialDocId"
        return try {
            val targetDocId = resolveExistingProductDocIdOnServer(product, initialDocId)
                ?: return Result.failure(
                    IllegalStateException(
                        "تعذر العثور على المنتج \"${product.name}\" في السحابة (معرّف غير متطابق أو محذوف مسبقاً)"
                    )
                )
            val resolvedPath = "shops/$shopId/products/$targetDocId"
            val batch = db.batch()
            batch.delete(col("products").document(targetDocId))
            batch.delete(col("product_costs").document(targetDocId))
            batch.commit().await()
            productDocIds.remove(product.id)
            productDocIds.entries.removeAll { it.value == targetDocId }
            latestCostsByDocId.remove(targetDocId)
            latestCostsByNumericId.remove(product.id)
            imageStorage.deleteProductImage(shopId, targetDocId)
            imageStorage.deleteLocalImageIfOwned(product.imagePath)
            Log.i("FirestoreStoreRepo", "Deleted product docId=$targetDocId name=${product.name} path=$resolvedPath")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, initialPath)
            Result.failure(
                IllegalStateException(
                    "فشل حذف المنتج من السحابة: ${e.localizedMessage ?: "خطأ غير معروف"}",
                    e
                )
            )
        }
    }

    override suspend fun restoreDeletedProduct(product: ProductEntity): Result<Unit> {
        try {
            requireManager("استرجاع الأصناف")
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docId = generateNumericId().toString()
        val path = "shops/$shopId/products/$docId"
        return try {
            val normalizedCategory = product.category.trim().take(60).ifBlank { "STATIONERY" }
            val unifiedWholesale = maxOf(product.wholesalePrice, product.wholesaleSalePrice).coerceAtLeast(0.0)
            val safeProduct = product.copy(
                id = 0L,
                category = normalizedCategory,
                wholesalePrice = unifiedWholesale,
                wholesaleSalePrice = unifiedWholesale,
                imagePath = null,
                imageUrl = product.resolvedImageUrl,
                imageBase64 = product.resolvedImageBase64
            )
            val payload = productCreateMap(safeProduct).toMutableMap().apply {
                this["wholesalePrice"] = unifiedWholesale
            }
            val batch = db.batch()
            batch.set(col("products").document(docId), payload)
            batch.set(col("product_costs").document(docId), productCostCreateMap(unifiedWholesale))
            if (isOnlineProvider()) {
                batch.commit().await()
            } else {
                batch.commit().awaitOrQueueOffline(OperationType.CREATE, path)
            }
            latestCostsByDocId[docId] = unifiedWholesale
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private suspend fun resolveExistingProductDocIdOnServer(
        product: ProductEntity,
        cachedDocId: String
    ): String? {
        val candidates = linkedSetOf<String>()
        if (cachedDocId.isNotBlank() && cachedDocId != "0") candidates.add(cachedDocId)
        val numericCandidate = product.id.toString()
        if (product.id > 0L && numericCandidate != cachedDocId) candidates.add(numericCandidate)

        for (candidate in candidates) {
            val exists = runCatching {
                getDocCacheFirst(col("products").document(candidate)).exists()
            }.getOrDefault(false)
            if (exists) return candidate
        }

        // Fallback scan for legacy docs with non-numeric/mismatched docIds (cache-first to save reads)
        val allDocs = runCatching { getQueryCacheFirst(col("products")).documents }
            .getOrElse { emptyList() }
        val targetBarcode = product.barcode.trim().lowercase(Locale.ROOT)
        val targetName = product.name.trim().lowercase(Locale.ROOT)

        if (targetBarcode.isNotEmpty()) {
            allDocs.firstOrNull { doc ->
                doc.getString("barcode").orEmpty().trim().lowercase(Locale.ROOT) == targetBarcode
            }?.let { return it.id }
        }
        if (targetName.isNotEmpty()) {
            allDocs.firstOrNull { doc ->
                val docName = sequenceOf(
                    doc.getString("name"),
                    doc.getString("productName"),
                    doc.getString("title")
                ).mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }.firstOrNull().orEmpty()
                docName.lowercase(Locale.ROOT) == targetName
            }?.let { return it.id }
        }
        return null
    }

    // -------------------------------------------------------------------------
    // Sales & POS Invoices (Manager & Cashier)
    // -------------------------------------------------------------------------
    override suspend fun sellProduct(
        productId: Long,
        quantitySold: Int,
        debtCustomerName: String?,
        debtDueDateMillis: Long?,
        cashierName: String,
        debtCustomerPhone: String,
        cashPaidNow: Double
    ): Result<SaleResult> {
        if (quantitySold <= 0) {
            return Result.failure(IllegalArgumentException("الكمية المباعة يجب أن تكون 1 على الأقل"))
        }
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val trimmedCustomer = debtCustomerName?.trim().orEmpty()
        val trimmedPhone = debtCustomerPhone.trim().take(40)
        val addDebt = trimmedCustomer.isNotEmpty()
        val docId = resolveProductDocId(productId)
        val path = "shops/$shopId/products/$docId"
        return try {
            val productRef = col("products").document(docId)
            val wholesaleCost = latestCostsByDocId[docId] ?: runCatching {
                getDocCacheFirst(col("product_costs").document(docId)).toProductCostValue()
            }.getOrNull()
            val current = getDocCacheFirst(productRef).toProductEntity(wholesalePriceOverride = wholesaleCost)
                ?: throw IllegalStateException("الصنف غير موجود")
            if (current.stockQuantity < quantitySold) {
                throw IllegalStateException("الكمية المتوفرة في المخزون غير كافية (${current.stockQuantity})")
            }

            val now = System.currentTimeMillis()
            val remaining = current.stockQuantity - quantitySold
            val totalAmount = current.retailPrice * quantitySold
            val saleProfit = current.unitProfit * quantitySold

            val resolvedCashAmount: Double
            val resolvedDebtAmount: Double
            val paymentMethod: String
            if (addDebt) {
                val safeCashPaid = cashPaidNow.coerceAtLeast(0.0)
                if (safeCashPaid >= totalAmount - 0.001) {
                    throw IllegalArgumentException("المبلغ المدفوع كاش يغطي كامل السعر؛ اختر الدفع كاش بدلاً من الدين")
                }
                resolvedCashAmount = safeCashPaid
                resolvedDebtAmount = (totalAmount - safeCashPaid).coerceAtLeast(0.0)
                paymentMethod = SaleEntity.PAYMENT_DEBT
            } else {
                resolvedCashAmount = totalAmount
                resolvedDebtAmount = 0.0
                paymentMethod = SaleEntity.PAYMENT_CASH
            }

            val batch = db.batch()
            val saleDocId = generateNumericId().toString()
            batch.update(
                productRef,
                mapOf(
                    "stockQuantity" to remaining,
                    "lastSaleId" to saleDocId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                col("sales").document(saleDocId),
                saleCreateMap(
                    sale = SaleEntity(
                        productId = current.id,
                        productName = current.name,
                        quantitySold = quantitySold,
                        unitWholesalePrice = current.wholesalePrice,
                        unitRetailPrice = current.retailPrice,
                        totalAmount = totalAmount,
                        totalProfit = saleProfit,
                        cashierName = cashierName,
                        soldAt = now,
                        cashierUid = uid,
                        paymentMethod = paymentMethod,
                        cashAmount = resolvedCashAmount,
                        debtAmount = resolvedDebtAmount,
                        customerName = if (addDebt) trimmedCustomer else "",
                        customerPhone = if (addDebt) trimmedPhone else "",
                        status = SaleEntity.STATUS_COMPLETED
                    ),
                    cashierUid = uid
                )
            )

            if (addDebt) {
                val debtDocId = generateNumericId().toString()
                val itemsSummary = "${current.name} (×$quantitySold)"
                val notesText = if (resolvedCashAmount > 0.0) {
                    "مبيعات دين جزئي: $itemsSummary • مدفوع كاش $resolvedCashAmount"
                } else {
                    "مبيعات دين: $itemsSummary"
                }
                batch.set(
                    col("debts").document(debtDocId),
                    debtCreateMap(
                        DebtEntity(
                            customerName = trimmedCustomer,
                            customerPhone = trimmedPhone,
                            amount = resolvedDebtAmount,
                            dueDateMillis = debtDueDateMillis ?: (now + 7L * 24L * 60L * 60L * 1000L),
                            notes = notesText,
                            isPaid = false,
                            createdAt = now,
                            soldByCashierUid = uid,
                            soldByCashierName = cashierName,
                            itemsSummary = itemsSummary,
                            initialCashPaid = resolvedCashAmount,
                            originalTotal = totalAmount
                        )
                    )
                )
            }

            batch.commit().awaitOrQueueOffline(OperationType.WRITE, path)
            Result.success(
                SaleResult(
                    productName = current.name,
                    quantitySold = quantitySold,
                    totalAmount = totalAmount,
                    saleProfit = saleProfit,
                    remainingStock = remaining,
                    addedAsDebt = addDebt
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun recordInvoice(
        items: List<InvoiceCartRequestItem>,
        discount: Double,
        customerName: String,
        recordAsDebt: Boolean,
        debtDueDateMillis: Long?,
        notes: String,
        cashierName: String,
        customerPhone: String,
        cashPaidNow: Double
    ): Result<InvoiceResult> {
        if (items.isEmpty()) {
            return Result.failure(IllegalArgumentException("السلة فارغة، أضف صنفاً واحداً على الأقل"))
        }
        if (discount < 0.0) {
            return Result.failure(IllegalArgumentException("قيمة الخصم غير صالحة"))
        }
        val trimmedCustomer = customerName.trim()
        if (recordAsDebt && trimmedCustomer.isEmpty()) {
            return Result.failure(IllegalArgumentException("يرجى إدخال اسم الزبون لتسجيل الفاتورة الآجلة"))
        }
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "shops/$shopId/invoices"
        return try {
            val now = System.currentTimeMillis()
            val batch = db.batch()
            data class ResolvedSaleEntry(
                val invoiceItem: InvoiceItemEntity,
                val baseUnitsSold: Int,
                val baseUnitWholesale: Double,
                val saleDocId: String
            )
            val resolvedEntries = mutableListOf<ResolvedSaleEntry>()
            var subtotal = 0.0
            var grossProfit = 0.0
            var totalUnits = 0

            for (requestItem in items) {
                if (requestItem.quantity <= 0) {
                    throw IllegalArgumentException("الكمية يجب أن تكون 1 على الأقل")
                }
                val productDocId = resolveProductDocId(requestItem.productId)
                val productRef = col("products").document(productDocId)
                val wholesaleCost = latestCostsByDocId[productDocId] ?: runCatching {
                    col("product_costs").document(productDocId).get().await().toProductCostValue()
                }.getOrNull()
                val product = productRef.get().await().toProductEntity(wholesalePriceOverride = wholesaleCost)
                    ?: throw IllegalStateException("أحد الأصناف لم يعد موجوداً في المخزون")
                val isPackSale = requestItem.isPack && product.packSize > 1
                val unitsPerStep = if (isPackSale) product.packSize else 1
                val totalBaseUnits = requestItem.quantity * unitsPerStep

                if (product.stockQuantity < totalBaseUnits) {
                    throw IllegalStateException(
                        "الكمية المتوفرة من \"${product.name}\" هي ${product.stockQuantity} فقط"
                    )
                }
                // Generate saleDocId BEFORE product update so Firestore rules verify atomic sale creation
                val saleDocId = generateNumericId().toString()
                batch.update(
                    productRef,
                    mapOf(
                        "stockQuantity" to (product.stockQuantity - totalBaseUnits),
                        "lastSaleId" to saleDocId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val useWholesalePrice = !isPackSale &&
                    requestItem.priceType.equals(SaleEntity.PRICE_TYPE_WHOLESALE, ignoreCase = true) &&
                    product.hasWholesaleSalePrice
                val resolvedPriceType = if (useWholesalePrice) {
                    SaleEntity.PRICE_TYPE_WHOLESALE
                } else {
                    SaleEntity.PRICE_TYPE_RETAIL
                }
                val unitSellingPrice = when {
                    isPackSale -> product.effectivePackPrice
                    useWholesalePrice -> product.wholesaleSalePrice
                    else -> product.retailPrice
                }
                val lineTotal = unitSellingPrice * requestItem.quantity
                val lineCost = product.wholesalePrice * totalBaseUnits
                val lineProfit = lineTotal - lineCost
                val lineDisplayName = if (isPackSale) {
                    "${product.name} (باكت ×${product.packSize})"
                } else {
                    product.name
                }

                subtotal += lineTotal
                grossProfit += lineProfit
                totalUnits += totalBaseUnits

                resolvedEntries += ResolvedSaleEntry(
                    invoiceItem = InvoiceItemEntity(
                        invoiceId = 0L,
                        productId = product.id,
                        productName = lineDisplayName,
                        quantity = requestItem.quantity,
                        unitWholesalePrice = 0.0, // Kept 0 in customer-facing invoice items
                        unitRetailPrice = unitSellingPrice,
                        lineTotal = lineTotal,
                        lineProfit = 0.0, // Kept 0 in customer-facing invoice items
                        priceType = resolvedPriceType
                    ),
                    baseUnitsSold = totalBaseUnits,
                    baseUnitWholesale = product.wholesalePrice,
                    saleDocId = saleDocId
                )
            }

            if (discount > subtotal) {
                throw IllegalArgumentException("الخصم لا يمكن أن يتجاوز المجموع الفرعي للسلة")
            }

            val netTotal = (subtotal - discount).coerceAtLeast(0.0)
            val netProfit = grossProfit - discount
            val trimmedPhone = customerPhone.trim().take(40)
            val invoiceCashPaid: Double
            val invoiceDebtAmount: Double
            if (recordAsDebt) {
                val safeCashPaid = cashPaidNow.coerceAtLeast(0.0)
                if (safeCashPaid >= netTotal - 0.001) {
                    throw IllegalArgumentException("المبلغ المدفوع كاش يغطي كامل الفاتورة؛ اختر الدفع كاش بدلاً من الدين")
                }
                invoiceCashPaid = safeCashPaid
                invoiceDebtAmount = (netTotal - safeCashPaid).coerceAtLeast(0.0)
            } else {
                invoiceCashPaid = netTotal
                invoiceDebtAmount = 0.0
            }

            val invoiceNumber = generateInvoiceNumber(now)
            val invoiceId = generateNumericId()
            val linkedItems = resolvedEntries.map { it.invoiceItem.copy(invoiceId = invoiceId) }

            val invoiceEntity = InvoiceEntity(
                id = invoiceId,
                invoiceNumber = invoiceNumber,
                customerName = trimmedCustomer,
                paymentMethod = if (recordAsDebt) SaleEntity.PAYMENT_DEBT else SaleEntity.PAYMENT_CASH,
                subtotal = subtotal,
                discount = discount,
                totalAmount = netTotal,
                totalProfit = 0.0,
                itemCount = totalUnits,
                cashierName = cashierName,
                notes = notes.trim(),
                createdAt = now,
                customerPhone = if (recordAsDebt) trimmedPhone else "",
                cashPaidAmount = invoiceCashPaid,
                debtAmount = invoiceDebtAmount
            )

            batch.set(
                col("invoices").document(invoiceId.toString()),
                invoiceCreateMap(invoiceEntity, linkedItems, cashierUid = uid)
            )

            val discountRatio = if (subtotal > 0.0) discount / subtotal else 0.0
            val cashRatio = if (recordAsDebt && netTotal > 0.0) (invoiceCashPaid / netTotal).coerceIn(0.0, 1.0) else 1.0
            for (entry in resolvedEntries) {
                val line = entry.invoiceItem
                val lineDiscount = line.lineTotal * discountRatio
                val netLineTotal = (line.lineTotal - lineDiscount).coerceAtLeast(0.0)
                val lineCashAmount = if (recordAsDebt) (netLineTotal * cashRatio).coerceIn(0.0, netLineTotal) else netLineTotal
                val lineDebtAmount = if (recordAsDebt) (netLineTotal - lineCashAmount).coerceAtLeast(0.0) else 0.0
                val effectiveBaseUnitRetail = if (entry.baseUnitsSold > 0) {
                    netLineTotal / entry.baseUnitsSold
                } else {
                    line.unitRetailPrice
                }
                batch.set(
                    col("sales").document(entry.saleDocId),
                    saleCreateMap(
                        sale = SaleEntity(
                            productId = line.productId,
                            productName = line.productName,
                            quantitySold = entry.baseUnitsSold,
                            unitWholesalePrice = entry.baseUnitWholesale,
                            unitRetailPrice = effectiveBaseUnitRetail,
                            totalAmount = netLineTotal,
                            totalProfit = (netLineTotal - (entry.baseUnitWholesale * entry.baseUnitsSold)),
                            cashierName = cashierName,
                            soldAt = now,
                            priceType = line.priceType,
                            cashierUid = uid,
                            paymentMethod = if (recordAsDebt) SaleEntity.PAYMENT_DEBT else SaleEntity.PAYMENT_CASH,
                            cashAmount = lineCashAmount,
                            debtAmount = lineDebtAmount,
                            customerName = if (recordAsDebt) trimmedCustomer else "",
                            customerPhone = if (recordAsDebt) trimmedPhone else "",
                            status = SaleEntity.STATUS_COMPLETED
                        ),
                        cashierUid = uid
                    )
                )
            }

            if (recordAsDebt) {
                val debtId = generateNumericId()
                val itemsSummary = linkedItems.joinToString("، ") { "${it.productName} (×${it.quantity})" }.take(500)
                val notesSuffix = if (invoiceCashPaid > 0.0) " • مدفوع كاش $invoiceCashPaid" else ""
                batch.set(
                    col("debts").document(debtId.toString()),
                    debtCreateMap(
                        DebtEntity(
                            customerName = trimmedCustomer,
                            customerPhone = trimmedPhone,
                            amount = invoiceDebtAmount,
                            dueDateMillis = debtDueDateMillis ?: (now + 7L * 24L * 60L * 60L * 1000L),
                            notes = "فاتورة دين #$invoiceNumber ($totalUnits قطعة)$notesSuffix",
                            isPaid = false,
                            createdAt = now,
                            soldByCashierUid = uid,
                            soldByCashierName = cashierName,
                            itemsSummary = itemsSummary,
                            initialCashPaid = invoiceCashPaid,
                            originalTotal = netTotal
                        )
                    )
                )
            }

            batch.commit().awaitOrQueueOffline(OperationType.WRITE, "$path/$invoiceId")
            Result.success(
                InvoiceResult(
                    invoiceId = invoiceId,
                    invoiceNumber = invoiceNumber,
                    totalAmount = netTotal,
                    totalProfit = netProfit,
                    itemCount = totalUnits,
                    addedAsDebt = recordAsDebt
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteInvoice(invoiceId: Long): Result<Unit> {
        try {
            requireManager("حذف الفواتير")
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "shops/$shopId/invoices/$invoiceId"
        return try {
            col("invoices").document(invoiceId.toString())
                .delete()
                .awaitOrQueueOffline(OperationType.DELETE, path)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Cash Handovers (Cashier Submits Pending -> Manager Confirms/Rejects)
    // -------------------------------------------------------------------------
    override suspend fun submitCashHandover(
        amount: Double,
        notes: String,
        cashierName: String
    ): Result<Unit> {
        if (amount <= 0.0) {
            return Result.failure(IllegalArgumentException("يرجى إدخال مبلغ تسليم أكبر من صفر"))
        }
        if (userRole != UserRole.CASHIER) {
            return Result.failure(SecurityException("تسليم النقدية متاح لحساب الكاشير فقط"))
        }
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docId = generateNumericId().toString()
        val path = "shops/$shopId/cash_handovers/$docId"
        return try {
            // Re-verify remaining cash balance using cache-first queries to protect read quota
            val myInvoices = getQueryCacheFirst(col("invoices").whereEqualTo("cashierUid", uid))
                .documents.mapNotNull { it.toInvoiceWithItems() }
            val myCashSales = myInvoices.sumOf { it.invoice.effectiveCashAmount }

            val allDebtPaymentsSnap = getQueryCacheFirst(col("debt_payments"))
                .documents.mapNotNull { it.toDebtPaymentEntity() }
            val myCollectedDebtCash = CashierStatementCalculator.allCashDebtRepaymentsCollectedByCashier(
                debtPayments = allDebtPaymentsSnap,
                cashierUid = uid,
                cashierName = cashierName
            )

            val myHandovers = getQueryCacheFirst(col("cash_handovers").whereEqualTo("cashierUid", uid))
                .documents.mapNotNull { it.toCashHandover() }
            val confirmedTotal = myHandovers
                .filter { it.status == CashHandoverStatus.CONFIRMED }
                .sumOf { it.amount }
            val pendingTotal = myHandovers
                .filter { it.status == CashHandoverStatus.PENDING }
                .sumOf { it.amount }

            val remainingCash = (myCashSales + myCollectedDebtCash - confirmedTotal).coerceAtLeast(0.0)
            val availableToSubmit = (remainingCash - pendingTotal).coerceAtLeast(0.0)
            if (amount > remainingCash + 0.001) {
                return Result.failure(
                    IllegalArgumentException("ممنوع تسليم مبلغ أكبر من المتبقي عندك حالياً")
                )
            }
            if (amount > availableToSubmit + 0.001) {
                return Result.failure(
                    IllegalArgumentException("لديك طلب تسليم معلق حالياً؛ لا يمكن تجاوز المتبقي المتاح للتسليم")
                )
            }

            val now = System.currentTimeMillis()
            col("cash_handovers").document(docId)
                .set(
                    cashHandoverCreateMap(
                        cashierUid = uid,
                        cashierName = cashierName,
                        amount = amount,
                        notes = notes,
                        createdAtMillis = now
                    )
                )
                .awaitOrQueueOffline(OperationType.CREATE, path)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun confirmCashHandover(
        handoverId: String,
        managerName: String
    ): Result<Unit> {
        val uid = try {
            requireManager("تأكيد استلام النقدية")
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "shops/$shopId/cash_handovers/$handoverId"
        return try {
            val ref = col("cash_handovers").document(handoverId)
            val current = getDocCacheFirst(ref).toCashHandover()
                ?: return Result.failure(IllegalStateException("طلب التسليم غير موجود"))
            if (current.status != CashHandoverStatus.PENDING) {
                return Result.failure(IllegalStateException("لا يمكن تعديل عملية تسليم بعد تأكيدها أو رفضها"))
            }
            ref.update(
                cashHandoverReviewUpdateMap(
                    status = CashHandoverStatus.CONFIRMED,
                    managerUid = uid,
                    managerName = managerName,
                    rejectionReason = "",
                    reviewedAtMillis = System.currentTimeMillis()
                )
            ).awaitOrQueueOffline(OperationType.UPDATE, path)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun rejectCashHandover(
        handoverId: String,
        managerName: String,
        reason: String
    ): Result<Unit> {
        val uid = try {
            requireManager("رفض طلب تسليم النقدية")
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanReason = reason.trim()
        if (cleanReason.isEmpty()) {
            return Result.failure(IllegalArgumentException("يرجى كتابة سبب الرفض"))
        }
        val path = "shops/$shopId/cash_handovers/$handoverId"
        return try {
            val ref = col("cash_handovers").document(handoverId)
            val current = getDocCacheFirst(ref).toCashHandover()
                ?: return Result.failure(IllegalStateException("طلب التسليم غير موجود"))
            if (current.status != CashHandoverStatus.PENDING) {
                return Result.failure(IllegalStateException("لا يمكن تعديل عملية تسليم بعد تأكيدها أو رفضها"))
            }
            ref.update(
                cashHandoverReviewUpdateMap(
                    status = CashHandoverStatus.REJECTED,
                    managerUid = uid,
                    managerName = managerName,
                    rejectionReason = cleanReason,
                    reviewedAtMillis = System.currentTimeMillis()
                )
            ).awaitOrQueueOffline(OperationType.UPDATE, path)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Immutable Closed Cashier Statements (Shift Close & Handover Lock)
    // -------------------------------------------------------------------------
    override suspend fun closeCashierStatement(
        statement: ClosedCashierStatement
    ): Result<ClosedCashierStatement> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val effectiveCashierUid = if (userRole == UserRole.CASHIER) {
            uid
        } else {
            statement.cashierUid.trim().ifBlank { uid }
        }
        val docId = generateNumericId().toString()
        val path = "shops/$shopId/closed_cashier_statements/$docId"
        val lockedStatement = statement.copy(
            id = docId,
            cashierUid = effectiveCashierUid,
            closedByUid = uid,
            closedAtMillis = System.currentTimeMillis()
        )
        return try {
            col("closed_cashier_statements").document(docId)
                .set(closedCashierStatementCreateMap(lockedStatement))
                .awaitOrQueueOffline(OperationType.CREATE, path)
            Result.success(lockedStatement)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Customer Debts & Payments
    // -------------------------------------------------------------------------
    override suspend fun saveDebt(debt: DebtEntity): Result<Unit> {
        try {
            requireUserId()
            if (debt.id != 0L && userRole != UserRole.MANAGER) {
                throw SecurityException("تعديل بيانات الدين متاح للمدير فقط")
            }
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleaned = debt.copy(
            customerName = debt.customerName.trim(),
            notes = debt.notes.trim(),
            isPaid = debt.isPaid || (debt.paidAmount >= debt.amount - 0.01 && debt.amount > 0.0)
        )
        val isCreate = cleaned.id == 0L
        val docId = if (isCreate) generateNumericId().toString() else cleaned.id.toString()
        val path = "shops/$shopId/debts/$docId"
        return try {
            val docRef = col("debts").document(docId)
            val task = if (isCreate) {
                docRef.set(debtCreateMap(cleaned))
            } else {
                docRef.update(debtUpdateMap(cleaned))
            }
            task.awaitOrQueueOffline(if (isCreate) OperationType.CREATE else OperationType.UPDATE, path)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(
                e,
                if (isCreate) OperationType.CREATE else OperationType.UPDATE,
                path
            )
            Result.failure(e)
        }
    }

    override suspend fun recordDebtPayment(
        debtId: Long,
        amountPaid: Double,
        method: DebtPaymentMethod,
        referenceNumber: String,
        notes: String,
        receivedByName: String
    ): Result<DebtPaymentResult> {
        if (amountPaid <= 0.0) {
            return Result.failure(IllegalArgumentException("مبلغ السداد يجب أن يكون أكبر من 0"))
        }
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "shops/$shopId/debts/$debtId"
        return try {
            val debtRef = col("debts").document(debtId.toString())
            val current = getDocCacheFirst(debtRef).toDebtEntity()
                ?: throw IllegalStateException("سجل الدين غير موجود")
            val remaining = current.remainingAmount
            if (remaining <= 0.0 || current.isPaid) {
                throw IllegalStateException("هذا الدين مسدد بالكامل بالفعل")
            }
            if (amountPaid > remaining + 0.01) {
                throw IllegalArgumentException("مبلغ السداد يتجاوز المتبقي ($remaining)")
            }

            val now = System.currentTimeMillis()
            val effectivePayment = amountPaid.coerceAtMost(remaining)
            val newPaidAmount = (current.paidAmount + effectivePayment).coerceAtMost(current.amount)
            val fullyPaid = newPaidAmount >= current.amount - 0.01
            val finalPaidAmount = if (fullyPaid) current.amount else newPaidAmount
            val safeReceiverName = receivedByName.trim().ifBlank {
                if (userRole == UserRole.MANAGER) "المدير" else "الكاشير"
            }

            val batch = db.batch()
            val paymentId = generateNumericId()
            batch.set(
                col("debt_payments").document(paymentId.toString()),
                debtPaymentCreateMap(
                    DebtPaymentEntity(
                        debtId = current.id,
                        customerName = current.customerName,
                        amountPaid = effectivePayment,
                        paymentMethod = method.storageKey,
                        referenceNumber = referenceNumber.trim(),
                        notes = notes.trim(),
                        paidAt = now,
                        receivedByUid = uid,
                        receivedByName = safeReceiverName
                    )
                )
            )
            // Uses payment-progress-only patch so BOTH Manager and Cashier satisfy strict Firestore rules
            batch.update(
                debtRef,
                debtPaymentProgressUpdateMap(
                    paidAmount = finalPaidAmount,
                    isPaid = fullyPaid,
                    lastPaymentMethod = method.storageKey,
                    lastPaidAt = now
                )
            )
            batch.commit().awaitOrQueueOffline(OperationType.WRITE, path)

            Result.success(
                DebtPaymentResult(
                    customerName = current.customerName,
                    amountPaid = effectivePayment,
                    remainingAfterPayment = (current.amount - finalPaidAmount).coerceAtLeast(0.0),
                    method = method,
                    isFullyPaid = fullyPaid
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteDebtPayment(paymentId: Long): Result<Unit> {
        try {
            requireManager("حذف دفعات السداد")
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "shops/$shopId/debt_payments/$paymentId"
        return try {
            val paymentRef = col("debt_payments").document(paymentId.toString())
            val payment = getDocCacheFirst(paymentRef).toDebtPaymentEntity() ?: return Result.success(Unit)
            val debtRef = col("debts").document(payment.debtId.toString())
            val debt = getDocCacheFirst(debtRef).toDebtEntity()

            val remainingPayments = getQueryCacheFirst(
                col("debt_payments").whereEqualTo("debtId", payment.debtId)
            )
                .documents
                .mapNotNull { it.toDebtPaymentEntity() }
                .filter { it.id != paymentId }
                .sortedByDescending { it.paidAt }

            val batch = db.batch()
            batch.delete(paymentRef)
            if (debt != null) {
                val newPaidAmount = remainingPayments.sumOf { it.amountPaid }.coerceAtMost(debt.amount)
                val latest = remainingPayments.firstOrNull()
                batch.update(
                    debtRef,
                    debtUpdateMap(
                        debt.copy(
                            paidAmount = newPaidAmount,
                            isPaid = newPaidAmount >= debt.amount - 0.01 && debt.amount > 0.0,
                            lastPaymentMethod = latest?.paymentMethod.orEmpty(),
                            lastPaidAt = latest?.paidAt
                        )
                    )
                )
            }
            batch.commit().awaitOrQueueOffline(OperationType.WRITE, path)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun setDebtPaid(debtId: Long, isPaid: Boolean): Result<Unit> {
        try {
            requireUserId()
            if (!isPaid && userRole != UserRole.MANAGER) {
                throw SecurityException("إعادة فتح الدين وحذف السداد متاح للمدير فقط")
            }
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "shops/$shopId/debts/$debtId"
        return try {
            val debtRef = col("debts").document(debtId.toString())
            val current = getDocCacheFirst(debtRef).toDebtEntity() ?: return Result.success(Unit)
            val batch = db.batch()

            if (isPaid) {
                val activeUid = requireUserId()
                val remaining = current.remainingAmount
                val now = System.currentTimeMillis()
                if (remaining > 0.0) {
                    val paymentId = generateNumericId()
                    batch.set(
                        col("debt_payments").document(paymentId.toString()),
                        debtPaymentCreateMap(
                            DebtPaymentEntity(
                                debtId = current.id,
                                customerName = current.customerName,
                                amountPaid = remaining,
                                paymentMethod = DebtPaymentMethod.CASH.storageKey,
                                notes = "تسديد مباشر",
                                paidAt = now,
                                receivedByUid = activeUid,
                                receivedByName = if (userRole == UserRole.MANAGER) "المدير" else "الكاشير"
                            )
                        )
                    )
                }
                batch.update(
                    debtRef,
                    debtPaymentProgressUpdateMap(
                        paidAmount = current.amount,
                        isPaid = true,
                        lastPaymentMethod = current.lastPaymentMethod.ifBlank { DebtPaymentMethod.CASH.storageKey },
                        lastPaidAt = now
                    )
                )
            } else {
                val payments = getQueryCacheFirst(
                    col("debt_payments").whereEqualTo("debtId", current.id)
                )
                    .documents
                    .mapNotNull { it.toDebtPaymentEntity() }
                    .sortedByDescending { it.paidAt }

                val closingPayment = payments.firstOrNull()
                if (closingPayment != null) {
                    batch.delete(col("debt_payments").document(closingPayment.id.toString()))
                }
                val keptPayments = payments.drop(1)
                val keptPaidAmount = keptPayments.sumOf { it.amountPaid }
                    .coerceAtMost(current.amount)
                    .coerceAtLeast(0.0)
                val latestKept = keptPayments.firstOrNull()
                batch.update(
                    debtRef,
                    debtUpdateMap(
                        current.copy(
                            paidAmount = keptPaidAmount,
                            isPaid = false,
                            lastPaymentMethod = latestKept?.paymentMethod.orEmpty(),
                            lastPaidAt = latestKept?.paidAt
                        )
                    )
                )
            }

            batch.commit().awaitOrQueueOffline(OperationType.WRITE, path)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteDebt(debtId: Long): Result<Unit> {
        try {
            requireManager("حذف الديون")
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "shops/$shopId/debts/$debtId"
        return try {
            val childPayments = getQueryCacheFirst(
                col("debt_payments").whereEqualTo("debtId", debtId)
            ).documents
            deleteDocsInBatches(
                docs = childPayments,
                extraDeleteRef = col("debts").document(debtId.toString()),
                opPath = path
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Purchase Invoices Import (Manager-Only: Upsert + Auto Unique EAN-13 + History)
    // -------------------------------------------------------------------------
    override suspend fun importPurchaseInvoice(
        supplierName: String,
        invoiceDateMillis: Long,
        entryMode: PurchaseInvoiceEntryMode,
        declaredTotal: Double,
        totalMismatchConfirmed: Boolean,
        invoiceImageUri: Uri?,
        lines: List<PurchaseInvoiceLineDraft>,
        managerName: String
    ): Result<PurchaseInvoiceImportResult> {
        val managerUid = try {
            requireManager("إضافة من فاتورة")
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (lines.isEmpty()) {
            return Result.failure(IllegalArgumentException("أضف صنفًا واحدًا على الأقل من الفاتورة"))
        }

        val invoiceId = generateNumericId().toString()
        val invoicePath = "shops/$shopId/purchase_invoices/$invoiceId"
        return try {
            // Read from local Firestore cache first to avoid full-collection server read spikes.
            val cachedProductsSnap = runCatching { col("products").get(Source.CACHE).await() }
                .getOrNull()?.takeIf { !it.isEmpty }
            val existingSnap = cachedProductsSnap ?: try {
                col("products").get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                col("products").get(Source.CACHE).await()
            }
            val cachedCategoriesSnap = runCatching { col("categories").get(Source.CACHE).await() }
                .getOrNull()?.takeIf { !it.isEmpty }
            val categoriesList = (cachedCategoriesSnap ?: runCatching {
                col("categories").get().await()
            }.getOrNull())?.documents?.mapNotNull { it.toShopCategory() }.orEmpty()
            val usedBarcodes = existingSnap.documents
                .map { it.getString("barcode").orEmpty().trim() }
                .filter { it.isNotEmpty() }
                .toMutableSet()

            val cleanManagerName = managerName.trim().take(120).ifBlank { "المدير" }
            val now = System.currentTimeMillis()
            val savedLines = mutableListOf<PurchaseInvoiceSavedLine>()
            val pendingOps = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()
            val costUpdates = mutableListOf<Triple<String, Long, Double>>()

            var createdCount = 0
            var updatedCount = 0
            var totalUnitsAdded = 0

            lines.forEach { line ->
                val cleanName = line.name.trim().take(150)
                val cleanCategory = line.category.trim().take(60).ifBlank { "أخرى" }
                val addedUnits = line.stockUnitsToAdd.coerceAtLeast(1)
                val wholesaleUnitCost = line.wholesaleUnitCost.coerceAtLeast(0.0)
                val packSize = line.effectiveUnitsPerPack.coerceIn(1, 10000)
                val packPrice = line.originalPackPrice.coerceAtLeast(0.0)
                val unitLabel = line.purchaseUnit.shortLabel.take(30)

                // Every invoice line ALWAYS becomes its own independent product in inventory (never merged).
                val matchedExisting = false
                val newDocId = generateNumericId().toString()
                val newNumericId = newDocId.toLongOrNull() ?: 0L
                val candidateBarcode = line.barcode.trim()
                val assignedBarcode = if (candidateBarcode.isNotEmpty() && usedBarcodes.add(candidateBarcode)) {
                    candidateBarcode
                } else {
                    FormatUtils.generateUniqueBarcode(usedBarcodes).also { usedBarcodes.add(it) }
                }

                val resolvedNewCatId = ShopCategoryMatcher.resolveIdForSave(
                    explicitCategoryId = null,
                    rawCategoryName = cleanCategory,
                    shopCategories = categoriesList
                )
                val newProduct = ProductEntity(
                    id = newNumericId,
                    name = cleanName,
                    category = cleanCategory,
                    categoryId = resolvedNewCatId,
                    wholesalePrice = wholesaleUnitCost,
                    wholesaleSalePrice = wholesaleUnitCost,
                    retailPrice = line.retailPrice.coerceAtLeast(0.0),
                    stockQuantity = addedUnits,
                    barcode = assignedBarcode,
                    unit = "حبة",
                    isAvailableForSale = true,
                    createdAt = now,
                    addedBy = managerUid,
                    addedByName = cleanManagerName,
                    purchasePackSize = packSize,
                    purchasePackPrice = packPrice,
                    purchaseUnitLabel = unitLabel
                )
                productDocIds[newNumericId] = newDocId
                val prodRef = col("products").document(newDocId)
                val costRef = col("product_costs").document(newDocId)

                pendingOps.add { b ->
                    b.set(
                        prodRef,
                        productCreateMap(
                            product = newProduct,
                            addedBy = managerUid,
                            addedByName = cleanManagerName
                        )
                    )
                    b.set(costRef, productCostCreateMap(wholesaleUnitCost))
                }
                costUpdates.add(Triple(newDocId, newNumericId, wholesaleUnitCost))
                createdCount++

                totalUnitsAdded += addedUnits
                savedLines.add(
                    PurchaseInvoiceSavedLine(
                        name = cleanName,
                        quantity = line.quantity.coerceAtLeast(1),
                        purchaseUnit = line.purchaseUnit.storageKey,
                        purchaseUnitLabel = unitLabel,
                        unitsPerPack = packSize,
                        purchaseUnitPrice = line.purchaseUnitPrice.coerceAtLeast(0.0),
                        lineTotal = line.effectiveLineTotal.coerceAtLeast(0.0),
                        wholesaleUnitCost = wholesaleUnitCost,
                        retailPrice = line.retailPrice.coerceAtLeast(0.0),
                        category = cleanCategory,
                        addedUnits = addedUnits,
                        barcode = assignedBarcode,
                        matchedExisting = matchedExisting
                    )
                )
            }

            // Compress optional invoice image to Spark-plan-compatible Base64 (< 300 KB)
            val compressedInvoiceBase64: String? = if (invoiceImageUri != null) {
                imageStorage.uploadProductImage(
                    shopId = shopId,
                    productId = "purchase_invoice_$invoiceId",
                    sourceUri = invoiceImageUri
                ).getOrNull()?.takeIf { !ProductEntity.isCloudImageUrl(it) }
                    ?.let { ProductEntity.stripBase64DataPrefix(it) }
                    ?.takeIf { ProductEntity.isValidBase64Image(it) }
            } else {
                null
            }

            val computedTotal = savedLines.sumOf { it.lineTotal }
            val record = PurchaseInvoiceRecord(
                id = invoiceId,
                supplierName = supplierName.trim().take(120),
                invoiceDateMillis = invoiceDateMillis.coerceAtLeast(1L),
                entryMode = entryMode.storageKey,
                declaredTotal = declaredTotal.coerceAtLeast(0.0),
                computedTotal = computedTotal,
                totalMismatchConfirmed = totalMismatchConfirmed,
                imageBase64 = compressedInvoiceBase64,
                itemsCount = savedLines.size,
                totalUnitsAdded = totalUnitsAdded,
                items = savedLines,
                createdByUid = managerUid,
                createdByName = cleanManagerName,
                createdAtMillis = now
            )
            pendingOps.add { b ->
                b.set(
                    col("purchase_invoices").document(invoiceId),
                    purchaseInvoiceCreateMap(
                        record = record,
                        createdByUid = managerUid,
                        createdByName = cleanManagerName
                    )
                )
            }

            // Commit in safe chunks well under Firestore's 500-op batch cap
            pendingOps.chunked(120).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { op -> op(batch) }
                batch.commit().awaitOrQueueOffline(OperationType.CREATE, invoicePath)
            }
            costUpdates.forEach { (docId, numericId, cost) ->
                latestCostsByDocId[docId] = cost
                if (numericId > 0L) latestCostsByNumericId[numericId] = cost
            }

            Result.success(
                PurchaseInvoiceImportResult(
                    invoiceId = invoiceId,
                    createdCount = createdCount,
                    updatedCount = updatedCount,
                    totalUnitsAdded = totalUnitsAdded
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, invoicePath)
            Result.failure(e)
        }
    }

    override suspend fun deletePurchaseInvoice(invoiceId: String): Result<Unit> {
        try {
            requireManager("حذف فاتورة شراء")
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "shops/$shopId/purchase_invoices/$invoiceId"
        return try {
            col("purchase_invoices").document(invoiceId).delete()
                .awaitOrQueueOffline(OperationType.DELETE, path)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Manager-Only Inventory Reconciliation (Monthly / Annual Stocktaking)
    // -------------------------------------------------------------------------
    override suspend fun saveReconciliationDraft(
        periodType: ReconciliationPeriodType,
        year: Int,
        month: Int,
        items: List<ReconciliationLineItem>,
        managerName: String
    ): Result<InventoryReconciliationRecord> {
        val managerUid = try {
            requireManager("حفظ مسودة الجرد")
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val draftId = InventoryReconciliationCalculator.buildDraftDocId(periodType, year, month)
        val path = "shops/$shopId/inventory_reconciliations/$draftId"
        val now = System.currentTimeMillis()
        val cleanManager = managerName.trim().take(120).ifBlank { "المدير" }
        val summary = InventoryReconciliationCalculator.summarize(items)
        val record = InventoryReconciliationRecord(
            id = draftId,
            periodType = periodType.storageKey,
            year = year,
            month = if (periodType == ReconciliationPeriodType.ANNUAL) 0 else month,
            status = ReconciliationStatus.DRAFT.storageKey,
            summary = summary,
            items = items,
            createdByUid = managerUid,
            createdByName = cleanManager,
            updatedAtMillis = now
        )
        return try {
            col("inventory_reconciliations").document(draftId)
                .set(inventoryReconciliationWriteMap(record, managerUid, cleanManager, now))
                .awaitOrQueueOffline(OperationType.WRITE, path)
            Result.success(record)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteReconciliationDraft(draftId: String): Result<Unit> {
        try {
            requireManager("إلغاء مسودة الجرد")
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "shops/$shopId/inventory_reconciliations/$draftId"
        return try {
            col("inventory_reconciliations").document(draftId).delete()
                .awaitOrQueueOffline(OperationType.DELETE, path)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun approveReconciliation(
        periodType: ReconciliationPeriodType,
        year: Int,
        month: Int,
        items: List<ReconciliationLineItem>,
        managerName: String
    ): Result<InventoryReconciliationRecord> {
        val managerUid = try {
            requireManager("اعتماد الجرد")
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val countedItems = items.filter { it.isCounted }
        if (countedItems.isEmpty()) {
            return Result.failure(IllegalArgumentException("أدخل الكمية الفعلية لصنف واحد على الأقل قبل اعتماد الجرد"))
        }

        val approvedId = "rec_${generateNumericId()}"
        val draftId = InventoryReconciliationCalculator.buildDraftDocId(periodType, year, month)
        val path = "shops/$shopId/inventory_reconciliations/$approvedId"
        val now = System.currentTimeMillis()
        val cleanManager = managerName.trim().take(120).ifBlank { "المدير" }
        val reason = InventoryReconciliationCalculator.formatAdjustmentReason(periodType, year, month)

        return try {
            val summary = InventoryReconciliationCalculator.summarize(items)
            val approvedRecord = InventoryReconciliationRecord(
                id = approvedId,
                periodType = periodType.storageKey,
                year = year,
                month = if (periodType == ReconciliationPeriodType.ANNUAL) 0 else month,
                status = ReconciliationStatus.APPROVED.storageKey,
                summary = summary,
                items = items,
                createdByUid = managerUid,
                createdByName = cleanManager,
                updatedAtMillis = now,
                approvedByUid = managerUid,
                approvedByName = cleanManager,
                approvedAtMillis = now
            )

            // Resolve authoritative Firestore doc IDs from local cache first to save daily read quota
            val productsSnap = runCatching { col("products").get(Source.CACHE).await() }
                .getOrNull()?.takeIf { !it.isEmpty }
                ?: try {
                    col("products").get().await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    col("products").get(Source.CACHE).await()
                }
            val docIdByNumericId = HashMap<Long, String>(productsSnap.documents.size)
            val docIdSet = HashSet<String>(productsSnap.documents.size)
            productsSnap.documents.forEach { doc ->
                docIdSet.add(doc.id)
                doc.toProductEntity()?.let { entity ->
                    docIdByNumericId[entity.id] = doc.id
                }
            }

            val pendingOps = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()
            items.forEach { line ->
                val actualQty = line.actualQuantity ?: return@forEach
                if (actualQty == line.systemQuantity) return@forEach
                val targetDocId = when {
                    line.productDocId.isNotBlank() && line.productDocId in docIdSet -> line.productDocId
                    docIdByNumericId.containsKey(line.productId) -> docIdByNumericId[line.productId]!!
                    productDocIds.containsKey(line.productId) -> productDocIds[line.productId]!!
                    else -> return@forEach
                }
                val prodRef = col("products").document(targetDocId)
                val adjId = generateNumericId().toString()
                val adjRef = col("stock_adjustments").document(adjId)

                // ONLY modify current stockQuantity & updatedAt — never touch sales, invoices, or prices!
                pendingOps.add { b ->
                    b.update(
                        prodRef,
                        mapOf(
                            "stockQuantity" to actualQty.coerceAtLeast(0),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    b.set(
                        adjRef,
                        stockAdjustmentCreateMap(
                            productId = line.productId,
                            productDocId = targetDocId,
                            productName = line.productName,
                            previousQuantity = line.systemQuantity.coerceAtLeast(0),
                            newQuantity = actualQty.coerceAtLeast(0),
                            adjustedByUid = managerUid,
                            adjustedByName = cleanManager,
                            reason = reason,
                            createdAtMillis = now
                        )
                    )
                }
            }

            // Persist immutable approved reconciliation record
            pendingOps.add { b ->
                b.set(
                    col("inventory_reconciliations").document(approvedId),
                    inventoryReconciliationWriteMap(approvedRecord, managerUid, cleanManager, now)
                )
            }

            pendingOps.chunked(120).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { op -> op(batch) }
                batch.commit().awaitOrQueueOffline(OperationType.CREATE, path)
            }

            // Clean up draft for this period if one existed (best-effort)
            runCatching {
                col("inventory_reconciliations").document(draftId).delete()
                    .awaitOrQueueOffline(OperationType.DELETE, "shops/$shopId/inventory_reconciliations/$draftId")
            }

            Result.success(approvedRecord)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Suppliers Delegated to StoreDataSource (Manager-Only)
    // -------------------------------------------------------------------------
    // Sale Returns (Both Manager & Cashier create; ONLY Manager can void)
    // -------------------------------------------------------------------------
    override suspend fun createSaleReturn(
        record: SaleReturnRecord,
        actorName: String
    ): Result<SaleReturnRecord> {
        val actorUid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (record.items.isEmpty()) {
            return Result.failure(IllegalArgumentException("اختر صنفًا واحدًا على الأقل لإتمام المرتجع"))
        }
        val cleanActorName = actorName.trim().take(120).ifBlank {
            if (userRole == UserRole.MANAGER) "المدير" else "الكاشير"
        }
        val nowMillis = System.currentTimeMillis()
        val returnDocRef = col("sale_returns").document()
        val returnDocId = returnDocRef.id
        val returnNumber = record.returnNumber.trim().ifBlank {
            SaleReturnCalculator.generateReturnNumber(nowMillis)
        }

        val enrichedItems = record.items.map { line ->
            val resolvedDocId = line.productDocId.trim().ifBlank {
                if (line.productId > 0L) resolveProductDocId(line.productId) else ""
            }
            line.copy(productDocId = resolvedDocId)
        }
        val enrichedReplacements = record.replacementItems.map { rep ->
            val resolvedDocId = rep.productDocId.trim().ifBlank {
                if (rep.productId > 0L) resolveProductDocId(rep.productId) else ""
            }
            rep.copy(productDocId = resolvedDocId)
        }
        val breakdown = SaleReturnCalculator.computeBreakdown(
            items = enrichedItems,
            replacementItems = enrichedReplacements,
            refundMethod = record.refundMethodEnum,
            maxDebtDeduction = if (record.refundMethodEnum == ReturnRefundMethod.DEBT_DEDUCTION) {
                record.debtDeductedAmount.coerceAtLeast(0.0).takeIf { it > 0.0 } ?: record.items.sumOf { it.lineTotal }
            } else {
                Double.MAX_VALUE
            }
        )
        val finalRecord = record.copy(
            id = returnDocId,
            returnNumber = returnNumber,
            items = enrichedItems,
            replacementItems = enrichedReplacements,
            totalReturnAmount = breakdown.totalReturnAmount,
            replacementTotalAmount = breakdown.replacementTotalAmount,
            totalCostLoss = breakdown.totalCostLoss,
            totalProfitImpact = breakdown.totalProfitImpact,
            cashRefundAmount = breakdown.cashRefundAmount,
            exchangeCashPaidByCustomer = breakdown.exchangeCashPaidByCustomer,
            debtDeductedAmount = breakdown.debtDeductedAmount,
            status = SaleReturnStatus.ACTIVE.storageKey,
            createdByUid = actorUid,
            createdByName = cleanActorName,
            createdAtMillis = nowMillis
        )

        return try {
            val batch = db.batch()
            // 1. Create the sale_returns document first in the batch
            batch.set(
                returnDocRef,
                saleReturnCreateMap(
                    record = finalRecord,
                    actorUid = actorUid,
                    actorName = cleanActorName,
                    nowMillis = nowMillis
                )
            )

            // 2. Collect restock deltas by productDocId
            val restockDeltasByDocId = linkedMapOf<String, Int>()
            val productNameByDocId = mutableMapOf<String, String>()
            val productNumericIdByDocId = mutableMapOf<String, Long>()
            enrichedItems
                .filter { it.conditionEnum.restocksInventory && it.productDocId.isNotBlank() && it.quantity > 0 }
                .forEach { line ->
                    restockDeltasByDocId[line.productDocId] = (restockDeltasByDocId[line.productDocId] ?: 0) + line.quantity
                    productNameByDocId[line.productDocId] = line.productName
                    productNumericIdByDocId[line.productDocId] = line.productId
                }

            // 3. Collect exchange replacement aggregates by productDocId (one sale doc per productDocId)
            val replacementGroups = if (finalRecord.refundMethodEnum == ReturnRefundMethod.EXCHANGE) {
                enrichedReplacements
                    .filter { it.productDocId.isNotBlank() && it.quantity > 0 }
                    .groupBy { it.productDocId }
            } else {
                emptyMap()
            }
            replacementGroups.forEach { (docId, reps) ->
                val first = reps.first()
                productNameByDocId.putIfAbsent(docId, first.productName)
                productNumericIdByDocId.putIfAbsent(docId, first.productId)
            }

            // Merge stock reads & writes into EXACTLY ONE batch.update per productDocId (Tier 2A / 2B / 2C compliant)
            val allTouchedDocIds = (restockDeltasByDocId.keys + replacementGroups.keys).toCollection(LinkedHashSet())
            var saleIndex = 0
            for (docId in allTouchedDocIds) {
                val restockQty = restockDeltasByDocId[docId] ?: 0
                val repLines = replacementGroups[docId].orEmpty()
                val replacementQty = repLines.sumOf { it.quantity }

                val snap = getDocCacheFirst(col("products").document(docId))
                if (!snap.exists()) {
                    if (replacementQty > 0) {
                        throw IllegalStateException("تعذر العثور على الصنف البديل في المخزون")
                    }
                    continue
                }
                val currentStock = (snap.getLong("stockQuantity") ?: 0L).toInt().coerceAtLeast(0)
                val stockAfterRestock = currentStock + restockQty
                if (replacementQty > 0 && stockAfterRestock < replacementQty) {
                    throw IllegalStateException("الكمية المتاحة من الصنف البديل غير كافية للاستبدال")
                }
                val finalStock = (stockAfterRestock - replacementQty).coerceAtLeast(0)

                val productUpdate = mutableMapOf<String, Any>(
                    "stockQuantity" to finalStock,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (restockQty > 0) {
                    productUpdate["lastReturnId"] = returnDocId
                }
                if (replacementQty > 0) {
                    val saleDocRef = col("sales").document()
                    val repFirst = repLines.first()
                    val totalLineAmount = repLines.sumOf { it.lineTotal }
                    val totalLineProfit = repLines.sumOf { it.lineProfit }
                    val weightedRetail = if (replacementQty > 0) totalLineAmount / replacementQty else repFirst.unitPrice
                    val weightedCost = if (replacementQty > 0) repLines.sumOf { it.unitCost * it.quantity } / replacementQty else repFirst.unitCost
                    val saleEntity = SaleEntity(
                        id = generateNumericId(),
                        productId = repFirst.productId,
                        productName = "${repFirst.productName} (استبدال $returnNumber)",
                        quantitySold = replacementQty,
                        unitWholesalePrice = weightedCost,
                        unitRetailPrice = weightedRetail,
                        totalAmount = totalLineAmount,
                        totalProfit = totalLineProfit,
                        cashierName = cleanActorName,
                        soldAt = nowMillis + (saleIndex++),
                        priceType = SaleEntity.PRICE_TYPE_RETAIL,
                        cashierUid = actorUid,
                        paymentMethod = SaleEntity.PAYMENT_CASH,
                        cashAmount = totalLineAmount,
                        debtAmount = 0.0,
                        customerName = finalRecord.customerName,
                        customerPhone = finalRecord.customerPhone
                    )
                    batch.set(saleDocRef, saleCreateMap(saleEntity, actorUid))
                    productUpdate["lastSaleId"] = saleDocRef.id
                }

                batch.update(col("products").document(docId), productUpdate)

                if (userRole == UserRole.MANAGER && restockQty > 0 && finalStock != currentStock) {
                    batch.set(
                        col("stock_adjustments").document(),
                        stockAdjustmentCreateMap(
                            productId = productNumericIdByDocId[docId] ?: 0L,
                            productDocId = docId,
                            productName = productNameByDocId[docId].orEmpty(),
                            previousQuantity = currentStock,
                            newQuantity = finalStock,
                            adjustedByUid = actorUid,
                            adjustedByName = cleanActorName,
                            reason = if (replacementQty > 0) {
                                "مرتجع واستبدال بنفس الصنف ($returnNumber)"
                            } else {
                                "مرتجع بيع صالح ($returnNumber)"
                            },
                            createdAtMillis = nowMillis
                        )
                    )
                }
            }

            // 4. Mark original invoice with hasReturn = true (never deletes original invoice)
            if (finalRecord.invoiceNumber.isNotBlank()) {
                val baseInvQuery = col("invoices").whereEqualTo("invoiceNumber", finalRecord.invoiceNumber)
                val scopedInvQuery = if (userRole == UserRole.MANAGER) {
                    baseInvQuery
                } else {
                    baseInvQuery.whereEqualTo("cashierUid", actorUid)
                }
                val invQuery = getQueryCacheFirst(scopedInvQuery)
                val invDoc = invQuery.documents.firstOrNull()
                if (invDoc != null) {
                    val prevReturned = (invDoc.getDouble("returnedTotal") ?: 0.0).coerceAtLeast(0.0)
                    batch.update(
                        invDoc.reference,
                        mapOf(
                            "hasReturn" to true,
                            "returnedTotal" to (prevReturned + finalRecord.totalReturnAmount),
                            "lastReturnId" to returnDocId
                        )
                    )
                }
            }

            // 5. Deduct from customer debt if refund method is DEBT_DEDUCTION
            if (finalRecord.refundMethodEnum == ReturnRefundMethod.DEBT_DEDUCTION &&
                finalRecord.debtId > 0L &&
                finalRecord.debtDeductedAmount > 0.001
            ) {
                val debtDoc = findDebtDocByNumericId(finalRecord.debtId)
                if (debtDoc != null && debtDoc.exists()) {
                    val debtAmount = (debtDoc.getDouble("amount") ?: 0.0).coerceAtLeast(0.0)
                    val prevPaid = (debtDoc.getDouble("paidAmount") ?: 0.0).coerceAtLeast(0.0)
                    val actualDeduction = finalRecord.debtDeductedAmount.coerceAtMost((debtAmount - prevPaid).coerceAtLeast(0.0))
                    if (actualDeduction > 0.001) {
                        val newPaid = (prevPaid + actualDeduction).coerceAtMost(debtAmount)
                        val newIsPaid = (debtAmount - newPaid) <= 0.001
                        batch.update(
                            debtDoc.reference,
                            mapOf(
                                "paidAmount" to newPaid,
                                "isPaid" to newIsPaid,
                                "lastPaymentMethod" to "RETURN",
                                "lastPaidAt" to nowMillis,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        batch.set(
                            col("debt_payments").document(),
                            mapOf(
                                "debtId" to finalRecord.debtId,
                                "customerName" to finalRecord.customerName.ifBlank { debtDoc.getString("customerName").orEmpty().ifBlank { "عميل" } },
                                "amountPaid" to actualDeduction,
                                "paymentMethod" to "RETURN",
                                "referenceNumber" to returnNumber,
                                "notes" to "خصم مرتجع رقم $returnNumber",
                                "receivedByUid" to actorUid,
                                "receivedByName" to cleanActorName,
                                "paidAt" to nowMillis,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }

            batch.commit().await()
            markPending(false)
            Result.success(finalRecord)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, "shops/$shopId/sale_returns/$returnDocId")
            Result.failure(e)
        }
    }

    override suspend fun voidSaleReturn(
        returnId: String,
        reason: String,
        managerName: String
    ): Result<Unit> {
        val actorUid = try {
            requireManager("إلغاء المرتجع")
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanReason = reason.trim().take(300)
        if (cleanReason.isBlank()) {
            return Result.failure(IllegalArgumentException("يرجى كتابة سبب إلغاء المرتجع"))
        }
        val cleanManagerName = managerName.trim().take(120).ifBlank { "المدير" }
        val nowMillis = System.currentTimeMillis()
        return try {
            val retRef = col("sale_returns").document(returnId)
            val snap = getDocCacheFirst(retRef)
            val existing = snap.toSaleReturnRecord()
                ?: return Result.failure(IllegalStateException("لم يتم العثور على المرتجع"))
            if (existing.isVoided) {
                return Result.failure(IllegalStateException("هذا المرتجع ملغي مسبقًا"))
            }

            val batch = db.batch()
            // 1. Mark sale return as voided with audit metadata
            batch.update(
                retRef,
                saleReturnVoidMap(
                    voidedByUid = actorUid,
                    voidedByName = cleanManagerName,
                    reason = cleanReason,
                    voidedAtMillis = nowMillis
                )
            )

            // 2. Merge inventory reversal deltas: subtract restocked resellable items AND add back exchange replacement items
            val netStockDeltaByDocId = linkedMapOf<String, Int>()
            val productNameByDocId = mutableMapOf<String, String>()
            val productIdByDocId = mutableMapOf<String, Long>()
            existing.items
                .filter { it.conditionEnum.restocksInventory && it.productDocId.isNotBlank() && it.quantity > 0 }
                .forEach { line ->
                    netStockDeltaByDocId[line.productDocId] = (netStockDeltaByDocId[line.productDocId] ?: 0) - line.quantity
                    productNameByDocId[line.productDocId] = line.productName
                    productIdByDocId[line.productDocId] = line.productId
                }
            if (existing.refundMethodEnum == ReturnRefundMethod.EXCHANGE) {
                existing.replacementItems
                    .filter { it.productDocId.isNotBlank() && it.quantity > 0 }
                    .forEach { rep ->
                        netStockDeltaByDocId[rep.productDocId] = (netStockDeltaByDocId[rep.productDocId] ?: 0) + rep.quantity
                        productNameByDocId.putIfAbsent(rep.productDocId, rep.productName)
                        productIdByDocId.putIfAbsent(rep.productDocId, rep.productId)
                    }
            }
            for ((docId, delta) in netStockDeltaByDocId) {
                if (delta == 0) continue
                val prodSnap = getDocCacheFirst(col("products").document(docId))
                if (prodSnap.exists()) {
                    val currentStock = (prodSnap.getLong("stockQuantity") ?: 0L).toInt().coerceAtLeast(0)
                    val newStock = (currentStock + delta).coerceAtLeast(0)
                    batch.update(
                        col("products").document(docId),
                        mapOf(
                            "stockQuantity" to newStock,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    batch.set(
                        col("stock_adjustments").document(),
                        stockAdjustmentCreateMap(
                            productId = productIdByDocId[docId] ?: 0L,
                            productDocId = docId,
                            productName = productNameByDocId[docId].orEmpty(),
                            previousQuantity = currentStock,
                            newQuantity = newStock,
                            adjustedByUid = actorUid,
                            adjustedByName = cleanManagerName,
                            reason = "إلغاء مرتجع (${existing.returnNumber}): $cleanReason",
                            createdAtMillis = nowMillis
                        )
                    )
                }
            }

            // 3. Delete replacement sales docs created for an EXCHANGE return so revenue/cashier statement stays accurate
            if (existing.refundMethodEnum == ReturnRefundMethod.EXCHANGE && existing.returnNumber.isNotBlank()) {
                val marker = "(استبدال ${existing.returnNumber})"
                val salesQuery = col("sales")
                    .whereGreaterThanOrEqualTo("soldAt", existing.createdAtMillis - 1000L)
                    .whereLessThanOrEqualTo("soldAt", existing.createdAtMillis + 5000L)
                val salesSnap = getQueryCacheFirst(salesQuery)
                salesSnap.documents
                    .filter { it.getString("productName")?.contains(marker) == true }
                    .forEach { saleDoc ->
                        batch.delete(saleDoc.reference)
                    }
            }

            // 4. Reverse DEBT_DEDUCTION debt balance and delete its RETURN debt_payments entries
            if (existing.refundMethodEnum == ReturnRefundMethod.DEBT_DEDUCTION &&
                existing.debtId > 0L &&
                existing.debtDeductedAmount > 0.001
            ) {
                val payQuery = col("debt_payments").whereEqualTo("referenceNumber", existing.returnNumber)
                val paySnap = getQueryCacheFirst(payQuery)
                val matchingPayments = paySnap.documents.filter {
                    it.getString("paymentMethod").equals("RETURN", ignoreCase = true) &&
                        (it.getLong("debtId") ?: 0L) == existing.debtId
                }
                val reversedFromPayments = matchingPayments.sumOf { (it.getDouble("amountPaid") ?: 0.0).coerceAtLeast(0.0) }
                matchingPayments.forEach { payDoc -> batch.delete(payDoc.reference) }

                val reverseAmount = if (reversedFromPayments > 0.001) {
                    reversedFromPayments
                } else {
                    existing.debtDeductedAmount
                }
                val debtDoc = findDebtDocByNumericId(existing.debtId)
                if (debtDoc != null && debtDoc.exists() && reverseAmount > 0.001) {
                    val debtAmount = (debtDoc.getDouble("amount") ?: 0.0).coerceAtLeast(0.0)
                    val prevPaid = (debtDoc.getDouble("paidAmount") ?: 0.0).coerceAtLeast(0.0)
                    val newPaid = (prevPaid - reverseAmount).coerceAtLeast(0.0).coerceAtMost(debtAmount)
                    val newIsPaid = (debtAmount - newPaid) <= 0.001
                    batch.update(
                        debtDoc.reference,
                        mapOf(
                            "paidAmount" to newPaid,
                            "isPaid" to newIsPaid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            // 5. Recompute stored invoice hasReturn / returnedTotal / lastReturnId flags
            if (existing.invoiceNumber.isNotBlank()) {
                val invQuery = col("invoices").whereEqualTo("invoiceNumber", existing.invoiceNumber)
                val invSnap = getQueryCacheFirst(invQuery)
                val invDoc = invSnap.documents.firstOrNull()
                if (invDoc != null) {
                    val relatedReturnsQuery = col("sale_returns").whereEqualTo("invoiceNumber", existing.invoiceNumber)
                    val relatedSnap = getQueryCacheFirst(relatedReturnsQuery)
                    val remainingActive = relatedSnap.documents
                        .mapNotNull { it.toSaleReturnRecord() }
                        .filter { it.id != returnId && it.isActive }
                    if (remainingActive.isEmpty()) {
                        batch.update(
                            invDoc.reference,
                            mapOf(
                                "hasReturn" to false,
                                "returnedTotal" to 0.0,
                                "lastReturnId" to ""
                            )
                        )
                    } else {
                        val remainingTotal = remainingActive.sumOf { it.totalReturnAmount }
                        val latestReturnId = remainingActive.maxByOrNull { it.createdAtMillis }?.id.orEmpty()
                        batch.update(
                            invDoc.reference,
                            mapOf(
                                "hasReturn" to true,
                                "returnedTotal" to remainingTotal,
                                "lastReturnId" to latestReturnId
                            )
                        )
                    }
                }
            }

            batch.commit().await()
            markPending(false)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, "shops/$shopId/sale_returns/$returnId")
            Result.failure(e)
        }
    }

    private suspend fun findDebtDocByNumericId(debtId: Long): com.google.firebase.firestore.DocumentSnapshot? {
        val cachedSnap = runCatching { col("debts").get(Source.CACHE).await() }.getOrNull()
        cachedSnap?.documents?.firstOrNull {
            com.example.data.firebase.FirestoreMappers.docIdToLong(it.id) == debtId
        }?.let { return it }

        val snap = runCatching { col("debts").get(Source.DEFAULT).await() }
            .getOrElse { col("debts").get(Source.CACHE).await() }
        return snap.documents.firstOrNull { com.example.data.firebase.FirestoreMappers.docIdToLong(it.id) == debtId }
    }

    // -------------------------------------------------------------------------
    override suspend fun saveSupplier(supplier: SupplierEntity): Result<Long> =
        suppliers.saveSupplier(supplier)

    override suspend fun deleteSupplier(supplierId: Long): Result<Unit> =
        suppliers.deleteSupplier(supplierId)

    override suspend fun saveSupplierDebt(debt: SupplierDebtEntity): Result<Long> =
        suppliers.saveSupplierDebt(debt)

    override suspend fun deleteSupplierDebt(debtId: Long): Result<Unit> =
        suppliers.deleteSupplierDebt(debtId)

    override suspend fun recordSupplierPayment(
        supplierDebtId: Long,
        amountPaid: Double,
        method: DebtPaymentMethod,
        referenceNumber: String,
        notes: String
    ): Result<SupplierPaymentResult> =
        suppliers.recordSupplierPayment(supplierDebtId, amountPaid, method, referenceNumber, notes)

    override suspend fun deleteSupplierPayment(paymentId: Long): Result<Unit> =
        suppliers.deleteSupplierPayment(paymentId)

    override suspend fun refreshProductsFromServer(): Result<List<ProductEntity>> {
        try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "shops/$shopId/products"
        return try {
            val prodSnap = if (isOnlineProvider() && !FirestoreErrorHandler.isQuotaExceeded.value) {
                runCatching { col("products").get(Source.SERVER).await() }
                    .onFailure { if (FirestoreErrorHandler.isQuotaExceededError(it)) FirestoreErrorHandler.markQuotaExceeded() }
                    .getOrElse { col("products").get(Source.CACHE).await() }
            } else {
                col("products").get(Source.CACHE).await()
            }

            val costsMap = run {
                val costSnap = runCatching {
                    if (isOnlineProvider() && !FirestoreErrorHandler.isQuotaExceeded.value) {
                        col("product_costs").get(Source.SERVER).await()
                    } else {
                        col("product_costs").get(Source.CACHE).await()
                    }
                }.onFailure {
                    if (FirestoreErrorHandler.isQuotaExceededError(it)) FirestoreErrorHandler.markQuotaExceeded()
                }.getOrElse {
                    runCatching { col("product_costs").get(Source.CACHE).await() }.getOrNull()
                }
                val m = HashMap<String, Double>()
                costSnap?.documents?.forEach { d ->
                    val c = d.toProductCostValue()
                    m[d.id] = c
                    latestCostsByDocId[d.id] = c
                    d.id.toLongOrNull()?.let { latestCostsByNumericId[it] = c }
                }
                m
            }

            val parsed = parseProductSnapshots(prodSnap.documents, costsMap)
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    override suspend fun migrateLegacyProductsIfNeeded(legacyProducts: List<ProductEntity>): Result<Int> {
        if (userRole != UserRole.MANAGER) return Result.success(0)
        val activeUid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "shops/$shopId/products"
        return try {
            // Check persistent cloud guard FIRST — never resurrect deleted or post-reset products from local Room!
            if (!isOnlineProvider() || FirestoreErrorHandler.isQuotaExceeded.value) {
                return Result.success(0)
            }
            // Check persistent cloud guard CACHE-FIRST — never burn server reads after migration or reset!
            val shopSnap = getDocCacheFirst(shopRoot())
            if (shopSnap.getBoolean("legacyMigrationDone") == true || shopSnap.getTimestamp("lastResetAt") != null) {
                return Result.success(0)
            }

            // Safely backfill missing optional fields on existing cloud product docs (one-time)
            val serverDocs = getQueryCacheFirst(col("products")).documents
            var updatedCount = 0
            for (doc in serverDocs) {
                val updates = linkedMapOf<String, Any>()
                val rawName = sequenceOf(
                    doc.getString("name"),
                    doc.getString("productName"),
                    doc.getString("title")
                ).mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }.firstOrNull()
                if (doc.getString("name").isNullOrBlank() && rawName != null) {
                    updates["name"] = rawName.take(150)
                }
                if (!doc.contains("barcode") || doc.get("barcode") == null) updates["barcode"] = ""
                if (!doc.contains("imagePath") || doc.get("imagePath") == null) updates["imagePath"] = ""
                if (!doc.contains("imageUrl") || doc.get("imageUrl") == null) updates["imageUrl"] = ""
                if (!doc.contains("imageBase64") || doc.get("imageBase64") == null) updates["imageBase64"] = ""
                if (!doc.contains("unit") || doc.getString("unit").isNullOrBlank()) updates["unit"] = "حبة"
                if (!doc.contains("description") || doc.get("description") == null) updates["description"] = ""
                if (!doc.contains("isAvailableForSale") || doc.get("isAvailableForSale") == null) {
                    updates["isAvailableForSale"] = true
                }
                if (!doc.contains("createdAtMillis") || doc.get("createdAtMillis") == null) {
                    updates["createdAtMillis"] = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L
                }
                if (updates.isNotEmpty()) {
                    updates["updatedAt"] = FieldValue.serverTimestamp()
                    runCatching {
                        col("products").document(doc.id).update(updates).await()
                        updatedCount++
                    }
                }
            }

            // Only backfill missing images onto EXISTING cloud docs — never re-create deleted products from Room.
            if (legacyProducts.isNotEmpty()) {
                val existing = parseProductSnapshots(serverDocs, latestCostsByDocId)
                for (legacy in legacyProducts) {
                    val normName = legacy.name.trim().lowercase(Locale.ROOT)
                    val normBarcode = legacy.barcode.trim().lowercase(Locale.ROOT)
                    if (normName.isEmpty()) continue
                    val matchingProduct = existing.firstOrNull { current ->
                        (normBarcode.isNotEmpty() &&
                            current.barcode.trim().lowercase(Locale.ROOT) == normBarcode) ||
                            current.name.trim().lowercase(Locale.ROOT) == normName
                    } ?: continue

                    val localImageLocation = sequenceOf(legacy.imagePath, legacy.imageUrl)
                        .mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
                        .firstOrNull { !ProductEntity.isCloudImageUrl(it) }
                    val legacyCloudUrl = legacy.resolvedImageUrl

                    if (matchingProduct.resolvedImageBase64 == null &&
                        matchingProduct.resolvedImageUrl == null &&
                        (legacy.resolvedImageBase64 != null || legacyCloudUrl != null || localImageLocation != null)
                    ) {
                        val docId = resolveProductDocId(matchingProduct.id)
                        val migratedBase64 = legacy.resolvedImageBase64 ?: localImageLocation?.let {
                            uploadLegacyImage(docId = docId, imageLocation = it)
                        }?.takeIf { ProductEntity.isValidBase64Image(it) }
                        val migratedCloudUrl = if (migratedBase64 != null) "" else (legacyCloudUrl ?: "")
                        col("products").document(docId)
                            .update(
                                mapOf(
                                    "imageBase64" to (migratedBase64 ?: ""),
                                    "imageUrl" to migratedCloudUrl,
                                    "imagePath" to "",
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                            .await()
                        updatedCount++
                        imageStorage.deleteLocalImageIfOwned(localImageLocation)
                    }
                }
            }

            // Persist completion flag on shops/{shopId} (owner only) so this never re-runs after restart.
            if (activeUid == shopId) {
                runCatching {
                    shopRoot().update(
                        mapOf(
                            "legacyMigrationDone" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            if (updatedCount > 0) {
                refreshProductsFromServer()
            }
            Result.success(updatedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Manager-only non-destructive cloud image migration:
     * Inspects existing products in shops/{shopId}/products whose image URL is not cloud-hosted
     * and whose `imagePath` or legacy `imageUrl` points to a local device image.
     * Compresses and uploads each image to Firebase Storage at shops/{shopId}/products/{docId}.jpg,
     * updates `imageUrl` with the HTTPS download URL, clears local `imagePath`, and NEVER deletes products.
     */
    override suspend fun migrateLocalProductImagesToStorage(): Result<Int> {
        if (userRole != UserRole.MANAGER) return Result.success(0)
        try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "shops/$shopId/products"
        return try {
            if (!isOnlineProvider() || FirestoreErrorHandler.isQuotaExceeded.value) {
                return Result.success(0)
            }
            val snap = getQueryCacheFirst(col("products"))
            var migratedCount = 0
            for (doc in snap.documents) {
                val existingBase64 = doc.getString("imageBase64").orEmpty().trim()
                val existingCloudUrl = doc.getString("imageUrl").orEmpty().trim()
                if (ProductEntity.isValidBase64Image(existingBase64) ||
                    ProductEntity.isCloudImageUrl(existingCloudUrl)
                ) continue

                val legacyLocation = sequenceOf(
                    doc.getString("imagePath"),
                    doc.getString("imageUrl")
                )
                    .mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
                    .firstOrNull() ?: continue

                val docId = doc.id
                val encodedBase64 = uploadLegacyImage(docId, legacyLocation)

                if (ProductEntity.isValidBase64Image(encodedBase64)) {
                    col("products").document(docId)
                        .update(
                            mapOf(
                                "imageBase64" to encodedBase64,
                                "imageUrl" to "",
                                "imagePath" to "",
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        .await()
                    imageStorage.deleteLocalImageIfOwned(legacyLocation)
                    migratedCount++
                    Log.i(
                        "FirestoreStoreRepo",
                        "Migrated legacy local photo -> imageBase64 (${encodedBase64.length} chars) for $docId"
                    )
                }
            }
            if (migratedCount > 0) {
                refreshProductsFromServer()
            }
            Result.success(migratedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun uploadLegacyImage(docId: String, imageLocation: String): String =
        imageStorage.uploadLocalFileImage(
            shopId = shopId,
            productId = docId,
            localFilePath = imageLocation
        ).getOrElse { throw it }

    override suspend fun exportBackupJson(): Result<String> {
        try {
            requireOwner("تصدير النسخة الاحتياطية")
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val collections = listOf(
                "products",
                "product_costs",
                "sales",
                "invoices",
                "sale_returns",
                "cash_handovers",
                "closed_cashier_statements",
                "debts",
                "debt_payments",
                "suppliers",
                "supplier_debts",
                "supplier_payments",
                "purchase_invoices",
                "inventory_reconciliations",
                "categories",
                "stock_adjustments"
            )
            val root = JSONObject().apply {
                put("shopId", shopId)
                put("exportedAtMillis", System.currentTimeMillis())
                put("formatVersion", 1)
            }
            val dataObj = JSONObject()
            for (name in collections) {
                val snap = if (isOnlineProvider() && !FirestoreErrorHandler.isQuotaExceeded.value) {
                    runCatching { col(name).get(Source.SERVER).await() }
                        .onFailure { if (FirestoreErrorHandler.isQuotaExceededError(it)) FirestoreErrorHandler.markQuotaExceeded() }
                        .getOrElse { col(name).get(Source.CACHE).await() }
                } else {
                    col(name).get(Source.CACHE).await()
                }
                val arr = JSONArray()
                snap.documents.forEach { doc ->
                    val docJson = JSONObject()
                    docJson.put("_id", doc.id)
                    doc.data?.forEach { (k, v) ->
                        docJson.put(k, toJsonValue(v))
                    }
                    arr.put(docJson)
                }
                dataObj.put(name, arr)
            }
            root.put("collections", dataObj)
            Result.success(root.toString(2))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException("تعذر تصدير النسخة الاحتياطية: ${e.localizedMessage ?: "خطأ غير معروف"}", e))
        }
    }

    private fun toJsonValue(value: Any?): Any = when (value) {
        null -> JSONObject.NULL
        is Timestamp -> value.toDate().time
        is Map<*, *> -> JSONObject().apply {
            value.forEach { (k, v) ->
                if (k != null) put(k.toString(), toJsonValue(v))
            }
        }
        is List<*> -> JSONArray().apply {
            value.forEach { put(toJsonValue(it)) }
        }
        is Boolean, is Number, is String -> value
        else -> value.toString()
    }

    override suspend fun importBackupJson(jsonContent: String): Result<Int> {
        try {
            requireOwner("استعادة النسخة الاحتياطية")
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val trimmed = jsonContent.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("ملف النسخة الاحتياطية فارغ"))
        }
        val allowedCollections = listOf(
            "categories",
            "products",
            "product_costs",
            "suppliers",
            "supplier_debts",
            "supplier_payments",
            "purchase_invoices",
            "sales",
            "invoices",
            "sale_returns",
            "cash_handovers",
            "closed_cashier_statements",
            "debts",
            "debt_payments",
            "inventory_reconciliations",
            "stock_adjustments"
        )
        val validDocIdRegex = Regex("^[a-zA-Z0-9_\\-]+$")
        val timestampKeys = setOf("createdAt", "updatedAt", "lastResetAt")

        return try {
            val root = JSONObject(trimmed)
            val dataObj = root.optJSONObject("collections")
                ?: return Result.failure(IllegalArgumentException("صيغة ملف النسخة الاحتياطية غير صالحة"))

            val nowMillis = System.currentTimeMillis()
            val pendingWrites = mutableListOf<Pair<DocumentReference, Map<String, Any?>>>()

            for (name in allowedCollections) {
                val arr = dataObj.optJSONArray(name) ?: continue
                for (i in 0 until arr.length()) {
                    val docJson = arr.optJSONObject(i) ?: continue
                    val docId = docJson.optString("_id").trim()
                    if (!validDocIdRegex.matches(docId)) continue
                    val map = linkedMapOf<String, Any?>()
                    val keys = docJson.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        if (key == "_id") continue
                        val rawValue = docJson.opt(key)
                        map[key] = if (key in timestampKeys && rawValue is Number) {
                            Timestamp(Date(rawValue.toLong().coerceAtMost(nowMillis)))
                        } else {
                            fromJsonValue(rawValue)
                        }
                    }
                    if (map.isNotEmpty()) {
                        pendingWrites.add(col(name).document(docId) to map)
                    }
                }
            }

            if (pendingWrites.isEmpty()) {
                return Result.failure(IllegalArgumentException("لا توجد سجلات صالحة للاستعادة في هذا الملف"))
            }

            val chunkSize = 350
            for (chunk in pendingWrites.chunked(chunkSize)) {
                val batch = db.batch()
                chunk.forEach { (ref, payload) ->
                    batch.set(ref, payload)
                }
                batch.commit().await()
            }
            markPending(false)
            Result.success(pendingWrites.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: org.json.JSONException) {
            Result.failure(IllegalArgumentException("ملف JSON تالف أو غير صالح: ${e.localizedMessage}"))
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, "shops/$shopId")
            Result.failure(
                IllegalStateException("تعذر استعادة النسخة الاحتياطية: ${e.localizedMessage ?: "خطأ غير معروف"}", e)
            )
        }
    }

    private fun fromJsonValue(value: Any?): Any? = when (value) {
        null, JSONObject.NULL -> null
        is JSONObject -> {
            val out = linkedMapOf<String, Any?>()
            val keys = value.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                out[k] = fromJsonValue(value.opt(k))
            }
            out
        }
        is JSONArray -> {
            val list = ArrayList<Any?>(value.length())
            for (i in 0 until value.length()) {
                list.add(fromJsonValue(value.opt(i)))
            }
            list
        }
        else -> value
    }

    override suspend fun resetAllShopData(
        onProgress: (ResetProgress) -> Unit
    ): Result<StoreDataCounts> {
        try {
            requireOwner("تصفير البيانات")
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!isOnlineProvider()) {
            return Result.failure(
                IllegalStateException("يجب توفر اتصال بالإنترنت لتصفير البيانات من السحابة والجهاز معاً")
            )
        }
        val targets = listOf(
            "products" to "مسح المنتجات والمخزون",
            "product_costs" to "مسح أسعار التكلفة",
            "sales" to "مسح سجل المبيعات والأرباح",
            "invoices" to "مسح الفواتير",
            "sale_returns" to "مسح سجل المرتجعات",
            "cash_handovers" to "مسح الورديات وتسليمات النقدية",
            "closed_cashier_statements" to "مسح كشوفات الكاشير المقفلة",
            "debts" to "مسح ديون العملاء",
            "debt_payments" to "مسح دفعات العملاء",
            "suppliers" to "مسح الموردين",
            "supplier_debts" to "مسح المشتريات وديون الموردين",
            "supplier_payments" to "مسح دفعات الموردين",
            "purchase_invoices" to "مسح سجل فواتير الشراء",
            "inventory_reconciliations" to "مسح سجل المطابقة والجرد",
            "stock_adjustments" to "مسح سجل تعديلات الكمية"
        )
        return try {
            targets.forEachIndexed { index, (colName, label) ->
                onProgress(
                    ResetProgress(
                        stepLabel = label,
                        completedCollections = index,
                        totalCollections = targets.size
                    )
                )
                deleteCollectionInBatches(col(colName))
            }

            // Record reset marker on shop doc (preserves shop account, members, invites, and categories).
            shopRoot().update(
                mapOf(
                    "legacyMigrationDone" to true,
                    "lastResetAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            productDocIds.clear()
            latestBarcodesByDocId.clear()
            latestCostsByDocId.clear()
            latestCostsByNumericId.clear()
            offlineProductsCache?.clearProducts(shopId)

            onProgress(
                ResetProgress(
                    stepLabel = "اكتمل تصفير جميع السجلات بنجاح",
                    completedCollections = targets.size,
                    totalCollections = targets.size
                )
            )
            // deleteCollectionInBatches already drained every target collection on the server until empty.
            Result.success(StoreDataCounts())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, "shops/$shopId")
            Result.failure(
                IllegalStateException("فشل تصفير البيانات: ${e.localizedMessage ?: "خطأ غير معروف"}", e)
            )
        }
    }

    private suspend fun deleteCollectionInBatches(collection: CollectionReference) {
        while (true) {
            val snap = collection.limit(400).get(Source.SERVER).await()
            if (snap.isEmpty) break
            val batch = db.batch()
            snap.documents.forEach { doc -> batch.delete(doc.reference) }
            batch.commit().await()
        }
    }

    private fun generateInvoiceNumber(timestampMillis: Long): String {
        val formatter = SimpleDateFormat("yyMMdd-HHmmss", Locale.US)
        val suffix = (timestampMillis % 1000L).toString().padStart(3, '0')
        return "INV-${formatter.format(Date(timestampMillis))}-$suffix"
    }
}
