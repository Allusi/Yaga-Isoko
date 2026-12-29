package com.example.util.rtc

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.PowerManager
import org.webrtc.RtpParameters

enum class DevicePerformanceTier {
    LOW_END,
    MID_RANGE,
    HIGH_END
}

enum class NetworkLinkTier {
    OFFLINE,
    DATA_SAVER,
    CONSTRAINED_3G,
    BALANCED_4G,
    HIGH_WIFI
}

enum class ThermalHeadroom {
    NORMAL,
    WARM,
    HOT_THROTTLED
}

data class AdaptiveViewportTarget(
    val widthPx: Int = 720,
    val heightPx: Int = 1280,
    val isPiP: Boolean = false,
    val isVisible: Boolean = true,
    val participantCount: Int = 2
)

data class AdaptiveMediaProfile(
    val width: Int,
    val height: Int,
    val maxFps: Int,
    val minBitrateBps: Int,
    val startBitrateBps: Int,
    val maxBitrateBps: Int,
    val degradationPreference: RtpParameters.DegradationPreference,
    val simulcastLayerCount: Int,
    val opusMaxAvgBitrateBps: Int,
    val allowSoftwareHighComplexityCodecs: Boolean,
    val label: String
) {
    fun toSdpBitrateHints(): SdpBitrateHints = SdpBitrateHints(
        minBitrateKbps = (minBitrateBps / 1000).coerceAtLeast(60),
        startBitrateKbps = (startBitrateBps / 1000).coerceAtLeast(120),
        maxBitrateKbps = (maxBitrateBps / 1000).coerceAtLeast(180),
        opusMaxAvgBitrateBps = opusMaxAvgBitrateBps
    )
}

/**
 * Computes conservative, viewport- and hardware-aware capture & encoding profiles
 * tuned for mid/low-end Android hardware over real 3G/4G/Wi-Fi networks.
 */
object NetworkAdaptiveVideoPolicy {

    fun detectDeviceTier(context: Context): DevicePerformanceTier {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            val totalGb = memInfo.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
            val cores = Runtime.getRuntime().availableProcessors()
            when {
                totalGb <= 3.2 || cores <= 4 -> DevicePerformanceTier.LOW_END
                totalGb <= 6.2 -> DevicePerformanceTier.MID_RANGE
                else -> DevicePerformanceTier.HIGH_END
            }
        } catch (_: Throwable) {
            DevicePerformanceTier.MID_RANGE
        }
    }

    fun detectNetworkTier(context: Context): NetworkLinkTier {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return NetworkLinkTier.BALANCED_4G
            val network = cm.activeNetwork ?: return NetworkLinkTier.OFFLINE
            val caps = cm.getNetworkCapabilities(network) ?: return NetworkLinkTier.OFFLINE
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                return NetworkLinkTier.OFFLINE
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                cm.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
            ) {
                return NetworkLinkTier.DATA_SAVER
            }

            val isWifiOrWired = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            val upKbps = caps.linkUpstreamBandwidthKbps
            val downKbps = caps.linkDownstreamBandwidthKbps

            when {
                isWifiOrWired -> {
                    if (upKbps in 1..900 || downKbps in 1..1_800) {
                        NetworkLinkTier.BALANCED_4G
                    } else {
                        NetworkLinkTier.HIGH_WIFI
                    }
                }
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> {
                    if (upKbps in 1..1_200 || downKbps in 1..2_800) {
                        NetworkLinkTier.CONSTRAINED_3G
                    } else {
                        NetworkLinkTier.BALANCED_4G
                    }
                }
                else -> NetworkLinkTier.BALANCED_4G
            }
        } catch (_: Throwable) {
            NetworkLinkTier.BALANCED_4G
        }
    }

    fun detectThermalHeadroom(context: Context): ThermalHeadroom {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return ThermalHeadroom.NORMAL
        return try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                ?: return ThermalHeadroom.NORMAL
            when {
                pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE -> ThermalHeadroom.HOT_THROTTLED
                pm.currentThermalStatus == PowerManager.THERMAL_STATUS_MODERATE -> ThermalHeadroom.WARM
                else -> ThermalHeadroom.NORMAL
            }
        } catch (_: Throwable) {
            ThermalHeadroom.NORMAL
        }
    }

    fun resolveCameraProfile(
        deviceTier: DevicePerformanceTier,
        networkTier: NetworkLinkTier,
        thermal: ThermalHeadroom,
        viewport: AdaptiveViewportTarget,
        isScreenSharingAlongside: Boolean = false
    ): AdaptiveMediaProfile {
        if (!viewport.isVisible) {
            return AdaptiveMediaProfile(
                width = 160,
                height = 90,
                maxFps = 5,
                minBitrateBps = 45_000,
                startBitrateBps = 75_000,
                maxBitrateBps = 110_000,
                degradationPreference = RtpParameters.DegradationPreference.MAINTAIN_FRAMERATE,
                simulcastLayerCount = 1,
                opusMaxAvgBitrateBps = 20_000,
                allowSoftwareHighComplexityCodecs = false,
                label = "Hidden-160x90@5fps"
            )
        }

        // Camera + screen share concurrency guard on mid/low-end hardware:
        // drop camera encoder footprint to small PiP budget so MediaProjection stays crisp & cool.
        if (isScreenSharingAlongside && deviceTier != DevicePerformanceTier.HIGH_END) {
            return AdaptiveMediaProfile(
                width = 320,
                height = 180,
                maxFps = 15,
                minBitrateBps = 80_000,
                startBitrateBps = 120_000,
                maxBitrateBps = 180_000,
                degradationPreference = RtpParameters.DegradationPreference.MAINTAIN_FRAMERATE,
                simulcastLayerCount = 1,
                opusMaxAvgBitrateBps = 24_000,
                allowSoftwareHighComplexityCodecs = false,
                label = "ShareGuard-320x180@15fps"
            )
        }

        val maxTileDimen = maxOf(viewport.widthPx, viewport.heightPx)
        val tinyTile = viewport.isPiP || maxTileDimen in 1..420
        val mediumTile = viewport.participantCount >= 3 || maxTileDimen in 421..760

        // Rank ceiling levels: 0 = 180p@15, 1 = 360p@24, 2 = 540p@24, 3 = 720p@30
        var level = when (networkTier) {
            NetworkLinkTier.OFFLINE, NetworkLinkTier.DATA_SAVER, NetworkLinkTier.CONSTRAINED_3G -> 0
            NetworkLinkTier.BALANCED_4G -> 1
            NetworkLinkTier.HIGH_WIFI -> if (deviceTier == DevicePerformanceTier.HIGH_END) 3 else 2
        }

        if (deviceTier == DevicePerformanceTier.LOW_END) {
            level = minOf(level, 1)
        } else if (deviceTier == DevicePerformanceTier.MID_RANGE) {
            level = minOf(level, 2)
        }

        if (thermal == ThermalHeadroom.WARM) {
            level = (level - 1).coerceAtLeast(0)
        } else if (thermal == ThermalHeadroom.HOT_THROTTLED) {
            level = 0
        }

        if (tinyTile) {
            level = 0
        } else if (mediumTile) {
            level = minOf(level, 1)
        }

        if (isScreenSharingAlongside) {
            level = minOf(level, 1)
        }

        val simulcastCount = when {
            viewport.participantCount < 3 -> 1
            networkTier == NetworkLinkTier.CONSTRAINED_3G || networkTier == NetworkLinkTier.DATA_SAVER -> 1
            deviceTier == DevicePerformanceTier.LOW_END -> 2
            level >= 2 -> 3
            else -> 2
        }

        val allowSwComplex = deviceTier == DevicePerformanceTier.HIGH_END && thermal == ThermalHeadroom.NORMAL

        return when (level) {
            0 -> AdaptiveMediaProfile(
                width = 320,
                height = 180,
                maxFps = 15,
                minBitrateBps = 75_000,
                startBitrateBps = 135_000,
                maxBitrateBps = 220_000,
                degradationPreference = RtpParameters.DegradationPreference.MAINTAIN_FRAMERATE,
                simulcastLayerCount = simulcastCount,
                opusMaxAvgBitrateBps = if (networkTier == NetworkLinkTier.CONSTRAINED_3G) 20_000 else 24_000,
                allowSoftwareHighComplexityCodecs = false,
                label = "320x180@15fps"
            )
            1 -> AdaptiveMediaProfile(
                width = 640,
                height = 360,
                maxFps = 24,
                minBitrateBps = 160_000,
                startBitrateBps = 350_000,
                maxBitrateBps = 550_000,
                degradationPreference = RtpParameters.DegradationPreference.MAINTAIN_FRAMERATE,
                simulcastLayerCount = simulcastCount,
                opusMaxAvgBitrateBps = 28_000,
                allowSoftwareHighComplexityCodecs = false,
                label = "640x360@24fps"
            )
            2 -> AdaptiveMediaProfile(
                width = 960,
                height = 540,
                maxFps = 24,
                minBitrateBps = 250_000,
                startBitrateBps = 550_000,
                maxBitrateBps = 950_000,
                degradationPreference = RtpParameters.DegradationPreference.BALANCED,
                simulcastLayerCount = simulcastCount,
                opusMaxAvgBitrateBps = 32_000,
                allowSoftwareHighComplexityCodecs = allowSwComplex,
                label = "960x540@24fps"
            )
            else -> AdaptiveMediaProfile(
                width = 1280,
                height = 720,
                maxFps = 30,
                minBitrateBps = 350_000,
                startBitrateBps = 800_000,
                maxBitrateBps = 1_400_000,
                degradationPreference = RtpParameters.DegradationPreference.BALANCED,
                simulcastLayerCount = simulcastCount,
                opusMaxAvgBitrateBps = 32_000,
                allowSoftwareHighComplexityCodecs = allowSwComplex,
                label = "1280x720@30fps"
            )
        }
    }

    fun resolveScreenShareProfile(
        deviceTier: DevicePerformanceTier,
        networkTier: NetworkLinkTier,
        thermal: ThermalHeadroom
    ): AdaptiveMediaProfile {
        val constrained = networkTier == NetworkLinkTier.CONSTRAINED_3G ||
            networkTier == NetworkLinkTier.DATA_SAVER ||
            thermal == ThermalHeadroom.HOT_THROTTLED ||
            deviceTier == DevicePerformanceTier.LOW_END

        return if (constrained) {
            AdaptiveMediaProfile(
                width = 960,
                height = 540,
                maxFps = 5,
                minBitrateBps = 180_000,
                startBitrateBps = 350_000,
                maxBitrateBps = 550_000,
                degradationPreference = RtpParameters.DegradationPreference.MAINTAIN_RESOLUTION,
                simulcastLayerCount = 1,
                opusMaxAvgBitrateBps = 24_000,
                allowSoftwareHighComplexityCodecs = false,
                label = "Screen-540p@5fps"
            )
        } else {
            AdaptiveMediaProfile(
                width = 1280,
                height = 720,
                maxFps = if (networkTier == NetworkLinkTier.HIGH_WIFI && thermal == ThermalHeadroom.NORMAL) 12 else 8,
                minBitrateBps = 250_000,
                startBitrateBps = 650_000,
                maxBitrateBps = if (networkTier == NetworkLinkTier.HIGH_WIFI) 1_100_000 else 800_000,
                degradationPreference = RtpParameters.DegradationPreference.MAINTAIN_RESOLUTION,
                simulcastLayerCount = 2,
                opusMaxAvgBitrateBps = 32_000,
                allowSoftwareHighComplexityCodecs = deviceTier != DevicePerformanceTier.LOW_END,
                label = if (networkTier == NetworkLinkTier.HIGH_WIFI) "Screen-720p@12fps" else "Screen-720p@8fps"
            )
        }
    }
}
