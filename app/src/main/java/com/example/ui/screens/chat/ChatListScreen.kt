package com.example.ui.screens.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    val filteredChats = remember(searchQuery, conversations) {
        if (searchQuery.isBlank()) conversations
        else conversations.filter {
            val displayName = if (it.isGroup) it.groupTitle else it.participantName
            displayName.contains(searchQuery, ignoreCase = true) ||
                    it.lastMessage.contains(searchQuery, ignoreCase = true)
        }
    }

    val pendingRequestsCount = friendRequests.count { it.status == "PENDING" }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Yaga", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = EmeraldDark)
                        Text("Real-time Chat", fontSize = 12.sp, color = TextSecondaryLight)
                    }
                },
                actions = {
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
            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search chats or contacts...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextSecondaryLight) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = EmeraldPrimary,
                    unfocusedBorderColor = Color.LightGray
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("chat_search_bar")
            )

            // Friend Request Alert Banner if pending
            if (pendingRequestsCount > 0) {
                Surface(
                    color = EmeraldContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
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

            // Chats List
            if (filteredChats.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.QuestionAnswer, contentDescription = null, tint = Color.LightGray, modifier = Modifier.size(64.dp))
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("No active chats yet", fontWeight = FontWeight.Bold, color = TextSecondaryLight)
                        Text("Tap + to add friends or inquire on Isoko marketplace", fontSize = 12.sp, color = TextSecondaryLight)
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
                            onClick = { onOpenChat(conv.conversationId) }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 76.dp, end = 16.dp),
                            color = Color.LightGray.copy(alpha = 0.3f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ConversationRow(
    conversation: ConversationEntity,
    onClick: () -> Unit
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
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Avatar with online status / group badge
        Box(contentAlignment = Alignment.BottomEnd) {
            if (conversation.isGroup) {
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

            if (!conversation.isGroup) {
                Box(
                    modifier = Modifier
                        .size(15.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.background)
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(if (conversation.isOnline) OnlineGreen else Color(0xFF9CA3AF))
                )
            } else {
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
                Text(
                    text = displayName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Text(
                    text = timeStr,
                    fontSize = 12.sp,
                    color = if (conversation.unreadCount > 0) EmeraldPrimary else TextSecondaryLight,
                    fontWeight = if (conversation.unreadCount > 0) FontWeight.Bold else FontWeight.Normal
                )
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
