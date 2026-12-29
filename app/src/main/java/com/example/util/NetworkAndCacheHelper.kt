package com.example.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import coil.imageLoader
import java.io.File
import java.util.Locale

/**
 * Handles network capability inspection (Wi-Fi/unmetered detection for media auto-download
 * and Wi-Fi-only auto-backup) as well as real app cache measurement and cleanup.
 */
object NetworkAndCacheHelper {

    fun isOnWifiOrUnmetered(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        } catch (_: Exception) {
            false
        }
    }

    fun isNetworkConnected(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (_: Exception) {
            false
        }
    }

    fun shouldAutoDownloadMedia(
        context: Context,
        mediaUrl: String,
        policy: String
    ): Boolean {
        if (mediaUrl.isBlank()) return true
        // Local files/URIs are already on device and require no network transfer
        val isRemote = mediaUrl.startsWith("http://", ignoreCase = true) ||
            mediaUrl.startsWith("https://", ignoreCase = true)
        if (!isRemote) return true

        return when (policy) {
            "Never" -> false
            "Mobile Data + Wi-Fi" -> isNetworkConnected(context) || true // Allowed on both mobile data & Wi-Fi
            else -> isOnWifiOrUnmetered(context) // "Wi-Fi Only"
        }
    }

    fun getAppCacheSizeBytes(context: Context): Long {
        var total = 0L
        total += directorySize(context.cacheDir)
        total += directorySize(context.codeCacheDir)
        context.externalCacheDir?.let { total += directorySize(it) }
        try {
            val coilDiskSize = context.imageLoader.diskCache?.size ?: 0L
            // Coil diskCache usually lives inside cacheDir/image_cache, avoid double counting if already counted
            if (total == 0L && coilDiskSize > 0L) {
                total += coilDiskSize
            }
        } catch (_: Exception) {
            // Ignore in test environments where ImageLoader init is unavailable
        }
        return total
    }

    fun clearAppCache(context: Context): Long {
        val beforeBytes = getAppCacheSizeBytes(context)
        try {
            context.imageLoader.memoryCache?.clear()
            context.imageLoader.diskCache?.clear()
        } catch (_: Exception) {
            // Safe fallback in Robolectric/headless contexts
        }
        deleteChildrenRecursively(context.cacheDir)
        deleteChildrenRecursively(context.codeCacheDir)
        context.externalCacheDir?.let { deleteChildrenRecursively(it) }
        val afterBytes = getAppCacheSizeBytes(context)
        return (beforeBytes - afterBytes).coerceAtLeast(0L)
    }

    fun formatBytes(bytes: Long): String {
        return when {
            bytes <= 0L -> "0 KB"
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> "${(bytes / 1024.0).toInt().coerceAtLeast(1)} KB"
            else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }

    private fun directorySize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        var size = 0L
        val children = dir.listFiles() ?: return 0L
        for (child in children) {
            size += if (child.isDirectory) directorySize(child) else child.length()
        }
        return size
    }

    private fun deleteChildrenRecursively(dir: File?) {
        if (dir == null || !dir.exists() || !dir.isDirectory) return
        val children = dir.listFiles() ?: return
        for (child in children) {
            if (child.isDirectory) {
                deleteChildrenRecursively(child)
            }
            try {
                child.delete()
            } catch (_: Exception) {
                // Continue best-effort deletion
            }
        }
    }
}
