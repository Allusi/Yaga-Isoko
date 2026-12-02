package com.example.ui.screens.onboarding

import android.Manifest
import android.os.Build
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberMultiplePermissionsState

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun PermissionsScreen(
    onNext: () -> Unit,
    onBack: () -> Unit,
    onSkip: () -> Unit = onNext,
    modifier: Modifier = Modifier
) {
    val permissionList = remember {
        buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.CAMERA)
        }
    }

    val multiplePermissionsState = rememberMultiplePermissionsState(permissions = permissionList)

    val postNotificationsPermission = multiplePermissionsState.permissions.find {
        it.permission == Manifest.permission.POST_NOTIFICATIONS
    }
    val contactsPermission = multiplePermissionsState.permissions.find {
        it.permission == Manifest.permission.READ_CONTACTS
    }
    val cameraPermission = multiplePermissionsState.permissions.find {
        it.permission == Manifest.permission.CAMERA
    }

    val contactsGranted = contactsPermission?.status?.isGranted == true
    val notificationsGranted = postNotificationsPermission?.status?.isGranted ?: true
    val cameraGranted = cameraPermission?.status?.isGranted == true

    val allGranted = multiplePermissionsState.allPermissionsGranted

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            OnboardingTopHeroHeader(
                stepIndex = 3,
                totalSteps = 3,
                stepLabel = "Connected Experience",
                title = "App Permissions",
                subtitle = "Enable optional permissions for contact matching, real-time alerts, and video calls. You can adjust them anytime.",
                onBack = onBack,
                trailingAction = {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
                    ) {
                        TextButton(
                            onClick = onSkip,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("permissions_top_skip_button")
                        ) {
                            Text(
                                text = "Skip",
                                color = GoldLight,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 540.dp)
                    .padding(horizontal = 20.dp)
                    .offset(y = (-16).dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PermissionCard(
                    title = "Phone Contacts Access",
                    description = "Find friends, discover trusted sellers in your address book, and sync contacts seamlessly.",
                    icon = Icons.Default.Contacts,
                    isGranted = contactsGranted,
                    onToggle = {
                        try {
                            contactsPermission?.launchPermissionRequest()
                        } catch (e: Exception) {
                            Log.w("PermissionsScreen", "Contacts permission launch: ${e.message}")
                        }
                    }
                )

                PermissionCard(
                    title = "Push Notifications",
                    description = "Get instant alerts for incoming chats, calls, friend requests, and Isoko order updates.",
                    icon = Icons.Default.Notifications,
                    isGranted = notificationsGranted,
                    onToggle = {
                        try {
                            postNotificationsPermission?.launchPermissionRequest()
                        } catch (e: Exception) {
                            Log.w("PermissionsScreen", "Notification permission launch: ${e.message}")
                        }
                    }
                )

                PermissionCard(
                    title = "Camera & Video Calls",
                    description = "Snap product photos for Isoko listings, share 24h statuses, and join HD video calls.",
                    icon = Icons.Default.CameraAlt,
                    isGranted = cameraGranted,
                    onToggle = {
                        try {
                            cameraPermission?.launchPermissionRequest()
                        } catch (e: Exception) {
                            Log.w("PermissionsScreen", "Camera permission launch: ${e.message}")
                        }
                    }
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Your privacy comes first. Permissions are only used when you interact with those features.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Button(
                    onClick = {
                        try {
                            if (!allGranted) {
                                multiplePermissionsState.launchMultiplePermissionRequest()
                            }
                        } catch (e: Exception) {
                            Log.w("PermissionsScreen", "Multiple permission request launch: ${e.message}")
                        }
                        onNext()
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldPrimary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("permissions_continue_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (allGranted) "Continue to App" else "Grant & Proceed",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                OutlinedButton(
                    onClick = onSkip,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("permissions_skip_button")
                ) {
                    Text(
                        text = "Skip for Now",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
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
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (isGranted) 1.5.dp else 1.dp,
            color = if (isGranted) EmeraldPrimary.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable { onToggle() }
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isGranted) EmeraldPrimary else EmeraldContainer.copy(alpha = 0.65f),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isGranted) Color.White else EmeraldDark,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    if (isGranted) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = EmeraldContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = EmeraldDark,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = "Granted",
                                    color = EmeraldDark,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = description,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Switch(
                checked = isGranted,
                onCheckedChange = { onToggle() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = EmeraldPrimary
                )
            )
        }
    }
}
