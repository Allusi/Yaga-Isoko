package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.screens.chat.ChatDetailScreen
import com.example.ui.screens.chat.ChatListScreen
import com.example.ui.screens.chat.YagaFriendsScreen
import com.example.ui.screens.chat.AddFriendDialog
import com.example.ui.screens.chat.FriendRequestsDialog
import com.example.ui.screens.chat.CallLogsScreen
import com.example.ui.screens.chat.ActiveCallScreen
import com.example.ui.screens.chat.OrderHandlingScreen
import com.example.ui.screens.marketplace.CreateListingDialog
import com.example.ui.screens.marketplace.MarketplaceScreen
import com.example.ui.screens.marketplace.ProductDetailScreen
import com.example.ui.screens.marketplace.SellerDashboardScreen
import com.example.ui.screens.onboarding.*
import com.example.ui.screens.profile.EditProfileDialog
import com.example.ui.screens.profile.MyOrdersScreen
import com.example.ui.screens.profile.ProfileScreen
import com.example.ui.screens.profile.SettingsScreen
import com.example.ui.screens.updates.CreateStoryDialog
import com.example.ui.screens.updates.StoryViewerDialog
import com.example.ui.screens.updates.UpdatesScreen
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.YagaIsokoTheme
import com.example.ui.viewmodel.MainViewModel

@Composable
fun YagaApp(
    viewModel: MainViewModel = viewModel()
) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val onboardingStep by viewModel.onboardingStep.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val friendRequests by viewModel.friendRequests.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val activeStories by viewModel.activeStories.collectAsStateWithLifecycle()

    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val selectedProduct by viewModel.selectedProduct.collectAsStateWithLifecycle()
    val cartItems by viewModel.cartItems.collectAsStateWithLifecycle()
    val selectedStory by viewModel.selectedStory.collectAsStateWithLifecycle()

    val showCreateProduct by viewModel.showCreateProductDialog.collectAsStateWithLifecycle()
    val showCreateStory by viewModel.showCreateStoryDialog.collectAsStateWithLifecycle()
    val showCreateGroup by viewModel.showCreateGroupDialog.collectAsStateWithLifecycle()
    val showFriendRequests by viewModel.showFriendRequestsDialog.collectAsStateWithLifecycle()
    val showAddFriend by viewModel.showAddFriendDialog.collectAsStateWithLifecycle()
    val showYagaFriends by viewModel.showYagaFriendsPage.collectAsStateWithLifecycle()
    val showCallLogs by viewModel.showCallLogsPage.collectAsStateWithLifecycle()
    val activeCall by viewModel.activeCall.collectAsStateWithLifecycle()
    val callLogs by viewModel.callLogs.collectAsStateWithLifecycle()

    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()

    val showSettingsScreen by viewModel.showSettingsScreen.collectAsStateWithLifecycle()
    val showSellerDashboard by viewModel.showSellerDashboard.collectAsStateWithLifecycle()
    val showMyOrders by viewModel.showMyOrders.collectAsStateWithLifecycle()
    val orders by viewModel.orders.collectAsStateWithLifecycle()
    val showEditProfileDialog by viewModel.showEditProfileDialog.collectAsStateWithLifecycle()
    val profileSetupError by viewModel.profileSetupError.collectAsStateWithLifecycle()
    val currency by viewModel.currency.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    val region by viewModel.region.collectAsStateWithLifecycle()
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsStateWithLifecycle()
    val chatAlerts by viewModel.chatAlerts.collectAsStateWithLifecycle()
    val marketAlerts by viewModel.marketAlerts.collectAsStateWithLifecycle()
    val mediaAutoDownload by viewModel.mediaAutoDownload.collectAsStateWithLifecycle()
    val isBackingUp by viewModel.isBackingUp.collectAsStateWithLifecycle()
    val isRestoring by viewModel.isRestoring.collectAsStateWithLifecycle()
    val backupStatusMessage by viewModel.backupStatusMessage.collectAsStateWithLifecycle()

    val isSystemDark = isSystemInDarkTheme()
    val isDarkTheme = when (themeMode) {
        "DARK" -> true
        "SYSTEM" -> isSystemDark
        else -> false // Light theme by default
    }

    YagaIsokoTheme(darkTheme = isDarkTheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            val showOrderTrackingScreen by viewModel.showOrderTrackingScreen.collectAsStateWithLifecycle()
            val isMainAppBackEnabled = onboardingStep >= 6 && (
                activeCall != null ||
                selectedStory != null ||
                showCreateProduct ||
                showCreateStory ||
                showCreateGroup ||
                showFriendRequests ||
                showAddFriend ||
                showEditProfileDialog ||
                showOrderTrackingScreen ||
                activeConversationId != null ||
                selectedProduct != null ||
                showSettingsScreen ||
                showSellerDashboard ||
                showMyOrders ||
                showYagaFriends ||
                showCallLogs ||
                currentTab != 0 ||
                viewModel.hasTabHistory()
            )
            val isBackHandlerEnabled = if (onboardingStep < 6) onboardingStep > 0 else isMainAppBackEnabled

            BackHandler(enabled = isBackHandlerEnabled) {
                if (onboardingStep < 6) {
                    if (onboardingStep > 0) {
                        if (onboardingStep == 3) {
                            viewModel.resetProfileSetupError()
                        }
                        viewModel.setOnboardingStep(onboardingStep - 1)
                    }
                } else {
                    viewModel.handleBackNavigation()
                }
            }

            if (onboardingStep < 6) {
        // Render Onboarding Steps
        Crossfade(targetState = onboardingStep, label = "OnboardingCrossfade") { step ->
            when (step) {
                0 -> WelcomeSplashScreen(onNext = { viewModel.nextOnboardingStep() })
                1 -> EmailAuthScreen(
                    onEmailAuthSubmit = { email, password, isSignUp, onResult ->
                        viewModel.handleEmailAuth(email, password, isSignUp, onResult)
                    },
                    onBack = { viewModel.setOnboardingStep(0) }
                )
                2 -> AccountTypeScreen(
                    selectedType = currentUser?.accountType ?: "PERSONAL",
                    onTypeSelected = { type ->
                        viewModel.updateTempUserProfile(accountType = type)
                    },
                    onNext = { viewModel.nextOnboardingStep() },
                    onBack = { viewModel.setOnboardingStep(1) }
                )
                3 -> ProfileSetupScreen(
                    user = currentUser,
                    accountType = currentUser?.accountType ?: "PERSONAL",
                    profileSetupError = profileSetupError,
                    onResetError = { viewModel.resetProfileSetupError() },
                    onProfileCompleted = { name, phone, location, bio, avatarUrl, imageBytes, bName, bCat, bAddr, bHours ->
                        viewModel.validateAndSaveOnboardingProfile(
                            name = name,
                            phone = phone,
                            location = location,
                            bio = bio,
                            avatarUrl = avatarUrl,
                            imageBytes = imageBytes,
                            businessName = bName,
                            businessCategory = bCat,
                            businessAddress = bAddr,
                            businessHours = bHours,
                            onSuccess = {
                                viewModel.nextOnboardingStep()
                            }
                        )
                    },
                    onBack = { 
                        viewModel.resetProfileSetupError()
                        viewModel.setOnboardingStep(2) 
                    }
                )
                4 -> PermissionsScreen(
                    onNext = { viewModel.nextOnboardingStep() },
                    onBack = { viewModel.setOnboardingStep(3) }
                )
                5 -> AccountReadyScreen(
                    user = currentUser,
                    onLaunchApp = { viewModel.completeOnboarding() }
                )
            }
        }
    } else {
        // Render Main Application Container
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 8.dp
                    ) {
                        NavigationBarItem(
                            selected = currentTab == 0,
                            onClick = { viewModel.selectTab(0) },
                            icon = { Icon(if (currentTab == 0) Icons.Default.ChatBubble else Icons.Outlined.ChatBubbleOutline, contentDescription = "Yaga") },
                            label = { Text("Yaga", fontWeight = if (currentTab == 0) FontWeight.Bold else FontWeight.Normal) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = EmeraldPrimary,
                                selectedTextColor = EmeraldPrimary,
                                indicatorColor = EmeraldPrimary.copy(alpha = 0.15f)
                            ),
                            modifier = Modifier.testTag("tab_yaga_chat")
                        )

                        NavigationBarItem(
                            selected = currentTab == 1,
                            onClick = { viewModel.selectTab(1) },
                            icon = { Icon(if (currentTab == 1) Icons.Default.ShoppingBag else Icons.Outlined.ShoppingBag, contentDescription = "Isoko") },
                            label = { Text("Isoko", fontWeight = if (currentTab == 1) FontWeight.Bold else FontWeight.Normal) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = GoldAccent,
                                selectedTextColor = GoldAccent,
                                indicatorColor = GoldAccent.copy(alpha = 0.15f)
                            ),
                            modifier = Modifier.testTag("tab_isoko_marketplace")
                        )

                        NavigationBarItem(
                            selected = currentTab == 2,
                            onClick = { viewModel.selectTab(2) },
                            icon = { Icon(if (currentTab == 2) Icons.Default.Storefront else Icons.Outlined.Storefront, contentDescription = "Updates") },
                            label = { Text("Updates", fontWeight = if (currentTab == 2) FontWeight.Bold else FontWeight.Normal) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = EmeraldPrimary,
                                selectedTextColor = EmeraldPrimary,
                                indicatorColor = EmeraldPrimary.copy(alpha = 0.15f)
                            ),
                            modifier = Modifier.testTag("tab_updates_feed")
                        )

                        NavigationBarItem(
                            selected = currentTab == 3,
                            onClick = { viewModel.selectTab(3) },
                            icon = { Icon(if (currentTab == 3) Icons.Default.Person else Icons.Outlined.PersonOutline, contentDescription = "Profile") },
                            label = { Text("Profile", fontWeight = if (currentTab == 3) FontWeight.Bold else FontWeight.Normal) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = EmeraldPrimary,
                                selectedTextColor = EmeraldPrimary,
                                indicatorColor = EmeraldPrimary.copy(alpha = 0.15f)
                            ),
                            modifier = Modifier.testTag("tab_profile_settings")
                        )
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    when (currentTab) {
                        0 -> ChatListScreen(
                            conversations = conversations,
                            friendRequests = friendRequests,
                            onOpenChat = { id -> viewModel.openConversation(id) },
                            onOpenCallLogs = { viewModel.toggleCallLogsPage(true) },
                            onOpenRequests = { viewModel.toggleYagaFriendsPage(true) },
                            onAddFriend = { viewModel.toggleYagaFriendsPage(true) },
                            onCreateGroupClick = { viewModel.toggleCreateGroupDialog(true) },
                            onTogglePin = { id -> viewModel.togglePinConversation(id) },
                            onToggleUnread = { id -> viewModel.toggleUnreadConversation(id) },
                            onDeleteConversation = { id -> viewModel.deleteConversation(id) }
                        )

                        1 -> MarketplaceScreen(
                            products = products,
                            searchQuery = searchQuery,
                            selectedCategory = selectedCategory,
                            onSearchQueryChange = { q -> viewModel.setSearchQuery(q) },
                            onCategorySelect = { c -> viewModel.setSelectedCategory(c) },
                            onProductSelect = { p -> viewModel.openProductDetail(p) },
                            onCreateListing = { viewModel.toggleCreateProductDialog(true) },
                            onToggleFavorite = { p -> viewModel.toggleProductFavorite(p) },
                            onInquireProduct = { p -> viewModel.startProductInquiry(p) },
                            onPlaceOrder = { prod, qty, addr, pay, notes -> viewModel.placeOrder(prod, qty, addr, pay, notes) },
                            onOpenMyOrders = { viewModel.toggleMyOrders(true) },
                            cartItems = cartItems,
                            onAddToCart = { prod, qty -> viewModel.addToCart(prod, qty) },
                            onRemoveFromCart = { prodId -> viewModel.removeFromCart(prodId) },
                            onClearCart = { viewModel.clearCart() }
                        )

                        2 -> UpdatesScreen(
                            stories = activeStories,
                            onOpenStory = { story -> viewModel.openStory(story) },
                            onCreateStory = { viewModel.toggleCreateStoryDialog(true) }
                        )

                        3 -> ProfileScreen(
                            user = currentUser,
                            onSwitchAccountType = { type -> viewModel.switchAccountType(type) },
                            onTogglePrivacy = { setting -> viewModel.togglePrivacySetting(setting) },
                            onOpenEditProfile = { viewModel.toggleEditProfileDialog(true) },
                            onOpenSettings = { viewModel.toggleSettingsScreen(true) },
                            onOpenSellerDashboard = { viewModel.toggleSellerDashboard(true) },
                            onOpenMarketplaceListings = { viewModel.selectTab(1) },
                            onOpenMyOrders = { viewModel.toggleMyOrders(true) },
                            onResetOnboarding = { viewModel.logoutAndReset() }
                        )
                    }
                }
            }

            // Overlays & Screens
            if (showSettingsScreen) {
                SettingsScreen(
                    user = currentUser,
                    currency = currency,
                    language = language,
                    region = region,
                    themeMode = themeMode,
                    notificationsEnabled = notificationsEnabled,
                    chatAlerts = chatAlerts,
                    marketAlerts = marketAlerts,
                    mediaAutoDownload = mediaAutoDownload,
                    onCurrencyChange = { c -> viewModel.setCurrency(c) },
                    onLanguageChange = { l -> viewModel.setLanguage(l) },
                    onRegionChange = { r -> viewModel.setRegion(r) },
                    onThemeModeChange = { mode -> viewModel.setThemeMode(mode) },
                    onToggleNotifications = { n -> viewModel.toggleNotifications(n) },
                    onToggleChatAlerts = { a -> viewModel.toggleChatAlerts(a) },
                    onToggleMarketAlerts = { m -> viewModel.toggleMarketAlerts(m) },
                    onMediaDownloadChange = { d -> viewModel.setMediaAutoDownload(d) },
                    onTogglePrivacy = { setting -> viewModel.togglePrivacySetting(setting) },
                    onEditProfileClick = { viewModel.toggleEditProfileDialog(true) },
                    onResetOnboarding = {
                        viewModel.logoutAndReset()
                    },
                    onDeleteAccount = {
                        viewModel.deleteAccount()
                    },
                    isBackingUp = isBackingUp,
                    isRestoring = isRestoring,
                    backupStatusMessage = backupStatusMessage,
                    onBackupNow = {
                        viewModel.triggerChatBackup { _, _ -> }
                    },
                    onRestoreNow = {
                        viewModel.triggerChatRestore { _, _ -> }
                    },
                    onDismissBackupStatus = {
                        viewModel.clearBackupStatusMessage()
                    },
                    onBack = { viewModel.toggleSettingsScreen(false) }
                )
            }

            if (showEditProfileDialog) {
                val profileSyncStatus by viewModel.profileSyncStatus.collectAsStateWithLifecycle()
                EditProfileDialog(
                    user = currentUser,
                    profileSyncStatus = profileSyncStatus,
                    onSaveProfile = { name, phone, loc, bio, avatar, bytes, accType, bName, bCat, bAddr, bHours ->
                        viewModel.updateProfile(name, phone, loc, bio, avatar, bytes, accType, bName, bCat, bAddr, bHours)
                    },
                    onDismiss = {
                        viewModel.resetProfileSyncStatus()
                        viewModel.toggleEditProfileDialog(false)
                    }
                )
            }

            if (showSellerDashboard) {
                SellerDashboardScreen(
                    products = products,
                    orders = orders,
                    userProfile = currentUser,
                    allConversations = conversations,
                    onCreateListing = { viewModel.toggleCreateProductDialog(true) },
                    onRespondToReview = { orderId, response -> viewModel.respondToOrderReview(orderId, response) },
                    onUpdateOrderStatus = { orderId, status -> viewModel.updateOrderStatus(orderId, status) },
                    onRefresh = { viewModel.refreshSellerDashboard() },
                    onSelectConversation = { convId ->
                        viewModel.openConversation(convId)
                        viewModel.toggleSellerDashboard(false)
                    },
                    onBack = { viewModel.toggleSellerDashboard(false) }
                )
            }

            if (showMyOrders) {
                MyOrdersScreen(
                    orders = orders,
                    userId = currentUser?.userId,
                    onSubmitReview = { order, rating, comment -> viewModel.submitOrderReview(order, rating, comment) },
                    onTrackOrder = { order -> 
                        viewModel.refreshBuyerOrders()
                        viewModel.toggleOrderTracking(true, order)
                    },
                    onBack = { viewModel.toggleMyOrders(false) }
                )
            }
            activeConversationId?.let { convId ->
                val activeConv = conversations.firstOrNull { it.conversationId == convId }
                val activeMessages by viewModel.getMessagesForConversation(convId).collectAsStateWithLifecycle(emptyList())

                LaunchedEffect(convId, activeMessages) {
                    if (activeMessages.any { !it.isOutgoing && it.status != "READ" }) {
                        viewModel.openConversation(convId)
                    }
                }

                ChatDetailScreen(
                    conversation = activeConv,
                    messages = activeMessages,
                    products = products,
                    orders = orders,
                    currentUser = currentUser,
                    onSendMessage = { text, mediaUrl, mediaType -> viewModel.sendMessage(convId, text, mediaUrl, mediaType) },
                    onToggleReaction = { msgId, emoji -> viewModel.toggleMessageReaction(msgId, emoji) },
                    onStartCall = { name, phone, isVideo -> viewModel.startCall(name, phone, isVideo) },
                    onUpdateGroupMembers = { id, members, admins, count -> viewModel.updateGroupMembers(id, members, admins, count) },
                    onUpdateGroupDetails = { id, title, desc -> viewModel.updateGroupDetails(id, title, desc) },
                    onOrderClick = { order -> viewModel.toggleOrderTracking(true, order) },
                    onTypingStatusChanged = { isTyping -> viewModel.sendTypingStatus(convId, isTyping) },
                    onBack = { viewModel.closeConversation() }
                )
            }

            val activeOrder by viewModel.activeOrder.collectAsStateWithLifecycle()

            if (showOrderTrackingScreen) {
                activeOrder?.let { order ->
                    OrderHandlingScreen(
                        order = orders.find { it.orderId == order.orderId } ?: order,
                        onBack = { viewModel.toggleOrderTracking(false) }
                    )
                }
            }

            selectedProduct?.let { product ->
                ProductDetailScreen(
                    product = product,
                    onAddToCart = { qty -> viewModel.addToCart(product, qty) },
                    onPlaceOrder = { qty, address, payment, notes ->
                        viewModel.placeOrder(product, qty, address, payment, notes)
                    },
                    onChatSeller = { viewModel.startProductInquiry(product) },
                    onOpenMyOrders = { viewModel.toggleMyOrders(true) },
                    onToggleFavorite = { viewModel.toggleProductFavorite(product) },
                    onBack = { viewModel.closeProductDetail() }
                )
            }

            selectedStory?.let { story ->
                StoryViewerDialog(
                    story = story,
                    onReply = { reply ->
                        viewModel.sendMessage("conv_1", "Replying to story: '$reply'")
                    },
                    onDismiss = { viewModel.closeStory() }
                )
            }

            if (showCreateProduct) {
                CreateListingDialog(
                    onCreateProduct = { title, desc, price, cat, loc, imageUrls, condition, stockCount ->
                        viewModel.createProduct(title, desc, price, cat, loc, imageUrls, condition, stockCount)
                    },
                    onDismiss = { viewModel.toggleCreateProductDialog(false) }
                )
            }

            if (showCreateStory) {
                CreateStoryDialog(
                    onPostStory = { caption -> viewModel.postStory(caption) },
                    onDismiss = { viewModel.toggleCreateStoryDialog(false) }
                )
            }

            if (showCreateGroup) {
                com.example.ui.screens.chat.CreateGroupDialog(
                    friendRequests = friendRequests,
                    onCreateGroup = { title, desc, friends, phones ->
                        viewModel.createGroupConversation(title, desc, friends, phones)
                    },
                    onDismiss = { viewModel.toggleCreateGroupDialog(false) }
                )
            }

            if (showFriendRequests) {
                FriendRequestsDialog(
                    requests = friendRequests,
                    onRespond = { reqId, status -> viewModel.respondFriendRequest(reqId, status) },
                    onDismiss = { viewModel.toggleFriendRequestsDialog(false) }
                )
            }

            if (showAddFriend) {
                AddFriendDialog(
                    onSendRequest = { phone, name -> viewModel.sendFriendRequest(phone, name) },
                    onDismiss = { viewModel.toggleAddFriendDialog(false) }
                )
            }

            if (showYagaFriends) {
                YagaFriendsScreen(
                    friendRequests = friendRequests,
                    conversations = conversations,
                    onSearchUsers = { query -> viewModel.searchUsers(query) },
                    onSyncContacts = { contacts -> viewModel.syncContacts(contacts) },
                    onSendFriendRequest = { phone, name -> viewModel.sendFriendRequest(phone, name) },
                    onRespondRequest = { reqId, status -> viewModel.respondFriendRequest(reqId, status) },
                    onOpenChat = { id ->
                        viewModel.toggleYagaFriendsPage(false)
                        viewModel.openConversation(id)
                    },
                    onBack = { viewModel.toggleYagaFriendsPage(false) }
                )
            }

            if (showCallLogs) {
                CallLogsScreen(
                    callLogs = callLogs,
                    onStartCall = { name, phone, isVideo -> viewModel.startCall(name, phone, isVideo) },
                    onClearCallLogs = { viewModel.clearCallLogs() },
                    onTriggerSimulatedIncomingCall = { viewModel.triggerSimulatedIncomingCall() },
                    onBack = { viewModel.toggleCallLogsPage(false) }
                )
            }

            val remoteVideoFrame by viewModel.remoteVideoFrame.collectAsStateWithLifecycle()

            activeCall?.let { call ->
                ActiveCallScreen(
                    call = call,
                    onAcceptCall = { viewModel.acceptIncomingCall() },
                    onEndCall = { viewModel.endActiveCall() },
                    onVideoFrame = { viewModel.sendVideoFrame(it) },
                    remoteVideoFrame = remoteVideoFrame
                )
            }
        }
    }
}
}
}
