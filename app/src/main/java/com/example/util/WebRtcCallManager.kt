package com.example.util

import android.content.Context
import android.util.Log
import org.webrtc.*

class WebRtcCallManager(private val context: Context) {
    private val TAG = "WebRtcCallManager"
    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioTrack: AudioTrack? = null
    private var videoTrack: VideoTrack? = null

    init {
        initPeerConnectionFactory()
    }

    private fun initPeerConnectionFactory() {
        try {
            val initializationOptions = PeerConnectionFactory.InitializationOptions.builder(context)
                .setEnableInternalTracer(true)
                .createInitializationOptions()
            PeerConnectionFactory.initialize(initializationOptions)

            val options = PeerConnectionFactory.Options()
            factory = PeerConnectionFactory.builder()
                .setOptions(options)
                .createPeerConnectionFactory()
            Log.d(TAG, "PeerConnectionFactory initialized successfully for WebRTC calling system")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize PeerConnectionFactory", e)
        }
    }

    fun createPeerConnection(
        observer: PeerConnection.Observer,
        onIceConnectionStateChanged: (PeerConnection.IceConnectionState) -> Unit
    ): PeerConnection? {
        val iceServers = listOf(
            PeerConnection.IceServer("stun:stun.l.google.com:19302"),
            PeerConnection.IceServer("stun:stun1.l.google.com:19302"),
            PeerConnection.IceServer("stun:stun.stunprotocol.org:3478"),
            PeerConnection.IceServer("turn:openrelay.metered.ca:80", "openrelayproject", "openrelayproject")
        )

        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            iceTransportsType = PeerConnection.IceTransportsType.ALL
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        val extendedObserver = object : PeerConnection.Observer by observer {
            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                observer.onIceConnectionChange(newState)
                if (newState != null) {
                    Log.d(TAG, "ICE Connection State changed: $newState")
                    onIceConnectionStateChanged(newState)
                    if (newState == PeerConnection.IceConnectionState.DISCONNECTED || newState == PeerConnection.IceConnectionState.FAILED) {
                        Log.w(TAG, "Network connectivity unstable. WebRTC falling back to P2P relaying / reconnecting.")
                    }
                }
            }
        }

        peerConnection = factory?.createPeerConnection(rtcConfig, extendedObserver)
        return peerConnection
    }

    fun setMuted(muted: Boolean) {
        audioTrack?.setEnabled(!muted)
    }

    fun setCameraEnabled(enabled: Boolean) {
        videoTrack?.setEnabled(enabled)
    }

    fun release() {
        try {
            peerConnection?.dispose()
            factory?.dispose()
            Log.d(TAG, "WebRtcCallManager released")
        } catch (e: Exception) {
            Log.e(TAG, "Error releasing WebRtcCallManager", e)
        }
    }
}
