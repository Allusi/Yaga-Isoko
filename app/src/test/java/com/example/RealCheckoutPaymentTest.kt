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
import com.example.data.PaymentGatewayHealth
import com.example.data.SupabaseConfig
import com.example.data.SupabaseService
import com.example.data.local.AppDatabase
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.UserEntity
import com.example.data.repository.YagaRepository
import com.example.ui.components.OrderCheckoutDialog
import com.example.ui.theme.YagaIsokoTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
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
class RealCheckoutPaymentTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        SupabaseConfig.init(context)
        SupabaseConfig.clearSession()
        SupabaseConfig.setSessionTokens("test-buyer-jwt", "test-refresh-token")
        SupabaseConfig.networkAvailabilityOverrideForTest = true
        SupabaseConfig.resetBackoff()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        SupabaseConfig.clearSession()
        SupabaseConfig.networkAvailabilityOverrideForTest = null
        SupabaseConfig.resetBackoff()
        db.close()
    }

    private fun sampleProduct(stock: Int = 5, sellerId: String = "usr_seller_1") = ProductEntity(
        productId = "prod_real_1",
        sellerId = sellerId,
        sellerName = "Kayanza Coffee Co.",
        sellerPhone = "+25779000111",
        title = "Kayanza AA Coffee Beans",
        description = "Specialty washed Arabica",
        price = 32000.0,
        currency = "BIF",
        category = "Food & Grocery",
        location = "Bujumbura",
        condition = "New",
        stockCount = stock,
        isAvailable = stock > 0
    )

    private fun mockClient(
        recordedUrls: MutableList<String> = mutableListOf(),
        handler: (okhttp3.Request) -> Pair<Int, String>
    ): OkHttpClient {
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            recordedUrls.add("${req.method} ${req.url}")
            val (code, body) = handler(req)
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code in 200..299) "OK" else "Error")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }
        return OkHttpClient.Builder().addInterceptor(interceptor).build()
    }

    @Test
    fun `placeVerifiedOrder blocks digital payment when gateway is not configured without calling rest orders`() = runBlocking {
        db.userDao().insertUser(
            UserEntity(userId = "usr_buyer_1", name = "Aline", phone = "+25779123456", isOnboarded = true)
        )
        val prod = sampleProduct(stock = 5)
        db.productDao().insertProduct(prod)

        val urls = mutableListOf<String>()
        val client = mockClient(urls) { req ->
            val url = req.url.toString()
            when {
                url.contains("/functions/v1/process-checkout-payment") ->
                    503 to """{"success":false,"verified":false,"code":"PAYMENT_GATEWAY_NOT_CONFIGURED","error":"Live Mobile Money gateway is not configured on the server."}"""
                else -> 404 to "{}"
            }
        }
        val repo = YagaRepository(db, SupabaseService(client))

        val result = repo.placeVerifiedOrder(
            product = prod,
            quantity = 1,
            deliveryMethod = "STANDARD",
            deliveryAddress = "Bujumbura Mairie",
            paymentMethod = "Lumicash Mobile Money",
            paymentProviderId = "LUMICASH",
            payerPhone = "+25779123456"
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("not configured") == true)
        assertTrue(urls.any { it.contains("/functions/v1/process-checkout-payment") })
        assertFalse(urls.any { it.contains("/rest/v1/orders") })
        assertFalse(urls.any { it.contains("/rest/v1/products") })
        assertTrue(db.orderDao().getAllOrdersDirect().isEmpty())
        assertEquals(5, db.productDao().getProductById("prod_real_1")?.stockCount)
    }

    @Test
    fun `placeVerifiedOrder blocks COD cleanly when Edge Function returns 404 without falling back to rest orders`() = runBlocking {
        db.userDao().insertUser(
            UserEntity(userId = "usr_buyer_cod_404", name = "Aline", phone = "+25779123456", isOnboarded = true)
        )
        val prod = sampleProduct(stock = 5)
        db.productDao().insertProduct(prod)

        val urls = mutableListOf<String>()
        val client = mockClient(urls) { 404 to """{"error":"Function not found"}""" }
        val repo = YagaRepository(db, SupabaseService(client))

        val result = repo.placeVerifiedOrder(
            product = prod,
            quantity = 1,
            deliveryMethod = "STANDARD",
            deliveryAddress = "Bujumbura Mairie",
            paymentMethod = "Pay on Delivery (COD)",
            paymentProviderId = "COD"
        )

        assertTrue(result.isFailure)
        assertFalse(urls.any { it.contains("/rest/v1/orders") })
        assertFalse(urls.any { it.contains("/rest/v1/products") })
        assertTrue(db.orderDao().getAllOrdersDirect().isEmpty())

        val health = repo.checkCheckoutSystemHealth()
        assertFalse(health.backendReachable)
        assertFalse(health.edgeFunctionDeployed)
        assertFalse(health.codEnabled)
        assertFalse(urls.any { it.contains("/rest/v1/products") })
    }

    @Test
    fun `placeVerifiedOrder blocks checkout when device is offline`() = runBlocking {
        SupabaseConfig.networkAvailabilityOverrideForTest = false
        db.userDao().insertUser(
            UserEntity(userId = "usr_buyer_offline", name = "Offline Buyer", phone = "+25779123456", isOnboarded = true)
        )
        val prod = sampleProduct(stock = 5)
        db.productDao().insertProduct(prod)

        val urls = mutableListOf<String>()
        val repo = YagaRepository(db, SupabaseService(mockClient(urls) { 200 to "{}" }))
        val result = repo.placeVerifiedOrder(
            product = prod,
            quantity = 1,
            deliveryMethod = "STANDARD",
            deliveryAddress = "Bujumbura Mairie",
            paymentMethod = "Pay on Delivery (COD)",
            paymentProviderId = "COD"
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("Offline") == true)
        assertTrue(urls.isEmpty())
        assertTrue(db.orderDao().getAllOrdersDirect().isEmpty())
        assertEquals(5, db.productDao().getProductById("prod_real_1")?.stockCount)
    }

    @Test
    fun `placeVerifiedOrder blocks self purchase and server insufficient stock`() = runBlocking {
        db.userDao().insertUser(
            UserEntity(userId = "usr_seller_1", name = "Seller Self", phone = "+25779000111", isOnboarded = true)
        )
        val ownProd = sampleProduct(stock = 3, sellerId = "usr_seller_1")
        db.productDao().insertProduct(ownProd)

        val urls = mutableListOf<String>()
        val client = mockClient(urls) { 200 to "{}" }
        val repo = YagaRepository(db, SupabaseService(client))

        val selfResult = repo.placeVerifiedOrder(product = ownProd, quantity = 1)
        assertTrue(selfResult.isFailure)
        assertTrue(selfResult.exceptionOrNull()?.message?.contains("own listing") == true)
        assertFalse(urls.any { it.contains("process-checkout-payment") || it.contains("/rest/v1/orders") || it.contains("/rest/v1/products") })

        db.userDao().clearUsers()
        db.userDao().insertUser(
            UserEntity(userId = "usr_buyer_99", name = "Buyer", phone = "+25779888777", isOnboarded = true)
        )

        val lowStockClient = mockClient(urls) { req ->
            if (req.url.toString().contains("/functions/v1/process-checkout-payment")) {
                409 to """{"success":false,"verified":false,"code":"INSUFFICIENT_STOCK","error":"Only 1 item(s) available in stock on the server."}"""
            } else {
                404 to "{}"
            }
        }
        val lowStockRepo = YagaRepository(db, SupabaseService(lowStockClient))
        val stockResult = lowStockRepo.placeVerifiedOrder(product = ownProd, quantity = 3)
        assertTrue(stockResult.isFailure)
        assertTrue(stockResult.exceptionOrNull()?.message?.contains("Only 1 item(s)") == true)
        assertFalse(urls.any { it.contains("/rest/v1/orders") })
        assertFalse(urls.any { it.contains("/rest/v1/products") })
        assertTrue(db.orderDao().getAllOrdersDirect().isEmpty())
    }

    @Test
    fun `placeVerifiedOrder persists and refreshes auth tokens and updates remaining stock from edge function`() = runBlocking {
        SupabaseConfig.clearSession()
        assertNull(SupabaseConfig.accessToken)

        // Missing both access & refresh token rejects locally before sending anon key
        db.userDao().insertUser(
            UserEntity(userId = "usr_buyer_5", name = "Jean", phone = "+25779555444", isOnboarded = true)
        )
        val prod = sampleProduct(stock = 4)
        db.productDao().insertProduct(prod)

        val noAuthUrls = mutableListOf<String>()
        val noAuthRepo = YagaRepository(db, SupabaseService(mockClient(noAuthUrls) { 200 to "{}" }))
        val unauthResult = noAuthRepo.placeVerifiedOrder(product = prod, quantity = 1)
        assertTrue(unauthResult.isFailure)
        assertTrue(unauthResult.exceptionOrNull()?.message?.contains("session") == true)
        assertFalse(noAuthUrls.any {
            it.contains("process-checkout-payment") ||
                it.contains("/rest/v1/orders") ||
                it.contains("/rest/v1/products") ||
                it.contains("/auth/v1/token")
        })

        // Simulate persisted expired access token + valid refresh token across restart
        SupabaseConfig.setSessionTokens("expired-jwt", "valid-refresh-tok")
        SupabaseConfig.init(context)
        assertEquals("expired-jwt", SupabaseConfig.accessToken)
        assertEquals("valid-refresh-tok", SupabaseConfig.refreshToken)

        val urls = mutableListOf<String>()
        val authHeaders = mutableListOf<String>()
        val client = mockClient(urls) { req ->
            val url = req.url.toString()
            req.header("Authorization")?.let { authHeaders.add(it) }
            when {
                url.contains("/auth/v1/token") ->
                    200 to """{"access_token":"fresh-jwt-token","refresh_token":"fresh-refresh-tok"}"""
                url.contains("/functions/v1/process-checkout-payment") -> {
                    val bearer = req.header("Authorization")
                    if (bearer == "Bearer expired-jwt") {
                        401 to """{"success":false,"verified":false,"code":"INVALID_SESSION","error":"Your session expired."}"""
                    } else {
                        200 to """{"success":true,"verified":true,"orderId":"ord_srv_778899","transactionRef":"pawa-998877","paymentStatus":"SUBMITTED","remainingStock":2,"productPrice":32000,"currency":"BIF"}"""
                    }
                }
                else -> 200 to "{}"
            }
        }
        val repo = YagaRepository(db, SupabaseService(client))

        val result = repo.placeVerifiedOrder(
            product = prod,
            quantity = 2,
            deliveryMethod = "EXPRESS",
            deliveryAddress = "Bujumbura Mairie — Rohero",
            paymentMethod = "Lumicash Mobile Money (+25779555444)",
            paymentProviderId = "LUMICASH",
            payerPhone = "+25779555444"
        )

        assertTrue(result.isSuccess)
        assertEquals("fresh-jwt-token", SupabaseConfig.accessToken)
        assertEquals("fresh-refresh-tok", SupabaseConfig.refreshToken)
        assertTrue(authHeaders.contains("Bearer fresh-jwt-token"))
        assertFalse(urls.any { it.contains("/rest/v1/orders") })
        assertFalse(urls.any { it.contains("/rest/v1/products") })

        val order = result.getOrThrow()
        assertEquals("ord_srv_778899", order.orderId)
        assertTrue(order.paymentMethod.contains("pawa-998877"))
        assertEquals(2, db.productDao().getProductById("prod_real_1")?.stockCount)
        assertEquals(1, db.orderDao().getAllOrdersDirect().size)
        val msgs = db.messageDao().getMessagesForConversation("conv_order_prod_real_1_usr_buyer_5").first()
        assertTrue(msgs.any { it.text.contains("pawa-998877") })
    }

    @Test
    fun `OrderCheckoutDialog blocks digital checkout when gateway is off and allows verified COD`() {
        var submitCount = 0

        composeTestRule.setContent {
            YagaIsokoTheme {
                OrderCheckoutDialog(
                    product = sampleProduct(stock = 3),
                    onDismiss = {},
                    onCheckCheckoutReadiness = {
                        PaymentGatewayHealth(
                            backendReachable = true,
                            edgeFunctionDeployed = true,
                            digitalPaymentsEnabled = false,
                            codEnabled = true,
                            supportedProviders = listOf("COD"),
                            statusMessage = "Order server connected; digital gateway secrets missing."
                        )
                    },
                    onVerifyAndSubmitOrder = { _, _, _, _, providerId, _, _, _ ->
                        submitCount++
                        if (providerId == "COD") {
                            Result.success("#ORD-778899")
                        } else {
                            Result.failure(IllegalStateException("Gateway unavailable"))
                        }
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("checkout_system_status_banner").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Order Server Ready • COD Verified").assertIsDisplayed()

        // Selecting Lumicash should block checkout instead of faking confirmation
        composeTestRule.onNodeWithTag("payment_option_lumicash").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("checkout_momo_phone_input").performScrollTo().performTextInput("+25779444555")
        composeTestRule.onNodeWithTag("confirm_order_now_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("checkout_validation_error").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Order Placed Successfully").assertDoesNotExist()
        assertEquals(0, submitCount)

        // Switching to COD submits via real verification callback and confirms
        composeTestRule.onNodeWithTag("payment_option_pay").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("confirm_order_now_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, submitCount)
        composeTestRule.onNodeWithText("Order Placed Successfully").assertIsDisplayed()
    }

    @Test
    fun `OrderCheckoutDialog blocks COD and digital checkout when process-checkout-payment is not deployed`() {
        var submitCount = 0

        composeTestRule.setContent {
            YagaIsokoTheme {
                OrderCheckoutDialog(
                    product = sampleProduct(stock = 3),
                    onDismiss = {},
                    onCheckCheckoutReadiness = {
                        PaymentGatewayHealth(
                            backendReachable = false,
                            edgeFunctionDeployed = false,
                            digitalPaymentsEnabled = false,
                            codEnabled = false,
                            supportedProviders = emptyList(),
                            statusMessage = "Checkout service (process-checkout-payment) is not deployed yet."
                        )
                    },
                    onVerifyAndSubmitOrder = { _, _, _, _, _, _, _, _ ->
                        submitCount++
                        Result.success("#ORD-SHOULD-NOT-RUN")
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("checkout_system_status_banner").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Checkout Blocked: Server Offline").assertIsDisplayed()

        composeTestRule.onNodeWithTag("confirm_order_now_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("checkout_validation_error").performScrollTo().assertIsDisplayed()
        assertEquals(0, submitCount)
    }
}
