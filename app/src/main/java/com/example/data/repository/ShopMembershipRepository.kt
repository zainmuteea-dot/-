package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.data.firebase.CashierProvisionResult
import com.example.data.firebase.EmailAuthHelper
import com.example.data.firebase.FirestoreErrorHandler
import com.example.data.firebase.FirestoreMappers.debtCreateMap
import com.example.data.firebase.FirestoreMappers.debtPaymentCreateMap
import com.example.data.firebase.FirestoreMappers.invoiceCreateMap
import com.example.data.firebase.FirestoreMappers.productCostCreateMap
import com.example.data.firebase.FirestoreMappers.productCreateMap
import com.example.data.firebase.FirestoreMappers.saleCreateMap
import com.example.data.firebase.FirestoreMappers.supplierCreateMap
import com.example.data.firebase.FirestoreMappers.supplierDebtCreateMap
import com.example.data.firebase.FirestoreMappers.supplierPaymentCreateMap
import com.example.data.firebase.FirestoreMappers.toDebtEntity
import com.example.data.firebase.FirestoreMappers.toDebtPaymentEntity
import com.example.data.firebase.FirestoreMappers.toInvoiceWithItems
import com.example.data.firebase.FirestoreMappers.toProductEntity
import com.example.data.firebase.FirestoreMappers.toSaleEntity
import com.example.data.firebase.FirestoreMappers.toShopInvite
import com.example.data.firebase.FirestoreMappers.toShopMember
import com.example.data.firebase.FirestoreMappers.toSupplierDebtEntity
import com.example.data.firebase.FirestoreMappers.toSupplierEntity
import com.example.data.firebase.FirestoreMappers.toSupplierPaymentEntity
import com.example.data.firebase.OperationType
import com.example.data.model.ProductCategory
import com.example.data.model.ShopInvite
import com.example.data.model.ShopMember
import com.example.data.model.ShopResolutionState
import com.example.data.model.ShopSession
import com.example.data.model.UserRole
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale

data class InviteCashierResult(
    val email: String,
    val displayName: String,
    val authAccountCreated: Boolean,
    val accountAlreadyExisted: Boolean,
    val statusMessage: String
)

class ShopMembershipRepository(
    private val db: FirebaseFirestore,
    appContext: Context? = null
) {
    private val applicationContext: Context? = appContext?.applicationContext
    private val sessionPrefs = applicationContext?.getSharedPreferences(
        SESSION_CACHE_PREFS,
        Context.MODE_PRIVATE
    )

    companion object {
        private const val TAG = "ShopMembershipRepo"
        private const val SESSION_CACHE_PREFS = "almasnaa_shop_session_cache"
        private const val DEFAULT_SHOP_NAME = "متجر المصنعة"
        private const val KNOWN_OWNER_EMAIL = "zainmuteea@gmail.com"
        private val EMAIL_REGEX = Regex("^[^/\\s@]+@[^/\\s@]+\\.[^/\\s@]+$")
        private val VALID_DOC_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
    }

    private fun saveCachedSession(session: ShopSession) {
        val prefs = sessionPrefs ?: return
        runCatching {
            val prefix = "uid_${session.userId}_"
            prefs.edit()
                .putString("${prefix}shopId", session.shopId)
                .putString("${prefix}shopName", session.shopName)
                .putString("${prefix}role", session.role.firestoreKey)
                .putString("${prefix}email", session.email)
                .putString("${prefix}displayName", session.displayName)
                .putLong("${prefix}savedAt", System.currentTimeMillis())
                .apply()
        }
    }

    private fun loadCachedSession(uid: String, email: String, fallbackDisplayName: String): ShopSession? {
        val prefs = sessionPrefs ?: return null
        return runCatching {
            val prefix = "uid_${uid}_"
            val shopId = prefs.getString("${prefix}shopId", null)?.trim().orEmpty()
            if (shopId.isEmpty()) return null
            val roleKey = prefs.getString("${prefix}role", null).orEmpty()
            val role = UserRole.fromFirestoreKey(roleKey) ?: return null
            val shopName = prefs.getString("${prefix}shopName", null)?.takeIf { it.isNotBlank() }
                ?: DEFAULT_SHOP_NAME
            val savedEmail = prefs.getString("${prefix}email", null)?.trim().orEmpty().ifBlank { email }
            val savedName = prefs.getString("${prefix}displayName", null)?.trim().orEmpty().ifBlank { fallbackDisplayName }
            ShopSession(
                shopId = shopId,
                shopName = shopName,
                role = role,
                userId = uid,
                email = savedEmail,
                displayName = savedName
            )
        }.getOrNull()
    }

    private fun clearCachedSession(uid: String) {
        val prefs = sessionPrefs ?: return
        runCatching {
            val prefix = "uid_${uid}_"
            prefs.edit()
                .remove("${prefix}shopId")
                .remove("${prefix}shopName")
                .remove("${prefix}role")
                .remove("${prefix}email")
                .remove("${prefix}displayName")
                .remove("${prefix}savedAt")
                .apply()
        }
    }

    fun loadOfflineFallbackSession(user: FirebaseUser): ShopSession? {
        val uid = user.uid
        val email = user.email?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val displayName = user.displayName?.trim().orEmpty().ifBlank {
            email.substringBefore("@").ifBlank { "مستخدم" }
        }
        loadCachedSession(uid, email, displayName)?.let { return it }
        if (email == KNOWN_OWNER_EMAIL) {
            return ShopSession(
                shopId = uid,
                shopName = DEFAULT_SHOP_NAME,
                role = UserRole.MANAGER,
                userId = uid,
                email = email,
                displayName = displayName.ifBlank { "المدير" }
            )
        }
        return null
    }

    private suspend fun resolveQuotaFallbackSession(
        user: FirebaseUser,
        uid: String,
        email: String,
        displayName: String
    ): ShopSession? {
        loadCachedSession(uid, email, displayName)?.let { return it }
        val cachedOwnShop = runCatching {
            db.collection("shops").document(uid).get(Source.CACHE).await()
        }.getOrNull()?.takeIf { it.exists() }
        if (cachedOwnShop != null || email == KNOWN_OWNER_EMAIL) {
            val shopName = cachedOwnShop?.getString("name")?.takeIf { it.isNotBlank() } ?: DEFAULT_SHOP_NAME
            return ShopSession(
                shopId = uid,
                shopName = shopName,
                role = UserRole.MANAGER,
                userId = uid,
                email = email,
                displayName = displayName.ifBlank { "المدير" }
            )
        }
        return null
    }

    /**
     * Resolves the signed-in user's authoritative shop membership and role from Firestore.
     * - Existing member: verifies active membership under shops/{shopId}/members/{uid}.
     * - Invited employee: atomically claims cashier membership via member_invites/{emailLower}.
     * - Existing legacy owner (zainmuteea@gmail.com or any user with legacy users/{uid} data):
     *   bootstraps shops/{uid} as manager and performs idempotent, non-destructive data migration.
     * - Brand-new user with no invite and no legacy data: returns NeedsOnboarding so an employee
     *   never accidentally creates an empty Manager shop before being invited.
     */
    suspend fun resolveOrBootstrapSession(user: FirebaseUser): ShopResolutionState {
        val uid = user.uid
        val email = user.email?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val displayName = user.displayName?.trim().orEmpty().ifBlank {
            email.substringBefore("@").ifBlank { "مستخدم" }
        }
        if (email.isBlank() || !EMAIL_REGEX.matches(email)) {
            return ShopResolutionState.Error("تعذر التحقق من البريد الإلكتروني لهذا الحساب")
        }

        return try {
            // 1. Check existing user_shops/{uid} mapping (CACHE FIRST to save free-tier reads)
            val cachedUserShop = runCatching {
                db.collection("user_shops").document(uid).get(Source.CACHE).await()
            }.getOrNull()?.takeIf { it.exists() }

            val userShopSnap = cachedUserShop ?: run {
                if (FirestoreErrorHandler.isQuotaExceeded.value) {
                    resolveQuotaFallbackSession(user, uid, email, displayName)?.let { cached ->
                        if (BuildConfig.DEBUG) Log.w(TAG, "Quota exceeded flag set; resuming cached ShopSession uid=$uid")
                        return ShopResolutionState.Active(cached)
                    }
                    return ShopResolutionState.Error(FirestoreErrorHandler.QUOTA_EXCEEDED_MESSAGE_AR)
                }
                runCatching {
                    db.collection("user_shops").document(uid).get(Source.SERVER).await()
                }.getOrElse { ex ->
                    if (FirestoreErrorHandler.isQuotaExceededError(ex)) {
                        FirestoreErrorHandler.markQuotaExceeded()
                        resolveQuotaFallbackSession(user, uid, email, displayName)?.let { cached ->
                            if (BuildConfig.DEBUG) Log.w(TAG, "Quota exceeded; resuming cached ShopSession uid=$uid shopId=${cached.shopId}")
                            return ShopResolutionState.Active(cached)
                        }
                        return ShopResolutionState.Error(FirestoreErrorHandler.QUOTA_EXCEEDED_MESSAGE_AR)
                    }
                    resolveQuotaFallbackSession(user, uid, email, displayName)?.let { cached ->
                        if (BuildConfig.DEBUG) Log.w(TAG, "Offline/read error; resuming cached ShopSession uid=$uid shopId=${cached.shopId}")
                        return ShopResolutionState.Active(cached)
                    }
                    db.collection("user_shops").document(uid).get(Source.DEFAULT).await()
                }
            }

            if (userShopSnap.exists()) {
                val shopId = (userShopSnap.getString("shopId") ?: "").trim()
                if (shopId.isNotEmpty()) {
                    // Edge-case recovery: if an employee accidentally created an empty self-shop
                    // (shopId == uid) before their Manager invited them, automatically relink
                    // them to the Manager's exact shopId so both share the single unified shop.
                    if (shopId == uid && email != KNOWN_OWNER_EMAIL) {
                        val pendingInvite = fetchPendingInvite(email)
                        if (pendingInvite != null && pendingInvite.shopId.isNotBlank() && pendingInvite.shopId != uid) {
                            val ownShopIsEmpty = runCatching {
                                db.collection("shops").document(uid)
                                    .collection("products").limit(1).get(Source.CACHE).await().isEmpty
                            }.getOrElse {
                                runCatching {
                                    db.collection("shops").document(uid)
                                        .collection("products").limit(1).get().await().isEmpty
                                }.getOrDefault(false)
                            }
                            if (ownShopIsEmpty) {
                                Log.i(
                                    TAG,
                                    "Relinking employee ($email) from empty self-shop ($uid) to Manager shopId=${pendingInvite.shopId}"
                                )
                                runCatching { db.collection("user_shops").document(uid).delete().await() }
                                val claimed = claimCashierInvite(user, email, pendingInvite)
                                Log.i(
                                    TAG,
                                    "Resolved ShopSession: uid=$uid email=$email role=${claimed.role.firestoreKey} shopId=${claimed.shopId}"
                                )
                                return ShopResolutionState.Active(claimed)
                            }
                        }
                    }

                    val memberRef = db.collection("shops").document(shopId)
                        .collection("members").document(uid)
                    val memberSnap = runCatching {
                        memberRef.get(Source.CACHE).await()
                    }.getOrNull()?.takeIf { it.exists() } ?: run {
                        if (FirestoreErrorHandler.isQuotaExceeded.value) {
                            resolveQuotaFallbackSession(user, uid, email, displayName)?.let { cached ->
                                if (BuildConfig.DEBUG) Log.w(TAG, "Quota exceeded flag set on member lookup; resuming cached ShopSession uid=$uid")
                                return ShopResolutionState.Active(cached)
                            }
                            return ShopResolutionState.Error(FirestoreErrorHandler.QUOTA_EXCEEDED_MESSAGE_AR)
                        }
                        runCatching {
                            memberRef.get(Source.SERVER).await()
                        }.getOrElse { ex ->
                            if (FirestoreErrorHandler.isQuotaExceededError(ex)) {
                                FirestoreErrorHandler.markQuotaExceeded()
                                resolveQuotaFallbackSession(user, uid, email, displayName)?.let { cached ->
                                    if (BuildConfig.DEBUG) Log.w(TAG, "Quota exceeded on member lookup; resuming cached ShopSession uid=$uid")
                                    return ShopResolutionState.Active(cached)
                                }
                                return ShopResolutionState.Error(FirestoreErrorHandler.QUOTA_EXCEEDED_MESSAGE_AR)
                            }
                            resolveQuotaFallbackSession(user, uid, email, displayName)?.let { cached ->
                                if (BuildConfig.DEBUG) Log.w(TAG, "Read error on member lookup; resuming cached ShopSession uid=$uid")
                                return ShopResolutionState.Active(cached)
                            }
                            memberRef.get(Source.DEFAULT).await()
                        }
                    }

                    val member = memberSnap.toShopMember()
                    if (member != null && member.active) {
                        val shopRef = db.collection("shops").document(shopId)
                        val shopSnap = runCatching {
                            shopRef.get(Source.CACHE).await()
                        }.getOrNull()?.takeIf { it.exists() } ?: if (FirestoreErrorHandler.isQuotaExceeded.value) {
                            null
                        } else {
                            runCatching { shopRef.get(Source.SERVER).await() }
                                .onFailure { ex ->
                                    if (FirestoreErrorHandler.isQuotaExceededError(ex)) {
                                        FirestoreErrorHandler.markQuotaExceeded()
                                    }
                                }
                                .getOrNull()
                        }
                        val shopName = shopSnap?.getString("name")?.takeIf { it.isNotBlank() } ?: DEFAULT_SHOP_NAME

                        // One-time non-destructive migration for owner; NEVER re-run after migration completes, reset, or during quota outage.
                        val legacyMigrationDone = shopSnap?.getBoolean("legacyMigrationDone") == true
                        val wasReset = shopSnap?.getTimestamp("lastResetAt") != null
                        if (shopSnap != null && !FirestoreErrorHandler.isQuotaExceeded.value &&
                            member.role == UserRole.MANAGER && shopId == uid && !legacyMigrationDone && !wasReset
                        ) {
                            runCatching { migrateLegacyUserDataNonDestructive(uid, shopId) }
                                .onFailure { Log.w(TAG, "Non-fatal legacy migration check issue", it) }
                        }

                        val activeSession = ShopSession(
                            shopId = shopId,
                            shopName = shopName,
                            role = member.role,
                            userId = uid,
                            email = email,
                            displayName = member.displayName.ifBlank { displayName }
                        )
                        saveCachedSession(activeSession)
                        Log.i(
                            TAG,
                            "Resolved ShopSession: uid=$uid email=$email role=${activeSession.role.firestoreKey} shopId=${activeSession.shopId}"
                        )
                        return ShopResolutionState.Active(activeSession)
                    } else {
                        // Manager removed or deactivated this employee — clean up stale user_shops link and cached session
                        clearCachedSession(uid)
                        runCatching { db.collection("user_shops").document(uid).delete().await() }
                        return ShopResolutionState.Revoked(
                            email = email,
                            message = "تم إيقاف صلاحية هذا الحساب من قبل مدير المتجر. تواصل مع المدير لإعادة إضافتك."
                        )
                    }
                }
            }

            // 2. Check pending cashier invitation by normalized email
            val invite = fetchPendingInvite(email)
            if (invite != null && invite.shopId.isNotBlank()) {
                val claimed = claimCashierInvite(user, email, invite)
                Log.i(
                    TAG,
                    "Resolved ShopSession (invite): uid=$uid email=$email role=${claimed.role.firestoreKey} shopId=${claimed.shopId}"
                )
                return ShopResolutionState.Active(claimed)
            }

            // 3. Auto-bootstrap existing owner (zainmuteea@gmail.com) or any account with legacy users/{uid} data
            val hasLegacyData = email == KNOWN_OWNER_EMAIL || hasLegacyUserCollections(uid)
            if (hasLegacyData) {
                val session = createShopAndMigrateLegacy(
                    user = user,
                    email = email,
                    displayName = displayName,
                    shopName = DEFAULT_SHOP_NAME
                )
                Log.i(
                    TAG,
                    "Resolved ShopSession (bootstrap): uid=$uid email=$email role=${session.role.firestoreKey} shopId=${session.shopId}"
                )
                return ShopResolutionState.Active(session)
            }

            // 4. Brand-new email with no pending invite & no legacy data
            ShopResolutionState.NeedsOnboarding(
                email = email,
                displayName = displayName,
                infoMessage = "لم يتم العثور على دعوة كاشير لهذا البريد بعد. إذا كنت موظفاً، اطلب من المدير إضافة إيميلك من الإعدادات ثم اضغط (إعادة التحقق)."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.GET, "user_shops/$uid")
            if (FirestoreErrorHandler.isQuotaExceededError(e)) {
                FirestoreErrorHandler.markQuotaExceeded()
                resolveQuotaFallbackSession(user, uid, email, displayName)?.let { cached ->
                    if (BuildConfig.DEBUG) Log.w(TAG, "Quota exceeded in outer catch; resuming cached ShopSession uid=$uid")
                    return ShopResolutionState.Active(cached)
                }
                return ShopResolutionState.Error(FirestoreErrorHandler.QUOTA_EXCEEDED_MESSAGE_AR)
            }
            ShopResolutionState.Error("تعذر تحميل صلاحيات المتجر: ${e.localizedMessage ?: "تحقق من الإنترنت"}")
        }
    }

    private suspend fun fetchPendingInvite(email: String): ShopInvite? {
        val cachedSnap = runCatching {
            db.collection("member_invites").document(email).get(Source.CACHE).await()
        }.getOrNull()?.takeIf { it.exists() }
        val inviteSnap = cachedSnap ?: run {
            if (FirestoreErrorHandler.isQuotaExceeded.value) return null
            runCatching {
                db.collection("member_invites").document(email).get(Source.SERVER).await()
            }.onFailure {
                if (FirestoreErrorHandler.isQuotaExceededError(it)) {
                    FirestoreErrorHandler.markQuotaExceeded()
                }
            }.getOrElse {
                runCatching {
                    db.collection("member_invites").document(email).get(Source.DEFAULT).await()
                }.getOrNull()
            }
        }
        val invite = inviteSnap?.toShopInvite()
        return if (invite != null && invite.status == "pending") invite else null
    }

    suspend fun createNewShopAsManager(
        user: FirebaseUser,
        shopName: String = DEFAULT_SHOP_NAME
    ): Result<ShopSession> {
        val email = user.email?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val displayName = user.displayName?.trim().orEmpty().ifBlank {
            email.substringBefore("@").ifBlank { "المدير" }
        }
        return try {
            val session = createShopAndMigrateLegacy(
                user = user,
                email = email,
                displayName = displayName,
                shopName = shopName.trim().ifBlank { DEFAULT_SHOP_NAME }
            )
            Result.success(session)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, "shops/${user.uid}")
            Result.failure(e)
        }
    }

    private suspend fun claimCashierInvite(
        user: FirebaseUser,
        email: String,
        invite: ShopInvite
    ): ShopSession {
        val uid = user.uid
        val resolvedName = invite.employeeName.trim()
            .ifBlank { user.displayName?.trim().orEmpty() }
            .ifBlank { email.substringBefore("@") }
            .take(120)

        val batch = db.batch()
        val memberRef = db.collection("shops").document(invite.shopId)
            .collection("members").document(uid)
        batch.set(
            memberRef,
            mapOf(
                "uid" to uid,
                "email" to email,
                "displayName" to resolvedName,
                "role" to UserRole.CASHIER.firestoreKey,
                "active" to true,
                "addedByUid" to invite.invitedByUid.ifBlank { invite.shopId },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("user_shops").document(uid),
            mapOf(
                "shopId" to invite.shopId,
                "role" to UserRole.CASHIER.firestoreKey,
                "email" to email,
                "displayName" to resolvedName,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        val acceptPatch = mapOf(
            "status" to "accepted",
            "updatedAt" to FieldValue.serverTimestamp()
        )
        batch.update(db.collection("member_invites").document(email), acceptPatch)
        batch.update(
            db.collection("shops").document(invite.shopId)
                .collection("invites").document(email),
            acceptPatch
        )
        batch.commit().await()

        val session = ShopSession(
            shopId = invite.shopId,
            shopName = invite.shopName.ifBlank { DEFAULT_SHOP_NAME },
            role = UserRole.CASHIER,
            userId = uid,
            email = email,
            displayName = resolvedName
        )
        saveCachedSession(session)
        return session
    }

    private suspend fun createShopAndMigrateLegacy(
        user: FirebaseUser,
        email: String,
        displayName: String,
        shopName: String
    ): ShopSession {
        val uid = user.uid
        val safeShopName = shopName.trim().take(120).ifBlank { DEFAULT_SHOP_NAME }
        val safeDisplayName = displayName.trim().take(120).ifBlank { "المدير" }

        val shopRef = db.collection("shops").document(uid)
        val shopExists = runCatching { shopRef.get(Source.CACHE).await().exists() }.getOrDefault(false) ||
            runCatching { shopRef.get().await().exists() }.getOrDefault(false)
        val memberRef = shopRef.collection("members").document(uid)
        val memberExists = runCatching { memberRef.get(Source.CACHE).await().exists() }.getOrDefault(false) ||
            runCatching { memberRef.get().await().exists() }.getOrDefault(false)
        val linkRef = db.collection("user_shops").document(uid)
        val linkExists = runCatching { linkRef.get(Source.CACHE).await().exists() }.getOrDefault(false) ||
            runCatching { linkRef.get().await().exists() }.getOrDefault(false)

        if (!shopExists || !memberExists || !linkExists) {
            val batch = db.batch()
            if (!shopExists) {
                batch.set(
                    shopRef,
                    mapOf(
                        "name" to safeShopName,
                        "ownerUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            if (!memberExists) {
                batch.set(
                    memberRef,
                    mapOf(
                        "uid" to uid,
                        "email" to email,
                        "displayName" to safeDisplayName,
                        "role" to UserRole.MANAGER.firestoreKey,
                        "active" to true,
                        "addedByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            if (!linkExists) {
                batch.set(
                    linkRef,
                    mapOf(
                        "shopId" to uid,
                        "role" to UserRole.MANAGER.firestoreKey,
                        "email" to email,
                        "displayName" to safeDisplayName,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }

        // One-time non-destructive migration of all legacy users/{uid}/... collections
        val existingShopSnap = runCatching { shopRef.get().await() }.getOrNull()
        val legacyMigrationDone = existingShopSnap?.getBoolean("legacyMigrationDone") == true
        val wasReset = existingShopSnap?.getTimestamp("lastResetAt") != null
        if (!legacyMigrationDone && !wasReset) {
            runCatching { migrateLegacyUserDataNonDestructive(uid, uid) }
                .onFailure { Log.w(TAG, "Legacy data migration partial failure (retryable next login)", it) }
        }

        val session = ShopSession(
            shopId = uid,
            shopName = safeShopName,
            role = UserRole.MANAGER,
            userId = uid,
            email = email,
            displayName = safeDisplayName
        )
        saveCachedSession(session)
        return session
    }

    private suspend fun hasLegacyUserCollections(uid: String): Boolean {
        val legacyRoot = db.collection("users").document(uid)
        val collectionsToProbe = listOf("products", "debts", "sales", "invoices", "suppliers")
        for (colName in collectionsToProbe) {
            val hasAny = runCatching {
                !legacyRoot.collection(colName).limit(1).get().await().isEmpty
            }.getOrDefault(false)
            if (hasAny) return true
        }
        return false
    }

    /**
     * Copies legacy users/{uid}/{products,sales,invoices,debts,debt_payments,suppliers,...}
     * into shops/{shopId}/... preserving document IDs so it is 100% idempotent (zero duplicates)
     * and strictly non-destructive (never deletes legacy documents).
     */
    private suspend fun migrateLegacyUserDataNonDestructive(uid: String, shopId: String) {
        val legacyRoot = db.collection("users").document(uid)
        val shopRoot = db.collection("shops").document(shopId)

        // 1. Products -> shops/{shopId}/products (cashier-safe) + shops/{shopId}/product_costs (manager-only)
        // Deduplicates strictly by docId, normalized name, AND non-empty barcode; never deletes legacy docs.
        val legacyProducts = runCatching {
            legacyRoot.collection("products").get().await().documents
        }.getOrDefault(emptyList())
        if (legacyProducts.isNotEmpty()) {
            val existingProductDocs = runCatching {
                shopRoot.collection("products").get().await().documents
            }.getOrDefault(emptyList())
            val existingProductIds = existingProductDocs.map { it.id }.toMutableSet()
            val existingDocIdByName = HashMap<String, String>()
            val existingDocIdByBarcode = HashMap<String, String>()
            existingProductDocs.forEach { d ->
                val parsed = d.toProductEntity() ?: return@forEach
                val normName = parsed.name.trim().lowercase(Locale.ROOT)
                if (normName.isNotEmpty()) existingDocIdByName[normName] = d.id
                val normBarcode = parsed.barcode.trim().lowercase(Locale.ROOT)
                if (normBarcode.isNotEmpty()) existingDocIdByBarcode[normBarcode] = d.id
            }

            val existingCostIds = runCatching {
                shopRoot.collection("product_costs").get().await().documents.map { it.id }.toMutableSet()
            }.getOrDefault(mutableSetOf())

            for (doc in legacyProducts) {
                val legacyPurchaseCost = doc.getDouble("wholesalePrice") ?: 0.0
                val rawProduct = doc.toProductEntity(wholesalePriceOverride = legacyPurchaseCost) ?: continue
                val normalizedCategory = ProductCategory.fromStorageKey(rawProduct.category).storageKey
                val product = rawProduct.copy(
                    category = normalizedCategory,
                    wholesaleSalePrice = 0.0
                )
                val normName = product.name.trim().lowercase(Locale.ROOT)
                val normBarcode = product.barcode.trim().lowercase(Locale.ROOT)
                val safeDocId = if (VALID_DOC_ID_REGEX.matches(doc.id)) {
                    doc.id
                } else {
                    "legacy_${doc.id.hashCode().let { if (it < 0) -it else it }}"
                }

                val matchedExistingId = when {
                    safeDocId in existingProductIds -> safeDocId
                    normName.isNotEmpty() && normName in existingDocIdByName -> existingDocIdByName[normName]
                    normBarcode.isNotEmpty() && normBarcode in existingDocIdByBarcode -> existingDocIdByBarcode[normBarcode]
                    else -> null
                }

                if (matchedExistingId != null) {
                    // Product already exists in unified shop — only backfill missing manager cost if needed
                    if (matchedExistingId !in existingCostIds && product.wholesalePrice > 0.0) {
                        runCatching {
                            shopRoot.collection("product_costs").document(matchedExistingId)
                                .set(productCostCreateMap(product.wholesalePrice))
                                .await()
                            existingCostIds.add(matchedExistingId)
                        }
                    }
                    continue
                }

                val batch = db.batch()
                batch.set(shopRoot.collection("products").document(safeDocId), productCreateMap(product))
                if (safeDocId !in existingCostIds) {
                    batch.set(
                        shopRoot.collection("product_costs").document(safeDocId),
                        productCostCreateMap(product.wholesalePrice)
                    )
                }
                val committed = runCatching { batch.commit().await() }.isSuccess
                if (committed) {
                    existingProductIds.add(safeDocId)
                    existingCostIds.add(safeDocId)
                    if (normName.isNotEmpty()) existingDocIdByName[normName] = safeDocId
                    if (normBarcode.isNotEmpty()) existingDocIdByBarcode[normBarcode] = safeDocId
                }
            }
        }

        // 2. Sales
        migrateSimpleCollection(
            legacyDocs = runCatching { legacyRoot.collection("sales").get().await().documents }.getOrDefault(emptyList()),
            targetCol = shopRoot.collection("sales")
        ) { doc ->
            doc.toSaleEntity()?.let { saleCreateMap(it, cashierUid = uid) }
        }

        // 3. Invoices (converted to profit-free receipts)
        migrateSimpleCollection(
            legacyDocs = runCatching { legacyRoot.collection("invoices").get().await().documents }.getOrDefault(emptyList()),
            targetCol = shopRoot.collection("invoices")
        ) { doc ->
            doc.toInvoiceWithItems()?.let { inv ->
                if (inv.items.isNotEmpty()) {
                    invoiceCreateMap(inv.invoice, inv.items, cashierUid = uid)
                } else null
            }
        }

        // 4. Customer Debts & Payments
        migrateSimpleCollection(
            legacyDocs = runCatching { legacyRoot.collection("debts").get().await().documents }.getOrDefault(emptyList()),
            targetCol = shopRoot.collection("debts")
        ) { doc ->
            doc.toDebtEntity()?.let { debtCreateMap(it) }
        }

        migrateSimpleCollection(
            legacyDocs = runCatching { legacyRoot.collection("debt_payments").get().await().documents }.getOrDefault(emptyList()),
            targetCol = shopRoot.collection("debt_payments")
        ) { doc ->
            doc.toDebtPaymentEntity()?.let { debtPaymentCreateMap(it) }
        }

        // 5. Suppliers, Supplier Debts & Supplier Payments
        migrateSimpleCollection(
            legacyDocs = runCatching { legacyRoot.collection("suppliers").get().await().documents }.getOrDefault(emptyList()),
            targetCol = shopRoot.collection("suppliers")
        ) { doc ->
            doc.toSupplierEntity()?.let { supplierCreateMap(it) }
        }

        migrateSimpleCollection(
            legacyDocs = runCatching { legacyRoot.collection("supplier_debts").get().await().documents }.getOrDefault(emptyList()),
            targetCol = shopRoot.collection("supplier_debts")
        ) { doc ->
            doc.toSupplierDebtEntity()?.let { supplierDebtCreateMap(it) }
        }

        migrateSimpleCollection(
            legacyDocs = runCatching { legacyRoot.collection("supplier_payments").get().await().documents }.getOrDefault(emptyList()),
            targetCol = shopRoot.collection("supplier_payments")
        ) { doc ->
            doc.toSupplierPaymentEntity()?.let { supplierPaymentCreateMap(it) }
        }

        // Persist one-time completion flag so deleted legacy products can never be resurrected on next login.
        runCatching {
            shopRoot.update(
                mapOf(
                    "legacyMigrationDone" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }.onFailure {
            Log.w(TAG, "Could not persist legacyMigrationDone flag", it)
        }
    }

    private suspend fun migrateSimpleCollection(
        legacyDocs: List<com.google.firebase.firestore.DocumentSnapshot>,
        targetCol: com.google.firebase.firestore.CollectionReference,
        mapper: (com.google.firebase.firestore.DocumentSnapshot) -> Map<String, Any>?
    ) {
        if (legacyDocs.isEmpty()) return
        val existingIds = runCatching {
            targetCol.get().await().documents.map { it.id }.toSet()
        }.getOrDefault(emptySet())

        for (doc in legacyDocs) {
            if (doc.id in existingIds) continue
            val payload = mapper(doc) ?: continue
            runCatching { targetCol.document(doc.id).set(payload).await() }
        }
    }

    // =========================================================================
    // Manager Team Management (Members & Invites)
    // =========================================================================

    fun observeMembers(shopId: String, role: UserRole): Flow<List<ShopMember>> {
        if (role != UserRole.MANAGER) return flowOf(emptyList())
        return kotlinx.coroutines.flow.flow {
            val colRef = db.collection("shops").document(shopId).collection("members")
            val cached = runCatching { colRef.limit(50).get(Source.CACHE).await() }.getOrNull()
            if (cached != null && !cached.isEmpty) {
                emit(
                    cached.documents.mapNotNull { it.toShopMember() }
                        .sortedWith(compareBy<ShopMember> { it.role != UserRole.MANAGER }.thenBy { it.email })
                )
            }
            if (!FirestoreErrorHandler.isQuotaExceeded.value) {
                val server = runCatching { colRef.limit(50).get(Source.SERVER).await() }
                    .onFailure {
                        if (FirestoreErrorHandler.isQuotaExceededError(it)) {
                            FirestoreErrorHandler.markQuotaExceeded()
                        }
                    }
                    .getOrNull()
                if (server != null) {
                    emit(
                        server.documents.mapNotNull { it.toShopMember() }
                            .sortedWith(compareBy<ShopMember> { it.role != UserRole.MANAGER }.thenBy { it.email })
                    )
                }
            }
        }
    }

    fun observeInvites(shopId: String, role: UserRole): Flow<List<ShopInvite>> {
        if (role != UserRole.MANAGER) return flowOf(emptyList())
        return kotlinx.coroutines.flow.flow {
            val colRef = db.collection("shops").document(shopId).collection("invites")
            val cached = runCatching { colRef.limit(50).get(Source.CACHE).await() }.getOrNull()
            if (cached != null && !cached.isEmpty) {
                emit(
                    cached.documents.mapNotNull { it.toShopInvite() }
                        .sortedByDescending { it.createdAtMillis }
                )
            }
            if (!FirestoreErrorHandler.isQuotaExceeded.value) {
                val server = runCatching { colRef.limit(50).get(Source.SERVER).await() }
                    .onFailure {
                        if (FirestoreErrorHandler.isQuotaExceededError(it)) {
                            FirestoreErrorHandler.markQuotaExceeded()
                        }
                    }
                    .getOrNull()
                if (server != null) {
                    emit(
                        server.documents.mapNotNull { it.toShopInvite() }
                            .sortedByDescending { it.createdAtMillis }
                    )
                }
            }
        }
    }

    suspend fun inviteCashier(
        shopId: String,
        shopName: String,
        managerUid: String,
        managerEmail: String,
        employeeEmail: String,
        employeeName: String,
        employeePassword: String = ""
    ): Result<InviteCashierResult> {
        val normalizedEmail = employeeEmail.trim().lowercase(Locale.ROOT)
        if (!EMAIL_REGEX.matches(normalizedEmail)) {
            return Result.failure(IllegalArgumentException("صيغة البريد الإلكتروني للموظف غير صحيحة"))
        }
        if (normalizedEmail == managerEmail.trim().lowercase(Locale.ROOT)) {
            return Result.failure(IllegalArgumentException("لا يمكن دعوة بريد المدير نفسه ككاشير"))
        }
        if (employeePassword.isNotEmpty() && employeePassword.length < 6) {
            return Result.failure(IllegalArgumentException("كلمة المرور يجب أن تكون 6 أحرف على الأقل"))
        }
        val cleanName = employeeName.trim().take(120).ifBlank { normalizedEmail.substringBefore("@") }
        val payload = mapOf(
            "shopId" to shopId,
            "shopName" to shopName.trim().take(120).ifBlank { DEFAULT_SHOP_NAME },
            "email" to normalizedEmail,
            "employeeName" to cleanName,
            "role" to UserRole.CASHIER.firestoreKey,
            "status" to "pending",
            "invitedByUid" to managerUid,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        return try {
            val batch = db.batch()
            batch.set(db.collection("member_invites").document(normalizedEmail), payload)
            batch.set(
                db.collection("shops").document(shopId)
                    .collection("invites").document(normalizedEmail),
                payload
            )
            batch.commit().await()

            if (employeePassword.isEmpty()) {
                return Result.success(
                    InviteCashierResult(
                        email = normalizedEmail,
                        displayName = cleanName,
                        authAccountCreated = false,
                        accountAlreadyExisted = false,
                        statusMessage = "تمت إضافة دعوة الكاشير ($normalizedEmail) بنجاح — يمكنه الآن الدخول بإيميله"
                    )
                )
            }

            val ctx = applicationContext ?: runCatching { FirebaseApp.getInstance().applicationContext }.getOrNull()
                ?: return Result.failure(
                    IllegalStateException("تم حفظ الدعوة، لكن تعذر تهيئة خدمة إنشاء كلمة المرور على هذا الجهاز.")
                )

            when (
                val provision = EmailAuthHelper.provisionCashierAccount(
                    context = ctx,
                    displayName = cleanName,
                    email = normalizedEmail,
                    password = employeePassword
                )
            ) {
                CashierProvisionResult.Created -> Result.success(
                    InviteCashierResult(
                        email = normalizedEmail,
                        displayName = cleanName,
                        authAccountCreated = true,
                        accountAlreadyExisted = false,
                        statusMessage = "تم إنشاء حساب الكاشير ($normalizedEmail) بنجاح — يمكنه الدخول الآن بالبريد وكلمة المرور"
                    )
                )
                CashierProvisionResult.AlreadyExists -> Result.success(
                    InviteCashierResult(
                        email = normalizedEmail,
                        displayName = cleanName,
                        authAccountCreated = false,
                        accountAlreadyExisted = true,
                        statusMessage = "تمت إضافة دعوة ($normalizedEmail)، لكن هذا البريد مسجل مسبقاً — يمكن للموظف الدخول بكلمة مروره الحالية للانضمام لمتجرك"
                    )
                )
                is CashierProvisionResult.Failure -> Result.failure(
                    IllegalStateException("تم حفظ الدعوة، لكن تعذر إنشاء كلمة المرور: ${provision.message}")
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, "member_invites/$normalizedEmail")
            Result.failure(e)
        }
    }

    suspend fun revokeInvite(shopId: String, employeeEmail: String): Result<Unit> {
        val normalizedEmail = employeeEmail.trim().lowercase(Locale.ROOT)
        if (normalizedEmail.isBlank()) return Result.success(Unit)
        return try {
            val batch = db.batch()
            batch.delete(db.collection("member_invites").document(normalizedEmail))
            batch.delete(
                db.collection("shops").document(shopId)
                    .collection("invites").document(normalizedEmail)
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, "shops/$shopId/invites/$normalizedEmail")
            Result.failure(e)
        }
    }

    suspend fun removeMember(shopId: String, member: ShopMember): Result<Unit> {
        if (member.role == UserRole.MANAGER || member.uid == shopId) {
            return Result.failure(IllegalArgumentException("لا يمكن إزالة حساب مدير المتجر"))
        }
        return try {
            val normalizedEmail = member.email.trim().lowercase(Locale.ROOT)
            val batch = db.batch()
            batch.delete(
                db.collection("shops").document(shopId)
                    .collection("members").document(member.uid)
            )
            batch.delete(db.collection("user_shops").document(member.uid))
            if (normalizedEmail.isNotBlank()) {
                batch.delete(db.collection("member_invites").document(normalizedEmail))
                batch.delete(
                    db.collection("shops").document(shopId)
                        .collection("invites").document(normalizedEmail)
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, "shops/$shopId/members/${member.uid}")
            Result.failure(e)
        }
    }
}
