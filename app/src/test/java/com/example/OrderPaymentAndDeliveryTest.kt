package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.entity.OrderEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.UserEntity
import com.example.data.repository.YagaRepository
import com.example.ui.components.OrderCheckoutDialog
import com.example.ui.screens.chat.OrderHandlingScreen
import com.example.ui.screens.profile.MyOrdersScreen
import com.example.ui.theme.YagaIsokoTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OrderPaymentAndDeliveryTest {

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
        db.close()
    }

    private fun sampleProduct(stock: Int = 4, available: Boolean = true) = ProductEntity(
        productId = "prod_test_1",
        sellerId = "usr_seller_1",
        sellerName = "Gitega Crafts",
        sellerPhone = "+25771000222",
        title = "Handwoven Burundi Basket",
        description = "Traditional woven agaseke basket",
        price = 35000.0,
        currency = "BIF",
        category = "Fashion & Crafts",
        location = "Gitega",
        condition = "New",
        stockCount = stock,
        isAvailable = available
    )

    @Test
    fun `placeOrder validates stock, marks sold out at 0, and cancellation restores stock`() = runBlocking {
        val buyer = UserEntity(
            userId = "usr_buyer_1",
            name = "Aline N.",
            phone = "+25779111222",
            isOnboarded = true
        )
        db.userDao().insertUser(buyer)

        val outOfStock = sampleProduct(stock = 0, available = false)
        db.productDao().insertProduct(outOfStock)
        repository.placeOrder(outOfStock, quantity = 1)
        assertTrue(db.orderDao().getAllOrdersDirect().isEmpty())

        val inStock = sampleProduct(stock = 2, available = true)
        db.productDao().insertProduct(inStock)
        repository.placeOrder(
            product = inStock,
            quantity = 2,
            deliveryAddress = "Bujumbura Mairie — Rohero (Express Same-Day: 5,000 F)",
            paymentMethod = "Lumicash Mobile Money (+25779111222 • Ref: LC-101)",
            notes = "Call at main gate",
            orderId = "ord_test_101"
        )

        val afterOrderProd = db.productDao().getProductById("prod_test_1")
        assertNotNull(afterOrderProd)
        assertEquals(0, afterOrderProd?.stockCount)
        assertFalse(afterOrderProd?.isAvailable ?: true)

        val placedOrder = db.orderDao().getOrderById("ord_test_101")
        assertNotNull(placedOrder)
        assertEquals("PENDING", placedOrder?.status)
        assertEquals(2, placedOrder?.quantity)

        repository.updateOrderStatus("ord_test_101", "CANCELLED")
        val cancelledOrder = db.orderDao().getOrderById("ord_test_101")
        assertEquals("CANCELLED", cancelledOrder?.status)

        val restoredProd = db.productDao().getProductById("prod_test_1")
        assertEquals(2, restoredProd?.stockCount)
        assertTrue(restoredProd?.isAvailable ?: false)

        val orderChatMessages = db.messageDao().getMessagesForConversation("conv_order_prod_test_1_usr_buyer_1").first()
        assertTrue(orderChatMessages.any { it.text.contains("CANCELLED") })
    }

    @Test
    fun `order lifecycle updates chat and submitOrderReview updates product rating`() = runBlocking {
        val buyer = UserEntity(
            userId = "usr_buyer_2",
            name = "Claude",
            phone = "+25779222333",
            isOnboarded = true
        )
        db.userDao().insertUser(buyer)
        val prod = sampleProduct(stock = 5).copy(rating = 3.0f, reviewCount = 1)
        db.productDao().insertProduct(prod)

        repository.placeOrder(prod, quantity = 1, orderId = "ord_life_1")
        repository.updateOrderStatus("ord_life_1", "CONFIRMED")
        repository.updateOrderStatus("ord_life_1", "SHIPPED")
        repository.updateOrderStatus("ord_life_1", "DELIVERED")

        val deliveredOrder = db.orderDao().getOrderById("ord_life_1")
        assertEquals("DELIVERED", deliveredOrder?.status)

        val chatMsgs = db.messageDao().getMessagesForConversation("conv_order_prod_test_1_usr_buyer_2").first()
        assertTrue(chatMsgs.any { it.text.contains("CONFIRMED") })
        assertTrue(chatMsgs.any { it.text.contains("DISPATCHED") })
        assertTrue(chatMsgs.any { it.text.contains("DELIVERED") })

        repository.submitOrderReview("ord_life_1", 5, "Fast delivery and spotless quality!")
        val reviewedOrder = db.orderDao().getOrderById("ord_life_1")
        assertEquals(5, reviewedOrder?.rating)
        assertEquals("Fast delivery and spotless quality!", reviewedOrder?.reviewComment)

        val updatedProduct = db.productDao().getProductById("prod_test_1")
        assertEquals(5.0f, updatedProduct?.rating ?: 0f, 0.01f)
    }

    @Test
    fun `OrderCheckoutDialog validates Lumicash phone and submits Express delivery`() {
        var capturedQty = 0
        var capturedAddress = ""
        var capturedPayment = ""
        var capturedNotes = ""

        composeTestRule.setContent {
            YagaIsokoTheme {
                OrderCheckoutDialog(
                    product = sampleProduct(stock = 4),
                    onDismiss = {},
                    onConfirmOrder = { qty, addr, pay, notes ->
                        capturedQty = qty
                        capturedAddress = addr
                        capturedPayment = pay
                        capturedNotes = notes
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        // No broken "Dimmed" badges should remain
        composeTestRule.onNodeWithText("Dimmed").assertDoesNotExist()
        composeTestRule.onNodeWithText("Lumicash Mobile Money").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Ecocash Mobile Money").performScrollTo().assertIsDisplayed()

        // Select Express delivery and Lumicash
        composeTestRule.onNodeWithTag("delivery_method_express").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("checkout_street_input").performScrollTo().performTextInput("Rohero II, Av. Uprona")
        composeTestRule.onNodeWithTag("payment_option_lumicash").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Confirm without phone -> validation error shown
        composeTestRule.onNodeWithTag("confirm_order_now_button").performClick()
        composeTestRule.onNodeWithTag("checkout_validation_error").performScrollTo().assertIsDisplayed()
        assertEquals(0, capturedQty)

        // Enter valid Burundian Lumicash phone and confirm
        composeTestRule.onNodeWithTag("checkout_momo_phone_input").performScrollTo().performTextInput("+25779444555")
        composeTestRule.onNodeWithTag("confirm_order_now_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, capturedQty)
        assertTrue(capturedAddress.contains("Rohero II, Av. Uprona"))
        assertTrue(capturedAddress.contains("Express Same-Day"))
        assertTrue(capturedPayment.contains("Lumicash Mobile Money"))
        assertTrue(capturedPayment.contains("+25779444555"))
        composeTestRule.onNodeWithText("Order Placed Successfully").assertIsDisplayed()
    }

    @Test
    fun `OrderHandlingScreen shows buyer and seller delivery actions properly`() {
        var latestStatus = ""
        val shippedOrder = OrderEntity(
            orderId = "ord_shipped_99",
            productId = "prod_test_1",
            productTitle = "Handwoven Burundi Basket",
            productPrice = 35000.0,
            buyerId = "usr_buyer_99",
            buyerName = "Marie",
            buyerPhone = "+25779888999",
            sellerId = "usr_seller_99",
            sellerName = "Gitega Crafts",
            quantity = 1,
            deliveryAddress = "Bujumbura Mairie — Rohero",
            paymentMethod = "Ecocash Mobile Money",
            status = "SHIPPED"
        )

        composeTestRule.setContent {
            YagaIsokoTheme {
                OrderHandlingScreen(
                    order = shippedOrder,
                    currentUserId = "usr_buyer_99",
                    onUpdateStatus = { _, status -> latestStatus = status },
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Bujumbura Mairie — Rohero").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Ecocash Mobile Money").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("buyer_confirm_delivery_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals("DELIVERED", latestStatus)
    }

    @Test
    fun `MyOrdersScreen filters orders and supports buyer delivery confirmation`() {
        var updatedOrderStatus: Pair<String, String>? = null
        val orders = listOf(
            OrderEntity(
                orderId = "ord_active_1",
                productId = "prod_1",
                productTitle = "Coffee Beans 1kg",
                productPrice = 25000.0,
                buyerId = "usr_buyer_1",
                sellerId = "usr_seller_1",
                sellerName = "Kayanza Farm",
                quantity = 1,
                deliveryAddress = "Bujumbura Mairie",
                paymentMethod = "Lumicash Mobile Money",
                status = "SHIPPED"
            ),
            OrderEntity(
                orderId = "ord_cancelled_2",
                productId = "prod_2",
                productTitle = "Clay Vase",
                productPrice = 15000.0,
                buyerId = "usr_buyer_1",
                sellerId = "usr_seller_2",
                sellerName = "Gitega Studio",
                quantity = 1,
                deliveryAddress = "Gitega City",
                paymentMethod = "Pay on Delivery (COD)",
                status = "CANCELLED"
            )
        )

        composeTestRule.setContent {
            YagaIsokoTheme {
                MyOrdersScreen(
                    orders = orders,
                    userId = "usr_buyer_1",
                    onSubmitReview = { _, _, _ -> },
                    onTrackOrder = {},
                    onUpdateOrderStatus = { id, status -> updatedOrderStatus = id to status },
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("my_order_card_ord_active_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("orders_filter_cancelled").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("my_order_card_ord_cancelled_2").assertIsDisplayed()
        composeTestRule.onNodeWithTag("my_order_card_ord_active_1").assertDoesNotExist()

        composeTestRule.onNodeWithTag("orders_filter_active").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirm_received_button_ord_active_1").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals("ord_active_1" to "DELIVERED", updatedOrderStatus)
    }

    @Test
    fun `OrderCheckoutDialog calculates multi-currency bucket total and BCB validation`() {
        var confirmedCount = 0
        var lastAddress = ""
        var lastPayment = ""
        val usdItem = sampleProduct(stock = 3).copy(
            productId = "prod_usd_1",
            title = "Solar Power Bank",
            price = 10.0,
            currency = "USD",
            location = "Gitega"
        )
        val bifItem = sampleProduct(stock = 5).copy(
            productId = "prod_bif_2",
            title = "Organic Honey 500g",
            price = 15000.0,
            currency = "BIF",
            sellerId = "usr_seller_2",
            sellerName = "Kayanza Bee Co.",
            location = "Kayanza"
        )

        composeTestRule.setContent {
            YagaIsokoTheme {
                OrderCheckoutDialog(
                    product = usdItem,
                    bucketItems = listOf(usdItem to 1, bifItem to 2),
                    preferredCurrency = "BIF",
                    onDismiss = {},
                    onConfirmOrder = { _, addr, pay, _ ->
                        confirmedCount++
                        lastAddress = addr
                        lastPayment = pay
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        // 10 USD (29,000 BIF) + 2*15,000 BIF (30,000 BIF) + 2,000 Standard = 61,000 BIF
        composeTestRule.onNodeWithText("Bucket Checkout (3 items)").assertIsDisplayed()
        composeTestRule.onNodeWithText("61,000 BIF").performScrollTo().assertIsDisplayed()

        // Select Self-Pickup -> delivery fee becomes 0 -> total 59,000 BIF
        composeTestRule.onNodeWithTag("delivery_method_pickup").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("checkout_total_amount").performScrollTo().assertTextEquals("59,000 BIF")

        // Select BCB Bank Transfer and validate empty reference error
        composeTestRule.onNodeWithTag("payment_option_bcb").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("confirm_order_now_button").performClick()
        composeTestRule.onNodeWithTag("checkout_validation_error").performScrollTo().assertIsDisplayed()
        assertEquals(0, confirmedCount)

        // Enter BCB slip reference and submit
        composeTestRule.onNodeWithTag("checkout_bank_ref_input").performScrollTo().performTextInput("BCB-2026-991")
        composeTestRule.onNodeWithTag("confirm_order_now_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, confirmedCount)
        assertTrue(lastAddress.contains("Self-Pickup"))
        assertTrue(lastPayment.contains("BCB-2026-991"))
        composeTestRule.onNodeWithText("Order Placed Successfully").assertIsDisplayed()
    }
}
