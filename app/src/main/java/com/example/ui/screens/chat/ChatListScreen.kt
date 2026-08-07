package com.example.ui.screens.chat

import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.FriendRequestEntity
import com.example.ui.components.UserAvatar
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

enum class ChatFilter(val label: String) {
    ALL("All"),
    UNREAD("Unread"),
    GROUPS("Groups"),
    PINNED("Pinned"),
    INQUIRIES("Inquiries")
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
    onCreateGroupClick: () -> Unit = {},
    onTogglePin: (String) -> Unit = {},
    onToggleUnread: (String) -> Unit = {},
    onDeleteConversation: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var selectedFilter by remember { mutableStateOf(ChatFilter.ALL) }
    var selectedOptionsConversation by remember { mutableStateOf<ConversationEntity?>(null) }
    var conversationToDelete by remember { mutableStateOf<ConversationEntity?>(null) }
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
    val unreadTotal = remember(conversations) { conversations.count { it.unreadCount > 0 } }
    val groupsTotal = remember(conversations) { conversations.count { it.isGroup } }
    val pinnedTotal = remember(conversations) { conversations.count { it.isPinned } }
    val inquiriesTotal = remember(conversations) {
        conversations.count { it.conversationId.startsWith("conv_order_") || it.conversationId.startsWith("shop_inquiry_") }
    }

    // Filter & Sort chats
    val filteredChats = remember(searchQuery, selectedFilter, conversations) {
        conversations
            .filter { conv ->
                val displayName = if (conv.isGroup) conv.groupTitle else conv.participantName
                val matchesSearch = searchQuery.isBlank() ||
                        displayName.contains(searchQuery, ignoreCase = true) ||
                        conv.lastMessage.contains(searchQuery, ignoreCase = true)

                val matchesFilter = when (selectedFilter) {
                    ChatFilter.ALL -> true
                    ChatFilter.UNREAD -> conv.unreadCount > 0
                    ChatFilter.GROUPS -> conv.isGroup
                    ChatFilter.PINNED -> conv.isPinned
                    ChatFilter.INQUIRIES -> conv.conversationId.startsWith("conv_order_") || conv.conversationId.startsWith("shop_inquiry_")
                }

                matchesSearch && matchesFilter
            }
            .sortedWith(
                compareByDescending<ConversationEntity> { it.isPinned }
                    .thenByDescending { it.lastMessageTime }
            )
    }

    val pendingRequestsCount = friendRequests.count { it.status == "PENDING" }

    Scaffold(
        topBar = {
            if (isSearching) {
                TopAppBar(
                    title = {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search chats...", fontSize = 14.sp) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldPrimary,
                                unfocusedBorderColor = Color.Transparent,
                                focusedContainerColor = Color(0xFFF1F5F9),
                                unfocusedContainerColor = Color(0xFFF1F5F9)
                            ),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("header_search_input")
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            isSearching = false
                            searchQuery = ""
                        }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Close search", tint = EmeraldPrimary)
                        }
                    },
                    actions = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear search", tint = TextSecondaryLight)
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                )
            } else {
                TopAppBar(
                    title = {
                        Column {
                            Text("Yaga", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = EmeraldDark)
                            Text("Real-time Chat", fontSize = 12.sp, color = TextSecondaryLight)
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
                            onClick = onCreateGroupClick,
                            modifier = Modifier.testTag("new_group_action_button")
                        ) {
                            Icon(Icons.Default.GroupAdd, contentDescription = "New Group", tint = EmeraldPrimary)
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
                SmallFloatingActionButton(
                    onClick = onCreateGroupClick,
                    containerColor = EmeraldContainer,
                    contentColor = EmeraldDark,
                    modifier = Modifier.testTag("new_group_small_fab")
                ) {
                    Icon(Icons.Default.GroupAdd, contentDescription = "New Group")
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
            if (selectedFilter == ChatFilter.INQUIRIES) {
                Surface(
                    color = GoldAccent.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, GoldAccent.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Secure",
                            tint = Color(0xFFB45309),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Private Negotiations",
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFB45309),
                                fontSize = 13.sp
                            )
                            Text(
                                text = "Discuss prices, request discounts, and settle orders directly. Negotiations are fully private between you and the shop owner.",
                                color = TextSecondaryLight,
                                fontSize = 11.sp,
                                lineHeight = 15.sp
                            )
                        }
                    }
                }
            }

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

            // 1. ONLINE USERS ROW (Near Header)
            if (selectedFilter != ChatFilter.INQUIRIES) {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (onlineUsers.isNotEmpty()) OnlineGreen else Color.Gray)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Active Now",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = EmeraldContainer,
                            modifier = Modifier.padding(start = 6.dp)
                        ) {
                            Text(
                                text = "${onlineUsers.size} online",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldDark,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }

                    if (onlineUsers.isEmpty()) {
                        Text(
                            text = "No contacts online right now",
                            fontSize = 12.sp,
                            color = TextSecondaryLight,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    } else {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("online_users_row")
                        ) {
                            // Online User Avatars
                            items(onlineUsers, key = { "online_${it.conversationId}" }) { conv ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onOpenChat(conv.conversationId) }
                                        .testTag("online_user_item_${conv.conversationId}")
                                ) {
                                    Box(contentAlignment = Alignment.BottomEnd) {
                                        UserAvatar(
                                            name = conv.participantName,
                                            avatarUrl = conv.participantAvatar,
                                            size = 54.dp
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(15.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.background)
                                                .padding(2.dp)
                                                .clip(CircleShape)
                                                .background(OnlineGreen)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = conv.participantName.split(" ").firstOrNull() ?: conv.participantName,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onBackground,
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
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("chat_filters_scrollable")
            ) {
                items(ChatFilter.values()) { filter ->
                    val isSelected = selectedFilter == filter
                    val count = when (filter) {
                        ChatFilter.ALL -> conversations.size
                        ChatFilter.UNREAD -> unreadTotal
                        ChatFilter.GROUPS -> groupsTotal
                        ChatFilter.PINNED -> pinnedTotal
                        ChatFilter.INQUIRIES -> inquiriesTotal
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (isSelected) EmeraldPrimary else Color(0xFFF1F5F9),
                        contentColor = if (isSelected) Color.White else Color(0xFF475569),
                        border = if (isSelected) null else androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { selectedFilter = filter }
                            .testTag("chat_filter_${filter.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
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
                                        .background(if (isSelected) Color.White.copy(alpha = 0.25f) else Color(0xFFCBD5E1))
                                        .padding(horizontal = 6.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = count.toString(),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) Color.White else Color(0xFF334155)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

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
                        val emptyIcon = if (selectedFilter == ChatFilter.INQUIRIES) Icons.Default.Storefront else Icons.Default.QuestionAnswer
                        val emptyTitle = if (selectedFilter == ChatFilter.INQUIRIES) "No Shop Inquiries yet" else "No chats found"
                        val emptySub = if (selectedFilter == ChatFilter.INQUIRIES) {
                            "Tap 'Inquire' on any item in Isoko Marketplace to negotiate custom prices and chat securely with sellers here."
                        } else {
                            if (searchQuery.isNotBlank()) "Try searching for a different contact"
                            else "No conversations match the '${selectedFilter.label}' filter"
                        }

                        Icon(emptyIcon, contentDescription = null, tint = if (selectedFilter == ChatFilter.INQUIRIES) GoldAccent else Color.LightGray, modifier = Modifier.size(64.dp))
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
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(filteredChats, key = { it.conversationId }) { conv ->
                        ConversationRow(
                            conversation = conv,
                            isMuted = mutedConversations.contains(conv.conversationId),
                            onClick = { onOpenChat(conv.conversationId) },
                            onLongClick = { selectedOptionsConversation = conv }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 76.dp, end = 16.dp),
                            color = Color.LightGray.copy(alpha = 0.25f)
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
                            Surface(shape = CircleShape, color = EmeraldContainer, modifier = Modifier.size(44.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Groups, contentDescription = null, tint = EmeraldDark)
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

                        // Option 5: Delete Chat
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

        // 5. DELETE CONFIRMATION DIALOG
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

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onClick() },
                    onLongPress = { onLongClick() }
                )
            }
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("chat_row_${conversation.conversationId}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val isShop = conversation.conversationId.startsWith("conv_order_") || conversation.conversationId.startsWith("shop_inquiry_")

        // Avatar with online status / group badge / shop badge
        Box(contentAlignment = Alignment.BottomEnd) {
            if (isShop) {
                Surface(
                    shape = CircleShape,
                    color = if (conversation.conversationId.startsWith("conv_order_")) EmeraldContainer else Color(0xFFFEF3C7),
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (conversation.conversationId.startsWith("conv_order_")) Icons.Default.ShoppingBag else Icons.Default.Storefront,
                            contentDescription = "Shop",
                            tint = if (conversation.conversationId.startsWith("conv_order_")) EmeraldDark else Color(0xFFD97706),
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            } else if (conversation.isGroup) {
                Surface(
                    shape = CircleShape,
                    color = EmeraldContainer,
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Groups, contentDescription = null, tint = EmeraldDark, modifier = Modifier.size(28.dp))
                    }
                }
            } else {
                UserAvatar(
                    name = conversation.participantName,
                    avatarUrl = conversation.participantAvatar,
                    size = 52.dp,
                    testTag = "chat_avatar_${conversation.conversationId}"
                )
            }

            if (!conversation.isGroup && !isShop) {
                OnlineIndicatorDot(isOnline = conversation.isOnline)
            } else if (!isShop) {
                Surface(
                    shape = CircleShape,
                    color = EmeraldDark,
                    modifier = Modifier.size(16.dp)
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
                        color = if (conversation.unreadCount > 0) EmeraldPrimary else TextSecondaryLight,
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
                Text(
                    text = if (conversation.isTyping) "typing..." else conversation.lastMessage,
                    fontSize = 14.sp,
                    color = if (conversation.isTyping) EmeraldLight else TextSecondaryLight,
                    fontWeight = if (conversation.isTyping || conversation.unreadCount > 0) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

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
            .background(MaterialTheme.colorScheme.background)
            .padding(2.dp)
            .clip(CircleShape)
            .background(if (isOnline) OnlineGreen.copy(alpha = alpha) else Color(0xFF9CA3AF))
    )
}

