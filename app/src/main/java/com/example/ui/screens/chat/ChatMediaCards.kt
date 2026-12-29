package com.example.ui.screens.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entity.MessageEntity
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.LocalAppStrings
import com.example.util.MediaCacheUtils
import com.example.util.MediaTransferState
import com.example.util.VideoMetadataInfo
import java.io.File
import java.util.Locale

@Composable
private fun MediaShimmerBackground(
    modifier: Modifier = Modifier,
    baseColor: Color = Color(0xFF17221E),
    highlightColor: Color = Color(0xFF283A33)
) {
    val transition = rememberInfiniteTransition(label = "media_shimmer")
    val shift by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_shift"
    )
    Box(
        modifier = modifier.background(
            Brush.linearGradient(
                colors = listOf(baseColor, highlightColor, baseColor),
                start = Offset(shift, 0f),
                end = Offset(shift + 320f, 320f)
            )
        )
    )
}

@Composable
private fun MediaTransferRingOverlay(
    isUpload: Boolean,
    progress: Float,
    bytesTransferred: Long,
    totalBytes: Long,
    onCancel: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val clampedProgress = progress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = if (clampedProgress > 0.02f) clampedProgress else 0.04f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "transfer_ring_progress"
    )
    val pulseTransition = rememberInfiniteTransition(label = "ring_pulse")
    val indeterminatePulse by pulseTransition.animateFloat(
        initialValue = 0.65f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )
    val hasKnownTotal = totalBytes > 0L
    val pct = (clampedProgress * 100).toInt().coerceIn(0, 100)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.58f))
            ) {
                if (hasKnownTotal && clampedProgress > 0.01f) {
                    CircularProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier.size(56.dp),
                        color = EmeraldPrimary,
                        trackColor = Color.White.copy(alpha = 0.22f),
                        strokeWidth = 3.5.dp,
                        strokeCap = StrokeCap.Round
                    )
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(56.dp),
                        color = EmeraldPrimary.copy(alpha = indeterminatePulse),
                        trackColor = Color.White.copy(alpha = 0.22f),
                        strokeWidth = 3.5.dp,
                        strokeCap = StrokeCap.Round
                    )
                }

                if (onCancel != null && isUpload) {
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cancel Upload",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = if (isUpload) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        if (hasKnownTotal) {
                            Text(
                                text = "$pct%",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.Black.copy(alpha = 0.72f),
                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.18f))
            ) {
                val labelText = when {
                    hasKnownTotal && bytesTransferred > 0L -> {
                        val verb = if (isUpload) "Uploading" else "Downloading"
                        "$verb $pct% · ${MediaCacheUtils.formatBytes(bytesTransferred)} / ${MediaCacheUtils.formatBytes(totalBytes)}"
                    }
                    hasKnownTotal -> {
                        val verb = if (isUpload) "Preparing upload" else "Starting download"
                        "$verb · ${MediaCacheUtils.formatBytes(totalBytes)}"
                    }
                    else -> if (isUpload) "Uploading..." else "Downloading..."
                }
                Text(
                    text = labelText,
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        if (hasKnownTotal) {
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.5.dp),
                color = EmeraldPrimary,
                trackColor = Color.White.copy(alpha = 0.2f)
            )
        } else {
            LinearProgressIndicator(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.5.dp),
                color = EmeraldPrimary,
                trackColor = Color.White.copy(alpha = 0.2f)
            )
        }
    }
}

@Composable
fun ChatVideoMessageCard(
    message: MessageEntity,
    isOutgoing: Boolean,
    allowMediaLoad: Boolean,
    mediaAutoDownload: String,
    bubbleTextColor: Color,
    transferState: MediaTransferState?,
    onManualDownloadApproved: () -> Unit,
    onRetryUpload: () -> Unit,
    onCancelUpload: () -> Unit,
    onDownloadMedia: (url: String, type: String, fileName: String?) -> Unit,
    onVideoClick: (String) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current

    val isStatusSending = isOutgoing && (message.status == "SENDING" || message.status == "PENDING")
    val isUploading = transferState is MediaTransferState.Uploading || (isStatusSending && transferState !is MediaTransferState.Failed)
    val isDownloading = transferState is MediaTransferState.Downloading
    val isFailed = (isOutgoing && message.status == "FAILED") || transferState is MediaTransferState.Failed

    val cachedFile = remember(message.mediaUrl, transferState) {
        MediaCacheUtils.resolveLocalOrCachedFile(context, message.mediaUrl, mediaType = "VIDEO")
    }
    val isRemoteUrl = message.mediaUrl.startsWith("http", ignoreCase = true)

    // Auto-download incoming videos when policy permits and not yet cached locally
    LaunchedEffect(message.messageId, message.mediaUrl, allowMediaLoad, cachedFile) {
        if (!isOutgoing && allowMediaLoad && isRemoteUrl && cachedFile == null && transferState == null) {
            onDownloadMedia(message.mediaUrl, "VIDEO", null)
        }
    }

    val localSourcePath = cachedFile?.absolutePath ?: message.mediaUrl.takeIf { !it.startsWith("http") }
    var videoMeta by remember(localSourcePath) { mutableStateOf<VideoMetadataInfo?>(null) }
    LaunchedEffect(localSourcePath) {
        if (!localSourcePath.isNullOrBlank()) {
            videoMeta = MediaCacheUtils.extractVideoMetadata(context, localSourcePath)
        }
    }

    val fileSizeText = remember(cachedFile, localSourcePath) {
        val len = cachedFile?.length()
            ?: localSourcePath?.let { runCatching { File(it).length() }.getOrDefault(0L) }
            ?: 0L
        if (len > 0L) MediaCacheUtils.formatBytes(len) else ""
    }

    val needsTapToDownload = !isOutgoing && !allowMediaLoad && cachedFile == null && !isDownloading && !isFailed

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(204.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0E1714))
            .then(
                if (needsTapToDownload) {
                    Modifier
                        .clickable {
                            onManualDownloadApproved()
                            onDownloadMedia(message.mediaUrl, "VIDEO", null)
                        }
                        .testTag("manual_media_download_prompt_${message.messageId}")
                } else {
                    Modifier.clickable(enabled = !isUploading && !isDownloading) {
                        when {
                            isFailed && (transferState as? MediaTransferState.Failed)?.isUpload != false -> onRetryUpload()
                            isFailed -> onDownloadMedia(message.mediaUrl, "VIDEO", null)
                            cachedFile != null -> onVideoClick(cachedFile.absolutePath)
                            isRemoteUrl -> onDownloadMedia(message.mediaUrl, "VIDEO", null)
                            else -> onVideoClick(message.mediaUrl)
                        }
                    }
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        // 1. Background Thumbnail Layer (Real extracted frame > shimmer/slate backdrop)
        val thumbBitmap = videoMeta?.thumbnail
        if (thumbBitmap != null) {
            Image(
                bitmap = thumbBitmap.asImageBitmap(),
                contentDescription = "Video Thumbnail",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (isDownloading || isUploading) {
            MediaShimmerBackground(modifier = Modifier.fillMaxSize())
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF10211C), Color(0xFF1B332C), Color(0xFF0D1815))
                        )
                    )
            )
        }

        // Subtle vignette for badge readability
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.35f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.55f)
                        )
                    )
                )
        )

        // Top badges: Video duration + HD/Cached indicator
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.Black.copy(alpha = 0.62f),
                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.2f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Videocam,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if ((videoMeta?.durationMs ?: 0L) > 0L) {
                            MediaCacheUtils.formatDuration(videoMeta!!.durationMs)
                        } else {
                            "VIDEO"
                        },
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (fileSizeText.isNotBlank() || cachedFile != null) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Black.copy(alpha = 0.58f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (cachedFile != null && !isUploading) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Saved",
                                tint = Color(0xFF4ADE80),
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        if (fileSizeText.isNotBlank()) {
                            Text(
                                text = fileSizeText,
                                color = Color.White.copy(alpha = 0.9f),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // 2. Center Interactive State Overlay
        when {
            isUploading -> {
                val up = transferState as? MediaTransferState.Uploading
                MediaTransferRingOverlay(
                    isUpload = true,
                    progress = up?.progress ?: 0f,
                    bytesTransferred = up?.bytesSent ?: 0L,
                    totalBytes = up?.totalBytes ?: 0L,
                    onCancel = onCancelUpload
                )
            }
            isDownloading -> {
                val dl = transferState as? MediaTransferState.Downloading
                MediaTransferRingOverlay(
                    isUpload = false,
                    progress = dl?.progress ?: 0f,
                    bytesTransferred = dl?.bytesRead ?: 0L,
                    totalBytes = dl?.totalBytes ?: 0L
                )
            }
            isFailed -> {
                val reason = (transferState as? MediaTransferState.Failed)?.reason ?: "Upload failed"
                val isUploadFail = (transferState as? MediaTransferState.Failed)?.isUpload != false
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.68f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFDC2626).copy(alpha = 0.25f),
                            border = BorderStroke(1.dp, Color(0xFFF87171).copy(alpha = 0.7f)),
                            modifier = Modifier.size(52.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Retry",
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xFFDC2626).copy(alpha = 0.9f)
                        ) {
                            Text(
                                text = if (isUploadFail) "Tap to Retry Upload" else "Tap to Retry Download",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                        Text(
                            text = reason,
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            needsTapToDownload -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = EmeraldPrimary.copy(alpha = 0.92f),
                        shadowElevation = 4.dp,
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.45f)),
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = strings.tapToDownloadMedia,
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.Black.copy(alpha = 0.62f)
                    ) {
                        Text(
                            text = "${strings.tapToDownloadMedia} ($mediaAutoDownload)",
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }
            else -> {
                // Sleek Play Button
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.56f),
                    border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.78f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier.size(58.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Play Video",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
            }
        }
    }

    if (message.text.isNotBlank() && !message.text.startsWith("📹 Video")) {
        Spacer(modifier = Modifier.height(5.dp))
        Text(text = message.text, fontSize = 14.sp, color = bubbleTextColor)
    }
    Spacer(modifier = Modifier.height(4.dp))
}

@Composable
fun ChatImageMessageCard(
    message: MessageEntity,
    isOutgoing: Boolean,
    allowMediaLoad: Boolean,
    mediaAutoDownload: String,
    bubbleTextColor: Color,
    transferState: MediaTransferState?,
    onManualDownloadApproved: () -> Unit,
    onRetryUpload: () -> Unit,
    onCancelUpload: () -> Unit,
    onDownloadMedia: (url: String, type: String, fileName: String?) -> Unit,
    onImageClick: (String) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current

    val isStatusSending = isOutgoing && (message.status == "SENDING" || message.status == "PENDING")
    val isUploading = transferState is MediaTransferState.Uploading || (isStatusSending && transferState !is MediaTransferState.Failed)
    val isDownloading = transferState is MediaTransferState.Downloading
    val isFailed = (isOutgoing && message.status == "FAILED") || transferState is MediaTransferState.Failed

    val cachedFile = remember(message.mediaUrl, transferState) {
        MediaCacheUtils.resolveLocalOrCachedFile(context, message.mediaUrl, mediaType = "IMAGE")
    }
    val isRemoteUrl = message.mediaUrl.startsWith("http", ignoreCase = true)

    LaunchedEffect(message.messageId, message.mediaUrl, allowMediaLoad, cachedFile) {
        if (!isOutgoing && allowMediaLoad && isRemoteUrl && cachedFile == null && transferState == null) {
            onDownloadMedia(message.mediaUrl, "IMAGE", null)
        }
    }

    val needsTapToDownload = !isOutgoing && !allowMediaLoad && cachedFile == null && !isDownloading && !isFailed
    var isCoilLoading by remember(message.mediaUrl) { mutableStateOf(false) }

    if (needsTapToDownload) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.surfaceVariant,
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                    )
                )
                .clickable {
                    onManualDownloadApproved()
                    onDownloadMedia(message.mediaUrl, "IMAGE", null)
                }
                .testTag("manual_media_download_prompt_${message.messageId}"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(16.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = EmeraldPrimary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Download,
                            contentDescription = strings.tapToDownloadMedia,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Text(
                    text = "${strings.tapToDownloadMedia} ($mediaAutoDownload)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "PHOTO",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    } else {
        val displayModel: Any? = cachedFile ?: message.mediaUrl.takeIf { it.isNotBlank() }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(196.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            if (isCoilLoading || isDownloading) {
                MediaShimmerBackground(
                    modifier = Modifier.fillMaxSize(),
                    baseColor = MaterialTheme.colorScheme.surfaceVariant,
                    highlightColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            }

            if (displayModel != null) {
                AsyncImage(
                    model = displayModel,
                    contentDescription = "Attached Image",
                    contentScale = ContentScale.Crop,
                    onLoading = { isCoilLoading = true },
                    onSuccess = { isCoilLoading = false },
                    onError = { isCoilLoading = false },
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(enabled = !isUploading && !isDownloading) {
                            when {
                                isFailed && (transferState as? MediaTransferState.Failed)?.isUpload != false -> onRetryUpload()
                                isFailed -> onDownloadMedia(message.mediaUrl, "IMAGE", null)
                                else -> onImageClick(cachedFile?.absolutePath ?: message.mediaUrl)
                            }
                        }
                        .testTag("chat_message_image")
                )
            } else {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Default.BrokenImage,
                        contentDescription = "Photo unavailable",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Photo unavailable",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Subtle photo badge when ready
            if (!isUploading && !isDownloading && !isFailed && displayModel != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Black.copy(alpha = 0.45f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Photo,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "HD",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (isUploading) {
                val up = transferState as? MediaTransferState.Uploading
                MediaTransferRingOverlay(
                    isUpload = true,
                    progress = up?.progress ?: 0f,
                    bytesTransferred = up?.bytesSent ?: 0L,
                    totalBytes = up?.totalBytes ?: 0L,
                    onCancel = onCancelUpload
                )
            } else if (isDownloading) {
                val dl = transferState as? MediaTransferState.Downloading
                MediaTransferRingOverlay(
                    isUpload = false,
                    progress = dl?.progress ?: 0f,
                    bytesTransferred = dl?.bytesRead ?: 0L,
                    totalBytes = dl?.totalBytes ?: 0L
                )
            } else if (isFailed) {
                val reason = (transferState as? MediaTransferState.Failed)?.reason ?: "Upload failed"
                val isUploadFail = (transferState as? MediaTransferState.Failed)?.isUpload != false
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.65f))
                        .clickable {
                            if (isUploadFail) onRetryUpload() else onDownloadMedia(message.mediaUrl, "IMAGE", null)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Retry", tint = Color.White, modifier = Modifier.size(30.dp))
                        Surface(shape = RoundedCornerShape(20.dp), color = Color(0xFFDC2626)) {
                            Text(
                                text = if (isUploadFail) "Tap to Retry Upload" else "Tap to Retry Download",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Text(reason, color = Color.White.copy(alpha = 0.8f), fontSize = 10.5.sp, maxLines = 1)
                    }
                }
            }
        }
    }

    if (message.text.isNotBlank() && message.text != "Photo" && !message.text.startsWith("Photo: ")) {
        Spacer(modifier = Modifier.height(5.dp))
        Text(text = message.text, fontSize = 14.sp, color = bubbleTextColor)
    }
    Spacer(modifier = Modifier.height(4.dp))
}

@Composable
fun ChatDocumentMessageCard(
    message: MessageEntity,
    isOutgoing: Boolean,
    transferState: MediaTransferState?,
    onRetryUpload: () -> Unit,
    onCancelUpload: () -> Unit,
    onDownloadMedia: (url: String, type: String, fileName: String?) -> Unit,
    onDocumentClick: (MessageEntity) -> Unit
) {
    val context = LocalContext.current

    val isStatusSending = isOutgoing && (message.status == "SENDING" || message.status == "PENDING")
    val isUploading = transferState is MediaTransferState.Uploading || (isStatusSending && transferState !is MediaTransferState.Failed)
    val isDownloading = transferState is MediaTransferState.Downloading
    val isFailed = (isOutgoing && message.status == "FAILED") || transferState is MediaTransferState.Failed

    val fileName = remember(message.text, message.mediaUrl) {
        if (message.text.isNotBlank() && !message.text.startsWith("file_") && !message.text.startsWith("doc_")) {
            message.text
        } else {
            File(message.mediaUrl).name.substringAfterLast('/').ifBlank { "Document" }
        }
    }

    val fileExt = remember(fileName, message.mediaUrl) {
        MediaCacheUtils.extractExtension(
            if (fileName.contains('.')) fileName else message.mediaUrl,
            "FILE"
        ).uppercase(Locale.US).let { if (it == "BIN") "FILE" else it }
    }

    val badgeColor = remember(fileExt) {
        when (fileExt) {
            "PDF" -> Color(0xFFDC2626)
            "DOC", "DOCX" -> Color(0xFF2563EB)
            "XLS", "XLSX", "CSV" -> Color(0xFF059669)
            "PPT", "PPTX" -> Color(0xFFD97706)
            "ZIP", "RAR", "7Z" -> Color(0xFF7C3AED)
            "APK" -> Color(0xFF0D9488)
            else -> Color(0xFF4F46E5)
        }
    }

    val cachedFile = remember(message.mediaUrl, fileName, transferState) {
        MediaCacheUtils.resolveLocalOrCachedFile(context, message.mediaUrl, fileName, "FILE")
    }
    val isRemote = message.mediaUrl.startsWith("http", ignoreCase = true)

    val fileSizeStr = remember(cachedFile, message.mediaUrl, transferState) {
        val dlTotal = (transferState as? MediaTransferState.Downloading)?.totalBytes ?: 0L
        val upTotal = (transferState as? MediaTransferState.Uploading)?.totalBytes ?: 0L
        val sizeBytes = cachedFile?.length()?.takeIf { it > 0L }
            ?: upTotal.takeIf { it > 0L }
            ?: dlTotal.takeIf { it > 0L }
            ?: 0L
        if (sizeBytes > 0L) "${MediaCacheUtils.formatBytes(sizeBytes)} · $fileExt" else fileExt
    }

    val statusSubtitle = when {
        isUploading -> {
            val up = transferState as? MediaTransferState.Uploading
            val pct = ((up?.progress ?: 0f) * 100).toInt().coerceIn(0, 100)
            if ((up?.totalBytes ?: 0L) > 0L) {
                "Uploading $pct% · ${MediaCacheUtils.formatBytes(up!!.bytesSent)} / ${MediaCacheUtils.formatBytes(up.totalBytes)}"
            } else {
                "Uploading document..."
            }
        }
        isDownloading -> {
            val dl = transferState as? MediaTransferState.Downloading
            val pct = ((dl?.progress ?: 0f) * 100).toInt().coerceIn(0, 100)
            if ((dl?.totalBytes ?: 0L) > 0L) {
                "Downloading $pct% · ${MediaCacheUtils.formatBytes(dl!!.bytesRead)} / ${MediaCacheUtils.formatBytes(dl.totalBytes)}"
            } else {
                "Downloading..."
            }
        }
        isFailed -> {
            val reason = (transferState as? MediaTransferState.Failed)?.reason ?: "Transfer failed"
            "$reason · Tap to retry"
        }
        cachedFile != null -> "$fileSizeStr · Ready"
        isRemote -> "$fileSizeStr · Tap to download"
        else -> fileSizeStr
    }

    val transferProgress = when (transferState) {
        is MediaTransferState.Uploading -> transferState.progress
        is MediaTransferState.Downloading -> transferState.progress
        else -> 0f
    }
    val animatedLinearProgress by animateFloatAsState(
        targetValue = transferProgress.coerceIn(0f, 1f),
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "doc_progress"
    )

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            1.dp,
            if (isFailed) MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable {
                when {
                    isUploading -> { /* handled by cancel button */ }
                    isDownloading -> { /* in progress */ }
                    isFailed && (transferState as? MediaTransferState.Failed)?.isUpload != false -> onRetryUpload()
                    isFailed -> onDownloadMedia(message.mediaUrl, "FILE", fileName)
                    isRemote && cachedFile == null -> onDownloadMedia(message.mediaUrl, "FILE", fileName)
                    else -> onDocumentClick(message)
                }
            }
            .testTag("file_message_card_${message.messageId}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Styled Document Extension Tile
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(badgeColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = fileExt.take(4),
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = badgeColor,
                            letterSpacing = 0.3.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = fileName,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = statusSubtitle,
                        fontSize = 11.sp,
                        color = if (isFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Right Action / Progress Circle
                when {
                    isUploading -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { onCancelUpload() }
                        ) {
                            CircularProgressIndicator(
                                progress = { animatedLinearProgress.coerceAtLeast(0.06f) },
                                modifier = Modifier.size(32.dp),
                                color = EmeraldPrimary,
                                trackColor = EmeraldPrimary.copy(alpha = 0.2f),
                                strokeWidth = 2.5.dp
                            )
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cancel Upload",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    isDownloading -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(48.dp)
                        ) {
                            val hasTotal = (transferState as? MediaTransferState.Downloading)?.totalBytes ?: 0L > 0L
                            if (hasTotal) {
                                CircularProgressIndicator(
                                    progress = { animatedLinearProgress.coerceAtLeast(0.06f) },
                                    modifier = Modifier.size(32.dp),
                                    color = EmeraldPrimary,
                                    trackColor = EmeraldPrimary.copy(alpha = 0.2f),
                                    strokeWidth = 2.5.dp
                                )
                            } else {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    color = EmeraldPrimary,
                                    strokeWidth = 2.5.dp
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ArrowDownward,
                                contentDescription = "Downloading",
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    isFailed -> {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Retry",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    isRemote && cachedFile == null -> {
                        Surface(
                            shape = CircleShape,
                            color = EmeraldPrimary.copy(alpha = 0.14f),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.ArrowDownward,
                                    contentDescription = "Download document",
                                    tint = EmeraldDark,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    else -> {
                        Surface(
                            shape = CircleShape,
                            color = EmeraldPrimary.copy(alpha = 0.12f),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.OpenInNew,
                                    contentDescription = "Open document",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = isUploading || isDownloading,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                val hasKnownTotal = when (transferState) {
                    is MediaTransferState.Uploading -> transferState.totalBytes > 0L
                    is MediaTransferState.Downloading -> transferState.totalBytes > 0L
                    else -> false
                }
                if (hasKnownTotal) {
                    LinearProgressIndicator(
                        progress = { animatedLinearProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                        color = EmeraldPrimary,
                        trackColor = EmeraldPrimary.copy(alpha = 0.15f)
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                        color = EmeraldPrimary,
                        trackColor = EmeraldPrimary.copy(alpha = 0.15f)
                    )
                }
            }
        }
    }
}
