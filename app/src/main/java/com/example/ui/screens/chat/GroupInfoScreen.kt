package com.example.ui.screens.chat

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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.MessageEntity
import com.example.data.local.entity.UserEntity
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupInfoScreen(
    conversation: ConversationEntity?,
    currentUser: UserEntity?,
    messages: List<MessageEntity>,
    onUpdateGroupMembers: (conversationId: String, memberIds: String, adminIds: String, count: Int) -> Unit,
    onUpdateGroupDetails: (conversationId: String, title: String, description: String) -> Unit,
    onStartCall: (name: String, phone: String, isVideo: Boolean) -> Unit,
    onStartGroupCall: (conversationId: String, groupTitle: String, memberPhones: List<String>, isVideo: Boolean) -> Unit = { _, _, _, _ -> },
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onMediaClick: (mediaUrl: String, mediaType: String) -> Unit = { _, _ -> },
    onSearchChat: () -> Unit = {}
) {
    BackHandler { onBack() }

    if (conversation == null) return

    val myPhone = currentUser?.phone?.ifBlank { "+257 79 000 000" } ?: "+257 79 000 000"

    var title by remember(conversation.groupTitle, conversation.participantName) {
        mutableStateOf(conversation.groupTitle.ifBlank { conversation.participantName })
    }
    var description by remember(conversation.groupDescription) {
        mutableStateOf(conversation.groupDescription)
    }

    val memberList = remember(conversation.memberIds) {
        conversation.memberIds.split(",").map { it.trim() }.filter { it.isNotBlank() }.distinct().toMutableStateList()
    }

    val adminList = remember(conversation.adminIds) {
        conversation.adminIds.split(",").map { it.trim() }.filter { it.isNotBlank() }.distinct().toMutableStateList()
    }

    val isAdmin = remember(adminList, myPhone, conversation.adminIds) {
        adminList.contains(myPhone) || conversation.adminIds.isBlank()
    }

    var showAddMemberDialog by remember { mutableStateOf(false) }
    var showEditDetailsDialog by remember { mutableStateOf(false) }
    var selectedMemberForAction by remember { mutableStateOf<String?>(null) }
    var toastMessage by remember { mutableStateOf<String?>(null) }

    val mediaMessages = remember(messages) {
        messages.filter { it.mediaUrl.isNotBlank() && (it.mediaType == "IMAGE" || it.mediaType == "VIDEO") }
    }

    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            kotlinx.coroutines.delay(2000)
            toastMessage = null
        }
    }

    fun syncMembersToDb() {
        val membersStr = memberList.joinToString(",")
        val adminsStr = adminList.joinToString(",")
        onUpdateGroupMembers(conversation.conversationId, membersStr, adminsStr, memberList.size.coerceAtLeast(1))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Group Info", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("group_info_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                actions = {
                    if (isAdmin) {
                        IconButton(onClick = { showEditDetailsDialog = true }, modifier = Modifier.testTag("edit_group_details_button")) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit Group", tint = Color.White)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = EmeraldPrimary)
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier
            .fillMaxSize()
            .testTag("group_info_screen")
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
                // GROUP HEADER HERO
                item {
                    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp, horizontal = 16.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(110.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldContainer)
                                    .border(2.dp, EmeraldPrimary, CircleShape)
                            ) {
                                if (conversation.groupAvatar.isNotBlank()) {
                                    Image(
                                        painter = rememberAsyncImagePainter(conversation.groupAvatar),
                                        contentDescription = title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                    )
                                } else {
                                    Icon(Icons.Default.Groups, contentDescription = null, tint = EmeraldDark, modifier = Modifier.size(56.dp))
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Text(
                                text = title,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = "Group • ${memberList.size.coerceAtLeast(conversation.memberCount)} members",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )

                            if (description.isNotBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp)
                                ) {
                                    Text(
                                        text = description,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(18.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                GroupActionChip(
                                    icon = Icons.Default.Phone,
                                    label = "Audio",
                                    onClick = { onStartGroupCall(conversation.conversationId, title, memberList.toList(), false) },
                                    testTag = "group_info_audio_call_button"
                                )
                                GroupActionChip(
                                    icon = Icons.Default.Videocam,
                                    label = "Video",
                                    onClick = { onStartGroupCall(conversation.conversationId, title, memberList.toList(), true) },
                                    testTag = "group_info_video_call_button"
                                )
                                GroupActionChip(
                                    icon = Icons.Default.Search,
                                    label = "Search",
                                    onClick = onSearchChat,
                                    testTag = "group_info_search_button"
                                )
                            }
                        }
                    }
                }

                // SHARED GROUP MEDIA
                item {
                    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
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
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${mediaMessages.size}",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldPrimary
                                )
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
                                                .clickable { onMediaClick(msg.mediaUrl, msg.mediaType) }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Image(
                                                    painter = rememberAsyncImagePainter(msg.mediaUrl),
                                                    contentDescription = msg.text.ifBlank { "Group media" },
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
                                            }
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = "No shared group media yet",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // MEMBERS MANAGEMENT HEADER
                item {
                    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${memberList.size} members",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                if (isAdmin) {
                                    TextButton(
                                        onClick = { showAddMemberDialog = true },
                                        modifier = Modifier.testTag("add_member_button")
                                    ) {
                                        Icon(Icons.Default.PersonAdd, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Add Member", color = EmeraldPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                // MEMBER ITEMS LIST
                items(memberList) { memberPhone ->
                    val isMe = memberPhone == myPhone
                    val isMemberAdmin = adminList.contains(memberPhone)
                    val displayName = if (isMe) "You ($memberPhone)" else memberPhone

                    Surface(color = MaterialTheme.colorScheme.surface) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedMemberForAction = memberPhone }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isMemberAdmin) GoldAccent.copy(alpha = 0.2f) else EmeraldContainer,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = if (isMe) "Y" else memberPhone.filter { it.isDigit() || it.isLetter() }.takeLast(2).ifBlank { "M" },
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldDark,
                                        fontSize = 14.sp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = displayName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = if (isMemberAdmin) "Group Admin" else "Member",
                                    fontSize = 12.sp,
                                    color = if (isMemberAdmin) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (isMemberAdmin) FontWeight.Bold else FontWeight.Normal
                                )
                            }

                            if (isMemberAdmin) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = EmeraldContainer,
                                    modifier = Modifier.padding(end = 4.dp)
                                ) {
                                    Text(
                                        text = "Admin",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldDark,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = "Member options",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 74.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }

                // DANGER ZONE / EXIT GROUP
                item {
                    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (memberList.contains(myPhone)) {
                                            memberList.remove(myPhone)
                                            adminList.remove(myPhone)
                                            syncMembersToDb()
                                        }
                                        toastMessage = "You left the group."
                                        onBack()
                                    }
                                    .padding(horizontal = 16.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.ExitToApp, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.width(16.dp))
                                Text("Exit Group", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                        }
                    }
                }
            }

            // Toast feedback
            AnimatedVisibility(
                visible = toastMessage != null,
                enter = fadeIn() + slideInVertically(),
                exit = fadeOut() + slideOutVertically(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
            ) {
                toastMessage?.let { msg ->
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

    // MEMBER ACTION DIALOG / MODAL
    selectedMemberForAction?.let { targetMember ->
        val isTargetMe = targetMember == myPhone
        val isTargetAdmin = adminList.contains(targetMember)

        AlertDialog(
            onDismissRequest = { selectedMemberForAction = null },
            title = { Text(if (isTargetMe) "Your Profile" else targetMember) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!isTargetMe) {
                        Button(
                            onClick = {
                                onStartCall(targetMember, targetMember, false)
                                selectedMemberForAction = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Audio Call")
                        }
                    }

                    if (isAdmin && !isTargetMe) {
                        OutlinedButton(
                            onClick = {
                                if (isTargetAdmin) {
                                    adminList.remove(targetMember)
                                    toastMessage = "Removed admin status from $targetMember"
                                } else {
                                    adminList.add(targetMember)
                                    toastMessage = "Made $targetMember group admin"
                                }
                                syncMembersToDb()
                                selectedMemberForAction = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isTargetAdmin) "Dismiss as Admin" else "Make Group Admin")
                        }

                        Button(
                            onClick = {
                                memberList.remove(targetMember)
                                adminList.remove(targetMember)
                                syncMembersToDb()
                                toastMessage = "Removed $targetMember from group"
                                selectedMemberForAction = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.PersonRemove, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Remove from Group")
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { selectedMemberForAction = null }) {
                    Text("Close")
                }
            }
        )
    }

    // ADD MEMBER DIALOG
    if (showAddMemberDialog) {
        var newPhone by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddMemberDialog = false },
            title = { Text("Add Group Member") },
            text = {
                Column {
                    OutlinedTextField(
                        value = newPhone,
                        onValueChange = { newPhone = it },
                        label = { Text("Phone Number") },
                        placeholder = { Text("+257 79 123 456") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = EmeraldPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_member_phone_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPhone.isNotBlank()) {
                            val trimmed = newPhone.trim()
                            val formatted = if (trimmed.startsWith("+")) trimmed else "+257 $trimmed"
                            if (!memberList.contains(formatted)) {
                                memberList.add(formatted)
                                syncMembersToDb()
                                toastMessage = "Added $formatted to group"
                            }
                            showAddMemberDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    modifier = Modifier.testTag("confirm_add_member_button")
                ) {
                    Text("Add Member")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddMemberDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // EDIT GROUP DETAILS DIALOG
    if (showEditDetailsDialog) {
        var newTitle by remember { mutableStateOf(title) }
        var newDesc by remember { mutableStateOf(description) }

        AlertDialog(
            onDismissRequest = { showEditDetailsDialog = false },
            title = { Text("Edit Group Details") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        label = { Text("Group Title") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = EmeraldPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_group_title_input")
                    )
                    OutlinedTextField(
                        value = newDesc,
                        onValueChange = { newDesc = it },
                        label = { Text("Group Description") },
                        singleLine = false,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = EmeraldPrimary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newTitle.isNotBlank()) {
                            title = newTitle.trim()
                            description = newDesc.trim()
                            onUpdateGroupDetails(conversation.conversationId, title, description)
                            toastMessage = "Group updated"
                            showEditDetailsDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    modifier = Modifier.testTag("save_group_details_button")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDetailsDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun GroupActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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
