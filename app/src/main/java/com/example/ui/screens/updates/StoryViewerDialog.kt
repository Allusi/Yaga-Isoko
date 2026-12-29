package com.example.ui.screens.updates

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.entity.StoryEntity
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import kotlinx.coroutines.delay

@Composable
fun StoryViewerDialog(
    story: StoryEntity,
    allStories: List<StoryEntity> = listOf(story),
    lovedStoryIds: Set<String> = emptySet(),
    onSelectStory: (StoryEntity) -> Unit = {},
    onToggleLoveStory: (String) -> Unit = {},
    onReply: (StoryEntity, String) -> Unit,
    onDismiss: () -> Unit,
    onDeleteStory: ((StoryEntity) -> Unit)? = null
) {
    val storyList = remember(allStories, story) {
        if (allStories.any { it.storyId == story.storyId }) allStories else listOf(story)
    }
    var currentIndex by remember(story.storyId) {
        mutableStateOf(storyList.indexOfFirst { it.storyId == story.storyId }.coerceAtLeast(0))
    }
    val currentStory = storyList.getOrElse(currentIndex) { story }

    var replyText by remember(currentStory.storyId) { mutableStateOf("") }
    var isHolding by remember { mutableStateOf(false) }
    var isTypingFocused by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var reactionBurstEmoji by remember { mutableStateOf<String?>(null) }

    val progress = remember(currentStory.storyId) { Animatable(0f) }
    val isPaused = isHolding || isTypingFocused || replyText.isNotEmpty() || showDeleteConfirm
    val isCurrentLoved = lovedStoryIds.contains(currentStory.storyId)

    val loveScale by animateFloatAsState(
        targetValue = if (isCurrentLoved) 1.2f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "story_love_scale"
    )

    LaunchedEffect(reactionBurstEmoji) {
        if (reactionBurstEmoji != null) {
            delay(750)
            reactionBurstEmoji = null
        }
    }

    LaunchedEffect(currentStory.storyId, isPaused) {
        if (!isPaused) {
            val remaining = (1f - progress.value).coerceIn(0f, 1f)
            if (remaining > 0f) {
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = (remaining * 5500).toInt().coerceAtLeast(100),
                        easing = LinearEasing
                    )
                )
            }
            if (progress.value >= 0.99f) {
                if (currentIndex < storyList.lastIndex) {
                    val nextStory = storyList[currentIndex + 1]
                    currentIndex += 1
                    onSelectStory(nextStory)
                } else {
                    onDismiss()
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            // 1. Dynamic Media or Theme Backdrop
            val mediaUrl = currentStory.mediaUrl.trim()
            when {
                mediaUrl.startsWith("http") || mediaUrl.startsWith("content://") || mediaUrl.startsWith("file://") -> {
                    AsyncImage(
                        model = mediaUrl,
                        contentDescription = currentStory.caption,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                mediaUrl.startsWith("theme:") -> {
                    val theme = StoryBackdropTheme.fromMediaUrl(mediaUrl)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(theme.brush())
                    )
                }
                else -> {
                    Image(
                        painter = painterResource(id = R.drawable.img_story_bg_1785679623345),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Readability scrim
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.65f),
                                Color.Black.copy(alpha = 0.15f),
                                Color.Black.copy(alpha = 0.85f)
                            )
                        )
                    )
            )

            // Tap zones for previous/next + hold to pause
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(currentIndex, storyList.size) {
                        detectTapGestures(
                            onPress = {
                                isHolding = true
                                tryAwaitRelease()
                                isHolding = false
                            },
                            onTap = { offset ->
                                val isLeftZone = offset.x < size.width * 0.32f
                                if (isLeftZone) {
                                    if (currentIndex > 0) {
                                        val prev = storyList[currentIndex - 1]
                                        currentIndex -= 1
                                        onSelectStory(prev)
                                    }
                                } else {
                                    if (currentIndex < storyList.lastIndex) {
                                        val next = storyList[currentIndex + 1]
                                        currentIndex += 1
                                        onSelectStory(next)
                                    } else {
                                        onDismiss()
                                    }
                                }
                            }
                        )
                    }
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Segmented Progress & Author Header
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        storyList.forEachIndexed { idx, _ ->
                            val segmentProgress = when {
                                idx < currentIndex -> 1f
                                idx == currentIndex -> progress.value
                                else -> 0f
                            }
                            LinearProgressIndicator(
                                progress = { segmentProgress },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(3.5.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = GoldAccent,
                                trackColor = Color.White.copy(alpha = 0.32f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (currentStory.userAvatar.isNotBlank()) {
                                AsyncImage(
                                    model = currentStory.userAvatar,
                                    contentDescription = currentStory.userName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .border(1.5.dp, GoldAccent, CircleShape)
                                )
                            } else {
                                Surface(
                                    shape = CircleShape,
                                    color = EmeraldPrimary,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = currentStory.userName.take(1).uppercase(),
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Column {
                                Text(
                                    text = currentStory.userName,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                val hoursLeft = (((currentStory.expiresAt - System.currentTimeMillis()) / 3_600_000L)
                                    .coerceIn(1L, 24L))
                                Text(
                                    text = "24h Status • ${hoursLeft}h remaining",
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontSize = 11.5.sp
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (currentStory.isMyStory && onDeleteStory != null) {
                                IconButton(
                                    onClick = { showDeleteConfirm = true },
                                    modifier = Modifier.testTag("story_viewer_delete_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Delete status",
                                        tint = Color.White
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("story_viewer_close_button")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                            }
                        }
                    }
                }

                // Center Caption (styled differently for photo vs text card)
                val hasPhoto = mediaUrl.startsWith("http") || mediaUrl.startsWith("content://") || mediaUrl.startsWith("file://")
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    contentAlignment = if (hasPhoto) Alignment.BottomCenter else Alignment.Center
                ) {
                    if (currentStory.caption.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (hasPhoto) Color.Black.copy(alpha = 0.55f) else Color.Transparent
                        ) {
                            Text(
                                text = currentStory.caption,
                                color = Color.White,
                                fontSize = if (hasPhoto) 18.sp else 25.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = if (hasPhoto) 25.sp else 34.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                    }

                    // Reaction Burst Overlay
                    this@Column.AnimatedVisibility(
                        visible = reactionBurstEmoji != null,
                        enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
                        exit = scaleOut() + fadeOut(),
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        Text(
                            text = reactionBurstEmoji ?: "❤️",
                            fontSize = 68.sp
                        )
                    }
                }

                // Bottom Reactions, Love Button & Reply Bar
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.RemoveRedEye,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${currentStory.viewsCount} views",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        // Quick Reaction Chips
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf("🔥", "👏", "😍").forEach { emoji ->
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.16f),
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clickable {
                                            reactionBurstEmoji = emoji
                                            onReply(currentStory, emoji)
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(emoji, fontSize = 17.sp)
                                    }
                                }
                            }

                            // Love Reaction Button
                            Surface(
                                shape = CircleShape,
                                color = if (isCurrentLoved) LoveCrimson else Color.White.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .size(40.dp)
                                    .scale(loveScale)
                                    .clickable {
                                        if (!isCurrentLoved) reactionBurstEmoji = "❤️"
                                        onToggleLoveStory(currentStory.storyId)
                                    }
                                    .testTag("story_viewer_love_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isCurrentLoved) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = "Love status",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = replyText,
                            onValueChange = { replyText = it },
                            placeholder = {
                                Text(
                                    "Reply to ${currentStory.userName}...",
                                    color = Color.White.copy(alpha = 0.7f),
                                    fontSize = 13.sp
                                )
                            },
                            shape = RoundedCornerShape(24.dp),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = GoldAccent,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.45f),
                                focusedContainerColor = Color.Black.copy(alpha = 0.35f),
                                unfocusedContainerColor = Color.Black.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { isTypingFocused = it.isFocused }
                                .testTag("reply_story_input")
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        IconButton(
                            onClick = {
                                if (replyText.isNotBlank()) {
                                    onReply(currentStory, replyText.trim())
                                    replyText = ""
                                    onDismiss()
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(GoldAccent)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send reply", tint = Color.Black)
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Status?", fontWeight = FontWeight.Bold) },
            text = { Text("This 24h status will be removed from Supabase and hidden from your friends.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteStory?.invoke(currentStory)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_story_button")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun CreateStoryDialog(
    onPostStory: (caption: String, mediaUri: String?, backdropTheme: String) -> Unit,
    onDismiss: () -> Unit,
    isPublishing: Boolean = false
) {
    var caption by remember { mutableStateOf("") }
    var selectedTheme by remember { mutableStateOf(StoryBackdropTheme.EMERALD) }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) selectedImageUri = uri
    }

    AlertDialog(
        onDismissRequest = { if (!isPublishing) onDismiss() },
        confirmButton = {
            Button(
                onClick = {
                    if ((caption.isNotBlank() || selectedImageUri != null) && !isPublishing) {
                        onPostStory(
                            caption.trim().ifEmpty { "Shared a photo status" },
                            selectedImageUri?.toString(),
                            selectedTheme.key
                        )
                    }
                },
                enabled = !isPublishing && (caption.isNotBlank() || selectedImageUri != null),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                modifier = Modifier.testTag("publish_story_confirm_button")
            ) {
                if (isPublishing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Syncing...")
                } else {
                    Text("Post Status")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isPublishing
            ) {
                Text("Cancel")
            }
        },
        title = {
            Column {
                Text("New 24h Status Update", fontWeight = FontWeight.Bold)
                Text(
                    "Share a photo or styled announcement with friends",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Live Preview Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(145.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(selectedTheme.brush()),
                    contentAlignment = Alignment.Center
                ) {
                    if (selectedImageUri != null) {
                        AsyncImage(
                            model = selectedImageUri,
                            contentDescription = "Status photo preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.28f))
                        )
                        IconButton(
                            onClick = { selectedImageUri = null },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.6f))
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Remove photo", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }

                    Text(
                        text = caption.ifBlank { "Your 24h status preview..." },
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                // Theme Backdrop Selector
                if (selectedImageUri == null) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(StoryBackdropTheme.entries) { theme ->
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(theme.brush())
                                    .border(
                                        width = if (selectedTheme == theme) 2.5.dp else 0.dp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedTheme = theme }
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Image, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (selectedImageUri == null) "Add Photo Status" else "Change Photo")
                }

                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it },
                    label = { Text("Status Caption") },
                    placeholder = { Text("What's happening in your market today?") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_story_caption_input")
                )
            }
        }
    )
}
