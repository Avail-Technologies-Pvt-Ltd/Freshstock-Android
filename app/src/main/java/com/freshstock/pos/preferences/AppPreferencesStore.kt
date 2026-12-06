package com.freshstock.pos.preferences

import android.content.Context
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
    val backupRetentionCount: Int = 14,
    val expiryWarningDays: Int = 7
)

@Singleton
class AppPreferencesStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs = context.getSharedPreferences("freshstock_app_prefs", Context.MODE_PRIVATE)

    fun load(): AppPreferences {
        return AppPreferences(
            fontSize = AppFontSize.fromRaw(prefs.getString("font_size", AppFontSize.NORMAL.name)),
            defaultCurrencyCode = prefs.getString("default_currency_code", "USD") ?: "USD",
            autoPrintReceipt = prefs.getBoolean("auto_print_receipt", true),
            showMultiCurrencyOnPos = prefs.getBoolean("show_multi_currency_pos", true),
            autoBackupDaily = prefs.getBoolean("auto_backup_daily", true),
            backupRetentionCount = prefs.getInt("backup_retention_count", 14).coerceIn(3, 60),
            expiryWarningDays = prefs.getInt("expiry_warning_days", 7).coerceIn(1, 90)
        )
    }

    fun save(updated: AppPreferences) {
        prefs.edit()
            .putString("font_size", updated.fontSize.name)
            .putString("default_currency_code", updated.defaultCurrencyCode)
            .putBoolean("auto_print_receipt", updated.autoPrintReceipt)
            .putBoolean("show_multi_currency_pos", updated.showMultiCurrencyOnPos)
            .putBoolean("auto_backup_daily", updated.autoBackupDaily)
            .putInt("backup_retention_count", updated.backupRetentionCount.coerceIn(3, 60))
            .putInt("expiry_warning_days", updated.expiryWarningDays.coerceIn(1, 90))
            .apply()
    }
}
