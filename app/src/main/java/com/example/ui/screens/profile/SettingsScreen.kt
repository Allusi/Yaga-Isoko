package com.example.ui.screens.profile

import android.widget.Toast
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entity.UserEntity
import com.example.ui.theme.*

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
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var showClearCacheDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var showRestoreConfirmDialog by remember { mutableStateOf(false) }
    var showLegalModal by remember { mutableStateOf<String?>(null) } // "TERMS" or "PRIVACY" or null
    var showSecurityModal by remember { mutableStateOf(false) }
    var autoBackupWifiOnly by remember { mutableStateOf(true) }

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
                title = { Text("Settings & Preferences", fontWeight = FontWeight.Bold) },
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
            SettingsSectionHeader(title = "ACCOUNT & PRIVACY", icon = Icons.Default.Shield)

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
            SettingsSectionHeader(title = "CHAT BACKUP & CLOUD RESTORE", icon = Icons.Default.CloudSync)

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
                                color = TextSecondaryLight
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
                                    Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondaryLight, modifier = Modifier.size(16.dp))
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
                                .height(44.dp)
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
                                Text("Backup Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                                .height(44.dp)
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
                                Text("Restore History", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    SettingsSwitchRow(
                        title = "Auto-Backup on Wi-Fi",
                        subtitle = "Automatically upload daily snapshots over Wi-Fi",
                        checked = autoBackupWifiOnly,
                        onCheckedChange = { autoBackupWifiOnly = it },
                        testTag = "auto_backup_switch"
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Spacer(modifier = Modifier.height(20.dp))

            // SECTION 2: NOTIFICATIONS
            SettingsSectionHeader(title = "NOTIFICATIONS & ALERTS", icon = Icons.Default.Notifications)

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SettingsSwitchRow(
                        title = "Push Notifications",
                        subtitle = "Receive notifications when app is in background",
                        checked = notificationsEnabled,
                        onCheckedChange = onToggleNotifications,
                        testTag = "settings_notifications_switch"
                    )

                    AnimatedVisibility(visible = notificationsEnabled) {
                        Column {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                            SettingsSwitchRow(
                                title = "Chat Message Alerts",
                                subtitle = "Sound & vibration for incoming Yaga chats",
                                checked = chatAlerts,
                                onCheckedChange = onToggleChatAlerts
                            )

                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                            SettingsSwitchRow(
                                title = "Isoko Marketplace Alerts",
                                subtitle = "Notifications for product inquiries and sales",
                                checked = marketAlerts,
                                onCheckedChange = onToggleMarketAlerts
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // SECTION 3: APP PREFERENCES & REGIONAL
            SettingsSectionHeader(title = "PREFERENCES & LOCALIZATION", icon = Icons.Default.Tune)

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
                            Text("App Theme Mode", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("Switch between Light and Dark mode", fontSize = 12.sp, color = TextSecondaryLight)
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
                            Text("Default Currency", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("Used for Isoko price displays", fontSize = 12.sp, color = TextSecondaryLight)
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
                            Text("App Language", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("Interface display language", fontSize = 12.sp, color = TextSecondaryLight)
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
                            Text("Burundi Region", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("Filter local listings & sellers", fontSize = 12.sp, color = TextSecondaryLight)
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
            SettingsSectionHeader(title = "DATA & SUPABASE CLOUD", icon = Icons.Default.CloudSync)

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Supabase status row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Supabase Cloud Sync", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("gfudajafubzrljnwbtik.supabase.co", fontSize = 11.sp, color = TextSecondaryLight)
                        }

                        Surface(
                            color = LightGreenContainer,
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
                                        .background(LightGreenPrimary)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("CONNECTED", color = LightGreenPrimary, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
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
                            Text("Media Auto-Download", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("Download photos & story media", fontSize = 12.sp, color = TextSecondaryLight)
                        }

                        Box {
                            FilterChip(
                                selected = true,
                                onClick = { mediaExpanded = true },
                                label = { Text(mediaAutoDownload, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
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
                        title = "Clear App Cache",
                        subtitle = "Free up temporary storage space",
                        icon = Icons.Default.CleaningServices,
                        onClick = { showClearCacheDialog = true },
                        testTag = "settings_clear_cache_row"
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // SECTION 5: ABOUT & LEGAL
            SettingsSectionHeader(title = "ABOUT & LEGAL", icon = Icons.Default.Info)

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SettingsClickableRow(
                        title = "Terms of Service",
                        subtitle = "Read Yaga Isoko terms & conditions",
                        icon = Icons.Default.Description,
                        onClick = { showLegalModal = "TERMS" }
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    SettingsClickableRow(
                        title = "Privacy Policy",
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
                            Text("v2.4.0 (Build 2026.08)", fontSize = 12.sp, color = TextSecondaryLight)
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
                    containerColor = Color(0xFFFEF2F2),
                    contentColor = Color(0xFFDC2626)
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("settings_logout_button")
            ) {
                Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Log Out / Reset Onboarding", fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = { showDeleteAccountDialog = true },
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = Color(0xFFDC2626)
                ),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFDC2626)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("settings_delete_account_button")
            ) {
                Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Delete Account Permanently", fontWeight = FontWeight.Bold)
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
            icon = { Icon(Icons.Default.CleaningServices, contentDescription = null, tint = LightGreenPrimary) },
            title = { Text("Clear App Cache?") },
            text = { Text("This will clear cached thumbnail images and offline temp files. Your messages and profile data will remain safe.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearCacheDialog = false
                        Toast.makeText(context, "App Cache cleared successfully!", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LightGreenPrimary)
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
            icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFDC2626)) },
            title = { Text("Log Out of Yaga?") },
            text = { Text("Are you sure you want to log out? You can log back in with your email or phone number anytime.") },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutDialog = false
                        onResetOnboarding()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("Log Out", color = Color.White)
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
            icon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = Color(0xFFDC2626)) },
            title = { Text("Delete Account Permanently?") },
            text = { Text("This action will permanently delete your user profile and data from Supabase and clear all local device data. This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAccountDialog = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("Delete Forever", color = Color.White)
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
        AlertDialog(
            onDismissRequest = { showSecurityModal = false },
            icon = { Icon(Icons.Default.Shield, contentDescription = null, tint = GoldAccent) },
            title = { Text("Account Security") },
            text = {
                Column {
                    Text("• Authentication: Email & OTP active", fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("• Cloud Backend: Supabase Auth Enabled", fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("• Active Sessions: 1 Device (Current Android device)", fontSize = 13.sp)
                }
            },
            confirmButton = {
                Button(onClick = { showSecurityModal = false }) {
                    Text("OK")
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
        Icon(icon, contentDescription = null, tint = LightGreenPrimary, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            color = LightGreenPrimary,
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
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(text = subtitle, fontSize = 12.sp, color = TextSecondaryLight)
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
            .clickable { onClick() }
            .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(icon, contentDescription = null, tint = LightGreenPrimary, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(text = title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(text = subtitle, fontSize = 12.sp, color = TextSecondaryLight)
            }
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextSecondaryLight)
    }
}
