package com.freshstock.pos.preferences

import android.content.Context
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

enum class AppFontSize(
    val label: String,
    val scale: Float,
    val summary: String
) {
    SMALL("Small", 0.88f, "Compact density (88%)"),
    NORMAL("Normal", 1.00f, "Standard tablet size (100%)"),
    LARGE("Large", 1.14f, "Comfortable readability (114%)"),
    EXTRA_LARGE("Extra Large", 1.28f, "Maximum legibility (128%)");

    companion object {
        fun fromRaw(raw: String?): AppFontSize =
            entries.firstOrNull { it.name == raw } ?: NORMAL
    }
}

data class AppPreferences(
    val fontSize: AppFontSize = AppFontSize.NORMAL,
    val defaultCurrencyCode: String = "USD",
    val autoPrintReceipt: Boolean = true,
    val showMultiCurrencyOnPos: Boolean = true,
    val autoBackupDaily: Boolean = true,
    val autoBackupCloud: Boolean = true,
    val backupRetentionCount: Int = 14,
    val expiryWarningDays: Int = 7,
    val syncIntervalMinutes: Int = 5,
    val inactivityTimeoutMinutes: Int = 30
)

fun evaluatePersistedSession(
    userId: String?,
    savedLastActivityMs: Long,
    savedBootCount: Int,
    currentBootCount: Int,
    timeoutMinutes: Int,
    nowMs: Long
): Boolean {
    if (userId.isNullOrBlank() || savedLastActivityMs <= 0L) return false
    if (savedBootCount >= 0 && currentBootCount >= 0 && savedBootCount != currentBootCount) {
        return false
    }
    if (nowMs < savedLastActivityMs) return false
    if (timeoutMinutes > 0 && (nowMs - savedLastActivityMs) > timeoutMinutes * 60_000L) {
        return false
    }
    return true
}

@Singleton
class AppPreferencesStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs = context.getSharedPreferences("freshstock_app_prefs", Context.MODE_PRIVATE)
    @Volatile
    private var lastTouchWriteMs: Long = 0L

    fun load(): AppPreferences {
        return AppPreferences(
            fontSize = AppFontSize.fromRaw(prefs.getString("font_size", AppFontSize.NORMAL.name)),
            defaultCurrencyCode = prefs.getString("default_currency_code", "USD") ?: "USD",
            autoPrintReceipt = prefs.getBoolean("auto_print_receipt", true),
            showMultiCurrencyOnPos = prefs.getBoolean("show_multi_currency_pos", true),
            autoBackupDaily = prefs.getBoolean("auto_backup_daily", true),
            autoBackupCloud = prefs.getBoolean("auto_backup_cloud", true),
            backupRetentionCount = prefs.getInt("backup_retention_count", 14).coerceIn(3, 60),
            expiryWarningDays = prefs.getInt("expiry_warning_days", 7).coerceIn(1, 90),
            syncIntervalMinutes = prefs.getInt("sync_interval_minutes", 5).coerceIn(1, 1440),
            inactivityTimeoutMinutes = prefs.getInt("inactivity_timeout_minutes", 30).coerceIn(0, 1440)
        )
    }

    fun save(updated: AppPreferences) {
        prefs.edit()
            .putString("font_size", updated.fontSize.name)
            .putString("default_currency_code", updated.defaultCurrencyCode)
            .putBoolean("auto_print_receipt", updated.autoPrintReceipt)
            .putBoolean("show_multi_currency_pos", updated.showMultiCurrencyOnPos)
            .putBoolean("auto_backup_daily", updated.autoBackupDaily)
            .putBoolean("auto_backup_cloud", updated.autoBackupCloud)
            .putInt("backup_retention_count", updated.backupRetentionCount.coerceIn(3, 60))
            .putInt("expiry_warning_days", updated.expiryWarningDays.coerceIn(1, 90))
            .putInt("sync_interval_minutes", updated.syncIntervalMinutes.coerceIn(1, 1440))
            .putInt("inactivity_timeout_minutes", updated.inactivityTimeoutMinutes.coerceIn(0, 1440))
            .apply()
    }

    private fun currentBootCount(): Int = runCatching {
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
    }.getOrDefault(-1)

    fun saveActiveSession(userId: String) {
        val now = System.currentTimeMillis()
        lastTouchWriteMs = now
        prefs.edit()
            .putString("session_user_id", userId)
            .putLong("session_last_activity_ms", now)
            .putInt("session_boot_count", currentBootCount())
            .apply()
    }

    fun touchSessionActivity() {
        val userId = prefs.getString("session_user_id", null) ?: return
        if (userId.isBlank()) return
        val now = System.currentTimeMillis()
        if (now - lastTouchWriteMs < 10_000L) return
        lastTouchWriteMs = now
        prefs.edit().putLong("session_last_activity_ms", now).apply()
    }

    fun getLastActivityMs(): Long = prefs.getLong("session_last_activity_ms", 0L)

    fun getLastCloudBackupAtMs(): Long = prefs.getLong("last_cloud_backup_at_ms", 0L)

    fun markCloudBackupSuccess(nowMs: Long = System.currentTimeMillis()) {
        prefs.edit().putLong("last_cloud_backup_at_ms", nowMs).apply()
    }

    fun saveLastActiveTab(userId: String, tabName: String) {
        prefs.edit()
            .putString("session_last_tab_user_id", userId)
            .putString("session_last_tab_name", tabName)
            .apply()
    }

    fun loadLastActiveTab(userId: String): String? {
        val savedUserId = prefs.getString("session_last_tab_user_id", null)
        if (savedUserId != userId) return null
        return prefs.getString("session_last_tab_name", null)
    }

    fun clearActiveSession() {
        lastTouchWriteMs = 0L
        prefs.edit()
            .remove("session_user_id")
            .remove("session_last_activity_ms")
            .remove("session_boot_count")
            .remove("session_last_tab_user_id")
            .remove("session_last_tab_name")
            .apply()
    }

    fun loadValidSessionUserId(timeoutMinutes: Int, nowMs: Long = System.currentTimeMillis()): String? {
        val userId = prefs.getString("session_user_id", null)
        val savedActivity = prefs.getLong("session_last_activity_ms", 0L)
        val savedBoot = prefs.getInt("session_boot_count", -1)
        val curBoot = currentBootCount()
        val ok = evaluatePersistedSession(userId, savedActivity, savedBoot, curBoot, timeoutMinutes, nowMs)
        if (!ok) {
            clearActiveSession()
            return null
        }
        return userId
    }
}
