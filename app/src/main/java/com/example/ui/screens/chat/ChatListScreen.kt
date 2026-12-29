package com.example.ui.screens.chat

import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.FriendRequestEntity
import com.example.ui.components.UserAvatar
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

enum class ChatFilter(val label: String) {
    ALL("All"),
    ONLINE("Online"),
    UNREAD("Unread"),
    GROUPS("Groups"),
    PINNED("Pinned")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatListScreen(
    conversations: List<ConversationEntity>,
    friendRequests: List<FriendRequestEntity>,
    onOpenChat: (String) -> Unit,
    onOpenCallLogs: () -> Unit,
    onOpenRequests: () -> Unit,
    onAddFriend: () -> Unit,
    onOpenYagaAiClick: () -> Unit = {},
    onTogglePin: (String) -> Unit = {},
    onToggleUnread: (String) -> Unit = {},
    onDeleteConversation: (String) -> Unit = {},
    onClearChat: (String) -> Unit = {},
    onRefreshPresence: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var selectedFilter by remember { mutableStateOf(ChatFilter.ALL) }
    var selectedOptionsConversation by remember { mutableStateOf<ConversationEntity?>(null) }
    var conversationToDelete by remember { mutableStateOf<ConversationEntity?>(null) }
    var conversationToClear by remember { mutableStateOf<ConversationEntity?>(null) }
    var mutedConversations by remember { mutableStateOf(setOf<String>()) }

    // Online users calculation - strictly active online contacts only (excluding shop inquiries from the online users bubble row)
    val onlineUsers = remember(conversations) {
        conversations.filter { 
            !it.isGroup && 
            it.isOnline && 
            !it.conversationId.startsWith("conv_order_") && 
            !it.conversationId.startsWith("shop_inquiry_") 
        }
    }

    // Unread count total
    val unreadTotal = remember(conversations) { conversations.count { it.unreadCount > 0 && !it.conversationId.startsWith("conv_order_") && !it.conversationId.startsWith("shop_inquiry_") } }
    val groupsTotal = remember(conversations) { conversations.count { it.isGroup && !it.conversationId.startsWith("conv_order_") && !it.conversationId.startsWith("shop_inquiry_") } }
    val pinnedTotal = remember(conversations) { conversations.count { it.isPinned && !it.conversationId.startsWith("conv_order_") && !it.conversationId.startsWith("shop_inquiry_") } }

    // Filter & Sort chats
    val filteredChats = remember(searchQuery, selectedFilter, conversations) {
        conversations
            .filter { conv ->
                val displayName = if (conv.isGroup) conv.groupTitle else conv.participantName
                val matchesSearch = searchQuery.isBlank() ||
                        displayName.contains(searchQuery, ignoreCase = true) ||
                        conv.lastMessage.contains(searchQuery, ignoreCase = true)

                val isNotInquiry = !conv.conversationId.startsWith("conv_order_") && !conv.conversationId.startsWith("shop_inquiry_")
                
                val matchesFilter = when (selectedFilter) {
                    ChatFilter.ALL -> true
                    ChatFilter.ONLINE -> conv.isOnline && !conv.isGroup
                    ChatFilter.UNREAD -> conv.unreadCount > 0
                    ChatFilter.GROUPS -> conv.isGroup
                    ChatFilter.PINNED -> conv.isPinned
                }

                matchesSearch && matchesFilter && isNotInquiry
            }
            .sortedWith(
                compareByDescending<ConversationEntity> { it.isPinned }
                    .thenByDescending { it.lastMessageTime }
            )
    }

    val pendingRequestsCount = friendRequests.count { !it.isOutgoing && it.status == "PENDING" }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (isSearching) {
                TopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    title = {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(
                                    "Search chats...",
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldPrimary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant
                            ),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("header_search_input")
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            isSearching = false
                            searchQuery = ""
                        }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Close search",
                                tint = EmeraldPrimary
                            )
                        }
                    },
                    actions = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    Icons.Default.Clear,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                )
            } else {
                val strings = LocalAppStrings.current
                TopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = strings.tabYaga,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 24.sp,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            if (unreadTotal > 0) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "$unreadTotal unread",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { isSearching = true },
                            modifier = Modifier.testTag("search_action_button")
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Search", tint = EmeraldPrimary)
                        }
                        IconButton(
                            onClick = onOpenCallLogs,
                            modifier = Modifier.testTag("call_logs_action_button")
                        ) {
                            Icon(Icons.Default.Call, contentDescription = "Call History", tint = EmeraldPrimary)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                )
            }
        },
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    onClick = onOpenYagaAiClick,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("yaga_ai_fab")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "Yaga AI",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Yaga AI",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                FloatingActionButton(
                    onClick = onAddFriend,
                    containerColor = EmeraldPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("new_chat_fab")
                ) {
                    Icon(Icons.Default.Chat, contentDescription = "New Chat")
                }
            }
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Friend Request Alert Banner if pending
            if (pendingRequestsCount > 0) {
                Surface(
                    color = EmeraldContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clickable { onOpenRequests() }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, tint = EmeraldPrimary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "$pendingRequestsCount pending friend request${if (pendingRequestsCount > 1) "s" else ""}",
                                fontWeight = FontWeight.Bold,
                                color = EmeraldDark,
                                fontSize = 13.sp
                            )
                        }
                        Text("View →", color = EmeraldPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }

            // 1. ONLINE USERS CARD (Near Header)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                tonalElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val infiniteTransition = rememberInfiniteTransition(label = "active_now_pulse")
                            val activeAlpha by infiniteTransition.animateFloat(
                                initialValue = 0.5f,
                                targetValue = 1f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(900, easing = FastOutSlowInEasing),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "active_alpha"
                            )
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(if (onlineUsers.isNotEmpty()) OnlineGreen.copy(alpha = activeAlpha) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Active Now",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = if (onlineUsers.isNotEmpty()) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.padding(end = 2.dp)
                            ) {
                                Text(
                                    text = "${onlineUsers.size} online",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (onlineUsers.isNotEmpty()) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                            IconButton(
                                onClick = onRefreshPresence,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("refresh_presence_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Refresh Presence",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    if (onlineUsers.isEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 2.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                                .clickable { onRefreshPresence() }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = "Sync presence",
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "No contacts currently online • Tap to refresh",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("online_users_row")
                        ) {
                            items(onlineUsers, key = { "online_${it.conversationId}" }) { conv ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onOpenChat(conv.conversationId) }
                                        .padding(horizontal = 2.dp, vertical = 2.dp)
                                        .testTag("online_user_item_${conv.conversationId}")
                                ) {
                                    Box(contentAlignment = Alignment.BottomEnd) {
                                        UserAvatar(
                                            name = conv.participantName,
                                            avatarUrl = conv.participantAvatar,
                                            size = 48.dp,
                                            modifier = Modifier.border(2.dp, OnlineGreen, CircleShape)
                                        )
                                        OnlineIndicatorDot(isOnline = true)
                                    }
                                    Spacer(modifier = Modifier.height(5.dp))
                                    Text(
                                        text = conv.participantName.split(" ").firstOrNull() ?: conv.participantName,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 60.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. CHAT FILTERS ROW (Below Online Users)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("chat_filters_scrollable")
            ) {
                items(ChatFilter.values()) { filter ->
                    val isSelected = selectedFilter == filter
                    val count = when (filter) {
                        ChatFilter.ALL -> conversations.filter { !it.conversationId.startsWith("conv_order_") && !it.conversationId.startsWith("shop_inquiry_") }.size
                        ChatFilter.ONLINE -> onlineUsers.size
                        ChatFilter.UNREAD -> unreadTotal
                        ChatFilter.GROUPS -> groupsTotal
                        ChatFilter.PINNED -> pinnedTotal
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.surface,
                        contentColor = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        border = if (isSelected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { selectedFilter = filter }
                            .testTag("chat_filter_${filter.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (filter == ChatFilter.ONLINE) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) Color.White else OnlineGreen)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                            }
                            Text(
                                text = filter.label,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                            if (count > 0) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) Color.White.copy(alpha = 0.25f)
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        )
                                        .padding(horizontal = 6.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = count.toString(),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // 3. CHATS LIST
            if (filteredChats.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        val emptyIcon = Icons.Default.QuestionAnswer
                        val emptyTitle = "No chats found"
                        val emptySub = if (searchQuery.isNotBlank()) "Try searching for a different contact"
                            else "No conversations match the '${selectedFilter.label}' filter"

                        Icon(emptyIcon, contentDescription = null, tint = Color.LightGray, modifier = Modifier.size(64.dp))
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(emptyTitle, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground, fontSize = 16.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = emptySub,
                            fontSize = 13.sp,
                            color = TextSecondaryLight,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.widthIn(max = 280.dp)
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 140.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredChats, key = { it.conversationId }) { conv ->
                        ConversationRow(
                            conversation = conv,
                            isMuted = mutedConversations.contains(conv.conversationId),
                            onClick = { onOpenChat(conv.conversationId) },
                            onLongClick = { selectedOptionsConversation = conv }
                        )
                    }
                }
            }
        }

        // 4. CLICK & HOLD (LONG PRESS) CHAT OPTIONS DIALOG
        selectedOptionsConversation?.let { conv ->
            val displayName = if (conv.isGroup) conv.groupTitle.ifBlank { conv.participantName } else conv.participantName
            val isMuted = mutedConversations.contains(conv.conversationId)

            AlertDialog(
                onDismissRequest = { selectedOptionsConversation = null },
                modifier = Modifier.testTag("chat_options_dialog"),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (conv.isGroup) {
                            if (conv.groupAvatar.isNotBlank()) {
                                AsyncImage(
                                    model = conv.groupAvatar,
                                    contentDescription = displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                )
                            } else {
                                Surface(shape = CircleShape, color = EmeraldContainer, modifier = Modifier.size(44.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Groups, contentDescription = null, tint = EmeraldDark)
                                    }
                                }
                            }
                        } else {
                            UserAvatar(name = conv.participantName, avatarUrl = conv.participantAvatar, size = 44.dp)
                        }
                        Column {
                            Text(text = displayName, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = if (conv.isGroup) "${conv.memberCount} members" else if (conv.isOnline) "Online" else "Offline",
                                fontSize = 12.sp,
                                color = TextSecondaryLight
                            )
                        }
                    }
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        // Option 1: Pin / Unpin
                        ChatOptionItem(
                            icon = Icons.Default.PushPin,
                            iconTint = if (conv.isPinned) Color(0xFFD97706) else EmeraldPrimary,
                            title = if (conv.isPinned) "Unpin Chat" else "Pin Chat to Top",
                            subtitle = if (conv.isPinned) "Remove from pinned list" else "Keep chat at the top of your list",
                            testTag = "option_pin_chat",
                            onClick = {
                                onTogglePin(conv.conversationId)
                                val msg = if (conv.isPinned) "Unpinned $displayName" else "Pinned $displayName to top"
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                selectedOptionsConversation = null
                            }
                        )

                        // Option 2: Mark as Read / Unread
                        ChatOptionItem(
                            icon = if (conv.unreadCount > 0) Icons.Default.MarkChatRead else Icons.Default.MarkChatUnread,
                            iconTint = EmeraldPrimary,
                            title = if (conv.unreadCount > 0) "Mark as Read" else "Mark as Unread",
                            subtitle = if (conv.unreadCount > 0) "Clear unread message badge" else "Highlight conversation as unread",
                            testTag = "option_mark_read_unread",
                            onClick = {
                                onToggleUnread(conv.conversationId)
                                val msg = if (conv.unreadCount > 0) "Marked as read" else "Marked as unread"
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                selectedOptionsConversation = null
                            }
                        )

                        // Option 3: Mute / Unmute Notifications
                        ChatOptionItem(
                            icon = if (isMuted) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                            iconTint = if (isMuted) EmeraldPrimary else Color(0xFF64748B),
                            title = if (isMuted) "Unmute Notifications" else "Mute Notifications",
                            subtitle = if (isMuted) "Turn alerts back on" else "Silence alerts for 8 hours",
                            testTag = "option_mute_notifications",
                            onClick = {
                                mutedConversations = if (isMuted) mutedConversations - conv.conversationId else mutedConversations + conv.conversationId
                                val msg = if (isMuted) "Notifications unmuted" else "Notifications muted for 8 hours"
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                selectedOptionsConversation = null
                            }
                        )

                        // Option 4: Open Chat
                        ChatOptionItem(
                            icon = Icons.Default.Chat,
                            iconTint = EmeraldPrimary,
                            title = "Open Conversation",
                            subtitle = "View messages & attachments",
                            testTag = "option_open_chat",
                            onClick = {
                                val id = conv.conversationId
                                selectedOptionsConversation = null
                                onOpenChat(id)
                            }
                        )

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = Color.LightGray.copy(alpha = 0.3f))

                        // Option 5: Clear Chat History
                        ChatOptionItem(
                            icon = Icons.Default.DeleteSweep,
                            iconTint = Color(0xFFE53E3E),
                            title = "Clear Chat History",
                            subtitle = "Delete all messages in this conversation",
                            testTag = "option_clear_chat",
                            onClick = {
                                conversationToClear = conv
                                selectedOptionsConversation = null
                            }
                        )

                        // Option 6: Delete Chat
                        ChatOptionItem(
                            icon = Icons.Default.DeleteForever,
                            iconTint = Color.Red,
                            title = "Delete Conversation",
                            subtitle = "Permanently remove chat & history",
                            testTag = "option_delete_chat",
                            onClick = {
                                conversationToDelete = conv
                                selectedOptionsConversation = null
                            }
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { selectedOptionsConversation = null }) {
                        Text("Cancel", color = TextSecondaryLight)
                    }
                }
            )
        }

        // 5. CLEAR CHAT CONFIRMATION DIALOG
        conversationToClear?.let { conv ->
            val displayName = if (conv.isGroup) conv.groupTitle.ifBlank { conv.participantName } else conv.participantName
            AlertDialog(
                onDismissRequest = { conversationToClear = null },
                modifier = Modifier.testTag("clear_chat_confirm_dialog"),
                icon = { Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = Color(0xFFE53E3E), modifier = Modifier.size(36.dp)) },
                title = { Text("Clear Chat History?", fontWeight = FontWeight.Bold) },
                text = { Text("Are you sure you want to clear all messages in '$displayName'? This action cannot be undone.") },
                confirmButton = {
                    Button(
                        onClick = {
                            onClearChat(conv.conversationId)
                            Toast.makeText(context, "Cleared chat history for $displayName", Toast.LENGTH_SHORT).show()
                            conversationToClear = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53E3E))
                    ) {
                        Text("Clear", color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { conversationToClear = null }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // 6. DELETE CONFIRMATION DIALOG
        conversationToDelete?.let { conv ->
            val displayName = if (conv.isGroup) conv.groupTitle.ifBlank { conv.participantName } else conv.participantName
            AlertDialog(
                onDismissRequest = { conversationToDelete = null },
                modifier = Modifier.testTag("delete_chat_confirm_dialog"),
                icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = Color.Red, modifier = Modifier.size(36.dp)) },
                title = { Text("Delete Chat?", fontWeight = FontWeight.Bold) },
                text = { Text("Are you sure you want to delete conversation with '$displayName'? This action cannot be undone.") },
                confirmButton = {
                    Button(
                        onClick = {
                            onDeleteConversation(conv.conversationId)
                            Toast.makeText(context, "Deleted conversation with $displayName", Toast.LENGTH_SHORT).show()
                            conversationToDelete = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                    ) {
                        Text("Delete", color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { conversationToDelete = null }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

@Composable
fun ChatOptionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(iconTint.copy(alpha = 0.12f))
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onBackground)
                Text(text = subtitle, fontSize = 11.sp, color = TextSecondaryLight)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConversationRow(
    conversation: ConversationEntity,
    isMuted: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    val formatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val timeStr = remember(conversation.lastMessageTime) {
        formatter.format(Date(conversation.lastMessageTime))
    }
    val displayName = remember(conversation) {
        if (conversation.isGroup) conversation.groupTitle.ifBlank { conversation.participantName }
        else conversation.participantName
    }
    val hasUnread = conversation.unreadCount > 0

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (hasUnread) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (hasUnread) 1.2.dp else 1.dp,
            color = if (hasUnread) EmeraldPrimary.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        ),
        tonalElevation = if (hasUnread) 2.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("chat_row_${conversation.conversationId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (hasUnread) EmeraldPrimary.copy(alpha = 0.04f) else Color.Transparent
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
        val isShop = conversation.conversationId.startsWith("conv_order_") || conversation.conversationId.startsWith("shop_inquiry_")

        // Avatar with online status / group badge / shop badge overlay
        Box(contentAlignment = Alignment.BottomEnd) {
            if (conversation.isGroup) {
                if (conversation.groupAvatar.isNotBlank()) {
                    AsyncImage(
                        model = conversation.groupAvatar,
                        contentDescription = displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, EmeraldPrimary.copy(alpha = 0.45f), CircleShape)
                            .testTag("chat_avatar_${conversation.conversationId}")
                    )
                } else {
                    Surface(
                        shape = CircleShape,
                        color = EmeraldContainer,
                        modifier = Modifier.size(52.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Groups, contentDescription = null, tint = EmeraldDark, modifier = Modifier.size(28.dp))
                        }
                    }
                }
            } else {
                val isOnlineNow = !conversation.isGroup && conversation.isOnline
                UserAvatar(
                    name = displayName,
                    avatarUrl = conversation.participantAvatar,
                    size = 52.dp,
                    modifier = if (isOnlineNow) Modifier.border(2.dp, OnlineGreen, CircleShape) else Modifier,
                    testTag = "chat_avatar_${conversation.conversationId}"
                )
            }

            if (conversation.isGroup) {
                Surface(
                    shape = CircleShape,
                    color = EmeraldDark,
                    modifier = Modifier.size(18.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "${conversation.memberCount}",
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else if (isShop) {
                val isOrder = conversation.conversationId.startsWith("conv_order_")
                Surface(
                    shape = CircleShape,
                    color = if (isOrder) EmeraldPrimary else Color(0xFFD97706),
                    modifier = Modifier.size(18.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isOrder) Icons.Default.ShoppingBag else Icons.Default.Storefront,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(10.dp)
                        )
                    }
                }
            } else if (conversation.isOnline) {
                OnlineIndicatorDot(isOnline = true)
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        // Name and Last Message
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    if (conversation.isPinned) {
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = "Pinned",
                            tint = Color(0xFFD97706),
                            modifier = Modifier
                                .size(15.dp)
                                .padding(end = 4.dp)
                        )
                    }
                    Text(
                        text = displayName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!conversation.isGroup && !isShop && conversation.isOnline) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = EmeraldContainer,
                            modifier = Modifier.padding(start = 2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(OnlineGreen)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "ONLINE",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = EmeraldDark
                                )
                            }
                        }
                    }
                    if (isShop) {
                        Spacer(modifier = Modifier.width(6.dp))
                        val isOrder = conversation.conversationId.startsWith("conv_order_")
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = if (isOrder) EmeraldContainer else Color(0xFFFEF3C7),
                            modifier = Modifier.padding(start = 2.dp)
                        ) {
                            Text(
                                text = if (isOrder) "ORDER" else "NEGOTIATING",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isOrder) EmeraldDark else Color(0xFFB45309),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isMuted) {
                        Icon(
                            imageVector = Icons.Default.NotificationsOff,
                            contentDescription = "Muted",
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier
                                .size(14.dp)
                                .padding(end = 4.dp)
                        )
                    }
                    Text(
                        text = timeStr,
                        fontSize = 12.sp,
                        color = if (conversation.unreadCount > 0) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (conversation.unreadCount > 0) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (conversation.isLastMessageOutgoing && !conversation.isTyping && conversation.lastMessage.isNotBlank()) {
                        val (statusIcon, statusTint) = when (conversation.lastMessageStatus) {
                            "SENDING", "PENDING" -> Icons.Default.Schedule to MaterialTheme.colorScheme.onSurfaceVariant
                            "READ" -> Icons.Default.DoneAll to ReadBlue
                            "DELIVERED" -> Icons.Default.DoneAll to MaterialTheme.colorScheme.onSurfaceVariant
                            else -> Icons.Default.Check to MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = conversation.lastMessageStatus,
                            tint = statusTint,
                            modifier = Modifier
                                .size(16.dp)
                                .padding(end = 4.dp)
                                .testTag("chat_list_status_icon")
                        )
                    }

                    val isOnlineFriend = !conversation.isGroup && !isShop && conversation.isOnline
                    val subtitleText = when {
                        conversation.isTyping -> "typing..."
                        conversation.lastMessage.isNotBlank() -> conversation.lastMessage
                        isOnlineFriend -> "Active now"
                        else -> ""
                    }
                    val subtitleColor = when {
                        conversation.isTyping -> EmeraldPrimary
                        conversation.lastMessage.isBlank() && isOnlineFriend -> EmeraldPrimary
                        conversation.unreadCount > 0 -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Text(
                        text = subtitleText,
                        fontSize = 13.5.sp,
                        color = subtitleColor,
                        fontWeight = if (conversation.isTyping || conversation.unreadCount > 0 || (conversation.lastMessage.isBlank() && isOnlineFriend)) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (conversation.unreadCount > 0) {
                    Surface(
                        shape = CircleShape,
                        color = EmeraldPrimary,
                        modifier = Modifier.padding(start = 8.dp)
                    ) {
                        Text(
                            text = conversation.unreadCount.toString(),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
fun OnlineIndicatorDot(isOnline: Boolean, modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "online_pulse")
    val alpha by infiniteTransition.animateFloat(
        initialValue = if (isOnline) 0.5f else 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )

    Box(
        modifier = modifier
            .size(15.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .padding(2.dp)
            .clip(CircleShape)
            .background(if (isOnline) OnlineGreen.copy(alpha = alpha) else Color(0xFF9CA3AF))
    )
}

