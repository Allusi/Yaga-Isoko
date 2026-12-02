package com.example.ui.screens.chat

import com.example.ui.components.NegotiationView
import com.example.ui.components.OrderCheckoutDialog
import com.example.data.local.entity.OrderEntity
import com.example.ui.components.FullScreenMediaViewerDialog
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.result.PickVisualMediaRequest
import androidx.core.content.ContextCompat
import android.widget.Toast
import android.graphics.Bitmap
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.content.Context
import android.os.Build
import android.provider.OpenableColumns
import android.util.Log
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.launch
import androidx.compose.animation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.FriendRequestEntity
import com.example.data.local.entity.MessageEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.UserEntity
import com.example.ui.components.UserAvatar
import com.example.ui.theme.*
import com.example.util.CurrencyFormatter
import com.example.util.NetworkAndCacheHelper
import kotlinx.coroutines.delay
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*
import kotlin.random.Random

fun copyUriToLocalStorage(context: Context, uri: Uri, prefix: String): Pair<String, String>? {
    return try {
        val fileName = getFileNameFromUri(context, uri) ?: "$prefix"
        val inputStream = context.contentResolver.openInputStream(uri) ?: return null
        val file = File(context.filesDir, "${prefix}_${System.currentTimeMillis()}_$fileName")
        FileOutputStream(file).use { outputStream ->
            inputStream.copyTo(outputStream)
        }
        Pair(fileName, file.absolutePath)
    } catch (e: Exception) {
        Log.e("ChatDetailScreen", "Error copying uri: ${e.message}")
        null
    }
}

fun getFileNameFromUri(context: Context, uri: Uri): String? {
    var result: String? = null
    if (uri.scheme == "content") {
        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex != -1) {
                        result = cursor.getString(nameIndex)
                    }
                }
            }
        } catch (e: Exception) {
            // ignore
        }
    }
    if (result == null) {
        result = uri.path
        val cut = result?.lastIndexOf('/')
        if (cut != null && cut != -1) {
            result = result?.substring(cut + 1)
        }
    }
    return result
}

@Composable
fun ChatPatternBackground(
    bgColor: Color,
    pattern: String,
    modifier: Modifier = Modifier
) {
    val isDark = bgColor.luminance() < 0.35f
    val inkColor = if (isDark) {
        Color.White.copy(alpha = 0.08f)
    } else {
        Color.Black.copy(alpha = 0.045f)
    }

    val gradientBrush = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                bgColor,
                bgColor.copy(red = (bgColor.red * 1.15f).coerceAtMost(1f), green = (bgColor.green * 1.15f).coerceAtMost(1f), blue = (bgColor.blue * 1.15f).coerceAtMost(1f))
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                bgColor,
                bgColor.copy(red = (bgColor.red * 0.97f).coerceAtLeast(0f), green = (bgColor.green * 0.97f).coerceAtLeast(0f), blue = (bgColor.blue * 0.97f).coerceAtLeast(0f))
            )
        )
    }

    Box(modifier = modifier.background(gradientBrush)) {
        if (pattern == "Dots" || pattern == "Grid" || pattern == "Geometric") {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 44.dp.toPx()
                if (pattern == "Dots") {
                    var x = step / 2
                    while (x < size.width) {
                        var y = step / 2
                        while (y < size.height) {
                            drawCircle(
                                color = inkColor,
                                radius = 2.dp.toPx(),
                                center = androidx.compose.ui.geometry.Offset(x, y)
                            )
                            y += step
                        }
                        x += step
                    }
                } else if (pattern == "Grid") {
                    var x = 0f
                    while (x < size.width) {
                        drawLine(
                            color = inkColor,
                            start = androidx.compose.ui.geometry.Offset(x, 0f),
                            end = androidx.compose.ui.geometry.Offset(x, size.height),
                            strokeWidth = 1.dp.toPx()
                        )
                        x += step
                    }
                    var y = 0f
                    while (y < size.height) {
                        drawLine(
                            color = inkColor,
                            start = androidx.compose.ui.geometry.Offset(0f, y),
                            end = androidx.compose.ui.geometry.Offset(size.width, y),
                            strokeWidth = 1.dp.toPx()
                        )
                        y += step
                    }
                } else if (pattern == "Geometric") {
                    var x = 0f
                    while (x < size.width + size.height) {
                        drawLine(
                            color = inkColor,
                            start = androidx.compose.ui.geometry.Offset(x, 0f),
                            end = androidx.compose.ui.geometry.Offset(0f, x),
                            strokeWidth = 1.dp.toPx()
                        )
                        x += step * 1.5f
                    }
                }
            }
        }
    }
}

@Composable
fun WallpaperPickerDialog(
    currentBgColor: Color,
    currentPattern: String,
    onWallpaperSelected: (Color, String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedColor by remember { mutableStateOf(currentBgColor) }
    var selectedPattern by remember { mutableStateOf(currentPattern) }

    val colorChoices = remember {
        listOf(
            Color(0xFFEFEAE2), // Warm Linen
            Color(0xFFDCF8C6), // Fresh Mint
            Color(0xFFE3F2FD), // Soft Sky
            Color(0xFFFCE4EC), // Rose Blossom
            Color(0xFF1E293B), // Midnight Obsidian
            Color(0xFF312E81)  // Royal Indigo
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("wallpaper_picker_dialog"),
        title = { Text("Customize Chat Wallpaper", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text("Background Color", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    colorChoices.forEachIndexed { index, color ->
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (selectedColor.toArgb() == color.toArgb()) 3.dp else 1.dp,
                                    color = if (selectedColor.toArgb() == color.toArgb()) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = CircleShape
                                )
                                .clickable { selectedColor = color }
                                .testTag("wallpaper_color_$index")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text("Chat Pattern", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    listOf("None", "Dots", "Grid", "Geometric").forEach { pat ->
                        FilterChip(
                            selected = selectedPattern == pat,
                            onClick = { selectedPattern = pat },
                            label = { Text(pat) },
                            modifier = Modifier.testTag("wallpaper_pattern_$pat")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onWallpaperSelected(selectedColor, selectedPattern)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                modifier = Modifier.testTag("apply_wallpaper_button")
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun VoiceNoteWaveformPlayer(
    message: MessageEntity,
    isOutgoing: Boolean,
    modifier: Modifier = Modifier
) {
    var isPlaying by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var preparedSource by remember { mutableStateOf<String?>(null) }

    val totalSeconds = remember(message.text) {
        val regex = Regex("""\((\d+):(\d+)\)""")
        val match = regex.find(message.text)
        if (match != null) {
            val mins = match.groupValues[1].toIntOrNull() ?: 0
            val secs = match.groupValues[2].toIntOrNull() ?: 0
            (mins * 60 + secs).coerceAtLeast(1)
        } else {
            14
        }
    }

    val barAmplitudes = remember(message.messageId) {
        val seed = message.messageId.hashCode()
        val random = Random(seed)
        List(26) { random.nextFloat().coerceIn(0.2f, 1.0f) }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                mediaPlayer?.stop()
                mediaPlayer?.release()
                mediaPlayer = null
                preparedSource = null
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(isPlaying, playbackSpeed) {
        if (isPlaying) {
            val audioPath = message.mediaUrl
            val isNetwork = audioPath.startsWith("http")
            val audioFile = if (audioPath.isNotBlank() && !isNetwork) File(audioPath) else null
            if (isNetwork || (audioFile != null && audioFile.exists())) {
                try {
                    val mp = if (mediaPlayer != null && preparedSource == audioPath) {
                        mediaPlayer!!.apply {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                playbackParams = playbackParams.setSpeed(playbackSpeed)
                            }
                            if (!this.isPlaying) start()
                        }
                    } else {
                        mediaPlayer?.release()
                        MediaPlayer().apply {
                            setDataSource(audioPath)
                            prepare()
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                playbackParams = playbackParams.setSpeed(playbackSpeed)
                            }
                            start()
                        }.also {
                            mediaPlayer = it
                            preparedSource = audioPath
                        }
                    }
                    val durationMs = mp.duration.coerceAtLeast(1000)
                    while (isPlaying && mp.isPlaying) {
                        progress = (mp.currentPosition.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        kotlinx.coroutines.delay(50)
                    }
                    if (!mp.isPlaying && isPlaying) {
                        isPlaying = false
                        progress = 0f
                        try {
                            mp.seekTo(0)
                        } catch (_: Exception) {}
                    }
                } catch (_: Exception) {
                    isPlaying = false
                }
            } else {
                val durationMs = (totalSeconds * 1000L / playbackSpeed).toLong().coerceAtLeast(500L)
                val initialElapsed = (progress * durationMs).toLong()
                val startTime = System.currentTimeMillis() - initialElapsed
                while (isPlaying) {
                    val elapsed = System.currentTimeMillis() - startTime
                    progress = (elapsed.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    if (progress >= 1f) {
                        isPlaying = false
                        progress = 0f
                        break
                    }
                    kotlinx.coroutines.delay(50)
                }
            }
        } else {
            try {
                if (mediaPlayer?.isPlaying == true) {
                    mediaPlayer?.pause()
                }
            } catch (_: Exception) {}
        }
    }

    val activeColor = if (isOutgoing) Color(0xFF1E3A8A) else EmeraldPrimary
    val isSending = isOutgoing && (message.status == "SENDING" || message.status == "PENDING")
    val formattedTotalTime = remember(totalSeconds) {
        val m = totalSeconds / 60
        val s = totalSeconds % 60
        "$m:${String.format(Locale.getDefault(), "%02d", s)}"
    }

    Column(
        modifier = modifier
            .width(230.dp)
            .padding(4.dp)
            .testTag("voice_note_player_${message.messageId}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { if (!isSending) isPlaying = !isPlaying },
                enabled = !isSending,
                modifier = Modifier
                    .size(48.dp)
                    .padding(4.dp)
                    .clip(CircleShape)
                    .background(activeColor.copy(alpha = 0.2f), CircleShape)
                    .testTag("voice_note_play_button_${message.messageId}")
            ) {
                if (isSending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = activeColor,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = activeColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                barAmplitudes.forEachIndexed { index, amp ->
                    val barProgress = index.toFloat() / barAmplitudes.size.toFloat()
                    val isPassed = barProgress <= progress
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height((amp * 26).dp.coerceAtLeast(4.dp))
                            .background(
                                color = if (isSending) activeColor.copy(alpha = 0.4f) else if (isPassed) activeColor else activeColor.copy(alpha = 0.3f),
                                shape = RoundedCornerShape(1.5.dp)
                            )
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isSending) {
                    Icon(Icons.Default.Schedule, contentDescription = null, tint = activeColor, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = if (isSending) "Sending voice note..." else "$formattedTotalTime • Voice Note",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = activeColor.copy(alpha = 0.15f),
                modifier = Modifier
                    .clickable {
                        playbackSpeed = when (playbackSpeed) {
                            1.0f -> 1.5f
                            1.5f -> 2.0f
                            else -> 1.0f
                        }
                    }
                    .testTag("voice_note_speed_button_${message.messageId}")
            ) {
                Text(
                    text = if (playbackSpeed == 1.0f) "1x" else if (playbackSpeed == 1.5f) "1.5x" else "2x",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = activeColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
fun VideoPlayerDialog(
    videoUrl: String,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        val uri = Uri.parse(videoUrl)
                        setVideoURI(uri)
                        setMediaController(MediaController(ctx))
                        start()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
            )

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .size(48.dp)
                    .background(Color.Black.copy(alpha = 0.6f), CircleShape)
            ) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
            }
        }
    }
}

@Composable
private fun EmojiPickerSheet(
    onEmojiSelected: (String) -> Unit,
    onStickerSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Emojis, 1: Stickers, 2: GIFs

    val emojis = remember {
        listOf(
            "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🤣", "🥲", "😊",
            "😇", "🙂", "🙃", "😉", "😌", "😍", "🥰", "😘", "😗", "😙",
            "😚", "😋", "😛", "😝", "😜", "🤪", "🤨", "🧐", "🤓", "😎",
            "🥸", "🤩", "🥳", "😏", "😒", "😞", "😔", "😟", "😕", "🙁",
            "☹️", "😣", "😖", "😫", "😩", "🥺", "😢", "😭", "😮‍💨", "😤",
            "😠", "😡", "🤬", "🤯", "😳", "🥵", "🥶", "😱", "😨", "😰",
            "😥", "😓", "🤗", "🤔", "🫣", "🤭", "🫢", "🫡", "🤫", "🫠",
            "🤥", "😶", "😶‍🌫️", "😐", "😑", "😬", "🙄", "😯", "😦", "😧",
            "😮", "😲", "🥱", "😴", "🤤", "😪", "😵", "😵‍💫", "🤐", "🥴",
            "🤢", "🤮", "🤧", "😷", "🤒", "🤕", "🤑", "🤠", "😈", "👿",
            "👍", "👎", "👏", "🙌", "👐", "🤲", "🤝", "🙏", "✌️", "🤟",
            "🤘", "🤙", "🤌", "🤏", "👌", "🤌", "👈", "👉", "👆", "👇",
            "☝️", "✋", "🤚", "🖐️", "🖖", "👋", "✍️", "💪", "🦾", "🖕",
            "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍", "🤎", "💔",
            "❣️", "💕", "💞", "💓", "💗", "💖", "💘", "💝", "❤️‍🔥", "❤️‍🩹",
            "🛍️", "🏷️", "📦", "💳", "📱", "💼", "🔥", "💯", "🎉", "🇷🇼",
            "💰", "🛒", "🏬", "🏪", "💎", "👑", "🚀", "⚡", "✨", "🏆"
        )
    }

    val stickers = remember {
        listOf(
            "Isoko Express 🚚" to "🚚 Fast Express Delivery",
            "Deal Approved 🔥" to "🔥 Hot Deal Approved!",
            "Order Shipped 📦" to "📦 Package On Its Way",
            "Best Price 💰" to "💰 Best Price Guaranteed",
            "Verified Seller ✅" to "✅ Verified Premium Seller",
            "Top Quality ⭐" to "⭐ 5-Star Quality Item",
            "Call Me 📞" to "📞 Let's Speak On Call",
            "Discount Alert 🏷️" to "🏷️ Special Price Drop!",
            "Thank You 🙏" to "🙏 Murakoze / Thank You",
            "Burundi Pride 🇧🇮" to "🇧🇮 Crafted in Burundi"
        )
    }

    val gifs = remember {
        listOf(
            "Deal Closed! 🎉" to "🎉 High-five! Deal is completed smoothly.",
            "Shopping Spree 🛒" to "🛒 Loading basket with awesome items!",
            "Mind Blown 🤯" to "🤯 Unbelievable quality and speed!",
            "Fire Offer 🔥" to "🔥 This offer is burning hot!",
            "Laughing Out Loud 😂" to "😂 Pure joy & humor in conversation",
            "Dancing Celebration 🕺" to "🕺 Celebrating successful transaction!"
        )
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .height(280.dp)
            .testTag("emoji_sticker_sheet")
    ) {
        Column(modifier = Modifier.padding(6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TabRow(
                    selectedTabIndex = selectedTab,
                    modifier = Modifier.weight(1f),
                    containerColor = Color.Transparent,
                    contentColor = EmeraldPrimary,
                    divider = {}
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Emojis (${emojis.size})", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Stickers", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("GIFs & Memes", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    )
                }

                IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            when (selectedTab) {
                0 -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 38.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(emojis) { emoji ->
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onEmojiSelected(emoji) }
                                    .padding(4.dp)
                            ) {
                                Text(text = emoji, fontSize = 22.sp)
                            }
                        }
                    }
                }
                1 -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                    ) {
                        items(stickers) { (title, subtitle) ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.3f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onStickerSelected(title) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(EmeraldContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(title.takeLast(2), fontSize = 18.sp)
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                                        Text(subtitle, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                    ) {
                        items(gifs) { (title, subtitle) ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                shadowElevation = 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onStickerSelected("GIF: $title") }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = GoldAccent.copy(alpha = 0.2f)
                                    ) {
                                        Text(
                                            "GIF",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Black,
                                            color = EmeraldPrimary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                        Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Send GIF",
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductShareDialog(
    products: List<ProductEntity>,
    preferredCurrency: String = "BIF",
    onProductSelected: (ProductEntity) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("product_share_dialog"),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Storefront, contentDescription = null, tint = GoldAccent)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Share Product from Isoko", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            if (products.isEmpty()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp)
                ) {
                    Icon(
                        Icons.Default.Inventory2,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "No Isoko products listed yet",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Browse or create a listing in Isoko to share products directly in chat.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(products) { prod ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onProductSelected(prod) }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(EmeraldContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (prod.imageUrls.firstOrNull()?.isNotBlank() == true) {
                                        AsyncImage(
                                            model = prod.imageUrls.first(),
                                            contentDescription = prod.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            Icons.Default.ShoppingBag,
                                            contentDescription = null,
                                            tint = EmeraldPrimary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = prod.title,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${CurrencyFormatter.formatPrice(prod.price, preferredCurrency, prod.currency)} • ${prod.category}",
                                        fontSize = 12.sp,
                                        color = EmeraldPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Button(
                                    onClick = { onProductSelected(prod) },
                                    colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = Color.Black),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text("Share", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun LocationShareDialog(
    defaultRegion: String,
    onShareLocation: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val quickPlaces = remember(defaultRegion) {
        listOf(
            "$defaultRegion Center",
            "Bujumbura Mairie",
            "Rohero Avenue",
            "Kamenge Market",
            "Gitega Central",
            "Ngozi Town"
        ).distinct()
    }
    var addressInput by remember(defaultRegion) { mutableStateOf("$defaultRegion, Burundi") }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("location_picker_dialog"),
        icon = { Icon(Icons.Default.LocationOn, contentDescription = null, tint = Color(0xFF009688), modifier = Modifier.size(30.dp)) },
        title = { Text("Share Location", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter an address, quarter, or meeting point in Burundi:",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = addressInput,
                    onValueChange = { addressInput = it },
                    label = { Text("Location / Landmark") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = EmeraldPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("location_address_input")
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    quickPlaces.chunked(2).forEach { rowPlaces ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            rowPlaces.forEach { place ->
                                FilterChip(
                                    selected = addressInput.equals(place, ignoreCase = true),
                                    onClick = { addressInput = place },
                                    label = { Text(place, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val loc = addressInput.trim().ifBlank { "$defaultRegion, Burundi" }
                    onShareLocation(loc)
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                modifier = Modifier.testTag("confirm_send_location_button")
            ) {
                Text("Send Location")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ContactShareDialog(
    conversations: List<ConversationEntity>,
    friendRequests: List<FriendRequestEntity>,
    currentConversationId: String?,
    onShareContact: (name: String, phone: String) -> Unit,
    onDismiss: () -> Unit
) {
    val savedContacts = remember(conversations, friendRequests, currentConversationId) {
        val list = mutableListOf<Pair<String, String>>()
        conversations.forEach { conv ->
            if (!conv.isGroup &&
                conv.conversationId != currentConversationId &&
                conv.participantName.isNotBlank() &&
                conv.participantPhone.isNotBlank()
            ) {
                list.add(conv.participantName to conv.participantPhone)
            }
        }
        friendRequests.filter { it.status == "ACCEPTED" }.forEach { req ->
            val phone = if (req.isOutgoing) req.recipientPhone else req.senderPhone
            val name = if (req.isOutgoing) phone else req.senderName
            if (name.isNotBlank() && phone.isNotBlank()) {
                list.add(name to phone)
            }
        }
        list.distinctBy { it.second.filter { c -> c.isDigit() }.takeLast(8).ifEmpty { it.first } }
    }

    var contactName by remember { mutableStateOf("") }
    var contactPhone by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("contact_picker_dialog"),
        icon = { Icon(Icons.Default.Person, contentDescription = null, tint = Color(0xFF0288D1), modifier = Modifier.size(30.dp)) },
        title = { Text("Share Contact Card", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (savedContacts.isNotEmpty()) {
                    Text(
                        text = "Your Yaga Contacts",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 160.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(savedContacts) { (cName, cPhone) ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onShareContact(cName, cPhone) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(shape = CircleShape, color = EmeraldContainer, modifier = Modifier.size(36.dp)) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(cName.take(1).uppercase(), fontWeight = FontWeight.Bold, color = EmeraldDark)
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(cName, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                                        Text(cPhone, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Share contact", tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                Text(
                    text = "Or enter contact details",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = contactName,
                    onValueChange = { contactName = it },
                    label = { Text("Contact Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = EmeraldPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("share_contact_name_input")
                )
                OutlinedTextField(
                    value = contactPhone,
                    onValueChange = { contactPhone = it },
                    label = { Text("Phone Number") },
                    placeholder = { Text("+257 79 123 456") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = EmeraldPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("share_contact_phone_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedName = contactName.trim()
                    val trimmedPhone = contactPhone.trim().let { p ->
                        if (p.isNotBlank() && !p.startsWith("+")) "+257 $p" else p
                    }
                    if (trimmedName.isNotBlank() && trimmedPhone.isNotBlank()) {
                        onShareContact(trimmedName, trimmedPhone)
                    }
                },
                enabled = contactName.isNotBlank() && contactPhone.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                modifier = Modifier.testTag("confirm_send_contact_button")
            ) {
                Text("Send Contact")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AttachmentOptionItem(
    icon: ImageVector,
    label: String,
    color: Color,
    testTag: String = "",
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
            .clickable { onClick() }
            .padding(4.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = color,
            modifier = Modifier.size(50.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun MessageBubble(
    message: MessageEntity,
    currentUserId: String = "usr_self_101",
    onImageClick: (String) -> Unit,
    onVideoClick: (String) -> Unit = {},
    onLongClick: () -> Unit = {},
    onCallClick: (Boolean) -> Unit = {},
    onOrderClick: (OrderEntity) -> Unit = {},
    onOrderNow: (ProductEntity) -> Unit = {},
    orders: List<OrderEntity> = emptyList(),
    products: List<ProductEntity> = emptyList(),
    mediaAutoDownload: String = LocalMediaAutoDownloadPolicy.current,
    preferredCurrency: String = "BIF",
    onCallContact: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onDocumentClick: (MessageEntity) -> Unit = {}
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val strings = LocalAppStrings.current
    val formatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val timeStr = remember(message.timestamp) { formatter.format(Date(message.timestamp)) }

    val isOutgoing = message.senderId == currentUserId ||
            message.senderId == "usr_self_101" ||
            (message.senderId.isEmpty() && message.isOutgoing)
    val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.4f
    val bubbleColor = if (isOutgoing) {
        if (isDarkSurface) Color(0xFF005C4B) else Color(0xFFE7FFDB)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val bubbleTextColor = if (isOutgoing && isDarkSurface) Color(0xFFE9EDEF) else MaterialTheme.colorScheme.onSurface
    val timestampColor = if (isOutgoing && isDarkSurface) Color(0xFFAEBAC1) else MaterialTheme.colorScheme.onSurfaceVariant

    var manualDownloadApproved by remember(message.messageId) { mutableStateOf(false) }
    val allowMediaLoad = manualDownloadApproved || isOutgoing ||
        NetworkAndCacheHelper.shouldAutoDownloadMedia(context, message.mediaUrl, mediaAutoDownload)

    val density = androidx.compose.ui.platform.LocalDensity.current
    val initialOffsetY = remember { with(density) { 24.dp.toPx() } }

    val animAlpha = remember { androidx.compose.animation.core.Animatable(0f) }
    val animOffsetY = remember { androidx.compose.animation.core.Animatable(initialOffsetY) }

    LaunchedEffect(message.messageId) {
        this.launch {
            animAlpha.animateTo(
                targetValue = 1f,
                animationSpec = androidx.compose.animation.core.tween(durationMillis = 300, easing = androidx.compose.animation.core.LinearOutSlowInEasing)
            )
        }
        this.launch {
            animOffsetY.animateTo(
                targetValue = 0f,
                animationSpec = androidx.compose.animation.core.spring(
                    dampingRatio = androidx.compose.animation.core.Spring.DampingRatioLowBouncy,
                    stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
                )
            )
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .graphicsLayer {
                alpha = animAlpha.value
                translationY = animOffsetY.value
            },
        horizontalArrangement = if (isOutgoing) Arrangement.End else Arrangement.Start
    ) {
        Column(
            horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start
        ) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 14.dp,
                    topEnd = 14.dp,
                    bottomStart = if (isOutgoing) 14.dp else 2.dp,
                    bottomEnd = if (isOutgoing) 2.dp else 14.dp
                ),
                color = bubbleColor,
                shadowElevation = 1.dp,
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .pointerInput(message.messageId) {
                        detectTapGestures(
                            onLongPress = { onLongClick() }
                        )
                    }
                    .testTag("message_bubble_${message.messageId}")
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp).animateContentSize()) {

                    // 1. Audio / Voice Note Message Type
                    if (message.mediaType == "AUDIO" || message.text.contains("Voice Note")) {
                        VoiceNoteWaveformPlayer(
                            message = message,
                            isOutgoing = isOutgoing
                        )
                    }

                    // 2. Video Message Type
                    else if (message.mediaType == "VIDEO" || (message.mediaUrl.isNotBlank() && (message.mediaUrl.endsWith(".mp4") || message.mediaUrl.endsWith(".mkv") || message.mediaUrl.endsWith(".mov")))) {
                        val isMediaSending = isOutgoing && (message.status == "SENDING" || message.status == "PENDING")
                        if (!allowMediaLoad && !isMediaSending) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { manualDownloadApproved = true }
                                    .testTag("manual_media_download_prompt_${message.messageId}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Download,
                                        contentDescription = strings.tapToDownloadMedia,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "${strings.tapToDownloadMedia} ($mediaAutoDownload)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "VIDEO",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.Black)
                                    .clickable { if (!isMediaSending) onVideoClick(message.mediaUrl) },
                                contentAlignment = Alignment.Center
                            ) {
                                if (message.mediaUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = message.mediaUrl,
                                        contentDescription = "Video Thumbnail",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                if (isMediaSending) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.55f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(36.dp),
                                                color = Color.White,
                                                strokeWidth = 3.dp
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = Icons.Default.Schedule,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "Sending video...",
                                                    color = Color.White,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.Black.copy(alpha = 0.6f),
                                        modifier = Modifier.size(50.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = "Play Video",
                                                tint = Color.White,
                                                modifier = Modifier.size(32.dp)
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = Color.Black.copy(alpha = 0.7f),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.Videocam, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("VIDEO", fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }

                    // 3. Image Message Type
                    else if (message.mediaType == "IMAGE" || (message.mediaUrl.isNotBlank() && message.mediaType != "PRODUCT" && message.mediaType != "FILE" && message.mediaType != "LOCATION" && message.mediaType != "CONTACT")) {
                        val isMediaSending = isOutgoing && (message.status == "SENDING" || message.status == "PENDING")
                        if (!allowMediaLoad && !isMediaSending) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { manualDownloadApproved = true }
                                    .testTag("manual_media_download_prompt_${message.messageId}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Download,
                                        contentDescription = strings.tapToDownloadMedia,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "${strings.tapToDownloadMedia} ($mediaAutoDownload)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            ) {
                                AsyncImage(
                                    model = message.mediaUrl.ifBlank { "https://images.unsplash.com/photo-1523275335684-37898b6baf30?w=600" },
                                    contentDescription = "Attached Image",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clickable { if (!isMediaSending) onImageClick(message.mediaUrl) }
                                        .testTag("chat_message_image")
                                )

                                if (isMediaSending) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.5f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(36.dp),
                                                color = Color.White,
                                                strokeWidth = 3.dp
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = Icons.Default.Schedule,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "Sending image...",
                                                    color = Color.White,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }

                    // 4. File / Document Message Type
                    else if (message.mediaType == "FILE") {
                        val isFileSending = isOutgoing && (message.status == "SENDING" || message.status == "PENDING")
                        val fileName = remember(message.text, message.mediaUrl) {
                            if (message.text.isNotBlank() && !message.text.startsWith("file_")) message.text else File(message.mediaUrl).name
                        }
                        val fileSizeStr = remember(message.mediaUrl) {
                            val file = File(message.mediaUrl)
                            if (file.exists()) {
                                val kb = file.length() / 1024.0
                                val mb = kb / 1024.0
                                when {
                                    mb >= 1.0 -> String.format(Locale.getDefault(), "%.1f MB", mb)
                                    kb >= 1.0 -> String.format(Locale.getDefault(), "%.1f KB", kb)
                                    else -> "${file.length()} Bytes"
                                }
                            } else {
                                "Tap to view details"
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { if (!isFileSending) onDocumentClick(message) }
                                .testTag("file_message_card_${message.messageId}")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFF7F66FF)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.InsertDriveFile, contentDescription = null, tint = Color.White)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = fileName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (isFileSending) {
                                            Icon(Icons.Default.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(11.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }
                                        Text(
                                            text = if (isFileSending) "Sending..." else fileSizeStr,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (isFileSending) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = EmeraldPrimary, strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Default.OpenInNew, contentDescription = "Open document", tint = EmeraldPrimary)
                                }
                            }
                        }
                    }

                    // 5. Location Card
                    else if (message.mediaType == "LOCATION" || message.text.startsWith("📍")) {
                        val locationQuery = remember(message.text) {
                            message.text.removePrefix("📍 Shared Location:").removePrefix("📍").trim()
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF009688).copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val geoUri = Uri.parse("geo:0,0?q=${Uri.encode(locationQuery)}")
                                    val mapIntent = Intent(Intent.ACTION_VIEW, geoUri)
                                    try {
                                        context.startActivity(mapIntent)
                                    } catch (e: Exception) {
                                        clipboardManager.setText(AnnotatedString(locationQuery))
                                        Toast.makeText(context, "Location copied: $locationQuery", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .testTag("location_message_card_${message.messageId}")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFF009688).copy(alpha = 0.15f),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.LocationOn,
                                            contentDescription = "Shared location",
                                            tint = Color(0xFF009688),
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Shared Location",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF009688)
                                    )
                                    Text(
                                        text = locationQuery.ifBlank { message.text },
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Tap to open in Maps",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    Icons.Default.Directions,
                                    contentDescription = "Directions",
                                    tint = Color(0xFF009688),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // 6. Contact Card
                    else if (message.mediaType == "CONTACT" || message.text.startsWith("👤")) {
                        val (contactName, contactPhone) = remember(message.text) {
                            val clean = message.text.removePrefix("👤 Contact:").removePrefix("👤").trim()
                            val openParen = clean.lastIndexOf('(')
                            val closeParen = clean.lastIndexOf(')')
                            if (openParen in 1 until closeParen) {
                                clean.substring(0, openParen).trim() to clean.substring(openParen + 1, closeParen).trim()
                            } else {
                                clean to ""
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF0288D1).copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .testTag("contact_message_card_${message.messageId}")
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFF0288D1).copy(alpha = 0.15f),
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = contactName.take(1).uppercase().ifBlank { "C" },
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF0288D1)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Contact Card",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF0288D1)
                                        )
                                        Text(
                                            text = contactName.ifBlank { message.text },
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (contactPhone.isNotBlank()) {
                                            Text(
                                                text = contactPhone,
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    if (contactPhone.isNotBlank()) {
                                        TextButton(
                                            onClick = { onCallContact(contactName, contactPhone, false) },
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                        ) {
                                            Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(16.dp), tint = EmeraldPrimary)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Call", fontSize = 12.sp, color = EmeraldPrimary, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                    TextButton(
                                        onClick = {
                                            val clipText = if (contactPhone.isNotBlank()) "$contactName ($contactPhone)" else contactName
                                            clipboardManager.setText(AnnotatedString(clipText))
                                            Toast.makeText(context, "Contact copied", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF0288D1))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Copy", fontSize = 12.sp, color = Color(0xFF0288D1), fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }

                    // 7. Product Card from Isoko
                    else if (message.mediaType == "PRODUCT" || message.text.startsWith("🛍️")) {
                        val isProductSending = isOutgoing && (message.status == "SENDING" || message.status == "PENDING")
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isDarkSurface) Color(0xFF2B2310) else Color(0xFFFFFBEB),
                            border = androidx.compose.foundation.BorderStroke(1.dp, GoldAccent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Storefront, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("ISOKO MARKETPLACE ITEM", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = GoldAccent)
                                    if (isProductSending) {
                                        Spacer(modifier = Modifier.weight(1f))
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), color = GoldAccent, strokeWidth = 1.5.dp)
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))

                                if (message.mediaUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = message.mediaUrl,
                                        contentDescription = "Product Image",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(130.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                }

                                Text(
                                    text = message.text,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                // Show Order Now button for shared products
                                val sharedProduct = products.find { message.text.contains(it.title) }
                                if (sharedProduct != null) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = CurrencyFormatter.formatPrice(sharedProduct.price, preferredCurrency, sharedProduct.currency),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldPrimary
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Button(
                                        onClick = { onOrderNow(sharedProduct) },
                                        colors = ButtonDefaults.buttonColors(containerColor = GoldAccent),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Default.ShoppingCart, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Order Now in Chat", fontSize = 12.sp)
                                    }
                                }

                                if (message.text.contains("TRANSACTION COMPLETED") || message.text.contains("DEAL CLOSED")) {
                                    val foundOrder = orders.find { message.text.contains(it.productTitle) || message.text.contains(it.orderId) }
                                    if (foundOrder != null) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Button(
                                            onClick = { onOrderClick(foundOrder) },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .defaultMinSize(minHeight = 48.dp),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Default.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Track Order Handling", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 8. Call History Bubble
                    else if (message.mediaType == "CALL" || message.text.contains("Voice Call") || message.text.contains("Video Call") || message.text.contains("Missed Call")) {
                        val isVideo = message.text.contains("Video Call")
                        val isMissed = message.text.contains("Missed")
                        val isUnanswered = isMissed || message.text.contains("No answer", ignoreCase = true) || message.text.contains("(0s)")
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .testTag("call_history_card_${message.messageId}")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isMissed -> MaterialTheme.colorScheme.errorContainer
                                                isUnanswered -> MaterialTheme.colorScheme.surfaceContainerHighest
                                                else -> EmeraldContainer
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Phone,
                                        contentDescription = null,
                                        tint = when {
                                            isMissed -> MaterialTheme.colorScheme.error
                                            isUnanswered -> MaterialTheme.colorScheme.onSurfaceVariant
                                            else -> EmeraldPrimary
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = message.text,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = if (isMissed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = when {
                                            isMissed -> "Tap to call back"
                                            isUnanswered -> "No answer"
                                            else -> "Call completed"
                                        },
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onCallClick(isVideo) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Phone,
                                        contentDescription = "Call Back",
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Standard Text Content
                    if (message.text.isNotBlank() &&
                        message.mediaType != "PRODUCT" &&
                        !message.text.startsWith("🛍️") &&
                        message.mediaType != "FILE" &&
                        message.mediaType != "AUDIO" &&
                        message.mediaType != "CALL" &&
                        message.mediaType != "LOCATION" &&
                        !message.text.startsWith("📍") &&
                        message.mediaType != "CONTACT" &&
                        !message.text.startsWith("👤") &&
                        !message.text.contains("Voice Call") &&
                        !message.text.contains("Video Call") &&
                        !message.text.contains("Missed Call")
                    ) {
                        Text(
                            text = message.text,
                            fontSize = 15.sp,
                            color = bubbleTextColor,
                            lineHeight = 20.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    // Time & Delivery Status Ticks
                    Row(
                        modifier = Modifier.wrapContentWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = timeStr,
                            fontSize = 10.sp,
                            color = timestampColor
                        )

                        if (isOutgoing) {
                            Spacer(modifier = Modifier.width(4.dp))
                            val (icon, tint) = when (message.status) {
                                "SENDING", "PENDING" -> Icons.Default.Schedule to timestampColor
                                "READ" -> Icons.Default.DoneAll to ReadBlue
                                "DELIVERED" -> Icons.Default.DoneAll to timestampColor
                                else -> Icons.Default.Check to timestampColor
                            }
                            Icon(
                                imageVector = icon,
                                contentDescription = message.status,
                                tint = tint,
                                modifier = Modifier
                                    .size(15.dp)
                                    .testTag("message_status_${message.status.lowercase()}")
                            )
                        }
                    }
                }
            }

            if (message.reactions.isNotBlank()) {
                val reactionList = message.reactions.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                if (reactionList.isNotEmpty()) {
                    val groupedReactions = reactionList.groupingBy { it }.eachCount()
                    Row(
                        modifier = Modifier
                            .padding(top = 2.dp, start = 4.dp, end = 4.dp)
                            .testTag("message_reactions_${message.messageId}"),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        groupedReactions.forEach { (emoji, count) ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shadowElevation = 1.dp,
                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onLongClick() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(text = emoji, fontSize = 13.sp)
                                    if (count > 1) {
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = count.toString(),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}




@Composable
fun ChatDetailScreen(
    conversation: ConversationEntity? = null,
    messages: List<MessageEntity> = emptyList(),
    products: List<ProductEntity> = emptyList(),
    orders: List<OrderEntity> = emptyList(),
    currentUser: UserEntity? = null,
    negotiations: List<com.example.data.local.entity.NegotiationEntity> = emptyList(),
    onSendMessage: (text: String, mediaUrl: String, mediaType: String) -> Unit = { _, _, _ -> },
    onToggleReaction: (messageId: String, emoji: String) -> Unit = { _, _ -> },
    onStartCall: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onUpdateGroupMembers: (conversationId: String, memberIds: String, adminIds: String, count: Int) -> Unit = { _, _, _, _ -> },
    onUpdateGroupDetails: (conversationId: String, title: String, description: String) -> Unit = { _, _, _ -> },
    onOrderClick: (OrderEntity) -> Unit = {},
    onOrderNow: (ProductEntity) -> Unit = {},
    onPlaceOrder: (ProductEntity, Int, String, String, String) -> Unit = { _, _, _, _, _ -> },
    onCheckCheckoutReadiness: (suspend () -> com.example.data.PaymentGatewayHealth)? = null,
    onVerifyAndSubmitOrder: (suspend (
        ProductEntity,
        Int,
        String,
        String,
        String,
        String,
        String,
        String,
        String
    ) -> Result<String>)? = null,
    onTypingStatusChanged: (Boolean) -> Unit = {},
    onClearChat: () -> Unit = {},
    onProposeBid: (productId: String, bidPrice: Double) -> Unit = { _, _ -> },
    onUpdateNegotiationStatus: (negotiationId: String, status: String) -> Unit = { _, _ -> },
    onUpdateWallpaper: (color: String, pattern: String) -> Unit = { _, _ -> },
    mediaAutoDownload: String = LocalMediaAutoDownloadPolicy.current,
    allConversations: List<ConversationEntity> = emptyList(),
    friendRequests: List<FriendRequestEntity> = emptyList(),
    preferredCurrency: String = "BIF",
    defaultRegion: String = "Bujumbura",
    onOpenConversation: (String) -> Unit = {},
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    ChatDetailScreenContent(
        conversation = conversation,
        messages = messages,
        products = products,
        orders = orders,
        currentUser = currentUser,
        negotiations = negotiations,
        onSendMessage = onSendMessage,
        onToggleReaction = onToggleReaction,
        onStartCall = onStartCall,
        onUpdateGroupMembers = onUpdateGroupMembers,
        onUpdateGroupDetails = onUpdateGroupDetails,
        onOrderClick = onOrderClick,
        onOrderNow = onOrderNow,
        onPlaceOrder = onPlaceOrder,
        onCheckCheckoutReadiness = onCheckCheckoutReadiness,
        onVerifyAndSubmitOrder = onVerifyAndSubmitOrder,
        onTypingStatusChanged = onTypingStatusChanged,
        onClearChat = onClearChat,
        onProposeBid = onProposeBid,
        onUpdateNegotiationStatus = onUpdateNegotiationStatus,
        onUpdateWallpaper = onUpdateWallpaper,
        mediaAutoDownload = mediaAutoDownload,
        allConversations = allConversations,
        friendRequests = friendRequests,
        preferredCurrency = preferredCurrency,
        defaultRegion = defaultRegion,
        onOpenConversation = onOpenConversation,
        onBack = onBack,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreenContent(
    conversation: ConversationEntity?,
    messages: List<MessageEntity>,
    products: List<ProductEntity> = emptyList(),
    orders: List<OrderEntity> = emptyList(),
    currentUser: UserEntity? = null,
    negotiations: List<com.example.data.local.entity.NegotiationEntity> = emptyList(),
    onSendMessage: (text: String, mediaUrl: String, mediaType: String) -> Unit,
    onToggleReaction: (messageId: String, emoji: String) -> Unit = { _, _ -> },
    onStartCall: (String, String, Boolean) -> Unit,
    onUpdateGroupMembers: (conversationId: String, memberIds: String, adminIds: String, count: Int) -> Unit = { _, _, _, _ -> },
    onUpdateGroupDetails: (conversationId: String, title: String, description: String) -> Unit = { _, _, _ -> },
    onOrderClick: (OrderEntity) -> Unit = {},
    onTypingStatusChanged: (Boolean) -> Unit = {},
    onClearChat: () -> Unit = {},
    onProposeBid: (productId: String, bidPrice: Double) -> Unit = { _, _ -> },
    onUpdateNegotiationStatus: (negotiationId: String, status: String) -> Unit = { _, _ -> },
    onOrderNow: (ProductEntity) -> Unit = {},
    onPlaceOrder: (ProductEntity, Int, String, String, String) -> Unit = { _, _, _, _, _ -> },
    onCheckCheckoutReadiness: (suspend () -> com.example.data.PaymentGatewayHealth)? = null,
    onVerifyAndSubmitOrder: (suspend (
        ProductEntity,
        Int,
        String,
        String,
        String,
        String,
        String,
        String,
        String
    ) -> Result<String>)? = null,
    onUpdateWallpaper: (color: String, pattern: String) -> Unit = { _, _ -> },
    mediaAutoDownload: String = LocalMediaAutoDownloadPolicy.current,
    allConversations: List<ConversationEntity> = emptyList(),
    friendRequests: List<FriendRequestEntity> = emptyList(),
    preferredCurrency: String = "BIF",
    defaultRegion: String = "Bujumbura",
    onOpenConversation: (String) -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var textInput by remember { mutableStateOf("") }

    var lastSentTypingState by remember { mutableStateOf(false) }
    LaunchedEffect(textInput) {
        if (textInput.isNotEmpty()) {
            if (!lastSentTypingState) {
                lastSentTypingState = true
                onTypingStatusChanged(true)
            }
            delay(3000)
            if (lastSentTypingState) {
                lastSentTypingState = false
                onTypingStatusChanged(false)
            }
        } else {
            if (lastSentTypingState) {
                lastSentTypingState = false
                onTypingStatusChanged(false)
            }
        }
    }
    var previewImageUrl by remember { mutableStateOf<String?>(null) }
    var previewVideoUrl by remember { mutableStateOf<String?>(null) }
    var documentToPreview by remember { mutableStateOf<MessageEntity?>(null) }
    var showAttachmentSheet by remember { mutableStateOf(false) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var showProductPickerModal by remember { mutableStateOf(false) }
    var showLocationPickerDialog by remember { mutableStateOf(false) }
    var showContactPickerDialog by remember { mutableStateOf(false) }
    var productForQuickOrder by remember { mutableStateOf<ProductEntity?>(null) }
    var negotiationForCheckout by remember { mutableStateOf<Pair<ProductEntity, com.example.data.local.entity.NegotiationEntity>?>(null) }
    var showWallpaperPicker by remember { mutableStateOf(false) }
    var showContactInfoScreen by remember { mutableStateOf(false) }
    var showGroupInfoScreen by remember { mutableStateOf(false) }
    var selectedBgColor by remember(currentUser?.chatWallpaperColor) {
        val colorStr = currentUser?.chatWallpaperColor ?: "0xFFE5DDD5"
        try {
            mutableStateOf(Color(android.graphics.Color.parseColor(colorStr.replace("0x", "#"))))
        } catch (e: Exception) {
            mutableStateOf(Color(0xFFE5DDD5))
        }
    }
    var selectedPattern by remember(currentUser?.chatWallpaperPattern) {
        mutableStateOf(currentUser?.chatWallpaperPattern ?: "None")
    }
    var showMenu by remember { mutableStateOf(false) }
    var isSearchingChat by remember { mutableStateOf(false) }
    var chatSearchQuery by remember { mutableStateOf("") }
    var showClearChatConfirmation by remember { mutableStateOf(false) }
    var selectedReactionMessageId by remember { mutableStateOf<String?>(null) }

    // Voice Note Recording state & MediaRecorder
    var isRecordingVoiceNote by remember { mutableStateOf(false) }
    var voiceTimerSeconds by remember { mutableIntStateOf(0) }
    var currentRecordedFile by remember { mutableStateOf<File?>(null) }
    var mediaRecorder by remember { mutableStateOf<MediaRecorder?>(null) }

    val context = LocalContext.current
    val listState = rememberLazyListState()

    BackHandler(
        enabled = showContactInfoScreen || showGroupInfoScreen || showWallpaperPicker ||
            showProductPickerModal || showLocationPickerDialog || showContactPickerDialog ||
            documentToPreview != null || previewImageUrl != null || previewVideoUrl != null ||
            selectedReactionMessageId != null || showClearChatConfirmation ||
            isSearchingChat || showEmojiPicker || showAttachmentSheet
    ) {
        when {
            previewImageUrl != null -> previewImageUrl = null
            previewVideoUrl != null -> previewVideoUrl = null
            documentToPreview != null -> documentToPreview = null
            selectedReactionMessageId != null -> selectedReactionMessageId = null
            showClearChatConfirmation -> showClearChatConfirmation = false
            showWallpaperPicker -> showWallpaperPicker = false
            showProductPickerModal -> showProductPickerModal = false
            showLocationPickerDialog -> showLocationPickerDialog = false
            showContactPickerDialog -> showContactPickerDialog = false
            showContactInfoScreen -> showContactInfoScreen = false
            showGroupInfoScreen -> showGroupInfoScreen = false
            isSearchingChat -> {
                isSearchingChat = false
                chatSearchQuery = ""
            }
            showEmojiPicker -> showEmojiPicker = false
            showAttachmentSheet -> showAttachmentSheet = false
        }
    }

    // Play-policy compliant Activity Result Launchers for real media & files
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri?.let {
            val result = copyUriToLocalStorage(context, it, "img")
            if (result != null) {
                onSendMessage("Photo: ${result.first}", result.second, "IMAGE")
            } else {
                onSendMessage("Photo", it.toString(), "IMAGE")
            }
        }
    }

    val videoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri?.let {
            val result = copyUriToLocalStorage(context, it, "vid")
            if (result != null) {
                onSendMessage("📹 Video: ${result.first}", result.second, "VIDEO")
            } else {
                onSendMessage("📹 Video", it.toString(), "VIDEO")
            }
        }
    }

    val documentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            val result = copyUriToLocalStorage(context, it, "doc")
            if (result != null) {
                onSendMessage(result.first, result.second, "FILE")
            } else {
                val name = getFileNameFromUri(context, it) ?: "Document.pdf"
                onSendMessage(name, it.toString(), "FILE")
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        bitmap?.let {
            try {
                val file = File(context.filesDir, "cam_${System.currentTimeMillis()}.jpg")
                FileOutputStream(file).use { out ->
                    it.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
                onSendMessage("Photo", file.absolutePath, "IMAGE")
            } catch (e: Exception) {
                Log.e("ChatDetailScreen", "Error saving camera photo: ${e.message}")
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            cameraLauncher.launch(null)
        } else {
            Toast.makeText(context, "Camera permission is required to capture photos", Toast.LENGTH_SHORT).show()
        }
    }

    val launchCameraWithPermission: () -> Unit = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            cameraLauncher.launch(null)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            isRecordingVoiceNote = true
        } else {
            Toast.makeText(context, "Microphone permission is required to record voice notes", Toast.LENGTH_SHORT).show()
        }
    }

    // Timer effect and MediaRecorder for voice note recording
    LaunchedEffect(isRecordingVoiceNote) {
        if (isRecordingVoiceNote) {
            voiceTimerSeconds = 0
            val file = File(context.cacheDir, "vn_rec_${System.currentTimeMillis()}.m4a")
            currentRecordedFile = file
            try {
                val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    MediaRecorder(context)
                } else {
                    @Suppress("DEPRECATION")
                    MediaRecorder()
                }
                mr.setAudioSource(MediaRecorder.AudioSource.MIC)
                mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                mr.setOutputFile(file.absolutePath)
                mr.prepare()
                mr.start()
                mediaRecorder = mr
            } catch (e: Exception) {
                Log.e("ChatDetailScreen", "MediaRecorder setup: ${e.message}")
            }
            while (isRecordingVoiceNote) {
                delay(1000L)
                voiceTimerSeconds++
            }
        } else {
            try {
                mediaRecorder?.stop()
                mediaRecorder?.release()
                mediaRecorder = null
            } catch (e: Exception) {
                // ignore
            }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    val isGroup = conversation?.isGroup == true
    val callTargetName = remember(conversation, isGroup) {
        if (isGroup) conversation?.groupTitle?.ifBlank { conversation?.participantName } ?: "Group Chat"
        else conversation?.participantName ?: "Chat"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("chat_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                },
                title = {
                    val statusText = remember(conversation?.isOnline, conversation?.lastSeenTimestamp, conversation?.isTyping, isGroup, conversation?.memberCount) {
                        if (conversation?.isTyping == true) {
                            "typing..."
                        } else if (isGroup) {
                            "${conversation?.memberCount ?: 1} members"
                        } else {
                            com.example.util.TimeUtils.formatLastSeenStatus(
                                conversation?.isOnline == true,
                                conversation?.lastSeenTimestamp ?: 0L
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (isGroup) showGroupInfoScreen = true
                                else showContactInfoScreen = true
                            }
                            .padding(vertical = 4.dp)
                            .testTag("chat_header_contact_info_trigger")
                    ) {
                        Box {
                            if (isGroup) {
                                Surface(
                                    shape = CircleShape,
                                    color = EmeraldContainer,
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Groups, contentDescription = null, tint = EmeraldDark, modifier = Modifier.size(22.dp))
                                    }
                                }
                            } else {
                                UserAvatar(
                                    name = callTargetName,
                                    avatarUrl = conversation?.participantAvatar,
                                    size = 38.dp,
                                    testTag = "chat_header_avatar"
                                )
                            }
                            if (!isGroup && conversation?.isOnline == true) {
                                Box(
                                    modifier = Modifier
                                        .size(13.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                        .padding(2.dp)
                                        .clip(CircleShape)
                                        .background(OnlineGreen)
                                        .align(Alignment.BottomEnd)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column {
                            Text(
                                text = callTargetName,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!isGroup && conversation?.isOnline == true && conversation?.isTyping != true) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF86EFAC))
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(
                                    text = statusText,
                                    color = if (conversation?.isTyping == true) GoldLight else if (conversation?.isOnline == true) Color(0xFF86EFAC) else Color.White.copy(0.85f),
                                    fontWeight = if (conversation?.isOnline == true) FontWeight.SemiBold else FontWeight.Normal,
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (conversation != null) {
                                onStartCall(callTargetName, conversation.participantPhone, false)
                            }
                        },
                        modifier = Modifier.testTag("chat_voice_call_button")
                    ) {
                        Icon(Icons.Default.Phone, contentDescription = "Voice Call", tint = Color.White)
                    }
                    IconButton(
                        onClick = {
                            if (conversation != null) {
                                onStartCall(callTargetName, conversation.participantPhone, true)
                            }
                        },
                        modifier = Modifier.testTag("chat_video_call_button")
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = "Video Call", tint = Color.White)
                    }
                    Box {
                        IconButton(
                            onClick = { showMenu = !showMenu },
                            modifier = Modifier.testTag("chat_more_options_button")
                        ) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Options", tint = Color.White)
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (isGroup) "Group Info" else "View Contact") },
                                onClick = {
                                    showMenu = false
                                    if (isGroup) showGroupInfoScreen = true else showContactInfoScreen = true
                                },
                                leadingIcon = {
                                    Icon(if (isGroup) Icons.Default.Groups else Icons.Default.Person, contentDescription = null)
                                },
                                modifier = Modifier.testTag("chat_menu_info_item")
                            )
                            DropdownMenuItem(
                                text = { Text("Search Chat") },
                                onClick = {
                                    showMenu = false
                                    isSearchingChat = !isSearchingChat
                                    if (!isSearchingChat) chatSearchQuery = ""
                                },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                modifier = Modifier.testTag("search_chat_menu_item")
                            )
                            DropdownMenuItem(
                                text = { Text("Share Isoko Product") },
                                onClick = {
                                    showMenu = false
                                    showProductPickerModal = true
                                },
                                leadingIcon = { Icon(Icons.Default.Storefront, contentDescription = null) }
                            )
                            DropdownMenuItem(
                                text = { Text("Chat Wallpaper") },
                                onClick = {
                                    showMenu = false
                                    showWallpaperPicker = true
                                },
                                leadingIcon = { Icon(Icons.Default.Wallpaper, contentDescription = null) },
                                modifier = Modifier.testTag("chat_wallpaper_menu_item")
                            )
                            DropdownMenuItem(
                                text = { Text("Clear Chat") },
                                onClick = {
                                    showMenu = false
                                    showClearChatConfirmation = true
                                },
                                leadingIcon = { Icon(Icons.Default.DeleteSweep, contentDescription = null) },
                                modifier = Modifier.testTag("clear_chat_menu_item")
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = EmeraldPrimary)
            )
        },
        modifier = modifier
    ) { innerPadding ->
        if (showClearChatConfirmation) {
            AlertDialog(
                onDismissRequest = { showClearChatConfirmation = false },
                modifier = Modifier.testTag("clear_chat_dialog"),
                icon = { Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = Color.Red, modifier = Modifier.size(36.dp)) },
                title = { Text("Clear Chat Messages?", fontWeight = FontWeight.Bold) },
                text = { Text("Are you sure you want to clear all messages in this conversation? This action cannot be undone.") },
                confirmButton = {
                    Button(
                        onClick = {
                            showClearChatConfirmation = false
                            onClearChat()
                            Toast.makeText(context, "Chat history cleared", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Red),
                        modifier = Modifier.testTag("confirm_clear_chat_button")
                    ) {
                        Text("Clear", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showClearChatConfirmation = false },
                        modifier = Modifier.testTag("cancel_clear_chat_button")
                    ) {
                        Text("Cancel")
                    }
                }
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Render Custom Chat Background Color & Pattern
            ChatPatternBackground(
                bgColor = selectedBgColor,
                pattern = selectedPattern,
                modifier = Modifier.fillMaxSize()
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
            ) {
                // Specialized Shop / Inquiry / Order Bargaining Header (underscore-safe productId & buyerId matching)
                val matchedOrderForChat = remember(conversation, orders) {
                    val id = conversation?.conversationId ?: ""
                    if (id.startsWith("conv_order_")) {
                        val rest = id.removePrefix("conv_order_")
                        orders.find { order ->
                            rest == order.orderId ||
                                rest.startsWith("${order.orderId}_") ||
                                (order.productId.isNotBlank() && (rest == order.productId || rest.startsWith("${order.productId}_")))
                        }
                    } else null
                }

                val associatedProduct = remember(conversation, products, matchedOrderForChat) {
                    val id = conversation?.conversationId ?: ""
                    val convRest = when {
                        id.startsWith("shop_inquiry_") -> id.removePrefix("shop_inquiry_")
                        id.startsWith("conv_order_") -> id.removePrefix("conv_order_")
                        else -> ""
                    }
                    if (convRest.isNotEmpty()) {
                        products
                            .filter { convRest == it.productId || convRest.startsWith("${it.productId}_") }
                            .maxByOrNull { it.productId.length }
                            ?: matchedOrderForChat?.let { ord -> products.find { it.productId == ord.productId } }
                    } else null
                }

                if (matchedOrderForChat != null && associatedProduct == null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOrderClick(matchedOrderForChat) }
                            .testTag("chat_order_tracking_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.LocalShipping, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = matchedOrderForChat.productTitle,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Order • ${matchedOrderForChat.status} • ${CurrencyFormatter.formatPrice(matchedOrderForChat.productPrice * matchedOrderForChat.quantity, preferredCurrency, "BIF")}",
                                    fontSize = 11.sp,
                                    color = EmeraldPrimary
                                )
                            }
                            TextButton(onClick = { onOrderClick(matchedOrderForChat) }) {
                                Text("Track", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (associatedProduct != null) {
                    val buyerId = remember(conversation, associatedProduct, currentUser, matchedOrderForChat) {
                        val id = conversation?.conversationId ?: ""
                        when {
                            id.startsWith("shop_inquiry_") -> {
                                id.removePrefix("shop_inquiry_${associatedProduct.productId}_")
                                    .ifBlank { currentUser?.userId ?: "usr_self_101" }
                            }
                            id.startsWith("conv_order_") -> {
                                matchedOrderForChat?.buyerId?.takeIf { it.isNotBlank() }
                                    ?: id.removePrefix("conv_order_${associatedProduct.productId}_")
                                        .takeIf { it.isNotBlank() && it != id }
                                    ?: currentUser?.userId ?: "usr_self_101"
                            }
                            else -> currentUser?.userId ?: "usr_self_101"
                        }
                    }

                    val activeNegotiation = remember(negotiations, associatedProduct, buyerId) {
                        negotiations.find { it.productId == associatedProduct.productId && it.buyerId == buyerId }
                            ?: negotiations.find { it.productId == associatedProduct.productId }
                    }

                    val isSeller = remember(currentUser, associatedProduct) {
                        currentUser?.userId == associatedProduct.sellerId
                    }

                    var userRole by remember(isSeller) {
                        mutableStateOf(if (isSeller) "SELLER" else "BUYER")
                    }

                    val formatProdAmount: (Double) -> String = { amount ->
                        CurrencyFormatter.formatCompactPrice(
                            amountBif = CurrencyFormatter.toBif(amount, associatedProduct.currency),
                            targetCurrency = preferredCurrency
                        )
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 3.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            // Header Row with Role Switcher + Order link if present
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Chat,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Inquiry Bargain • Isoko Shop",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (matchedOrderForChat != null) {
                                        Surface(
                                            shape = CircleShape,
                                            color = EmeraldContainer,
                                            modifier = Modifier
                                                .clickable { onOrderClick(matchedOrderForChat) }
                                                .testTag("chat_order_track_chip")
                                        ) {
                                            Text(
                                                text = "Track Order",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = EmeraldDark,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }

                                    // Role Badge / Switcher (Seller-only toggle)
                                    if (isSeller) {
                                        Surface(
                                            shape = CircleShape,
                                            color = if (userRole == "BUYER") Color(0xFFEFF6FF) else Color(0xFFFEF3C7),
                                            modifier = Modifier
                                                .clickable {
                                                    userRole = if (userRole == "BUYER") "SELLER" else "BUYER"
                                                }
                                                .testTag("inquiry_role_switcher")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.SwapHoriz,
                                                    contentDescription = "Switch Role",
                                                    tint = if (userRole == "BUYER") Color(0xFF2563EB) else Color(0xFFD97706),
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = if (userRole == "BUYER") "Buyer" else "Seller",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 10.sp,
                                                    color = if (userRole == "BUYER") Color(0xFF2563EB) else Color(0xFFB45309)
                                                )
                                            }
                                        }
                                    } else {
                                        Surface(
                                            shape = CircleShape,
                                            color = Color(0xFFEFF6FF),
                                            modifier = Modifier.testTag("inquiry_role_badge")
                                        ) {
                                            Text(
                                                text = "Buyer",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp,
                                                color = Color(0xFF2563EB),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Action Area based on active role
                            if (userRole == "BUYER") {
                                Column {
                                    NegotiationView(
                                        product = associatedProduct,
                                        currentBid = activeNegotiation?.bidPrice,
                                        status = activeNegotiation?.status,
                                        preferredCurrency = preferredCurrency,
                                        onBidProposed = { bidPrice ->
                                            onProposeBid(associatedProduct.productId, bidPrice)
                                            onSendMessage(
                                                "🏷️ PROPOSAL: I would like to negotiate a discount for '${associatedProduct.title}'. Can we do ${formatProdAmount(bidPrice)} instead of ${formatProdAmount(associatedProduct.price)}? 😊",
                                                "",
                                                ""
                                            )
                                        }
                                    )

                                    if (activeNegotiation?.status == "ACCEPTED") {
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Button(
                                            onClick = {
                                                negotiationForCheckout = Pair(
                                                    associatedProduct.copy(price = activeNegotiation.bidPrice),
                                                    activeNegotiation
                                                )
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("finalize_checkout_button")
                                        ) {
                                            Icon(Icons.Default.ShoppingBag, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Finalize Order & Checkout (${formatProdAmount(activeNegotiation.bidPrice)})", fontWeight = FontWeight.Bold)
                                        }
                                    } else if (activeNegotiation?.status == "ORDER_CONFIRMED") {
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = EmeraldContainer,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldPrimary)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = "Deal Closed! You purchased this item for ${formatProdAmount(activeNegotiation.bidPrice)}. Shipping is underway! 📦",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = EmeraldDark
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                // SELLER PANEL VIEW
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Storefront, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Seller Bargaining Desk", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))

                                        if (activeNegotiation == null) {
                                            Text(
                                                text = "Waiting for buyer to send a negotiation offer...",
                                                fontSize = 11.sp,
                                                fontStyle = FontStyle.Italic,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        } else {
                                            when (activeNegotiation.status) {
                                                "PENDING" -> {
                                                    Column {
                                                        Text(
                                                            text = "Buyer proposed a discounted rate of: ${formatProdAmount(activeNegotiation.bidPrice)} (Original: ${formatProdAmount(associatedProduct.price)})",
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                        Spacer(modifier = Modifier.height(10.dp))
                                                        Row(
                                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                            modifier = Modifier.fillMaxWidth()
                                                        ) {
                                                            Button(
                                                                onClick = {
                                                                    onUpdateNegotiationStatus(activeNegotiation.negotiationId, "ACCEPTED")
                                                                    onSendMessage(
                                                                        "✅ DISCOUNT APPROVED: Seller agreed to price of ${formatProdAmount(activeNegotiation.bidPrice)}! You can finalize your order below. 🤝",
                                                                        "",
                                                                        ""
                                                                    )
                                                                },
                                                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                                                shape = RoundedCornerShape(10.dp),
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .defaultMinSize(minHeight = 48.dp)
                                                                    .testTag("accept_bid_button")
                                                            ) {
                                                                Text("Accept Offer", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                            }

                                                            Button(
                                                                onClick = {
                                                                    onUpdateNegotiationStatus(activeNegotiation.negotiationId, "DECLINED")
                                                                    onSendMessage(
                                                                        "❌ OFFER COUNTERED: Seller did not accept offer of ${formatProdAmount(activeNegotiation.bidPrice)}. Let's negotiate again.",
                                                                        "",
                                                                        ""
                                                                    )
                                                                },
                                                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                                                shape = RoundedCornerShape(10.dp),
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .defaultMinSize(minHeight = 48.dp)
                                                                    .testTag("decline_bid_button")
                                                            ) {
                                                                Text("Decline", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                            }
                                                        }
                                                    }
                                                }
                                                "ACCEPTED" -> {
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = EmeraldContainer,
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(10.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                                                            Spacer(modifier = Modifier.width(8.dp))
                                                            Text(
                                                                text = "You accepted the offer of ${formatProdAmount(activeNegotiation.bidPrice)}. Waiting for buyer to checkout.",
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = EmeraldDark
                                                            )
                                                        }
                                                    }
                                                }
                                                "DECLINED" -> {
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = MaterialTheme.colorScheme.errorContainer,
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(10.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Icon(Icons.Default.Cancel, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                                            Spacer(modifier = Modifier.width(8.dp))
                                                            Text(
                                                                text = "You declined the offer of ${formatProdAmount(activeNegotiation.bidPrice)}. Waiting for buyer to send another offer.",
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = MaterialTheme.colorScheme.onErrorContainer
                                                            )
                                                        }
                                                    }
                                                }
                                                "ORDER_CONFIRMED" -> {
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = EmeraldContainer,
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(10.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                                                            Spacer(modifier = Modifier.width(8.dp))
                                                            Text(
                                                                text = "🎉 Buyer completed checkout at ${formatProdAmount(activeNegotiation.bidPrice)}! Package delivery is scheduled. 📦",
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = EmeraldDark
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (isSearchingChat) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            OutlinedTextField(
                                value = chatSearchQuery,
                                onValueChange = { chatSearchQuery = it },
                                placeholder = { Text("Search messages in this chat...", fontSize = 13.sp) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = EmeraldPrimary) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("chat_message_search_input")
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            IconButton(
                                onClick = {
                                    isSearchingChat = false
                                    chatSearchQuery = ""
                                },
                                modifier = Modifier.testTag("close_chat_message_search")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close Search", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                val displayedMessages = remember(messages, isSearchingChat, chatSearchQuery) {
                    if (!isSearchingChat || chatSearchQuery.isBlank()) {
                        messages
                    } else {
                        messages.filter { it.text.contains(chatSearchQuery, ignoreCase = true) }
                    }
                }

                // Messages List
                if (displayedMessages.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFFFF9C4),
                            shadowElevation = 1.dp,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Lock,
                                    contentDescription = "End-to-end encrypted",
                                    tint = Color(0xFF8D6E63),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isSearchingChat && chatSearchQuery.isNotBlank()) {
                                        "No messages match '$chatSearchQuery'."
                                    } else {
                                        "Messages and calls are end-to-end encrypted. Send a message, voice note, or product from Isoko to start chatting!"
                                    },
                                    fontSize = 12.sp,
                                    color = Color(0xFF5D4037)
                                )
                            }
                        }
                    }
                } else {
                    val groupedEntries = remember(displayedMessages) {
                        val dayKeyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                        val entries = mutableListOf<Any>()
                        var lastDayKey = ""
                        displayedMessages.forEach { msg ->
                            val dayKey = dayKeyFormat.format(Date(msg.timestamp))
                            if (dayKey != lastDayKey) {
                                lastDayKey = dayKey
                                entries.add(formatChatDateHeader(msg.timestamp))
                            }
                            entries.add(msg)
                        }
                        entries
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isSearchingChat && chatSearchQuery.isNotBlank()) {
                            item(key = "search_matches_header") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                        shadowElevation = 1.dp
                                    ) {
                                        Text(
                                            text = "${displayedMessages.size} MATCHES",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        groupedEntries.forEachIndexed { idx, entry ->
                            when (entry) {
                                is String -> {
                                    item(key = "date_hdr_${idx}_$entry") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                                shadowElevation = 1.dp
                                            ) {
                                                Text(
                                                    text = entry,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                is MessageEntity -> {
                                    item(key = entry.messageId) {
                                        MessageBubble(
                                            message = entry,
                                            currentUserId = currentUser?.userId ?: "usr_self_101",
                                            onImageClick = { url -> previewImageUrl = url },
                                            onVideoClick = { url -> previewVideoUrl = url },
                                            onLongClick = { selectedReactionMessageId = entry.messageId },
                                            onOrderClick = onOrderClick,
                                            onOrderNow = { prod -> productForQuickOrder = prod },
                                            orders = orders,
                                            products = products,
                                            mediaAutoDownload = mediaAutoDownload,
                                            preferredCurrency = preferredCurrency,
                                            onCallContact = { cName, cPhone, isVid ->
                                                onStartCall(cName, cPhone, isVid)
                                            },
                                            onDocumentClick = { docMsg ->
                                                documentToPreview = docMsg
                                            },
                                            onCallClick = { isVideoCall ->
                                                if (conversation != null) {
                                                    onStartCall(callTargetName, conversation.participantPhone, isVideoCall)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        if (conversation?.isTyping == true) {
                            item(key = "typing_indicator") {
                                Row(
                                    modifier = Modifier
                                        .padding(vertical = 4.dp, horizontal = 4.dp)
                                        .fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Start
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(topStart = 0.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp))
                                            .background(MaterialTheme.colorScheme.surface)
                                            .padding(horizontal = 14.dp, vertical = 8.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "typing",
                                                fontSize = 14.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = "...",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = EmeraldPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Quick Attachment Sheet Modal
                AnimatedVisibility(
                    visible = showAttachmentSheet,
                    enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 12.dp,
                        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_attachment_sheet")
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Share Content",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(bottom = 12.dp)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                AttachmentOptionItem(
                                    icon = Icons.Default.InsertDriveFile,
                                    label = "Document",
                                    color = Color(0xFF7F66FF),
                                    testTag = "attach_document_option"
                                ) {
                                    showAttachmentSheet = false
                                    documentLauncher.launch(arrayOf("*/*"))
                                }
                                AttachmentOptionItem(
                                    icon = Icons.Default.Image,
                                    label = "Gallery",
                                    color = Color(0xFFC2185B),
                                    testTag = "attach_gallery_option"
                                ) {
                                    showAttachmentSheet = false
                                    galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                                AttachmentOptionItem(
                                    icon = Icons.Default.Videocam,
                                    label = "Video",
                                    color = Color(0xFF00897B),
                                    testTag = "attach_video_option"
                                ) {
                                    showAttachmentSheet = false
                                    videoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                }
                                AttachmentOptionItem(
                                    icon = Icons.Default.CameraAlt,
                                    label = "Camera",
                                    color = Color(0xFFD81B60),
                                    testTag = "attach_camera_option"
                                ) {
                                    showAttachmentSheet = false
                                    launchCameraWithPermission()
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                AttachmentOptionItem(
                                    icon = Icons.Default.Storefront,
                                    label = "Isoko Item",
                                    color = GoldAccent,
                                    testTag = "attach_product_option"
                                ) {
                                    showAttachmentSheet = false
                                    showProductPickerModal = true
                                }
                                AttachmentOptionItem(
                                    icon = Icons.Default.Mic,
                                    label = "Voice Note",
                                    color = Color(0xFFF57C00),
                                    testTag = "attach_voice_option"
                                ) {
                                    showAttachmentSheet = false
                                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                        isRecordingVoiceNote = true
                                    } else {
                                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                                AttachmentOptionItem(
                                    icon = Icons.Default.LocationOn,
                                    label = "Location",
                                    color = Color(0xFF009688),
                                    testTag = "attach_location_option"
                                ) {
                                    showAttachmentSheet = false
                                    showLocationPickerDialog = true
                                }
                                AttachmentOptionItem(
                                    icon = Icons.Default.Person,
                                    label = "Contact",
                                    color = Color(0xFF0288D1),
                                    testTag = "attach_contact_option"
                                ) {
                                    showAttachmentSheet = false
                                    showContactPickerDialog = true
                                }
                            }
                        }
                    }
                }

                // Interactive Emoji & Sticker Picker Panel
                AnimatedVisibility(
                    visible = showEmojiPicker,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    EmojiPickerSheet(
                        onEmojiSelected = { emoji ->
                            textInput += emoji
                        },
                        onStickerSelected = { stickerLabel ->
                            onSendMessage("🏷️ Sticker: $stickerLabel", "", "STICKER")
                            showEmojiPicker = false
                        },
                        onDismiss = { showEmojiPicker = false }
                    )
                }

                // Bottom Input Bar or Voice Recording Bar
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 8.dp
                ) {
                    if (isRecordingVoiceNote) {
                        val timerFormatted = remember(voiceTimerSeconds) {
                            "${voiceTimerSeconds / 60}:${String.format(Locale.US, "%02d", voiceTimerSeconds % 60)}"
                        }
                        // Voice Note Recording Active UI Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = "Recording",
                                    tint = Color.Red,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Recording: $timerFormatted",
                                    fontWeight = FontWeight.Bold,
                                    color = Color.Red,
                                    fontSize = 14.sp
                                )
                            }

                            // Pulsing Audio Waveform
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                repeat(8) { idx ->
                                    val height = if ((voiceTimerSeconds + idx) % 2 == 0) 18.dp else 8.dp
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .height(height)
                                            .background(EmeraldPrimary, CircleShape)
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = { isRecordingVoiceNote = false }
                                ) {
                                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Medium)
                                }

                                IconButton(
                                    onClick = {
                                        val duration = if (voiceTimerSeconds == 0) 4 else voiceTimerSeconds
                                        val filePath = currentRecordedFile?.absolutePath ?: ""
                                        try {
                                            mediaRecorder?.stop()
                                            mediaRecorder?.release()
                                            mediaRecorder = null
                                        } catch (e: Exception) {
                                            // ignore
                                        }
                                        val durText = "${duration / 60}:${String.format(Locale.US, "%02d", duration % 60)}"
                                        onSendMessage(
                                            "🎤 Voice Note ($durText)",
                                            filePath,
                                            "AUDIO"
                                        )
                                        isRecordingVoiceNote = false
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(EmeraldPrimary)
                                        .testTag("send_voice_note_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Send Voice Note",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        // Standard Input Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Emoji Toggle Button
                            IconButton(
                                onClick = { showEmojiPicker = !showEmojiPicker },
                                modifier = Modifier.testTag("emoji_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (showEmojiPicker) Icons.Default.Keyboard else Icons.Default.SentimentSatisfiedAlt,
                                    contentDescription = "Emojis",
                                    tint = if (showEmojiPicker) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            // Input Text Area
                            OutlinedTextField(
                                value = textInput,
                                onValueChange = { textInput = it },
                                placeholder = {
                                    Text(
                                        "Message...",
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                maxLines = 4,
                                shape = RoundedCornerShape(24.dp),
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { showAttachmentSheet = !showAttachmentSheet },
                                            modifier = Modifier.testTag("attach_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AttachFile,
                                                contentDescription = "Attach",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (textInput.isBlank()) {
                                            IconButton(
                                                onClick = { launchCameraWithPermission() },
                                                modifier = Modifier.testTag("camera_input_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.CameraAlt,
                                                    contentDescription = "Camera",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = EmeraldPrimary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("chat_input_field")
                            )

                            Spacer(modifier = Modifier.width(6.dp))

                            // Send or Mic Action Button
                            IconButton(
                                onClick = {
                                    if (textInput.isNotBlank()) {
                                        onSendMessage(textInput, "", "NONE")
                                        textInput = ""
                                        showEmojiPicker = false
                                    } else {
                                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                            isRecordingVoiceNote = true
                                        } else {
                                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldPrimary)
                                    .testTag("send_message_button")
                            ) {
                                if (textInput.isNotBlank()) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Send",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Mic,
                                        contentDescription = "Voice Note",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Chat Wallpaper Customizer Dialog
    if (showWallpaperPicker) {
        WallpaperPickerDialog(
            currentBgColor = selectedBgColor,
            currentPattern = selectedPattern,
            onWallpaperSelected = { color, pattern ->
                selectedBgColor = color
                selectedPattern = pattern
                showWallpaperPicker = false
                val hexColor = "0x" + Integer.toHexString(color.toArgb()).uppercase(Locale.US)
                onUpdateWallpaper(hexColor, pattern)
            },
            onDismiss = { showWallpaperPicker = false }
        )
    }

    if (showContactInfoScreen) {
        ContactInfoScreen(
            conversation = conversation,
            messages = messages,
            onStartCall = onStartCall,
            onBack = { showContactInfoScreen = false },
            currentUser = currentUser,
            allConversations = allConversations,
            onSearchChat = {
                showContactInfoScreen = false
                isSearchingChat = true
            },
            onMediaClick = { url, type ->
                showContactInfoScreen = false
                if (type == "VIDEO") previewVideoUrl = url else previewImageUrl = url
            },
            onClearChat = {
                showContactInfoScreen = false
                onClearChat()
            },
            onOpenConversation = { targetId ->
                showContactInfoScreen = false
                onOpenConversation(targetId)
            }
        )
    }

    if (showGroupInfoScreen) {
        GroupInfoScreen(
            conversation = conversation,
            currentUser = currentUser,
            messages = messages,
            onUpdateGroupMembers = onUpdateGroupMembers,
            onUpdateGroupDetails = onUpdateGroupDetails,
            onStartCall = onStartCall,
            onBack = { showGroupInfoScreen = false },
            onMediaClick = { url, type ->
                showGroupInfoScreen = false
                if (type == "VIDEO") previewVideoUrl = url else previewImageUrl = url
            },
            onSearchChat = {
                showGroupInfoScreen = false
                isSearchingChat = true
            }
        )
    }

    if (productForQuickOrder != null) {
        val quickProd = productForQuickOrder!!
        OrderCheckoutDialog(
            product = quickProd,
            initialBuyerPhone = currentUser?.phone ?: "",
            preferredCurrency = preferredCurrency,
            defaultRegion = defaultRegion,
            onDismiss = { productForQuickOrder = null },
            onCheckCheckoutReadiness = onCheckCheckoutReadiness,
            onVerifyAndSubmitOrder = if (onVerifyAndSubmitOrder != null) {
                { qty, delivMethod, addr, pay, providerId, payerPhone, paymentRef, notes ->
                    onVerifyAndSubmitOrder.invoke(
                        quickProd,
                        qty,
                        delivMethod,
                        addr,
                        pay,
                        providerId,
                        payerPhone,
                        paymentRef,
                        notes
                    )
                }
            } else null,
            onConfirmOrder = { qty, addr, pay, notes ->
                onPlaceOrder(quickProd, qty, addr, pay, notes)
            }
        )
    }

    if (negotiationForCheckout != null) {
        val (negotiatedProduct, negotiation) = negotiationForCheckout!!
        val formattedDealPrice = CurrencyFormatter.formatCompactPrice(
            CurrencyFormatter.toBif(negotiatedProduct.price, negotiatedProduct.currency),
            preferredCurrency
        )
        OrderCheckoutDialog(
            product = negotiatedProduct,
            initialBuyerPhone = currentUser?.phone ?: "",
            preferredCurrency = preferredCurrency,
            defaultRegion = defaultRegion,
            onDismiss = { negotiationForCheckout = null },
            onCheckCheckoutReadiness = onCheckCheckoutReadiness,
            onVerifyAndSubmitOrder = if (onVerifyAndSubmitOrder != null) {
                { qty, delivMethod, addr, pay, providerId, payerPhone, paymentRef, notes ->
                    val res = onVerifyAndSubmitOrder.invoke(
                        negotiatedProduct,
                        qty,
                        delivMethod,
                        addr,
                        pay,
                        providerId,
                        payerPhone,
                        paymentRef,
                        notes
                    )
                    if (res.isSuccess) {
                        onUpdateNegotiationStatus(negotiation.negotiationId, "ORDER_CONFIRMED")
                        onSendMessage(
                            "🛒 TRANSACTION COMPLETED: Order placed for '${negotiatedProduct.title}' at negotiated price of $formattedDealPrice ($pay • $addr)! 🎉",
                            "",
                            ""
                        )
                    }
                    res
                }
            } else null,
            onConfirmOrder = { qty, addr, pay, notes ->
                onPlaceOrder(negotiatedProduct, qty, addr, pay, notes)
                onUpdateNegotiationStatus(negotiation.negotiationId, "ORDER_CONFIRMED")
                onSendMessage(
                    "🛒 TRANSACTION COMPLETED: Order placed for '${negotiatedProduct.title}' at negotiated price of $formattedDealPrice ($pay • $addr)! 🎉",
                    "",
                    ""
                )
            }
        )
    }

    // Isoko Share Product Picker Dialog
    if (showProductPickerModal) {
        ProductShareDialog(
            products = products,
            preferredCurrency = preferredCurrency,
            onProductSelected = { prod ->
                showProductPickerModal = false
                val formattedPrice = CurrencyFormatter.formatPrice(prod.price, preferredCurrency, prod.currency)
                onSendMessage(
                    "🛍️ ${prod.title}\nPrice: $formattedPrice\nSeller: ${prod.sellerName}",
                    prod.imageUrls.firstOrNull() ?: "",
                    "PRODUCT"
                )
            },
            onDismiss = { showProductPickerModal = false }
        )
    }

    // Location Share Picker Dialog
    if (showLocationPickerDialog) {
        LocationShareDialog(
            defaultRegion = defaultRegion,
            onShareLocation = { locationText ->
                showLocationPickerDialog = false
                onSendMessage("📍 Shared Location: $locationText", "", "LOCATION")
            },
            onDismiss = { showLocationPickerDialog = false }
        )
    }

    // Contact Share Picker Dialog
    if (showContactPickerDialog) {
        ContactShareDialog(
            conversations = allConversations,
            friendRequests = friendRequests,
            currentConversationId = conversation?.conversationId,
            onShareContact = { cName, cPhone ->
                showContactPickerDialog = false
                onSendMessage("👤 Contact: $cName ($cPhone)", "", "CONTACT")
            },
            onDismiss = { showContactPickerDialog = false }
        )
    }

    // Safe In-App Document Preview Dialog
    if (documentToPreview != null) {
        DocumentPreviewDialog(
            message = documentToPreview!!,
            onDismiss = { documentToPreview = null }
        )
    }

    // Image Preview Dialog
    if (previewImageUrl != null) {
        FullScreenMediaViewerDialog(
            mediaUrl = previewImageUrl!!,
            mediaType = "IMAGE",
            title = callTargetName,
            onDismiss = { previewImageUrl = null }
        )
    }

    // Video Player Dialog
    if (previewVideoUrl != null) {
        FullScreenMediaViewerDialog(
            mediaUrl = previewVideoUrl!!,
            mediaType = "VIDEO",
            title = callTargetName,
            onDismiss = { previewVideoUrl = null }
        )
    }

    // Reaction Picker Dialog
    if (selectedReactionMessageId != null) {
        val targetMsg = messages.firstOrNull { it.messageId == selectedReactionMessageId }
        val clipboardManager = LocalClipboardManager.current

        AlertDialog(
            onDismissRequest = { selectedReactionMessageId = null },
            modifier = Modifier.testTag("reaction_picker_dialog"),
            title = {
                Text(
                    text = "React to Message",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column {
                    if (targetMsg != null && targetMsg.text.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                        ) {
                            Text(
                                text = targetMsg.text,
                                fontSize = 13.sp,
                                maxLines = 2,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("❤️", "👍", "😂", "😮", "😢", "🙏", "🔥", "👏").forEach { emoji ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        val msgId = selectedReactionMessageId
                                        if (msgId != null) {
                                            onToggleReaction(msgId, emoji)
                                        }
                                        selectedReactionMessageId = null
                                    }
                                    .testTag("reaction_emoji_$emoji")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Text(
                                        text = emoji,
                                        fontSize = 20.sp
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (targetMsg != null && targetMsg.text.isNotBlank()) {
                        TextButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(targetMsg.text))
                                Toast.makeText(context, "Message copied to clipboard", Toast.LENGTH_SHORT).show()
                                selectedReactionMessageId = null
                            }
                        ) {
                            Text("Copy")
                        }
                    }
                    TextButton(onClick = { selectedReactionMessageId = null }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }
}

private fun formatChatDateHeader(timestamp: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
    val today = Calendar.getInstance()
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    return when {
        cal.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) -> "TODAY"
        cal.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR) -> "YESTERDAY"
        else -> SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(Date(timestamp)).uppercase(Locale.getDefault())
    }
}

@Composable
private fun DocumentPreviewDialog(
    message: MessageEntity,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val fileName = remember(message.text, message.mediaUrl) {
        if (message.text.isNotBlank() && !message.text.startsWith("file_")) message.text else File(message.mediaUrl).name.ifBlank { "Document" }
    }
    val localFile = remember(message.mediaUrl) {
        if (message.mediaUrl.isNotBlank() && !message.mediaUrl.startsWith("http")) File(message.mediaUrl) else null
    }
    val fileSizeStr = remember(localFile) {
        if (localFile != null && localFile.exists()) {
            val kb = localFile.length() / 1024.0
            val mb = kb / 1024.0
            when {
                mb >= 1.0 -> String.format(Locale.getDefault(), "%.1f MB", mb)
                kb >= 1.0 -> String.format(Locale.getDefault(), "%.1f KB", kb)
                else -> "${localFile.length()} Bytes"
            }
        } else if (message.mediaUrl.startsWith("http")) {
            "Cloud Attachment"
        } else {
            "Document Attachment"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("document_preview_dialog"),
        icon = {
            Surface(
                shape = CircleShape,
                color = Color(0xFF7F66FF).copy(alpha = 0.15f),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.InsertDriveFile, contentDescription = null, tint = Color(0xFF7F66FF), modifier = Modifier.size(26.dp))
                }
            }
        },
        title = { Text(fileName, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Size / Source: $fileSizeStr", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (message.mediaUrl.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = message.mediaUrl,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (message.mediaUrl.startsWith("http")) {
                Button(
                    onClick = {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(message.mediaUrl)))
                        } catch (e: Exception) {
                            Toast.makeText(context, "Unable to open URL externally", Toast.LENGTH_SHORT).show()
                        }
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text("Open Link")
                }
            } else {
                Button(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(message.mediaUrl.ifBlank { fileName }))
                        Toast.makeText(context, "Document reference copied", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text("Copy Name")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}


