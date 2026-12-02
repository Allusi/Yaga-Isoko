package com.example.ui.screens.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.FriendRequestEntity
import com.example.ui.components.UserAvatar
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent

@Composable
fun FriendRequestsDialog(
    requests: List<FriendRequestEntity>,
    onRespond: (requestId: String, status: String) -> Unit,
    onDismiss: () -> Unit
) {
    val incomingRequests = remember(requests) {
        requests.filter { !it.isOutgoing && it.status == "PENDING" }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = EmeraldPrimary)
            }
        },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, tint = EmeraldPrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Friend Requests", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            if (incomingRequests.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No incoming friend requests right now.", color = Color.Gray, fontSize = 14.sp)
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(incomingRequests, key = { it.requestId }) { req ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatar(
                                    name = req.senderName,
                                    avatarUrl = req.senderAvatar,
                                    size = 40.dp,
                                    testTag = "req_avatar_${req.requestId}"
                                )

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = req.senderName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text(text = req.senderPhone, fontSize = 12.sp, color = Color.Gray)
                                    Text(text = "Status: ${req.status}", fontSize = 11.sp, color = GoldAccent, fontWeight = FontWeight.Bold)
                                }

                                if (req.status == "PENDING") {
                                    Row {
                                        IconButton(
                                            onClick = { onRespond(req.requestId, "ACCEPTED") },
                                            modifier = Modifier.testTag("accept_req_${req.requestId}")
                                        ) {
                                            Icon(Icons.Default.Check, contentDescription = "Accept", tint = EmeraldPrimary)
                                        }

                                        IconButton(
                                            onClick = { onRespond(req.requestId, "REJECTED") },
                                            modifier = Modifier.testTag("reject_req_${req.requestId}")
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Reject", tint = Color.Red)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    )
}

@Composable
fun AddFriendDialog(
    onSendRequest: (phone: String, name: String) -> Unit,
    onDismiss: () -> Unit
) {
    var phone by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(
                onClick = {
                    if (phone.isNotBlank()) {
                        val formattedPhone = if (phone.trim().startsWith("+")) phone.trim() else "+257 ${phone.trim()}"
                        val contactName = name.ifBlank { "Yaga User" }
                        onSendRequest(formattedPhone, contactName)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                modifier = Modifier.testTag("send_friend_request_confirm_button")
            ) {
                Text("Send Request")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
        title = {
            Text("Add Friend on Yaga", fontWeight = FontWeight.Bold)
        },
        text = {
            Column {
                Text("Enter the phone number of the contact you want to connect with.", fontSize = 13.sp, color = Color.Gray)
                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Contact Name (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone Number") },
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_friend_phone_input")
                )
            }
        }
    )
}
