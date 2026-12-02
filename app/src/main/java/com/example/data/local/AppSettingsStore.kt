package com.example.data.local

import android.content.Context
import android.content.SharedPreferences

/**
 * Persistent preferences store backed by SharedPreferences so all user settings
 * load synchronously on app launch and survive process restarts.
 */
class AppSettingsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var themeMode: String
        get() = prefs.getString(KEY_THEME_MODE, DEFAULT_THEME_MODE) ?: DEFAULT_THEME_MODE
        set(value) {
            prefs.edit().putString(KEY_THEME_MODE, value).apply()
        }

    var currency: String
        get() = prefs.getString(KEY_CURRENCY, DEFAULT_CURRENCY) ?: DEFAULT_CURRENCY
        set(value) {
            prefs.edit().putString(KEY_CURRENCY, value).apply()
        }

    var language: String
        get() = prefs.getString(KEY_LANGUAGE, DEFAULT_LANGUAGE) ?: DEFAULT_LANGUAGE
        set(value) {
            prefs.edit().putString(KEY_LANGUAGE, value).apply()
        }

    var region: String
        get() = prefs.getString(KEY_REGION, DEFAULT_REGION) ?: DEFAULT_REGION
        set(value) {
            prefs.edit().putString(KEY_REGION, value).apply()
        }

    var notificationsEnabled: Boolean
        get() = prefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_NOTIFICATIONS_ENABLED, value).apply()
        }

    var chatAlerts: Boolean
        get() = prefs.getBoolean(KEY_CHAT_ALERTS, true)
        set(value) {
            prefs.edit().putBoolean(KEY_CHAT_ALERTS, value).apply()
        }

    var marketAlerts: Boolean
        get() = prefs.getBoolean(KEY_MARKET_ALERTS, true)
        set(value) {
            prefs.edit().putBoolean(KEY_MARKET_ALERTS, value).apply()
        }

    var mediaAutoDownload: String
        get() = prefs.getString(KEY_MEDIA_AUTO_DOWNLOAD, DEFAULT_MEDIA_AUTO_DOWNLOAD)
            ?: DEFAULT_MEDIA_AUTO_DOWNLOAD
        set(value) {
            prefs.edit().putString(KEY_MEDIA_AUTO_DOWNLOAD, value).apply()
        }

    var autoBackupWifiOnly: Boolean
        get() = prefs.getBoolean(KEY_AUTO_BACKUP_WIFI_ONLY, true)
        set(value) {
            prefs.edit().putBoolean(KEY_AUTO_BACKUP_WIFI_ONLY, value).apply()
        }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    companion object {
        const val PREFS_NAME = "yaga_isoko_settings"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_CURRENCY = "currency"
        const val KEY_LANGUAGE = "language"
        const val KEY_REGION = "region"
        const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
        const val KEY_CHAT_ALERTS = "chat_alerts"
        const val KEY_MARKET_ALERTS = "market_alerts"
        const val KEY_MEDIA_AUTO_DOWNLOAD = "media_auto_download"
        const val KEY_AUTO_BACKUP_WIFI_ONLY = "auto_backup_wifi_only"

        const val DEFAULT_THEME_MODE = "LIGHT"
        const val DEFAULT_CURRENCY = "BIF"
        const val DEFAULT_LANGUAGE = "English"
        const val DEFAULT_REGION = "Bujumbura"
        const val DEFAULT_MEDIA_AUTO_DOWNLOAD = "Wi-Fi Only"
    }
}
