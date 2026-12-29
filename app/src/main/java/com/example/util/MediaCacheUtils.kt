package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.Locale

sealed class MediaTransferState {
    data object Idle : MediaTransferState()
    data class Uploading(
        val progress: Float,
        val bytesSent: Long,
        val totalBytes: Long
    ) : MediaTransferState()

    data class Downloading(
        val progress: Float,
        val bytesRead: Long,
        val totalBytes: Long
    ) : MediaTransferState()

    data class Completed(
        val localPath: String
    ) : MediaTransferState()

    data class Failed(
        val reason: String,
        val isUpload: Boolean
    ) : MediaTransferState()
}

data class VideoMetadataInfo(
    val thumbnail: Bitmap?,
    val durationMs: Long,
    val width: Int = 0,
    val height: Int = 0
)

object MediaCacheUtils {

    private val videoMetaCache = object : LruCache<String, VideoMetadataInfo>(24) {}

    fun getMediaCacheDir(context: Context): File {
        return File(context.cacheDir, "yaga_media").apply {
            if (!exists()) mkdirs()
        }
    }

    fun sanitizeStorageFileName(rawName: String, fallbackExt: String = "bin"): String {
        val trimmed = rawName.trim().ifBlank { "media_${System.currentTimeMillis()}.$fallbackExt" }
        val dotIndex = trimmed.lastIndexOf('.')
        val basePart = if (dotIndex > 0) trimmed.substring(0, dotIndex) else trimmed
        val extPart = if (dotIndex in 1 until trimmed.length - 1) {
            trimmed.substring(dotIndex + 1).replace(Regex("[^A-Za-z0-9]"), "").take(10)
        } else {
            fallbackExt
        }
        val cleanBase = basePart
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(64)
            .ifBlank { "media_${System.currentTimeMillis()}" }
        val finalExt = extPart.ifBlank { fallbackExt }.lowercase(Locale.US)
        return "$cleanBase.$finalExt"
    }

    fun detectMimeType(fileNameOrUrl: String, mediaType: String = ""): String {
        val clean = fileNameOrUrl.substringBefore('?').substringBefore('#').lowercase(Locale.US)
        val ext = clean.substringAfterLast('.', "")
        val byExt = when (ext) {
            "mp4", "m4v" -> "video/mp4"
            "mov" -> "video/quicktime"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "3gp" -> "video/3gpp"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "m4a" -> "audio/mp4"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "ogg", "opus" -> "audio/ogg"
            "pdf" -> "application/pdf"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xls" -> "application/vnd.ms-excel"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "ppt" -> "application/vnd.ms-powerpoint"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "txt", "log" -> "text/plain"
            "csv" -> "text/csv"
            "json" -> "application/json"
            "zip" -> "application/zip"
            "apk" -> "application/vnd.android.package-archive"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        }
        if (!byExt.isNullOrBlank()) return byExt
        return when (mediaType.uppercase(Locale.US)) {
            "IMAGE", "PRODUCT" -> "image/jpeg"
            "VIDEO" -> "video/mp4"
            "AUDIO" -> "audio/mp4"
            else -> "application/octet-stream"
        }
    }

    fun extractExtension(fileNameOrUrl: String, mediaType: String = ""): String {
        val clean = fileNameOrUrl.substringBefore('?').substringBefore('#')
        val candidate = clean.substringAfterLast('/', clean).substringAfterLast('.', "")
            .replace(Regex("[^A-Za-z0-9]"), "")
            .lowercase(Locale.US)
        if (candidate.length in 2..6) return candidate
        return when (mediaType.uppercase(Locale.US)) {
            "VIDEO" -> "mp4"
            "IMAGE", "PRODUCT" -> "jpg"
            "AUDIO" -> "m4a"
            else -> "bin"
        }
    }

    fun getCacheFileForRemoteUrl(
        context: Context,
        remoteUrl: String,
        preferredName: String? = null,
        mediaType: String = ""
    ): File {
        val ext = extractExtension(preferredName?.takeIf { it.contains('.') } ?: remoteUrl, mediaType)
        val hash = sha256Short(remoteUrl)
        val safeBase = preferredName
            ?.substringBeforeLast('.')
            ?.replace(Regex("[^A-Za-z0-9._-]"), "_")
            ?.take(28)
            ?.trim('_')
            ?.ifBlank { "media" }
            ?: "media"
        return File(getMediaCacheDir(context), "${hash}_${safeBase}.$ext")
    }

    fun resolveLocalOrCachedFile(
        context: Context,
        mediaUrl: String,
        preferredName: String? = null,
        mediaType: String = ""
    ): File? {
        if (mediaUrl.isBlank()) return null
        if (!mediaUrl.startsWith("http://", ignoreCase = true) &&
            !mediaUrl.startsWith("https://", ignoreCase = true) &&
            !mediaUrl.startsWith("content://", ignoreCase = true)
        ) {
            val direct = File(mediaUrl)
            if (direct.exists() && direct.length() > 0L) return direct
            return null
        }
        if (mediaUrl.startsWith("http", ignoreCase = true)) {
            val hashedPrefix = sha256Short(mediaUrl)
            val exact = getCacheFileForRemoteUrl(context, mediaUrl, preferredName, mediaType)
            if (exact.exists() && exact.length() > 0L) return exact
            // Also check any cached file matching the URL hash in case preferredName varied
            val matchByHash = getMediaCacheDir(context).listFiles()?.firstOrNull {
                it.isFile && it.length() > 0L && it.name.startsWith("${hashedPrefix}_")
            }
            if (matchByHash != null) return matchByHash
        }
        return null
    }

    fun mirrorLocalFileToUrlCache(
        context: Context,
        localFile: File,
        remoteUrl: String,
        mediaType: String = ""
    ): File? {
        if (!localFile.exists() || localFile.length() <= 0L || !remoteUrl.startsWith("http", ignoreCase = true)) {
            return null
        }
        return try {
            val target = getCacheFileForRemoteUrl(context, remoteUrl, localFile.name, mediaType)
            if (!target.exists() || target.length() != localFile.length()) {
                localFile.copyTo(target, overwrite = true)
            }
            target
        } catch (_: Exception) {
            null
        }
    }

    fun formatBytes(bytes: Long): String {
        return when {
            bytes <= 0L -> "0 KB"
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> "${(bytes / 1024.0).toInt().coerceAtLeast(1)} KB"
            else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }

    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return "0:00"
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    suspend fun extractVideoMetadata(
        context: Context,
        sourcePathOrUrl: String
    ): VideoMetadataInfo? = withContext(Dispatchers.IO) {
        if (sourcePathOrUrl.isBlank()) return@withContext null
        videoMetaCache.get(sourcePathOrUrl)?.let { return@withContext it }

        // Prefer cached local file before attempting remote metadata retrieval
        val resolved = resolveLocalOrCachedFile(context, sourcePathOrUrl, mediaType = "VIDEO")
        val targetPath = resolved?.absolutePath ?: sourcePathOrUrl
        videoMetaCache.get(targetPath)?.let { return@withContext it }

        // Avoid blocking slow HTTP metadata fetches if not yet downloaded locally
        if (targetPath.startsWith("http", ignoreCase = true)) {
            return@withContext null
        }

        val retriever = MediaMetadataRetriever()
        return@withContext try {
            if (targetPath.startsWith("content://", ignoreCase = true)) {
                retriever.setDataSource(context, Uri.parse(targetPath))
            } else {
                retriever.setDataSource(targetPath)
            }
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val rawFrame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
            val scaledFrame = rawFrame?.let { bmp ->
                val maxDim = 640
                if (bmp.width > maxDim || bmp.height > maxDim) {
                    val ratio = minOf(maxDim.toFloat() / bmp.width, maxDim.toFloat() / bmp.height)
                    val w = (bmp.width * ratio).toInt().coerceAtLeast(1)
                    val h = (bmp.height * ratio).toInt().coerceAtLeast(1)
                    Bitmap.createScaledBitmap(bmp, w, h, true).also {
                        if (it !== bmp) bmp.recycle()
                    }
                } else {
                    bmp
                }
            }
            val info = VideoMetadataInfo(
                thumbnail = scaledFrame,
                durationMs = durationMs,
                width = width,
                height = height
            )
            videoMetaCache.put(sourcePathOrUrl, info)
            if (targetPath != sourcePathOrUrl) {
                videoMetaCache.put(targetPath, info)
            }
            info
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    fun getUriForLocalFile(context: Context, file: File): Uri {
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun openFileWithSystemViewer(context: Context, file: File, mimeType: String): Boolean {
        return try {
            val contentUri = getUriForLocalFile(context, file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Open with"))
            true
        } catch (_: Exception) {
            Toast.makeText(context, "No app found to open ${file.extension.uppercase()} files", Toast.LENGTH_SHORT).show()
            false
        }
    }

    fun shareFileWithSystem(context: Context, file: File, mimeType: String): Boolean {
        return try {
            val contentUri = getUriForLocalFile(context, file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share ${file.name}"))
            true
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to share file", Toast.LENGTH_SHORT).show()
            false
        }
    }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.take(10).joinToString("") { "%02x".format(it) }
    }
}
