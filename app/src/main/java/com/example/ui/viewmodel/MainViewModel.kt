package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.entity.*
import com.example.data.repository.YagaRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = YagaRepository(AppDatabase.getDatabase(application))

    val currentUser = repository.currentUser.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), null
    )
    val friendRequests = repository.friendRequests.map { list ->
        list.distinctBy { it.requestId }
    }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val conversations = repository.conversations.map { list ->
        list.distinctBy { conv ->
            if (conv.isGroup) {
                conv.conversationId
            } else {
                val normPhone = conv.participantPhone.filter { it.isDigit() }.takeLast(8)
                if (normPhone.isNotEmpty()) normPhone else conv.participantId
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

    private val _showCallLogsPage = MutableStateFlow(false)
    val showCallLogsPage: StateFlow<Boolean> = _showCallLogsPage.asStateFlow()

    private val _showCreateGroupDialog = MutableStateFlow(false)
    val showCreateGroupDialog: StateFlow<Boolean> = _showCreateGroupDialog.asStateFlow()

    fun toggleCreateGroupDialog(show: Boolean) {
        _showCreateGroupDialog.value = show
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
        viewModelScope.launch {
            repository.incomingCallSignals.collect { signal ->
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
                            _activeCall.value = null
                            callTimerJob?.cancel()
                            mediaManager.stopRecording()
                            remoteVideoFrame.value = null
                        }
                    }
                    is com.example.data.repository.CallSignal.End -> {
                        val current = _activeCall.value
                        if (current != null && current.callId == signal.callId) {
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

    fun sendVideoFrame(imageProxy: androidx.camera.core.ImageProxy) {
        val active = _activeCall.value
        if (active == null || active.durationSeconds < 0) {
            imageProxy.close()
            return
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.Default) {
            val base64Frame = mediaManager.processCameraFrame(imageProxy)
            if (base64Frame != null) {
                repository.sendCallSignal(
                    callId = active.callId,
                    eventType = "video_frame",
                    extraData = org.json.JSONObject().apply {
                        put("frame", base64Frame)
                    }
                )
            }
        }
    }

    fun toggleCallLogsPage(show: Boolean) {
        _showCallLogsPage.value = show
    }

    fun startCall(participantName: String, participantPhone: String, isVideo: Boolean) {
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
        connectRealtimeCall(currentCall)
    }

    fun endActiveCall() {
        val currentCall = _activeCall.value
        callTimerJob?.cancel()
        callTimerJob = null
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

    override fun onCleared() {
        super.onCleared()
        mediaManager.release()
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

    private val _showMyOrders = MutableStateFlow(false)
    val showMyOrders: StateFlow<Boolean> = _showMyOrders.asStateFlow()

    private val _showOrderTrackingScreen = MutableStateFlow(false)
    val showOrderTrackingScreen: StateFlow<Boolean> = _showOrderTrackingScreen.asStateFlow()

    private val _activeOrder = MutableStateFlow<OrderEntity?>(null)
    val activeOrder: StateFlow<OrderEntity?> = _activeOrder.asStateFlow()

    private val _showEditProfileDialog = MutableStateFlow(false)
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

    // Preferences
    private val _themeMode = MutableStateFlow("LIGHT") // "LIGHT", "DARK", "SYSTEM"
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()

    private val _currency = MutableStateFlow("BIF")
    val currency: StateFlow<String> = _currency.asStateFlow()

    private val _language = MutableStateFlow("English")
    val language: StateFlow<String> = _language.asStateFlow()

    private val _region = MutableStateFlow("Bujumbura")
    val region: StateFlow<String> = _region.asStateFlow()

    private val _notificationsEnabled = MutableStateFlow(true)
    val notificationsEnabled: StateFlow<Boolean> = _notificationsEnabled.asStateFlow()

    private val _chatAlerts = MutableStateFlow(true)
    val chatAlerts: StateFlow<Boolean> = _chatAlerts.asStateFlow()

    private val _marketAlerts = MutableStateFlow(true)
    val marketAlerts: StateFlow<Boolean> = _marketAlerts.asStateFlow()

    private val _mediaAutoDownload = MutableStateFlow("Wi-Fi Only")
    val mediaAutoDownload: StateFlow<String> = _mediaAutoDownload.asStateFlow()

    // Filters & Search
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow("ALL")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    init {
        com.example.util.NotificationHelper.isEnabled = _notificationsEnabled.value
        com.example.util.NotificationHelper.chatAlertsEnabled = _chatAlerts.value
        com.example.util.NotificationHelper.marketAlertsEnabled = _marketAlerts.value

        viewModelScope.launch {
            val user = repository.getCurrentUserDirect()
            if (user != null && user.isOnboarded && !user.email.isNullOrBlank() && !user.name.isNullOrBlank() && !user.phone.isNullOrBlank()) {
                _onboardingStep.value = 6
            } else if (user != null && !user.email.isNullOrBlank() && !user.isOnboarded) {
                _onboardingStep.value = 2 // Continue onboarding for authenticated user
            } else {
                _onboardingStep.value = 0 // Force Welcome & Email Authentication screen
            }

            // Immediately fetch products from Supabase
            try {
                repository.fetchProductsAndSync()
            } catch (e: Exception) {
                android.util.Log.e("MainViewModel", "Error initial product fetch: ${e.message}")
            }

            // Start a global background polling loop for friend requests and online presence status
            while (true) {
                try {
                    val currUser = repository.getCurrentUserDirect()
                    val myPhone = currUser?.phone
                    if (!myPhone.isNullOrBlank()) {
                        repository.syncFriendRequests(myPhone)
                        repository.syncUserToSupabase(currUser.copy(onlinePresence = true))
                        repository.syncPresenceOfConversations()
                        repository.syncConversationParticipantNames()
                        repository.syncAllMessages()
                        repository.fetchProductsAndSync()
                    }
                } catch (e: Exception) {
                    android.util.Log.e("MainViewModel", "Error in global background polling: ${e.message}")
                }
                kotlinx.coroutines.delay(7000)
            }
        }
    }

    // Onboarding Actions
    fun nextOnboardingStep() {
        if (_onboardingStep.value < 5) {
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
            currentUser.value?.let { user ->
                val updatedUser = user.copy(isOnboarded = true)
                repository.syncUserToSupabase(updatedUser)
                repository.saveUser(updatedUser)
            }
            _onboardingStep.value = 6
        }
    }

    fun handleEmailAuth(
        email: String,
        password: String,
        isSignUp: Boolean,
        onResult: (status: String) -> Unit
    ) {
        viewModelScope.launch {
            if (!isSignUp) {
                // Sign In mode
                val authId = repository.signInWithSupabaseAuth(email, password)
                val existingUser = repository.fetchAndSyncUserFromSupabase(email)
                if (existingUser != null || authId != null) {
                    val defaultName = email.substringBefore("@").replace(".", " ").replaceFirstChar { it.uppercase() }
                    val userToUse = if (existingUser != null) {
                        existingUser.copy(
                            name = if (!existingUser.name.isNullOrBlank() && existingUser.name != "User") existingUser.name else defaultName,
                            isOnboarded = true
                        )
                    } else {
                        UserEntity(
                            userId = authId ?: ("usr_" + System.currentTimeMillis()),
                            name = defaultName,
                            email = email,
                            isOnboarded = true
                        )
                    }

                    repository.saveUser(userToUse, isNewLogin = true)
                    _onboardingStep.value = 5 // Skip AccountType and ProfileSetup to AccountReadyScreen
                    onResult("LOGGED_IN")
                } else {
                    onResult("USER_NOT_FOUND")
                }
            } else {
                // Create Account mode
                val existingUser = repository.fetchAndSyncUserFromSupabase(email)
                if (existingUser != null) {
                    onResult("USER_ALREADY_EXISTS")
                } else {
                    val defaultName = email.substringBefore("@").replace(".", " ").replaceFirstChar { it.uppercase() }
                    // Sign up user in Supabase Auth with metadata (full name, email, phone)
                    val authId = repository.signUpWithSupabaseAuth(email, password, name = defaultName, phone = "")
                    val newUserId = if (!authId.isNullOrBlank()) authId else ("usr_" + java.util.UUID.randomUUID().toString().take(12))

                    val newUser = UserEntity(
                        userId = newUserId,
                        name = defaultName,
                        email = email,
                        phone = "",
                        isOnboarded = false
                    )

                    // Clear previous session and save new user entity locally + explicitly write metadata to Supabase 'users' table immediately
                    repository.saveUser(newUser, isNewLogin = true)

                    _onboardingStep.value = 2 // Proceed to Account Type & Profile Setup
                    onResult("PROCEED_TO_SETUP")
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
        businessName: String,
        businessCategory: String,
        businessAddress: String,
        businessHours: String,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _profileSetupError.value = "CHECKING"
            val curr = repository.getCurrentUserDirect()
            val userId = curr?.userId ?: ""

            // Check phone duplicate
            if (phone.isNotBlank()) {
                val existingPhoneUser = repository.fetchUserByPhoneFromSupabase(phone)
                if (existingPhoneUser != null && existingPhoneUser.userId != userId) {
                    _profileSetupError.value = "ERROR_PHONE_EXISTS"
                    return@launch
                }
            }

            // Check email duplicate
            val emailToCheck = curr?.email ?: ""
            if (emailToCheck.isNotBlank()) {
                val existingEmailUser = repository.fetchUserByEmailFromSupabase(emailToCheck)
                if (existingEmailUser != null && existingEmailUser.userId != userId) {
                    _profileSetupError.value = "ERROR_EMAIL_EXISTS"
                    return@launch
                }
            }

            // No duplicates!
            _profileSetupError.value = null
            
            var finalAvatarUrl = if (!avatarUrl.isNullOrBlank()) avatarUrl else (curr?.avatarUrl ?: "")
            if (imageBytes != null && imageBytes.isNotEmpty() && userId.isNotBlank()) {
                val uploadedUrl = repository.uploadUserAvatarToSupabase(userId, imageBytes)
                if (!uploadedUrl.isNullOrBlank()) {
                    finalAvatarUrl = uploadedUrl
                }
            }

            if (curr != null) {
                val updated = curr.copy(
                    name = if (name.isNotBlank()) name else curr.name,
                    phone = phone,
                    location = if (location.isNotBlank()) location else curr.location,
                    bio = if (bio.isNotBlank()) bio else curr.bio,
                    avatarUrl = finalAvatarUrl,
                    businessName = businessName,
                    businessCategory = businessCategory,
                    businessAddress = businessAddress,
                    businessHours = businessHours
                )
                repository.saveUser(updated)
            }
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
        _selectedProduct.value = null
        repository.stopRealtimeSync()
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
        viewModelScope.launch {
            repository.markConversationRead(id)
            try {
                repository.syncPresenceOfConversations()
            } catch (e: Exception) {
                // Ignore
            }
        }
    }

    fun closeConversation() {
        _activeConversationId.value = null
        repository.stopRealtimeSync()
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

    fun sendTypingStatus(conversationId: String, isTyping: Boolean) {
        repository.sendTypingStatus(conversationId, isTyping)
    }

    fun logoutAndReset() {
        viewModelScope.launch {
            repository.logoutUser()
            _onboardingStep.value = 0
            _showSettingsScreen.value = false
        }
    }

    fun deleteAccount() {
        viewModelScope.launch {
            val user = repository.getCurrentUserDirect()
            if (user != null) {
                repository.deleteAccountCompletely(user.userId)
            } else {
                repository.logoutUser()
            }
            _onboardingStep.value = 0
            _showSettingsScreen.value = false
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
            repository.sendFriendRequest(phone, name)
            _showAddFriendDialog.value = false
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
        val current = _cartItems.value.toMutableList()
        val index = current.indexOfFirst { it.first.productId == product.productId }
        if (index >= 0) {
            val existing = current[index]
            current[index] = existing.copy(second = existing.second + quantity)
        } else {
            current.add(product to quantity)
        }
        _cartItems.value = current
    }

    fun removeFromCart(productId: String) {
        _cartItems.value = _cartItems.value.filter { it.first.productId != productId }
    }

    fun clearCart() {
        _cartItems.value = emptyList()
    }

    fun toggleCreateProductDialog(show: Boolean) {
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
        }
    }

    fun refreshSellerDashboard() {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.fetchSellerOrdersAndSync(user.userId)
            repository.fetchProductsAndSync()
        }
    }

    fun refreshProducts() {
        viewModelScope.launch {
            repository.fetchProductsAndSync()
        }
    }

    fun refreshBuyerOrders() {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.fetchBuyerOrdersAndSync(user.userId)
        }
    }

    fun updateOrderStatus(orderId: String, status: String) {
        viewModelScope.launch {
            repository.updateOrderStatus(orderId, status)
            refreshSellerDashboard()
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

    fun placeOrder(
        product: ProductEntity,
        quantity: Int = 1,
        deliveryAddress: String = "Bujumbura Mairie",
        paymentMethod: String = "Pay on Delivery (COD)",
        notes: String = ""
    ) {
        viewModelScope.launch {
            repository.placeOrder(product, quantity, deliveryAddress, paymentMethod, notes)
        }
    }

    fun startProductInquiry(product: ProductEntity) {
        viewModelScope.launch {
            repository.startProductInquiry(product)
            _selectedProduct.value = null
            _currentTab.value = 0 // navigate to chat to view inquiry
            val bId = currentUser.value?.userId ?: "usr_self_101"
            _activeConversationId.value = "shop_inquiry_" + product.productId + "_" + bId
        }
    }

    fun submitOrderReview(order: OrderEntity, rating: Int, comment: String) {
        viewModelScope.launch {
            repository.submitOrderReview(order.orderId, rating, comment)
        }
    }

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

    fun postStory(caption: String) {
        viewModelScope.launch {
            repository.postStory(caption)
            _showCreateStoryDialog.value = false
        }
    }

    // Profile & Settings Actions
    fun toggleSettingsScreen(show: Boolean) {
        _showSettingsScreen.value = show
    }

    fun toggleSellerDashboard(show: Boolean) {
        _showSellerDashboard.value = show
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
    }

    fun setCurrency(newCurrency: String) {
        _currency.value = newCurrency
    }

    fun setLanguage(newLanguage: String) {
        _language.value = newLanguage
    }

    fun setRegion(newRegion: String) {
        _region.value = newRegion
    }

    fun toggleNotifications(enabled: Boolean) {
        _notificationsEnabled.value = enabled
        com.example.util.NotificationHelper.isEnabled = enabled
    }

    fun toggleChatAlerts(enabled: Boolean) {
        _chatAlerts.value = enabled
        com.example.util.NotificationHelper.chatAlertsEnabled = enabled
    }

    fun toggleMarketAlerts(enabled: Boolean) {
        _marketAlerts.value = enabled
        com.example.util.NotificationHelper.marketAlertsEnabled = enabled
    }

    fun setMediaAutoDownload(option: String) {
        _mediaAutoDownload.value = option
    }

    fun updateProfile(
        name: String,
        phone: String,
        location: String,
        bio: String,
        avatarUrl: String,
        imageBytes: ByteArray?,
        accountType: String,
        businessName: String,
        businessCategory: String,
        businessAddress: String,
        businessHours: String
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
                if (existingPhoneUser != null && existingPhoneUser.userId != userId) {
                    _profileSyncStatus.value = "ERROR_PHONE_EXISTS"
                    return@launch
                }
            }

            // Check email duplicate
            if (curr.email.isNotBlank()) {
                val existingEmailUser = repository.fetchUserByEmailFromSupabase(curr.email)
                if (existingEmailUser != null && existingEmailUser.userId != userId) {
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
                avatarUrl = finalAvatarUrl,
                accountType = accountType,
                businessName = businessName,
                businessCategory = businessCategory,
                businessAddress = businessAddress,
                businessHours = businessHours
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

    fun switchAccountType(type: String) {
        viewModelScope.launch {
            val curr = repository.getCurrentUserDirect() ?: return@launch
            repository.saveUser(curr.copy(accountType = type))
        }
    }

    fun togglePrivacySetting(setting: String) {
        viewModelScope.launch {
            val curr = repository.getCurrentUserDirect() ?: return@launch
            val updated = when (setting) {
                "ONLINE" -> curr.copy(onlinePresence = !curr.onlinePresence)
                "CONTACTS" -> curr.copy(allowContactSync = !curr.allowContactSync)
                "RECEIPTS" -> curr.copy(allowReadReceipts = !curr.allowReadReceipts)
                else -> curr
            }
            repository.saveUser(updated)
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
