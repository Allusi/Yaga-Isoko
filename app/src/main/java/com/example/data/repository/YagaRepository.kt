package com.example.data.repository

import com.example.data.local.AppDatabase
import com.example.data.local.entity.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.example.data.StorageUploadResult
import com.example.data.SupabaseService
import com.example.ui.screens.updates.ChannelComment
import com.example.ui.screens.updates.ChannelPost
import com.example.ui.screens.updates.MarketChannel
import com.example.util.MediaCacheUtils
import com.example.util.MediaTransferState
import java.util.UUID
import org.json.JSONObject
import org.json.JSONArray

sealed class CallSignal {
    data class Invite(
        val callId: String,
        val senderId: String,
        val senderName: String,
        val senderPhone: String,
        val type: String,
        val roomName: String = "",
        val isGroup: Boolean = false,
        val conversationId: String = "",
        val memberPhones: List<String> = emptyList()
    ) : CallSignal()
    data class Accept(val callId: String) : CallSignal()
    data class Reject(val callId: String) : CallSignal()
    data class End(val callId: String) : CallSignal()
    data class UpgradeToSfu(val callId: String, val senderId: String, val roomName: String) : CallSignal()
    data class VideoFrame(val callId: String, val senderId: String, val base64Frame: String) : CallSignal()
    data class AudioFrame(val callId: String, val senderId: String, val base64Audio: String) : CallSignal()
    data class WebRtcOffer(val callId: String, val senderId: String, val sdp: String) : CallSignal()
    data class WebRtcAnswer(val callId: String, val senderId: String, val sdp: String) : CallSignal()
    data class WebRtcIce(val callId: String, val senderId: String, val sdpMid: String, val sdpMLineIndex: Int, val candidate: String) : CallSignal()
    data class MediaState(val callId: String, val senderId: String, val isCameraOn: Boolean, val isMuted: Boolean) : CallSignal()
    data class Reaction(val callId: String, val senderId: String, val emoji: String) : CallSignal()
}

class YagaRepository(
    private val db: AppDatabase,
    private val supabaseService: SupabaseService = SupabaseService()
) {
    private val scope = CoroutineScope(Dispatchers.IO)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val callSignalDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val syncPendingMutex = Mutex()
    private val inFlightPendingMessageIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val inFlightDownloadMessageIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val failedAttemptsByMessageId = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val retryAfterMillisByMessageId = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val permanentFailedMessageIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val cancelledUploadMessageIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private val _mediaTransfers = MutableStateFlow<Map<String, MediaTransferState>>(emptyMap())
    val mediaTransfers: StateFlow<Map<String, MediaTransferState>> = _mediaTransfers.asStateFlow()

    private fun updateMediaTransfer(messageId: String, state: MediaTransferState) {
        _mediaTransfers.update { current ->
            if (state is MediaTransferState.Idle) current - messageId else current + (messageId to state)
        }
    }

    private fun safeAppContext(): android.content.Context? {
        return try {
            com.example.YagaApplication.instance
        } catch (_: Throwable) {
            null
        }
    }

    init {
        com.example.data.SupabaseConfig.onNetworkAvailableCallback = {
            scope.launch {
                try {
                    syncPendingMessages()
                    reconnectRealtimeIfNeeded()
                    syncPresenceOfConversations(forceRetry = true)
                } catch (_: Exception) {
                }
            }
        }
        // Automatic sync loop for queued offline/pending outgoing messages
        scope.launch {
            while (isActive) {
                try {
                    if (com.example.data.SupabaseConfig.isNetworkAvailable()) {
                        val pending = db.messageDao().getPendingSendingMessages()
                        if (pending.isNotEmpty()) {
                            syncPendingMessages()
                        }
                    }
                } catch (_: Exception) {
                    // Ignore transient network errors
                }
                delay(4000)
            }
        }
        scope.launch {
            while (isActive) {
                try {
                    if (com.example.data.SupabaseConfig.canAttemptSupabaseCall()) {
                        syncStoriesFromSupabase()
                    }
                } catch (e: Exception) {
                    // Ignore
                }
                delay(30000) // Poll stories every 30s
            }
        }
        scope.launch {
            seedDefaultProductsIfEmpty()
        }
        scope.launch {
            try {
                db.conversationDao().resetAllOnlineStatuses()
                if (com.example.data.SupabaseConfig.canAttemptSupabaseCall()) {
                    syncPresenceOfConversations(forceRetry = true)
                }
            } catch (e: Exception) {
                // Ignore
            }
        }
    }

    private val _incomingCallSignals = MutableSharedFlow<CallSignal>(extraBufferCapacity = 128)
    val incomingCallSignals: SharedFlow<CallSignal> = _incomingCallSignals.asSharedFlow()

    val currentUser: Flow<UserEntity?> = db.userDao().getCurrentUser()
    val friendRequests: Flow<List<FriendRequestEntity>> = db.friendRequestDao().getAllRequests()
    val conversations: Flow<List<ConversationEntity>> = db.conversationDao().getAllConversations()
    val products: Flow<List<ProductEntity>> = db.productDao().getAllProducts()
    val orders: Flow<List<OrderEntity>> = db.orderDao().getAllOrders()
    val gifts: Flow<List<GiftEntity>> = db.giftDao().getAllGifts()
    val activeStories: Flow<List<StoryEntity>> = db.storyDao().getActiveStories()
    val callLogs: Flow<List<CallLogEntity>> = db.callLogDao().getAllCallLogs()

    private val initializedGiftUsers = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val pendingStorySyncIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val _remoteChannels = MutableStateFlow<List<MarketChannel>>(emptyList())
    val remoteChannels: StateFlow<List<MarketChannel>> = _remoteChannels.asStateFlow()

    private val _remoteChannelPosts = MutableStateFlow<List<ChannelPost>>(emptyList())
    val remoteChannelPosts: StateFlow<List<ChannelPost>> = _remoteChannelPosts.asStateFlow()

    private val _remoteChannelComments = MutableStateFlow<Map<String, List<ChannelComment>>>(emptyMap())
    val remoteChannelComments: StateFlow<Map<String, List<ChannelComment>>> = _remoteChannelComments.asStateFlow()

    private val _lastUpdatesSyncTimeMs = MutableStateFlow(0L)
    val lastUpdatesSyncTimeMs: StateFlow<Long> = _lastUpdatesSyncTimeMs.asStateFlow()

    private val sessionEpoch = java.util.concurrent.atomic.AtomicLong(0L)
    @Volatile
    private var isSessionCleared = false

    suspend fun insertCallLog(log: CallLogEntity) = withContext(Dispatchers.IO) {
        db.callLogDao().insertCallLog(log)
    }

    suspend fun deleteCallLog(log: CallLogEntity) = withContext(Dispatchers.IO) {
        db.callLogDao().deleteCallLog(log)
    }

    suspend fun clearAllCallLogs() = withContext(Dispatchers.IO) {
        db.callLogDao().clearAllCallLogs()
    }

    suspend fun getCurrentUserDirect(): UserEntity? = db.userDao().getCurrentUserDirect()

    suspend fun saveUser(user: UserEntity, isNewLogin: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (isNewLogin) {
            isSessionCleared = false
            sessionEpoch.incrementAndGet()
            clearSessionNotificationState()
            db.userDao().clearUsers()
            startGlobalRealtimeSync()
        }
        db.userDao().insertUser(user)
        supabaseService.syncUserToSupabase(user, forceRetry = isNewLogin)
    }

    suspend fun syncUserToSupabase(user: UserEntity, forceRetry: Boolean = false): Boolean {
        return supabaseService.syncUserToSupabase(user, forceRetry)
    }

    suspend fun updateChatWallpaper(color: String, pattern: String) = withContext(Dispatchers.IO) {
        val user = db.userDao().getCurrentUserDirect() ?: return@withContext
        val updatedUser = user.copy(chatWallpaperColor = color, chatWallpaperPattern = pattern)
        db.userDao().updateUser(updatedUser)
        supabaseService.syncUserToSupabase(updatedUser)
    }

    fun getSellerProfileFlow(userId: String): Flow<SellerProfileEntity?> {
        return db.sellerProfileDao().getSellerProfileFlow(userId)
    }

    suspend fun getSellerProfileDirect(userId: String): SellerProfileEntity? = withContext(Dispatchers.IO) {
        return@withContext db.sellerProfileDao().getSellerProfileDirect(userId)
    }

    suspend fun saveSellerProfile(profile: SellerProfileEntity) = withContext(Dispatchers.IO) {
        db.sellerProfileDao().insertOrUpdate(profile)
    }

    suspend fun syncSellerProfileToSupabase(profile: SellerProfileEntity, forceRetry: Boolean = false): Boolean {
        return supabaseService.syncSellerProfileToSupabase(profile, forceRetry = forceRetry)
    }

    suspend fun uploadStoreLogoToSupabase(userId: String, bytes: ByteArray, mimeType: String = "image/jpeg"): String? {
        val path = "store_logo_${userId}_${System.currentTimeMillis()}.jpg"
        return supabaseService.uploadToStorageBucket("media_uploads", path, bytes, mimeType)
            ?: supabaseService.uploadToStorageBucket("avatars", path, bytes, mimeType)
    }

    suspend fun fetchSellerProfileAndSync(
        userId: String,
        authUserId: String? = null,
        forceRetry: Boolean = false
    ): SellerProfileEntity? = withContext(Dispatchers.IO) {
        try {
            val remote = supabaseService.fetchSellerProfileFromSupabase(
                userId = userId,
                authUserId = authUserId,
                forceRetry = forceRetry
            )
            if (remote != null) {
                val normalized = if (remote.userId != userId) remote.copy(userId = userId) else remote
                db.sellerProfileDao().insertOrUpdate(normalized)
                return@withContext normalized
            }
        } catch (e: Exception) {
            android.util.Log.e("YagaRepository", "Error fetching seller profile from Supabase: ${e.message}")
        }
        return@withContext db.sellerProfileDao().getSellerProfileDirect(userId)
    }

    suspend fun fetchAllSellerProfilesFromSupabase(limit: Int = 80): List<SellerProfileEntity> = withContext(Dispatchers.IO) {
        val remote = try {
            supabaseService.fetchAllSellerProfilesFromSupabase(limit)
        } catch (e: Exception) {
            android.util.Log.w("YagaRepository", "Error fetching seller directory: ${e.message}")
            emptyList()
        }
        val localCurrent = db.sellerProfileDao().getCurrentSellerProfileDirect()
        if (localCurrent != null && remote.none { it.sellerId == localCurrent.sellerId || it.userId == localCurrent.userId }) {
            listOf(localCurrent) + remote
        } else {
            remote
        }
    }

    suspend fun getDirectAllProducts(): List<ProductEntity> = withContext(Dispatchers.IO) {
        db.productDao().getDirectAllProducts()
    }

    suspend fun openDirectShopConversation(
        sellerId: String,
        ownerUserId: String,
        storeName: String,
        storePhone: String,
        storeLogoUrl: String
    ): String = withContext(Dispatchers.IO) {
        val targetUserId = ownerUserId.ifBlank { sellerId }
        val shopUser = UserEntity(
            userId = targetUserId,
            name = storeName.ifBlank { "Isoko Shop" },
            phone = storePhone,
            avatarUrl = storeLogoUrl,
            accountType = "BUSINESS",
            businessName = storeName
        )
        openOrCreateDirectConversation(shopUser)
    }

    suspend fun signUpWithSupabaseAuth(
        email: String,
        pass: String,
        name: String = "",
        phone: String = ""
    ): com.example.data.SupabaseAuthResult {
        return supabaseService.signUpWithSupabaseAuth(email, pass, name, phone)
    }

    suspend fun signInWithSupabaseAuth(
        email: String,
        pass: String
    ): com.example.data.SupabaseAuthResult {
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

    data class ContactProfileDetails(
        val user: UserEntity? = null,
        val sellerProfile: SellerProfileEntity? = null,
        val wishlistProductIds: List<String> = emptyList()
    )

    suspend fun fetchContactProfileDetails(participantId: String, phone: String): ContactProfileDetails = withContext(Dispatchers.IO) {
        val cleanPhone = phone.trim()
        val fetchedUser = try {
            when {
                cleanPhone.isNotBlank() && !cleanPhone.equals("No phone number", ignoreCase = true) ->
                    supabaseService.fetchUserByPhoneFromSupabase(cleanPhone)
                        ?: if (participantId.isNotBlank()) supabaseService.fetchUserByIdFromSupabase(participantId) else null
                participantId.isNotBlank() ->
                    supabaseService.fetchUserByIdFromSupabase(participantId)
                else -> null
            }
        } catch (_: Exception) {
            null
        }

        val resolvedUserId = fetchedUser?.userId?.takeIf { it.isNotBlank() } ?: participantId
        val sellerProfile = if (resolvedUserId.isNotBlank()) {
            try {
                supabaseService.fetchSellerProfileFromSupabase(
                    userId = resolvedUserId,
                    authUserId = resolvedUserId
                ) ?: db.sellerProfileDao().getSellerProfileDirect(resolvedUserId)
            } catch (_: Exception) {
                db.sellerProfileDao().getSellerProfileDirect(resolvedUserId)
            }
        } else null

        val wishlist = if (resolvedUserId.isNotBlank()) {
            try {
                supabaseService.fetchWishlistFromSupabase(resolvedUserId)
            } catch (_: Exception) {
                emptyList()
            }
        } else emptyList()

        ContactProfileDetails(
            user = fetchedUser,
            sellerProfile = sellerProfile,
            wishlistProductIds = wishlist
        )
    }

    suspend fun uploadUserAvatarToSupabase(userId: String, bytes: ByteArray, mimeType: String = "image/jpeg"): String? {
        val path = "avatar_$userId.jpg"
        return supabaseService.uploadToStorageBucket("avatars", path, bytes, mimeType)
    }

    suspend fun syncPendingSellerProfileBeforeLogout(pendingUserId: String?) = withContext(Dispatchers.IO) {
        if (pendingUserId.isNullOrBlank()) return@withContext
        try {
            val localProfile = db.sellerProfileDao().getSellerProfileDirect(pendingUserId)
                ?: db.sellerProfileDao().getCurrentSellerProfileDirect()
            if (localProfile != null && com.example.data.SupabaseConfig.canAttemptSupabaseCall(forceRetry = true)) {
                kotlinx.coroutines.withTimeoutOrNull(2500L) {
                    supabaseService.syncSellerProfileToSupabase(localProfile, forceRetry = true)
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("YagaRepository", "Skipping pre-logout seller profile sync: ${e.message}")
        }
    }

    suspend fun logoutUser() = withContext(Dispatchers.IO) {
        isSessionCleared = true
        sessionEpoch.incrementAndGet()
        clearSessionNotificationState()
        stopRealtimeSync()
        try {
            val currentUser = db.userDao().getCurrentUserDirect()
            if (currentUser != null && com.example.data.SupabaseConfig.canAttemptSupabaseCall()) {
                kotlinx.coroutines.withTimeoutOrNull(800L) {
                    supabaseService.syncUserToSupabase(
                        currentUser.copy(lastSeenTimestamp = 0L)
                    )
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("YagaRepository", "Skipping pre-logout presence update: ${e.message}")
        } finally {
            com.example.data.SupabaseConfig.clearSession()
            db.clearAllTables()
        }
    }

    suspend fun deleteAccountCompletely(userId: String) = withContext(Dispatchers.IO) {
        isSessionCleared = true
        sessionEpoch.incrementAndGet()
        clearSessionNotificationState()
        stopRealtimeSync()
        try {
            kotlinx.coroutines.withTimeoutOrNull(2500L) {
                supabaseService.deleteSellerProfileFromSupabase(userId)
                supabaseService.deleteUserFromSupabase(userId)
            }
        } catch (e: Exception) {
            android.util.Log.w("YagaRepository", "Error deleting user on Supabase: ${e.message}")
        } finally {
            com.example.data.SupabaseConfig.clearSession()
            db.clearAllTables()
        }
    }

    suspend fun refreshSessionIfNeeded(): Boolean {
        return supabaseService.refreshAuthSessionIfNeeded()
    }

    suspend fun sendPasswordResetEmail(email: String): Result<String> {
        return supabaseService.sendPasswordResetEmail(email)
    }

    suspend fun seedInitialDataIfEmpty() {
        // No auto-creation of unauthenticated default users.
        // Users must explicitly authenticate via EmailAuthScreen to access the app.
    }

    // Chat & Notification Session State
    @Volatile
    var activeConversationId: String? = null
    @Volatile
    private var sessionStartedAtMs: Long = System.currentTimeMillis()
    private val initialMessageSyncConversations = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val notifiedMessageIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val initializedFriendRequestUsers = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val notifiedFriendRequestIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val initializedNegotiationUsers = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val initializedSellerOrdersUsers = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val initializedBuyerOrdersUsers = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    fun clearSessionNotificationState() {
        activeConversationId = null
        sessionStartedAtMs = System.currentTimeMillis()
        initialMessageSyncConversations.clear()
        notifiedMessageIds.clear()
        initializedFriendRequestUsers.clear()
        notifiedFriendRequestIds.clear()
        initializedNegotiationUsers.clear()
        initializedSellerOrdersUsers.clear()
        initializedBuyerOrdersUsers.clear()
    }

    private var activePollingJob: kotlinx.coroutines.Job? = null
    @Volatile
    private var activeWebSocket: okhttp3.WebSocket? = null
    @Volatile
    private var isMessagesChannelJoined: Boolean = false
    private val _isRealtimeConnected = MutableStateFlow(false)
    val isRealtimeConnected: StateFlow<Boolean> = _isRealtimeConnected.asStateFlow()
    private var heartbeatJob: kotlinx.coroutines.Job? = null
    private var reconnectJob: kotlinx.coroutines.Job? = null
    private val isConnectingWebSocket = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile
    private var wsRetryAttempt = 0
    private val realtimeClient by lazy {
        okhttp3.OkHttpClient.Builder()
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(25, java.util.concurrent.TimeUnit.SECONDS)
            .pingInterval(20, java.util.concurrent.TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
    private val typingJobs = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Job>()

    private var isExplicitlyStopped = false

    fun startGlobalRealtimeSync() {
        isExplicitlyStopped = false
        if (activeWebSocket == null) {
            connectRealtimeWebSocket("")
        }
    }

    fun reconnectRealtimeIfNeeded(force: Boolean = false) {
        if (isExplicitlyStopped && !force) return
        if (force) {
            isExplicitlyStopped = false
            if (com.example.data.SupabaseConfig.isNetworkAvailable()) {
                com.example.data.SupabaseConfig.resetBackoff()
            }
        }
        if (activeWebSocket == null && com.example.data.SupabaseConfig.isConfigured()) {
            scope.launch {
                connectRealtimeWebSocket(activeConversationId ?: "")
            }
        }
    }

    fun startRealtimeSyncForConversation(conversationId: String) {
        isExplicitlyStopped = false
        activePollingJob?.cancel()

        // 1. Faster background polling (every 4s) for better responsiveness when WS fails
        activePollingJob = scope.launch {
            while (!isExplicitlyStopped) {
                try {
                    if (com.example.data.SupabaseConfig.canAttemptSupabaseCall()) {
                        val remoteMessages = supabaseService.fetchMessagesFromSupabase(conversationId)
                        val me = db.userDao().getCurrentUserDirect()
                        val myUserId = me?.userId ?: "usr_self_101"
                        var hasIncomingUnread = false
                        for (msg in remoteMessages) {
                            val isOutgoing = msg.senderId == myUserId || msg.senderId == "usr_self_101"
                            val localMsg = db.messageDao().getMessageByIdDirect(msg.messageId)
                            val finalStatus = if (localMsg != null && statusRank(localMsg.status) > statusRank(msg.status)) {
                                localMsg.status
                            } else {
                                msg.status.takeIf { it.isNotBlank() && it != "null" } ?: "SENT"
                            }
                            val processedMsg = msg.copy(
                                status = finalStatus,
                                isOutgoing = isOutgoing
                            )
                            cacheMessageLocally(processedMsg)
                            if (!isOutgoing && finalStatus != "READ") {
                                hasIncomingUnread = true
                            }
                        }
                        if (hasIncomingUnread && activeConversationId == conversationId) {
                            markConversationRead(conversationId)
                        }
                        val latest = remoteMessages.maxByOrNull { it.timestamp }
                        if (latest != null) {
                            val isOutgoing = latest.senderId == myUserId || latest.senderId == "usr_self_101"
                            val localLatest = db.messageDao().getMessageByIdDirect(latest.messageId)
                            val latestStatus = localLatest?.status ?: latest.status
                            db.conversationDao().updateLastMessageDetails(
                                conversationId,
                                latest.text,
                                latest.timestamp,
                                latestStatus.takeIf { it.isNotBlank() && it != "null" } ?: "SENT",
                                isOutgoing
                            )
                        }
                    }
                } catch (_: Exception) {
                    // ignore network error
                }
                delay(4000)
            }
        }

        // 2. WebSocket Real-time listener
        if (com.example.data.SupabaseConfig.isConfigured() && activeWebSocket == null) {
            scope.launch {
                connectRealtimeWebSocket(conversationId)
            }
        }
    }

    private fun scheduleWebSocketReconnect(conversationId: String, baseDelayMs: Long = 10_000L) {
        if (isExplicitlyStopped) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            val exponentialMs = minOf(300_000L, baseDelayMs * (1L shl minOf(wsRetryAttempt, 4)))
            val waitMs = maxOf(exponentialMs, com.example.data.SupabaseConfig.getRemainingBackoffMs())
            delay(waitMs)
            if (!isExplicitlyStopped && activeWebSocket == null) {
                connectRealtimeWebSocket(conversationId)
            }
        }
    }

    private fun connectRealtimeWebSocket(conversationId: String) {
        if (isExplicitlyStopped || activeWebSocket != null) return
        if (!com.example.data.SupabaseConfig.canAttemptSupabaseCall()) {
            scheduleWebSocketReconnect(conversationId, 30_000L)
            return
        }
        if (!isConnectingWebSocket.compareAndSet(false, true)) return

        try {
            val wsUrl = com.example.data.SupabaseConfig.url
                .replace("https://", "wss://")
                .replace("http://", "ws://")
                .trimEnd('/') + "/realtime/v1/websocket?apikey=${com.example.data.SupabaseConfig.key}&vsn=1.0.0"

            val request = okhttp3.Request.Builder()
                .url(wsUrl)
                .build()

            activeWebSocket = realtimeClient.newWebSocket(request, object : okhttp3.WebSocketListener() {
                override fun onOpen(webSocket: okhttp3.WebSocket, response: okhttp3.Response) {
                    isConnectingWebSocket.set(false)
                    wsRetryAttempt = 0
                    isMessagesChannelJoined = false
                    com.example.data.SupabaseConfig.recordSupabaseSuccess()
                    android.util.Log.d("SupabaseRealtime", "WebSocket Opened successfully")

                    // Subscribe to INSERT/UPDATE events and broadcast in public.messages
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

                    val joinStoriesPayload = JSONObject().apply {
                        put("topic", "realtime:public:stories")
                        put("event", "phx_join")
                        put("payload", JSONObject().apply {
                            put("config", JSONObject().apply {
                                put("postgres_changes", JSONArray().apply {
                                    put(JSONObject().apply {
                                        put("event", "INSERT")
                                        put("schema", "public")
                                        put("table", "stories")
                                    })
                                    put(JSONObject().apply {
                                        put("event", "UPDATE")
                                        put("schema", "public")
                                        put("table", "stories")
                                    })
                                    put(JSONObject().apply {
                                        put("event", "DELETE")
                                        put("schema", "public")
                                        put("table", "stories")
                                    })
                                })
                            })
                        })
                        put("ref", "2")
                        put("join_ref", "2")
                    }
                    webSocket.send(joinStoriesPayload.toString())

                    startHeartbeat(webSocket)
                    scope.launch {
                        syncPendingMessages()
                        syncAllMessages()
                        sendPresencePing(true)
                        syncStoriesFromSupabase()
                    }
                }

                override fun onMessage(webSocket: okhttp3.WebSocket, text: String) {
                    android.util.Log.d("SupabaseRealtime", "WebSocket Message: $text")
                    try {
                        val json = JSONObject(text)
                        val event = json.optString("event")
                        if (event == "phx_reply") {
                            val topic = json.optString("topic")
                            val status = json.optJSONObject("payload")?.optString("status")
                            if (topic == "realtime:public:messages" && status == "ok") {
                                isMessagesChannelJoined = true
                                _isRealtimeConnected.value = true
                                android.util.Log.d("SupabaseRealtime", "Joined realtime:public:messages channel")
                            }
                        } else if (event == "postgres_changes") {
                            val topic = json.optString("topic")
                            val payload = json.optJSONObject("payload")
                            if (payload != null) {
                                val data = payload.optJSONObject("data")
                                if (data != null) {
                                    val eventType = data.optString("eventType")
                                    val tableName = data.optString("table")
                                    if (topic.contains("stories") || tableName == "stories") {
                                        if (eventType == "DELETE") {
                                            val oldRec = data.optJSONObject("old_record") ?: data.optJSONObject("old")
                                            val deletedId = oldRec?.optString("storyId", oldRec.optString("story_id", oldRec.optString("id", ""))).orEmpty()
                                            if (deletedId.isNotBlank()) {
                                                scope.launch { db.storyDao().deleteStoryById(deletedId) }
                                            }
                                        } else if (eventType == "INSERT" || eventType == "UPDATE") {
                                            scope.launch { syncStoriesFromSupabase() }
                                        }
                                    } else if (eventType == "INSERT" || eventType == "UPDATE") {
                                        val newRecord = data.optJSONObject("new")
                                        if (newRecord != null) {
                                            val msgId = newRecord.optString("messageId", newRecord.optString("message_id", ""))
                                            val convId = newRecord.optString("conversationId", newRecord.optString("conversation_id", ""))
                                            val senderId = newRecord.optString("senderId", newRecord.optString("sender_id", ""))
                                            val msgText = newRecord.optString("text", "")
                                            val mediaUrl = newRecord.optString("mediaUrl", newRecord.optString("media_url", ""))
                                            val mediaType = newRecord.optString("mediaType", newRecord.optString("media_type", "NONE"))
                                            val timestamp = newRecord.optLong("timestamp", com.example.data.SupabaseConfig.currentServerTimeMillis())
                                            val rawStatus = newRecord.optString("status", "SENT")
                                            val incomingStatus = if (rawStatus.isBlank() || rawStatus == "null") "SENT" else rawStatus
                                            val reactions = newRecord.optString("reactions", "").let { if (it == "null") "" else it }

                                            scope.launch {
                                                val currentUserDirect = db.userDao().getCurrentUserDirect()
                                                if (currentUserDirect == null || !currentUserDirect.isOnboarded) return@launch
                                                if (msgId.isBlank() || convId.isBlank()) return@launch
                                                val myId = currentUserDirect.userId
                                                val isOutgoing = senderId == myId || senderId == "usr_self_101"

                                                var conv = db.conversationDao().getConversationById(convId)
                                                if (conv == null && !isOutgoing) {
                                                    val placeholder = ConversationEntity(
                                                        conversationId = convId,
                                                        participantId = senderId.ifBlank { "usr_unknown" },
                                                        participantName = "Yaga User",
                                                        participantPhone = "",
                                                        lastMessage = msgText,
                                                        lastMessageTime = timestamp,
                                                        lastMessageStatus = incomingStatus,
                                                        isLastMessageOutgoing = false
                                                    )
                                                    db.conversationDao().insertConversation(placeholder)
                                                    conv = placeholder
                                                }
                                                if (conv == null) return@launch

                                                val existing = db.messageDao().getMessageByIdDirect(msgId)
                                                val resolvedStatus = if (existing != null && statusRank(existing.status) > statusRank(incomingStatus)) {
                                                    existing.status
                                                } else {
                                                    incomingStatus
                                                }

                                                val effectiveStatus = when {
                                                    !isOutgoing && activeConversationId == convId && resolvedStatus != "READ" -> "READ"
                                                    !isOutgoing && resolvedStatus == "SENT" -> "DELIVERED"
                                                    else -> resolvedStatus
                                                }

                                                val messageEntity = MessageEntity(
                                                    messageId = msgId,
                                                    conversationId = convId,
                                                    senderId = senderId,
                                                    text = msgText,
                                                    mediaUrl = mediaUrl,
                                                    mediaType = mediaType,
                                                    timestamp = timestamp,
                                                    status = effectiveStatus,
                                                    isOutgoing = isOutgoing,
                                                    reactions = reactions
                                                )
                                                cacheMessageLocally(messageEntity)

                                                if (timestamp >= conv.lastMessageTime || existing != null) {
                                                    db.conversationDao().updateLastMessageDetails(
                                                        convId,
                                                        msgText,
                                                        timestamp,
                                                        effectiveStatus,
                                                        isOutgoing
                                                    )
                                                }

                                                if (eventType == "INSERT" && existing == null && !isOutgoing && activeConversationId != convId && effectiveStatus != "READ") {
                                                    db.conversationDao().incrementUnreadCount(convId)
                                                }

                                                if (!isOutgoing) {
                                                    if (activeConversationId == convId && resolvedStatus != "READ") {
                                                        markConversationRead(convId)
                                                    } else if (resolvedStatus == "SENT") {
                                                        supabaseService.markMessagesAsDeliveredInSupabase(convId, myId)
                                                    }
                                                }

                                                if (eventType == "INSERT" &&
                                                    existing == null &&
                                                    shouldNotifyForIncomingMessage(
                                                        message = messageEntity,
                                                        conversation = conv,
                                                        currentUser = currentUserDirect,
                                                        activeConvId = activeConversationId,
                                                        isInitialConversationSync = false,
                                                        sessionStartedAtMs = sessionStartedAtMs
                                                    ) &&
                                                    notifiedMessageIds.add(msgId)
                                                ) {
                                                    com.example.util.NotificationHelper.showChatNotification(
                                                        context = com.example.YagaApplication.instance,
                                                        senderName = conv.participantName,
                                                        text = msgText,
                                                        conversationId = convId
                                                    )
                                                }
                                                android.util.Log.d("SupabaseRealtime", "Inserted/Updated message: $msgId via Realtime (status: $effectiveStatus)")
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
                                } else if (broadcastEvent == "presence_ping") {
                                    val data = innerPayload.optJSONObject("payload")
                                    if (data != null) {
                                        val senderId = data.optString("userId")
                                        val senderPhone = data.optString("phone")
                                        val peerOnline = data.optBoolean("isOnline", true)
                                        val peerLastSeen = data.optLong("lastSeen", com.example.data.SupabaseConfig.currentServerTimeMillis())
                                        scope.launch {
                                            val currentUserDirect = db.userDao().getCurrentUserDirect()
                                            val myId = currentUserDirect?.userId ?: ""
                                            if (senderId.isNotBlank() && senderId != myId) {
                                                val convs = db.conversationDao().getAllConversationsDirect()
                                                for (conv in convs) {
                                                    if (conv.isGroup) continue
                                                    val matchesId = conv.participantId == senderId
                                                    val matchesPhone = senderPhone.isNotBlank() && phonesMatch(conv.participantPhone, senderPhone)
                                                    if (matchesId || matchesPhone) {
                                                        db.conversationDao().updateOnlineAndLastSeen(conv.conversationId, peerOnline, peerLastSeen)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else if (broadcastEvent == "call_invite" || broadcastEvent == "call_accept" ||
                                           broadcastEvent == "call_reject" || broadcastEvent == "call_end" ||
                                           broadcastEvent == "call_upgrade_sfu" ||
                                           broadcastEvent == "video_frame" || broadcastEvent == "audio_frame" ||
                                           broadcastEvent == "webrtc_offer" || broadcastEvent == "webrtc_answer" ||
                                           broadcastEvent == "webrtc_ice" || broadcastEvent == "call_media_state" ||
                                           broadcastEvent == "call_reaction") {
                                    val data = innerPayload.optJSONObject("payload")
                                    if (data != null) {
                                        val callId = data.optString("callId")
                                        val senderId = data.optString("senderId")
                                        val senderName = data.optString("senderName")
                                        val senderPhone = data.optString("senderPhone")

                                        scope.launch(callSignalDispatcher) {
                                            val currentUserDirect = db.userDao().getCurrentUserDirect()
                                            val myId = currentUserDirect?.userId ?: ""
                                            if (senderId != myId) {
                                                when (broadcastEvent) {
                                                    "call_invite" -> {
                                                        val type = data.optString("type", "VOICE")
                                                        val roomName = data.optString("roomName", "")
                                                        val isGroup = data.optBoolean("isGroup", false)
                                                        val convId = data.optString("conversationId", "")
                                                        val membersArr = data.optJSONArray("memberPhones")
                                                        val memberPhones = buildList {
                                                            if (membersArr != null) {
                                                                for (idx in 0 until membersArr.length()) {
                                                                    membersArr.optString(idx).trim().takeIf { it.isNotBlank() }?.let { add(it) }
                                                                }
                                                            }
                                                        }
                                                        val myPhone = currentUserDirect?.phone.orEmpty()
                                                        val directedToMe = !isGroup || memberPhones.isEmpty() ||
                                                            (myPhone.isNotBlank() && memberPhones.any { phonesMatch(it, myPhone) })
                                                        if (directedToMe) {
                                                            _incomingCallSignals.emit(
                                                                CallSignal.Invite(
                                                                    callId = callId,
                                                                    senderId = senderId,
                                                                    senderName = senderName,
                                                                    senderPhone = senderPhone,
                                                                    type = type,
                                                                    roomName = roomName,
                                                                    isGroup = isGroup,
                                                                    conversationId = convId,
                                                                    memberPhones = memberPhones
                                                                )
                                                            )
                                                        }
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
                                                    "call_upgrade_sfu" -> {
                                                        val roomName = data.optString("roomName", "")
                                                        if (roomName.isNotBlank()) {
                                                            _incomingCallSignals.emit(CallSignal.UpgradeToSfu(callId, senderId, roomName))
                                                        }
                                                    }
                                                    "video_frame" -> {
                                                        val frame = data.optString("frame")
                                                        _incomingCallSignals.emit(CallSignal.VideoFrame(callId, senderId, frame))
                                                    }
                                                    "audio_frame" -> {
                                                        val audio = data.optString("audio")
                                                        _incomingCallSignals.emit(CallSignal.AudioFrame(callId, senderId, audio))
                                                    }
                                                    "webrtc_offer" -> {
                                                        val sdp = data.optString("sdp")
                                                        if (sdp.isNotBlank()) {
                                                            _incomingCallSignals.emit(CallSignal.WebRtcOffer(callId, senderId, sdp))
                                                        }
                                                    }
                                                    "webrtc_answer" -> {
                                                        val sdp = data.optString("sdp")
                                                        if (sdp.isNotBlank()) {
                                                            _incomingCallSignals.emit(CallSignal.WebRtcAnswer(callId, senderId, sdp))
                                                        }
                                                    }
                                                    "webrtc_ice" -> {
                                                        val sdpMid = data.optString("sdpMid")
                                                        val sdpMLineIndex = data.optInt("sdpMLineIndex", 0)
                                                        val candidate = data.optString("candidate")
                                                        if (candidate.isNotBlank()) {
                                                            _incomingCallSignals.emit(CallSignal.WebRtcIce(callId, senderId, sdpMid, sdpMLineIndex, candidate))
                                                        }
                                                    }
                                                    "call_media_state" -> {
                                                        val isCameraOn = data.optBoolean("isCameraOn", true)
                                                        val isMuted = data.optBoolean("isMuted", false)
                                                        _incomingCallSignals.emit(CallSignal.MediaState(callId, senderId, isCameraOn, isMuted))
                                                    }
                                                    "call_reaction" -> {
                                                        val emoji = data.optString("emoji")
                                                        if (emoji.isNotBlank()) {
                                                            _incomingCallSignals.emit(CallSignal.Reaction(callId, senderId, emoji))
                                                        }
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
                    isConnectingWebSocket.set(false)
                    if (activeWebSocket === webSocket) {
                        activeWebSocket = null
                        isMessagesChannelJoined = false
                        _isRealtimeConnected.value = false
                    }
                    wsRetryAttempt++
                    if (com.example.data.SupabaseConfig.isNetworkException(t)) {
                        com.example.data.SupabaseConfig.recordSupabaseNetworkFailure(t, "SupabaseRealtime", "realtime websocket")
                    } else {
                        android.util.Log.e("SupabaseRealtime", "WebSocket Failure: ${t.message}", t)
                    }
                    scheduleWebSocketReconnect(conversationId, 5_000L)
                }

                override fun onClosed(webSocket: okhttp3.WebSocket, code: Int, reason: String) {
                    isConnectingWebSocket.set(false)
                    android.util.Log.d("SupabaseRealtime", "WebSocket Closed: $reason")
                    if (activeWebSocket === webSocket) {
                        activeWebSocket = null
                        isMessagesChannelJoined = false
                        _isRealtimeConnected.value = false
                    }
                    if (!isExplicitlyStopped && code != 1000) {
                        scheduleWebSocketReconnect(conversationId, 5_000L)
                    }
                }
            })
        } catch (e: Exception) {
            isConnectingWebSocket.set(false)
            isMessagesChannelJoined = false
            _isRealtimeConnected.value = false
            com.example.data.SupabaseConfig.logErrorOrNetworkWarning("SupabaseRealtime", "connecting realtime WebSocket", e)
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

    fun sendPresencePing(isOnline: Boolean) {
        val ws = activeWebSocket ?: return
        scope.launch {
            try {
                val currentUserDirect = db.userDao().getCurrentUserDirect() ?: return@launch
                if (!currentUserDirect.onlinePresence && isOnline) return@launch
                val nowServer = com.example.data.SupabaseConfig.currentServerTimeMillis()
                val lastSeen = if (isOnline) nowServer else (nowServer - 120_000L)
                val payload = JSONObject().apply {
                    put("topic", "realtime:public:messages")
                    put("event", "broadcast")
                    put("payload", JSONObject().apply {
                        put("type", "broadcast")
                        put("event", "presence_ping")
                        put("payload", JSONObject().apply {
                            put("userId", currentUserDirect.userId)
                            put("phone", currentUserDirect.phone)
                            put("isOnline", isOnline && currentUserDirect.onlinePresence)
                            put("lastSeen", lastSeen)
                        })
                    })
                    put("ref", System.currentTimeMillis().toString())
                    put("join_ref", "1")
                }
                ws.send(payload.toString())
            } catch (_: Exception) {
            }
        }
    }

    fun sendTypingStatus(conversationId: String, isTyping: Boolean, enabled: Boolean = true) {
        if (!enabled) return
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

    private suspend fun ensureRealtimeChannelReadyForCall(timeoutMs: Long = 3_500L): okhttp3.WebSocket? {
        if (!com.example.data.SupabaseConfig.isNetworkAvailable() || !com.example.data.SupabaseConfig.isConfigured()) {
            return null
        }
        val existing = activeWebSocket
        if (existing != null && isMessagesChannelJoined) {
            return existing
        }
        reconnectRealtimeIfNeeded(force = true)
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (!com.example.data.SupabaseConfig.isNetworkAvailable()) {
                return null
            }
            val ws = activeWebSocket
            if (ws != null && isMessagesChannelJoined) {
                return ws
            }
            delay(80)
        }
        return null
    }

    suspend fun provisionRtcSession(
        callId: String,
        roomName: String,
        topologyMode: com.example.util.rtc.CallTopologyMode,
        participantPhones: List<String> = emptyList(),
        forceRefresh: Boolean = false
    ): com.example.util.rtc.ProvisionedRtcSession {
        return supabaseService.provisionRtcSession(
            callId = callId,
            roomName = roomName,
            topologyMode = topologyMode,
            participantPhones = participantPhones,
            forceRefresh = forceRefresh
        )
    }

    suspend fun uploadCallTelemetrySummary(summary: com.example.util.rtc.CallTelemetrySummary): Boolean {
        return supabaseService.uploadCallTelemetryEvent(summary)
    }

    suspend fun sendCallSignalReliable(callId: String, eventType: String, extraData: JSONObject? = null): Boolean {
        return withContext(callSignalDispatcher) {
            sendCallSignalInternal(callId, eventType, extraData, waitForReadyMs = 4_000L)
        }
    }

    fun sendCallSignal(callId: String, eventType: String, extraData: JSONObject? = null) {
        val isLegacyMediaFrame = eventType == "video_frame" || eventType == "audio_frame"
        if (isLegacyMediaFrame) {
            val ws = activeWebSocket ?: return
            if (!isMessagesChannelJoined || ws.queueSize() > 512_000L) return
        }
        if (!com.example.data.SupabaseConfig.isNetworkAvailable()) {
            android.util.Log.w("SupabaseRealtime", "Skipped $eventType for call $callId: no validated network")
            return
        }
        scope.launch(callSignalDispatcher) {
            sendCallSignalInternal(
                callId = callId,
                eventType = eventType,
                extraData = extraData,
                waitForReadyMs = if (isLegacyMediaFrame) 0L else 3_000L
            )
        }
    }

    private suspend fun sendCallSignalInternal(
        callId: String,
        eventType: String,
        extraData: JSONObject?,
        waitForReadyMs: Long
    ): Boolean {
        return try {
            val activeWs = if (waitForReadyMs > 0L) {
                ensureRealtimeChannelReadyForCall(waitForReadyMs)
            } else {
                activeWebSocket?.takeIf { isMessagesChannelJoined }
            } ?: run {
                android.util.Log.w("SupabaseRealtime", "Unable to send call signal $eventType: realtime channel not connected")
                return false
            }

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
            val sent = activeWs.send(payload.toString())
            if (eventType != "video_frame" && eventType != "audio_frame") {
                android.util.Log.d("SupabaseRealtime", "Sent call signal ($sent): $eventType for call $callId")
            }
            sent
        } catch (e: Exception) {
            android.util.Log.e("SupabaseRealtime", "Error sending call signal $eventType: ${e.message}")
            false
        }
    }

    fun stopRealtimePolling() {
        activePollingJob?.cancel()
        activePollingJob = null
    }

    fun stopRealtimeSync() {
        isExplicitlyStopped = true
        isConnectingWebSocket.set(false)
        isMessagesChannelJoined = false
        _isRealtimeConnected.value = false
        reconnectJob?.cancel()
        reconnectJob = null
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
        val timestamp = com.example.data.SupabaseConfig.currentServerTimeMillis()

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

        db.conversationDao().updateLastMessageDetails(conversationId, text, timestamp, "SENDING", true)

        // 2. Trigger immediate async upload/sync without fighting background polling
        scope.launch {
            processPendingMessage(message)
        }
    }

    suspend fun syncPendingMessages() {
        syncPendingMutex.withLock {
            val pendingMessages = db.messageDao().getPendingSendingMessages()
            for (msg in pendingMessages) {
                if (msg.messageId in permanentFailedMessageIds || msg.messageId in cancelledUploadMessageIds) {
                    continue
                }
                val retryAfter = retryAfterMillisByMessageId[msg.messageId] ?: 0L
                if (System.currentTimeMillis() < retryAfter) {
                    continue
                }
                // Run media uploads concurrently so a large video doesn't stall text messages,
                // while still preventing duplicate processing of the same messageId.
                if (msg.mediaUrl.isNotBlank() && !msg.mediaUrl.startsWith("http")) {
                    scope.launch { processPendingMessage(msg) }
                } else {
                    processPendingMessage(msg)
                }
            }
        }
    }

    private suspend fun markMessageUploadFailed(message: MessageEntity, reason: String) {
        permanentFailedMessageIds.add(message.messageId)
        updateMediaTransfer(message.messageId, MediaTransferState.Failed(reason, isUpload = true))
        db.messageDao().updateMessageStatus(message.messageId, "FAILED")
        db.localChatDao().updateSyncStatusAndMediaUrl(message.messageId, "FAILED", false, message.mediaUrl)
        val conv = db.conversationDao().getConversationById(message.conversationId)
        if (conv != null && (conv.lastMessageTime <= message.timestamp || conv.lastMessageStatus == "SENDING" || conv.lastMessageStatus == "PENDING")) {
            db.conversationDao().updateLastMessageStatus(message.conversationId, "FAILED")
        }
    }

    suspend fun retryFailedMessage(messageId: String) {
        val existing = db.messageDao().getMessageByIdDirect(messageId) ?: return
        permanentFailedMessageIds.remove(messageId)
        cancelledUploadMessageIds.remove(messageId)
        failedAttemptsByMessageId.remove(messageId)
        retryAfterMillisByMessageId.remove(messageId)
        updateMediaTransfer(messageId, MediaTransferState.Idle)
        db.messageDao().updateMessageStatus(messageId, "SENDING")
        val conv = db.conversationDao().getConversationById(existing.conversationId)
        if (conv != null && conv.lastMessageTime <= existing.timestamp) {
            db.conversationDao().updateLastMessageStatus(existing.conversationId, "SENDING")
        }
        val resetMsg = existing.copy(status = "SENDING")
        scope.launch {
            processPendingMessage(resetMsg)
        }
    }

    suspend fun cancelMediaUpload(messageId: String) {
        val existing = db.messageDao().getMessageByIdDirect(messageId) ?: return
        cancelledUploadMessageIds.add(messageId)
        markMessageUploadFailed(existing, "Upload cancelled")
    }

    fun startMediaDownload(
        messageId: String,
        mediaUrl: String,
        mediaType: String = "",
        fileName: String? = null
    ) {
        if (mediaUrl.isBlank()) return
        val ctx = safeAppContext() ?: return
        val alreadyCached = MediaCacheUtils.resolveLocalOrCachedFile(ctx, mediaUrl, fileName, mediaType)
        if (alreadyCached != null && alreadyCached.exists() && alreadyCached.length() > 0L) {
            updateMediaTransfer(messageId, MediaTransferState.Completed(alreadyCached.absolutePath))
            return
        }
        if (!mediaUrl.startsWith("http", ignoreCase = true)) {
            return
        }
        if (!inFlightDownloadMessageIds.add(messageId)) return

        scope.launch {
            try {
                updateMediaTransfer(messageId, MediaTransferState.Downloading(0f, 0L, 0L))
                val destFile = MediaCacheUtils.getCacheFileForRemoteUrl(ctx, mediaUrl, fileName, mediaType)
                val result = supabaseService.downloadMediaToFile(mediaUrl, destFile) { read, total ->
                    val frac = if (total > 0L) (read.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                    updateMediaTransfer(messageId, MediaTransferState.Downloading(frac, read, total))
                }
                result.fold(
                    onSuccess = { downloadedFile ->
                        updateMediaTransfer(messageId, MediaTransferState.Completed(downloadedFile.absolutePath))
                    },
                    onFailure = { err ->
                        updateMediaTransfer(
                            messageId,
                            MediaTransferState.Failed(
                                reason = err.message?.take(60) ?: "Download failed",
                                isUpload = false
                            )
                        )
                    }
                )
            } finally {
                inFlightDownloadMessageIds.remove(messageId)
            }
        }
    }

    private fun resolveContentUriToFile(rawPath: String, mediaType: String): java.io.File? {
        if (!rawPath.startsWith("content://", ignoreCase = true)) {
            return java.io.File(rawPath)
        }
        val ctx = safeAppContext() ?: return null
        return try {
            val uri = android.net.Uri.parse(rawPath)
            val ext = MediaCacheUtils.extractExtension(rawPath, mediaType)
            val destDir = java.io.File(ctx.filesDir, "sent_media").apply { mkdirs() }
            val dest = java.io.File(destDir, "${mediaType.lowercase()}_${System.currentTimeMillis()}.$ext")
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                java.io.FileOutputStream(dest).use { out ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            }
            if (dest.exists() && dest.length() > 0L) dest else null
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun processPendingMessage(message: MessageEntity): Boolean {
        if (message.messageId in permanentFailedMessageIds || message.messageId in cancelledUploadMessageIds) {
            return false
        }
        if (!inFlightPendingMessageIds.add(message.messageId)) return false
        try {
            val latestLocal = db.messageDao().getMessageByIdDirect(message.messageId)
            if (latestLocal != null && statusRank(latestLocal.status) >= statusRank("SENT")) {
                failedAttemptsByMessageId.remove(message.messageId)
                retryAfterMillisByMessageId.remove(message.messageId)
                return true
            }
            if (latestLocal?.status == "FAILED") {
                permanentFailedMessageIds.add(message.messageId)
                return false
            }

            var finalMediaUrl = latestLocal?.mediaUrl ?: message.mediaUrl
            val mediaType = latestLocal?.mediaType ?: message.mediaType
            var uploadedLocalFile: java.io.File? = null

            // 1. Upload media if local file
            if (finalMediaUrl.isNotBlank() && !finalMediaUrl.startsWith("http")) {
                try {
                    val file = resolveContentUriToFile(finalMediaUrl, mediaType)
                    if (file != null && file.exists() && file.length() > 0L) {
                        val mimeType = MediaCacheUtils.detectMimeType(file.name, mediaType)
                        val safeName = MediaCacheUtils.sanitizeStorageFileName(
                            file.name,
                            MediaCacheUtils.extractExtension(file.name, mediaType)
                        )
                        val path = "${mediaType.lowercase()}_${System.currentTimeMillis()}_$safeName"
                        val totalBytes = file.length()
                        updateMediaTransfer(message.messageId, MediaTransferState.Uploading(0f, 0L, totalBytes))

                        val uploadResult = supabaseService.uploadFileToStorageBucket(
                            bucketName = "media_uploads",
                            path = path,
                            file = file,
                            mimeType = mimeType,
                            forceRetry = true,
                            onProgress = { sent, total ->
                                val frac = if (total > 0L) (sent.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                                updateMediaTransfer(message.messageId, MediaTransferState.Uploading(frac, sent, total))
                            }
                        )

                        if (message.messageId in cancelledUploadMessageIds) {
                            return false
                        }

                        when (uploadResult) {
                            is StorageUploadResult.Success -> {
                                finalMediaUrl = uploadResult.publicUrl
                                uploadedLocalFile = file
                                safeAppContext()?.let { ctx ->
                                    MediaCacheUtils.mirrorLocalFileToUrlCache(ctx, file, finalMediaUrl, mediaType)
                                }
                            }
                            is StorageUploadResult.Failure -> {
                                val nextAttempts = (failedAttemptsByMessageId[message.messageId] ?: 0) + 1
                                failedAttemptsByMessageId[message.messageId] = nextAttempts
                                android.util.Log.w(
                                    "YagaRepository",
                                    "Storage upload failed (attempt $nextAttempts, permanent=${uploadResult.isPermanent}): ${uploadResult.message}"
                                )
                                if (uploadResult.isPermanent || nextAttempts >= 3) {
                                    markMessageUploadFailed(latestLocal ?: message, uploadResult.message)
                                } else {
                                    val backoffMs = nextAttempts * 6_000L
                                    retryAfterMillisByMessageId[message.messageId] = System.currentTimeMillis() + backoffMs
                                    updateMediaTransfer(message.messageId, MediaTransferState.Idle)
                                }
                                return false
                            }
                        }
                    } else if (message.text.isBlank() || mediaType in setOf("VIDEO", "IMAGE", "AUDIO", "FILE")) {
                        markMessageUploadFailed(latestLocal ?: message, "Local media file missing")
                        return false
                    } else {
                        finalMediaUrl = ""
                    }
                } catch (e: Exception) {
                    val nextAttempts = (failedAttemptsByMessageId[message.messageId] ?: 0) + 1
                    failedAttemptsByMessageId[message.messageId] = nextAttempts
                    android.util.Log.e("YagaRepository", "Error uploading media in offline queue: ${e.message}")
                    if (nextAttempts >= 3) {
                        markMessageUploadFailed(latestLocal ?: message, e.message?.take(60) ?: "Upload failed")
                    } else {
                        retryAfterMillisByMessageId[message.messageId] = System.currentTimeMillis() + (nextAttempts * 6_000L)
                    }
                    return false
                }
            }

            // 2. Sync to Supabase (forceRetry = true so user messages bypass background backoff)
            val conv = db.conversationDao().getConversationById(message.conversationId)
            if (conv != null) {
                supabaseService.sendConversationToSupabase(conv, forceRetry = true)
            }
            val messageToSync = (latestLocal ?: message).copy(mediaUrl = finalMediaUrl, status = "SENT")
            val success = supabaseService.sendMessageToSupabase(messageToSync, conv, forceRetry = true)

            if (success) {
                failedAttemptsByMessageId.remove(message.messageId)
                retryAfterMillisByMessageId.remove(message.messageId)
                permanentFailedMessageIds.remove(message.messageId)
                db.messageDao().updateMessageStatusAndMediaUrl(message.messageId, "SENT", finalMediaUrl)
                db.localChatDao().updateSyncStatusAndMediaUrl(message.messageId, "SYNCED", true, finalMediaUrl)
                if (conv != null && (conv.lastMessageTime <= messageToSync.timestamp || conv.lastMessageStatus == "SENDING" || conv.lastMessageStatus == "PENDING" || conv.lastMessageStatus == "FAILED")) {
                    db.conversationDao().updateLastMessageStatus(message.conversationId, "SENT")
                }
                val completedPath = uploadedLocalFile?.absolutePath
                    ?: safeAppContext()?.let { ctx ->
                        MediaCacheUtils.resolveLocalOrCachedFile(ctx, finalMediaUrl, mediaType = mediaType)?.absolutePath
                    }
                    ?: finalMediaUrl
                if (finalMediaUrl.isNotBlank()) {
                    updateMediaTransfer(message.messageId, MediaTransferState.Completed(completedPath))
                } else {
                    updateMediaTransfer(message.messageId, MediaTransferState.Idle)
                }
                return true
            } else {
                val nextAttempts = (failedAttemptsByMessageId[message.messageId] ?: 0) + 1
                failedAttemptsByMessageId[message.messageId] = nextAttempts
                if (nextAttempts >= 5 && finalMediaUrl.isNotBlank()) {
                    markMessageUploadFailed(messageToSync, "Could not deliver message")
                } else {
                    retryAfterMillisByMessageId[message.messageId] = System.currentTimeMillis() + 5_000L
                }
            }
            return false
        } finally {
            inFlightPendingMessageIds.remove(message.messageId)
        }
    }

    suspend fun searchUsers(query: String): List<UserEntity> {
        return supabaseService.searchUsersFromSupabase(query)
    }

    suspend fun syncContacts(contacts: List<String>): List<UserEntity> {
        val currentUser = db.userDao().getCurrentUserDirect()
        if (currentUser != null && !currentUser.allowContactSync) {
            return emptyList()
        }
        val remoteUsers = try {
            supabaseService.syncContactsFromSupabase(contacts)
        } catch (e: Exception) {
            android.util.Log.e("YagaRepository", "Error syncing contacts from Supabase: ${e.message}")
            emptyList()
        }

        val convs = try {
            db.conversationDao().getAllConversationsDirect()
        } catch (e: Exception) {
            emptyList()
        }

        val localMatches = mutableListOf<UserEntity>()
        for (conv in convs) {
            val cDigits = conv.participantPhone.filter { it.isDigit() }
            if (cDigits.length >= 8) {
                val matches = contacts.any { phone ->
                    val pDigits = phone.filter { it.isDigit() }
                    pDigits == cDigits || (pDigits.length >= 8 && pDigits.takeLast(8) == cDigits.takeLast(8))
                }
                if (matches && remoteUsers.none { it.userId == conv.participantId || it.phone == conv.participantPhone }) {
                    localMatches.add(
                        UserEntity(
                            userId = conv.participantId,
                            name = conv.participantName,
                            phone = conv.participantPhone,
                            location = "Burundi",
                            email = "",
                            bio = "Known contact on Yaga",
                            avatarUrl = "",
                            isOnboarded = true
                        )
                    )
                }
            }
        }

        return (remoteUsers + localMatches).distinctBy { it.userId }
    }

    suspend fun recordCallMessage(call: CallLogEntity) = withContext(Dispatchers.IO) {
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
        val isOutgoing = call.direction == "OUTGOING"
        val text = when {
            call.direction == "MISSED" -> "Missed $callTypeName"
            isOutgoing && call.durationSeconds <= 0 -> "$callTypeName (No answer)"
            else -> {
                val mins = call.durationSeconds / 60
                val secs = call.durationSeconds % 60
                val durStr = if (mins > 0) "${mins}m ${secs}s" else "${secs}s"
                "$callTypeName ($durStr)"
            }
        }

        val msgId = UUID.randomUUID().toString()
        val senderId = if (isOutgoing) myId else call.participantId
        val initialStatus = if (isOutgoing) "SENDING" else "SENT"

        val message = MessageEntity(
            messageId = msgId,
            conversationId = conversationId,
            senderId = senderId,
            text = text,
            mediaUrl = "",
            mediaType = "CALL",
            timestamp = call.timestamp,
            status = initialStatus,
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
            isSynced = !isOutgoing,
            syncStatus = if (isOutgoing) "PENDING" else "SYNCED",
            isOutgoing = isOutgoing
        )
        db.localChatDao().insertChat(localChat)
        db.conversationDao().updateLastMessageDetails(
            id = conversationId,
            lastMessage = text,
            timestamp = call.timestamp,
            status = initialStatus,
            isOutgoing = isOutgoing
        )

        scope.launch {
            if (isOutgoing) {
                processPendingMessage(message)
            } else {
                val c = db.conversationDao().getConversationById(conversationId)
                if (c != null) {
                    supabaseService.sendConversationToSupabase(c)
                }
                supabaseService.sendMessageToSupabase(message, c)
            }
        }
    }

    suspend fun markConversationRead(conversationId: String): Boolean {
        db.conversationDao().resetUnreadCount(conversationId)
        db.messageDao().markMessagesAsReadForConversation(conversationId)
        val user = db.userDao().getCurrentUserDirect()
        if (user != null && !user.allowReadReceipts) {
            return false
        }
        val userId = user?.userId ?: "usr_self_101"
        scope.launch {
            supabaseService.markMessagesAsReadInSupabase(conversationId, userId)
        }
        return true
    }

    suspend fun toggleMessageReaction(messageId: String, emoji: String) {
        val message = db.messageDao().getMessageByIdDirect(messageId) ?: return
        val currentReactions = if (message.reactions.isBlank()) {
            emptyList()
        } else {
            message.reactions.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        }

        val updatedReactions = if (currentReactions.contains(emoji)) {
            currentReactions - emoji
        } else {
            currentReactions + emoji
        }

        val reactionsStr = updatedReactions.joinToString(",")
        db.messageDao().updateMessageReactions(messageId, reactionsStr)
    }

    suspend fun editMessage(conversationId: String, messageId: String, newText: String) = withContext(Dispatchers.IO) {
        val cleaned = newText.trim()
        if (cleaned.isBlank()) return@withContext
        db.messageDao().updateMessageText(messageId, cleaned)
        db.localChatDao().updateChatText(messageId, cleaned)
        val latest = db.messageDao().getLatestMessageForConversation(conversationId)
        if (latest?.messageId == messageId) {
            db.conversationDao().updateLastMessage(conversationId, cleaned, latest.timestamp)
        }
        try {
            supabaseService.updateMessageTextInSupabase(messageId, cleaned)
        } catch (e: Exception) {
            android.util.Log.w("YagaRepository", "Error updating message text on Supabase: ${e.message}")
        }
    }

    suspend fun deleteMessage(conversationId: String, messageId: String) = withContext(Dispatchers.IO) {
        db.messageDao().deleteMessageById(messageId)
        db.localChatDao().deleteChatById(messageId)
        val latest = db.messageDao().getLatestMessageForConversation(conversationId)
        db.conversationDao().updateLastMessage(
            conversationId,
            latest?.text.orEmpty(),
            latest?.timestamp ?: System.currentTimeMillis()
        )
        try {
            supabaseService.deleteMessageFromSupabase(messageId)
        } catch (e: Exception) {
            android.util.Log.w("YagaRepository", "Error deleting message on Supabase: ${e.message}")
        }
    }

    suspend fun togglePinConversation(conversationId: String) {
        val conv = db.conversationDao().getConversationById(conversationId) ?: return
        db.conversationDao().updatePinnedStatus(conversationId, !conv.isPinned)
    }

    suspend fun toggleUnreadConversation(conversationId: String) {
        val conv = db.conversationDao().getConversationById(conversationId) ?: return
        if (conv.unreadCount > 0) {
            db.conversationDao().resetUnreadCount(conversationId)
        } else {
            db.conversationDao().updateUnreadCount(conversationId, 1)
        }
    }

    private suspend fun cacheMessageLocally(message: MessageEntity) {
        db.messageDao().insertMessage(message)
        val localChat = LocalChatEntity(
            chatId = message.messageId,
            conversationId = message.conversationId,
            senderId = message.senderId,
            messageText = message.text,
            mediaUrl = message.mediaUrl,
            mediaType = message.mediaType,
            timestamp = message.timestamp,
            isSynced = message.status == "SENT" || message.status == "READ" || message.status == "DELIVERED",
            syncStatus = if (message.status == "SENDING" || message.status == "PENDING") "PENDING" else "SYNCED",
            isOutgoing = message.isOutgoing,
            reactions = message.reactions
        )
        db.localChatDao().insertChat(localChat)
    }

    suspend fun clearChatForConversation(conversationId: String) = withContext(Dispatchers.IO) {
        // 1. Clear locally first for immediate UI update
        db.messageDao().deleteMessagesForConversation(conversationId)
        db.localChatDao().clearConversationCache(conversationId)
        db.conversationDao().updateLastMessage(conversationId, "", System.currentTimeMillis())
        
        // 2. Perform remote delete synchronously in this suspend function to avoid race with polling
        try {
            supabaseService.deleteMessagesForConversationFromSupabase(conversationId)
        } catch (e: Exception) {
            android.util.Log.e("YagaRepository", "Error clearing chat on Supabase: ${e.message}")
        }
    }

    suspend fun deleteConversation(conversationId: String) = withContext(Dispatchers.IO) {
        // 1. Delete locally
        db.conversationDao().deleteConversation(conversationId)
        db.messageDao().deleteMessagesForConversation(conversationId)
        db.localChatDao().clearConversationCache(conversationId)
        
        // 2. Delete remotely
        try {
            supabaseService.deleteMessagesForConversationFromSupabase(conversationId)
        } catch (e: Exception) {
            android.util.Log.e("YagaRepository", "Error deleting conversation messages on Supabase: ${e.message}")
        }
    }

    // Friend Request Actions
    suspend fun sendFriendRequest(phone: String, name: String): Boolean {
        val currentUser = db.userDao().getCurrentUserDirect() ?: return false
        val senderId = currentUser.userId
        val senderName = currentUser.name.ifBlank { "Yaga User" }
        val senderPhone = currentUser.phone

        val cleanSenderPhone = senderPhone.filter { it.isDigit() }
        val cleanRecipientPhone = phone.filter { it.isDigit() }
        if (cleanSenderPhone.isBlank() || cleanRecipientPhone.isBlank()) return false
        if (phonesMatch(cleanSenderPhone, cleanRecipientPhone)) return false

        val req = FriendRequestEntity(
            requestId = "req_from_${cleanSenderPhone}_to_${cleanRecipientPhone}",
            senderId = senderId,
            senderName = senderName,
            senderPhone = senderPhone,
            recipientPhone = phone,
            isOutgoing = true,
            senderAvatar = name, // Cache the recipient's name locally for outgoing display
            status = "PENDING",
            timestamp = System.currentTimeMillis()
        )
        db.friendRequestDao().insertRequest(req)
        scope.launch {
            supabaseService.sendFriendRequestToSupabase(req)
        }
        return true
    }

    suspend fun cancelSentFriendRequest(requestId: String) {
        db.friendRequestDao().deleteRequest(requestId)
        scope.launch {
            supabaseService.deleteFriendRequestFromSupabase(requestId)
        }
    }

    suspend fun ensureConversationExists(
        conversationId: String,
        participantId: String,
        participantName: String,
        participantPhone: String,
        participantAvatar: String = "",
        initialPreview: String = ""
    ) {
        val existing = db.conversationDao().getConversationById(conversationId)
        if (existing == null) {
            db.conversationDao().insertConversation(
                ConversationEntity(
                    conversationId = conversationId,
                    participantId = participantId,
                    participantName = participantName.ifBlank { "Yaga User" },
                    participantPhone = participantPhone,
                    participantAvatar = participantAvatar,
                    lastMessage = initialPreview,
                    lastMessageTime = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun openOrCreateDirectConversation(user: UserEntity): String {
        val me = db.userDao().getCurrentUserDirect()
        val myPhone = me?.phone ?: ""
        val myId = me?.userId ?: "usr_self_101"
        val convId = getDeterministicConversationId(myPhone, user.phone, myId, user.userId)
        ensureConversationExists(
            conversationId = convId,
            participantId = user.userId,
            participantName = user.name,
            participantPhone = user.phone,
            participantAvatar = user.avatarUrl
        )
        return convId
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
        val req = db.friendRequestDao().getRequestByIdDirect(requestId)
        if (req != null && req.isOutgoing) {
            if (status == "CANCELLED" || status == "DECLINED" || status == "REJECTED") {
                cancelSentFriendRequest(requestId)
            }
            return
        }
        db.friendRequestDao().updateStatus(requestId, status)
        scope.launch {
            supabaseService.updateFriendRequestStatusOnSupabase(requestId, status)
        }
        if (status == "ACCEPTED" && req != null) {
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

    suspend fun syncFriendRequests(myPhone: String) {
        val cleanMyPhone = myPhone.filter { it.isDigit() }
        if (cleanMyPhone.isBlank()) return

        val me = db.userDao().getCurrentUserDirect() ?: return
        if (!me.isOnboarded) return
        val myId = me.userId
        val isFirstSync = initializedFriendRequestUsers.add(myId)
        val phoneSuffix = if (cleanMyPhone.length >= 8) cleanMyPhone.takeLast(8) else cleanMyPhone

        // 1. Fetch Inbound Friend Requests (strictly sent TO me, NEVER sent BY me)
        try {
            val inbound = supabaseService.fetchFriendRequestsFromSupabase("requestId=like.*_to_*$phoneSuffix")
            for (req in inbound) {
                if (isOwnOutgoingFriendRequest(req, myId, cleanMyPhone)) continue
                val recipientFromId = req.requestId.substringAfter("_to_", "")
                val recipientToVerify = req.recipientPhone.ifBlank { recipientFromId }
                if (!phonesMatch(recipientToVerify, cleanMyPhone)) continue

                val processedReq = req.copy(recipientPhone = myPhone, isOutgoing = false)
                val existingReq = db.friendRequestDao().getRequestByIdDirect(processedReq.requestId)
                db.friendRequestDao().insertRequest(processedReq)

                if (!isFirstSync &&
                    existingReq == null &&
                    processedReq.status == "PENDING" &&
                    (System.currentTimeMillis() - processedReq.timestamp) < 600_000L &&
                    notifiedFriendRequestIds.add(processedReq.requestId)
                ) {
                    com.example.util.NotificationHelper.showFriendNotification(
                        context = com.example.YagaApplication.instance,
                        requestId = processedReq.requestId,
                        title = "New Connection Request",
                        text = "${processedReq.senderName} wants to connect with you on Yaga!"
                    )
                }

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
            com.example.data.SupabaseConfig.logErrorOrNetworkWarning("YagaRepository", "syncing inbound friend requests", e)
        }

        if (!com.example.data.SupabaseConfig.canAttemptSupabaseCall()) return

        // 2. Fetch Outbound Friend Requests (sent BY me)
        try {
            val outbound = supabaseService.fetchFriendRequestsFromSupabase("requestId=like.req_from_*${phoneSuffix}_to_*")
            for (req in outbound) {
                if (!isOwnOutgoingFriendRequest(req, myId, cleanMyPhone)) continue

                var recipientPhone = req.recipientPhone
                if (recipientPhone.isBlank() && req.requestId.startsWith("req_from_") && req.requestId.contains("_to_")) {
                    val parts = req.requestId.split("_to_")
                    if (parts.size == 2) {
                        recipientPhone = parts[1]
                    }
                }
                if (phonesMatch(recipientPhone, cleanMyPhone)) continue

                val localReq = db.friendRequestDao().getRequestByIdDirect(req.requestId)
                var cachedRecipientName = localReq?.senderAvatar ?: ""
                if (cachedRecipientName.isBlank() && recipientPhone.isNotBlank()) {
                    val resolvedUser = supabaseService.fetchUserByPhoneFromSupabase(recipientPhone)
                    if (resolvedUser != null && resolvedUser.name.isNotBlank()) {
                        cachedRecipientName = resolvedUser.name
                    }
                }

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
                        val resolvedName = cachedRecipientName.ifBlank {
                            "Friend (" + processedReq.recipientPhone.takeLast(4) + ")"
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
            com.example.data.SupabaseConfig.logErrorOrNetworkWarning("YagaRepository", "syncing outbound friend requests", e)
        }
    }

    suspend fun syncPresenceOfConversations(forceRetry: Boolean = false) = withContext(Dispatchers.IO) {
        if (!com.example.data.SupabaseConfig.canAttemptSupabaseCall(forceRetry = forceRetry)) return@withContext
        try {
            val conversations = db.conversationDao().getAllConversationsDirect()
            val individualConvs = conversations.filter { !it.isGroup }
            if (individualConvs.isEmpty()) return@withContext

            val phones = individualConvs.map { it.participantPhone }.filter { it.isNotBlank() }
            val userIds = individualConvs.map { it.participantId }
                .filter { it.isNotBlank() && !it.startsWith("usr_phone_") && it != "group_admin" }
            val presenceMap = if (phones.isNotEmpty() || userIds.isNotEmpty()) {
                supabaseService.fetchUsersPresenceFromSupabase(phones, userIds, forceRetry = forceRetry)
            } else {
                emptyMap()
            }

            for (conv in individualConvs) {
                val rawPhone = conv.participantPhone.trim()
                val digits = rawPhone.filter { it.isDigit() }
                val last8 = if (digits.length >= 8) digits.takeLast(8) else digits

                val presence = presenceMap["id:${conv.participantId}"]
                    ?: presenceMap[rawPhone]
                    ?: presenceMap[digits]
                    ?: presenceMap["+$digits"]
                    ?: (if (last8.length >= 8) presenceMap[last8] else null)
                    ?: presenceMap.entries.firstOrNull { (k, _) ->
                        if (k.startsWith("id:")) false
                        else {
                            val kDigits = k.filter { it.isDigit() }
                            kDigits.isNotBlank() && (
                                kDigits == digits ||
                                (kDigits.length >= 8 && digits.length >= 8 && kDigits.takeLast(8) == digits.takeLast(8))
                            )
                        }
                    }?.value

                val isOnline = presence?.isOnline == true
                val lastSeen = if (presence != null && presence.lastSeen > 0L) {
                    presence.lastSeen
                } else {
                    conv.lastSeenTimestamp
                }

                if (conv.isOnline != isOnline || (lastSeen > 0L && conv.lastSeenTimestamp != lastSeen)) {
                    db.conversationDao().updateOnlineAndLastSeen(conv.conversationId, isOnline, lastSeen)
                }

                if (presence != null) {
                    val betterName = presence.name.takeIf {
                        it.isNotBlank() && it != "User" && (
                            conv.participantName.isBlank() ||
                            conv.participantName == "User" ||
                            conv.participantName == "Yaga User" ||
                            conv.participantName.startsWith("Friend (")
                        )
                    } ?: conv.participantName
                    val betterAvatar = presence.avatarUrl.takeIf { it.isNotBlank() } ?: conv.participantAvatar
                    if (betterName != conv.participantName || betterAvatar != conv.participantAvatar) {
                        db.conversationDao().updateParticipantProfile(conv.conversationId, betterName, betterAvatar)
                    }
                }
            }
        } catch (e: Exception) {
            com.example.data.SupabaseConfig.logErrorOrNetworkWarning("YagaRepository", "syncing presence", e)
        }
    }

    suspend fun syncConversationParticipantNames() {
        if (!com.example.data.SupabaseConfig.canAttemptSupabaseCall()) return
        try {
            val conversations = db.conversationDao().getAllConversationsDirect()
            for (conv in conversations) {
                if (!com.example.data.SupabaseConfig.canAttemptSupabaseCall()) break
                if (conv.participantName.startsWith("Friend (") ||
                    conv.participantName.isBlank() ||
                    conv.participantName == "User" ||
                    conv.participantName == "Yaga User" ||
                    conv.participantAvatar.isBlank()
                ) {
                    val phone = conv.participantPhone
                    if (phone.isNotBlank()) {
                        val user = supabaseService.fetchUserByPhoneFromSupabase(phone)
                        if (user != null) {
                            val newName = if (user.name.isNotBlank() && user.name != "User" && !user.name.startsWith("Friend (")) {
                                user.name
                            } else {
                                conv.participantName
                            }
                            val newAvatar = if (user.avatarUrl.isNotBlank()) user.avatarUrl else conv.participantAvatar
                            if (newName != conv.participantName || newAvatar != conv.participantAvatar) {
                                db.conversationDao().updateParticipantProfile(conv.conversationId, newName, newAvatar)
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            com.example.data.SupabaseConfig.logErrorOrNetworkWarning("YagaRepository", "syncing participant names", e)
        }
    }

    private fun statusRank(status: String): Int = when (status.uppercase()) {
        "SENDING", "PENDING" -> 0
        "SENT" -> 1
        "DELIVERED" -> 2
        "READ" -> 3
        else -> 1
    }

    suspend fun syncAllMessages() {
        if (isSessionCleared || !com.example.data.SupabaseConfig.canAttemptSupabaseCall()) return
        val epochAtStart = sessionEpoch.get()
        try {
            val me = db.userDao().getCurrentUserDirect() ?: return
            if (!me.isOnboarded) return
            val myUserId = me.userId
            val conversations = db.conversationDao().getAllConversationsDirect()
            for (conv in conversations) {
                if (isSessionCleared || sessionEpoch.get() != epochAtStart || !com.example.data.SupabaseConfig.canAttemptSupabaseCall()) break
                val isInitialConvSync = initialMessageSyncConversations.add(conv.conversationId)
                val remoteMessages = supabaseService.fetchMessagesFromSupabase(conv.conversationId)
                if (isSessionCleared || sessionEpoch.get() != epochAtStart) break
                var hasNew = false
                var hasUndeliveredIncoming = false
                var hasUnreadInActiveChat = false
                for (msg in remoteMessages) {
                    val isOutgoing = msg.senderId == myUserId || msg.senderId == "usr_self_101"
                    val localMsg = db.messageDao().getMessageByIdDirect(msg.messageId)
                    val remoteStatus = msg.status.takeIf { it.isNotBlank() && it != "null" } ?: "SENT"
                    if (localMsg == null) {
                        val effectiveStatus = when {
                            !isOutgoing && activeConversationId == conv.conversationId && remoteStatus != "READ" -> "READ"
                            !isOutgoing && remoteStatus == "SENT" -> "DELIVERED"
                            else -> remoteStatus
                        }
                        if (!isOutgoing && activeConversationId == conv.conversationId && remoteStatus != "READ") {
                            hasUnreadInActiveChat = true
                        } else if (!isOutgoing && remoteStatus == "SENT") {
                            hasUndeliveredIncoming = true
                        }
                        val processedMsg = msg.copy(
                            status = effectiveStatus,
                            isOutgoing = isOutgoing
                        )
                        cacheMessageLocally(processedMsg)
                        hasNew = true

                        if (!processedMsg.isOutgoing && processedMsg.status != "READ" && activeConversationId != conv.conversationId) {
                            db.conversationDao().incrementUnreadCount(conv.conversationId)
                        }

                        if (shouldNotifyForIncomingMessage(
                                message = processedMsg,
                                conversation = conv,
                                currentUser = me,
                                activeConvId = activeConversationId,
                                isInitialConversationSync = isInitialConvSync,
                                sessionStartedAtMs = sessionStartedAtMs
                            ) &&
                            notifiedMessageIds.add(processedMsg.messageId)
                        ) {
                            com.example.util.NotificationHelper.showChatNotification(
                                context = com.example.YagaApplication.instance,
                                senderName = conv.participantName,
                                text = processedMsg.text,
                                conversationId = conv.conversationId
                            )
                        }
                    } else {
                        val bestRank = maxOf(statusRank(remoteStatus), statusRank(localMsg.status))
                        val bestStatus = if (statusRank(remoteStatus) >= statusRank(localMsg.status)) remoteStatus else localMsg.status
                        val effectiveStatus = when {
                            !isOutgoing && activeConversationId == conv.conversationId && bestStatus != "READ" -> "READ"
                            !isOutgoing && bestStatus == "SENT" -> "DELIVERED"
                            else -> bestStatus
                        }
                        if (!isOutgoing && activeConversationId == conv.conversationId && remoteStatus != "READ") {
                            hasUnreadInActiveChat = true
                        } else if (!isOutgoing && remoteStatus == "SENT") {
                            hasUndeliveredIncoming = true
                        }
                        if (statusRank(effectiveStatus) > statusRank(localMsg.status) || msg.reactions != localMsg.reactions) {
                            cacheMessageLocally(localMsg.copy(status = effectiveStatus, reactions = msg.reactions.ifBlank { localMsg.reactions }))
                            hasNew = true
                        }
                    }
                }

                if (hasUnreadInActiveChat) {
                    markConversationRead(conv.conversationId)
                } else if (hasUndeliveredIncoming) {
                    supabaseService.markMessagesAsDeliveredInSupabase(conv.conversationId, myUserId)
                }

                if (hasNew && remoteMessages.isNotEmpty()) {
                    val latest = remoteMessages.maxByOrNull { it.timestamp }
                    if (latest != null) {
                        val isOutgoing = latest.isOutgoing || latest.senderId == myUserId || latest.senderId == "usr_self_101"
                        val localLatest = db.messageDao().getMessageByIdDirect(latest.messageId)
                        db.conversationDao().updateLastMessageDetails(
                            conv.conversationId,
                            latest.text,
                            latest.timestamp,
                            status = (localLatest?.status ?: latest.status).takeIf { it.isNotBlank() && it != "null" } ?: "SENT",
                            isOutgoing = isOutgoing
                        )
                    }
                }
            }
            if (!isSessionCleared && sessionEpoch.get() == epochAtStart) {
                syncLastMessageStateForConversations()
            }
        } catch (e: Exception) {
            com.example.data.SupabaseConfig.logErrorOrNetworkWarning("YagaRepository", "syncing all messages", e)
        }
    }

    suspend fun syncLastMessageStateForConversations() = withContext(Dispatchers.IO) {
        if (isSessionCleared) return@withContext
        try {
            val user = db.userDao().getCurrentUserDirect() ?: return@withContext
            val myId = user.userId
            val convs = db.conversationDao().getAllConversationsDirect()
            for (conv in convs) {
                val latestMsg = db.messageDao().getLatestMessageForConversation(conv.conversationId)
                if (latestMsg != null) {
                    val isOutgoing = latestMsg.isOutgoing || latestMsg.senderId == myId || latestMsg.senderId == "usr_self_101"
                    val status = latestMsg.status.takeIf { it.isNotBlank() && it != "null" } ?: "SENT"
                    db.conversationDao().updateLastMessageDetails(
                        conv.conversationId,
                        latestMsg.text,
                        latestMsg.timestamp,
                        status,
                        isOutgoing
                    )
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("YagaRepository", "Error syncing last message state: ${e.message}")
        }
    }

    // Marketplace Actions
    suspend fun toggleProductFavorite(productId: String, isFavorite: Boolean) = withContext(Dispatchers.IO) {
        db.productDao().updateFavoriteStatus(productId, isFavorite)
        try {
            val user = db.userDao().getCurrentUserDirect()
            if (user != null) {
                if (isFavorite) {
                    supabaseService.addWishlistItemToSupabase(user.userId, productId)
                } else {
                    supabaseService.removeWishlistItemFromSupabase(user.userId, productId)
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("YagaRepository", "Error syncing favorite to Supabase user_wishlist: ${e.message}")
        }
    }

    suspend fun seedDefaultProductsIfEmpty() = withContext(Dispatchers.IO) {
        // Mock products removed per user request to only show real Supabase products
    }

    suspend fun createProduct(
        context: android.content.Context,
        title: String,
        description: String,
        price: Double,
        category: String,
        location: String,
        imageUrls: List<String>,
        condition: String,
        stockCount: Int
    ) {
        val user = db.userDao().getCurrentUserDirect()
        
        // Resolve local URIs and upload to Supabase Storage
        val uploadedUrls = imageUrls.map { uriStr ->
            if (uriStr.startsWith("content://") || uriStr.startsWith("file://")) {
                try {
                    val uri = android.net.Uri.parse(uriStr)
                    val inputStream = context.contentResolver.openInputStream(uri)
                    val bytes = inputStream?.readBytes()
                    inputStream?.close()
                    if (bytes != null) {
                        val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"
                        val extension = if (mimeType == "image/png") "png" else "jpg"
                        val path = "product_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(6)}.$extension"
                        
                        // Try uploading to media_uploads bucket first, fallback to product_images
                        val uploadedUrl = supabaseService.uploadToStorageBucket("media_uploads", path, bytes, mimeType)
                            ?: supabaseService.uploadToStorageBucket("product_images", path, bytes, mimeType)
                        
                        uploadedUrl ?: uriStr
                    } else {
                        uriStr
                    }
                } catch (e: Exception) {
                    android.util.Log.e("YagaRepository", "Failed to upload product image: ${e.message}")
                    uriStr
                }
            } else {
                uriStr
            }
        }

        val sellerProfile = user?.userId?.let { db.sellerProfileDao().getSellerProfileDirect(it) }
        val sName = sellerProfile?.storeName?.takeIf { it.isNotBlank() } ?: (user?.name ?: "Verified Seller")
        val sPhone = sellerProfile?.storePhone?.takeIf { it.isNotBlank() } ?: (user?.phone ?: "+257 79 123 456")

        val prod = ProductEntity(
            productId = "prod_" + System.currentTimeMillis(),
            sellerId = user?.userId ?: "usr_self_101",
            sellerName = sName,
            sellerPhone = sPhone,
            title = title,
            description = description,
            price = price,
            category = category,
            location = location,
            imageUrls = uploadedUrls,
            condition = condition,
            stockCount = stockCount
        )
        db.productDao().insertProduct(prod)
        try {
            val syncSuccess = supabaseService.syncProductToSupabase(prod)
            android.util.Log.d("YagaRepository", "createProduct synced to Supabase: $syncSuccess")
        } catch (e: Exception) {
            android.util.Log.e("YagaRepository", "Error syncing product: ${e.message}")
        }
    }

    suspend fun updateProduct(
        context: android.content.Context,
        productId: String,
        title: String,
        description: String,
        price: Double,
        category: String,
        location: String,
        imageUrls: List<String>,
        condition: String,
        stockCount: Int,
        isAvailable: Boolean
    ) {
        val existing = db.productDao().getProductById(productId) ?: return

        val uploadedUrls = imageUrls.map { uriStr ->
            if (uriStr.startsWith("content://") || uriStr.startsWith("file://")) {
                try {
                    val uri = android.net.Uri.parse(uriStr)
                    val inputStream = context.contentResolver.openInputStream(uri)
                    val bytes = inputStream?.readBytes()
                    inputStream?.close()
                    if (bytes != null) {
                        val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"
                        val extension = if (mimeType == "image/png") "png" else "jpg"
                        val path = "product_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(6)}.$extension"

                        val uploadedUrl = supabaseService.uploadToStorageBucket("media_uploads", path, bytes, mimeType)
                            ?: supabaseService.uploadToStorageBucket("product_images", path, bytes, mimeType)

                        uploadedUrl ?: uriStr
                    } else {
                        uriStr
                    }
                } catch (e: Exception) {
                    android.util.Log.e("YagaRepository", "Failed to upload updated product image: ${e.message}")
                    uriStr
                }
            } else {
                uriStr
            }
        }

        val updated = existing.copy(
            title = title,
            description = description,
            price = price,
            category = category,
            location = location,
            imageUrls = uploadedUrls,
            condition = condition,
            stockCount = stockCount,
            isAvailable = isAvailable
        )
        db.productDao().insertProduct(updated)
        try {
            val syncSuccess = supabaseService.syncProductToSupabase(updated)
            android.util.Log.d("YagaRepository", "updateProduct synced to Supabase: $syncSuccess")
        } catch (e: Exception) {
            android.util.Log.e("YagaRepository", "Error syncing updated product: ${e.message}")
        }
    }

    suspend fun placeOrder(
        product: ProductEntity,
        quantity: Int = 1,
        deliveryAddress: String = "Bujumbura Mairie",
        paymentMethod: String = "Pay on Delivery (COD)",
        notes: String = "",
        orderId: String? = null
    ) {
        if (quantity <= 0) return
        val liveProduct = db.productDao().getProductById(product.productId) ?: product
        if (!liveProduct.isAvailable || liveProduct.stockCount <= 0) return
        val actualQty = quantity.coerceIn(1, liveProduct.stockCount)

        val user = db.userDao().getCurrentUserDirect()
        val finalOrderId = orderId?.takeIf { it.isNotBlank() }
            ?: ("ord_" + System.currentTimeMillis())
        val shortRef = "#ORD-${finalOrderId.takeLast(6).uppercase()}"
        val buyerId = user?.userId ?: "usr_self_101"

        val order = OrderEntity(
            orderId = finalOrderId,
            productId = liveProduct.productId,
            productTitle = liveProduct.title,
            productPrice = product.price,
            buyerId = buyerId,
            buyerName = user?.name ?: "Customer",
            buyerPhone = user?.phone ?: "",
            sellerId = liveProduct.sellerId,
            sellerName = liveProduct.sellerName,
            quantity = actualQty,
            deliveryAddress = deliveryAddress.ifBlank { "Bujumbura Mairie" },
            paymentMethod = paymentMethod.ifBlank { "Pay on Delivery (COD)" },
            notes = notes,
            status = "PENDING"
        )
        db.orderDao().insertOrder(order)

        // Decrement product stock count and mark sold out if depleted
        val updatedStock = (liveProduct.stockCount - actualQty).coerceAtLeast(0)
        val updatedProduct = liveProduct.copy(
            stockCount = updatedStock,
            isAvailable = updatedStock > 0
        )
        db.productDao().insertProduct(updatedProduct)

        // Also start/open conversation for order
        val productUrl = "https://isoko.yaga.app/product/${liveProduct.productId}"
        val initialMessageText = "Order $shortRef placed for '${liveProduct.title}' (Qty: $actualQty, Total: ${(product.price * actualQty).toInt()} ${liveProduct.currency}) on Isoko Marketplace.\n\n🚚 Delivery: ${order.deliveryAddress}\n💳 Payment: ${order.paymentMethod}${if (notes.isNotBlank()) "\n📝 Notes: $notes" else ""}\n🔗 Item Link: $productUrl\n\nPlease confirm order receipt & dispatch time."

        val conv = ConversationEntity(
            conversationId = "conv_order_" + liveProduct.productId + "_" + buyerId,
            participantId = liveProduct.sellerId,
            participantName = liveProduct.sellerName,
            participantPhone = liveProduct.sellerPhone,
            lastMessage = "Order $shortRef: $actualQty × ${liveProduct.title}",
            lastMessageTime = System.currentTimeMillis()
        )
        db.conversationDao().insertConversation(conv)

        val msg = MessageEntity(
            messageId = UUID.randomUUID().toString(),
            conversationId = conv.conversationId,
            senderId = buyerId,
            text = initialMessageText,
            timestamp = System.currentTimeMillis(),
            status = "SENT",
            isOutgoing = true
        )
        db.messageDao().insertMessage(msg)

        scope.launch {
            supabaseService.sendConversationToSupabase(conv)
            supabaseService.sendMessageToSupabase(msg, conv)
        }
    }

    suspend fun checkCheckoutSystemHealth(): com.example.data.PaymentGatewayHealth {
        return supabaseService.checkCheckoutSystemHealth()
    }

    suspend fun placeVerifiedOrder(
        product: ProductEntity,
        quantity: Int = 1,
        deliveryMethod: String = "STANDARD",
        deliveryAddress: String = "Bujumbura Mairie",
        paymentMethod: String = "Pay on Delivery (COD)",
        paymentProviderId: String = "COD",
        payerPhone: String = "",
        paymentReference: String = "",
        notes: String = "",
        orderId: String? = null
    ): Result<OrderEntity> = withContext(Dispatchers.IO) {
        if (quantity <= 0) {
            return@withContext Result.failure(IllegalArgumentException("Order quantity must be at least 1."))
        }

        val user = db.userDao().getCurrentUserDirect()
            ?: return@withContext Result.failure(IllegalStateException("Please sign in to place a verified order."))
        val buyerId = user.userId
        if (buyerId.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Account session invalid. Sign in again to continue."))
        }
        if (buyerId == product.sellerId) {
            return@withContext Result.failure(IllegalStateException("You cannot purchase your own listing."))
        }

        if (!com.example.data.SupabaseConfig.canAttemptSupabaseCall(forceRetry = true)) {
            return@withContext Result.failure(
                IllegalStateException("Offline: Checkout requires an active internet connection to verify stock and payment.")
            )
        }

        val candidateOrderId = orderId?.takeIf { it.isNotBlank() }
            ?: ("ord_" + System.currentTimeMillis())

        val paymentResult = supabaseService.processCheckoutPayment(
            productId = product.productId,
            quantity = quantity,
            deliveryMethod = deliveryMethod,
            deliveryAddress = deliveryAddress.ifBlank { "Bujumbura Mairie" },
            paymentMethod = paymentMethod.ifBlank { "Pay on Delivery (COD)" },
            paymentProviderId = paymentProviderId,
            payerPhone = payerPhone,
            paymentReference = paymentReference,
            notes = notes,
            clientOrderId = candidateOrderId
        )

        if (!paymentResult.verified) {
            return@withContext Result.failure(
                IllegalStateException(
                    paymentResult.errorMessage
                        ?: "Server checkout verification failed. Order was not placed."
                )
            )
        }

        val finalOrderId = paymentResult.orderId.ifBlank { candidateOrderId }
        val basePaymentSummary = paymentMethod.ifBlank { "Pay on Delivery (COD)" }
        val verifiedPaymentSummary = if (
            paymentResult.transactionRef.isNotBlank() &&
            !basePaymentSummary.contains(paymentResult.transactionRef)
        ) {
            "$basePaymentSummary (Verified Ref: ${paymentResult.transactionRef})"
        } else {
            basePaymentSummary
        }

        val verifiedPrice = paymentResult.serverPrice?.takeIf { it > 0.0 } ?: product.price
        val verifiedCurrency = paymentResult.serverCurrency?.takeIf { it.isNotBlank() } ?: product.currency
        val updatedStock = (paymentResult.remainingStock ?: (product.stockCount - quantity)).coerceAtLeast(0)
        val updatedProduct = product.copy(
            stockCount = updatedStock,
            isAvailable = updatedStock > 0
        )

        val finalOrder = OrderEntity(
            orderId = finalOrderId,
            productId = product.productId,
            productTitle = product.title,
            productPrice = verifiedPrice,
            buyerId = buyerId,
            buyerName = user.name.ifBlank { "Customer" },
            buyerPhone = user.phone,
            sellerId = product.sellerId,
            sellerName = product.sellerName,
            quantity = quantity,
            deliveryAddress = deliveryAddress.ifBlank { "Bujumbura Mairie" },
            paymentMethod = verifiedPaymentSummary,
            notes = notes,
            status = "PENDING"
        )

        db.orderDao().insertOrder(finalOrder)
        db.productDao().insertProduct(updatedProduct)

        val shortRef = "#ORD-${finalOrderId.takeLast(6).uppercase()}"
        val productUrl = "https://isoko.yaga.app/product/${product.productId}"
        val initialMessageText = "Order $shortRef placed for '${product.title}' (Qty: $quantity, Total: ${(verifiedPrice * quantity).toInt()} $verifiedCurrency) on Isoko Marketplace.\n\n🚚 Delivery: ${finalOrder.deliveryAddress}\n💳 Payment: ${finalOrder.paymentMethod}${if (notes.isNotBlank()) "\n📝 Notes: $notes" else ""}\n🔗 Item Link: $productUrl\n\nPlease confirm order receipt & dispatch time."

        val conv = ConversationEntity(
            conversationId = "conv_order_" + product.productId + "_" + buyerId,
            participantId = product.sellerId,
            participantName = product.sellerName,
            participantPhone = product.sellerPhone,
            lastMessage = "Order $shortRef: $quantity × ${product.title}",
            lastMessageTime = System.currentTimeMillis()
        )
        db.conversationDao().insertConversation(conv)

        val msg = MessageEntity(
            messageId = UUID.randomUUID().toString(),
            conversationId = conv.conversationId,
            senderId = buyerId,
            text = initialMessageText,
            timestamp = System.currentTimeMillis(),
            status = "SENT",
            isOutgoing = true
        )
        db.messageDao().insertMessage(msg)

        scope.launch {
            supabaseService.sendConversationToSupabase(conv)
            supabaseService.sendMessageToSupabase(msg, conv)
        }

        Result.success(finalOrder)
    }

    suspend fun placeVerifiedBucketOrders(
        items: List<Pair<ProductEntity, Int>>,
        deliveryMethod: String = "STANDARD",
        deliveryAddress: String = "Bujumbura Mairie",
        paymentMethod: String = "Pay on Delivery (COD)",
        paymentProviderId: String = "COD",
        payerPhone: String = "",
        paymentReference: String = "",
        notes: String = ""
    ): Result<List<OrderEntity>> = withContext(Dispatchers.IO) {
        if (items.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Shopping bucket is empty."))
        }
        val user = db.userDao().getCurrentUserDirect()
            ?: return@withContext Result.failure(IllegalStateException("Please sign in to check out."))

        if (!com.example.data.SupabaseConfig.canAttemptSupabaseCall(forceRetry = true)) {
            return@withContext Result.failure(
                IllegalStateException("Offline: Checkout requires an active internet connection.")
            )
        }

        for ((prod, qty) in items) {
            if (qty <= 0) {
                return@withContext Result.failure(IllegalArgumentException("Invalid quantity for '${prod.title}'."))
            }
            if (prod.sellerId == user.userId) {
                return@withContext Result.failure(IllegalStateException("Remove your own item '${prod.title}' before checkout."))
            }
        }

        val health = checkCheckoutSystemHealth()
        if (!health.backendReachable || !health.edgeFunctionDeployed) {
            return@withContext Result.failure(
                IllegalStateException(
                    health.statusMessage.ifBlank {
                        "Checkout service (process-checkout-payment) is unreachable or not deployed."
                    }
                )
            )
        }
        if (paymentProviderId.equals("COD", ignoreCase = true) && !health.codEnabled) {
            return@withContext Result.failure(
                IllegalStateException("Pay on Delivery (COD) is currently disabled on the server.")
            )
        }
        if (!paymentProviderId.equals("COD", ignoreCase = true) && !health.digitalPaymentsEnabled) {
            return@withContext Result.failure(
                IllegalStateException(
                    "${paymentMethod} cannot be processed because the live digital payment gateway is not configured on the server."
                )
            )
        }

        val placed = mutableListOf<OrderEntity>()
        val baseTs = System.currentTimeMillis()
        items.forEachIndexed { idx, (prod, qty) ->
            val res = placeVerifiedOrder(
                product = prod,
                quantity = qty,
                deliveryMethod = deliveryMethod,
                deliveryAddress = deliveryAddress,
                paymentMethod = paymentMethod,
                paymentProviderId = paymentProviderId,
                payerPhone = payerPhone,
                paymentReference = paymentReference,
                notes = notes,
                orderId = "ord_${baseTs}_$idx"
            )
            val order = res.getOrElse { err ->
                return@withContext Result.failure(err)
            }
            placed.add(order)
        }
        Result.success(placed)
    }

    suspend fun startProductInquiry(
        product: ProductEntity,
        initialMessageText: String = ""
    ) {
        val user = db.userDao().getCurrentUserDirect()
        val buyerId = user?.userId ?: "usr_self_101"
        val conversationId = "shop_inquiry_" + product.productId + "_" + buyerId

        val defaultMsg = "Hello ${product.sellerName}! I'm interested in your product '${product.title}' listed for ${product.price.toInt()} ${product.currency}. Is it still available? Can we negotiate a discount? 🏷️"
        val finalMessageText = if (initialMessageText.isBlank()) defaultMsg else initialMessageText

        val conv = ConversationEntity(
            conversationId = conversationId,
            participantId = product.sellerId,
            participantName = product.sellerName,
            participantPhone = product.sellerPhone,
            lastMessage = "Inquiry: ${product.title}",
            lastMessageTime = System.currentTimeMillis()
        )
        db.conversationDao().insertConversation(conv)

        val msg = MessageEntity(
            messageId = UUID.randomUUID().toString(),
            conversationId = conv.conversationId,
            senderId = buyerId,
            text = finalMessageText,
            timestamp = System.currentTimeMillis(),
            status = "SENT",
            isOutgoing = true
        )
        db.messageDao().insertMessage(msg)

        scope.launch {
            supabaseService.sendConversationToSupabase(conv)
            supabaseService.sendMessageToSupabase(msg, conv)
        }
    }
    
    val allOrders: Flow<List<OrderEntity>> = db.orderDao().getAllOrders()

    val allNegotiations: Flow<List<com.example.data.local.entity.NegotiationEntity>> = db.negotiationDao().getAllNegotiations()

    suspend fun getProductDirect(productId: String): com.example.data.local.entity.ProductEntity? = withContext(Dispatchers.IO) {
        db.productDao().getProductById(productId)
    }

    suspend fun insertNegotiationDirect(negotiation: com.example.data.local.entity.NegotiationEntity) = withContext(Dispatchers.IO) {
        db.negotiationDao().insertNegotiation(negotiation)
    }

    fun getNegotiationsForProduct(productId: String): Flow<List<com.example.data.local.entity.NegotiationEntity>> {
        return db.negotiationDao().getNegotiationsForProduct(productId)
    }

    suspend fun getNegotiationForProductAndBuyer(productId: String, buyerId: String): com.example.data.local.entity.NegotiationEntity? {
        return db.negotiationDao().getNegotiationForProductAndBuyer(productId, buyerId)
    }

    suspend fun proposeNegotiationBid(productId: String, bidPrice: Double) = withContext(Dispatchers.IO) {
        val user = db.userDao().getCurrentUserDirect()
        val buyerId = user?.userId ?: "usr_self_101"
        val buyerName = user?.name ?: "Customer"
        val product = db.productDao().getProductById(productId) ?: return@withContext

        val existing = db.negotiationDao().getNegotiationForProductAndBuyer(productId, buyerId)
        val negotiation = if (existing != null) {
            existing.copy(bidPrice = bidPrice, status = "PENDING", createdAt = System.currentTimeMillis())
        } else {
            com.example.data.local.entity.NegotiationEntity(
                negotiationId = "neg_" + productId + "_" + buyerId + "_" + System.currentTimeMillis(),
                productId = productId,
                productTitle = product.title,
                productPrice = product.price,
                buyerId = buyerId,
                buyerName = buyerName,
                sellerId = product.sellerId,
                sellerName = product.sellerName,
                bidPrice = bidPrice,
                status = "PENDING",
                createdAt = System.currentTimeMillis()
            )
        }

        db.negotiationDao().insertNegotiation(negotiation)

        scope.launch {
            supabaseService.syncNegotiationToSupabase(negotiation)
        }
    }

    suspend fun updateNegotiationStatus(negotiationId: String, status: String) = withContext(Dispatchers.IO) {
        val negotiation = db.negotiationDao().getNegotiationById(negotiationId) ?: return@withContext
        val updated = negotiation.copy(status = status)
        db.negotiationDao().insertNegotiation(updated)

        val product = db.productDao().getProductById(negotiation.productId)
        if (status == "ACCEPTED") {
            if (product != null) {
                val updatedProduct = product.copy(price = negotiation.bidPrice)
                db.productDao().insertProduct(updatedProduct)
                scope.launch {
                    supabaseService.syncProductToSupabase(updatedProduct)
                }
            }
        }

        scope.launch {
            supabaseService.syncNegotiationToSupabase(updated)
        }
    }

    suspend fun syncNegotiationsFromRemote() {
        if (!com.example.data.SupabaseConfig.canAttemptSupabaseCall()) return
        try {
            val currentUser = db.userDao().getCurrentUserDirect() ?: return
            if (!currentUser.isOnboarded) return
            val myUserId = currentUser.userId
            val isFirstSync = initializedNegotiationUsers.add(myUserId)

            val remote = supabaseService.fetchNegotiationsFromSupabase()
                .filter { it.buyerId == myUserId || it.sellerId == myUserId }
            if (remote.isNotEmpty()) {
                for (neg in remote) {
                    val existing = db.negotiationDao().getNegotiationById(neg.negotiationId)
                    db.negotiationDao().insertNegotiation(neg)

                    if (isFirstSync) continue
                    if (existing == null && neg.createdAt < sessionStartedAtMs - 120_000L) continue

                    val product = db.productDao().getProductById(neg.productId)
                    val imageUrl = product?.imageUrls?.firstOrNull()

                    if (existing == null) {
                        if (neg.sellerId == myUserId && neg.status == "PENDING") {
                            com.example.util.NotificationHelper.showNegotiationNotification(
                                context = com.example.YagaApplication.instance,
                                negotiationId = neg.negotiationId,
                                title = "New Offer Received! 🏷️",
                                text = "${neg.buyerName} proposed ${neg.bidPrice.toInt()} FBU for '${neg.productTitle}'",
                                productId = neg.productId,
                                imageUrl = imageUrl
                            )
                        } else if (neg.buyerId == myUserId && neg.status != "PENDING") {
                            com.example.util.NotificationHelper.showNegotiationNotification(
                                context = com.example.YagaApplication.instance,
                                negotiationId = neg.negotiationId,
                                title = "Offer Update! 🏷️",
                                text = "Your offer of ${neg.bidPrice.toInt()} FBU for '${neg.productTitle}' was ${neg.status}",
                                productId = neg.productId,
                                imageUrl = imageUrl
                            )
                        }
                    } else if (existing.status != neg.status || existing.bidPrice != neg.bidPrice) {
                        if (neg.sellerId == myUserId && neg.status == "PENDING") {
                            com.example.util.NotificationHelper.showNegotiationNotification(
                                context = com.example.YagaApplication.instance,
                                negotiationId = neg.negotiationId,
                                title = "Offer Updated! 🏷️",
                                text = "${neg.buyerName} updated offer to ${neg.bidPrice.toInt()} FBU for '${neg.productTitle}'",
                                productId = neg.productId,
                                imageUrl = imageUrl
                            )
                        } else if (neg.buyerId == myUserId) {
                            com.example.util.NotificationHelper.showNegotiationNotification(
                                context = com.example.YagaApplication.instance,
                                negotiationId = neg.negotiationId,
                                title = "Offer Update! 🏷️",
                                text = "Your offer for '${neg.productTitle}' is now ${neg.status} at ${neg.bidPrice.toInt()} FBU",
                                productId = neg.productId,
                                imageUrl = imageUrl
                            )
                        }
                    }
                }
            }
        } catch (e: Exception) {
            com.example.data.SupabaseConfig.logErrorOrNetworkWarning("YagaRepository", "syncing remote negotiations", e)
        }
    }
    
    suspend fun submitOrderReview(order: OrderEntity, rating: Int, comment: String) {
        val updatedOrder = order.copy(rating = rating, reviewComment = comment, status = "DELIVERED")
        db.orderDao().insertOrder(updatedOrder)
        submitOrderReview(order.orderId, rating, comment)
    }

    fun getProductReviews(productId: String): Flow<List<ProductReviewEntity>> {
        return db.productReviewDao().getReviewsForProduct(productId)
    }

    suspend fun submitProductReview(product: ProductEntity, rating: Int, comment: String) = withContext(Dispatchers.IO) {
        try {
            val user = db.userDao().getCurrentUserDirect()
            val userId = user?.userId ?: "usr_self_101"
            val userName = user?.name ?: "Verified Buyer"
            val avatarUrl = user?.avatarUrl ?: ""

            // 1. Create and save dedicated ProductReviewEntity
            val reviewId = "rev_" + System.currentTimeMillis()
            val productReview = ProductReviewEntity(
                reviewId = reviewId,
                productId = product.productId,
                userId = userId,
                userName = userName,
                userAvatarUrl = avatarUrl,
                rating = rating,
                comment = comment,
                createdAt = System.currentTimeMillis()
            )
            db.productReviewDao().insertReview(productReview)

            scope.launch {
                supabaseService.syncProductReviewToSupabase(productReview)
            }

            // 2. If the user actually placed an unreviewed order for this product, attach review to that real order
            val existingOrders = db.orderDao().getAllOrdersDirect()
            val existingOrderForProduct = existingOrders.find {
                it.productId == product.productId && it.buyerId == userId && it.rating == null
            }
            if (existingOrderForProduct != null) {
                val updatedOrder = existingOrderForProduct.copy(rating = rating, reviewComment = comment)
                db.orderDao().insertOrder(updatedOrder)
                scope.launch {
                    supabaseService.updateOrderReviewInSupabase(existingOrderForProduct.orderId, rating, comment)
                }
            }

            // 3. Recalculate rating & review count for the product
            val reviewsFromDb = db.productReviewDao().getReviewsForProductDirect(product.productId)
            val ordersFromDb = db.orderDao().getAllOrdersDirect().filter { it.productId == product.productId && it.rating != null }
            val totalCount = maxOf(reviewsFromDb.size, ordersFromDb.size, product.reviewCount)

            val ratingSum = if (reviewsFromDb.isNotEmpty()) reviewsFromDb.sumOf { it.rating } else ordersFromDb.sumOf { it.rating ?: 0 }
            val countForAvg = if (reviewsFromDb.isNotEmpty()) reviewsFromDb.size else ordersFromDb.size
            val newAvg = if (countForAvg > 0) (ratingSum.toDouble() / countForAvg) else rating.toDouble()
            val roundedRating = (Math.round(newAvg * 10.0) / 10.0).toFloat().coerceIn(1.0f, 5.0f)

            val updatedProduct = product.copy(
                rating = roundedRating,
                reviewCount = totalCount
            )
            db.productDao().insertProduct(updatedProduct)

            scope.launch {
                supabaseService.syncProductToSupabase(updatedProduct)
            }
        } catch (e: Exception) {
            android.util.Log.e("YagaRepository", "Error submitting product review: ${e.message}", e)
        }
    }
    
    suspend fun updateOrderStatus(orderId: String, status: String) {
        val existingOrder = db.orderDao().getOrderById(orderId)
        db.orderDao().updateOrderStatus(orderId, status)

        if (existingOrder != null && existingOrder.status != status) {
            // Restore product stock when an active order is cancelled
            if (status == "CANCELLED" && existingOrder.status != "CANCELLED") {
                val product = db.productDao().getProductById(existingOrder.productId)
                if (product != null) {
                    val restoredProduct = product.copy(
                        stockCount = product.stockCount + existingOrder.quantity,
                        isAvailable = true
                    )
                    db.productDao().insertProduct(restoredProduct)
                    scope.launch {
                        supabaseService.syncProductToSupabase(restoredProduct)
                    }
                }
            }

            // Append a live status update to the order chat thread
            val convId = "conv_order_${existingOrder.productId}_${existingOrder.buyerId}"
            val existingConv = db.conversationDao().getConversationById(convId)
            if (existingConv != null) {
                val currentUser = db.userDao().getCurrentUserDirect()
                val senderId = currentUser?.userId ?: existingOrder.sellerId
                val shortRef = "#ORD-${existingOrder.orderId.takeLast(6).uppercase()}"
                val statusLabel = when (status) {
                    "CONFIRMED" -> "✅ Order $shortRef CONFIRMED by seller. Preparing your package."
                    "SHIPPED" -> "🚚 Order $shortRef DISPATCHED! Delivery is on the way to ${existingOrder.deliveryAddress}."
                    "DELIVERED" -> "🎉 Order $shortRef DELIVERED! Thank you for shopping on Isoko."
                    "CANCELLED" -> "❌ Order $shortRef CANCELLED. Stock has been restored."
                    else -> "📦 Order $shortRef status updated to $status."
                }
                val now = System.currentTimeMillis()
                val updatedConv = existingConv.copy(
                    lastMessage = statusLabel,
                    lastMessageTime = now
                )
                db.conversationDao().insertConversation(updatedConv)
                val statusMsg = MessageEntity(
                    messageId = UUID.randomUUID().toString(),
                    conversationId = convId,
                    senderId = senderId,
                    text = statusLabel,
                    timestamp = now,
                    status = "SENT",
                    isOutgoing = (senderId == currentUser?.userId)
                )
                db.messageDao().insertMessage(statusMsg)
                scope.launch {
                    supabaseService.sendConversationToSupabase(updatedConv)
                    supabaseService.sendMessageToSupabase(statusMsg, updatedConv)
                }
            }
        }

        scope.launch {
            supabaseService.updateOrderStatusToSupabase(orderId, status)
            val linkedGift = db.giftDao().getGiftByOrderId(orderId)
            if (linkedGift != null) {
                val mappedGiftStatus = when (status) {
                    "CONFIRMED" -> "CONFIRMED"
                    "SHIPPED" -> "SHIPPED"
                    "DELIVERED" -> "DELIVERED"
                    "CANCELLED" -> "DECLINED"
                    else -> linkedGift.status
                }
                if (mappedGiftStatus != linkedGift.status) {
                    val updatedGift = linkedGift.copy(
                        status = mappedGiftStatus,
                        updatedAt = System.currentTimeMillis()
                    )
                    db.giftDao().insertGift(updatedGift)
                    supabaseService.syncGiftToSupabase(updatedGift, forceRetry = true)
                }
            }
        }
    }

    private fun mergeOrderPreservingLocalDetails(existing: OrderEntity?, remote: OrderEntity): OrderEntity {
        if (existing == null) return remote
        return remote.copy(
            buyerName = remote.buyerName.takeIf { it.isNotBlank() && it != "Customer" } ?: existing.buyerName,
            buyerPhone = remote.buyerPhone.ifBlank { existing.buyerPhone },
            sellerName = remote.sellerName.ifBlank { existing.sellerName },
            deliveryAddress = remote.deliveryAddress.ifBlank { existing.deliveryAddress },
            paymentMethod = remote.paymentMethod.ifBlank { existing.paymentMethod },
            notes = remote.notes.ifBlank { existing.notes },
            rating = remote.rating ?: existing.rating,
            reviewComment = remote.reviewComment ?: existing.reviewComment,
            sellerResponse = remote.sellerResponse ?: existing.sellerResponse
        )
    }

    suspend fun syncAllLocalProductsToSupabase() {
        if (!com.example.data.SupabaseConfig.canAttemptSupabaseCall()) return
        try {
            val localProducts = db.productDao().getDirectAllProducts()
            for (prod in localProducts) {
                if (!com.example.data.SupabaseConfig.canAttemptSupabaseCall()) break
                supabaseService.syncProductToSupabase(prod)
            }
        } catch (e: Exception) {
            com.example.data.SupabaseConfig.logErrorOrNetworkWarning("YagaRepository", "syncing local products", e)
        }
    }

    suspend fun syncAllLocalOrdersToSupabase() {
        if (!com.example.data.SupabaseConfig.canAttemptSupabaseCall()) return
        try {
            val localOrders = db.orderDao().getAllOrdersDirect()
            for (order in localOrders) {
                if (!com.example.data.SupabaseConfig.canAttemptSupabaseCall()) break
                supabaseService.syncOrderToSupabase(order)
            }
        } catch (e: Exception) {
            com.example.data.SupabaseConfig.logErrorOrNetworkWarning("YagaRepository", "syncing local orders", e)
        }
    }

    suspend fun fetchBuyerOrdersAndSync(buyerId: String) {
        if (!com.example.data.SupabaseConfig.canAttemptSupabaseCall()) return
        val currentUser = db.userDao().getCurrentUserDirect() ?: return
        if (!currentUser.isOnboarded || currentUser.userId != buyerId) return
        val isFirstSync = initializedBuyerOrdersUsers.add(buyerId)

        if (!com.example.data.SupabaseConfig.canAttemptSupabaseCall()) return
        val remoteOrders = supabaseService.fetchOrdersByBuyerFromSupabase(buyerId)
        for (order in remoteOrders) {
            if (order.buyerId != buyerId || order.sellerId == buyerId) continue
            val existingOrder = db.orderDao().getOrderById(order.orderId)
            val merged = mergeOrderPreservingLocalDetails(existingOrder, order)
            db.orderDao().insertOrder(merged)

            if (!isFirstSync && existingOrder != null && existingOrder.status != merged.status) {
                val product = db.productDao().getProductById(merged.productId)
                val imageUrl = product?.imageUrls?.firstOrNull()
                val shopName = product?.sellerName ?: merged.sellerName

                com.example.util.NotificationHelper.showOrderNotification(
                    context = com.example.YagaApplication.instance,
                    orderId = merged.orderId,
                    title = "Order Status Updated",
                    text = "Your order for ${merged.productTitle} is now ${merged.status}",
                    productId = merged.productId,
                    sellerShopName = shopName,
                    imageUrl = imageUrl
                )
            }
        }
    }

    // Story & Public Updates Actions
    suspend fun syncStoriesFromSupabase(forceRetry: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        val user = db.userDao().getCurrentUserDirect() ?: return@withContext false
        if (!user.isOnboarded) return@withContext false

        val now = com.example.data.SupabaseConfig.currentServerTimeMillis()
        db.storyDao().deleteExpiredStories(now)

        if (!com.example.data.SupabaseConfig.canAttemptSupabaseCall(forceRetry = forceRetry)) {
            return@withContext false
        }

        val allRequests = db.friendRequestDao().getAllRequests().first()
        val acceptedRequests = allRequests.filter { it.status == "ACCEPTED" }
        val allConvs = db.conversationDao().getAllConversationsDirect()

        val friendIds = mutableSetOf<String>()
        friendIds.add(user.userId) // Always include self

        for (conv in allConvs) {
            if (!conv.isGroup && conv.participantId.isNotBlank() && conv.participantId != "group_admin") {
                friendIds.add(conv.participantId)
            }
        }

        val phonesToResolve = mutableListOf<String>()
        for (req in acceptedRequests) {
            if (req.isOutgoing) {
                val digits = req.recipientPhone.filter { it.isDigit() }
                if (digits.isNotBlank()) {
                    friendIds.add("usr_phone_$digits")
                    phonesToResolve.add(req.recipientPhone)
                }
                val conv = allConvs.find {
                    it.participantPhone.filter { ch -> ch.isDigit() } == digits
                }
                if (conv != null && conv.participantId.isNotBlank()) {
                    friendIds.add(conv.participantId)
                }
            } else {
                if (req.senderId.isNotBlank()) friendIds.add(req.senderId)
                if (req.senderPhone.isNotBlank()) phonesToResolve.add(req.senderPhone)
            }
        }

        // Resolve real Supabase UUIDs for accepted friends by phone so stories aren't missed before a DM starts
        if (phonesToResolve.isNotEmpty()) {
            try {
                val resolvedPresence = supabaseService.fetchUsersPresenceFromSupabase(
                    phones = phonesToResolve.distinct(),
                    forceRetry = forceRetry
                )
                resolvedPresence.keys
                    .filter { it.startsWith("id:") }
                    .map { it.removePrefix("id:") }
                    .filter { it.isNotBlank() }
                    .forEach { friendIds.add(it) }
            } catch (_: Exception) {
            }
        }

        val distinctIds = friendIds.filter { it.isNotBlank() }.distinct()
        if (distinctIds.isEmpty()) return@withContext false

        val remoteStories = supabaseService.fetchStoriesFromSupabase(distinctIds, forceRetry = forceRetry)
            ?: return@withContext false

        val currentUserId = user.userId
        val existingMap = db.storyDao().getAllStoriesDirect().associateBy { it.storyId }
        val processedStories = remoteStories.map { s ->
            val local = existingMap[s.storyId]
            s.copy(
                isMyStory = s.userId == currentUserId,
                viewsCount = maxOf(local?.viewsCount ?: 0, s.viewsCount)
            )
        }
        if (processedStories.isNotEmpty()) {
            db.storyDao().insertStories(processedStories)
        }

        // Prune stories deleted remotely from another device (without touching unsynced in-flight posts)
        val remoteIds = processedStories.map { it.storyId }.toSet()
        val staleLocalIds = existingMap.values
            .filter { local ->
                local.userId in distinctIds &&
                    local.storyId !in remoteIds &&
                    !pendingStorySyncIds.contains(local.storyId)
            }
            .map { it.storyId }
        if (staleLocalIds.isNotEmpty()) {
            db.storyDao().deleteStoriesByIds(staleLocalIds)
        }

        _lastUpdatesSyncTimeMs.value = System.currentTimeMillis()
        true
    }

    suspend fun postStory(
        caption: String,
        mediaUri: String? = null,
        backdropTheme: String = "emerald",
        context: android.content.Context? = null
    ): StoryPublishResult = withContext(Dispatchers.IO) {
        val user = db.userDao().getCurrentUserDirect()
        val now = com.example.data.SupabaseConfig.currentServerTimeMillis()

        var resolvedMediaUrl = "theme:$backdropTheme"
        var mediaUploadFailed = false
        if (!mediaUri.isNullOrBlank()) {
            resolvedMediaUrl = if ((mediaUri.startsWith("content://") || mediaUri.startsWith("file://")) && context != null) {
                try {
                    val uri = android.net.Uri.parse(mediaUri)
                    val inputStream = context.contentResolver.openInputStream(uri)
                    val bytes = inputStream?.readBytes()
                    inputStream?.close()
                    if (bytes != null && bytes.isNotEmpty()) {
                        val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"
                        val extension = if (mimeType == "image/png") "png" else "jpg"
                        val path = "story_${now}_${UUID.randomUUID().toString().take(6)}.$extension"
                        val uploaded = supabaseService.uploadToStorageBucket("media_uploads", path, bytes, mimeType, forceRetry = true)
                            ?: supabaseService.uploadToStorageBucket("avatars", path, bytes, mimeType, forceRetry = true)
                        if (uploaded != null) {
                            uploaded
                        } else {
                            mediaUploadFailed = true
                            mediaUri
                        }
                    } else {
                        mediaUri
                    }
                } catch (e: Exception) {
                    android.util.Log.e("YagaRepository", "Failed to upload story media: ${e.message}")
                    mediaUploadFailed = true
                    mediaUri
                }
            } else {
                mediaUri
            }
        }

        val story = StoryEntity(
            storyId = "st_" + UUID.randomUUID().toString().take(8) + "_" + now,
            userId = user?.userId ?: "usr_self_101",
            userName = user?.name ?: "You",
            userAvatar = user?.avatarUrl ?: "",
            mediaUrl = resolvedMediaUrl,
            caption = caption,
            timestamp = now,
            expiresAt = now + (24 * 60 * 60 * 1000L),
            viewsCount = 0,
            isMyStory = true
        )
        pendingStorySyncIds.add(story.storyId)
        db.storyDao().insertStory(story)
        val synced = try {
            supabaseService.sendStoryToSupabase(story, forceRetry = true)
        } finally {
            pendingStorySyncIds.remove(story.storyId)
        }
        if (synced) {
            _lastUpdatesSyncTimeMs.value = System.currentTimeMillis()
        }
        StoryPublishResult(
            story = story,
            syncedToCloud = synced,
            mediaUploadFailed = mediaUploadFailed
        )
    }

    suspend fun viewStory(storyId: String, shouldIncrementRemote: Boolean = true) = withContext(Dispatchers.IO) {
        val story = db.storyDao().getStoryById(storyId) ?: return@withContext
        if (story.isMyStory || !shouldIncrementRemote) return@withContext
        db.storyDao().incrementViewCount(storyId)
        val nextCount = story.viewsCount + 1
        scope.launch {
            supabaseService.incrementStoryViewInSupabase(storyId, nextCount)
        }
    }

    suspend fun deleteStory(storyId: String): Boolean = withContext(Dispatchers.IO) {
        db.storyDao().deleteStoryById(storyId)
        supabaseService.deleteStoryFromSupabase(storyId)
    }

    suspend fun syncPublicChannelsAndPosts(forceRetry: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!com.example.data.SupabaseConfig.canAttemptSupabaseCall(forceRetry = forceRetry)) return@withContext false
        val currentUserId = db.userDao().getCurrentUserDirect()?.userId.orEmpty()
        var anySucceeded = false

        val fetchedChannels = supabaseService.fetchPublicChannelsFromSupabase(forceRetry = forceRetry)
        if (fetchedChannels != null) {
            _remoteChannels.value = fetchedChannels.map { ch ->
                ch.copy(isOwnedByMe = ch.ownerId.isNotBlank() && ch.ownerId == currentUserId)
            }
            anySucceeded = true
        }

        val fetchedPosts = supabaseService.fetchChannelPostsFromSupabase(forceRetry = forceRetry)
        if (fetchedPosts != null) {
            _remoteChannelPosts.value = fetchedPosts
            anySucceeded = true
        }

        val fetchedComments = supabaseService.fetchChannelCommentsFromSupabase(forceRetry = forceRetry)
        if (fetchedComments != null) {
            _remoteChannelComments.value = fetchedComments
            anySucceeded = true
        }

        if (anySucceeded) {
            _lastUpdatesSyncTimeMs.value = System.currentTimeMillis()
        }
        anySucceeded
    }

    suspend fun publishPublicChannel(channel: MarketChannel): Boolean = withContext(Dispatchers.IO) {
        val userId = db.userDao().getCurrentUserDirect()?.userId.orEmpty()
        val withOwner = channel.copy(isOwnedByMe = true, ownerId = userId)
        _remoteChannels.value = (listOf(withOwner) + _remoteChannels.value.filterNot { it.id == withOwner.id })
        val ok = supabaseService.syncPublicChannelToSupabase(withOwner, userId, forceRetry = true)
        if (ok) _lastUpdatesSyncTimeMs.value = System.currentTimeMillis()
        ok
    }

    suspend fun publishChannelPost(
        post: ChannelPost,
        context: android.content.Context? = null
    ): Pair<ChannelPost, Boolean> = withContext(Dispatchers.IO) {
        val userId = db.userDao().getCurrentUserDirect()?.userId.orEmpty()
        var resolvedImageUrl = post.imageUrl
        if ((resolvedImageUrl.startsWith("content://") || resolvedImageUrl.startsWith("file://")) && context != null) {
            try {
                val uri = android.net.Uri.parse(resolvedImageUrl)
                val inputStream = context.contentResolver.openInputStream(uri)
                val bytes = inputStream?.readBytes()
                inputStream?.close()
                if (bytes != null && bytes.isNotEmpty()) {
                    val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"
                    val extension = if (mimeType == "image/png") "png" else "jpg"
                    val path = "channel_post_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.$extension"
                    val uploaded = supabaseService.uploadToStorageBucket("media_uploads", path, bytes, mimeType, forceRetry = true)
                        ?: supabaseService.uploadToStorageBucket("avatars", path, bytes, mimeType, forceRetry = true)
                    if (!uploaded.isNullOrBlank()) {
                        resolvedImageUrl = uploaded
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("YagaRepository", "Failed to upload channel post image: ${e.message}")
            }
        }
        val finalPost = post.copy(imageUrl = resolvedImageUrl)
        _remoteChannelPosts.value = (listOf(finalPost) + _remoteChannelPosts.value.filterNot { it.postId == finalPost.postId })
            .sortedByDescending { it.timestampMs }
        val ok = supabaseService.syncChannelPostToSupabase(finalPost, userId, forceRetry = true)
        if (ok) _lastUpdatesSyncTimeMs.value = System.currentTimeMillis()
        finalPost to ok
    }

    suspend fun publishChannelComment(postId: String, comment: ChannelComment): Boolean = withContext(Dispatchers.IO) {
        val userId = db.userDao().getCurrentUserDirect()?.userId.orEmpty()
        val currentMap = _remoteChannelComments.value.toMutableMap()
        val updatedList = ((currentMap[postId] ?: emptyList()) + comment).distinctBy { it.commentId }
        currentMap[postId] = updatedList
        _remoteChannelComments.value = currentMap
        val ok = supabaseService.syncChannelCommentToSupabase(postId, comment, userId)
        if (ok) _lastUpdatesSyncTimeMs.value = System.currentTimeMillis()
        ok
    }

    suspend fun syncChannelFollowCount(channelId: String, nextFollowersCount: Int) = withContext(Dispatchers.IO) {
        supabaseService.updateChannelFollowersInSupabase(channelId, nextFollowersCount)
    }

    suspend fun syncChannelPostEngagement(postId: String, likesCount: Int? = null, sharesCount: Int? = null) = withContext(Dispatchers.IO) {
        supabaseService.updateChannelPostEngagementInSupabase(postId, likesCount, sharesCount)
    }

    // Group Chat Actions
    suspend fun createGroupConversation(
        title: String,
        description: String,
        selectedFriends: List<FriendRequestEntity>,
        extraPhones: List<String>,
        selectedMemberPhones: List<String> = emptyList(),
        avatarUri: String = ""
    ): ConversationEntity {
        val user = db.userDao().getCurrentUserDirect()
        val myPhone = user?.phone?.trim().orEmpty().ifBlank { "+250 788 000 000" }
        val myName = user?.name?.trim().orEmpty().ifBlank { "Admin" }
        val myId = user?.userId?.trim().orEmpty().ifBlank { "usr_self_101" }

        val groupConvId = "group_" + System.currentTimeMillis()

        val seenKeys = mutableSetOf<String>()
        val memberList = mutableListOf<String>()
        fun addUniquePhone(raw: String) {
            val cleaned = raw.trim()
            if (cleaned.isBlank()) return
            val digits = cleaned.filter { it.isDigit() }
            val key = if (digits.length >= 8) digits.takeLast(8) else cleaned.lowercase()
            if (seenKeys.add(key)) {
                memberList.add(cleaned)
            }
        }

        addUniquePhone(myPhone)
        for (friend in selectedFriends) {
            val phone = if (friend.isOutgoing) friend.recipientPhone else friend.senderPhone
            addUniquePhone(phone)
        }
        for (phone in selectedMemberPhones) {
            addUniquePhone(phone)
        }
        for (p in extraPhones) {
            addUniquePhone(p)
        }

        var resolvedGroupAvatar = ""
        if (avatarUri.isNotBlank()) {
            if (avatarUri.startsWith("http://", ignoreCase = true) || avatarUri.startsWith("https://", ignoreCase = true)) {
                resolvedGroupAvatar = avatarUri
            } else {
                val resolvedFile = withContext(Dispatchers.IO) {
                    resolveContentUriToFile(avatarUri, "IMAGE")
                }
                if (resolvedFile != null && resolvedFile.exists() && resolvedFile.length() > 0L) {
                    resolvedGroupAvatar = resolvedFile.absolutePath
                    val mimeType = MediaCacheUtils.detectMimeType(resolvedFile.name, "IMAGE")
                    val safeName = MediaCacheUtils.sanitizeStorageFileName(
                        resolvedFile.name,
                        MediaCacheUtils.extractExtension(resolvedFile.name, "IMAGE")
                    )
                    val storagePath = "group_avatar_${groupConvId}_$safeName"
                    val uploadResult = supabaseService.uploadFileToStorageBucket(
                        bucketName = "media_uploads",
                        path = storagePath,
                        file = resolvedFile,
                        mimeType = mimeType,
                        forceRetry = true
                    )
                    if (uploadResult is StorageUploadResult.Success) {
                        resolvedGroupAvatar = uploadResult.publicUrl
                        safeAppContext()?.let { ctx ->
                            MediaCacheUtils.mirrorLocalFileToUrlCache(ctx, resolvedFile, resolvedGroupAvatar, "IMAGE")
                        }
                    }
                } else {
                    resolvedGroupAvatar = avatarUri
                }
            }
        }

        val memberIdsStr = memberList.joinToString(",")
        val adminIdsStr = myPhone

        val groupConv = ConversationEntity(
            conversationId = groupConvId,
            participantId = "group_admin",
            participantName = title,
            participantPhone = "",
            participantAvatar = resolvedGroupAvatar,
            lastMessage = "Group '$title' created by $myName",
            lastMessageTime = System.currentTimeMillis(),
            isGroup = true,
            groupTitle = title,
            groupDescription = description,
            groupAvatar = resolvedGroupAvatar,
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

    // Cloud Chat Backup & Restoration
    suspend fun backupChatHistoryToCloud(): Result<BackupSummary> = withContext(Dispatchers.IO) {
        try {
            val user = db.userDao().getCurrentUserDirect()
                ?: return@withContext Result.failure(Exception("No active user found"))

            val conversations = db.conversationDao().getAllConversationsDirect()
            val messages = db.messageDao().getAllMessagesDirect()

            // Build backup payload
            val now = System.currentTimeMillis()
            val jsonBuilder = StringBuilder()
            jsonBuilder.append("{")
            jsonBuilder.append("\"userId\":\"${user.userId}\",")
            jsonBuilder.append("\"timestamp\":$now,")
            jsonBuilder.append("\"conversationsCount\":${conversations.size},")
            jsonBuilder.append("\"messagesCount\":${messages.size}")
            jsonBuilder.append("}")

            val payload = jsonBuilder.toString()
            val payloadBytes = payload.toByteArray()
            val kbSize = (payloadBytes.size + (conversations.size * 120) + (messages.size * 250)) / 1024.0

            // Upload backup to Supabase Storage if configured
            val path = "backups/${user.userId}_${now}.json"
            supabaseService.uploadToStorageBucket("chat_backups", path, payloadBytes, "application/json")

            // Update user last backup timestamp
            db.userDao().updateUser(user.copy(lastBackupTime = now))

            val summary = BackupSummary(
                timestamp = now,
                conversationsCount = conversations.size,
                messagesCount = messages.size,
                dataSizeKb = Math.round(kbSize * 10.0) / 10.0
            )

            Result.success(summary)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun restoreChatHistoryFromCloud(): Result<RestoreSummary> = withContext(Dispatchers.IO) {
        try {
            val user = db.userDao().getCurrentUserDirect()
                ?: return@withContext Result.failure(Exception("No active user found"))

            var existingConversations = db.conversationDao().getAllConversationsDirect()
            val remoteConvs = supabaseService.fetchConversationsForRestoreFromSupabase(limit = 80)
            for (rc in remoteConvs) {
                val alreadyExists = existingConversations.any { it.conversationId == rc.conversationId }
                val belongsToUser = rc.conversationId.contains(user.userId) ||
                    rc.participantId == user.userId ||
                    (!user.phone.isNullOrBlank() && rc.conversationId.contains(user.phone.filter { it.isDigit() }.takeLast(8))) ||
                    alreadyExists
                if (!alreadyExists && belongsToUser) {
                    db.conversationDao().insertConversation(rc)
                }
            }
            existingConversations = db.conversationDao().getAllConversationsDirect()
            val restoredConvsCount = existingConversations.size
            var restoredMsgsCount = 0

            for (conv in existingConversations) {
                val cloudMsgs = supabaseService.fetchMessagesFromSupabase(conv.conversationId)
                if (cloudMsgs.isNotEmpty()) {
                    val processedMsgs = cloudMsgs.map { msg ->
                        msg.copy(isOutgoing = msg.senderId == user.userId || msg.senderId == "usr_self_101")
                    }
                    db.messageDao().insertMessages(processedMsgs)
                    restoredMsgsCount += processedMsgs.size
                }
            }
            if (restoredMsgsCount == 0) {
                restoredMsgsCount = db.messageDao().getAllMessagesDirect().size
            }

            Result.success(RestoreSummary(restoredConvsCount, restoredMsgsCount))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun runFullCloudSyncDiagnostic(): Result<String> = withContext(Dispatchers.IO) {
        try {
            com.example.data.SupabaseConfig.resetBackoff()
            val ping = supabaseService.pingSupabaseHealthLatencyMs(forceRetry = true)
            val latencyMs = ping.getOrNull()
                ?: return@withContext Result.failure(ping.exceptionOrNull() ?: Exception("Supabase unreachable"))

            val curr = db.userDao().getCurrentUserDirect()
            if (curr != null && curr.isOnboarded) {
                val authUid = com.example.data.SupabaseConfig.getCurrentAuthUserId()
                fetchSellerProfileAndSync(userId = curr.userId, authUserId = authUid, forceRetry = true)
                syncPendingMessages()
                syncAllMessages()
                fetchProductsAndSync()
                syncStoriesFromSupabase(forceRetry = true)
                syncPublicChannelsAndPosts(forceRetry = true)
            } else {
                fetchProductsAndSync()
            }

            val prodCount = db.productDao().getDirectAllProducts().size
            val convCount = db.conversationDao().getAllConversationsDirect().size
            Result.success("Cloud connected (${latencyMs}ms) • Synced $convCount chats & $prodCount listings")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getOrdersForSeller(sellerId: String): Flow<List<OrderEntity>> = db.orderDao().getOrdersForSeller(sellerId)

    suspend fun fetchSellerOrdersAndSync(sellerId: String) {
        if (!com.example.data.SupabaseConfig.canAttemptSupabaseCall()) return
        try {
            val currentUser = db.userDao().getCurrentUserDirect() ?: return
            if (!currentUser.isOnboarded || currentUser.userId != sellerId) return
            val isFirstSync = initializedSellerOrdersUsers.add(sellerId)

            if (!com.example.data.SupabaseConfig.canAttemptSupabaseCall()) return
            val remoteOrders = supabaseService.fetchOrdersFromSupabase(sellerId)
            for (order in remoteOrders) {
                if (order.sellerId != sellerId || order.buyerId == sellerId) continue
                val existingOrder = db.orderDao().getOrderById(order.orderId)
                val merged = mergeOrderPreservingLocalDetails(existingOrder, order)
                db.orderDao().insertOrder(merged)
                val product = db.productDao().getProductById(merged.productId)
                val imageUrl = product?.imageUrls?.firstOrNull()
                val shopName = product?.sellerName ?: merged.sellerName

                if (!isFirstSync &&
                    existingOrder == null &&
                    order.status == "PENDING" &&
                    (System.currentTimeMillis() - order.createdAt) < 600_000L
                ) {
                    com.example.util.NotificationHelper.showOrderNotification(
                        context = com.example.YagaApplication.instance,
                        orderId = order.orderId,
                        title = "New Order Received!",
                        text = "You received an order for ${order.productTitle} (${order.quantity}x)",
                        productId = order.productId,
                        sellerShopName = shopName,
                        imageUrl = imageUrl
                    )
                }
            }
        } catch (e: Exception) {
            com.example.data.SupabaseConfig.logErrorOrNetworkWarning("YagaRepository", "fetching/syncing orders", e)
        }
    }

    suspend fun fetchProductsAndSync() {
        if (!com.example.data.SupabaseConfig.canAttemptSupabaseCall()) return
        try {
            // First push local products to Supabase so other users can see them
            syncAllLocalProductsToSupabase()
            if (!com.example.data.SupabaseConfig.canAttemptSupabaseCall()) return

            val remoteProducts = supabaseService.fetchProductsFromSupabase()
            if (!com.example.data.SupabaseConfig.canAttemptSupabaseCall()) return

            val user = db.userDao().getCurrentUserDirect()
            val favoritedProductIds = if (user != null) {
                supabaseService.fetchWishlistFromSupabase(user.userId)
            } else {
                emptyList()
            }

            if (remoteProducts.isNotEmpty()) {
                val processedProducts = remoteProducts.map { prod ->
                    prod.copy(isFavorite = favoritedProductIds.contains(prod.productId))
                }
                db.productDao().insertProducts(processedProducts)
            } else if (favoritedProductIds.isNotEmpty()) {
                val localProducts = db.productDao().getDirectAllProducts()
                for (localP in localProducts) {
                    val shouldBeFav = favoritedProductIds.contains(localP.productId)
                    if (localP.isFavorite != shouldBeFav) {
                        db.productDao().updateFavoriteStatus(localP.productId, shouldBeFav)
                    }
                }
            }

            // Sync product_reviews table from Supabase
            if (com.example.data.SupabaseConfig.canAttemptSupabaseCall()) {
                val remoteReviews = supabaseService.fetchProductReviewsFromSupabase()
                if (remoteReviews.isNotEmpty()) {
                    db.productReviewDao().insertReviews(remoteReviews)
                }
            }
        } catch (e: Exception) {
            com.example.data.SupabaseConfig.logErrorOrNetworkWarning("YagaRepository", "fetching/syncing products", e)
        }
    }

    suspend fun respondToOrderReview(orderId: String, response: String) {
        try {
            db.orderDao().updateSellerResponse(orderId, response)
            supabaseService.updateOrderSellerResponseInSupabase(orderId, response)
        } catch (e: Exception) {
            com.example.data.SupabaseConfig.logErrorOrNetworkWarning("YagaRepository", "responding to review", e)
        }
    }

    suspend fun submitOrderReview(orderId: String, rating: Int, comment: String) {
        try {
            db.orderDao().updateOrderReview(orderId, rating, comment)
            val order = db.orderDao().getOrderById(orderId)
            if (order != null) {
                val user = db.userDao().getCurrentUserDirect()
                val productReview = ProductReviewEntity(
                    reviewId = "rev_ord_$orderId",
                    productId = order.productId,
                    userId = order.buyerId,
                    userName = order.buyerName.ifBlank { user?.name ?: "Verified Buyer" },
                    userAvatarUrl = user?.avatarUrl ?: "",
                    rating = rating,
                    comment = comment,
                    createdAt = System.currentTimeMillis()
                )
                db.productReviewDao().insertReview(productReview)

                val product = db.productDao().getProductById(order.productId)
                if (product != null) {
                    val reviewsFromDb = db.productReviewDao().getReviewsForProductDirect(product.productId)
                    val ordersFromDb = db.orderDao().getAllOrdersDirect().filter { it.productId == product.productId && it.rating != null }
                    val totalCount = maxOf(reviewsFromDb.size, ordersFromDb.size, product.reviewCount)
                    val ratingSum = if (reviewsFromDb.isNotEmpty()) reviewsFromDb.sumOf { it.rating } else ordersFromDb.sumOf { it.rating ?: 0 }
                    val countForAvg = if (reviewsFromDb.isNotEmpty()) reviewsFromDb.size else ordersFromDb.size
                    val newAvg = if (countForAvg > 0) (ratingSum.toDouble() / countForAvg) else rating.toDouble()
                    val roundedRating = (Math.round(newAvg * 10.0) / 10.0).toFloat().coerceIn(1.0f, 5.0f)

                    val updatedProduct = product.copy(rating = roundedRating, reviewCount = totalCount)
                    db.productDao().insertProduct(updatedProduct)
                    scope.launch {
                        supabaseService.syncProductReviewToSupabase(productReview)
                        supabaseService.syncProductToSupabase(updatedProduct)
                    }
                }
            }
            scope.launch {
                supabaseService.updateOrderReviewInSupabase(orderId, rating, comment)
            }
        } catch (e: Exception) {
            com.example.data.SupabaseConfig.logErrorOrNetworkWarning("YagaRepository", "submitting review", e)
        }
    }

    // ==================== YAGA GIFTS ("ISOKO SURPRISE GIFTS") ====================

    suspend fun fetchFriendWishlist(userId: String): List<String> = withContext(Dispatchers.IO) {
        if (userId.isBlank()) return@withContext emptyList()
        supabaseService.fetchWishlistFromSupabase(userId)
    }

    suspend fun sendGift(
        product: ProductEntity,
        quantity: Int,
        recipientId: String,
        recipientName: String,
        recipientPhone: String,
        occasionTag: String,
        wrapTheme: String,
        personalNote: String,
        isSurpriseHidden: Boolean,
        isSecretAdmirer: Boolean,
        paymentMethod: String,
        paymentProviderId: String,
        payerPhone: String,
        paymentReference: String,
        deliveryMethod: String,
        unlockTimestamp: Long? = null,
        includeHandwrittenCard: Boolean = false,
        customCardMessage: String = ""
    ): Result<GiftEntity> = withContext(Dispatchers.IO) {
        if (quantity <= 0) {
            return@withContext Result.failure(IllegalArgumentException("Gift quantity must be at least 1."))
        }
        val sender = db.userDao().getCurrentUserDirect()
            ?: return@withContext Result.failure(IllegalStateException("Please sign in to send a gift."))
        if (sender.userId.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Invalid account session."))
        }
        if (recipientId == sender.userId) {
            return@withContext Result.failure(IllegalArgumentException("Choose a friend or another user as the gift recipient."))
        }
        val liveProduct = db.productDao().getProductById(product.productId) ?: product
        if (!liveProduct.isAvailable || liveProduct.stockCount < quantity) {
            return@withContext Result.failure(IllegalStateException("Sorry, '${liveProduct.title}' does not have enough stock available."))
        }
        if (liveProduct.sellerId == sender.userId) {
            return@withContext Result.failure(IllegalArgumentException("You cannot purchase your own listing as a gift."))
        }

        val now = System.currentTimeMillis()
        val giftId = "gift_${now}_${UUID.randomUUID().toString().take(6)}"
        val orderId = "ord_gift_${now}_${UUID.randomUUID().toString().take(5)}"

        // Attempt verified edge checkout if gateway is online and digital payments are active
        var resolvedTxRef = paymentReference.trim().ifBlank { "GIFT-${now.toString().takeLast(6)}" }
        var resolvedPrice = liveProduct.price
        var resolvedCurrency = liveProduct.currency.ifBlank { "BIF" }
        var remainingStock = (liveProduct.stockCount - quantity).coerceAtLeast(0)

        if (com.example.data.SupabaseConfig.canAttemptSupabaseCall()) {
            val health = supabaseService.checkCheckoutSystemHealth()
            if (health.backendReachable && health.edgeFunctionDeployed && health.digitalPaymentsEnabled) {
                val res = supabaseService.processCheckoutPayment(
                    productId = liveProduct.productId,
                    quantity = quantity,
                    deliveryMethod = deliveryMethod,
                    deliveryAddress = "Pending recipient confirmation ($giftId)",
                    paymentMethod = paymentMethod,
                    paymentProviderId = paymentProviderId,
                    payerPhone = payerPhone,
                    paymentReference = resolvedTxRef,
                    notes = "[GIFT:$giftId] Occasion: $occasionTag",
                    clientOrderId = orderId
                )
                if (!res.verified && !res.isGatewayMissing) {
                    return@withContext Result.failure(
                        IllegalStateException(res.errorMessage ?: "Payment verification failed. Gift was not sent.")
                    )
                }
                if (res.verified) {
                    if (res.transactionRef.isNotBlank()) resolvedTxRef = res.transactionRef
                    res.serverPrice?.takeIf { it > 0.0 }?.let { resolvedPrice = it }
                    res.serverCurrency?.takeIf { it.isNotBlank() }?.let { resolvedCurrency = it }
                    res.remainingStock?.let { remainingStock = it.coerceAtLeast(0) }
                }
            }
        }

        val gift = GiftEntity(
            giftId = giftId,
            orderId = orderId,
            productId = liveProduct.productId,
            productTitle = liveProduct.title,
            productImageUrl = liveProduct.imageUrls.firstOrNull().orEmpty(),
            productPrice = resolvedPrice,
            currency = resolvedCurrency,
            quantity = quantity,
            senderId = sender.userId,
            senderName = sender.name.ifBlank { "Yaga Friend" },
            senderPhone = sender.phone,
            recipientId = recipientId,
            recipientName = recipientName.ifBlank { "Yaga Friend" },
            recipientPhone = recipientPhone,
            sellerId = liveProduct.sellerId,
            sellerName = liveProduct.sellerName,
            occasionTag = occasionTag.ifBlank { "Celebration" },
            wrapTheme = wrapTheme.ifBlank { "ROYAL_GOLD" },
            personalNote = personalNote.trim(),
            isSurpriseHidden = isSurpriseHidden,
            isSecretAdmirer = isSecretAdmirer,
            paymentMethod = paymentMethod,
            paymentReference = resolvedTxRef,
            deliveryMethod = deliveryMethod,
            deliveryAddress = "",
            status = "PENDING_RECIPIENT",
            thankYouNote = "",
            createdAt = now,
            unwrappedAt = null,
            updatedAt = now,
            unlockTimestamp = unlockTimestamp,
            includeHandwrittenCard = includeHandwrittenCard,
            customCardMessage = customCardMessage.trim(),
            variantPreference = ""
        )

        val giftNotes = buildString {
            append("[GIFT:$giftId] Occasion: $occasionTag • Wait for recipient address unlock before dispatch.")
            if (unlockTimestamp != null && unlockTimestamp > now) {
                append(" • Scheduled to unlock on: ${java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.US).format(java.util.Date(unlockTimestamp))}")
            }
            if (includeHandwrittenCard && customCardMessage.isNotBlank()) {
                append(" • Seller Handwritten Card Requested: \"$customCardMessage\"")
            }
        }

        val giftOrder = OrderEntity(
            orderId = orderId,
            productId = liveProduct.productId,
            productTitle = liveProduct.title,
            productPrice = resolvedPrice,
            buyerId = sender.userId,
            buyerName = "${sender.name.ifBlank { "Sender" }} (Gift for ${recipientName.ifBlank { "Recipient" }})",
            buyerPhone = recipientPhone.ifBlank { sender.phone },
            sellerId = liveProduct.sellerId,
            sellerName = liveProduct.sellerName,
            quantity = quantity,
            deliveryAddress = "🎁 Awaiting recipient delivery confirmation",
            paymentMethod = "🎁 Prepaid Gift • $paymentMethod (Ref: $resolvedTxRef)",
            notes = giftNotes,
            status = "PENDING",
            createdAt = now
        )

        val updatedProduct = liveProduct.copy(
            stockCount = remainingStock,
            isAvailable = remainingStock > 0
        )

        db.giftDao().insertGift(gift)
        db.orderDao().insertOrder(giftOrder)
        db.productDao().insertProduct(updatedProduct)

        // Post interactive Gift Box card directly in 1-on-1 chat with recipient
        val chatConvId = getDeterministicConversationId(sender.phone, recipientPhone, sender.userId, recipientId)
        val previewSummary = if (isSurpriseHidden) {
            "🎁 Surprise $occasionTag Gift! Tap to unwrap"
        } else {
            "🎁 Gift: ${liveProduct.title} ($occasionTag)"
        }
        val conv = ConversationEntity(
            conversationId = chatConvId,
            participantId = recipientId,
            participantName = recipientName.ifBlank { "Yaga Friend" },
            participantPhone = recipientPhone,
            lastMessage = previewSummary,
            lastMessageTime = now,
            lastMessageStatus = "SENT",
            isLastMessageOutgoing = true
        )
        db.conversationDao().insertConversation(conv)

        val senderLabel = if (isSecretAdmirer) "Secret Admirer" else sender.name.ifBlank { "A friend" }
        val giftMsgText = "🎁 $senderLabel sent a $occasionTag Gift: ${liveProduct.title} — Tap to unwrap & confirm delivery!"
        val giftMessage = MessageEntity(
            messageId = "msg_gift_${giftId}",
            conversationId = chatConvId,
            senderId = sender.userId,
            text = giftMsgText,
            mediaUrl = giftId,
            mediaType = "GIFT",
            timestamp = now,
            status = "SENT",
            isOutgoing = true
        )
        db.messageDao().insertMessage(giftMessage)

        scope.launch {
            supabaseService.syncProductToSupabase(updatedProduct)
            supabaseService.syncOrderToSupabase(giftOrder)
            supabaseService.syncGiftToSupabase(gift, forceRetry = true)
            supabaseService.sendConversationToSupabase(conv)
            supabaseService.sendMessageToSupabase(giftMessage, conv)
        }

        Result.success(gift)
    }

    suspend fun acceptAndUnwrapGift(
        giftId: String,
        deliveryMethod: String,
        deliveryAddress: String,
        recipientPhone: String,
        variantPreference: String = ""
    ): Result<GiftEntity> = withContext(Dispatchers.IO) {
        val existing = db.giftDao().getGiftById(giftId)
            ?: return@withContext Result.failure(IllegalStateException("Gift not found."))
        val cleanAddress = deliveryAddress.trim()
        if (deliveryMethod != "PICKUP" && cleanAddress.length < 3) {
            return@withContext Result.failure(IllegalArgumentException("Please enter your neighborhood, street, or delivery landmark."))
        }
        val now = System.currentTimeMillis()
        val finalAddress = if (deliveryMethod == "PICKUP") {
            "Self-Pickup arranged privately by recipient"
        } else {
            cleanAddress
        }
        val finalPhone = recipientPhone.trim().ifBlank { existing.recipientPhone }

        val updatedGift = existing.copy(
            deliveryMethod = deliveryMethod,
            deliveryAddress = finalAddress,
            recipientPhone = finalPhone,
            status = if (existing.status == "PENDING_RECIPIENT") "ACCEPTED" else existing.status,
            unwrappedAt = existing.unwrappedAt ?: now,
            updatedAt = now,
            variantPreference = variantPreference.trim().ifBlank { existing.variantPreference }
        )
        db.giftDao().insertGift(updatedGift)

        val existingOrder = db.orderDao().getOrderById(existing.orderId)
        if (existingOrder != null) {
            val variantNote = if (variantPreference.isNotBlank()) " • Recipient Variant/Choice: \"$variantPreference\"" else ""
            val updatedOrder = existingOrder.copy(
                deliveryAddress = "🎁 $finalAddress",
                buyerPhone = finalPhone.ifBlank { existingOrder.buyerPhone },
                notes = "[GIFT:${existing.giftId}] Recipient confirmed delivery!$variantNote Ready to confirm & dispatch."
            )
            db.orderDao().insertOrder(updatedOrder)
            scope.launch {
                supabaseService.syncOrderToSupabase(updatedOrder)
            }
        }

        scope.launch {
            supabaseService.syncGiftToSupabase(updatedGift, forceRetry = true)
            // Notify sender in chat without leaking recipient's exact private street address
            val me = db.userDao().getCurrentUserDirect()
            val myId = me?.userId ?: existing.recipientId
            val chatConvId = getDeterministicConversationId(
                me?.phone ?: finalPhone,
                existing.senderPhone,
                myId,
                existing.senderId
            )
            val conv = db.conversationDao().getConversationById(chatConvId)
            if (conv != null) {
                val notifyText = "🎉 ${existing.recipientName} unwrapped your ${existing.occasionTag} gift and confirmed private delivery!"
                val updatedConv = conv.copy(
                    lastMessage = notifyText,
                    lastMessageTime = now,
                    lastMessageStatus = "SENT",
                    isLastMessageOutgoing = true
                )
                val msg = MessageEntity(
                    messageId = UUID.randomUUID().toString(),
                    conversationId = chatConvId,
                    senderId = myId,
                    text = notifyText,
                    timestamp = now,
                    status = "SENT",
                    isOutgoing = true
                )
                db.conversationDao().insertConversation(updatedConv)
                db.messageDao().insertMessage(msg)
                supabaseService.sendConversationToSupabase(updatedConv)
                supabaseService.sendMessageToSupabase(msg, updatedConv)
            }
        }

        Result.success(updatedGift)
    }

    suspend fun declineGift(giftId: String, reason: String = ""): Result<GiftEntity> = withContext(Dispatchers.IO) {
        val existing = db.giftDao().getGiftById(giftId)
            ?: return@withContext Result.failure(IllegalStateException("Gift not found."))
        if (existing.status == "SHIPPED" || existing.status == "DELIVERED") {
            return@withContext Result.failure(IllegalStateException("This gift has already shipped and cannot be declined."))
        }
        val now = System.currentTimeMillis()
        val declinedGift = existing.copy(
            status = "DECLINED",
            unwrappedAt = existing.unwrappedAt ?: now,
            thankYouNote = reason.trim().ifBlank { existing.thankYouNote },
            updatedAt = now
        )
        db.giftDao().insertGift(declinedGift)

        updateOrderStatus(existing.orderId, "CANCELLED")
        scope.launch {
            supabaseService.syncGiftToSupabase(declinedGift, forceRetry = true)
        }
        Result.success(declinedGift)
    }

    suspend fun sendGiftThankYou(giftId: String, note: String): Result<GiftEntity> = withContext(Dispatchers.IO) {
        val existing = db.giftDao().getGiftById(giftId)
            ?: return@withContext Result.failure(IllegalStateException("Gift not found."))
        val cleanNote = note.trim()
        if (cleanNote.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Please write a short thank-you note."))
        }
        val now = System.currentTimeMillis()
        val updatedGift = existing.copy(
            thankYouNote = cleanNote,
            unwrappedAt = existing.unwrappedAt ?: now,
            updatedAt = now
        )
        db.giftDao().insertGift(updatedGift)

        val me = db.userDao().getCurrentUserDirect()
        val myId = me?.userId ?: existing.recipientId
        val chatConvId = getDeterministicConversationId(
            me?.phone ?: existing.recipientPhone,
            existing.senderPhone,
            myId,
            existing.senderId
        )
        val existingConv = db.conversationDao().getConversationById(chatConvId)
            ?: ConversationEntity(
                conversationId = chatConvId,
                participantId = existing.senderId,
                participantName = if (existing.isSecretAdmirer) "Secret Admirer" else existing.senderName,
                participantPhone = existing.senderPhone
            )
        val thankYouChatText = "💐 Thank you for the ${existing.occasionTag} gift (${existing.productTitle})! \"$cleanNote\""
        val updatedConv = existingConv.copy(
            lastMessage = thankYouChatText,
            lastMessageTime = now,
            lastMessageStatus = "SENT",
            isLastMessageOutgoing = true
        )
        val msg = MessageEntity(
            messageId = UUID.randomUUID().toString(),
            conversationId = chatConvId,
            senderId = myId,
            text = thankYouChatText,
            timestamp = now,
            status = "SENT",
            isOutgoing = true
        )
        db.conversationDao().insertConversation(updatedConv)
        db.messageDao().insertMessage(msg)

        scope.launch {
            supabaseService.syncGiftToSupabase(updatedGift, forceRetry = true)
            supabaseService.sendConversationToSupabase(updatedConv)
            supabaseService.sendMessageToSupabase(msg, updatedConv)
        }

        Result.success(updatedGift)
    }

    suspend fun syncGiftsAndUpdateOrders() {
        if (!com.example.data.SupabaseConfig.canAttemptSupabaseCall()) return
        try {
            val user = db.userDao().getCurrentUserDirect() ?: return
            if (!user.isOnboarded) return
            val isFirstSync = initializedGiftUsers.add(user.userId)

            val remoteGifts = supabaseService.fetchGiftsForUserFromSupabase(user.userId, user.phone)
            for (remote in remoteGifts) {
                val local = db.giftDao().getGiftById(remote.giftId)
                val merged = if (local == null) {
                    remote
                } else if (local.updatedAt > remote.updatedAt) {
                    local
                } else {
                    remote.copy(
                        deliveryAddress = remote.deliveryAddress.ifBlank { local.deliveryAddress },
                        thankYouNote = remote.thankYouNote.ifBlank { local.thankYouNote },
                        unwrappedAt = remote.unwrappedAt ?: local.unwrappedAt
                    )
                }
                db.giftDao().insertGift(merged)

                // Mirror order status progression to gift status if linked order is further along
                val linkedOrder = db.orderDao().getOrderById(merged.orderId)
                if (linkedOrder != null) {
                    val orderMappedStatus = when (linkedOrder.status) {
                        "CONFIRMED" -> "CONFIRMED"
                        "SHIPPED" -> "SHIPPED"
                        "DELIVERED" -> "DELIVERED"
                        "CANCELLED" -> "DECLINED"
                        else -> null
                    }
                    if (orderMappedStatus != null && orderMappedStatus != merged.status && merged.status != "DECLINED") {
                        val nextGift = merged.copy(status = orderMappedStatus, updatedAt = System.currentTimeMillis())
                        db.giftDao().insertGift(nextGift)
                    }
                }

                // Notify recipient when a new gift arrives
                val isRecipient = merged.recipientId == user.userId ||
                    (user.phone.isNotBlank() && phonesMatch(merged.recipientPhone, user.phone))
                if (!isFirstSync && local == null && isRecipient && merged.status == "PENDING_RECIPIENT") {
                    val fromLabel = if (merged.isSecretAdmirer) "a Secret Admirer" else merged.senderName
                    com.example.util.NotificationHelper.showGiftNotification(
                        context = com.example.YagaApplication.instance,
                        giftId = merged.giftId,
                        title = "You received a ${merged.occasionTag} Gift!",
                        text = "Gift from $fromLabel — Tap to unwrap & confirm delivery."
                    )
                }
            }

            // Re-push any local unsynced gifts if offline earlier
            val allLocal = db.giftDao().getAllGiftsDirect()
            val remoteIds = remoteGifts.map { it.giftId }.toSet()
            for (localGift in allLocal) {
                if (localGift.giftId !in remoteIds && localGift.senderId == user.userId) {
                    supabaseService.syncGiftToSupabase(localGift)
                }
            }
        } catch (e: Exception) {
            com.example.data.SupabaseConfig.logErrorOrNetworkWarning("YagaRepository", "syncing gifts", e)
        }
    }

    companion object {
        fun phonesMatch(phoneA: String, phoneB: String): Boolean {
            val digitsA = phoneA.filter { it.isDigit() }
            val digitsB = phoneB.filter { it.isDigit() }
            if (digitsA.isBlank() || digitsB.isBlank()) return false
            if (digitsA == digitsB) return true
            return digitsA.length >= 8 && digitsB.length >= 8 && digitsA.takeLast(8) == digitsB.takeLast(8)
        }

        fun isOwnOutgoingFriendRequest(
            request: FriendRequestEntity,
            currentUserId: String,
            currentUserPhoneDigits: String
        ): Boolean {
            if (request.isOutgoing) return true
            if (currentUserId.isNotBlank() && request.senderId == currentUserId) return true
            if (currentUserPhoneDigits.isNotBlank() && phonesMatch(request.senderPhone, currentUserPhoneDigits)) return true
            if (currentUserPhoneDigits.isNotBlank() && request.requestId.startsWith("req_from_")) {
                val senderFromId = request.requestId.removePrefix("req_from_").substringBefore("_to_")
                if (phonesMatch(senderFromId, currentUserPhoneDigits)) return true
            }
            return false
        }

        fun shouldNotifyForIncomingMessage(
            message: MessageEntity,
            conversation: ConversationEntity?,
            currentUser: UserEntity?,
            activeConvId: String?,
            isInitialConversationSync: Boolean,
            sessionStartedAtMs: Long
        ): Boolean {
            if (currentUser == null || !currentUser.isOnboarded) return false
            if (message.isOutgoing || message.senderId == currentUser.userId || message.senderId == "usr_self_101") return false
            if (message.mediaType == "CALL") return false
            if (conversation == null) return false
            if (activeConvId != null && activeConvId == message.conversationId) return false
            if (message.status == "READ") return false
            if (isInitialConversationSync) return false
            if (message.timestamp < sessionStartedAtMs - 120_000L) return false
            return true
        }
    }
}

data class BackupSummary(
    val timestamp: Long,
    val conversationsCount: Int,
    val messagesCount: Int,
    val dataSizeKb: Double
)

data class RestoreSummary(
    val conversationsRestored: Int,
    val messagesRestored: Int
)

data class StoryPublishResult(
    val story: StoryEntity,
    val syncedToCloud: Boolean,
    val mediaUploadFailed: Boolean = false
)

