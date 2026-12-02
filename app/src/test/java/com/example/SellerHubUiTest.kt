package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.data.local.entity.OrderEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.UserEntity
import com.example.ui.screens.marketplace.SellerDashboardScreen
import com.example.ui.theme.YagaIsokoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SellerHubUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `SellerDashboardScreen shows hero analytics, confirms order, and adjusts listing stock inline`() {
        val seller = UserEntity(
            userId = "usr_seller_hub",
            name = "Bujumbura Craft Market",
            phone = "+25779001122",
            location = "Bujumbura Mairie",
            verified = true,
            isOnboarded = true
        )
        val products = listOf(
            ProductEntity(
                productId = "p_hub_1",
                sellerId = "usr_seller_hub",
                sellerName = seller.name,
                sellerPhone = seller.phone,
                title = "Agaseke Woven Basket",
                description = "Handwoven traditional basket",
                price = 25000.0,
                currency = "BIF",
                category = "Fashion & Crafts",
                location = "Gitega",
                stockCount = 3,
                isAvailable = true
            )
        )
        val orders = listOf(
            OrderEntity(
                orderId = "ord_hub_pending",
                productId = "p_hub_1",
                productTitle = "Agaseke Woven Basket",
                productPrice = 25000.0,
                buyerId = "usr_buyer_1",
                buyerName = "Jean Bosco",
                buyerPhone = "+25771223344",
                sellerId = "usr_seller_hub",
                sellerName = seller.name,
                quantity = 2,
                deliveryAddress = "Bujumbura Mairie (Express Same-Day: 5,000 F)",
                paymentMethod = "Lumicash Mobile Money (+25771223344 • Ref: LC-88)",
                status = "PENDING"
            ),
            OrderEntity(
                orderId = "ord_hub_delivered",
                productId = "p_hub_1",
                productTitle = "Agaseke Woven Basket",
                productPrice = 25000.0,
                buyerId = "usr_buyer_2",
                buyerName = "Chantal",
                sellerId = "usr_seller_hub",
                sellerName = seller.name,
                quantity = 1,
                deliveryAddress = "Bujumbura Mairie",
                paymentMethod = "Pay on Delivery (COD)",
                status = "DELIVERED"
            )
        )

        var updatedOrderStatus: Pair<String, String>? = null
        var updatedStock: Triple<String, Int, Boolean>? = null

        composeTestRule.setContent {
            YagaIsokoTheme {
                SellerDashboardScreen(
                    products = products,
                    orders = orders,
                    userProfile = seller,
                    allConversations = emptyList(),
                    onCreateListing = {},
                    onEditProduct = {},
                    onQuickUpdateStock = { prod, stock, avail ->
                        updatedStock = Triple(prod.productId, stock, avail)
                    },
                    onEditShopProfile = {},
                    onRespondToReview = { _, _ -> },
                    onUpdateOrderStatus = { id, status -> updatedOrderStatus = id to status },
                    onOrderClick = {},
                    onRefresh = {},
                    onSelectConversation = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Hero merchant revenue card & analytics dialog
        composeTestRule.onNodeWithTag("seller_hub_hero_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("25,000 BIF").assertIsDisplayed()
        composeTestRule.onNodeWithTag("seller_analytics_toggle").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("seller_analytics_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("Fulfillment Rate").assertIsDisplayed()
        composeTestRule.onNodeWithText("Done").performClick()
        composeTestRule.waitForIdle()

        // Confirm pending order
        composeTestRule.onNodeWithTag("seller_hub_feed")
            .performScrollToNode(hasTestTag("seller_confirm_order_ord_hub_pending"))
        composeTestRule.onNodeWithTag("seller_confirm_order_ord_hub_pending")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals("ord_hub_pending" to "CONFIRMED", updatedOrderStatus)

        // Switch to Listings tab and adjust stock inline
        composeTestRule.onNodeWithTag("seller_tab_listings").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("seller_hub_feed")
            .performScrollToNode(hasTestTag("seller_stock_plus_p_hub_1"))
        composeTestRule.onNodeWithTag("seller_stock_plus_p_hub_1")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals(Triple("p_hub_1", 4, true), updatedStock)

        // Pause listing availability inline
        composeTestRule.onNodeWithTag("seller_toggle_available_p_hub_1")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals(Triple("p_hub_1", 3, false), updatedStock)
    }
}
