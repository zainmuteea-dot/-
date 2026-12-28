package com.example.ui.util

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

data class NotificationPreferences(
    val enabled: Boolean = true,
    val lowStockAlerts: Boolean = true,
    val overdueDebtAlerts: Boolean = true,
    val lowStockThreshold: Int = 3
)

object AppNotificationManager {

    private const val PREFS_NAME = "almasnaa_notification_prefs"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_LOW_STOCK = "low_stock"
    private const val KEY_OVERDUE_DEBT = "overdue_debt"
    private const val KEY_THRESHOLD = "low_stock_threshold"
    private const val KEY_LAST_ALERT_DAY = "last_alert_day_key"

    const val CHANNEL_STORE_ALERTS = "almasnaa_store_alerts"
    private const val NOTIF_ID_TEST = 9001
    private const val NOTIF_ID_LOW_STOCK = 9002
    private const val NOTIF_ID_OVERDUE_DEBT = 9003

    fun loadPreferences(context: Context): NotificationPreferences {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return NotificationPreferences(
            enabled = prefs.getBoolean(KEY_ENABLED, true),
            lowStockAlerts = prefs.getBoolean(KEY_LOW_STOCK, true),
            overdueDebtAlerts = prefs.getBoolean(KEY_OVERDUE_DEBT, true),
            lowStockThreshold = prefs.getInt(KEY_THRESHOLD, 3).coerceIn(1, 50)
        )
    }

    fun savePreferences(context: Context, prefs: NotificationPreferences) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, prefs.enabled)
            .putBoolean(KEY_LOW_STOCK, prefs.lowStockAlerts)
            .putBoolean(KEY_OVERDUE_DEBT, prefs.overdueDebtAlerts)
            .putInt(KEY_THRESHOLD, prefs.lowStockThreshold.coerceIn(1, 50))
            .apply()
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_STORE_ALERTS,
                "تنبيهات متجر المصنعة",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "تنبيهات انخفاض المخزون والديون المتأخرة والتحديثات المهمة"
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.createNotificationChannel(channel)
        }
    }

    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    @SuppressLint("MissingPermission")
    fun sendTestNotification(context: Context, shopName: String): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_STORE_ALERTS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("تنبيه تجريبي — ${shopName.ifBlank { "متجر المصنعة" }}")
            .setContentText("تم تفعيل تنبيهات المخزون والديون بنجاح على هذا الجهاز.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()
        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_TEST, notification)
            true
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun notifyDailySummaryIfNeeded(
        context: Context,
        shopName: String,
        lowStockCount: Int,
        overdueDebtsCount: Int,
        todayKey: String
    ) {
        val prefs = loadPreferences(context)
        if (!prefs.enabled || !hasNotificationPermission(context)) return
        val storePrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (storePrefs.getString(KEY_LAST_ALERT_DAY, "") == todayKey) return
        if (lowStockCount <= 0 && overdueDebtsCount <= 0) return

        ensureChannel(context)
        val mgr = NotificationManagerCompat.from(context)
        var posted = false

        if (prefs.lowStockAlerts && lowStockCount > 0) {
            val n = NotificationCompat.Builder(context, CHANNEL_STORE_ALERTS)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("تنبيه المخزون — ${shopName.ifBlank { "متجر المصنعة" }}")
                .setContentText("يوجد $lowStockCount صنف منخفض أو نافد من المخزون.")
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(openAppIntent(context))
                .build()
            runCatching {
                mgr.notify(NOTIF_ID_LOW_STOCK, n)
                posted = true
            }
        }

        if (prefs.overdueDebtAlerts && overdueDebtsCount > 0) {
            val n = NotificationCompat.Builder(context, CHANNEL_STORE_ALERTS)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("ديون متأخرة — ${shopName.ifBlank { "متجر المصنعة" }}")
                .setContentText("يوجد $overdueDebtsCount دين عميل تجاوز تاريخ الاستحقاق.")
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(openAppIntent(context))
                .build()
            runCatching {
                mgr.notify(NOTIF_ID_OVERDUE_DEBT, n)
                posted = true
            }
        }

        if (posted) {
            storePrefs.edit().putString(KEY_LAST_ALERT_DAY, todayKey).apply()
        }
    }
}
