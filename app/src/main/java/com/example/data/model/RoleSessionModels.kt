package com.example.data.model

import android.content.Context

enum class UserRole(
    val storageKey: String,
    val arabicTitle: String,
    val subtitle: String,
    val defaultPin: String,
    val allowedTabs: List<AppTab>,
    val canManageInventory: Boolean,
    val canSell: Boolean,
    val canManageDebts: Boolean,
    val canDeleteRecords: Boolean,
    val canManagePins: Boolean
) {
    MANAGER(
        storageKey = "MANAGER",
        arabicTitle = "المدير",
        subtitle = "صلاحية كاملة لجميع الأقسام والإعدادات",
        defaultPin = "1111",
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
        canManagePins = true
    ),
    CASHIER(
        storageKey = "CASHIER",
        arabicTitle = "كاشير / مبيعات",
        subtitle = "المبيعات ونقطة البيع والديون فقط (بدون حذف)",
        defaultPin = "2222",
        allowedTabs = listOf(
            AppTab.SALES,
            AppTab.DEBTS
        ),
        canManageInventory = false,
        canSell = true,
        canManageDebts = true,
        canDeleteRecords = false,
        canManagePins = false
    ),
    INVENTORY(
        storageKey = "INVENTORY",
        arabicTitle = "مسؤول المخزون",
        subtitle = "إدارة أصناف وكميات المخزون فقط",
        defaultPin = "3333",
        allowedTabs = listOf(
            AppTab.INVENTORY
        ),
        canManageInventory = true,
        canSell = false,
        canManageDebts = false,
        canDeleteRecords = false,
        canManagePins = false
    );

    companion object {
        fun fromStorageKey(key: String?): UserRole? {
            if (key.isNullOrBlank()) return null
            return entries.firstOrNull { it.storageKey == key }
        }
    }
}

data class StorePinConfig(
    val managerPin: String = UserRole.MANAGER.defaultPin,
    val cashierPin: String = UserRole.CASHIER.defaultPin,
    val inventoryPin: String = UserRole.INVENTORY.defaultPin
) {
    fun resolveRole(enteredPin: String): UserRole? {
        val cleaned = enteredPin.trim()
        return when (cleaned) {
            managerPin -> UserRole.MANAGER
            cashierPin -> UserRole.CASHIER
            inventoryPin -> UserRole.INVENTORY
            else -> null
        }
    }

    fun validate(): String? {
        val pinRegex = Regex("^[0-9]{4,8}$")
        if (!pinRegex.matches(managerPin)) return "رمز المدير يجب أن يتكون من 4 إلى 8 أرقام"
        if (!pinRegex.matches(cashierPin)) return "رمز الكاشير يجب أن يتكون من 4 إلى 8 أرقام"
        if (!pinRegex.matches(inventoryPin)) return "رمز المخزون يجب أن يتكون من 4 إلى 8 أرقام"
        if (setOf(managerPin, cashierPin, inventoryPin).size < 3) {
            return "يجب أن يكون لكل دور رمز PIN مختلف عن الآخر"
        }
        return null
    }
}

enum class CloudSyncStatus(
    val shortLabel: String,
    val detailLabel: String
) {
    SYNCED(
        shortLabel = "متصل - مزامنة سحابية",
        detailLabel = "متصل بـ Firebase Firestore (souqshamel-db) • مزامنة فورية بين الأجهزة"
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

class PinSessionStorage(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getSavedRole(userId: String): UserRole? {
        val savedUid = prefs.getString(KEY_ACTIVE_UID, null)
        if (savedUid != userId) return null
        return UserRole.fromStorageKey(prefs.getString(KEY_ACTIVE_ROLE, null))
    }

    fun saveRoleSession(userId: String, role: UserRole) {
        prefs.edit()
            .putString(KEY_ACTIVE_UID, userId)
            .putString(KEY_ACTIVE_ROLE, role.storageKey)
            .apply()
    }

    fun clearRoleSession() {
        prefs.edit()
            .remove(KEY_ACTIVE_ROLE)
            .remove(KEY_ACTIVE_UID)
            .apply()
    }

    fun getCachedPins(): StorePinConfig {
        return StorePinConfig(
            managerPin = prefs.getString(KEY_MANAGER_PIN, UserRole.MANAGER.defaultPin)
                ?: UserRole.MANAGER.defaultPin,
            cashierPin = prefs.getString(KEY_CASHIER_PIN, UserRole.CASHIER.defaultPin)
                ?: UserRole.CASHIER.defaultPin,
            inventoryPin = prefs.getString(KEY_INVENTORY_PIN, UserRole.INVENTORY.defaultPin)
                ?: UserRole.INVENTORY.defaultPin
        )
    }

    fun cachePins(config: StorePinConfig) {
        prefs.edit()
            .putString(KEY_MANAGER_PIN, config.managerPin)
            .putString(KEY_CASHIER_PIN, config.cashierPin)
            .putString(KEY_INVENTORY_PIN, config.inventoryPin)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "almasnaa_pin_session_prefs"
        private const val KEY_ACTIVE_UID = "active_uid"
        private const val KEY_ACTIVE_ROLE = "active_role"
        private const val KEY_MANAGER_PIN = "pin_manager"
        private const val KEY_CASHIER_PIN = "pin_cashier"
        private const val KEY_INVENTORY_PIN = "pin_inventory"
    }
}
