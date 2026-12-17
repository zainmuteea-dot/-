package com.example.data.repository

import com.example.data.firebase.FirestoreErrorHandler
import com.example.data.firebase.FirestoreMappers.supplierCreateMap
import com.example.data.firebase.FirestoreMappers.supplierDebtCreateMap
import com.example.data.firebase.FirestoreMappers.supplierDebtUpdateMap
import com.example.data.firebase.FirestoreMappers.supplierPaymentCreateMap
import com.example.data.firebase.FirestoreMappers.supplierUpdateMap
import com.example.data.firebase.FirestoreMappers.toSupplierDebtEntity
import com.example.data.firebase.FirestoreMappers.toSupplierEntity
import com.example.data.firebase.FirestoreMappers.toSupplierPaymentEntity
import com.example.data.firebase.OperationType
import com.example.data.local.SupplierDebtEntity
import com.example.data.local.SupplierDebtWithPayments
import com.example.data.local.SupplierEntity
import com.example.data.local.SupplierPaymentEntity
import com.example.data.local.SupplierWithDebts
import com.example.data.model.DebtPaymentMethod
import com.example.data.model.UserRole
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreSupplierDelegate(
    private val repo: FirestoreStoreRepository
) {
    private val isManager: Boolean
        get() = repo.userRole == UserRole.MANAGER

    val suppliersFlow: Flow<List<SupplierEntity>> =
        if (isManager) {
            repo.col("suppliers")
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    snap.documents.mapNotNull { it.toSupplierEntity() }
                        .sortedBy { it.name.lowercase() }
                }
        } else {
            flowOf(emptyList())
        }

    val supplierDebtsFlow: Flow<List<SupplierDebtEntity>> =
        if (isManager) {
            repo.col("supplier_debts")
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    snap.documents.mapNotNull { it.toSupplierDebtEntity() }
                        .sortedWith(compareBy<SupplierDebtEntity> { it.isSettled }.thenBy { it.dueDateMillis })
                }
        } else {
            flowOf(emptyList())
        }

    val supplierPayments: Flow<List<SupplierPaymentEntity>> =
        if (isManager) {
            repo.col("supplier_payments")
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    snap.documents.mapNotNull { it.toSupplierPaymentEntity() }
                        .sortedByDescending { it.paidAt }
                }
        } else {
            flowOf(emptyList())
        }

    val totalPaidToSuppliers: Flow<Double> =
        supplierPayments.map { list -> list.sumOf { it.amountPaid } }

    val suppliersWithDebts: Flow<List<SupplierWithDebts>> =
        combine(suppliersFlow, supplierDebtsFlow) { list, debts ->
            val grouped = debts.groupBy { it.supplierId }
            list.map { supplier ->
                SupplierWithDebts(
                    supplier = supplier,
                    debts = grouped[supplier.id].orEmpty()
                )
            }
        }

    val supplierDebtsWithPayments: Flow<List<SupplierDebtWithPayments>> =
        combine(supplierDebtsFlow, supplierPayments) { debts, payments ->
            val grouped = payments.groupBy { it.supplierDebtId }
            debts.map { debt ->
                SupplierDebtWithPayments(
                    debt = debt,
                    payments = grouped[debt.id].orEmpty().sortedByDescending { it.paidAt }
                )
            }
        }

    suspend fun saveSupplier(supplier: SupplierEntity): Result<Long> {
        try {
            repo.requireManager("إدارة الموردين")
            repo.requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleaned = supplier.copy(
            name = supplier.name.trim(),
            phone = supplier.phone.trim(),
            category = supplier.category.trim(),
            notes = supplier.notes.trim()
        )
        val isCreate = cleaned.id == 0L
        val docIdLong = if (isCreate) repo.generateNumericId() else cleaned.id
        val docId = docIdLong.toString()
        val path = "shops/${repo.shopId}/suppliers/$docId"
        return try {
            val batch = repo.db.batch()
            val supplierRef = repo.col("suppliers").document(docId)
            if (isCreate) {
                batch.set(supplierRef, supplierCreateMap(cleaned))
            } else {
                batch.update(supplierRef, supplierUpdateMap(cleaned))
                val debts = repo.col("supplier_debts")
                    .whereEqualTo("supplierId", cleaned.id)
                    .get()
                    .await()
                    .documents
                debts.forEach { doc ->
                    doc.toSupplierDebtEntity()?.let { existing ->
                        batch.update(
                            doc.reference,
                            supplierDebtUpdateMap(existing.copy(supplierName = cleaned.name))
                        )
                    }
                }
                val payments = repo.col("supplier_payments")
                    .whereEqualTo("supplierId", cleaned.id)
                    .get()
                    .await()
                    .documents
                payments.forEach { doc ->
                    batch.update(doc.reference, mapOf("supplierName" to cleaned.name.take(120)))
                }
            }
            with(repo) {
                batch.commit().awaitOrQueueOffline(
                    if (isCreate) OperationType.CREATE else OperationType.UPDATE,
                    path
                )
            }
            Result.success(docIdLong)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSupplier(supplierId: Long): Result<Unit> {
        try {
            repo.requireManager("حذف الموردين")
            repo.requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "shops/${repo.shopId}/suppliers/$supplierId"
        return try {
            val debts = repo.col("supplier_debts")
                .whereEqualTo("supplierId", supplierId)
                .get()
                .await()
                .documents
            val payments = repo.col("supplier_payments")
                .whereEqualTo("supplierId", supplierId)
                .get()
                .await()
                .documents

            val batch = repo.db.batch()
            payments.forEach { batch.delete(it.reference) }
            debts.forEach { batch.delete(it.reference) }
            batch.delete(repo.col("suppliers").document(supplierId.toString()))
            with(repo) {
                batch.commit().awaitOrQueueOffline(OperationType.DELETE, path)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveSupplierDebt(debt: SupplierDebtEntity): Result<Long> {
        try {
            repo.requireManager("إدارة ديون الموردين")
            repo.requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleaned = debt.copy(
            supplierName = debt.supplierName.trim(),
            description = debt.description.trim(),
            notes = debt.notes.trim(),
            isSettled = debt.isSettled || (debt.paidAmount >= debt.totalAmount - 0.01 && debt.totalAmount > 0.0)
        )
        val isCreate = cleaned.id == 0L
        val docIdLong = if (isCreate) repo.generateNumericId() else cleaned.id
        val docId = docIdLong.toString()
        val path = "shops/${repo.shopId}/supplier_debts/$docId"
        return try {
            val docRef = repo.col("supplier_debts").document(docId)
            val task = if (isCreate) {
                docRef.set(supplierDebtCreateMap(cleaned))
            } else {
                docRef.update(supplierDebtUpdateMap(cleaned))
            }
            with(repo) {
                task.awaitOrQueueOffline(
                    if (isCreate) OperationType.CREATE else OperationType.UPDATE,
                    path
                )
            }
            Result.success(docIdLong)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSupplierDebt(debtId: Long): Result<Unit> {
        try {
            repo.requireManager("حذف ديون الموردين")
            repo.requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "shops/${repo.shopId}/supplier_debts/$debtId"
        return try {
            val payments = repo.col("supplier_payments")
                .whereEqualTo("supplierDebtId", debtId)
                .get()
                .await()
                .documents
            val batch = repo.db.batch()
            payments.forEach { batch.delete(it.reference) }
            batch.delete(repo.col("supplier_debts").document(debtId.toString()))
            with(repo) {
                batch.commit().awaitOrQueueOffline(OperationType.DELETE, path)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun recordSupplierPayment(
        supplierDebtId: Long,
        amountPaid: Double,
        method: DebtPaymentMethod,
        referenceNumber: String = "",
        notes: String = ""
    ): Result<SupplierPaymentResult> {
        if (amountPaid <= 0.0) {
            return Result.failure(IllegalArgumentException("مبلغ الدفعة يجب أن يكون أكبر من 0"))
        }
        try {
            repo.requireManager("تسجيل دفعات الموردين")
            repo.requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "shops/${repo.shopId}/supplier_debts/$supplierDebtId"
        return try {
            val debtRef = repo.col("supplier_debts").document(supplierDebtId.toString())
            val current = debtRef.get().await().toSupplierDebtEntity()
                ?: throw IllegalStateException("حساب الدين للمورد غير موجود")
            val remaining = current.remainingAmount
            if (remaining <= 0.0 || current.isSettled) {
                throw IllegalStateException("هذا المستحق مسدد للمورد بالكامل بالفعل")
            }
            if (amountPaid > remaining + 0.01) {
                throw IllegalArgumentException("مبلغ الدفعة يتجاوز المستحق ($remaining)")
            }

            val now = System.currentTimeMillis()
            val effectivePayment = amountPaid.coerceAtMost(remaining)
            val newPaid = (current.paidAmount + effectivePayment).coerceAtMost(current.totalAmount)
            val settled = newPaid >= current.totalAmount - 0.01
            val finalPaid = if (settled) current.totalAmount else newPaid

            val batch = repo.db.batch()
            val paymentId = repo.generateNumericId()
            batch.set(
                repo.col("supplier_payments").document(paymentId.toString()),
                supplierPaymentCreateMap(
                    SupplierPaymentEntity(
                        supplierId = current.supplierId,
                        supplierDebtId = current.id,
                        supplierName = current.supplierName,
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
                supplierDebtUpdateMap(
                    current.copy(
                        paidAmount = finalPaid,
                        isSettled = settled,
                        lastPaymentMethod = method.storageKey,
                        lastPaidAt = now
                    )
                )
            )
            with(repo) {
                batch.commit().awaitOrQueueOffline(OperationType.WRITE, path)
            }

            Result.success(
                SupplierPaymentResult(
                    supplierName = current.supplierName,
                    amountPaid = effectivePayment,
                    remainingAfterPayment = (current.totalAmount - finalPaid).coerceAtLeast(0.0),
                    method = method,
                    isFullySettled = settled
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSupplierPayment(paymentId: Long): Result<Unit> {
        try {
            repo.requireManager("حذف دفعات الموردين")
            repo.requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "shops/${repo.shopId}/supplier_payments/$paymentId"
        return try {
            val payRef = repo.col("supplier_payments").document(paymentId.toString())
            val payment = payRef.get().await().toSupplierPaymentEntity() ?: return Result.success(Unit)
            val debtRef = repo.col("supplier_debts").document(payment.supplierDebtId.toString())
            val debt = debtRef.get().await().toSupplierDebtEntity()

            val remainingPayments = repo.col("supplier_payments")
                .whereEqualTo("supplierDebtId", payment.supplierDebtId)
                .get()
                .await()
                .documents
                .mapNotNull { it.toSupplierPaymentEntity() }
                .filter { it.id != paymentId }
                .sortedByDescending { it.paidAt }

            val batch = repo.db.batch()
            batch.delete(payRef)
            if (debt != null) {
                val newPaid = remainingPayments.sumOf { it.amountPaid }.coerceAtMost(debt.totalAmount)
                val latest = remainingPayments.firstOrNull()
                batch.update(
                    debtRef,
                    supplierDebtUpdateMap(
                        debt.copy(
                            paidAmount = newPaid,
                            isSettled = newPaid >= debt.totalAmount - 0.01 && debt.totalAmount > 0.0,
                            lastPaymentMethod = latest?.paymentMethod.orEmpty(),
                            lastPaidAt = latest?.paidAt
                        )
                    )
                )
            }
            with(repo) {
                batch.commit().awaitOrQueueOffline(OperationType.WRITE, path)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
