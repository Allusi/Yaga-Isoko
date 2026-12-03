package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.screens.chat.InquiryInboxScreen
import com.example.ui.screens.chat.ChatDetailScreen
import com.example.ui.screens.chat.ChatListScreen
import com.example.ui.screens.chat.YagaFriendsScreen
import com.example.ui.screens.chat.AddFriendDialog
import com.example.ui.screens.chat.FriendRequestsDialog
import com.example.ui.screens.chat.CallLogsScreen
import com.example.ui.screens.chat.ActiveCallScreen
import com.example.ui.screens.chat.OrderHandlingScreen
import com.example.ui.screens.marketplace.CreateListingDialog
import com.example.ui.screens.marketplace.CreateSellerProfileDialog
import com.example.ui.screens.marketplace.EditListingDialog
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
import com.example.ui.screens.updates.UpdatesLocalStore
import com.example.ui.screens.updates.UpdatesScreen
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalMediaAutoDownloadPolicy
import com.example.ui.theme.YagaIsokoTheme
import com.example.ui.theme.stringsForLanguage
import com.example.ui.viewmodel.MainViewModel

@Composable
fun YagaApp(
    viewModel: MainViewModel = viewModel()
) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val onboardingStep by viewModel.onboardingStep.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val sellerProfile by viewModel.sellerProfile.collectAsStateWithLifecycle()
    val friendRequests by viewModel.friendRequests.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val activeStories by viewModel.activeStories.collectAsStateWithLifecycle()
    val appContext = LocalContext.current
    val updatesStore = remember(appContext) { UpdatesLocalStore(appContext) }
    var lovedStoryIds by remember { mutableStateOf(updatesStore.getLovedStoryIds()) }

    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val selectedProduct by viewModel.selectedProduct.collectAsStateWithLifecycle()
    val cartItems by viewModel.cartItems.collectAsStateWithLifecycle()
    val selectedStory by viewModel.selectedStory.collectAsStateWithLifecycle()

    val showCreateProduct by viewModel.showCreateProductDialog.collectAsStateWithLifecycle()
    val showCreateSellerProfile by viewModel.showCreateSellerProfileDialog.collectAsStateWithLifecycle()
    val showCreateStory by viewModel.showCreateStoryDialog.collectAsStateWithLifecycle()
    val showCreateGroup by viewModel.showCreateGroupDialog.collectAsStateWithLifecycle()
    val showYagaAi by viewModel.showYagaAiScreen.collectAsStateWithLifecycle()
    val showFriendRequests by viewModel.showFriendRequestsDialog.collectAsStateWithLifecycle()
    val showAddFriend by viewModel.showAddFriendDialog.collectAsStateWithLifecycle()
    val showYagaFriends by viewModel.showYagaFriendsPage.collectAsStateWithLifecycle()
    val showCallLogs by viewModel.showCallLogsPage.collectAsStateWithLifecycle()
    val activeCall by viewModel.activeCall.collectAsStateWithLifecycle()
    val callLogs by viewModel.callLogs.collectAsStateWithLifecycle()
    val negotiations by viewModel.negotiations.collectAsStateWithLifecycle()

    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()

    val showSettingsScreen by viewModel.showSettingsScreen.collectAsStateWithLifecycle()
    val showSellerDashboard by viewModel.showSellerDashboard.collectAsStateWithLifecycle()
    val editingProduct by viewModel.editingProduct.collectAsStateWithLifecycle()
    val showMyOrders by viewModel.showMyOrders.collectAsStateWithLifecycle()
    val showInquiriesInbox by viewModel.showInquiriesInbox.collectAsStateWithLifecycle()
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
    val autoBackupWifiOnly by viewModel.autoBackupWifiOnly.collectAsStateWithLifecycle()
    val appCacheSizeBytes by viewModel.appCacheSizeBytes.collectAsStateWithLifecycle()

    val isSystemDark = isSystemInDarkTheme()
    val isDarkTheme = when (themeMode) {
        "DARK" -> true
        "SYSTEM" -> isSystemDark
        else -> false // Light theme by default
    }

    YagaIsokoTheme(darkTheme = isDarkTheme) {
        CompositionLocalProvider(
            LocalAppStrings provides stringsForLanguage(language),
            LocalMediaAutoDownloadPolicy provides mediaAutoDownload
        ) {
            val strings = LocalAppStrings.current
            Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            val showOrderTrackingScreen by viewModel.showOrderTrackingScreen.collectAsStateWithLifecycle()
            val isMainAppBackEnabled = onboardingStep >= 5 && (
                activeCall != null ||
                selectedStory != null ||
                showCreateProduct ||
                showCreateSellerProfile ||
                showCreateStory ||
                showCreateGroup ||
                showYagaAi ||
                showFriendRequests ||
                showAddFriend ||
                showEditProfileDialog ||
                showOrderTrackingScreen ||
                activeConversationId != null ||
                selectedProduct != null ||
                showInquiriesInbox ||
                editingProduct != null ||
                showSettingsScreen ||
                showSellerDashboard ||
                showMyOrders ||
                showYagaFriends ||
                showCallLogs ||
                currentTab != 0 ||
                viewModel.hasTabHistory()
            )
            val isBackHandlerEnabled = if (onboardingStep < 5) onboardingStep > 0 else isMainAppBackEnabled

            BackHandler(enabled = isBackHandlerEnabled) {
                if (onboardingStep < 5) {
                    if (onboardingStep > 0) {
                        if (onboardingStep == 2) {
                            viewModel.resetProfileSetupError()
                        }
                        viewModel.setOnboardingStep(onboardingStep - 1)
                    }
                } else {
                    viewModel.handleBackNavigation()
                }
            }

            if (onboardingStep < 5) {
        // Render Onboarding Steps
        Crossfade(targetState = onboardingStep, label = "OnboardingCrossfade") { step ->
            when (step) {
                0 -> WelcomeSplashScreen(onNext = { viewModel.nextOnboardingStep() })
                1 -> EmailAuthScreen(
                    onEmailAuthSubmit = { email, password, isSignUp, onResult ->
                        viewModel.handleEmailAuth(email, password, isSignUp, onResult)
                    },
                    onSendPasswordReset = { email, onResult ->
                        viewModel.sendPasswordResetEmail(email, onResult)
                    },
                    onBack = { viewModel.setOnboardingStep(0) }
                )
                2 -> ProfileSetupScreen(
                    user = currentUser,
                    profileSetupError = profileSetupError,
                    onResetError = { viewModel.resetProfileSetupError() },
                    onProfileCompleted = { name, phone, location, bio, avatarUrl, imageBytes ->
                        viewModel.validateAndSaveOnboardingProfile(
                            name = name,
                            phone = phone,
                            location = location,
                            bio = bio,
                            avatarUrl = avatarUrl,
                            imageBytes = imageBytes,
                            onSuccess = {
                                viewModel.nextOnboardingStep()
                            }
                        )
                    },
                    onBack = { 
                        viewModel.resetProfileSetupError()
                        viewModel.setOnboardingStep(1) 
                    }
                )
                3 -> PermissionsScreen(
                    onNext = { viewModel.nextOnboardingStep() },
                    onSkip = { viewModel.completeOnboarding() },
                    onBack = { viewModel.setOnboardingStep(2) }
                )
                4 -> AccountReadyScreen(
                    user = currentUser,
                    onLaunchApp = { viewModel.completeOnboarding() }
                )
            }
        }
    } else {
        // Render Main Application Container
        Box(modifier = Modifier.fillMaxSize()) {
            val yagaUnreadBadgeCount = remember(conversations, friendRequests) {
                val unreadChats = conversations.count {
                    it.unreadCount > 0 &&
                        !it.conversationId.startsWith("conv_order_") &&
                        !it.conversationId.startsWith("shop_inquiry_")
                }
                val pendingReqs = friendRequests.count { !it.isOutgoing && it.status == "PENDING" }
                unreadChats + pendingReqs
            }
            val isokoCartBadgeCount = remember(cartItems) { cartItems.sumOf { it.second } }

            Scaffold(
                bottomBar = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                        )
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            NavigationBarItem(
                                selected = currentTab == 0,
                                onClick = { viewModel.selectTab(0) },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (yagaUnreadBadgeCount > 0) {
                                                Badge(
                                                    containerColor = EmeraldPrimary,
                                                    contentColor = Color.White
                                                ) {
                                                    Text(
                                                        text = if (yagaUnreadBadgeCount > 99) "99+" else "$yagaUnreadBadgeCount",
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            if (currentTab == 0) Icons.Default.ChatBubble else Icons.Outlined.ChatBubbleOutline,
                                            contentDescription = strings.tabYaga
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        strings.tabYaga,
                                        fontWeight = if (currentTab == 0) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = EmeraldPrimary,
                                    selectedTextColor = EmeraldPrimary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    indicatorColor = EmeraldPrimary.copy(alpha = 0.14f)
                                ),
                                modifier = Modifier.testTag("tab_yaga_chat")
                            )

                            NavigationBarItem(
                                selected = currentTab == 1,
                                onClick = { viewModel.selectTab(1) },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (isokoCartBadgeCount > 0) {
                                                Badge(
                                                    containerColor = GoldAccent,
                                                    contentColor = Color.Black
                                                ) {
                                                    Text(
                                                        text = if (isokoCartBadgeCount > 99) "99+" else "$isokoCartBadgeCount",
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            if (currentTab == 1) Icons.Default.ShoppingBag else Icons.Outlined.ShoppingBag,
                                            contentDescription = strings.tabIsoko
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        strings.tabIsoko,
                                        fontWeight = if (currentTab == 1) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = GoldAccent,
                                    selectedTextColor = GoldAccent,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    indicatorColor = GoldAccent.copy(alpha = 0.15f)
                                ),
                                modifier = Modifier.testTag("tab_isoko_marketplace")
                            )

                            NavigationBarItem(
                                selected = currentTab == 2,
                                onClick = { viewModel.selectTab(2) },
                                icon = {
                                    Icon(
                                        if (currentTab == 2) Icons.Default.Groups else Icons.Outlined.Groups,
                                        contentDescription = strings.tabUpdates
                                    )
                                },
                                label = {
                                    Text(
                                        strings.tabUpdates,
                                        fontWeight = if (currentTab == 2) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = EmeraldPrimary,
                                    selectedTextColor = EmeraldPrimary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    indicatorColor = EmeraldPrimary.copy(alpha = 0.14f)
                                ),
                                modifier = Modifier.testTag("tab_updates_feed")
                            )

                            NavigationBarItem(
                                selected = currentTab == 3,
                                onClick = { viewModel.selectTab(3) },
                                icon = {
                                    Icon(
                                        if (currentTab == 3) Icons.Default.Person else Icons.Outlined.PersonOutline,
                                        contentDescription = strings.tabProfile
                                    )
                                },
                                label = {
                                    Text(
                                        strings.tabProfile,
                                        fontWeight = if (currentTab == 3) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = EmeraldPrimary,
                                    selectedTextColor = EmeraldPrimary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    indicatorColor = EmeraldPrimary.copy(alpha = 0.14f)
                                ),
                                modifier = Modifier.testTag("tab_profile_settings")
                            )
                        }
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
                            onOpenYagaAiClick = { viewModel.toggleYagaAiScreen(true) },
                            onTogglePin = { id -> viewModel.togglePinConversation(id) },
                            onToggleUnread = { id -> viewModel.toggleUnreadConversation(id) },
                            onDeleteConversation = { id -> viewModel.deleteConversation(id) },
                            onClearChat = { id -> viewModel.clearChat(id) },
                            onRefreshPresence = { viewModel.refreshPresence() }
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
                            onPlaceBucketOrders = { items, addr, pay, notes -> viewModel.placeBucketOrders(items, addr, pay, notes) },
                            onCheckCheckoutReadiness = { viewModel.checkCheckoutReadiness() },
                            onVerifyAndSubmitOrder = { prod, qty, delivMethod, addr, pay, providerId, payerPhone, paymentRef, notes ->
                                viewModel.placeVerifiedOrder(
                                    product = prod,
                                    quantity = qty,
                                    deliveryMethod = delivMethod,
                                    deliveryAddress = addr,
                                    paymentMethod = pay,
                                    paymentProviderId = providerId,
                                    payerPhone = payerPhone,
                                    paymentReference = paymentRef,
                                    notes = notes
                                )
                            },
                            onVerifyAndSubmitBucketOrders = { items, delivMethod, addr, pay, providerId, payerPhone, paymentRef, notes ->
                                viewModel.placeVerifiedBucketOrders(
                                    items = items,
                                    deliveryMethod = delivMethod,
                                    deliveryAddress = addr,
                                    paymentMethod = pay,
                                    paymentProviderId = providerId,
                                    payerPhone = payerPhone,
                                    paymentReference = paymentRef,
                                    notes = notes
                                )
                            },
                            onOpenMyOrders = {
                                viewModel.refreshBuyerOrders()
                                viewModel.toggleMyOrders(true)
                            },
                            onOpenInquiries = { viewModel.toggleInquiriesInbox(true) },
                            cartItems = cartItems,
                            onAddToCart = { prod, qty -> viewModel.addToCart(prod, qty) },
                            onUpdateCartQuantity = { prodId, qty -> viewModel.updateCartQuantity(prodId, qty) },
                            onRemoveFromCart = { prodId -> viewModel.removeFromCart(prodId) },
                            onClearCart = { viewModel.clearCart() },
                            preferredCurrency = currency,
                            preferredRegion = region,
                            currentUser = currentUser,
                            sellerProfile = sellerProfile,
                            onOpenCreateSellerProfile = { viewModel.toggleCreateSellerProfileDialog(true) },
                            onOpenSellerDashboard = { viewModel.toggleSellerDashboard(true) }
                        )

                        2 -> UpdatesScreen(
                            stories = activeStories,
                            currentUser = currentUser,
                            onOpenStory = { story ->
                                updatesStore.markStoryViewed(story.storyId)
                                viewModel.openStory(story)
                            },
                            onCreateStory = { viewModel.toggleCreateStoryDialog(true) },
                            onReplyToStory = { story, reply -> viewModel.replyToStory(story, reply) },
                            lovedStoryIdsOverride = lovedStoryIds,
                            onToggleLoveStoryOverride = { storyId ->
                                lovedStoryIds = updatesStore.toggleLoveStory(storyId)
                            }
                        )

                        3 -> ProfileScreen(
                            user = currentUser,
                            sellerProfile = sellerProfile,
                            onTogglePrivacy = { setting -> viewModel.togglePrivacySetting(setting) },
                            onOpenEditProfile = { viewModel.toggleEditProfileDialog(true) },
                            onOpenSettings = { viewModel.toggleSettingsScreen(true) },
                            onOpenSellerDashboard = { viewModel.toggleSellerDashboard(true) },
                            onOpenCreateSellerProfile = { viewModel.toggleCreateSellerProfileDialog(true) },
                            onOpenMarketplaceListings = { viewModel.selectTab(1) },
                            onOpenMyOrders = {
                                viewModel.refreshBuyerOrders()
                                viewModel.toggleMyOrders(true)
                            },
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
                    autoBackupWifiOnly = autoBackupWifiOnly,
                    cacheSizeBytes = appCacheSizeBytes,
                    onToggleAutoBackupWifiOnly = { enabled ->
                        viewModel.setAutoBackupWifiOnly(enabled)
                    },
                    onClearCache = {
                        viewModel.clearAppCache()
                    },
                    onSendPasswordReset = { cb ->
                        viewModel.sendPasswordResetEmail(cb)
                    },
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
                    onSaveProfile = { name, phone, loc, bio, avatar, bytes ->
                        viewModel.updateProfile(name, phone, loc, bio, avatar, bytes)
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
                    sellerProfile = sellerProfile,
                    allConversations = conversations,
                    onCreateListing = { viewModel.toggleCreateProductDialog(true) },
                    onEditProduct = { product -> viewModel.setEditingProduct(product) },
                    onQuickUpdateStock = { product, newStock, isAvailable ->
                        viewModel.quickUpdateProductStock(product, newStock, isAvailable)
                    },
                    onEditShopProfile = { viewModel.toggleCreateSellerProfileDialog(true) },
                    onRespondToReview = { orderId, response -> viewModel.respondToOrderReview(orderId, response) },
                    onUpdateOrderStatus = { orderId, status -> viewModel.updateOrderStatus(orderId, status) },
                    onOrderClick = { order -> 
                        viewModel.refreshSellerDashboard()
                        viewModel.toggleOrderTracking(true, order)
                    },
                    onRefresh = { viewModel.refreshSellerDashboard() },
                    onSelectConversation = { convId ->
                        viewModel.openConversation(convId)
                        viewModel.toggleSellerDashboard(false)
                    },
                    onChatWithOrderBuyer = { order ->
                        viewModel.openOrderBuyerChat(order)
                    },
                    preferredCurrency = currency,
                    onOpenCreateSellerProfile = { viewModel.toggleCreateSellerProfileDialog(true) },
                    onBack = { viewModel.toggleSellerDashboard(false) }
                )
            }

            if (showMyOrders) {
                MyOrdersScreen(
                    orders = orders,
                    userId = currentUser?.userId,
                    preferredCurrency = currency,
                    onSubmitReview = { order, rating, comment -> viewModel.submitOrderReview(order, rating, comment) },
                    onTrackOrder = { order ->
                        viewModel.refreshBuyerOrders()
                        viewModel.toggleOrderTracking(true, order)
                    },
                    onUpdateOrderStatus = { id, status -> viewModel.updateOrderStatus(id, status) },
                    onBack = { viewModel.toggleMyOrders(false) }
                )
            }
            activeConversationId?.let { convId ->
                val activeConv = conversations.firstOrNull { it.conversationId == convId }
                val messagesFlow = remember(convId) { viewModel.getMessagesForConversation(convId) }
                val activeMessages by messagesFlow.collectAsStateWithLifecycle(emptyList())

                LaunchedEffect(convId, activeMessages) {
                    if (activeMessages.any { !it.isOutgoing && it.status != "READ" }) {
                        viewModel.markConversationRead(convId)
                    }
                }

                ChatDetailScreen(
                    conversation = activeConv,
                    messages = activeMessages,
                    products = products,
                    orders = orders,
                    currentUser = currentUser,
                    negotiations = negotiations,
                    onSendMessage = { text, mediaUrl, mediaType -> viewModel.sendMessage(convId, text, mediaUrl, mediaType) },
                    onToggleReaction = { msgId, emoji -> viewModel.toggleMessageReaction(msgId, emoji) },
                    onStartCall = { name, phone, isVideo -> viewModel.startCall(name, phone, isVideo) },
                    onUpdateGroupMembers = { id, members, admins, count -> viewModel.updateGroupMembers(id, members, admins, count) },
                    onUpdateGroupDetails = { id, title, desc -> viewModel.updateGroupDetails(id, title, desc) },
                    onOrderClick = { order -> viewModel.toggleOrderTracking(true, order) },
                    onOrderNow = { product -> viewModel.openProductDetail(product) },
                    onPlaceOrder = { prod, qty, addr, pay, notes -> viewModel.placeOrder(prod, qty, addr, pay, notes) },
                    onCheckCheckoutReadiness = { viewModel.checkCheckoutReadiness() },
                    onVerifyAndSubmitOrder = { prod, qty, delivMethod, addr, pay, providerId, payerPhone, paymentRef, notes ->
                        viewModel.placeVerifiedOrder(
                            product = prod,
                            quantity = qty,
                            deliveryMethod = delivMethod,
                            deliveryAddress = addr,
                            paymentMethod = pay,
                            paymentProviderId = providerId,
                            payerPhone = payerPhone,
                            paymentReference = paymentRef,
                            notes = notes
                        )
                    },
                    onUpdateWallpaper = { color, pattern -> viewModel.updateChatWallpaper(color, pattern) },
                    onTypingStatusChanged = { isTyping -> viewModel.sendTypingStatus(convId, isTyping) },
                    onClearChat = { viewModel.clearChat(convId) },
                    onProposeBid = { pId, price -> viewModel.proposeNegotiationBid(pId, price) },
                    onUpdateNegotiationStatus = { negId, status -> viewModel.updateNegotiationStatus(negId, status) },
                    mediaAutoDownload = mediaAutoDownload,
                    allConversations = conversations,
                    friendRequests = friendRequests,
                    preferredCurrency = currency,
                    defaultRegion = region,
                    onOpenConversation = { targetConvId -> viewModel.openConversation(targetConvId) },
                    onBack = { viewModel.closeConversation() }
                )
            }

            val activeOrder by viewModel.activeOrder.collectAsStateWithLifecycle()

            if (showOrderTrackingScreen) {
                activeOrder?.let { order ->
                    OrderHandlingScreen(
                        order = orders.find { it.orderId == order.orderId } ?: order,
                        currentUserId = currentUser?.userId,
                        preferredCurrency = currency,
                        onUpdateStatus = { id, status -> viewModel.updateOrderStatus(id, status) },
                        onBack = { viewModel.toggleOrderTracking(false) }
                    )
                }
            }

            if (showInquiriesInbox) {
                InquiryInboxScreen(
                    conversations = conversations,
                    onOpenChat = { id -> 
                        viewModel.openConversation(id) 
                        viewModel.toggleInquiriesInbox(false)
                    },
                    onBack = { viewModel.toggleInquiriesInbox(false) }
                )
            }

            selectedProduct?.let { product ->
                val currentProduct = products.find { it.productId == product.productId } ?: product
                val productReviews = orders.filter { it.productId == product.productId && it.rating != null }
                val reviewsFlow = remember(product.productId) { viewModel.getProductReviews(product.productId) }
                val dedicatedReviews by reviewsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

                ProductDetailScreen(
                    product = currentProduct,
                    productReviews = productReviews,
                    dedicatedReviews = dedicatedReviews,
                    onSubmitReview = { rating, comment ->
                        viewModel.submitProductReview(currentProduct, rating, comment)
                    },
                    onAddToCart = { qty -> viewModel.addToCart(currentProduct, qty) },
                    onPlaceOrder = { qty, address, payment, notes ->
                        viewModel.placeOrder(currentProduct, qty, address, payment, notes)
                    },
                    onCheckCheckoutReadiness = { viewModel.checkCheckoutReadiness() },
                    onVerifyAndSubmitOrder = { qty, delivMethod, addr, pay, providerId, payerPhone, paymentRef, notes ->
                        viewModel.placeVerifiedOrder(
                            product = currentProduct,
                            quantity = qty,
                            deliveryMethod = delivMethod,
                            deliveryAddress = addr,
                            paymentMethod = pay,
                            paymentProviderId = providerId,
                            payerPhone = payerPhone,
                            paymentReference = paymentRef,
                            notes = notes
                        )
                    },
                    onChatSeller = { viewModel.startProductInquiry(currentProduct) },
                    onOpenMyOrders = {
                        viewModel.refreshBuyerOrders()
                        viewModel.toggleMyOrders(true)
                    },
                    preferredCurrency = currency,
                    defaultRegion = region,
                    onToggleFavorite = { viewModel.toggleProductFavorite(currentProduct) },
                    onBack = { viewModel.closeProductDetail() }
                )
            }

            selectedStory?.let { story ->
                StoryViewerDialog(
                    story = story,
                    allStories = activeStories,
                    lovedStoryIds = lovedStoryIds,
                    onSelectStory = { nextStory ->
                        updatesStore.markStoryViewed(nextStory.storyId)
                        viewModel.openStory(nextStory)
                    },
                    onToggleLoveStory = { storyId ->
                        lovedStoryIds = updatesStore.toggleLoveStory(storyId)
                    },
                    onReply = { targetStory, reply ->
                        viewModel.replyToStory(targetStory, reply)
                    },
                    onDismiss = { viewModel.closeStory() }
                )
            }

            if (showCreateProduct) {
                CreateListingDialog(
                    defaultRegion = region,
                    onCreateProduct = { title, desc, price, cat, loc, imageUrls, condition, stockCount ->
                        viewModel.createProduct(title, desc, price, cat, loc, imageUrls, condition, stockCount)
                    },
                    onDismiss = { viewModel.toggleCreateProductDialog(false) }
                )
            }

            if (showCreateSellerProfile) {
                CreateSellerProfileDialog(
                    existingSellerProfile = sellerProfile,
                    onSaveSellerProfile = { name, cat, addr, hours, phone, bio, logoBytes ->
                        viewModel.createSellerProfile(
                            businessName = name,
                            businessCategory = cat,
                            businessAddress = addr,
                            businessHours = hours,
                            businessPhone = phone,
                            businessBio = bio,
                            storeLogoBytes = logoBytes
                        )
                    },
                    onDismiss = { viewModel.toggleCreateSellerProfileDialog(false) }
                )
            }

            editingProduct?.let { product ->
                EditListingDialog(
                    product = product,
                    onUpdateProduct = { id, title, desc, price, cat, loc, imageUrls, condition, stock, isAvailable ->
                        viewModel.updateProduct(id, title, desc, price, cat, loc, imageUrls, condition, stock, isAvailable)
                    },
                    onDismiss = { viewModel.setEditingProduct(null) }
                )
            }

            if (showCreateStory) {
                CreateStoryDialog(
                    onPostStory = { caption, mediaUri, backdropTheme ->
                        viewModel.postStory(caption, mediaUri, backdropTheme)
                    },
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
                    currentUserId = currentUser?.userId ?: "",
                    currentUserPhone = currentUser?.phone ?: "",
                    allowContactSync = currentUser?.allowContactSync != false,
                    onSearchUsers = { query -> viewModel.searchUsers(query) },
                    onSyncContacts = { contacts -> viewModel.syncContacts(contacts) },
                    onSendFriendRequest = { phone, name -> viewModel.sendFriendRequest(phone, name) },
                    onRespondRequest = { reqId, status -> viewModel.respondFriendRequest(reqId, status) },
                    onCancelRequest = { reqId -> viewModel.cancelSentFriendRequest(reqId) },
                    onOpenChat = { id ->
                        viewModel.toggleYagaFriendsPage(false)
                        viewModel.openConversation(id)
                    },
                    onOpenChatWithUser = { user ->
                        viewModel.openChatWithUser(user)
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

            if (showYagaAi) {
                com.example.ui.screens.chat.YagaAiScreen(
                    onBack = { viewModel.toggleYagaAiScreen(false) }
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
}
