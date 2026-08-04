package com.example.data

import com.example.BuildConfig

object SupabaseConfig {
    var accessToken: String? = null

    val url: String
        get() = try {
            BuildConfig.SUPABASE_URL.ifEmpty { "https://gfudajafubzrljnwbtik.supabase.co" }
        } catch (e: Throwable) {
            "https://gfudajafubzrljnwbtik.supabase.co"
        }

    val key: String
        get() = try {
            BuildConfig.SUPABASE_KEY.ifEmpty { "sb_publishable_kHKOrCzycL2JTqNZ3uZDAw_PDtvy2y7" }
        } catch (e: Throwable) {
            "sb_publishable_kHKOrCzycL2JTqNZ3uZDAw_PDtvy2y7"
        }

    fun isConfigured(): Boolean {
        return url.isNotBlank() && key.isNotBlank()
    }
}
