package com.example.ui.screens.profile

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.data.local.entity.UserEntity
import com.example.ui.theme.*
import com.example.util.NetworkAndCacheHelper
import com.example.util.NotificationHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    user: UserEntity?,
    currency: String,
    language: String,
    region: String,
    themeMode: String = "LIGHT",
    notificationsEnabled: Boolean,
    chatAlerts: Boolean,
    marketAlerts: Boolean,
    mediaAutoDownload: String,
    onCurrencyChange: (String) -> Unit,
    onLanguageChange: (String) -> Unit,
    onRegionChange: (String) -> Unit,
    onThemeModeChange: (String) -> Unit = {},
    onToggleNotifications: (Boolean) -> Unit,
    onToggleChatAlerts: (Boolean) -> Unit,
    onToggleMarketAlerts: (Boolean) -> Unit,
    onMediaDownloadChange: (String) -> Unit,
    onTogglePrivacy: (String) -> Unit,
    onEditProfileClick: () -> Unit,
    onResetOnboarding: () -> Unit,
    onDeleteAccount: () -> Unit = {},
    isBackingUp: Boolean = false,
    isRestoring: Boolean = false,
    backupStatusMessage: String? = null,
    onBackupNow: () -> Unit = {},
    onRestoreNow: () -> Unit = {},
    onDismissBackupStatus: () -> Unit = {},
    autoBackupWifiOnly: Boolean = true,
    onToggleAutoBackupWifiOnly: (Boolean) -> Unit = {},
    cacheSizeBytes: Long = 0L,
    onClearCache: () -> Unit = {},
    onSendPasswordReset: ((Boolean, String) -> Unit) -> Unit = { cb -> cb(false, "Password reset unavailable.") },
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val strings = LocalAppStrings.current
    val isOnWifi = remember(context) { NetworkAndCacheHelper.isOnWifiOrUnmetered(context) }

    // System Permission States
    var hasNotifPerm by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    var hasContactsPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        )
    }

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    var hasAudioPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    // Permission launchers
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasNotifPerm = isGranted
        if (isGranted) {
            Toast.makeText(context, "Notification permission granted!", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Notification permission denied", Toast.LENGTH_SHORT).show()
        }
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasContactsPerm = isGranted
        if (isGranted) {
            Toast.makeText(context, "Contacts permission granted!", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasCameraPerm = isGranted
        if (isGranted) {
            Toast.makeText(context, "Camera permission granted!", Toast.LENGTH_SHORT).show()
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasAudioPerm = isGranted
        if (isGranted) {
            Toast.makeText(context, "Microphone permission granted!", Toast.LENGTH_SHORT).show()
        }
    }

    val openSystemSettings = {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        context.startActivity(intent)
    }

    var showClearCacheDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var showRestoreConfirmDialog by remember { mutableStateOf(false) }
    var showLegalModal by remember { mutableStateOf<String?>(null) } // "TERMS" or "PRIVACY" or null
    var showSecurityModal by remember { mutableStateOf(false) }

    // Dropdown expanded states
    var themeExpanded by remember { mutableStateOf(false) }
    var currencyExpanded by remember { mutableStateOf(false) }
    var languageExpanded by remember { mutableStateOf(false) }
    var regionExpanded by remember { mutableStateOf(false) }
    var mediaExpanded by remember { mutableStateOf(false) }

    val themeOptions = listOf("Light Mode (Default)", "Dark Mode", "System Default")
    val currencies = listOf("BIF - Burundi Franc (FBu)", "USD - US Dollar ($)", "EUR - Euro (€)")
    val languages = listOf("English", "Kirundi (Iruni)", "French (Français)")
    val regions = listOf("Bujumbura", "Gitega", "Ngozi", "Kayanza", "Rumonge", "Muyinga")
    val mediaOptions = listOf("Wi-Fi Only", "Mobile Data + Wi-Fi", "Never")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.settingsTitle, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            // User Header Quick Card
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = EmeraldDark),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = GoldAccent,
                        modifier = Modifier.size(54.dp)
                    ) {
                        if (!user?.avatarUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = user?.avatarUrl,
                                contentDescription = "Avatar",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            )
                        } else {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = user?.name?.take(1)?.uppercase() ?: "A",
                                    color = Color.Black,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 22.sp
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = user?.name ?: "Yaga User",
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = (user?.email ?: "").ifEmpty { user?.phone ?: "No phone" },
                            color = EmeraldLight,
                            fontSize = 12.sp
                        )
                    }

                    OutlinedButton(
                        onClick = onEditProfileClick,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldAccent),
                        border = androidx.compose.foundation.BorderStroke(1.dp, GoldAccent),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("settings_edit_profile_btn")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Edit", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // SECTION 1: ACCOUNT & PRIVACY
            SettingsSectionHeader(title = strings.sectionAccountPrivacy, icon = Icons.Default.Shield)

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SettingsSwitchRow(
                        title = "Online Presence",
                        subtitle = "Show green active badge when using Yaga chat",
                        checked = user?.onlinePresence == true,
                        onCheckedChange = { onTogglePrivacy("ONLINE") },
                        testTag = "settings_online_switch"
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    SettingsSwitchRow(
                        title = "Read Receipts (Blue Ticks)",
                        subtitle = "Allow others to see when you read their messages",
                        checked = user?.allowReadReceipts == true,
                        onCheckedChange = { onTogglePrivacy("RECEIPTS") },
                        testTag = "settings_receipts_switch"
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    SettingsSwitchRow(
                        title = "Auto Contact Syncing",
                        subtitle = "Automatically match phone contacts with Yaga users",
                        checked = user?.allowContactSync == true,
                        onCheckedChange = { onTogglePrivacy("CONTACTS") },
                        testTag = "settings_contacts_switch"
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    SettingsClickableRow(
                        title = "Password & Security",
                        subtitle = "Manage account authentication & active devices",
                        icon = Icons.Default.Lock,
                        onClick = { showSecurityModal = true },
                        testTag = "settings_security_row"
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // SECTION: CHAT BACKUP & CLOUD RESTORE
            SettingsSectionHeader(title = strings.sectionChatBackup, icon = Icons.Default.CloudSync)

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Status Badge Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = EmeraldContainer,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.CloudDone,
                                    contentDescription = null,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Encrypted Cloud Storage",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            val lastBackupTime = user?.lastBackupTime ?: 0L
                            val lastBackupText = if (lastBackupTime > 0) {
                                val sdf = java.text.SimpleDateFormat("MMM dd, yyyy • HH:mm", java.util.Locale.getDefault())
                                "Last Backup: ${sdf.format(java.util.Date(lastBackupTime))}"
                            } else {
                                "Last Backup: Never"
                            }
                            Text(
                                text = lastBackupText,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = OnlineGreen.copy(alpha = 0.15f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(OnlineGreen)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Ready", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = OnlineGreen)
                            }
                        }
                    }

                    // Status Message Banner if present
                    if (!backupStatusMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = EmeraldPrimary.copy(alpha = 0.1f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Info, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = backupStatusMessage,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = onDismissBackupStatus, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Backup & Restore Action Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onBackupNow,
                            enabled = !isBackingUp && !isRestoring,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("backup_now_button")
                        ) {
                            if (isBackingUp) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Backing up...", fontSize = 12.sp)
                            } else {
                                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.backupNow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        OutlinedButton(
                            onClick = { showRestoreConfirmDialog = true },
                            enabled = !isBackingUp && !isRestoring,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldPrimary),
                            border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("restore_chats_button")
                        ) {
                            if (isRestoring) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = EmeraldPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Restoring...", fontSize = 12.sp)
                            } else {
                                Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.restoreHistory, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    val wifiStatusLabel = if (isOnWifi) "On Wi-Fi (Ready)" else "Waiting for Wi-Fi"
                    SettingsSwitchRow(
                        title = strings.autoBackupWifiOnly,
                        subtitle = if (autoBackupWifiOnly) {
                            "Daily snapshots over Wi-Fi • $wifiStatusLabel"
                        } else {
                            "Auto daily Wi-Fi backup paused"
                        },
                        checked = autoBackupWifiOnly,
                        onCheckedChange = onToggleAutoBackupWifiOnly,
                        testTag = "auto_backup_switch"
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // SECTION 2: NOTIFICATIONS
            SettingsSectionHeader(title = strings.sectionNotifications, icon = Icons.Default.Notifications)

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SettingsSwitchRow(
                        title = strings.pushNotifications,
                        subtitle = "Receive notifications when app is in background",
                        checked = notificationsEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPerm) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            onToggleNotifications(enabled)
                        },
                        testTag = "settings_notifications_switch"
                    )

                    AnimatedVisibility(visible = notificationsEnabled) {
                        Column {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                            SettingsSwitchRow(
                                title = strings.chatMessageAlerts,
                                subtitle = "Sound & vibration for incoming Yaga chats",
                                checked = chatAlerts,
                                onCheckedChange = onToggleChatAlerts,
                                testTag = "settings_chat_alerts_switch"
                            )

                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                            SettingsSwitchRow(
                                title = strings.isokoMarketAlerts,
                                subtitle = "Notifications for product inquiries and sales",
                                checked = marketAlerts,
                                onCheckedChange = onToggleMarketAlerts,
                                testTag = "settings_market_alerts_switch"
                            )

                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                            Button(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPerm) {
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        val sent = NotificationHelper.sendTestNotification(context)
                                        if (sent) {
                                            Toast.makeText(context, "Test notification sent! Check status bar", Toast.LENGTH_LONG).show()
                                        } else {
                                            Toast.makeText(context, "Notification permission missing or alerts disabled", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("send_test_notification_btn")
                            ) {
                                Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.sendTestNotification, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // SECTION 3: SYSTEM PERMISSIONS MANAGER
            SettingsSectionHeader(title = strings.sectionPermissions, icon = Icons.Default.Security)

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Manage system access required for chat notifications, contact discovery, camera photos, and voice calls.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    // 1. Push Notifications
                    SystemPermissionRow(
                        title = "Push Notifications",
                        subtitle = "Incoming chats, orders & friend alerts",
                        icon = Icons.Default.Notifications,
                        isGranted = hasNotifPerm,
                        onRequestPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                openSystemSettings()
                            }
                        },
                        onOpenSettings = openSystemSettings
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    // 2. Contacts Access
                    SystemPermissionRow(
                        title = "Phone Contacts Sync",
                        subtitle = "Find friends & sellers in address book",
                        icon = Icons.Default.Contacts,
                        isGranted = hasContactsPerm,
                        onRequestPermission = {
                            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                        },
                        onOpenSettings = openSystemSettings
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    // 3. Camera & Photos (Play-compliant: Photo Picker needs zero storage permission)
                    SystemPermissionRow(
                        title = "Camera & Photos",
                        subtitle = "Take photos; gallery uses zero-permission Photo Picker",
                        icon = Icons.Default.CameraAlt,
                        isGranted = hasCameraPerm,
                        onRequestPermission = {
                            if (!hasCameraPerm) {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            } else {
                                openSystemSettings()
                            }
                        },
                        onOpenSettings = openSystemSettings
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    // 4. Microphone
                    SystemPermissionRow(
                        title = "Microphone & Voice Calls",
                        subtitle = "Voice notes & encrypted audio calling",
                        icon = Icons.Default.Mic,
                        isGranted = hasAudioPerm,
                        onRequestPermission = {
                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        onOpenSettings = openSystemSettings
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedButton(
                        onClick = openSystemSettings,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("open_system_settings_btn")
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Android App Info Settings", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // SECTION 3: APP PREFERENCES & REGIONAL
            SettingsSectionHeader(title = strings.sectionPreferences, icon = Icons.Default.Tune)

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Theme Mode Selector
                    val currentThemeLabel = when (themeMode) {
                        "DARK" -> "Dark Mode"
                        "SYSTEM" -> "System Default"
                        else -> "Light Mode"
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.appThemeMode, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("Switch between Light and Dark mode", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        Box {
                            FilterChip(
                                selected = true,
                                onClick = { themeExpanded = true },
                                label = { Text(currentThemeLabel, fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = when (themeMode) {
                                            "DARK" -> Icons.Default.DarkMode
                                            "SYSTEM" -> Icons.Default.SettingsBrightness
                                            else -> Icons.Default.LightMode
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("theme_mode_chip")
                            )

                            DropdownMenu(
                                expanded = themeExpanded,
                                onDismissRequest = { themeExpanded = false }
                            ) {
                                themeOptions.forEach { opt ->
                                    val modeKey = when {
                                        opt.startsWith("Dark") -> "DARK"
                                        opt.startsWith("System") -> "SYSTEM"
                                        else -> "LIGHT"
                                    }
                                    DropdownMenuItem(
                                        text = { Text(opt) },
                                        onClick = {
                                            onThemeModeChange(modeKey)
                                            themeExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    // Currency Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.defaultCurrency, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("Used for Isoko price displays", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        Box {
                            FilterChip(
                                selected = true,
                                onClick = { currencyExpanded = true },
                                label = { Text(currency, fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                                leadingIcon = { Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.testTag("currency_chip")
                            )

                            DropdownMenu(
                                expanded = currencyExpanded,
                                onDismissRequest = { currencyExpanded = false }
                            ) {
                                currencies.forEach { curr ->
                                    DropdownMenuItem(
                                        text = { Text(curr) },
                                        onClick = {
                                            onCurrencyChange(curr.split(" ")[0])
                                            currencyExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    // Language Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.appLanguage, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("Interface display language", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        Box {
                            FilterChip(
                                selected = true,
                                onClick = { languageExpanded = true },
                                label = { Text(language, fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                                leadingIcon = { Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.testTag("language_chip")
                            )

                            DropdownMenu(
                                expanded = languageExpanded,
                                onDismissRequest = { languageExpanded = false }
                            ) {
                                languages.forEach { lang ->
                                    DropdownMenuItem(
                                        text = { Text(lang) },
                                        onClick = {
                                            onLanguageChange(lang.split(" ")[0])
                                            languageExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    // Region Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.burundiRegion, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("Filter local listings & default delivery", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        Box {
                            FilterChip(
                                selected = true,
                                onClick = { regionExpanded = true },
                                label = { Text(region, fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                                leadingIcon = { Icon(Icons.Default.LocationCity, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.testTag("region_chip")
                            )

                            DropdownMenu(
                                expanded = regionExpanded,
                                onDismissRequest = { regionExpanded = false }
                            ) {
                                regions.forEach { reg ->
                                    DropdownMenuItem(
                                        text = { Text(reg) },
                                        onClick = {
                                            onRegionChange(reg)
                                            regionExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // SECTION 4: DATA, STORAGE & CLOUD
            SettingsSectionHeader(title = strings.sectionDataCloud, icon = Icons.Default.CloudSync)

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Supabase status row
                    val isCloudReachable by com.example.data.SupabaseConfig.isCloudReachable.collectAsState()
                    val statusBgColor = if (isCloudReachable) EmeraldContainer else Color(0xFFFEF3C7)
                    val statusTextColor = if (isCloudReachable) EmeraldDark else Color(0xFFB45309)
                    val statusLabel = if (isCloudReachable) "CONNECTED" else "OFFLINE"

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Supabase Cloud Sync", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(
                                com.example.data.SupabaseConfig.url.removePrefix("https://").removePrefix("http://"),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Surface(
                            color = statusBgColor,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(statusTextColor)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(statusLabel, color = statusTextColor, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    // Media Auto Download
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.mediaAutoDownload, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("Download chat photos & videos automatically", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        Box {
                            FilterChip(
                                selected = true,
                                onClick = { mediaExpanded = true },
                                label = { Text(mediaAutoDownload, fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                                modifier = Modifier.testTag("settings_media_download_chip")
                            )

                            DropdownMenu(
                                expanded = mediaExpanded,
                                onDismissRequest = { mediaExpanded = false }
                            ) {
                                mediaOptions.forEach { opt ->
                                    DropdownMenuItem(
                                        text = { Text(opt) },
                                        onClick = {
                                            onMediaDownloadChange(opt)
                                            mediaExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    SettingsClickableRow(
                        title = strings.clearAppCache,
                        subtitle = "Temporary files: ${NetworkAndCacheHelper.formatBytes(cacheSizeBytes)}",
                        icon = Icons.Default.CleaningServices,
                        onClick = { showClearCacheDialog = true },
                        testTag = "settings_clear_cache_row"
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // SECTION 5: ABOUT & LEGAL
            SettingsSectionHeader(title = strings.sectionAboutLegal, icon = Icons.Default.Info)

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SettingsClickableRow(
                        title = strings.termsOfService,
                        subtitle = "Read Yaga Isoko terms & conditions",
                        icon = Icons.Default.Description,
                        onClick = { showLegalModal = "TERMS" }
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    SettingsClickableRow(
                        title = strings.privacyPolicy,
                        subtitle = "How your data is protected in Burundi & Cloud",
                        icon = Icons.Default.PrivacyTip,
                        onClick = { showLegalModal = "PRIVACY" }
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Yaga Isoko App Version", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("v2.4.0 (Build 2026.08)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("Burundi Edition", color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // SECTION 6: ACCOUNT RESET / LOG OUT
            Button(
                onClick = { showLogoutDialog = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("settings_logout_button")
            ) {
                Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.logoutResetLabel, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = { showDeleteAccountDialog = true },
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("settings_delete_account_button")
            ) {
                Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.deleteAccountForever, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(30.dp))
        }
    }

    // Dialogs & Modals
    if (showRestoreConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showRestoreConfirmDialog = false },
            icon = { Icon(Icons.Default.CloudDownload, contentDescription = null, tint = EmeraldPrimary) },
            title = { Text("Restore Chat History?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "This will retrieve your saved conversations and message history from cloud storage and restore them across your devices.",
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRestoreConfirmDialog = false
                        onRestoreNow()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text("Restore Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showClearCacheDialog) {
        AlertDialog(
            onDismissRequest = { showClearCacheDialog = false },
            icon = { Icon(Icons.Default.CleaningServices, contentDescription = null, tint = EmeraldPrimary) },
            title = { Text("Clear App Cache?") },
            text = {
                Text(
                    "This will clear ${NetworkAndCacheHelper.formatBytes(cacheSizeBytes)} of cached thumbnail images and offline temp files. Your messages and profile data remain safe."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearCacheDialog = false
                        onClearCache()
                        Toast.makeText(context, "App Cache cleared (${NetworkAndCacheHelper.formatBytes(cacheSizeBytes)} freed)!", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    modifier = Modifier.testTag("settings_clear_cache_confirm_btn")
                ) {
                    Text("Clear Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCacheDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Log Out of Yaga?") },
            text = { Text("Are you sure you want to log out? You can log back in with your email or phone number anytime.") },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutDialog = false
                        onResetOnboarding()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("settings_logout_confirm_btn")
                ) {
                    Text("Log Out")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteAccountDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountDialog = false },
            icon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Delete Account Permanently?") },
            text = { Text("This action will permanently delete your user profile and data from Supabase and clear all local device data. This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAccountDialog = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Delete Forever")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showSecurityModal) {
        val isCloudReachable by com.example.data.SupabaseConfig.isCloudReachable.collectAsState()
        val hasSessionToken = !com.example.data.SupabaseConfig.accessToken.isNullOrBlank()
        var isResettingPassword by remember { mutableStateOf(false) }
        var resetResultMessage by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

        AlertDialog(
            onDismissRequest = { showSecurityModal = false },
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
                                modifier = Modifier.testTag("security_copy_uid_btn")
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
                        onClick = {
                            showSecurityModal = false
                            showLogoutDialog = true
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.error),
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
                Button(onClick = { showSecurityModal = false }) {
                    Text("Done")
                }
            }
        )
    }

    showLegalModal?.let { type ->
        AlertDialog(
            onDismissRequest = { showLegalModal = null },
            icon = { Icon(Icons.Default.Gavel, contentDescription = null, tint = LightGreenPrimary) },
            title = { Text(if (type == "TERMS") "Terms of Service" else "Privacy Policy") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = if (type == "TERMS") {
                            "Welcome to Yaga Isoko Burundi. By using our services, you agree to comply with user guidelines, local marketplace regulations in Burundi, and respectful communication standard in Yaga chat."
                        } else {
                            "Your privacy is our priority. Personal details, business catalogs, and messages are synchronized securely to Supabase. We do not sell user data to third parties."
                        },
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showLegalModal = null }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
fun SettingsSectionHeader(title: String, icon: ImageVector) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
    ) {
        Icon(icon, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            color = EmeraldPrimary,
            letterSpacing = 1.sp
        )
    }
}

@Composable
fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String = ""
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(text = title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(text = subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier
        )
    }
}

@Composable
fun SettingsClickableRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String = ""
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable { onClick() }
            .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(icon, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(text = title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(text = subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SystemPermissionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isGranted: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Surface(
                shape = CircleShape,
                color = if (isGranted) EmeraldPrimary.copy(alpha = 0.15f) else MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isGranted) EmeraldPrimary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = if (isGranted) EmeraldPrimary.copy(0.15f) else MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = if (isGranted) "GRANTED" else "ACTION NEEDED",
                            color = if (isGranted) EmeraldPrimary else MaterialTheme.colorScheme.error,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        if (!isGranted) {
            Button(
                onClick = onRequestPermission,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text("Grant", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        } else {
            IconButton(onClick = onOpenSettings, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Default.Settings,
                    contentDescription = "Manage Permission",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
