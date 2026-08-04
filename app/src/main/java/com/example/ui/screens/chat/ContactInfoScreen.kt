package com.example.ui.screens.chat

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.MessageEntity
import com.example.ui.components.UserAvatar
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.OnlineGreen
import com.example.util.TimeUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactInfoScreen(
    conversation: ConversationEntity?,
    messages: List<MessageEntity>,
    onStartCall: (name: String, phone: String, isVideo: Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isMuted by remember { mutableStateOf(false) }
    var isStarred by remember { mutableStateOf(false) }
    var showBlockDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val name = conversation?.participantName ?: "Yaga User"
    val phone = conversation?.participantPhone ?: "+250 788 123 456"
    val avatarUrl = conversation?.participantAvatar ?: ""
    val isOnline = conversation?.isOnline ?: true
    val lastSeen = conversation?.lastSeenTimestamp ?: System.currentTimeMillis()

    val formattedStatus = remember(isOnline, lastSeen) {
        TimeUtils.formatLastSeenStatus(isOnline, lastSeen)
    }

    val mediaMessages = remember(messages) {
        messages.filter { it.mediaUrl.isNotBlank() || it.mediaType == "STICKER" || it.mediaType == "IMAGE" }
    }

    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            kotlinx.coroutines.delay(2000)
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
                    IconButton(onClick = { isStarred = !isStarred }) {
                        Icon(
                            imageVector = if (isStarred) Icons.Default.Star else Icons.Outlined.StarBorder,
                            contentDescription = "Star Contact",
                            tint = if (isStarred) GoldAccent else Color.White
                        )
                    }
                    IconButton(onClick = { statusMessage = "Sharing contact..." }) {
                        Icon(Icons.Default.Share, contentDescription = "Share", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = EmeraldPrimary)
            )
        },
        containerColor = Color(0xFFF8FAFC),
        modifier = modifier.fillMaxSize().testTag("contact_info_screen")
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
                        color = Color.White,
                        tonalElevation = 1.dp
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp, horizontal = 16.dp)
                        ) {
                            // Avatar with Online Badge
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(120.dp)
                            ) {
                                UserAvatar(
                                    name = name,
                                    avatarUrl = avatarUrl,
                                    size = 110.dp,
                                    modifier = Modifier.border(3.dp, EmeraldPrimary.copy(alpha = 0.3f), CircleShape),
                                    testTag = "contact_info_avatar"
                                )

                                if (isOnline) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(Color.White)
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

                            Spacer(modifier = Modifier.height(14.dp))

                            Text(
                                text = name,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A),
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = phone,
                                fontSize = 14.sp,
                                color = Color.Gray,
                                fontWeight = FontWeight.Medium
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = if (isOnline) EmeraldContainer else Color(0xFFF1F5F9),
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
                                            .background(if (isOnline) OnlineGreen else Color.Gray)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = formattedStatus,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isOnline) EmeraldDark else Color.DarkGray
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(20.dp))

                            // Action buttons (WhatsApp style: Message, Audio Call, Video Call, Search)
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
                                    onClick = { statusMessage = "Searching conversation history..." },
                                    testTag = "contact_info_action_search"
                                )
                            }
                        }
                    }
                }

                // ABOUT / BIO CARD
                item {
                    Surface(color = Color.White, tonalElevation = 1.dp) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                            Text(
                                text = "Hey there! I am using Yaga Isoko Burundi.",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Normal,
                                color = Color(0xFF1E293B)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Updated recently",
                                fontSize = 12.sp,
                                color = Color.Gray
                            )
                        }
                    }
                }

                // MEDIA, LINKS, AND DOCS SECTION
                item {
                    Surface(color = Color.White, tonalElevation = 1.dp) {
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Media, Links, and Docs",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.Gray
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
                                        contentDescription = null,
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
                                            modifier = Modifier.size(72.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                if (msg.mediaUrl.isNotBlank()) {
                                                    Image(
                                                        painter = rememberAsyncImagePainter(msg.mediaUrl),
                                                        contentDescription = null,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                } else {
                                                    Text(msg.text.take(15), fontSize = 10.sp, color = EmeraldDark)
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = "No shared media yet",
                                    fontSize = 13.sp,
                                    color = Color.Gray,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // NOTIFICATIONS & PRIVACY CARD
                item {
                    Surface(color = Color.White, tonalElevation = 1.dp) {
                        Column {
                            ContactSettingRow(
                                icon = Icons.Outlined.Notifications,
                                title = "Mute Notifications",
                                trailing = {
                                    Switch(
                                        checked = isMuted,
                                        onCheckedChange = { isMuted = it },
                                        colors = SwitchDefaults.colors(checkedThumbColor = EmeraldPrimary)
                                    )
                                }
                            )
                            HorizontalDivider(modifier = Modifier.padding(start = 56.dp), color = Color(0xFFF1F5F9))
                            ContactSettingRow(
                                icon = Icons.Outlined.MusicNote,
                                title = "Custom Notifications",
                                subtitle = "Default ringtone & notification sounds",
                                onClick = { statusMessage = "Custom sounds default" }
                            )
                            HorizontalDivider(modifier = Modifier.padding(start = 56.dp), color = Color(0xFFF1F5F9))
                            ContactSettingRow(
                                icon = Icons.Outlined.Image,
                                title = "Media Visibility",
                                subtitle = "Show newly downloaded media in phone gallery",
                                onClick = { statusMessage = "Media gallery visibility: On" }
                            )
                        }
                    }
                }

                // ENCRYPTION & DISAPPEARING MESSAGES CARD
                item {
                    Surface(color = Color.White, tonalElevation = 1.dp) {
                        Column {
                            ContactSettingRow(
                                icon = Icons.Outlined.Lock,
                                title = "Encryption",
                                subtitle = "Messages and calls are end-to-end encrypted. Tap to verify security code.",
                                onClick = { statusMessage = "End-to-end encryption verified ✅" }
                            )
                            HorizontalDivider(modifier = Modifier.padding(start = 56.dp), color = Color(0xFFF1F5F9))
                            ContactSettingRow(
                                icon = Icons.Outlined.Timer,
                                title = "Disappearing Messages",
                                subtitle = "Off",
                                onClick = { statusMessage = "Disappearing messages option" }
                            )
                        }
                    }
                }

                // GROUPS IN COMMON CARD
                item {
                    Surface(color = Color.White, tonalElevation = 1.dp) {
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 16.dp)) {
                            Text(
                                text = "1 Group in Common",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.Gray
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = CircleShape,
                                    color = EmeraldContainer,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("🇧🇮", fontSize = 20.sp)
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text("Isoko Traders Burundi 🇷🇼🇧🇮", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                                    Text("Simba, You, +182 others", fontSize = 12.sp, color = Color.Gray)
                                }
                            }
                        }
                    }
                }

                // DANGER ZONE (BLOCK & REPORT)
                item {
                    Surface(color = Color.White, tonalElevation = 1.dp) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showBlockDialog = true }
                                    .padding(horizontal = 16.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Block, contentDescription = null, tint = Color.Red, modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.width(16.dp))
                                Text("Block $name", color = Color.Red, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                            HorizontalDivider(modifier = Modifier.padding(start = 56.dp), color = Color(0xFFF1F5F9))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showReportDialog = true }
                                    .padding(horizontal = 16.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.ThumbDown, contentDescription = null, tint = Color.Red, modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.width(16.dp))
                                Text("Report $name", color = Color.Red, fontWeight = FontWeight.Bold, fontSize = 15.sp)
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
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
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

    if (showBlockDialog) {
        AlertDialog(
            onDismissRequest = { showBlockDialog = false },
            title = { Text("Block $name?") },
            text = { Text("Blocked contacts will no longer be able to call you or send you messages.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showBlockDialog = false
                        statusMessage = "$name has been blocked"
                    }
                ) {
                    Text("Block", color = Color.Red, fontWeight = FontWeight.Bold)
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
                    Text("Report", color = Color.Red, fontWeight = FontWeight.Bold)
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
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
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
        Icon(icon, contentDescription = title, tint = Color.Gray, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A))
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(subtitle, fontSize = 12.sp, color = Color.Gray, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}
