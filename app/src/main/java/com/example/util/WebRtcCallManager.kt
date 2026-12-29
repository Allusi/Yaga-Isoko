package com.example.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaRecorder
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.util.rtc.AdaptiveMediaProfile
import com.example.util.rtc.AdaptiveViewportTarget
import com.example.util.rtc.CallTopologyMode
import com.example.util.rtc.CodecCapabilityProfiler
import com.example.util.rtc.NetworkAdaptiveVideoPolicy
import com.example.util.rtc.ProvisionedIceServer
import com.example.util.rtc.RtcSessionProvisioningParser
import com.example.util.rtc.SdpCodecOrderer
import com.example.util.rtc.VideoUsageContent
import com.example.util.rtc.WebRtcTelemetryCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraEnumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpParameters
import org.webrtc.RtpReceiver
import org.webrtc.RtpSender
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Direct 1:1 P2P WebRTC media engine featuring:
 * - Provisioned ephemeral TURN/STUN ICE configuration (no hardcoded public relay creds)
 * - Hardware-aware codec preference & SDP normalization (CodecCapabilityProfiler)
 * - Adaptive capture/encoding tied to network, thermal headroom, and remote viewport hints
 * - Control DataChannel for zero-signaling viewport resize notifications
 * - Real-time RTCStatsReport telemetry polling
 */
class WebRtcCallManager(
    private val context: Context,
    val telemetryCollector: WebRtcTelemetryCollector = WebRtcTelemetryCollector(context.applicationContext)
) {

    private val tag = "WebRtcCallManager"
    private val rtcExecutor = Executors.newSingleThreadScheduledExecutor()

    private val eglBase: EglBase by lazy { EglBase.create() }
    val eglBaseContext: EglBase.Context
        get() = eglBase.eglBaseContext

    private val codecSupport by lazy { CodecCapabilityProfiler.detectDeviceCodecSupport() }
    private val deviceTier by lazy { NetworkAdaptiveVideoPolicy.detectDeviceTier(context.applicationContext) }

    private var factory: PeerConnectionFactory? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null
    private var peerConnection: PeerConnection? = null
    private var controlDataChannel: DataChannel? = null
    private var statsTask: ScheduledFuture<*>? = null

    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrackInstance: VideoTrack? = null

    private var audioSource: AudioSource? = null
    private var localAudioTrackInstance: AudioTrack? = null

    private var activeCallId: String? = null
    private var activeIsVideo: Boolean = false
    private var activeIsInitiator: Boolean = false
    private var desiredFrontCamera: Boolean = true
    private var desiredCameraEnabled: Boolean = true
    private var desiredMuted: Boolean = false
    private var hasRemoteDescription: Boolean = false
    private var pendingRemoteOfferSdp: String? = null
    private val pendingRemoteIceCandidates = mutableListOf<IceCandidate>()

    private var provisionedIceServers: List<ProvisionedIceServer> = RtcSessionProvisioningParser.STUN_ONLY_FALLBACK_SERVERS
    private var turnProviderName: String = "stun_only_fallback"
    private var remoteViewportHint: AdaptiveViewportTarget = AdaptiveViewportTarget(
        widthPx = 720,
        heightPx = 1280,
        isPiP = false,
        isVisible = true,
        participantCount = 2
    )
    private var activeCaptureWidth: Int = 640
    private var activeCaptureHeight: Int = 360
    private var activeCaptureFps: Int = 24
    private var activeProfile: AdaptiveMediaProfile = NetworkAdaptiveVideoPolicy.resolveCameraProfile(
        deviceTier = com.example.util.rtc.DevicePerformanceTier.MID_RANGE,
        networkTier = com.example.util.rtc.NetworkLinkTier.BALANCED_4G,
        thermal = com.example.util.rtc.ThermalHeadroom.NORMAL,
        viewport = AdaptiveViewportTarget()
    )
    private var iceRestartInProgress: Boolean = false
    private var lastAutoIceRestartAtMs: Long = 0L

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private val _remoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrack: StateFlow<VideoTrack?> = _remoteVideoTrack.asStateFlow()

    private val _isFrontCamera = MutableStateFlow(true)
    val isFrontCamera: StateFlow<Boolean> = _isFrontCamera.asStateFlow()

    private val _iceConnectionState = MutableStateFlow(PeerConnection.IceConnectionState.NEW)
    val iceConnectionState: StateFlow<PeerConnection.IceConnectionState> = _iceConnectionState.asStateFlow()

    var onLocalOfferCreated: ((callId: String, sdp: String) -> Unit)? = null
    var onLocalAnswerCreated: ((callId: String, sdp: String) -> Unit)? = null
    var onIceCandidateGenerated: ((callId: String, candidate: IceCandidate) -> Unit)? = null
    var onIceStateChanged: ((PeerConnection.IceConnectionState) -> Unit)? = null
    var onIceRestartRequested: ((callId: String) -> Unit)? = null

    @Volatile
    private var isReleased = false

    private fun computeCurrentProfile(): AdaptiveMediaProfile {
        val networkTier = NetworkAdaptiveVideoPolicy.detectNetworkTier(context.applicationContext)
        val thermal = NetworkAdaptiveVideoPolicy.detectThermalHeadroom(context.applicationContext)
        return NetworkAdaptiveVideoPolicy.resolveCameraProfile(
            deviceTier = deviceTier,
            networkTier = networkTier,
            thermal = thermal,
            viewport = remoteViewportHint,
            isScreenSharingAlongside = false
        )
    }

    private fun ensureFactoryInitialized() {
        if (factory != null || isReleased) return
        try {
            val initOptions = PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
            PeerConnectionFactory.initialize(initOptions)

            val voiceAudioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()

            val adm = JavaAudioDeviceModule.builder(context.applicationContext)
                .setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                .setAudioAttributes(voiceAudioAttributes)
                .setUseHardwareAcousticEchoCanceler(JavaAudioDeviceModule.isBuiltInAcousticEchoCancelerSupported())
                .setUseHardwareNoiseSuppressor(JavaAudioDeviceModule.isBuiltInNoiseSuppressorSupported())
                .setAudioRecordErrorCallback(object : JavaAudioDeviceModule.AudioRecordErrorCallback {
                    override fun onWebRtcAudioRecordInitError(errorMessage: String?) {
                        Log.e(tag, "AudioRecord init error: $errorMessage")
                    }

                    override fun onWebRtcAudioRecordStartError(
                        errorCode: JavaAudioDeviceModule.AudioRecordStartErrorCode?,
                        errorMessage: String?
                    ) {
                        Log.e(tag, "AudioRecord start error ($errorCode): $errorMessage")
                    }

                    override fun onWebRtcAudioRecordError(errorMessage: String?) {
                        Log.e(tag, "AudioRecord runtime error: $errorMessage")
                    }
                })
                .setAudioTrackErrorCallback(object : JavaAudioDeviceModule.AudioTrackErrorCallback {
                    override fun onWebRtcAudioTrackInitError(errorMessage: String?) {
                        Log.e(tag, "AudioTrack init error: $errorMessage")
                    }

                    override fun onWebRtcAudioTrackStartError(
                        errorCode: JavaAudioDeviceModule.AudioTrackStartErrorCode?,
                        errorMessage: String?
                    ) {
                        Log.e(tag, "AudioTrack start error ($errorCode): $errorMessage")
                    }

                    override fun onWebRtcAudioTrackError(errorMessage: String?) {
                        Log.e(tag, "AudioTrack runtime error: $errorMessage")
                    }
                })
                .createAudioDeviceModule()
            audioDeviceModule = adm

            val encoderFactory = DefaultVideoEncoderFactory(
                eglBase.eglBaseContext,
                true,  // enableIntelVp8Encoder
                true   // enableH264HighProfile
            )
            val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)

            factory = PeerConnectionFactory.builder()
                .setOptions(PeerConnectionFactory.Options())
                .setAudioDeviceModule(adm)
                .setVideoEncoderFactory(encoderFactory)
                .setVideoDecoderFactory(decoderFactory)
                .createPeerConnectionFactory()

            Log.d(tag, "PeerConnectionFactory initialized (tier=$deviceTier, hwH264=${codecSupport.hasHwH264}, hwVp8=${codecSupport.hasHwVp8})")
        } catch (t: Throwable) {
            Log.e(tag, "Failed to initialize PeerConnectionFactory: ${t.message}", t)
        }
    }

    fun updateProvisionedIceServers(
        servers: List<ProvisionedIceServer>,
        turnProvider: String
    ) {
        if (isReleased) return
        rtcExecutor.execute {
            if (isReleased) return@execute
            provisionedIceServers = servers.ifEmpty { RtcSessionProvisioningParser.STUN_ONLY_FALLBACK_SERVERS }
            turnProviderName = turnProvider
            telemetryCollector.updateSessionContext(turnProvider = turnProvider)
            val pc = peerConnection ?: return@execute
            try {
                val rtcServers = provisionedIceServers.mapNotNull { it.toWebRtcIceServer() }
                if (rtcServers.isNotEmpty()) {
                    val cfg = PeerConnection.RTCConfiguration(rtcServers).apply {
                        sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                        iceTransportsType = PeerConnection.IceTransportsType.ALL
                        continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
                        bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
                        rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
                        iceCandidatePoolSize = 2
                    }
                    pc.setConfiguration(cfg)
                }
            } catch (t: Throwable) {
                Log.w(tag, "setConfiguration update failed: ${t.message}")
            }
        }
    }

    fun startLocalPreview(callId: String, isVideo: Boolean, frontCamera: Boolean = true) {
        if (isReleased) return
        rtcExecutor.execute {
            if (isReleased) return@execute
            ensureFactoryInitialized()
            activeCallId = callId
            activeIsVideo = isVideo
            desiredFrontCamera = frontCamera
            desiredCameraEnabled = isVideo
            _isFrontCamera.value = frontCamera
            activeProfile = computeCurrentProfile()
            if (isVideo) {
                ensureLocalCameraCaptureStarted()
            }
        }
    }

    fun startCallSession(
        callId: String,
        isInitiator: Boolean,
        isVideo: Boolean,
        servers: List<ProvisionedIceServer>? = null,
        turnProvider: String? = null
    ) {
        if (isReleased) return
        rtcExecutor.execute {
            if (isReleased) return@execute
            ensureFactoryInitialized()

            if (!servers.isNullOrEmpty()) {
                provisionedIceServers = servers
            }
            if (!turnProvider.isNullOrBlank()) {
                turnProviderName = turnProvider
            }

            if (activeCallId != null && activeCallId != callId) {
                if (peerConnection != null) {
                    disposePeerConnectionInternal()
                }
                desiredMuted = false
            }

            activeCallId = callId
            activeIsVideo = isVideo
            activeIsInitiator = isInitiator
            hasRemoteDescription = false
            pendingRemoteIceCandidates.clear()
            activeProfile = computeCurrentProfile()
            audioDeviceModule?.setMicrophoneMute(desiredMuted)

            telemetryCollector.beginSession(
                callId = callId,
                topology = CallTopologyMode.DIRECT_P2P,
                turnProvider = turnProviderName,
                profileLabel = activeProfile.label,
                participants = 2
            )

            if (peerConnection == null) {
                createPeerConnectionInternal(callId)
            }

            ensureLocalAudioTrackCreated()
            if (isVideo) {
                ensureLocalCameraCaptureStarted()
            }

            attachLocalTracksToPeerConnection()
            if (isInitiator) {
                ensureSendRecvTransceiversForInitiator(isVideo)
                ensureControlDataChannelCreated()
            }
            CodecCapabilityProfiler.applyTransceiverCodecPreferences(
                peerConnection = peerConnection,
                factory = factory,
                support = codecSupport,
                content = VideoUsageContent.CAMERA_VIDEO,
                allowSoftwareHighComplexity = activeProfile.allowSoftwareHighComplexityCodecs
            )

            val bufferedOffer = pendingRemoteOfferSdp
            if (bufferedOffer != null) {
                pendingRemoteOfferSdp = null
                applyRemoteOfferInternal(callId, bufferedOffer)
            } else if (isInitiator) {
                createAndSendOfferInternal(callId, isVideo, iceRestart = false)
            }
        }
    }

    fun onCameraPermissionGranted() {
        if (isReleased) return
        rtcExecutor.execute {
            val callId = activeCallId
            if (isReleased || !activeIsVideo || callId == null) return@execute
            ensureFactoryInitialized()
            ensureLocalCameraCaptureStarted()
            val needsRenegotiation = attachLocalTracksToPeerConnection()
            val pc = peerConnection
            if (needsRenegotiation && pc != null && hasRemoteDescription &&
                pc.signalingState() == PeerConnection.SignalingState.STABLE
            ) {
                createAndSendOfferInternal(callId, activeIsVideo, iceRestart = false)
            }
        }
    }

    fun onAudioPermissionGranted() {
        if (isReleased) return
        rtcExecutor.execute {
            val callId = activeCallId ?: return@execute
            if (isReleased) return@execute
            ensureFactoryInitialized()
            ensureLocalAudioTrackCreated()
            val needsRenegotiation = attachLocalTracksToPeerConnection()
            val pc = peerConnection
            if (needsRenegotiation && pc != null && hasRemoteDescription &&
                pc.signalingState() == PeerConnection.SignalingState.STABLE
            ) {
                createAndSendOfferInternal(callId, activeIsVideo, iceRestart = false)
            }
        }
    }

    fun onRemoteOfferReceived(callId: String, sdp: String, isVideo: Boolean) {
        if (isReleased) return
        rtcExecutor.execute {
            if (isReleased) return@execute
            ensureFactoryInitialized()

            if (activeCallId != null && activeCallId != callId) {
                disposePeerConnectionInternal()
            }
            activeCallId = callId
            activeIsVideo = isVideo
            activeProfile = computeCurrentProfile()

            if (peerConnection == null) {
                pendingRemoteOfferSdp = sdp
                telemetryCollector.beginSession(
                    callId = callId,
                    topology = CallTopologyMode.DIRECT_P2P,
                    turnProvider = turnProviderName,
                    profileLabel = activeProfile.label,
                    participants = 2
                )
                createPeerConnectionInternal(callId)
                ensureLocalAudioTrackCreated()
                if (isVideo) {
                    ensureLocalCameraCaptureStarted()
                }
                attachLocalTracksToPeerConnection()
                pendingRemoteOfferSdp = null
            }

            applyRemoteOfferInternal(callId, sdp)
        }
    }

    fun onRemoteAnswerReceived(callId: String, sdp: String) {
        if (isReleased) return
        rtcExecutor.execute {
            if (isReleased || activeCallId != callId) return@execute
            val pc = peerConnection ?: return@execute
            val normalizedAnswer = SdpCodecOrderer.normalizeSdp(
                sdp = sdp,
                support = codecSupport,
                content = VideoUsageContent.CAMERA_VIDEO,
                allowSoftwareHighComplexity = activeProfile.allowSoftwareHighComplexityCodecs,
                hints = activeProfile.toSdpBitrateHints()
            )
            val answer = SessionDescription(SessionDescription.Type.ANSWER, normalizedAnswer)
            pc.setRemoteDescription(object : SimpleSdpObserver("setRemoteAnswer") {
                override fun onSetSuccess() {
                    rtcExecutor.execute {
                        hasRemoteDescription = true
                        iceRestartInProgress = false
                        flushPendingIceCandidatesInternal()
                        refreshAdaptiveCaptureAndBitrateInternal()
                    }
                }

                override fun onSetFailure(error: String?) {
                    super.onSetFailure(error)
                    rtcExecutor.execute {
                        // Safe retry with un-modified SDP if peer used unusual fmtp formatting
                        peerConnection?.setRemoteDescription(object : SimpleSdpObserver("setRemoteAnswerRaw") {
                            override fun onSetSuccess() {
                                rtcExecutor.execute {
                                    hasRemoteDescription = true
                                    iceRestartInProgress = false
                                    flushPendingIceCandidatesInternal()
                                }
                            }
                        }, SessionDescription(SessionDescription.Type.ANSWER, sdp))
                    }
                }
            }, answer)
        }
    }

    fun onRemoteIceCandidateReceived(
        callId: String,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidateStr: String
    ) {
        if (isReleased) return
        rtcExecutor.execute {
            if (isReleased || (activeCallId != null && activeCallId != callId)) return@execute
            val ice = IceCandidate(sdpMid, sdpMLineIndex, candidateStr)
            val pc = peerConnection
            if (pc != null && hasRemoteDescription) {
                pc.addIceCandidate(ice)
            } else {
                pendingRemoteIceCandidates.add(ice)
            }
        }
    }

    /**
     * Notifies the remote peer of how large our local screen renders THEIR remote video
     * (via WebRTC DataChannel) so they avoid encoding 720p into a PiP tile or backgrounded app.
     */
    fun sendViewportHintToRemote(widthPx: Int, heightPx: Int, isPiP: Boolean, isVisible: Boolean) {
        if (isReleased) return
        rtcExecutor.execute {
            val dc = controlDataChannel ?: return@execute
            if (dc.state() != DataChannel.State.OPEN) return@execute
            try {
                val json = JSONObject().apply {
                    put("type", "video_viewport_hint")
                    put("widthPx", widthPx)
                    put("heightPx", heightPx)
                    put("isPiP", isPiP)
                    put("visible", isVisible)
                }.toString()
                val buf = ByteBuffer.wrap(json.toByteArray(Charsets.UTF_8))
                dc.send(DataChannel.Buffer(buf, false))
            } catch (t: Throwable) {
                Log.w(tag, "Viewport hint send skipped: ${t.message}")
            }
        }
    }

    /**
     * Re-evaluates camera capture & sender encoding ceiling dynamically when network conditions,
     * thermal pressure, or the remote peer's viewport size hint changes.
     */
    fun refreshAdaptivePolicy() {
        if (isReleased) return
        rtcExecutor.execute {
            if (!isReleased) {
                refreshAdaptiveCaptureAndBitrateInternal()
            }
        }
    }

    fun triggerIceRestart() {
        if (isReleased) return
        rtcExecutor.execute {
            val callId = activeCallId ?: return@execute
            val pc = peerConnection ?: return@execute
            if (iceRestartInProgress) return@execute
            if (pc.signalingState() != PeerConnection.SignalingState.STABLE) return@execute
            iceRestartInProgress = true
            lastAutoIceRestartAtMs = System.currentTimeMillis()
            Log.d(tag, "Triggering WebRTC ICE restart for callId=$callId")
            createAndSendOfferInternal(callId, activeIsVideo, iceRestart = true)
        }
    }

    fun setMuted(muted: Boolean) {
        desiredMuted = muted
        rtcExecutor.execute {
            localAudioTrackInstance?.setEnabled(!muted)
            audioDeviceModule?.setMicrophoneMute(muted)
        }
    }

    fun setCameraEnabled(enabled: Boolean) {
        desiredCameraEnabled = enabled
        rtcExecutor.execute {
            localVideoTrackInstance?.setEnabled(enabled)
        }
    }

    fun switchCamera() {
        rtcExecutor.execute {
            val capturer = videoCapturer ?: return@execute
            try {
                capturer.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
                    override fun onCameraSwitchDone(isFront: Boolean) {
                        desiredFrontCamera = isFront
                        _isFrontCamera.value = isFront
                    }

                    override fun onCameraSwitchError(errorDescription: String?) {
                        Log.w(tag, "Camera switch error: $errorDescription")
                    }
                })
            } catch (e: Exception) {
                Log.w(tag, "Failed to switch camera: ${e.message}")
            }
        }
    }

    fun endCall() {
        rtcExecutor.execute {
            disposeSessionInternal()
        }
    }

    fun release() {
        isReleased = true
        rtcExecutor.execute {
            disposeSessionInternal()
            try {
                factory?.dispose()
            } catch (t: Throwable) {
                Log.w(tag, "Factory dispose warning: ${t.message}")
            }
            factory = null
            try {
                audioDeviceModule?.release()
            } catch (t: Throwable) {
                Log.w(tag, "ADM release warning: ${t.message}")
            }
            audioDeviceModule = null
            try {
                eglBase.release()
            } catch (t: Throwable) {
                Log.w(tag, "EglBase release warning: ${t.message}")
            }
        }
        rtcExecutor.shutdown()
    }

    private fun createPeerConnectionInternal(callId: String) {
        val f = factory ?: return
        val iceServers = provisionedIceServers.mapNotNull { it.toWebRtcIceServer() }
            .ifEmpty { RtcSessionProvisioningParser.STUN_ONLY_FALLBACK_SERVERS.mapNotNull { it.toWebRtcIceServer() } }

        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            iceTransportsType = PeerConnection.IceTransportsType.ALL
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            iceCandidatePoolSize = 2
        }

        val observer = object : PeerConnection.Observer {
            override fun onSignalingChange(newState: PeerConnection.SignalingState?) {}

            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                if (newState == null) return
                Log.d(tag, "ICE connection state: $newState")
                _iceConnectionState.value = newState
                onIceStateChanged?.invoke(newState)

                if (newState == PeerConnection.IceConnectionState.CONNECTED ||
                    newState == PeerConnection.IceConnectionState.COMPLETED
                ) {
                    iceRestartInProgress = false
                } else if (newState == PeerConnection.IceConnectionState.FAILED) {
                    val now = System.currentTimeMillis()
                    if (now - lastAutoIceRestartAtMs > 12_000L && activeIsInitiator) {
                        onIceRestartRequested?.invoke(callId)
                        triggerIceRestart()
                    }
                }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) {}

            override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) {}

            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate != null && activeCallId == callId) {
                    onIceCandidateGenerated?.invoke(callId, candidate)
                }
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}

            override fun onAddStream(stream: MediaStream?) {
                stream?.audioTracks?.forEach { audio ->
                    audio.setEnabled(true)
                    audio.setVolume(1.0)
                }
                val track = stream?.videoTracks?.firstOrNull()
                if (track != null) {
                    track.setEnabled(true)
                    _remoteVideoTrack.value = track
                }
            }

            override fun onRemoveStream(stream: MediaStream?) {}

            override fun onDataChannel(dataChannel: DataChannel?) {
                if (dataChannel != null) {
                    attachControlDataChannel(dataChannel)
                }
            }

            override fun onRenegotiationNeeded() {}

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is VideoTrack) {
                    track.setEnabled(true)
                    _remoteVideoTrack.value = track
                } else if (track is AudioTrack) {
                    track.setEnabled(true)
                    track.setVolume(1.0)
                }
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                if (track is VideoTrack) {
                    track.setEnabled(true)
                    _remoteVideoTrack.value = track
                } else if (track is AudioTrack) {
                    track.setEnabled(true)
                    track.setVolume(1.0)
                }
            }
        }

        peerConnection = f.createPeerConnection(rtcConfig, observer)
        startStatsPollingLoop()
        Log.d(tag, "PeerConnection created for callId=$callId (iceServers=${iceServers.size}, turnProvider=$turnProviderName)")
    }

    private fun ensureControlDataChannelCreated() {
        if (controlDataChannel != null) return
        val pc = peerConnection ?: return
        try {
            val init = DataChannel.Init().apply {
                ordered = true
                maxRetransmits = 2
            }
            pc.createDataChannel("yaga_rtc_ctrl", init)?.let { attachControlDataChannel(it) }
        } catch (t: Throwable) {
            Log.w(tag, "Unable to create control DataChannel: ${t.message}")
        }
    }

    private fun attachControlDataChannel(dc: DataChannel) {
        controlDataChannel = dc
        dc.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) {}
            override fun onStateChange() {}
            override fun onMessage(buffer: DataChannel.Buffer?) {
                val data = buffer?.data ?: return
                val bytes = ByteArray(data.remaining())
                data.get(bytes)
                val raw = String(bytes, Charsets.UTF_8)
                try {
                    val obj = JSONObject(raw)
                    if (obj.optString("type") == "video_viewport_hint") {
                        val hint = AdaptiveViewportTarget(
                            widthPx = obj.optInt("widthPx", 640).coerceIn(90, 1920),
                            heightPx = obj.optInt("heightPx", 360).coerceIn(90, 1920),
                            isPiP = obj.optBoolean("isPiP", false),
                            isVisible = obj.optBoolean("visible", true),
                            participantCount = 2
                        )
                        rtcExecutor.execute {
                            remoteViewportHint = hint
                            refreshAdaptiveCaptureAndBitrateInternal()
                        }
                    }
                } catch (_: Throwable) {
                }
            }
        })
    }

    private fun startStatsPollingLoop() {
        statsTask?.cancel(false)
        statsTask = rtcExecutor.scheduleAtFixedRate({
            val pc = peerConnection ?: return@scheduleAtFixedRate
            if (isReleased) return@scheduleAtFixedRate
            try {
                pc.getStats { report ->
                    telemetryCollector.ingestWebRtcStatsReport(report)
                }
            } catch (_: Throwable) {
            }
        }, 1500L, 3000L, TimeUnit.MILLISECONDS)
    }

    private fun ensureLocalAudioTrackCreated() {
        val f = factory ?: return
        if (localAudioTrackInstance != null) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Log.w(tag, "RECORD_AUDIO permission missing; deferring local audio track")
            return
        }
        try {
            val constraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
            }
            val src = f.createAudioSource(constraints)
            val track = f.createAudioTrack("yaga_audio_track", src)
            track.setEnabled(!desiredMuted)
            audioSource = src
            localAudioTrackInstance = track
        } catch (t: Throwable) {
            Log.e(tag, "Failed to create local audio track: ${t.message}", t)
        }
    }

    private fun ensureLocalCameraCaptureStarted() {
        val f = factory ?: return
        if (localVideoTrackInstance != null) {
            localVideoTrackInstance?.setEnabled(desiredCameraEnabled)
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            Log.w(tag, "CAMERA permission missing; deferring local video capture")
            return
        }

        try {
            val enumerator: CameraEnumerator = if (Camera2Enumerator.isSupported(context)) {
                Camera2Enumerator(context)
            } else {
                Camera1Enumerator(true)
            }
            val deviceName = pickCameraDeviceName(enumerator, desiredFrontCamera)
            if (deviceName == null) {
                Log.e(tag, "No camera device available for WebRTC capture")
                return
            }

            val capturer = enumerator.createCapturer(deviceName, null)
            if (capturer == null) {
                Log.e(tag, "createCapturer returned null for $deviceName")
                return
            }

            activeProfile = computeCurrentProfile()
            val (capWidth, capHeight, capFps) = pickCaptureFormatWithinProfile(
                enumerator = enumerator,
                deviceName = deviceName,
                targetWidth = activeProfile.width,
                targetHeight = activeProfile.height,
                targetFps = activeProfile.maxFps
            )
            activeCaptureWidth = capWidth
            activeCaptureHeight = capHeight
            activeCaptureFps = capFps

            val helper = SurfaceTextureHelper.create("WebRtcCaptureThread", eglBase.eglBaseContext)
            val src = f.createVideoSource(capturer.isScreencast)
            src.adaptOutputFormat(capWidth, capHeight, capFps)
            capturer.initialize(helper, context.applicationContext, src.capturerObserver)
            capturer.startCapture(capWidth, capHeight, capFps)

            val track = f.createVideoTrack("yaga_video_track", src)
            track.setEnabled(desiredCameraEnabled)

            surfaceTextureHelper = helper
            videoCapturer = capturer
            videoSource = src
            localVideoTrackInstance = track
            _isFrontCamera.value = enumerator.isFrontFacing(deviceName)
            _localVideoTrack.value = track
            Log.d(tag, "Started adaptive capture ${capWidth}x${capHeight}@${capFps}fps (${activeProfile.label}) on $deviceName")
        } catch (t: Throwable) {
            Log.e(tag, "Failed to start WebRTC camera capture: ${t.message}", t)
        }
    }

    private fun refreshAdaptiveCaptureAndBitrateInternal() {
        val newProfile = computeCurrentProfile()
        activeProfile = newProfile
        telemetryCollector.updateSessionContext(profileLabel = newProfile.label)

        videoSource?.let { src ->
            if (activeCaptureWidth != newProfile.width ||
                activeCaptureHeight != newProfile.height ||
                activeCaptureFps != newProfile.maxFps
            ) {
                activeCaptureWidth = newProfile.width
                activeCaptureHeight = newProfile.height
                activeCaptureFps = newProfile.maxFps
                try {
                    src.adaptOutputFormat(newProfile.width, newProfile.height, newProfile.maxFps)
                } catch (_: Throwable) {
                }
            }
        }

        val pc = peerConnection ?: return
        for (sender in pc.senders) {
            val track = sender.track()
            if (track is VideoTrack) {
                configureAdaptiveVideoSenderParameters(sender, newProfile)
            } else if (track is AudioTrack) {
                configureAdaptiveAudioSenderParameters(sender, newProfile)
            }
        }
    }

    private fun pickCameraDeviceName(enumerator: CameraEnumerator, preferFront: Boolean): String? {
        val names = enumerator.deviceNames
        val preferred = names.firstOrNull {
            if (preferFront) enumerator.isFrontFacing(it) else enumerator.isBackFacing(it)
        }
        return preferred ?: names.firstOrNull()
    }

    private fun pickCaptureFormatWithinProfile(
        enumerator: CameraEnumerator,
        deviceName: String,
        targetWidth: Int,
        targetHeight: Int,
        targetFps: Int
    ): Triple<Int, Int, Int> {
        val formats = try {
            enumerator.getSupportedFormats(deviceName).orEmpty()
        } catch (_: Throwable) {
            emptyList()
        }
        if (formats.isEmpty()) return Triple(targetWidth, targetHeight, targetFps)

        val bounded = formats.filter {
            maxOf(it.width, it.height) <= maxOf(targetWidth, targetHeight) &&
                minOf(it.width, it.height) >= 180
        }
        val chosen = (bounded.ifEmpty { formats })
            .minByOrNull {
                kotlin.math.abs((it.width.toLong() * it.height.toLong()) - (targetWidth.toLong() * targetHeight.toLong()))
            } ?: return Triple(targetWidth, targetHeight, targetFps)

        val hardwareMaxFps = (chosen.framerate.max / 1000).coerceIn(15, 30)
        return Triple(chosen.width, chosen.height, minOf(targetFps, hardwareMaxFps))
    }

    private fun ensureSendRecvTransceiversForInitiator(isVideo: Boolean) {
        val pc = peerConnection ?: return
        val hasAudioTransceiver = pc.transceivers.any { it.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO }
        if (!hasAudioTransceiver) {
            pc.addTransceiver(
                MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO,
                RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_RECV)
            )
        }
        if (isVideo) {
            val hasVideoTransceiver = pc.transceivers.any { it.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO }
            if (!hasVideoTransceiver) {
                pc.addTransceiver(
                    MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
                    RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_RECV)
                )
            }
        }
    }

    private fun attachLocalTracksToPeerConnection(): Boolean {
        val pc = peerConnection ?: return false
        val existingTrackIds = pc.senders.mapNotNull { it.track()?.id() }.toSet()
        var needsRenegotiation = false

        localAudioTrackInstance?.let { audio ->
            audio.setEnabled(!desiredMuted)
            audioDeviceModule?.setMicrophoneMute(desiredMuted)
            if (!existingTrackIds.contains(audio.id())) {
                val existingAudioTransceiver = pc.transceivers.firstOrNull {
                    it.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO && it.sender.track() == null
                }
                if (existingAudioTransceiver != null) {
                    val prevDir = existingAudioTransceiver.direction
                    existingAudioTransceiver.sender.setTrack(audio, false)
                    configureAdaptiveAudioSenderParameters(existingAudioTransceiver.sender, activeProfile)
                    if (prevDir != RtpTransceiver.RtpTransceiverDirection.SEND_RECV) {
                        existingAudioTransceiver.direction = RtpTransceiver.RtpTransceiverDirection.SEND_RECV
                        needsRenegotiation = true
                    }
                } else {
                    val sender = pc.addTrack(audio, listOf("yaga_stream"))
                    sender?.let { configureAdaptiveAudioSenderParameters(it, activeProfile) }
                    needsRenegotiation = true
                }
            }
        }

        localVideoTrackInstance?.let { video ->
            video.setEnabled(desiredCameraEnabled)
            if (!existingTrackIds.contains(video.id())) {
                val existingVideoTransceiver = pc.transceivers.firstOrNull {
                    it.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO && it.sender.track() == null
                }
                if (existingVideoTransceiver != null) {
                    val prevDir = existingVideoTransceiver.direction
                    existingVideoTransceiver.sender.setTrack(video, false)
                    configureAdaptiveVideoSenderParameters(existingVideoTransceiver.sender, activeProfile)
                    if (prevDir != RtpTransceiver.RtpTransceiverDirection.SEND_RECV) {
                        existingVideoTransceiver.direction = RtpTransceiver.RtpTransceiverDirection.SEND_RECV
                        needsRenegotiation = true
                    }
                } else {
                    val sender = pc.addTrack(video, listOf("yaga_stream"))
                    sender?.let { configureAdaptiveVideoSenderParameters(it, activeProfile) }
                    needsRenegotiation = true
                }
            }
        }
        return needsRenegotiation
    }

    private fun configureAdaptiveAudioSenderParameters(
        sender: RtpSender,
        profile: AdaptiveMediaProfile
    ) {
        try {
            val params = sender.parameters
            for (encoding in params.encodings) {
                encoding.maxBitrateBps = profile.opusMaxAvgBitrateBps
            }
            sender.parameters = params
        } catch (t: Throwable) {
            Log.w(tag, "Unable to tune audio sender parameters: ${t.message}")
        }
    }

    private fun configureAdaptiveVideoSenderParameters(
        sender: RtpSender,
        profile: AdaptiveMediaProfile
    ) {
        try {
            val params = sender.parameters
            params.degradationPreference = profile.degradationPreference
            for (encoding in params.encodings) {
                encoding.minBitrateBps = profile.minBitrateBps
                encoding.maxBitrateBps = profile.maxBitrateBps
                encoding.maxFramerate = profile.maxFps
            }
            sender.parameters = params
        } catch (t: Throwable) {
            Log.w(tag, "Unable to tune adaptive video sender parameters: ${t.message}")
        }
    }

    private fun createAndSendOfferInternal(callId: String, isVideo: Boolean, iceRestart: Boolean) {
        val pc = peerConnection ?: return
        CodecCapabilityProfiler.applyTransceiverCodecPreferences(
            peerConnection = pc,
            factory = factory,
            support = codecSupport,
            content = VideoUsageContent.CAMERA_VIDEO,
            allowSoftwareHighComplexity = activeProfile.allowSoftwareHighComplexityCodecs
        )
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideo) "true" else "false"))
            if (iceRestart) {
                mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
            }
        }
        pc.createOffer(object : SimpleSdpObserver("createOffer") {
            override fun onCreateSuccess(desc: SessionDescription?) {
                val offer = desc ?: return
                rtcExecutor.execute {
                    if (activeCallId != callId) return@execute
                    val normalizedSdp = SdpCodecOrderer.normalizeSdp(
                        sdp = offer.description,
                        support = codecSupport,
                        content = VideoUsageContent.CAMERA_VIDEO,
                        allowSoftwareHighComplexity = activeProfile.allowSoftwareHighComplexityCodecs,
                        hints = activeProfile.toSdpBitrateHints()
                    )
                    val orderedOffer = SessionDescription(offer.type, normalizedSdp)
                    peerConnection?.setLocalDescription(object : SimpleSdpObserver("setLocalOffer") {
                        override fun onSetSuccess() {
                            onLocalOfferCreated?.invoke(callId, orderedOffer.description)
                        }

                        override fun onSetFailure(error: String?) {
                            super.onSetFailure(error)
                            // Fallback cleanly to unmodified offer if local encoder rejects rewrite
                            peerConnection?.setLocalDescription(object : SimpleSdpObserver("setLocalOfferRaw") {
                                override fun onSetSuccess() {
                                    onLocalOfferCreated?.invoke(callId, offer.description)
                                }
                            }, offer)
                        }
                    }, orderedOffer)
                }
            }
        }, constraints)
    }

    private fun applyRemoteOfferInternal(callId: String, sdp: String) {
        val pc = peerConnection ?: return
        val normalizedOfferSdp = SdpCodecOrderer.normalizeSdp(
            sdp = sdp,
            support = codecSupport,
            content = VideoUsageContent.CAMERA_VIDEO,
            allowSoftwareHighComplexity = activeProfile.allowSoftwareHighComplexityCodecs,
            hints = activeProfile.toSdpBitrateHints()
        )
        val offer = SessionDescription(SessionDescription.Type.OFFER, normalizedOfferSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver("setRemoteOffer") {
            override fun onSetSuccess() {
                onRemoteOfferApplied(callId)
            }

            override fun onSetFailure(error: String?) {
                super.onSetFailure(error)
                rtcExecutor.execute {
                    peerConnection?.setRemoteDescription(object : SimpleSdpObserver("setRemoteOfferRaw") {
                        override fun onSetSuccess() {
                            onRemoteOfferApplied(callId)
                        }
                    }, SessionDescription(SessionDescription.Type.OFFER, sdp))
                }
            }
        }, offer)
    }

    private fun onRemoteOfferApplied(callId: String) {
        rtcExecutor.execute {
            if (activeCallId != callId) return@execute
            hasRemoteDescription = true
            flushPendingIceCandidatesInternal()

            ensureLocalAudioTrackCreated()
            if (activeIsVideo) {
                ensureLocalCameraCaptureStarted()
            }
            attachLocalTracksToPeerConnection()
            CodecCapabilityProfiler.applyTransceiverCodecPreferences(
                peerConnection = peerConnection,
                factory = factory,
                support = codecSupport,
                content = VideoUsageContent.CAMERA_VIDEO,
                allowSoftwareHighComplexity = activeProfile.allowSoftwareHighComplexityCodecs
            )

            val answerConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (activeIsVideo) "true" else "false"))
            }
            peerConnection?.createAnswer(object : SimpleSdpObserver("createAnswer") {
                override fun onCreateSuccess(desc: SessionDescription?) {
                    val answer = desc ?: return
                    rtcExecutor.execute {
                        if (activeCallId != callId) return@execute
                        val orderedSdp = SdpCodecOrderer.normalizeSdp(
                            sdp = answer.description,
                            support = codecSupport,
                            content = VideoUsageContent.CAMERA_VIDEO,
                            allowSoftwareHighComplexity = activeProfile.allowSoftwareHighComplexityCodecs,
                            hints = activeProfile.toSdpBitrateHints()
                        )
                        val orderedAnswer = SessionDescription(answer.type, orderedSdp)
                        peerConnection?.setLocalDescription(object : SimpleSdpObserver("setLocalAnswer") {
                            override fun onSetSuccess() {
                                onLocalAnswerCreated?.invoke(callId, orderedAnswer.description)
                            }

                            override fun onSetFailure(error: String?) {
                                super.onSetFailure(error)
                                peerConnection?.setLocalDescription(object : SimpleSdpObserver("setLocalAnswerRaw") {
                                    override fun onSetSuccess() {
                                        onLocalAnswerCreated?.invoke(callId, answer.description)
                                    }
                                }, answer)
                            }
                        }, orderedAnswer)
                    }
                }
            }, answerConstraints)
        }
    }

    private fun flushPendingIceCandidatesInternal() {
        val pc = peerConnection ?: return
        if (!hasRemoteDescription || pendingRemoteIceCandidates.isEmpty()) return
        val iterator = pendingRemoteIceCandidates.iterator()
        while (iterator.hasNext()) {
            pc.addIceCandidate(iterator.next())
            iterator.remove()
        }
    }

    private fun disposePeerConnectionInternal() {
        statsTask?.cancel(false)
        statsTask = null
        try {
            controlDataChannel?.unregisterObserver()
            controlDataChannel?.dispose()
        } catch (_: Throwable) {
        }
        controlDataChannel = null

        try {
            peerConnection?.dispose()
        } catch (t: Throwable) {
            Log.w(tag, "PeerConnection dispose warning: ${t.message}")
        }
        peerConnection = null
        hasRemoteDescription = false
        iceRestartInProgress = false
        pendingRemoteOfferSdp = null
        pendingRemoteIceCandidates.clear()
        _remoteVideoTrack.value = null
        _iceConnectionState.value = PeerConnection.IceConnectionState.CLOSED
    }

    private fun disposeSessionInternal() {
        activeCallId = null
        activeIsVideo = false
        activeIsInitiator = false
        desiredMuted = false
        desiredCameraEnabled = true
        audioDeviceModule?.setMicrophoneMute(false)
        _localVideoTrack.value = null
        _remoteVideoTrack.value = null
        _iceConnectionState.value = PeerConnection.IceConnectionState.NEW

        disposePeerConnectionInternal()

        try {
            videoCapturer?.stopCapture()
        } catch (_: Throwable) {
        }
        try {
            videoCapturer?.dispose()
        } catch (_: Throwable) {
        }
        videoCapturer = null

        try {
            localVideoTrackInstance?.dispose()
        } catch (_: Throwable) {
        }
        localVideoTrackInstance = null

        try {
            videoSource?.dispose()
        } catch (_: Throwable) {
        }
        videoSource = null

        try {
            surfaceTextureHelper?.dispose()
        } catch (_: Throwable) {
        }
        surfaceTextureHelper = null

        try {
            localAudioTrackInstance?.dispose()
        } catch (_: Throwable) {
        }
        localAudioTrackInstance = null

        try {
            audioSource?.dispose()
        } catch (_: Throwable) {
        }
        audioSource = null

        Log.d(tag, "WebRTC call session disposed cleanly")
    }

    private open inner class SimpleSdpObserver(private val opName: String) : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {
            Log.e(tag, "$opName onCreateFailure: $error")
        }
        override fun onSetFailure(error: String?) {
            Log.e(tag, "$opName onSetFailure: $error")
        }
    }
}
