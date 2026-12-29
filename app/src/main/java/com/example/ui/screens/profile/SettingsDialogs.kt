package com.example.ui.screens.profile

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.UserEntity
import com.example.ui.theme.*
import com.example.util.NetworkAndCacheHelper

@Composable
fun SettingsRestoreDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.CloudDownload, contentDescription = null, tint = EmeraldPrimary) },
        title = { Text("Restore Chat History?", fontWeight = FontWeight.Bold) },
        text = {
            Text(
                "This retrieves your saved conversations and message history from Supabase Cloud storage and restores them onto this device.",
                fontSize = 14.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text("Restore Now")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun SettingsClearCacheDialog(
    cacheSizeBytes: Long,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.CleaningServices, contentDescription = null, tint = EmeraldPrimary) },
        title = { Text("Clear App Cache?", fontWeight = FontWeight.Bold) },
        text = {
            Text(
                "This removes ${NetworkAndCacheHelper.formatBytes(cacheSizeBytes)} of cached image thumbnails and temporary files. Your chats, orders, and profile remain untouched.",
                fontSize = 14.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("settings_clear_cache_confirm_btn")
            ) {
                Text("Clear Now")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun SettingsResetPreferencesDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.RestartAlt, contentDescription = null, tint = EmeraldPrimary) },
        title = { Text("Reset App Preferences?", fontWeight = FontWeight.Bold) },
        text = {
            Text(
                "This restores theme, font size, language, currency, region, notifications, and chat interaction toggles to default settings without signing you out or deleting chats.",
                fontSize = 14.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("settings_reset_prefs_confirm_btn")
            ) {
                Text("Reset Defaults")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun SettingsLogoutDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("Log Out of Yaga?", fontWeight = FontWeight.Bold) },
        text = { Text("Are you sure you want to log out? You can sign back in with your email anytime and keep your shop and chats.") },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("settings_logout_confirm_btn")
            ) {
                Text("Log Out")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun SettingsDeleteAccountDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("Delete Account Permanently?", fontWeight = FontWeight.Bold) },
        text = { Text("This action permanently deletes your user profile and data from Supabase and clears all local device data. This cannot be undone.") },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("settings_delete_account_confirm_btn")
            ) {
                Text("Delete Forever")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun SettingsSecurityDialog(
    user: UserEntity?,
    onSendPasswordReset: ((Boolean, String) -> Unit) -> Unit,
    onRequestLogout: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val isCloudReachable by com.example.data.SupabaseConfig.isCloudReachable.collectAsState()
    val hasSessionToken = !com.example.data.SupabaseConfig.accessToken.isNullOrBlank()
    var isResettingPassword by remember { mutableStateOf(false) }
    var resetResultMessage by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Shield, contentDescription = null, tint = GoldAccent) },
        title = { Text("Account Security", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Account: ${user?.name ?: "Yaga User"}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text("Email: ${user?.email?.ifBlank { "Not set" } ?: "Not set"}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Phone: ${user?.phone?.ifBlank { "Not set" } ?: "Not set"}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                val uid = user?.userId ?: ""
                if (uid.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "ID: ${uid.take(18)}${if (uid.length > 18) "…" else ""}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(uid))
                                Toast.makeText(context, "User ID copied", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("security_copy_uid_btn")
                        ) {
                            Text("Copy ID", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                HorizontalDivider()

                Text(
                    text = "• Session Token: ${if (hasSessionToken) "Active & Authenticated" else "Local Session"}",
                    fontSize = 12.sp
                )
                Text(
                    text = "• Cloud Status: ${if (isCloudReachable) "Supabase Connected" else "Offline Mode"}",
                    fontSize = 12.sp
                )

                resetResultMessage?.let { (success, msg) ->
                    Surface(
                        color = if (success) EmeraldContainer else MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("security_reset_result_banner")
                    ) {
                        Text(
                            text = msg,
                            fontSize = 12.sp,
                            color = if (success) EmeraldDark else MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Button(
                    onClick = {
                        isResettingPassword = true
                        onSendPasswordReset { ok, msg ->
                            isResettingPassword = false
                            resetResultMessage = ok to msg
                        }
                    },
                    enabled = !isResettingPassword,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("security_reset_password_btn")
                ) {
                    if (isResettingPassword) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text("Send Password Reset Email", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onRequestLogout,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("security_logout_btn")
                ) {
                    Text("Log Out", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Done")
            }
        }
    )
}

@Composable
fun SettingsLegalDialog(
    type: String,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Gavel, contentDescription = null, tint = EmeraldPrimary) },
        title = { Text(if (type == "TERMS") "Terms of Service" else "Privacy Policy", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = if (type == "TERMS") {
                        "Welcome to Yaga Isoko Burundi. By using our services, you agree to comply with community guidelines, local marketplace rules in Burundi, honest product descriptions, and respectful communication in Yaga chat."
                    } else {
                        "Your privacy matters. Account profiles, Seller Hub shops, listings, and messages are stored securely in Supabase and encrypted in transit. You control online presence, read receipts, notification previews, and cloud backups anytime."
                    },
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Close")
            }
        }
    )
}
