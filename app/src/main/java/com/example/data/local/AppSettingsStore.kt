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

    var dynamicColorsEnabled: Boolean
        get() = prefs.getBoolean(KEY_DYNAMIC_COLORS, false)
        set(value) {
            prefs.edit().putBoolean(KEY_DYNAMIC_COLORS, value).apply()
        }

    var fontScaleMode: String
        get() = prefs.getString(KEY_FONT_SCALE_MODE, DEFAULT_FONT_SCALE_MODE) ?: DEFAULT_FONT_SCALE_MODE
        set(value) {
            prefs.edit().putString(KEY_FONT_SCALE_MODE, value).apply()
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

    var friendAlerts: Boolean
        get() = prefs.getBoolean(KEY_FRIEND_ALERTS, true)
        set(value) {
            prefs.edit().putBoolean(KEY_FRIEND_ALERTS, value).apply()
        }

    var soundAndVibration: Boolean
        get() = prefs.getBoolean(KEY_SOUND_VIBRATION, true)
        set(value) {
            prefs.edit().putBoolean(KEY_SOUND_VIBRATION, value).apply()
        }

    var hideNotificationPreviews: Boolean
        get() = prefs.getBoolean(KEY_HIDE_NOTIFICATION_PREVIEWS, false)
        set(value) {
            prefs.edit().putBoolean(KEY_HIDE_NOTIFICATION_PREVIEWS, value).apply()
        }

    var mediaAutoDownload: String
        get() = prefs.getString(KEY_MEDIA_AUTO_DOWNLOAD, DEFAULT_MEDIA_AUTO_DOWNLOAD)
            ?: DEFAULT_MEDIA_AUTO_DOWNLOAD
        set(value) {
            prefs.edit().putString(KEY_MEDIA_AUTO_DOWNLOAD, value).apply()
        }

    var dataSaverMode: Boolean
        get() = prefs.getBoolean(KEY_DATA_SAVER_MODE, false)
        set(value) {
            prefs.edit().putBoolean(KEY_DATA_SAVER_MODE, value).apply()
        }

    var autoBackupWifiOnly: Boolean
        get() = prefs.getBoolean(KEY_AUTO_BACKUP_WIFI_ONLY, true)
        set(value) {
            prefs.edit().putBoolean(KEY_AUTO_BACKUP_WIFI_ONLY, value).apply()
        }

    var enterToSend: Boolean
        get() = prefs.getBoolean(KEY_ENTER_TO_SEND, false)
        set(value) {
            prefs.edit().putBoolean(KEY_ENTER_TO_SEND, value).apply()
        }

    var typingIndicatorsEnabled: Boolean
        get() = prefs.getBoolean(KEY_TYPING_INDICATORS, true)
        set(value) {
            prefs.edit().putBoolean(KEY_TYPING_INDICATORS, value).apply()
        }

    var hapticsEnabled: Boolean
        get() = prefs.getBoolean(KEY_HAPTICS_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_HAPTICS_ENABLED, value).apply()
        }

    var pendingSellerProfileSyncUserId: String?
        get() = prefs.getString(KEY_PENDING_SELLER_PROFILE_SYNC_USER_ID, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit().apply {
                if (value.isNullOrBlank()) remove(KEY_PENDING_SELLER_PROFILE_SYNC_USER_ID)
                else putString(KEY_PENDING_SELLER_PROFILE_SYNC_USER_ID, value)
            }.apply()
        }

    fun resetPreferencesToDefaults() {
        val pendingSellerId = pendingSellerProfileSyncUserId
        prefs.edit().clear().apply()
        if (!pendingSellerId.isNullOrBlank()) {
            pendingSellerProfileSyncUserId = pendingSellerId
        }
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    companion object {
        const val PREFS_NAME = "yaga_isoko_settings"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_DYNAMIC_COLORS = "dynamic_colors_enabled"
        const val KEY_FONT_SCALE_MODE = "font_scale_mode"
        const val KEY_CURRENCY = "currency"
        const val KEY_LANGUAGE = "language"
        const val KEY_REGION = "region"
        const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
        const val KEY_CHAT_ALERTS = "chat_alerts"
        const val KEY_MARKET_ALERTS = "market_alerts"
        const val KEY_FRIEND_ALERTS = "friend_alerts"
        const val KEY_SOUND_VIBRATION = "sound_and_vibration"
        const val KEY_HIDE_NOTIFICATION_PREVIEWS = "hide_notification_previews"
        const val KEY_MEDIA_AUTO_DOWNLOAD = "media_auto_download"
        const val KEY_DATA_SAVER_MODE = "data_saver_mode"
        const val KEY_AUTO_BACKUP_WIFI_ONLY = "auto_backup_wifi_only"
        const val KEY_ENTER_TO_SEND = "enter_to_send"
        const val KEY_TYPING_INDICATORS = "typing_indicators_enabled"
        const val KEY_HAPTICS_ENABLED = "haptics_enabled"
        const val KEY_PENDING_SELLER_PROFILE_SYNC_USER_ID = "pending_seller_profile_sync_user_id"

        const val DEFAULT_THEME_MODE = "LIGHT"
        const val DEFAULT_FONT_SCALE_MODE = "NORMAL"
        const val DEFAULT_CURRENCY = "BIF"
        const val DEFAULT_LANGUAGE = "English"
        const val DEFAULT_REGION = "Bujumbura"
        const val DEFAULT_MEDIA_AUTO_DOWNLOAD = "Wi-Fi Only"
    }
}
