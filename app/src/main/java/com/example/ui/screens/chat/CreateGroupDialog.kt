package com.example.ui.screens.chat

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.FriendRequestEntity
import com.example.ui.components.UserAvatar
import com.example.ui.theme.*

private data class GroupMemberCandidate(
    val key: String,
    val displayName: String,
    val phone: String,
    val avatarUrl: String,
    val isOnline: Boolean,
    val friendRequest: FriendRequestEntity?
)

private val GroupTopicPresets = listOf(
    "Friends & Hangout",
    "Family Circle",
    "Isoko Market & Trade",
    "Neighborhood Watch",
    "Project & Work"
)

private fun normalizeGroupPhoneKey(rawPhone: String): String {
    val trimmed = rawPhone.trim()
    val digits = trimmed.filter { it.isDigit() }
    return if (digits.length >= 8) digits.takeLast(8) else trimmed.lowercase()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateGroupDialog(
    friendRequests: List<FriendRequestEntity>,
    conversations: List<ConversationEntity> = emptyList(),
    initialSelectedPhones: List<String> = emptyList(),
    currentUserPhone: String = "",
    onCreateGroup: (
        title: String,
        description: String,
        selectedFriends: List<FriendRequestEntity>,
        extraPhones: List<String>,
        selectedMemberPhones: List<String>,
        avatarUri: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var memberSearchQuery by remember { mutableStateOf("") }
    var onlyOnlineFilter by remember { mutableStateOf(false) }
    var newPhoneInput by remember { mutableStateOf("") }
    var phoneValidationError by remember { mutableStateOf<String?>(null) }
    var selectedAvatarUri by remember { mutableStateOf<Uri?>(null) }
    var isCreating by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedAvatarUri = uri
        }
    }

    val candidates = remember(conversations, friendRequests, currentUserPhone) {
        val myKey = normalizeGroupPhoneKey(currentUserPhone)
        val map = LinkedHashMap<String, GroupMemberCandidate>()

        // 1. Pull real friend conversations first (preserves real names, avatars, online presence)
        conversations
            .filter {
                !it.isGroup &&
                    !it.conversationId.startsWith("shop_inquiry_") &&
                    !it.conversationId.startsWith("conv_order_") &&
                    it.participantPhone.isNotBlank()
            }
            .sortedWith(
                compareByDescending<ConversationEntity> { it.isOnline }
                    .thenBy { it.participantName.lowercase() }
            )
            .forEach { conv ->
                val key = normalizeGroupPhoneKey(conv.participantPhone)
                if (key.isNotBlank() && key != myKey) {
                    map[key] = GroupMemberCandidate(
                        key = key,
                        displayName = conv.participantName.ifBlank { "Friend (${conv.participantPhone.takeLast(4)})" },
                        phone = conv.participantPhone.trim(),
                        avatarUrl = conv.participantAvatar,
                        isOnline = conv.isOnline,
                        friendRequest = null
                    )
                }
            }

        // 2. Merge ACCEPTED friend requests so no accepted friend is missed
        friendRequests
            .filter { it.status == "ACCEPTED" }
            .forEach { req ->
                val phone = (if (req.isOutgoing) req.recipientPhone else req.senderPhone).trim()
                val key = normalizeGroupPhoneKey(phone)
                if (key.isNotBlank() && key != myKey) {
                    val reqName = if (req.isOutgoing) {
                        req.senderAvatar.ifBlank { "Friend (${phone.takeLast(4)})" }
                    } else {
                        req.senderName.ifBlank { "Friend (${phone.takeLast(4)})" }
                    }
                    val reqAvatar = if (req.isOutgoing) "" else req.senderAvatar
                    val existing = map[key]
                    if (existing != null) {
                        map[key] = existing.copy(
                            displayName = existing.displayName.ifBlank { reqName },
                            avatarUrl = existing.avatarUrl.ifBlank { reqAvatar },
                            friendRequest = existing.friendRequest ?: req
                        )
                    } else {
                        map[key] = GroupMemberCandidate(
                            key = key,
                            displayName = reqName,
                            phone = phone,
                            avatarUrl = reqAvatar,
                            isOnline = false,
                            friendRequest = req
                        )
                    }
                }
            }

        map.values.toList()
    }

    val selectedKeysMap = remember { mutableStateMapOf<String, Boolean>() }
    val extraPhones = remember { mutableStateListOf<String>() }

    LaunchedEffect(initialSelectedPhones, candidates) {
        if (initialSelectedPhones.isNotEmpty()) {
            val candidateKeys = candidates.map { it.key }.toSet()
            initialSelectedPhones.forEach { rawPhone ->
                val trimmed = rawPhone.trim()
                if (trimmed.isNotBlank()) {
                    val key = normalizeGroupPhoneKey(trimmed)
                    if (key in candidateKeys) {
                        selectedKeysMap[key] = true
                    } else if (extraPhones.none { normalizeGroupPhoneKey(it) == key }) {
                        extraPhones.add(trimmed)
                    }
                }
            }
        }
    }

    val selectedCandidates = candidates.filter { selectedKeysMap[it.key] == true }
    val filteredCandidates = remember(candidates, memberSearchQuery, onlyOnlineFilter) {
        candidates.filter { candidate ->
            val matchesOnline = !onlyOnlineFilter || candidate.isOnline
            val matchesSearch = memberSearchQuery.isBlank() ||
                candidate.displayName.contains(memberSearchQuery, ignoreCase = true) ||
                candidate.phone.contains(memberSearchQuery, ignoreCase = true)
            matchesOnline && matchesSearch
        }
    }

    val totalSelectedMembers = selectedCandidates.size + extraPhones.size
    val totalMembersIncludingSelf = 1 + totalSelectedMembers

    val addCustomPhone: () -> Unit = {
        val raw = newPhoneInput.trim()
        val digits = raw.filter { it.isDigit() }
        if (digits.length < 6) {
            phoneValidationError = "Enter at least 6 digits for a valid phone number"
        } else {
            val formatted = if (raw.startsWith("+")) raw else "+257 $raw"
            val key = normalizeGroupPhoneKey(formatted)
            val matchedCandidate = candidates.find { it.key == key }
            if (matchedCandidate != null) {
                selectedKeysMap[matchedCandidate.key] = true
                newPhoneInput = ""
                phoneValidationError = null
            } else if (extraPhones.any { normalizeGroupPhoneKey(it) == key }) {
                phoneValidationError = "This number is already added"
            } else {
                extraPhones.add(formatted)
                newPhoneInput = ""
                phoneValidationError = null
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isCreating) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 24.dp, bottomEnd = 24.dp),
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .statusBarsPadding()
                    .imePadding()
                    .testTag("create_group_dialog")
            ) {
                Scaffold(
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    containerColor = MaterialTheme.colorScheme.background,
                    topBar = {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(BrandForestDeep, BrandEmeraldRich, EmeraldPrimary)
                                    )
                                )
                                .padding(horizontal = 12.dp, vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { if (!isCreating) onDismiss() },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("create_group_close_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Close",
                                        tint = Color.White
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "New Group Chat",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 19.sp,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "$totalMembersIncludingSelf member${if (totalMembersIncludingSelf == 1) "" else "s"} (including you)",
                                        fontSize = 12.sp,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.White.copy(alpha = 0.18f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Groups,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "$totalMembersIncludingSelf",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.5.sp
                                        )
                                    }
                                }
                            }
                        }
                    },
                    bottomBar = {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 4.dp,
                            shadowElevation = 8.dp,
                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (totalSelectedMembers == 0) {
                                            "Pick friends or add phone numbers above"
                                        } else {
                                            "You + $totalSelectedMembers invited member${if (totalSelectedMembers == 1) "" else "s"}"
                                        },
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (title.isNotBlank()) {
                                        Text(
                                            text = "Ready to create",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = EmeraldPrimary
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { if (!isCreating) onDismiss() },
                                        enabled = !isCreating,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.heightIn(min = 50.dp)
                                    ) {
                                        Text("Cancel", fontWeight = FontWeight.SemiBold)
                                    }
                                    Button(
                                        onClick = {
                                            if (title.isNotBlank() && !isCreating) {
                                                isCreating = true
                                                val selectedFriendRequests = selectedCandidates.mapNotNull { it.friendRequest }
                                                val selectedPhones = selectedCandidates.map { it.phone }
                                                onCreateGroup(
                                                    title.trim(),
                                                    description.trim(),
                                                    selectedFriendRequests,
                                                    extraPhones.toList(),
                                                    selectedPhones,
                                                    selectedAvatarUri?.toString().orEmpty()
                                                )
                                            }
                                        },
                                        enabled = title.isNotBlank() && !isCreating,
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 50.dp)
                                            .testTag("confirm_create_group_button")
                                    ) {
                                        if (isCreating) {
                                            CircularProgressIndicator(
                                                color = Color.White,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Creating...", fontWeight = FontWeight.Bold)
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.GroupAdd,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = if (totalSelectedMembers > 0) {
                                                    "Create Group ($totalMembersIncludingSelf)"
                                                } else {
                                                    "Create Group"
                                                },
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // 1. GROUP IDENTITY CARD (AVATAR + NAME + DESCRIPTION + TOPIC PRESETS)
                        item {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                                tonalElevation = 1.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        // Group Photo Picker Circle
                                        Box(contentAlignment = Alignment.BottomEnd) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(76.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        Brush.linearGradient(
                                                            listOf(EmeraldContainer, EmeraldPrimary.copy(alpha = 0.25f))
                                                        )
                                                    )
                                                    .border(2.dp, EmeraldPrimary.copy(alpha = 0.5f), CircleShape)
                                                    .clickable {
                                                        photoPickerLauncher.launch(
                                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                        )
                                                    }
                                                    .testTag("create_group_avatar_picker")
                                            ) {
                                                if (selectedAvatarUri != null) {
                                                    AsyncImage(
                                                        model = selectedAvatarUri,
                                                        contentDescription = "Group photo",
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .clip(CircleShape)
                                                    )
                                                } else {
                                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                        Icon(
                                                            imageVector = Icons.Default.AddAPhoto,
                                                            contentDescription = "Choose group photo",
                                                            tint = EmeraldDark,
                                                            modifier = Modifier.size(24.dp)
                                                        )
                                                        Text(
                                                            text = "Photo",
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = EmeraldDark
                                                        )
                                                    }
                                                }
                                            }
                                            if (selectedAvatarUri != null) {
                                                Surface(
                                                    onClick = { selectedAvatarUri = null },
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.errorContainer,
                                                    modifier = Modifier.size(24.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = Icons.Default.Close,
                                                            contentDescription = "Remove group photo",
                                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        Column(modifier = Modifier.weight(1f)) {
                                            OutlinedTextField(
                                                value = title,
                                                onValueChange = { if (it.length <= 50) title = it },
                                                label = { Text("Group Name *") },
                                                placeholder = { Text("e.g. Isoko Traders Burundi") },
                                                singleLine = true,
                                                trailingIcon = {
                                                    if (title.isNotEmpty()) {
                                                        IconButton(onClick = { title = "" }) {
                                                            Icon(Icons.Default.Clear, contentDescription = "Clear name", modifier = Modifier.size(18.dp))
                                                        }
                                                    }
                                                },
                                                supportingText = {
                                                    Text(
                                                        text = "${title.length}/50",
                                                        fontSize = 10.5.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                },
                                                shape = RoundedCornerShape(14.dp),
                                                colors = OutlinedTextFieldDefaults.colors(
                                                    focusedBorderColor = EmeraldPrimary,
                                                    focusedLabelColor = EmeraldPrimary
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("group_title_input")
                                            )
                                        }
                                    }

                                    OutlinedTextField(
                                        value = description,
                                        onValueChange = { if (it.length <= 160) description = it },
                                        label = { Text("Description / Topic (Optional)") },
                                        placeholder = { Text("What is this group about?") },
                                        maxLines = 2,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = EmeraldPrimary,
                                            focusedLabelColor = EmeraldPrimary
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("create_group_description_input")
                                    )

                                    // Quick Topic Presets
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "Quick Topic",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            items(GroupTopicPresets) { preset ->
                                                val isActive = description.equals(preset, ignoreCase = true)
                                                FilterChip(
                                                    selected = isActive,
                                                    onClick = {
                                                        description = if (isActive) "" else preset
                                                    },
                                                    label = {
                                                        Text(
                                                            text = preset,
                                                            fontSize = 11.5.sp,
                                                            fontWeight = FontWeight.Medium
                                                        )
                                                    },
                                                    colors = FilterChipDefaults.filterChipColors(
                                                        selectedContainerColor = EmeraldContainer,
                                                        selectedLabelColor = EmeraldDark
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 2. SELECTED MEMBERS PREVIEW STRIP
                        item {
                            AnimatedVisibility(
                                visible = totalSelectedMembers > 0,
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically()
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = EmeraldContainer.copy(alpha = 0.45f),
                                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.25f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Selected Members ($totalSelectedMembers)",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = EmeraldDark
                                            )
                                            TextButton(
                                                onClick = {
                                                    selectedKeysMap.clear()
                                                    extraPhones.clear()
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                modifier = Modifier.heightIn(min = 36.dp)
                                            ) {
                                                Text("Clear all", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
                                            }
                                        }
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(selectedCandidates, key = { "chip_${it.key}" }) { candidate ->
                                                InputChip(
                                                    selected = true,
                                                    onClick = { selectedKeysMap.remove(candidate.key) },
                                                    avatar = {
                                                        UserAvatar(
                                                            name = candidate.displayName,
                                                            avatarUrl = candidate.avatarUrl,
                                                            size = 24.dp
                                                        )
                                                    },
                                                    label = {
                                                        Text(
                                                            text = candidate.displayName.split(" ").firstOrNull().orEmpty().ifBlank { candidate.displayName },
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    },
                                                    trailingIcon = {
                                                        Icon(
                                                            imageVector = Icons.Default.Close,
                                                            contentDescription = "Remove ${candidate.displayName}",
                                                            modifier = Modifier.size(15.dp)
                                                        )
                                                    },
                                                    colors = InputChipDefaults.inputChipColors(
                                                        selectedContainerColor = MaterialTheme.colorScheme.surface,
                                                        selectedLabelColor = MaterialTheme.colorScheme.onSurface
                                                    )
                                                )
                                            }
                                            items(extraPhones.toList(), key = { "phone_chip_$it" }) { phone ->
                                                InputChip(
                                                    selected = true,
                                                    onClick = { extraPhones.remove(phone) },
                                                    avatar = {
                                                        Icon(
                                                            imageVector = Icons.Default.Phone,
                                                            contentDescription = null,
                                                            tint = EmeraldPrimary,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    },
                                                    label = {
                                                        Text(
                                                            text = phone,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    },
                                                    trailingIcon = {
                                                        Icon(
                                                            imageVector = Icons.Default.Close,
                                                            contentDescription = "Remove $phone",
                                                            modifier = Modifier.size(15.dp)
                                                        )
                                                    },
                                                    colors = InputChipDefaults.inputChipColors(
                                                        selectedContainerColor = MaterialTheme.colorScheme.surface,
                                                        selectedLabelColor = MaterialTheme.colorScheme.onSurface
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 3. ADD BY PHONE SECTION
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Add Other Phone Numbers",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = newPhoneInput,
                                            onValueChange = {
                                                newPhoneInput = it
                                                if (phoneValidationError != null) phoneValidationError = null
                                            },
                                            placeholder = { Text("+257 79 000 111") },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Default.Phone,
                                                    contentDescription = null,
                                                    tint = EmeraldPrimary
                                                )
                                            },
                                            isError = phoneValidationError != null,
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Phone,
                                                imeAction = ImeAction.Done
                                            ),
                                            keyboardActions = KeyboardActions(onDone = { addCustomPhone() }),
                                            shape = RoundedCornerShape(14.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = EmeraldPrimary
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("group_phone_add_input")
                                        )
                                        FilledTonalIconButton(
                                            onClick = addCustomPhone,
                                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                                containerColor = EmeraldContainer,
                                                contentColor = EmeraldDark
                                            ),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("add_group_phone_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AddCircle,
                                                contentDescription = "Add Phone",
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                    }
                                    phoneValidationError?.let { err ->
                                        Text(
                                            text = err,
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }

                        // 4. PICK FRIENDS HEADER & FILTER
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Add Friends (${candidates.size})",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    if (candidates.isNotEmpty()) {
                                        val allSelected = candidates.isNotEmpty() && candidates.all { selectedKeysMap[it.key] == true }
                                        TextButton(
                                            onClick = {
                                                if (allSelected) {
                                                    selectedKeysMap.clear()
                                                } else {
                                                    candidates.forEach { selectedKeysMap[it.key] = true }
                                                }
                                            },
                                            modifier = Modifier
                                                .heightIn(min = 40.dp)
                                                .testTag("create_group_select_all_button")
                                        ) {
                                            Text(
                                                text = if (allSelected) "Deselect All" else "Select All",
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = EmeraldPrimary
                                            )
                                        }
                                    }
                                }

                                if (candidates.isNotEmpty()) {
                                    OutlinedTextField(
                                        value = memberSearchQuery,
                                        onValueChange = { memberSearchQuery = it },
                                        placeholder = { Text("Search friends by name or phone...", fontSize = 13.sp) },
                                        leadingIcon = {
                                            Icon(Icons.Default.Search, contentDescription = null, tint = EmeraldPrimary)
                                        },
                                        trailingIcon = {
                                            if (memberSearchQuery.isNotEmpty()) {
                                                IconButton(onClick = { memberSearchQuery = "" }) {
                                                    Icon(Icons.Default.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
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
                                            .testTag("create_group_member_search_input")
                                    )

                                    val onlineCount = candidates.count { it.isOnline }
                                    if (onlineCount > 0) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            FilterChip(
                                                selected = !onlyOnlineFilter,
                                                onClick = { onlyOnlineFilter = false },
                                                label = { Text("All (${candidates.size})", fontSize = 12.sp) }
                                            )
                                            FilterChip(
                                                selected = onlyOnlineFilter,
                                                onClick = { onlyOnlineFilter = true },
                                                leadingIcon = {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(8.dp)
                                                            .clip(CircleShape)
                                                            .background(OnlineGreen)
                                                    )
                                                },
                                                label = { Text("Online ($onlineCount)", fontSize = 12.sp) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (candidates.isEmpty()) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.GroupAdd,
                                            contentDescription = null,
                                            tint = EmeraldPrimary,
                                            modifier = Modifier.size(36.dp)
                                        )
                                        Text(
                                            text = "No connected friends yet",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.5.sp
                                        )
                                        Text(
                                            text = "You can still create a group by entering phone numbers above or invite friends later.",
                                            fontSize = 12.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else if (filteredCandidates.isEmpty()) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "No friends match \"$memberSearchQuery\".",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(20.dp)
                                    )
                                }
                            }
                        } else {
                            items(filteredCandidates, key = { it.key }) { candidate ->
                                val isSelected = selectedKeysMap[candidate.key] == true
                                Surface(
                                    onClick = { selectedKeysMap[candidate.key] = !isSelected },
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (isSelected) EmeraldContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        width = if (isSelected) 1.4.dp else 1.dp,
                                        color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("group_candidate_row_${candidate.key}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(contentAlignment = Alignment.BottomEnd) {
                                            UserAvatar(
                                                name = candidate.displayName,
                                                avatarUrl = candidate.avatarUrl,
                                                size = 44.dp
                                            )
                                            if (candidate.isOnline) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(12.dp)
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
                                            Text(
                                                text = candidate.displayName,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.5.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (candidate.isOnline) "${candidate.phone} • Online" else candidate.phone,
                                                fontSize = 12.sp,
                                                color = if (candidate.isOnline) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Checkbox(
                                            checked = isSelected,
                                            onCheckedChange = { selectedKeysMap[candidate.key] = it },
                                            colors = CheckboxDefaults.colors(checkedColor = EmeraldPrimary)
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
