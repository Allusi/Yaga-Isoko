package com.example.data.repository

import com.example.data.local.AppDatabase
import com.example.data.local.entity.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import com.example.data.SupabaseService
import java.util.UUID
import org.json.JSONObject
import org.json.JSONArray

sealed class CallSignal {
    data class Invite(val callId: String, val senderId: String, val senderName: String, val senderPhone: String, val type: String) : CallSignal()
    data class Accept(val callId: String) : CallSignal()
    data class Reject(val callId: String) : CallSignal()
    data class End(val callId: String) : CallSignal()
    data class VideoFrame(val callId: String, val senderId: String, val base64Frame: String) : CallSignal()
    data class AudioFrame(val callId: String, val senderId: String, val base64Audio: String) : CallSignal()
}

class YagaRepository(private val db: AppDatabase) {
    private val scope = CoroutineScope(Dispatchers.IO)
    private val supabaseService = SupabaseService()

    init {
        // Automatic sync loop for queued offline outgoing messages
        scope.launch {
            while (isActive) {
                try {
                    syncPendingMessages()
                } catch (e: Exception) {
                    // Ignore transient network errors
                }
                delay(8000)
            }
        }
    }

    private val _incomingCallSignals = MutableSharedFlow<CallSignal>(extraBufferCapacity = 64)
    val incomingCallSignals: SharedFlow<CallSignal> = _incomingCallSignals.asSharedFlow()

    val currentUser: Flow<UserEntity?> = db.userDao().getCurrentUser()
    val friendRequests: Flow<List<FriendRequestEntity>> = db.friendRequestDao().getAllRequests()
    val conversations: Flow<List<ConversationEntity>> = db.conversationDao().getAllConversations()
    val products: Flow<List<ProductEntity>> = db.productDao().getAllProducts()
    val orders: Flow<List<OrderEntity>> = db.orderDao().getAllOrders()
    val activeStories: Flow<List<StoryEntity>> = db.storyDao().getActiveStories()
    val callLogs: Flow<List<CallLogEntity>> = db.callLogDao().getAllCallLogs()

    suspend fun insertCallLog(log: CallLogEntity) {
        db.callLogDao().insertCallLog(log)
    }

    suspend fun clearAllCallLogs() {
        db.callLogDao().clearAllCallLogs()
    }

    suspend fun getCurrentUserDirect(): UserEntity? = db.userDao().getCurrentUserDirect()

    suspend fun saveUser(user: UserEntity, isNewLogin: Boolean = false): Boolean {
        if (isNewLogin) {
            db.userDao().clearUsers()
        }
        db.userDao().insertUser(user)
        return supabaseService.syncUserToSupabase(user)
    }

    suspend fun syncUserToSupabase(user: UserEntity): Boolean {
        return supabaseService.syncUserToSupabase(user)
    }

    suspend fun signUpWithSupabaseAuth(email: String, pass: String, name: String = "", phone: String = ""): String? {
        return supabaseService.signUpWithSupabaseAuth(email, pass, name, phone)
    }

    suspend fun signInWithSupabaseAuth(email: String, pass: String): String? {
        return supabaseService.signInWithSupabaseAuth(email, pass)
    }

    suspend fun fetchAndSyncUserFromSupabase(email: String): UserEntity? {
        val fetchedUser = supabaseService.fetchUserByEmailFromSupabase(email)
        if (fetchedUser != null) {
            db.userDao().clearUsers()
            db.userDao().insertUser(fetchedUser)
            return fetchedUser
        }
        return null
    }

    suspend fun fetchUserByPhoneFromSupabase(phone: String): UserEntity? {
        return supabaseService.fetchUserByPhoneFromSupabase(phone)
    }

    suspend fun fetchUserByEmailFromSupabase(email: String): UserEntity? {
        return supabaseService.fetchUserByEmailFromSupabase(email)
    }

    suspend fun uploadUserAvatarToSupabase(userId: String, bytes: ByteArray, mimeType: String = "image/jpeg"): String? {
        val path = "avatar_$userId.jpg"
        return supabaseService.uploadToStorageBucket("avatars", path, bytes, mimeType)
    }

    suspend fun logoutUser() {
        db.clearAllTables()
    }

    suspend fun deleteAccountCompletely(userId: String) {
        supabaseService.deleteUserFromSupabase(userId)
        db.clearAllTables()
    }

    suspend fun seedInitialDataIfEmpty() {
        // No auto-creation of unauthenticated default users.
        // Users must explicitly authenticate via EmailAuthScreen to access the app.
    }

    // Chat Actions
    private var activePollingJob: kotlinx.coroutines.Job? = null
    private var activeWebSocket: okhttp3.WebSocket? = null
    private var heartbeatJob: kotlinx.coroutines.Job? = null
    private val typingJobs = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Job>()

    fun startRealtimeSyncForConversation(conversationId: String) {
        activePollingJob?.cancel()
        stopRealtimeSync()

        // 1. Slow fallback background polling (every 10s)
        activePollingJob = scope.launch {
            while (true) {
                try {
                    val remoteMessages = supabaseService.fetchMessagesFromSupabase(conversationId)
                    val me = db.userDao().getCurrentUserDirect()
                    val myUserId = me?.userId ?: "usr_self_101"
                    for (msg in remoteMessages) {
                        val processedMsg = msg.copy(
                            isOutgoing = (msg.senderId == myUserId || msg.senderId == "usr_self_101")
                        )
                        db.messageDao().insertMessage(processedMsg)
                    }
                } catch (e: Exception) {
                    // ignore network error
                }
                delay(10000)
            }
        }

        // 2. WebSocket Real-time listener
        if (com.example.data.SupabaseConfig.isConfigured()) {
            scope.launch {
                connectRealtimeWebSocket(conversationId)
            }
        }
    }

    private fun connectRealtimeWebSocket(conversationId: String) {
        try {
            val wsUrl = com.example.data.SupabaseConfig.url
                .replace("https://", "wss://")
                .replace("http://", "ws://")
                .trimEnd('/') + "/realtime/v1/websocket?apikey=${com.example.data.SupabaseConfig.key}&vsn=1.0.0"

            val request = okhttp3.Request.Builder()
                .url(wsUrl)
                .build()

            val client = okhttp3.OkHttpClient.Builder()
                .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                .build()

            activeWebSocket = client.newWebSocket(request, object : okhttp3.WebSocketListener() {
                override fun onOpen(webSocket: okhttp3.WebSocket, response: okhttp3.Response) {
                    android.util.Log.d("SupabaseRealtime", "WebSocket Opened successfully")
                    
                    // Subscribe to INSERT events and broadcast in public.messages
                    val joinPayload = JSONObject().apply {
                        put("topic", "realtime:public:messages")
                        put("event", "phx_join")
                        put("payload", JSONObject().apply {
                            put("config", JSONObject().apply {
                                put("broadcast", JSONObject().apply {
                                    put("self", false)
                                })
                                put("postgres_changes", JSONArray().apply {
                                    put(JSONObject().apply {
                                        put("event", "INSERT")
                                        put("schema", "public")
                                        put("table", "messages")
                                    })
                                    put(JSONObject().apply {
                                        put("event", "UPDATE")
                                        put("schema", "public")
                                        put("table", "messages")
                                    })
                                })
                            })
                        })
                        put("ref", "1")
                        put("join_ref", "1")
                    }
                    webSocket.send(joinPayload.toString())
                    startHeartbeat(webSocket)
                }

                override fun onMessage(webSocket: okhttp3.WebSocket, text: String) {
                    android.util.Log.d("SupabaseRealtime", "WebSocket Message: $text")
                    try {
                        val json = JSONObject(text)
                        val event = json.optString("event")
                        if (event == "postgres_changes") {
                            val payload = json.optJSONObject("payload")
                            if (payload != null) {
                                val data = payload.optJSONObject("data")
                                if (data != null) {
                                    val eventType = data.optString("eventType")
                                    if (eventType == "INSERT" || eventType == "UPDATE") {
                                        val newRecord = data.optJSONObject("new")
                                        if (newRecord != null) {
                                            val msgId = newRecord.optString("messageId", newRecord.optString("message_id", ""))
                                            val convId = newRecord.optString("conversationId", newRecord.optString("conversation_id", ""))
                                            val senderId = newRecord.optString("senderId", newRecord.optString("sender_id", ""))
                                            val msgText = newRecord.optString("text", "")
                                            val mediaUrl = newRecord.optString("mediaUrl", newRecord.optString("media_url", ""))
                                            val mediaType = newRecord.optString("mediaType", newRecord.optString("media_type", "NONE"))
                                            val timestamp = newRecord.optLong("timestamp", System.currentTimeMillis())
                                            val status = newRecord.optString("status", "SENT")

                                            scope.launch {
                                                val currentUserDirect = db.userDao().getCurrentUserDirect()
                                                val myId = currentUserDirect?.userId ?: "usr_self_101"
                                                val isOutgoing = senderId == myId || senderId == "usr_self_101"

                                                val messageEntity = MessageEntity(
                                                    messageId = msgId,
                                                    conversationId = convId,
                                                    senderId = senderId,
                                                    text = msgText,
                                                    mediaUrl = mediaUrl,
                                                    mediaType = mediaType,
                                                    timestamp = timestamp,
                                                    status = status,
                                                    isOutgoing = isOutgoing
                                                )
                                                db.messageDao().insertMessage(messageEntity)
                                                android.util.Log.d("SupabaseRealtime", "Inserted/Updated message: $msgId via Realtime (status: $status)")
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (event == "broadcast") {
                            val innerPayload = json.optJSONObject("payload")
                            if (innerPayload != null) {
                                val broadcastEvent = innerPayload.optString("event")
                                if (broadcastEvent == "typing") {
                                    val data = innerPayload.optJSONObject("payload")
                                    if (data != null) {
                                        val convId = data.optString("conversationId")
                                        val senderId = data.optString("userId")
                                        val isTyping = data.optBoolean("isTyping")

                                        scope.launch {
                                            val currentUserDirect = db.userDao().getCurrentUserDirect()
                                            val myId = currentUserDirect?.userId ?: ""
                                            if (senderId != myId) {
                                                db.conversationDao().updateTypingStatus(convId, isTyping)
                                                android.util.Log.d("SupabaseRealtime", "Updated conversation $convId typing status to $isTyping")
                                                
                                                // If typing is true, auto-expire typing after 5 seconds
                                                if (isTyping) {
                                                    val key = "${convId}_${senderId}"
                                                    typingJobs[key]?.cancel()
                                                    typingJobs[key] = scope.launch {
                                                        delay(5000)
                                                        db.conversationDao().updateTypingStatus(convId, false)
                                                        android.util.Log.d("SupabaseRealtime", "Auto-expired typing for $convId")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else if (broadcastEvent == "call_invite" || broadcastEvent == "call_accept" || 
                                           broadcastEvent == "call_reject" || broadcastEvent == "call_end" || 
                                           broadcastEvent == "video_frame" || broadcastEvent == "audio_frame") {
                                    val data = innerPayload.optJSONObject("payload")
                                    if (data != null) {
                                        val callId = data.optString("callId")
                                        val senderId = data.optString("senderId")
                                        val senderName = data.optString("senderName")
                                        val senderPhone = data.optString("senderPhone")
                                        
                                        scope.launch {
                                            val currentUserDirect = db.userDao().getCurrentUserDirect()
                                            val myId = currentUserDirect?.userId ?: ""
                                            if (senderId != myId) {
                                                when (broadcastEvent) {
                                                    "call_invite" -> {
                                                        val type = data.optString("type", "VOICE")
                                                        _incomingCallSignals.emit(CallSignal.Invite(callId, senderId, senderName, senderPhone, type))
                                                    }
                                                    "call_accept" -> {
                                                        _incomingCallSignals.emit(CallSignal.Accept(callId))
                                                    }
                                                    "call_reject" -> {
                                                        _incomingCallSignals.emit(CallSignal.Reject(callId))
                                                    }
                                                    "call_end" -> {
                                                        _incomingCallSignals.emit(CallSignal.End(callId))
                                                    }
                                                    "video_frame" -> {
                                                        val frame = data.optString("frame")
                                                        _incomingCallSignals.emit(CallSignal.VideoFrame(callId, senderId, frame))
                                                    }
                                                    "audio_frame" -> {
                                                        val audio = data.optString("audio")
                                                        _incomingCallSignals.emit(CallSignal.AudioFrame(callId, senderId, audio))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("SupabaseRealtime", "Error parsing WebSocket event message: ${e.message}")
                    }
                }

                override fun onFailure(webSocket: okhttp3.WebSocket, t: Throwable, response: okhttp3.Response?) {
                    android.util.Log.e("SupabaseRealtime", "WebSocket Failure: ${t.message}", t)
                }

                override fun onClosed(webSocket: okhttp3.WebSocket, code: Int, reason: String) {
                    android.util.Log.d("SupabaseRealtime", "WebSocket Closed: $reason")
                }
            })
        } catch (e: Exception) {
            android.util.Log.e("SupabaseRealtime", "Error connecting realtime WebSocket: ${e.message}")
        }
    }

    private fun startHeartbeat(webSocket: okhttp3.WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            var ref = 2
            while (true) {
                delay(25000)
                try {
                    val hb = JSONObject().apply {
                        put("topic", "phoenix")
                        put("event", "heartbeat")
                        put("payload", JSONObject())
                        put("ref", ref.toString())
                    }
                    webSocket.send(hb.toString())
                    ref++
                } catch (e: Exception) {
                    break
                }
            }
        }
    }

    fun sendTypingStatus(conversationId: String, isTyping: Boolean) {
        val ws = activeWebSocket ?: return
        scope.launch {
            try {
                val currentUserDirect = db.userDao().getCurrentUserDirect()
                val myId = currentUserDirect?.userId ?: ""
                
                val payload = JSONObject().apply {
                    put("topic", "realtime:public:messages")
                    put("event", "broadcast")
                    put("payload", JSONObject().apply {
                        put("type", "broadcast")
                        put("event", "typing")
                        put("payload", JSONObject().apply {
                            put("conversationId", conversationId)
                            put("userId", myId)
                            put("isTyping", isTyping)
                        })
                    })
                    put("ref", System.currentTimeMillis().toString())
                    put("join_ref", "1")
                }
                ws.send(payload.toString())
                android.util.Log.d("SupabaseRealtime", "Sent typing broadcast: isTyping=$isTyping")
            } catch (e: Exception) {
                android.util.Log.e("SupabaseRealtime", "Error sending typing broadcast: ${e.message}")
            }
        }
    }

    fun sendCallSignal(callId: String, eventType: String, extraData: JSONObject? = null) {
        val ws = activeWebSocket ?: return
        scope.launch {
            try {
                val currentUserDirect = db.userDao().getCurrentUserDirect()
                val myId = currentUserDirect?.userId ?: ""
                val myName = currentUserDirect?.name ?: "Yaga User"
                val myPhone = currentUserDirect?.phone ?: ""
                
                val payload = JSONObject().apply {
                    put("topic", "realtime:public:messages")
                    put("event", "broadcast")
                    put("payload", JSONObject().apply {
                        put("type", "broadcast")
                        put("event", eventType)
                        put("payload", JSONObject().apply {
                            put("callId", callId)
                            put("senderId", myId)
                            put("senderName", myName)
                            put("senderPhone", myPhone)
                            extraData?.let { extra ->
                                val keys = extra.keys()
                                while (keys.hasNext()) {
                                    val key = keys.next()
                                    put(key, extra.get(key))
                                }
                            }
                        })
                    })
                    put("ref", System.currentTimeMillis().toString())
                    put("join_ref", "1")
                }
                ws.send(payload.toString())
                if (eventType != "video_frame" && eventType != "audio_frame") {
                    android.util.Log.d("SupabaseRealtime", "Sent call signal: $eventType for call $callId")
                }
            } catch (e: Exception) {
                android.util.Log.e("SupabaseRealtime", "Error sending call signal: ${e.message}")
            }
        }
    }

    fun stopRealtimeSync() {
        activePollingJob?.cancel()
        activePollingJob = null
        heartbeatJob?.cancel()
        heartbeatJob = null
        typingJobs.values.forEach { it.cancel() }
        typingJobs.clear()
        try {
            activeWebSocket?.close(1000, "Normal closure")
        } catch (e: Exception) {
            // ignore
        }
        activeWebSocket = null
    }

    fun getMessagesForConversation(conversationId: String): Flow<List<MessageEntity>> {
        startRealtimeSyncForConversation(conversationId)
        return db.messageDao().getMessagesForConversation(conversationId)
    }

    fun getCachedChatsForConversation(conversationId: String): Flow<List<LocalChatEntity>> {
        return db.localChatDao().getCachedChatsForConversation(conversationId)
    }

    suspend fun sendMessage(conversationId: String, text: String, mediaUrl: String = "", mediaType: String = "NONE") {
        val msgId = UUID.randomUUID().toString()
        val user = db.userDao().getCurrentUserDirect()
        val senderId = user?.userId ?: "usr_self_101"
        val timestamp = System.currentTimeMillis()

        // 1. Immediately insert locally into Room DB with SENDING status
        val message = MessageEntity(
            messageId = msgId,
            conversationId = conversationId,
            senderId = senderId,
            text = text,
            mediaUrl = mediaUrl,
            mediaType = mediaType,
            timestamp = timestamp,
            status = "SENDING",
            isOutgoing = true
        )
        db.messageDao().insertMessage(message)

        // Cache message in LocalChatEntity for offline-first chat caching with PENDING sync status
        val localChat = LocalChatEntity(
            chatId = msgId,
            conversationId = conversationId,
            senderId = senderId,
            messageText = text,
            mediaUrl = mediaUrl,
            mediaType = mediaType,
            timestamp = timestamp,
            isSynced = false,
            syncStatus = "PENDING",
            isOutgoing = true
        )
        db.localChatDao().insertChat(localChat)

        db.conversationDao().updateLastMessage(conversationId, text, timestamp)

        // 2. Trigger async background upload and sync to Supabase
        scope.launch {
            processPendingMessage(message)
        }
    }

    suspend fun syncPendingMessages() {
        val pendingMessages = db.messageDao().getPendingSendingMessages()
        for (msg in pendingMessages) {
            processPendingMessage(msg)
        }
    }

    private suspend fun processPendingMessage(message: MessageEntity): Boolean {
        var finalMediaUrl = message.mediaUrl
        val mediaType = message.mediaType

        // 1. Upload media if local file
        if (finalMediaUrl.isNotBlank() && !finalMediaUrl.startsWith("http")) {
            try {
                val file = java.io.File(finalMediaUrl)
                if (file.exists()) {
                    val bytes = file.readBytes()
                    val mimeType = when (mediaType) {
                        "IMAGE" -> "image/jpeg"
                        "VIDEO" -> "video/mp4"
                        "AUDIO" -> "audio/mp4"
                        "PRODUCT" -> "image/jpeg"
                        else -> "application/octet-stream"
                    }
                    val path = "${mediaType.lowercase()}_${System.currentTimeMillis()}_${file.name}"
                    val uploadedUrl = supabaseService.uploadToStorageBucket("media_uploads", path, bytes, mimeType)
                    if (uploadedUrl != null) {
                        finalMediaUrl = uploadedUrl
                    } else {
                        // Media upload failed (offline or network bad)
                        return false
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("YagaRepository", "Error uploading media in offline queue: ${e.message}")
                return false
            }
        }

        // 2. Sync to Supabase
        val conv = db.conversationDao().getConversationById(message.conversationId)
        if (conv != null) {
            supabaseService.sendConversationToSupabase(conv)
        }
        val messageToSync = message.copy(mediaUrl = finalMediaUrl, status = "SENT")
        val success = supabaseService.sendMessageToSupabase(messageToSync, conv)

        if (success) {
            db.messageDao().updateMessageStatusAndMediaUrl(message.messageId, "SENT", finalMediaUrl)
            db.localChatDao().updateSyncStatusAndMediaUrl(message.messageId, "SYNCED", true, finalMediaUrl)
            return true
        } else {
            return false
        }
    }

    suspend fun searchUsers(query: String): List<UserEntity> {
        return supabaseService.searchUsersFromSupabase(query)
    }

    suspend fun syncContacts(contacts: List<String>): List<UserEntity> {
        return supabaseService.syncContactsFromSupabase(contacts)
    }

    suspend fun recordCallMessage(call: CallLogEntity) {
        val me = db.userDao().getCurrentUserDirect()
        val myPhone = me?.phone ?: ""
        val myId = me?.userId ?: "usr_self_101"

        var conv = db.conversationDao().getConversationByParticipantPhoneDirect(call.participantPhone)
        if (conv == null) {
            conv = db.conversationDao().getConversationByParticipantDirect(call.participantId)
        }
        val conversationId = conv?.conversationId ?: getDeterministicConversationId(myPhone, call.participantPhone, myId, call.participantId)

        if (conv == null) {
            val newConv = ConversationEntity(
                conversationId = conversationId,
                participantId = call.participantId,
                participantName = call.participantName,
                participantPhone = call.participantPhone,
                lastMessage = "",
                lastMessageTime = call.timestamp
            )
            db.conversationDao().insertConversation(newConv)
        }

        val callTypeName = if (call.type == "VIDEO") "Video Call" else "Voice Call"
        val text = when (call.direction) {
            "MISSED" -> "Missed $callTypeName"
            else -> {
                val mins = call.durationSeconds / 60
                val secs = call.durationSeconds % 60
                val durStr = if (mins > 0) "${mins}m ${secs}s" else "${secs}s"
                "$callTypeName ($durStr)"
            }
        }

        val msgId = UUID.randomUUID().toString()
        val isOutgoing = call.direction == "OUTGOING"
        val senderId = if (isOutgoing) myId else call.participantId

        val message = MessageEntity(
            messageId = msgId,
            conversationId = conversationId,
            senderId = senderId,
            text = text,
            mediaUrl = "",
            mediaType = "CALL",
            timestamp = call.timestamp,
            status = "READ",
            isOutgoing = isOutgoing
        )
        db.messageDao().insertMessage(message)

        val localChat = LocalChatEntity(
            chatId = msgId,
            conversationId = conversationId,
            senderId = senderId,
            messageText = text,
            mediaUrl = "",
            mediaType = "CALL",
            timestamp = call.timestamp,
            isSynced = true,
            syncStatus = "SYNCED",
            isOutgoing = isOutgoing
        )
        db.localChatDao().insertChat(localChat)
        db.conversationDao().updateLastMessage(conversationId, text, call.timestamp)

        scope.launch {
            val c = db.conversationDao().getConversationById(conversationId)
            if (c != null) {
                supabaseService.sendConversationToSupabase(c)
            }
            supabaseService.sendMessageToSupabase(message, c)
        }
    }

    suspend fun markConversationRead(conversationId: String) {
        db.conversationDao().resetUnreadCount(conversationId)
        db.messageDao().markMessagesAsReadForConversation(conversationId)
        scope.launch {
            val user = db.userDao().getCurrentUserDirect()
            val userId = user?.userId ?: "usr_self_101"
            supabaseService.markMessagesAsReadInSupabase(conversationId, userId)
        }
    }

    // Friend Request Actions
    suspend fun sendFriendRequest(phone: String, name: String) {
        val currentUser = db.userDao().getCurrentUserDirect()
        val senderId = currentUser?.userId ?: "usr_self_101"
        val senderName = currentUser?.name ?: "User"
        val senderPhone = currentUser?.phone ?: ""

        val cleanSenderPhone = senderPhone.filter { it.isDigit() }
        val cleanRecipientPhone = phone.filter { it.isDigit() }
        if (cleanSenderPhone.isBlank() || cleanRecipientPhone.isBlank()) return

        val req = FriendRequestEntity(
            requestId = "req_from_${cleanSenderPhone}_to_${cleanRecipientPhone}",
            senderId = senderId,
            senderName = senderName,
            senderPhone = senderPhone,
            recipientPhone = phone,
            isOutgoing = true,
            senderAvatar = name, // Use avatar field to cache the recipient's name locally
            status = "PENDING",
            timestamp = System.currentTimeMillis()
        )
        db.friendRequestDao().insertRequest(req)
        scope.launch {
            supabaseService.sendFriendRequestToSupabase(req)
        }
    }

    private fun getDeterministicConversationId(phoneA: String, phoneB: String, idA: String, idB: String): String {
        val digitsA = phoneA.filter { it.isDigit() }
        val digitsB = phoneB.filter { it.isDigit() }
        if (digitsA.isNotEmpty() && digitsB.isNotEmpty()) {
            val sorted = listOf(digitsA, digitsB).sorted()
            return "conv_" + sorted[0] + "_" + sorted[1]
        }
        val sortedIds = listOf(idA, idB).sorted()
        return "conv_" + sortedIds[0] + "_" + sortedIds[1]
    }

    suspend fun respondFriendRequest(requestId: String, status: String) {
        db.friendRequestDao().updateStatus(requestId, status)
        scope.launch {
            supabaseService.updateFriendRequestStatusOnSupabase(requestId, status)
        }
        if (status == "ACCEPTED") {
            val req = db.friendRequestDao().getRequestByIdDirect(requestId)
            if (req != null) {
                val participantId = req.senderId
                val participantName = req.senderName
                val participantPhone = req.senderPhone
                val participantAvatar = req.senderAvatar

                val me = db.userDao().getCurrentUserDirect()
                val myPhone = me?.phone ?: ""
                val myId = me?.userId ?: "usr_self_101"

                val convId = getDeterministicConversationId(myPhone, participantPhone, myId, participantId)
                val existing = db.conversationDao().getConversationById(convId)
                if (existing == null) {
                    val conv = ConversationEntity(
                        conversationId = convId,
                        participantId = participantId,
                        participantName = participantName,
                        participantPhone = participantPhone,
                        participantAvatar = participantAvatar,
                        lastMessage = "You are now connected on Yaga!",
                        lastMessageTime = System.currentTimeMillis()
                    )
                    db.conversationDao().insertConversation(conv)
                }
            }
        }
    }

    suspend fun syncFriendRequests(myPhone: String) {
        val cleanMyPhone = myPhone.filter { it.isDigit() }
        if (cleanMyPhone.isBlank()) return

        val me = db.userDao().getCurrentUserDirect()
        val myId = me?.userId ?: "usr_self_101"

        // 1. Fetch Inbound Friend Requests (sent to me)
        try {
            val inbound = supabaseService.fetchFriendRequestsFromSupabase("requestId=like.*_to_$cleanMyPhone")
            for (req in inbound) {
                val processedReq = req.copy(recipientPhone = myPhone, isOutgoing = false)
                db.friendRequestDao().insertRequest(processedReq)

                if (processedReq.status == "ACCEPTED") {
                    val convId = getDeterministicConversationId(myPhone, processedReq.senderPhone, myId, processedReq.senderId)
                    val existing = db.conversationDao().getConversationById(convId)
                    if (existing == null) {
                        val conv = ConversationEntity(
                            conversationId = convId,
                            participantId = processedReq.senderId,
                            participantName = processedReq.senderName,
                            participantPhone = processedReq.senderPhone,
                            lastMessage = "You are now connected on Yaga!",
                            lastMessageTime = System.currentTimeMillis()
                        )
                        db.conversationDao().insertConversation(conv)
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("YagaRepository", "Error syncing inbound friend requests: ${e.message}")
        }

        // 2. Fetch Outbound Friend Requests (sent by me)
        try {
            val outbound = supabaseService.fetchFriendRequestsFromSupabase("requestId=like.req_from_${cleanMyPhone}_to_*")
            for (req in outbound) {
                var recipientPhone = ""
                if (req.requestId.startsWith("req_from_") && req.requestId.contains("_to_")) {
                    val parts = req.requestId.split("_to_")
                    if (parts.size == 2) {
                        recipientPhone = parts[1]
                    }
                }
                
                // Retrieve cached recipient name
                val localReq = db.friendRequestDao().getRequestByIdDirect(req.requestId)
                val cachedRecipientName = localReq?.senderAvatar ?: ""

                val processedReq = req.copy(
                    recipientPhone = recipientPhone, 
                    isOutgoing = true,
                    senderAvatar = cachedRecipientName
                )
                db.friendRequestDao().insertRequest(processedReq)

                if (processedReq.status == "ACCEPTED") {
                    val participantId = "usr_phone_" + processedReq.recipientPhone.filter { it.isDigit() }
                    val convId = getDeterministicConversationId(myPhone, processedReq.recipientPhone, myId, participantId)
                    val existing = db.conversationDao().getConversationById(convId)
                    if (existing == null) {
                        var resolvedName = cachedRecipientName
                        if (resolvedName.isBlank()) {
                            val user = supabaseService.fetchUserByPhoneFromSupabase(processedReq.recipientPhone)
                            if (user != null && user.name.isNotBlank() && !user.name.startsWith("Friend (")) {
                                resolvedName = user.name
                            }
                        }
                        if (resolvedName.isBlank()) {
                            resolvedName = "Friend (" + processedReq.recipientPhone.takeLast(4) + ")"
                        }

                        val conv = ConversationEntity(
                            conversationId = convId,
                            participantId = participantId,
                            participantName = resolvedName,
                            participantPhone = processedReq.recipientPhone,
                            lastMessage = "You are now connected on Yaga!",
                            lastMessageTime = System.currentTimeMillis()
                        )
                        db.conversationDao().insertConversation(conv)
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("YagaRepository", "Error syncing outbound friend requests: ${e.message}")
        }
    }

    suspend fun syncPresenceOfConversations() {
        try {
            val conversations = db.conversationDao().getAllConversationsDirect()
            val phones = conversations.map { it.participantPhone }.filter { it.isNotBlank() }
            if (phones.isNotEmpty()) {
                val presenceMap = supabaseService.fetchUsersPresenceFromSupabase(phones)
                for ((phone, isOnline) in presenceMap) {
                    db.conversationDao().updateOnlineStatusByPhone(phone, isOnline)
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("YagaRepository", "Error syncing presence: ${e.message}")
        }
    }

    suspend fun syncConversationParticipantNames() {
        try {
            val conversations = db.conversationDao().getAllConversationsDirect()
            for (conv in conversations) {
                if (conv.participantName.startsWith("Friend (") || conv.participantName.isBlank() || conv.participantName == "User") {
                    val phone = conv.participantPhone
                    if (phone.isNotBlank()) {
                        val user = supabaseService.fetchUserByPhoneFromSupabase(phone)
                        if (user != null && user.name.isNotBlank() && user.name != "User" && !user.name.startsWith("Friend (")) {
                            db.conversationDao().insertConversation(conv.copy(participantName = user.name))
                        } else if (user != null && user.name.isNotBlank() && conv.participantName != user.name) {
                            db.conversationDao().insertConversation(conv.copy(participantName = user.name))
                        }
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("YagaRepository", "Error syncing participant names: ${e.message}")
        }
    }

    suspend fun syncAllMessages() {
        try {
            val conversations = db.conversationDao().getAllConversationsDirect()
            val me = db.userDao().getCurrentUserDirect()
            val myUserId = me?.userId ?: "usr_self_101"
            for (conv in conversations) {
                val remoteMessages = supabaseService.fetchMessagesFromSupabase(conv.conversationId)
                var hasNew = false
                for (msg in remoteMessages) {
                    val localMsg = db.messageDao().getMessageByIdDirect(msg.messageId)
                    if (localMsg == null) {
                        // Insert new message
                        val processedMsg = msg.copy(
                            isOutgoing = (msg.senderId == myUserId || msg.senderId == "usr_self_101")
                        )
                        db.messageDao().insertMessage(processedMsg)
                        hasNew = true
                        
                        // Increment unread count if it's incoming
                        if (!processedMsg.isOutgoing) {
                            db.conversationDao().incrementUnreadCount(conv.conversationId)
                        }
                    }
                }
                
                if (hasNew && remoteMessages.isNotEmpty()) {
                    val latest = remoteMessages.maxByOrNull { it.timestamp }
                    if (latest != null) {
                        db.conversationDao().updateLastMessage(
                            conv.conversationId, 
                            latest.text, 
                            latest.timestamp
                        )
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("YagaRepository", "Error syncing all messages: ${e.message}")
        }
    }

    // Marketplace Actions
    suspend fun createProduct(
        title: String,
        description: String,
        price: Double,
        category: String,
        location: String
    ) {
        val user = db.userDao().getCurrentUserDirect()
        val prod = ProductEntity(
            productId = "prod_" + System.currentTimeMillis(),
            sellerId = user?.userId ?: "usr_self_101",
            sellerName = if (user?.accountType == "BUSINESS") user.businessName else user?.name ?: "Verified Seller",
            sellerPhone = user?.phone ?: "+257 79 123 456",
            title = title,
            description = description,
            price = price,
            category = category,
            location = location
        )
        db.productDao().insertProduct(prod)
    }

    suspend fun placeOrder(product: ProductEntity) {
        val user = db.userDao().getCurrentUserDirect()
        val order = OrderEntity(
            orderId = "ord_" + System.currentTimeMillis(),
            productId = product.productId,
            productTitle = product.title,
            productPrice = product.price,
            buyerId = user?.userId ?: "usr_self_101",
            sellerId = product.sellerId,
            sellerName = product.sellerName,
            status = "PENDING"
        )
        db.orderDao().insertOrder(order)

        // Also start/open conversation for inquiry
        val conv = ConversationEntity(
            conversationId = "conv_order_" + product.productId,
            participantId = product.sellerId,
            participantName = product.sellerName,
            participantPhone = product.sellerPhone,
            lastMessage = "Order inquiry placed for '${product.title}' (${product.price.toInt()} ${product.currency})",
            lastMessageTime = System.currentTimeMillis()
        )
        db.conversationDao().insertConversation(conv)
        db.messageDao().insertMessage(
            MessageEntity(
                messageId = UUID.randomUUID().toString(),
                conversationId = conv.conversationId,
                senderId = user?.userId ?: "usr_self_101",
                text = "Hi ${product.sellerName}, I just placed an order/inquiry for '${product.title}'. Is it ready for pickup/delivery?",
                timestamp = System.currentTimeMillis(),
                status = "SENT",
                isOutgoing = true
            )
        )
    }

    // Story Actions
    suspend fun postStory(caption: String) {
        val user = db.userDao().getCurrentUserDirect()
        val story = StoryEntity(
            storyId = "st_" + System.currentTimeMillis(),
            userId = user?.userId ?: "usr_self_101",
            userName = user?.name ?: "You",
            caption = caption,
            viewsCount = 1,
            isMyStory = true
        )
        db.storyDao().insertStory(story)
    }

    suspend fun viewStory(storyId: String) {
        db.storyDao().incrementViewCount(storyId)
    }

    // Group Chat Actions
    suspend fun createGroupConversation(
        title: String,
        description: String,
        selectedFriends: List<FriendRequestEntity>,
        extraPhones: List<String>
    ): ConversationEntity {
        val user = db.userDao().getCurrentUserDirect()
        val myPhone = user?.phone ?: "+250 788 000 000"
        val myName = user?.name ?: "Admin"
        val myId = user?.userId ?: "usr_self_101"

        val groupConvId = "group_" + System.currentTimeMillis()

        val memberList = mutableSetOf<String>()
        memberList.add(myPhone)
        for (friend in selectedFriends) {
            val phone = if (friend.isOutgoing) friend.recipientPhone else friend.senderPhone
            if (phone.isNotBlank()) memberList.add(phone)
        }
        for (p in extraPhones) {
            if (p.isNotBlank()) memberList.add(p)
        }

        val memberIdsStr = memberList.joinToString(",")
        val adminIdsStr = myPhone

        val groupConv = ConversationEntity(
            conversationId = groupConvId,
            participantId = "group_admin",
            participantName = title,
            participantPhone = "",
            lastMessage = "Group '$title' created by $myName",
            lastMessageTime = System.currentTimeMillis(),
            isGroup = true,
            groupTitle = title,
            groupDescription = description,
            adminIds = adminIdsStr,
            memberIds = memberIdsStr,
            memberCount = memberList.size
        )

        db.conversationDao().insertConversation(groupConv)

        val welcomeMsg = MessageEntity(
            messageId = UUID.randomUUID().toString(),
            conversationId = groupConvId,
            senderId = myId,
            text = "Group '$title' created. Welcome everyone! 🇧🇮✨",
            timestamp = System.currentTimeMillis(),
            status = "SENT",
            isOutgoing = true
        )
        db.messageDao().insertMessage(welcomeMsg)

        scope.launch {
            supabaseService.sendConversationToSupabase(groupConv)
            supabaseService.sendMessageToSupabase(welcomeMsg, groupConv)
        }

        return groupConv
    }

    suspend fun updateGroupMembers(
        conversationId: String,
        memberIds: String,
        adminIds: String,
        count: Int
    ) {
        db.conversationDao().updateGroupMembers(conversationId, memberIds, adminIds, count)
    }

    suspend fun updateGroupDetails(
        conversationId: String,
        title: String,
        description: String
    ) {
        db.conversationDao().updateGroupDetails(conversationId, title, description)
    }
}
