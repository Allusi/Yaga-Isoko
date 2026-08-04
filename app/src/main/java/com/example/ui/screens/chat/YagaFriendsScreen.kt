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
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.Manifest
import android.content.Context
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.FriendRequestEntity
import com.example.data.local.entity.UserEntity
import com.example.ui.components.UserAvatar
import com.example.ui.theme.*
import kotlinx.coroutines.launch

import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.example.service.ContactManager

@OptIn(ExperimentalMaterial3Api::class, ExperimentalPermissionsApi::class)
@Composable
fun YagaFriendsScreen(
    friendRequests: List<FriendRequestEntity>,
    conversations: List<ConversationEntity>,
    onSearchUsers: suspend (String) -> List<UserEntity>,
    onSyncContacts: suspend (List<String>) -> List<UserEntity>,
    onSendFriendRequest: suspend (String, String) -> Unit,
    onRespondRequest: suspend (String, String) -> Unit,
    onOpenChat: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    var selectedTab by remember { mutableStateOf(0) } // 0: Search & Add, 1: Friend Requests, 2: Friends List

    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<UserEntity>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var isSyncingContacts by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val pendingRequests = remember(friendRequests) { friendRequests.filter { it.status == "PENDING" } }
    
    val context = LocalContext.current
    val contactsPermissionState = rememberPermissionState(Manifest.permission.READ_CONTACTS)
    var hasRequestedSync by remember { mutableStateOf(false) }
    var showPermissionExplanationDialog by remember { mutableStateOf(false) }

    LaunchedEffect(contactsPermissionState.status.isGranted, hasRequestedSync) {
        if (contactsPermissionState.status.isGranted && hasRequestedSync) {
            hasRequestedSync = false
            isSyncingContacts = true
            try {
                val contactManager = ContactManager(context.createAttributionContext("contacts"))
                val phoneNumbers = contactManager.getLocalPhoneNumbers()
                
                val contactsOnApp = onSyncContacts(phoneNumbers)
                searchResults = contactsOnApp
                if (contactsOnApp.isEmpty()) {
                    statusMessage = "No contacts found using Yaga Isoko."
                } else {
                    statusMessage = "Found ${contactsOnApp.size} contacts on Yaga Isoko!"
                }
            } catch (e: Exception) {
                statusMessage = "Failed to sync contacts."
            } finally {
                isSyncingContacts = false
            }
        } else if (!contactsPermissionState.status.isGranted && hasRequestedSync) {
             // Let the system handle the permission dialog.
             // If denied permanently, we could reset hasRequestedSync here.
        }
    }
    
    val launchContactSync = {
        if (contactsPermissionState.status.isGranted) {
            hasRequestedSync = true
        } else {
            showPermissionExplanationDialog = true
        }
    }

    if (showPermissionExplanationDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionExplanationDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Contacts,
                    contentDescription = null,
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(40.dp)
                )
            },
            title = {
                Text(
                    text = "Sync Your Address Book",
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "To find friends who are already on Yaga Isoko, we need permission to scan your phone's address book.",
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Why we ask for this:",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Instantly discover contacts already on the platform.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Keep your in-app friend list synced as contacts change.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Your privacy is important to us. Your contacts are processed securely and we never store them on our servers or send messages without your permission.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPermissionExplanationDialog = false
                        hasRequestedSync = true
                        contactsPermissionState.launchPermissionRequest()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("contact_permission_confirm")
                ) {
                    Text("Allow Access", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showPermissionExplanationDialog = false },
                    modifier = Modifier.testTag("contact_permission_cancel")
                ) {
                    Text("Not Now", color = Color.Gray)
                }
            },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.padding(16.dp)
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Yaga Friends", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = EmeraldDark)
                        Text("Connect by phone number or full name", fontSize = 12.sp, color = TextSecondaryLight)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("friends_back_button")) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Tab Row for Search, Requests, Friends List
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = EmeraldPrimary
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Search / Add", fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.Default.PersonSearch, contentDescription = null) },
                    modifier = Modifier.testTag("tab_search_friend")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        BadgeBox(badgeCount = pendingRequests.size) {
                            Text("Requests", fontWeight = FontWeight.Bold)
                        }
                    },
                    icon = { Icon(Icons.Default.PersonAdd, contentDescription = null) },
                    modifier = Modifier.testTag("tab_friend_requests")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("My Friends (${conversations.size})", fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.Default.People, contentDescription = null) },
                    modifier = Modifier.testTag("tab_friends_list")
                )
            }

            statusMessage?.let { msg ->
                Surface(
                    color = EmeraldContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(msg, color = EmeraldDark, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        IconButton(onClick = { statusMessage = null }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = EmeraldPrimary)
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    // Search Friend Page Content
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    ) {
                        Text(
                            text = "Search Friends on Yaga Isoko",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Search by full name (e.g. 'Clarisse') or phone number (e.g. '+257 71')",
                            fontSize = 12.sp,
                            color = TextSecondaryLight
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Enter phone number or full name...") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = EmeraldPrimary) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = EmeraldPrimary,
                                    unfocusedBorderColor = Color.LightGray
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("friend_search_input")
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    if (searchQuery.isNotBlank()) {
                                        isSearching = true
                                        coroutineScope.launch {
                                            searchResults = onSearchUsers(searchQuery)
                                            isSearching = false
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(56.dp)
                                    .testTag("friend_search_button")
                            ) {
                                Text("Search", fontWeight = FontWeight.Bold)
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        OutlinedButton(
                            onClick = {
                                launchContactSync()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldPrimary)
                        ) {
                            Icon(Icons.Default.Contacts, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Find Friends from Phone Contacts", fontWeight = FontWeight.Medium)
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        if (isSearching || isSyncingContacts) {
                            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = EmeraldPrimary)
                            }
                        } else if (searchResults.isEmpty()) {
                            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Outlined.PersonSearch, contentDescription = null, tint = Color.LightGray, modifier = Modifier.size(56.dp))
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("No users found matching '$searchQuery'", color = TextSecondaryLight, fontSize = 14.sp)
                                    Text("Try searching with exact phone or full name", color = TextSecondaryLight, fontSize = 12.sp)
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(searchResults, key = { it.userId }) { user ->
                                    val cleanUserPhone = user.phone.filter { it.isDigit() }.takeLast(8)
                                    val req = friendRequests.find {
                                        it.senderPhone.filter { c -> c.isDigit() }.takeLast(8) == cleanUserPhone ||
                                        it.recipientPhone.filter { c -> c.isDigit() }.takeLast(8) == cleanUserPhone
                                    }
                                    val requestStatus = req?.status
                                    val conversation = conversations.find {
                                        it.participantPhone.filter { c -> c.isDigit() }.takeLast(8) == cleanUserPhone
                                    }
                                    val convId = conversation?.conversationId ?: user.phone
                                    
                                    UserSearchResultCard(
                                        user = user,
                                        requestStatus = requestStatus,
                                        onSendRequest = {
                                            coroutineScope.launch {
                                                onSendFriendRequest(user.phone, user.name)
                                                statusMessage = "Friend request sent to ${user.name}!"
                                            }
                                        },
                                        onMessageClick = { onOpenChat(convId) }
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // Friend Requests Page Content
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    ) {
                        Text(
                            text = "Pending Friend Requests (${pendingRequests.size})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        if (pendingRequests.isEmpty()) {
                            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Outlined.Inbox, contentDescription = null, tint = Color.LightGray, modifier = Modifier.size(56.dp))
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("No pending friend requests", color = TextSecondaryLight, fontSize = 14.sp)
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(pendingRequests, key = { it.requestId }) { req ->
                                    FriendRequestCard(
                                        request = req,
                                        onAccept = {
                                            coroutineScope.launch {
                                                onRespondRequest(req.requestId, "ACCEPTED")
                                                statusMessage = "Accepted friend request from ${req.senderName}!"
                                            }
                                        },
                                        onDecline = {
                                            coroutineScope.launch {
                                                onRespondRequest(req.requestId, "DECLINED")
                                                statusMessage = "Declined friend request."
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // Friends List Page Content
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    ) {
                        Text(
                            text = "My Friends & Connections (${conversations.size})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        if (conversations.isEmpty()) {
                            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Outlined.PeopleOutline, contentDescription = null, tint = Color.LightGray, modifier = Modifier.size(56.dp))
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("No friends connected yet", color = TextSecondaryLight, fontSize = 14.sp)
                                    Text("Search and add friends using the Search tab", fontSize = 12.sp, color = TextSecondaryLight)
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(conversations, key = { it.conversationId }) { conv ->
                                    FriendConnectionCard(
                                        conversation = conv,
                                        onMessageClick = { onOpenChat(conv.conversationId) }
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
fun UserSearchResultCard(
    user: UserEntity,
    requestStatus: String?,
    onSendRequest: () -> Unit,
    onMessageClick: (() -> Unit)? = null
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (requestStatus == "ACCEPTED" && onMessageClick != null) {
                    Modifier.clickable { onMessageClick() }
                } else {
                    Modifier
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.BottomEnd) {
                UserAvatar(
                    name = user.name,
                    avatarUrl = user.avatarUrl,
                    size = 48.dp,
                    testTag = "friend_avatar_${user.userId}"
                )
                if (user.onlinePresence) {
                    Box(
                        modifier = Modifier
                            .size(13.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(OnlineGreen)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(user.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onBackground)
                    if (user.verified) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(Icons.Default.Verified, contentDescription = "Verified", tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(user.phone.ifBlank { user.email }, fontSize = 13.sp, color = TextSecondaryLight)
                if (user.businessName.isNotBlank()) {
                    Text(user.businessName, fontSize = 12.sp, color = GoldAccent, fontWeight = FontWeight.Medium)
                }
            }
            when (requestStatus) {
                "PENDING" -> {
                    Button(
                        onClick = {},
                        enabled = false,
                        colors = ButtonDefaults.buttonColors(
                            disabledContainerColor = Color(0xFFE0E0E0),
                            disabledContentColor = Color(0xFF757575)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("add_friend_btn_${user.userId}")
                    ) {
                        Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Pending", fontSize = 13.sp)
                    }
                }
                "ACCEPTED" -> {
                    IconButton(
                        onClick = { onMessageClick?.invoke() },
                        modifier = Modifier.testTag("message_friend_btn_${user.userId}")
                    ) {
                        Icon(Icons.Default.Chat, contentDescription = "Message", tint = EmeraldPrimary)
                    }
                }
                else -> {
                    Button(
                        onClick = onSendRequest,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("add_friend_btn_${user.userId}")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add", fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun FriendRequestCard(
    request: FriendRequestEntity,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatar(
                    name = request.senderName,
                    avatarUrl = request.senderAvatar,
                    size = 46.dp,
                    testTag = "friend_request_avatar_${request.requestId}"
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(request.senderName, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onBackground)
                    Text(request.senderPhone, fontSize = 13.sp, color = TextSecondaryLight)
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onDecline,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Red),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("decline_request_${request.requestId}")
                ) {
                    Text("Decline")
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onAccept,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("accept_request_${request.requestId}")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Accept")
                }
            }
        }
    }
}

@Composable
fun FriendConnectionCard(
    conversation: ConversationEntity,
    onMessageClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.BottomEnd) {
                UserAvatar(
                    name = conversation.participantName,
                    avatarUrl = conversation.participantAvatar,
                    size = 48.dp,
                    testTag = "friend_conversation_avatar_${conversation.conversationId}"
                )
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(if (conversation.isOnline) OnlineGreen else Color(0xFF9CA3AF))
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(conversation.participantName, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onBackground)
                Spacer(modifier = Modifier.height(2.dp))
                Text(conversation.participantPhone.ifBlank { conversation.lastMessage }, fontSize = 13.sp, color = TextSecondaryLight, maxLines = 1)
            }
            IconButton(
                onClick = onMessageClick,
                modifier = Modifier
                    .background(EmeraldContainer, CircleShape)
                    .testTag("message_friend_${conversation.conversationId}")
            ) {
                Icon(Icons.Default.ChatBubble, contentDescription = "Message", tint = EmeraldPrimary)
            }
        }
    }
}

@Composable
fun BadgeBox(badgeCount: Int, content: @Composable () -> Unit) {
    Box(contentAlignment = Alignment.TopEnd) {
        content()
        if (badgeCount > 0) {
            Badge(containerColor = GoldAccent) {
                Text(badgeCount.toString(), color = Color.Black, fontSize = 10.sp)
            }
        }
    }
}
