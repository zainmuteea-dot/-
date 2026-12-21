package com.example.data.firebase

import com.example.data.local.DebtEntity
import com.example.data.local.DebtPaymentEntity
import com.example.data.local.InvoiceEntity
import com.example.data.local.InvoiceItemEntity
import com.example.data.local.InvoiceWithItems
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SupplierDebtEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.SupplierPaymentEntity
import com.example.data.model.CashHandover
import com.example.data.model.CashHandoverStatus
import com.example.data.model.CashVarianceStatus
import com.example.data.model.CashierStatementPeriod
import com.example.data.model.ClosedCashierStatement
import com.example.data.model.InventoryReconciliationRecord
import com.example.data.model.PurchaseInvoiceEntryMode
import com.example.data.model.PurchaseInvoiceRecord
import com.example.data.model.PurchaseInvoiceSavedLine
import com.example.data.model.PurchaseUnit
import com.example.data.model.ReconciliationLineItem
import com.example.data.model.ReconciliationPeriodType
import com.example.data.model.ReconciliationStatus
import com.example.data.model.ReconciliationSummary
import com.example.data.model.ReturnItemCondition
import com.example.data.model.ReturnReason
import com.example.data.model.ReturnRefundMethod
import com.example.data.model.SaleReturnLineItem
import com.example.data.model.SaleReturnRecord
import com.example.data.model.SaleReturnReplacementItem
import com.example.data.model.SaleReturnStatus
import com.example.data.model.ShopCategory
import com.example.data.model.ShopInvite
import com.example.data.model.ShopMember
import com.example.data.model.StockAdjustment
import com.example.data.model.UserRole
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue

object FirestoreMappers {
    private val est = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    private fun DocumentSnapshot.doubleVal(key: String, default: Double = 0.0): Double =
        when (val raw = get(key)) {
            is Number -> raw.toDouble()
            is String -> raw.trim().toDoubleOrNull() ?: default
            else -> default
        }

    private fun DocumentSnapshot.intVal(key: String, default: Int = 0): Int =
        when (val raw = get(key)) {
            is Number -> raw.toInt()
            is String -> raw.trim().toIntOrNull() ?: raw.trim().toDoubleOrNull()?.toInt() ?: default
            else -> default
        }

    private fun DocumentSnapshot.longVal(key: String, default: Long = 0L): Long =
        when (val raw = get(key)) {
            is Number -> raw.toLong()
            is String -> raw.trim().toLongOrNull() ?: default
            else -> default
        }

    private fun DocumentSnapshot.strVal(key: String, default: String = ""): String =
        (get(key) as? String) ?: default

    private fun DocumentSnapshot.boolVal(key: String, default: Boolean = false): Boolean =
        (get(key) as? Boolean) ?: default

    private fun DocumentSnapshot.timestampMillis(key: String): Long =
        getTimestamp(key, est)?.toDate()?.time ?: System.currentTimeMillis()

    fun docIdToLong(docId: String): Long =
        docId.toLongOrNull() ?: docId.hashCode().toLong().let { if (it < 0) -it else it }

    // -------------------------------------------------------------------------
    // Shop Membership & Invites
    // -------------------------------------------------------------------------
    fun DocumentSnapshot.toShopMember(): ShopMember? {
        if (!exists()) return null
        val uid = strVal("uid", id)
        val role = UserRole.fromFirestoreKey(strVal("role")) ?: return null
        return ShopMember(
            uid = uid,
            email = strVal("email"),
            displayName = strVal("displayName"),
            role = role,
            active = boolVal("active", true),
            addedByUid = strVal("addedByUid"),
            createdAtMillis = timestampMillis("createdAt")
        )
    }

    fun DocumentSnapshot.toShopInvite(): ShopInvite? {
        if (!exists()) return null
        val email = strVal("email", id).trim().lowercase()
        if (email.isBlank()) return null
        return ShopInvite(
            shopId = strVal("shopId"),
            shopName = strVal("shopName", "متجر المصنعة"),
            email = email,
            employeeName = strVal("employeeName"),
            role = UserRole.fromFirestoreKey(strVal("role")) ?: UserRole.CASHIER,
            status = strVal("status", "pending"),
            invitedByUid = strVal("invitedByUid"),
            createdAtMillis = timestampMillis("createdAt")
        )
    }

    // -------------------------------------------------------------------------
    // Shop Categories (Shared across Manager & Cashier)
    // -------------------------------------------------------------------------
    fun DocumentSnapshot.toShopCategory(): ShopCategory? {
        if (!exists()) return null
        val name = strVal("name").trim()
        if (name.isBlank()) return null
        return ShopCategory(
            id = id,
            name = name,
            createdBy = strVal("createdBy"),
            createdAtMillis = timestampMillis("createdAt")
        )
    }

    fun shopCategoryCreateMap(name: String, createdBy: String): Map<String, Any> = mapOf(
        "name" to name.trim().take(60),
        "createdBy" to createdBy.trim().take(128),
        "createdAt" to FieldValue.serverTimestamp()
    )

    // -------------------------------------------------------------------------
    // Product (Cashier-Safe Catalog) & ProductCost (Manager-Only)
    // -------------------------------------------------------------------------
    fun sanitizeCloudImageUrl(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        return if (trimmed.startsWith("https://", ignoreCase = true)) {
            trimmed.take(1000)
        } else {
            ""
        }
    }

    fun sanitizeImageBase64(raw: String?): String {
        val pure = ProductEntity.stripBase64DataPrefix(raw)
        return if (ProductEntity.isValidBase64Image(pure)) pure else ""
    }

    fun DocumentSnapshot.toProductEntity(wholesalePriceOverride: Double? = null): ProductEntity? {
        val name = strVal("name")
            .ifBlank { strVal("productName") }
            .ifBlank { strVal("title") }
            .trim()
        if (name.isBlank()) return null
        val docWholesale = doubleVal("wholesalePrice", 0.0).coerceAtLeast(0.0)
        val resolvedWholesale = when {
            docWholesale > 0.0 -> docWholesale
            wholesalePriceOverride != null && wholesalePriceOverride > 0.0 -> wholesalePriceOverride
            else -> 0.0
        }
        val createdMillis = longVal("createdAtMillis", timestampMillis("createdAt"))
        val rawImageUrl = strVal("imageUrl").trim()
        val rawImagePath = strVal("imagePath").trim()
        val rawImageBase64 = sanitizeImageBase64(strVal("imageBase64")).ifBlank { null }
        val cloudImageUrl = rawImageUrl.takeIf { ProductEntity.isCloudImageUrl(it) }
            ?: rawImagePath.takeIf { ProductEntity.isCloudImageUrl(it) }
        return ProductEntity(
            id = docIdToLong(id),
            name = name,
            category = strVal("category", "STATIONERY").trim().ifBlank { "STATIONERY" },
            wholesalePrice = resolvedWholesale,
            wholesaleSalePrice = resolvedWholesale,
            retailPrice = doubleVal("retailPrice").coerceAtLeast(0.0),
            stockQuantity = intVal("stockQuantity").coerceAtLeast(0),
            barcode = strVal("barcode"),
            imagePath = rawImagePath.takeIf { it.isNotBlank() },
            imageUrl = cloudImageUrl,
            imageBase64 = rawImageBase64,
            updatedAt = timestampMillis("updatedAt"),
            packSize = intVal("packSize", 1).coerceAtLeast(1),
            packPrice = doubleVal("packPrice", 0.0).coerceAtLeast(0.0),
            addedBy = strVal("addedBy"),
            addedByName = strVal("addedByName"),
            unit = strVal("unit", "حبة").trim().ifBlank { "حبة" },
            description = strVal("description"),
            isAvailableForSale = boolVal("isAvailableForSale", true),
            createdAt = createdMillis,
            purchasePackSize = intVal("purchasePackSize", 1).coerceAtLeast(1),
            purchasePackPrice = doubleVal("purchasePackPrice", 0.0).coerceAtLeast(0.0),
            purchaseUnitLabel = strVal("purchaseUnitLabel", "حبة").trim().ifBlank { "حبة" },
            categoryId = strVal("categoryId").trim()
        )
    }

    fun DocumentSnapshot.toProductCostValue(): Double =
        doubleVal("wholesalePrice", 0.0).coerceAtLeast(0.0)

    /**
     * Unified product create payload — stores wholesalePrice directly on the shared
     * shops/{shopId}/products document so both Manager and Cashier see identical
     * wholesale cost, stock value, and unit profit across the whole shop.
     * Enforces cloud HTTPS imageUrl ONLY — NEVER writes local file paths or content:// URIs.
     */
    fun productCreateMap(
        product: ProductEntity,
        addedBy: String = product.addedBy,
        addedByName: String = product.addedByName
    ): Map<String, Any> {
        val safeImageUrl = sanitizeCloudImageUrl(product.imageUrl)
            .ifBlank { sanitizeCloudImageUrl(product.imagePath) }
        val safeImageBase64 = sanitizeImageBase64(product.imageBase64)
        val unifiedWholesale = maxOf(product.wholesalePrice, product.wholesaleSalePrice).coerceAtLeast(0.0)
        val map = linkedMapOf<String, Any>(
            "name" to product.name.trim().take(150),
            "category" to product.category.trim().take(60).ifBlank { "STATIONERY" },
            "wholesalePrice" to unifiedWholesale,
            "retailPrice" to product.retailPrice.coerceAtLeast(0.0),
            "stockQuantity" to product.stockQuantity.coerceAtLeast(0),
            "barcode" to product.barcode.trim().take(80),
            "imagePath" to "",
            "imageUrl" to safeImageUrl,
            "imageBase64" to safeImageBase64,
            "packSize" to product.packSize.coerceIn(1, 10000),
            "packPrice" to product.packPrice.coerceAtLeast(0.0),
            "purchasePackSize" to product.purchasePackSize.coerceIn(1, 10000),
            "purchasePackPrice" to product.purchasePackPrice.coerceAtLeast(0.0),
            "purchaseUnitLabel" to product.purchaseUnitLabel.trim().take(30).ifBlank { "حبة" },
            "categoryId" to product.categoryId.trim().take(128),
            "unit" to product.unit.trim().take(30).ifBlank { "حبة" },
            "description" to product.description.trim().take(200),
            "isAvailableForSale" to product.isAvailableForSale,
            "createdAtMillis" to product.createdAt.coerceAtLeast(0L),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val cleanAddedBy = addedBy.trim().take(128)
        val cleanAddedByName = addedByName.trim().take(120)
        if (cleanAddedBy.isNotEmpty()) {
            map["addedBy"] = cleanAddedBy
        }
        if (cleanAddedByName.isNotEmpty()) {
            map["addedByName"] = cleanAddedByName
        }
        return map
    }

    fun productUpdateMap(product: ProductEntity): Map<String, Any> {
        val safeImageUrl = sanitizeCloudImageUrl(product.imageUrl)
            .ifBlank { sanitizeCloudImageUrl(product.imagePath) }
        val safeImageBase64 = sanitizeImageBase64(product.imageBase64)
        val unifiedWholesale = maxOf(product.wholesalePrice, product.wholesaleSalePrice).coerceAtLeast(0.0)
        return mapOf(
            "name" to product.name.trim().take(150),
            "category" to product.category.trim().take(60).ifBlank { "STATIONERY" },
            "wholesalePrice" to unifiedWholesale,
            "retailPrice" to product.retailPrice.coerceAtLeast(0.0),
            "stockQuantity" to product.stockQuantity.coerceAtLeast(0),
            "barcode" to product.barcode.trim().take(80),
            "imagePath" to "",
            "imageUrl" to safeImageUrl,
            "imageBase64" to safeImageBase64,
            "packSize" to product.packSize.coerceIn(1, 10000),
            "packPrice" to product.packPrice.coerceAtLeast(0.0),
            "purchasePackSize" to product.purchasePackSize.coerceIn(1, 10000),
            "purchasePackPrice" to product.purchasePackPrice.coerceAtLeast(0.0),
            "purchaseUnitLabel" to product.purchaseUnitLabel.trim().take(30).ifBlank { "حبة" },
            "categoryId" to product.categoryId.trim().take(128),
            "unit" to product.unit.trim().take(30).ifBlank { "حبة" },
            "description" to product.description.trim().take(200),
            "isAvailableForSale" to product.isAvailableForSale,
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    fun productCostCreateMap(wholesalePrice: Double): Map<String, Any> = mapOf(
        "wholesalePrice" to wholesalePrice.coerceAtLeast(0.0),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun productCostUpdateMap(wholesalePrice: Double): Map<String, Any> = mapOf(
        "wholesalePrice" to wholesalePrice.coerceAtLeast(0.0),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    // -------------------------------------------------------------------------
    // Stock Adjustment Audit Log (Manager-Only Read/Create; Immutable)
    // -------------------------------------------------------------------------
    fun DocumentSnapshot.toStockAdjustment(): StockAdjustment? {
        if (!exists()) return null
        val productName = strVal("productName").trim()
        if (productName.isBlank()) return null
        return StockAdjustment(
            id = id,
            productId = longVal("productId"),
            productDocId = strVal("productDocId"),
            productName = productName,
            previousQuantity = intVal("previousQuantity"),
            newQuantity = intVal("newQuantity"),
            delta = intVal("delta"),
            adjustedByUid = strVal("adjustedByUid"),
            adjustedByName = strVal("adjustedByName", "المدير"),
            reason = strVal("reason"),
            createdAtMillis = longVal("createdAtMillis", timestampMillis("createdAt"))
        )
    }

    fun stockAdjustmentCreateMap(
        productId: Long,
        productDocId: String,
        productName: String,
        previousQuantity: Int,
        newQuantity: Int,
        adjustedByUid: String,
        adjustedByName: String,
        reason: String,
        createdAtMillis: Long
    ): Map<String, Any> {
        val prev = previousQuantity.coerceAtLeast(0)
        val next = newQuantity.coerceAtLeast(0)
        return mapOf(
            "productId" to productId.coerceAtLeast(0L),
            "productDocId" to productDocId.trim().take(128),
            "productName" to productName.trim().take(150).ifBlank { "منتج" },
            "previousQuantity" to prev,
            "newQuantity" to next,
            "delta" to (next - prev),
            "adjustedByUid" to adjustedByUid.trim().take(128),
            "adjustedByName" to adjustedByName.trim().take(120).ifBlank { "المدير" },
            "reason" to reason.trim().take(200),
            "createdAtMillis" to createdAtMillis.coerceAtLeast(1L),
            "createdAt" to FieldValue.serverTimestamp()
        )
    }

    // -------------------------------------------------------------------------
    // Sale (Manager-Only Read/Delete; Member Create)
    // -------------------------------------------------------------------------
    fun DocumentSnapshot.toSaleEntity(): SaleEntity? {
        val productName = strVal("productName")
        if (productName.isBlank()) return null
        val total = doubleVal("totalAmount")
        val rawStatus = strVal("status").trim().lowercase()
        val isCancelled = boolVal("isCancelled", false) || rawStatus == "cancelled" || rawStatus == "canceled"
        val isReturned = boolVal("isReturned", false) || rawStatus == "returned"
        val resolvedStatus = when {
            isReturned -> SaleEntity.STATUS_RETURNED
            isCancelled -> SaleEntity.STATUS_CANCELLED
            else -> SaleEntity.STATUS_COMPLETED
        }
        val paymentMethod = SaleEntity.normalizePaymentMethod(strVal("paymentMethod", SaleEntity.PAYMENT_CASH))
        val debtAmt = doubleVal("debtAmount", 0.0).coerceAtLeast(0.0)
        val cashAmt = doubleVal("cashAmount", 0.0).coerceAtLeast(0.0)
        val effectiveDebt = if (paymentMethod == SaleEntity.PAYMENT_DEBT || debtAmt > 0.0) {
            if (debtAmt > 0.0) debtAmt.coerceAtMost(total) else (total - cashAmt).coerceAtLeast(0.0)
        } else {
            0.0
        }
        val effectiveCash = if (cashAmt > 0.0) {
            cashAmt.coerceAtMost(total)
        } else {
            (total - effectiveDebt).coerceAtLeast(0.0)
        }
        return SaleEntity(
            id = docIdToLong(id),
            productId = longVal("productId"),
            productName = productName,
            quantitySold = intVal("quantitySold", 1),
            unitWholesalePrice = doubleVal("unitWholesalePrice"),
            unitRetailPrice = doubleVal("unitRetailPrice"),
            totalAmount = total,
            totalProfit = doubleVal("totalProfit"),
            cashierName = strVal("cashierName", "الكاشير"),
            soldAt = longVal("soldAt", timestampMillis("createdAt")),
            priceType = SaleEntity.normalizePriceType(strVal("priceType", SaleEntity.PRICE_TYPE_RETAIL)),
            cashierUid = strVal("cashierUid").ifBlank { strVal("cashierId") },
            paymentMethod = paymentMethod,
            cashAmount = effectiveCash,
            debtAmount = effectiveDebt,
            customerName = strVal("customerName"),
            customerPhone = strVal("customerPhone"),
            status = resolvedStatus
        )
    }

    fun saleCreateMap(sale: SaleEntity, cashierUid: String): Map<String, Any> {
        val normalizedMethod = SaleEntity.normalizePaymentMethod(sale.paymentMethod)
        val safeTotal = sale.totalAmount.coerceAtLeast(0.0)
        val safeDebt = if (normalizedMethod == SaleEntity.PAYMENT_DEBT || sale.debtAmount > 0.0) {
            sale.effectiveDebtAmount.coerceIn(0.0, safeTotal)
        } else {
            0.0
        }
        val safeCash = (safeTotal - safeDebt).coerceAtLeast(0.0)
        val normalizedStatus = if (sale.isReturnedOrCancelled) sale.status.lowercase() else SaleEntity.STATUS_COMPLETED
        return mapOf(
            "productId" to sale.productId.coerceAtLeast(0L),
            "productName" to sale.productName.trim().take(150),
            "quantitySold" to sale.quantitySold.coerceAtLeast(1),
            "unitWholesalePrice" to sale.unitWholesalePrice.coerceAtLeast(0.0),
            "unitRetailPrice" to sale.unitRetailPrice.coerceAtLeast(0.0),
            "totalAmount" to safeTotal,
            "totalProfit" to sale.totalProfit,
            "priceType" to SaleEntity.normalizePriceType(sale.priceType),
            "cashierName" to sale.cashierName.trim().take(120).ifBlank { "الكاشير" },
            "cashierUid" to cashierUid,
            "cashierId" to cashierUid,
            "paymentMethod" to normalizedMethod,
            "cashAmount" to safeCash,
            "debtAmount" to safeDebt,
            "customerName" to sale.customerName.trim().take(120),
            "customerPhone" to sale.customerPhone.trim().take(40),
            "status" to normalizedStatus,
            "soldAt" to sale.soldAt.coerceAtLeast(1L),
            "createdAt" to FieldValue.serverTimestamp()
        )
    }

    // -------------------------------------------------------------------------
    // Invoice + Embedded Items (Profit-Free Receipt Isolated Per Cashier)
    // -------------------------------------------------------------------------
    fun DocumentSnapshot.toInvoiceWithItems(): InvoiceWithItems? {
        val invoiceNumber = strVal("invoiceNumber")
        if (invoiceNumber.isBlank()) return null
        val invoiceId = docIdToLong(id)
        val total = doubleVal("totalAmount")
        val method = SaleEntity.normalizePaymentMethod(strVal("paymentMethod", "CASH"))
        val rawDebt = doubleVal("debtAmount", 0.0).coerceAtLeast(0.0)
        val rawCash = doubleVal("cashPaidAmount", 0.0).coerceAtLeast(0.0)
        val effectiveDebt = if (method == SaleEntity.PAYMENT_DEBT || rawDebt > 0.0) {
            if (rawDebt > 0.0) rawDebt.coerceAtMost(total) else (total - rawCash).coerceAtLeast(0.0)
        } else {
            0.0
        }
        val effectiveCash = if (rawCash > 0.0) rawCash.coerceAtMost(total) else (total - effectiveDebt).coerceAtLeast(0.0)
        val invoice = InvoiceEntity(
            id = invoiceId,
            invoiceNumber = invoiceNumber,
            customerName = strVal("customerName"),
            paymentMethod = method,
            subtotal = doubleVal("subtotal"),
            discount = doubleVal("discount"),
            totalAmount = total,
            totalProfit = 0.0,
            itemCount = intVal("itemCount", 1),
            cashierName = strVal("cashierName", "الكاشير"),
            cashierUid = strVal("cashierUid").ifBlank { strVal("cashierId") },
            notes = strVal("notes"),
            createdAt = longVal("createdAtMillis", timestampMillis("createdAt")),
            customerPhone = strVal("customerPhone"),
            cashPaidAmount = effectiveCash,
            debtAmount = effectiveDebt
        )

        val rawItems = get("items") as? List<*> ?: emptyList<Any>()
        val items = rawItems.mapIndexedNotNull { idx, entry ->
            val map = entry as? Map<*, *> ?: return@mapIndexedNotNull null
            InvoiceItemEntity(
                id = (invoiceId * 100L) + idx + 1L,
                invoiceId = invoiceId,
                productId = (map["productId"] as? Number)?.toLong() ?: 0L,
                productName = (map["productName"] as? String).orEmpty(),
                quantity = (map["quantity"] as? Number)?.toInt() ?: 1,
                unitWholesalePrice = 0.0,
                unitRetailPrice = (map["unitRetailPrice"] as? Number)?.toDouble() ?: 0.0,
                lineTotal = (map["lineTotal"] as? Number)?.toDouble() ?: 0.0,
                lineProfit = 0.0
            )
        }
        return InvoiceWithItems(invoice = invoice, items = items)
    }

    /**
     * Profit-free invoice payload (excludes wholesalePrice and totalProfit so
     * Cashier can view own receipt history without accessing any cost or profit data).
     */
    fun invoiceCreateMap(
        invoice: InvoiceEntity,
        items: List<InvoiceItemEntity>,
        cashierUid: String
    ): Map<String, Any> {
        val itemMaps = items.take(50).map { line ->
            mapOf(
                "productId" to line.productId.coerceAtLeast(0L),
                "productName" to line.productName.trim().take(150),
                "quantity" to line.quantity.coerceAtLeast(1),
                "unitRetailPrice" to line.unitRetailPrice.coerceAtLeast(0.0),
                "lineTotal" to line.lineTotal.coerceAtLeast(0.0)
            )
        }
        val method = SaleEntity.normalizePaymentMethod(invoice.paymentMethod)
        val safeTotal = invoice.totalAmount.coerceAtLeast(0.0)
        val safeDebt = if (method == SaleEntity.PAYMENT_DEBT) {
            invoice.effectiveDebtAmount.coerceIn(0.0, safeTotal)
        } else {
            0.0
        }
        val safeCash = (safeTotal - safeDebt).coerceAtLeast(0.0)
        return mapOf(
            "invoiceNumber" to invoice.invoiceNumber.trim().take(60),
            "customerName" to invoice.customerName.trim().take(120),
            "customerPhone" to invoice.customerPhone.trim().take(40),
            "paymentMethod" to method,
            "cashPaidAmount" to safeCash,
            "debtAmount" to safeDebt,
            "subtotal" to invoice.subtotal.coerceAtLeast(0.0),
            "discount" to invoice.discount.coerceAtLeast(0.0),
            "totalAmount" to safeTotal,
            "itemCount" to invoice.itemCount.coerceAtLeast(1),
            "cashierName" to invoice.cashierName.trim().take(120).ifBlank { "الكاشير" },
            "cashierUid" to cashierUid,
            "cashierId" to cashierUid,
            "notes" to invoice.notes.trim().take(500),
            "items" to itemMaps,
            "createdAtMillis" to invoice.createdAt.coerceAtLeast(1L),
            "createdAt" to FieldValue.serverTimestamp()
        )
    }

    // -------------------------------------------------------------------------
    // Cash Handovers (Cashier -> Manager Approval Flow)
    // -------------------------------------------------------------------------
    fun DocumentSnapshot.toCashHandover(): CashHandover? {
        if (!exists()) return null
        val uid = strVal("cashierUid").ifBlank { strVal("cashierId") }
        val amount = doubleVal("amount", 0.0)
        if (uid.isBlank() || amount <= 0.0) return null
        val reviewedMillis = longVal("reviewedAtMillis", 0L).takeIf { it > 0L }
        return CashHandover(
            id = id,
            cashierUid = uid,
            cashierName = strVal("cashierName", "الكاشير"),
            amount = amount,
            notes = strVal("notes"),
            status = CashHandoverStatus.fromFirestoreKey(strVal("status", "pending")),
            reviewedByUid = strVal("reviewedByUid"),
            reviewedByName = strVal("reviewedByName"),
            rejectionReason = strVal("rejectionReason"),
            createdAtMillis = longVal("createdAtMillis", timestampMillis("createdAt")),
            reviewedAtMillis = reviewedMillis
        )
    }

    fun cashHandoverCreateMap(
        cashierUid: String,
        cashierName: String,
        amount: Double,
        notes: String,
        createdAtMillis: Long
    ): Map<String, Any> = mapOf(
        "cashierUid" to cashierUid,
        "cashierId" to cashierUid,
        "cashierName" to cashierName.trim().take(120).ifBlank { "الكاشير" },
        "amount" to amount.coerceAtLeast(0.01),
        "notes" to notes.trim().take(500),
        "status" to CashHandoverStatus.PENDING.firestoreKey,
        "reviewedByUid" to "",
        "reviewedByName" to "",
        "rejectionReason" to "",
        "createdAtMillis" to createdAtMillis.coerceAtLeast(1L),
        "reviewedAtMillis" to 0L,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun cashHandoverReviewUpdateMap(
        status: CashHandoverStatus,
        managerUid: String,
        managerName: String,
        rejectionReason: String,
        reviewedAtMillis: Long
    ): Map<String, Any> = mapOf(
        "status" to status.firestoreKey,
        "reviewedByUid" to managerUid,
        "reviewedByName" to managerName.trim().take(120).ifBlank { "المدير" },
        "rejectionReason" to rejectionReason.trim().take(300),
        "reviewedAtMillis" to reviewedAtMillis.coerceAtLeast(1L),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    // -------------------------------------------------------------------------
    // Customer Debt & Debt Payments
    // -------------------------------------------------------------------------
    fun DocumentSnapshot.toDebtEntity(): DebtEntity? {
        val customerName = strVal("customerName")
        if (customerName.isBlank()) return null
        val lastPaid = longVal("lastPaidAt", 0L)
        return DebtEntity(
            id = docIdToLong(id),
            customerName = customerName,
            amount = doubleVal("amount"),
            dueDateMillis = longVal("dueDateMillis"),
            notes = strVal("notes"),
            isPaid = boolVal("isPaid"),
            createdAt = longVal("createdAtMillis", timestampMillis("createdAt")),
            paidAmount = doubleVal("paidAmount"),
            lastPaymentMethod = strVal("lastPaymentMethod"),
            lastPaidAt = lastPaid.takeIf { it > 0L },
            customerPhone = strVal("customerPhone"),
            soldByCashierUid = strVal("soldByCashierUid"),
            soldByCashierName = strVal("soldByCashierName"),
            itemsSummary = strVal("itemsSummary"),
            initialCashPaid = doubleVal("initialCashPaid", 0.0).coerceAtLeast(0.0),
            originalTotal = doubleVal("originalTotal", 0.0).coerceAtLeast(0.0)
        )
    }

    fun debtCreateMap(debt: DebtEntity): Map<String, Any> = mapOf(
        "customerName" to debt.customerName.trim().take(120),
        "customerPhone" to debt.customerPhone.trim().take(40),
        "amount" to debt.amount.coerceAtLeast(0.01),
        "dueDateMillis" to debt.dueDateMillis.coerceAtLeast(1L),
        "notes" to debt.notes.trim().take(500),
        "isPaid" to debt.isPaid,
        "paidAmount" to debt.paidAmount.coerceAtLeast(0.0),
        "lastPaymentMethod" to debt.lastPaymentMethod.trim().take(40),
        "lastPaidAt" to (debt.lastPaidAt ?: 0L).coerceAtLeast(0L),
        "soldByCashierUid" to debt.soldByCashierUid.trim().take(128),
        "soldByCashierName" to debt.soldByCashierName.trim().take(120),
        "itemsSummary" to debt.itemsSummary.trim().take(500),
        "initialCashPaid" to debt.initialCashPaid.coerceAtLeast(0.0),
        "originalTotal" to debt.effectiveOriginalTotal.coerceAtLeast(0.0),
        "createdAtMillis" to debt.createdAt.coerceAtLeast(1L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun debtUpdateMap(debt: DebtEntity): Map<String, Any> = mapOf(
        "customerName" to debt.customerName.trim().take(120),
        "customerPhone" to debt.customerPhone.trim().take(40),
        "amount" to debt.amount.coerceAtLeast(0.01),
        "dueDateMillis" to debt.dueDateMillis.coerceAtLeast(1L),
        "notes" to debt.notes.trim().take(500),
        "isPaid" to debt.isPaid,
        "paidAmount" to debt.paidAmount.coerceAtLeast(0.0),
        "lastPaymentMethod" to debt.lastPaymentMethod.trim().take(40),
        "lastPaidAt" to (debt.lastPaidAt ?: 0L).coerceAtLeast(0L),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    /**
     * Cashier-allowed debt payment update (strictly matches Firestore cashier rule:
     * only payment progress fields, never tampering with customerName or debt amount).
     */
    fun debtPaymentProgressUpdateMap(
        paidAmount: Double,
        isPaid: Boolean,
        lastPaymentMethod: String,
        lastPaidAt: Long
    ): Map<String, Any> = mapOf(
        "paidAmount" to paidAmount.coerceAtLeast(0.0),
        "isPaid" to isPaid,
        "lastPaymentMethod" to lastPaymentMethod.trim().take(40),
        "lastPaidAt" to lastPaidAt.coerceAtLeast(0L),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun DocumentSnapshot.toDebtPaymentEntity(): DebtPaymentEntity? {
        val customerName = strVal("customerName")
        if (customerName.isBlank()) return null
        return DebtPaymentEntity(
            id = docIdToLong(id),
            debtId = longVal("debtId"),
            customerName = customerName,
            amountPaid = doubleVal("amountPaid"),
            paymentMethod = strVal("paymentMethod", "CASH"),
            referenceNumber = strVal("referenceNumber"),
            notes = strVal("notes"),
            paidAt = longVal("paidAt", timestampMillis("createdAt")),
            receivedByUid = strVal("receivedByUid"),
            receivedByName = strVal("receivedByName")
        )
    }

    fun debtPaymentCreateMap(payment: DebtPaymentEntity): Map<String, Any> = mapOf(
        "debtId" to payment.debtId.coerceAtLeast(1L),
        "customerName" to payment.customerName.trim().take(120),
        "amountPaid" to payment.amountPaid.coerceAtLeast(0.01),
        "paymentMethod" to payment.paymentMethod.trim().take(40).ifBlank { "CASH" },
        "referenceNumber" to payment.referenceNumber.trim().take(100),
        "notes" to payment.notes.trim().take(500),
        "receivedByUid" to payment.receivedByUid.trim().take(128),
        "receivedByName" to payment.receivedByName.trim().take(120),
        "paidAt" to payment.paidAt.coerceAtLeast(1L),
        "createdAt" to FieldValue.serverTimestamp()
    )

    // -------------------------------------------------------------------------
    // Closed Cashier Statements (Immutable Shift Closings)
    // -------------------------------------------------------------------------
    fun DocumentSnapshot.toClosedCashierStatement(): ClosedCashierStatement? {
        if (!exists()) return null
        val cashierName = strVal("cashierName")
        if (cashierName.isBlank()) return null
        val rawNames = get("debtCustomerNames") as? List<*> ?: emptyList<Any>()
        val customerNames = rawNames.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotEmpty) }
        return ClosedCashierStatement(
            id = id,
            cashierUid = strVal("cashierUid"),
            cashierName = cashierName,
            periodKey = strVal("periodKey", CashierStatementPeriod.SHIFT.name),
            periodLabel = strVal("periodLabel", CashierStatementPeriod.SHIFT.arabicLabel),
            periodStartMillis = longVal("periodStartMillis"),
            periodEndMillis = longVal("periodEndMillis"),
            operationsCount = intVal("operationsCount"),
            totalSalesAmount = doubleVal("totalSalesAmount"),
            totalProfitAmount = doubleVal("totalProfitAmount"),
            cashSalesAmount = doubleVal("cashSalesAmount"),
            debtSalesCount = intVal("debtSalesCount"),
            debtSalesTotal = doubleVal("debtSalesTotal"),
            debtCustomerNames = customerNames,
            collectedDebtPaymentsCount = intVal("collectedDebtPaymentsCount"),
            collectedDebtPaymentsTotal = doubleVal("collectedDebtPaymentsTotal"),
            returnsCount = intVal("returnsCount"),
            returnsAmount = doubleVal("returnsAmount"),
            cashRefundsFromReturns = doubleVal("cashRefundsFromReturns"),
            exchangeCashPaidByCustomers = doubleVal("exchangeCashPaidByCustomers"),
            netSalesAmount = doubleVal("netSalesAmount"),
            expectedHandoverCash = doubleVal("expectedHandoverCash"),
            actualReceivedCash = doubleVal("actualReceivedCash"),
            varianceAmount = doubleVal("varianceAmount"),
            varianceStatus = strVal("varianceStatus", CashVarianceStatus.MATCHED.name),
            notes = strVal("notes"),
            closedByUid = strVal("closedByUid"),
            closedByName = strVal("closedByName"),
            closedAtMillis = longVal("closedAtMillis", timestampMillis("createdAt"))
        )
    }

    fun closedCashierStatementCreateMap(statement: ClosedCashierStatement): Map<String, Any> {
        val safePeriodKey = CashierStatementPeriod.entries
            .firstOrNull { it.name.equals(statement.periodKey, ignoreCase = true) }?.name
            ?: CashierStatementPeriod.SHIFT.name
        val safeVariance = CashVarianceStatus.entries
            .firstOrNull { it.name.equals(statement.varianceStatus, ignoreCase = true) }?.name
            ?: CashVarianceStatus.MATCHED.name
        val safeStart = statement.periodStartMillis.coerceAtLeast(0L)
        val safeEnd = statement.periodEndMillis.coerceAtLeast(safeStart)
        return mapOf(
            "cashierUid" to statement.cashierUid.trim().take(128),
            "cashierName" to statement.cashierName.trim().take(120).ifBlank { "الكاشير" },
            "periodKey" to safePeriodKey,
            "periodLabel" to statement.periodLabel.trim().take(60).ifBlank { "وردية" },
            "periodStartMillis" to safeStart,
            "periodEndMillis" to safeEnd,
            "operationsCount" to statement.operationsCount.coerceAtLeast(0),
            "totalSalesAmount" to statement.totalSalesAmount.coerceAtLeast(0.0),
            "totalProfitAmount" to statement.totalProfitAmount,
            "cashSalesAmount" to statement.cashSalesAmount.coerceAtLeast(0.0),
            "debtSalesCount" to statement.debtSalesCount.coerceAtLeast(0),
            "debtSalesTotal" to statement.debtSalesTotal.coerceAtLeast(0.0),
            "debtCustomerNames" to statement.debtCustomerNames.map { it.trim().take(120) }.filter { it.isNotEmpty() }.take(200),
            "collectedDebtPaymentsCount" to statement.collectedDebtPaymentsCount.coerceAtLeast(0),
            "collectedDebtPaymentsTotal" to statement.collectedDebtPaymentsTotal.coerceAtLeast(0.0),
            "returnsCount" to statement.returnsCount.coerceAtLeast(0),
            "returnsAmount" to statement.returnsAmount.coerceAtLeast(0.0),
            "cashRefundsFromReturns" to statement.cashRefundsFromReturns.coerceAtLeast(0.0),
            "exchangeCashPaidByCustomers" to statement.exchangeCashPaidByCustomers.coerceAtLeast(0.0),
            "netSalesAmount" to statement.netSalesAmount.coerceAtLeast(0.0),
            "expectedHandoverCash" to statement.expectedHandoverCash.coerceAtLeast(0.0),
            "actualReceivedCash" to statement.actualReceivedCash.coerceAtLeast(0.0),
            "varianceAmount" to statement.varianceAmount,
            "varianceStatus" to safeVariance,
            "notes" to statement.notes.trim().take(500),
            "closedByUid" to statement.closedByUid.trim().take(128),
            "closedByName" to statement.closedByName.trim().take(120).ifBlank { "المدير" },
            "closedAtMillis" to statement.closedAtMillis.coerceAtLeast(1L),
            "createdAt" to FieldValue.serverTimestamp()
        )
    }

    // -------------------------------------------------------------------------
    // Supplier, Supplier Debt & Supplier Payments (Manager-Only)
    // -------------------------------------------------------------------------
    fun DocumentSnapshot.toSupplierEntity(): SupplierEntity? {
        val name = strVal("name")
        if (name.isBlank()) return null
        return SupplierEntity(
            id = docIdToLong(id),
            name = name,
            phone = strVal("phone"),
            category = strVal("category"),
            notes = strVal("notes"),
            createdAt = longVal("createdAtMillis", timestampMillis("createdAt"))
        )
    }

    fun supplierCreateMap(supplier: SupplierEntity): Map<String, Any> = mapOf(
        "name" to supplier.name.trim().take(120),
        "phone" to supplier.phone.trim().take(40),
        "category" to supplier.category.trim().take(80),
        "notes" to supplier.notes.trim().take(500),
        "createdAtMillis" to supplier.createdAt.coerceAtLeast(1L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun supplierUpdateMap(supplier: SupplierEntity): Map<String, Any> = mapOf(
        "name" to supplier.name.trim().take(120),
        "phone" to supplier.phone.trim().take(40),
        "category" to supplier.category.trim().take(80),
        "notes" to supplier.notes.trim().take(500),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun DocumentSnapshot.toSupplierDebtEntity(): SupplierDebtEntity? {
        val supplierName = strVal("supplierName")
        val description = strVal("description")
        if (supplierName.isBlank() || description.isBlank()) return null
        val lastPaid = longVal("lastPaidAt", 0L)
        return SupplierDebtEntity(
            id = docIdToLong(id),
            supplierId = longVal("supplierId"),
            supplierName = supplierName,
            description = description,
            totalAmount = doubleVal("totalAmount"),
            paidAmount = doubleVal("paidAmount"),
            dueDateMillis = longVal("dueDateMillis"),
            isSettled = boolVal("isSettled"),
            lastPaymentMethod = strVal("lastPaymentMethod"),
            lastPaidAt = lastPaid.takeIf { it > 0L },
            notes = strVal("notes"),
            createdAt = longVal("createdAtMillis", timestampMillis("createdAt"))
        )
    }

    fun supplierDebtCreateMap(debt: SupplierDebtEntity): Map<String, Any> = mapOf(
        "supplierId" to debt.supplierId.coerceAtLeast(1L),
        "supplierName" to debt.supplierName.trim().take(120),
        "description" to debt.description.trim().take(200),
        "totalAmount" to debt.totalAmount.coerceAtLeast(0.01),
        "paidAmount" to debt.paidAmount.coerceAtLeast(0.0),
        "dueDateMillis" to debt.dueDateMillis.coerceAtLeast(1L),
        "isSettled" to debt.isSettled,
        "lastPaymentMethod" to debt.lastPaymentMethod.trim().take(40),
        "lastPaidAt" to (debt.lastPaidAt ?: 0L).coerceAtLeast(0L),
        "notes" to debt.notes.trim().take(500),
        "createdAtMillis" to debt.createdAt.coerceAtLeast(1L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun supplierDebtUpdateMap(debt: SupplierDebtEntity): Map<String, Any> = mapOf(
        "supplierName" to debt.supplierName.trim().take(120),
        "description" to debt.description.trim().take(200),
        "totalAmount" to debt.totalAmount.coerceAtLeast(0.01),
        "paidAmount" to debt.paidAmount.coerceAtLeast(0.0),
        "dueDateMillis" to debt.dueDateMillis.coerceAtLeast(1L),
        "isSettled" to debt.isSettled,
        "lastPaymentMethod" to debt.lastPaymentMethod.trim().take(40),
        "lastPaidAt" to (debt.lastPaidAt ?: 0L).coerceAtLeast(0L),
        "notes" to debt.notes.trim().take(500),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun DocumentSnapshot.toSupplierPaymentEntity(): SupplierPaymentEntity? {
        val supplierName = strVal("supplierName")
        if (supplierName.isBlank()) return null
        return SupplierPaymentEntity(
            id = docIdToLong(id),
            supplierId = longVal("supplierId"),
            supplierDebtId = longVal("supplierDebtId"),
            supplierName = supplierName,
            amountPaid = doubleVal("amountPaid"),
            paymentMethod = strVal("paymentMethod", "CASH"),
            referenceNumber = strVal("referenceNumber"),
            notes = strVal("notes"),
            paidAt = longVal("paidAt", timestampMillis("createdAt"))
        )
    }

    fun supplierPaymentCreateMap(payment: SupplierPaymentEntity): Map<String, Any> = mapOf(
        "supplierId" to payment.supplierId.coerceAtLeast(1L),
        "supplierDebtId" to payment.supplierDebtId.coerceAtLeast(1L),
        "supplierName" to payment.supplierName.trim().take(120),
        "amountPaid" to payment.amountPaid.coerceAtLeast(0.01),
        "paymentMethod" to payment.paymentMethod.trim().take(40).ifBlank { "CASH" },
        "referenceNumber" to payment.referenceNumber.trim().take(100),
        "notes" to payment.notes.trim().take(500),
        "paidAt" to payment.paidAt.coerceAtLeast(1L),
        "createdAt" to FieldValue.serverTimestamp()
    )

    // -------------------------------------------------------------------------
    // Purchase Invoices History (Manager-Only)
    // -------------------------------------------------------------------------
    @Suppress("UNCHECKED_CAST")
    fun DocumentSnapshot.toPurchaseInvoiceRecord(): PurchaseInvoiceRecord? {
        if (!exists()) return null
        val rawItems = get("items") as? List<*> ?: emptyList<Any>()
        val items = rawItems.mapNotNull { entry ->
            val m = entry as? Map<*, *> ?: return@mapNotNull null
            val name = (m["name"] as? String)?.trim().orEmpty()
            if (name.isEmpty()) return@mapNotNull null
            PurchaseInvoiceSavedLine(
                name = name,
                quantity = (m["quantity"] as? Number)?.toInt() ?: 1,
                purchaseUnit = (m["purchaseUnit"] as? String)?.trim().orEmpty().ifBlank { PurchaseUnit.PIECE.storageKey },
                purchaseUnitLabel = (m["purchaseUnitLabel"] as? String)?.trim().orEmpty().ifBlank { PurchaseUnit.PIECE.shortLabel },
                unitsPerPack = ((m["unitsPerPack"] as? Number)?.toInt() ?: 1).coerceAtLeast(1),
                purchaseUnitPrice = (m["purchaseUnitPrice"] as? Number)?.toDouble() ?: 0.0,
                lineTotal = (m["lineTotal"] as? Number)?.toDouble() ?: 0.0,
                wholesaleUnitCost = (m["wholesaleUnitCost"] as? Number)?.toDouble() ?: 0.0,
                retailPrice = (m["retailPrice"] as? Number)?.toDouble() ?: 0.0,
                category = (m["category"] as? String)?.trim().orEmpty(),
                addedUnits = ((m["addedUnits"] as? Number)?.toInt() ?: 1).coerceAtLeast(1),
                barcode = (m["barcode"] as? String)?.trim().orEmpty(),
                matchedExisting = m["matchedExisting"] as? Boolean ?: false
            )
        }
        val imageBase64 = sanitizeImageBase64(strVal("imageBase64")).ifBlank { null }
        return PurchaseInvoiceRecord(
            id = id,
            supplierName = strVal("supplierName"),
            invoiceDateMillis = longVal("invoiceDateMillis", timestampMillis("createdAt")),
            entryMode = strVal("entryMode", PurchaseInvoiceEntryMode.MANUAL.storageKey),
            declaredTotal = doubleVal("declaredTotal", 0.0).coerceAtLeast(0.0),
            computedTotal = doubleVal("computedTotal", 0.0).coerceAtLeast(0.0),
            totalMismatchConfirmed = boolVal("totalMismatchConfirmed", false),
            imageBase64 = imageBase64,
            itemsCount = intVal("itemsCount", items.size).coerceAtLeast(items.size),
            totalUnitsAdded = intVal("totalUnitsAdded", items.sumOf { it.addedUnits }).coerceAtLeast(0),
            items = items,
            createdByUid = strVal("createdByUid"),
            createdByName = strVal("createdByName", "المدير"),
            createdAtMillis = longVal("createdAtMillis", timestampMillis("createdAt"))
        )
    }

    fun purchaseInvoiceCreateMap(
        record: PurchaseInvoiceRecord,
        createdByUid: String,
        createdByName: String
    ): Map<String, Any> {
        val safeItems = record.items.take(200).map { line ->
            mapOf(
                "name" to line.name.trim().take(150),
                "quantity" to line.quantity.coerceAtLeast(1),
                "purchaseUnit" to line.purchaseUnit.trim().take(20).ifBlank { PurchaseUnit.PIECE.storageKey },
                "purchaseUnitLabel" to line.purchaseUnitLabel.trim().take(30).ifBlank { PurchaseUnit.PIECE.shortLabel },
                "unitsPerPack" to line.unitsPerPack.coerceIn(1, 10000),
                "purchaseUnitPrice" to line.purchaseUnitPrice.coerceAtLeast(0.0),
                "lineTotal" to line.lineTotal.coerceAtLeast(0.0),
                "wholesaleUnitCost" to line.wholesaleUnitCost.coerceAtLeast(0.0),
                "retailPrice" to line.retailPrice.coerceAtLeast(0.0),
                "category" to line.category.trim().take(60),
                "addedUnits" to line.addedUnits.coerceAtLeast(1),
                "barcode" to line.barcode.trim().take(80),
                "matchedExisting" to line.matchedExisting
            )
        }
        val safeImageBase64 = sanitizeImageBase64(record.imageBase64)
        val map = linkedMapOf<String, Any>(
            "supplierName" to record.supplierName.trim().take(120),
            "invoiceDateMillis" to record.invoiceDateMillis.coerceAtLeast(1L),
            "entryMode" to record.entryModeEnum.storageKey,
            "declaredTotal" to record.declaredTotal.coerceAtLeast(0.0),
            "computedTotal" to record.computedTotal.coerceAtLeast(0.0),
            "totalMismatchConfirmed" to record.totalMismatchConfirmed,
            "itemsCount" to safeItems.size.coerceAtLeast(1),
            "totalUnitsAdded" to record.totalUnitsAdded.coerceAtLeast(1),
            "items" to safeItems,
            "createdByUid" to createdByUid,
            "createdByName" to createdByName.trim().take(120).ifBlank { "المدير" },
            "createdAtMillis" to record.createdAtMillis.coerceAtLeast(1L),
            "createdAt" to FieldValue.serverTimestamp()
        )
        if (safeImageBase64.isNotEmpty()) {
            map["imageBase64"] = safeImageBase64
        }
        return map
    }

    // -------------------------------------------------------------------------
    // Manager-Only Inventory Reconciliation (Monthly/Annual Stocktaking)
    // -------------------------------------------------------------------------
    @Suppress("UNCHECKED_CAST")
    fun DocumentSnapshot.toInventoryReconciliationRecord(): InventoryReconciliationRecord? {
        if (!exists()) return null
        val rawItems = get("items") as? List<Map<String, Any?>> ?: emptyList()
        val items = rawItems.mapNotNull { entry ->
            val name = (entry["productName"] as? String)?.trim().orEmpty()
            val productId = (entry["productId"] as? Number)?.toLong() ?: 0L
            if (name.isBlank() && productId <= 0L) return@mapNotNull null
            val actualRaw = entry["actualQuantity"]
            val actualQty = if (actualRaw is Number) actualRaw.toInt().coerceAtLeast(0) else null
            ReconciliationLineItem(
                productId = productId,
                productDocId = (entry["productDocId"] as? String)?.trim().orEmpty(),
                productName = name,
                barcode = (entry["barcode"] as? String)?.trim().orEmpty(),
                categoryId = (entry["categoryId"] as? String)?.trim().orEmpty(),
                categoryLabel = (entry["categoryLabel"] as? String)?.trim().orEmpty(),
                systemQuantity = ((entry["systemQuantity"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                actualQuantity = actualQty,
                unitCost = ((entry["unitCost"] as? Number)?.toDouble() ?: 0.0).coerceAtLeast(0.0)
            )
        }
        val summary = ReconciliationSummary(
            totalProductsCount = intVal("totalProductsCount", items.size).coerceAtLeast(0),
            countedProductsCount = intVal("countedProductsCount", items.count { it.isCounted }).coerceAtLeast(0),
            uncountedProductsCount = intVal("uncountedProductsCount", items.count { !it.isCounted }).coerceAtLeast(0),
            totalInventoryCostValue = doubleVal("totalInventoryCostValue", 0.0).coerceAtLeast(0.0),
            shortageCount = intVal("shortageCount", 0).coerceAtLeast(0),
            shortageValue = doubleVal("shortageValue", 0.0).coerceAtMost(0.0),
            surplusCount = intVal("surplusCount", 0).coerceAtLeast(0),
            surplusValue = doubleVal("surplusValue", 0.0).coerceAtLeast(0.0),
            matchedCount = intVal("matchedCount", 0).coerceAtLeast(0),
            netDifferenceValue = doubleVal("netDifferenceValue", 0.0)
        )
        return InventoryReconciliationRecord(
            id = id,
            periodType = strVal("periodType", ReconciliationPeriodType.MONTHLY.storageKey),
            year = intVal("year", 2026),
            month = intVal("month", 0),
            status = strVal("status", ReconciliationStatus.DRAFT.storageKey),
            summary = summary,
            items = items,
            createdByUid = strVal("createdByUid"),
            createdByName = strVal("createdByName", "المدير"),
            updatedAtMillis = longVal("updatedAtMillis", timestampMillis("updatedAt")),
            approvedByUid = strVal("approvedByUid"),
            approvedByName = strVal("approvedByName"),
            approvedAtMillis = longVal("approvedAtMillis", 0L)
        )
    }

    fun inventoryReconciliationWriteMap(
        record: InventoryReconciliationRecord,
        actorUid: String,
        actorName: String,
        nowMillis: Long
    ): Map<String, Any> {
        val safeItems = record.items.take(1000).map { item ->
            val m = linkedMapOf<String, Any>(
                "productId" to item.productId,
                "productDocId" to item.productDocId.trim().take(128),
                "productName" to item.productName.trim().take(150),
                "barcode" to item.barcode.trim().take(80),
                "categoryId" to item.categoryId.trim().take(128),
                "categoryLabel" to item.categoryLabel.trim().take(60),
                "systemQuantity" to item.systemQuantity.coerceAtLeast(0),
                "unitCost" to item.unitCost.coerceAtLeast(0.0)
            )
            if (item.actualQuantity != null) {
                m["actualQuantity"] = item.actualQuantity.coerceAtLeast(0)
            }
            m
        }
        val cleanActorName = actorName.trim().take(120).ifBlank { "المدير" }
        val normalizedShortage = if (record.summary.shortageValue == 0.0) 0.0 else record.summary.shortageValue.coerceAtMost(0.0)
        val normalizedSurplus = if (record.summary.surplusValue == 0.0) 0.0 else record.summary.surplusValue.coerceAtLeast(0.0)
        val map = linkedMapOf<String, Any>(
            "periodType" to record.periodTypeEnum.storageKey,
            "year" to record.year.coerceIn(2000, 2100),
            "month" to if (record.periodTypeEnum == ReconciliationPeriodType.ANNUAL) 0 else record.month.coerceIn(1, 12),
            "status" to record.statusEnum.storageKey,
            "totalProductsCount" to record.summary.totalProductsCount.coerceAtLeast(0),
            "countedProductsCount" to record.summary.countedProductsCount.coerceAtLeast(0),
            "uncountedProductsCount" to record.summary.uncountedProductsCount.coerceAtLeast(0),
            "totalInventoryCostValue" to record.summary.totalInventoryCostValue.coerceAtLeast(0.0),
            "shortageCount" to record.summary.shortageCount.coerceAtLeast(0),
            "shortageValue" to normalizedShortage,
            "surplusCount" to record.summary.surplusCount.coerceAtLeast(0),
            "surplusValue" to normalizedSurplus,
            "matchedCount" to record.summary.matchedCount.coerceAtLeast(0),
            "netDifferenceValue" to (normalizedShortage + normalizedSurplus),
            "items" to safeItems,
            "createdByUid" to actorUid,
            "createdByName" to cleanActorName,
            "updatedAtMillis" to nowMillis.coerceAtLeast(1L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (record.isApproved) {
            map["approvedByUid"] = actorUid
            map["approvedByName"] = cleanActorName
            map["approvedAtMillis"] = nowMillis.coerceAtLeast(1L)
        }
        return map
    }

    // -------------------------------------------------------------------------
    // Sale Returns (Both Manager & Cashier Create; Manager-Only Void)
    // -------------------------------------------------------------------------
    fun DocumentSnapshot.toSaleReturnRecord(): SaleReturnRecord? {
        if (!exists()) return null
        val returnNumber = strVal("returnNumber").trim()
        if (returnNumber.isBlank()) return null

        val rawItems = get("items") as? List<*> ?: emptyList<Any>()
        val items = rawItems.mapNotNull { entry ->
            val m = entry as? Map<*, *> ?: return@mapNotNull null
            val name = (m["productName"] as? String).orEmpty().trim()
            if (name.isBlank()) return@mapNotNull null
            SaleReturnLineItem(
                productId = (m["productId"] as? Number)?.toLong() ?: 0L,
                productDocId = (m["productDocId"] as? String).orEmpty(),
                productName = name,
                quantity = ((m["quantity"] as? Number)?.toInt() ?: 1).coerceAtLeast(1),
                maxReturnableQty = ((m["maxReturnableQty"] as? Number)?.toInt() ?: ((m["quantity"] as? Number)?.toInt() ?: 1)).coerceAtLeast(1),
                unitPrice = ((m["unitPrice"] as? Number)?.toDouble() ?: 0.0).coerceAtLeast(0.0),
                unitCost = ((m["unitCost"] as? Number)?.toDouble() ?: 0.0).coerceAtLeast(0.0),
                condition = ReturnItemCondition.fromStorageKey(m["condition"] as? String).storageKey
            )
        }
        val rawReplacements = get("replacementItems") as? List<*> ?: emptyList<Any>()
        val replacements = rawReplacements.mapNotNull { entry ->
            val m = entry as? Map<*, *> ?: return@mapNotNull null
            val name = (m["productName"] as? String).orEmpty().trim()
            if (name.isBlank()) return@mapNotNull null
            SaleReturnReplacementItem(
                productId = (m["productId"] as? Number)?.toLong() ?: 0L,
                productDocId = (m["productDocId"] as? String).orEmpty(),
                productName = name,
                quantity = ((m["quantity"] as? Number)?.toInt() ?: 1).coerceAtLeast(1),
                unitPrice = ((m["unitPrice"] as? Number)?.toDouble() ?: 0.0).coerceAtLeast(0.0),
                unitCost = ((m["unitCost"] as? Number)?.toDouble() ?: 0.0).coerceAtLeast(0.0)
            )
        }

        return SaleReturnRecord(
            id = id,
            returnNumber = returnNumber,
            invoiceId = longVal("invoiceId", 0L),
            invoiceNumber = strVal("invoiceNumber"),
            customerName = strVal("customerName"),
            customerPhone = strVal("customerPhone"),
            reason = ReturnReason.fromStorageKey(strVal("reason")).storageKey,
            notes = strVal("notes"),
            refundMethod = ReturnRefundMethod.fromStorageKey(strVal("refundMethod")).storageKey,
            items = items,
            replacementItems = replacements,
            totalReturnAmount = doubleVal("totalReturnAmount", 0.0).coerceAtLeast(0.0),
            replacementTotalAmount = doubleVal("replacementTotalAmount", 0.0).coerceAtLeast(0.0),
            totalCostLoss = doubleVal("totalCostLoss", 0.0).coerceAtLeast(0.0),
            totalProfitImpact = doubleVal("totalProfitImpact", 0.0),
            cashRefundAmount = doubleVal("cashRefundAmount", 0.0).coerceAtLeast(0.0),
            exchangeCashPaidByCustomer = doubleVal("exchangeCashPaidByCustomer", 0.0).coerceAtLeast(0.0),
            debtId = longVal("debtId", 0L),
            debtDeductedAmount = doubleVal("debtDeductedAmount", 0.0).coerceAtLeast(0.0),
            status = SaleReturnStatus.fromStorageKey(strVal("status")).storageKey,
            createdByUid = strVal("createdByUid"),
            createdByName = strVal("createdByName", "الكاشير"),
            createdAtMillis = longVal("createdAtMillis", timestampMillis("createdAt")),
            voidedByUid = strVal("voidedByUid"),
            voidedByName = strVal("voidedByName"),
            voidedReason = strVal("voidedReason"),
            voidedAtMillis = longVal("voidedAtMillis", 0L)
        )
    }

    fun saleReturnCreateMap(
        record: SaleReturnRecord,
        actorUid: String,
        actorName: String,
        nowMillis: Long
    ): Map<String, Any> {
        val safeItems = record.items.take(100).map { line ->
            mapOf(
                "productId" to line.productId.coerceAtLeast(0L),
                "productDocId" to line.productDocId.trim().take(128),
                "productName" to line.productName.trim().take(150).ifBlank { "منتج" },
                "quantity" to line.quantity.coerceAtLeast(1),
                "maxReturnableQty" to line.maxReturnableQty.coerceAtLeast(line.quantity.coerceAtLeast(1)),
                "unitPrice" to line.unitPrice.coerceAtLeast(0.0),
                "unitCost" to line.unitCost.coerceAtLeast(0.0),
                "condition" to line.conditionEnum.storageKey
            )
        }
        val safeReplacements = record.replacementItems.take(100).map { rep ->
            mapOf(
                "productId" to rep.productId.coerceAtLeast(0L),
                "productDocId" to rep.productDocId.trim().take(128),
                "productName" to rep.productName.trim().take(150).ifBlank { "منتج" },
                "quantity" to rep.quantity.coerceAtLeast(1),
                "unitPrice" to rep.unitPrice.coerceAtLeast(0.0),
                "unitCost" to rep.unitCost.coerceAtLeast(0.0)
            )
        }
        return mapOf(
            "returnNumber" to record.returnNumber.trim().take(60),
            "invoiceId" to record.invoiceId.coerceAtLeast(0L),
            "invoiceNumber" to record.invoiceNumber.trim().take(60),
            "customerName" to record.customerName.trim().take(120),
            "customerPhone" to record.customerPhone.trim().take(40),
            "reason" to record.reasonEnum.storageKey,
            "notes" to record.notes.trim().take(500),
            "refundMethod" to record.refundMethodEnum.storageKey,
            "items" to safeItems,
            "replacementItems" to safeReplacements,
            "totalReturnAmount" to record.totalReturnAmount.coerceAtLeast(0.0),
            "replacementTotalAmount" to record.replacementTotalAmount.coerceAtLeast(0.0),
            "totalCostLoss" to record.totalCostLoss.coerceAtLeast(0.0),
            "totalProfitImpact" to record.totalProfitImpact,
            "cashRefundAmount" to record.cashRefundAmount.coerceAtLeast(0.0),
            "exchangeCashPaidByCustomer" to record.exchangeCashPaidByCustomer.coerceAtLeast(0.0),
            "debtId" to record.debtId.coerceAtLeast(0L),
            "debtDeductedAmount" to record.debtDeductedAmount.coerceAtLeast(0.0),
            "status" to SaleReturnStatus.ACTIVE.storageKey,
            "createdByUid" to actorUid,
            "createdByName" to actorName.trim().take(120).ifBlank { "الكاشير" },
            "createdAtMillis" to nowMillis.coerceAtLeast(1L),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    fun saleReturnVoidMap(
        voidedByUid: String,
        voidedByName: String,
        reason: String,
        voidedAtMillis: Long
    ): Map<String, Any> = mapOf(
        "status" to SaleReturnStatus.VOIDED.storageKey,
        "voidedByUid" to voidedByUid.trim().take(128),
        "voidedByName" to voidedByName.trim().take(120).ifBlank { "المدير" },
        "voidedReason" to reason.trim().take(300),
        "voidedAtMillis" to voidedAtMillis.coerceAtLeast(1L),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}
