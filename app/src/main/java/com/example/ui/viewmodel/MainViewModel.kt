package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SupabaseAuthResult
import com.example.data.local.AppDatabase
import com.example.data.local.entity.*
import com.example.data.repository.YagaRepository
import com.example.ui.screens.updates.ChannelComment
import com.example.ui.screens.updates.ChannelPost
import com.example.ui.screens.updates.MarketChannel
import com.example.ui.screens.updates.dating.DatingMatch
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
    val gifts = repository.gifts.stateIn(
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
    val mediaTransfers: StateFlow<Map<String, com.example.util.MediaTransferState>> = repository.mediaTransfers
    val remoteChannels: StateFlow<List<MarketChannel>> = repository.remoteChannels
    val remoteChannelPosts: StateFlow<List<ChannelPost>> = repository.remoteChannelPosts
    val remoteChannelComments: StateFlow<Map<String, List<ChannelComment>>> = repository.remoteChannelComments
    val lastUpdatesSyncTimeMs: StateFlow<Long> = repository.lastUpdatesSyncTimeMs

    private val _isUpdatesSyncing = MutableStateFlow(false)
    val isUpdatesSyncing: StateFlow<Boolean> = _isUpdatesSyncing.asStateFlow()

    private val _isPublishingStory = MutableStateFlow(false)
    val isPublishingStory: StateFlow<Boolean> = _isPublishingStory.asStateFlow()

    private val _updatesStatusMessage = MutableStateFlow<String?>(null)
    val updatesStatusMessage: StateFlow<String?> = _updatesStatusMessage.asStateFlow()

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
                if (currUser.isOnboarded) {
                    repository.syncStoriesFromSupabase(forceRetry = true)
                    repository.syncPublicChannelsAndPosts(forceRetry = true)
                    repository.syncGiftsAndUpdateOrders()
                }
            }
        }
    }

    private val _showCallLogsPage = MutableStateFlow(false)
    val showCallLogsPage: StateFlow<Boolean> = _showCallLogsPage.asStateFlow()

    private val _showCreateGroupDialog = MutableStateFlow(false)
    val showCreateGroupDialog: StateFlow<Boolean> = _showCreateGroupDialog.asStateFlow()

    private val _createGroupPreselectedPhones = MutableStateFlow<List<String>>(emptyList())
    val createGroupPreselectedPhones: StateFlow<List<String>> = _createGroupPreselectedPhones.asStateFlow()

    fun toggleCreateGroupDialog(show: Boolean, preselectedPhones: List<String> = emptyList()) {
        _createGroupPreselectedPhones.value = if (show) preselectedPhones else emptyList()
        _showCreateGroupDialog.value = show
    }

    private val _showYagaAiScreen = MutableStateFlow(false)
    val showYagaAiScreen: StateFlow<Boolean> = _showYagaAiScreen.asStateFlow()

    private val _yagaAiLaunchScope = MutableStateFlow(YagaAiSearchScope.ALL)
    val yagaAiLaunchScope: StateFlow<YagaAiSearchScope> = _yagaAiLaunchScope.asStateFlow()

    private val _yagaAiLaunchQuery = MutableStateFlow<String?>(null)
    val yagaAiLaunchQuery: StateFlow<String?> = _yagaAiLaunchQuery.asStateFlow()

    fun toggleYagaAiScreen(
        show: Boolean,
        initialScope: YagaAiSearchScope = YagaAiSearchScope.ALL,
        initialQuery: String? = null
    ) {
        if (show) {
            _yagaAiLaunchScope.value = initialScope
            _yagaAiLaunchQuery.value = initialQuery
        } else {
            _yagaAiLaunchQuery.value = null
        }
        _showYagaAiScreen.value = show
    }

    fun consumeYagaAiLaunchQuery() {
        _yagaAiLaunchQuery.value = null
    }

    private val _showMyGiftsScreen = MutableStateFlow(false)
    val showMyGiftsScreen: StateFlow<Boolean> = _showMyGiftsScreen.asStateFlow()

    private val _showGiftComposerDialog = MutableStateFlow(false)
    val showGiftComposerDialog: StateFlow<Boolean> = _showGiftComposerDialog.asStateFlow()

    private val _giftComposerProduct = MutableStateFlow<ProductEntity?>(null)
    val giftComposerProduct: StateFlow<ProductEntity?> = _giftComposerProduct.asStateFlow()

    private val _giftComposerRecipient = MutableStateFlow<GiftRecipientTarget?>(null)
    val giftComposerRecipient: StateFlow<GiftRecipientTarget?> = _giftComposerRecipient.asStateFlow()

    private val _activeGiftToUnwrap = MutableStateFlow<GiftEntity?>(null)
    val activeGiftToUnwrap: StateFlow<GiftEntity?> = _activeGiftToUnwrap.asStateFlow()

    fun createGroupConversation(
        title: String,
        description: String,
        selectedFriends: List<FriendRequestEntity>,
        extraPhones: List<String>,
        selectedMemberPhones: List<String> = emptyList(),
        avatarUri: String = ""
    ) {
        viewModelScope.launch {
            val groupConv = repository.createGroupConversation(
                title = title,
                description = description,
                selectedFriends = selectedFriends,
                extraPhones = extraPhones,
                selectedMemberPhones = selectedMemberPhones,
                avatarUri = avatarUri
            )
            _showCreateGroupDialog.value = false
            _createGroupPreselectedPhones.value = emptyList()
            _showYagaFriendsPage.value = false
            _currentTab.value = 0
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

    data class ActiveCallMeta(
        val callId: String,
        val roomName: String,
        val isGroup: Boolean = false,
        val conversationId: String = "",
        val memberPhones: List<String> = emptyList(),
        val topologyMode: com.example.util.rtc.CallTopologyMode = com.example.util.rtc.CallTopologyMode.DIRECT_P2P
    )

    private val _activeCallMeta = MutableStateFlow<ActiveCallMeta?>(null)
    val activeCallMeta: StateFlow<ActiveCallMeta?> = _activeCallMeta.asStateFlow()

    val remoteVideoFrame = MutableStateFlow<String?>(null)
    val isRemoteCameraOn = MutableStateFlow(true)
    val isRemoteMuted = MutableStateFlow(false)
    val incomingCallReaction = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 16)

    private val telemetryCollector = com.example.util.rtc.WebRtcTelemetryCollector(application)
    val callQualitySnapshot: StateFlow<com.example.util.rtc.CallQualitySnapshot> = telemetryCollector.snapshot

    private val mediaManager = com.example.util.RealtimeCallMediaManager(application)
    private val webRtcManager = com.example.util.WebRtcCallManager(application, telemetryCollector)
    private val liveKitSfuEngine = com.example.util.rtc.LiveKitSfuEngine(application, telemetryCollector)

    val localVideoTrack: StateFlow<org.webrtc.VideoTrack?> = webRtcManager.localVideoTrack
    val remoteVideoTrack: StateFlow<org.webrtc.VideoTrack?> = webRtcManager.remoteVideoTrack
    val isFrontCamera: StateFlow<Boolean> = webRtcManager.isFrontCamera
    val callIceState: StateFlow<org.webrtc.PeerConnection.IceConnectionState> = webRtcManager.iceConnectionState
    val webrtcEglContext: org.webrtc.EglBase.Context
        get() = webRtcManager.eglBaseContext

    val sfuParticipants: StateFlow<List<com.example.util.rtc.SfuParticipantTile>> = liveKitSfuEngine.participants
    val sfuActiveRoom: StateFlow<io.livekit.android.room.Room?> = liveKitSfuEngine.activeRoom
    val isScreenSharing: StateFlow<Boolean> = liveKitSfuEngine.isScreenSharing
    val rtcProvisionStatusMessage: StateFlow<String?> = liveKitSfuEngine.statusError

    private val _callProvisionWarning = MutableStateFlow<String?>(null)
    val callProvisionWarning: StateFlow<String?> = _callProvisionWarning.asStateFlow()

    private var activeProvisionedSession: com.example.util.rtc.ProvisionedRtcSession? = null
    private var callTimerJob: kotlinx.coroutines.Job? = null
    private var callNetworkMonitorJob: kotlinx.coroutines.Job? = null
    private var turnRefreshJob: kotlinx.coroutines.Job? = null
    private var callAudioFocusRequest: AudioFocusRequest? = null
    @Volatile
    private var lastLocalCameraEnabled: Boolean = true
    @Volatile
    private var lastLocalMuted: Boolean = false
    @Volatile
    private var desiredSpeakerOn: Boolean = true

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

        webRtcManager.onLocalOfferCreated = { callId, sdp ->
            if (_activeCall.value?.callId == callId) {
                repository.sendCallSignal(
                    callId = callId,
                    eventType = "webrtc_offer",
                    extraData = org.json.JSONObject().apply {
                        put("sdp", sdp)
                    }
                )
            }
        }
        webRtcManager.onLocalAnswerCreated = { callId, sdp ->
            if (_activeCall.value?.callId == callId) {
                repository.sendCallSignal(
                    callId = callId,
                    eventType = "webrtc_answer",
                    extraData = org.json.JSONObject().apply {
                        put("sdp", sdp)
                    }
                )
            }
        }
        webRtcManager.onIceCandidateGenerated = { callId, candidate ->
            if (_activeCall.value?.callId == callId) {
                repository.sendCallSignal(
                    callId = callId,
                    eventType = "webrtc_ice",
                    extraData = org.json.JSONObject().apply {
                        put("sdpMid", candidate.sdpMid ?: "")
                        put("sdpMLineIndex", candidate.sdpMLineIndex)
                        put("candidate", candidate.sdp)
                    }
                )
            }
        }
        webRtcManager.onIceRestartRequested = { callId ->
            viewModelScope.launch {
                val meta = _activeCallMeta.value ?: return@launch
                if (meta.callId == callId && activeProvisionedSession?.isExpiringSoon() == true) {
                    val refreshed = repository.provisionRtcSession(
                        callId = callId,
                        roomName = meta.roomName,
                        topologyMode = meta.topologyMode,
                        participantPhones = meta.memberPhones,
                        forceRefresh = true
                    )
                    activeProvisionedSession = refreshed
                    webRtcManager.updateProvisionedIceServers(refreshed.iceServers, refreshed.turnProvider)
                }
            }
        }

        viewModelScope.launch {
            repository.incomingCallSignals.collect { signal ->
                when (signal) {
                    is com.example.data.repository.CallSignal.Invite -> {
                        if (_activeCall.value == null) {
                            if (!com.example.util.NetworkAndCacheHelper.isNetworkConnected(getApplication())) {
                                return@collect
                            }
                            val isVideoCall = signal.type == "VIDEO"
                            isRemoteCameraOn.value = isVideoCall
                            isRemoteMuted.value = false
                            lastLocalCameraEnabled = isVideoCall
                            lastLocalMuted = false
                            desiredSpeakerOn = true
                            _callProvisionWarning.value = null

                            val topology = if (signal.isGroup) {
                                com.example.util.rtc.CallTopologyMode.LIVEKIT_SFU
                            } else {
                                com.example.util.rtc.CallTopologyMode.DIRECT_P2P
                            }
                            val roomName = signal.roomName.ifBlank { "yaga_call_${signal.callId}" }
                            _activeCallMeta.value = ActiveCallMeta(
                                callId = signal.callId,
                                roomName = roomName,
                                isGroup = signal.isGroup,
                                conversationId = signal.conversationId,
                                memberPhones = signal.memberPhones,
                                topologyMode = topology
                            )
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
                            if (topology == com.example.util.rtc.CallTopologyMode.DIRECT_P2P) {
                                webRtcManager.startLocalPreview(signal.callId, isVideo = isVideoCall)
                            }
                            preprovisionSessionAsync(
                                callId = signal.callId,
                                roomName = roomName,
                                topology = topology,
                                memberPhones = signal.memberPhones
                            )
                            startCallNetworkMonitor(signal.callId)
                        } else {
                            repository.sendCallSignal(signal.callId, "call_reject")
                        }
                    }
                    is com.example.data.repository.CallSignal.Accept -> {
                        val current = _activeCall.value
                        if (current != null && current.callId == signal.callId) {
                            com.example.service.IncomingCallRingtoneService.stopRingtone(getApplication())
                            setCallAudioMode(true, desiredSpeakerOn)
                            connectRealtimeCall(current, isInitiator = true)
                        }
                    }
                    is com.example.data.repository.CallSignal.Reject -> {
                        val current = _activeCall.value
                        val meta = _activeCallMeta.value
                        if (current != null && current.callId == signal.callId && meta?.isGroup != true) {
                            cleanupTerminatedCallState()
                        }
                    }
                    is com.example.data.repository.CallSignal.End -> {
                        val current = _activeCall.value
                        val meta = _activeCallMeta.value
                        if (current != null && current.callId == signal.callId && meta?.isGroup != true) {
                            cleanupTerminatedCallState()
                        }
                    }
                    is com.example.data.repository.CallSignal.UpgradeToSfu -> {
                        val current = _activeCall.value
                        if (current != null && current.callId == signal.callId) {
                            escalateActiveCallToSfu(roomNameOverride = signal.roomName, pendingScreenShareData = null)
                        }
                    }
                    is com.example.data.repository.CallSignal.WebRtcOffer -> {
                        val current = _activeCall.value
                        val meta = _activeCallMeta.value
                        if (current != null && current.callId == signal.callId &&
                            meta?.topologyMode != com.example.util.rtc.CallTopologyMode.LIVEKIT_SFU
                        ) {
                            webRtcManager.onRemoteOfferReceived(
                                callId = signal.callId,
                                sdp = signal.sdp,
                                isVideo = current.type == "VIDEO"
                            )
                        }
                    }
                    is com.example.data.repository.CallSignal.WebRtcAnswer -> {
                        if (_activeCall.value?.callId == signal.callId &&
                            _activeCallMeta.value?.topologyMode != com.example.util.rtc.CallTopologyMode.LIVEKIT_SFU
                        ) {
                            webRtcManager.onRemoteAnswerReceived(signal.callId, signal.sdp)
                        }
                    }
                    is com.example.data.repository.CallSignal.WebRtcIce -> {
                        if (_activeCall.value?.callId == signal.callId &&
                            _activeCallMeta.value?.topologyMode != com.example.util.rtc.CallTopologyMode.LIVEKIT_SFU
                        ) {
                            webRtcManager.onRemoteIceCandidateReceived(
                                callId = signal.callId,
                                sdpMid = signal.sdpMid,
                                sdpMLineIndex = signal.sdpMLineIndex,
                                candidateStr = signal.candidate
                            )
                        }
                    }
                    is com.example.data.repository.CallSignal.MediaState -> {
                        if (_activeCall.value?.callId == signal.callId) {
                            isRemoteCameraOn.value = signal.isCameraOn
                            isRemoteMuted.value = signal.isMuted
                        }
                    }
                    is com.example.data.repository.CallSignal.Reaction -> {
                        if (_activeCall.value?.callId == signal.callId) {
                            incomingCallReaction.tryEmit(signal.emoji)
                        }
                    }
                    is com.example.data.repository.CallSignal.VideoFrame,
                    is com.example.data.repository.CallSignal.AudioFrame -> Unit
                }
            }
        }
    }

    private fun preprovisionSessionAsync(
        callId: String,
        roomName: String,
        topology: com.example.util.rtc.CallTopologyMode,
        memberPhones: List<String>
    ) {
        viewModelScope.launch {
            val session = repository.provisionRtcSession(
                callId = callId,
                roomName = roomName,
                topologyMode = topology,
                participantPhones = memberPhones
            )
            if (_activeCall.value?.callId != callId) return@launch
            activeProvisionedSession = session
            _callProvisionWarning.value = if (session.isFallbackDegraded) session.statusMessage else null
            webRtcManager.updateProvisionedIceServers(session.iceServers, session.turnProvider)
            scheduleTurnCredentialRefresh(callId, roomName, topology, memberPhones, session)
        }
    }

    private fun scheduleTurnCredentialRefresh(
        callId: String,
        roomName: String,
        topology: com.example.util.rtc.CallTopologyMode,
        memberPhones: List<String>,
        session: com.example.util.rtc.ProvisionedRtcSession
    ) {
        turnRefreshJob?.cancel()
        val refreshDelayMs = ((session.ttlSeconds - 120).coerceAtLeast(180)) * 1000L
        turnRefreshJob = viewModelScope.launch {
            delay(refreshDelayMs)
            if (_activeCall.value?.callId == callId) {
                val refreshed = repository.provisionRtcSession(
                    callId = callId,
                    roomName = roomName,
                    topologyMode = topology,
                    participantPhones = memberPhones,
                    forceRefresh = true
                )
                if (_activeCall.value?.callId == callId) {
                    activeProvisionedSession = refreshed
                    webRtcManager.updateProvisionedIceServers(refreshed.iceServers, refreshed.turnProvider)
                }
            }
        }
    }

    fun onCallPermissionsGranted(cameraGranted: Boolean, audioGranted: Boolean) {
        if (cameraGranted) {
            webRtcManager.onCameraPermissionGranted()
        }
        if (audioGranted) {
            webRtcManager.onAudioPermissionGranted()
        }
    }

    fun onRemoteVideoViewportChanged(widthPx: Int, heightPx: Int, isPiP: Boolean, isVisible: Boolean) {
        if (_activeCallMeta.value?.topologyMode == com.example.util.rtc.CallTopologyMode.DIRECT_P2P) {
            webRtcManager.sendViewportHintToRemote(widthPx, heightPx, isPiP, isVisible)
        }
    }

    fun forceIceRestart() {
        val current = _activeCall.value ?: return
        val meta = _activeCallMeta.value ?: return
        viewModelScope.launch {
            val refreshed = repository.provisionRtcSession(
                callId = current.callId,
                roomName = meta.roomName,
                topologyMode = meta.topologyMode,
                participantPhones = meta.memberPhones,
                forceRefresh = true
            )
            activeProvisionedSession = refreshed
            _callProvisionWarning.value = if (refreshed.isFallbackDegraded) refreshed.statusMessage else null
            webRtcManager.updateProvisionedIceServers(refreshed.iceServers, refreshed.turnProvider)
            if (meta.topologyMode == com.example.util.rtc.CallTopologyMode.DIRECT_P2P) {
                webRtcManager.triggerIceRestart()
            }
        }
    }

    fun startScreenShare(mediaProjectionData: android.content.Intent) {
        val current = _activeCall.value ?: return
        val meta = _activeCallMeta.value ?: return
        if (meta.topologyMode == com.example.util.rtc.CallTopologyMode.LIVEKIT_SFU) {
            viewModelScope.launch {
                val started = liveKitSfuEngine.startScreenShare(mediaProjectionData)
                if (!started) {
                    android.widget.Toast.makeText(
                        getApplication(),
                        "Could not start screen sharing on SFU room.",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        } else {
            // Escalate active 1:1 P2P call to LiveKit SFU so camera video + MediaProjection share coexist smoothly
            escalateActiveCallToSfu(roomNameOverride = meta.roomName, pendingScreenShareData = mediaProjectionData)
        }
    }

    fun stopScreenShare() {
        viewModelScope.launch {
            liveKitSfuEngine.stopScreenShare()
        }
    }

    private fun escalateActiveCallToSfu(
        roomNameOverride: String?,
        pendingScreenShareData: android.content.Intent?
    ) {
        val current = _activeCall.value ?: return
        val meta = _activeCallMeta.value ?: return
        val targetRoom = roomNameOverride?.takeIf { it.isNotBlank() } ?: meta.roomName.ifBlank { "yaga_call_${current.callId}" }

        viewModelScope.launch {
            val provisioned = repository.provisionRtcSession(
                callId = current.callId,
                roomName = targetRoom,
                topologyMode = com.example.util.rtc.CallTopologyMode.LIVEKIT_SFU,
                participantPhones = meta.memberPhones,
                forceRefresh = true
            )
            if (_activeCall.value?.callId != current.callId) return@launch
            activeProvisionedSession = provisioned

            if (!provisioned.hasLiveKitCredentials()) {
                _callProvisionWarning.value = provisioned.statusMessage
                android.widget.Toast.makeText(
                    getApplication(),
                    provisioned.statusMessage ?: "LiveKit SFU token unavailable for screen sharing.",
                    android.widget.Toast.LENGTH_LONG
                ).show()
                return@launch
            }

            if (pendingScreenShareData != null) {
                repository.sendCallSignal(
                    callId = current.callId,
                    eventType = "call_upgrade_sfu",
                    extraData = org.json.JSONObject().apply {
                        put("roomName", targetRoom)
                    }
                )
            }

            webRtcManager.endCall()
            _activeCallMeta.value = meta.copy(roomName = targetRoom, topologyMode = com.example.util.rtc.CallTopologyMode.LIVEKIT_SFU)
            val connected = liveKitSfuEngine.connectToRoom(
                callId = current.callId,
                callerTitle = current.participantName,
                provisioned = provisioned,
                enableCamera = lastLocalCameraEnabled && current.type == "VIDEO",
                enableMic = !lastLocalMuted,
                participantCountHint = (meta.memberPhones.size + 1).coerceAtLeast(2)
            )
            if (connected && pendingScreenShareData != null) {
                liveKitSfuEngine.startScreenShare(pendingScreenShareData)
            }
        }
    }

    fun setCallMuted(muted: Boolean) {
        lastLocalMuted = muted
        if (_activeCallMeta.value?.topologyMode == com.example.util.rtc.CallTopologyMode.LIVEKIT_SFU) {
            viewModelScope.launch { liveKitSfuEngine.setMicrophoneEnabled(!muted) }
        } else {
            webRtcManager.setMuted(muted)
        }
        try {
            audioManager.isMicrophoneMute = muted
        } catch (_: Exception) {
        }
        _activeCall.value?.let { call ->
            repository.sendCallSignal(
                callId = call.callId,
                eventType = "call_media_state",
                extraData = org.json.JSONObject().apply {
                    put("isCameraOn", lastLocalCameraEnabled)
                    put("isMuted", muted)
                }
            )
        }
    }

    fun setCallSpeakerphone(speakerOn: Boolean) {
        desiredSpeakerOn = speakerOn
        if (_activeCall.value != null) {
            applySpeakerRouting(speakerOn)
        }
    }

    fun setCallCameraEnabled(enabled: Boolean) {
        lastLocalCameraEnabled = enabled
        if (_activeCallMeta.value?.topologyMode == com.example.util.rtc.CallTopologyMode.LIVEKIT_SFU) {
            viewModelScope.launch { liveKitSfuEngine.setCameraEnabled(enabled) }
        } else {
            webRtcManager.setCameraEnabled(enabled)
        }
        _activeCall.value?.let { call ->
            repository.sendCallSignal(
                callId = call.callId,
                eventType = "call_media_state",
                extraData = org.json.JSONObject().apply {
                    put("isCameraOn", enabled)
                    put("isMuted", lastLocalMuted)
                }
            )
        }
    }

    fun flipCallCamera() {
        if (_activeCallMeta.value?.topologyMode == com.example.util.rtc.CallTopologyMode.LIVEKIT_SFU) {
            liveKitSfuEngine.switchCamera()
        } else {
            webRtcManager.switchCamera()
        }
    }

    fun sendCallReaction(emoji: String) {
        _activeCall.value?.let { call ->
            repository.sendCallSignal(
                callId = call.callId,
                eventType = "call_reaction",
                extraData = org.json.JSONObject().apply {
                    put("emoji", emoji)
                }
            )
        }
    }

    fun toggleCallLogsPage(show: Boolean) {
        _showCallLogsPage.value = show
    }

    fun startCall(participantName: String, participantPhone: String, isVideo: Boolean) {
        if (!com.example.util.NetworkAndCacheHelper.isNetworkConnected(getApplication()) ||
            !com.example.data.SupabaseConfig.isNetworkAvailable()
        ) {
            android.widget.Toast.makeText(
                getApplication(),
                "No internet connection available. Cannot place call.",
                android.widget.Toast.LENGTH_SHORT
            ).show()
            return
        }

        val callId = java.util.UUID.randomUUID().toString()
        val roomName = "yaga_call_$callId"
        isRemoteCameraOn.value = isVideo
        isRemoteMuted.value = false
        lastLocalCameraEnabled = isVideo
        lastLocalMuted = false
        desiredSpeakerOn = true
        remoteVideoFrame.value = null
        _callProvisionWarning.value = null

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
        _activeCallMeta.value = ActiveCallMeta(
            callId = callId,
            roomName = roomName,
            isGroup = false,
            topologyMode = com.example.util.rtc.CallTopologyMode.DIRECT_P2P
        )
        _activeCall.value = newCall
        setCallAudioMode(true, desiredSpeakerOn)
        webRtcManager.startLocalPreview(callId, isVideo = isVideo)
        preprovisionSessionAsync(
            callId = callId,
            roomName = roomName,
            topology = com.example.util.rtc.CallTopologyMode.DIRECT_P2P,
            memberPhones = listOfNotNull(participantPhone.takeIf { it.isNotBlank() })
        )
        startCallNetworkMonitor(callId)

        viewModelScope.launch {
            val sent = repository.sendCallSignalReliable(
                callId = callId,
                eventType = "call_invite",
                extraData = org.json.JSONObject().apply {
                    put("type", newCall.type)
                    put("roomName", roomName)
                    put("isGroup", false)
                }
            )
            if (!sent && _activeCall.value?.callId == callId) {
                cancelCallWithToast("Unable to connect call. Check your internet connection.")
            }
        }

        callTimerJob?.cancel()
        callTimerJob = viewModelScope.launch {
            delay(45000)
            if (_activeCall.value?.callId == newCall.callId && (_activeCall.value?.durationSeconds ?: -1) < 0) {
                endActiveCall()
            }
        }
    }

    fun startGroupCall(
        conversationId: String,
        groupTitle: String,
        memberPhones: List<String>,
        isVideo: Boolean
    ) {
        if (!com.example.util.NetworkAndCacheHelper.isNetworkConnected(getApplication()) ||
            !com.example.data.SupabaseConfig.isNetworkAvailable()
        ) {
            android.widget.Toast.makeText(
                getApplication(),
                "No internet connection available. Cannot start group call.",
                android.widget.Toast.LENGTH_SHORT
            ).show()
            return
        }

        val callId = java.util.UUID.randomUUID().toString()
        val roomName = "yaga_group_${conversationId.filter { it.isLetterOrDigit() || it == '_' }.take(28)}_${callId.take(8)}"
        isRemoteCameraOn.value = isVideo
        isRemoteMuted.value = false
        lastLocalCameraEnabled = isVideo
        lastLocalMuted = false
        desiredSpeakerOn = true
        remoteVideoFrame.value = null
        _callProvisionWarning.value = null

        val cleanMembers = memberPhones.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(8)
        val groupCall = CallLogEntity(
            callId = callId,
            participantId = conversationId,
            participantName = groupTitle.ifBlank { "Group Call" },
            participantPhone = cleanMembers.joinToString(","),
            timestamp = System.currentTimeMillis(),
            durationSeconds = 0,
            type = if (isVideo) "VIDEO" else "VOICE",
            direction = "OUTGOING"
        )
        _activeCallMeta.value = ActiveCallMeta(
            callId = callId,
            roomName = roomName,
            isGroup = true,
            conversationId = conversationId,
            memberPhones = cleanMembers,
            topologyMode = com.example.util.rtc.CallTopologyMode.LIVEKIT_SFU
        )
        _activeCall.value = groupCall
        setCallAudioMode(true, desiredSpeakerOn)
        startCallNetworkMonitor(callId)

        viewModelScope.launch {
            repository.sendCallSignalReliable(
                callId = callId,
                eventType = "call_invite",
                extraData = org.json.JSONObject().apply {
                    put("type", groupCall.type)
                    put("roomName", roomName)
                    put("isGroup", true)
                    put("conversationId", conversationId)
                    put("memberPhones", org.json.JSONArray(cleanMembers))
                }
            )
            connectRealtimeCall(groupCall, isInitiator = true)
        }
    }

    private fun startCallNetworkMonitor(callId: String) {
        callNetworkMonitorJob?.cancel()
        callNetworkMonitorJob = viewModelScope.launch {
            var offlineConsecutiveChecks = 0
            while (_activeCall.value?.callId == callId) {
                delay(1200)
                val current = _activeCall.value ?: break
                if (current.callId != callId) break
                val connected = com.example.util.NetworkAndCacheHelper.isNetworkConnected(getApplication()) &&
                    com.example.data.SupabaseConfig.isNetworkAvailable()
                if (!connected) {
                    offlineConsecutiveChecks++
                    val maxOfflineChecks = if (current.durationSeconds < 0) 2 else 3
                    if (offlineConsecutiveChecks >= maxOfflineChecks) {
                        cancelCallWithToast("No internet connection. Call ended.")
                        break
                    }
                } else {
                    offlineConsecutiveChecks = 0
                    if (_activeCallMeta.value?.topologyMode == com.example.util.rtc.CallTopologyMode.DIRECT_P2P) {
                        webRtcManager.refreshAdaptivePolicy()
                    }
                }
            }
        }
    }

    private fun cancelCallWithToast(message: String) {
        cleanupTerminatedCallState()
        android.widget.Toast.makeText(getApplication(), message, android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun cleanupTerminatedCallState() {
        val lastDuration = _activeCall.value?.durationSeconds ?: 0
        val summary = telemetryCollector.buildSessionSummary(maxOf(0, lastDuration))
        if (summary != null) {
            viewModelScope.launch(Dispatchers.IO) {
                repository.uploadCallTelemetrySummary(summary)
            }
        }
        telemetryCollector.reset()

        com.example.service.IncomingCallRingtoneService.stopRingtone(getApplication())
        com.example.service.CallMediaForegroundService.stop(getApplication())
        callNetworkMonitorJob?.cancel()
        callNetworkMonitorJob = null
        callTimerJob?.cancel()
        callTimerJob = null
        turnRefreshJob?.cancel()
        turnRefreshJob = null
        setCallAudioMode(false)
        _activeCall.value = null
        _activeCallMeta.value = null
        activeProvisionedSession = null
        _callProvisionWarning.value = null
        mediaManager.stopRecording()
        webRtcManager.endCall()
        liveKitSfuEngine.disconnect()
        remoteVideoFrame.value = null
    }

    private fun connectRealtimeCall(call: CallLogEntity, isInitiator: Boolean) {
        callTimerJob?.cancel()
        _activeCall.value = call.copy(durationSeconds = 0)
        val meta = _activeCallMeta.value
        val isVideo = call.type == "VIDEO"

        com.example.service.CallMediaForegroundService.startForCall(
            context = getApplication(),
            callerName = call.participantName,
            isVideo = isVideo
        )

        if (meta?.topologyMode == com.example.util.rtc.CallTopologyMode.LIVEKIT_SFU) {
            viewModelScope.launch {
                val provisioned = activeProvisionedSession?.takeIf {
                    it.callId == call.callId && it.hasLiveKitCredentials() && !it.isExpiringSoon()
                } ?: repository.provisionRtcSession(
                    callId = call.callId,
                    roomName = meta.roomName,
                    topologyMode = com.example.util.rtc.CallTopologyMode.LIVEKIT_SFU,
                    participantPhones = meta.memberPhones,
                    forceRefresh = true
                )
                if (_activeCall.value?.callId != call.callId) return@launch
                activeProvisionedSession = provisioned
                val connected = liveKitSfuEngine.connectToRoom(
                    callId = call.callId,
                    callerTitle = call.participantName,
                    provisioned = provisioned,
                    enableCamera = isVideo && lastLocalCameraEnabled,
                    enableMic = !lastLocalMuted,
                    participantCountHint = (meta.memberPhones.size + 1).coerceAtLeast(3)
                )
                if (!connected) {
                    _callProvisionWarning.value = provisioned.statusMessage
                        ?: liveKitSfuEngine.statusError.value
                        ?: "SFU room could not connect; check LiveKit provisioning."
                }
            }
        } else {
            viewModelScope.launch {
                val provisioned = activeProvisionedSession?.takeIf {
                    it.callId == call.callId && !it.isExpiringSoon()
                } ?: repository.provisionRtcSession(
                    callId = call.callId,
                    roomName = meta?.roomName ?: "yaga_call_${call.callId}",
                    topologyMode = com.example.util.rtc.CallTopologyMode.DIRECT_P2P,
                    participantPhones = meta?.memberPhones ?: emptyList()
                )
                if (_activeCall.value?.callId != call.callId) return@launch
                activeProvisionedSession = provisioned
                _callProvisionWarning.value = if (provisioned.isFallbackDegraded) provisioned.statusMessage else null
                webRtcManager.startCallSession(
                    callId = call.callId,
                    isInitiator = isInitiator,
                    isVideo = isVideo,
                    servers = provisioned.iceServers,
                    turnProvider = provisioned.turnProvider
                )
            }
        }

        callTimerJob = viewModelScope.launch {
            var secs = 0
            while (true) {
                delay(1000)
                secs++
                _activeCall.value = _activeCall.value?.copy(durationSeconds = secs)
            }
        }
    }

    fun acceptIncomingCall() {
        val currentCall = _activeCall.value ?: return
        if (!com.example.util.NetworkAndCacheHelper.isNetworkConnected(getApplication()) ||
            !com.example.data.SupabaseConfig.isNetworkAvailable()
        ) {
            cancelCallWithToast("No internet connection. Cannot accept call.")
            return
        }
        com.example.service.IncomingCallRingtoneService.stopRingtone(getApplication())
        setCallAudioMode(true, desiredSpeakerOn)
        connectRealtimeCall(currentCall, isInitiator = false)
        viewModelScope.launch {
            val sent = repository.sendCallSignalReliable(currentCall.callId, "call_accept")
            if (!sent && _activeCall.value?.callId == currentCall.callId) {
                cancelCallWithToast("Connection lost. Call could not connect.")
            }
        }
    }

    fun endActiveCall() {
        val currentCall = _activeCall.value
        cleanupTerminatedCallState()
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
    }

    private fun setCallAudioMode(active: Boolean, speakerOn: Boolean = desiredSpeakerOn) {
        try {
            if (active) {
                requestVoiceAudioFocus()
                audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                audioManager.isMicrophoneMute = lastLocalMuted
                applySpeakerRouting(speakerOn)
            } else {
                audioManager.isMicrophoneMute = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    try {
                        audioManager.clearCommunicationDevice()
                    } catch (_: Exception) {
                    }
                }
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = false
                audioManager.mode = AudioManager.MODE_NORMAL
                abandonVoiceAudioFocus()
            }
        } catch (_: Exception) {
        }
    }

    private fun applySpeakerRouting(speakerOn: Boolean) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val devices = audioManager.availableCommunicationDevices
                val targetDevice = if (speakerOn) {
                    devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                } else {
                    devices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                            it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                    } ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                }
                if (targetDevice != null) {
                    audioManager.setCommunicationDevice(targetDevice)
                }
            }
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = speakerOn
        } catch (_: Exception) {
        }
    }

    private fun requestVoiceAudioFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (callAudioFocusRequest == null) {
                    val attrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                    callAudioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                        .setAudioAttributes(attrs)
                        .setAcceptsDelayedFocusGain(false)
                        .setOnAudioFocusChangeListener { }
                        .build()
                }
                callAudioFocusRequest?.let { audioManager.requestAudioFocus(it) }
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    null,
                    AudioManager.STREAM_VOICE_CALL,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                )
            }
        } catch (_: Exception) {
        }
    }

    private fun abandonVoiceAudioFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                callAudioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(null)
            }
        } catch (_: Exception) {
        }
    }

    override fun onCleared() {
        super.onCleared()
        com.example.service.CallMediaForegroundService.stop(getApplication())
        mediaManager.release()
        webRtcManager.release()
        liveKitSfuEngine.disconnect()
        repository.stopRealtimeSync()
    }

    fun deleteCallLog(log: CallLogEntity) {
        viewModelScope.launch {
            repository.deleteCallLog(log)
        }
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

    private val _dynamicColorsEnabled = MutableStateFlow(settingsStore.dynamicColorsEnabled)
    val dynamicColorsEnabled: StateFlow<Boolean> = _dynamicColorsEnabled.asStateFlow()

    private val _fontScaleMode = MutableStateFlow(settingsStore.fontScaleMode) // "COMPACT", "NORMAL", "LARGE"
    val fontScaleMode: StateFlow<String> = _fontScaleMode.asStateFlow()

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

    private val _friendAlerts = MutableStateFlow(settingsStore.friendAlerts)
    val friendAlerts: StateFlow<Boolean> = _friendAlerts.asStateFlow()

    private val _soundAndVibration = MutableStateFlow(settingsStore.soundAndVibration)
    val soundAndVibration: StateFlow<Boolean> = _soundAndVibration.asStateFlow()

    private val _hideNotificationPreviews = MutableStateFlow(settingsStore.hideNotificationPreviews)
    val hideNotificationPreviews: StateFlow<Boolean> = _hideNotificationPreviews.asStateFlow()

    private val _mediaAutoDownload = MutableStateFlow(settingsStore.mediaAutoDownload)
    val mediaAutoDownload: StateFlow<String> = _mediaAutoDownload.asStateFlow()

    private val _dataSaverMode = MutableStateFlow(settingsStore.dataSaverMode)
    val dataSaverMode: StateFlow<Boolean> = _dataSaverMode.asStateFlow()

    private val _autoBackupWifiOnly = MutableStateFlow(settingsStore.autoBackupWifiOnly)
    val autoBackupWifiOnly: StateFlow<Boolean> = _autoBackupWifiOnly.asStateFlow()

    private val _enterToSend = MutableStateFlow(settingsStore.enterToSend)
    val enterToSend: StateFlow<Boolean> = _enterToSend.asStateFlow()

    private val _typingIndicatorsEnabled = MutableStateFlow(settingsStore.typingIndicatorsEnabled)
    val typingIndicatorsEnabled: StateFlow<Boolean> = _typingIndicatorsEnabled.asStateFlow()

    private val _hapticsEnabled = MutableStateFlow(settingsStore.hapticsEnabled)
    val hapticsEnabled: StateFlow<Boolean> = _hapticsEnabled.asStateFlow()

    private val _isSyncingAll = MutableStateFlow(false)
    val isSyncingAll: StateFlow<Boolean> = _isSyncingAll.asStateFlow()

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
        com.example.util.NotificationHelper.friendAlertsEnabled = _friendAlerts.value
        com.example.util.NotificationHelper.soundAndVibrationEnabled = _soundAndVibration.value
        com.example.util.NotificationHelper.hideNotificationPreviews = _hideNotificationPreviews.value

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
                    val authUid = com.example.data.SupabaseConfig.getCurrentAuthUserId()
                    if (settingsStore.pendingSellerProfileSyncUserId == user.userId) {
                        val pendingLocal = repository.getSellerProfileDirect(user.userId)
                        if (pendingLocal != null && repository.syncSellerProfileToSupabase(pendingLocal, forceRetry = true)) {
                            settingsStore.pendingSellerProfileSyncUserId = null
                        }
                    }
                    repository.fetchSellerProfileAndSync(
                        userId = user.userId,
                        authUserId = authUid,
                        forceRetry = true
                    )
                    repository.syncNegotiationsFromRemote()
                    repository.syncStoriesFromSupabase()
                    repository.syncPublicChannelsAndPosts()
                    repository.syncGiftsAndUpdateOrders()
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
                            repository.syncGiftsAndUpdateOrders()
                            if (settingsStore.pendingSellerProfileSyncUserId == currUser.userId) {
                                val pendingProfile = repository.getSellerProfileDirect(currUser.userId)
                                if (pendingProfile != null && repository.syncSellerProfileToSupabase(pendingProfile, forceRetry = false)) {
                                    settingsStore.pendingSellerProfileSyncUserId = null
                                }
                            } else if (sellerProfile.value == null) {
                                repository.fetchSellerProfileAndSync(
                                    userId = currUser.userId,
                                    authUserId = com.example.data.SupabaseConfig.getCurrentAuthUserId(),
                                    forceRetry = false
                                )
                            }
                            repository.syncStoriesFromSupabase()
                            repository.syncPublicChannelsAndPosts()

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
                        repository.fetchSellerProfileAndSync(
                            userId = userToUse.userId,
                            authUserId = authResult.userId,
                            forceRetry = true
                        )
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
        } else if (tabIndex == 1) {
            val curr = currentUser.value
            if (curr != null && sellerProfile.value == null) {
                viewModelScope.launch {
                    repository.fetchSellerProfileAndSync(
                        userId = curr.userId,
                        authUserId = com.example.data.SupabaseConfig.getCurrentAuthUserId(),
                        forceRetry = false
                    )
                }
            }
        } else if (tabIndex == 2) {
            refreshUpdates(forceRetry = false)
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
            "GIFTS" -> {
                selectTab(3)
                toggleMyGiftsScreen(true)
            }
        }
    }

    fun hasTabHistory(): Boolean = tabHistory.isNotEmpty()

    fun handleBackNavigation(): Boolean {
        if (activeCall.value != null) {
            endActiveCall()
            return true
        }
        if (activeGiftToUnwrap.value != null) {
            openGiftUnwrap(null)
            return true
        }
        if (showGiftComposerDialog.value) {
            closeGiftComposer()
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
        if (showMyGiftsScreen.value) {
            toggleMyGiftsScreen(false)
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
            _showYagaAiScreen.value = false
            _currentTab.value = 0
            openConversation(convId)
        }
    }

    fun openDirectShopChat(
        sellerId: String,
        ownerUserId: String,
        storeName: String,
        storePhone: String,
        storeLogoUrl: String
    ) {
        viewModelScope.launch {
            val convId = repository.openDirectShopConversation(
                sellerId = sellerId,
                ownerUserId = ownerUserId,
                storeName = storeName,
                storePhone = storePhone,
                storeLogoUrl = storeLogoUrl
            )
            _showYagaAiScreen.value = false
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

    fun retryMessageSend(messageId: String) {
        viewModelScope.launch {
            repository.retryFailedMessage(messageId)
        }
    }

    fun cancelMediaUpload(messageId: String) {
        viewModelScope.launch {
            repository.cancelMediaUpload(messageId)
        }
    }

    fun downloadChatMedia(messageId: String, mediaUrl: String, mediaType: String = "", fileName: String? = null) {
        repository.startMediaDownload(messageId, mediaUrl, mediaType, fileName)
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

    fun editMessage(conversationId: String, messageId: String, newText: String) {
        viewModelScope.launch {
            repository.editMessage(conversationId, messageId, newText)
        }
    }

    fun deleteMessage(conversationId: String, messageId: String) {
        viewModelScope.launch {
            repository.deleteMessage(conversationId, messageId)
        }
    }

    fun sendTypingStatus(conversationId: String, isTyping: Boolean) {
        repository.sendTypingStatus(
            conversationId = conversationId,
            isTyping = isTyping,
            enabled = _typingIndicatorsEnabled.value
        )
    }

    private val isLoggingOut = java.util.concurrent.atomic.AtomicBoolean(false)

    private fun resetAllUiAndNavigationState() {
        callTimerJob?.cancel()
        callTimerJob = null
        setCallAudioMode(false)
        _activeCall.value = null
        mediaManager.stopRecording()
        webRtcManager.endCall()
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
        _showMyGiftsScreen.value = false
        _showGiftComposerDialog.value = false
        _giftComposerProduct.value = null
        _giftComposerRecipient.value = null
        _activeGiftToUnwrap.value = null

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
                webRtcManager.endCall()
                remoteVideoFrame.value = null
                repository.syncPendingSellerProfileBeforeLogout(settingsStore.pendingSellerProfileSyncUserId)
                settingsStore.pendingSellerProfileSyncUserId = null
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
                webRtcManager.endCall()
                remoteVideoFrame.value = null

                val user = repository.getCurrentUserDirect()
                if (user != null) {
                    repository.deleteAccountCompletely(user.userId)
                } else {
                    repository.logoutUser()
                }
                settingsStore.clearAll()
                syncStateFlowsFromSettingsStore()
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
            if (settingsStore.pendingSellerProfileSyncUserId == user.userId) {
                val pendingProfile = repository.getSellerProfileDirect(user.userId)
                if (pendingProfile != null && repository.syncSellerProfileToSupabase(pendingProfile, forceRetry = true)) {
                    settingsStore.pendingSellerProfileSyncUserId = null
                }
            }
            repository.fetchSellerProfileAndSync(
                userId = user.userId,
                authUserId = com.example.data.SupabaseConfig.getCurrentAuthUserId(),
                forceRetry = true
            )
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
            _showYagaAiScreen.value = false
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

    // Story & Updates Actions
    fun refreshUpdates(forceRetry: Boolean = true) {
        if (_isUpdatesSyncing.value) return
        viewModelScope.launch {
            _isUpdatesSyncing.value = true
            try {
                if (forceRetry) {
                    com.example.data.SupabaseConfig.resetBackoff()
                }
                val storiesOk = repository.syncStoriesFromSupabase(forceRetry = forceRetry)
                val channelsOk = repository.syncPublicChannelsAndPosts(forceRetry = forceRetry)
                if (forceRetry) {
                    _updatesStatusMessage.value = if (storiesOk || channelsOk) {
                        "Updates synced with Supabase"
                    } else {
                        "Showing cached updates (check connection)"
                    }
                }
            } catch (e: Exception) {
                com.example.data.SupabaseConfig.logErrorOrNetworkWarning("MainViewModel", "refreshing updates", e)
                if (forceRetry) {
                    _updatesStatusMessage.value = "Unable to sync updates right now"
                }
            } finally {
                _isUpdatesSyncing.value = false
            }
        }
    }

    fun clearUpdatesStatusMessage() {
        _updatesStatusMessage.value = null
    }

    fun openStory(story: StoryEntity, alreadyViewed: Boolean = false) {
        _selectedStory.value = story
        viewModelScope.launch {
            repository.viewStory(story.storyId, shouldIncrementRemote = !alreadyViewed)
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
        if (_isPublishingStory.value) return
        viewModelScope.launch {
            _isPublishingStory.value = true
            try {
                val result = repository.postStory(caption, mediaUri, backdropTheme, getApplication())
                _showCreateStoryDialog.value = false
                _updatesStatusMessage.value = when {
                    result.mediaUploadFailed && !result.syncedToCloud ->
                        "Status saved locally; image & cloud sync will retry"
                    result.mediaUploadFailed ->
                        "Status synced, but photo upload failed"
                    result.syncedToCloud ->
                        "Status published to Supabase"
                    else ->
                        "Status saved locally (sync pending)"
                }
            } finally {
                _isPublishingStory.value = false
            }
        }
    }

    fun deleteStory(story: StoryEntity) {
        viewModelScope.launch {
            if (_selectedStory.value?.storyId == story.storyId) {
                _selectedStory.value = null
            }
            val deletedRemotely = repository.deleteStory(story.storyId)
            _updatesStatusMessage.value = if (deletedRemotely) {
                "Status deleted from Supabase"
            } else {
                "Status removed locally"
            }
        }
    }

    fun createPublicChannel(channel: MarketChannel) {
        viewModelScope.launch {
            val ok = repository.publishPublicChannel(channel)
            _updatesStatusMessage.value = if (ok) {
                "Channel '${channel.name}' published to Supabase"
            } else {
                "Channel saved locally"
            }
        }
    }

    fun publishChannelPost(post: ChannelPost) {
        viewModelScope.launch {
            val (_, ok) = repository.publishChannelPost(post, getApplication())
            _updatesStatusMessage.value = if (ok) {
                "Post published to Supabase"
            } else {
                "Post saved locally"
            }
        }
    }

    fun submitChannelComment(postId: String, comment: ChannelComment) {
        viewModelScope.launch {
            repository.publishChannelComment(postId, comment)
        }
    }

    fun syncChannelFollow(channelId: String, nextFollowersCount: Int) {
        viewModelScope.launch {
            repository.syncChannelFollowCount(channelId, nextFollowersCount)
        }
    }

    fun syncChannelPostEngagement(postId: String, likesCount: Int? = null, sharesCount: Int? = null) {
        viewModelScope.launch {
            repository.syncChannelPostEngagement(postId, likesCount, sharesCount)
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

    fun openDatingMatchChat(match: DatingMatch, initialMessage: String? = null) {
        viewModelScope.launch {
            val otherProfile = match.profile
            val targetConvId = match.conversationId.ifBlank { "conv_date_${match.otherUserId}" }
            val existingConv = conversations.value.firstOrNull {
                it.conversationId == targetConvId ||
                    (!it.isGroup &&
                        !it.conversationId.startsWith("shop_inquiry_") &&
                        !it.conversationId.startsWith("conv_order_") &&
                        it.participantId == match.otherUserId)
            }
            val resolvedConvId = existingConv?.conversationId ?: targetConvId.also { newId ->
                repository.ensureConversationExists(
                    conversationId = newId,
                    participantId = match.otherUserId,
                    participantName = otherProfile?.displayName?.ifBlank { "Date Me Match" } ?: "Date Me Match",
                    participantPhone = "",
                    participantAvatar = otherProfile?.photoUrls?.firstOrNull().orEmpty()
                )
            }
            if (!initialMessage.isNullOrBlank()) {
                repository.sendMessage(resolvedConvId, initialMessage.trim())
            }
            openConversation(resolvedConvId)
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
        openListingAfter: Boolean = false,
        onComplete: (syncedToCloud: Boolean, errorMessage: String?) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val curr = repository.getCurrentUserDirect()
            if (curr == null) {
                onComplete(false, "Please sign in before creating a Seller Hub profile.")
                return@launch
            }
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
            settingsStore.pendingSellerProfileSyncUserId = curr.userId

            val synced = repository.syncSellerProfileToSupabase(profile, forceRetry = true)
            if (synced) {
                settingsStore.pendingSellerProfileSyncUserId = null
            }

            refreshSellerDashboard()
            if (isFirstCreation) {
                if (openListingAfter) {
                    _showCreateProductDialog.value = true
                } else {
                    _showSellerDashboard.value = true
                }
            }

            val errorMsg = if (synced) {
                null
            } else {
                "Saved on this device, but could not sync to Supabase yet. Check your internet connection or seller_profiles table and retry."
            }
            onComplete(synced, errorMsg)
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

    fun setDynamicColorsEnabled(enabled: Boolean) {
        _dynamicColorsEnabled.value = enabled
        settingsStore.dynamicColorsEnabled = enabled
    }

    fun setFontScaleMode(mode: String) {
        _fontScaleMode.value = mode
        settingsStore.fontScaleMode = mode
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

    fun toggleFriendAlerts(enabled: Boolean) {
        _friendAlerts.value = enabled
        settingsStore.friendAlerts = enabled
        com.example.util.NotificationHelper.friendAlertsEnabled = enabled
    }

    fun toggleSoundAndVibration(enabled: Boolean) {
        _soundAndVibration.value = enabled
        settingsStore.soundAndVibration = enabled
        com.example.util.NotificationHelper.soundAndVibrationEnabled = enabled
    }

    fun toggleHideNotificationPreviews(enabled: Boolean) {
        _hideNotificationPreviews.value = enabled
        settingsStore.hideNotificationPreviews = enabled
        com.example.util.NotificationHelper.hideNotificationPreviews = enabled
    }

    fun setMediaAutoDownload(option: String) {
        _mediaAutoDownload.value = option
        settingsStore.mediaAutoDownload = option
    }

    fun toggleDataSaverMode(enabled: Boolean) {
        _dataSaverMode.value = enabled
        settingsStore.dataSaverMode = enabled
        if (enabled) {
            setMediaAutoDownload("Wi-Fi Only")
            setAutoBackupWifiOnly(true)
        }
    }

    fun setAutoBackupWifiOnly(enabled: Boolean) {
        _autoBackupWifiOnly.value = enabled
        settingsStore.autoBackupWifiOnly = enabled
    }

    fun setEnterToSend(enabled: Boolean) {
        _enterToSend.value = enabled
        settingsStore.enterToSend = enabled
    }

    fun setTypingIndicatorsEnabled(enabled: Boolean) {
        _typingIndicatorsEnabled.value = enabled
        settingsStore.typingIndicatorsEnabled = enabled
    }

    fun setHapticsEnabled(enabled: Boolean) {
        _hapticsEnabled.value = enabled
        settingsStore.hapticsEnabled = enabled
    }

    fun syncEverythingNow(onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        if (_isSyncingAll.value) return
        viewModelScope.launch {
            _isSyncingAll.value = true
            val result = repository.runFullCloudSyncDiagnostic()
            _isSyncingAll.value = false
            result.onSuccess { msg ->
                _backupStatusMessage.value = msg
                onResult(true, msg)
            }.onFailure { err ->
                val msg = "Sync check failed: ${err.message ?: "Offline or unreachable"}"
                _backupStatusMessage.value = msg
                onResult(false, msg)
            }
        }
    }

    fun resetPreferencesToDefaults() {
        settingsStore.resetPreferencesToDefaults()
        syncStateFlowsFromSettingsStore()
        _backupStatusMessage.value = "All app preferences restored to defaults."
    }

    private fun syncStateFlowsFromSettingsStore() {
        _themeMode.value = settingsStore.themeMode
        _dynamicColorsEnabled.value = settingsStore.dynamicColorsEnabled
        _fontScaleMode.value = settingsStore.fontScaleMode
        _currency.value = settingsStore.currency
        _language.value = settingsStore.language
        _region.value = settingsStore.region
        _notificationsEnabled.value = settingsStore.notificationsEnabled
        _chatAlerts.value = settingsStore.chatAlerts
        _marketAlerts.value = settingsStore.marketAlerts
        _friendAlerts.value = settingsStore.friendAlerts
        _soundAndVibration.value = settingsStore.soundAndVibration
        _hideNotificationPreviews.value = settingsStore.hideNotificationPreviews
        _mediaAutoDownload.value = settingsStore.mediaAutoDownload
        _dataSaverMode.value = settingsStore.dataSaverMode
        _autoBackupWifiOnly.value = settingsStore.autoBackupWifiOnly
        _enterToSend.value = settingsStore.enterToSend
        _typingIndicatorsEnabled.value = settingsStore.typingIndicatorsEnabled
        _hapticsEnabled.value = settingsStore.hapticsEnabled

        com.example.util.NotificationHelper.isEnabled = _notificationsEnabled.value
        com.example.util.NotificationHelper.chatAlertsEnabled = _chatAlerts.value
        com.example.util.NotificationHelper.marketAlertsEnabled = _marketAlerts.value
        com.example.util.NotificationHelper.friendAlertsEnabled = _friendAlerts.value
        com.example.util.NotificationHelper.soundAndVibrationEnabled = _soundAndVibration.value
        com.example.util.NotificationHelper.hideNotificationPreviews = _hideNotificationPreviews.value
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

    // ==================== YAGA GIFTS ACTIONS ====================

    fun toggleMyGiftsScreen(show: Boolean) {
        _showMyGiftsScreen.value = show
        if (show) {
            refreshGifts()
        }
    }

    fun openGiftComposer(
        product: ProductEntity? = null,
        recipient: GiftRecipientTarget? = null
    ) {
        _giftComposerProduct.value = product
        _giftComposerRecipient.value = recipient
        _showGiftComposerDialog.value = true
    }

    fun closeGiftComposer() {
        _showGiftComposerDialog.value = false
        _giftComposerProduct.value = null
        _giftComposerRecipient.value = null
    }

    fun openGiftUnwrap(gift: GiftEntity?) {
        _activeGiftToUnwrap.value = gift
    }

    fun refreshGifts() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.syncGiftsAndUpdateOrders()
        }
    }

    suspend fun loadFriendWishlist(userId: String): List<String> {
        return repository.fetchFriendWishlist(userId)
    }

    suspend fun loadContactProfileDetails(
        participantId: String,
        phone: String
    ): YagaRepository.ContactProfileDetails {
        return repository.fetchContactProfileDetails(participantId, phone)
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
    ): Result<GiftEntity> {
        return repository.sendGift(
            product = product,
            quantity = quantity,
            recipientId = recipientId,
            recipientName = recipientName,
            recipientPhone = recipientPhone,
            occasionTag = occasionTag,
            wrapTheme = wrapTheme,
            personalNote = personalNote,
            isSurpriseHidden = isSurpriseHidden,
            isSecretAdmirer = isSecretAdmirer,
            paymentMethod = paymentMethod,
            paymentProviderId = paymentProviderId,
            payerPhone = payerPhone,
            paymentReference = paymentReference,
            deliveryMethod = deliveryMethod,
            unlockTimestamp = unlockTimestamp,
            includeHandwrittenCard = includeHandwrittenCard,
            customCardMessage = customCardMessage
        )
    }

    suspend fun acceptAndUnwrapGift(
        giftId: String,
        deliveryMethod: String,
        deliveryAddress: String,
        recipientPhone: String,
        variantPreference: String = ""
    ): Result<GiftEntity> {
        return repository.acceptAndUnwrapGift(
            giftId = giftId,
            deliveryMethod = deliveryMethod,
            deliveryAddress = deliveryAddress,
            recipientPhone = recipientPhone,
            variantPreference = variantPreference
        )
    }

    suspend fun declineGift(giftId: String, reason: String = ""): Result<GiftEntity> {
        return repository.declineGift(giftId, reason)
    }

    suspend fun sendGiftThankYou(giftId: String, note: String): Result<GiftEntity> {
        return repository.sendGiftThankYou(giftId, note)
    }
}

