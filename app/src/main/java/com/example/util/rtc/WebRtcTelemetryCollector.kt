package com.example.util.rtc

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.PowerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import org.webrtc.RTCStatsReport
import kotlin.math.roundToInt

enum class CallQualityRating(val label: String) {
    CONNECTING("Connecting"),
    EXCELLENT("Excellent"),
    GOOD("Good"),
    FAIR("Fair"),
    POOR("Poor")
}

enum class IceRouteType(val label: String) {
    HOST("P2P Direct"),
    PRFLX("P2P NAT"),
    SRFLX_STUN("STUN NAT"),
    RELAY_TURN("TURN Relay"),
    UNKNOWN("Detecting")
}

data class CallQualitySnapshot(
    val callId: String = "",
    val topologyMode: CallTopologyMode = CallTopologyMode.DIRECT_P2P,
    val rating: CallQualityRating = CallQualityRating.CONNECTING,
    val iceRouteType: IceRouteType = IceRouteType.UNKNOWN,
    val turnProvider: String = "none",
    val rttMs: Int = 0,
    val packetLossPct: Float = 0f,
    val jitterMs: Float = 0f,
    val availableBandwidthKbps: Int = 0,
    val txBitrateKbps: Int = 0,
    val rxBitrateKbps: Int = 0,
    val txFps: Int = 0,
    val rxFps: Int = 0,
    val txResolution: String = "--",
    val rxResolution: String = "--",
    val activeVideoCodec: String = "--",
    val isHardwareEncoder: Boolean = false,
    val activeAudioCodec: String = "opus",
    val qualityLimitationReason: String = "none",
    val audioConcealmentPct: Float = 0f,
    val thermalStatusLabel: String = "NORMAL",
    val memoryPssMb: Int = 0,
    val batteryPct: Int = -1,
    val targetProfileLabel: String = "Adaptive",
    val timestampMs: Long = System.currentTimeMillis()
)

data class CallTelemetrySummary(
    val callId: String,
    val topologyMode: String,
    val participantCount: Int,
    val durationSeconds: Int,
    val avgRttMs: Int,
    val maxRttMs: Int,
    val avgPacketLossPct: Float,
    val avgTxBitrateKbps: Int,
    val avgRxBitrateKbps: Int,
    val iceRouteType: String,
    val turnUsed: Boolean,
    val activeVideoCodec: String,
    val hardwareEncoderUsed: Boolean,
    val cpuLimitedSamples: Int,
    val bwLimitedSamples: Int,
    val maxThermalStatus: String,
    val peakMemoryPssMb: Int,
    val screenShareUsed: Boolean,
    val qualityRating: String,
    val recordedAtMs: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("call_id", callId)
        put("topology_mode", topologyMode)
        put("participant_count", participantCount)
        put("duration_seconds", durationSeconds)
        put("avg_rtt_ms", avgRttMs)
        put("max_rtt_ms", maxRttMs)
        put("avg_packet_loss_pct", avgPacketLossPct.toDouble())
        put("avg_tx_bitrate_kbps", avgTxBitrateKbps)
        put("avg_rx_bitrate_kbps", avgRxBitrateKbps)
        put("ice_route_type", iceRouteType)
        put("turn_used", turnUsed)
        put("video_codec", activeVideoCodec)
        put("hw_encoder", hardwareEncoderUsed)
        put("cpu_limited_samples", cpuLimitedSamples)
        put("bw_limited_samples", bwLimitedSamples)
        put("max_thermal_status", maxThermalStatus)
        put("peak_memory_pss_mb", peakMemoryPssMb)
        put("screen_share_used", screenShareUsed)
        put("quality_rating", qualityRating)
        put("recorded_at_ms", recordedAtMs)
    }
}

data class PreviousStatsCounter(
    val timestampUs: Double = 0.0,
    val txBytes: Long = 0L,
    val rxBytes: Long = 0L,
    val rxPacketsLost: Long = 0L,
    val rxPacketsReceived: Long = 0L,
    val audioConcealedSamples: Long = 0L,
    val audioTotalSamples: Long = 0L
)

data class ParsedRtcMetricsDelta(
    val nextCounter: PreviousStatsCounter,
    val rttMs: Int,
    val packetLossPct: Float,
    val jitterMs: Float,
    val availableBandwidthKbps: Int,
    val txBitrateKbps: Int,
    val rxBitrateKbps: Int,
    val txFps: Int,
    val rxFps: Int,
    val txResolution: String,
    val rxResolution: String,
    val videoCodec: String,
    val isHardwareCodec: Boolean,
    val audioCodec: String,
    val qualityLimitationReason: String,
    val iceRouteType: IceRouteType,
    val audioConcealmentPct: Float
)

/**
 * Computes client-side WebRTC QoE & device resource telemetry snapshots
 * every ~3 seconds from RTCStatsReport / LiveKit stats, classifying signal quality
 * and accumulating an aggregated session summary for Supabase telemetry ingestion.
 */
class WebRtcTelemetryCollector(private val context: Context) {

    private val _snapshot = MutableStateFlow(CallQualitySnapshot())
    val snapshot: StateFlow<CallQualitySnapshot> = _snapshot.asStateFlow()

    @Volatile
    private var prevCounter = PreviousStatsCounter()
    private val sampleLock = Any()

    private var activeCallId: String = ""
    private var topologyMode: CallTopologyMode = CallTopologyMode.DIRECT_P2P
    private var turnProvider: String = "none"
    private var targetProfileLabel: String = "Adaptive"
    private var participantCount: Int = 2
    private var screenShareUsed: Boolean = false
    private var sessionStartMs: Long = 0L

    private var sampleCount: Int = 0
    private var rttSum: Long = 0L
    private var maxRtt: Int = 0
    private var lossSum: Double = 0.0
    private var txKbpsSum: Long = 0L
    private var rxKbpsSum: Long = 0L
    private var cpuLimitedCount: Int = 0
    private var bwLimitedCount: Int = 0
    private var peakPssMb: Int = 0
    private var maxThermalRank: Int = 0
    private var maxThermalLabel: String = "NORMAL"

    fun beginSession(
        callId: String,
        topology: CallTopologyMode,
        turnProvider: String,
        profileLabel: String,
        participants: Int = 2
    ) {
        synchronized(sampleLock) {
            activeCallId = callId
            topologyMode = topology
            this.turnProvider = turnProvider
            targetProfileLabel = profileLabel
            participantCount = participants
            screenShareUsed = false
            sessionStartMs = System.currentTimeMillis()
            prevCounter = PreviousStatsCounter()
            sampleCount = 0
            rttSum = 0L
            maxRtt = 0
            lossSum = 0.0
            txKbpsSum = 0L
            rxKbpsSum = 0L
            cpuLimitedCount = 0
            bwLimitedCount = 0
            peakPssMb = 0
            maxThermalRank = 0
            maxThermalLabel = "NORMAL"
            _snapshot.value = CallQualitySnapshot(
                callId = callId,
                topologyMode = topology,
                rating = CallQualityRating.CONNECTING,
                turnProvider = turnProvider,
                targetProfileLabel = profileLabel
            )
        }
    }

    fun updateSessionContext(
        topology: CallTopologyMode? = null,
        turnProvider: String? = null,
        profileLabel: String? = null,
        participants: Int? = null,
        isScreenSharing: Boolean? = null
    ) {
        synchronized(sampleLock) {
            topology?.let { topologyMode = it }
            turnProvider?.let { this.turnProvider = it }
            profileLabel?.let { targetProfileLabel = it }
            participants?.let { participantCount = it }
            if (isScreenSharing == true) screenShareUsed = true
            _snapshot.value = _snapshot.value.copy(
                topologyMode = topologyMode,
                turnProvider = this.turnProvider,
                targetProfileLabel = targetProfileLabel
            )
        }
    }

    fun ingestWebRtcStatsReport(report: RTCStatsReport) {
        val rawStats = report.statsMap.mapValues { (_, stats) ->
            RawRtcStatsEntry(
                id = stats.id,
                type = stats.type,
                timestampUs = stats.timestampUs,
                members = stats.members
            )
        }
        ingestRawStatsMap(rawStats)
    }

    fun ingestRawStatsMap(statsMap: Map<String, RawRtcStatsEntry>) {
        if (statsMap.isEmpty()) return
        synchronized(sampleLock) {
            val delta = parseRawStatsDelta(statsMap, prevCounter)
            prevCounter = delta.nextCounter

            val vitals = readDeviceVitals(context)
            val rating = classifyCallQuality(
                rttMs = delta.rttMs,
                packetLossPct = delta.packetLossPct,
                jitterMs = delta.jitterMs,
                rxBitrateKbps = delta.rxBitrateKbps,
                txBitrateKbps = delta.txBitrateKbps
            )

            sampleCount++
            rttSum += delta.rttMs
            if (delta.rttMs > maxRtt) maxRtt = delta.rttMs
            lossSum += delta.packetLossPct
            txKbpsSum += delta.txBitrateKbps
            rxKbpsSum += delta.rxBitrateKbps
            if (delta.qualityLimitationReason.equals("cpu", ignoreCase = true)) cpuLimitedCount++
            if (delta.qualityLimitationReason.equals("bandwidth", ignoreCase = true)) bwLimitedCount++
            if (vitals.memoryPssMb > peakPssMb) peakPssMb = vitals.memoryPssMb
            if (vitals.thermalRank >= maxThermalRank) {
                maxThermalRank = vitals.thermalRank
                maxThermalLabel = vitals.thermalLabel
            }

            _snapshot.value = CallQualitySnapshot(
                callId = activeCallId,
                topologyMode = topologyMode,
                rating = rating,
                iceRouteType = delta.iceRouteType,
                turnProvider = turnProvider,
                rttMs = delta.rttMs,
                packetLossPct = delta.packetLossPct,
                jitterMs = delta.jitterMs,
                availableBandwidthKbps = delta.availableBandwidthKbps,
                txBitrateKbps = delta.txBitrateKbps,
                rxBitrateKbps = delta.rxBitrateKbps,
                txFps = delta.txFps,
                rxFps = delta.rxFps,
                txResolution = delta.txResolution,
                rxResolution = delta.rxResolution,
                activeVideoCodec = delta.videoCodec,
                isHardwareEncoder = delta.isHardwareCodec,
                activeAudioCodec = delta.audioCodec,
                qualityLimitationReason = delta.qualityLimitationReason,
                audioConcealmentPct = delta.audioConcealmentPct,
                thermalStatusLabel = vitals.thermalLabel,
                memoryPssMb = vitals.memoryPssMb,
                batteryPct = vitals.batteryPct,
                targetProfileLabel = targetProfileLabel,
                timestampMs = System.currentTimeMillis()
            )
        }
    }

    /**
     * Direct ingestion hook used by LiveKit SFU track/connection metrics.
     */
    fun ingestSfuSnapshot(
        rttMs: Int,
        packetLossPct: Float,
        jitterMs: Float,
        txBitrateKbps: Int,
        rxBitrateKbps: Int,
        txFps: Int,
        rxFps: Int,
        txResolution: String,
        rxResolution: String,
        videoCodec: String,
        isHardwareCodec: Boolean,
        iceRouteType: IceRouteType,
        qualityLimitationReason: String = "none"
    ) {
        synchronized(sampleLock) {
            val vitals = readDeviceVitals(context)
            val rating = classifyCallQuality(
                rttMs = rttMs,
                packetLossPct = packetLossPct,
                jitterMs = jitterMs,
                rxBitrateKbps = rxBitrateKbps,
                txBitrateKbps = txBitrateKbps
            )
            sampleCount++
            rttSum += rttMs
            if (rttMs > maxRtt) maxRtt = rttMs
            lossSum += packetLossPct
            txKbpsSum += txBitrateKbps
            rxKbpsSum += rxBitrateKbps
            if (qualityLimitationReason.equals("cpu", ignoreCase = true)) cpuLimitedCount++
            if (qualityLimitationReason.equals("bandwidth", ignoreCase = true)) bwLimitedCount++
            if (vitals.memoryPssMb > peakPssMb) peakPssMb = vitals.memoryPssMb
            if (vitals.thermalRank >= maxThermalRank) {
                maxThermalRank = vitals.thermalRank
                maxThermalLabel = vitals.thermalLabel
            }

            _snapshot.value = CallQualitySnapshot(
                callId = activeCallId,
                topologyMode = topologyMode,
                rating = rating,
                iceRouteType = iceRouteType,
                turnProvider = turnProvider,
                rttMs = rttMs,
                packetLossPct = packetLossPct,
                jitterMs = jitterMs,
                availableBandwidthKbps = (txBitrateKbps * 1.25f).roundToInt(),
                txBitrateKbps = txBitrateKbps,
                rxBitrateKbps = rxBitrateKbps,
                txFps = txFps,
                rxFps = rxFps,
                txResolution = txResolution,
                rxResolution = rxResolution,
                activeVideoCodec = videoCodec,
                isHardwareEncoder = isHardwareCodec,
                activeAudioCodec = "opus",
                qualityLimitationReason = qualityLimitationReason,
                audioConcealmentPct = 0f,
                thermalStatusLabel = vitals.thermalLabel,
                memoryPssMb = vitals.memoryPssMb,
                batteryPct = vitals.batteryPct,
                targetProfileLabel = targetProfileLabel,
                timestampMs = System.currentTimeMillis()
            )
        }
    }

    fun buildSessionSummary(durationSeconds: Int): CallTelemetrySummary? {
        synchronized(sampleLock) {
            if (activeCallId.isBlank()) return null
            val current = _snapshot.value
            val denom = sampleCount.coerceAtLeast(1)
            return CallTelemetrySummary(
                callId = activeCallId,
                topologyMode = topologyMode.wireName,
                participantCount = participantCount,
                durationSeconds = durationSeconds.coerceAtLeast(
                    ((System.currentTimeMillis() - sessionStartMs) / 1000L).toInt().coerceAtLeast(0)
                ),
                avgRttMs = (rttSum / denom).toInt(),
                maxRttMs = maxRtt,
                avgPacketLossPct = (lossSum / denom).toFloat(),
                avgTxBitrateKbps = (txKbpsSum / denom).toInt(),
                avgRxBitrateKbps = (rxKbpsSum / denom).toInt(),
                iceRouteType = current.iceRouteType.name,
                turnUsed = current.iceRouteType == IceRouteType.RELAY_TURN,
                activeVideoCodec = current.activeVideoCodec,
                hardwareEncoderUsed = current.isHardwareEncoder,
                cpuLimitedSamples = cpuLimitedCount,
                bwLimitedSamples = bwLimitedCount,
                maxThermalStatus = maxThermalLabel,
                peakMemoryPssMb = peakPssMb,
                screenShareUsed = screenShareUsed,
                qualityRating = current.rating.name
            )
        }
    }

    fun reset() {
        synchronized(sampleLock) {
            activeCallId = ""
            prevCounter = PreviousStatsCounter()
            _snapshot.value = CallQualitySnapshot()
        }
    }

    private data class DeviceVitals(
        val thermalRank: Int,
        val thermalLabel: String,
        val memoryPssMb: Int,
        val batteryPct: Int
    )

    private fun readDeviceVitals(ctx: Context): DeviceVitals {
        val (thermalRank, thermalLabel) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
                val status = pm?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE
                val label = when {
                    status >= PowerManager.THERMAL_STATUS_CRITICAL -> "CRITICAL"
                    status >= PowerManager.THERMAL_STATUS_SEVERE -> "SEVERE"
                    status == PowerManager.THERMAL_STATUS_MODERATE -> "MODERATE"
                    status == PowerManager.THERMAL_STATUS_LIGHT -> "LIGHT"
                    else -> "NORMAL"
                }
                status to label
            } catch (_: Throwable) {
                0 to "NORMAL"
            }
        } else {
            0 to "NORMAL"
        }

        val pssMb = try {
            val info = Debug.MemoryInfo()
            Debug.getMemoryInfo(info)
            (info.totalPss / 1024).coerceAtLeast(0)
        } catch (_: Throwable) {
            0
        }

        val batteryPct = try {
            val intent = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt() else -1
        } catch (_: Throwable) {
            -1
        }

        return DeviceVitals(
            thermalRank = thermalRank,
            thermalLabel = thermalLabel,
            memoryPssMb = pssMb,
            batteryPct = batteryPct
        )
    }

    companion object {
        fun classifyCallQuality(
            rttMs: Int,
            packetLossPct: Float,
            jitterMs: Float,
            rxBitrateKbps: Int,
            txBitrateKbps: Int
        ): CallQualityRating {
            if (rttMs <= 0 && txBitrateKbps <= 0 && rxBitrateKbps <= 0) {
                return CallQualityRating.CONNECTING
            }
            return when {
                packetLossPct > 5.5f || rttMs > 420 || jitterMs > 70f -> CallQualityRating.POOR
                packetLossPct > 2.2f || rttMs > 230 || jitterMs > 38f -> CallQualityRating.FAIR
                packetLossPct <= 0.6f && rttMs in 1..110 && jitterMs <= 20f -> CallQualityRating.EXCELLENT
                else -> CallQualityRating.GOOD
            }
        }

        fun parseRawStatsDelta(
            statsMap: Map<String, RawRtcStatsEntry>,
            prev: PreviousStatsCounter
        ): ParsedRtcMetricsDelta {
            var latestTs = prev.timestampUs
            var totalTxBytes = 0L
            var totalRxBytes = 0L
            var totalRxLost = 0L
            var totalRxReceived = 0L
            var txFps = 0
            var rxFps = 0
            var txRes = "--"
            var rxRes = "--"
            var videoCodec = "--"
            var isHwCodec = false
            var audioCodec = "opus"
            var limitation = "none"
            var rttMs = 0
            var bweKbps = 0
            var maxJitterMs = 0f
            var iceRoute = IceRouteType.UNKNOWN
            var audioConcealed = 0L
            var audioSamples = 0L

            for (entry in statsMap.values) {
                if (entry.timestampUs > latestTs) latestTs = entry.timestampUs
                val m = entry.members
                when (entry.type) {
                    "candidate-pair" -> {
                        val state = (m["state"] as? String).orEmpty()
                        val nominated = (m["nominated"] as? Boolean) == true
                        if (state == "succeeded" || nominated) {
                            val rttSec = (m["currentRoundTripTime"] as? Number)?.toDouble() ?: 0.0
                            if (rttSec > 0.0) {
                                rttMs = (rttSec * 1000.0).roundToInt()
                            }
                            val bweBps = (m["availableOutgoingBitrate"] as? Number)?.toDouble() ?: 0.0
                            if (bweBps > 0.0) {
                                bweKbps = (bweBps / 1000.0).roundToInt()
                            }
                            val localId = m["localCandidateId"] as? String
                            val remoteId = m["remoteCandidateId"] as? String
                            val localType = (statsMap[localId]?.members?.get("candidateType") as? String).orEmpty()
                            val remoteType = (statsMap[remoteId]?.members?.get("candidateType") as? String).orEmpty()
                            iceRoute = when {
                                localType.equals("relay", true) || remoteType.equals("relay", true) -> IceRouteType.RELAY_TURN
                                localType.equals("srflx", true) || remoteType.equals("srflx", true) -> IceRouteType.SRFLX_STUN
                                localType.equals("prflx", true) || remoteType.equals("prflx", true) -> IceRouteType.PRFLX
                                localType.equals("host", true) -> IceRouteType.HOST
                                else -> IceRouteType.UNKNOWN
                            }
                        }
                    }
                    "outbound-rtp" -> {
                        val kind = (m["kind"] as? String ?: m["mediaType"] as? String).orEmpty()
                        totalTxBytes += (m["bytesSent"] as? Number)?.toLong() ?: 0L
                        if (kind == "video") {
                            val w = (m["frameWidth"] as? Number)?.toInt() ?: 0
                            val h = (m["frameHeight"] as? Number)?.toInt() ?: 0
                            if (w > 0 && h > 0) txRes = "${w}x${h}"
                            val fps = (m["framesPerSecond"] as? Number)?.toInt() ?: 0
                            if (fps > txFps) txFps = fps
                            val reason = (m["qualityLimitationReason"] as? String).orEmpty()
                            if (reason.isNotBlank()) limitation = reason
                            val encImpl = (m["encoderImplementation"] as? String).orEmpty()
                            if (encImpl.isNotBlank()) {
                                isHwCodec = !encImpl.contains("libvpx", true) &&
                                    !encImpl.contains("openh264", true) &&
                                    !encImpl.contains("libaom", true) &&
                                    !encImpl.contains("c2.android", true)
                            }
                            val codecId = m["codecId"] as? String
                            val mime = (statsMap[codecId]?.members?.get("mimeType") as? String).orEmpty()
                            if (mime.contains("/")) {
                                videoCodec = mime.substringAfter("/").uppercase()
                            }
                        } else if (kind == "audio") {
                            val codecId = m["codecId"] as? String
                            val mime = (statsMap[codecId]?.members?.get("mimeType") as? String).orEmpty()
                            if (mime.contains("/")) {
                                audioCodec = mime.substringAfter("/").lowercase()
                            }
                        }
                    }
                    "inbound-rtp" -> {
                        val kind = (m["kind"] as? String ?: m["mediaType"] as? String).orEmpty()
                        totalRxBytes += (m["bytesReceived"] as? Number)?.toLong() ?: 0L
                        totalRxLost += (m["packetsLost"] as? Number)?.toLong() ?: 0L
                        totalRxReceived += (m["packetsReceived"] as? Number)?.toLong() ?: 0L
                        val jitterSec = (m["jitter"] as? Number)?.toFloat() ?: 0f
                        val jMs = jitterSec * 1000f
                        if (jMs > maxJitterMs) maxJitterMs = jMs
                        if (kind == "video") {
                            val w = (m["frameWidth"] as? Number)?.toInt() ?: 0
                            val h = (m["frameHeight"] as? Number)?.toInt() ?: 0
                            if (w > 0 && h > 0) rxRes = "${w}x${h}"
                            val fps = (m["framesPerSecond"] as? Number)?.toInt() ?: 0
                            if (fps > rxFps) rxFps = fps
                            if (videoCodec == "--") {
                                val codecId = m["codecId"] as? String
                                val mime = (statsMap[codecId]?.members?.get("mimeType") as? String).orEmpty()
                                if (mime.contains("/")) videoCodec = mime.substringAfter("/").uppercase()
                            }
                        } else if (kind == "audio") {
                            audioConcealed += (m["concealedSamples"] as? Number)?.toLong() ?: 0L
                            audioSamples += (m["totalSamplesReceived"] as? Number)?.toLong() ?: 0L
                        }
                    }
                }
            }

            val deltaSec = if (prev.timestampUs > 0.0 && latestTs > prev.timestampUs) {
                (latestTs - prev.timestampUs) / 1_000_000.0
            } else {
                0.0
            }

            val txKbps = if (deltaSec > 0.1 && totalTxBytes >= prev.txBytes) {
                (((totalTxBytes - prev.txBytes) * 8.0) / deltaSec / 1000.0).roundToInt()
            } else {
                0
            }
            val rxKbps = if (deltaSec > 0.1 && totalRxBytes >= prev.rxBytes) {
                (((totalRxBytes - prev.rxBytes) * 8.0) / deltaSec / 1000.0).roundToInt()
            } else {
                0
            }

            val lostDelta = (totalRxLost - prev.rxPacketsLost).coerceAtLeast(0L)
            val recvDelta = (totalRxReceived - prev.rxPacketsReceived).coerceAtLeast(0L)
            val totalPkts = lostDelta + recvDelta
            val lossPct = if (totalPkts > 0L) {
                ((lostDelta.toFloat() / totalPkts.toFloat()) * 100f).coerceIn(0f, 100f)
            } else {
                0f
            }

            val concDelta = (audioConcealed - prev.audioConcealedSamples).coerceAtLeast(0L)
            val sampDelta = (audioSamples - prev.audioTotalSamples).coerceAtLeast(0L)
            val concealmentPct = if (sampDelta > 0L) {
                ((concDelta.toFloat() / sampDelta.toFloat()) * 100f).coerceIn(0f, 100f)
            } else {
                0f
            }

            return ParsedRtcMetricsDelta(
                nextCounter = PreviousStatsCounter(
                    timestampUs = latestTs,
                    txBytes = totalTxBytes,
                    rxBytes = totalRxBytes,
                    rxPacketsLost = totalRxLost,
                    rxPacketsReceived = totalRxReceived,
                    audioConcealedSamples = audioConcealed,
                    audioTotalSamples = audioSamples
                ),
                rttMs = rttMs,
                packetLossPct = lossPct,
                jitterMs = maxJitterMs,
                availableBandwidthKbps = bweKbps,
                txBitrateKbps = txKbps,
                rxBitrateKbps = rxKbps,
                txFps = txFps,
                rxFps = rxFps,
                txResolution = txRes,
                rxResolution = rxRes,
                videoCodec = videoCodec,
                isHardwareCodec = isHwCodec,
                audioCodec = audioCodec,
                qualityLimitationReason = limitation,
                iceRouteType = iceRoute,
                audioConcealmentPct = concealmentPct
            )
        }
    }
}

data class RawRtcStatsEntry(
    val id: String,
    val type: String,
    val timestampUs: Double,
    val members: Map<String, Any>
)
