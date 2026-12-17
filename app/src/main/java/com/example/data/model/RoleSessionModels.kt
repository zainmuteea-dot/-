package com.example.data.model

import android.content.Context
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

enum class UserRole(
    val storageKey: String,
    val firestoreKey: String,
    val arabicTitle: String,
    val subtitle: String,
    val allowedTabs: List<AppTab>,
    val canManageInventory: Boolean,
    val canSell: Boolean,
    val canManageDebts: Boolean,
    val canDeleteRecords: Boolean,
    val canViewProfits: Boolean,
    val canManageSuppliers: Boolean,
    val canManageTeam: Boolean,
    val canAccessSettings: Boolean
) {
    MANAGER(
        storageKey = "MANAGER",
        firestoreKey = "manager",
        arabicTitle = "المدير",
        subtitle = "صلاحية كاملة للمخزون والأرباح والموظفين والإعدادات",
        allowedTabs = listOf(
            AppTab.INVENTORY,
            AppTab.SALES,
            AppTab.PROFIT_TABLE,
            AppTab.DEBTS,
            AppTab.AI_ASSISTANT
        ),
        canManageInventory = true,
        canSell = true,
        canManageDebts = true,
        canDeleteRecords = true,
        canViewProfits = true,
        canManageSuppliers = true,
        canManageTeam = true,
        canAccessSettings = true
    ),
    CASHIER(
        storageKey = "CASHIER",
        firestoreKey = "cashier",
        arabicTitle = "كاشير / مبيعات",
        subtitle = "البيع والديون وإضافة منتج وكشف حسابك وتسليم النقدية (بدون أرباح أو تكاليف أو حذف)",
        allowedTabs = listOf(
            AppTab.SALES,
            AppTab.CASHIER_ADD_PRODUCT,
            AppTab.CASHIER_STATEMENT,
            AppTab.CASHIER_HANDOVER,
            AppTab.DEBTS
        ),
        canManageInventory = false,
        canSell = true,
        canManageDebts = true,
        canDeleteRecords = false,
        canViewProfits = false,
        canManageSuppliers = false,
        canManageTeam = false,
        canAccessSettings = false
    );

    companion object {
        fun fromFirestoreKey(key: String?): UserRole? {
            if (key.isNullOrBlank()) return null
            return entries.firstOrNull {
                it.firestoreKey.equals(key.trim(), ignoreCase = true) ||
                    it.storageKey.equals(key.trim(), ignoreCase = true)
            }
        }
    }
}

data class ShopSession(
    val shopId: String,
    val shopName: String,
    val role: UserRole,
    val userId: String,
    val email: String,
    val displayName: String
)

data class ShopMember(
    val uid: String,
    val email: String,
    val displayName: String,
    val role: UserRole,
    val active: Boolean,
    val addedByUid: String,
    val createdAtMillis: Long = 0L
)

data class ShopInvite(
    val shopId: String,
    val shopName: String,
    val email: String,
    val employeeName: String,
    val role: UserRole = UserRole.CASHIER,
    val status: String = "pending",
    val invitedByUid: String = "",
    val createdAtMillis: Long = 0L
)

enum class CashHandoverStatus(
    val firestoreKey: String,
    val arabicLabel: String
) {
    PENDING("pending", "بانتظار تأكيد المدير"),
    CONFIRMED("confirmed", "مؤكد"),
    REJECTED("rejected", "مرفوض");

    companion object {
        fun fromFirestoreKey(key: String?): CashHandoverStatus =
            entries.firstOrNull { it.firestoreKey.equals(key?.trim(), ignoreCase = true) } ?: PENDING
    }
}

data class CashHandover(
    val id: String = "",
    val cashierUid: String = "",
    val cashierName: String = "",
    val amount: Double = 0.0,
    val notes: String = "",
    val status: CashHandoverStatus = CashHandoverStatus.PENDING,
    val reviewedByUid: String = "",
    val reviewedByName: String = "",
    val rejectionReason: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val reviewedAtMillis: Long? = null
)

sealed interface ShopResolutionState {
    data object Loading : ShopResolutionState
    data class Active(val session: ShopSession) : ShopResolutionState
    data class NeedsOnboarding(
        val email: String,
        val displayName: String,
        val infoMessage: String? = null
    ) : ShopResolutionState
    data class Revoked(
        val email: String,
        val message: String
    ) : ShopResolutionState
    data class Error(val message: String) : ShopResolutionState
}

enum class CloudSyncStatus(
    val shortLabel: String,
    val detailLabel: String
) {
    SYNCED(
        shortLabel = "متصل - مزامنة سحابية",
        detailLabel = "متصل بـ Firebase Firestore (souqshamel-db) • مزامنة فورية ومحمية بالصلاحيات"
    ),
    SYNCING(
        shortLabel = "جاري المزامنة السحابية...",
        detailLabel = "يتم حفظ ومزامنة التعديلات مع السحابة الآن"
    ),
    OFFLINE(
        shortLabel = "غير متصل - وضع الأوفلاين",
        detailLabel = "تم حفظ البيانات محلياً وستتم المزامنة تلقائياً فور عودة الإنترنت"
    ),
    ERROR(
        shortLabel = "تعذر المزامنة مؤقتاً",
        detailLabel = "تحقق من اتصال الإنترنت أو صلاحيات الحساب"
    )
}

object DevicePinValidator {
    private val PIN_REGEX = Regex("^[0-9]{4,8}$")
    private val FORBIDDEN_WEAK_PINS = setOf(
        "0000", "1111", "2222", "3333", "4444", "5555", "6666", "7777", "8888", "9999",
        "1234", "4321", "12345", "123456", "000000", "111111", "222222", "333333"
    )

    fun validateNewPin(pin: String): String? {
        val cleaned = pin.trim()
        if (!PIN_REGEX.matches(cleaned)) {
            return "يجب أن يتكون رمز قفل الجهاز من 4 إلى 8 أرقام"
        }
        if (cleaned in FORBIDDEN_WEAK_PINS || cleaned.toSet().size == 1) {
            return "يرجى اختيار رمز أقوى (الرموز الافتراضية مثل 1111 و 2222 و 1234 غير مسموحة)"
        }
        return null
    }

    fun hashPin(pin: String, saltBase64: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = "$saltBase64:${pin.trim()}".toByteArray(Charsets.UTF_8)
        val hashed = digest.digest(input)
        return Base64.getEncoder().encodeToString(hashed)
    }

    fun generateSalt(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return Base64.getEncoder().encodeToString(bytes)
    }
}

/**
 * Per-account local device PIN lock interface.
 * Strictly locks/unlocks the current signed-in Firebase account on THIS device.
 * NEVER resolves or switches between Manager and Cashier roles.
 */
interface DevicePinLockGateway {
    fun hasPin(userId: String): Boolean
    fun setupPin(userId: String, newPin: String): String?
    fun verifyPin(userId: String, enteredPin: String): Boolean
    fun changePin(userId: String, currentPin: String, newPin: String): String?
    fun isUnlocked(userId: String): Boolean
    fun setUnlocked(userId: String, unlocked: Boolean)
    fun clearUnlock(userId: String)
}

class DevicePinLockStorage(context: Context) : DevicePinLockGateway {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun hasPin(userId: String): Boolean {
        val hash = prefs.getString(hashKey(userId), null)
        val salt = prefs.getString(saltKey(userId), null)
        return !hash.isNullOrBlank() && !salt.isNullOrBlank()
    }

    override fun setupPin(userId: String, newPin: String): String? {
        val validationError = DevicePinValidator.validateNewPin(newPin)
        if (validationError != null) return validationError
        val salt = DevicePinValidator.generateSalt()
        val hash = DevicePinValidator.hashPin(newPin, salt)
        prefs.edit()
            .putString(saltKey(userId), salt)
            .putString(hashKey(userId), hash)
            .putBoolean(unlockedKey(userId), true)
            .apply()
        return null
    }

    override fun verifyPin(userId: String, enteredPin: String): Boolean {
        val salt = prefs.getString(saltKey(userId), null) ?: return false
        val expectedHash = prefs.getString(hashKey(userId), null) ?: return false
        val candidateHash = DevicePinValidator.hashPin(enteredPin, salt)
        val matched = MessageDigest.isEqual(
            expectedHash.toByteArray(Charsets.UTF_8),
            candidateHash.toByteArray(Charsets.UTF_8)
        )
        if (matched) {
            setUnlocked(userId, true)
        }
        return matched
    }

    override fun changePin(userId: String, currentPin: String, newPin: String): String? {
        if (!verifyPin(userId, currentPin)) {
            return "رمز القفل الحالي غير صحيح"
        }
        return setupPin(userId, newPin)
    }

    override fun isUnlocked(userId: String): Boolean {
        return hasPin(userId) && prefs.getBoolean(unlockedKey(userId), false)
    }

    override fun setUnlocked(userId: String, unlocked: Boolean) {
        prefs.edit()
            .putBoolean(unlockedKey(userId), unlocked)
            .apply()
    }

    override fun clearUnlock(userId: String) {
        prefs.edit()
            .putBoolean(unlockedKey(userId), false)
            .apply()
    }

    private fun hashKey(userId: String) = "pin_hash_$userId"
    private fun saltKey(userId: String) = "pin_salt_$userId"
    private fun unlockedKey(userId: String) = "pin_unlocked_$userId"

    companion object {
        private const val PREFS_NAME = "almasnaa_device_pin_lock_v2"
    }
}
