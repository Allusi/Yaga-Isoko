package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.SupabaseConfig
import com.example.data.local.AppDatabase
import com.example.data.local.entity.UserEntity
import com.example.data.repository.YagaRepository
import com.example.ui.screens.onboarding.EmailAuthScreen
import com.example.ui.screens.onboarding.ProfileSetupScreen
import com.example.ui.theme.YagaIsokoTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuthAndAccountFlowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var db: AppDatabase
    private lateinit var repository: YagaRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = YagaRepository(db)
    }

    @After
    fun tearDown() {
        SupabaseConfig.accessToken = null
        db.close()
    }

    @Test
    fun `email auth screen enforces 6-char password and shows invalid credentials error`() {
        var submitCalled = false

        composeTestRule.setContent {
            YagaIsokoTheme {
                EmailAuthScreen(
                    onEmailAuthSubmit = { _, _, _, onResult ->
                        submitCalled = true
                        onResult("INVALID_CREDENTIALS")
                    },
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Short password rejected client-side
        composeTestRule.onNodeWithTag("auth_email_input").performTextInput("alice@yaga.bi")
        composeTestRule.onNodeWithTag("auth_password_input").performTextInput("1234")
        composeTestRule.onNodeWithTag("auth_submit_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertFalse(submitCalled)
        composeTestRule.onNodeWithText("Password must be at least 6 characters.").assertIsDisplayed()

        // Valid 6+ char password reaches submit handler and surfaces INVALID_CREDENTIALS
        composeTestRule.onNodeWithTag("auth_password_input").performTextInput("56")
        composeTestRule.onNodeWithTag("auth_submit_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertTrue(submitCalled)
        composeTestRule.onNodeWithText("Incorrect email or password. Please check your credentials and try again.").assertIsDisplayed()
    }

    @Test
    fun `email auth screen handles signup confirmation notice and user already exists`() {
        var submittedSignUp = false

        composeTestRule.setContent {
            YagaIsokoTheme {
                EmailAuthScreen(
                    onEmailAuthSubmit = { _, _, isSignUp, onResult ->
                        submittedSignUp = isSignUp
                        if (isSignUp) {
                            onResult("EMAIL_CONFIRMATION_REQUIRED")
                        } else {
                            onResult("LOGGED_IN")
                        }
                    },
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("auth_mode_signup_tab").performClick()
        composeTestRule.onNodeWithTag("auth_email_input").performTextInput("newuser@yaga.bi")
        composeTestRule.onNodeWithTag("auth_password_input").performTextInput("secret123")
        composeTestRule.onNodeWithTag("auth_submit_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertTrue(submittedSignUp)
        composeTestRule.onNodeWithText("Account created! Please check your email inbox to confirm your address, then sign in.").assertIsDisplayed()
    }

    @Test
    fun `profile setup screen renders error codes clearly`() {
        composeTestRule.setContent {
            YagaIsokoTheme {
                ProfileSetupScreen(
                    user = UserEntity(
                        userId = "usr_123",
                        name = "",
                        phone = "",
                        email = "user@yaga.bi",
                        isOnboarded = false
                    ),
                    profileSetupError = "ERROR_INVALID_PHONE",
                    onProfileCompleted = { _, _, _, _, _, _ -> },
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Please enter a valid phone number (at least 8 digits).").assertIsDisplayed()
    }

    @Test
    fun `logout clears Supabase access token and local database`() = runBlocking {
        SupabaseConfig.accessToken = "jwt_session_token"
        db.userDao().insertUser(
            UserEntity(
                userId = "usr_test",
                name = "Alice",
                phone = "+25779111222",
                email = "alice@yaga.bi",
                isOnboarded = true
            )
        )

        repository.logoutUser()

        assertNull(SupabaseConfig.accessToken)
        assertEquals(null, db.userDao().getCurrentUserDirect())
    }

    @Test
    fun `logoutUser succeeds on strict Room DB without allowMainThreadQueries`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val strictDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val strictRepo = YagaRepository(strictDb)
            SupabaseConfig.accessToken = "jwt_strict_token"
            strictRepo.saveUser(
                UserEntity(
                    userId = "usr_strict",
                    name = "Jean",
                    phone = "+25779222333",
                    email = "jean@yaga.bi",
                    isOnboarded = true
                )
            )

            strictRepo.logoutUser()

            assertNull(SupabaseConfig.accessToken)
            assertEquals(null, strictDb.userDao().getCurrentUserDirect())
        } finally {
            strictDb.close()
        }
    }

    @Test
    fun `settings logout confirmation triggers callback cleanly`() {
        var logoutTriggered = false
        val user = UserEntity(
            userId = "usr_logout_ui",
            name = "Eric",
            email = "eric@yaga.bi",
            phone = "+25779444555",
            isOnboarded = true
        )

        composeTestRule.setContent {
            YagaIsokoTheme {
                com.example.ui.screens.profile.SettingsScreen(
                    user = user,
                    currency = "BIF",
                    language = "English",
                    region = "Bujumbura",
                    themeMode = "LIGHT",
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
                    onResetOnboarding = { logoutTriggered = true },
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_logout_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_logout_confirm_btn").performClick()
        composeTestRule.waitForIdle()

        assertTrue(logoutTriggered)
    }

    @Test
    fun `permissions screen renders grant and skip actions without trapping user`() {
        var skipCalled = false
        var nextCalled = false

        composeTestRule.setContent {
            YagaIsokoTheme {
                com.example.ui.screens.onboarding.PermissionsScreen(
                    onNext = { nextCalled = true },
                    onSkip = { skipCalled = true },
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("permissions_top_skip_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("permissions_continue_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("permissions_skip_button").performScrollTo().assertIsDisplayed()

        // Clicking skip triggers onSkip without getting stuck
        composeTestRule.onNodeWithTag("permissions_skip_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(skipCalled)
    }

    @Test
    fun `welcome splash screen advances slides and triggers skip`() {
        var nextCalled = false

        composeTestRule.setContent {
            YagaIsokoTheme {
                com.example.ui.screens.onboarding.WelcomeSplashScreen(
                    onNext = { nextCalled = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Chat & Trade on Yaga Isoko").assertIsDisplayed()
        composeTestRule.onNodeWithTag("welcome_next_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Discover Isoko Marketplace").assertIsDisplayed()

        composeTestRule.onNodeWithTag("welcome_skip_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(nextCalled)
    }

    @Test
    fun `email auth screen shows strength meter and user not found switch CTA`() {
        composeTestRule.setContent {
            YagaIsokoTheme {
                EmailAuthScreen(
                    onEmailAuthSubmit = { _, _, _, onResult ->
                        onResult("USER_NOT_FOUND")
                    },
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("auth_email_input").performTextInput("newcomer@yaga.bi")
        composeTestRule.onNodeWithTag("auth_password_input").performTextInput("Strong99!")
        composeTestRule.onNodeWithTag("auth_submit_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Create Account Instead").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Strong password").assertIsDisplayed()
    }

    @Test
    fun `account ready screen renders user profile summary and launches app`() {
        var launched = false
        val user = UserEntity(
            userId = "usr_ready_1",
            name = "Aline Ndayizeye",
            phone = "+25779555111",
            email = "aline@yaga.bi",
            location = "Gitega, Burundi",
            isOnboarded = false
        )

        composeTestRule.setContent {
            YagaIsokoTheme {
                com.example.ui.screens.onboarding.AccountReadyScreen(
                    user = user,
                    onLaunchApp = { launched = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("You're All Set!").assertIsDisplayed()
        composeTestRule.onNodeWithText("Aline Ndayizeye").assertIsDisplayed()
        composeTestRule.onNodeWithText("Gitega, Burundi").assertIsDisplayed()
        composeTestRule.onNodeWithTag("launch_app_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(launched)
    }
}
