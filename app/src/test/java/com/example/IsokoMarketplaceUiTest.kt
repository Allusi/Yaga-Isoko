package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.data.local.entity.ProductEntity
import com.example.ui.screens.marketplace.MarketplaceScreen
import com.example.ui.theme.YagaIsokoTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IsokoMarketplaceUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleProducts(): List<ProductEntity> = listOf(
        ProductEntity(
            productId = "prod_1",
            sellerId = "seller_1",
            sellerName = "Kayanza Coffee Co.",
            sellerPhone = "+25779000111",
            title = "Kayanza AA Roasted Coffee 1kg",
            description = "Freshly harvested highland Arabica beans",
            price = 28000.0,
            currency = "BIF",
            category = "Food & Grocery",
            location = "Bujumbura",
            condition = "New",
            stockCount = 12,
            rating = 4.9f,
            isAvailable = true,
            isVerifiedSeller = true
        ),
        ProductEntity(
            productId = "prod_2",
            sellerId = "seller_2",
            sellerName = "Ngozi Tech",
            sellerPhone = "+25779000222",
            title = "Wireless Earbuds Pro",
            description = "Noise cancelling Bluetooth earbuds",
            price = 45000.0,
            currency = "BIF",
            category = "Electronics",
            location = "Gitega",
            condition = "New",
            stockCount = 2,
            rating = 4.7f,
            isAvailable = true,
            isVerifiedSeller = false
        )
    )

    @Test
    fun `isoko removes banner and live stream UI and renders clean controls`() {
        var createListingClicked = false
        var ordersClicked = false

        composeTestRule.setContent {
            YagaIsokoTheme {
                MarketplaceScreen(
                    products = sampleProducts(),
                    searchQuery = "",
                    selectedCategory = "ALL",
                    onSearchQueryChange = {},
                    onCategorySelect = {},
                    onProductSelect = {},
                    onCreateListing = { createListingClicked = true },
                    onOpenMyOrders = { ordersClicked = true },
                    onOpenInquiries = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Banner & Live UI must not exist
        composeTestRule.onNodeWithTag("live_stream_header_button").assertDoesNotExist()
        composeTestRule.onNodeWithText("ZERO COMMISSION COMMERCE").assertDoesNotExist()
        composeTestRule.onNodeWithText("ISOKO LIVE STREAMING").assertDoesNotExist()
        composeTestRule.onNodeWithText("LIVE").assertDoesNotExist()

        // Clean Isoko UI elements must be displayed
        composeTestRule.onNodeWithText("Isoko").assertIsDisplayed()
        composeTestRule.onNodeWithTag("isoko_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("open_filter_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("toggle_view_mode_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("my_orders_header_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("inquiries_inbox_header_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("shopping_bucket_header_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sell_item_fab").assertIsDisplayed()

        // Grid cards displayed
        composeTestRule.onNodeWithTag("isoko_feed_list").performScrollToNode(hasTestTag("product_card_prod_1"))
        composeTestRule.onNodeWithTag("product_card_prod_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("product_card_prod_2").assertIsDisplayed()

        // Switch to List View
        composeTestRule.onNodeWithTag("isoko_feed_list").performScrollToNode(hasTestTag("toggle_view_mode_button"))
        composeTestRule.onNodeWithTag("toggle_view_mode_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("isoko_feed_list").performScrollToNode(hasTestTag("product_card_list_prod_1"))
        composeTestRule.onNodeWithTag("product_card_list_prod_1").assertIsDisplayed()

        // Click Sell FAB & Orders Header
        composeTestRule.onNodeWithTag("sell_item_fab").performClick()
        composeTestRule.onNodeWithTag("my_orders_header_button").performClick()
        composeTestRule.waitForIdle()

        assertTrue(createListingClicked)
        assertTrue(ordersClicked)
    }

    @Test
    fun `isoko displays top sellers, top products, and opens seller storefront sheet`() {
        var inquiredProductId: String? = null

        composeTestRule.setContent {
            YagaIsokoTheme {
                MarketplaceScreen(
                    products = sampleProducts(),
                    searchQuery = "",
                    selectedCategory = "ALL",
                    onSearchQueryChange = {},
                    onCategorySelect = {},
                    onProductSelect = {},
                    onCreateListing = {},
                    onInquireProduct = { inquiredProductId = it.productId }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("isoko_feed_list").performScrollToNode(hasTestTag("top_sellers_section"))
        composeTestRule.onNodeWithTag("top_sellers_section").assertIsDisplayed()
        composeTestRule.onNodeWithText("Top Sellers").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_seller_card_seller_1").assertIsDisplayed()

        composeTestRule.onNodeWithTag("isoko_feed_list").performScrollToNode(hasTestTag("top_products_section"))
        composeTestRule.onNodeWithTag("top_products_section").assertIsDisplayed()
        composeTestRule.onNodeWithText("Top Products").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_product_card_prod_1").assertIsDisplayed()

        // Tap top seller -> opens storefront modal sheet
        composeTestRule.onNodeWithTag("isoko_feed_list").performScrollToNode(hasTestTag("top_seller_card_seller_1"))
        composeTestRule.onNodeWithTag("top_seller_card_seller_1").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("seller_storefront_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithText("Storefront Catalog").assertIsDisplayed()
        composeTestRule.onNodeWithText("Chat Seller").performClick()
        composeTestRule.waitForIdle()

        assertTrue(inquiredProductId == "prod_1")
    }
}
