package com.example.ui.viewmodel

import android.app.Application
import android.media.AudioManager
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SupabaseAuthResult
import com.example.data.local.AppDatabase
import com.example.data.local.entity.*
import com.example.data.repository.YagaRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsStore = com.example.data.local.AppSettingsStore(application)
    private val repository = YagaRepository(AppDatabase.getDatabase(application))
    private val audioManager = application.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    val currentUser = repository.currentUser.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), null
    )

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val sellerProfile: StateFlow<SellerProfileEntity?> = repository.currentUser
        .flatMapLatest { user ->
            if (user == null) flowOf(null) else repository.getSellerProfileFlow(user.userId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val friendRequests = repository.friendRequests.map { list ->
        list.distinctBy { it.requestId }
    }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val conversations = repository.conversations.map { list ->
        list.distinctBy { conv ->
            if (conv.isGroup ||
                conv.conversationId.startsWith("shop_inquiry_") ||
                conv.conversationId.startsWith("conv_order_")
            ) {
                conv.conversationId
            } else {
                val normPhone = conv.participantPhone.filter { it.isDigit() }.takeLast(8)
                if (normPhone.isNotEmpty()) "dm_$normPhone" else "dm_${conv.participantId}"
            }
        }
    }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val products = repository.products.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val orders = repository.orders.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val activeStories = repository.activeStories.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val callLogs = repository.callLogs.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val negotiations = repository.allNegotiations.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    private var isAppInForeground: Boolean = true

    fun setAppInForeground(inForeground: Boolean) {
        isAppInForeground = inForeground
        viewModelScope.launch(Dispatchers.IO) {
            val currUser = repository.getCurrentUserDirect() ?: return@launch
            if (!inForeground) {
                // Instantly age user presence so other clients immediately see offline instead of waiting for timeout
                repository.sendPresencePing(false)
                val agedServerTime = com.example.data.SupabaseConfig.currentServerTimeMillis() - 120_000L
                repository.syncUserToSupabase(currUser.copy(lastSeenTimestamp = agedServerTime), forceRetry = true)
            } else {
                com.example.data.SupabaseConfig.resetBackoff()
                if (!com.example.data.SupabaseConfig.refreshToken.isNullOrBlank() &&
                    com.example.data.SupabaseConfig.isAccessTokenExpiredOrExpiringSoon()
                ) {
                    repository.refreshSessionIfNeeded()
                }
                repository.reconnectRealtimeIfNeeded()
                if (currUser.onlinePresence) {
                    val nowServer = com.example.data.SupabaseConfig.currentServerTimeMillis()
                    repository.syncUserToSupabase(currUser.copy(lastSeenTimestamp = nowServer), forceRetry = true)
                    repository.sendPresencePing(true)
                }
                repository.syncPresenceOfConversations(forceRetry = true)
                repository.syncPendingMessages()
                repository.syncAllMessages()
            }
        }
    }

    private val _showCallLogsPage = MutableStateFlow(false)
    val showCallLogsPage: StateFlow<Boolean> = _showCallLogsPage.asStateFlow()

    private val _showCreateGroupDialog = MutableStateFlow(false)
    val showCreateGroupDialog: StateFlow<Boolean> = _showCreateGroupDialog.asStateFlow()

    fun toggleCreateGroupDialog(show: Boolean) {
        _showCreateGroupDialog.value = show
    }

    private val _showYagaAiScreen = MutableStateFlow(false)
    val showYagaAiScreen: StateFlow<Boolean> = _showYagaAiScreen.asStateFlow()

    fun toggleYagaAiScreen(show: Boolean) {
        _showYagaAiScreen.value = show
    }

    fun createGroupConversation(
        title: String,
        description: String,
        selectedFriends: List<FriendRequestEntity>,
        extraPhones: List<String>
    ) {
        viewModelScope.launch {
            val groupConv = repository.createGroupConversation(title, description, selectedFriends, extraPhones)
            _showCreateGroupDialog.value = false
            openConversation(groupConv.conversationId)
        }
    }

    fun updateGroupMembers(
        conversationId: String,
        memberIds: String,
        adminIds: String,
        count: Int
    ) {
        viewModelScope.launch {
            repository.updateGroupMembers(conversationId, memberIds, adminIds, count)
        }
    }

    fun updateGroupDetails(
        conversationId: String,
        title: String,
        description: String
    ) {
        viewModelScope.launch {
            repository.updateGroupDetails(conversationId, title, description)
        }
    }

    private val _activeCall = MutableStateFlow<CallLogEntity?>(null)
    val activeCall: StateFlow<CallLogEntity?> = _activeCall.asStateFlow()

    val remoteVideoFrame = MutableStateFlow<String?>(null)

    private val mediaManager = com.example.util.RealtimeCallMediaManager(application)
    private var callTimerJob: kotlinx.coroutines.Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            if (!com.example.data.SupabaseConfig.refreshToken.isNullOrBlank() &&
                (com.example.data.SupabaseConfig.accessToken.isNullOrBlank() ||
                    com.example.data.SupabaseConfig.isAccessTokenExpiredOrExpiringSoon())
            ) {
                repository.refreshSessionIfNeeded()
            }
        }
        repository.startGlobalRealtimeSync()
        viewModelScope.launch {
            repository.incomingCallSignals.collect { signal ->
                android.util.Log.d("MainViewModel", "Received Call Signal: $signal")
                when (signal) {
                    is com.example.data.repository.CallSignal.Invite -> {
                        if (_activeCall.value == null) {
                            val incomingCall = CallLogEntity(
                                callId = signal.callId,
                                participantId = signal.senderId,
                                participantName = signal.senderName,
                                participantPhone = signal.senderPhone,
                                timestamp = System.currentTimeMillis(),
                                durationSeconds = -1,
                                type = signal.type,
                                direction = "INCOMING"
                            )
                            _activeCall.value = incomingCall
                        } else {
                            repository.sendCallSignal(signal.callId, "call_reject")
                        }
                    }
                    is com.example.data.repository.CallSignal.Accept -> {
                        val current = _activeCall.value
                        if (current != null && current.callId == signal.callId) {
                            connectRealtimeCall(current)
                        }
                    }
                    is com.example.data.repository.CallSignal.Reject -> {
                        val current = _activeCall.value
                        if (current != null && current.callId == signal.callId) {
                            setCallAudioMode(false)
                            _activeCall.value = null
                            callTimerJob?.cancel()
                            mediaManager.stopRecording()
                            remoteVideoFrame.value = null
                        }
                    }
                    is com.example.data.repository.CallSignal.End -> {
                        val current = _activeCall.value
                        if (current != null && current.callId == signal.callId) {
                            setCallAudioMode(false)
                            _activeCall.value = null
                            callTimerJob?.cancel()
                            mediaManager.stopRecording()
                            remoteVideoFrame.value = null
                        }
                    }
                    is com.example.data.repository.CallSignal.VideoFrame -> {
                        if (_activeCall.value?.callId == signal.callId) {
                            remoteVideoFrame.value = signal.base64Frame
                        }
                    }
                    is com.example.data.repository.CallSignal.AudioFrame -> {
                        if (_activeCall.value?.callId == signal.callId) {
                            mediaManager.playAudioFrame(signal.base64Audio)
                        }
                    }
                }
            }
        }

        mediaManager.onAudioFrameRecorded = { base64Audio ->
            val active = _activeCall.value
            if (active != null && active.durationSeconds >= 0) {
                repository.sendCallSignal(
                    callId = active.callId,
                    eventType = "audio_frame",
                    extraData = org.json.JSONObject().apply {
                        put("audio", base64Audio)
                    }
                )
            }
        }
    }

    private val isProcessingVideoFrame = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile
    private var lastVideoFrameSentAtMs: Long = 0L

    fun sendVideoFrame(imageProxy: androidx.camera.core.ImageProxy) {
        val active = _activeCall.value
        if (active == null || active.durationSeconds < 0) {
            imageProxy.close()
            return
        }
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastVideoFrameSentAtMs < 66L || !isProcessingVideoFrame.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }
        lastVideoFrameSentAtMs = now
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.Default) {
            try {
                val base64Frame = mediaManager.processCameraFrame(imageProxy)
                if (base64Frame != null && _activeCall.value?.callId == active.callId) {
                    repository.sendCallSignal(
                        callId = active.callId,
                        eventType = "video_frame",
                        extraData = org.json.JSONObject().apply {
                            put("frame", base64Frame)
                        }
                    )
                }
            } finally {
                isProcessingVideoFrame.set(false)
            }
        }
    }

    fun toggleCallLogsPage(show: Boolean) {
        _showCallLogsPage.value = show
    }

    fun startCall(participantName: String, participantPhone: String, isVideo: Boolean) {
        if (!com.example.util.NetworkAndCacheHelper.isNetworkConnected(getApplication())) {
            android.widget.Toast.makeText(getApplication(), "No internet connection available. Cannot place call.", android.widget.Toast.LENGTH_SHORT).show()
            return
        }

        val callId = java.util.UUID.randomUUID().toString()
        val newCall = CallLogEntity(
            callId = callId,
            participantId = "usr_" + participantPhone.filter { it.isDigit() },
            participantName = participantName,
            participantPhone = participantPhone,
            timestamp = System.currentTimeMillis(),
            durationSeconds = -1,
            type = if (isVideo) "VIDEO" else "VOICE",
            direction = "OUTGOING"
        )
        _activeCall.value = newCall
        setCallAudioMode(true)

        repository.sendCallSignal(
            callId = callId,
            eventType = "call_invite",
            extraData = org.json.JSONObject().apply {
                put("type", newCall.type)
            }
        )

        callTimerJob?.cancel()
        callTimerJob = viewModelScope.launch {
            // Wait 45s for real connection, then auto-end call since no one answered
            delay(45000)
            if (_activeCall.value?.callId == newCall.callId && (_activeCall.value?.durationSeconds ?: -1) < 0) {
                endActiveCall()
            }
        }
    }

    private fun connectRealtimeCall(call: CallLogEntity) {
        callTimerJob?.cancel()
        _activeCall.value = call.copy(durationSeconds = 0)
        mediaManager.startRecording()

        callTimerJob = viewModelScope.launch {
            var secs = 0
            while (true) {
                delay(1000)
                secs++
                _activeCall.value = _activeCall.value?.copy(durationSeconds = secs)
            }
        }
    }

    fun triggerSimulatedIncomingCall() {
        val names = listOf("Gervais Ndayishimiye", "Clara Inamahoro", "Anicet Nkurunziza", "Bella Uwase", "Elysée Mugisha")
        val phones = listOf("+257 71 222 111", "+257 75 999 888", "+257 68 444 333", "+257 79 111 222", "+257 61 333 444")
        val idx = (names.indices).random()
        val isVideo = java.util.Random().nextBoolean()

        val incomingCall = CallLogEntity(
            callId = java.util.UUID.randomUUID().toString(),
            participantId = "usr_" + phones[idx].filter { it.isDigit() },
            participantName = names[idx],
            participantPhone = phones[idx],
            timestamp = System.currentTimeMillis(),
            durationSeconds = -1,
            type = if (isVideo) "VIDEO" else "VOICE",
            direction = "INCOMING"
        )
        _activeCall.value = incomingCall
    }

    fun acceptIncomingCall() {
        val currentCall = _activeCall.value ?: return
        repository.sendCallSignal(currentCall.callId, "call_accept")
        setCallAudioMode(true)
        connectRealtimeCall(currentCall)
    }

    fun endActiveCall() {
        val currentCall = _activeCall.value
        callTimerJob?.cancel()
        callTimerJob = null
        setCallAudioMode(false)
        if (currentCall != null) {
            repository.sendCallSignal(currentCall.callId, "call_end")
            viewModelScope.launch {
                val finalCall = if (currentCall.direction == "INCOMING" && currentCall.durationSeconds < 0) {
                    currentCall.copy(direction = "MISSED", durationSeconds = 0)
                } else {
                    currentCall.copy(durationSeconds = maxOf(0, currentCall.durationSeconds))
                }
                repository.insertCallLog(finalCall)
                repository.recordCallMessage(finalCall)
            }
        }
        _activeCall.value = null
        mediaManager.stopRecording()
        remoteVideoFrame.value = null
    }

    private fun setCallAudioMode(active: Boolean) {
        try {
            if (active) {
                audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                audioManager.isSpeakerphoneOn = true
            } else {
                audioManager.mode = AudioManager.MODE_NORMAL
                audioManager.isSpeakerphoneOn = false
            }
        } catch (e: Exception) {
            // ignore
        }
    }

    override fun onCleared() {
        super.onCleared()
        mediaManager.release()
        repository.stopRealtimeSync()
    }

    fun clearCallLogs() {
        viewModelScope.launch {
            repository.clearAllCallLogs()
        }
    }

    // Onboarding step control
    private val _onboardingStep = MutableStateFlow(0) // 0..5 onboarding, 6 main app
    val onboardingStep: StateFlow<Int> = _onboardingStep.asStateFlow()

    // Navigation & UI state
    private val tabHistory = mutableListOf<Int>()
    private val _currentTab = MutableStateFlow(0) // 0: Yaga, 1: Isoko, 2: Updates, 3: Profile
    val currentTab: StateFlow<Int> = _currentTab.asStateFlow()

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _selectedProduct = MutableStateFlow<ProductEntity?>(null)
    val selectedProduct: StateFlow<ProductEntity?> = _selectedProduct.asStateFlow()

    private val _cartItems = MutableStateFlow<List<Pair<ProductEntity, Int>>>(emptyList())
    val cartItems: StateFlow<List<Pair<ProductEntity, Int>>> = _cartItems.asStateFlow()

    private val _selectedStory = MutableStateFlow<StoryEntity?>(null)
    val selectedStory: StateFlow<StoryEntity?> = _selectedStory.asStateFlow()

    // Dialog & Form States
    private val _showCreateProductDialog = MutableStateFlow(false)
    val showCreateProductDialog: StateFlow<Boolean> = _showCreateProductDialog.asStateFlow()

    private val _editingProduct = MutableStateFlow<ProductEntity?>(null)
    val editingProduct: StateFlow<ProductEntity?> = _editingProduct.asStateFlow()

    private val _showCreateStoryDialog = MutableStateFlow(false)
    val showCreateStoryDialog: StateFlow<Boolean> = _showCreateStoryDialog.asStateFlow()

    private val _showFriendRequestsDialog = MutableStateFlow(false)
    val showFriendRequestsDialog: StateFlow<Boolean> = _showFriendRequestsDialog.asStateFlow()

    private val _showAddFriendDialog = MutableStateFlow(false)
    val showAddFriendDialog: StateFlow<Boolean> = _showAddFriendDialog.asStateFlow()

    private val _showYagaFriendsPage = MutableStateFlow(false)
    val showYagaFriendsPage: StateFlow<Boolean> = _showYagaFriendsPage.asStateFlow()

    // Settings & Edit Profile UI States
    private val _showSettingsScreen = MutableStateFlow(false)
    val showSettingsScreen: StateFlow<Boolean> = _showSettingsScreen.asStateFlow()

    private val _showSellerDashboard = MutableStateFlow(false)
    val showSellerDashboard: StateFlow<Boolean> = _showSellerDashboard.asStateFlow()

    private val _showCreateSellerProfileDialog = MutableStateFlow(false)
    val showCreateSellerProfileDialog: StateFlow<Boolean> = _showCreateSellerProfileDialog.asStateFlow()
    fun toggleCreateSellerProfileDialog(show: Boolean) { _showCreateSellerProfileDialog.value = show }

    private val _showMyOrders = MutableStateFlow(false)
    val showMyOrders: StateFlow<Boolean> = _showMyOrders.asStateFlow()

    private val _showOrderTrackingScreen = MutableStateFlow(false)
    val showOrderTrackingScreen: StateFlow<Boolean> = _showOrderTrackingScreen.asStateFlow()

    private val _activeOrder = MutableStateFlow<OrderEntity?>(null)
    val activeOrder: StateFlow<OrderEntity?> = _activeOrder.asStateFlow()

    private val _showEditProfileDialog = MutableStateFlow(false)
    private val _showInquiriesInbox = MutableStateFlow(false)
    val showInquiriesInbox: StateFlow<Boolean> = _showInquiriesInbox.asStateFlow()
    fun toggleInquiriesInbox(show: Boolean) { _showInquiriesInbox.value = show }

    val showEditProfileDialog: StateFlow<Boolean> = _showEditProfileDialog.asStateFlow()

    private val _profileSyncStatus = MutableStateFlow<String?>(null) // "SYNCING", "SUCCESS", "ERROR"
    val profileSyncStatus: StateFlow<String?> = _profileSyncStatus.asStateFlow()

    private val _profileSetupError = MutableStateFlow<String?>(null) // "CHECKING", "ERROR_PHONE_EXISTS", "ERROR_EMAIL_EXISTS"
    val profileSetupError: StateFlow<String?> = _profileSetupError.asStateFlow()

    fun resetProfileSetupError() {
        _profileSetupError.value = null
    }

    fun resetProfileSyncStatus() {
        _profileSyncStatus.value = null
    }

    // Persistent Preferences loaded synchronously from AppSettingsStore
    private val _themeMode = MutableStateFlow(settingsStore.themeMode) // "LIGHT", "DARK", "SYSTEM"
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()

    private val _currency = MutableStateFlow(settingsStore.currency)
    val currency: StateFlow<String> = _currency.asStateFlow()

    private val _language = MutableStateFlow(settingsStore.language)
    val language: StateFlow<String> = _language.asStateFlow()

    private val _region = MutableStateFlow(settingsStore.region)
    val region: StateFlow<String> = _region.asStateFlow()

    private val _notificationsEnabled = MutableStateFlow(settingsStore.notificationsEnabled)
    val notificationsEnabled: StateFlow<Boolean> = _notificationsEnabled.asStateFlow()

    private val _chatAlerts = MutableStateFlow(settingsStore.chatAlerts)
    val chatAlerts: StateFlow<Boolean> = _chatAlerts.asStateFlow()

    private val _marketAlerts = MutableStateFlow(settingsStore.marketAlerts)
    val marketAlerts: StateFlow<Boolean> = _marketAlerts.asStateFlow()

    private val _mediaAutoDownload = MutableStateFlow(settingsStore.mediaAutoDownload)
    val mediaAutoDownload: StateFlow<String> = _mediaAutoDownload.asStateFlow()

    private val _autoBackupWifiOnly = MutableStateFlow(settingsStore.autoBackupWifiOnly)
    val autoBackupWifiOnly: StateFlow<Boolean> = _autoBackupWifiOnly.asStateFlow()

    private val _appCacheSizeBytes = MutableStateFlow(
        com.example.util.NetworkAndCacheHelper.getAppCacheSizeBytes(application)
    )
    val appCacheSizeBytes: StateFlow<Long> = _appCacheSizeBytes.asStateFlow()

    // Filters & Search
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow("ALL")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    init {
        com.example.util.NotificationHelper.isEnabled = _notificationsEnabled.value
        com.example.util.NotificationHelper.chatAlertsEnabled = _chatAlerts.value
        com.example.util.NotificationHelper.marketAlertsEnabled = _marketAlerts.value

        viewModelScope.launch(Dispatchers.IO) {
            val user = repository.getCurrentUserDirect()
            if (user != null && user.isOnboarded && !user.email.isNullOrBlank() && !user.name.isNullOrBlank()) {
                _onboardingStep.value = 5
            } else if (user != null && !user.email.isNullOrBlank() && !user.isOnboarded) {
                _onboardingStep.value = 2 // Continue onboarding for authenticated user
            } else {
                _onboardingStep.value = 0 // Force Welcome & Email Authentication screen
            }

            // Immediately fetch products, seller profile, and sync last message states
            try {
                repository.fetchProductsAndSync()
                repository.syncLastMessageStateForConversations()
                if (user != null && user.isOnboarded) {
                    repository.fetchSellerProfileAndSync(user.userId)
                    repository.syncNegotiationsFromRemote()
                }
            } catch (e: Exception) {
                com.example.data.SupabaseConfig.logErrorOrNetworkWarning("MainViewModel", "initial product fetch", e)
            }

            // Loop 1: Dedicated Presence Heartbeat & Peer Presence Sync (every 10s, unblocked by heavy marketplace/chat requests)
            launch(Dispatchers.IO) {
                while (true) {
                    try {
                        val currUser = if (_onboardingStep.value >= 5) repository.getCurrentUserDirect() else null
                        if (currUser != null && currUser.isOnboarded) {
                            if (isAppInForeground && currUser.onlinePresence) {
                                val nowServer = com.example.data.SupabaseConfig.currentServerTimeMillis()
                                repository.syncUserToSupabase(currUser.copy(lastSeenTimestamp = nowServer))
                                repository.sendPresencePing(true)
                            } else if (!currUser.onlinePresence) {
                                repository.syncUserToSupabase(currUser.copy(lastSeenTimestamp = 0L))
                            }
                            repository.syncPresenceOfConversations()
                        }
                    } catch (e: Exception) {
                        com.example.data.SupabaseConfig.logErrorOrNetworkWarning("MainViewModel", "presence polling", e)
                    }
                    delay(10_000L)
                }
            }

            // Loop 2: Dedicated Chat Messages & Friend Requests Sync (every 6s)
            launch(Dispatchers.IO) {
                while (true) {
                    try {
                        val currUser = if (_onboardingStep.value >= 5) repository.getCurrentUserDirect() else null
                        if (currUser != null && currUser.isOnboarded) {
                            if (!com.example.data.SupabaseConfig.refreshToken.isNullOrBlank() &&
                                com.example.data.SupabaseConfig.isAccessTokenExpiredOrExpiringSoon()
                            ) {
                                repository.refreshSessionIfNeeded()
                            }
                            repository.syncPendingMessages()
                            repository.syncAllMessages()
                            val myPhone = currUser.phone
                            if (!myPhone.isNullOrBlank()) {
                                repository.syncFriendRequests(myPhone)
                            }
                            repository.syncConversationParticipantNames()
                        }
                    } catch (e: Exception) {
                        com.example.data.SupabaseConfig.logErrorOrNetworkWarning("MainViewModel", "chat & friend polling", e)
                    }
                    delay(6_000L)
                }
            }

            // Loop 3: Marketplace, Negotiations, Orders & 24h Cloud Backup (every 20s)
            launch(Dispatchers.IO) {
                while (true) {
                    try {
                        val currUser = if (_onboardingStep.value >= 5) repository.getCurrentUserDirect() else null
                        if (currUser != null && currUser.isOnboarded) {
                            repository.fetchProductsAndSync()
                            repository.syncNegotiationsFromRemote()
                            repository.fetchSellerOrdersAndSync(currUser.userId)
                            repository.fetchBuyerOrdersAndSync(currUser.userId)

                            // Auto-backup on Wi-Fi once every 24h when enabled
                            if (_autoBackupWifiOnly.value &&
                                !_isBackingUp.value &&
                                com.example.util.NetworkAndCacheHelper.isOnWifiOrUnmetered(getApplication()) &&
                                (System.currentTimeMillis() - currUser.lastBackupTime) > 24 * 60 * 60 * 1000L
                            ) {
                                repository.backupChatHistoryToCloud()
                            }
                        }
                    } catch (e: Exception) {
                        com.example.data.SupabaseConfig.logErrorOrNetworkWarning("MainViewModel", "marketplace & orders polling", e)
                    }
                    delay(20_000L)
                }
            }
        }
    }

    // Onboarding Actions
    fun nextOnboardingStep() {
        if (_onboardingStep.value < 4) {
            _onboardingStep.value += 1
        } else {
            completeOnboarding()
        }
    }

    fun setOnboardingStep(step: Int) {
        _onboardingStep.value = step
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            val user = repository.getCurrentUserDirect() ?: currentUser.value
            user?.let {
                val updatedUser = it.copy(isOnboarded = true)
                repository.saveUser(updatedUser)
            }
            _onboardingStep.value = 5
        }
    }

    fun handleEmailAuth(
        email: String,
        password: String,
        isSignUp: Boolean,
        onResult: (status: String) -> Unit
    ) {
        viewModelScope.launch {
            val normalizedEmail = email.trim().lowercase()
            val trimmedPassword = password.trim()
            val defaultName = normalizedEmail
                .substringBefore("@")
                .replace(".", " ")
                .replaceFirstChar { it.uppercase() }
                .ifBlank { "Yaga User" }

            if (!isSignUp) {
                when (val authResult = repository.signInWithSupabaseAuth(normalizedEmail, trimmedPassword)) {
                    is SupabaseAuthResult.Success -> {
                        val remoteProfile = repository.fetchUserByEmailFromSupabase(normalizedEmail)
                        val resolvedUserId = if (remoteProfile != null &&
                            remoteProfile.userId.isNotBlank() &&
                            !remoteProfile.userId.startsWith("usr_")
                        ) {
                            remoteProfile.userId
                        } else {
                            authResult.userId
                        }

                        val userToUse = if (remoteProfile != null) {
                            val resolvedName = if (remoteProfile.name.isNotBlank() && remoteProfile.name != "User") {
                                remoteProfile.name
                            } else {
                                defaultName
                            }
                            remoteProfile.copy(
                                userId = resolvedUserId,
                                name = resolvedName,
                                email = normalizedEmail,
                                isOnboarded = true
                            )
                        } else {
                            UserEntity(
                                userId = authResult.userId,
                                name = defaultName,
                                email = normalizedEmail,
                                phone = "",
                                isOnboarded = true
                            )
                        }

                        repository.saveUser(userToUse, isNewLogin = true)
                        repository.fetchSellerProfileAndSync(userToUse.userId)
                        _onboardingStep.value = 6
                        onResult("LOGGED_IN")
                    }

                    is SupabaseAuthResult.InvalidCredentials -> {
                        val existingUser = repository.fetchUserByEmailFromSupabase(normalizedEmail)
                        if (existingUser == null) {
                            onResult("USER_NOT_FOUND")
                        } else {
                            onResult("INVALID_CREDENTIALS")
                        }
                    }

                    is SupabaseAuthResult.EmailNotConfirmed -> {
                        onResult("EMAIL_NOT_CONFIRMED")
                    }

                    is SupabaseAuthResult.WeakPassword -> {
                        onResult("ERROR:${authResult.message}")
                    }

                    is SupabaseAuthResult.InvalidEmail -> {
                        onResult("ERROR:${authResult.message}")
                    }

                    is SupabaseAuthResult.NetworkError -> {
                        onResult("ERROR:${authResult.message}")
                    }

                    is SupabaseAuthResult.Failure -> {
                        onResult("ERROR:${authResult.message}")
                    }

                    SupabaseAuthResult.UserAlreadyExists,
                    is SupabaseAuthResult.EmailConfirmationRequired -> {
                        onResult("ERROR:Authentication failed. Please try again.")
                    }
                }
            } else {
                // Create Account mode (read-only existence check — never overwrites current Room user)
                val existingUser = repository.fetchUserByEmailFromSupabase(normalizedEmail)
                if (existingUser != null) {
                    onResult("USER_ALREADY_EXISTS")
                    return@launch
                }

                when (val authResult = repository.signUpWithSupabaseAuth(
                    email = normalizedEmail,
                    pass = trimmedPassword,
                    name = defaultName,
                    phone = ""
                )) {
                    is SupabaseAuthResult.Success -> {
                        val newUser = UserEntity(
                            userId = authResult.userId,
                            name = defaultName,
                            email = normalizedEmail,
                            phone = "",
                            isOnboarded = false
                        )
                        repository.saveUser(newUser, isNewLogin = true)
                        _onboardingStep.value = 2
                        onResult("PROCEED_TO_SETUP")
                    }

                    is SupabaseAuthResult.EmailConfirmationRequired -> {
                        val newUser = UserEntity(
                            userId = authResult.userId,
                            name = defaultName,
                            email = normalizedEmail,
                            phone = "",
                            isOnboarded = false
                        )
                        repository.saveUser(newUser, isNewLogin = true)
                        onResult("EMAIL_CONFIRMATION_REQUIRED")
                    }

                    SupabaseAuthResult.UserAlreadyExists -> {
                        onResult("USER_ALREADY_EXISTS")
                    }

                    is SupabaseAuthResult.WeakPassword -> {
                        onResult("ERROR:${authResult.message}")
                    }

                    is SupabaseAuthResult.InvalidEmail -> {
                        onResult("ERROR:${authResult.message}")
                    }

                    is SupabaseAuthResult.NetworkError -> {
                        onResult("ERROR:${authResult.message}")
                    }

                    is SupabaseAuthResult.Failure -> {
                        onResult("ERROR:${authResult.message}")
                    }

                    SupabaseAuthResult.InvalidCredentials,
                    SupabaseAuthResult.EmailNotConfirmed -> {
                        onResult("ERROR:Could not create account. Please try again.")
                    }
                }
            }
        }
    }

    fun uploadAvatarImage(bytes: ByteArray, mimeType: String = "image/jpeg", onUploaded: (String) -> Unit) {
        viewModelScope.launch {
            val user = repository.getCurrentUserDirect()
            val userId = user?.userId ?: ("usr_" + System.currentTimeMillis())
            val uploadedUrl = repository.uploadUserAvatarToSupabase(userId, bytes, mimeType)
            if (!uploadedUrl.isNullOrBlank()) {
                updateTempUserProfile(avatarUrl = uploadedUrl)
                onUploaded(uploadedUrl)
            }
        }
    }

    fun updateTempUserProfile(
        name: String? = null,
        phone: String? = null,
        email: String? = null,
        location: String? = null,
        bio: String? = null,
        avatarUrl: String? = null,
        imageBytes: ByteArray? = null,
        accountType: String? = null,
        businessName: String? = null,
        businessCategory: String? = null,
        businessAddress: String? = null,
        businessHours: String? = null
    ) {
        viewModelScope.launch {
            val curr = repository.getCurrentUserDirect() ?: return@launch
            val userId = curr.userId
            var finalAvatarUrl = if (!avatarUrl.isNullOrBlank()) avatarUrl else curr.avatarUrl

            if (imageBytes != null && imageBytes.isNotEmpty()) {
                val uploadedUrl = repository.uploadUserAvatarToSupabase(userId, imageBytes)
                if (!uploadedUrl.isNullOrBlank()) {
                    finalAvatarUrl = uploadedUrl
                }
            }

            val updated = curr.copy(
                name = if (!name.isNullOrBlank()) name else curr.name,
                phone = if (!phone.isNullOrBlank()) phone else curr.phone,
                email = if (!email.isNullOrBlank()) email else curr.email,
                location = if (!location.isNullOrBlank()) location else curr.location,
                bio = if (!bio.isNullOrBlank()) bio else curr.bio,
                avatarUrl = finalAvatarUrl,
                accountType = if (!accountType.isNullOrBlank()) accountType else curr.accountType,
                businessName = if (!businessName.isNullOrBlank()) businessName else curr.businessName,
                businessCategory = if (!businessCategory.isNullOrBlank()) businessCategory else curr.businessCategory,
                businessAddress = if (!businessAddress.isNullOrBlank()) businessAddress else curr.businessAddress,
                businessHours = if (!businessHours.isNullOrBlank()) businessHours else curr.businessHours
            )
            repository.saveUser(updated)
        }
    }

    fun validateAndSaveOnboardingProfile(
        name: String,
        phone: String,
        location: String,
        bio: String,
        avatarUrl: String,
        imageBytes: ByteArray?,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            val trimmedName = name.trim()
            val trimmedPhone = phone.trim()
            val trimmedLocation = location.trim()

            if (trimmedName.length < 2) {
                _profileSetupError.value = "ERROR_INVALID_NAME"
                return@launch
            }
            if (trimmedPhone.filter { it.isDigit() }.length < 8) {
                _profileSetupError.value = "ERROR_INVALID_PHONE"
                return@launch
            }

            val curr = repository.getCurrentUserDirect()
            if (curr == null) {
                _profileSetupError.value = "ERROR_NO_SESSION"
                return@launch
            }

            _profileSetupError.value = "CHECKING"
            val userId = curr.userId
            val emailToCheck = curr.email.trim().lowercase()

            // Check phone duplicate across other accounts
            val existingPhoneUser = repository.fetchUserByPhoneFromSupabase(trimmedPhone)
            if (existingPhoneUser != null &&
                existingPhoneUser.userId != userId &&
                !existingPhoneUser.email.equals(emailToCheck, ignoreCase = true)
            ) {
                _profileSetupError.value = "ERROR_PHONE_EXISTS"
                return@launch
            }

            // Check email duplicate across other userIds (never block own email)
            if (emailToCheck.isNotBlank()) {
                val existingEmailUser = repository.fetchUserByEmailFromSupabase(emailToCheck)
                if (existingEmailUser != null &&
                    existingEmailUser.userId != userId &&
                    !existingEmailUser.email.equals(emailToCheck, ignoreCase = true)
                ) {
                    _profileSetupError.value = "ERROR_EMAIL_EXISTS"
                    return@launch
                }
            }

            var finalAvatarUrl = if (avatarUrl.isNotBlank()) avatarUrl else curr.avatarUrl
            if (imageBytes != null && imageBytes.isNotEmpty() && userId.isNotBlank()) {
                val uploadedUrl = repository.uploadUserAvatarToSupabase(userId, imageBytes)
                if (!uploadedUrl.isNullOrBlank()) {
                    finalAvatarUrl = uploadedUrl
                }
            }

            val updated = curr.copy(
                name = trimmedName,
                phone = trimmedPhone,
                email = emailToCheck.ifBlank { curr.email },
                location = trimmedLocation.ifBlank { curr.location.ifBlank { "Bujumbura, Burundi" } },
                bio = bio.trim().ifBlank { curr.bio },
                avatarUrl = finalAvatarUrl
            )
            repository.saveUser(updated)
            _profileSetupError.value = null
            onSuccess()
        }
    }

    // Tab Navigation
    fun selectTab(tabIndex: Int) {
        if (_currentTab.value != tabIndex) {
            tabHistory.add(_currentTab.value)
            _currentTab.value = tabIndex
        }
        _activeConversationId.value = null
        repository.activeConversationId = null
        _selectedProduct.value = null
        repository.stopRealtimePolling()
        if (tabIndex == 0) {
            viewModelScope.launch {
                try {
                    repository.syncPresenceOfConversations()
                } catch (e: Exception) {
                    // Ignore
                }
            }
        }
    }

    fun handleDeepLinkIntent(intent: android.content.Intent?) {
        if (intent == null) return
        val targetScreen = intent.getStringExtra(com.example.util.NotificationHelper.EXTRA_TARGET_SCREEN) ?: return
        val conversationId = intent.getStringExtra(com.example.util.NotificationHelper.EXTRA_CONVERSATION_ID)
        val productId = intent.getStringExtra(com.example.util.NotificationHelper.EXTRA_PRODUCT_ID)
        val orderId = intent.getStringExtra(com.example.util.NotificationHelper.EXTRA_ORDER_ID)

        when (targetScreen) {
            "CHAT" -> {
                selectTab(0)
                if (!conversationId.isNullOrEmpty()) {
                    openConversation(conversationId)
                }
            }
            "MARKETPLACE" -> {
                selectTab(1)
                if (!productId.isNullOrEmpty()) {
                    val prod = products.value.find { it.productId == productId }
                    if (prod != null) {
                        openProductDetail(prod)
                    } else {
                        viewModelScope.launch {
                            delay(400)
                            val retryProd = products.value.find { it.productId == productId }
                            if (retryProd != null) openProductDetail(retryProd)
                        }
                    }
                }
            }
            "ORDER" -> {
                selectTab(1)
                toggleMyOrders(true)
                if (!orderId.isNullOrEmpty()) {
                    val ord = orders.value.find { it.orderId == orderId }
                    if (ord != null) {
                        toggleOrderTracking(true, ord)
                    }
                }
            }
            "FRIENDS" -> {
                selectTab(0)
                toggleYagaFriendsPage(true)
            }
        }
    }

    fun hasTabHistory(): Boolean = tabHistory.isNotEmpty()

    fun handleBackNavigation(): Boolean {
        if (activeCall.value != null) {
            endActiveCall()
            return true
        }
        if (selectedStory.value != null) {
            closeStory()
            return true
        }
        if (showCreateSellerProfileDialog.value) {
            toggleCreateSellerProfileDialog(false)
            return true
        }
        if (showCreateProductDialog.value) {
            toggleCreateProductDialog(false)
            return true
        }
        if (showCreateStoryDialog.value) {
            toggleCreateStoryDialog(false)
            return true
        }
        if (showCreateGroupDialog.value) {
            toggleCreateGroupDialog(false)
            return true
        }
        if (showYagaAiScreen.value) {
            toggleYagaAiScreen(false)
            return true
        }
        if (showFriendRequestsDialog.value) {
            toggleFriendRequestsDialog(false)
            return true
        }
        if (showAddFriendDialog.value) {
            toggleAddFriendDialog(false)
            return true
        }
        if (showEditProfileDialog.value) {
            resetProfileSyncStatus()
            toggleEditProfileDialog(false)
            return true
        }
        if (showOrderTrackingScreen.value) {
            toggleOrderTracking(false)
            return true
        }
        if (activeConversationId.value != null) {
            closeConversation()
            return true
        }
        if (selectedProduct.value != null) {
            closeProductDetail()
            return true
        }
        if (showInquiriesInbox.value) {
            toggleInquiriesInbox(false)
            return true
        }
        if (editingProduct.value != null) {
            setEditingProduct(null)
            return true
        }
        if (showSettingsScreen.value) {
            toggleSettingsScreen(false)
            return true
        }
        if (showSellerDashboard.value) {
            toggleSellerDashboard(false)
            return true
        }
        if (showMyOrders.value) {
            toggleMyOrders(false)
            return true
        }
        if (showYagaFriendsPage.value) {
            toggleYagaFriendsPage(false)
            return true
        }
        if (showCallLogsPage.value) {
            toggleCallLogsPage(false)
            return true
        }
        if (tabHistory.isNotEmpty()) {
            val prevTab = tabHistory.removeAt(tabHistory.lastIndex)
            _currentTab.value = prevTab
            return true
        } else if (_currentTab.value != 0) {
            _currentTab.value = 0
            return true
        }
        return false
    }

    // Chat actions
    fun openConversation(id: String) {
        _activeConversationId.value = id
        repository.activeConversationId = id
        repository.startRealtimeSyncForConversation(id)
        viewModelScope.launch {
            repository.markConversationRead(id)
            try {
                repository.syncPresenceOfConversations()
            } catch (e: Exception) {
                // Ignore
            }
        }
    }

    fun markConversationRead(id: String) {
        viewModelScope.launch {
            repository.markConversationRead(id)
        }
    }

    fun openChatWithUser(user: UserEntity) {
        viewModelScope.launch {
            val convId = repository.openOrCreateDirectConversation(user)
            _showYagaFriendsPage.value = false
            _currentTab.value = 0
            openConversation(convId)
        }
    }

    fun openOrderBuyerChat(order: OrderEntity) {
        viewModelScope.launch {
            val existing = conversations.value.firstOrNull { conv ->
                conv.conversationId == "conv_order_${order.productId}_${order.buyerId}" ||
                    conv.conversationId == "shop_inquiry_${order.productId}_${order.buyerId}" ||
                    conv.conversationId.contains(order.orderId)
            }
            val targetConvId = existing?.conversationId
                ?: "conv_order_${order.productId}_${order.buyerId}".also { newId ->
                    repository.ensureConversationExists(
                        conversationId = newId,
                        participantId = order.buyerId,
                        participantName = order.buyerName.ifBlank { "Buyer" },
                        participantPhone = order.buyerPhone,
                        initialPreview = "Order: ${order.quantity}x ${order.productTitle}"
                    )
                }
            _showSellerDashboard.value = false
            _currentTab.value = 0
            openConversation(targetConvId)
        }
    }

    fun closeConversation() {
        _activeConversationId.value = null
        repository.activeConversationId = null
        repository.stopRealtimePolling()
    }

    fun refreshPresence() {
        viewModelScope.launch {
            try {
                repository.syncPresenceOfConversations()
            } catch (e: Exception) {
                // Ignore
            }
        }
    }

    fun getMessagesForConversation(conversationId: String): Flow<List<MessageEntity>> {
        return repository.getMessagesForConversation(conversationId)
    }

    fun sendMessage(conversationId: String, text: String, mediaUrl: String = "", mediaType: String = "NONE") {
        if (text.isBlank() && mediaUrl.isBlank()) return
        viewModelScope.launch {
            repository.sendMessage(conversationId, text, mediaUrl, mediaType)
        }
    }

    fun toggleMessageReaction(messageId: String, emoji: String) {
        viewModelScope.launch {
            repository.toggleMessageReaction(messageId, emoji)
        }
    }

    fun togglePinConversation(conversationId: String) {
        viewModelScope.launch {
            repository.togglePinConversation(conversationId)
        }
    }

    fun toggleUnreadConversation(conversationId: String) {
        viewModelScope.launch {
            repository.toggleUnreadConversation(conversationId)
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            repository.deleteConversation(conversationId)
        }
    }

    fun clearChat(conversationId: String) {
        viewModelScope.launch {
            repository.clearChatForConversation(conversationId)
        }
    }

    fun sendTypingStatus(conversationId: String, isTyping: Boolean) {
        repository.sendTypingStatus(conversationId, isTyping)
    }

    private val isLoggingOut = java.util.concurrent.atomic.AtomicBoolean(false)

    private fun resetAllUiAndNavigationState() {
        callTimerJob?.cancel()
        callTimerJob = null
        setCallAudioMode(false)
        _activeCall.value = null
        mediaManager.stopRecording()
        remoteVideoFrame.value = null

        _profileSetupError.value = null
        _profileSyncStatus.value = null
        _backupStatusMessage.value = null
        _isBackingUp.value = false
        _isRestoring.value = false

        _activeConversationId.value = null
        _selectedProduct.value = null
        _cartItems.value = emptyList()
        _selectedStory.value = null
        _editingProduct.value = null
        _activeOrder.value = null

        _showCreateProductDialog.value = false
        _showCreateSellerProfileDialog.value = false
        _showCreateStoryDialog.value = false
        _showCreateGroupDialog.value = false
        _showYagaAiScreen.value = false
        _showFriendRequestsDialog.value = false
        _showAddFriendDialog.value = false
        _showYagaFriendsPage.value = false
        _showCallLogsPage.value = false
        _showSettingsScreen.value = false
        _showSellerDashboard.value = false
        _showMyOrders.value = false
        _showOrderTrackingScreen.value = false
        _showEditProfileDialog.value = false
        _showInquiriesInbox.value = false

        _searchQuery.value = ""
        _selectedCategory.value = "ALL"
        _currentTab.value = 0
        tabHistory.clear()
        _onboardingStep.value = 0
    }

    fun logoutAndReset() {
        if (!isLoggingOut.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                callTimerJob?.cancel()
                callTimerJob = null
                setCallAudioMode(false)
                _activeCall.value = null
                mediaManager.stopRecording()
                remoteVideoFrame.value = null
                repository.logoutUser()
                resetAllUiAndNavigationState()
            } finally {
                isLoggingOut.set(false)
            }
        }
    }

    fun deleteAccount() {
        if (!isLoggingOut.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                callTimerJob?.cancel()
                callTimerJob = null
                setCallAudioMode(false)
                _activeCall.value = null
                mediaManager.stopRecording()
                remoteVideoFrame.value = null

                val user = repository.getCurrentUserDirect()
                if (user != null) {
                    repository.deleteAccountCompletely(user.userId)
                } else {
                    repository.logoutUser()
                }
                settingsStore.clearAll()
                _themeMode.value = settingsStore.themeMode
                _currency.value = settingsStore.currency
                _language.value = settingsStore.language
                _region.value = settingsStore.region
                _notificationsEnabled.value = settingsStore.notificationsEnabled
                _chatAlerts.value = settingsStore.chatAlerts
                _marketAlerts.value = settingsStore.marketAlerts
                _mediaAutoDownload.value = settingsStore.mediaAutoDownload
                _autoBackupWifiOnly.value = settingsStore.autoBackupWifiOnly
                com.example.util.NotificationHelper.isEnabled = _notificationsEnabled.value
                com.example.util.NotificationHelper.chatAlertsEnabled = _chatAlerts.value
                com.example.util.NotificationHelper.marketAlertsEnabled = _marketAlerts.value
                resetAllUiAndNavigationState()
            } finally {
                isLoggingOut.set(false)
            }
        }
    }

    // Friend requests & Yaga Friends Page
    fun toggleFriendRequestsDialog(show: Boolean) {
        _showFriendRequestsDialog.value = show
    }

    fun toggleAddFriendDialog(show: Boolean) {
        _showAddFriendDialog.value = show
    }

    fun toggleYagaFriendsPage(show: Boolean) {
        _showYagaFriendsPage.value = show
    }

    suspend fun searchUsers(query: String): List<UserEntity> {
        return repository.searchUsers(query)
    }

    suspend fun syncContacts(contacts: List<String>): List<UserEntity> {
        return repository.syncContacts(contacts)
    }

    fun sendFriendRequest(phone: String, name: String) {
        viewModelScope.launch {
            val sent = repository.sendFriendRequest(phone, name)
            if (sent) {
                _showAddFriendDialog.value = false
            }
        }
    }

    fun cancelSentFriendRequest(requestId: String) {
        viewModelScope.launch {
            repository.cancelSentFriendRequest(requestId)
        }
    }

    fun updateChatWallpaper(color: String, pattern: String) {
        viewModelScope.launch {
            repository.updateChatWallpaper(color, pattern)
        }
    }

    fun respondFriendRequest(requestId: String, status: String) {
        viewModelScope.launch {
            repository.respondFriendRequest(requestId, status)
        }
    }

    // Marketplace Actions
    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSelectedCategory(category: String) {
        _selectedCategory.value = category
    }

    fun toggleProductFavorite(product: ProductEntity) {
        viewModelScope.launch {
            repository.toggleProductFavorite(product.productId, !product.isFavorite)
        }
    }

    fun openProductDetail(product: ProductEntity) {
        _selectedProduct.value = product
    }

    fun closeProductDetail() {
        _selectedProduct.value = null
    }

    fun addToCart(product: ProductEntity, quantity: Int = 1) {
        if (!product.isAvailable || product.stockCount <= 0) return
        val current = _cartItems.value.toMutableList()
        val index = current.indexOfFirst { it.first.productId == product.productId }
        val maxStock = product.stockCount.coerceAtLeast(1)
        if (index >= 0) {
            val existing = current[index]
            val newQty = (existing.second + quantity).coerceAtMost(maxStock)
            current[index] = existing.copy(second = newQty)
        } else {
            current.add(product to quantity.coerceIn(1, maxStock))
        }
        _cartItems.value = current
    }

    fun updateCartQuantity(productId: String, newQuantity: Int) {
        val current = _cartItems.value.toMutableList()
        val index = current.indexOfFirst { it.first.productId == productId }
        if (index >= 0) {
            if (newQuantity <= 0) {
                current.removeAt(index)
            } else {
                val maxStock = current[index].first.stockCount.coerceAtLeast(1)
                current[index] = current[index].copy(second = newQuantity.coerceAtMost(maxStock))
            }
            _cartItems.value = current
        }
    }

    fun removeFromCart(productId: String) {
        _cartItems.value = _cartItems.value.filter { it.first.productId != productId }
    }

    fun clearCart() {
        _cartItems.value = emptyList()
    }

    fun toggleCreateProductDialog(show: Boolean) {
        if (show && !sellerProfile.value.hasActiveStore()) {
            _showCreateSellerProfileDialog.value = true
            return
        }
        _showCreateProductDialog.value = show
    }

    fun createProduct(
        title: String,
        description: String,
        price: Double,
        category: String,
        location: String,
        imageUrls: List<String>,
        condition: String,
        stockCount: Int
    ) {
        viewModelScope.launch {
            repository.createProduct(getApplication(), title, description, price, category, location, imageUrls, condition, stockCount)
            _showCreateProductDialog.value = false
            refreshSellerDashboard()
            refreshProducts()
        }
    }

    fun setEditingProduct(product: ProductEntity?) {
        _editingProduct.value = product
    }

    fun updateProduct(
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
        viewModelScope.launch {
            repository.updateProduct(
                getApplication(),
                productId,
                title,
                description,
                price,
                category,
                location,
                imageUrls,
                condition,
                stockCount,
                isAvailable
            )
            _editingProduct.value = null
            refreshSellerDashboard()
            refreshProducts()
        }
    }

    fun quickUpdateProductStock(
        product: ProductEntity,
        newStock: Int,
        isAvailable: Boolean
    ) {
        val clampedStock = newStock.coerceAtLeast(0)
        val effectiveAvailability = isAvailable && clampedStock > 0
        viewModelScope.launch {
            repository.updateProduct(
                getApplication(),
                product.productId,
                product.title,
                product.description,
                product.price,
                product.category,
                product.location,
                product.imageUrls,
                product.condition,
                clampedStock,
                effectiveAvailability
            )
            refreshSellerDashboard()
            refreshProducts()
        }
    }

    fun refreshSellerDashboard() {
        val user = currentUser.value ?: return
        com.example.data.SupabaseConfig.resetBackoff()
        viewModelScope.launch {
            repository.fetchSellerProfileAndSync(user.userId)
            repository.fetchSellerOrdersAndSync(user.userId)
            repository.fetchProductsAndSync()
        }
    }

    fun refreshProducts() {
        com.example.data.SupabaseConfig.resetBackoff()
        viewModelScope.launch {
            repository.fetchProductsAndSync()
        }
    }

    fun refreshBuyerOrders() {
        val user = currentUser.value ?: return
        com.example.data.SupabaseConfig.resetBackoff()
        viewModelScope.launch {
            repository.fetchBuyerOrdersAndSync(user.userId)
        }
    }

    fun updateOrderStatus(orderId: String, status: String) {
        viewModelScope.launch {
            repository.updateOrderStatus(orderId, status)
            refreshSellerDashboard()
            refreshBuyerOrders()
        }
    }

    fun respondToOrderReview(orderId: String, response: String) {
        viewModelScope.launch {
            repository.respondToOrderReview(orderId, response)
            currentUser.value?.userId?.let { sellerId ->
                repository.fetchSellerOrdersAndSync(sellerId)
            }
        }
    }

    suspend fun checkCheckoutReadiness(): com.example.data.PaymentGatewayHealth {
        return repository.checkCheckoutSystemHealth()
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
        notes: String = ""
    ): Result<String> {
        val result = repository.placeVerifiedOrder(
            product = product,
            quantity = quantity,
            deliveryMethod = deliveryMethod,
            deliveryAddress = deliveryAddress,
            paymentMethod = paymentMethod,
            paymentProviderId = paymentProviderId,
            payerPhone = payerPhone,
            paymentReference = paymentReference,
            notes = notes
        )
        return result.map { order ->
            "#ORD-${order.orderId.takeLast(6).uppercase()}"
        }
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
    ): Result<String> {
        val result = repository.placeVerifiedBucketOrders(
            items = items,
            deliveryMethod = deliveryMethod,
            deliveryAddress = deliveryAddress,
            paymentMethod = paymentMethod,
            paymentProviderId = paymentProviderId,
            payerPhone = payerPhone,
            paymentReference = paymentReference,
            notes = notes
        )
        return result.map { orders ->
            _cartItems.value = emptyList()
            val firstCode = orders.firstOrNull()?.orderId?.takeLast(6)?.uppercase() ?: "BUCKET"
            "#ORD-$firstCode (${orders.size})"
        }
    }

    fun placeOrder(
        product: ProductEntity,
        quantity: Int = 1,
        deliveryAddress: String = "Bujumbura Mairie",
        paymentMethod: String = "Pay on Delivery (COD)",
        notes: String = "",
        orderId: String? = null
    ) {
        viewModelScope.launch {
            repository.placeVerifiedOrder(
                product = product,
                quantity = quantity,
                deliveryAddress = deliveryAddress,
                paymentMethod = paymentMethod,
                notes = notes,
                orderId = orderId
            )
        }
    }

    fun placeBucketOrders(
        items: List<Pair<ProductEntity, Int>>,
        deliveryAddress: String = "Bujumbura Mairie",
        paymentMethod: String = "Pay on Delivery (COD)",
        notes: String = ""
    ) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val res = repository.placeVerifiedBucketOrders(
                items = items,
                deliveryAddress = deliveryAddress,
                paymentMethod = paymentMethod,
                notes = notes
            )
            if (res.isSuccess) {
                _cartItems.value = emptyList()
            }
        }
    }

    fun startProductInquiry(product: ProductEntity) {
        viewModelScope.launch {
            repository.startProductInquiry(product)
            _selectedProduct.value = null
            _currentTab.value = 0 // navigate to chat to view inquiry
            val bId = currentUser.value?.userId ?: "usr_self_101"
            val convId = "shop_inquiry_" + product.productId + "_" + bId
            openConversation(convId)
        }
    }

    fun proposeNegotiationBid(productId: String, bidPrice: Double) {
        viewModelScope.launch {
            repository.proposeNegotiationBid(productId, bidPrice)
        }
    }

    fun updateNegotiationStatus(negotiationId: String, status: String) {
        viewModelScope.launch {
            repository.updateNegotiationStatus(negotiationId, status)
        }
    }

    fun submitOrderReview(order: OrderEntity, rating: Int, comment: String) {
        viewModelScope.launch {
            repository.submitOrderReview(order.orderId, rating, comment)
        }
    }

    fun submitProductReview(product: ProductEntity, rating: Int, comment: String) {
        viewModelScope.launch {
            repository.submitProductReview(product, rating, comment)
        }
    }

    fun getProductReviews(productId: String) = repository.getProductReviews(productId)

    // Story Actions
    fun openStory(story: StoryEntity) {
        _selectedStory.value = story
        viewModelScope.launch {
            repository.viewStory(story.storyId)
        }
    }

    fun closeStory() {
        _selectedStory.value = null
    }

    fun toggleCreateStoryDialog(show: Boolean) {
        _showCreateStoryDialog.value = show
    }

    fun postStory(
        caption: String,
        mediaUri: String? = null,
        backdropTheme: String = "emerald"
    ) {
        viewModelScope.launch {
            repository.postStory(caption, mediaUri, backdropTheme, getApplication())
            _showCreateStoryDialog.value = false
        }
    }

    fun replyToStory(story: StoryEntity, reply: String) {
        if (reply.isBlank()) return
        viewModelScope.launch {
            val existingConv = conversations.value.firstOrNull {
                !it.isGroup &&
                    !it.conversationId.startsWith("shop_inquiry_") &&
                    !it.conversationId.startsWith("conv_order_") &&
                    it.participantId == story.userId
            }
            val targetConvId = existingConv?.conversationId ?: "conv_story_${story.userId}".also { newId ->
                repository.ensureConversationExists(
                    conversationId = newId,
                    participantId = story.userId,
                    participantName = story.userName.ifBlank { "Yaga User" },
                    participantPhone = "",
                    participantAvatar = story.userAvatar
                )
            }
            repository.sendMessage(targetConvId, "Replying to story: '$reply'")
        }
    }

    // Profile & Settings Actions
    fun toggleSettingsScreen(show: Boolean) {
        if (show) {
            refreshCacheSize()
        }
        _showSettingsScreen.value = show
    }

    fun toggleSellerDashboard(show: Boolean) {
        if (show && !sellerProfile.value.hasActiveStore()) {
            _showCreateSellerProfileDialog.value = true
            return
        }
        _showSellerDashboard.value = show
    }

    fun createSellerProfile(
        businessName: String,
        businessCategory: String,
        businessAddress: String,
        businessHours: String,
        businessPhone: String = "",
        businessBio: String = "",
        storeLogoBytes: ByteArray? = null,
        openListingAfter: Boolean = false
    ) {
        viewModelScope.launch {
            val curr = repository.getCurrentUserDirect() ?: return@launch
            val existing = repository.getSellerProfileDirect(curr.userId)
            val isFirstCreation = existing == null || !existing.hasActiveStore()

            var resolvedLogoUrl = existing?.storeLogoUrl ?: ""
            if (storeLogoBytes != null && storeLogoBytes.isNotEmpty()) {
                val uploadedUrl = repository.uploadStoreLogoToSupabase(curr.userId, storeLogoBytes)
                if (!uploadedUrl.isNullOrBlank()) {
                    resolvedLogoUrl = uploadedUrl
                }
            }

            val profile = SellerProfileEntity(
                sellerId = existing?.sellerId ?: "seller_${curr.userId}",
                userId = curr.userId,
                storeName = businessName.trim(),
                storeCategory = businessCategory.trim().ifBlank { "General Store" },
                storeAddress = businessAddress.trim(),
                storeHours = businessHours.trim().ifBlank { "Mon - Sat: 8:00 AM - 6:00 PM" },
                storePhone = businessPhone.trim(),
                storeBio = businessBio.trim(),
                storeLogoUrl = resolvedLogoUrl,
                verified = true,
                rating = existing?.rating ?: 5.0f,
                totalReviews = existing?.totalReviews ?: 0,
                totalSales = existing?.totalSales ?: 0,
                createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            // Save strictly in standalone seller_profiles table (local + Supabase), keeping personal UserEntity separate
            repository.saveSellerProfile(profile)
            repository.syncSellerProfileToSupabase(profile, forceRetry = true)
            _showCreateSellerProfileDialog.value = false
            refreshSellerDashboard()
            if (isFirstCreation) {
                if (openListingAfter) {
                    _showCreateProductDialog.value = true
                } else {
                    _showSellerDashboard.value = true
                }
            }
        }
    }

    fun toggleMyOrders(show: Boolean) {
        _showMyOrders.value = show
    }

    fun toggleOrderTracking(show: Boolean, order: OrderEntity? = null) {
        _activeOrder.value = order
        _showOrderTrackingScreen.value = show
    }

    fun toggleEditProfileDialog(show: Boolean) {
        _showEditProfileDialog.value = show
    }

    fun setThemeMode(mode: String) {
        _themeMode.value = mode
        settingsStore.themeMode = mode
    }

    fun setCurrency(newCurrency: String) {
        _currency.value = newCurrency
        settingsStore.currency = newCurrency
    }

    fun setLanguage(newLanguage: String) {
        _language.value = newLanguage
        settingsStore.language = newLanguage
    }

    fun setRegion(newRegion: String) {
        _region.value = newRegion
        settingsStore.region = newRegion
    }

    fun toggleNotifications(enabled: Boolean) {
        _notificationsEnabled.value = enabled
        settingsStore.notificationsEnabled = enabled
        com.example.util.NotificationHelper.isEnabled = enabled
    }

    fun toggleChatAlerts(enabled: Boolean) {
        _chatAlerts.value = enabled
        settingsStore.chatAlerts = enabled
        com.example.util.NotificationHelper.chatAlertsEnabled = enabled
    }

    fun toggleMarketAlerts(enabled: Boolean) {
        _marketAlerts.value = enabled
        settingsStore.marketAlerts = enabled
        com.example.util.NotificationHelper.marketAlertsEnabled = enabled
    }

    fun setMediaAutoDownload(option: String) {
        _mediaAutoDownload.value = option
        settingsStore.mediaAutoDownload = option
    }

    fun setAutoBackupWifiOnly(enabled: Boolean) {
        _autoBackupWifiOnly.value = enabled
        settingsStore.autoBackupWifiOnly = enabled
    }

    fun refreshCacheSize() {
        viewModelScope.launch(Dispatchers.IO) {
            _appCacheSizeBytes.value = com.example.util.NetworkAndCacheHelper.getAppCacheSizeBytes(getApplication())
        }
    }

    fun clearAppCache(onComplete: (Long) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val freed = com.example.util.NetworkAndCacheHelper.clearAppCache(getApplication())
            _appCacheSizeBytes.value = com.example.util.NetworkAndCacheHelper.getAppCacheSizeBytes(getApplication())
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                onComplete(freed)
            }
        }
    }

    fun sendPasswordResetEmail(email: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            val targetEmail = if (email.isNotBlank()) email else repository.getCurrentUserDirect()?.email.orEmpty()
            val result = repository.sendPasswordResetEmail(targetEmail)
            result.onSuccess { msg ->
                onResult(true, msg)
            }.onFailure { err ->
                onResult(false, err.message ?: "Unable to send password reset email.")
            }
        }
    }

    fun sendPasswordResetEmail(onResult: (Boolean, String) -> Unit) {
        sendPasswordResetEmail("", onResult)
    }

    fun updateProfile(
        name: String,
        phone: String,
        location: String,
        bio: String,
        avatarUrl: String,
        imageBytes: ByteArray?
    ) {
        viewModelScope.launch {
            _profileSyncStatus.value = "SYNCING"
            val curr = repository.getCurrentUserDirect() ?: run {
                _profileSyncStatus.value = "ERROR"
                return@launch
            }
            val userId = curr.userId

            // Check phone duplicate
            if (phone.isNotBlank() && phone != curr.phone) {
                val existingPhoneUser = repository.fetchUserByPhoneFromSupabase(phone)
                if (existingPhoneUser != null &&
                    existingPhoneUser.userId != userId &&
                    !existingPhoneUser.email.equals(curr.email, ignoreCase = true)
                ) {
                    _profileSyncStatus.value = "ERROR_PHONE_EXISTS"
                    return@launch
                }
            }

            // Check email duplicate
            if (curr.email.isNotBlank()) {
                val existingEmailUser = repository.fetchUserByEmailFromSupabase(curr.email)
                if (existingEmailUser != null &&
                    existingEmailUser.userId != userId &&
                    !existingEmailUser.email.equals(curr.email, ignoreCase = true)
                ) {
                    _profileSyncStatus.value = "ERROR_EMAIL_EXISTS"
                    return@launch
                }
            }

            var finalAvatarUrl = avatarUrl
            if (imageBytes != null && imageBytes.isNotEmpty()) {
                val uploadedUrl = repository.uploadUserAvatarToSupabase(userId, imageBytes)
                if (!uploadedUrl.isNullOrBlank()) {
                    finalAvatarUrl = uploadedUrl
                }
            }

            val updatedUser = curr.copy(
                name = name.ifBlank { curr.name },
                phone = phone,
                location = location,
                bio = bio,
                avatarUrl = finalAvatarUrl
            )

            val success = repository.saveUser(updatedUser)
            if (success) {
                _profileSyncStatus.value = "SUCCESS"
                kotlinx.coroutines.delay(1000)
                _showEditProfileDialog.value = false
                _profileSyncStatus.value = null
            } else {
                _profileSyncStatus.value = "ERROR"
            }
        }
    }

    fun togglePrivacySetting(setting: String) {
        viewModelScope.launch {
            val curr = repository.getCurrentUserDirect() ?: return@launch
            val updated = when (setting) {
                "ONLINE" -> {
                    val newPresence = !curr.onlinePresence
                    curr.copy(
                        onlinePresence = newPresence,
                        lastSeenTimestamp = if (newPresence) com.example.data.SupabaseConfig.currentServerTimeMillis() else 0L
                    )
                }
                "CONTACTS" -> curr.copy(allowContactSync = !curr.allowContactSync)
                "RECEIPTS" -> curr.copy(allowReadReceipts = !curr.allowReadReceipts)
                else -> curr
            }
            repository.saveUser(updated)
            repository.syncUserToSupabase(updated, forceRetry = true)
            if (setting == "ONLINE") {
                repository.sendPresencePing(updated.onlinePresence)
            }
        }
    }

    private val _isBackingUp = MutableStateFlow(false)
    val isBackingUp: StateFlow<Boolean> = _isBackingUp.asStateFlow()

    private val _isRestoring = MutableStateFlow(false)
    val isRestoring: StateFlow<Boolean> = _isRestoring.asStateFlow()

    private val _backupStatusMessage = MutableStateFlow<String?>(null)
    val backupStatusMessage: StateFlow<String?> = _backupStatusMessage.asStateFlow()

    fun triggerChatBackup(onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            _isBackingUp.value = true
            val result = repository.backupChatHistoryToCloud()
            _isBackingUp.value = false
            result.onSuccess { summary ->
                val dateStr = java.text.SimpleDateFormat("MMM dd, yyyy HH:mm", java.util.Locale.getDefault()).format(java.util.Date(summary.timestamp))
                val msg = "Cloud Backup successful! Saved ${summary.conversationsCount} chats and ${summary.messagesCount} messages (${summary.dataSizeKb} KB) on $dateStr."
                _backupStatusMessage.value = msg
                onResult(true, msg)
            }.onFailure { err ->
                val errorMsg = "Backup failed: ${err.message ?: "Unknown error"}"
                _backupStatusMessage.value = errorMsg
                onResult(false, errorMsg)
            }
        }
    }

    fun triggerChatRestore(onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            _isRestoring.value = true
            val result = repository.restoreChatHistoryFromCloud()
            _isRestoring.value = false
            result.onSuccess { summary ->
                val msg = "Restored ${summary.conversationsRestored} conversations and ${summary.messagesRestored} messages from Cloud Backup!"
                _backupStatusMessage.value = msg
                onResult(true, msg)
            }.onFailure { err ->
                val errorMsg = "Restore failed: ${err.message ?: "Unknown error"}"
                _backupStatusMessage.value = errorMsg
                onResult(false, errorMsg)
            }
        }
    }

    fun clearBackupStatusMessage() {
        _backupStatusMessage.value = null
    }
}
