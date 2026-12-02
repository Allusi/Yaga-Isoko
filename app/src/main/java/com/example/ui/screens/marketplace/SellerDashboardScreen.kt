package com.example.ui.screens.marketplace

import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.OrderEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.UserEntity
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.OnlineGreen

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SellerDashboardScreen(
    products: List<ProductEntity>,
    orders: List<OrderEntity>,
    userProfile: UserEntity?,
    allConversations: List<ConversationEntity>,
    onCreateListing: () -> Unit,
    onEditProduct: (ProductEntity) -> Unit,
    onQuickUpdateStock: ((ProductEntity, Int, Boolean) -> Unit)? = null,
    onEditShopProfile: (() -> Unit)? = null,
    onRespondToReview: (orderId: String, response: String) -> Unit,
    onUpdateOrderStatus: (orderId: String, status: String) -> Unit,
    onOrderClick: (OrderEntity) -> Unit,
    onRefresh: () -> Unit,
    onSelectConversation: (conversationId: String) -> Unit,
    onChatWithOrderBuyer: (OrderEntity) -> Unit = { order ->
        onSelectConversation("conv_order_${order.productId}_${order.buyerId}")
    },
    preferredCurrency: String = "BIF",
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val sellerId = userProfile?.userId ?: ""
    val myProducts = remember(products, sellerId) { products.filter { it.sellerId == sellerId } }
    val myOrders = remember(orders, sellerId) { orders.filter { it.sellerId == sellerId } }
    val myReviews = remember(myOrders) { myOrders.filter { it.rating != null } }

    var selectedTab by remember { mutableIntStateOf(0) }
    var isRefreshing by remember { mutableStateOf(false) }
    var showAnalyticsDialog by remember { mutableStateOf(false) }
    var orderStatusFilter by remember { mutableStateOf("ALL") }
    var orderSearchQuery by remember { mutableStateOf("") }
    var listingStockFilter by remember { mutableStateOf("ALL") }
    var listingSearchQuery by remember { mutableStateOf("") }
    var reviewFilter by remember { mutableStateOf("ALL") }

    val responseDrafts = remember { mutableStateMapOf<String, String>() }

    val infiniteTransition = rememberInfiniteTransition(label = "refresh")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    LaunchedEffect(sellerId) {
        if (sellerId.isNotEmpty()) {
            isRefreshing = true
            onRefresh()
            isRefreshing = false
        }
    }

    val activeRevenueOrders = remember(myOrders) {
        myOrders.filter { it.status == "DELIVERED" || it.status == "CONFIRMED" || it.status == "SHIPPED" }
    }
    val totalRevenueBif = remember(activeRevenueOrders, myProducts) {
        computeOrdersRevenueBif(activeRevenueOrders, myProducts)
    }
    val deliveredRevenueBif = remember(myOrders, myProducts) {
        computeOrdersRevenueBif(myOrders.filter { it.status == "DELIVERED" }, myProducts)
    }
    val pendingRevenueBif = remember(myOrders, myProducts) {
        computeOrdersRevenueBif(myOrders.filter { it.status == "PENDING" }, myProducts)
    }
    val pendingOrdersCount = remember(myOrders) { myOrders.count { it.status == "PENDING" } }
    val lowStockCount = remember(myProducts) { myProducts.count { it.stockCount in 1..4 && it.isAvailable } }
    val outOfStockCount = remember(myProducts) { myProducts.count { it.stockCount == 0 || !it.isAvailable } }
    val unrepliedReviewsCount = remember(myReviews) { myReviews.count { it.sellerResponse.isNullOrBlank() } }

    val avgRating: Double? = remember(myReviews) {
        if (myReviews.isNotEmpty()) myReviews.mapNotNull { it.rating }.average() else null
    }

    val sellerChats = remember(allConversations, myProducts, sellerId) {
        val myProductIds = myProducts.map { it.productId }.toSet()
        allConversations.filter { conv ->
            val id = conv.conversationId
            val matchesOwnProduct = myProductIds.any { pId -> id.contains(pId) }
            val isOwnBuyerInquiry = sellerId.isNotBlank() &&
                (id.startsWith("shop_inquiry_") || id.startsWith("conv_order_")) &&
                id.endsWith("_$sellerId")
            matchesOwnProduct || ((id.startsWith("conv_order_") || id.startsWith("shop_inquiry_")) && !isOwnBuyerInquiry)
        }
    }

    val filteredOrders = remember(myOrders, orderStatusFilter, orderSearchQuery) {
        myOrders.filter { order ->
            val matchesFilter = when (orderStatusFilter) {
                "ALL" -> true
                else -> order.status == orderStatusFilter
            }
            val matchesSearch = orderSearchQuery.isBlank() ||
                order.productTitle.contains(orderSearchQuery, ignoreCase = true) ||
                order.buyerName.contains(orderSearchQuery, ignoreCase = true) ||
                order.orderId.contains(orderSearchQuery, ignoreCase = true) ||
                order.deliveryAddress.contains(orderSearchQuery, ignoreCase = true)
            matchesFilter && matchesSearch
        }
    }

    val filteredProducts = remember(myProducts, listingSearchQuery, listingStockFilter) {
        myProducts.filter { product ->
            val matchesSearch = listingSearchQuery.isBlank() ||
                product.title.contains(listingSearchQuery, ignoreCase = true) ||
                product.category.contains(listingSearchQuery, ignoreCase = true)
            val matchesFilter = when (listingStockFilter) {
                "ALL" -> true
                "ACTIVE" -> product.isAvailable && product.stockCount > 0
                "LOW_STOCK" -> product.stockCount in 1..4 && product.isAvailable
                "OUT_OF_STOCK" -> product.stockCount == 0 || !product.isAvailable
                else -> true
            }
            matchesSearch && matchesFilter
        }
    }

    val filteredReviews = remember(myReviews, reviewFilter) {
        when (reviewFilter) {
            "NEEDS_REPLY" -> myReviews.filter { it.sellerResponse.isNullOrBlank() }
            "5_STARS" -> myReviews.filter { it.rating == 5 }
            "WITH_COMMENTS" -> myReviews.filter { !it.reviewComment.isNullOrBlank() }
            else -> myReviews
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Seller Hub",
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = EmeraldContainer
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(OnlineGreen)
                                    )
                                    Text(
                                        text = "LIVE STORE",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = EmeraldDark
                                    )
                                }
                            }
                        }
                        Text(
                            text = userProfile?.name ?: "Verified Merchant",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to App")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val shopUrl = "https://isoko.yaga.bi/shop/$sellerId"
                            clipboardManager.setText(AnnotatedString(shopUrl))
                            Toast.makeText(context, "Shop link copied to clipboard!", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share Shop",
                            tint = EmeraldPrimary
                        )
                    }

                    IconButton(
                        onClick = {
                            isRefreshing = true
                            onRefresh()
                            isRefreshing = false
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            modifier = if (isRefreshing) Modifier.rotate(rotation) else Modifier
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        floatingActionButton = {
            if (selectedTab == 1) {
                ExtendedFloatingActionButton(
                    onClick = onCreateListing,
                    containerColor = GoldAccent,
                    contentColor = Color.Black,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("List New Item", fontWeight = FontWeight.Bold) },
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                    modifier = Modifier.testTag("seller_list_new_item_fab")
                )
            }
        },
        modifier = modifier
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
                .testTag("seller_hub_feed"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 88.dp)
        ) {
            item(key = "hero_command") {
                MerchantHeroCommandCard(
                    totalRevenueBif = totalRevenueBif,
                    completedOrdersCount = activeRevenueOrders.size,
                    totalOrdersCount = myOrders.size,
                    pendingOrdersCount = pendingOrdersCount,
                    avgRating = avgRating,
                    reviewsCount = myReviews.size,
                    activeProductsCount = myProducts.count { it.isAvailable && it.stockCount > 0 },
                    totalProductsCount = myProducts.size,
                    lowStockCount = lowStockCount,
                    preferredCurrency = preferredCurrency,
                    onOpenAnalytics = { showAnalyticsDialog = true },
                    onNavigateTab = { tab, filter ->
                        selectedTab = tab
                        when (tab) {
                            0 -> if (filter != null) orderStatusFilter = filter
                            1 -> if (filter != null) listingStockFilter = filter
                        }
                    }
                )
            }

            item(key = "action_alerts") {
                SellerActionAlertsRow(
                    pendingOrdersCount = pendingOrdersCount,
                    lowStockCount = lowStockCount,
                    outOfStockCount = outOfStockCount,
                    unrepliedReviewsCount = unrepliedReviewsCount,
                    inquiriesCount = sellerChats.size,
                    onCreateListing = onCreateListing,
                    onViewPendingOrders = {
                        selectedTab = 0
                        orderStatusFilter = "PENDING"
                    },
                    onViewLowStock = {
                        selectedTab = 1
                        listingStockFilter = if (lowStockCount > 0) "LOW_STOCK" else "OUT_OF_STOCK"
                    },
                    onViewUnrepliedReviews = {
                        selectedTab = 2
                        reviewFilter = "NEEDS_REPLY"
                    },
                    onViewInquiries = { selectedTab = 3 },
                    onViewShopProfile = { selectedTab = 4 }
                )
            }

            stickyHeader(key = "seller_tabs") {
                Surface(color = MaterialTheme.colorScheme.background) {
                    ScrollableTabRow(
                        selectedTabIndex = selectedTab,
                        edgePadding = 16.dp,
                        containerColor = MaterialTheme.colorScheme.background,
                        contentColor = EmeraldPrimary,
                        divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)) }
                    ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            modifier = Modifier.testTag("seller_tab_orders"),
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("Orders (${myOrders.size})", fontWeight = FontWeight.SemiBold)
                                    if (pendingOrdersCount > 0) {
                                        Surface(shape = CircleShape, color = Color(0xFFEF4444)) {
                                            Text(
                                                text = "$pendingOrdersCount",
                                                color = Color.White,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        )

                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            modifier = Modifier.testTag("seller_tab_listings"),
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("Listings (${myProducts.size})", fontWeight = FontWeight.SemiBold)
                                    if (lowStockCount > 0) {
                                        Surface(shape = CircleShape, color = GoldAccent) {
                                            Text(
                                                text = "$lowStockCount",
                                                color = Color.Black,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        )

                        Tab(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            modifier = Modifier.testTag("seller_tab_reviews"),
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("Reviews (${myReviews.size})", fontWeight = FontWeight.SemiBold)
                                    if (unrepliedReviewsCount > 0) {
                                        Surface(shape = CircleShape, color = Color(0xFF3B82F6)) {
                                            Text(
                                                text = "$unrepliedReviewsCount",
                                                color = Color.White,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        )

                        Tab(
                            selected = selectedTab == 3,
                            onClick = { selectedTab = 3 },
                            modifier = Modifier.testTag("seller_tab_inquiries"),
                            text = { Text("Inquiries (${sellerChats.size})", fontWeight = FontWeight.SemiBold) }
                        )

                        Tab(
                            selected = selectedTab == 4,
                            onClick = { selectedTab = 4 },
                            modifier = Modifier.testTag("seller_tab_profile"),
                            text = { Text("Shop Profile", fontWeight = FontWeight.SemiBold) }
                        )
                    }
                }
            }

            when (selectedTab) {
                0 -> ordersTabItems(
                    orders = myOrders,
                    filteredOrders = filteredOrders,
                    products = myProducts,
                    searchQuery = orderSearchQuery,
                    onSearchQueryChange = { orderSearchQuery = it },
                    selectedFilter = orderStatusFilter,
                    onFilterSelected = { orderStatusFilter = it },
                    onUpdateStatus = { id, status -> onUpdateOrderStatus(id, status) },
                    onOrderClick = onOrderClick,
                    onChatWithBuyer = onChatWithOrderBuyer,
                    preferredCurrency = preferredCurrency,
                    context = context
                )
                1 -> listingsTabItems(
                    myProducts = myProducts,
                    filteredProducts = filteredProducts,
                    searchQuery = listingSearchQuery,
                    onSearchQueryChange = { listingSearchQuery = it },
                    stockFilter = listingStockFilter,
                    onStockFilterSelected = { listingStockFilter = it },
                    preferredCurrency = preferredCurrency,
                    onEditProduct = onEditProduct,
                    onQuickUpdateStock = onQuickUpdateStock
                )
                2 -> reviewsTabItems(
                    reviews = myReviews,
                    filteredReviews = filteredReviews,
                    avgRating = avgRating,
                    reviewFilter = reviewFilter,
                    onReviewFilterSelected = { reviewFilter = it },
                    responseDrafts = responseDrafts,
                    onRespondToReview = onRespondToReview
                )
                3 -> chatsTabItems(
                    myProducts = myProducts,
                    sellerChats = sellerChats,
                    onSelectConversation = onSelectConversation
                )
                4 -> shopProfileTabItems(
                    userProfile = userProfile,
                    sellerProductsCount = myProducts.size,
                    completedOrdersCount = activeRevenueOrders.size,
                    avgRating = avgRating,
                    onEditShopProfile = onEditShopProfile
                )
            }
        }
    }

    if (showAnalyticsDialog) {
        MerchantAnalyticsDialog(
            totalRevenueBif = totalRevenueBif,
            deliveredRevenueBif = deliveredRevenueBif,
            pendingRevenueBif = pendingRevenueBif,
            orders = myOrders,
            products = myProducts,
            preferredCurrency = preferredCurrency,
            onDismiss = { showAnalyticsDialog = false }
        )
    }
}
