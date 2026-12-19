package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductDao {
    @Query("SELECT * FROM products ORDER BY updatedAt DESC, id DESC")
    fun getAllProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getProductById(id: Long): ProductEntity?

    @Query("SELECT * FROM products WHERE barcode = :barcode LIMIT 1")
    suspend fun getProductByBarcode(barcode: String): ProductEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProduct(product: ProductEntity): Long

    @Update
    suspend fun updateProduct(product: ProductEntity)

    @Query("DELETE FROM products WHERE id = :id")
    suspend fun deleteProductById(id: Long)

    @Query("DELETE FROM products WHERE (:barcode != '' AND barcode = :barcode) OR TRIM(LOWER(name)) = TRIM(LOWER(:name))")
    suspend fun deleteProductByBarcodeOrName(barcode: String, name: String)

    @Query(
        "UPDATE products SET stockQuantity = stockQuantity - :quantitySold, updatedAt = :timestamp " +
            "WHERE id = :id AND stockQuantity >= :quantitySold"
    )
    suspend fun decreaseStock(id: Long, quantitySold: Int, timestamp: Long): Int
}

@Dao
interface DebtDao {
    @Query("SELECT * FROM debts ORDER BY isPaid ASC, dueDateMillis ASC, id DESC")
    fun getAllDebts(): Flow<List<DebtEntity>>

    @Transaction
    @Query("SELECT * FROM debts ORDER BY isPaid ASC, dueDateMillis ASC, id DESC")
    fun getAllDebtsWithPayments(): Flow<List<DebtWithPayments>>

    @Query("SELECT * FROM debts WHERE id = :id LIMIT 1")
    suspend fun getDebtById(id: Long): DebtEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebt(debt: DebtEntity): Long

    @Update
    suspend fun updateDebt(debt: DebtEntity)

    @Query("UPDATE debts SET isPaid = :isPaid WHERE id = :id")
    suspend fun setDebtPaid(id: Long, isPaid: Boolean)

    @Query("DELETE FROM debts WHERE id = :id")
    suspend fun deleteDebtById(id: Long)
}

@Dao
interface DebtPaymentDao {
    @Query("SELECT * FROM debt_payments ORDER BY paidAt DESC, id DESC")
    fun getAllPayments(): Flow<List<DebtPaymentEntity>>

    @Query("SELECT * FROM debt_payments WHERE debtId = :debtId ORDER BY paidAt DESC, id DESC")
    suspend fun getPaymentsForDebt(debtId: Long): List<DebtPaymentEntity>

    @Query("SELECT * FROM debt_payments WHERE id = :id LIMIT 1")
    suspend fun getPaymentById(id: Long): DebtPaymentEntity?

    @Query("SELECT COALESCE(SUM(amountPaid), 0.0) FROM debt_payments")
    fun getTotalCollectedPayments(): Flow<Double>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayment(payment: DebtPaymentEntity): Long

    @Query("DELETE FROM debt_payments WHERE id = :id")
    suspend fun deletePaymentById(id: Long)
}

@Dao
interface SaleDao {
    @Query("SELECT * FROM sales ORDER BY soldAt DESC, id DESC")
    fun getAllSales(): Flow<List<SaleEntity>>

    @Query("SELECT * FROM sales ORDER BY soldAt DESC, id DESC LIMIT 100")
    fun getRecentSales(): Flow<List<SaleEntity>>

    @Query("SELECT COALESCE(SUM(totalProfit), 0.0) FROM sales")
    fun getTotalRealizedProfit(): Flow<Double>

    @Query("SELECT COUNT(*) FROM sales")
    fun getTotalSalesCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSale(sale: SaleEntity): Long

    @Query("DELETE FROM sales WHERE id = :id")
    suspend fun deleteSaleById(id: Long)
}

@Dao
interface InvoiceDao {
    @Transaction
    @Query("SELECT * FROM invoices ORDER BY createdAt DESC, id DESC")
    fun getAllInvoicesWithItems(): Flow<List<InvoiceWithItems>>

    @Query("SELECT COUNT(*) FROM invoices")
    fun getInvoicesCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(totalAmount), 0.0) FROM invoices")
    fun getTotalInvoicesRevenue(): Flow<Double>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvoice(invoice: InvoiceEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvoiceItems(items: List<InvoiceItemEntity>)

    @Query("DELETE FROM invoices WHERE id = :id")
    suspend fun deleteInvoiceById(id: Long)
}

@Dao
interface SupplierDao {
    @Query("SELECT * FROM suppliers ORDER BY name ASC, id DESC")
    fun getAllSuppliers(): Flow<List<SupplierEntity>>

    @Transaction
    @Query("SELECT * FROM suppliers ORDER BY name ASC, id DESC")
    fun getSuppliersWithDebts(): Flow<List<SupplierWithDebts>>

    @Query("SELECT * FROM suppliers WHERE id = :id LIMIT 1")
    suspend fun getSupplierById(id: Long): SupplierEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSupplier(supplier: SupplierEntity): Long

    @Update
    suspend fun updateSupplier(supplier: SupplierEntity)

    @Query("DELETE FROM suppliers WHERE id = :id")
    suspend fun deleteSupplierById(id: Long)
}

@Dao
interface SupplierDebtDao {
    @Transaction
    @Query("SELECT * FROM supplier_debts ORDER BY isSettled ASC, dueDateMillis ASC, id DESC")
    fun getAllSupplierDebtsWithPayments(): Flow<List<SupplierDebtWithPayments>>

    @Query("SELECT * FROM supplier_debts WHERE id = :id LIMIT 1")
    suspend fun getSupplierDebtById(id: Long): SupplierDebtEntity?

    @Query("UPDATE supplier_debts SET supplierName = :supplierName WHERE supplierId = :supplierId")
    suspend fun updateSupplierNameForDebts(supplierId: Long, supplierName: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSupplierDebt(debt: SupplierDebtEntity): Long

    @Update
    suspend fun updateSupplierDebt(debt: SupplierDebtEntity)

    @Query("DELETE FROM supplier_debts WHERE id = :id")
    suspend fun deleteSupplierDebtById(id: Long)
}

@Dao
interface SupplierPaymentDao {
    @Query("SELECT * FROM supplier_payments ORDER BY paidAt DESC, id DESC")
    fun getAllSupplierPayments(): Flow<List<SupplierPaymentEntity>>

    @Query("SELECT * FROM supplier_payments WHERE supplierDebtId = :debtId ORDER BY paidAt DESC, id DESC")
    suspend fun getPaymentsForSupplierDebt(debtId: Long): List<SupplierPaymentEntity>

    @Query("SELECT * FROM supplier_payments WHERE id = :id LIMIT 1")
    suspend fun getPaymentById(id: Long): SupplierPaymentEntity?

    @Query("SELECT COALESCE(SUM(amountPaid), 0.0) FROM supplier_payments")
    fun getTotalPaidToSuppliers(): Flow<Double>

    @Query("UPDATE supplier_payments SET supplierName = :supplierName WHERE supplierId = :supplierId")
    suspend fun updateSupplierNameForPayments(supplierId: Long, supplierName: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSupplierPayment(payment: SupplierPaymentEntity): Long

    @Query("DELETE FROM supplier_payments WHERE id = :id")
    suspend fun deleteSupplierPaymentById(id: Long)
}
