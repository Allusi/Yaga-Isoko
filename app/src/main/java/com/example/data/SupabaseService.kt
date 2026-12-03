package com.example.data

import android.util.Log
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.FriendRequestEntity
import com.example.data.local.entity.MessageEntity
import com.example.data.local.entity.OrderEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.ProductReviewEntity
import com.example.data.local.entity.SellerProfileEntity
import com.example.data.local.entity.StoryEntity
import com.example.data.local.entity.UserEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import java.util.concurrent.TimeUnit

sealed class SupabaseAuthResult {
    data class Success(val userId: String, val accessToken: String = "") : SupabaseAuthResult()
    data class EmailConfirmationRequired(val userId: String) : SupabaseAuthResult()
    data object UserAlreadyExists : SupabaseAuthResult()
    data object InvalidCredentials : SupabaseAuthResult()
    data object EmailNotConfirmed : SupabaseAuthResult()
    data class WeakPassword(val message: String) : SupabaseAuthResult()
    data class InvalidEmail(val message: String) : SupabaseAuthResult()
    data class NetworkError(val message: String) : SupabaseAuthResult()
    data class Failure(val message: String) : SupabaseAuthResult()
}

data class PaymentGatewayHealth(
    val backendReachable: Boolean,
    val edgeFunctionDeployed: Boolean,
    val digitalPaymentsEnabled: Boolean,
    val codEnabled: Boolean,
    val supportedProviders: List<String> = emptyList(),
    val statusMessage: String = ""
)

data class PaymentVerificationResult(
    val verified: Boolean,
    val orderId: String = "",
    val transactionRef: String = "",
    val paymentStatus: String = "",
    val remainingStock: Int? = null,
    val serverPrice: Double? = null,
    val serverCurrency: String? = null,
    val errorCode: String? = null,
    val errorMessage: String? = null,
    val isGatewayMissing: Boolean = false
)

class SupabaseService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val tokenRefreshMutex = Mutex()

    private var useCamelCase: Boolean? = null

    @Volatile
    private var cachedMessagesCamelCase: Boolean? = null

    @Volatile
    private var cachedConversationsCamelCase: Boolean? = null

    private val syncedConversationTimestamps = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private val missingUserColumns = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val missingMessageColumns = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val missingConversationColumns = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val missingStoryColumns = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val missingOrderColumns = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val missingProductColumns = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val missingSellerProfileColumns = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private enum class StoriesQueryMode {
        SNAKE_EXPIRES_AT,
        SNAKE_TIMESTAMP_ONLY,
        CAMEL_TIMESTAMP_ONLY,
        CAMEL_EXPIRES_AT
    }

    @Volatile
    private var cachedStoriesQueryMode: StoriesQueryMode? = null

    @Volatile
    private var cachedUserSyncStrategy: String? = null

    internal fun extractMissingColumnName(errorBody: String): String? {
        if (errorBody.isBlank()) return null
        val pgrstRegex = Regex("""Could not find the '([A-Za-z0-9_]+)' column""", RegexOption.IGNORE_CASE)
        pgrstRegex.find(errorBody)?.groupValues?.getOrNull(1)?.let { return it }

        val pgQuotedRegex = Regex("""column\s+(?:[A-Za-z0-9_]+\.)?"([A-Za-z0-9_]+)"\s+(?:of relation\s+"[^"]+"\s+)?does not exist""", RegexOption.IGNORE_CASE)
        pgQuotedRegex.find(errorBody)?.groupValues?.getOrNull(1)?.let { return it }

        val pgUnquotedRegex = Regex("""column\s+(?:[A-Za-z0-9_]+\.)?([A-Za-z0-9_]+)\s+does not exist""", RegexOption.IGNORE_CASE)
        pgUnquotedRegex.find(errorBody)?.groupValues?.getOrNull(1)?.let { return it }

        return null
    }

    private fun extractUserId(obj: JSONObject, fallbackPrefix: String = "usr_"): String {
        val candidates = listOf("userId", "user_id", "id")
        for (key in candidates) {
            val value = obj.optString(key, "").trim()
            if (value.isNotEmpty() && !value.equals("null", ignoreCase = true)) {
                return value
            }
        }
        return fallbackPrefix + System.currentTimeMillis()
    }

    private fun formatIsoUtcTimestamp(millis: Long): String {
        val safeMillis = if (millis > 0L) millis else 0L
        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US)
        sdf.timeZone = java.util.TimeZone.getTimeZone("UTC")
        return sdf.format(java.util.Date(safeMillis))
    }

    private fun parseIsoOrEpochTimestamp(raw: String): Long {
        val trimmed = raw.trim()
        if (trimmed.isBlank() || trimmed.equals("null", ignoreCase = true)) return 0L
        trimmed.toLongOrNull()?.let { return it }

        // Normalize Postgres offsets like +00:00 or fractional seconds to a parseable UTC format
        val normalized = trimmed
            .replace(Regex("""\.(\d{3})\d+"""), ".$1")
            .replace(Regex("""\+00(:?00)?$"""), "Z")
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX"
        )
        for (pattern in patterns) {
            try {
                val sdf = java.text.SimpleDateFormat(pattern, java.util.Locale.US)
                sdf.timeZone = java.util.TimeZone.getTimeZone("UTC")
                val parsed = sdf.parse(normalized)?.time
                if (parsed != null) return parsed
            } catch (_: Exception) {
            }
        }
        return 0L
    }

    private suspend fun getValidBearerToken(): String {
        val currentToken = SupabaseConfig.accessToken
        val hasRefresh = !SupabaseConfig.refreshToken.isNullOrBlank()
        if ((currentToken.isNullOrBlank() || SupabaseConfig.isAccessTokenExpiredOrExpiringSoon(45L)) && hasRefresh) {
            refreshAuthSessionIfNeeded()
        }
        return SupabaseConfig.accessToken?.takeIf { it.isNotBlank() } ?: SupabaseConfig.key
    }

    private suspend fun executeWithAuthRetry(
        allowAnonFallback: Boolean = true,
        buildRequest: (bearerToken: String) -> Request
    ): okhttp3.Response {
        val initialToken = getValidBearerToken()
        var response = client.newCall(buildRequest(initialToken)).execute()
        SupabaseConfig.updateServerTimeFromHttpHeader(response.header("Date"))

        if ((response.code == 401 || response.code == 403) && initialToken != SupabaseConfig.key) {
            val refreshed = if (!SupabaseConfig.refreshToken.isNullOrBlank()) {
                refreshAuthSessionIfNeeded()
            } else {
                false
            }
            val newToken = SupabaseConfig.accessToken?.takeIf { it.isNotBlank() }
            if (refreshed && !newToken.isNullOrBlank() && newToken != initialToken) {
                response.close()
                response = client.newCall(buildRequest(newToken)).execute()
                SupabaseConfig.updateServerTimeFromHttpHeader(response.header("Date"))
            } else if (allowAnonFallback) {
                response.close()
                response = client.newCall(buildRequest(SupabaseConfig.key)).execute()
                SupabaseConfig.updateServerTimeFromHttpHeader(response.header("Date"))
            }
        }
        return response
    }

    private fun encodePostgrestInValue(value: String): String {
        val cleaned = value.replace("\"", "").trim()
        val encoded = java.net.URLEncoder.encode(cleaned, "UTF-8")
            .replace("+", "%20")
        return "\"$encoded\""
    }

    private fun parseLastSeenTimestamp(obj: JSONObject, defaultVal: Long = 0L): Long {
        val explicitKeys = listOf("last_seen", "lastSeenTimestamp", "last_seen_timestamp")
        for (key in explicitKeys) {
            if (obj.has(key) && !obj.isNull(key)) {
                val numeric = obj.optLong(key, -1L)
                if (numeric >= 0L) return numeric
                val str = obj.optString(key, "").trim()
                if (str.isNotBlank() && !str.equals("null", ignoreCase = true)) {
                    val parsed = parseIsoOrEpochTimestamp(str)
                    if (parsed > 0L) return parsed
                }
            }
        }
        for (updatedKey in listOf("updated_at", "updatedAt")) {
            if (obj.has(updatedKey) && !obj.isNull(updatedKey)) {
                val numeric = obj.optLong(updatedKey, -1L)
                if (numeric > 86_400_000L) return numeric
                val updatedAtRaw = obj.optString(updatedKey, "")
                if (updatedAtRaw.isNotBlank() && !updatedAtRaw.equals("null", ignoreCase = true)) {
                    val parsed = parseIsoOrEpochTimestamp(updatedAtRaw)
                    return if (parsed <= 86_400_000L) 0L else parsed
                }
            }
        }
        return defaultVal
    }

    suspend fun syncUserToSupabase(user: UserEntity, forceRetry: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall(forceRetry = forceRetry)) return@withContext false
        val normalizedEmail = user.email.trim().lowercase()
        val trimmedPhone = user.phone.trim()
        val effectivePresenceMillis = if (user.onlinePresence) {
            if (user.lastSeenTimestamp > 0L) user.lastSeenTimestamp else SupabaseConfig.currentServerTimeMillis()
        } else {
            0L
        }
        val isoUpdatedAt = formatIsoUtcTimestamp(effectivePresenceMillis)

        fun buildPayload(camel: Boolean): JSONObject {
            val obj = JSONObject().apply {
                if (camel) {
                    put("userId", user.userId)
                    put("name", user.name)
                    if (normalizedEmail.isNotBlank()) put("email", normalizedEmail)
                    if (trimmedPhone.isNotBlank()) put("phone", trimmedPhone)
                    put("location", user.location)
                    put("bio", user.bio)
                    put("avatarUrl", user.avatarUrl)
                    put("accountType", user.accountType)
                    put("businessName", user.businessName)
                    put("businessCategory", user.businessCategory)
                    put("businessAddress", user.businessAddress)
                    put("businessHours", user.businessHours)
                    put("verified", user.verified)
                    put("onlinePresence", user.onlinePresence)
                    put("lastSeenTimestamp", effectivePresenceMillis)
                    put("updated_at", isoUpdatedAt)
                } else {
                    put("user_id", user.userId)
                    put("name", user.name)
                    if (normalizedEmail.isNotBlank()) put("email", normalizedEmail)
                    if (trimmedPhone.isNotBlank()) put("phone", trimmedPhone)
                    put("location", user.location)
                    put("bio", user.bio)
                    put("avatar_url", user.avatarUrl)
                    put("account_type", user.accountType)
                    put("business_name", user.businessName)
                    put("business_category", user.businessCategory)
                    put("business_address", user.businessAddress)
                    put("business_hours", user.businessHours)
                    put("verified", user.verified)
                    put("is_onboarded", user.isOnboarded)
                    put("online_presence", user.onlinePresence)
                    put("last_seen", effectivePresenceMillis)
                    put("updated_at", isoUpdatedAt)
                }
            }
            missingUserColumns.forEach { obj.remove(it) }
            return obj
        }

        val baseUrl = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/users"

        data class UserSyncStrategy(
            val id: String,
            val url: String,
            val method: String,
            val camel: Boolean,
            val preferHeader: String? = null
        )

        suspend fun executeCallWithHealing(strategy: UserSyncStrategy): Boolean {
            val workingPayload = buildPayload(strategy.camel)
            var attempts = 0
            while (attempts < 12) {
                attempts++
                if (!SupabaseConfig.canAttemptSupabaseCall(forceRetry = forceRetry)) return false
                val bodyStr = workingPayload.toString()

                fun buildRequest(authToken: String): Request {
                    val reqBuilder = Request.Builder()
                        .url(strategy.url)
                        .addHeader("apikey", SupabaseConfig.key)
                        .addHeader("Authorization", "Bearer $authToken")
                        .addHeader("Content-Type", "application/json")
                    if (!strategy.preferHeader.isNullOrEmpty()) {
                        reqBuilder.addHeader("Prefer", strategy.preferHeader)
                    }
                    val body = bodyStr.toRequestBody(jsonMediaType)
                    return when (strategy.method.uppercase()) {
                        "PATCH" -> reqBuilder.patch(body).build()
                        else -> reqBuilder.post(body).build()
                    }
                }

                try {
                    executeWithAuthRetry(allowAnonFallback = true, buildRequest = ::buildRequest).use { response ->
                        SupabaseConfig.recordSupabaseSuccess()
                        val respCode = response.code
                        val respBody = response.body?.string() ?: ""

                        Log.d("SupabaseService", "syncUserToSupabase ${strategy.method} ${strategy.url} [$respCode]: $respBody")
                        if (response.isSuccessful || respCode in 200..299) {
                            cachedUserSyncStrategy = strategy.id
                            return true
                        }

                        if (respCode == 400) {
                            val badCol = extractMissingColumnName(respBody)
                            if (badCol != null && badCol != "userId" && badCol != "user_id" && workingPayload.has(badCol)) {
                                missingUserColumns.add(badCol)
                                workingPayload.remove(badCol)
                                continue
                            }
                        }
                        return false
                    }
                } catch (e: Exception) {
                    SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "syncing user to Supabase (${strategy.method} ${strategy.url})", e)
                    return false
                }
            }
            return false
        }

        val strategies = buildList {
            add(UserSyncStrategy("POST_CAMEL_CONFLICT_USER_ID", "$baseUrl?on_conflict=userId", "POST", true, "resolution=merge-duplicates"))
            if (user.userId.isNotBlank()) {
                val encodedUserId = java.net.URLEncoder.encode(user.userId, "UTF-8")
                add(UserSyncStrategy("PATCH_USER_ID_CAMEL", "$baseUrl?userId=eq.$encodedUserId", "PATCH", true))
            }
            if (normalizedEmail.isNotBlank()) {
                val encodedEmail = java.net.URLEncoder.encode(normalizedEmail, "UTF-8")
                add(UserSyncStrategy("POST_CAMEL_CONFLICT_EMAIL", "$baseUrl?on_conflict=email", "POST", true, "resolution=merge-duplicates"))
                add(UserSyncStrategy("PATCH_EMAIL_CAMEL", "$baseUrl?email=eq.$encodedEmail", "PATCH", true))
            }
            add(UserSyncStrategy("POST_CAMEL_PLAIN", baseUrl, "POST", true, "resolution=merge-duplicates"))

            add(UserSyncStrategy("POST_SNAKE_CONFLICT_USER_ID", "$baseUrl?on_conflict=user_id", "POST", false, "resolution=merge-duplicates"))
            if (user.userId.isNotBlank()) {
                val encodedUserId = java.net.URLEncoder.encode(user.userId, "UTF-8")
                add(UserSyncStrategy("PATCH_USER_ID_SNAKE", "$baseUrl?user_id=eq.$encodedUserId", "PATCH", false))
                add(UserSyncStrategy("PATCH_ID_SNAKE", "$baseUrl?id=eq.$encodedUserId", "PATCH", false))
            }
            if (normalizedEmail.isNotBlank()) {
                val encodedEmail = java.net.URLEncoder.encode(normalizedEmail, "UTF-8")
                add(UserSyncStrategy("POST_SNAKE_CONFLICT_EMAIL", "$baseUrl?on_conflict=email", "POST", false, "resolution=merge-duplicates"))
                add(UserSyncStrategy("PATCH_EMAIL_SNAKE", "$baseUrl?email=eq.$encodedEmail", "PATCH", false))
            }
            add(UserSyncStrategy("POST_SNAKE_PLAIN", baseUrl, "POST", false, "resolution=merge-duplicates"))
        }

        val preferredId = cachedUserSyncStrategy
        val orderedStrategies = if (preferredId != null) {
            val preferred = strategies.firstOrNull { it.id == preferredId }
            if (preferred != null) listOf(preferred) + strategies.filter { it.id != preferredId } else strategies
        } else {
            strategies
        }

        for (strategy in orderedStrategies) {
            if (executeCallWithHealing(strategy)) return@withContext true
        }
        false
    }

    private fun parseSupabaseAuthErrorMessage(responseStr: String): Triple<String, String, String> {
        return try {
            val obj = JSONObject(responseStr)
            val code = obj.optString("error_code", obj.optString("code", obj.optString("error", ""))).lowercase()
            val msg = obj.optString(
                "msg",
                obj.optString("message", obj.optString("error_description", ""))
            ).trim()
            Triple(code, msg.lowercase(), msg)
        } catch (_: Exception) {
            Triple("", responseStr.lowercase(), responseStr)
        }
    }

    suspend fun signUpWithSupabaseAuth(
        email: String,
        pass: String,
        name: String = "",
        phone: String = ""
    ): SupabaseAuthResult = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) {
            return@withContext SupabaseAuthResult.Failure("Authentication service is not configured.")
        }
        if (!SupabaseConfig.isNetworkAvailable()) {
            return@withContext SupabaseAuthResult.NetworkError("No internet connection. Please connect and try again.")
        }

        val normalizedEmail = email.trim().lowercase()
        val url = "${SupabaseConfig.url.trimEnd('/')}/auth/v1/signup"

        val jsonBody = JSONObject().apply {
            put("email", normalizedEmail)
            put("password", pass)
            if (name.isNotBlank() || phone.isNotBlank()) {
                put("data", JSONObject().apply {
                    if (name.isNotBlank()) put("full_name", name)
                    if (name.isNotBlank()) put("name", name)
                    if (phone.isNotBlank()) put("phone", phone)
                })
            }
        }.toString()

        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Content-Type", "application/json")
            .post(jsonBody.toRequestBody(jsonMediaType))
            .build()

        return@withContext try {
            client.newCall(request).execute().use { response ->
                SupabaseConfig.recordSupabaseSuccess()
                val responseStr = response.body?.string() ?: ""
                Log.d("SupabaseService", "SignUp Auth response code ${response.code}: $responseStr")
                if (response.isSuccessful || response.code == 200 || response.code == 201) {
                    val jsonObj = JSONObject(responseStr)
                    val token = jsonObj.optString("access_token", "").takeIf { !it.equals("null", true) }.orEmpty()
                    val refreshTok = jsonObj.optString("refresh_token", "").takeIf { !it.equals("null", true) }.orEmpty()
                    val userObj = jsonObj.optJSONObject("user")
                    val identities = userObj?.optJSONArray("identities") ?: jsonObj.optJSONArray("identities")
                    val userId = (userObj?.optString("id", "")?.takeIf { it.isNotBlank() && it != "null" }
                        ?: jsonObj.optString("id", "").takeIf { it.isNotBlank() && it != "null" })

                    // Supabase returns 200 with empty identities and no access_token if email already exists when confirmation is enabled
                    if (token.isBlank() && identities != null && identities.length() == 0) {
                        return@use SupabaseAuthResult.UserAlreadyExists
                    }

                    if (token.isNotBlank() && !userId.isNullOrBlank()) {
                        SupabaseConfig.setSessionTokens(token, refreshTok)
                        SupabaseAuthResult.Success(userId = userId, accessToken = token)
                    } else if (!userId.isNullOrBlank()) {
                        SupabaseAuthResult.EmailConfirmationRequired(userId = userId)
                    } else {
                        SupabaseAuthResult.Failure("Unexpected response while creating account. Please try again.")
                    }
                } else {
                    val (code, lowerMsg, rawMsg) = parseSupabaseAuthErrorMessage(responseStr)
                    Log.e("SupabaseService", "Supabase auth signup failed code ${response.code}: $responseStr")
                    when {
                        code == "user_already_exists" ||
                            code == "email_exists" ||
                            lowerMsg.contains("already registered") ||
                            lowerMsg.contains("already exists") -> SupabaseAuthResult.UserAlreadyExists
                        code == "weak_password" || lowerMsg.contains("password") && lowerMsg.contains("6") ->
                            SupabaseAuthResult.WeakPassword(rawMsg.ifBlank { "Password must be at least 6 characters." })
                        code == "invalid_email" || lowerMsg.contains("invalid email") || lowerMsg.contains("validate email") ->
                            SupabaseAuthResult.InvalidEmail(rawMsg.ifBlank { "Please enter a valid email address." })
                        else -> SupabaseAuthResult.Failure(rawMsg.ifBlank { "Could not create account (HTTP ${response.code})." })
                    }
                }
            }
        } catch (e: Exception) {
            SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "signing up with Supabase Auth", e)
            if (SupabaseConfig.isNetworkException(e)) {
                SupabaseAuthResult.NetworkError("Unable to reach Yaga servers. Check your internet connection and try again.")
            } else {
                SupabaseAuthResult.Failure(e.message ?: "Account creation failed. Please try again.")
            }
        }
    }

    suspend fun signInWithSupabaseAuth(email: String, pass: String): SupabaseAuthResult = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) {
            return@withContext SupabaseAuthResult.Failure("Authentication service is not configured.")
        }
        if (!SupabaseConfig.isNetworkAvailable()) {
            return@withContext SupabaseAuthResult.NetworkError("No internet connection. Please connect and try again.")
        }

        val normalizedEmail = email.trim().lowercase()
        val url = "${SupabaseConfig.url.trimEnd('/')}/auth/v1/token?grant_type=password"

        val jsonBody = JSONObject().apply {
            put("email", normalizedEmail)
            put("password", pass)
        }.toString()

        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Content-Type", "application/json")
            .post(jsonBody.toRequestBody(jsonMediaType))
            .build()

        return@withContext try {
            client.newCall(request).execute().use { response ->
                SupabaseConfig.recordSupabaseSuccess()
                val responseStr = response.body?.string() ?: ""
                Log.d("SupabaseService", "SignIn Auth response code ${response.code}: $responseStr")
                if (response.isSuccessful) {
                    val jsonObj = JSONObject(responseStr)
                    val token = jsonObj.optString("access_token", "").takeIf { !it.equals("null", true) }.orEmpty()
                    val refreshTok = jsonObj.optString("refresh_token", "").takeIf { !it.equals("null", true) }.orEmpty()
                    val userObj = jsonObj.optJSONObject("user")
                    val userId = (userObj?.optString("id", "")?.takeIf { it.isNotBlank() && it != "null" }
                        ?: jsonObj.optString("id", "").takeIf { it.isNotBlank() && it != "null" })
                    if (token.isNotBlank()) {
                        SupabaseConfig.setSessionTokens(token, refreshTok)
                    }
                    if (!userId.isNullOrBlank()) {
                        SupabaseAuthResult.Success(userId = userId, accessToken = token)
                    } else {
                        SupabaseAuthResult.Failure("Authentication succeeded without a user ID.")
                    }
                } else {
                    val (code, lowerMsg, rawMsg) = parseSupabaseAuthErrorMessage(responseStr)
                    when {
                        code == "email_not_confirmed" || lowerMsg.contains("email not confirmed") ->
                            SupabaseAuthResult.EmailNotConfirmed
                        code == "invalid_credentials" ||
                            lowerMsg.contains("invalid login credentials") ||
                            lowerMsg.contains("invalid credentials") ||
                            response.code == 400 ->
                            SupabaseAuthResult.InvalidCredentials
                        else -> SupabaseAuthResult.Failure(rawMsg.ifBlank { "Sign in failed (HTTP ${response.code})." })
                    }
                }
            }
        } catch (e: Exception) {
            SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "signing in with Supabase Auth", e)
            if (SupabaseConfig.isNetworkException(e)) {
                SupabaseAuthResult.NetworkError("Unable to reach Yaga servers. Check your internet connection and try again.")
            } else {
                SupabaseAuthResult.Failure(e.message ?: "Sign in failed. Please try again.")
            }
        }
    }

    suspend fun refreshAuthSessionIfNeeded(): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured() || !SupabaseConfig.isNetworkAvailable()) return@withContext false

        tokenRefreshMutex.withLock {
            // Another coroutine may have just refreshed the token while we waited for the lock
            if (!SupabaseConfig.accessToken.isNullOrBlank() &&
                !SupabaseConfig.isAccessTokenExpiredOrExpiringSoon(30L)
            ) {
                return@withLock true
            }

            val currentRefresh = SupabaseConfig.refreshToken?.takeIf { it.isNotBlank() } ?: return@withLock false
            val url = "${SupabaseConfig.url.trimEnd('/')}/auth/v1/token?grant_type=refresh_token"
            val jsonBody = JSONObject().apply {
                put("refresh_token", currentRefresh)
            }.toString()

            val request = Request.Builder()
                .url(url)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Content-Type", "application/json")
                .post(jsonBody.toRequestBody(jsonMediaType))
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    SupabaseConfig.updateServerTimeFromHttpHeader(response.header("Date"))
                    SupabaseConfig.recordSupabaseSuccess()
                    val respStr = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        Log.w("SupabaseService", "Auth token refresh failed HTTP ${response.code}: $respStr")
                        if (response.code == 400 || response.code == 401) {
                            SupabaseConfig.clearSession()
                        }
                        return@use false
                    }
                    val obj = JSONObject(respStr)
                    val newAccess = obj.optString("access_token", "").takeIf { it.isNotBlank() && !it.equals("null", true) }
                    val newRefresh = obj.optString("refresh_token", "").takeIf { it.isNotBlank() && !it.equals("null", true) }
                    if (!newAccess.isNullOrBlank()) {
                        SupabaseConfig.setSessionTokens(newAccess, newRefresh ?: currentRefresh)
                        Log.d("SupabaseService", "Successfully refreshed Supabase auth JWT")
                        true
                    } else {
                        false
                    }
                }
            } catch (e: Exception) {
                SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "refreshing Supabase auth session", e)
                false
            }
        }
    }

    suspend fun sendPasswordResetEmail(email: String): Result<String> = withContext(Dispatchers.IO) {
        val normalizedEmail = email.trim().lowercase()
        if (normalizedEmail.isBlank() || !normalizedEmail.contains("@")) {
            return@withContext Result.failure(Exception("No valid email address is linked to this account."))
        }
        if (!SupabaseConfig.isConfigured()) {
            return@withContext Result.failure(Exception("Cloud authentication is not configured."))
        }
        if (!SupabaseConfig.isNetworkAvailable()) {
            return@withContext Result.failure(Exception("No internet connection. Connect to send a reset email."))
        }

        val url = "${SupabaseConfig.url.trimEnd('/')}/auth/v1/recover"
        val jsonBody = JSONObject().apply {
            put("email", normalizedEmail)
        }.toString()

        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Content-Type", "application/json")
            .post(jsonBody.toRequestBody(jsonMediaType))
            .build()

        return@withContext try {
            client.newCall(request).execute().use { response ->
                SupabaseConfig.recordSupabaseSuccess()
                if (response.isSuccessful) {
                    Result.success("Password reset email sent to $normalizedEmail.")
                } else {
                    val bodyStr = response.body?.string().orEmpty()
                    val (_, _, rawMsg) = parseSupabaseAuthErrorMessage(bodyStr)
                    Result.failure(Exception(rawMsg.ifBlank { "Unable to send reset email (HTTP ${response.code})." }))
                }
            }
        } catch (e: Exception) {
            SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "sending password reset email", e)
            Result.failure(Exception("Network error sending password reset email."))
        }
    }

    suspend fun sendConversationToSupabase(
        conversation: ConversationEntity,
        forceRetry: Boolean = true
    ): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall(forceRetry = forceRetry)) return@withContext false

        fun buildConvJson(camel: Boolean): JSONObject {
            val obj = JSONObject().apply {
                if (camel) {
                    put("conversationId", conversation.conversationId)
                    put("participantId", conversation.participantId)
                    put("participantName", conversation.participantName)
                    put("participantPhone", conversation.participantPhone)
                    put("participantAvatar", conversation.participantAvatar)
                    put("lastMessage", conversation.lastMessage)
                    put("lastMessageTime", conversation.lastMessageTime)
                } else {
                    put("conversation_id", conversation.conversationId)
                    put("participant_id", conversation.participantId)
                    put("participant_name", conversation.participantName)
                    put("participant_phone", conversation.participantPhone)
                    put("participant_avatar", conversation.participantAvatar)
                    put("last_message", conversation.lastMessage)
                    put("last_message_time", conversation.lastMessageTime)
                }
            }
            missingConversationColumns.forEach { obj.remove(it) }
            return obj
        }

        suspend fun executeSend(camel: Boolean): Boolean {
            if (!SupabaseConfig.canAttemptSupabaseCall(forceRetry = forceRetry)) return false
            val conflictCol = if (camel) "conversationId" else "conversation_id"
            val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/conversations?on_conflict=$conflictCol"
            val payload = buildConvJson(camel)
            var attempts = 0
            while (attempts < 6) {
                attempts++
                val bodyStr = payload.toString()
                try {
                    executeWithAuthRetry(allowAnonFallback = true) { bearerToken ->
                        Request.Builder()
                            .url(url)
                            .addHeader("apikey", SupabaseConfig.key)
                            .addHeader("Authorization", "Bearer $bearerToken")
                            .addHeader("Content-Type", "application/json")
                            .addHeader("Prefer", "resolution=merge-duplicates")
                            .post(bodyStr.toRequestBody(jsonMediaType))
                            .build()
                    }.use { response ->
                        SupabaseConfig.recordSupabaseSuccess()
                        val code = response.code
                        val body = response.body?.string().orEmpty()
                        if (response.isSuccessful || code in 200..299) {
                            cachedConversationsCamelCase = camel
                            useCamelCase = camel
                            syncedConversationTimestamps[conversation.conversationId] = System.currentTimeMillis()
                            return true
                        }
                        Log.w("SupabaseService", "sendConversationToSupabase ($camel) failed [$code]: $body")
                        if (code == 400) {
                            val badCol = extractMissingColumnName(body)
                            if (badCol != null && badCol != "conversationId" && badCol != "conversation_id" && payload.has(badCol)) {
                                missingConversationColumns.add(badCol)
                                payload.remove(badCol)
                                continue
                            }
                        }
                        return false
                    }
                } catch (e: Exception) {
                    SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "syncing conversation", e)
                    return false
                }
            }
            return false
        }

        val pref = cachedConversationsCamelCase ?: useCamelCase
        if (pref != null) {
            if (executeSend(pref)) return@withContext true
            return@withContext executeSend(!pref)
        }
        return@withContext executeSend(true) || executeSend(false)
    }

    suspend fun sendMessageToSupabase(
        message: MessageEntity,
        conversation: ConversationEntity? = null,
        forceRetry: Boolean = true
    ): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall(forceRetry = forceRetry)) return@withContext false

        suspend fun ensureParentConversation(): Boolean {
            val convToSync = conversation ?: ConversationEntity(
                conversationId = message.conversationId,
                participantId = message.senderId,
                participantName = "Chat Participant",
                participantPhone = "",
                participantAvatar = "",
                lastMessage = message.text,
                lastMessageTime = message.timestamp
            )
            return sendConversationToSupabase(convToSync, forceRetry = forceRetry)
        }

        val lastSynced = syncedConversationTimestamps[message.conversationId] ?: 0L
        if (System.currentTimeMillis() - lastSynced > 300_000L) {
            ensureParentConversation()
        }

        fun buildMsgJson(camel: Boolean): JSONObject {
            val obj = JSONObject().apply {
                if (camel) {
                    put("messageId", message.messageId)
                    put("conversationId", message.conversationId)
                    put("senderId", message.senderId)
                    put("text", message.text)
                    put("mediaUrl", message.mediaUrl)
                    put("mediaType", message.mediaType)
                    put("timestamp", message.timestamp)
                    put("status", message.status)
                } else {
                    put("message_id", message.messageId)
                    put("conversation_id", message.conversationId)
                    put("sender_id", message.senderId)
                    put("text", message.text)
                    put("media_url", message.mediaUrl)
                    put("media_type", message.mediaType)
                    put("timestamp", message.timestamp)
                    put("status", message.status)
                }
            }
            missingMessageColumns.forEach { obj.remove(it) }
            return obj
        }

        suspend fun executeMessageSend(camel: Boolean): Pair<Boolean, Boolean> {
            if (!SupabaseConfig.canAttemptSupabaseCall(forceRetry = forceRetry)) return false to false
            val conflictCol = if (camel) "messageId" else "message_id"
            val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/messages?on_conflict=$conflictCol"
            val payload = buildMsgJson(camel)
            var attempts = 0
            var retriedAfterFk = false

            while (attempts < 6) {
                attempts++
                val bodyStr = payload.toString()
                try {
                    executeWithAuthRetry(allowAnonFallback = true) { bearerToken ->
                        Request.Builder()
                            .url(url)
                            .addHeader("apikey", SupabaseConfig.key)
                            .addHeader("Authorization", "Bearer $bearerToken")
                            .addHeader("Content-Type", "application/json")
                            .addHeader("Prefer", "resolution=merge-duplicates")
                            .post(bodyStr.toRequestBody(jsonMediaType))
                            .build()
                    }.use { response ->
                        SupabaseConfig.recordSupabaseSuccess()
                        val code = response.code
                        val respBody = response.body?.string().orEmpty()
                        if (response.isSuccessful || code in 200..299) {
                            cachedMessagesCamelCase = camel
                            return true to false
                        }
                        Log.w("SupabaseService", "sendMessageToSupabase ($camel) failed [$code]: $respBody")

                        // If foreign key constraint failed because parent conversation wasn't on server yet, sync conversation and retry once
                        if (!retriedAfterFk && (code == 409 || respBody.contains("foreign key", ignoreCase = true) || respBody.contains("23503"))) {
                            retriedAfterFk = true
                            syncedConversationTimestamps.remove(message.conversationId)
                            if (ensureParentConversation()) {
                                continue
                            }
                        }

                        if (code == 400) {
                            val badCol = extractMissingColumnName(respBody)
                            if (badCol != null && badCol !in setOf("messageId", "message_id", "conversationId", "conversation_id") && payload.has(badCol)) {
                                missingMessageColumns.add(badCol)
                                payload.remove(badCol)
                                continue
                            }
                            // Wrong schema casing (e.g. messageId vs message_id)
                            return false to true
                        }
                        return false to false
                    }
                } catch (e: Exception) {
                    SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "sending message", e)
                    return false to false
                }
            }
            return false to false
        }

        val msgPref = cachedMessagesCamelCase ?: false
        val (ok1, shouldTryOtherCasing) = executeMessageSend(msgPref)
        if (ok1) return@withContext true
        if (shouldTryOtherCasing || cachedMessagesCamelCase == null) {
            return@withContext executeMessageSend(!msgPref).first
        }
        return@withContext false
    }

    suspend fun markMessagesAsDeliveredInSupabase(conversationId: String, currentUserId: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext false
        val encConv = java.net.URLEncoder.encode(conversationId, "UTF-8")
        val encUser = java.net.URLEncoder.encode(currentUserId, "UTF-8")
        val jsonBody = JSONObject().apply { put("status", "DELIVERED") }.toString()

        suspend fun executePatch(urlStr: String, camel: Boolean): Pair<Boolean, Boolean> {
            if (!SupabaseConfig.canAttemptSupabaseCall()) return false to false
            return try {
                executeWithAuthRetry(allowAnonFallback = true) { bearerToken ->
                    Request.Builder()
                        .url(urlStr)
                        .addHeader("apikey", SupabaseConfig.key)
                        .addHeader("Authorization", "Bearer $bearerToken")
                        .addHeader("Content-Type", "application/json")
                        .patch(jsonBody.toRequestBody(jsonMediaType))
                        .build()
                }.use { response ->
                    SupabaseConfig.recordSupabaseSuccess()
                    if (response.isSuccessful) {
                        cachedMessagesCamelCase = camel
                        true to false
                    } else {
                        false to (response.code == 400)
                    }
                }
            } catch (e: Exception) {
                SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "marking messages delivered in Supabase", e)
                false to false
            }
        }

        val base = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/messages"
        val urlSnake = "$base?conversation_id=eq.$encConv&sender_id=neq.$encUser&status=eq.SENT"
        val urlCamel = "$base?conversationId=eq.$encConv&senderId=neq.$encUser&status=eq.SENT"
        val preferCamel = cachedMessagesCamelCase ?: false
        val (ok1, tryAlt) = if (preferCamel) executePatch(urlCamel, true) else executePatch(urlSnake, false)
        if (ok1) return@withContext true
        if (tryAlt || cachedMessagesCamelCase == null) {
            return@withContext if (preferCamel) executePatch(urlSnake, false).first else executePatch(urlCamel, true).first
        }
        false
    }

    suspend fun markMessagesAsReadInSupabase(conversationId: String, currentUserId: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext false
        val encConv = java.net.URLEncoder.encode(conversationId, "UTF-8")
        val encUser = java.net.URLEncoder.encode(currentUserId, "UTF-8")
        val jsonBody = JSONObject().apply {
            put("status", "READ")
        }.toString()

        suspend fun executePatch(urlStr: String, camel: Boolean): Pair<Boolean, Boolean> {
            if (!SupabaseConfig.canAttemptSupabaseCall()) return false to false
            return try {
                executeWithAuthRetry(allowAnonFallback = true) { bearerToken ->
                    Request.Builder()
                        .url(urlStr)
                        .addHeader("apikey", SupabaseConfig.key)
                        .addHeader("Authorization", "Bearer $bearerToken")
                        .addHeader("Content-Type", "application/json")
                        .patch(jsonBody.toRequestBody(jsonMediaType))
                        .build()
                }.use { response ->
                    SupabaseConfig.recordSupabaseSuccess()
                    if (response.isSuccessful) {
                        cachedMessagesCamelCase = camel
                        true to false
                    } else {
                        false to (response.code == 400)
                    }
                }
            } catch (e: Exception) {
                SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "marking messages read in Supabase ($urlStr)", e)
                false to false
            }
        }

        val base = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/messages"
        val urlSnake = "$base?conversation_id=eq.$encConv&sender_id=neq.$encUser&status=neq.READ"
        val urlCamel = "$base?conversationId=eq.$encConv&senderId=neq.$encUser&status=neq.READ"
        val preferCamel = cachedMessagesCamelCase ?: false
        val (ok1, tryAlt) = if (preferCamel) executePatch(urlCamel, true) else executePatch(urlSnake, false)
        if (ok1) return@withContext true
        if (tryAlt || cachedMessagesCamelCase == null) {
            return@withContext if (preferCamel) executePatch(urlSnake, false).first else executePatch(urlCamel, true).first
        }
        false
    }

    suspend fun deleteMessagesForConversationFromSupabase(conversationId: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext false
        
        fun executeDelete(urlStr: String): Boolean {
            if (!SupabaseConfig.canAttemptSupabaseCall()) return false
            val request = Request.Builder()
                .url(urlStr)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .delete()
                .build()
                
            return try {
                client.newCall(request).execute().use { response ->
                    SupabaseConfig.recordSupabaseSuccess()
                    response.isSuccessful || response.code in 200..299
                }
            } catch (e: Exception) {
                SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "deleting messages for conversation ($urlStr)", e)
                false
            }
        }

        val urlCamel = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/messages?conversationId=eq.$conversationId"
        val urlSnake = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/messages?conversation_id=eq.$conversationId"
        
        val resCamel = executeDelete(urlCamel)
        val resSnake = if (SupabaseConfig.canAttemptSupabaseCall()) executeDelete(urlSnake) else false
        resCamel || resSnake
    }

    suspend fun sendFriendRequestToSupabase(requestEntity: FriendRequestEntity): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext false
        val baseUrl = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/friend_requests"

        val jsonWithRecipient = JSONObject().apply {
            put("requestId", requestEntity.requestId)
            put("senderId", requestEntity.senderId)
            put("senderName", requestEntity.senderName)
            put("senderPhone", requestEntity.senderPhone)
            if (requestEntity.recipientPhone.isNotBlank()) {
                put("recipientPhone", requestEntity.recipientPhone)
            }
            put("status", requestEntity.status)
            put("timestamp", requestEntity.timestamp)
        }.toString()

        val jsonMinimal = JSONObject().apply {
            put("requestId", requestEntity.requestId)
            put("senderId", requestEntity.senderId)
            put("senderName", requestEntity.senderName)
            put("senderPhone", requestEntity.senderPhone)
            put("status", requestEntity.status)
            put("timestamp", requestEntity.timestamp)
        }.toString()

        suspend fun postPayload(urlStr: String, bodyStr: String): Pair<Int, Boolean> {
            return executeWithAuthRetry(allowAnonFallback = true) { bearerToken ->
                Request.Builder()
                    .url(urlStr)
                    .addHeader("apikey", SupabaseConfig.key)
                    .addHeader("Authorization", "Bearer $bearerToken")
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Prefer", "resolution=merge-duplicates")
                    .post(bodyStr.toRequestBody(jsonMediaType))
                    .build()
            }.use { response ->
                SupabaseConfig.recordSupabaseSuccess()
                val code = response.code
                val ok = response.isSuccessful || code in 200..299
                Log.d("SupabaseService", "Sync FriendRequest [$urlStr] response code: $code")
                code to ok
            }
        }

        return@withContext try {
            val (code1, ok1) = postPayload("$baseUrl?on_conflict=requestId", jsonWithRecipient)
            if (ok1) return@withContext true
            if (code1 == 400 || code1 == 401) {
                val (_, ok2) = postPayload("$baseUrl?on_conflict=requestId", jsonMinimal)
                if (ok2) return@withContext true
                val (_, ok3) = postPayload(baseUrl, jsonMinimal)
                return@withContext ok3
            }
            false
        } catch (e: Exception) {
            SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "syncing friend request to Supabase", e)
            false
        }
    }

    suspend fun updateFriendRequestStatusOnSupabase(requestId: String, status: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext false
        val encodedId = java.net.URLEncoder.encode(requestId, "UTF-8")
        val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/friend_requests?requestId=eq.$encodedId"

        val jsonBody = JSONObject().apply {
            put("status", status)
        }.toString()

        return@withContext try {
            executeWithAuthRetry(allowAnonFallback = true) { bearerToken ->
                Request.Builder()
                    .url(url)
                    .addHeader("apikey", SupabaseConfig.key)
                    .addHeader("Authorization", "Bearer $bearerToken")
                    .addHeader("Content-Type", "application/json")
                    .patch(jsonBody.toRequestBody(jsonMediaType))
                    .build()
            }.use { response ->
                SupabaseConfig.recordSupabaseSuccess()
                Log.d("SupabaseService", "Update FriendRequest status response code: ${response.code}")
                response.isSuccessful
            }
        } catch (e: Exception) {
            SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "updating friend request status on Supabase", e)
            false
        }
    }

    suspend fun deleteFriendRequestFromSupabase(requestId: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext false
        val encodedId = java.net.URLEncoder.encode(requestId, "UTF-8")
        val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/friend_requests?requestId=eq.$encodedId"
        val authToken = SupabaseConfig.accessToken ?: SupabaseConfig.key
        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Authorization", "Bearer $authToken")
            .delete()
            .build()
        return@withContext try {
            client.newCall(request).execute().use { response ->
                SupabaseConfig.recordSupabaseSuccess()
                response.isSuccessful
            }
        } catch (e: Exception) {
            SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "deleting friend request on Supabase", e)
            false
        }
    }

    suspend fun updateOrderReviewInSupabase(orderId: String, rating: Int, comment: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext false
        val encodedId = java.net.URLEncoder.encode(orderId, "UTF-8")
        val baseUrl = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/orders"

        val jsonSnake = JSONObject().apply {
            put("rating", rating)
            put("review_comment", comment)
        }.toString()

        val jsonCamel = JSONObject().apply {
            put("rating", rating)
            put("reviewComment", comment)
        }.toString()

        fun executePatch(urlStr: String, bodyStr: String): Boolean {
            if (!SupabaseConfig.canAttemptSupabaseCall()) return false
            val request = Request.Builder()
                .url(urlStr)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .addHeader("Content-Type", "application/json")
                .patch(bodyStr.toRequestBody(jsonMediaType))
                .build()
            return try {
                client.newCall(request).execute().use { response ->
                    SupabaseConfig.recordSupabaseSuccess()
                    response.isSuccessful
                }
            } catch (e: Exception) {
                SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "updating order review", e)
                false
            }
        }

        if (executePatch("$baseUrl?orderId=eq.$encodedId", jsonCamel)) return@withContext true
        if (executePatch("$baseUrl?order_id=eq.$encodedId", jsonSnake)) return@withContext true
        return@withContext executePatch("$baseUrl?id=eq.$encodedId", jsonCamel)
    }

    suspend fun updateOrderSellerResponseInSupabase(orderId: String, sellerResponse: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext false
        val encodedId = java.net.URLEncoder.encode(orderId, "UTF-8")
        val baseUrl = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/orders"

        val jsonCamel = JSONObject().apply { put("sellerResponse", sellerResponse) }.toString()
        val jsonSnake = JSONObject().apply { put("seller_response", sellerResponse) }.toString()

        fun executePatch(urlStr: String, bodyStr: String): Boolean {
            if (!SupabaseConfig.canAttemptSupabaseCall()) return false
            val request = Request.Builder()
                .url(urlStr)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .addHeader("Content-Type", "application/json")
                .patch(bodyStr.toRequestBody(jsonMediaType))
                .build()
            return try {
                client.newCall(request).execute().use { response ->
                    SupabaseConfig.recordSupabaseSuccess()
                    response.isSuccessful
                }
            } catch (e: Exception) {
                SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "updating order seller response", e)
                false
            }
        }

        if (executePatch("$baseUrl?orderId=eq.$encodedId", jsonCamel)) return@withContext true
        if (executePatch("$baseUrl?order_id=eq.$encodedId", jsonSnake)) return@withContext true
        return@withContext executePatch("$baseUrl?id=eq.$encodedId", jsonCamel)
    }

    suspend fun fetchFriendRequestsFromSupabase(queryUrlParam: String): List<FriendRequestEntity> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext emptyList()
        val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/friend_requests?$queryUrlParam"

        return@withContext try {
            executeWithAuthRetry(allowAnonFallback = true) { bearerToken ->
                Request.Builder()
                    .url(url)
                    .addHeader("apikey", SupabaseConfig.key)
                    .addHeader("Authorization", "Bearer $bearerToken")
                    .get()
                    .build()
            }.use { response ->
                SupabaseConfig.recordSupabaseSuccess()
                if (!response.isSuccessful) return@use emptyList()
                val bodyStr = response.body?.string() ?: return@use emptyList()
                val jsonArray = org.json.JSONArray(bodyStr)
                val list = mutableListOf<FriendRequestEntity>()
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    val reqId = obj.optString("requestId", "")
                    
                    var recipientPhone = obj.optString("recipientPhone", "")
                    if (recipientPhone.isBlank() && reqId.startsWith("req_from_") && reqId.contains("_to_")) {
                        val parts = reqId.split("_to_")
                        if (parts.size == 2) {
                            recipientPhone = parts[1]
                        }
                    }

                    list.add(
                        FriendRequestEntity(
                            requestId = reqId,
                            senderId = obj.optString("senderId", ""),
                            senderName = obj.optString("senderName", ""),
                            senderPhone = obj.optString("senderPhone", ""),
                            recipientPhone = recipientPhone,
                            isOutgoing = false,
                            status = obj.optString("status", "PENDING"),
                            timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                        )
                    )
                }
                list
            }
        } catch (e: Exception) {
            SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "fetching friend requests", e)
            emptyList()
        }
    }

    suspend fun fetchUserByPhoneFromSupabase(phone: String): UserEntity? = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext null
        val cleanPhone = phone.filter { it.isDigit() }
        if (cleanPhone.isBlank()) return@withContext null
        val last8 = if (cleanPhone.length >= 8) cleanPhone.takeLast(8) else cleanPhone
        val encodedPhone = java.net.URLEncoder.encode(phone, "UTF-8").replace("+", "%20")
        val encodedClean = java.net.URLEncoder.encode(cleanPhone, "UTF-8")
        val encodedLast8 = java.net.URLEncoder.encode("%$last8%", "UTF-8")
        val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/users?or=(phone.eq.$encodedPhone,phone.eq.$encodedClean,phone.ilike.$encodedLast8)&select=*"

        return@withContext try {
            executeWithAuthRetry(allowAnonFallback = true) { bearerToken ->
                Request.Builder()
                    .url(url)
                    .addHeader("apikey", SupabaseConfig.key)
                    .addHeader("Authorization", "Bearer $bearerToken")
                    .get()
                    .build()
            }.use { response ->
                SupabaseConfig.recordSupabaseSuccess()
                if (!response.isSuccessful) return@use null
                val bodyStr = response.body?.string() ?: return@use null
                val jsonArray = org.json.JSONArray(bodyStr)
                if (jsonArray.length() == 0) return@use null
                val obj = jsonArray.getJSONObject(0)
                val rawName = obj.optString("name", obj.optString("full_name", "")).trim()
                val email = obj.optString("email", "").trim().lowercase()
                val fetchedPhone = obj.optString("phone", phone).trim()
                val defaultName = if (email.isNotBlank()) email.substringBefore("@").replace(".", " ").replaceFirstChar { it.uppercase() } else "Friend (${phone.takeLast(4)})"
                val finalName = if (rawName.isNotBlank() && rawName != "User") rawName else defaultName
                UserEntity(
                    userId = extractUserId(obj),
                    name = finalName,
                    phone = fetchedPhone,
                    location = obj.optString("location", "Bujumbura, Burundi").ifBlank { "Bujumbura, Burundi" },
                    email = email,
                    bio = obj.optString("bio", "Hey there! I am using Yaga Isoko Burundi.").ifBlank { "Hey there! I am using Yaga Isoko Burundi." },
                    avatarUrl = obj.optString("avatarUrl", obj.optString("avatar_url", "")),
                    accountType = obj.optString("accountType", obj.optString("account_type", "PERSONAL")).ifBlank { "PERSONAL" },
                    businessName = obj.optString("businessName", obj.optString("business_name", "")),
                    businessCategory = obj.optString("businessCategory", obj.optString("business_category", "")),
                    businessAddress = obj.optString("businessAddress", obj.optString("business_address", "")),
                    businessHours = obj.optString("businessHours", obj.optString("business_hours", "")),
                    verified = obj.optBoolean("verified", true),
                    isOnboarded = fetchedPhone.isNotBlank() && finalName.isNotBlank(),
                    onlinePresence = obj.optBoolean("online_presence", obj.optBoolean("onlinePresence", true)),
                    lastSeenTimestamp = parseLastSeenTimestamp(obj, 0L)
                )
            }
        } catch (e: Exception) {
            SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "fetching user by phone", e)
            null
        }
    }

    suspend fun fetchUserByEmailFromSupabase(email: String): UserEntity? = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext null
        val normalizedEmail = email.trim().lowercase()
        if (normalizedEmail.isBlank()) return@withContext null
        val encodedEmail = java.net.URLEncoder.encode(normalizedEmail, "UTF-8")
        val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/users?email=ilike.$encodedEmail&select=*"

        return@withContext try {
            executeWithAuthRetry(allowAnonFallback = true) { bearerToken ->
                Request.Builder()
                    .url(url)
                    .addHeader("apikey", SupabaseConfig.key)
                    .addHeader("Authorization", "Bearer $bearerToken")
                    .get()
                    .build()
            }.use { response ->
                SupabaseConfig.recordSupabaseSuccess()
                if (!response.isSuccessful) return@use null
                val bodyStr = response.body?.string() ?: return@use null
                val jsonArray = org.json.JSONArray(bodyStr)
                if (jsonArray.length() == 0) return@use null
                val obj = jsonArray.getJSONObject(0)
                val rawName = obj.optString("name", obj.optString("full_name", "")).trim()
                val fetchedPhone = obj.optString("phone", "").trim()
                val fetchedEmail = obj.optString("email", normalizedEmail).trim().lowercase().ifBlank { normalizedEmail }
                val defaultName = fetchedEmail.substringBefore("@").replace(".", " ").replaceFirstChar { it.uppercase() }
                val finalName = if (rawName.isNotBlank() && rawName != "User") rawName else defaultName
                UserEntity(
                    userId = extractUserId(obj),
                    name = finalName,
                    phone = fetchedPhone,
                    location = obj.optString("location", "Bujumbura, Burundi").ifBlank { "Bujumbura, Burundi" },
                    email = fetchedEmail,
                    bio = obj.optString("bio", "Hey there! I am using Yaga Isoko Burundi.").ifBlank { "Hey there! I am using Yaga Isoko Burundi." },
                    avatarUrl = obj.optString("avatarUrl", obj.optString("avatar_url", "")),
                    accountType = obj.optString("accountType", obj.optString("account_type", "PERSONAL")).ifBlank { "PERSONAL" },
                    businessName = obj.optString("businessName", obj.optString("business_name", "")),
                    businessCategory = obj.optString("businessCategory", obj.optString("business_category", "")),
                    businessAddress = obj.optString("businessAddress", obj.optString("business_address", "")),
                    businessHours = obj.optString("businessHours", obj.optString("business_hours", "")),
                    verified = obj.optBoolean("verified", true),
                    isOnboarded = fetchedPhone.isNotBlank() && finalName.isNotBlank(),
                    onlinePresence = obj.optBoolean("online_presence", obj.optBoolean("onlinePresence", true)),
                    lastSeenTimestamp = parseLastSeenTimestamp(obj, 0L)
                )
            }
        } catch (e: Exception) {
            SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "fetching user by email", e)
            null
        }
    }

    /**
     * Creates a public storage bucket if missing in Supabase Storage.
     */
    suspend fun createStorageBucketIfMissing(bucketName: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext false
        val url = "${SupabaseConfig.url.trimEnd('/')}/storage/v1/bucket"
        val payload = JSONObject().apply {
            put("id", bucketName)
            put("name", bucketName)
            put("public", true)
        }
        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.key}")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        return@withContext try {
            client.newCall(request).execute().use { response ->
                val code = response.code
                val isOk = response.isSuccessful || code == 409 || code in 200..299
                Log.d("SupabaseService", "createStorageBucketIfMissing ($bucketName) response code: $code")
                isOk
            }
        } catch (e: Exception) {
            SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "creating bucket $bucketName", e)
            false
        }
    }

    /**
     * Uploads bytes to a specified Supabase Storage Bucket (media_uploads, product_images, avatars)
     */
    suspend fun uploadToStorageBucket(
        bucketName: String,
        path: String,
        fileBytes: ByteArray,
        mimeType: String = "image/jpeg",
        forceRetry: Boolean = true
    ): String? = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall(forceRetry = forceRetry)) return@withContext null
        val url = "${SupabaseConfig.url.trimEnd('/')}/storage/v1/object/$bucketName/$path"
        val mediaType = mimeType.toMediaType()

        fun buildUploadReq(bearerToken: String): Request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Authorization", "Bearer $bearerToken")
            .addHeader("Content-Type", mimeType)
            .addHeader("x-upsert", "true")
            .post(fileBytes.toRequestBody(mediaType))
            .build()

        return@withContext try {
            executeWithAuthRetry(allowAnonFallback = true, buildRequest = ::buildUploadReq).use { response ->
                SupabaseConfig.recordSupabaseSuccess()
                if (response.isSuccessful) {
                    val publicUrl = "${SupabaseConfig.url.trimEnd('/')}/storage/v1/object/public/$bucketName/$path"
                    Log.d("SupabaseService", "Uploaded to storage bucket $bucketName: $publicUrl")
                    publicUrl
                } else {
                    val errorBody = response.body?.string() ?: ""
                    Log.w("SupabaseService", "Storage upload failed: ${response.code} body: $errorBody")
                    if (errorBody.contains("NoSuchBucket", ignoreCase = true) || errorBody.contains("Bucket not found", ignoreCase = true)) {
                        val created = createStorageBucketIfMissing(bucketName)
                        if (created) {
                            Log.d("SupabaseService", "Retrying upload to bucket $bucketName after creation...")
                            executeWithAuthRetry(allowAnonFallback = true, buildRequest = ::buildUploadReq).use { retryResp ->
                                if (retryResp.isSuccessful) {
                                    val retryPublicUrl = "${SupabaseConfig.url.trimEnd('/')}/storage/v1/object/public/$bucketName/$path"
                                    Log.d("SupabaseService", "Uploaded to storage bucket $bucketName on retry: $retryPublicUrl")
                                    return@withContext retryPublicUrl
                                } else {
                                    Log.w("SupabaseService", "Storage upload retry failed: ${retryResp.code}")
                                }
                            }
                        }
                    }
                    null
                }
            }
        } catch (e: Exception) {
            SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "uploading to storage", e)
            null
        }
    }

    suspend fun syncContactsFromSupabase(contacts: List<String>): List<UserEntity> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall(forceRetry = true) || contacts.isEmpty()) return@withContext emptyList()
        // Clean up contacts to digits for robust matching
        val cleanedContacts = contacts.map { it.filter { ch -> ch.isDigit() } }.filter { it.length >= 8 }
        if (cleanedContacts.isEmpty()) return@withContext emptyList()

        val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/users?select=*&limit=250"

        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
            .get()
            .build()

        return@withContext try {
            client.newCall(request).execute().use { response ->
                SupabaseConfig.recordSupabaseSuccess()
                if (!response.isSuccessful) {
                    val code = response.code
                    val err = response.body?.string() ?: ""
                    Log.w("SupabaseService", "syncContactsFromSupabase response code: $code body: $err")
                    return@use emptyList()
                }
                val bodyStr = response.body?.string() ?: return@use emptyList()
                val jsonArray = org.json.JSONArray(bodyStr)
                val allUsers = mutableListOf<UserEntity>()
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    allUsers.add(
                        UserEntity(
                            userId = extractUserId(obj, "usr_contact_"),
                            name = obj.optString("name", "User"),
                            phone = obj.optString("phone", ""),
                            location = obj.optString("location", "Bujumbura"),
                            email = obj.optString("email", ""),
                            bio = obj.optString("bio", ""),
                            avatarUrl = obj.optString("avatarUrl", obj.optString("avatar_url", "")),
                            accountType = obj.optString("accountType", obj.optString("account_type", "PERSONAL")),
                            businessName = obj.optString("businessName", obj.optString("business_name", "")),
                            businessCategory = obj.optString("businessCategory", obj.optString("business_category", "")),
                            businessAddress = obj.optString("businessAddress", obj.optString("business_address", "")),
                            businessHours = obj.optString("businessHours", obj.optString("business_hours", "")),
                            verified = obj.optBoolean("verified", false),
                            onlinePresence = obj.optBoolean("onlinePresence", obj.optBoolean("online_presence", true)),
                            lastSeenTimestamp = parseLastSeenTimestamp(obj, 0L)
                        )
                    )
                }

                // Match against phone numbers by exact string or last-8 digits
                val matchedUsers = allUsers.filter { user ->
                    val userDigits = user.phone.filter { it.isDigit() }
                    if (userDigits.isBlank()) return@filter false
                    cleanedContacts.any { c ->
                        val cDigits = c.filter { it.isDigit() }
                        if (cDigits.isBlank()) false
                        else if (userDigits == cDigits) true
                        else userDigits.length >= 8 && cDigits.length >= 8 && userDigits.takeLast(8) == cDigits.takeLast(8)
                    }
                }
                Log.d("SupabaseService", "syncContacts: matched ${matchedUsers.size} of ${allUsers.size} remote users against ${cleanedContacts.size} contacts")
                matchedUsers
            }
        } catch (e: Exception) {
            SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "syncing contacts", e)
            emptyList()
        }
    }

    suspend fun searchUsersFromSupabase(query: String): List<UserEntity> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext emptyList()
        val encoded = java.net.URLEncoder.encode("%$query%", "UTF-8")
        val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/users?or=(name.ilike.$encoded,phone.ilike.$encoded,email.ilike.$encoded)&select=*"

        return@withContext try {
            executeWithAuthRetry(allowAnonFallback = true) { bearerToken ->
                Request.Builder()
                    .url(url)
                    .addHeader("apikey", SupabaseConfig.key)
                    .addHeader("Authorization", "Bearer $bearerToken")
                    .get()
                    .build()
            }.use { response ->
                SupabaseConfig.recordSupabaseSuccess()
                if (!response.isSuccessful) return@use emptyList()
                val bodyStr = response.body?.string() ?: return@use emptyList()
                val jsonArray = org.json.JSONArray(bodyStr)
                val list = mutableListOf<UserEntity>()
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    list.add(
                        UserEntity(
                            userId = extractUserId(obj, "usr_$i"),
                            name = obj.optString("name", "User"),
                            phone = obj.optString("phone", ""),
                            location = obj.optString("location", "Bujumbura"),
                            email = obj.optString("email", ""),
                            bio = obj.optString("bio", ""),
                            avatarUrl = obj.optString("avatarUrl", obj.optString("avatar_url", "")),
                            accountType = obj.optString("accountType", obj.optString("account_type", "PERSONAL")),
                            businessName = obj.optString("businessName", obj.optString("business_name", "")),
                            businessCategory = obj.optString("businessCategory", obj.optString("business_category", "")),
                            verified = obj.optBoolean("verified", false),
                            isOnboarded = true,
                            onlinePresence = obj.optBoolean("onlinePresence", obj.optBoolean("online_presence", true)),
                            lastSeenTimestamp = parseLastSeenTimestamp(obj, 0L)
                        )
                    )
                }
                list
            }
        } catch (e: Exception) {
            SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "searching users", e)
            emptyList()
        }
    }

    data class UserPresenceInfo(
        val isOnline: Boolean,
        val lastSeen: Long,
        val avatarUrl: String = "",
        val name: String = ""
    )

    suspend fun fetchUsersPresenceFromSupabase(
        phones: List<String>,
        userIds: List<String> = emptyList(),
        forceRetry: Boolean = false
    ): Map<String, UserPresenceInfo> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall(forceRetry = forceRetry)) return@withContext emptyMap()
        if (phones.isEmpty() && userIds.isEmpty()) return@withContext emptyMap()

        val queryPhones = mutableListOf<String>()
        for (p in phones) {
            val trimmed = p.trim()
            if (trimmed.isNotBlank()) {
                queryPhones.add(trimmed)
                val cleaned = trimmed.filter { it.isDigit() }
                if (cleaned.isNotBlank()) {
                    queryPhones.add(cleaned)
                    queryPhones.add("+$cleaned")
                    if (cleaned.length == 8) {
                        queryPhones.add("257$cleaned")
                        queryPhones.add("+257$cleaned")
                        queryPhones.add("0$cleaned")
                    } else if (cleaned.length >= 11 && cleaned.startsWith("257")) {
                        val last8 = cleaned.takeLast(8)
                        queryPhones.add(last8)
                        queryPhones.add("0$last8")
                    }
                }
            }
        }
        val distinctPhones = queryPhones.distinct().filter { it.isNotBlank() }
        val distinctUserIds = userIds.map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("usr_phone_") && it != "usr_self_101" }
            .distinct()

        val presenceMap = mutableMapOf<String, UserPresenceInfo>()

        suspend fun queryAndPopulate(url: String) {
            if (!SupabaseConfig.canAttemptSupabaseCall(forceRetry = forceRetry)) return
            try {
                executeWithAuthRetry(allowAnonFallback = true) { bearerToken ->
                    Request.Builder()
                        .url(url)
                        .addHeader("apikey", SupabaseConfig.key)
                        .addHeader("Authorization", "Bearer $bearerToken")
                        .get()
                        .build()
                }.use { response ->
                    SupabaseConfig.recordSupabaseSuccess()
                    if (!response.isSuccessful) {
                        Log.w("SupabaseService", "fetchUsersPresenceFromSupabase HTTP ${response.code}: ${response.body?.string().orEmpty()}")
                        return@use
                    }
                    val bodyStr = response.body?.string() ?: return@use
                    val jsonArray = org.json.JSONArray(bodyStr)
                    val currentTime = SupabaseConfig.currentServerTimeMillis()
                    for (i in 0 until jsonArray.length()) {
                        val obj = jsonArray.getJSONObject(i)
                        val phone = obj.optString("phone", "").trim()
                        val uid = extractUserId(obj, "")
                        val avatar = obj.optString("avatarUrl", obj.optString("avatar_url", "")).trim()
                        val name = obj.optString("name", obj.optString("full_name", "")).trim()
                        val lastSeen = parseLastSeenTimestamp(obj, 0L)
                        val allowPresence = obj.optBoolean("online_presence", obj.optBoolean("onlinePresence", true))
                        // Server-clock-synchronized 65s window tolerates mobile cellular/Doze jitter while onPause marks offline immediately
                        val isOnline = allowPresence && lastSeen > 0L && (currentTime - lastSeen) < 65_000L && (lastSeen - currentTime) < 300_000L
                        val info = UserPresenceInfo(
                            isOnline = isOnline,
                            lastSeen = if (allowPresence) lastSeen else 0L,
                            avatarUrl = avatar,
                            name = name
                        )

                        if (uid.isNotBlank()) {
                            presenceMap["id:$uid"] = info
                            presenceMap[uid] = info
                        }
                        if (phone.isNotBlank()) {
                            presenceMap[phone] = info
                            val digits = phone.filter { it.isDigit() }
                            if (digits.isNotBlank()) {
                                presenceMap[digits] = info
                                presenceMap["+$digits"] = info
                                if (digits.length >= 8) {
                                    presenceMap["last8:${digits.takeLast(8)}"] = info
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "fetching users presence", e)
            }
        }

        if (distinctPhones.isNotEmpty()) {
            val formattedPhones = distinctPhones.joinToString(",") { encodePostgrestInValue(it) }
            queryAndPopulate("${SupabaseConfig.url.trimEnd('/')}/rest/v1/users?phone=in.($formattedPhones)&select=*")
        }

        val missingUserIds = distinctUserIds.filter { !presenceMap.containsKey("id:$it") }
        if (missingUserIds.isNotEmpty()) {
            val formattedIds = missingUserIds.joinToString(",") { encodePostgrestInValue(it) }
            queryAndPopulate("${SupabaseConfig.url.trimEnd('/')}/rest/v1/users?userId=in.($formattedIds)&select=*")
            val stillMissing = missingUserIds.filter { !presenceMap.containsKey("id:$it") }
            if (stillMissing.isNotEmpty()) {
                val formattedSnakeIds = stillMissing.joinToString(",") { encodePostgrestInValue(it) }
                queryAndPopulate("${SupabaseConfig.url.trimEnd('/')}/rest/v1/users?user_id=in.($formattedSnakeIds)&select=*")
            }
        }

        presenceMap
    }

    suspend fun fetchMessagesFromSupabase(conversationId: String): List<MessageEntity> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext emptyList()
        val encConvId = java.net.URLEncoder.encode(conversationId, "UTF-8")
        val urlCamel = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/messages?conversationId=eq.$encConvId&select=*&order=timestamp.asc"
        val urlSnake = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/messages?conversation_id=eq.$encConvId&select=*&order=timestamp.asc"

        // Returns Pair(messages, wasSchemaError400)
        suspend fun fetch(urlStr: String, camel: Boolean): Pair<List<MessageEntity>?, Boolean> {
            if (!SupabaseConfig.canAttemptSupabaseCall()) return null to false
            return try {
                executeWithAuthRetry(allowAnonFallback = true) { bearerToken ->
                    Request.Builder()
                        .url(urlStr)
                        .addHeader("apikey", SupabaseConfig.key)
                        .addHeader("Authorization", "Bearer $bearerToken")
                        .get()
                        .build()
                }.use { response ->
                    SupabaseConfig.recordSupabaseSuccess()
                    if (!response.isSuccessful) {
                        val isSchemaErr = response.code == 400
                        return@use null to isSchemaErr
                    }
                    cachedMessagesCamelCase = camel
                    val bodyStr = response.body?.string() ?: return@use emptyList<MessageEntity>() to false
                    val jsonArray = org.json.JSONArray(bodyStr)
                    val list = mutableListOf<MessageEntity>()
                    for (i in 0 until jsonArray.length()) {
                        val obj = jsonArray.getJSONObject(i)
                        list.add(
                            MessageEntity(
                                messageId = obj.optString("messageId", obj.optString("message_id", "msg_$i")),
                                conversationId = obj.optString("conversationId", obj.optString("conversation_id", conversationId)),
                                senderId = obj.optString("senderId", obj.optString("sender_id", "")),
                                text = obj.optString("text", ""),
                                mediaUrl = obj.optString("mediaUrl", obj.optString("media_url", "")),
                                mediaType = obj.optString("mediaType", obj.optString("media_type", "NONE")),
                                timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                                status = obj.optString("status", "SENT").takeIf { it.isNotBlank() && it != "null" } ?: "SENT",
                                isOutgoing = obj.optBoolean("isOutgoing", obj.optBoolean("is_outgoing", false)),
                                reactions = obj.optString("reactions", "").takeIf { !it.equals("null", true) }.orEmpty()
                            )
                        )
                    }
                    list to false
                }
            } catch (e: Exception) {
                SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "fetching messages", e)
                null to false
            }
        }

        val preferCamel = cachedMessagesCamelCase ?: true
        val (res1, schemaErr1) = if (preferCamel) fetch(urlCamel, true) else fetch(urlSnake, false)
        if (res1 != null) return@withContext res1
        if (schemaErr1 || cachedMessagesCamelCase == null) {
            val (res2, _) = if (preferCamel) fetch(urlSnake, false) else fetch(urlCamel, true)
            if (res2 != null) return@withContext res2
        }
        emptyList()
    }

    /**
     * Invokes a Supabase Edge Function (e.g. send-chat-notification, process-media-upload, ai-market-recommendations)
     */
    suspend fun invokeEdgeFunction(
        functionName: String,
        payload: JSONObject
    ): String? = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext null
        val url = "${SupabaseConfig.url.trimEnd('/')}/functions/v1/$functionName"

        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.key}")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        return@withContext try {
            client.newCall(request).execute().use { response ->
                SupabaseConfig.recordSupabaseSuccess()
                val body = response.body?.string()
                Log.d("SupabaseService", "Invoked Edge Function $functionName response code ${response.code}: $body")
                if (response.isSuccessful) body else null
            }
        } catch (e: Exception) {
            SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "invoking Edge Function $functionName", e)
            null
        }
    }

    suspend fun deleteUserFromSupabase(userId: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext false
        val encodedId = java.net.URLEncoder.encode(userId, "UTF-8")
        val candidateUrls = listOf(
            "${SupabaseConfig.url.trimEnd('/')}/rest/v1/users?userId=eq.$encodedId",
            "${SupabaseConfig.url.trimEnd('/')}/rest/v1/users?user_id=eq.$encodedId",
            "${SupabaseConfig.url.trimEnd('/')}/rest/v1/users?id=eq.$encodedId"
        )
        for (url in candidateUrls) {
            val request = Request.Builder()
                .url(url)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .delete()
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    SupabaseConfig.recordSupabaseSuccess()
                    val success = response.isSuccessful || response.code in 200..299
                    Log.d("SupabaseService", "Delete user from Supabase $url code ${response.code}")
                    if (success) return@withContext true
                }
            } catch (e: Exception) {
                SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "deleting user from Supabase", e)
            }
        }
        false
    }

    suspend fun checkCheckoutSystemHealth(): PaymentGatewayHealth = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured() || !SupabaseConfig.isNetworkAvailable()) {
            return@withContext PaymentGatewayHealth(
                backendReachable = false,
                edgeFunctionDeployed = false,
                digitalPaymentsEnabled = false,
                codEnabled = false,
                supportedProviders = emptyList(),
                statusMessage = "Offline: connect to the internet to verify stock and complete checkout."
            )
        }

        val base = SupabaseConfig.url.trimEnd('/')
        try {
            val healthReq = Request.Builder()
                .url("$base/functions/v1/process-checkout-payment")
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .get()
                .build()
            client.newCall(healthReq).execute().use { resp ->
                SupabaseConfig.recordSupabaseSuccess()
                val bodyStr = resp.body?.string().orEmpty()
                if (resp.isSuccessful && bodyStr.isNotBlank()) {
                    val json = JSONObject(bodyStr)
                    val digitalEnabled = json.optBoolean("digitalPaymentsEnabled", false)
                    val codEnabled = json.optBoolean("codEnabled", true)
                    val arr = json.optJSONArray("supportedProviders")
                    val providers = buildList {
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                arr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
                            }
                        }
                        if (isEmpty() && codEnabled) add("COD")
                    }
                    val msg = json.optString("message").ifBlank {
                        if (digitalEnabled) "Order server & live payment gateway ready."
                        else "Order server connected (Pay on Delivery ready; digital gateway secrets not configured)."
                    }
                    return@withContext PaymentGatewayHealth(
                        backendReachable = true,
                        edgeFunctionDeployed = true,
                        digitalPaymentsEnabled = digitalEnabled,
                        codEnabled = codEnabled,
                        supportedProviders = providers,
                        statusMessage = msg
                    )
                }

                val msg = if (resp.code == 404) {
                    "Checkout service (process-checkout-payment) is not deployed yet. Purchases are paused."
                } else {
                    "Checkout service returned HTTP ${resp.code}. Purchases are paused."
                }
                return@withContext PaymentGatewayHealth(
                    backendReachable = false,
                    edgeFunctionDeployed = false,
                    digitalPaymentsEnabled = false,
                    codEnabled = false,
                    supportedProviders = emptyList(),
                    statusMessage = msg
                )
            }
        } catch (e: Exception) {
            SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "checking checkout payment gateway", e)
            return@withContext PaymentGatewayHealth(
                backendReachable = false,
                edgeFunctionDeployed = false,
                digitalPaymentsEnabled = false,
                codEnabled = false,
                supportedProviders = emptyList(),
                statusMessage = "Checkout service (process-checkout-payment) is unreachable. Purchases are paused until connection is restored."
            )
        }
    }

    suspend fun processCheckoutPayment(
        productId: String,
        quantity: Int,
        deliveryMethod: String,
        deliveryAddress: String,
        paymentMethod: String,
        paymentProviderId: String,
        payerPhone: String,
        paymentReference: String,
        notes: String,
        clientOrderId: String
    ): PaymentVerificationResult = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured() || !SupabaseConfig.isNetworkAvailable()) {
            return@withContext PaymentVerificationResult(
                verified = false,
                errorCode = "NETWORK_ERROR",
                errorMessage = "No internet connection. Checkout is blocked until you are online."
            )
        }

        if (SupabaseConfig.accessToken.isNullOrBlank() && !SupabaseConfig.refreshToken.isNullOrBlank()) {
            refreshAuthSessionIfNeeded()
        }

        var userToken = SupabaseConfig.accessToken?.takeIf { it.isNotBlank() && it != SupabaseConfig.key }
        if (userToken == null) {
            return@withContext PaymentVerificationResult(
                verified = false,
                errorCode = "AUTH_REQUIRED",
                errorMessage = "Your sign-in session is missing or expired. Sign out and sign back in to verify checkout."
            )
        }

        val url = "${SupabaseConfig.url.trimEnd('/')}/functions/v1/process-checkout-payment"
        val payloadStr = JSONObject().apply {
            put("productId", productId)
            put("quantity", quantity)
            put("deliveryMethod", deliveryMethod)
            put("deliveryAddress", deliveryAddress)
            put("paymentMethod", paymentMethod)
            put("paymentProviderId", paymentProviderId)
            put("payerPhone", payerPhone)
            put("paymentReference", paymentReference)
            put("notes", notes)
            put("clientOrderId", clientOrderId)
        }.toString()

        fun buildPostRequest(bearer: String): Request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Authorization", "Bearer $bearer")
            .addHeader("Content-Type", "application/json")
            .post(payloadStr.toRequestBody(jsonMediaType))
            .build()

        return@withContext try {
            var response = client.newCall(buildPostRequest(userToken)).execute()
            if (response.code == 401 && refreshAuthSessionIfNeeded()) {
                val refreshed = SupabaseConfig.accessToken?.takeIf { it.isNotBlank() && it != SupabaseConfig.key }
                if (refreshed != null) {
                    response.close()
                    userToken = refreshed
                    response = client.newCall(buildPostRequest(refreshed)).execute()
                }
            }

            response.use { resp ->
                SupabaseConfig.recordSupabaseSuccess()
                val respBody = resp.body?.string().orEmpty()
                val json = try {
                    if (respBody.isNotBlank()) JSONObject(respBody) else JSONObject()
                } catch (_: Exception) {
                    JSONObject()
                }

                if (resp.isSuccessful && json.optBoolean("verified", false)) {
                    val remainingStock = if (json.has("remainingStock") && !json.isNull("remainingStock")) {
                        json.optInt("remainingStock")
                    } else null
                    val serverPrice = if (json.has("productPrice") && !json.isNull("productPrice")) {
                        json.optDouble("productPrice")
                    } else null
                    val serverCurrency = json.optString("currency", "").takeIf { it.isNotBlank() && !it.equals("null", true) }

                    PaymentVerificationResult(
                        verified = true,
                        orderId = json.optString("orderId", clientOrderId),
                        transactionRef = json.optString("transactionRef", ""),
                        paymentStatus = json.optString("paymentStatus", "PENDING_COD"),
                        remainingStock = remainingStock,
                        serverPrice = serverPrice,
                        serverCurrency = serverCurrency
                    )
                } else {
                    val code = json.optString("code", "").ifBlank {
                        when (resp.code) {
                            404 -> "EDGE_FUNCTION_NOT_DEPLOYED"
                            401, 403 -> "AUTH_REQUIRED"
                            503 -> "PAYMENT_GATEWAY_NOT_CONFIGURED"
                            else -> "PAYMENT_FAILED"
                        }
                    }
                    val serverError = json.optString("error", json.optString("message", ""))
                    val fallbackMsg = when (code) {
                        "EDGE_FUNCTION_NOT_DEPLOYED" -> "Checkout verification service (process-checkout-payment) is not deployed yet."
                        "PAYMENT_GATEWAY_NOT_CONFIGURED" -> "Digital payment gateway is not configured on the payment server."
                        "AUTH_REQUIRED", "INVALID_SESSION" -> "Your session expired. Sign out and sign back in to verify checkout."
                        else -> "Checkout could not be verified (HTTP ${resp.code})."
                    }
                    PaymentVerificationResult(
                        verified = false,
                        errorCode = code,
                        errorMessage = serverError.ifBlank { fallbackMsg },
                        isGatewayMissing = code == "EDGE_FUNCTION_NOT_DEPLOYED" || code == "PAYMENT_GATEWAY_NOT_CONFIGURED"
                    )
                }
            }
        } catch (e: Exception) {
            SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "processing checkout payment", e)
            PaymentVerificationResult(
                verified = false,
                errorCode = "NETWORK_ERROR",
                errorMessage = "Payment server unreachable (${e.message ?: "network error"}). Order was not placed."
            )
        }
    }

    suspend fun syncOrderToSupabase(order: OrderEntity): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext false

        val isoCreatedAt = formatIsoUtcTimestamp(order.createdAt)

        fun buildSnakePayload(): JSONObject = JSONObject().apply {
            put("order_id", order.orderId)
            put("buyer_id", order.buyerId)
            put("buyer_name", order.buyerName)
            put("buyer_phone", order.buyerPhone)
            put("seller_id", order.sellerId)
            put("seller_name", order.sellerName)
            put("product_id", order.productId)
            put("product_title", order.productTitle)
            put("product_price", order.productPrice)
            put("price", order.productPrice)
            put("currency", "BIF")
            put("quantity", order.quantity)
            put("total_price", order.productPrice * order.quantity)
            put("status", order.status)
            put("delivery_address", order.deliveryAddress)
            put("payment_method", order.paymentMethod)
            put("notes", order.notes)
            put("timestamp", order.createdAt)
            put("created_at", isoCreatedAt)
            order.rating?.let { put("rating", it) }
            order.reviewComment?.let { put("review_comment", it) }
            order.sellerResponse?.let { put("seller_response", it) }
        }.also { obj -> missingOrderColumns.forEach { obj.remove(it) } }

        fun buildCamelPayload(): JSONObject = JSONObject().apply {
            put("orderId", order.orderId)
            put("buyerId", order.buyerId)
            put("buyerName", order.buyerName)
            put("buyerPhone", order.buyerPhone)
            put("sellerId", order.sellerId)
            put("sellerName", order.sellerName)
            put("productId", order.productId)
            put("productTitle", order.productTitle)
            put("price", order.productPrice)
            put("productPrice", order.productPrice)
            put("currency", "BIF")
            put("quantity", order.quantity)
            put("status", order.status)
            put("deliveryAddress", order.deliveryAddress)
            put("paymentMethod", order.paymentMethod)
            put("notes", order.notes)
            put("timestamp", order.createdAt)
            put("createdAt", order.createdAt)
            order.rating?.let { put("rating", it) }
            order.reviewComment?.let { put("reviewComment", it) }
            order.sellerResponse?.let { put("sellerResponse", it) }
        }.also { obj -> missingOrderColumns.forEach { obj.remove(it) } }

        val baseUrl = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/orders"

        fun executeCall(
            urlStr: String,
            payloadBuilder: () -> JSONObject,
            method: String = "POST",
            addMergeHeader: Boolean = true
        ): Boolean {
            if (!SupabaseConfig.canAttemptSupabaseCall()) return false
            for (attempt in 0 until 12) {
                val bodyStr = payloadBuilder().toString()
                val reqBuilder = Request.Builder()
                    .url(urlStr)
                    .addHeader("apikey", SupabaseConfig.key)
                    .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                    .addHeader("Content-Type", "application/json")

                if (addMergeHeader) {
                    reqBuilder.addHeader("Prefer", "resolution=merge-duplicates")
                }

                val body = bodyStr.toRequestBody(jsonMediaType)
                val request = if (method == "PATCH") reqBuilder.patch(body).build() else reqBuilder.post(body).build()

                try {
                    client.newCall(request).execute().use { response ->
                        SupabaseConfig.recordSupabaseSuccess()
                        val respCode = response.code
                        val respBody = response.body?.string() ?: ""
                        Log.d("SupabaseService", "syncOrderToSupabase [$method $urlStr] [$respCode]: $respBody")
                        if (response.isSuccessful || respCode in 200..299) return true
                        if (respCode == 400) {
                            val missingCol = extractMissingColumnName(respBody)
                            if (!missingCol.isNullOrBlank() && missingOrderColumns.add(missingCol)) {
                                continue
                            }
                        }
                        return false
                    }
                } catch (e: Exception) {
                    SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "syncing order to Supabase ($method $urlStr)", e)
                    return false
                }
            }
            return false
        }

        val encodedOrderId = java.net.URLEncoder.encode(order.orderId, "UTF-8")

        if (executeCall("$baseUrl?on_conflict=orderId", ::buildCamelPayload, "POST", addMergeHeader = true)) return@withContext true
        if (executeCall("$baseUrl?on_conflict=order_id", ::buildSnakePayload, "POST", addMergeHeader = true)) return@withContext true
        if (executeCall(baseUrl, ::buildCamelPayload, "POST", addMergeHeader = false)) return@withContext true
        if (executeCall(baseUrl, ::buildSnakePayload, "POST", addMergeHeader = false)) return@withContext true
        if (executeCall("$baseUrl?orderId=eq.$encodedOrderId", ::buildCamelPayload, "PATCH", addMergeHeader = false)) return@withContext true
        return@withContext executeCall("$baseUrl?order_id=eq.$encodedOrderId", ::buildSnakePayload, "PATCH", addMergeHeader = false)
    }

    suspend fun syncProductToSupabase(product: ProductEntity): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext false

        val updateDto = ProductUpdateDto.fromEntity(product)
        fun snakeJson(): String {
            val obj = updateDto.toSnakeCaseJsonObject()
            missingProductColumns.forEach { obj.remove(it) }
            return obj.toString()
        }
        fun camelJson(): String {
            val obj = updateDto.toCamelCaseJsonObject()
            missingProductColumns.forEach { obj.remove(it) }
            return obj.toString()
        }

        val baseUrl = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/products"

        suspend fun executeCall(urlStr: String, bodyProvider: () -> String, method: String = "POST", addPrefer: Boolean = true): Boolean {
            if (!SupabaseConfig.canAttemptSupabaseCall()) return false
            fun buildReq(token: String, bodyStr: String): Request {
                val reqBuilder = Request.Builder()
                    .url(urlStr)
                    .addHeader("apikey", SupabaseConfig.key)
                    .addHeader("Authorization", "Bearer $token")
                    .addHeader("Content-Type", "application/json")
                if (addPrefer) {
                    reqBuilder.addHeader("Prefer", "resolution=merge-duplicates")
                }
                return if (method == "PATCH") {
                    reqBuilder.patch(bodyStr.toRequestBody(jsonMediaType)).build()
                } else {
                    reqBuilder.post(bodyStr.toRequestBody(jsonMediaType)).build()
                }
            }

            for (attempt in 0 until 12) {
                try {
                    val bodyStr = bodyProvider()
                    val (respCode, respBody, isSuccessful) = executeWithAuthRetry(allowAnonFallback = true) { tokenToUse ->
                        buildReq(tokenToUse, bodyStr)
                    }.use { response ->
                        SupabaseConfig.recordSupabaseSuccess()
                        val code = response.code
                        val body = response.body?.string().orEmpty()
                        Triple(code, body, response.isSuccessful || code in 200..299)
                    }
                    Log.d("SupabaseService", "syncProductToSupabase [$method $urlStr] [$respCode]: $respBody")

                    if (isSuccessful) return true
                    if (respCode == 400) {
                        val missingCol = extractMissingColumnName(respBody)
                        if (!missingCol.isNullOrBlank() && missingProductColumns.add(missingCol)) {
                            continue
                        }
                    }
                    return false
                } catch (e: Exception) {
                    SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "syncing product to Supabase", e)
                    return false
                }
            }
            return false
        }

        val encId = java.net.URLEncoder.encode(product.productId, "UTF-8")
        if (executeCall("$baseUrl?on_conflict=product_id", ::snakeJson)) return@withContext true
        if (executeCall("$baseUrl?on_conflict=product_id", ::camelJson)) return@withContext true
        if (executeCall("$baseUrl?on_conflict=id", ::snakeJson)) return@withContext true
        if (executeCall(baseUrl, ::snakeJson, addPrefer = false)) return@withContext true
        if (executeCall(baseUrl, ::camelJson, addPrefer = false)) return@withContext true
        if (executeCall("$baseUrl?product_id=eq.$encId", ::snakeJson, method = "PATCH", addPrefer = false)) return@withContext true
        if (executeCall("$baseUrl?id=eq.$encId", ::snakeJson, method = "PATCH", addPrefer = false)) return@withContext true
        return@withContext executeCall("$baseUrl?productId=eq.$encId", ::camelJson, method = "PATCH", addPrefer = false)
    }

    private fun parseProductJsonObject(obj: JSONObject, fallbackIndex: Int = 0): ProductEntity {
        val rawId = obj.optString("id", obj.optString("product_id", obj.optString("productId", "")))
        val pId = if (rawId.isNotBlank()) rawId else "prod_${System.currentTimeMillis()}_$fallbackIndex"
        val imgArr = obj.optJSONArray("image_urls") ?: obj.optJSONArray("images")
        val imgs = if (imgArr != null) {
            (0 until imgArr.length()).mapNotNull { idx ->
                imgArr.optString(idx, "").trim().takeIf { it.isNotBlank() }
            }
        } else {
            val imgStr = obj.optString("image_url", obj.optString("imageUrl", obj.optString("image_urls", obj.optString("images", obj.optString("photo_url", ""))))).trim()
            if (imgStr.startsWith("[") && imgStr.endsWith("]")) {
                try {
                    val parsed = org.json.JSONArray(imgStr)
                    (0 until parsed.length()).mapNotNull { idx ->
                        parsed.optString(idx, "").trim().takeIf { it.isNotBlank() }
                    }
                } catch (e: Exception) {
                    emptyList()
                }
            } else if (imgStr.isNotBlank()) {
                imgStr.split(",").map { it.trim() }.filter { it.isNotBlank() }
            } else {
                emptyList()
            }
        }

        val titleStr = obj.optString("title", obj.optString("name", obj.optString("product_name", "Marketplace Item")))
        val descStr = obj.optString("description", obj.optString("desc", ""))
        val priceVal = obj.optDouble("price", obj.optDouble("amount", obj.optDouble("cost", 0.0)))

        return ProductEntity(
            productId = pId,
            sellerId = obj.optString("seller_id", obj.optString("sellerId", obj.optString("seller", "usr_seller_1"))),
            sellerName = obj.optString("seller_name", obj.optString("sellerName", obj.optString("seller", "Verified Seller"))),
            sellerPhone = obj.optString("seller_phone", obj.optString("sellerPhone", "+257 79 000 000")),
            title = titleStr,
            description = descStr,
            price = priceVal,
            currency = obj.optString("currency", "BIF"),
            category = obj.optString("category", obj.optString("type", "General")),
            imageUrls = imgs,
            location = obj.optString("location", obj.optString("city", "Bujumbura")),
            rating = obj.optDouble("rating", 4.8).toFloat(),
            reviewCount = obj.optInt("review_count", obj.optInt("reviewCount", 0)),
            createdAt = obj.optLong("created_at", obj.optLong("createdAt", System.currentTimeMillis())),
            isAvailable = obj.optBoolean("is_available", obj.optBoolean("isAvailable", obj.optBoolean("available", true))),
            isFavorite = obj.optBoolean("is_favorite", obj.optBoolean("isFavorite", false)),
            isVerifiedSeller = obj.optBoolean("is_verified_seller", obj.optBoolean("isVerifiedSeller", true)),
            condition = obj.optString("condition", "Brand New"),
            stockCount = obj.optInt("stock_count", obj.optInt("stockCount", obj.optInt("stock", 1)))
        )
    }

    suspend fun fetchProductByIdFromSupabase(productId: String): ProductEntity? = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall(forceRetry = true)) return@withContext null
        val encodedId = java.net.URLEncoder.encode(productId, "UTF-8")
        val base = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/products"
        val candidateUrls = listOf(
            "$base?productId=eq.$encodedId&select=*&limit=1",
            "$base?product_id=eq.$encodedId&select=*&limit=1",
            "$base?id=eq.$encodedId&select=*&limit=1"
        )
        for (url in candidateUrls) {
            val request = Request.Builder()
                .url(url)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .get()
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    SupabaseConfig.recordSupabaseSuccess()
                    if (!response.isSuccessful) return@use
                    val bodyStr = response.body?.string().orEmpty()
                    val jsonArray = org.json.JSONArray(bodyStr)
                    if (jsonArray.length() > 0) {
                        return@withContext parseProductJsonObject(jsonArray.getJSONObject(0))
                    }
                }
            } catch (e: Exception) {
                SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "fetching product by id", e)
                return@withContext null
            }
        }
        null
    }

    suspend fun fetchProductsFromSupabase(): List<ProductEntity> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext emptyList()
        val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/products?select=*"

        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
            .get()
            .build()

        try {
            client.newCall(request).execute().use { response ->
                SupabaseConfig.recordSupabaseSuccess()
                if (!response.isSuccessful) return@use emptyList()
                val bodyStr = response.body?.string() ?: return@use emptyList()
                val jsonArray = org.json.JSONArray(bodyStr)
                val list = mutableListOf<ProductEntity>()
                for (i in 0 until jsonArray.length()) {
                    list.add(parseProductJsonObject(jsonArray.getJSONObject(i), i))
                }
                list
            }
        } catch (e: Exception) {
            SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "fetching products from Supabase", e)
            emptyList()
        }
    }

    suspend fun syncProductReviewToSupabase(review: ProductReviewEntity): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext false

        val snakeJson = JSONObject().apply {
            put("id", review.reviewId)
            put("review_id", review.reviewId)
            put("product_id", review.productId)
            put("user_id", review.userId)
            put("user_name", review.userName)
            put("user_avatar_url", review.userAvatarUrl)
            put("rating", review.rating)
            put("comment", review.comment)
            put("created_at", review.createdAt)
            put("createdAt", review.createdAt)
        }

        val camelJson = JSONObject().apply {
            put("reviewId", review.reviewId)
            put("id", review.reviewId)
            put("productId", review.productId)
            put("userId", review.userId)
            put("userName", review.userName)
            put("userAvatarUrl", review.userAvatarUrl)
            put("rating", review.rating)
            put("comment", review.comment)
            put("createdAt", review.createdAt)
        }

        val baseUrl = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/product_reviews"

        fun executePostCall(urlStr: String, bodyStr: String, preferHeader: String = "resolution=merge-duplicates,return=minimal"): Boolean {
            if (!SupabaseConfig.canAttemptSupabaseCall()) return false
            val reqBuilder = Request.Builder()
                .url(urlStr)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", preferHeader)

            val request = reqBuilder.post(bodyStr.toRequestBody(jsonMediaType)).build()

            return try {
                client.newCall(request).execute().use { response ->
                    SupabaseConfig.recordSupabaseSuccess()
                    val respCode = response.code
                    val respBody = response.body?.string() ?: ""
                    Log.d("SupabaseService", "syncProductReviewToSupabase POST [$respCode]: $respBody")
                    response.isSuccessful || respCode in 200..299
                }
            } catch (e: Exception) {
                SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "posting product review to Supabase", e)
                false
            }
        }

        fun executePatchCall(urlStr: String, bodyStr: String): Boolean {
            if (!SupabaseConfig.canAttemptSupabaseCall()) return false
            val reqBuilder = Request.Builder()
                .url(urlStr)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "return=representation")

            val request = reqBuilder.patch(bodyStr.toRequestBody(jsonMediaType)).build()

            return try {
                client.newCall(request).execute().use { response ->
                    SupabaseConfig.recordSupabaseSuccess()
                    val respCode = response.code
                    val respBody = response.body?.string() ?: ""
                    Log.d("SupabaseService", "syncProductReviewToSupabase PATCH [$respCode]: $respBody")
                    (response.isSuccessful || respCode in 200..299) && respBody != "[]" && respBody.isNotBlank()
                }
            } catch (e: Exception) {
                SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "patching product review in Supabase", e)
                false
            }
        }

        if (executePostCall("$baseUrl?on_conflict=review_id", snakeJson.toString())) return@withContext true
        if (executePostCall("$baseUrl?on_conflict=id", snakeJson.toString())) return@withContext true
        if (executePostCall("$baseUrl?on_conflict=reviewId", camelJson.toString())) return@withContext true

        if (executePostCall(baseUrl, snakeJson.toString())) return@withContext true
        if (executePostCall(baseUrl, camelJson.toString())) return@withContext true

        if (executePatchCall("$baseUrl?review_id=eq.${review.reviewId}", snakeJson.toString())) return@withContext true
        if (executePatchCall("$baseUrl?id=eq.${review.reviewId}", snakeJson.toString())) return@withContext true
        if (executePatchCall("$baseUrl?reviewId=eq.${review.reviewId}", camelJson.toString())) return@withContext true

        return@withContext false
    }

    suspend fun fetchProductReviewsFromSupabase(productId: String? = null): List<ProductReviewEntity> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext emptyList()
        val tables = listOf("product_reviews", "reviews", "product_review")
        for (table in tables) {
            if (!SupabaseConfig.canAttemptSupabaseCall()) break
            val base = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/$table?select=*"
            val urls = if (productId != null) {
                listOf("$base&product_id=eq.$productId", "$base&productId=eq.$productId", base)
            } else {
                listOf(base)
            }

            for (url in urls) {
                if (!SupabaseConfig.canAttemptSupabaseCall()) break
                val request = Request.Builder()
                    .url(url)
                    .addHeader("apikey", SupabaseConfig.key)
                    .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                    .get()
                    .build()

                try {
                    val res = client.newCall(request).execute().use { response ->
                        SupabaseConfig.recordSupabaseSuccess()
                        if (!response.isSuccessful) return@use null
                        val bodyStr = response.body?.string() ?: return@use null
                        val jsonArray = org.json.JSONArray(bodyStr)
                        val list = mutableListOf<ProductReviewEntity>()
                        for (i in 0 until jsonArray.length()) {
                            val obj = jsonArray.getJSONObject(i)
                            val rId = obj.optString("review_id", obj.optString("reviewId", obj.optString("id", "rev_${System.currentTimeMillis()}_$i")))
                            val pId = obj.optString("product_id", obj.optString("productId", ""))
                            val uId = obj.optString("user_id", obj.optString("userId", "usr_buyer"))
                            val uName = obj.optString("user_name", obj.optString("userName", "Verified Buyer"))
                            val avatar = obj.optString("user_avatar_url", obj.optString("userAvatarUrl", ""))
                            val rating = obj.optInt("rating", 5)
                            val comment = obj.optString("comment", obj.optString("review_comment", ""))
                            val createdAt = obj.optLong("created_at", obj.optLong("createdAt", System.currentTimeMillis()))

                            list.add(
                                ProductReviewEntity(
                                    reviewId = rId,
                                    productId = pId,
                                    userId = uId,
                                    userName = uName,
                                    userAvatarUrl = avatar,
                                    rating = rating,
                                    comment = comment,
                                    createdAt = createdAt
                                )
                            )
                        }
                        list
                    }
                    if (res != null) return@withContext res
                } catch (e: Exception) {
                    SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "fetching product reviews from Supabase ($table)", e)
                    if (SupabaseConfig.isNetworkException(e)) return@withContext emptyList()
                }
            }
        }
        return@withContext emptyList()
    }

    suspend fun updateOrderStatusToSupabase(orderId: String, status: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext false

        val statusBody = JSONObject().apply {
            put("status", status)
        }.toString()

        val encodedOrderId = java.net.URLEncoder.encode(orderId, "UTF-8")
        val baseUrl = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/orders"

        fun executePatch(urlStr: String): Boolean {
            if (!SupabaseConfig.canAttemptSupabaseCall()) return false
            val request = Request.Builder()
                .url(urlStr)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .addHeader("Content-Type", "application/json")
                .patch(statusBody.toRequestBody(jsonMediaType))
                .build()

            return try {
                client.newCall(request).execute().use { response ->
                    SupabaseConfig.recordSupabaseSuccess()
                    val respCode = response.code
                    Log.d("SupabaseService", "updateOrderStatusToSupabase [$respCode]")
                    response.isSuccessful || respCode in 200..299
                }
            } catch (e: Exception) {
                SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "updating order status in Supabase", e)
                false
            }
        }

        if (executePatch("$baseUrl?orderId=eq.$encodedOrderId")) return@withContext true
        if (executePatch("$baseUrl?order_id=eq.$encodedOrderId")) return@withContext true
        return@withContext executePatch("$baseUrl?id=eq.$encodedOrderId")
    }

    suspend fun syncNegotiationToSupabase(negotiation: com.example.data.local.entity.NegotiationEntity): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext false

        val snakeJson = JSONObject().apply {
            put("id", negotiation.negotiationId)
            put("negotiation_id", negotiation.negotiationId)
            put("product_id", negotiation.productId)
            put("product_title", negotiation.productTitle)
            put("product_price", negotiation.productPrice)
            put("buyer_id", negotiation.buyerId)
            put("buyer_name", negotiation.buyerName)
            put("seller_id", negotiation.sellerId)
            put("seller_name", negotiation.sellerName)
            put("bid_price", negotiation.bidPrice)
            put("status", negotiation.status)
            put("created_at", negotiation.createdAt)
        }

        val camelJson = JSONObject().apply {
            put("id", negotiation.negotiationId)
            put("negotiationId", negotiation.negotiationId)
            put("productId", negotiation.productId)
            put("productTitle", negotiation.productTitle)
            put("productPrice", negotiation.productPrice)
            put("buyerId", negotiation.buyerId)
            put("buyerName", negotiation.buyerName)
            put("sellerId", negotiation.sellerId)
            put("sellerName", negotiation.sellerName)
            put("bidPrice", negotiation.bidPrice)
            put("status", negotiation.status)
            put("createdAt", negotiation.createdAt)
        }

        val baseUrl = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/negotiations"

        fun executeCall(urlStr: String, bodyStr: String, method: String = "POST", addPrefer: Boolean = true): Boolean {
            if (!SupabaseConfig.canAttemptSupabaseCall()) return false
            val reqBuilder = Request.Builder()
                .url(urlStr)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .addHeader("Content-Type", "application/json")
            if (addPrefer) {
                reqBuilder.addHeader("Prefer", "resolution=merge-duplicates")
            }
            val request = if (method == "PATCH") {
                reqBuilder.patch(bodyStr.toRequestBody(jsonMediaType)).build()
            } else {
                reqBuilder.post(bodyStr.toRequestBody(jsonMediaType)).build()
            }

            return try {
                client.newCall(request).execute().use { response ->
                    SupabaseConfig.recordSupabaseSuccess()
                    val respCode = response.code
                    val respBody = response.body?.string() ?: ""
                    Log.d("SupabaseService", "syncNegotiationToSupabase [$method $urlStr] [$respCode]: $respBody")
                    response.isSuccessful || respCode in 200..299
                }
            } catch (e: Exception) {
                SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "syncing negotiation to Supabase", e)
                false
            }
        }

        if (executeCall("$baseUrl?on_conflict=negotiation_id", snakeJson.toString())) return@withContext true
        if (executeCall("$baseUrl?on_conflict=negotiationId", camelJson.toString())) return@withContext true
        if (executeCall("$baseUrl?on_conflict=id", snakeJson.toString())) return@withContext true
        if (executeCall("$baseUrl?on_conflict=id", camelJson.toString())) return@withContext true
        if (executeCall(baseUrl, snakeJson.toString(), addPrefer = false)) return@withContext true
        if (executeCall(baseUrl, camelJson.toString(), addPrefer = false)) return@withContext true
        if (executeCall("$baseUrl?negotiation_id=eq.${negotiation.negotiationId}", snakeJson.toString(), method = "PATCH", addPrefer = false)) return@withContext true
        if (executeCall("$baseUrl?negotiationId=eq.${negotiation.negotiationId}", camelJson.toString(), method = "PATCH", addPrefer = false)) return@withContext true
        return@withContext executeCall("$baseUrl?id=eq.${negotiation.negotiationId}", snakeJson.toString(), method = "PATCH", addPrefer = false)
    }

    private fun parseOrderCreatedAt(obj: JSONObject): Long {
        val camelTs = obj.optLong("createdAt", 0L)
        if (camelTs > 0L) return camelTs
        val numTs = obj.optLong("timestamp", 0L)
        if (numTs > 0L) return numTs
        val createdSnakeNum = obj.optLong("created_at", 0L)
        if (createdSnakeNum > 0L) return createdSnakeNum
        val isoStr = obj.optString("created_at", "")
        if (isoStr.isNotBlank()) {
            try {
                return java.time.Instant.parse(isoStr).toEpochMilli()
            } catch (_: Exception) {
            }
        }
        return System.currentTimeMillis()
    }

    private fun parseOrderFromJson(obj: JSONObject): OrderEntity {
        val rawReviewComment = when {
            !obj.isNull("reviewComment") -> obj.optString("reviewComment", "").ifBlank { null }
            !obj.isNull("review_comment") -> obj.optString("review_comment", "").ifBlank { null }
            else -> null
        }
        val rawSellerResponse = when {
            !obj.isNull("sellerResponse") -> obj.optString("sellerResponse", "").ifBlank { null }
            !obj.isNull("seller_response") -> obj.optString("seller_response", "").ifBlank { null }
            else -> null
        }
        return OrderEntity(
            orderId = obj.optString("orderId", obj.optString("order_id", obj.optString("id", ""))),
            productId = obj.optString("productId", obj.optString("product_id", "")),
            productTitle = obj.optString("productTitle", obj.optString("product_title", obj.optString("title", ""))),
            productPrice = obj.optDouble("productPrice", obj.optDouble("product_price", obj.optDouble("price", 0.0))),
            buyerId = obj.optString("buyerId", obj.optString("buyer_id", "")),
            buyerName = obj.optString("buyerName", obj.optString("buyer_name", "")).ifBlank { "Customer" },
            buyerPhone = obj.optString("buyerPhone", obj.optString("buyer_phone", "")),
            sellerId = obj.optString("sellerId", obj.optString("seller_id", "")),
            sellerName = obj.optString("sellerName", obj.optString("seller_name", "")),
            quantity = obj.optInt("quantity", 1).coerceAtLeast(1),
            deliveryAddress = obj.optString("deliveryAddress", obj.optString("delivery_address", "")),
            paymentMethod = obj.optString("paymentMethod", obj.optString("payment_method", "Pay on Delivery (COD)")),
            notes = obj.optString("notes", ""),
            status = obj.optString("status", "PENDING"),
            createdAt = parseOrderCreatedAt(obj),
            rating = if (obj.isNull("rating")) null else obj.optInt("rating"),
            reviewComment = rawReviewComment,
            sellerResponse = rawSellerResponse
        )
    }

    private fun fetchOrdersByQuery(queryUrl: String, logLabel: String): List<OrderEntity>? {
        val request = Request.Builder()
            .url(queryUrl)
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
            .get()
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                SupabaseConfig.recordSupabaseSuccess()
                if (!response.isSuccessful) return@use null
                val bodyStr = response.body?.string() ?: return@use emptyList()
                val jsonArray = org.json.JSONArray(bodyStr)
                val list = mutableListOf<OrderEntity>()
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    val parsed = parseOrderFromJson(obj)
                    if (parsed.orderId.isNotBlank()) list.add(parsed)
                }
                list
            }
        } catch (e: Exception) {
            SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", logLabel, e)
            null
        }
    }

    suspend fun fetchOrdersByBuyerFromSupabase(buyerId: String): List<OrderEntity> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext emptyList()
        val encodedBuyerId = java.net.URLEncoder.encode(buyerId, "UTF-8")
        val baseUrl = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/orders"
        val snakeResult = fetchOrdersByQuery("$baseUrl?buyer_id=eq.$encodedBuyerId&select=*", "fetching buyer orders (snake)")
        if (snakeResult != null) return@withContext snakeResult
        return@withContext fetchOrdersByQuery("$baseUrl?buyerId=eq.$encodedBuyerId&select=*", "fetching buyer orders (camel)") ?: emptyList()
    }

    suspend fun fetchOrdersFromSupabase(sellerId: String): List<OrderEntity> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext emptyList()
        val encodedSellerId = java.net.URLEncoder.encode(sellerId, "UTF-8")
        val baseUrl = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/orders"
        val snakeResult = fetchOrdersByQuery("$baseUrl?seller_id=eq.$encodedSellerId&select=*", "fetching seller orders (snake)")
        if (snakeResult != null) return@withContext snakeResult
        return@withContext fetchOrdersByQuery("$baseUrl?sellerId=eq.$encodedSellerId&select=*", "fetching seller orders (camel)") ?: emptyList()
    }

    suspend fun fetchNegotiationsFromSupabase(): List<com.example.data.local.entity.NegotiationEntity> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext emptyList()
        val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/negotiations?select=*"

        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
            .get()
            .build()

        return@withContext try {
            client.newCall(request).execute().use { response ->
                SupabaseConfig.recordSupabaseSuccess()
                if (!response.isSuccessful) return@use emptyList()
                val bodyStr = response.body?.string() ?: return@use emptyList()
                val jsonArray = org.json.JSONArray(bodyStr)
                val list = mutableListOf<com.example.data.local.entity.NegotiationEntity>()
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    list.add(
                        com.example.data.local.entity.NegotiationEntity(
                            negotiationId = obj.optString("negotiationId", obj.optString("negotiation_id", obj.optString("id", ""))),
                            productId = obj.optString("productId", obj.optString("product_id", "")),
                            productTitle = obj.optString("productTitle", obj.optString("product_title", "")),
                            productPrice = obj.optDouble("productPrice", obj.optDouble("product_price", 0.0)),
                            buyerId = obj.optString("buyerId", obj.optString("buyer_id", "")),
                            buyerName = obj.optString("buyerName", obj.optString("buyer_name", "")),
                            sellerId = obj.optString("sellerId", obj.optString("seller_id", "")),
                            sellerName = obj.optString("sellerName", obj.optString("seller_name", "")),
                            bidPrice = obj.optDouble("bidPrice", obj.optDouble("bid_price", 0.0)),
                            status = obj.optString("status", "PENDING"),
                            createdAt = obj.optLong("createdAt", obj.optLong("created_at", System.currentTimeMillis()))
                        )
                    )
                }
                list
            }
        } catch (e: Exception) {
            SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "fetching negotiations", e)
            emptyList()
        }
    }

    suspend fun fetchAllOrdersFromSupabase(): List<OrderEntity> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext emptyList()
        val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/orders?select=*"
        return@withContext fetchOrdersByQuery(url, "fetching all orders") ?: emptyList()
    }

    suspend fun addWishlistItemToSupabase(userId: String, productId: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext false
        val snakeCaseJson = JSONObject().apply {
            put("user_id", userId)
            put("product_id", productId)
            put("added_at", System.currentTimeMillis())
        }
        val camelCaseJson = JSONObject().apply {
            put("userId", userId)
            put("productId", productId)
            put("product_id", productId)
            put("addedAt", System.currentTimeMillis())
        }

        val baseUrl = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/user_wishlist"

        fun executeCall(urlStr: String, bodyStr: String): Boolean {
            if (!SupabaseConfig.canAttemptSupabaseCall()) return false
            val request = Request.Builder()
                .url(urlStr)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "resolution=merge-duplicates")
                .post(bodyStr.toRequestBody(jsonMediaType))
                .build()

            return try {
                client.newCall(request).execute().use { response ->
                    SupabaseConfig.recordSupabaseSuccess()
                    response.isSuccessful || response.code in 200..299
                }
            } catch (e: Exception) {
                SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "adding wishlist item to Supabase", e)
                false
            }
        }

        if (executeCall("$baseUrl?on_conflict=user_id,product_id", snakeCaseJson.toString())) return@withContext true
        if (executeCall("$baseUrl?on_conflict=userId,productId", camelCaseJson.toString())) return@withContext true
        if (executeCall(baseUrl, snakeCaseJson.toString())) return@withContext true
        return@withContext executeCall(baseUrl, camelCaseJson.toString())
    }

    suspend fun removeWishlistItemFromSupabase(userId: String, productId: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext false
        val urlCamel = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/user_wishlist?userId=eq.$userId&productId=eq.$productId"

        fun sendDelete(urlStr: String): Boolean {
            if (!SupabaseConfig.canAttemptSupabaseCall()) return false
            val request = Request.Builder()
                .url(urlStr)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .delete()
                .build()
            return try {
                client.newCall(request).execute().use { response ->
                    SupabaseConfig.recordSupabaseSuccess()
                    response.isSuccessful || response.code in 200..299
                }
            } catch (e: Exception) {
                SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "removing wishlist item from Supabase", e)
                false
            }
        }

        return@withContext sendDelete(urlCamel)
    }

    suspend fun fetchWishlistFromSupabase(userId: String): List<String> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext emptyList()
        val tables = listOf("user_wishlist", "wishlist", "wishlists", "user_wishlists")

        fun fetch(urlStr: String, key: String): List<String>? {
            if (!SupabaseConfig.canAttemptSupabaseCall()) return null
            val request = Request.Builder()
                .url(urlStr)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .get()
                .build()

            return try {
                client.newCall(request).execute().use { response ->
                    SupabaseConfig.recordSupabaseSuccess()
                    if (!response.isSuccessful) return@use null
                    val bodyStr = response.body?.string() ?: return@use null
                    val jsonArray = org.json.JSONArray(bodyStr)
                    val list = mutableListOf<String>()
                    for (i in 0 until jsonArray.length()) {
                        val obj = jsonArray.getJSONObject(i)
                        val prodId = obj.optString(key, obj.optString("product_id", obj.optString("productId", "")))
                        if (prodId.isNotBlank()) {
                            list.add(prodId)
                        }
                    }
                    list
                }
            } catch (e: Exception) {
                SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "fetching wishlist", e)
                null
            }
        }

        for (t in tables) {
            if (!SupabaseConfig.canAttemptSupabaseCall()) break
            val urlSnake = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/$t?user_id=eq.$userId&select=*"
            val urlCamel = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/$t?userId=eq.$userId&select=*"

            val resSnake = fetch(urlSnake, "product_id")
            if (resSnake != null) return@withContext resSnake
            if (!SupabaseConfig.canAttemptSupabaseCall()) break
            val resCamel = fetch(urlCamel, "productId")
            if (resCamel != null) return@withContext resCamel
        }
        return@withContext emptyList()
    }

    suspend fun sendStoryToSupabase(story: StoryEntity): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall()) return@withContext false
        val baseUrl = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/stories"

        fun buildStoryPayload(camel: Boolean): JSONObject {
            val obj = JSONObject().apply {
                if (camel) {
                    put("storyId", story.storyId)
                    put("userId", story.userId)
                    put("userName", story.userName)
                    put("userAvatar", story.userAvatar)
                    put("mediaUrl", story.mediaUrl)
                    put("caption", story.caption)
                    put("timestamp", story.timestamp)
                } else {
                    put("story_id", story.storyId)
                    put("user_id", story.userId)
                    put("user_name", story.userName)
                    put("user_avatar", story.userAvatar)
                    put("media_url", story.mediaUrl)
                    put("caption", story.caption)
                    put("timestamp", story.timestamp)
                }
            }
            missingStoryColumns.forEach { obj.remove(it) }
            return obj
        }

        fun trySend(urlStr: String, camel: Boolean): Boolean {
            val payload = buildStoryPayload(camel)
            var attempts = 0
            while (attempts < 5) {
                attempts++
                if (!SupabaseConfig.canAttemptSupabaseCall()) return false
                val tokenToUse = SupabaseConfig.accessToken ?: SupabaseConfig.key
                val request = Request.Builder()
                    .url(urlStr)
                    .addHeader("apikey", SupabaseConfig.key)
                    .addHeader("Authorization", "Bearer $tokenToUse")
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Prefer", "resolution=merge-duplicates")
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()
                try {
                    client.newCall(request).execute().use { response ->
                        SupabaseConfig.recordSupabaseSuccess()
                        val code = response.code
                        val body = response.body?.string() ?: ""
                        Log.d("SupabaseService", "Sync Story [$urlStr] code: $code")
                        if (response.isSuccessful || code in 200..299) return true
                        if (code == 400) {
                            val badCol = extractMissingColumnName(body)
                            if (badCol != null && badCol !in setOf("storyId", "story_id", "userId", "user_id") && payload.has(badCol)) {
                                missingStoryColumns.add(badCol)
                                payload.remove(badCol)
                                continue
                            }
                        }
                        return false
                    }
                } catch (e: Exception) {
                    SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "syncing story to Supabase", e)
                    return false
                }
            }
            return false
        }

        if (trySend("$baseUrl?on_conflict=storyId", camel = true)) return@withContext true
        if (trySend("$baseUrl?on_conflict=story_id", camel = false)) return@withContext true
        if (trySend(baseUrl, camel = true)) return@withContext true
        return@withContext trySend(baseUrl, camel = false)
    }

    suspend fun fetchStoriesFromSupabase(userIds: List<String>): List<StoryEntity> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall() || userIds.isEmpty()) return@withContext emptyList()
        val ids = userIds.joinToString(",") { "\"${it.replace("\"", "")}\"" }
        val now = System.currentTimeMillis()
        val cutoff24h = now - 86_400_000L
        val baseUrl = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/stories"

        fun urlForMode(mode: StoriesQueryMode): String = when (mode) {
            StoriesQueryMode.SNAKE_EXPIRES_AT -> "$baseUrl?user_id=in.($ids)&expires_at=gt.$now&select=*"
            StoriesQueryMode.SNAKE_TIMESTAMP_ONLY -> "$baseUrl?user_id=in.($ids)&timestamp=gt.$cutoff24h&select=*"
            StoriesQueryMode.CAMEL_TIMESTAMP_ONLY -> "$baseUrl?userId=in.($ids)&timestamp=gt.$cutoff24h&select=*"
            StoriesQueryMode.CAMEL_EXPIRES_AT -> "$baseUrl?userId=in.($ids)&expiresAt=gt.$now&select=*"
        }

        fun fetchMode(mode: StoriesQueryMode): List<StoryEntity>? {
            if (!SupabaseConfig.canAttemptSupabaseCall()) return emptyList()
            val request = Request.Builder()
                .url(urlForMode(mode))
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .get()
                .build()

            return try {
                client.newCall(request).execute().use { response ->
                    SupabaseConfig.recordSupabaseSuccess()
                    if (!response.isSuccessful) {
                        val errBody = response.body?.string() ?: ""
                        Log.w("SupabaseService", "fetchStoriesFromSupabase [$mode] code ${response.code}: $errBody")
                        return@use null
                    }
                    val bodyStr = response.body?.string() ?: return@use emptyList()
                    val jsonArray = org.json.JSONArray(bodyStr)
                    val list = mutableListOf<StoryEntity>()
                    for (i in 0 until jsonArray.length()) {
                        val obj = jsonArray.getJSONObject(i)
                        val ts = obj.optLong("timestamp", System.currentTimeMillis())
                        val exp = obj.optLong("expiresAt", obj.optLong("expires_at", ts + 86_400_000L))
                        if (exp <= now) continue
                        list.add(
                            StoryEntity(
                                storyId = obj.optString("storyId", obj.optString("story_id", "")),
                                userId = obj.optString("userId", obj.optString("user_id", "")),
                                userName = obj.optString("userName", obj.optString("user_name", "")),
                                userAvatar = obj.optString("userAvatar", obj.optString("user_avatar", "")),
                                mediaUrl = obj.optString("mediaUrl", obj.optString("media_url", "")),
                                caption = obj.optString("caption", ""),
                                timestamp = ts,
                                expiresAt = exp,
                                viewsCount = obj.optInt("viewsCount", obj.optInt("views_count", 0)),
                                isMyStory = false
                            )
                        )
                    }
                    cachedStoriesQueryMode = mode
                    list
                }
            } catch (e: Exception) {
                SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "fetching stories", e)
                emptyList()
            }
        }

        val allModes = listOf(
            StoriesQueryMode.CAMEL_TIMESTAMP_ONLY,
            StoriesQueryMode.CAMEL_EXPIRES_AT,
            StoriesQueryMode.SNAKE_EXPIRES_AT,
            StoriesQueryMode.SNAKE_TIMESTAMP_ONLY
        )
        val preferred = cachedStoriesQueryMode
        val orderedModes = if (preferred != null) {
            listOf(preferred) + allModes.filter { it != preferred }
        } else {
            allModes
        }

        for (mode in orderedModes) {
            val res = fetchMode(mode)
            if (res != null) return@withContext res
            if (mode == preferred) {
                cachedStoriesQueryMode = null
            }
        }
        emptyList()
    }

    suspend fun syncSellerProfileToSupabase(profile: SellerProfileEntity, forceRetry: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall(forceRetry = forceRetry)) return@withContext false

        fun snakeJson(): String {
            val obj = JSONObject().apply {
                put("seller_id", profile.sellerId)
                put("user_id", profile.userId)
                put("store_name", profile.storeName)
                put("store_category", profile.storeCategory)
                put("store_address", profile.storeAddress)
                put("store_hours", profile.storeHours)
                put("store_phone", profile.storePhone)
                put("store_bio", profile.storeBio)
                put("store_logo_url", profile.storeLogoUrl)
                put("verified", profile.verified)
                put("rating", profile.rating.toDouble())
                put("total_reviews", profile.totalReviews)
                put("total_sales", profile.totalSales)
                put("created_at", formatIsoUtcTimestamp(profile.createdAt))
                put("updated_at", formatIsoUtcTimestamp(profile.updatedAt))
            }
            missingSellerProfileColumns.forEach { obj.remove(it) }
            return obj.toString()
        }

        fun camelJson(): String {
            val obj = JSONObject().apply {
                put("sellerId", profile.sellerId)
                put("userId", profile.userId)
                put("storeName", profile.storeName)
                put("storeCategory", profile.storeCategory)
                put("storeAddress", profile.storeAddress)
                put("storeHours", profile.storeHours)
                put("storePhone", profile.storePhone)
                put("storeBio", profile.storeBio)
                put("storeLogoUrl", profile.storeLogoUrl)
                put("verified", profile.verified)
                put("rating", profile.rating.toDouble())
                put("totalReviews", profile.totalReviews)
                put("totalSales", profile.totalSales)
                put("createdAt", formatIsoUtcTimestamp(profile.createdAt))
                put("updatedAt", formatIsoUtcTimestamp(profile.updatedAt))
            }
            missingSellerProfileColumns.forEach { obj.remove(it) }
            return obj.toString()
        }

        val baseUrl = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/seller_profiles"

        suspend fun executeCall(urlStr: String, bodyProvider: () -> String, method: String = "POST", addPrefer: Boolean = true): Boolean {
            if (!SupabaseConfig.canAttemptSupabaseCall(forceRetry = forceRetry)) return false
            fun buildReq(token: String, bodyStr: String): Request {
                val reqBuilder = Request.Builder()
                    .url(urlStr)
                    .addHeader("apikey", SupabaseConfig.key)
                    .addHeader("Authorization", "Bearer $token")
                    .addHeader("Content-Type", "application/json")
                if (addPrefer) {
                    reqBuilder.addHeader("Prefer", "resolution=merge-duplicates")
                }
                return if (method == "PATCH") {
                    reqBuilder.patch(bodyStr.toRequestBody(jsonMediaType)).build()
                } else {
                    reqBuilder.post(bodyStr.toRequestBody(jsonMediaType)).build()
                }
            }

            for (attempt in 0 until 10) {
                try {
                    val bodyStr = bodyProvider()
                    val (respCode, respBody, isSuccessful) = executeWithAuthRetry(allowAnonFallback = true) { tokenToUse ->
                        buildReq(tokenToUse, bodyStr)
                    }.use { response ->
                        SupabaseConfig.recordSupabaseSuccess()
                        val code = response.code
                        val body = response.body?.string().orEmpty()
                        Triple(code, body, response.isSuccessful || code in 200..299)
                    }
                    Log.d("SupabaseService", "syncSellerProfileToSupabase [$method $urlStr] [$respCode]: $respBody")

                    if (isSuccessful) return true
                    if (respCode == 400) {
                        val missingCol = extractMissingColumnName(respBody)
                        if (!missingCol.isNullOrBlank() && missingSellerProfileColumns.add(missingCol)) {
                            continue
                        }
                    }
                    return false
                } catch (e: Exception) {
                    SupabaseConfig.logErrorOrNetworkWarning("SupabaseService", "syncing seller profile to Supabase", e)
                    return false
                }
            }
            return false
        }

        val encId = java.net.URLEncoder.encode(profile.sellerId, "UTF-8")
        val encUserId = java.net.URLEncoder.encode(profile.userId, "UTF-8")
        if (executeCall("$baseUrl?on_conflict=seller_id", ::snakeJson)) return@withContext true
        if (executeCall("$baseUrl?on_conflict=user_id", ::snakeJson)) return@withContext true
        if (executeCall("$baseUrl?on_conflict=sellerId", ::camelJson)) return@withContext true
        if (executeCall("$baseUrl?on_conflict=userId", ::camelJson)) return@withContext true
        if (executeCall("$baseUrl?on_conflict=id", ::snakeJson)) return@withContext true
        if (executeCall(baseUrl, ::snakeJson, addPrefer = false)) return@withContext true
        if (executeCall(baseUrl, ::camelJson, addPrefer = false)) return@withContext true
        if (executeCall("$baseUrl?seller_id=eq.$encId", ::snakeJson, method = "PATCH", addPrefer = false)) return@withContext true
        if (executeCall("$baseUrl?user_id=eq.$encUserId", ::snakeJson, method = "PATCH", addPrefer = false)) return@withContext true
        if (executeCall("$baseUrl?sellerId=eq.$encId", ::camelJson, method = "PATCH", addPrefer = false)) return@withContext true
        return@withContext executeCall("$baseUrl?userId=eq.$encUserId", ::camelJson, method = "PATCH", addPrefer = false)
    }

    suspend fun deleteSellerProfileFromSupabase(userId: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall() || userId.isBlank()) return@withContext false
        val enc = java.net.URLEncoder.encode(userId, "UTF-8")
        val endpoints = listOf(
            "${SupabaseConfig.url.trimEnd('/')}/rest/v1/seller_profiles?user_id=eq.$enc",
            "${SupabaseConfig.url.trimEnd('/')}/rest/v1/seller_profiles?userId=eq.$enc",
            "${SupabaseConfig.url.trimEnd('/')}/rest/v1/seller_profiles?seller_id=eq.$enc"
        )
        for (url in endpoints) {
            try {
                executeWithAuthRetry(allowAnonFallback = false) { token ->
                    Request.Builder()
                        .url(url)
                        .delete()
                        .addHeader("apikey", SupabaseConfig.key)
                        .addHeader("Authorization", "Bearer $token")
                        .build()
                }.use { resp ->
                    if (resp.isSuccessful) return@withContext true
                }
            } catch (_: Exception) {
            }
        }
        false
    }

    suspend fun fetchSellerProfileFromSupabase(userId: String): SellerProfileEntity? = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall() || userId.isBlank()) return@withContext null
        val enc = java.net.URLEncoder.encode(userId, "UTF-8")
        val endpoints = listOf(
            "${SupabaseConfig.url.trimEnd('/')}/rest/v1/seller_profiles?or=(user_id.eq.$enc,seller_id.eq.$enc)&select=*",
            "${SupabaseConfig.url.trimEnd('/')}/rest/v1/seller_profiles?or=(userId.eq.$enc,sellerId.eq.$enc)&select=*",
            "${SupabaseConfig.url.trimEnd('/')}/rest/v1/seller_profiles?user_id=eq.$enc&select=*",
            "${SupabaseConfig.url.trimEnd('/')}/rest/v1/seller_profiles?userId=eq.$enc&select=*"
        )

        for (url in endpoints) {
            try {
                val resp = executeWithAuthRetry(allowAnonFallback = true) { token ->
                    Request.Builder()
                        .url(url)
                        .addHeader("apikey", SupabaseConfig.key)
                        .addHeader("Authorization", "Bearer $token")
                        .build()
                }
                resp.use { response ->
                    if (response.isSuccessful) {
                        val body = response.body?.string().orEmpty()
                        val array = org.json.JSONArray(body)
                        if (array.length() > 0) {
                            val obj = array.getJSONObject(0)
                            val sellerId = obj.optString("seller_id", obj.optString("sellerId", obj.optString("id", userId)))
                            val uId = obj.optString("user_id", obj.optString("userId", userId))
                            val storeName = obj.optString("store_name", obj.optString("storeName", obj.optString("business_name", obj.optString("businessName", ""))))
                            if (storeName.isNotBlank()) {
                                return@withContext SellerProfileEntity(
                                    sellerId = sellerId,
                                    userId = uId,
                                    storeName = storeName,
                                    storeCategory = obj.optString("store_category", obj.optString("storeCategory", "General Store")),
                                    storeAddress = obj.optString("store_address", obj.optString("storeAddress", "Bujumbura, Burundi")),
                                    storeHours = obj.optString("store_hours", obj.optString("storeHours", "Mon - Sat: 8:00 AM - 6:00 PM")),
                                    storePhone = obj.optString("store_phone", obj.optString("storePhone", "")),
                                    storeBio = obj.optString("store_bio", obj.optString("storeBio", "")),
                                    storeLogoUrl = obj.optString("store_logo_url", obj.optString("storeLogoUrl", "")),
                                    verified = obj.optBoolean("verified", true),
                                    rating = obj.optDouble("rating", 5.0).toFloat(),
                                    totalReviews = obj.optInt("total_reviews", obj.optInt("totalReviews", 0)),
                                    totalSales = obj.optInt("total_sales", obj.optInt("totalSales", 0))
                                )
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                // Try next endpoint
            }
        }
        return@withContext null
    }
}
