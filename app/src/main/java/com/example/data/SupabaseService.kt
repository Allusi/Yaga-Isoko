package com.example.data

import android.util.Log
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.FriendRequestEntity
import com.example.data.local.entity.MessageEntity
import com.example.data.local.entity.OrderEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.UserEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class SupabaseService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun syncUserToSupabase(user: UserEntity): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext false

        val camelCaseJson = JSONObject().apply {
            put("userId", user.userId)
            put("name", user.name)
            put("email", user.email)
            put("phone", user.phone)
            put("location", user.location)
            put("bio", user.bio)
            put("avatarUrl", user.avatarUrl)
            put("accountType", user.accountType)
            put("businessName", user.businessName)
            put("businessCategory", user.businessCategory)
            put("businessAddress", user.businessAddress)
            put("businessHours", user.businessHours)
            put("verified", user.verified)
        }

        val snakeCaseJson = JSONObject().apply {
            put("user_id", user.userId)
            put("name", user.name)
            put("email", user.email)
            put("phone", user.phone)
            put("location", user.location)
            put("bio", user.bio)
            put("avatar_url", user.avatarUrl)
            put("account_type", user.accountType)
            put("business_name", user.businessName)
            put("business_category", user.businessCategory)
            put("business_address", user.businessAddress)
            put("business_hours", user.businessHours)
            put("verified", user.verified)
        }

        val baseUrl = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/users"

        fun executeCall(urlStr: String, method: String, bodyStr: String, preferHeader: String? = null): Boolean {
            val reqBuilder = Request.Builder()
                .url(urlStr)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .addHeader("Content-Type", "application/json")
            
            if (!preferHeader.isNullOrEmpty()) {
                reqBuilder.addHeader("Prefer", preferHeader)
            }

            val body = bodyStr.toRequestBody(jsonMediaType)
            val request = when (method.uppercase()) {
                "POST" -> reqBuilder.post(body).build()
                "PATCH" -> reqBuilder.patch(body).build()
                else -> reqBuilder.post(body).build()
            }

            return try {
                client.newCall(request).execute().use { response ->
                    val respCode = response.code
                    val respBody = response.body?.string() ?: ""
                    Log.d("SupabaseService", "syncUserToSupabase $method $urlStr [$respCode]: $respBody")
                    response.isSuccessful || respCode in 200..299
                }
            } catch (e: Exception) {
                Log.e("SupabaseService", "Error syncing user to Supabase ($method $urlStr): ${e.message}")
                false
            }
        }

        // Try Strategy 1: POST camelCase with resolution=merge-duplicates
        if (executeCall(baseUrl, "POST", camelCaseJson.toString(), "resolution=merge-duplicates")) return@withContext true

        // Try Strategy 2: POST camelCase with on_conflict=email
        if (executeCall("$baseUrl?on_conflict=email", "POST", camelCaseJson.toString(), "resolution=merge-duplicates")) return@withContext true

        // Try Strategy 3: POST snake_case with resolution=merge-duplicates
        if (executeCall(baseUrl, "POST", snakeCaseJson.toString(), "resolution=merge-duplicates")) return@withContext true

        // Try Strategy 4: POST snake_case with on_conflict=email
        if (executeCall("$baseUrl?on_conflict=email", "POST", snakeCaseJson.toString(), "resolution=merge-duplicates")) return@withContext true

        // Try Strategy 5: PATCH camelCase by email
        if (user.email.isNotBlank()) {
            val encodedEmail = java.net.URLEncoder.encode(user.email, "UTF-8")
            if (executeCall("$baseUrl?email=eq.$encodedEmail", "PATCH", camelCaseJson.toString())) return@withContext true
            if (executeCall("$baseUrl?email=eq.$encodedEmail", "PATCH", snakeCaseJson.toString())) return@withContext true
        }

        // Try Strategy 6: PATCH by userId / user_id
        if (user.userId.isNotBlank()) {
            val encodedUserId = java.net.URLEncoder.encode(user.userId, "UTF-8")
            if (executeCall("$baseUrl?userId=eq.$encodedUserId", "PATCH", camelCaseJson.toString())) return@withContext true
            if (executeCall("$baseUrl?user_id=eq.$encodedUserId", "PATCH", snakeCaseJson.toString())) return@withContext true
        }

        false
    }

    suspend fun signUpWithSupabaseAuth(email: String, pass: String, name: String = "", phone: String = ""): String? = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext null
        val url = "${SupabaseConfig.url.trimEnd('/')}/auth/v1/signup"

        val jsonBody = JSONObject().apply {
            put("email", email)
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
                val responseStr = response.body?.string() ?: ""
                Log.d("SupabaseService", "SignUp Auth response code ${response.code}: $responseStr")
                if (response.isSuccessful || response.code == 200 || response.code == 201) {
                    val jsonObj = JSONObject(responseStr)
                    val token = jsonObj.optString("access_token", "")
                    if (token.isNotBlank()) {
                        SupabaseConfig.accessToken = token
                    }
                    val userObj = jsonObj.optJSONObject("user")
                    userObj?.optString("id") ?: jsonObj.optString("id")
                } else {
                    Log.e("SupabaseService", "Supabase auth signup failed code ${response.code}: $responseStr")
                    null
                }
            }
        } catch (e: Exception) {
            Log.e("SupabaseService", "Error signing up with Supabase Auth: ${e.message}")
            null
        }
    }

    suspend fun signInWithSupabaseAuth(email: String, pass: String): String? = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext null
        val url = "${SupabaseConfig.url.trimEnd('/')}/auth/v1/token?grant_type=password"

        val jsonBody = JSONObject().apply {
            put("email", email)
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
                val responseStr = response.body?.string() ?: ""
                Log.d("SupabaseService", "SignIn Auth response code ${response.code}: $responseStr")
                if (response.isSuccessful) {
                    val jsonObj = JSONObject(responseStr)
                    val token = jsonObj.optString("access_token", "")
                    if (token.isNotBlank()) {
                        SupabaseConfig.accessToken = token
                    }
                    val userObj = jsonObj.optJSONObject("user")
                    userObj?.optString("id") ?: jsonObj.optString("id")
                } else null
            }
        } catch (e: Exception) {
            Log.e("SupabaseService", "Error signing in with Supabase Auth: ${e.message}")
            null
        }
    }

    suspend fun sendConversationToSupabase(conversation: ConversationEntity): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext false

        fun buildConvJson(camel: Boolean): String {
            return JSONObject().apply {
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
            }.toString()
        }

        fun executeSend(camel: Boolean): Boolean {
            val conflictCol = if (camel) "conversationId" else "conversation_id"
            val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/conversations?on_conflict=%22$conflictCol%22"
            
            val request = Request.Builder()
                .url(url)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "resolution=merge-duplicates")
                .post(buildConvJson(camel).toRequestBody(jsonMediaType))
                .build()

            return try {
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string()
                    Log.d("SupabaseService", "Sync Conversation response code: ${response.code} body: $body")
                    response.isSuccessful || response.code in 200..299
                }
            } catch (e: Exception) {
                false
            }
        }

        return@withContext executeSend(true) || executeSend(false)
    }

    suspend fun sendMessageToSupabase(message: MessageEntity, conversation: ConversationEntity? = null): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext false

        fun buildConvJson(camel: Boolean): String {
            return JSONObject().apply {
                if (camel) {
                    put("conversationId", message.conversationId)
                    if (conversation != null) {
                        put("participantId", conversation.participantId)
                        put("participantName", conversation.participantName)
                        put("participantPhone", conversation.participantPhone)
                        put("participantAvatar", conversation.participantAvatar)
                        put("lastMessage", conversation.lastMessage)
                        put("lastMessageTime", conversation.lastMessageTime)
                    } else {
                        put("participantId", message.senderId)
                        put("participantName", "Chat Participant")
                        put("participantPhone", "")
                        put("participantAvatar", "")
                        put("lastMessage", message.text)
                        put("lastMessageTime", message.timestamp)
                    }
                } else {
                    put("conversation_id", message.conversationId)
                    if (conversation != null) {
                        put("participant_id", conversation.participantId)
                        put("participant_name", conversation.participantName)
                        put("participant_phone", conversation.participantPhone)
                        put("participant_avatar", conversation.participantAvatar)
                        put("last_message", conversation.lastMessage)
                        put("last_message_time", conversation.lastMessageTime)
                    } else {
                        put("participant_id", message.senderId)
                        put("participant_name", "Chat Participant")
                        put("participant_phone", "")
                        put("participant_avatar", "")
                        put("last_message", message.text)
                        put("last_message_time", message.timestamp)
                    }
                }
            }.toString()
        }

        fun ensureConversation(camel: Boolean): Boolean {
            val conflictCol = if (camel) "conversationId" else "conversation_id"
            val convUrl = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/conversations?on_conflict=%22$conflictCol%22"
            val convReq = Request.Builder()
                .url(convUrl)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "resolution=merge-duplicates")
                .post(buildConvJson(camel).toRequestBody(jsonMediaType))
                .build()

            return try {
                client.newCall(convReq).execute().use { resp ->
                    resp.isSuccessful || resp.code in 200..299
                }
            } catch (e: Exception) {
                false
            }
        }

        val convOk = ensureConversation(true) || ensureConversation(false)

        fun buildMsgJson(camel: Boolean): String {
            return JSONObject().apply {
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
            }.toString()
        }

        fun executeMessageSend(camel: Boolean): Boolean {
            val conflictCol = if (camel) "messageId" else "message_id"
            val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/messages?on_conflict=%22$conflictCol%22"
            val request = Request.Builder()
                .url(url)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "resolution=merge-duplicates")
                .post(buildMsgJson(camel).toRequestBody(jsonMediaType))
                .build()

            return try {
                client.newCall(request).execute().use { response ->
                    response.isSuccessful || response.code in 200..299
                }
            } catch (e: Exception) {
                false
            }
        }

        return@withContext executeMessageSend(true) || executeMessageSend(false)
    }

    suspend fun markMessagesAsReadInSupabase(conversationId: String, currentUserId: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext false
        
        val jsonBody = JSONObject().apply {
            put("status", "READ")
        }.toString()

        val jsonBodySnake = JSONObject().apply {
            put("status", "READ")
        }.toString()

        fun executePatch(urlStr: String): Boolean {
            val request = Request.Builder()
                .url(urlStr)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .addHeader("Content-Type", "application/json")
                .patch(jsonBody.toRequestBody(jsonMediaType))
                .build()
                
            return try {
                client.newCall(request).execute().use { response ->
                    response.isSuccessful
                }
            } catch (e: Exception) {
                Log.e("SupabaseService", "Error marking messages read in Supabase ($urlStr): ${e.message}")
                false
            }
        }

        // Try camelCase
        val urlCamel = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/messages?conversationId=eq.$conversationId&senderId=neq.$currentUserId&status=neq.READ"
        if (executePatch(urlCamel)) return@withContext true

        // Try snake_case
        val urlSnake = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/messages?conversation_id=eq.$conversationId&sender_id=neq.$currentUserId&status=neq.READ"
        return@withContext executePatch(urlSnake)
    }

    suspend fun sendFriendRequestToSupabase(requestEntity: FriendRequestEntity): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext false
        val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/friend_requests"

        val jsonBody = JSONObject().apply {
            put("requestId", requestEntity.requestId)
            put("senderId", requestEntity.senderId)
            put("senderName", requestEntity.senderName)
            put("senderPhone", requestEntity.senderPhone)
            put("status", requestEntity.status)
            put("timestamp", requestEntity.timestamp)
        }.toString()

        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.key}")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "resolution=merge-duplicates")
            .post(jsonBody.toRequestBody(jsonMediaType))
            .build()

        return@withContext try {
            client.newCall(request).execute().use { response ->
                Log.d("SupabaseService", "Sync FriendRequest response code: ${response.code}")
                response.isSuccessful
            }
        } catch (e: Exception) {
            Log.e("SupabaseService", "Error syncing friend request to Supabase: ${e.message}")
            false
        }
    }

    suspend fun updateFriendRequestStatusOnSupabase(requestId: String, status: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext false
        val encodedId = java.net.URLEncoder.encode(requestId, "UTF-8")
        val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/friend_requests?requestId=eq.$encodedId"

        val jsonBody = JSONObject().apply {
            put("status", status)
        }.toString()

        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.key}")
            .addHeader("Content-Type", "application/json")
            .patch(jsonBody.toRequestBody(jsonMediaType))
            .build()

        return@withContext try {
            client.newCall(request).execute().use { response ->
                Log.d("SupabaseService", "Update FriendRequest status response code: ${response.code}")
                response.isSuccessful
            }
        } catch (e: Exception) {
            Log.e("SupabaseService", "Error updating friend request status on Supabase: ${e.message}")
            false
        }
    }

    suspend fun updateOrderReviewInSupabase(orderId: String, rating: Int, comment: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext false
        val encodedId = java.net.URLEncoder.encode(orderId, "UTF-8")
        val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/orders?orderId=eq.$encodedId"
        val urlSnake = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/orders?order_id=eq.$encodedId"

        val jsonBody = JSONObject().apply {
            put("rating", rating)
            put("reviewComment", comment)
        }.toString()

        fun executePatch(urlStr: String): Boolean {
            val request = Request.Builder()
                .url(urlStr)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.key}")
                .addHeader("Content-Type", "application/json")
                .patch(jsonBody.toRequestBody(jsonMediaType))
                .build()
            return try {
                client.newCall(request).execute().use { response ->
                    response.isSuccessful
                }
            } catch (e: Exception) {
                Log.e("SupabaseService", "Error updating order review: ${e.message}")
                false
            }
        }

        return@withContext executePatch(url) || executePatch(urlSnake)
    }

    suspend fun fetchFriendRequestsFromSupabase(queryUrlParam: String): List<FriendRequestEntity> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext emptyList()
        val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/friend_requests?$queryUrlParam"

        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.key}")
            .get()
            .build()

        return@withContext try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val bodyStr = response.body?.string() ?: return@use emptyList()
                val jsonArray = org.json.JSONArray(bodyStr)
                val list = mutableListOf<FriendRequestEntity>()
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    val reqId = obj.optString("requestId", "")
                    
                    var recipientPhone = ""
                    if (reqId.startsWith("req_from_") && reqId.contains("_to_")) {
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
            Log.e("SupabaseService", "Error fetching friend requests: ${e.message}")
            emptyList()
        }
    }

    suspend fun fetchUserByPhoneFromSupabase(phone: String): UserEntity? = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext null
        val cleanPhone = phone.filter { it.isDigit() }
        if (cleanPhone.isBlank()) return@withContext null
        val last8 = if (cleanPhone.length >= 8) cleanPhone.takeLast(8) else cleanPhone
        val encodedPhone = java.net.URLEncoder.encode(phone, "UTF-8")
        val encodedClean = java.net.URLEncoder.encode(cleanPhone, "UTF-8")
        val encodedLast8 = java.net.URLEncoder.encode("%$last8%", "UTF-8")
        val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/users?or=(phone.eq.$encodedPhone,phone.eq.$encodedClean,phone.ilike.$encodedLast8)&select=*"

        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.key}")
            .get()
            .build()

        return@withContext try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val bodyStr = response.body?.string() ?: return@use null
                val jsonArray = org.json.JSONArray(bodyStr)
                if (jsonArray.length() == 0) return@use null
                val obj = jsonArray.getJSONObject(0)
                val rawName = obj.optString("name", "")
                val email = obj.optString("email", "")
                val defaultName = if (email.isNotBlank()) email.substringBefore("@").replace(".", " ").replaceFirstChar { it.uppercase() } else "Friend (${phone.takeLast(4)})"
                val finalName = if (rawName.isNotBlank() && rawName != "User") rawName else defaultName
                UserEntity(
                    userId = obj.optString("userId", "usr_" + System.currentTimeMillis()),
                    name = finalName,
                    phone = obj.optString("phone", phone),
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
                    isOnboarded = true,
                    onlinePresence = obj.optBoolean("online_presence", obj.optBoolean("onlinePresence", true)),
                    lastSeenTimestamp = obj.optLong("last_seen", obj.optLong("lastSeenTimestamp", System.currentTimeMillis()))
                )
            }
        } catch (e: Exception) {
            Log.e("SupabaseService", "Error fetching user by phone: ${e.message}")
            null
        }
    }

    suspend fun fetchUserByEmailFromSupabase(email: String): UserEntity? = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext null
        val encodedEmail = java.net.URLEncoder.encode(email, "UTF-8")
        val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/users?email=eq.$encodedEmail&select=*"

        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.key}")
            .get()
            .build()

        return@withContext try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val bodyStr = response.body?.string() ?: return@use null
                val jsonArray = org.json.JSONArray(bodyStr)
                if (jsonArray.length() == 0) return@use null
                val obj = jsonArray.getJSONObject(0)
                val rawName = obj.optString("name", "")
                val defaultName = email.substringBefore("@").replace(".", " ").replaceFirstChar { it.uppercase() }
                val finalName = if (rawName.isNotBlank() && rawName != "User") rawName else defaultName
                UserEntity(
                    userId = obj.optString("userId", "usr_" + System.currentTimeMillis()),
                    name = finalName,
                    phone = obj.optString("phone", ""),
                    location = obj.optString("location", "Bujumbura, Burundi").ifBlank { "Bujumbura, Burundi" },
                    email = obj.optString("email", email),
                    bio = obj.optString("bio", "Hey there! I am using Yaga Isoko Burundi.").ifBlank { "Hey there! I am using Yaga Isoko Burundi." },
                    avatarUrl = obj.optString("avatarUrl", obj.optString("avatar_url", "")),
                    accountType = obj.optString("accountType", obj.optString("account_type", "PERSONAL")).ifBlank { "PERSONAL" },
                    businessName = obj.optString("businessName", obj.optString("business_name", "")),
                    businessCategory = obj.optString("businessCategory", obj.optString("business_category", "")),
                    businessAddress = obj.optString("businessAddress", obj.optString("business_address", "")),
                    businessHours = obj.optString("businessHours", obj.optString("business_hours", "")),
                    verified = obj.optBoolean("verified", true),
                    isOnboarded = true,
                    onlinePresence = obj.optBoolean("online_presence", obj.optBoolean("onlinePresence", true)),
                    lastSeenTimestamp = obj.optLong("last_seen", obj.optLong("lastSeenTimestamp", System.currentTimeMillis()))
                )
            }
        } catch (e: Exception) {
            Log.e("SupabaseService", "Error fetching user by email: ${e.message}")
            null
        }
    }

    /**
     * Uploads bytes to a specified Supabase Storage Bucket (media_uploads, product_images, avatars)
     */
    suspend fun uploadToStorageBucket(
        bucketName: String,
        path: String,
        fileBytes: ByteArray,
        mimeType: String = "image/jpeg"
    ): String? = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext null
        val url = "${SupabaseConfig.url.trimEnd('/')}/storage/v1/object/$bucketName/$path"

        val mediaType = mimeType.toMediaType()
        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.key}")
            .addHeader("Content-Type", mimeType)
            .addHeader("x-upsert", "true")
            .post(fileBytes.toRequestBody(mediaType))
            .build()

        return@withContext try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val publicUrl = "${SupabaseConfig.url.trimEnd('/')}/storage/v1/object/public/$bucketName/$path"
                    Log.d("SupabaseService", "Uploaded to storage bucket $bucketName: $publicUrl")
                    publicUrl
                } else {
                    Log.e("SupabaseService", "Storage upload failed: ${response.code}")
                    null
                }
            }
        } catch (e: Exception) {
            Log.e("SupabaseService", "Error uploading to storage: ${e.message}")
            null
        }
    }

    suspend fun syncContactsFromSupabase(contacts: List<String>): List<UserEntity> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured() || contacts.isEmpty()) return@withContext emptyList()
        // clean up contacts
        val cleanedContacts = contacts.map { it.replace(" ", "").replace("-", "") }.filter { it.length >= 8 }
        if (cleanedContacts.isEmpty()) return@withContext emptyList()
        
        // chunk contacts if it's too large, but for now we take the first 50
        val subset = cleanedContacts.take(50).joinToString(",") { "\"$it\"" }
        
        val urlBuilder = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/users".toHttpUrlOrNull()
            ?.newBuilder()
            ?.addQueryParameter("phone", "in.($subset)")
            ?.addQueryParameter("select", "*")
        
        val url = urlBuilder?.build()?.toString() ?: return@withContext emptyList()
        
        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
            .get()
            .build()
            
        return@withContext try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val bodyStr = response.body?.string() ?: return@use emptyList()
                val jsonArray = org.json.JSONArray(bodyStr)
                val list = mutableListOf<UserEntity>()
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    list.add(
                        UserEntity(
                            userId = obj.optString("userId", "usr_" + i),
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
                            onlinePresence = obj.optBoolean("onlinePresence", false)
                        )
                    )
                }
                list
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun searchUsersFromSupabase(query: String): List<UserEntity> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext emptyList()
        val encoded = java.net.URLEncoder.encode("%$query%", "UTF-8")
        val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/users?or=(name.ilike.$encoded,phone.ilike.$encoded,email.ilike.$encoded)&select=*"

        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.key}")
            .get()
            .build()

        return@withContext try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val bodyStr = response.body?.string() ?: return@use emptyList()
                val jsonArray = org.json.JSONArray(bodyStr)
                val list = mutableListOf<UserEntity>()
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    list.add(
                        UserEntity(
                            userId = obj.optString("userId", "usr_" + i),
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
                            onlinePresence = obj.optBoolean("onlinePresence", obj.optBoolean("online_presence", true))
                        )
                    )
                }
                list
            }
        } catch (e: Exception) {
            Log.e("SupabaseService", "Error searching users: ${e.message}")
            emptyList()
        }
    }

    suspend fun fetchUsersPresenceFromSupabase(phones: List<String>): Map<String, Boolean> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured() || phones.isEmpty()) return@withContext emptyMap()
        val queryPhones = mutableListOf<String>()
        for (p in phones) {
            queryPhones.add(p)
            val cleaned = p.filter { it.isDigit() }
            if (cleaned.isNotBlank() && cleaned != p) {
                queryPhones.add(cleaned)
            }
        }
        val formattedPhones = queryPhones.distinct().joinToString(",") { java.net.URLEncoder.encode(it, "UTF-8") }
        val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/users?phone=in.($formattedPhones)&select=phone"

        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.key}")
            .get()
            .build()

        return@withContext try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyMap()
                val bodyStr = response.body?.string() ?: return@use emptyMap()
                val jsonArray = org.json.JSONArray(bodyStr)
                val presenceMap = mutableMapOf<String, Boolean>()
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    val phone = obj.optString("phone", "")
                    if (phone.isNotBlank()) {
                        val isOnline = true // Assume active/online if registered
                        presenceMap[phone] = isOnline
                        presenceMap[phone.filter { it.isDigit() }] = isOnline
                        for (raw in phones) {
                            if (raw.filter { it.isDigit() } == phone.filter { it.isDigit() }) {
                                presenceMap[raw] = isOnline
                            }
                        }
                    }
                }
                presenceMap
            }
        } catch (e: Exception) {
            Log.e("SupabaseService", "Error fetching users presence: ${e.message}")
            emptyMap()
        }
    }

    suspend fun fetchMessagesFromSupabase(conversationId: String): List<MessageEntity> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext emptyList()
        val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/messages?conversationId=eq.$conversationId&select=*"
        val urlSnake = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/messages?conversation_id=eq.$conversationId&select=*"

        fun fetch(urlStr: String): List<MessageEntity> {
            val request = Request.Builder()
                .url(urlStr)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .get()
                .build()

            return try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use emptyList()
                    val bodyStr = response.body?.string() ?: return@use emptyList()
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
                                status = obj.optString("status", "SENT"),
                                isOutgoing = obj.optBoolean("isOutgoing", false)
                            )
                        )
                    }
                    list
                }
            } catch (e: Exception) {
                emptyList()
            }
        }

        val res = fetch(url)
        return@withContext if (res.isNotEmpty()) res else fetch(urlSnake)
    }

    /**
     * Invokes a Supabase Edge Function (e.g. send-chat-notification, process-media-upload, ai-market-recommendations)
     */
    suspend fun invokeEdgeFunction(
        functionName: String,
        payload: JSONObject
    ): String? = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext null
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
                val body = response.body?.string()
                Log.d("SupabaseService", "Invoked Edge Function $functionName response code ${response.code}: $body")
                if (response.isSuccessful) body else null
            }
        } catch (e: Exception) {
            Log.e("SupabaseService", "Error invoking Edge Function $functionName: ${e.message}")
            null
        }
    }

    suspend fun deleteUserFromSupabase(userId: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext false
        val url1 = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/users?userId=eq.$userId"
        val url2 = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/users?user_id=eq.$userId"

        fun sendDelete(urlStr: String): Boolean {
            val request = Request.Builder()
                .url(urlStr)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.key}")
                .delete()
                .build()
            return try {
                client.newCall(request).execute().use { response ->
                    val success = response.isSuccessful || response.code in 200..299
                    Log.d("SupabaseService", "Delete user from Supabase $urlStr code ${response.code}")
                    success
                }
            } catch (e: Exception) {
                Log.e("SupabaseService", "Error deleting user from Supabase: ${e.message}")
                false
            }
        }

        if (sendDelete(url1)) return@withContext true
        return@withContext sendDelete(url2)
    }

    suspend fun syncOrderToSupabase(order: OrderEntity): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext false

        val fullSnakeJson = JSONObject().apply {
            put("id", order.orderId)
            put("order_id", order.orderId)
            put("product_id", order.productId)
            put("product_title", order.productTitle)
            put("product_price", order.productPrice)
            put("buyer_id", order.buyerId)
            put("buyer_name", order.buyerName)
            put("buyer_phone", order.buyerPhone)
            put("seller_id", order.sellerId)
            put("seller_name", order.sellerName)
            put("quantity", order.quantity)
            put("delivery_address", order.deliveryAddress)
            put("payment_method", order.paymentMethod)
            put("notes", order.notes)
            put("status", order.status)
            put("created_at", order.createdAt)
            put("rating", order.rating)
            put("review_comment", order.reviewComment)
            put("seller_response", order.sellerResponse)
        }

        val camelCaseJson = JSONObject().apply {
            put("id", order.orderId)
            put("orderId", order.orderId)
            put("productId", order.productId)
            put("productTitle", order.productTitle)
            put("productPrice", order.productPrice)
            put("buyerId", order.buyerId)
            put("buyerName", order.buyerName)
            put("buyerPhone", order.buyerPhone)
            put("sellerId", order.sellerId)
            put("sellerName", order.sellerName)
            put("quantity", order.quantity)
            put("deliveryAddress", order.deliveryAddress)
            put("paymentMethod", order.paymentMethod)
            put("notes", order.notes)
            put("status", order.status)
            put("createdAt", order.createdAt)
            put("rating", order.rating)
            put("reviewComment", order.reviewComment)
            put("sellerResponse", order.sellerResponse)
        }

        val standardSnakeJson = JSONObject().apply {
            put("id", order.orderId)
            put("order_id", order.orderId)
            put("product_id", order.productId)
            put("product_title", order.productTitle)
            put("product_price", order.productPrice)
            put("buyer_id", order.buyerId)
            put("seller_id", order.sellerId)
            put("quantity", order.quantity)
            put("status", order.status)
        }

        val baseUrl = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/orders"

        fun executeCall(urlStr: String, bodyStr: String, method: String = "POST", addPrefer: Boolean = true): Boolean {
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
                    val respCode = response.code
                    val respBody = response.body?.string() ?: ""
                    Log.d("SupabaseService", "syncOrderToSupabase [$respCode]: $respBody")
                    response.isSuccessful || respCode in 200..299
                }
            } catch (e: Exception) {
                Log.e("SupabaseService", "Error syncing order to Supabase: ${e.message}")
                false
            }
        }

        if (executeCall("$baseUrl?on_conflict=id", fullSnakeJson.toString())) return@withContext true
        if (executeCall("$baseUrl?on_conflict=order_id", fullSnakeJson.toString())) return@withContext true
        if (executeCall("$baseUrl?on_conflict=orderId", camelCaseJson.toString())) return@withContext true
        if (executeCall(baseUrl, fullSnakeJson.toString(), addPrefer = false)) return@withContext true
        if (executeCall(baseUrl, standardSnakeJson.toString(), addPrefer = false)) return@withContext true
        if (executeCall(baseUrl, camelCaseJson.toString(), addPrefer = false)) return@withContext true
        if (executeCall("$baseUrl?id=eq.${order.orderId}", fullSnakeJson.toString(), method = "PATCH", addPrefer = false)) return@withContext true
        return@withContext executeCall("$baseUrl?order_id=eq.${order.orderId}", fullSnakeJson.toString(), method = "PATCH", addPrefer = false)
    }

    suspend fun syncProductToSupabase(product: ProductEntity): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext false

        val updateDto = ProductUpdateDto.fromEntity(product)
        val snakeDtoJson = updateDto.toSnakeCaseJsonObject()
        val camelDtoJson = updateDto.toCamelCaseJsonObject()

        val standardSnakeJson = JSONObject().apply {
            put("id", product.productId)
            put("seller_id", product.sellerId)
            put("title", product.title)
            put("description", product.description)
            put("price", product.price)
            put("category", product.category)
            put("image_url", product.imageUrls.firstOrNull() ?: "")
            put("location", product.location)
        }

        val minimalSnakeJson = JSONObject().apply {
            put("id", product.productId)
            put("title", product.title)
            put("description", product.description)
            put("price", product.price)
            put("category", product.category)
            put("image_url", product.imageUrls.firstOrNull() ?: "")
        }

        val baseUrl = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/products"

        fun executeCall(urlStr: String, bodyStr: String, preferMerge: Boolean = true, method: String = "POST"): Boolean {
            val reqBuilder = Request.Builder()
                .url(urlStr)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .addHeader("Content-Type", "application/json")
            if (preferMerge) {
                reqBuilder.addHeader("Prefer", "resolution=merge-duplicates,return=minimal")
            }
            val request = if (method == "PATCH") {
                reqBuilder.patch(bodyStr.toRequestBody(jsonMediaType)).build()
            } else {
                reqBuilder.post(bodyStr.toRequestBody(jsonMediaType)).build()
            }

            return try {
                client.newCall(request).execute().use { response ->
                    val respCode = response.code
                    val respBody = response.body?.string() ?: ""
                    Log.d("SupabaseService", "syncProductToSupabase [$respCode]: $respBody")
                    response.isSuccessful || respCode in 200..299
                }
            } catch (e: Exception) {
                Log.e("SupabaseService", "Error syncing product to Supabase: ${e.message}")
                false
            }
        }

        // 1. PATCH attempts with correct primary key query parameters
        if (executeCall("$baseUrl?productId=eq.${product.productId}", camelDtoJson.toString(), preferMerge = false, method = "PATCH")) return@withContext true
        if (executeCall("$baseUrl?id=eq.${product.productId}", snakeDtoJson.toString(), preferMerge = false, method = "PATCH")) return@withContext true
        if (executeCall("$baseUrl?product_id=eq.${product.productId}", snakeDtoJson.toString(), preferMerge = false, method = "PATCH")) return@withContext true

        // 2. Upsert (POST with on_conflict) attempts
        if (executeCall("$baseUrl?on_conflict=productId", camelDtoJson.toString())) return@withContext true
        if (executeCall("$baseUrl?on_conflict=id", snakeDtoJson.toString())) return@withContext true
        if (executeCall("$baseUrl?on_conflict=product_id", snakeDtoJson.toString())) return@withContext true

        // 3. Plain POST attempts
        if (executeCall(baseUrl, camelDtoJson.toString())) return@withContext true
        if (executeCall(baseUrl, snakeDtoJson.toString())) return@withContext true
        if (executeCall(baseUrl, standardSnakeJson.toString())) return@withContext true
        return@withContext executeCall(baseUrl, minimalSnakeJson.toString())
    }

    suspend fun fetchProductsFromSupabase(): List<ProductEntity> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext emptyList()
        val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/products?select=*"

        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
            .get()
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val bodyStr = response.body?.string() ?: return@use emptyList()
                val jsonArray = org.json.JSONArray(bodyStr)
                val list = mutableListOf<ProductEntity>()
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    val rawId = obj.optString("id", obj.optString("product_id", obj.optString("productId", "")))
                    val pId = if (rawId.isNotBlank()) rawId else "prod_${System.currentTimeMillis()}_$i"
                    val imgStr = obj.optString("image_url", obj.optString("imageUrl", obj.optString("image_urls", obj.optString("images", obj.optString("photo_url", "")))))
                    val imgs = if (imgStr.isNotBlank()) imgStr.split(",").map { it.trim() }.filter { it.isNotBlank() } else emptyList()

                    val titleStr = obj.optString("title", obj.optString("name", obj.optString("product_name", "Marketplace Item")))
                    val descStr = obj.optString("description", obj.optString("desc", ""))
                    val priceVal = obj.optDouble("price", obj.optDouble("amount", obj.optDouble("cost", 0.0)))

                    list.add(
                        ProductEntity(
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
                    )
                }
                list
            }
        } catch (e: Exception) {
            Log.e("SupabaseService", "Error fetching products from Supabase: ${e.message}")
            emptyList()
        }
    }

    suspend fun updateOrderStatusToSupabase(orderId: String, status: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext false

        val camelCaseJson = JSONObject().apply {
            put("status", status)
        }

        val snakeCaseJson = JSONObject().apply {
            put("status", status)
        }

        val baseUrl = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/orders"

        fun executePatch(urlStr: String, bodyStr: String): Boolean {
            val request = Request.Builder()
                .url(urlStr)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .addHeader("Content-Type", "application/json")
                .patch(bodyStr.toRequestBody(jsonMediaType))
                .build()

            return try {
                client.newCall(request).execute().use { response ->
                    val respCode = response.code
                    Log.d("SupabaseService", "updateOrderStatusToSupabase [$respCode]")
                    response.isSuccessful || respCode in 200..299
                }
            } catch (e: Exception) {
                Log.e("SupabaseService", "Error updating order status in Supabase: ${e.message}")
                false
            }
        }

        if (executePatch("$baseUrl?orderId=eq.$orderId", camelCaseJson.toString())) return@withContext true
        return@withContext executePatch("$baseUrl?order_id=eq.$orderId", snakeCaseJson.toString())
    }

    suspend fun fetchOrdersByBuyerFromSupabase(buyerId: String): List<OrderEntity> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext emptyList()
        val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/orders?buyerId=eq.$buyerId&select=*"
        val urlSnake = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/orders?buyer_id=eq.$buyerId&select=*"

        fun fetch(urlStr: String): List<OrderEntity> {
            val request = Request.Builder()
                .url(urlStr)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .get()
                .build()

            return try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use emptyList()
                    val bodyStr = response.body?.string() ?: return@use emptyList()
                    val jsonArray = org.json.JSONArray(bodyStr)
                    val list = mutableListOf<OrderEntity>()
                    for (i in 0 until jsonArray.length()) {
                        val obj = jsonArray.getJSONObject(i)
                        list.add(
                            OrderEntity(
                                orderId = obj.optString("orderId", obj.optString("order_id", "")),
                                productId = obj.optString("productId", obj.optString("product_id", "")),
                                productTitle = obj.optString("productTitle", obj.optString("product_title", "")),
                                productPrice = obj.optDouble("productPrice", obj.optDouble("product_price", 0.0)),
                                buyerId = obj.optString("buyerId", obj.optString("buyer_id", "")),
                                buyerName = obj.optString("buyerName", obj.optString("buyer_name", "")),
                                buyerPhone = obj.optString("buyerPhone", obj.optString("buyer_phone", "")),
                                sellerId = obj.optString("sellerId", obj.optString("seller_id", "")),
                                sellerName = obj.optString("sellerName", obj.optString("seller_name", "")),
                                quantity = obj.optInt("quantity", 1),
                                deliveryAddress = obj.optString("deliveryAddress", obj.optString("delivery_address", "")),
                                paymentMethod = obj.optString("paymentMethod", obj.optString("payment_method", "COD")),
                                notes = obj.optString("notes", ""),
                                status = obj.optString("status", "PENDING"),
                                createdAt = obj.optLong("createdAt", obj.optLong("created_at", System.currentTimeMillis())),
                                rating = if (obj.has("rating")) obj.getInt("rating") else null,
                                reviewComment = obj.optString("reviewComment", obj.optString("review_comment", null)),
                                sellerResponse = obj.optString("sellerResponse", obj.optString("seller_response", null))
                            )
                        )
                    }
                    list
                }
            } catch (e: Exception) {
                Log.e("SupabaseService", "Error fetching buyer orders from Supabase: ${e.message}")
                emptyList()
            }
        }

        val res = fetch(url)
        if (res.isNotEmpty()) return@withContext res
        return@withContext fetch(urlSnake)
    }

    suspend fun fetchOrdersFromSupabase(sellerId: String): List<OrderEntity> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext emptyList()
        val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/orders?sellerId=eq.$sellerId&select=*"
        val urlSnake = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/orders?seller_id=eq.$sellerId&select=*"

        fun fetch(urlStr: String): List<OrderEntity> {
            val request = Request.Builder()
                .url(urlStr)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .get()
                .build()

            return try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use emptyList()
                    val bodyStr = response.body?.string() ?: return@use emptyList()
                    val jsonArray = org.json.JSONArray(bodyStr)
                    val list = mutableListOf<OrderEntity>()
                    for (i in 0 until jsonArray.length()) {
                        val obj = jsonArray.getJSONObject(i)
                        list.add(
                            OrderEntity(
                                orderId = obj.optString("orderId", obj.optString("order_id", "")),
                                productId = obj.optString("productId", obj.optString("product_id", "")),
                                productTitle = obj.optString("productTitle", obj.optString("product_title", "")),
                                productPrice = obj.optDouble("productPrice", obj.optDouble("product_price", 0.0)),
                                buyerId = obj.optString("buyerId", obj.optString("buyer_id", "")),
                                buyerName = obj.optString("buyerName", obj.optString("buyer_name", "")),
                                buyerPhone = obj.optString("buyerPhone", obj.optString("buyer_phone", "")),
                                sellerId = obj.optString("sellerId", obj.optString("seller_id", "")),
                                sellerName = obj.optString("sellerName", obj.optString("seller_name", "")),
                                quantity = obj.optInt("quantity", 1),
                                deliveryAddress = obj.optString("deliveryAddress", obj.optString("delivery_address", "")),
                                paymentMethod = obj.optString("paymentMethod", obj.optString("payment_method", "Pay on Delivery (COD)")),
                                notes = obj.optString("notes", ""),
                                status = obj.optString("status", "PENDING"),
                                createdAt = obj.optLong("createdAt", obj.optLong("created_at", System.currentTimeMillis())),
                                rating = if (obj.isNull("rating")) null else obj.optInt("rating"),
                                reviewComment = if (obj.isNull("reviewComment") && obj.isNull("review_comment")) null else obj.optString("reviewComment", obj.optString("review_comment", "")),
                                sellerResponse = if (obj.isNull("sellerResponse") && obj.isNull("seller_response")) null else obj.optString("sellerResponse", obj.optString("seller_response", ""))
                            )
                        )
                    }
                    list
                }
            } catch (e: Exception) {
                emptyList()
            }
        }

        val res = fetch(url)
        return@withContext if (res.isNotEmpty()) res else fetch(urlSnake)
    }

    suspend fun fetchAllOrdersFromSupabase(): List<OrderEntity> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext emptyList()
        val url = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/orders?select=*"

        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
            .get()
            .build()

        return@withContext try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val bodyStr = response.body?.string() ?: return@use emptyList()
                val jsonArray = org.json.JSONArray(bodyStr)
                val list = mutableListOf<OrderEntity>()
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    list.add(
                        OrderEntity(
                            orderId = obj.optString("orderId", obj.optString("order_id", obj.optString("id", ""))),
                            productId = obj.optString("productId", obj.optString("product_id", "")),
                            productTitle = obj.optString("productTitle", obj.optString("product_title", obj.optString("title", ""))),
                            productPrice = obj.optDouble("productPrice", obj.optDouble("product_price", obj.optDouble("price", 0.0))),
                            buyerId = obj.optString("buyerId", obj.optString("buyer_id", "")),
                            buyerName = obj.optString("buyerName", obj.optString("buyer_name", "")),
                            buyerPhone = obj.optString("buyerPhone", obj.optString("buyer_phone", "")),
                            sellerId = obj.optString("sellerId", obj.optString("seller_id", "")),
                            sellerName = obj.optString("sellerName", obj.optString("seller_name", "")),
                            quantity = obj.optInt("quantity", 1),
                            deliveryAddress = obj.optString("deliveryAddress", obj.optString("delivery_address", "")),
                            paymentMethod = obj.optString("paymentMethod", obj.optString("payment_method", "Pay on Delivery (COD)")),
                            notes = obj.optString("notes", ""),
                            status = obj.optString("status", "PENDING"),
                            createdAt = obj.optLong("createdAt", obj.optLong("created_at", System.currentTimeMillis())),
                            rating = if (obj.isNull("rating")) null else obj.optInt("rating"),
                            reviewComment = if (obj.isNull("reviewComment") && obj.isNull("review_comment")) null else obj.optString("reviewComment", obj.optString("review_comment", "")),
                            sellerResponse = if (obj.isNull("sellerResponse") && obj.isNull("seller_response")) null else obj.optString("sellerResponse", obj.optString("seller_response", ""))
                        )
                    )
                }
                list
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun addWishlistItemToSupabase(userId: String, productId: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext false
        val camelCaseJson = JSONObject().apply {
            put("userId", userId)
            put("productId", productId)
            put("createdAt", System.currentTimeMillis())
        }

        val snakeCaseJson = JSONObject().apply {
            put("user_id", userId)
            put("product_id", productId)
            put("created_at", System.currentTimeMillis())
        }

        val baseUrl = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/user_wishlist"

        fun executeCall(urlStr: String, bodyStr: String): Boolean {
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
                    response.isSuccessful || response.code in 200..299
                }
            } catch (e: Exception) {
                Log.e("SupabaseService", "Error adding wishlist item to Supabase: ${e.message}")
                false
            }
        }

        if (executeCall("$baseUrl?on_conflict=userId,productId", camelCaseJson.toString())) return@withContext true
        if (executeCall("$baseUrl?on_conflict=user_id,product_id", snakeCaseJson.toString())) return@withContext true
        if (executeCall(baseUrl, camelCaseJson.toString())) return@withContext true
        return@withContext executeCall(baseUrl, snakeCaseJson.toString())
    }

    suspend fun removeWishlistItemFromSupabase(userId: String, productId: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext false
        val url1 = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/user_wishlist?userId=eq.$userId&productId=eq.$productId"
        val url2 = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/user_wishlist?user_id=eq.$userId&product_id=eq.$productId"

        fun sendDelete(urlStr: String): Boolean {
            val request = Request.Builder()
                .url(urlStr)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .delete()
                .build()
            return try {
                client.newCall(request).execute().use { response ->
                    response.isSuccessful || response.code in 200..299
                }
            } catch (e: Exception) {
                Log.e("SupabaseService", "Error removing wishlist item from Supabase: ${e.message}")
                false
            }
        }

        if (sendDelete(url1)) return@withContext true
        return@withContext sendDelete(url2)
    }

    suspend fun fetchWishlistFromSupabase(userId: String): List<String> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured()) return@withContext emptyList()
        val url1 = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/user_wishlist?userId=eq.$userId&select=productId"
        val url2 = "${SupabaseConfig.url.trimEnd('/')}/rest/v1/user_wishlist?user_id=eq.$userId&select=product_id"

        fun fetch(urlStr: String, key: String): List<String>? {
            val request = Request.Builder()
                .url(urlStr)
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.accessToken ?: SupabaseConfig.key}")
                .get()
                .build()

            return try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val bodyStr = response.body?.string() ?: return@use null
                    val jsonArray = org.json.JSONArray(bodyStr)
                    val list = mutableListOf<String>()
                    for (i in 0 until jsonArray.length()) {
                        val obj = jsonArray.getJSONObject(i)
                        val prodId = obj.optString(key, "")
                        if (prodId.isNotBlank()) {
                            list.add(prodId)
                        }
                    }
                    list
                }
            } catch (e: Exception) {
                null
            }
        }

        val res1 = fetch(url1, "productId")
        if (res1 != null) return@withContext res1
        val res2 = fetch(url2, "product_id")
        return@withContext res2 ?: emptyList()
    }
}
