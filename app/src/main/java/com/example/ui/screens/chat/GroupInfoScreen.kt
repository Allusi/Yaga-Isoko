package com.example.ui.screens.chat

import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import com.example.ui.theme.OnlineGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupInfoScreen(
    conversation: ConversationEntity?,
    currentUser: UserEntity?,
    messages: List<MessageEntity>,
    onUpdateGroupMembers: (conversationId: String, memberIds: String, adminIds: String, count: Int) -> Unit,
    onUpdateGroupDetails: (conversationId: String, title: String, description: String) -> Unit,
    onStartCall: (name: String, phone: String, isVideo: Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (conversation == null) return

    val myPhone = currentUser?.phone ?: "+250 788 000 000"
    
    var title by remember { mutableStateOf(conversation.groupTitle.ifBlank { conversation.participantName }) }
    var description by remember { mutableStateOf(conversation.groupDescription) }
    
    val memberList = remember(conversation.memberIds) {
        conversation.memberIds.split(",").map { it.trim() }.filter { it.isNotBlank() }.toMutableStateList()
    }
    
    val adminList = remember(conversation.adminIds) {
        conversation.adminIds.split(",").map { it.trim() }.filter { it.isNotBlank() }.toMutableStateList()
    }

    val isAdmin = remember(adminList, myPhone) {
        adminList.contains(myPhone) || conversation.adminIds.isBlank() // default fallback
    }

    var showAddMemberDialog by remember { mutableStateOf(false) }
    var showEditDetailsDialog by remember { mutableStateOf(false) }
    var selectedMemberForAction by remember { mutableStateOf<String?>(null) }
    var toastMessage by remember { mutableStateOf<String?>(null) }

    val mediaMessages = remember(messages) {
        messages.filter { it.mediaUrl.isNotBlank() || it.mediaType == "IMAGE" }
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
        onUpdateGroupMembers(conversation.conversationId, membersStr, adminsStr, memberList.size)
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
        containerColor = Color(0xFFF8FAFC),
        modifier = modifier.fillMaxSize().testTag("group_info_screen")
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
                    Surface(color = Color.White, tonalElevation = 1.dp) {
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
                                Icon(Icons.Default.Groups, contentDescription = null, tint = EmeraldDark, modifier = Modifier.size(56.dp))
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Text(
                                text = title,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A),
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = "Group • ${memberList.size} members",
                                fontSize = 13.sp,
                                color = Color.Gray,
                                fontWeight = FontWeight.Medium
                            )

                            if (description.isNotBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    color = Color(0xFFF1F5F9),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                                ) {
                                    Text(
                                        text = description,
                                        fontSize = 13.sp,
                                        color = Color(0xFF334155),
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // MEMBERS MANAGEMENT HEADER
                item {
                    Surface(color = Color.White, tonalElevation = 1.dp) {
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
                                    color = Color.Gray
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
                    val displayName = if (isMe) "You" else memberPhone

                    Surface(color = Color.White) {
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
                                        text = if (isMe) "Y" else displayName.takeLast(2),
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
                                        color = Color(0xFF0F172A)
                                    )
                                    if (isMe) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = Color(0xFFE2E8F0)
                                        ) {
                                            Text(
                                                text = "You",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.DarkGray,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = if (isMemberAdmin) "Group Admin" else "Member",
                                    fontSize = 12.sp,
                                    color = if (isMemberAdmin) EmeraldDark else Color.Gray,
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
                                tint = Color.Gray,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(start = 74.dp), color = Color(0xFFF1F5F9))
                }

                // DANGER ZONE / EXIT GROUP
                item {
                    Surface(color = Color.White, tonalElevation = 1.dp) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (memberList.contains(myPhone)) {
                                            memberList.remove(myPhone)
                                            adminList.remove(myPhone)
                                            syncMembersToDb()
                                            toastMessage = "You left the group."
                                            onBack()
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.ExitToApp, contentDescription = null, tint = Color.Red, modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.width(16.dp))
                                Text("Exit Group", color = Color.Red, fontWeight = FontWeight.Bold, fontSize = 15.sp)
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
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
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
                            colors = ButtonDefaults.buttonColors(containerColor = Color.Red),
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
                        placeholder = { Text("+250 788 123 456") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = EmeraldPrimary),
                        modifier = Modifier.fillMaxWidth().testTag("add_member_phone_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPhone.isNotBlank()) {
                            val formatted = if (newPhone.trim().startsWith("+")) newPhone.trim() else "+250 ${newPhone.trim()}"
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
                        modifier = Modifier.fillMaxWidth().testTag("edit_group_title_input")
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
