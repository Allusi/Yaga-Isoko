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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.FriendRequestEntity
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateGroupDialog(
    friendRequests: List<FriendRequestEntity>,
    onCreateGroup: (title: String, description: String, selectedFriends: List<FriendRequestEntity>, extraPhones: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var newPhoneInput by remember { mutableStateOf("") }
    val extraPhones = remember { mutableStateListOf<String>() }

    val acceptedFriends = remember(friendRequests) {
        friendRequests.filter { it.status == "ACCEPTED" }
    }
    val selectedFriendsMap = remember { mutableStateMapOf<String, Boolean>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("create_group_dialog"),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = EmeraldContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.GroupAdd, contentDescription = null, tint = EmeraldDark)
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text("New Group Chat", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = EmeraldDark)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Group Name *") },
                    placeholder = { Text("e.g. Isoko Traders Burundi") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmeraldPrimary,
                        focusedLabelColor = EmeraldPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("group_title_input")
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description / Topic (Optional)") },
                    placeholder = { Text("e.g. Daily market prices & inquiries") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmeraldPrimary,
                        focusedLabelColor = EmeraldPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text("Select Friends to Add", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = EmeraldDark)
                Spacer(modifier = Modifier.height(6.dp))

                if (acceptedFriends.isEmpty()) {
                    Text("No connected friends yet. You can add extra phone numbers below.", fontSize = 12.sp, color = Color.Gray)
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 140.dp)
                    ) {
                        items(acceptedFriends, key = { it.requestId }) { friend ->
                            val isSelected = selectedFriendsMap[friend.requestId] == true
                            val friendName = if (friend.isOutgoing) {
                                friend.senderAvatar.ifBlank { "Friend (${friend.recipientPhone.takeLast(4)})" }
                            } else {
                                friend.senderName.ifBlank { "Friend (${friend.senderPhone.takeLast(4)})" }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedFriendsMap[friend.requestId] = !isSelected }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { selectedFriendsMap[friend.requestId] = it },
                                    colors = CheckboxDefaults.colors(checkedColor = EmeraldPrimary)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(friendName, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text("Add Other Phone Numbers", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = EmeraldDark)
                Spacer(modifier = Modifier.height(6.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newPhoneInput,
                        onValueChange = { newPhoneInput = it },
                        placeholder = { Text("+250 788 000 111") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = EmeraldPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("group_phone_add_input")
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            if (newPhoneInput.isNotBlank()) {
                                val formatted = if (newPhoneInput.trim().startsWith("+")) newPhoneInput.trim() else "+250 ${newPhoneInput.trim()}"
                                if (!extraPhones.contains(formatted)) {
                                    extraPhones.add(formatted)
                                }
                                newPhoneInput = ""
                            }
                        },
                        modifier = Modifier.testTag("add_group_phone_button")
                    ) {
                        Icon(Icons.Default.AddCircle, contentDescription = "Add Phone", tint = EmeraldPrimary, modifier = Modifier.size(32.dp))
                    }
                }

                if (extraPhones.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        extraPhones.forEach { p ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth().background(EmeraldContainer, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(p, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Remove",
                                    tint = Color.Red,
                                    modifier = Modifier.size(18.dp).clickable { extraPhones.remove(p) }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        val selectedList = acceptedFriends.filter { selectedFriendsMap[it.requestId] == true }
                        onCreateGroup(title.trim(), description.trim(), selectedList, extraPhones.toList())
                    }
                },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                modifier = Modifier.testTag("confirm_create_group_button")
            ) {
                Text("Create Group", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
