package com.example.ui.screens.chat

import com.example.data.local.entity.OrderEntity
import com.example.ui.components.FullScreenMediaViewerDialog
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.widget.Toast
import android.graphics.Bitmap
import android.media.AudioFormat
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.AudioTrack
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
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
import com.example.data.local.entity.MessageEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.UserEntity
import com.example.ui.components.UserAvatar
import com.example.ui.theme.*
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
    Box(modifier = modifier.background(bgColor)) {
        if (pattern == "Dots") {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 40.dp.toPx()
                var x = 0f
                while (x < size.width) {
                    var y = 0f
                    while (y < size.height) {
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.05f),
                            radius = 2.dp.toPx(),
                            center = androidx.compose.ui.geometry.Offset(x, y)
                        )
                        y += step
                    }
                    x += step
                }
            }
        } else if (pattern == "Grid") {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 40.dp.toPx()
                var x = 0f
                while (x < size.width) {
                    drawLine(
                        color = Color.Black.copy(alpha = 0.04f),
                        start = androidx.compose.ui.geometry.Offset(x, 0f),
                        end = androidx.compose.ui.geometry.Offset(x, size.height),
                        strokeWidth = 1.dp.toPx()
                    )
                    x += step
                }
                var y = 0f
                while (y < size.height) {
                    drawLine(
                        color = Color.Black.copy(alpha = 0.04f),
                        start = androidx.compose.ui.geometry.Offset(0f, y),
                        end = androidx.compose.ui.geometry.Offset(size.width, y),
                        strokeWidth = 1.dp.toPx()
                    )
                    y += step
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Customize Chat Wallpaper", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text("Background Color", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf(
                        Color(0xFFEFEAE2),
                        Color(0xFFDCF8C6),
                        Color(0xFFE3F2FD),
                        Color(0xFFFCE4EC),
                        Color(0xFF263238)
                    ).forEach { color ->
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (selectedColor == color) 3.dp else 0.dp,
                                    color = EmeraldPrimary,
                                    shape = CircleShape
                                )
                                .clickable { selectedColor = color }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text("Chat Pattern", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    listOf("None", "Dots", "Grid").forEach { pat ->
                        FilterChip(
                            selected = selectedPattern == pat,
                            onClick = { selectedPattern = pat },
                            label = { Text(pat) }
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
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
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
    val context = LocalContext.current
    var isPlaying by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    val totalSeconds = remember(message.text) {
        val regex = Regex("""\(0:(\d+)\)""")
        val match = regex.find(message.text)
        match?.groupValues?.get(1)?.toIntOrNull() ?: 14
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
            } catch (e: Exception) {}
        }
    }

    LaunchedEffect(isPlaying, playbackSpeed) {
        if (isPlaying) {
            val audioPath = message.mediaUrl
            val isNetwork = audioPath.startsWith("http")
            val audioFile = if (audioPath.isNotBlank() && !isNetwork) File(audioPath) else null
            if (isNetwork || (audioFile != null && audioFile.exists())) {
                try {
                    val mp = MediaPlayer().apply {
                        setDataSource(audioPath)
                        prepare()
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            playbackParams = playbackParams.setSpeed(playbackSpeed)
                        }
                        start()
                    }
                    mediaPlayer = mp
                    val durationMs = mp.duration.coerceAtLeast(1000)
                    while (isPlaying && mp.isPlaying) {
                        progress = (mp.currentPosition.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        kotlinx.coroutines.delay(50)
                    }
                    if (progress >= 0.99f) {
                        isPlaying = false
                        progress = 0f
                    }
                } catch (e: Exception) {
                    isPlaying = false
                }
            } else {
                val durationMs = totalSeconds * 1000L
                val startTime = System.currentTimeMillis()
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
            mediaPlayer?.pause()
        }
    }

    val activeColor = if (isOutgoing) Color(0xFF1E3A8A) else EmeraldPrimary

    val isSending = isOutgoing && (message.status == "SENDING" || message.status == "PENDING")

    Column(
        modifier = modifier
            .width(220.dp)
            .padding(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { if (!isSending) isPlaying = !isPlaying },
                enabled = !isSending,
                modifier = Modifier
                    .size(36.dp)
                    .background(activeColor.copy(alpha = 0.2f), CircleShape)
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
                        modifier = Modifier.size(20.dp)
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
            Text(
                text = if (isSending) "Sending voice note..." else "0:${String.format(Locale.getDefault(), "%02d", totalSeconds)} • Voice Note",
                fontSize = 11.sp,
                color = Color.DarkGray,
                fontWeight = FontWeight.Medium
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = activeColor.copy(alpha = 0.15f),
                modifier = Modifier.clickable {
                    playbackSpeed = when (playbackSpeed) {
                        1.0f -> 1.5f
                        1.5f -> 2.0f
                        else -> 1.0f
                    }
                }
            ) {
                Text(
                    text = if (playbackSpeed == 1.0f) "1x" else if (playbackSpeed == 1.5f) "1.5x" else "2x",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = activeColor,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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
            "Thank You 🙏" to "🙏 Mwarakoze / Thank You",
            "Rwandan Pride 🇷🇼" to "🇷🇼 Crafted in Rwanda"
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
        color = Color(0xFFF1F5F9),
        modifier = Modifier
            .fillMaxWidth()
            .height(280.dp)
            .testTag("emoji_sticker_sheet")
    ) {
        Column(modifier = Modifier.padding(6.dp)) {
            // Header Tabs & Close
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

                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.Gray)
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            when (selectedTab) {
                0 -> {
                    // All Emojis Grid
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
                    // Custom Expressive Stickers Grid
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
                                color = Color.White,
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
                                        Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
                                        Text(subtitle, fontSize = 10.sp, color = Color.Gray, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    // GIFs / Meme Cards
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                    ) {
                        items(gifs) { (title, subtitle) ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White,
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
                                            color = EmeraldDark,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimaryLight)
                                        Text(subtitle, fontSize = 11.sp, color = Color.Gray)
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
    onProductSelected: (ProductEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val displayProducts = if (products.isNotEmpty()) products else listOf(
        ProductEntity(
            productId = "prod_sample_1",
            sellerId = "usr_seller",
            sellerName = "Kigali Tech Hub",
            sellerPhone = "+250 788 111 222",
            title = "MacBook Pro M2 16-inch",
            description = "Pristine condition laptop with original charger",
            price = 1850000.0,
            currency = "RWF",
            category = "Electronics",
            location = "Kigali City Center",
            imageUrls = listOf("https://images.unsplash.com/photo-1517336714731-489689fd1ca8?w=600")
        ),
        ProductEntity(
            productId = "prod_sample_2",
            sellerId = "usr_seller2",
            sellerName = "Rwanda Crafts Co.",
            sellerPhone = "+250 788 333 444",
            title = "Handcrafted Agaseke Basket",
            description = "Traditional Rwandan woven decorative basket",
            price = 45000.0,
            currency = "RWF",
            category = "Fashion & Crafts",
            location = "Gikondo",
            imageUrls = listOf("https://images.unsplash.com/photo-1590736704728-f4730bb30770?w=600")
        )
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Storefront, contentDescription = null, tint = GoldAccent)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Share Product from Isoko", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(displayProducts) { prod ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFF8FAFC),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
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
                                Icon(
                                    Icons.Default.ShoppingBag,
                                    contentDescription = null,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = prod.title,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    color = TextPrimaryLight
                                )
                                Text(
                                    text = "${prod.price.toInt()} ${prod.currency} • ${prod.category}",
                                    fontSize = 12.sp,
                                    color = EmeraldPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Button(
                                onClick = { onProductSelected(prod) },
                                colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = Color.Black),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("Share", fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
private fun AttachmentOptionItem(
    icon: ImageVector,
    label: String,
    color: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick() }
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
        Text(label, fontSize = 12.sp, color = TextSecondaryLight, fontWeight = FontWeight.Medium)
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
    orders: List<OrderEntity> = emptyList()
) {
    val formatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val timeStr = remember(message.timestamp) { formatter.format(Date(message.timestamp)) }

    val isOutgoing = message.senderId == currentUserId ||
            message.senderId == "usr_self_101" ||
            (message.senderId.isEmpty() && message.isOutgoing)
    var isPlayingAudio by remember { mutableStateOf(false) }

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
                color = if (isOutgoing) Color(0xFFE7FFDB) else Color.White,
                shadowElevation = 1.dp,
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onLongPress = { onLongClick() }
                        )
                    }
                    .testTag("message_bubble_${message.messageId}")
            ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {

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
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Sending video...",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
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
                    Spacer(modifier = Modifier.height(4.dp))
                }

                // 3. Image Message Type
                else if (message.mediaType == "IMAGE" || (message.mediaUrl.isNotBlank() && message.mediaType != "PRODUCT" && message.mediaType != "FILE")) {
                    val isMediaSending = isOutgoing && (message.status == "SENDING" || message.status == "PENDING")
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
                                    Spacer(modifier = Modifier.height(6.dp))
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
                    Spacer(modifier = Modifier.height(4.dp))
                }

                // 4. File / Document Message Type
                else if (message.mediaType == "FILE") {
                    val context = LocalContext.current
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
                            "Attachment Document"
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFF1F5F9),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFCBD5E1)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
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
                                    color = TextPrimaryLight
                                )
                                Text(if (isFileSending) "Sending..." else fileSizeStr, fontSize = 11.sp, color = Color.Gray)
                            }
                            if (isFileSending) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = EmeraldPrimary, strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Download, contentDescription = "File Attached", tint = EmeraldPrimary)
                            }
                        }
                    }
                }

                // 4. Product Card from Isoko
                else if (message.mediaType == "PRODUCT" || message.text.startsWith("🛍️")) {
                    val isProductSending = isOutgoing && (message.status == "SENDING" || message.status == "PENDING")
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFFFBEB),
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
                                color = TextPrimaryLight
                            )

                            if (message.text.contains("TRANSACTION COMPLETED") || message.text.contains("DEAL CLOSED")) {
                                val foundOrder = orders.find { message.text.contains(it.productTitle) }
                                if (foundOrder != null) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Button(
                                        onClick = { onOrderClick(foundOrder) },
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                        modifier = Modifier.fillMaxWidth(),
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

                // 5. Call History Bubble
                else if (message.mediaType == "CALL" || message.text.contains("Voice Call") || message.text.contains("Video Call") || message.text.contains("Missed Call")) {
                    val isVideo = message.text.contains("Video Call")
                    val isMissed = message.text.contains("Missed")
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFF8FAFC),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(if (isMissed) Color(0xFFFEE2E2) else Color(0xFFDCFCE7)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Phone,
                                    contentDescription = null,
                                    tint = if (isMissed) Color(0xFFDC2626) else Color(0xFF16A34A),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = message.text,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = if (isMissed) Color(0xFFDC2626) else TextPrimaryLight
                                )
                                Text(
                                    text = if (isMissed) "Tap to call back" else "Call completed",
                                    fontSize = 11.sp,
                                    color = Color.Gray
                                )
                            }
                            IconButton(
                                onClick = { onCallClick(isVideo) },
                                modifier = Modifier.size(36.dp)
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
                if (message.text.isNotBlank() && message.mediaType != "PRODUCT" && !message.text.startsWith("🛍️") && message.mediaType != "FILE" && message.mediaType != "AUDIO" && message.mediaType != "CALL" && !message.text.contains("Voice Call") && !message.text.contains("Video Call") && !message.text.contains("Missed Call")) {
                    Text(
                        text = message.text,
                        fontSize = 15.sp,
                        color = Color(0xFF111B21),
                        lineHeight = 20.sp
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                // Time & Delivery Status Ticks
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = timeStr,
                        fontSize = 10.sp,
                        color = Color(0xFF667781)
                    )

                    if (isOutgoing) {
                        Spacer(modifier = Modifier.width(4.dp))
                        val (icon, tint) = when (message.status) {
                            "SENDING", "PENDING" -> Icons.Default.Schedule to Color(0xFF8696A0)
                            "READ" -> Icons.Default.DoneAll to ReadBlue
                            "DELIVERED" -> Icons.Default.DoneAll to Color(0xFF8696A0)
                            else -> Icons.Default.Check to Color(0xFF8696A0)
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
                                color = Color.White,
                                shadowElevation = 1.dp,
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFCBD5E1)),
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
                                            color = Color(0xFF475569)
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
    onSendMessage: (text: String, mediaUrl: String, mediaType: String) -> Unit = { _, _, _ -> },
    onToggleReaction: (messageId: String, emoji: String) -> Unit = { _, _ -> },
    onStartCall: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onUpdateGroupMembers: (conversationId: String, memberIds: String, adminIds: String, count: Int) -> Unit = { _, _, _, _ -> },
    onUpdateGroupDetails: (conversationId: String, title: String, description: String) -> Unit = { _, _, _ -> },
    onOrderClick: (OrderEntity) -> Unit = {},
    onTypingStatusChanged: (Boolean) -> Unit = {},
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    ChatDetailScreenContent(
        conversation = conversation,
        messages = messages,
        products = products,
        orders = orders,
        currentUser = currentUser,
        onSendMessage = onSendMessage,
        onToggleReaction = onToggleReaction,
        onStartCall = onStartCall,
        onUpdateGroupMembers = onUpdateGroupMembers,
        onUpdateGroupDetails = onUpdateGroupDetails,
        onOrderClick = onOrderClick,
        onTypingStatusChanged = onTypingStatusChanged,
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
    onSendMessage: (text: String, mediaUrl: String, mediaType: String) -> Unit,
    onToggleReaction: (messageId: String, emoji: String) -> Unit = { _, _ -> },
    onStartCall: (String, String, Boolean) -> Unit,
    onUpdateGroupMembers: (conversationId: String, memberIds: String, adminIds: String, count: Int) -> Unit = { _, _, _, _ -> },
    onUpdateGroupDetails: (conversationId: String, title: String, description: String) -> Unit = { _, _, _ -> },
    onOrderClick: (OrderEntity) -> Unit = {},
    onTypingStatusChanged: (Boolean) -> Unit = {},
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
    var showAttachmentSheet by remember { mutableStateOf(false) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var showProductPickerModal by remember { mutableStateOf(false) }
    var showWallpaperPicker by remember { mutableStateOf(false) }
    var showContactInfoScreen by remember { mutableStateOf(false) }
    var showGroupInfoScreen by remember { mutableStateOf(false) }
    var selectedBgColor by remember { mutableStateOf(Color(0xFFE5DDD5)) }
    var selectedPattern by remember { mutableStateOf("DOODLE") }
    var showMenu by remember { mutableStateOf(false) }
    var selectedReactionMessageId by remember { mutableStateOf<String?>(null) }

    // Voice Note Recording state & MediaRecorder
    var isRecordingVoiceNote by remember { mutableStateOf(false) }
    var voiceTimerSeconds by remember { mutableIntStateOf(0) }
    var currentRecordedFile by remember { mutableStateOf<File?>(null) }
    var mediaRecorder by remember { mutableStateOf<MediaRecorder?>(null) }

    val context = LocalContext.current
    val listState = rememberLazyListState()

    // Activity Result Launchers for real media & files
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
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
        contract = ActivityResultContracts.GetContent()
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
        contract = ActivityResultContracts.GetContent()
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
                    val isGroup = conversation?.isGroup == true
                    val titleText = remember(conversation) {
                        if (isGroup) conversation?.groupTitle?.ifBlank { conversation?.participantName } ?: "Group Chat"
                        else conversation?.participantName ?: "Chat"
                    }
                    val statusText = remember(conversation?.isOnline, conversation?.lastSeenTimestamp, conversation?.isTyping, conversation?.isGroup) {
                        if (conversation?.isTyping == true) {
                            "typing..."
                        } else if (isGroup) {
                            "${conversation?.memberCount ?: 1} members"
                        } else {
                            com.example.util.TimeUtils.formatLastSeenStatus(
                                conversation?.isOnline == true,
                                conversation?.lastSeenTimestamp ?: System.currentTimeMillis()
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
                                    name = titleText,
                                    avatarUrl = conversation?.participantAvatar,
                                    size = 38.dp,
                                    testTag = "chat_header_avatar"
                                )
                            }
                            if (!isGroup && conversation?.isOnline == true) {
                                Box(
                                    modifier = Modifier
                                        .size(11.dp)
                                        .background(OnlineGreen, CircleShape)
                                        .align(Alignment.BottomEnd)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column {
                            Text(
                                text = titleText,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                maxLines = 1
                            )
                            Text(
                                text = statusText,
                                color = if (conversation?.isTyping == true) GoldLight else Color.White.copy(0.85f),
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (conversation != null) {
                                onStartCall(conversation.participantName, conversation.participantPhone, false)
                            }
                        },
                        modifier = Modifier.testTag("chat_voice_call_button")
                    ) {
                        Icon(Icons.Default.Phone, contentDescription = "Voice Call", tint = Color.White)
                    }
                    IconButton(
                        onClick = {
                            if (conversation != null) {
                                onStartCall(conversation.participantName, conversation.participantPhone, true)
                            }
                        },
                        modifier = Modifier.testTag("chat_video_call_button")
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = "Video Call", tint = Color.White)
                    }
                    Box {
                        IconButton(onClick = { showMenu = !showMenu }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Options", tint = Color.White)
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("View Contact") },
                                onClick = {
                                    showMenu = false
                                    showContactInfoScreen = true
                                },
                                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) }
                            )
                            DropdownMenuItem(
                                text = { Text("Search Chat") },
                                onClick = { showMenu = false },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) }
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
                                onClick = { showMenu = false },
                                leadingIcon = { Icon(Icons.Default.DeleteSweep, contentDescription = null) }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = EmeraldPrimary)
            )
        },
        modifier = modifier
    ) { innerPadding ->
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
                // Specialized Shop / Inquiry Bargaining Header
                val productId = remember(conversation) {
                    val id = conversation?.conversationId ?: ""
                    if (id.startsWith("conv_order_")) {
                        id.substringAfter("conv_order_").substringBefore("_")
                    } else if (id.startsWith("shop_inquiry_")) {
                        id.substringAfter("shop_inquiry_").substringBefore("_")
                    } else ""
                }
                val associatedProduct = remember(productId, products) {
                    if (productId.isNotEmpty()) products.find { it.productId == productId } else null
                }

                if (associatedProduct != null) {
                    var proposedPrice by remember { mutableStateOf<Double?>(null) }
                    var offerState by remember { mutableStateOf("INITIAL") } // "INITIAL", "OFFER_SENT", "OFFER_ACCEPTED", "OFFER_DECLINED", "ORDER_CONFIRMED"
                    var userRole by remember { mutableStateOf("BUYER") } // "BUYER", "SELLER"

                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 3.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            // Product info row
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                // Product icon/image placeholder
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFFE2E8F0))
                                ) {
                                    Text(
                                        text = when (associatedProduct.category.lowercase()) {
                                            "electronics" -> "🔌"
                                            "fashion", "clothing" -> "👕"
                                            "home" -> "🏠"
                                            "food" -> "🍔"
                                            else -> "📦"
                                        },
                                        fontSize = 20.sp
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = associatedProduct.title,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "${associatedProduct.price.toInt()} F",
                                            fontWeight = FontWeight.Bold,
                                            color = EmeraldPrimary,
                                            fontSize = 13.sp
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Private discussion • Isoko Shop",
                                            fontSize = 11.sp,
                                            color = TextSecondaryLight
                                        )
                                    }
                                }

                                // Role Switcher Button
                                Surface(
                                    shape = CircleShape,
                                    color = if (userRole == "BUYER") Color(0xFFEFF6FF) else Color(0xFFFEF3C7),
                                    modifier = Modifier
                                        .clickable {
                                            userRole = if (userRole == "BUYER") "SELLER" else "BUYER"
                                        }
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
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = Color.LightGray.copy(alpha = 0.4f))

                            // Negotiation Controls Area
                            if (userRole == "BUYER") {
                                when (offerState) {
                                    "INITIAL" -> {
                                        Column {
                                            Text(
                                                text = "Negotiate a discount with the seller:",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = TextSecondaryLight
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                listOf(0.90, 0.85, 0.80, 0.75).forEach { pct ->
                                                    val suggested = (associatedProduct.price * pct).toInt()
                                                    val pctOff = ((1 - pct) * 100).toInt()
                                                    val isSelected = proposedPrice?.toInt() == suggested
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = if (isSelected) EmeraldContainer else Color(0xFFF1F5F9),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .clickable {
                                                                proposedPrice = suggested.toDouble()
                                                            }
                                                            .border(
                                                                width = if (isSelected) 1.5.dp else 0.dp,
                                                                color = if (isSelected) EmeraldPrimary else Color.Transparent,
                                                                shape = RoundedCornerShape(8.dp)
                                                            )
                                                    ) {
                                                        Column(
                                                            horizontalAlignment = Alignment.CenterHorizontally,
                                                            modifier = Modifier.padding(6.dp)
                                                        ) {
                                                            Text(text = "-$pctOff%", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isSelected) EmeraldPrimary else EmeraldDark)
                                                            Text(text = "${suggested / 1000}k", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = if (isSelected) EmeraldDark else MaterialTheme.colorScheme.onSurface)
                                                        }
                                                    }
                                                }
                                            }

                                            Spacer(modifier = Modifier.height(10.dp))

                                            OutlinedTextField(
                                                value = proposedPrice?.toInt()?.toString() ?: "",
                                                onValueChange = { proposedPrice = it.toDoubleOrNull() },
                                                label = { Text("Custom Offer Price (F)") },
                                                modifier = Modifier.fillMaxWidth(),
                                                singleLine = true,
                                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
                                            )

                                            Spacer(modifier = Modifier.height(10.dp))

                                            Button(
                                                onClick = {
                                                    val finalOffer = proposedPrice ?: (associatedProduct.price * 0.90)
                                                    offerState = "OFFER_SENT"
                                                    onSendMessage("🏷️ PROPOSAL: I would like to negotiate a discount for '${associatedProduct.title}'. Can we do ${finalOffer.toInt()} F instead of ${associatedProduct.price.toInt()} F? 😊", "", "")
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(vertical = 8.dp)
                                            ) {
                                                Icon(Icons.Default.PriceChange, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "Send Offer ${proposedPrice?.let { "of ${it.toInt()} F" } ?: ""}",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp
                                                )
                                            }
                                        }
                                    }
                                    "OFFER_SENT" -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(0xFFD97706))
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = "Waiting for seller to accept your offer of ${proposedPrice?.toInt()} F...",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color(0xFFD97706)
                                                )
                                            }
                                            TextButton(
                                                onClick = {
                                                    offerState = "INITIAL"
                                                    proposedPrice = null
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp)
                                            ) {
                                                Text("Cancel", color = Color.Red, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    "OFFER_ACCEPTED" -> {
                                        Column {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = "Offer Accepted! Discount price of ${proposedPrice?.toInt()} F approved!",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = EmeraldDark
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Button(
                                                onClick = {
                                                    offerState = "ORDER_CONFIRMED"
                                                    onSendMessage("🛒 TRANSACTION COMPLETED: Buyer successfully completed the checkout and placed the order at the negotiated price of ${proposedPrice?.toInt()} F! 🎉", "", "")
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.fillMaxWidth(),
                                                contentPadding = PaddingValues(vertical = 8.dp)
                                            ) {
                                                Icon(Icons.Default.ShoppingBag, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Finalize Order & Checkout (${proposedPrice?.toInt()} F)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            }
                                        }
                                    }
                                    "OFFER_DECLINED" -> {
                                        Column {
                                            Text(
                                                text = "Offer declined. Tap below to suggest another discounted rate:",
                                                fontSize = 12.sp,
                                                color = Color.Red,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Button(
                                                onClick = {
                                                    offerState = "INITIAL"
                                                    proposedPrice = null
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color.Gray),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.fillMaxWidth(),
                                                contentPadding = PaddingValues(vertical = 8.dp)
                                            ) {
                                                Text("Make Counter-Proposal", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            }
                                        }
                                    }
                                    "ORDER_CONFIRMED" -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Deal Closed! You purchased this item for ${proposedPrice?.toInt()} F. Packing and shipping is underway.",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = EmeraldDark
                                            )
                                        }
                                    }
                                }
                            } else {
                                // SELLER PANEL VIEW
                                when (offerState) {
                                    "INITIAL" -> {
                                        Text(
                                            text = "Waiting for buyer to send a negotiation offer...",
                                            fontSize = 12.sp,
                                            fontStyle = FontStyle.Italic,
                                            color = TextSecondaryLight
                                        )
                                    }
                                    "OFFER_SENT" -> {
                                        Column {
                                            Text(
                                                text = "Buyer proposed a discounted rate of: ${proposedPrice?.toInt()} F (Original: ${associatedProduct.price.toInt()} F)",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFD97706)
                                            )
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Button(
                                                    onClick = {
                                                        offerState = "OFFER_ACCEPTED"
                                                        onSendMessage("✅ DISCOUNT APPROVED: Seller agreed to the price of ${proposedPrice?.toInt()} F! You can now finalize your order below. 🤝", "", "")
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.weight(1f),
                                                    contentPadding = PaddingValues(vertical = 6.dp)
                                                ) {
                                                    Text("Accept Offer", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                }

                                                Button(
                                                    onClick = {
                                                        offerState = "OFFER_DECLINED"
                                                        onSendMessage("❌ OFFER COUNTERED: Seller did not accept the offer of ${proposedPrice?.toInt()} F. Let's try negotiating again.", "", "")
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.weight(1f),
                                                    contentPadding = PaddingValues(vertical = 6.dp)
                                                ) {
                                                    Text("Decline", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                }
                                            }
                                        }
                                    }
                                    "OFFER_ACCEPTED" -> {
                                        Text(
                                            text = "You accepted the offer of ${proposedPrice?.toInt()} F. Waiting for buyer to checkout.",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = EmeraldPrimary
                                        )
                                    }
                                    "OFFER_DECLINED" -> {
                                        Text(
                                            text = "You declined the offer of ${proposedPrice?.toInt()} F. Waiting for buyer to send another offer.",
                                            fontSize = 12.sp,
                                            color = Color.Red
                                        )
                                    }
                                    "ORDER_CONFIRMED" -> {
                                        Text(
                                            text = "🎉 Buyer finalized checkout at ${proposedPrice?.toInt()} F! Please deliver to the specified address.",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = EmeraldPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Messages List
            if (messages.isEmpty()) {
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
                                text = "Messages and calls are end-to-end encrypted. Send a message, voice note, or product from Isoko to start chatting!",
                                fontSize = 12.sp,
                                color = Color(0xFF5D4037)
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item {
                        // Date Badge Header
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White.copy(alpha = 0.9f),
                                shadowElevation = 1.dp
                            ) {
                                Text(
                                    text = "TODAY",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextSecondaryLight,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    items(messages, key = { it.messageId }) { msg ->
                        MessageBubble(
                            message = msg,
                            currentUserId = currentUser?.userId ?: "usr_self_101",
                            onImageClick = { url -> previewImageUrl = url },
                            onVideoClick = { url -> previewVideoUrl = url },
                            onLongClick = { selectedReactionMessageId = msg.messageId },
                            onOrderClick = onOrderClick,
                            orders = orders,
                            onCallClick = { isVideoCall ->
                                if (conversation != null) {
                                    onStartCall(conversation.participantName, conversation.participantPhone, isVideoCall)
                                }
                            }
                        )
                    }

                    if (conversation?.isTyping == true) {
                        item {
                            Row(
                                modifier = Modifier
                                    .padding(vertical = 4.dp, horizontal = 4.dp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.Start
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(topStart = 0.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp))
                                        .background(Color.White)
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "typing",
                                            fontSize = 14.sp,
                                            color = TextSecondaryLight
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
                    color = Color.White,
                    shadowElevation = 12.dp,
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Share Content",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = TextPrimaryLight,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            AttachmentOptionItem(
                                icon = Icons.Default.InsertDriveFile,
                                label = "Document",
                                color = Color(0xFF7F66FF)
                            ) {
                                showAttachmentSheet = false
                                documentLauncher.launch("*/*")
                            }
                            AttachmentOptionItem(
                                icon = Icons.Default.Image,
                                label = "Gallery",
                                color = Color(0xFFC2185B)
                            ) {
                                showAttachmentSheet = false
                                galleryLauncher.launch("image/*")
                            }
                            AttachmentOptionItem(
                                icon = Icons.Default.Videocam,
                                label = "Video",
                                color = Color(0xFF00897B)
                            ) {
                                showAttachmentSheet = false
                                videoLauncher.launch("video/*")
                            }
                            AttachmentOptionItem(
                                icon = Icons.Default.CameraAlt,
                                label = "Camera",
                                color = Color(0xFFD81B60)
                            ) {
                                showAttachmentSheet = false
                                cameraLauncher.launch(null)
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
                                color = GoldAccent
                            ) {
                                showAttachmentSheet = false
                                showProductPickerModal = true
                            }
                            AttachmentOptionItem(
                                icon = Icons.Default.Mic,
                                label = "Voice Note",
                                color = Color(0xFFF57C00)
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
                                color = Color(0xFF009688)
                            ) {
                                showAttachmentSheet = false
                                onSendMessage("📍 Shared Location: Kigali Innovation City, Heights 4", "", "LOCATION")
                            }
                            AttachmentOptionItem(
                                icon = Icons.Default.Person,
                                label = "Contact",
                                color = Color(0xFF0288D1)
                            ) {
                                showAttachmentSheet = false
                                onSendMessage("👤 Contact: Eric Ndayishimiye (+250 788 990 112)", "", "CONTACT")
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
                color = Color.White,
                shadowElevation = 8.dp
            ) {
                if (isRecordingVoiceNote) {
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
                                text = "Recording: 0:${String.format("%02d", voiceTimerSeconds)}",
                                fontWeight = FontWeight.Bold,
                                color = Color.Red,
                                fontSize = 14.sp
                            )
                        }

                        // Simulated Pulsing Audio Waveform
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
                                Text("Cancel", color = Color.Gray, fontWeight = FontWeight.Medium)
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
                                    onSendMessage(
                                        "🎤 Voice Note (0:${String.format("%02d", duration)})",
                                        filePath,
                                        "AUDIO"
                                    )
                                    isRecordingVoiceNote = false
                                },
                                modifier = Modifier
                                    .size(42.dp)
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
                        IconButton(onClick = { showEmojiPicker = !showEmojiPicker }) {
                            Icon(
                                imageVector = if (showEmojiPicker) Icons.Default.Keyboard else Icons.Default.SentimentSatisfiedAlt,
                                contentDescription = "Emojis",
                                tint = if (showEmojiPicker) EmeraldPrimary else Color(0xFF8696A0)
                            )
                        }

                        // Input Text Area
                        OutlinedTextField(
                            value = textInput,
                            onValueChange = { textInput = it },
                            placeholder = { Text("Message...", fontSize = 15.sp, color = Color(0xFF8696A0)) },
                            maxLines = 4,
                            shape = RoundedCornerShape(24.dp),
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { showAttachmentSheet = !showAttachmentSheet }) {
                                        Icon(
                                            imageVector = Icons.Default.AttachFile,
                                            contentDescription = "Attach",
                                            tint = Color(0xFF8696A0)
                                        )
                                    }
                                    if (textInput.isBlank()) {
                                        IconButton(onClick = {
                                            cameraLauncher.launch(null)
                                        }) {
                                            Icon(
                                                imageVector = Icons.Default.CameraAlt,
                                                contentDescription = "Camera",
                                                tint = Color(0xFF8696A0)
                                            )
                                        }
                                    }
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldPrimary,
                                unfocusedBorderColor = Color(0xFFE2E8F0),
                                focusedContainerColor = Color(0xFFF8FAFC),
                                unfocusedContainerColor = Color(0xFFF8FAFC)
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
                                .size(46.dp)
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
            },
            onDismiss = { showWallpaperPicker = false }
        )
    }

    if (showContactInfoScreen) {
        ContactInfoScreen(
            conversation = conversation,
            messages = messages,
            onStartCall = onStartCall,
            onBack = { showContactInfoScreen = false }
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
            onBack = { showGroupInfoScreen = false }
        )
    }

    // Isoko Share Product Picker Dialog
    if (showProductPickerModal) {
        ProductShareDialog(
            products = products,
            onProductSelected = { prod ->
                showProductPickerModal = false
                onSendMessage(
                    "🛍️ ${prod.title}\nPrice: ${prod.price.toInt()} ${prod.currency}\nSeller: ${prod.sellerName}",
                    prod.imageUrls.firstOrNull() ?: "",
                    "PRODUCT"
                )
            },
            onDismiss = { showProductPickerModal = false }
        )
    }

    // Image Preview Dialog
    if (previewImageUrl != null) {
        FullScreenMediaViewerDialog(
            mediaUrl = previewImageUrl!!,
            mediaType = "IMAGE",
            title = conversation?.participantName ?: "Photo Attachment",
            onDismiss = { previewImageUrl = null }
        )
    }

    // Video Player Dialog
    if (previewVideoUrl != null) {
        FullScreenMediaViewerDialog(
            mediaUrl = previewVideoUrl!!,
            mediaType = "VIDEO",
            title = conversation?.participantName ?: "Video Attachment",
            onDismiss = { previewVideoUrl = null }
        )
    }

    // Reaction Picker Dialog
    if (selectedReactionMessageId != null) {
        val targetMsg = messages.firstOrNull { it.messageId == selectedReactionMessageId }
        val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current
        val context = LocalContext.current

        AlertDialog(
            onDismissRequest = { selectedReactionMessageId = null },
            modifier = Modifier.testTag("reaction_picker_dialog"),
            title = {
                Text(
                    text = "React to Message",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimaryLight
                )
            },
            text = {
                Column {
                    if (targetMsg != null && targetMsg.text.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFF1F5F9),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                        ) {
                            Text(
                                text = targetMsg.text,
                                fontSize = 13.sp,
                                maxLines = 2,
                                color = TextSecondaryLight,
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
                                color = Color(0xFFF8FAFC),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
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
                                clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(targetMsg.text))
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

