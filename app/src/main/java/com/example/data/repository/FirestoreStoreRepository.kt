package com.example.data.repository

import com.example.data.firebase.FirestoreErrorHandler
import com.example.data.firebase.FirestoreMappers.debtCreateMap
import com.example.data.firebase.FirestoreMappers.debtPaymentCreateMap
import com.example.data.firebase.FirestoreMappers.debtUpdateMap
import com.example.data.firebase.FirestoreMappers.invoiceCreateMap
import com.example.data.firebase.FirestoreMappers.pinsCreateMap
import com.example.data.firebase.FirestoreMappers.pinsUpdateMap
import com.example.data.firebase.FirestoreMappers.productCreateMap
import com.example.data.firebase.FirestoreMappers.productUpdateMap
import com.example.data.firebase.FirestoreMappers.saleCreateMap
import com.example.data.firebase.FirestoreMappers.toDebtEntity
import com.example.data.firebase.FirestoreMappers.toDebtPaymentEntity
import com.example.data.firebase.FirestoreMappers.toInvoiceWithItems
import com.example.data.firebase.FirestoreMappers.toProductEntity
import com.example.data.firebase.FirestoreMappers.toSaleEntity
import com.example.data.firebase.FirestoreMappers.toStorePinConfig
import com.example.data.firebase.OperationType
import com.example.data.local.DebtEntity
import com.example.data.local.DebtPaymentEntity
import com.example.data.local.DebtWithPayments
import com.example.data.local.InvoiceEntity
import com.example.data.local.InvoiceItemEntity
import com.example.data.local.InvoiceWithItems
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SupplierDebtEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.SupplierPaymentEntity
import com.example.data.model.DebtPaymentMethod
import com.example.data.model.StorePinConfig
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

class FirestoreStoreRepository(
    internal val db: FirebaseFirestore,
    private val userId: String,
    private val imageStorage: ProductImageStorage,
    internal val isOnlineProvider: () -> Boolean
) : StoreDataSource {
    private val idCounter = AtomicLong(1L)
    private val productDocIds = ConcurrentHashMap<Long, String>()

    private val _hasPendingWrites = MutableStateFlow(false)
    override val hasPendingWrites: StateFlow<Boolean> = _hasPendingWrites.asStateFlow()

    val suppliers = FirestoreSupplierDelegate(this)

    private fun resolveProductDocId(productId: Long): String =
        productDocIds[productId] ?: productId.toString()

    internal fun requireUserId(): String {
        val activeUid = Firebase.auth.currentUser?.uid
            ?: throw IllegalStateException("المستخدم غير مسجل الدخول")
        if (activeUid != userId) {
            throw IllegalStateException("جلسة الحساب تغيرت، يرجى إعادة فتح التطبيق")
        }
        return activeUid
    }

    internal fun userRoot(): DocumentReference = db.collection("users").document(userId)
    internal fun col(name: String): CollectionReference = userRoot().collection(name)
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

    private val _refreshedProducts = MutableStateFlow<List<ProductEntity>?>(null)

    private fun parseProductSnapshots(documents: List<com.google.firebase.firestore.DocumentSnapshot>): List<ProductEntity> {
        return documents.mapNotNull { doc ->
            doc.toProductEntity()?.also { entity ->
                productDocIds[entity.id] = doc.id
            }
        }.sortedBy { it.name.lowercase(Locale.getDefault()) }
    }

    // -------------------------------------------------------------------------
    // Real-time Firestore Streams (strictly scoped to store UID; shared across all PIN roles)
    // Single unified product path: users/{uid}/products
    // -------------------------------------------------------------------------
    private val liveProductsStream: Flow<List<ProductEntity>> = col("products")
        .snapshots(MetadataChanges.INCLUDE)
        .map { snap ->
            markPending(snap.metadata.hasPendingWrites())
            val parsed = parseProductSnapshots(snap.documents)
            // Never clobber already-loaded products with an empty cold-cache snapshot while server sync is pending
            val currentCached = _refreshedProducts.value
            if (parsed.isEmpty() && snap.metadata.isFromCache && !currentCached.isNullOrEmpty()) {
                currentCached
            } else {
                _refreshedProducts.value = parsed
                parsed
            }
        }

    override val products: Flow<List<ProductEntity>> = merge(
        liveProductsStream,
        _refreshedProducts.filterNotNull()
    )

    override val allSales: Flow<List<SaleEntity>> = col("sales")
        .snapshots(MetadataChanges.INCLUDE)
        .map { snap ->
            if (snap.metadata.hasPendingWrites()) markPending(true)
            snap.documents.mapNotNull { it.toSaleEntity() }
                .sortedByDescending { it.soldAt }
        }

    override val invoicesWithItems: Flow<List<InvoiceWithItems>> = col("invoices")
        .snapshots(MetadataChanges.INCLUDE)
        .map { snap ->
            if (snap.metadata.hasPendingWrites()) markPending(true)
            snap.documents.mapNotNull { it.toInvoiceWithItems() }
                .sortedByDescending { it.invoice.createdAt }
        }

    override val debts: Flow<List<DebtEntity>> = col("debts")
        .snapshots(MetadataChanges.INCLUDE)
        .map { snap ->
            if (snap.metadata.hasPendingWrites()) markPending(true)
            snap.documents.mapNotNull { it.toDebtEntity() }
                .sortedWith(compareBy<DebtEntity> { it.isPaid }.thenBy { it.dueDateMillis })
        }

    override val debtPayments: Flow<List<DebtPaymentEntity>> = col("debt_payments")
        .snapshots(MetadataChanges.INCLUDE)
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

    override val pinConfigFlow: Flow<StorePinConfig?> = col("store_config")
        .document("pins")
        .snapshots(MetadataChanges.INCLUDE)
        .map { snap -> snap.toStorePinConfig() }

    // -------------------------------------------------------------------------
    // Products
    // -------------------------------------------------------------------------
    override suspend fun saveProduct(product: ProductEntity, previousImagePath: String?): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val isCreate = product.id == 0L
        val docId = if (isCreate) generateNumericId().toString() else resolveProductDocId(product.id)
        val path = "users/$uid/products/$docId"
        return try {
            val docRef = col("products").document(docId)
            val task = if (isCreate) {
                docRef.set(productCreateMap(product))
            } else {
                docRef.update(productUpdateMap(product))
            }
            task.awaitOrQueueOffline(if (isCreate) OperationType.CREATE else OperationType.UPDATE, path)
            if (previousImagePath != null && previousImagePath != product.imagePath) {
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

    override suspend fun deleteProduct(product: ProductEntity): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docId = resolveProductDocId(product.id)
        val path = "users/$uid/products/$docId"
        return try {
            col("products").document(docId)
                .delete()
                .awaitOrQueueOffline(OperationType.DELETE, path)
            productDocIds.remove(product.id)
            imageStorage.deleteLocalImageIfOwned(product.imagePath)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Sales & POS Invoices
    // -------------------------------------------------------------------------
    override suspend fun sellProduct(
        productId: Long,
        quantitySold: Int,
        debtCustomerName: String?,
        debtDueDateMillis: Long?,
        cashierName: String
    ): Result<SaleResult> {
        if (quantitySold <= 0) {
            return Result.failure(IllegalArgumentException("الكمية المباعة يجب أن تكون 1 على الأقل"))
        }
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docId = resolveProductDocId(productId)
        val path = "users/$uid/products/$docId"
        return try {
            val productRef = col("products").document(docId)
            val current = productRef.get().await().toProductEntity()
                ?: throw IllegalStateException("الصنف غير موجود")
            if (current.stockQuantity < quantitySold) {
                throw IllegalStateException("الكمية المتوفرة في المخزون غير كافية (${current.stockQuantity})")
            }

            val now = System.currentTimeMillis()
            val remaining = current.stockQuantity - quantitySold
            val totalAmount = current.retailPrice * quantitySold
            val saleProfit = current.unitProfit * quantitySold

            val batch = db.batch()
            batch.update(
                productRef,
                mapOf(
                    "stockQuantity" to remaining,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val saleDocId = generateNumericId().toString()
            batch.set(
                col("sales").document(saleDocId),
                saleCreateMap(
                    SaleEntity(
                        productId = current.id,
                        productName = current.name,
                        quantitySold = quantitySold,
                        unitWholesalePrice = current.wholesalePrice,
                        unitRetailPrice = current.retailPrice,
                        totalAmount = totalAmount,
                        totalProfit = saleProfit,
                        cashierName = cashierName,
                        soldAt = now
                    )
                )
            )

            val trimmedCustomer = debtCustomerName?.trim().orEmpty()
            val addDebt = trimmedCustomer.isNotEmpty()
            if (addDebt) {
                val debtDocId = generateNumericId().toString()
                batch.set(
                    col("debts").document(debtDocId),
                    debtCreateMap(
                        DebtEntity(
                            customerName = trimmedCustomer,
                            amount = totalAmount,
                            dueDateMillis = debtDueDateMillis ?: (now + 7L * 24L * 60L * 60L * 1000L),
                            notes = "مبيعات آجل: ${current.name} (×$quantitySold)",
                            isPaid = false,
                            createdAt = now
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
        cashierName: String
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
        val path = "users/$uid/invoices"
        return try {
            val now = System.currentTimeMillis()
            val batch = db.batch()
            data class ResolvedSaleEntry(
                val invoiceItem: InvoiceItemEntity,
                val baseUnitsSold: Int,
                val baseUnitWholesale: Double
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
                val product = productRef.get().await().toProductEntity()
                    ?: throw IllegalStateException("أحد الأصناف لم يعد موجوداً في المخزون")
                val isPackSale = requestItem.isPack && product.packSize > 1
                val unitsPerStep = if (isPackSale) product.packSize else 1
                val totalBaseUnits = requestItem.quantity * unitsPerStep

                if (product.stockQuantity < totalBaseUnits) {
                    throw IllegalStateException(
                        "الكمية المتوفرة من \"${product.name}\" هي ${product.stockQuantity} فقط"
                    )
                }
                batch.update(
                    productRef,
                    mapOf(
                        "stockQuantity" to (product.stockQuantity - totalBaseUnits),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val unitSellingPrice = if (isPackSale) product.effectivePackPrice else product.retailPrice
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
                        unitWholesalePrice = product.wholesalePrice * unitsPerStep,
                        unitRetailPrice = unitSellingPrice,
                        lineTotal = lineTotal,
                        lineProfit = lineProfit
                    ),
                    baseUnitsSold = totalBaseUnits,
                    baseUnitWholesale = product.wholesalePrice
                )
            }

            if (discount > subtotal) {
                throw IllegalArgumentException("الخصم لا يمكن أن يتجاوز المجموع الفرعي للسلة")
            }

            val netTotal = (subtotal - discount).coerceAtLeast(0.0)
            val netProfit = grossProfit - discount
            val invoiceNumber = generateInvoiceNumber(now)
            val invoiceId = generateNumericId()
            val linkedItems = resolvedEntries.map { it.invoiceItem.copy(invoiceId = invoiceId) }

            val invoiceEntity = InvoiceEntity(
                id = invoiceId,
                invoiceNumber = invoiceNumber,
                customerName = trimmedCustomer,
                paymentMethod = if (recordAsDebt) "DEBT" else "CASH",
                subtotal = subtotal,
                discount = discount,
                totalAmount = netTotal,
                totalProfit = netProfit,
                itemCount = totalUnits,
                cashierName = cashierName,
                notes = notes.trim(),
                createdAt = now
            )

            batch.set(
                col("invoices").document(invoiceId.toString()),
                invoiceCreateMap(invoiceEntity, linkedItems)
            )

            val discountRatio = if (subtotal > 0.0) discount / subtotal else 0.0
            for (entry in resolvedEntries) {
                val line = entry.invoiceItem
                val lineDiscount = line.lineTotal * discountRatio
                val netLineTotal = (line.lineTotal - lineDiscount).coerceAtLeast(0.0)
                val effectiveBaseUnitRetail = if (entry.baseUnitsSold > 0) {
                    netLineTotal / entry.baseUnitsSold
                } else {
                    line.unitRetailPrice
                }
                val saleId = generateNumericId()
                batch.set(
                    col("sales").document(saleId.toString()),
                    saleCreateMap(
                        SaleEntity(
                            productId = line.productId,
                            productName = line.productName,
                            quantitySold = entry.baseUnitsSold,
                            unitWholesalePrice = entry.baseUnitWholesale,
                            unitRetailPrice = effectiveBaseUnitRetail,
                            totalAmount = netLineTotal,
                            totalProfit = line.lineProfit - lineDiscount,
                            cashierName = cashierName,
                            soldAt = now
                        )
                    )
                )
            }

            if (recordAsDebt) {
                val debtId = generateNumericId()
                batch.set(
                    col("debts").document(debtId.toString()),
                    debtCreateMap(
                        DebtEntity(
                            customerName = trimmedCustomer,
                            amount = netTotal,
                            dueDateMillis = debtDueDateMillis ?: (now + 7L * 24L * 60L * 60L * 1000L),
                            notes = "فاتورة آجل #$invoiceNumber ($totalUnits قطعة)",
                            isPaid = false,
                            createdAt = now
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
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid/invoices/$invoiceId"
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
    // Customer Debts & Payments
    // -------------------------------------------------------------------------
    override suspend fun saveDebt(debt: DebtEntity): Result<Unit> {
        val uid = try {
            requireUserId()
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
        val path = "users/$uid/debts/$docId"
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
        notes: String
    ): Result<DebtPaymentResult> {
        if (amountPaid <= 0.0) {
            return Result.failure(IllegalArgumentException("مبلغ السداد يجب أن يكون أكبر من 0"))
        }
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid/debts/$debtId"
        return try {
            val debtRef = col("debts").document(debtId.toString())
            val current = debtRef.get().await().toDebtEntity()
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
                        paidAt = now
                    )
                )
            )
            batch.update(
                debtRef,
                debtUpdateMap(
                    current.copy(
                        paidAmount = finalPaidAmount,
                        isPaid = fullyPaid,
                        lastPaymentMethod = method.storageKey,
                        lastPaidAt = now
                    )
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
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid/debt_payments/$paymentId"
        return try {
            val paymentRef = col("debt_payments").document(paymentId.toString())
            val payment = paymentRef.get().await().toDebtPaymentEntity() ?: return Result.success(Unit)
            val debtRef = col("debts").document(payment.debtId.toString())
            val debt = debtRef.get().await().toDebtEntity()

            val remainingPayments = col("debt_payments")
                .whereEqualTo("debtId", payment.debtId)
                .get()
                .await()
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
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid/debts/$debtId"
        return try {
            val debtRef = col("debts").document(debtId.toString())
            val current = debtRef.get().await().toDebtEntity() ?: return Result.success(Unit)
            val batch = db.batch()

            if (isPaid) {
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
                                paidAt = now
                            )
                        )
                    )
                }
                batch.update(
                    debtRef,
                    debtUpdateMap(
                        current.copy(
                            paidAmount = current.amount,
                            isPaid = true,
                            lastPaymentMethod = current.lastPaymentMethod.ifBlank { DebtPaymentMethod.CASH.storageKey },
                            lastPaidAt = now
                        )
                    )
                )
            } else {
                val payments = col("debt_payments")
                    .whereEqualTo("debtId", current.id)
                    .get()
                    .await()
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
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid/debts/$debtId"
        return try {
            val childPayments = col("debt_payments")
                .whereEqualTo("debtId", debtId)
                .get()
                .await()
                .documents
            val batch = db.batch()
            childPayments.forEach { batch.delete(it.reference) }
            batch.delete(col("debts").document(debtId.toString()))
            batch.commit().awaitOrQueueOffline(OperationType.DELETE, path)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Suppliers Delegated to StoreDataSource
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

    // -------------------------------------------------------------------------
    // Role PIN Config (Synced across phones)
    // -------------------------------------------------------------------------
    override suspend fun savePinConfig(config: StorePinConfig): Result<Unit> {
        val validationError = config.validate()
        if (validationError != null) {
            return Result.failure(IllegalArgumentException(validationError))
        }
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid/store_config/pins"
        return try {
            val docRef = col("store_config").document("pins")
            val exists = docRef.get().await().exists()
            val task = if (exists) {
                docRef.update(pinsUpdateMap(config))
            } else {
                docRef.set(pinsCreateMap(config))
            }
            task.awaitOrQueueOffline(if (exists) OperationType.UPDATE else OperationType.CREATE, path)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun refreshProductsFromServer(): Result<List<ProductEntity>> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid/products"
        return try {
            val snap = if (isOnlineProvider()) {
                runCatching { col("products").get(Source.SERVER).await() }
                    .getOrElse { col("products").get(Source.DEFAULT).await() }
            } else {
                col("products").get(Source.DEFAULT).await()
            }
            val parsed = parseProductSnapshots(snap.documents)
            _refreshedProducts.value = parsed
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    override suspend fun migrateLegacyProductsIfNeeded(legacyProducts: List<ProductEntity>): Result<Int> {
        if (legacyProducts.isEmpty()) return Result.success(0)
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid/products"
        return try {
            val existing = refreshProductsFromServer().getOrElse {
                parseProductSnapshots(col("products").get(Source.DEFAULT).await().documents)
            }
            val existingNames = existing.map { it.name.trim().lowercase(Locale.ROOT) }.toMutableSet()
            val existingBarcodes = existing
                .map { it.barcode.trim().lowercase(Locale.ROOT) }
                .filter { it.isNotEmpty() }
                .toMutableSet()

            var migratedCount = 0
            for (legacy in legacyProducts) {
                val normName = legacy.name.trim().lowercase(Locale.ROOT)
                val normBarcode = legacy.barcode.trim().lowercase(Locale.ROOT)
                if (normName.isEmpty()) continue
                val alreadyExists = normName in existingNames ||
                    (normBarcode.isNotEmpty() && normBarcode in existingBarcodes)
                if (alreadyExists) continue

                val docId = generateNumericId().toString()
                col("products").document(docId)
                    .set(productCreateMap(legacy.copy(id = 0L)))
                    .awaitOrQueueOffline(OperationType.CREATE, "$path/$docId")

                existingNames.add(normName)
                if (normBarcode.isNotEmpty()) existingBarcodes.add(normBarcode)
                migratedCount++
            }
            if (migratedCount > 0) {
                refreshProductsFromServer()
            }
            Result.success(migratedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun generateInvoiceNumber(timestampMillis: Long): String {
        val formatter = SimpleDateFormat("yyMMdd-HHmmss", Locale.US)
        val suffix = (timestampMillis % 1000L).toString().padStart(3, '0')
        return "INV-${formatter.format(Date(timestampMillis))}-$suffix"
    }
}
