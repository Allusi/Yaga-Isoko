package com.example.util.rtc

import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.PeerConnection

enum class CallTopologyMode(val wireName: String) {
    DIRECT_P2P("DIRECT_P2P"),
    LIVEKIT_SFU("LIVEKIT_SFU")
}

data class ProvisionedIceServer(
    val urls: List<String>,
    val username: String? = null,
    val credential: String? = null
) {
    fun isTurnRelay(): Boolean = urls.any {
        it.startsWith("turn:", ignoreCase = true) || it.startsWith("turns:", ignoreCase = true)
    }

    fun toWebRtcIceServer(): PeerConnection.IceServer? {
        val cleanUrls = urls.map { it.trim() }.filter { it.isNotBlank() }
        if (cleanUrls.isEmpty()) return null
        val builder = PeerConnection.IceServer.builder(cleanUrls)
        if (!username.isNullOrBlank()) {
            builder.setUsername(username)
        }
        if (!credential.isNullOrBlank()) {
            builder.setPassword(credential)
        }
        return builder.createIceServer()
    }
}

data class ProvisionedRtcSession(
    val sessionId: String,
    val callId: String,
    val roomName: String,
    val topologyMode: CallTopologyMode,
    val iceServers: List<ProvisionedIceServer>,
    val liveKitUrl: String? = null,
    val liveKitToken: String? = null,
    val turnProvider: String = "none",
    val ttlSeconds: Int = 3600,
    val issuedAtMs: Long = System.currentTimeMillis(),
    val isFallbackDegraded: Boolean = false,
    val errorCode: String? = null,
    val statusMessage: String? = null
) {
    val expiresAtMs: Long
        get() = issuedAtMs + (ttlSeconds.coerceAtLeast(60) * 1000L)

    fun isExpiringSoon(nowMs: Long = System.currentTimeMillis(), bufferMs: Long = 120_000L): Boolean {
        return (nowMs + bufferMs) >= expiresAtMs
    }

    fun hasRelayTurn(): Boolean = iceServers.any { it.isTurnRelay() }

    fun hasLiveKitCredentials(): Boolean = !liveKitUrl.isNullOrBlank() && !liveKitToken.isNullOrBlank()

    fun toWebRtcIceServers(): List<PeerConnection.IceServer> {
        return iceServers.mapNotNull { it.toWebRtcIceServer() }
    }
}

object RtcSessionProvisioningParser {

    /**
     * Minimal regional STUN-only fallback used ONLY when the Edge Function
     * (`provision-rtc-session`) is unreachable or not deployed yet.
     * Never ships hardcoded static public TURN credentials in client code.
     */
    val STUN_ONLY_FALLBACK_SERVERS: List<ProvisionedIceServer> = listOf(
        ProvisionedIceServer(urls = listOf("stun:stun.l.google.com:19302")),
        ProvisionedIceServer(urls = listOf("stun:stun.cloudflare.com:3478"))
    )

    fun parseEdgeResponse(
        rawJson: String,
        callId: String,
        requestedTopology: CallTopologyMode,
        nowMs: Long = System.currentTimeMillis()
    ): ProvisionedRtcSession? {
        if (rawJson.isBlank()) return null
        return try {
            val root = JSONObject(rawJson)
            val parsedIce = parseIceServers(root.optJSONArray("iceServers"))
            val iceServers = if (parsedIce.isNotEmpty()) parsedIce else STUN_ONLY_FALLBACK_SERVERS

            val liveKitObj = root.optJSONObject("livekit")
            val liveKitUrl = (root.optString("liveKitUrl", "").ifBlank {
                root.optString("livekitUrl", "").ifBlank {
                    liveKitObj?.optString("url", "").orEmpty()
                }
            }).takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }

            val liveKitToken = (root.optString("liveKitToken", "").ifBlank {
                root.optString("livekitToken", "").ifBlank {
                    liveKitObj?.optString("token", "").orEmpty()
                }
            }).takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }

            val modeStr = root.optString("topology", root.optString("topologyMode", requestedTopology.wireName))
            val mode = if (modeStr.equals("LIVEKIT_SFU", ignoreCase = true) || modeStr.equals("SFU", ignoreCase = true)) {
                CallTopologyMode.LIVEKIT_SFU
            } else {
                requestedTopology
            }

            val ttl = root.optInt("ttlSeconds", root.optInt("ttl", 3600)).coerceIn(60, 86_400)
            val turnProvider = root.optString("turnProvider", if (parsedIce.any { it.isTurnRelay() }) "ephemeral_turn" else "stun_only")
            val roomName = root.optString("roomName", "yaga_call_$callId").ifBlank { "yaga_call_$callId" }
            val sessionId = root.optString("sessionId", callId).ifBlank { callId }

            ProvisionedRtcSession(
                sessionId = sessionId,
                callId = callId,
                roomName = roomName,
                topologyMode = mode,
                iceServers = iceServers,
                liveKitUrl = liveKitUrl,
                liveKitToken = liveKitToken,
                turnProvider = turnProvider,
                ttlSeconds = ttl,
                issuedAtMs = nowMs,
                isFallbackDegraded = parsedIce.none { it.isTurnRelay() },
                statusMessage = root.optString("warning", "").takeIf { it.isNotBlank() }
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun buildFallbackSession(
        callId: String,
        roomName: String,
        requestedTopology: CallTopologyMode,
        errorCode: String,
        statusMessage: String,
        nowMs: Long = System.currentTimeMillis()
    ): ProvisionedRtcSession {
        return ProvisionedRtcSession(
            sessionId = callId,
            callId = callId,
            roomName = roomName,
            topologyMode = requestedTopology,
            iceServers = STUN_ONLY_FALLBACK_SERVERS,
            liveKitUrl = null,
            liveKitToken = null,
            turnProvider = "stun_only_fallback",
            ttlSeconds = 300,
            issuedAtMs = nowMs,
            isFallbackDegraded = true,
            errorCode = errorCode,
            statusMessage = statusMessage
        )
    }

    private fun parseIceServers(arr: JSONArray?): List<ProvisionedIceServer> {
        if (arr == null || arr.length() == 0) return emptyList()
        val result = mutableListOf<ProvisionedIceServer>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val urls = mutableListOf<String>()
            val urlsArray = obj.optJSONArray("urls")
            if (urlsArray != null) {
                for (j in 0 until urlsArray.length()) {
                    urlsArray.optString(j).trim().takeIf { it.isNotBlank() }?.let { urls.add(it) }
                }
            } else {
                val single = obj.optString("urls", obj.optString("url", "")).trim()
                if (single.isNotBlank()) urls.add(single)
            }
            if (urls.isNotEmpty()) {
                val username = obj.optString("username", "").takeIf { it.isNotBlank() && !it.equals("null", true) }
                val credential = obj.optString("credential", "").takeIf { it.isNotBlank() && !it.equals("null", true) }
                result.add(ProvisionedIceServer(urls = urls, username = username, credential = credential))
            }
        }
        return result
    }
}
