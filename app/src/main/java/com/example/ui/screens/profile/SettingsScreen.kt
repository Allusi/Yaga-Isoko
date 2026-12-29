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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.local.entity.SellerProfileEntity
import com.example.data.local.entity.UserEntity
import com.example.ui.theme.*
import com.example.util.NetworkAndCacheHelper
import com.example.util.NotificationHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    user: UserEntity?,
    sellerProfile: SellerProfileEntity? = null,
    currency: String,
    language: String,
    region: String,
    themeMode: String = "LIGHT",
    dynamicColorsEnabled: Boolean = false,
    fontScaleMode: String = "NORMAL",
    notificationsEnabled: Boolean,
    chatAlerts: Boolean,
    marketAlerts: Boolean,
    friendAlerts: Boolean = true,
    soundAndVibration: Boolean = true,
    hideNotificationPreviews: Boolean = false,
    mediaAutoDownload: String,
    dataSaverMode: Boolean = false,
    enterToSend: Boolean = false,
    typingIndicatorsEnabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    onCurrencyChange: (String) -> Unit,
    onLanguageChange: (String) -> Unit,
    onRegionChange: (String) -> Unit,
    onThemeModeChange: (String) -> Unit = {},
    onDynamicColorsChange: (Boolean) -> Unit = {},
    onFontScaleModeChange: (String) -> Unit = {},
    onToggleNotifications: (Boolean) -> Unit,
    onToggleChatAlerts: (Boolean) -> Unit,
    onToggleMarketAlerts: (Boolean) -> Unit,
    onToggleFriendAlerts: (Boolean) -> Unit = {},
    onToggleSoundAndVibration: (Boolean) -> Unit = {},
    onToggleHidePreviews: (Boolean) -> Unit = {},
    onMediaDownloadChange: (String) -> Unit,
    onToggleDataSaver: (Boolean) -> Unit = {},
    onToggleEnterToSend: (Boolean) -> Unit = {},
    onToggleTypingIndicators: (Boolean) -> Unit = {},
    onToggleHaptics: (Boolean) -> Unit = {},
    onTogglePrivacy: (String) -> Unit,
    onEditProfileClick: () -> Unit,
    onOpenSellerHub: () -> Unit = {},
    onOpenMyOrders: () -> Unit = {},
    onResetOnboarding: () -> Unit,
    onDeleteAccount: () -> Unit = {},
    isBackingUp: Boolean = false,
    isRestoring: Boolean = false,
    isSyncingAll: Boolean = false,
    backupStatusMessage: String? = null,
    onBackupNow: () -> Unit = {},
    onRestoreNow: () -> Unit = {},
    onSyncAllNow: () -> Unit = {},
    onResetPreferences: () -> Unit = {},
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
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current
    val isOnWifi = remember(context) { NetworkAndCacheHelper.isOnWifiOrUnmetered(context) }
    val isCloudReachable by com.example.data.SupabaseConfig.isCloudReachable.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    val q = searchQuery.trim()
    fun matches(vararg keywords: String): Boolean {
        if (q.isEmpty()) return true
        return keywords.any { it.contains(q, ignoreCase = true) }
    }

    // System Permission States
    var hasNotifPerm by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else true
        )
    }
    var hasContactsPerm by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED)
    }
    var hasCameraPerm by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var hasAudioPerm by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        hasNotifPerm = isGranted
        Toast.makeText(
            context,
            if (isGranted) "Notification permission granted!" else "Notification permission denied",
            Toast.LENGTH_SHORT
        ).show()
    }
    val contactsPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        hasContactsPerm = isGranted
        if (isGranted) Toast.makeText(context, "Contacts permission granted!", Toast.LENGTH_SHORT).show()
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        hasCameraPerm = isGranted
        if (isGranted) Toast.makeText(context, "Camera permission granted!", Toast.LENGTH_SHORT).show()
    }
    val audioPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        hasAudioPerm = isGranted
        if (isGranted) Toast.makeText(context, "Microphone permission granted!", Toast.LENGTH_SHORT).show()
    }

    val openSystemSettings = {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        context.startActivity(intent)
    }

    // Modal states
    var showClearCacheDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var showRestoreConfirmDialog by remember { mutableStateOf(false) }
    var showResetPrefsDialog by remember { mutableStateOf(false) }
    var showLegalModal by remember { mutableStateOf<String?>(null) }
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

    val showAppearance = matches("appearance", "theme", "dark", "light", "system", "dynamic", "material", "color", "font", "text size", "language", "kirundi", "french", "english", strings.sectionAppearance, strings.appThemeMode, strings.dynamicColorsLabel, strings.textSizeLabel, strings.appLanguage)
    val showAccountPrivacy = matches("account", "privacy", "online", "presence", "read receipts", "blue ticks", "contacts", "typing", "enter", "send", "haptic", "vibration", "security", "password", strings.sectionAccountPrivacy, strings.sectionChatExperience, strings.enterToSendLabel, strings.typingIndicatorsLabel, strings.hapticsLabel)
    val showMarketRegion = matches("market", "isoko", "currency", "bif", "usd", "eur", "region", "bujumbura", "gitega", "ngozi", "seller", "orders", strings.sectionPreferences, strings.defaultCurrency, strings.burundiRegion)
    val showNotifications = matches("notification", "alert", "push", "chat", "market", "friend", "sound", "vibration", "preview", "test", strings.sectionNotifications, strings.pushNotifications, strings.friendAlertsLabel, strings.soundVibrationLabel, strings.hidePreviewsLabel)
    val showBackupCloud = matches("backup", "restore", "cloud", "supabase", "sync", "diagnostic", "wi-fi", "wifi", "data saver", "media", "download", "cache", "storage", strings.sectionChatBackup, strings.sectionDataCloud, strings.backupNow, strings.restoreHistory, strings.dataSaverLabel, strings.clearAppCache, strings.syncAllNowLabel)
    val showPermissions = matches("permission", "system", "camera", "microphone", "contacts", "android", strings.sectionPermissions)
    val showAboutResetAccount = matches("about", "legal", "terms", "privacy policy", "version", "reset", "defaults", "logout", "log out", "delete", strings.sectionAboutLegal, strings.resetPreferencesLabel, strings.logoutResetLabel, strings.deleteAccountForever)
    val anySectionMatches = showAppearance || showAccountPrivacy || showMarketRegion || showNotifications || showBackupCloud || showPermissions || showAboutResetAccount

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.settingsTitle, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBack()
                        },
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
        contentWindowInsets = WindowInsets.safeDrawing,
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            SettingsAccountHeroCard(
                user = user,
                sellerProfile = sellerProfile,
                currency = currency,
                language = language,
                region = region,
                themeMode = themeMode,
                isCloudReachable = isCloudReachable,
                hapticsEnabled = hapticsEnabled,
                onEditProfileClick = onEditProfileClick,
                onOpenSellerHub = onOpenSellerHub,
                onOpenMyOrders = onOpenMyOrders
            )

            Spacer(modifier = Modifier.height(14.dp))

            SettingsSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = strings.searchSettingsHint
            )

            Spacer(modifier = Modifier.height(18.dp))

            if (!anySectionMatches) {
                SettingsSurfaceCard {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SearchOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("No settings match \"$searchQuery\"", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Try searching for theme, backup, currency, privacy, or alerts.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Clear Search")
                        }
                    }
                }
            }

            // 1. APPEARANCE & DISPLAY
            if (showAppearance) {
                SettingsSectionHeader(title = strings.sectionAppearance, icon = Icons.Default.Palette)
                SettingsSurfaceCard {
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
                            Text("Switch between Light, Dark, or System", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

                            DropdownMenu(expanded = themeExpanded, onDismissRequest = { themeExpanded = false }) {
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

                    SettingsSegmentedPills(
                        options = listOf("LIGHT" to "Light", "DARK" to "Dark", "SYSTEM" to "System"),
                        selectedKey = themeMode,
                        onSelect = onThemeModeChange,
                        testTagPrefix = "theme_pill"
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    val supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    SettingsSwitchRow(
                        title = strings.dynamicColorsLabel,
                        subtitle = if (supportsDynamicColor) {
                            "Adapt palette from your Android wallpaper"
                        } else {
                            "Requires Android 12+ (using Yaga Emerald palette)"
                        },
                        icon = Icons.Default.ColorLens,
                        checked = dynamicColorsEnabled && supportsDynamicColor,
                        enabled = supportsDynamicColor,
                        onCheckedChange = onDynamicColorsChange,
                        testTag = "settings_dynamic_colors_switch"
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.textSizeLabel, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("Applies across chats, marketplace & updates", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = EmeraldContainer,
                                modifier = Modifier.testTag("settings_font_scale_chip")
                            ) {
                                Text(
                                    text = when (fontScaleMode) {
                                        "COMPACT" -> "90%"
                                        "LARGE" -> "115%"
                                        else -> "100%"
                                    },
                                    color = EmeraldDark,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        SettingsSegmentedPills(
                            options = listOf("COMPACT" to "Compact", "NORMAL" to "Default", "LARGE" to "Large"),
                            selectedKey = fontScaleMode,
                            onSelect = onFontScaleModeChange,
                            testTagPrefix = "font_scale_pill"
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    // App Language Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.appLanguage, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("Updates entire interface immediately", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        Box {
                            FilterChip(
                                selected = true,
                                onClick = { languageExpanded = true },
                                label = { Text(language, fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                                leadingIcon = { Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.testTag("language_chip")
                            )
                            DropdownMenu(expanded = languageExpanded, onDismissRequest = { languageExpanded = false }) {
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
                }
                Spacer(modifier = Modifier.height(20.dp))
            }

            // 2. ACCOUNT, PRIVACY & CHAT EXPERIENCE
            if (showAccountPrivacy) {
                SettingsSectionHeader(title = strings.sectionAccountPrivacy, icon = Icons.Default.Shield)
                SettingsSurfaceCard {
                    SettingsSwitchRow(
                        title = "Online Presence",
                        subtitle = "Show green active badge when using Yaga chat",
                        icon = Icons.Default.Circle,
                        checked = user?.onlinePresence == true,
                        onCheckedChange = { onTogglePrivacy("ONLINE") },
                        testTag = "settings_online_switch"
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    SettingsSwitchRow(
                        title = "Read Receipts (Blue Ticks)",
                        subtitle = "Allow others to see when you read their messages",
                        icon = Icons.Default.DoneAll,
                        checked = user?.allowReadReceipts == true,
                        onCheckedChange = { onTogglePrivacy("RECEIPTS") },
                        testTag = "settings_receipts_switch"
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    SettingsSwitchRow(
                        title = strings.typingIndicatorsLabel,
                        subtitle = "Broadcast when you are typing in a chat",
                        icon = Icons.Default.MoreHoriz,
                        checked = typingIndicatorsEnabled,
                        onCheckedChange = onToggleTypingIndicators,
                        testTag = "settings_typing_indicators_switch"
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    SettingsSwitchRow(
                        title = "Auto Contact Syncing",
                        subtitle = "Automatically match phone contacts with Yaga users",
                        icon = Icons.Default.Contacts,
                        checked = user?.allowContactSync == true,
                        onCheckedChange = { onTogglePrivacy("CONTACTS") },
                        testTag = "settings_contacts_switch"
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    SettingsSwitchRow(
                        title = strings.enterToSendLabel,
                        subtitle = "Keyboard Enter key sends chat messages directly",
                        icon = Icons.Default.KeyboardReturn,
                        checked = enterToSend,
                        onCheckedChange = onToggleEnterToSend,
                        testTag = "settings_enter_to_send_switch"
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    SettingsSwitchRow(
                        title = strings.hapticsLabel,
                        subtitle = "Subtle tactile feedback on sends & controls",
                        icon = Icons.Default.Vibration,
                        checked = hapticsEnabled,
                        onCheckedChange = onToggleHaptics,
                        testTag = "settings_haptics_switch"
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    SettingsClickableRow(
                        title = "Password & Security",
                        subtitle = "Session token, UID, password reset & device status",
                        icon = Icons.Default.Lock,
                        onClick = { showSecurityModal = true },
                        testTag = "settings_security_row"
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
            }

            // 3. MARKETPLACE & REGIONAL DEFAULTS
            if (showMarketRegion) {
                SettingsSectionHeader(title = strings.sectionPreferences, icon = Icons.Default.Tune)
                SettingsSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.defaultCurrency, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("Used for Isoko price displays & offers", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Box {
                            FilterChip(
                                selected = true,
                                onClick = { currencyExpanded = true },
                                label = { Text(currency, fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                                leadingIcon = { Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.testTag("currency_chip")
                            )
                            DropdownMenu(expanded = currencyExpanded, onDismissRequest = { currencyExpanded = false }) {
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
                            DropdownMenu(expanded = regionExpanded, onDismissRequest = { regionExpanded = false }) {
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
                Spacer(modifier = Modifier.height(20.dp))
            }

            // 4. NOTIFICATIONS & ALERTS
            if (showNotifications) {
                SettingsSectionHeader(title = strings.sectionNotifications, icon = Icons.Default.Notifications)
                SettingsSurfaceCard {
                    SettingsSwitchRow(
                        title = strings.pushNotifications,
                        subtitle = "Master control for background alerts",
                        icon = Icons.Default.NotificationsActive,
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
                                subtitle = "Incoming Yaga chats and direct replies",
                                icon = Icons.Default.ChatBubbleOutline,
                                checked = chatAlerts,
                                onCheckedChange = onToggleChatAlerts,
                                testTag = "settings_chat_alerts_switch"
                            )

                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                            SettingsSwitchRow(
                                title = strings.isokoMarketAlerts,
                                subtitle = "Product inquiries, bids & order updates",
                                icon = Icons.Default.ShoppingBag,
                                checked = marketAlerts,
                                onCheckedChange = onToggleMarketAlerts,
                                testTag = "settings_market_alerts_switch"
                            )

                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                            SettingsSwitchRow(
                                title = strings.friendAlertsLabel,
                                subtitle = "New friend requests and acceptances",
                                icon = Icons.Default.PersonAdd,
                                checked = friendAlerts,
                                onCheckedChange = onToggleFriendAlerts,
                                testTag = "settings_friend_alerts_switch"
                            )

                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                            SettingsSwitchRow(
                                title = strings.soundVibrationLabel,
                                subtitle = "Play notification chime and vibrate on alert",
                                icon = Icons.Default.VolumeUp,
                                checked = soundAndVibration,
                                onCheckedChange = onToggleSoundAndVibration,
                                testTag = "settings_sound_vibration_switch"
                            )

                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                            SettingsSwitchRow(
                                title = strings.hidePreviewsLabel,
                                subtitle = "Mask sender names and message text on lock screen",
                                icon = Icons.Default.VisibilityOff,
                                checked = hideNotificationPreviews,
                                onCheckedChange = onToggleHidePreviews,
                                testTag = "settings_hide_previews_switch"
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            Button(
                                onClick = {
                                    if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPerm) {
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        val sent = NotificationHelper.sendTestNotification(context)
                                        Toast.makeText(
                                            context,
                                            if (sent) "Test notification sent! Check your status bar" else "Notification permission missing or alerts disabled",
                                            Toast.LENGTH_LONG
                                        ).show()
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
                                Text(strings.sendTestNotification, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }

            // 5. CHAT BACKUP, STORAGE & SUPABASE CLOUD
            if (showBackupCloud) {
                SettingsSectionHeader(title = strings.sectionChatBackup, icon = Icons.Default.CloudSync)
                SettingsSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = EmeraldContainer,
                            modifier = Modifier.size(42.dp)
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
                            Text("Supabase Cloud Sync & Backup", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            val lastBackupTime = user?.lastBackupTime ?: 0L
                            val lastBackupText = if (lastBackupTime > 0) {
                                val sdf = java.text.SimpleDateFormat("MMM dd, yyyy • HH:mm", java.util.Locale.getDefault())
                                "Last Backup: ${sdf.format(java.util.Date(lastBackupTime))}"
                            } else {
                                "Last Backup: Never"
                            }
                            Text(lastBackupText, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        val statusBgColor = if (isCloudReachable) EmeraldContainer else Color(0xFFFEF3C7)
                        val statusTextColor = if (isCloudReachable) EmeraldDark else Color(0xFFB45309)
                        Surface(shape = RoundedCornerShape(12.dp), color = statusBgColor) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(statusTextColor)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (isCloudReachable) "CONNECTED" else "OFFLINE",
                                    color = statusTextColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }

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
                                IconButton(onClick = onDismissBackupStatus, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onBackupNow()
                            },
                            enabled = !isBackingUp && !isRestoring && !isSyncingAll,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("backup_now_button")
                        ) {
                            if (isBackingUp) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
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
                            enabled = !isBackingUp && !isRestoring && !isSyncingAll,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldPrimary),
                            border = BorderStroke(1.dp, EmeraldPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("restore_chats_button")
                        ) {
                            if (isRestoring) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = EmeraldPrimary, strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Restoring...", fontSize = 12.sp)
                            } else {
                                Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.restoreHistory, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = {
                            if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSyncAllNow()
                        },
                        enabled = !isSyncingAll && !isBackingUp && !isRestoring,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_sync_all_button")
                    ) {
                        if (isSyncingAll) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Running cloud sync & latency check...", fontSize = 12.sp)
                        } else {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp), tint = EmeraldPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.syncAllNowLabel, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    val wifiStatusLabel = if (isOnWifi) "On Wi-Fi (Ready)" else "Waiting for Wi-Fi"
                    SettingsSwitchRow(
                        title = strings.autoBackupWifiOnly,
                        subtitle = if (autoBackupWifiOnly) "Daily snapshots over Wi-Fi • $wifiStatusLabel" else "Auto daily Wi-Fi backup paused",
                        icon = Icons.Default.Wifi,
                        checked = autoBackupWifiOnly,
                        onCheckedChange = onToggleAutoBackupWifiOnly,
                        testTag = "auto_backup_switch"
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    SettingsSwitchRow(
                        title = strings.dataSaverLabel,
                        subtitle = "Restrict auto-downloads & backups to Wi-Fi only",
                        icon = Icons.Default.DataSaverOn,
                        checked = dataSaverMode,
                        onCheckedChange = onToggleDataSaver,
                        testTag = "settings_data_saver_switch"
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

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
                            DropdownMenu(expanded = mediaExpanded, onDismissRequest = { mediaExpanded = false }) {
                                mediaOptions.forEach { opt ->
                                    DropdownMenuItem(
                                        text = { Text(opt) },
                                        onClick = {
                                            if (opt == "Mobile Data + Wi-Fi" && dataSaverMode) {
                                                onToggleDataSaver(false)
                                            }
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
                        trailingBadge = NetworkAndCacheHelper.formatBytes(cacheSizeBytes),
                        testTag = "settings_clear_cache_row"
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
            }

            // 6. SYSTEM PERMISSIONS MANAGER
            if (showPermissions) {
                SettingsSectionHeader(title = strings.sectionPermissions, icon = Icons.Default.Security)
                SettingsSurfaceCard {
                    Text(
                        text = "Manage Android system access for chat notifications, contacts matching, camera photos, and voice notes/calls.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    SystemPermissionRow(
                        title = "Push Notifications",
                        subtitle = "Incoming chats, orders & friend alerts",
                        icon = Icons.Default.Notifications,
                        isGranted = hasNotifPerm,
                        onRequestPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else openSystemSettings()
                        },
                        onOpenSettings = openSystemSettings
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    SystemPermissionRow(
                        title = "Phone Contacts Sync",
                        subtitle = "Find friends & sellers in address book",
                        icon = Icons.Default.Contacts,
                        isGranted = hasContactsPerm,
                        onRequestPermission = { contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS) },
                        onOpenSettings = openSystemSettings
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    SystemPermissionRow(
                        title = "Camera & Photos",
                        subtitle = "Take photos; gallery uses zero-permission Photo Picker",
                        icon = Icons.Default.CameraAlt,
                        isGranted = hasCameraPerm,
                        onRequestPermission = {
                            if (!hasCameraPerm) cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            else openSystemSettings()
                        },
                        onOpenSettings = openSystemSettings
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    SystemPermissionRow(
                        title = "Microphone & Voice Calls",
                        subtitle = "Voice notes & encrypted audio calling",
                        icon = Icons.Default.Mic,
                        isGranted = hasAudioPerm,
                        onRequestPermission = { audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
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
                Spacer(modifier = Modifier.height(20.dp))
            }

            // 7. ABOUT, PREFERENCES RESET & LEGAL
            if (showAboutResetAccount) {
                SettingsSectionHeader(title = strings.sectionAboutLegal, icon = Icons.Default.Info)
                SettingsSurfaceCard {
                    SettingsClickableRow(
                        title = strings.resetPreferencesLabel,
                        subtitle = "Restore theme, font size, language & alerts to defaults",
                        icon = Icons.Default.RestartAlt,
                        onClick = { showResetPrefsDialog = true },
                        testTag = "settings_reset_prefs_button"
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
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
                            Text("v2.5.0 (Burundi Edition)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFFEF3C7)) {
                            Text(
                                text = "Burundi Edition",
                                color = Color(0xFF92400E),
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                Button(
                    onClick = { showLogoutDialog = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("settings_logout_button")
                ) {
                    Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.logoutResetLabel, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = { showDeleteAccountDialog = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("settings_delete_account_button")
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.deleteAccountForever, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(28.dp))
        }
    }

    if (showRestoreConfirmDialog) {
        SettingsRestoreDialog(
            onConfirm = {
                showRestoreConfirmDialog = false
                onRestoreNow()
            },
            onDismiss = { showRestoreConfirmDialog = false }
        )
    }

    if (showClearCacheDialog) {
        SettingsClearCacheDialog(
            cacheSizeBytes = cacheSizeBytes,
            onConfirm = {
                showClearCacheDialog = false
                onClearCache()
                Toast.makeText(
                    context,
                    "App Cache cleared (${NetworkAndCacheHelper.formatBytes(cacheSizeBytes)} freed)!",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDismiss = { showClearCacheDialog = false }
        )
    }

    if (showResetPrefsDialog) {
        SettingsResetPreferencesDialog(
            onConfirm = {
                showResetPrefsDialog = false
                onResetPreferences()
                Toast.makeText(context, "Preferences restored to defaults", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showResetPrefsDialog = false }
        )
    }

    if (showLogoutDialog) {
        SettingsLogoutDialog(
            onConfirm = {
                showLogoutDialog = false
                onResetOnboarding()
            },
            onDismiss = { showLogoutDialog = false }
        )
    }

    if (showDeleteAccountDialog) {
        SettingsDeleteAccountDialog(
            onConfirm = {
                showDeleteAccountDialog = false
                onDeleteAccount()
            },
            onDismiss = { showDeleteAccountDialog = false }
        )
    }

    if (showSecurityModal) {
        SettingsSecurityDialog(
            user = user,
            onSendPasswordReset = onSendPasswordReset,
            onRequestLogout = {
                showSecurityModal = false
                showLogoutDialog = true
            },
            onDismiss = { showSecurityModal = false }
        )
    }

    showLegalModal?.let { type ->
        SettingsLegalDialog(type = type, onDismiss = { showLegalModal = null })
    }
}
