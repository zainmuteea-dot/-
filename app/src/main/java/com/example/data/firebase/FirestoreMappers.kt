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
import com.example.data.model.StorePinConfig
import com.example.data.model.UserRole
import com.google.firebase.Timestamp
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
    // Product
    // -------------------------------------------------------------------------
    fun DocumentSnapshot.toProductEntity(): ProductEntity? {
        val name = strVal("name")
            .ifBlank { strVal("productName") }
            .ifBlank { strVal("title") }
            .trim()
        if (name.isBlank()) return null
        return ProductEntity(
            id = docIdToLong(id),
            name = name,
            category = strVal("category", "STATIONERY"),
            wholesalePrice = doubleVal("wholesalePrice"),
            retailPrice = doubleVal("retailPrice"),
            stockQuantity = intVal("stockQuantity").coerceAtLeast(0),
            barcode = strVal("barcode"),
            imagePath = strVal("imagePath").takeIf { it.isNotBlank() },
            updatedAt = timestampMillis("updatedAt"),
            packSize = intVal("packSize", 1).coerceAtLeast(1),
            packPrice = doubleVal("packPrice", 0.0).coerceAtLeast(0.0)
        )
    }

    fun productCreateMap(product: ProductEntity): Map<String, Any> = mapOf(
        "name" to product.name.trim().take(150),
        "category" to product.category.trim().take(40).ifBlank { "STATIONERY" },
        "wholesalePrice" to product.wholesalePrice.coerceAtLeast(0.0),
        "retailPrice" to product.retailPrice.coerceAtLeast(0.0),
        "stockQuantity" to product.stockQuantity.coerceAtLeast(0),
        "barcode" to product.barcode.trim().take(80),
        "imagePath" to product.imagePath.orEmpty().take(500),
        "packSize" to product.packSize.coerceIn(1, 10000),
        "packPrice" to product.packPrice.coerceAtLeast(0.0),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun productUpdateMap(product: ProductEntity): Map<String, Any> = mapOf(
        "name" to product.name.trim().take(150),
        "category" to product.category.trim().take(40).ifBlank { "STATIONERY" },
        "wholesalePrice" to product.wholesalePrice.coerceAtLeast(0.0),
        "retailPrice" to product.retailPrice.coerceAtLeast(0.0),
        "stockQuantity" to product.stockQuantity.coerceAtLeast(0),
        "barcode" to product.barcode.trim().take(80),
        "imagePath" to product.imagePath.orEmpty().take(500),
        "packSize" to product.packSize.coerceIn(1, 10000),
        "packPrice" to product.packPrice.coerceAtLeast(0.0),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    // -------------------------------------------------------------------------
    // Sale
    // -------------------------------------------------------------------------
    fun DocumentSnapshot.toSaleEntity(): SaleEntity? {
        val productName = strVal("productName")
        if (productName.isBlank()) return null
        return SaleEntity(
            id = docIdToLong(id),
            productId = longVal("productId"),
            productName = productName,
            quantitySold = intVal("quantitySold", 1),
            unitWholesalePrice = doubleVal("unitWholesalePrice"),
            unitRetailPrice = doubleVal("unitRetailPrice"),
            totalAmount = doubleVal("totalAmount"),
            totalProfit = doubleVal("totalProfit"),
            cashierName = strVal("cashierName", "الكاشير"),
            soldAt = longVal("soldAt", timestampMillis("createdAt"))
        )
    }

    fun saleCreateMap(sale: SaleEntity): Map<String, Any> = mapOf(
        "productId" to sale.productId.coerceAtLeast(0L),
        "productName" to sale.productName.trim().take(150),
        "quantitySold" to sale.quantitySold.coerceAtLeast(1),
        "unitWholesalePrice" to sale.unitWholesalePrice.coerceAtLeast(0.0),
        "unitRetailPrice" to sale.unitRetailPrice.coerceAtLeast(0.0),
        "totalAmount" to sale.totalAmount.coerceAtLeast(0.0),
        "totalProfit" to sale.totalProfit,
        "cashierName" to sale.cashierName.trim().take(80).ifBlank { "الكاشير" },
        "soldAt" to sale.soldAt.coerceAtLeast(1L),
        "createdAt" to FieldValue.serverTimestamp()
    )

    // -------------------------------------------------------------------------
    // Invoice + Embedded Items
    // -------------------------------------------------------------------------
    @Suppress("UNCHECKED_CAST")
    fun DocumentSnapshot.toInvoiceWithItems(): InvoiceWithItems? {
        val invoiceNumber = strVal("invoiceNumber")
        if (invoiceNumber.isBlank()) return null
        val invoiceId = docIdToLong(id)
        val invoice = InvoiceEntity(
            id = invoiceId,
            invoiceNumber = invoiceNumber,
            customerName = strVal("customerName"),
            paymentMethod = strVal("paymentMethod", "CASH"),
            subtotal = doubleVal("subtotal"),
            discount = doubleVal("discount"),
            totalAmount = doubleVal("totalAmount"),
            totalProfit = doubleVal("totalProfit"),
            itemCount = intVal("itemCount", 1),
            cashierName = strVal("cashierName", "الكاشير"),
            notes = strVal("notes"),
            createdAt = longVal("createdAtMillis", timestampMillis("createdAt"))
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
                unitWholesalePrice = (map["unitWholesalePrice"] as? Number)?.toDouble() ?: 0.0,
                unitRetailPrice = (map["unitRetailPrice"] as? Number)?.toDouble() ?: 0.0,
                lineTotal = (map["lineTotal"] as? Number)?.toDouble() ?: 0.0,
                lineProfit = (map["lineProfit"] as? Number)?.toDouble() ?: 0.0
            )
        }
        return InvoiceWithItems(invoice = invoice, items = items)
    }

    fun invoiceCreateMap(invoice: InvoiceEntity, items: List<InvoiceItemEntity>): Map<String, Any> {
        val itemMaps = items.take(50).map { line ->
            mapOf(
                "productId" to line.productId.coerceAtLeast(0L),
                "productName" to line.productName.trim().take(150),
                "quantity" to line.quantity.coerceAtLeast(1),
                "unitWholesalePrice" to line.unitWholesalePrice.coerceAtLeast(0.0),
                "unitRetailPrice" to line.unitRetailPrice.coerceAtLeast(0.0),
                "lineTotal" to line.lineTotal.coerceAtLeast(0.0),
                "lineProfit" to line.lineProfit
            )
        }
        return mapOf(
            "invoiceNumber" to invoice.invoiceNumber.trim().take(60),
            "customerName" to invoice.customerName.trim().take(120),
            "paymentMethod" to if (invoice.paymentMethod == "DEBT") "DEBT" else "CASH",
            "subtotal" to invoice.subtotal.coerceAtLeast(0.0),
            "discount" to invoice.discount.coerceAtLeast(0.0),
            "totalAmount" to invoice.totalAmount.coerceAtLeast(0.0),
            "totalProfit" to invoice.totalProfit,
            "itemCount" to invoice.itemCount.coerceAtLeast(1),
            "cashierName" to invoice.cashierName.trim().take(80).ifBlank { "الكاشير" },
            "notes" to invoice.notes.trim().take(500),
            "items" to itemMaps,
            "createdAtMillis" to invoice.createdAt.coerceAtLeast(1L),
            "createdAt" to FieldValue.serverTimestamp()
        )
    }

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
            lastPaidAt = lastPaid.takeIf { it > 0L }
        )
    }

    fun debtCreateMap(debt: DebtEntity): Map<String, Any> = mapOf(
        "customerName" to debt.customerName.trim().take(120),
        "amount" to debt.amount.coerceAtLeast(0.01),
        "dueDateMillis" to debt.dueDateMillis.coerceAtLeast(1L),
        "notes" to debt.notes.trim().take(500),
        "isPaid" to debt.isPaid,
        "paidAmount" to debt.paidAmount.coerceAtLeast(0.0),
        "lastPaymentMethod" to debt.lastPaymentMethod.trim().take(40),
        "lastPaidAt" to (debt.lastPaidAt ?: 0L).coerceAtLeast(0L),
        "createdAtMillis" to debt.createdAt.coerceAtLeast(1L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun debtUpdateMap(debt: DebtEntity): Map<String, Any> = mapOf(
        "customerName" to debt.customerName.trim().take(120),
        "amount" to debt.amount.coerceAtLeast(0.01),
        "dueDateMillis" to debt.dueDateMillis.coerceAtLeast(1L),
        "notes" to debt.notes.trim().take(500),
        "isPaid" to debt.isPaid,
        "paidAmount" to debt.paidAmount.coerceAtLeast(0.0),
        "lastPaymentMethod" to debt.lastPaymentMethod.trim().take(40),
        "lastPaidAt" to (debt.lastPaidAt ?: 0L).coerceAtLeast(0L),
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
            paidAt = longVal("paidAt", timestampMillis("createdAt"))
        )
    }

    fun debtPaymentCreateMap(payment: DebtPaymentEntity): Map<String, Any> = mapOf(
        "debtId" to payment.debtId.coerceAtLeast(1L),
        "customerName" to payment.customerName.trim().take(120),
        "amountPaid" to payment.amountPaid.coerceAtLeast(0.01),
        "paymentMethod" to payment.paymentMethod.trim().take(40).ifBlank { "CASH" },
        "referenceNumber" to payment.referenceNumber.trim().take(100),
        "notes" to payment.notes.trim().take(500),
        "paidAt" to payment.paidAt.coerceAtLeast(1L),
        "createdAt" to FieldValue.serverTimestamp()
    )

    // -------------------------------------------------------------------------
    // Supplier, Supplier Debt & Supplier Payments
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
    // Store PIN Config
    // -------------------------------------------------------------------------
    fun DocumentSnapshot.toStorePinConfig(): StorePinConfig? {
        if (!exists()) return null
        val manager = strVal("managerPin", UserRole.MANAGER.defaultPin)
        val cashier = strVal("cashierPin", UserRole.CASHIER.defaultPin)
        val inventory = strVal("inventoryPin", UserRole.INVENTORY.defaultPin)
        return StorePinConfig(
            managerPin = manager,
            cashierPin = cashier,
            inventoryPin = inventory
        )
    }

    fun pinsCreateMap(config: StorePinConfig): Map<String, Any> = mapOf(
        "managerPin" to config.managerPin.trim(),
        "cashierPin" to config.cashierPin.trim(),
        "inventoryPin" to config.inventoryPin.trim(),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun pinsUpdateMap(config: StorePinConfig): Map<String, Any> = mapOf(
        "managerPin" to config.managerPin.trim(),
        "cashierPin" to config.cashierPin.trim(),
        "inventoryPin" to config.inventoryPin.trim(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}
