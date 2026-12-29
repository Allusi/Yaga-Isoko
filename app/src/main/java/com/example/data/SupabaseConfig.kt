package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.net.UnknownServiceException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.SSLException

object SupabaseConfig {
    private const val AUTH_PREFS_NAME = "yaga_supabase_auth"
    private const val KEY_ACCESS_TOKEN = "access_token"
    private const val KEY_REFRESH_TOKEN = "refresh_token"

    @Volatile
    private var inMemoryAccessToken: String? = null

    @Volatile
    private var inMemoryRefreshToken: String? = null

    private fun authPrefs(): android.content.SharedPreferences? {
        val ctx = appContext ?: try {
            com.example.YagaApplication.instance
        } catch (_: Throwable) {
            null
        } ?: return null
        return try {
            ctx.applicationContext.getSharedPreferences(AUTH_PREFS_NAME, Context.MODE_PRIVATE)
        } catch (_: Throwable) {
            null
        }
    }

    var accessToken: String?
        get() = inMemoryAccessToken
            ?: authPrefs()?.getString(KEY_ACCESS_TOKEN, null)?.takeIf { it.isNotBlank() }?.also {
                inMemoryAccessToken = it
            }
        set(value) {
            val normalized = value?.takeIf { it.isNotBlank() }
            inMemoryAccessToken = normalized
            authPrefs()?.edit()?.apply {
                if (normalized == null) remove(KEY_ACCESS_TOKEN) else putString(KEY_ACCESS_TOKEN, normalized)
            }?.apply()
        }

    var refreshToken: String?
        get() = inMemoryRefreshToken
            ?: authPrefs()?.getString(KEY_REFRESH_TOKEN, null)?.takeIf { it.isNotBlank() }?.also {
                inMemoryRefreshToken = it
            }
        set(value) {
            val normalized = value?.takeIf { it.isNotBlank() }
            inMemoryRefreshToken = normalized
            authPrefs()?.edit()?.apply {
                if (normalized == null) remove(KEY_REFRESH_TOKEN) else putString(KEY_REFRESH_TOKEN, normalized)
            }?.apply()
        }

    fun setSessionTokens(accessToken: String?, refreshToken: String?) {
        this.accessToken = accessToken
        if (!refreshToken.isNullOrBlank()) {
            this.refreshToken = refreshToken
        }
    }

    fun clearSession() {
        inMemoryAccessToken = null
        inMemoryRefreshToken = null
        authPrefs()?.edit()?.clear()?.apply()
    }

    private fun decodeAccessTokenPayload(): org.json.JSONObject? {
        val token = accessToken?.takeIf { it.isNotBlank() } ?: return null
        val parts = token.split(".")
        if (parts.size < 2) return null
        return try {
            val payloadBytes = try {
                android.util.Base64.decode(
                    parts[1],
                    android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
                )
            } catch (_: Throwable) {
                java.util.Base64.getUrlDecoder().decode(parts[1])
            }
            org.json.JSONObject(String(payloadBytes, Charsets.UTF_8))
        } catch (_: Throwable) {
            null
        }
    }

    fun getCurrentAuthUserId(): String? {
        val sub = decodeAccessTokenPayload()?.optString("sub", "")?.trim()
        return sub?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
    }

    fun isAccessTokenExpiredOrExpiringSoon(skewSeconds: Long = 60L): Boolean {
        val token = accessToken?.takeIf { it.isNotBlank() } ?: return true
        val json = decodeAccessTokenPayload() ?: return false
        val expSeconds = json.optLong("exp", 0L)
        if (expSeconds <= 0L) return false
        val nowSeconds = currentServerTimeMillis() / 1000L
        return (nowSeconds + skewSeconds) >= expSeconds
    }

    private val serverClockOffsetMs = AtomicLong(0L)

    fun updateServerTimeFromHttpHeader(dateHeader: String?) {
        val raw = dateHeader?.trim()?.takeIf { it.isNotBlank() } ?: return
        val patterns = listOf(
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEEE, dd-MMM-yy HH:mm:ss zzz"
        )
        for (pattern in patterns) {
            try {
                val sdf = java.text.SimpleDateFormat(pattern, java.util.Locale.US)
                sdf.timeZone = java.util.TimeZone.getTimeZone("GMT")
                val parsedMs = sdf.parse(raw)?.time ?: continue
                val offset = parsedMs - System.currentTimeMillis()
                // Smoothly adopt server offset (handles mobile device clock skew without jitter)
                serverClockOffsetMs.set(offset)
                return
            } catch (_: Throwable) {
            }
        }
    }

    fun currentServerTimeMillis(): Long = System.currentTimeMillis() + serverClockOffsetMs.get()

    private val _isCloudReachable = MutableStateFlow(true)
    val isCloudReachable: StateFlow<Boolean> = _isCloudReachable.asStateFlow()

    private val consecutiveFailures = AtomicInteger(0)
    private val nextRetryAllowedAtMs = AtomicLong(0L)
    private val lastOfflineLogAtMs = AtomicLong(0L)
    private val networkCallbackRegistered = AtomicBoolean(false)

    @Volatile
    var onNetworkAvailableCallback: (() -> Unit)? = null

    @Volatile
    private var appContext: Context? = null

    @Volatile
    internal var networkAvailabilityOverrideForTest: Boolean? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        try {
            val prefs = appContext?.getSharedPreferences(AUTH_PREFS_NAME, Context.MODE_PRIVATE)
            inMemoryAccessToken = prefs?.getString(KEY_ACCESS_TOKEN, null)?.takeIf { it.isNotBlank() }
            inMemoryRefreshToken = prefs?.getString(KEY_REFRESH_TOKEN, null)?.takeIf { it.isNotBlank() }
        } catch (_: Throwable) {
            // Ignore in restricted environments
        }
        if (networkCallbackRegistered.compareAndSet(false, true)) {
            try {
                val cm = appContext?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                cm?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        resetBackoff()
                        _isCloudReachable.value = true
                        onNetworkAvailableCallback?.invoke()
                    }

                    override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                        val hasValidatedInternet =
                            networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                                networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                        if (hasValidatedInternet) {
                            val wasUnreachable = !_isCloudReachable.value || getRemainingBackoffMs() > 0L
                            resetBackoff()
                            _isCloudReachable.value = true
                            if (wasUnreachable) {
                                onNetworkAvailableCallback?.invoke()
                            }
                        } else {
                            _isCloudReachable.value = false
                        }
                    }

                    override fun onLost(network: Network) {
                        if (!isNetworkAvailable()) {
                            _isCloudReachable.value = false
                        }
                    }

                    override fun onUnavailable() {
                        _isCloudReachable.value = false
                    }
                })
            } catch (_: Throwable) {
                // Ignore in restricted or test environments
            }
        }
    }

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

    fun isNetworkAvailable(): Boolean {
        networkAvailabilityOverrideForTest?.let { return it }
        val ctx = appContext ?: try {
            com.example.YagaApplication.instance
        } catch (_: Throwable) {
            null
        } ?: return true

        return try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (_: Throwable) {
            true
        }
    }

    fun canAttemptSupabaseCall(forceRetry: Boolean = false): Boolean {
        if (!isConfigured()) return false
        if (!isNetworkAvailable()) {
            _isCloudReachable.value = false
            return false
        }
        if (forceRetry) return true
        return System.currentTimeMillis() >= nextRetryAllowedAtMs.get()
    }

    fun getRemainingBackoffMs(): Long {
        val remaining = nextRetryAllowedAtMs.get() - System.currentTimeMillis()
        return if (remaining > 0L) remaining else 0L
    }

    fun recordSupabaseSuccess() {
        consecutiveFailures.set(0)
        nextRetryAllowedAtMs.set(0L)
        _isCloudReachable.value = true
    }

    fun resetBackoff() {
        consecutiveFailures.set(0)
        nextRetryAllowedAtMs.set(0L)
    }

    fun isNetworkException(t: Throwable?): Boolean {
        var current = t
        while (current != null) {
            if (current is UnknownHostException ||
                current is ConnectException ||
                current is NoRouteToHostException ||
                current is SocketTimeoutException ||
                current is UnknownServiceException ||
                current is SSLException
            ) {
                return true
            }
            if (current is IOException) {
                val msg = current.message?.lowercase().orEmpty()
                if (msg.contains("unable to resolve host") ||
                    msg.contains("no address associated with hostname") ||
                    msg.contains("failed to connect") ||
                    msg.contains("network is unreachable") ||
                    msg.contains("software caused connection abort") ||
                    msg.contains("connection reset") ||
                    msg.contains("timeout")
                ) {
                    return true
                }
            }
            current = current.cause
        }
        return false
    }

    fun recordSupabaseNetworkFailure(
        t: Throwable?,
        tag: String = "SupabaseService",
        action: String = "network request"
    ) {
        val failures = consecutiveFailures.incrementAndGet()
        val isDnsFailure = generateSequence(t) { it.cause }.any { it is UnknownHostException }
        val baseDelayMs = if (isDnsFailure) 15_000L else 5_000L
        val shift = (failures - 1).coerceIn(0, 3)
        val backoffMs = minOf(60_000L, baseDelayMs * (1L shl shift))
        val now = System.currentTimeMillis()
        nextRetryAllowedAtMs.set(now + backoffMs)
        _isCloudReachable.value = false

        val lastLog = lastOfflineLogAtMs.get()
        if (now - lastLog >= 60_000L && lastOfflineLogAtMs.compareAndSet(lastLog, now)) {
            Log.w(
                tag,
                "Supabase host unreachable during $action (${t?.message}). Working in offline mode; next retry in ${backoffMs / 1000}s."
            )
        }
    }

    fun logErrorOrNetworkWarning(tag: String, action: String, t: Throwable?) {
        if (isNetworkException(t)) {
            recordSupabaseNetworkFailure(t, tag, action)
        } else {
            Log.e(tag, "Error $action: ${t?.message}")
        }
    }
}
