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
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.FriendRequestEntity
import com.example.data.local.entity.UserEntity
import com.example.ui.components.UserAvatar
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import com.example.service.ContactManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YagaFriendsScreen(
    friendRequests: List<FriendRequestEntity>,
    conversations: List<ConversationEntity>,
    currentUserId: String = "",
    currentUserPhone: String = "",
    onSearchUsers: suspend (String) -> List<UserEntity>,
    onSyncContacts: suspend (List<String>) -> List<UserEntity>,
    onSendFriendRequest: suspend (String, String) -> Unit,
    onRespondRequest: suspend (String, String) -> Unit,
    onCancelRequest: suspend (String) -> Unit = { reqId -> onRespondRequest(reqId, "CANCELLED") },
    onOpenChat: (String) -> Unit,
    onOpenChatWithUser: (UserEntity) -> Unit = { user -> onOpenChat(user.phone) },
    allowContactSync: Boolean = true,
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

    val incomingRequests = remember(friendRequests) {
        friendRequests.filter { !it.isOutgoing && it.status == "PENDING" }
    }
    val sentRequests = remember(friendRequests) {
        friendRequests.filter { it.isOutgoing && it.status == "PENDING" }
    }
    val visibleSearchResults = remember(searchResults, currentUserId, currentUserPhone) {
        val myDigits = currentUserPhone.filter { it.isDigit() }
        searchResults.filter { u ->
            val uDigits = u.phone.filter { it.isDigit() }
            val sameId = currentUserId.isNotBlank() && u.userId == currentUserId
            val samePhone = myDigits.isNotBlank() && uDigits.isNotBlank() &&
                (myDigits == uDigits || (myDigits.length >= 8 && uDigits.length >= 8 && myDigits.takeLast(8) == uDigits.takeLast(8)))
            !sameId && !samePhone
        }
    }
    val directConversations = remember(conversations) {
        conversations.filter {
            !it.isGroup &&
                !it.conversationId.startsWith("shop_inquiry_") &&
                !it.conversationId.startsWith("conv_order_")
        }
    }
    
    val context = LocalContext.current
    var hasContactsPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasRequestedSync by remember { mutableStateOf(false) }
    var showPermissionExplanationDialog by remember { mutableStateOf(false) }
    var permissionDeniedBanner by remember { mutableStateOf(false) }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasContactsPermission = granted
        if (granted) {
            permissionDeniedBanner = false
            hasRequestedSync = true
        } else {
            hasRequestedSync = false
            permissionDeniedBanner = true
            statusMessage = "Contacts permission was denied. Enable Contacts access in App Settings to sync your address book."
        }
    }

    LaunchedEffect(hasContactsPermission, hasRequestedSync) {
        if (hasContactsPermission && hasRequestedSync) {
            hasRequestedSync = false
            permissionDeniedBanner = false
            isSyncingContacts = true
            try {
                val contactManager = ContactManager(context.applicationContext ?: context)
                val phoneNumbers = contactManager.getLocalPhoneNumbers()

                val contactsOnApp = onSyncContacts(phoneNumbers)
                searchResults = contactsOnApp
                val myDigits = currentUserPhone.filter { it.isDigit() }
                val visibleMatches = contactsOnApp.filter { u ->
                    val uDigits = u.phone.filter { it.isDigit() }
                    val sameId = currentUserId.isNotBlank() && u.userId == currentUserId
                    val samePhone = myDigits.isNotBlank() && uDigits.isNotBlank() &&
                        (myDigits == uDigits || (myDigits.length >= 8 && uDigits.length >= 8 && myDigits.takeLast(8) == uDigits.takeLast(8)))
                    !sameId && !samePhone
                }
                if (visibleMatches.isEmpty()) {
                    if (phoneNumbers.isEmpty()) {
                        statusMessage = "No contacts found in device address book. Use Search above to find friends!"
                    } else {
                        statusMessage = "Scanned ${phoneNumbers.size} contacts: none are registered on Yaga yet."
                    }
                } else {
                    statusMessage = "Found ${visibleMatches.size} contact${if (visibleMatches.size == 1) "" else "s"} on Yaga Isoko!"
                }
            } catch (e: Exception) {
                android.util.Log.e("YagaFriendsScreen", "Error syncing contacts: ${e.message}", e)
                statusMessage = "Failed to sync contacts. Please check your connection and try again."
            } finally {
                isSyncingContacts = false
            }
        }
    }

    val launchContactSync = {
        val currentlyGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        hasContactsPermission = currentlyGranted
        if (!allowContactSync) {
            permissionDeniedBanner = false
            statusMessage = "Auto Contact Syncing is turned off in Settings. Enable it in Privacy Settings to sync contacts."
        } else if (currentlyGranted) {
            permissionDeniedBanner = false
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
                        contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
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
                        BadgeBox(badgeCount = incomingRequests.size) {
                            Text("Requests", fontWeight = FontWeight.Bold)
                        }
                    },
                    icon = { Icon(Icons.Default.PersonAdd, contentDescription = null) },
                    modifier = Modifier.testTag("tab_friend_requests")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("My Friends (${directConversations.size})", fontWeight = FontWeight.Bold) },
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = msg,
                            color = EmeraldDark,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        if (permissionDeniedBanner) {
                            TextButton(
                                onClick = {
                                    try {
                                        val intent = Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.fromParts("package", context.packageName, null)
                                        )
                                        context.startActivity(intent)
                                    } catch (_: Exception) { }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text("Settings", color = EmeraldPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                        IconButton(
                            onClick = {
                                statusMessage = null
                                permissionDeniedBanner = false
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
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
                        } else if (visibleSearchResults.isEmpty()) {
                            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Outlined.PersonSearch, contentDescription = null, tint = Color.LightGray, modifier = Modifier.size(56.dp))
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = if (searchQuery.isBlank()) "Search for friends above" else "No users found matching '$searchQuery'",
                                        color = TextSecondaryLight,
                                        fontSize = 14.sp
                                    )
                                    Text("Try searching with exact phone or full name", color = TextSecondaryLight, fontSize = 12.sp)
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(visibleSearchResults, key = { it.userId }) { user ->
                                    val cleanUserPhone = user.phone.filter { it.isDigit() }.takeLast(8)
                                    val req = if (cleanUserPhone.isNotEmpty()) {
                                        friendRequests.find {
                                            it.senderPhone.filter { c -> c.isDigit() }.takeLast(8) == cleanUserPhone ||
                                                it.recipientPhone.filter { c -> c.isDigit() }.takeLast(8) == cleanUserPhone
                                        }
                                    } else null
                                    val requestStatus = req?.status
                                    val conversation = if (cleanUserPhone.isNotEmpty()) {
                                        directConversations.find {
                                            it.participantPhone.filter { c -> c.isDigit() }.takeLast(8) == cleanUserPhone
                                        }
                                    } else {
                                        directConversations.find { it.participantId == user.userId }
                                    }

                                    UserSearchResultCard(
                                        user = user,
                                        requestStatus = requestStatus,
                                        isOutgoingRequest = req?.isOutgoing == true,
                                        onSendRequest = {
                                            if (user.phone.isBlank()) {
                                                statusMessage = "Cannot send request: ${user.name} hasn't added a phone number yet."
                                            } else {
                                                coroutineScope.launch {
                                                    onSendFriendRequest(user.phone, user.name)
                                                    statusMessage = "Friend request sent to ${user.name}!"
                                                }
                                            }
                                        },
                                        onRespondClick = { selectedTab = 1 },
                                        onMessageClick = {
                                            if (conversation != null) {
                                                onOpenChat(conversation.conversationId)
                                            } else {
                                                onOpenChatWithUser(user)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // Friend Requests Page Content (Strictly separate Incoming vs Sent Outgoing)
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Text(
                                text = "Incoming Friend Requests (${incomingRequests.size})",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        if (incomingRequests.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 28.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(Icons.Outlined.Inbox, contentDescription = null, tint = Color.LightGray, modifier = Modifier.size(48.dp))
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text("No incoming friend requests", color = TextSecondaryLight, fontSize = 14.sp)
                                    }
                                }
                            }
                        } else {
                            items(incomingRequests, key = { it.requestId }) { req ->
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

                        if (sentRequests.isNotEmpty()) {
                            item {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Sent Requests (${sentRequests.size})",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = TextSecondaryLight
                                )
                            }
                            items(sentRequests, key = { it.requestId }) { req ->
                                SentFriendRequestCard(
                                    request = req,
                                    onCancel = {
                                        coroutineScope.launch {
                                            onCancelRequest(req.requestId)
                                            statusMessage = "Cancelled sent friend request."
                                        }
                                    }
                                )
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
                            text = "My Friends & Connections (${directConversations.size})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        if (directConversations.isEmpty()) {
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
                                items(directConversations, key = { it.conversationId }) { conv ->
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
    isOutgoingRequest: Boolean = true,
    onSendRequest: () -> Unit,
    onRespondClick: (() -> Unit)? = null,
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
                val nowServer = com.example.data.SupabaseConfig.currentServerTimeMillis()
                val isOnline = user.onlinePresence &&
                    user.lastSeenTimestamp > 0L &&
                    (nowServer - user.lastSeenTimestamp) < 65_000L &&
                    (user.lastSeenTimestamp - nowServer) < 300_000L
                if (isOnline) {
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
            when {
                requestStatus == "PENDING" && isOutgoingRequest -> {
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
                requestStatus == "PENDING" && !isOutgoingRequest -> {
                    OutlinedButton(
                        onClick = { onRespondClick?.invoke() },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("respond_friend_btn_${user.userId}")
                    ) {
                        Text("Respond", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                requestStatus == "ACCEPTED" -> {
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
                        enabled = user.phone.isNotBlank(),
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
fun SentFriendRequestCard(
    request: FriendRequestEntity,
    onCancel: () -> Unit
) {
    val recipientLabel = request.senderAvatar.ifBlank {
        if (request.recipientPhone.isNotBlank()) "User (${request.recipientPhone.takeLast(4)})" else "Yaga User"
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sent_request_card_${request.requestId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            UserAvatar(
                name = recipientLabel,
                avatarUrl = "",
                size = 42.dp,
                testTag = "sent_request_avatar_${request.requestId}"
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(recipientLabel, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onBackground)
                Text(request.recipientPhone, fontSize = 12.sp, color = TextSecondaryLight)
                Text("Awaiting response", fontSize = 11.sp, color = GoldAccent, fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onCancel,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("cancel_sent_request_${request.requestId}")
            ) {
                Text("Cancel", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                if (conversation.isOnline) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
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
                    Text(
                        text = conversation.participantName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (conversation.isOnline) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = EmeraldContainer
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
                }
                Spacer(modifier = Modifier.height(2.dp))
                val statusString = if (conversation.isOnline) "Active now" else com.example.util.TimeUtils.formatLastSeenStatus(false, conversation.lastSeenTimestamp)
                val phonePrefix = if (conversation.participantPhone.isNotBlank()) "${conversation.participantPhone} • " else ""
                Text(
                    text = "$phonePrefix$statusString",
                    fontSize = 12.sp,
                    color = if (conversation.isOnline) EmeraldPrimary else TextSecondaryLight,
                    fontWeight = if (conversation.isOnline) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1
                )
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
