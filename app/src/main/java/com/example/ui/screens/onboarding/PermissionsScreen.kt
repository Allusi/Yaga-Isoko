package com.example.ui.screens.onboarding

import android.Manifest
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState

data class PermissionItem(
    val title: String,
    val description: String,
    val icon: ImageVector,
    var isGranted: Boolean
)

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun PermissionsScreen(
    onNext: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val postNotificationsPermissionState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        rememberPermissionState(Manifest.permission.POST_NOTIFICATIONS)
    } else {
        null
    }

    var contactsGranted by remember { mutableStateOf(true) }
    var notificationsGranted by remember { mutableStateOf(true) }
    var storageGranted by remember { mutableStateOf(true) }

    LaunchedEffect(postNotificationsPermissionState?.status?.isGranted) {
        postNotificationsPermissionState?.status?.isGranted?.let { granted ->
            notificationsGranted = granted
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(EmeraldDark)
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                TextButton(onClick = onBack, modifier = Modifier.padding(bottom = 8.dp)) {
                    Text("← Back", color = EmeraldLight)
                }

                Text(
                    text = "App Permissions",
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "To give you a seamless WhatsApp-style messaging & marketplace experience, Yaga Isoko requires the following permissions.",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 14.sp
                )
            }

            // Rationale Cards
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // Contacts Permission Card
                PermissionCard(
                    title = "Phone Contacts Access",
                    description = "Find friends, discover sellers in your address book, and auto-sync phone contacts on Yaga.",
                    icon = Icons.Default.Contacts,
                    isGranted = contactsGranted,
                    onToggle = { contactsGranted = !contactsGranted }
                )

                // Notifications Permission Card
                PermissionCard(
                    title = "Push Notifications",
                    description = "Receive instant alerts for incoming chats, friend requests, and order inquiries.",
                    icon = Icons.Default.Notifications,
                    isGranted = notificationsGranted,
                    onToggle = {
                        if (postNotificationsPermissionState != null && !postNotificationsPermissionState.status.isGranted) {
                            postNotificationsPermissionState.launchPermissionRequest()
                        } else {
                            notificationsGranted = !notificationsGranted
                        }
                    }
                )

                // Storage Permission Card
                PermissionCard(
                    title = "Photos & Media Storage",
                    description = "Share product photos on Isoko marketplace and upload images for 24h stories.",
                    icon = Icons.Default.PermMedia,
                    isGranted = storageGranted,
                    onToggle = { storageGranted = !storageGranted }
                )
            }

            // Continue Button
            Button(
                onClick = {
                    if (postNotificationsPermissionState != null && !postNotificationsPermissionState.status.isGranted && notificationsGranted) {
                        postNotificationsPermissionState.launchPermissionRequest()
                    }
                    onNext()
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("permissions_continue_button")
            ) {
                Text("Grant & Proceed", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
    }
}

@Composable
fun PermissionCard(
    title: String,
    description: String,
    icon: ImageVector,
    isGranted: Boolean,
    onToggle: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F2623)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isGranted) EmeraldPrimary else Color(0xFF1E3834),
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = if (isGranted) Color.White else Color.White.copy(0.5f))
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(modifier = Modifier.height(2.dp))
                Text(text = description, color = Color.White.copy(0.7f), fontSize = 12.sp)
            }

            Spacer(modifier = Modifier.width(8.dp))

            Switch(
                checked = isGranted,
                onCheckedChange = { onToggle() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = GoldAccent,
                    checkedTrackColor = EmeraldPrimary
                )
            )
        }
    }
}
