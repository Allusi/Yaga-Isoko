package com.example

import com.example.util.rtc.AdaptiveViewportTarget
import com.example.util.rtc.CallQualityRating
import com.example.util.rtc.CallTelemetrySummary
import com.example.util.rtc.CallTopologyMode
import com.example.util.rtc.DeviceCodecSupport
import com.example.util.rtc.DevicePerformanceTier
import com.example.util.rtc.IceRouteType
import com.example.util.rtc.NetworkAdaptiveVideoPolicy
import com.example.util.rtc.NetworkLinkTier
import com.example.util.rtc.PreviousStatsCounter
import com.example.util.rtc.RawRtcStatsEntry
import com.example.util.rtc.RtcSessionProvisioningParser
import com.example.util.rtc.SdpBitrateHints
import com.example.util.rtc.SdpCodecOrderer
import com.example.util.rtc.ThermalHeadroom
import com.example.util.rtc.VideoUsageContent
import com.example.util.rtc.WebRtcTelemetryCollector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebRtcArchitectureTest {

    private val sampleSdp = listOf(
        "v=0",
        "o=- 12345 2 IN IP4 127.0.0.1",
        "s=-",
        "t=0 0",
        "m=audio 9 UDP/TLS/RTP/SAVPF 111 0",
        "c=IN IP4 0.0.0.0",
        "a=rtpmap:111 opus/48000/2",
        "a=fmtp:111 minptime=10;useinbandfec=0",
        "a=rtpmap:0 PCMU/8000",
        "m=video 9 UDP/TLS/RTP/SAVPF 96 97 98 99 100 101 102",
        "c=IN IP4 0.0.0.0",
        "a=rtpmap:96 VP8/90000",
        "a=rtpmap:97 rtx/90000",
        "a=fmtp:97 apt=96",
        "a=rtpmap:98 VP9/90000",
        "a=rtpmap:99 AV1/90000",
        "a=rtpmap:100 H264/90000",
        "a=fmtp:100 level-asymmetry-allowed=1;packetization-mode=1;profile-level-id=42e01f",
        "a=rtpmap:101 rtx/90000",
        "a=fmtp:101 apt=100",
        "a=rtpmap:102 H265/90000"
    ).joinToString("\r\n")

    @Test
    fun `sdp normalizer prioritizes hardware H264 and strips software AV1 VP9 HEVC on constrained camera calls`() {
        val support = DeviceCodecSupport(
            hasHwH264 = true,
            hasHwVp8 = true,
            hasHwVp9 = false,
            hasHwAv1 = false,
            hasHwHevc = false
        )
        val result = SdpCodecOrderer.normalizeSdp(
            sdp = sampleSdp,
            support = support,
            content = VideoUsageContent.CAMERA_VIDEO,
            allowSoftwareHighComplexity = false,
            hints = SdpBitrateHints(
                minBitrateKbps = 150,
                startBitrateKbps = 350,
                maxBitrateKbps = 550,
                opusMaxAvgBitrateBps = 24_000
            )
        )

        val videoLine = result.lines().first { it.startsWith("m=video ") }
        val videoPts = videoLine.split(" ").drop(3)
        // Expected order: H264 (100) + its RTX (101), then VP8 (96) + its RTX (97). VP9/AV1/H265 removed.
        assertEquals(listOf("100", "101", "96", "97"), videoPts)
        assertFalse(result.contains("a=rtpmap:98 VP9"))
        assertFalse(result.contains("a=rtpmap:99 AV1"))
        assertFalse(result.contains("a=rtpmap:102 H265"))

        val h264Fmtp = result.lines().first { it.startsWith("a=fmtp:100 ") }
        assertTrue(h264Fmtp.contains("x-google-min-bitrate=150"))
        assertTrue(h264Fmtp.contains("x-google-start-bitrate=350"))
        assertTrue(h264Fmtp.contains("x-google-max-bitrate=550"))

        val audioLine = result.lines().first { it.startsWith("m=audio ") }
        assertTrue(audioLine.startsWith("m=audio 9 UDP/TLS/RTP/SAVPF 111"))
        val opusFmtp = result.lines().first { it.startsWith("a=fmtp:111 ") }
        assertTrue(opusFmtp.contains("useinbandfec=1"))
        assertTrue(opusFmtp.contains("usedtx=1"))
        assertTrue(opusFmtp.contains("maxaveragebitrate=24000"))
    }

    @Test
    fun `sdp normalizer prioritizes VP9 for screen sharing`() {
        val support = DeviceCodecSupport(
            hasHwH264 = true,
            hasHwVp8 = true,
            hasHwVp9 = true,
            hasHwAv1 = false,
            hasHwHevc = false
        )
        val result = SdpCodecOrderer.normalizeSdp(
            sdp = sampleSdp,
            support = support,
            content = VideoUsageContent.SCREEN_SHARE,
            allowSoftwareHighComplexity = false
        )

        val videoLine = result.lines().first { it.startsWith("m=video ") }
        val videoPts = videoLine.split(" ").drop(3)
        assertEquals("98", videoPts.first()) // VP9 first for screen text clarity
    }

    @Test
    fun `adaptive video policy scales resolution fps and simulcast layers to tile size network and thermal state`() {
        // 1. Hidden viewport drops to minimal 160x90@5fps
        val hidden = NetworkAdaptiveVideoPolicy.resolveCameraProfile(
            deviceTier = DevicePerformanceTier.HIGH_END,
            networkTier = NetworkLinkTier.HIGH_WIFI,
            thermal = ThermalHeadroom.NORMAL,
            viewport = AdaptiveViewportTarget(isVisible = false)
        )
        assertEquals("Hidden-160x90@5fps", hidden.label)
        assertEquals(160, hidden.width)
        assertEquals(5, hidden.maxFps)

        // 2. Small PiP viewport downscales even on fast Wi-Fi
        val pip = NetworkAdaptiveVideoPolicy.resolveCameraProfile(
            deviceTier = DevicePerformanceTier.MID_RANGE,
            networkTier = NetworkLinkTier.HIGH_WIFI,
            thermal = ThermalHeadroom.NORMAL,
            viewport = AdaptiveViewportTarget(widthPx = 300, heightPx = 420, isPiP = true, participantCount = 2)
        )
        assertEquals(320, pip.width)
        assertEquals(15, pip.maxFps)

        // 3. Constrained 3G forces 180p@15fps & disables simulcast
        val cellular3g = NetworkAdaptiveVideoPolicy.resolveCameraProfile(
            deviceTier = DevicePerformanceTier.MID_RANGE,
            networkTier = NetworkLinkTier.CONSTRAINED_3G,
            thermal = ThermalHeadroom.NORMAL,
            viewport = AdaptiveViewportTarget(widthPx = 1080, heightPx = 1920, isPiP = false, participantCount = 4)
        )
        assertEquals(320, cellular3g.width)
        assertEquals(1, cellular3g.simulcastLayerCount)
        assertEquals(20_000, cellular3g.opusMaxAvgBitrateBps)

        // 4. Mid-range 4G group call (5 peers) enables 2 simulcast layers (180p/360p)
        val group4g = NetworkAdaptiveVideoPolicy.resolveCameraProfile(
            deviceTier = DevicePerformanceTier.MID_RANGE,
            networkTier = NetworkLinkTier.BALANCED_4G,
            thermal = ThermalHeadroom.NORMAL,
            viewport = AdaptiveViewportTarget(widthPx = 900, heightPx = 900, isPiP = false, participantCount = 5)
        )
        assertEquals(640, group4g.width)
        assertEquals(2, group4g.simulcastLayerCount)

        // 5. Thermal severe throttling drops to 180p@15fps
        val hot = NetworkAdaptiveVideoPolicy.resolveCameraProfile(
            deviceTier = DevicePerformanceTier.HIGH_END,
            networkTier = NetworkLinkTier.HIGH_WIFI,
            thermal = ThermalHeadroom.HOT_THROTTLED,
            viewport = AdaptiveViewportTarget(widthPx = 1080, heightPx = 1920, isPiP = false, participantCount = 2)
        )
        assertEquals(320, hot.width)
        assertEquals(15, hot.maxFps)

        // 6. Camera + Screen Share concurrency guard on mid-range device
        val shareGuard = NetworkAdaptiveVideoPolicy.resolveCameraProfile(
            deviceTier = DevicePerformanceTier.MID_RANGE,
            networkTier = NetworkLinkTier.HIGH_WIFI,
            thermal = ThermalHeadroom.NORMAL,
            viewport = AdaptiveViewportTarget(widthPx = 1080, heightPx = 1920, isPiP = false, participantCount = 2),
            isScreenSharingAlongside = true
        )
        assertEquals("ShareGuard-320x180@15fps", shareGuard.label)

        val screenWifi = NetworkAdaptiveVideoPolicy.resolveScreenShareProfile(
            deviceTier = DevicePerformanceTier.MID_RANGE,
            networkTier = NetworkLinkTier.HIGH_WIFI,
            thermal = ThermalHeadroom.NORMAL
        )
        assertEquals(1280, screenWifi.width)
        assertEquals(12, screenWifi.maxFps)
    }

    @Test
    fun `rtc session provisioning parser decodes ephemeral TURN and LiveKit token with safe fallback`() {
        val raw = """
            {
              "sessionId": "sess_99",
              "roomName": "yaga_grp_42",
              "topology": "LIVEKIT_SFU",
              "turnProvider": "cloudflare_turn",
              "ttlSeconds": 1800,
              "liveKitUrl": "wss://livekit.example.com",
              "liveKitToken": "eyJhbGciOiJIUzI1NiJ9.token",
              "iceServers": [
                { "urls": ["stun:stun.cloudflare.com:3478"] },
                { "urls": ["turn:turn.cloudflare.com:3478?transport=udp", "turns:turn.cloudflare.com:5349?transport=tcp"], "username": "u123", "credential": "c456" }
              ]
            }
        """.trimIndent()

        val issuedAt = 1_000_000L
        val parsed = RtcSessionProvisioningParser.parseEdgeResponse(
            rawJson = raw,
            callId = "call_42",
            requestedTopology = CallTopologyMode.LIVEKIT_SFU,
            nowMs = issuedAt
        )

        assertNotNull(parsed)
        parsed!!
        assertEquals(CallTopologyMode.LIVEKIT_SFU, parsed.topologyMode)
        assertEquals("yaga_grp_42", parsed.roomName)
        assertTrue(parsed.hasRelayTurn())
        assertTrue(parsed.hasLiveKitCredentials())
        assertFalse(parsed.isFallbackDegraded)
        assertFalse(parsed.isExpiringSoon(nowMs = issuedAt + 100_000L, bufferMs = 120_000L))
        assertTrue(parsed.isExpiringSoon(nowMs = issuedAt + 1_750_000L, bufferMs = 120_000L))

        assertNull(RtcSessionProvisioningParser.parseEdgeResponse("", "c1", CallTopologyMode.DIRECT_P2P))

        val fallback = RtcSessionProvisioningParser.buildFallbackSession(
            callId = "c1",
            roomName = "yaga_c1",
            requestedTopology = CallTopologyMode.DIRECT_P2P,
            errorCode = "HTTP_404",
            statusMessage = "Not deployed"
        )
        assertTrue(fallback.isFallbackDegraded)
        assertFalse(fallback.hasRelayTurn())
        assertFalse(fallback.hasLiveKitCredentials())
        assertEquals(2, fallback.iceServers.size)
    }

    @Test
    fun `telemetry collector parses raw stats delta classifies quality and builds summary json`() {
        val prev = PreviousStatsCounter(
            timestampUs = 10_000_000.0,
            txBytes = 100_000L,
            rxBytes = 200_000L,
            rxPacketsLost = 2L,
            rxPacketsReceived = 500L,
            audioConcealedSamples = 100L,
            audioTotalSamples = 10_000L
        )

        val stats = mapOf(
            "local1" to RawRtcStatsEntry(
                id = "local1",
                type = "local-candidate",
                timestampUs = 13_000_000.0,
                members = mapOf("candidateType" to "relay")
            ),
            "remote1" to RawRtcStatsEntry(
                id = "remote1",
                type = "remote-candidate",
                timestampUs = 13_000_000.0,
                members = mapOf("candidateType" to "srflx")
            ),
            "cp1" to RawRtcStatsEntry(
                id = "cp1",
                type = "candidate-pair",
                timestampUs = 13_000_000.0,
                members = mapOf(
                    "state" to "succeeded",
                    "nominated" to true,
                    "currentRoundTripTime" to 0.048,
                    "availableOutgoingBitrate" to 720_000.0,
                    "localCandidateId" to "local1",
                    "remoteCandidateId" to "remote1"
                )
            ),
            "codecV" to RawRtcStatsEntry(
                id = "codecV",
                type = "codec",
                timestampUs = 13_000_000.0,
                members = mapOf("mimeType" to "video/H264")
            ),
            "outV" to RawRtcStatsEntry(
                id = "outV",
                type = "outbound-rtp",
                timestampUs = 13_000_000.0,
                members = mapOf(
                    "kind" to "video",
                    "bytesSent" to 250_000L,
                    "frameWidth" to 640,
                    "frameHeight" to 360,
                    "framesPerSecond" to 24,
                    "qualityLimitationReason" to "bandwidth",
                    "encoderImplementation" to "MediaCodec.c2.qti.avc.encoder",
                    "codecId" to "codecV"
                )
            ),
            "inV" to RawRtcStatsEntry(
                id = "inV",
                type = "inbound-rtp",
                timestampUs = 13_000_000.0,
                members = mapOf(
                    "kind" to "video",
                    "bytesReceived" to 500_000L,
                    "packetsLost" to 2L,
                    "packetsReceived" to 800L,
                    "jitter" to 0.012,
                    "frameWidth" to 640,
                    "frameHeight" to 360,
                    "framesPerSecond" to 24
                )
            ),
            "inA" to RawRtcStatsEntry(
                id = "inA",
                type = "inbound-rtp",
                timestampUs = 13_000_000.0,
                members = mapOf(
                    "kind" to "audio",
                    "bytesReceived" to 12_000L,
                    "packetsLost" to 0L,
                    "packetsReceived" to 150L,
                    "jitter" to 0.008,
                    "concealedSamples" to 145L,
                    "totalSamplesReceived" to 19_000L
                )
            )
        )

        val delta = WebRtcTelemetryCollector.parseRawStatsDelta(stats, prev)
        assertEquals(48, delta.rttMs)
        assertEquals(720, delta.availableBandwidthKbps)
        assertEquals(IceRouteType.RELAY_TURN, delta.iceRouteType)
        assertEquals("H264", delta.videoCodec)
        assertTrue(delta.isHardwareCodec)
        assertEquals("640x360", delta.txResolution)
        assertEquals(24, delta.txFps)
        assertEquals("bandwidth", delta.qualityLimitationReason)
        // txBytes delta = 150_000 bytes over 3s = 400 kbps
        assertEquals(400, delta.txBitrateKbps)
        assertEquals(0f, delta.packetLossPct, 0.01f)
        assertEquals(0.5f, delta.audioConcealmentPct, 0.05f)

        assertEquals(
            CallQualityRating.EXCELLENT,
            WebRtcTelemetryCollector.classifyCallQuality(48, 0.1f, 12f, 500, 400)
        )
        assertEquals(
            CallQualityRating.FAIR,
            WebRtcTelemetryCollector.classifyCallQuality(280, 1.5f, 20f, 300, 300)
        )
        assertEquals(
            CallQualityRating.POOR,
            WebRtcTelemetryCollector.classifyCallQuality(120, 7.0f, 20f, 300, 300)
        )

        val summary = CallTelemetrySummary(
            callId = "call_telemetry_1",
            topologyMode = CallTopologyMode.DIRECT_P2P.wireName,
            participantCount = 2,
            durationSeconds = 12,
            avgRttMs = delta.rttMs,
            maxRttMs = delta.rttMs,
            avgPacketLossPct = delta.packetLossPct,
            avgTxBitrateKbps = delta.txBitrateKbps,
            avgRxBitrateKbps = delta.rxBitrateKbps,
            iceRouteType = delta.iceRouteType.name,
            turnUsed = delta.iceRouteType == IceRouteType.RELAY_TURN,
            activeVideoCodec = delta.videoCodec,
            hardwareEncoderUsed = delta.isHardwareCodec,
            cpuLimitedSamples = 0,
            bwLimitedSamples = 1,
            maxThermalStatus = "NORMAL",
            peakMemoryPssMb = 140,
            screenShareUsed = false,
            qualityRating = CallQualityRating.EXCELLENT.name
        )
        val json = summary.toJson()
        assertEquals("call_telemetry_1", json.getString("call_id"))
        assertEquals("DIRECT_P2P", json.getString("topology_mode"))
        assertEquals(true, json.getBoolean("turn_used"))
        assertEquals(true, json.getBoolean("hw_encoder"))
        assertEquals(1, json.getInt("bw_limited_samples"))
    }
}
