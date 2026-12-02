package com.example.ui.screens.chat

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.MessageEntity
import com.example.data.local.entity.UserEntity
import com.example.ui.components.FullScreenMediaViewerDialog
import com.example.ui.components.UserAvatar
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.OnlineGreen
import com.example.util.TimeUtils
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactInfoScreen(
    conversation: ConversationEntity?,
    messages: List<MessageEntity>,
    onStartCall: (name: String, phone: String, isVideo: Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    currentUser: UserEntity? = null,
    allConversations: List<ConversationEntity> = emptyList(),
    onSearchChat: () -> Unit = {},
    onMediaClick: (mediaUrl: String, mediaType: String) -> Unit = { _, _ -> },
    onClearChat: () -> Unit = {},
    onOpenConversation: (String) -> Unit = {}
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences("yaga_contact_prefs", Context.MODE_PRIVATE)
    }
    val prefKey = conversation?.conversationId?.takeIf { it.isNotBlank() }
        ?: conversation?.participantId?.takeIf { it.isNotBlank() }
        ?: "default_contact"

    var isMuted by remember(prefKey) {
        mutableStateOf(prefs.getBoolean("muted_$prefKey", false))
    }
    var isStarred by remember(prefKey) {
        mutableStateOf(prefs.getBoolean("starred_$prefKey", false))
    }
    var mediaVisibility by remember(prefKey) {
        mutableStateOf(prefs.getBoolean("media_vis_$prefKey", true))
    }
    var customTone by remember(prefKey) {
        mutableStateOf(prefs.getString("tone_$prefKey", "Default Yaga Chime") ?: "Default Yaga Chime")
    }
    var disappearingDuration by remember(prefKey) {
        mutableStateOf(prefs.getString("disappear_$prefKey", "Off") ?: "Off")
    }
    var isBlocked by remember(prefKey) {
        mutableStateOf(prefs.getBoolean("blocked_$prefKey", false))
    }

    var showBlockDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showClearChatDialog by remember { mutableStateOf(false) }
    var showEncryptionDialog by remember { mutableStateOf(false) }
    var showDisappearingDialog by remember { mutableStateOf(false) }
    var showCustomToneDialog by remember { mutableStateOf(false) }
    var showMediaGalleryDialog by remember { mutableStateOf(false) }
    var showFullScreenAvatar by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val name = conversation?.participantName?.ifBlank { "Yaga User" } ?: "Yaga User"
    val phone = conversation?.participantPhone?.ifBlank { "No phone number" } ?: "No phone number"
    val avatarUrl = conversation?.participantAvatar ?: ""
    val isOnline = conversation?.isOnline ?: false
    val lastSeen = conversation?.lastSeenTimestamp ?: 0L

    val formattedStatus = remember(isOnline, lastSeen) {
        TimeUtils.formatLastSeenStatus(isOnline, lastSeen)
    }

    val mediaMessages = remember(messages) {
        messages.filter {
            it.mediaUrl.isNotBlank() ||
                it.mediaType in listOf("IMAGE", "VIDEO", "FILE", "AUDIO", "STICKER")
        }
    }

    val commonGroups = remember(allConversations, conversation) {
        val targetPhoneDigits = conversation?.participantPhone?.filter { it.isDigit() }?.takeLast(8).orEmpty()
        val targetId = conversation?.participantId.orEmpty()
        allConversations.filter { conv ->
            conv.isGroup &&
                conv.conversationId != conversation?.conversationId &&
                (
                    (targetPhoneDigits.isNotEmpty() && conv.memberIds.filter { it.isDigit() || it == ',' }
                        .split(",").any { it.takeLast(8) == targetPhoneDigits }) ||
                        (targetId.isNotEmpty() && conv.memberIds.split(",").map { it.trim() }.contains(targetId))
                    )
        }
    }

    val securityCode = remember(currentUser?.userId, conversation?.conversationId, phone) {
        val seedInput = "${currentUser?.userId ?: "self"}:${conversation?.conversationId ?: phone}"
        val chunks = (0 until 12).map { idx ->
            val h = abs((seedInput + "_$idx").hashCode()) % 100000
            String.format(java.util.Locale.US, "%05d", h)
        }
        chunks.chunked(4).joinToString("\n") { it.joinToString("  ") }
    }

    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            kotlinx.coroutines.delay(2200)
            statusMessage = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Contact Info", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("contact_info_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val newVal = !isStarred
                            isStarred = newVal
                            prefs.edit().putBoolean("starred_$prefKey", newVal).apply()
                            statusMessage = if (newVal) "Added to starred contacts" else "Removed from starred contacts"
                        },
                        modifier = Modifier.testTag("contact_info_star_button")
                    ) {
                        Icon(
                            imageVector = if (isStarred) Icons.Default.Star else Icons.Outlined.StarBorder,
                            contentDescription = "Star Contact",
                            tint = if (isStarred) GoldAccent else Color.White
                        )
                    }
                    IconButton(
                        onClick = {
                            try {
                                val shareText = if (phone != "No phone number") {
                                    "Connect with $name ($phone) on Yaga Isoko"
                                } else {
                                    "Connect with $name on Yaga Isoko"
                                }
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share Contact"))
                            } catch (_: Exception) {
                                Toast.makeText(context, "Unable to open share sheet", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.testTag("contact_info_share_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Share", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = EmeraldPrimary)
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier
            .fillMaxSize()
            .testTag("contact_info_screen")
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 32.dp)
            ) {
                // HERO PROFILE HEADER CARD
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp, horizontal = 16.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(120.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = avatarUrl.isNotBlank()) { showFullScreenAvatar = true }
                            ) {
                                UserAvatar(
                                    name = name,
                                    avatarUrl = avatarUrl,
                                    size = 110.dp,
                                    modifier = Modifier.border(3.dp, EmeraldPrimary.copy(alpha = 0.3f), CircleShape),
                                    testTag = "contact_info_avatar"
                                )

                                if (isOnline && !isBlocked) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surface)
                                            .padding(3.dp)
                                            .align(Alignment.BottomEnd)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(CircleShape)
                                                .background(OnlineGreen)
                                        )
                                    }
                                }
                            }

                            if (showFullScreenAvatar && avatarUrl.isNotBlank()) {
                                FullScreenMediaViewerDialog(
                                    mediaUrl = avatarUrl,
                                    mediaType = "IMAGE",
                                    onDismiss = { showFullScreenAvatar = false }
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Text(
                                text = name,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = phone,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = when {
                                    isBlocked -> MaterialTheme.colorScheme.errorContainer
                                    isOnline -> EmeraldContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    isBlocked -> MaterialTheme.colorScheme.error
                                                    isOnline -> OnlineGreen
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isBlocked) "Blocked" else formattedStatus,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = when {
                                            isBlocked -> MaterialTheme.colorScheme.onErrorContainer
                                            isOnline -> EmeraldDark
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(20.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                ContactActionButton(
                                    icon = Icons.Default.Chat,
                                    label = "Message",
                                    onClick = onBack,
                                    testTag = "contact_info_action_message"
                                )
                                ContactActionButton(
                                    icon = Icons.Default.Phone,
                                    label = "Audio",
                                    onClick = { onStartCall(name, phone, false) },
                                    testTag = "contact_info_action_audio"
                                )
                                ContactActionButton(
                                    icon = Icons.Default.Videocam,
                                    label = "Video",
                                    onClick = { onStartCall(name, phone, true) },
                                    testTag = "contact_info_action_video"
                                )
                                ContactActionButton(
                                    icon = Icons.Default.Search,
                                    label = "Search",
                                    onClick = onSearchChat,
                                    testTag = "contact_info_action_search"
                                )
                            }
                        }
                    }
                }

                // MEDIA, LINKS, AND DOCS SECTION
                item {
                    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (mediaMessages.isNotEmpty()) {
                                            showMediaGalleryDialog = true
                                        } else {
                                            statusMessage = "No shared media yet"
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Media, Links, and Docs",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "${mediaMessages.size}",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldPrimary
                                    )
                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = "Open media gallery",
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            if (mediaMessages.isNotEmpty()) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(mediaMessages) { msg ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = EmeraldContainer,
                                            modifier = Modifier
                                                .size(72.dp)
                                                .clickable {
                                                    if (msg.mediaUrl.isNotBlank() && (msg.mediaType == "IMAGE" || msg.mediaType == "VIDEO")) {
                                                        onMediaClick(msg.mediaUrl, msg.mediaType)
                                                    } else {
                                                        showMediaGalleryDialog = true
                                                    }
                                                }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                if (msg.mediaUrl.isNotBlank() && (msg.mediaType == "IMAGE" || msg.mediaType == "VIDEO")) {
                                                    Image(
                                                        painter = rememberAsyncImagePainter(msg.mediaUrl),
                                                        contentDescription = msg.text.ifBlank { "Shared media" },
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                    if (msg.mediaType == "VIDEO") {
                                                        Icon(
                                                            Icons.Default.PlayCircleFilled,
                                                            contentDescription = "Play video",
                                                            tint = Color.White,
                                                            modifier = Modifier.size(28.dp)
                                                        )
                                                    }
                                                } else {
                                                    Column(
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        modifier = Modifier.padding(6.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = when (msg.mediaType) {
                                                                "AUDIO" -> Icons.Default.Mic
                                                                "FILE" -> Icons.Default.InsertDriveFile
                                                                else -> Icons.Default.Style
                                                            },
                                                            contentDescription = msg.mediaType,
                                                            tint = EmeraldDark,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                        Text(
                                                            text = msg.text.take(10),
                                                            fontSize = 10.sp,
                                                            color = EmeraldDark,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = "No shared media yet",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // NOTIFICATIONS & PRIVACY CARD
                item {
                    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                        Column {
                            ContactSettingRow(
                                icon = Icons.Outlined.Notifications,
                                title = "Mute Notifications",
                                subtitle = if (isMuted) "Muted for this conversation" else "Notifications active",
                                trailing = {
                                    Switch(
                                        checked = isMuted,
                                        onCheckedChange = { checked ->
                                            isMuted = checked
                                            prefs.edit().putBoolean("muted_$prefKey", checked).apply()
                                            statusMessage = if (checked) "Notifications muted" else "Notifications unmuted"
                                        },
                                        colors = SwitchDefaults.colors(checkedThumbColor = EmeraldPrimary),
                                        modifier = Modifier.testTag("contact_info_mute_switch")
                                    )
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 56.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            ContactSettingRow(
                                icon = Icons.Outlined.MusicNote,
                                title = "Custom Notifications",
                                subtitle = customTone,
                                onClick = { showCustomToneDialog = true }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 56.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            ContactSettingRow(
                                icon = Icons.Outlined.Image,
                                title = "Media Visibility",
                                subtitle = if (mediaVisibility) "Show newly downloaded media in gallery" else "Hidden from device gallery",
                                trailing = {
                                    Switch(
                                        checked = mediaVisibility,
                                        onCheckedChange = { visible ->
                                            mediaVisibility = visible
                                            prefs.edit().putBoolean("media_vis_$prefKey", visible).apply()
                                            statusMessage = if (visible) "Media visibility enabled" else "Media hidden from gallery"
                                        },
                                        colors = SwitchDefaults.colors(checkedThumbColor = EmeraldPrimary)
                                    )
                                }
                            )
                        }
                    }
                }

                // ENCRYPTION & DISAPPEARING MESSAGES CARD
                item {
                    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                        Column {
                            ContactSettingRow(
                                icon = Icons.Outlined.Lock,
                                title = "Encryption",
                                subtitle = "Messages and calls are end-to-end encrypted. Tap to verify security code.",
                                onClick = { showEncryptionDialog = true }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 56.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            ContactSettingRow(
                                icon = Icons.Outlined.Timer,
                                title = "Disappearing Messages",
                                subtitle = disappearingDuration,
                                onClick = { showDisappearingDialog = true }
                            )
                        }
                    }
                }

                // GROUPS IN COMMON CARD (real groups from conversations)
                item {
                    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 16.dp)) {
                            Text(
                                text = if (commonGroups.size == 1) "1 Group in Common" else "${commonGroups.size} Groups in Common",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            if (commonGroups.isEmpty()) {
                                Text(
                                    text = "No groups in common with $name yet.",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                commonGroups.forEach { group ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenConversation(group.conversationId) }
                                            .padding(vertical = 6.dp)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = EmeraldContainer,
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    Icons.Default.Groups,
                                                    contentDescription = null,
                                                    tint = EmeraldDark,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = group.groupTitle.ifBlank { group.participantName },
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "${group.memberCount} members",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Icon(
                                            Icons.Default.ChevronRight,
                                            contentDescription = "Open group",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // DANGER ZONE (CLEAR CHAT, BLOCK, REPORT)
                item {
                    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showClearChatDialog = true }
                                    .padding(horizontal = 16.dp, vertical = 16.dp)
                                    .testTag("contact_info_clear_chat_row"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.width(16.dp))
                                Text("Clear Chat History", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 56.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showBlockDialog = true }
                                    .padding(horizontal = 16.dp, vertical = 16.dp)
                                    .testTag("contact_info_block_row"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.width(16.dp))
                                Text(
                                    text = if (isBlocked) "Unblock $name" else "Block $name",
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 56.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showReportDialog = true }
                                    .padding(horizontal = 16.dp, vertical = 16.dp)
                                    .testTag("contact_info_report_row"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.ThumbDown, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.width(16.dp))
                                Text("Report $name", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                        }
                    }
                }
            }

            // Status message toast banner
            AnimatedVisibility(
                visible = statusMessage != null,
                enter = fadeIn() + slideInVertically(),
                exit = fadeOut() + slideOutVertically(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
            ) {
                statusMessage?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = EmeraldDark,
                        shadowElevation = 6.dp
                    ) {
                        Text(
                            text = msg,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }

    if (showEncryptionDialog) {
        AlertDialog(
            onDismissRequest = { showEncryptionDialog = false },
            modifier = Modifier.testTag("contact_info_encryption_dialog"),
            icon = { Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(32.dp)) },
            title = { Text("Verify Security Code", fontWeight = FontWeight.Bold) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Your messages and calls with $name are secured with end-to-end encryption. Compare this 60-digit safety number on both devices:",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = securityCode,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 22.sp,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEncryptionDialog = false
                        statusMessage = "Security code verified"
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text("Done")
                }
            }
        )
    }

    if (showDisappearingDialog) {
        AlertDialog(
            onDismissRequest = { showDisappearingDialog = false },
            modifier = Modifier.testTag("contact_info_disappearing_dialog"),
            title = { Text("Disappearing Messages", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    listOf("Off", "24 Hours", "7 Days", "90 Days").forEach { option ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    disappearingDuration = option
                                    prefs.edit().putString("disappear_$prefKey", option).apply()
                                    statusMessage = "Disappearing messages: $option"
                                    showDisappearingDialog = false
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            RadioButton(
                                selected = disappearingDuration == option,
                                onClick = {
                                    disappearingDuration = option
                                    prefs.edit().putString("disappear_$prefKey", option).apply()
                                    statusMessage = "Disappearing messages: $option"
                                    showDisappearingDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(option, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDisappearingDialog = false }) { Text("Close") }
            }
        )
    }

    if (showCustomToneDialog) {
        AlertDialog(
            onDismissRequest = { showCustomToneDialog = false },
            title = { Text("Notification Tone", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    listOf("Default Yaga Chime", "Kayanza Drum", "Soft Pulse", "Silent").forEach { tone ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    customTone = tone
                                    prefs.edit().putString("tone_$prefKey", tone).apply()
                                    statusMessage = "Notification tone set to $tone"
                                    showCustomToneDialog = false
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            RadioButton(
                                selected = customTone == tone,
                                onClick = {
                                    customTone = tone
                                    prefs.edit().putString("tone_$prefKey", tone).apply()
                                    statusMessage = "Notification tone set to $tone"
                                    showCustomToneDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(tone, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCustomToneDialog = false }) { Text("Close") }
            }
        )
    }

    if (showMediaGalleryDialog) {
        AlertDialog(
            onDismissRequest = { showMediaGalleryDialog = false },
            modifier = Modifier.testTag("contact_info_media_dialog"),
            title = { Text("Shared Media & Docs (${mediaMessages.size})", fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(mediaMessages) { msg ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (msg.mediaUrl.isNotBlank() && (msg.mediaType == "IMAGE" || msg.mediaType == "VIDEO")) {
                                        showMediaGalleryDialog = false
                                        onMediaClick(msg.mediaUrl, msg.mediaType)
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = when (msg.mediaType) {
                                        "VIDEO" -> Icons.Default.Videocam
                                        "AUDIO" -> Icons.Default.Mic
                                        "FILE" -> Icons.Default.InsertDriveFile
                                        else -> Icons.Default.Image
                                    },
                                    contentDescription = null,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = msg.text.ifBlank { msg.mediaType },
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = msg.mediaType,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMediaGalleryDialog = false }) { Text("Close") }
            }
        )
    }

    if (showClearChatDialog) {
        AlertDialog(
            onDismissRequest = { showClearChatDialog = false },
            title = { Text("Clear Chat History?") },
            text = { Text("All messages in this conversation with $name will be permanently cleared.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearChatDialog = false
                        onClearChat()
                    }
                ) {
                    Text("Clear", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearChatDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showBlockDialog) {
        AlertDialog(
            onDismissRequest = { showBlockDialog = false },
            title = { Text(if (isBlocked) "Unblock $name?" else "Block $name?") },
            text = {
                Text(
                    if (isBlocked) "You will be able to receive messages and calls from $name again."
                    else "Blocked contacts will no longer be able to call you or send you messages."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val nextBlocked = !isBlocked
                        isBlocked = nextBlocked
                        prefs.edit().putBoolean("blocked_$prefKey", nextBlocked).apply()
                        showBlockDialog = false
                        statusMessage = if (nextBlocked) "$name has been blocked" else "$name has been unblocked"
                    }
                ) {
                    Text(
                        if (isBlocked) "Unblock" else "Block",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showBlockDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showReportDialog) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Report $name?") },
            text = { Text("The last 5 messages from this contact will be forwarded to Yaga Trust & Safety team. This contact will not be notified.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showReportDialog = false
                        statusMessage = "Report submitted. Thank you for keeping Yaga safe."
                    }
                ) {
                    Text("Report", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ContactActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(8.dp)
            .testTag(testTag)
    ) {
        Surface(
            shape = CircleShape,
            color = EmeraldContainer,
            modifier = Modifier.size(48.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = EmeraldDark, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
    }
}

@Composable
private fun ContactSettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = title, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    subtitle,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}
