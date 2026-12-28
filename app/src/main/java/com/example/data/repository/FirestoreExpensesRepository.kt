package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.firebase.FirestoreErrorHandler
import com.example.data.model.ExpenseCategory
import com.example.data.model.ExpenseRecord
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Manager-only Firestore repository for operational shop expenses (`shops/{shopId}/expenses/{id}`)
 * with a durable local JSON mirror so expenses remain visible even when offline or quota-limited.
 */
class FirestoreExpensesRepository(
    private val context: Context,
    private val db: FirebaseFirestore,
    private val shopId: String,
    private val userId: String,
    private val userDisplayName: String,
    private val isManager: Boolean
) {
    private val cacheFile: File by lazy {
        val safeShop = shopId.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "default" }
        val dir = File(context.filesDir, "offline_cache").apply { mkdirs() }
        File(dir, "expenses_${safeShop}.json")
    }

    private fun readCache(): List<ExpenseRecord> = runCatching {
        if (!cacheFile.exists()) return emptyList()
        val arr = JSONArray(cacheFile.readText(Charsets.UTF_8))
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    ExpenseRecord(
                        id = obj.optString("id"),
                        title = obj.optString("title"),
                        category = obj.optString("category", ExpenseCategory.OTHER.storageKey),
                        amount = obj.optDouble("amount", 0.0),
                        notes = obj.optString("notes"),
                        paidAtMillis = obj.optLong("paidAtMillis", 0L),
                        createdByUid = obj.optString("createdByUid"),
                        createdByName = obj.optString("createdByName"),
                        createdAtMillis = obj.optLong("createdAtMillis", 0L)
                    )
                )
            }
        }.sortedByDescending { it.paidAtMillis }
    }.getOrDefault(emptyList())

    private fun writeCache(items: List<ExpenseRecord>) {
        runCatching {
            val arr = JSONArray()
            items.forEach { e ->
                arr.put(
                    JSONObject().apply {
                        put("id", e.id)
                        put("title", e.title)
                        put("category", e.category)
                        put("amount", e.amount)
                        put("notes", e.notes)
                        put("paidAtMillis", e.paidAtMillis)
                        put("createdByUid", e.createdByUid)
                        put("createdByName", e.createdByName)
                        put("createdAtMillis", e.createdAtMillis)
                    }
                )
            }
            val tmp = File(cacheFile.parentFile, "${cacheFile.name}.tmp")
            tmp.writeText(arr.toString(), Charsets.UTF_8)
            tmp.renameTo(cacheFile)
        }
    }

    fun loadCachedExpenses(): List<ExpenseRecord> = readCache()

    private fun expensesCollection() =
        db.collection("shops").document(shopId).collection("expenses")

    private fun parseDocs(docs: List<DocumentSnapshot>): List<ExpenseRecord> =
        docs.mapNotNull { doc ->
            val title = doc.getString("title")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            ExpenseRecord(
                id = doc.id,
                title = title,
                category = doc.getString("category") ?: ExpenseCategory.OTHER.storageKey,
                amount = (doc.get("amount") as? Number)?.toDouble() ?: 0.0,
                notes = doc.getString("notes").orEmpty(),
                paidAtMillis = (doc.get("paidAtMillis") as? Number)?.toLong() ?: 0L,
                createdByUid = doc.getString("createdByUid").orEmpty(),
                createdByName = doc.getString("createdByName").orEmpty(),
                createdAtMillis = (doc.get("createdAtMillis") as? Number)?.toLong()
                    ?: (doc.get("createdAt") as? Timestamp)?.toDate()?.time
                    ?: 0L
            )
        }.sortedByDescending { it.paidAtMillis }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeExpenses(): Flow<List<ExpenseRecord>> {
        if (!isManager || shopId.isBlank() || userId.isBlank()) {
            return flowOf(emptyList())
        }
        return FirestoreErrorHandler.retryTick.flatMapLatest {
            flow {
                val mirror = readCache()
                if (mirror.isNotEmpty()) {
                    emit(mirror)
                }
                val cachedSnap = runCatching { expensesCollection().get(Source.CACHE).await() }.getOrNull()
                if (cachedSnap != null && !cachedSnap.isEmpty) {
                    val cachedList = parseDocs(cachedSnap.documents)
                    if (cachedList.isNotEmpty()) {
                        writeCache(cachedList)
                        emit(cachedList)
                    }
                }
                if (FirestoreErrorHandler.isQuotaExceeded.value) {
                    if (mirror.isEmpty() && (cachedSnap == null || cachedSnap.isEmpty)) {
                        emit(emptyList())
                    }
                    return@flow
                }
                try {
                    emitAll(
                        expensesCollection()
                            .snapshots(MetadataChanges.INCLUDE)
                            .map { snap ->
                                val list = parseDocs(snap.documents)
                                if (list.isNotEmpty() || (!snap.metadata.isFromCache && !snap.metadata.hasPendingWrites() && !FirestoreErrorHandler.isQuotaExceeded.value)) {
                                    writeCache(list)
                                    list
                                } else {
                                    readCache()
                                }
                            }
                    )
                } catch (err: CancellationException) {
                    throw err
                } catch (err: Exception) {
                    if (FirestoreErrorHandler.isQuotaExceededError(err)) {
                        FirestoreErrorHandler.markQuotaExceeded()
                    }
                    Log.w("FirestoreExpensesRepo", "Falling back to offline expenses cache: ${err.message}")
                    emit(readCache())
                }
            }
        }
    }

    suspend fun addExpense(
        title: String,
        category: ExpenseCategory,
        amount: Double,
        notes: String
    ): Result<Unit> = runCatching {
        check(isManager && userId.isNotBlank() && shopId.isNotBlank()) {
            "تسجيل المصروفات متاح للمدير المسجل فقط."
        }
        val cleanTitle = title.trim().take(150)
        require(cleanTitle.isNotEmpty()) { "يرجى إدخال بند المصروف." }
        require(amount > 0.0) { "المبلغ يجب أن يكون أكبر من صفر." }
        val cleanNotes = notes.trim().take(500)
        val now = System.currentTimeMillis()
        val id = "exp_${now}_${UUID.randomUUID().toString().take(8)}"

        val payload = hashMapOf<String, Any>(
            "title" to cleanTitle,
            "category" to category.storageKey,
            "amount" to amount,
            "notes" to cleanNotes,
            "paidAtMillis" to now,
            "createdByUid" to userId,
            "createdByName" to userDisplayName.ifBlank { "المدير" }.take(120),
            "createdAtMillis" to now,
            "createdAt" to FieldValue.serverTimestamp()
        )
        expensesCollection().document(id).set(payload).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
    }

    suspend fun deleteExpense(expenseId: String): Result<Unit> = runCatching {
        check(isManager && userId.isNotBlank() && shopId.isNotBlank()) {
            "حذف المصروفات متاح للمدير فقط."
        }
        require(expenseId.isNotBlank()) { "معرّف المصروف غير صالح." }
        expensesCollection().document(expenseId).delete().await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
    }
}
