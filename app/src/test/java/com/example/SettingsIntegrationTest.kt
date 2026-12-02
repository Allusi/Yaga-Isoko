package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.AppSettingsStore
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.MessageEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.UserEntity
import com.example.data.repository.YagaRepository
import com.example.ui.components.OrderCheckoutDialog
import com.example.ui.screens.chat.MessageBubble
import com.example.ui.screens.marketplace.MarketplaceScreen
import com.example.ui.screens.profile.ProfileScreen
import com.example.ui.screens.profile.SettingsScreen
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalMediaAutoDownloadPolicy
import com.example.ui.theme.YagaIsokoTheme
import com.example.ui.theme.stringsForLanguage
import com.example.util.CurrencyFormatter
import com.example.util.NetworkAndCacheHelper
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SettingsIntegrationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: YagaRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(AppSettingsStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = YagaRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `appSettingsStore persists all nine settings across instances and clearAll resets defaults`() {
        val store1 = AppSettingsStore(context)
        store1.themeMode = "DARK"
        store1.currency = "USD"
        store1.language = "Kirundi (Iruni)"
        store1.region = "Gitega"
        store1.notificationsEnabled = false
        store1.chatAlerts = false
        store1.marketAlerts = false
        store1.mediaAutoDownload = "Never"
        store1.autoBackupWifiOnly = false

        val store2 = AppSettingsStore(context)
        assertEquals("DARK", store2.themeMode)
        assertEquals("USD", store2.currency)
        assertEquals("Kirundi (Iruni)", store2.language)
        assertEquals("Gitega", store2.region)
        assertFalse(store2.notificationsEnabled)
        assertFalse(store2.chatAlerts)
        assertFalse(store2.marketAlerts)
        assertEquals("Never", store2.mediaAutoDownload)
        assertFalse(store2.autoBackupWifiOnly)

        store2.clearAll()

        val store3 = AppSettingsStore(context)
        assertEquals(AppSettingsStore.DEFAULT_THEME_MODE, store3.themeMode)
        assertEquals(AppSettingsStore.DEFAULT_CURRENCY, store3.currency)
        assertEquals(AppSettingsStore.DEFAULT_LANGUAGE, store3.language)
        assertEquals(AppSettingsStore.DEFAULT_REGION, store3.region)
        assertTrue(store3.notificationsEnabled)
        assertTrue(store3.chatAlerts)
        assertTrue(store3.marketAlerts)
        assertEquals(AppSettingsStore.DEFAULT_MEDIA_AUTO_DOWNLOAD, store3.mediaAutoDownload)
        assertTrue(store3.autoBackupWifiOnly)
    }

    @Test
    fun `currencyFormatter converts and formats BIF USD and EUR accurately`() {
        val bifFormatted = CurrencyFormatter.formatPrice(29000.0, targetCurrency = "BIF", sourceCurrency = "BIF")
        assertEquals("29,000 BIF", bifFormatted)

        val usdFormatted = CurrencyFormatter.formatPrice(29000.0, targetCurrency = "USD", sourceCurrency = "BIF")
        assertEquals("$10.00 USD", usdFormatted)

        val eurFormatted = CurrencyFormatter.formatPrice(31500.0, targetCurrency = "EUR", sourceCurrency = "BIF")
        assertEquals("€10.00 EUR", eurFormatted)

        val usdToBif = CurrencyFormatter.convert(10.0, sourceCurrency = "USD", targetCurrency = "BIF")
        assertEquals(29000.0, usdToBif, 0.01)
    }

    @Test
    fun `networkAndCacheHelper measures clears cache and enforces media download policies`() {
        val tempFile = File(context.cacheDir, "test_cached_image.tmp")
        tempFile.writeBytes(ByteArray(4096) { 1 })

        val measuredBefore = NetworkAndCacheHelper.getAppCacheSizeBytes(context)
        assertTrue(measuredBefore >= 4096L)

        val freed = NetworkAndCacheHelper.clearAppCache(context)
        assertTrue(freed >= 4096L)
        assertFalse(tempFile.exists())
        assertEquals(0L, NetworkAndCacheHelper.getAppCacheSizeBytes(context))

        val remoteUrl = "https://example.com/photo.jpg"
        assertFalse(NetworkAndCacheHelper.shouldAutoDownloadMedia(context, remoteUrl, "Never"))
        assertTrue(NetworkAndCacheHelper.shouldAutoDownloadMedia(context, remoteUrl, "Mobile Data + Wi-Fi"))
        // Local file URIs always load regardless of policy
        assertTrue(NetworkAndCacheHelper.shouldAutoDownloadMedia(context, "/data/local/photo.jpg", "Never"))
    }

    @Test
    fun `repository enforces read receipts and contact sync privacy flags`() = runBlocking {
        val disabledPrivacyUser = UserEntity(
            userId = "usr_privacy_1",
            name = "Jean",
            phone = "+25779000111",
            allowReadReceipts = false,
            allowContactSync = false,
            isOnboarded = true
        )
        db.userDao().insertUser(disabledPrivacyUser)
        db.conversationDao().insertConversation(
            ConversationEntity(
                conversationId = "conv_priv_1",
                participantId = "usr_other",
                participantName = "Other",
                participantPhone = "+25779000222",
                unreadCount = 3
            )
        )

        val syncedWhenBlocked = repository.syncContacts(listOf("+25779000222"))
        assertTrue(syncedWhenBlocked.isEmpty())

        val readReceiptsSent = repository.markConversationRead("conv_priv_1")
        assertFalse(readReceiptsSent)

        // Enabling allowReadReceipts allows remote read-receipt broadcast
        db.userDao().updateUser(disabledPrivacyUser.copy(allowReadReceipts = true))
        val readReceiptsAllowed = repository.markConversationRead("conv_priv_1")
        assertTrue(readReceiptsAllowed)
    }

    @Test
    fun `settingsScreen displays cache size triggers clear and password reset and localizes labels`() {
        var cacheCleared = false
        var wifiBackupEnabled = true
        var resetCalled = false

        val user = UserEntity(
            userId = "usr_settings_99",
            name = "Nadia K.",
            email = "nadia@yaga.bi",
            phone = "+25779123456",
            location = "Gitega",
            isOnboarded = true
        )

        composeTestRule.setContent {
            YagaIsokoTheme(darkTheme = true) {
                CompositionLocalProvider(LocalAppStrings provides stringsForLanguage("French (Français)")) {
                    SettingsScreen(
                        user = user,
                        currency = "USD",
                        language = "French (Français)",
                        region = "Gitega",
                        themeMode = "DARK",
                        notificationsEnabled = true,
                        chatAlerts = true,
                        marketAlerts = true,
                        mediaAutoDownload = "Wi-Fi Only",
                        onCurrencyChange = {},
                        onLanguageChange = {},
                        onRegionChange = {},
                        onThemeModeChange = {},
                        onToggleNotifications = {},
                        onToggleChatAlerts = {},
                        onToggleMarketAlerts = {},
                        onMediaDownloadChange = {},
                        onTogglePrivacy = {},
                        onEditProfileClick = {},
                        onResetOnboarding = {},
                        autoBackupWifiOnly = wifiBackupEnabled,
                        onToggleAutoBackupWifiOnly = { wifiBackupEnabled = it },
                        cacheSizeBytes = 2048L * 1024L,
                        onClearCache = { cacheCleared = true },
                        onSendPasswordReset = { cb ->
                            resetCalled = true
                            cb(true, "Password reset email sent to nadia@yaga.bi.")
                        },
                        onBack = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Localized French Settings title and cache size display
        composeTestRule.onNodeWithText("Paramètres et Préférences").assertIsDisplayed()
        composeTestRule.onNodeWithText("Temporary files: 2.0 MB").performScrollTo().assertIsDisplayed()

        // Clear cache dialog & confirmation callback
        composeTestRule.onNodeWithTag("settings_clear_cache_row").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_clear_cache_confirm_btn").performClick()
        composeTestRule.waitForIdle()
        assertTrue(cacheCleared)

        // Password & Security modal -> dynamic UID copy + real password reset callback
        composeTestRule.onNodeWithText("Password & Security").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Email: nadia@yaga.bi").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("security_copy_uid_btn").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("security_reset_password_btn").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertTrue(resetCalled)
        composeTestRule.onNodeWithTag("security_reset_result_banner").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Password reset email sent to nadia@yaga.bi.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `marketplace and checkout reflect currency and region and messageBubble respects media policy`() {
        val gitegaProduct = ProductEntity(
            productId = "prod_gitega_1",
            sellerId = "seller_1",
            sellerName = "Gitega Electronics",
            sellerPhone = "+25771000111",
            title = "Solar Power Bank",
            description = "Fast charging solar bank",
            price = 58000.0,
            currency = "BIF",
            category = "Electronics",
            location = "Gitega",
            stockCount = 5,
            isAvailable = true
        )
        val bujumburaProduct = ProductEntity(
            productId = "prod_buja_2",
            sellerId = "seller_2",
            sellerName = "Buja Shop",
            sellerPhone = "+25771000222",
            title = "Coffee Beans 1kg",
            description = "Roasted Kayanza blend",
            price = 29000.0,
            currency = "BIF",
            category = "Food & Grocery",
            location = "Bujumbura",
            stockCount = 8,
            isAvailable = true
        )

        composeTestRule.setContent {
            YagaIsokoTheme {
                MarketplaceScreen(
                    products = listOf(gitegaProduct, bujumburaProduct),
                    searchQuery = "",
                    selectedCategory = "ALL",
                    onSearchQueryChange = {},
                    onCategorySelect = {},
                    onProductSelect = {},
                    onCreateListing = {},
                    preferredCurrency = "USD",
                    preferredRegion = "Gitega"
                )
            }
        }
        composeTestRule.waitForIdle()

        // Prices converted from BIF to USD (58,000 BIF = $20.00 USD)
        composeTestRule.onNodeWithTag("isoko_feed_list")
            .performScrollToNode(hasText("$20.00 USD"))
        composeTestRule.onNodeWithText("$20.00 USD").assertIsDisplayed()

        // Scroll back to filter bar and activate region filter for Gitega
        composeTestRule.onNodeWithTag("isoko_feed_list")
            .performScrollToNode(hasTestTag("region_filter_chip"))
        composeTestRule.onNodeWithTag("region_filter_chip").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("isoko_feed_list")
            .performScrollToNode(hasTestTag("product_card_prod_gitega_1"))
        composeTestRule.onNodeWithTag("product_card_prod_gitega_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("product_card_prod_buja_2").assertDoesNotExist()
    }

    @Test
    fun `messageBubble gates remote image under Never policy until user taps to load`() {
        val incomingImageMsg = MessageEntity(
            messageId = "msg_img_never_1",
            conversationId = "conv_1",
            senderId = "usr_friend_55",
            text = "",
            mediaUrl = "https://cdn.example.com/item.jpg",
            mediaType = "IMAGE",
            isOutgoing = false
        )

        composeTestRule.setContent {
            YagaIsokoTheme {
                CompositionLocalProvider(LocalMediaAutoDownloadPolicy provides "Never") {
                    MessageBubble(
                        message = incomingImageMsg,
                        currentUserId = "usr_self_101",
                        onImageClick = {},
                        mediaAutoDownload = "Never"
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("manual_media_download_prompt_msg_img_never_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("chat_message_image").assertDoesNotExist()

        composeTestRule.onNodeWithTag("manual_media_download_prompt_msg_img_never_1").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("chat_message_image").assertIsDisplayed()
    }

    @Test
    fun `checkoutDialog defaults province to preferredRegion and formats currency`() {
        val product = ProductEntity(
            productId = "prod_chk_1",
            sellerId = "seller_1",
            sellerName = "Gitega Crafts",
            sellerPhone = "+25771000111",
            title = "Agaseke Basket",
            description = "Handcrafted basket",
            price = 29000.0,
            currency = "BIF",
            category = "Fashion & Crafts",
            location = "Gitega",
            stockCount = 4,
            isAvailable = true
        )

        composeTestRule.setContent {
            YagaIsokoTheme {
                OrderCheckoutDialog(
                    product = product,
                    preferredCurrency = "USD",
                    defaultRegion = "Ngozi",
                    onDismiss = {},
                    onConfirmOrder = { _, _, _, _ -> }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Subtotal formatted in USD ($10.00 USD) and default region Ngozi pre-selected in destination section
        composeTestRule.onNodeWithText("$10.00 USD").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("checkout_street_input").performScrollTo()
        composeTestRule.onNodeWithText("Ngozi").assertIsDisplayed()
    }

    @Test
    fun `profileScreen qr modal renders and shares profile link without crashing`() {
        val user = UserEntity(
            userId = "usr_prof_1",
            name = "Eric N.",
            phone = "+25779555666",
            location = "Ngozi",
            isOnboarded = true
        )

        composeTestRule.setContent {
            YagaIsokoTheme {
                ProfileScreen(
                    user = user,
                    onTogglePrivacy = {},
                    onOpenEditProfile = {},
                    onOpenSettings = {},
                    onOpenSellerDashboard = {},
                    onOpenMarketplaceListings = {},
                    onOpenMyOrders = {},
                    onResetOnboarding = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("header_qr_code_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("share_profile_link_button").assertIsDisplayed().performClick()
    }

    @Test
    fun `unanswered outgoing call bubble shows No answer and single SENT tick instead of READ`() {
        val outgoingCallMsg = MessageEntity(
            messageId = "msg_call_offline_1",
            conversationId = "conv_1",
            senderId = "usr_self_101",
            text = "Voice Call (No answer)",
            mediaType = "CALL",
            status = "SENT",
            isOutgoing = true
        )

        composeTestRule.setContent {
            YagaIsokoTheme {
                MessageBubble(
                    message = outgoingCallMsg,
                    currentUserId = "usr_self_101",
                    onImageClick = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Voice Call (No answer)").assertIsDisplayed()
        composeTestRule.onNodeWithText("No answer").assertIsDisplayed()
        composeTestRule.onNodeWithTag("message_status_sent").assertIsDisplayed()
        composeTestRule.onNodeWithTag("message_status_read").assertDoesNotExist()
    }
}
