package com.example.ui.screens.chat

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.FriendRequestEntity
import com.example.data.local.entity.GiftRecipientTarget
import com.example.data.local.entity.UserEntity
import com.example.service.ContactManager
import com.example.ui.components.UserAvatar
import com.example.ui.theme.*
import kotlinx.coroutines.launch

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
    onSendGift: ((GiftRecipientTarget) -> Unit)? = null,
    onCreateGroup: (preselectedPhones: List<String>) -> Unit = {},
    allowContactSync: Boolean = true,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val context = LocalContext.current

    var selectedTab by rememberSaveable { mutableStateOf(0) } // 0: Discover, 1: Requests, 2: Friends
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<UserEntity>>(emptyList()) }
    var hasExecutedSearch by remember { mutableStateOf(false) }
    var isSearching by remember { mutableStateOf(false) }
    var isSyncingContacts by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    var friendsFilterQuery by rememberSaveable { mutableStateOf("") }
    var friendsOnlineOnly by rememberSaveable { mutableStateOf(false) }
    var showDirectAddDialog by remember { mutableStateOf(false) }
    var isGroupSelectMode by rememberSaveable { mutableStateOf(false) }
    val selectedForGroupMap = remember { mutableStateMapOf<String, Boolean>() }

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
        }.sortedWith(
            compareByDescending<ConversationEntity> { it.isOnline }
                .thenByDescending { it.lastSeenTimestamp }
                .thenBy { it.participantName.lowercase() }
        )
    }
    val groupConversations = remember(conversations) {
        conversations.filter {
            it.isGroup &&
                !it.conversationId.startsWith("shop_inquiry_") &&
                !it.conversationId.startsWith("conv_order_")
        }.sortedByDescending { it.lastMessageTime }
    }
    val onlineFriends = remember(directConversations) {
        directConversations.filter { it.isOnline }
    }
    val filteredFriends = remember(directConversations, friendsFilterQuery, friendsOnlineOnly) {
        directConversations.filter { conv ->
            val matchesOnline = !friendsOnlineOnly || conv.isOnline
            val matchesQuery = friendsFilterQuery.isBlank() ||
                conv.participantName.contains(friendsFilterQuery, ignoreCase = true) ||
                conv.participantPhone.contains(friendsFilterQuery, ignoreCase = true)
            matchesOnline && matchesQuery
        }
    }
    val selectedGroupFriends = remember(directConversations, selectedForGroupMap.toMap()) {
        directConversations.filter { selectedForGroupMap[it.conversationId] == true }
    }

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
                hasExecutedSearch = true
                val myDigits = currentUserPhone.filter { it.isDigit() }
                val visibleMatches = contactsOnApp.filter { u ->
                    val uDigits = u.phone.filter { it.isDigit() }
                    val sameId = currentUserId.isNotBlank() && u.userId == currentUserId
                    val samePhone = myDigits.isNotBlank() && uDigits.isNotBlank() &&
                        (myDigits == uDigits || (myDigits.length >= 8 && uDigits.length >= 8 && myDigits.takeLast(8) == uDigits.takeLast(8)))
                    !sameId && !samePhone
                }
                statusMessage = if (visibleMatches.isEmpty()) {
                    if (phoneNumbers.isEmpty()) {
                        "No contacts found in device address book. Use Search or Add by Phone!"
                    } else {
                        "Scanned ${phoneNumbers.size} contacts: none are registered on Yaga yet."
                    }
                } else {
                    "Found ${visibleMatches.size} contact${if (visibleMatches.size == 1) "" else "s"} on Yaga Isoko!"
                }
            } catch (e: Exception) {
                android.util.Log.e("YagaFriendsScreen", "Error syncing contacts: ${e.message}", e)
                statusMessage = "Failed to sync contacts. Please check your connection and try again."
            } finally {
                isSyncingContacts = false
            }
        }
    }

    val performSearch: () -> Unit = {
        if (searchQuery.isNotBlank()) {
            keyboardController?.hide()
            isSearching = true
            hasExecutedSearch = true
            coroutineScope.launch {
                try {
                    searchResults = onSearchUsers(searchQuery.trim())
                } catch (e: Exception) {
                    statusMessage = "Search failed. Please check your internet connection."
                } finally {
                    isSearching = false
                }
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

    val shareInviteLink: () -> Unit = {
        val inviteIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Join me on Yaga Isoko")
            putExtra(
                Intent.EXTRA_TEXT,
                "Hey! Join me on Yaga Isoko to chat, share updates, and discover local shops across Burundi."
            )
        }
        try {
            context.startActivity(Intent.createChooser(inviteIntent, "Invite Friend to Yaga"))
        } catch (_: Exception) {
            statusMessage = "Unable to open share sheet on this device."
        }
    }

    if (showPermissionExplanationDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionExplanationDialog = false },
            icon = {
                Surface(
                    shape = CircleShape,
                    color = EmeraldContainer,
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Contacts,
                            contentDescription = null,
                            tint = EmeraldDark,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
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
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Find friends who are already on Yaga Isoko by scanning your phone's address book.",
                        fontSize = 14.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    PermissionBenefitRow("Instantly discover contacts already on Yaga.")
                    PermissionBenefitRow("Keep your in-app friend list up to date.")
                    Text(
                        text = "Your contacts stay private and are only used to match existing Yaga phone numbers.",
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
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("contact_permission_confirm")
                ) {
                    Text("Allow Access", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showPermissionExplanationDialog = false },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("contact_permission_cancel")
                ) {
                    Text("Not Now", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface
        )
    }

    if (showDirectAddDialog) {
        DirectAddFriendDialog(
            initialQuery = searchQuery,
            onSendRequest = { phone, name ->
                coroutineScope.launch {
                    onSendFriendRequest(phone, name)
                    showDirectAddDialog = false
                    statusMessage = "Friend request sent to $name ($phone)!"
                }
            },
            onDismiss = { showDirectAddDialog = false }
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets.statusBars,
                title = {
                    Column {
                        Text(
                            text = "Yaga Friends",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 21.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Find people, manage requests & start chatting",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("friends_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    FilledTonalIconButton(
                        onClick = { onCreateGroup(emptyList()) },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = EmeraldPrimary.copy(alpha = 0.14f),
                            contentColor = EmeraldDark
                        ),
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("friends_create_group_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.GroupAdd,
                            contentDescription = "Create Group"
                        )
                    }
                    FilledTonalIconButton(
                        onClick = { showDirectAddDialog = true },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = EmeraldContainer,
                            contentColor = EmeraldDark
                        ),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("friends_quick_add_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PersonAddAlt1,
                            contentDescription = "Add Friend by Phone"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Hero Network Overview Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(BrandForestDeep, BrandEmeraldRich, EmeraldPrimary)
                        )
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FriendsHeroStatPill(
                        icon = Icons.Default.People,
                        count = "${directConversations.size}",
                        label = "Friends",
                        highlight = false,
                        onClick = {
                            friendsOnlineOnly = false
                            selectedTab = 2
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("friends_hero_stat_friends")
                    )
                    FriendsHeroStatPill(
                        icon = Icons.Default.Circle,
                        iconTint = Color(0xFF4ADE80),
                        count = "${onlineFriends.size}",
                        label = "Online",
                        highlight = false,
                        onClick = {
                            friendsOnlineOnly = true
                            selectedTab = 2
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("friends_hero_stat_online")
                    )
                    FriendsHeroStatPill(
                        icon = Icons.Default.Groups,
                        count = "${groupConversations.size}",
                        label = "Groups",
                        highlight = false,
                        onClick = { selectedTab = 2 },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("friends_hero_stat_groups")
                    )
                    FriendsHeroStatPill(
                        icon = Icons.Default.NotificationsActive,
                        iconTint = if (incomingRequests.isNotEmpty()) GoldLight else Color.White.copy(alpha = 0.9f),
                        count = "${incomingRequests.size}",
                        label = "Requests",
                        highlight = incomingRequests.isNotEmpty(),
                        onClick = { selectedTab = 1 },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("friends_hero_stat_requests")
                    )
                }
            }

            // Sleek Segmented Pill Navigation Tabs
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FriendsSegmentedTab(
                        selected = selectedTab == 0,
                        label = "Discover",
                        icon = Icons.Default.PersonSearch,
                        badgeCount = 0,
                        onClick = { selectedTab = 0 },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tab_search_friend")
                    )
                    FriendsSegmentedTab(
                        selected = selectedTab == 1,
                        label = "Requests",
                        icon = Icons.Default.PersonAdd,
                        badgeCount = incomingRequests.size,
                        onClick = { selectedTab = 1 },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tab_friend_requests")
                    )
                    FriendsSegmentedTab(
                        selected = selectedTab == 2,
                        label = "Friends",
                        icon = Icons.Default.People,
                        badgeCount = directConversations.size,
                        useMutedBadge = true,
                        onClick = { selectedTab = 2 },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tab_friends_list")
                    )
                }
            }

            // Animated Feedback Banner
            AnimatedVisibility(
                visible = statusMessage != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                statusMessage?.let { msg ->
                    Surface(
                        color = EmeraldContainer,
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (permissionDeniedBanner) Icons.Default.Info else Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = EmeraldDark,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = msg,
                                color = EmeraldDark,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 17.sp,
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
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 40.dp)
                                ) {
                                    Text("Settings", color = EmeraldDark, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                            IconButton(
                                onClick = {
                                    statusMessage = null
                                    permissionDeniedBanner = false
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Dismiss",
                                    tint = EmeraldDark,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    // ==========================================
                    // TAB 0: DISCOVER & ADD FRIENDS
                    // ==========================================
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                                tonalElevation = 1.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Search Yaga Directory",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = searchQuery,
                                            onValueChange = { searchQuery = it },
                                            placeholder = {
                                                Text(
                                                    text = "Name or phone (+257...)",
                                                    fontSize = 13.5.sp
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Default.Search,
                                                    contentDescription = null,
                                                    tint = EmeraldPrimary
                                                )
                                            },
                                            trailingIcon = {
                                                if (searchQuery.isNotEmpty()) {
                                                    IconButton(onClick = {
                                                        searchQuery = ""
                                                        searchResults = emptyList()
                                                        hasExecutedSearch = false
                                                    }) {
                                                        Icon(
                                                            imageVector = Icons.Default.Close,
                                                            contentDescription = "Clear search",
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                            keyboardActions = KeyboardActions(onSearch = { performSearch() }),
                                            shape = RoundedCornerShape(14.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = EmeraldPrimary,
                                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("friend_search_input")
                                        )

                                        Button(
                                            onClick = performSearch,
                                            enabled = searchQuery.isNotBlank() && !isSearching,
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                            shape = RoundedCornerShape(14.dp),
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            modifier = Modifier
                                                .height(54.dp)
                                                .testTag("friend_search_button")
                                        ) {
                                            Text("Find", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        }
                                    }
                                }
                            }
                        }

                        // Quick Action Cards Row (Sync Contacts + Add by Phone / Invite)
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                QuickDiscoverActionCard(
                                    icon = Icons.Default.Contacts,
                                    title = if (isSyncingContacts) "Syncing..." else "Phone Contacts",
                                    subtitle = "Find friends saved",
                                    containerColor = EmeraldContainer.copy(alpha = 0.65f),
                                    iconBg = EmeraldPrimary,
                                    isLoading = isSyncingContacts,
                                    onClick = launchContactSync,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sync_contacts_card")
                                )
                                QuickDiscoverActionCard(
                                    icon = Icons.Default.Dialpad,
                                    title = "Add by Phone",
                                    subtitle = "Send direct invite",
                                    containerColor = GoldAccent.copy(alpha = 0.14f),
                                    iconBg = GoldAccent,
                                    isLoading = false,
                                    onClick = { showDirectAddDialog = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("open_direct_add_friend_button")
                                )
                            }
                        }

                        // Create Group Featured Action Banner in Discover
                        item {
                            CreateGroupLaunchCard(
                                friendCount = directConversations.size,
                                showQuickSelectButton = false,
                                isQuickSelectActive = false,
                                onCreateGroupClick = { onCreateGroup(emptyList()) },
                                onToggleQuickSelect = {},
                                modifier = Modifier.testTag("discover_create_group_card")
                            )
                        }

                        if (isSearching || isSyncingContacts) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(32.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        CircularProgressIndicator(color = EmeraldPrimary)
                                        Text(
                                            text = if (isSyncingContacts) "Scanning your phone contacts..." else "Searching Yaga directory...",
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else if (visibleSearchResults.isEmpty()) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 24.dp, vertical = 28.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = EmeraldContainer,
                                            modifier = Modifier.size(64.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Outlined.PersonSearch,
                                                    contentDescription = null,
                                                    tint = EmeraldDark,
                                                    modifier = Modifier.size(32.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(14.dp))
                                        Text(
                                            text = if (!hasExecutedSearch || searchQuery.isBlank()) {
                                                "Grow your Yaga circle"
                                            } else {
                                                "No users found for \"$searchQuery\""
                                            },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = if (!hasExecutedSearch || searchQuery.isBlank()) {
                                                "Search by full name or Burundi phone number, sync contacts, or share an invite."
                                            } else {
                                                "Double-check the spelling or phone number, or invite them directly to Yaga Isoko."
                                            },
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            lineHeight = 18.sp
                                        )
                                        Spacer(modifier = Modifier.height(16.dp))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedButton(
                                                onClick = shareInviteLink,
                                                shape = RoundedCornerShape(12.dp),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldPrimary),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("invite_friend_share_button")
                                            ) {
                                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Invite Friend", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            }
                                            if (hasExecutedSearch && searchQuery.isNotBlank()) {
                                                Button(
                                                    onClick = { showDirectAddDialog = true },
                                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                                    shape = RoundedCornerShape(12.dp),
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("Add Number", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "People Found (${visibleSearchResults.size})",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.5.sp,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    TextButton(
                                        onClick = shareInviteLink,
                                        modifier = Modifier.heightIn(min = 40.dp)
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp), tint = EmeraldPrimary)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Invite More", color = EmeraldPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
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
                                    },
                                    onSendGiftClick = if (onSendGift != null && user.userId.isNotBlank()) {
                                        {
                                            onSendGift(
                                                GiftRecipientTarget(
                                                    userId = user.userId,
                                                    name = user.name,
                                                    phone = user.phone,
                                                    avatarUrl = user.avatarUrl
                                                )
                                            )
                                        }
                                    } else null
                                )
                            }
                        }
                    }
                }

                1 -> {
                    // ==========================================
                    // TAB 1: FRIEND REQUESTS (INCOMING & SENT)
                    // ==========================================
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            SectionHeaderRow(
                                title = "Incoming Requests",
                                count = incomingRequests.size,
                                accentColor = if (incomingRequests.isNotEmpty()) GoldAccent else EmeraldPrimary
                            )
                        }

                        if (incomingRequests.isEmpty()) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(28.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = EmeraldContainer.copy(alpha = 0.7f),
                                            modifier = Modifier.size(56.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Outlined.MarkEmailRead,
                                                    contentDescription = null,
                                                    tint = EmeraldDark,
                                                    modifier = Modifier.size(28.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = "You're all caught up!",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.5.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "No pending friend requests right now.",
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(modifier = Modifier.height(14.dp))
                                        Button(
                                            onClick = { selectedTab = 0 },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Find Friends", fontWeight = FontWeight.Bold)
                                        }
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
                                            statusMessage = "You and ${req.senderName} are now Yaga friends!"
                                        }
                                    },
                                    onDecline = {
                                        coroutineScope.launch {
                                            onRespondRequest(req.requestId, "DECLINED")
                                            statusMessage = "Declined friend request from ${req.senderName}."
                                        }
                                    }
                                )
                            }
                        }

                        if (sentRequests.isNotEmpty()) {
                            item {
                                Spacer(modifier = Modifier.height(6.dp))
                                SectionHeaderRow(
                                    title = "Sent Requests",
                                    count = sentRequests.size,
                                    accentColor = GoldAccent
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
                    // ==========================================
                    // TAB 2: MY FRIENDS, GROUPS & QUICK GROUP BUILDER
                    // ==========================================
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding(),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 12.dp,
                                bottom = if (isGroupSelectMode) 96.dp else 20.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // 1. Prominent Create Group & Quick Builder Banner
                            item {
                                CreateGroupLaunchCard(
                                    friendCount = directConversations.size,
                                    showQuickSelectButton = directConversations.isNotEmpty(),
                                    isQuickSelectActive = isGroupSelectMode,
                                    onCreateGroupClick = { onCreateGroup(emptyList()) },
                                    onToggleQuickSelect = {
                                        val next = !isGroupSelectMode
                                        isGroupSelectMode = next
                                        if (!next) selectedForGroupMap.clear()
                                    },
                                    modifier = Modifier.testTag("friends_create_group_card")
                                )
                            }

                            // 2. My Groups Strip (Always visible when groups exist, plus + New card)
                            if (groupConversations.isNotEmpty()) {
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            SectionHeaderRow(
                                                title = "Your Groups",
                                                count = groupConversations.size,
                                                accentColor = EmeraldPrimary
                                            )
                                            TextButton(
                                                onClick = { onCreateGroup(emptyList()) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                modifier = Modifier
                                                    .heightIn(min = 38.dp)
                                                    .testTag("friends_groups_new_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Add,
                                                    contentDescription = null,
                                                    tint = EmeraldPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("New Group", color = EmeraldPrimary, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                            }
                                        }

                                        LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.testTag("friends_my_groups_row")
                                        ) {
                                            items(groupConversations, key = { "group_card_${it.conversationId}" }) { group ->
                                                FriendTabGroupCard(
                                                    group = group,
                                                    onClick = { onOpenChat(group.conversationId) }
                                                )
                                            }
                                            item(key = "group_card_new_cta") {
                                                Surface(
                                                    onClick = { onCreateGroup(emptyList()) },
                                                    shape = RoundedCornerShape(16.dp),
                                                    color = EmeraldContainer.copy(alpha = 0.4f),
                                                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                                                    modifier = Modifier
                                                        .width(126.dp)
                                                        .height(104.dp)
                                                        .testTag("friends_groups_new_card")
                                                ) {
                                                    Column(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .padding(12.dp),
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.Center
                                                    ) {
                                                        Surface(
                                                            shape = CircleShape,
                                                            color = EmeraldPrimary,
                                                            modifier = Modifier.size(36.dp)
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(
                                                                    imageVector = Icons.Default.GroupAdd,
                                                                    contentDescription = "Create Group",
                                                                    tint = Color.White,
                                                                    modifier = Modifier.size(19.dp)
                                                                )
                                                            }
                                                        }
                                                        Spacer(modifier = Modifier.height(8.dp))
                                                        Text(
                                                            text = "New Group",
                                                            fontSize = 12.5.sp,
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

                            // 3. Active Now Bubbles (Hidden in quick-group selection to keep focus on picking)
                            if (onlineFriends.isNotEmpty() && !isGroupSelectMode) {
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Active Now",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.5.sp,
                                                color = MaterialTheme.colorScheme.onBackground
                                            )
                                            Text(
                                                text = "${onlineFriends.size} online",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = EmeraldPrimary
                                            )
                                        }
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                            items(onlineFriends, key = { "online_${it.conversationId}" }) { conv ->
                                                OnlineFriendBubble(
                                                    conversation = conv,
                                                    onClick = { onOpenChat(conv.conversationId) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 4. Filter & Search Friends
                            if (directConversations.isNotEmpty()) {
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = friendsFilterQuery,
                                            onValueChange = { friendsFilterQuery = it },
                                            placeholder = { Text("Filter friends by name or phone...", fontSize = 13.sp) },
                                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = EmeraldPrimary) },
                                            trailingIcon = {
                                                if (friendsFilterQuery.isNotEmpty()) {
                                                    IconButton(onClick = { friendsFilterQuery = "" }) {
                                                        Icon(Icons.Default.Close, contentDescription = "Clear filter", modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                            },
                                            singleLine = true,
                                            shape = RoundedCornerShape(14.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = EmeraldPrimary,
                                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("friends_filter_search")
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                FilterChip(
                                                    selected = !friendsOnlineOnly,
                                                    onClick = { friendsOnlineOnly = false },
                                                    label = { Text("All (${directConversations.size})", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) },
                                                    modifier = Modifier.testTag("friends_filter_all")
                                                )
                                                FilterChip(
                                                    selected = friendsOnlineOnly,
                                                    onClick = { friendsOnlineOnly = true },
                                                    leadingIcon = {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(8.dp)
                                                                .clip(CircleShape)
                                                                .background(OnlineGreen)
                                                        )
                                                    },
                                                    label = { Text("Online (${onlineFriends.size})", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) },
                                                    modifier = Modifier.testTag("friends_filter_online")
                                                )
                                            }

                                            if (isGroupSelectMode) {
                                                val allFilteredSelected = filteredFriends.isNotEmpty() && filteredFriends.all { selectedForGroupMap[it.conversationId] == true }
                                                TextButton(
                                                    onClick = {
                                                        if (allFilteredSelected) {
                                                            filteredFriends.forEach { selectedForGroupMap.remove(it.conversationId) }
                                                        } else {
                                                            filteredFriends.forEach { selectedForGroupMap[it.conversationId] = true }
                                                        }
                                                    },
                                                    modifier = Modifier.heightIn(min = 38.dp)
                                                ) {
                                                    Text(
                                                        text = if (allFilteredSelected) "Clear" else "Select All",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.sp,
                                                        color = EmeraldPrimary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (filteredFriends.isEmpty()) {
                                item {
                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(28.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = EmeraldContainer,
                                                modifier = Modifier.size(62.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.PeopleOutline,
                                                        contentDescription = null,
                                                        tint = EmeraldDark,
                                                        modifier = Modifier.size(30.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(12.dp))
                                            Text(
                                                text = if (directConversations.isEmpty()) "No friends connected yet" else "No matching friends",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 16.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = if (directConversations.isEmpty()) {
                                                    "Discover people on Yaga, sync contacts, or create a group using phone numbers."
                                                } else {
                                                    "Try clearing your filter or switching back to All Friends."
                                                },
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center
                                            )
                                            Spacer(modifier = Modifier.height(14.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                Button(
                                                    onClick = {
                                                        if (directConversations.isEmpty()) {
                                                            selectedTab = 0
                                                        } else {
                                                            friendsFilterQuery = ""
                                                            friendsOnlineOnly = false
                                                        }
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                                    shape = RoundedCornerShape(12.dp),
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Text(
                                                        text = if (directConversations.isEmpty()) "Discover Friends" else "Show All Friends",
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                if (directConversations.isEmpty()) {
                                                    OutlinedButton(
                                                        onClick = { onCreateGroup(emptyList()) },
                                                        shape = RoundedCornerShape(12.dp),
                                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldPrimary),
                                                        modifier = Modifier.heightIn(min = 48.dp)
                                                    ) {
                                                        Text("Create Group", fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                items(filteredFriends, key = { it.conversationId }) { conv ->
                                    val isSelectedForGroup = selectedForGroupMap[conv.conversationId] == true
                                    FriendConnectionCard(
                                        conversation = conv,
                                        isSelectionMode = isGroupSelectMode,
                                        isSelected = isSelectedForGroup,
                                        onToggleSelect = {
                                            selectedForGroupMap[conv.conversationId] = !isSelectedForGroup
                                        },
                                        onMessageClick = { onOpenChat(conv.conversationId) },
                                        onGiftClick = if (onSendGift != null && conv.participantId.isNotBlank()) {
                                            {
                                                onSendGift(
                                                    GiftRecipientTarget(
                                                        userId = conv.participantId,
                                                        name = conv.participantName,
                                                        phone = conv.participantPhone,
                                                        avatarUrl = conv.participantAvatar
                                                    )
                                                )
                                            }
                                        } else null
                                    )
                                }
                            }
                        }

                        // Sticky Quick Group Launch Bar when multi-selecting friends
                        androidx.compose.animation.AnimatedVisibility(
                            visible = isGroupSelectMode,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                            modifier = Modifier.align(Alignment.BottomCenter)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 6.dp,
                                shadowElevation = 10.dp,
                                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .navigationBarsPadding()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (selectedGroupFriends.isEmpty()) {
                                                "Tap friends to include"
                                            } else {
                                                "${selectedGroupFriends.size} friend${if (selectedGroupFriends.size == 1) "" else "s"} selected"
                                            },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Continue to name & customize your group",
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            isGroupSelectMode = false
                                            selectedForGroupMap.clear()
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Cancel", fontSize = 12.5.sp)
                                    }
                                    Button(
                                        onClick = {
                                            val preselectedPhones = selectedGroupFriends.mapNotNull {
                                                it.participantPhone.trim().takeIf { p -> p.isNotBlank() }
                                            }
                                            isGroupSelectMode = false
                                            selectedForGroupMap.clear()
                                            onCreateGroup(preselectedPhones)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("friends_launch_group_with_selected_button")
                                    ) {
                                        Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(17.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (selectedGroupFriends.isEmpty()) "New Group" else "Next (${selectedGroupFriends.size})",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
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
private fun FriendsHeroStatPill(
    icon: ImageVector,
    count: String,
    label: String,
    highlight: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconTint: Color = Color.White
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (highlight) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.14f),
        border = if (highlight) BorderStroke(1.dp, GoldLight.copy(alpha = 0.7f)) else null,
        modifier = modifier.heightIn(min = 56.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = count,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp
                )
            }
            Text(
                text = label,
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun FriendsSegmentedTab(
    selected: Boolean,
    label: String,
    icon: ImageVector,
    badgeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    useMutedBadge: Boolean = false
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
        shadowElevation = if (selected) 2.dp else 0.dp,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                fontSize = 12.5.sp,
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (badgeCount > 0) {
                Spacer(modifier = Modifier.width(4.dp))
                Surface(
                    shape = CircleShape,
                    color = if (useMutedBadge) {
                        if (selected) EmeraldContainer else MaterialTheme.colorScheme.surfaceVariant
                    } else {
                        GoldAccent
                    }
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else "$badgeCount",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (useMutedBadge) {
                            if (selected) EmeraldDark else MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            Color.Black
                        },
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickDiscoverActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    containerColor: Color,
    iconBg: Color,
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = !isLoading,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        tonalElevation = 1.dp,
        modifier = modifier.heightIn(min = 72.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(containerColor.copy(alpha = 0.28f))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = iconBg,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PermissionBenefitRow(text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = Icons.Default.Check,
            contentDescription = null,
            tint = EmeraldPrimary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = text,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    count: Int,
    accentColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            fontWeight = FontWeight.Bold,
            fontSize = 15.5.sp,
            color = MaterialTheme.colorScheme.onBackground
        )
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = accentColor.copy(alpha = 0.16f)
        ) {
            Text(
                text = "$count",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (accentColor == GoldAccent) Color(0xFFB45309) else accentColor,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun OnlineFriendBubble(
    conversation: ConversationEntity,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(68.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 4.dp)
            .testTag("online_friend_bubble_${conversation.conversationId}")
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .border(2.dp, OnlineGreen, CircleShape)
                    .padding(3.dp)
            ) {
                UserAvatar(
                    name = conversation.participantName,
                    avatarUrl = conversation.participantAvatar,
                    size = 50.dp
                )
            }
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.background)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(OnlineGreen)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = conversation.participantName.split(" ").firstOrNull() ?: conversation.participantName,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DirectAddFriendDialog(
    initialQuery: String,
    onSendRequest: (phone: String, name: String) -> Unit,
    onDismiss: () -> Unit
) {
    val initialDigits = remember(initialQuery) {
        if (initialQuery.any { it.isDigit() }) initialQuery.trim() else ""
    }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf(initialDigits) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Surface(
                shape = CircleShape,
                color = EmeraldContainer,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.PersonAddAlt1, contentDescription = null, tint = EmeraldDark)
                }
            }
        },
        title = { Text("Add Friend by Phone", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Send a friend request directly using their Yaga phone number.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Friend Name (Optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("direct_add_friend_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone Number") },
                    placeholder = { Text("+257 79 000 000") },
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = EmeraldPrimary) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("direct_add_friend_phone_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = phone.trim()
                    if (trimmed.isNotBlank()) {
                        val formattedPhone = if (trimmed.startsWith("+")) trimmed else "+257 $trimmed"
                        val contactName = name.trim().ifBlank { "Yaga User" }
                        onSendRequest(formattedPhone, contactName)
                    }
                },
                enabled = phone.any { it.isDigit() },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("direct_add_friend_confirm_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Send Request", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel")
            }
        },
        shape = RoundedCornerShape(22.dp)
    )
}

@Composable
fun UserSearchResultCard(
    user: UserEntity,
    requestStatus: String?,
    isOutgoingRequest: Boolean = true,
    onSendRequest: () -> Unit,
    onRespondClick: (() -> Unit)? = null,
    onMessageClick: (() -> Unit)? = null,
    onSendGiftClick: (() -> Unit)? = null
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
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
                    size = 50.dp,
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
                    Text(
                        text = user.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (user.verified) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = "Verified",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = user.phone.ifBlank { user.email },
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (user.businessName.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = GoldAccent.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = user.businessName,
                            fontSize = 10.5.sp,
                            color = Color(0xFFB45309),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            when {
                requestStatus == "PENDING" && isOutgoingRequest -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("add_friend_btn_${user.userId}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Pending",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                requestStatus == "PENDING" && !isOutgoingRequest -> {
                    OutlinedButton(
                        onClick = { onRespondClick?.invoke() },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldPrimary),
                        border = BorderStroke(1.dp, EmeraldPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("respond_friend_btn_${user.userId}")
                    ) {
                        Text("Respond", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
                requestStatus == "ACCEPTED" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (onSendGiftClick != null) {
                            FilledTonalIconButton(
                                onClick = onSendGiftClick,
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = GoldAccent.copy(alpha = 0.22f),
                                    contentColor = Color(0xFF92400E)
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("gift_search_friend_btn_${user.userId}")
                            ) {
                                Icon(Icons.Default.CardGiftcard, contentDescription = "Send Gift", modifier = Modifier.size(18.dp))
                            }
                        }
                        FilledTonalButton(
                            onClick = { onMessageClick?.invoke() },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = EmeraldContainer,
                                contentColor = EmeraldDark
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("message_friend_btn_${user.userId}")
                        ) {
                            Icon(Icons.Default.ChatBubble, contentDescription = "Message", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Chat", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                else -> {
                    Button(
                        onClick = onSendRequest,
                        enabled = user.phone.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("add_friend_btn_${user.userId}")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Add", fontSize = 13.sp, fontWeight = FontWeight.Bold)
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
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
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
                size = 46.dp,
                testTag = "sent_request_avatar_${request.requestId}"
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = recipientLabel,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = request.recipientPhone,
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(3.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = GoldAccent.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "Awaiting response",
                        fontSize = 10.5.sp,
                        color = Color(0xFFB45309),
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            OutlinedButton(
                onClick = onCancel,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("cancel_sent_request_${request.requestId}")
            ) {
                Text("Cancel", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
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
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.28f)),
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
                    size = 50.dp,
                    testTag = "friend_request_avatar_${request.requestId}"
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = request.senderName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = EmeraldContainer
                        ) {
                            Text(
                                text = "New",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldDark,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = request.senderPhone,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onDecline,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("decline_request_${request.requestId}")
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Decline", fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = onAccept,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("accept_request_${request.requestId}")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Accept", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun CreateGroupLaunchCard(
    friendCount: Int,
    showQuickSelectButton: Boolean,
    isQuickSelectActive: Boolean,
    onCreateGroupClick: () -> Unit,
    onToggleQuickSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isQuickSelectActive) EmeraldPrimary else EmeraldPrimary.copy(alpha = 0.35f)
        ),
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            EmeraldContainer.copy(alpha = 0.5f),
                            EmeraldPrimary.copy(alpha = 0.08f)
                        )
                    )
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = EmeraldPrimary,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.GroupAdd,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isQuickSelectActive) "Quick Group Builder" else "Create a Group Chat",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (isQuickSelectActive) {
                        "Select friends below, then tap Next"
                    } else if (friendCount > 0) {
                        "Bring friends & market teams together"
                    } else {
                        "Start a group with friends or phone numbers"
                    },
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (showQuickSelectButton) {
                OutlinedButton(
                    onClick = onToggleQuickSelect,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, EmeraldPrimary),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isQuickSelectActive) EmeraldPrimary else Color.Transparent,
                        contentColor = if (isQuickSelectActive) Color.White else EmeraldDark
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .testTag("friends_quick_group_select_toggle")
                ) {
                    Text(
                        text = if (isQuickSelectActive) "Done" else "Select",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }
            if (!isQuickSelectActive) {
                Button(
                    onClick = onCreateGroupClick,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .testTag("friends_tab_new_group_button")
                ) {
                    Text("Create", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                }
            }
        }
    }
}

@Composable
private fun FriendTabGroupCard(
    group: ConversationEntity,
    onClick: () -> Unit
) {
    val title = group.groupTitle.ifBlank { group.participantName }.ifBlank { "Group Chat" }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        tonalElevation = 1.dp,
        modifier = Modifier
            .width(156.dp)
            .height(104.dp)
            .testTag("friends_group_card_${group.conversationId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(11.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (group.groupAvatar.isNotBlank()) {
                    AsyncImage(
                        model = group.groupAvatar,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .border(1.dp, EmeraldPrimary.copy(alpha = 0.45f), CircleShape)
                    )
                } else {
                    Surface(
                        shape = CircleShape,
                        color = EmeraldContainer,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Groups,
                                contentDescription = title,
                                tint = EmeraldDark,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = EmeraldContainer.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = "${group.memberCount.coerceAtLeast(1)} members",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldDark,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Column {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = group.groupDescription.ifBlank { group.lastMessage }.ifBlank { "Tap to open group chat" },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun FriendConnectionCard(
    conversation: ConversationEntity,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onMessageClick: () -> Unit,
    onGiftClick: (() -> Unit)? = null
) {
    Card(
        onClick = if (isSelectionMode) onToggleSelect else onMessageClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelectionMode && isSelected) {
                EmeraldContainer.copy(alpha = 0.4f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (isSelectionMode && isSelected) 1.5.dp else 1.dp,
            color = when {
                isSelectionMode && isSelected -> EmeraldPrimary
                conversation.isOnline -> EmeraldPrimary.copy(alpha = 0.35f)
                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("friend_connection_card_${conversation.conversationId}")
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
                    size = 50.dp,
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
                        fontSize = 15.5.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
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
                Spacer(modifier = Modifier.height(3.dp))
                val statusString = if (conversation.isOnline) {
                    "Active now"
                } else {
                    com.example.util.TimeUtils.formatLastSeenStatus(false, conversation.lastSeenTimestamp)
                }
                val phonePrefix = if (conversation.participantPhone.isNotBlank()) "${conversation.participantPhone} • " else ""
                Text(
                    text = "$phonePrefix$statusString",
                    fontSize = 12.sp,
                    color = if (conversation.isOnline) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (conversation.isOnline) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (isSelectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggleSelect() },
                    colors = CheckboxDefaults.colors(checkedColor = EmeraldPrimary),
                    modifier = Modifier.testTag("friend_group_select_checkbox_${conversation.conversationId}")
                )
            } else {
                if (onGiftClick != null) {
                    FilledTonalIconButton(
                        onClick = onGiftClick,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = GoldAccent.copy(alpha = 0.22f),
                            contentColor = Color(0xFF92400E)
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("gift_friend_${conversation.conversationId}")
                    ) {
                        Icon(Icons.Default.CardGiftcard, contentDescription = "Send Gift", modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }
                FilledTonalIconButton(
                    onClick = onMessageClick,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = EmeraldContainer,
                        contentColor = EmeraldDark
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("message_friend_${conversation.conversationId}")
                ) {
                    Icon(Icons.Default.ChatBubble, contentDescription = "Message", modifier = Modifier.size(20.dp))
                }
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
