package com.example.util.rtc

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build
import android.util.Log
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpCapabilities

enum class VideoUsageContent {
    CAMERA_VIDEO,
    SCREEN_SHARE
}

data class DeviceCodecSupport(
    val hasHwH264: Boolean,
    val hasHwVp8: Boolean,
    val hasHwVp9: Boolean,
    val hasHwAv1: Boolean,
    val hasHwHevc: Boolean,
    val hwEncoders: List<String> = emptyList(),
    val swEncoders: List<String> = emptyList()
) {
    fun preferredVideoCodecSummary(content: VideoUsageContent): String {
        return when (content) {
            VideoUsageContent.CAMERA_VIDEO -> when {
                hasHwH264 -> "H264 (HW)"
                hasHwVp8 -> "VP8 (HW)"
                hasHwVp9 -> "VP9 (HW)"
                else -> "VP8 (SW)"
            }
            VideoUsageContent.SCREEN_SHARE -> when {
                hasHwVp9 -> "VP9 (HW)"
                hasHwVp8 -> "VP8 (HW)"
                hasHwH264 -> "H264 (HW)"
                else -> "VP8 (SW)"
            }
        }
    }
}

data class SdpBitrateHints(
    val minBitrateKbps: Int = 120,
    val startBitrateKbps: Int = 320,
    val maxBitrateKbps: Int = 900,
    val opusMaxAvgBitrateBps: Int = 28_000
)

/**
 * Inspects real Android MediaCodec hardware acceleration capabilities and drives
 * intentional codec selection/filtering via [RtpTransceiver.setCodecPreferences]
 * plus defensive SDP payload reordering and fmtp parameter normalization.
 */
object CodecCapabilityProfiler {
    private const val TAG = "CodecCapabilityProfiler"

    fun detectDeviceCodecSupport(): DeviceCodecSupport {
        val hwEncoders = mutableListOf<String>()
        val swEncoders = mutableListOf<String>()
        var hwH264 = false
        var hwVp8 = false
        var hwVp9 = false
        var hwAv1 = false
        var hwHevc = false

        try {
            val codecInfos = MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos
            for (info in codecInfos) {
                if (!info.isEncoder) continue
                val isHardware = isHardwareCodec(info)
                val targetList = if (isHardware) hwEncoders else swEncoders
                for (type in info.supportedTypes) {
                    when {
                        type.equals("video/avc", ignoreCase = true) -> {
                            targetList.add("${info.name}:H264")
                            if (isHardware) hwH264 = true
                        }
                        type.equals("video/x-vnd.on2.vp8", ignoreCase = true) -> {
                            targetList.add("${info.name}:VP8")
                            if (isHardware) hwVp8 = true
                        }
                        type.equals("video/x-vnd.on2.vp9", ignoreCase = true) -> {
                            targetList.add("${info.name}:VP9")
                            if (isHardware) hwVp9 = true
                        }
                        type.equals("video/av01", ignoreCase = true) -> {
                            targetList.add("${info.name}:AV1")
                            if (isHardware) hwAv1 = true
                        }
                        type.equals("video/hevc", ignoreCase = true) -> {
                            targetList.add("${info.name}:HEVC")
                            if (isHardware) hwHevc = true
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to query MediaCodecList, using conservative defaults: ${t.message}")
        }

        return DeviceCodecSupport(
            hasHwH264 = hwH264,
            hasHwVp8 = hwVp8,
            hasHwVp9 = hwVp9,
            hasHwAv1 = hwAv1,
            hasHwHevc = hwHevc,
            hwEncoders = hwEncoders.distinct(),
            swEncoders = swEncoders.distinct()
        )
    }

    internal fun isHardwareCodec(info: MediaCodecInfo): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return info.isHardwareAccelerated
        }
        val lower = info.name.lowercase()
        return !lower.startsWith("c2.android.") &&
            !lower.startsWith("omx.google.") &&
            !lower.contains(".sw.")
    }

    fun applyTransceiverCodecPreferences(
        peerConnection: PeerConnection?,
        factory: PeerConnectionFactory?,
        support: DeviceCodecSupport,
        content: VideoUsageContent,
        allowSoftwareHighComplexity: Boolean
    ) {
        val pc = peerConnection ?: return
        val pcFactory = factory ?: return
        try {
            val videoCaps = pcFactory.getRtpSenderCapabilities(MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO)?.codecs.orEmpty()
            val audioCaps = pcFactory.getRtpSenderCapabilities(MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO)?.codecs.orEmpty()

            val orderedVideo = orderVideoCodecCapabilities(
                available = videoCaps,
                support = support,
                content = content,
                allowSoftwareHighComplexity = allowSoftwareHighComplexity
            )
            val orderedAudio = orderAudioCodecCapabilities(audioCaps)

            for (transceiver in pc.transceivers) {
                when (transceiver.mediaType) {
                    MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO -> {
                        if (orderedVideo.isNotEmpty()) {
                            transceiver.setCodecPreferences(orderedVideo)
                        }
                    }
                    MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO -> {
                        if (orderedAudio.isNotEmpty()) {
                            transceiver.setCodecPreferences(orderedAudio)
                        }
                    }
                    else -> Unit
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "setCodecPreferences skipped/fallback: ${t.message}")
        }
    }

    fun orderVideoCodecCapabilities(
        available: List<RtpCapabilities.CodecCapability>,
        support: DeviceCodecSupport,
        content: VideoUsageContent,
        allowSoftwareHighComplexity: Boolean
    ): List<RtpCapabilities.CodecCapability> {
        if (available.isEmpty()) return emptyList()

        val filtered = available.filter { cap ->
            val name = cap.name.uppercase()
            when (name) {
                "AV1", "AV1X" -> support.hasHwAv1 || (allowSoftwareHighComplexity && content == VideoUsageContent.SCREEN_SHARE)
                "VP9" -> support.hasHwVp9 || allowSoftwareHighComplexity || content == VideoUsageContent.SCREEN_SHARE
                "H265", "HEVC" -> false // Disabled until cross-peer Safari/Android compatibility is explicitly negotiated
                else -> true
            }
        }.ifEmpty { available }

        val ranked = filtered.sortedWith(
            compareBy<RtpCapabilities.CodecCapability> { codecRank(it.name, it.parameters, support, content) }
                .thenBy { it.preferredPayloadType ?: Int.MAX_VALUE }
        )

        // Ensure essential auxiliary codecs (RTX/RED/ULPFEC) stay enabled for NACK recovery
        val mediaOnly = ranked.filterNot { isAuxiliaryCodec(it.name) }
        val auxOnly = ranked.filter { isAuxiliaryCodec(it.name) }
        return if (mediaOnly.isNotEmpty()) mediaOnly + auxOnly else available
    }

    fun orderAudioCodecCapabilities(
        available: List<RtpCapabilities.CodecCapability>
    ): List<RtpCapabilities.CodecCapability> {
        if (available.isEmpty()) return emptyList()
        return available.sortedWith(
            compareBy<RtpCapabilities.CodecCapability> { cap ->
                when (cap.name.lowercase()) {
                    "opus" -> 0
                    "telephone-event" -> 10
                    "cn" -> 11
                    else -> 20
                }
            }
        )
    }

    private fun isAuxiliaryCodec(name: String): Boolean {
        val upper = name.uppercase()
        return upper == "RTX" || upper == "RED" || upper == "ULPFEC" || upper == "FLEXFEC-03"
    }

    private fun codecRank(
        codecName: String,
        params: Map<String, String>?,
        support: DeviceCodecSupport,
        content: VideoUsageContent
    ): Int {
        val upper = codecName.uppercase()
        if (isAuxiliaryCodec(upper)) return 900

        val profileLevel = params?.get("profile-level-id")?.lowercase().orEmpty()
        val isConstrainedBaseline = profileLevel.startsWith("42e0")

        return when (content) {
            VideoUsageContent.CAMERA_VIDEO -> when (upper) {
                "H264" -> when {
                    support.hasHwH264 && isConstrainedBaseline -> 0
                    support.hasHwH264 -> 1
                    else -> 4
                }
                "VP8" -> if (support.hasHwVp8) 2 else 3
                "VP9" -> if (support.hasHwVp9) 5 else 8
                "AV1", "AV1X" -> if (support.hasHwAv1) 6 else 12
                else -> 50
            }
            VideoUsageContent.SCREEN_SHARE -> when (upper) {
                "VP9" -> if (support.hasHwVp9) 0 else 2
                "VP8" -> if (support.hasHwVp8) 1 else 3
                "H264" -> if (support.hasHwH264) 4 else 6
                "AV1", "AV1X" -> if (support.hasHwAv1) 5 else 10
                else -> 50
            }
        }
    }
}

/**
 * Pure Kotlin SDP post-processor for ordering codecs consistently on `m=audio`/`m=video` lines,
 * pruning SW-heavy high-complexity codecs on constrained devices, and enforcing Opus FEC/DTX
 * plus initial bitrate hints in `a=fmtp`.
 */
object SdpCodecOrderer {

    fun normalizeSdp(
        sdp: String,
        support: DeviceCodecSupport,
        content: VideoUsageContent,
        allowSoftwareHighComplexity: Boolean,
        hints: SdpBitrateHints = SdpBitrateHints()
    ): String {
        if (sdp.isBlank()) return sdp
        val usesCrLf = sdp.contains("\r\n")
        val separator = if (usesCrLf) "\r\n" else "\n"
        val rawLines = sdp.split("\r\n", "\n").toMutableList()

        val mediaSections = findMediaSections(rawLines)
        if (mediaSections.isEmpty()) return sdp

        val output = mutableListOf<String>()
        var cursor = 0
        for (section in mediaSections) {
            while (cursor < section.startIdx) {
                output.add(rawLines[cursor++])
            }
            val sectionLines = rawLines.subList(section.startIdx, section.endIdx)
            val rewritten = when (section.mediaType) {
                "video" -> normalizeVideoSection(
                    lines = sectionLines,
                    support = support,
                    content = content,
                    allowSoftwareHighComplexity = allowSoftwareHighComplexity,
                    hints = hints
                )
                "audio" -> normalizeAudioSection(
                    lines = sectionLines,
                    hints = hints
                )
                else -> sectionLines
            }
            output.addAll(rewritten)
            cursor = section.endIdx
        }
        while (cursor < rawLines.size) {
            output.add(rawLines[cursor++])
        }

        return output.joinToString(separator)
    }

    private data class MediaSection(
        val mediaType: String,
        val startIdx: Int,
        val endIdx: Int
    )

    private fun findMediaSections(lines: List<String>): List<MediaSection> {
        val starts = mutableListOf<Pair<Int, String>>()
        lines.forEachIndexed { idx, line ->
            if (line.startsWith("m=")) {
                val type = line.removePrefix("m=").substringBefore(" ").lowercase()
                starts.add(idx to type)
            }
        }
        return starts.mapIndexed { i, (start, type) ->
            val end = if (i + 1 < starts.size) starts[i + 1].first else lines.size
            MediaSection(type, start, end)
        }
    }

    private fun normalizeAudioSection(
        lines: List<String>,
        hints: SdpBitrateHints
    ): List<String> {
        if (lines.isEmpty()) return lines
        val mParts = lines.first().split(" ").filter { it.isNotBlank() }
        if (mParts.size <= 3) return lines

        val codecByPt = parseRtpmap(lines)
        val opusPts = mutableListOf<String>()
        val otherPts = mutableListOf<String>()
        for (pt in mParts.drop(3)) {
            if (codecByPt[pt]?.equals("opus", ignoreCase = true) == true) {
                opusPts.add(pt)
            } else {
                otherPts.add(pt)
            }
        }

        val updated = lines.toMutableList()
        if (opusPts.isNotEmpty()) {
            updated[0] = (mParts.take(3) + opusPts + otherPts).joinToString(" ")
            for (pt in opusPts) {
                upsertFmtpParams(
                    lines = updated,
                    payloadType = pt,
                    params = linkedMapOf(
                        "useinbandfec" to "1",
                        "usedtx" to "1",
                        "stereo" to "0",
                        "sprop-stereo" to "0",
                        "maxaveragebitrate" to hints.opusMaxAvgBitrateBps.coerceIn(16_000, 48_000).toString()
                    )
                )
            }
        }
        return updated
    }

    private fun normalizeVideoSection(
        lines: List<String>,
        support: DeviceCodecSupport,
        content: VideoUsageContent,
        allowSoftwareHighComplexity: Boolean,
        hints: SdpBitrateHints
    ): List<String> {
        if (lines.isEmpty()) return lines
        val mParts = lines.first().split(" ").filter { it.isNotBlank() }
        if (mParts.size <= 3) return lines

        val codecByPt = parseRtpmap(lines)
        val fmtpByPt = parseFmtp(lines)
        val rtxToApt = parseRtxApt(fmtpByPt)

        val primaryMediaPts = mParts.drop(3).filter { pt ->
            val name = codecByPt[pt]?.uppercase().orEmpty()
            name.isNotBlank() && name != "RTX" && name != "RED" && name != "ULPFEC" && name != "FLEXFEC-03"
        }

        val allowedMediaPts = primaryMediaPts.filter { pt ->
            val name = codecByPt[pt]?.uppercase().orEmpty()
            when (name) {
                "AV1", "AV1X" -> support.hasHwAv1 || (allowSoftwareHighComplexity && content == VideoUsageContent.SCREEN_SHARE)
                "VP9" -> support.hasHwVp9 || allowSoftwareHighComplexity || content == VideoUsageContent.SCREEN_SHARE
                "H265", "HEVC" -> false
                else -> true
            }
        }.ifEmpty { primaryMediaPts }

        val rankedMediaPts = allowedMediaPts.sortedWith(
            compareBy<String> { pt ->
                videoSdpRank(
                    codecName = codecByPt[pt].orEmpty(),
                    fmtpRaw = fmtpByPt[pt].orEmpty(),
                    support = support,
                    content = content
                )
            }
        )

        val keptMediaSet = rankedMediaPts.toSet()
        val orderedPts = mutableListOf<String>()
        for (pt in rankedMediaPts) {
            orderedPts.add(pt)
            rtxToApt.entries.firstOrNull { it.value == pt }?.key?.let { rtxPt ->
                orderedPts.add(rtxPt)
            }
        }
        for (pt in mParts.drop(3)) {
            val name = codecByPt[pt]?.uppercase().orEmpty()
            if ((name == "RED" || name == "ULPFEC" || name == "FLEXFEC-03") && !orderedPts.contains(pt)) {
                orderedPts.add(pt)
            } else if (name == "RTX") {
                val apt = rtxToApt[pt]
                if (apt != null && keptMediaSet.contains(apt) && !orderedPts.contains(pt)) {
                    orderedPts.add(pt)
                }
            }
        }

        val removedPts = mParts.drop(3).filter { !orderedPts.contains(it) }.toSet()
        val updated = lines.filterNot { line ->
            val pt = extractAttrPayloadType(line)
            pt != null && removedPts.contains(pt)
        }.toMutableList()

        if (updated.isNotEmpty() && orderedPts.isNotEmpty()) {
            updated[0] = (mParts.take(3) + orderedPts).joinToString(" ")
        }

        val topPrimaryPt = rankedMediaPts.firstOrNull()
        if (topPrimaryPt != null) {
            upsertFmtpParams(
                lines = updated,
                payloadType = topPrimaryPt,
                params = linkedMapOf(
                    "x-google-min-bitrate" to hints.minBitrateKbps.toString(),
                    "x-google-start-bitrate" to hints.startBitrateKbps.toString(),
                    "x-google-max-bitrate" to hints.maxBitrateKbps.toString()
                )
            )
        }
        return updated
    }

    private fun videoSdpRank(
        codecName: String,
        fmtpRaw: String,
        support: DeviceCodecSupport,
        content: VideoUsageContent
    ): Int {
        val upper = codecName.uppercase()
        val constrainedH264 = fmtpRaw.contains("profile-level-id=42e0", ignoreCase = true)
        return when (content) {
            VideoUsageContent.CAMERA_VIDEO -> when (upper) {
                "H264" -> when {
                    support.hasHwH264 && constrainedH264 -> 0
                    support.hasHwH264 -> 1
                    else -> 4
                }
                "VP8" -> if (support.hasHwVp8) 2 else 3
                "VP9" -> if (support.hasHwVp9) 5 else 8
                "AV1", "AV1X" -> if (support.hasHwAv1) 6 else 12
                else -> 50
            }
            VideoUsageContent.SCREEN_SHARE -> when (upper) {
                "VP9" -> if (support.hasHwVp9) 0 else 2
                "VP8" -> if (support.hasHwVp8) 1 else 3
                "H264" -> if (support.hasHwH264) 4 else 6
                "AV1", "AV1X" -> if (support.hasHwAv1) 5 else 10
                else -> 50
            }
        }
    }

    private fun parseRtpmap(lines: List<String>): Map<String, String> {
        val map = mutableMapOf<String, String>()
        for (line in lines) {
            if (line.startsWith("a=rtpmap:")) {
                val rest = line.removePrefix("a=rtpmap:")
                val pt = rest.substringBefore(" ").trim()
                val codec = rest.substringAfter(" ", "").substringBefore("/").trim()
                if (pt.isNotBlank() && codec.isNotBlank()) {
                    map[pt] = codec
                }
            }
        }
        return map
    }

    private fun parseFmtp(lines: List<String>): Map<String, String> {
        val map = mutableMapOf<String, String>()
        for (line in lines) {
            if (line.startsWith("a=fmtp:")) {
                val rest = line.removePrefix("a=fmtp:")
                val pt = rest.substringBefore(" ").trim()
                val params = rest.substringAfter(" ", "").trim()
                if (pt.isNotBlank()) {
                    map[pt] = params
                }
            }
        }
        return map
    }

    private fun parseRtxApt(fmtpByPt: Map<String, String>): Map<String, String> {
        val result = mutableMapOf<String, String>()
        for ((pt, raw) in fmtpByPt) {
            val apt = raw.split(";")
                .map { it.trim() }
                .firstOrNull { it.startsWith("apt=", ignoreCase = true) }
                ?.substringAfter("=")
                ?.trim()
            if (!apt.isNullOrBlank()) {
                result[pt] = apt
            }
        }
        return result
    }

    private fun extractAttrPayloadType(line: String): String? {
        return when {
            line.startsWith("a=rtpmap:") -> line.removePrefix("a=rtpmap:").substringBefore(" ").trim()
            line.startsWith("a=fmtp:") -> line.removePrefix("a=fmtp:").substringBefore(" ").trim()
            line.startsWith("a=rtcp-fb:") -> line.removePrefix("a=rtcp-fb:").substringBefore(" ").trim()
            else -> null
        }?.takeIf { it.isNotBlank() && it != "*" }
    }

    private fun upsertFmtpParams(
        lines: MutableList<String>,
        payloadType: String,
        params: Map<String, String>
    ) {
        val prefix = "a=fmtp:$payloadType "
        val existingIdx = lines.indexOfFirst { it.startsWith(prefix) }
        if (existingIdx >= 0) {
            val currentBody = lines[existingIdx].removePrefix(prefix).trim()
            val merged = LinkedHashMap<String, String>()
            val bareFlags = mutableListOf<String>()
            if (currentBody.isNotBlank()) {
                for (token in currentBody.split(";")) {
                    val trimmed = token.trim()
                    if (trimmed.isBlank()) continue
                    if (trimmed.contains("=")) {
                        val k = trimmed.substringBefore("=").trim()
                        val v = trimmed.substringAfter("=").trim()
                        merged[k] = v
                    } else {
                        bareFlags.add(trimmed)
                    }
                }
            }
            for ((k, v) in params) {
                merged[k] = v
            }
            val formatted = (bareFlags + merged.entries.map { "${it.key}=${it.value}" }).joinToString(";")
            lines[existingIdx] = "$prefix$formatted"
        } else {
            val rtpmapIdx = lines.indexOfFirst { it.startsWith("a=rtpmap:$payloadType ") }
            val formatted = params.entries.joinToString(";") { "${it.key}=${it.value}" }
            val insertAt = if (rtpmapIdx >= 0) rtpmapIdx + 1 else lines.size
            lines.add(insertAt, "$prefix$formatted")
        }
    }
}
