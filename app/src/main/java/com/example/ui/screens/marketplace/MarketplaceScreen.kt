package com.example.ui.screens.marketplace

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.PaymentGatewayHealth
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.SellerProfileEntity
import com.example.data.local.entity.UserEntity
import com.example.data.local.entity.hasActiveStore
import com.example.ui.components.OrderCheckoutDialog
import com.example.ui.theme.*
import com.example.util.CurrencyFormatter
import java.util.Locale

enum class MarketSortOption(val label: String) {
    NEWEST("Newest"),
    PRICE_LOW_HIGH("Price: Low"),
    PRICE_HIGH_LOW("Price: High"),
    HIGHEST_RATED("Top Rated")
}

enum class MarketViewMode {
    GRID,
    LIST
}

data class SellerRankSummary(
    val sellerId: String,
    val sellerName: String,
    val sellerPhone: String,
    val location: String,
    val isVerified: Boolean,
    val averageRating: Float,
    val totalReviews: Int,
    val listingCount: Int,
    val inStockCount: Int,
    val topProduct: ProductEntity,
    val products: List<ProductEntity>
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketplaceScreen(
    products: List<ProductEntity>,
    searchQuery: String,
    selectedCategory: String,
    onSearchQueryChange: (String) -> Unit,
    onCategorySelect: (String) -> Unit,
    onProductSelect: (ProductEntity) -> Unit,
    onCreateListing: () -> Unit,
    onToggleFavorite: ((ProductEntity) -> Unit)? = null,
    onInquireProduct: ((ProductEntity) -> Unit)? = null,
    onPlaceOrder: ((ProductEntity, Int, String, String, String) -> Unit)? = null,
    onPlaceBucketOrders: ((List<Pair<ProductEntity, Int>>, String, String, String) -> Unit)? = null,
    onCheckCheckoutReadiness: (suspend () -> PaymentGatewayHealth)? = null,
    onVerifyAndSubmitOrder: (suspend (
        product: ProductEntity,
        quantity: Int,
        deliveryMethod: String,
        deliveryAddress: String,
        paymentMethod: String,
        paymentProviderId: String,
        payerPhone: String,
        paymentReference: String,
        notes: String
    ) -> Result<String>)? = null,
    onVerifyAndSubmitBucketOrders: (suspend (
        items: List<Pair<ProductEntity, Int>>,
        deliveryMethod: String,
        deliveryAddress: String,
        paymentMethod: String,
        paymentProviderId: String,
        payerPhone: String,
        paymentReference: String,
        notes: String
    ) -> Result<String>)? = null,
    onOpenMyOrders: (() -> Unit)? = null,
    onOpenInquiries: (() -> Unit)? = null,
    cartItems: List<Pair<ProductEntity, Int>> = emptyList(),
    onAddToCart: ((ProductEntity, Int) -> Unit)? = null,
    onUpdateCartQuantity: ((String, Int) -> Unit)? = null,
    onRemoveFromCart: ((String) -> Unit)? = null,
    onClearCart: (() -> Unit)? = null,
    preferredCurrency: String = "BIF",
    preferredRegion: String = "Bujumbura",
    currentUser: UserEntity? = null,
    sellerProfile: SellerProfileEntity? = null,
    onOpenCreateSellerProfile: (() -> Unit)? = null,
    onOpenSellerDashboard: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val hasSellerProfile = remember(sellerProfile) { sellerProfile.hasActiveStore() }
    val categories = listOf(
        "ALL",
        "FAVORITES",
        "Electronics",
        "Fashion & Crafts",
        "Food & Grocery",
        "Home & Electronics",
        "Services",
        "Vehicles"
    )

    var viewMode by remember { mutableStateOf(MarketViewMode.GRID) }
    var currentSort by remember { mutableStateOf(MarketSortOption.NEWEST) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var verifiedOnlyFilter by remember { mutableStateOf(false) }
    var maxPriceFilter by remember { mutableStateOf<Double?>(null) }
    var inStockOnlyFilter by remember { mutableStateOf(false) }
    var recentlyListedFilter by remember { mutableStateOf(false) }
    var regionFilterActive by remember { mutableStateOf(false) }
    var selectedSellerFilter by remember { mutableStateOf<String?>(null) }

    // Modals
    var showShoppingBucketSheet by remember { mutableStateOf(false) }
    var selectedTopSeller by remember { mutableStateOf<SellerRankSummary?>(null) }
    var productToOrderNow by remember { mutableStateOf<ProductEntity?>(null) }
    var checkoutBucketItems by remember { mutableStateOf<List<Pair<ProductEntity, Int>>?>(null) }
    var orderSuccessMessage by remember { mutableStateOf<String?>(null) }

    // Shopping Bucket / Cart state
    val localCartItems = remember { mutableStateListOf<Pair<ProductEntity, Int>>() }
    val activeCartItems = if (onAddToCart != null) cartItems else localCartItems

    val hasActiveFilters = verifiedOnlyFilter ||
        maxPriceFilter != null ||
        inStockOnlyFilter ||
        recentlyListedFilter ||
        regionFilterActive ||
        selectedSellerFilter != null ||
        currentSort != MarketSortOption.NEWEST

    val topSellers = remember(products) {
        products
            .filter { it.sellerName.isNotBlank() }
            .groupBy { it.sellerId.ifBlank { it.sellerName } }
            .mapNotNull { (key, sellerProducts) ->
                val rep = sellerProducts.maxByOrNull { it.rating * 10f + it.reviewCount } ?: return@mapNotNull null
                val avgRating = sellerProducts.map { it.rating.toDouble() }.average().toFloat()
                val totalReviews = sellerProducts.sumOf { it.reviewCount.coerceAtLeast(0) }
                val inStockCount = sellerProducts.count { it.isAvailable && it.stockCount > 0 }
                val isVerified = sellerProducts.any { it.isVerifiedSeller }
                SellerRankSummary(
                    sellerId = key,
                    sellerName = rep.sellerName,
                    sellerPhone = rep.sellerPhone,
                    location = rep.location.ifBlank { "Burundi" },
                    isVerified = isVerified,
                    averageRating = avgRating,
                    totalReviews = totalReviews,
                    listingCount = sellerProducts.size,
                    inStockCount = inStockCount,
                    topProduct = rep,
                    products = sellerProducts.sortedByDescending { it.rating }
                )
            }
            .sortedByDescending { seller ->
                (if (seller.isVerified) 25.0 else 0.0) +
                    seller.averageRating * 12.0 +
                    seller.totalReviews.coerceAtMost(60) * 0.4 +
                    seller.listingCount * 2.5 +
                    if (seller.inStockCount > 0) 10.0 else 0.0
            }
            .take(8)
    }

    val topProducts = remember(products) {
        val available = products.filter { it.isAvailable && it.stockCount > 0 }
        val pool = if (available.isNotEmpty()) available else products
        pool.sortedByDescending { prod ->
            prod.rating * 20f +
                prod.reviewCount.coerceAtMost(60) * 0.6f +
                if (prod.isVerifiedSeller) 6f else 0f
        }.take(8)
    }

    val verifiedSellersCount = remember(topSellers) { topSellers.count { it.isVerified } }
    val inStockTotalCount = remember(products) { products.count { it.isAvailable && it.stockCount > 0 } }

    val filteredProducts = remember(
        products,
        searchQuery,
        selectedCategory,
        currentSort,
        verifiedOnlyFilter,
        maxPriceFilter,
        inStockOnlyFilter,
        recentlyListedFilter,
        regionFilterActive,
        selectedSellerFilter,
        preferredRegion
    ) {
        products.filter { prod ->
            val matchCategory = when (selectedCategory) {
                "ALL" -> true
                "FAVORITES" -> prod.isFavorite
                else -> prod.category.contains(selectedCategory, ignoreCase = true)
            }
            val matchSearch = searchQuery.isBlank() ||
                prod.title.contains(searchQuery, ignoreCase = true) ||
                prod.description.contains(searchQuery, ignoreCase = true) ||
                prod.sellerName.contains(searchQuery, ignoreCase = true) ||
                prod.location.contains(searchQuery, ignoreCase = true)

            val matchVerified = !verifiedOnlyFilter || prod.isVerifiedSeller
            val matchPrice = maxPriceFilter == null || prod.price <= maxPriceFilter!!
            val matchStock = !inStockOnlyFilter || (prod.isAvailable && prod.stockCount > 0)
            val matchRecentlyListed = !recentlyListedFilter ||
                ((System.currentTimeMillis() - prod.createdAt) in 0L..(24 * 60 * 60 * 1000L))
            val matchRegion = !regionFilterActive ||
                preferredRegion.isBlank() ||
                prod.location.contains(preferredRegion, ignoreCase = true)
            val matchSeller = selectedSellerFilter == null ||
                prod.sellerId.ifBlank { prod.sellerName } == selectedSellerFilter

            matchCategory && matchSearch && matchVerified && matchPrice && matchStock && matchRecentlyListed && matchRegion && matchSeller
        }.sortedWith { a, b ->
            when (currentSort) {
                MarketSortOption.NEWEST -> b.createdAt.compareTo(a.createdAt)
                MarketSortOption.PRICE_LOW_HIGH -> a.price.compareTo(b.price)
                MarketSortOption.PRICE_HIGH_LOW -> b.price.compareTo(a.price)
                MarketSortOption.HIGHEST_RATED -> b.rating.compareTo(a.rating)
            }
        }
    }

    val favoritesCount = remember(products) { products.count { it.isFavorite } }
    val cartTotalItems = remember(activeCartItems) { activeCartItems.sumOf { it.second } }

    fun addProductToCart(product: ProductEntity) {
        if (onAddToCart != null) {
            onAddToCart.invoke(product, 1)
        } else {
            val idx = localCartItems.indexOfFirst { it.first.productId == product.productId }
            if (idx >= 0) {
                localCartItems[idx] = localCartItems[idx].copy(second = localCartItems[idx].second + 1)
            } else {
                localCartItems.add(product to 1)
            }
        }
        orderSuccessMessage = "Added '${product.title}' to Shopping Bucket"
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Isoko",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 24.sp,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "MARKET",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.6.sp,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "${products.size} items • ${strings.isokoSubtitle}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    if (hasSellerProfile && onOpenSellerDashboard != null) {
                        IconButton(
                            onClick = onOpenSellerDashboard,
                            modifier = Modifier.testTag("open_seller_hub_header_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Storefront,
                                contentDescription = "Seller Hub",
                                tint = EmeraldPrimary
                            )
                        }
                    }

                    if (onOpenMyOrders != null) {
                        IconButton(
                            onClick = onOpenMyOrders,
                            modifier = Modifier.testTag("my_orders_header_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                                contentDescription = "My Orders",
                                tint = EmeraldPrimary
                            )
                        }
                    }

                    IconButton(
                        onClick = { onOpenInquiries?.invoke() },
                        modifier = Modifier.testTag("inquiries_inbox_header_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Inbox,
                            contentDescription = "Inquiries Inbox",
                            tint = EmeraldPrimary
                        )
                    }

                    IconButton(
                        onClick = { showShoppingBucketSheet = true },
                        modifier = Modifier.testTag("shopping_bucket_header_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (cartTotalItems > 0) {
                                    Badge(containerColor = GoldAccent, contentColor = Color.Black) {
                                        Text(
                                            text = if (cartTotalItems > 99) "99+" else "$cartTotalItems",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.ShoppingBag,
                                contentDescription = "Shopping Bucket",
                                tint = EmeraldPrimary
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            if (hasSellerProfile) {
                ExtendedFloatingActionButton(
                    onClick = onCreateListing,
                    containerColor = EmeraldPrimary,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    icon = { Icon(Icons.Default.AddBusiness, contentDescription = null) },
                    text = { Text("Sell", fontWeight = FontWeight.Bold) },
                    modifier = Modifier.testTag("sell_item_fab")
                )
            }
        },
        modifier = modifier
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val gridColumns = when {
                maxWidth >= 840.dp -> 4
                maxWidth >= 600.dp -> 3
                else -> 2
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("isoko_feed_list"),
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Dedicated Search & Controls Row
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "Search",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = "Search coffee, phones, sellers...",
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    BasicTextField(
                                        value = searchQuery,
                                        onValueChange = onSearchQueryChange,
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        cursorBrush = SolidColor(EmeraldPrimary),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("isoko_search_input")
                                    )
                                }
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onSearchQueryChange("") },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Clear search",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Sort & Filter Button
                        Surface(
                            onClick = { showFilterSheet = true },
                            shape = RoundedCornerShape(14.dp),
                            color = if (hasActiveFilters) EmeraldContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (hasActiveFilters) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("open_filter_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                BadgedBox(
                                    badge = {
                                        if (hasActiveFilters) {
                                            Badge(containerColor = GoldAccent)
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = "Filter & Sort",
                                        tint = if (hasActiveFilters) EmeraldDark else EmeraldPrimary,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                        }

                        // Grid / List Toggle Button
                        Surface(
                            onClick = {
                                viewMode = if (viewMode == MarketViewMode.GRID) MarketViewMode.LIST else MarketViewMode.GRID
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("toggle_view_mode_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (viewMode == MarketViewMode.GRID) Icons.Default.ViewAgenda else Icons.Default.GridView,
                                    contentDescription = "Switch View Mode",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                }

                // Upgraded Marketplace Spotlight Hero Banner
                item {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(EmeraldDark, EmeraldPrimary, Color(0xFF0D9488))
                                    )
                                )
                                .padding(16.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Surface(
                                            color = GoldAccent,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "ISOKO MARKETPLACE",
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.Black,
                                                letterSpacing = 0.5.sp,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Shop Burundi's Top Sellers",
                                            color = Color.White,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "Verified stock, real checkout & direct merchant chat.",
                                            color = Color.White.copy(0.88f),
                                            fontSize = 12.sp
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.White.copy(0.18f),
                                        modifier = Modifier.size(50.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Storefront,
                                                contentDescription = null,
                                                tint = GoldAccent,
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    HeroStatPill(
                                        icon = Icons.Default.Verified,
                                        text = "$verifiedSellersCount Verified Shops",
                                        modifier = Modifier.weight(1f)
                                    )
                                    HeroStatPill(
                                        icon = Icons.Default.Star,
                                        text = "${topProducts.size} Top Picks",
                                        modifier = Modifier.weight(1f)
                                    )
                                    HeroStatPill(
                                        icon = Icons.Default.Inventory2,
                                        text = "$inStockTotalCount In Stock",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                if (!hasSellerProfile && onOpenCreateSellerProfile != null) {
                    item(key = "become_seller_promo_card") {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.2.dp, GoldAccent.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .clickable { onOpenCreateSellerProfile() }
                                .testTag("become_seller_promo_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = GoldAccent.copy(alpha = 0.2f),
                                    modifier = Modifier.size(46.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Storefront,
                                            contentDescription = null,
                                            tint = Color(0xFF92400E),
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "Become an Isoko Seller",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 14.5.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = GoldAccent
                                        ) {
                                            Text(
                                                text = "FREE",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.Black,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Create your Seller Hub profile to unlock the Sell button and manage orders.",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.ArrowForwardIos,
                                    contentDescription = null,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }

                // Category Chips Row with Icons
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(categories) { category ->
                            val isSelected = category == selectedCategory
                            val displayLabel = when (category) {
                                "ALL" -> "All"
                                "FAVORITES" -> "Saved ($favoritesCount)"
                                else -> category
                            }
                            FilterChip(
                                selected = isSelected,
                                onClick = { onCategorySelect(category) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = categoryChipIcon(category),
                                        contentDescription = null,
                                        tint = when {
                                            isSelected -> Color.White
                                            category == "FAVORITES" -> Color(0xFFEF4444)
                                            else -> EmeraldPrimary
                                        },
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = displayLabel,
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldPrimary,
                                    selectedLabelColor = Color.White,
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    labelColor = MaterialTheme.colorScheme.onSurface
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = MaterialTheme.colorScheme.outlineVariant
                                ),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }
                }

                // Scrollable Quick Filter Pills
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selectedSellerFilter != null) {
                            val activeSellerName = topSellers.firstOrNull { it.sellerId == selectedSellerFilter }?.sellerName ?: "Seller"
                            item {
                                InputChip(
                                    selected = true,
                                    onClick = { selectedSellerFilter = null },
                                    label = { Text("Shop: $activeSellerName", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                                    trailingIcon = {
                                        Icon(Icons.Default.Close, contentDescription = "Clear shop filter", modifier = Modifier.size(14.dp))
                                    },
                                    colors = InputChipDefaults.inputChipColors(
                                        selectedContainerColor = EmeraldPrimary,
                                        selectedLabelColor = Color.White,
                                        selectedTrailingIconColor = Color.White
                                    )
                                )
                            }
                        }

                        item {
                            FilterChip(
                                selected = verifiedOnlyFilter,
                                onClick = { verifiedOnlyFilter = !verifiedOnlyFilter },
                                label = { Text("Verified", fontSize = 12.sp) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Verified,
                                        contentDescription = null,
                                        tint = if (verifiedOnlyFilter) EmeraldDark else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldContainer,
                                    selectedLabelColor = EmeraldDark
                                ),
                                shape = RoundedCornerShape(10.dp)
                            )
                        }

                        item {
                            FilterChip(
                                selected = recentlyListedFilter,
                                onClick = { recentlyListedFilter = !recentlyListedFilter },
                                label = {
                                    Text(
                                        text = "New (24h)",
                                        fontSize = 12.sp,
                                        fontWeight = if (recentlyListedFilter) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = if (recentlyListedFilter) Color(0xFFFF3D00) else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFFFF3D00).copy(alpha = 0.14f),
                                    selectedLabelColor = Color(0xFFC2410C)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("recently_listed_filter_chip")
                            )
                        }

                        item {
                            FilterChip(
                                selected = regionFilterActive,
                                onClick = { regionFilterActive = !regionFilterActive },
                                label = { Text("${strings.nearRegionChipPrefix} $preferredRegion", fontSize = 12.sp) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.LocationOn,
                                        contentDescription = null,
                                        tint = if (regionFilterActive) EmeraldDark else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldContainer,
                                    selectedLabelColor = EmeraldDark
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("region_filter_chip")
                            )
                        }

                        item {
                            FilterChip(
                                selected = inStockOnlyFilter,
                                onClick = { inStockOnlyFilter = !inStockOnlyFilter },
                                label = { Text("In Stock", fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldContainer,
                                    selectedLabelColor = EmeraldDark
                                ),
                                shape = RoundedCornerShape(10.dp)
                            )
                        }

                        item {
                            FilterChip(
                                selected = maxPriceFilter == 50000.0,
                                onClick = {
                                    maxPriceFilter = if (maxPriceFilter == 50000.0) null else 50000.0
                                },
                                label = { Text("< ${CurrencyFormatter.formatCompactPrice(50000.0, preferredCurrency)}", fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GoldAccent.copy(alpha = 0.2f),
                                    selectedLabelColor = Color(0xFF92400E)
                                ),
                                shape = RoundedCornerShape(10.dp)
                            )
                        }

                        if (hasActiveFilters || searchQuery.isNotBlank() || selectedCategory != "ALL") {
                            item {
                                TextButton(
                                    onClick = {
                                        verifiedOnlyFilter = false
                                        recentlyListedFilter = false
                                        regionFilterActive = false
                                        inStockOnlyFilter = false
                                        selectedSellerFilter = null
                                        maxPriceFilter = null
                                        currentSort = MarketSortOption.NEWEST
                                        onSearchQueryChange("")
                                        onCategorySelect("ALL")
                                    }
                                ) {
                                    Text("Reset", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                                }
                            }
                        }
                    }
                }

                // Top Sellers Ranked Carousel
                if (topSellers.isNotEmpty() && selectedCategory == "ALL" && searchQuery.isBlank() && selectedSellerFilter == null) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 4.dp)
                                .testTag("top_sellers_section"),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.WorkspacePremium,
                                        contentDescription = null,
                                        tint = GoldAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Top Sellers",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 16.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = EmeraldContainer.copy(alpha = 0.7f)
                                ) {
                                    Text(
                                        text = "${topSellers.size} merchants",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldDark,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(topSellers.size, key = { idx -> "seller_${topSellers[idx].sellerId}" }) { idx ->
                                    val seller = topSellers[idx]
                                    TopSellerCard(
                                        rank = idx + 1,
                                        seller = seller,
                                        onClick = { selectedTopSeller = seller }
                                    )
                                }
                            }
                        }
                    }
                }

                // Top Products Ranked Carousel
                if (topProducts.isNotEmpty() && selectedCategory == "ALL" && searchQuery.isBlank() && selectedSellerFilter == null) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 4.dp)
                                .testTag("top_products_section"),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Top Products",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 16.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                TextButton(
                                    onClick = { currentSort = MarketSortOption.HIGHEST_RATED },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                                ) {
                                    Text("Top Rated", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(14.dp))
                                }
                            }

                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(topProducts.size, key = { idx -> "top_prod_${topProducts[idx].productId}" }) { idx ->
                                    val topProd = topProducts[idx]
                                    TopProductCard(
                                        rank = idx + 1,
                                        product = topProd,
                                        preferredCurrency = preferredCurrency,
                                        onClick = { onProductSelect(topProd) },
                                        onOrderNow = { productToOrderNow = topProd }
                                    )
                                }
                            }
                        }
                    }
                }

                // Results & Sort Summary Bar
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (selectedSellerFilter != null) {
                                "${filteredProducts.size} seller ${if (filteredProducts.size == 1) "item" else "items"}"
                            } else {
                                "All Listings (${filteredProducts.size})"
                            },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Surface(
                            onClick = { showFilterSheet = true },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SwapVert,
                                    contentDescription = null,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = currentSort.label,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Order / Cart Confirmation Toast Strip
                item {
                    AnimatedVisibility(
                        visible = orderSuccessMessage != null,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        orderSuccessMessage?.let { msg ->
                            Surface(
                                color = EmeraldContainer,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.3f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = msg,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = EmeraldDark,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { orderSuccessMessage = null },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Dismiss",
                                            tint = EmeraldDark,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Products Display (Grid vs. List)
                if (filteredProducts.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.widthIn(max = 320.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = EmeraldContainer.copy(alpha = 0.6f),
                                    modifier = Modifier.size(72.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (selectedCategory == "FAVORITES") Icons.Default.FavoriteBorder else Icons.Default.Storefront,
                                            contentDescription = null,
                                            tint = EmeraldPrimary,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = if (selectedCategory == "FAVORITES") "No saved items yet" else "No listings match",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (selectedCategory == "FAVORITES") {
                                        "Tap the heart icon on any product to save it for later."
                                    } else {
                                        "Try clearing your search or filters, or post a new listing to Isoko."
                                    },
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (hasActiveFilters || searchQuery.isNotBlank() || selectedCategory != "ALL") {
                                        OutlinedButton(
                                            onClick = {
                                                verifiedOnlyFilter = false
                                                recentlyListedFilter = false
                                                regionFilterActive = false
                                                inStockOnlyFilter = false
                                                maxPriceFilter = null
                                                currentSort = MarketSortOption.NEWEST
                                                onSearchQueryChange("")
                                                onCategorySelect("ALL")
                                            },
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text("Reset Filters")
                                        }
                                    }
                                    Button(
                                        onClick = onCreateListing,
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Post Listing")
                                    }
                                }
                            }
                        }
                    }
                } else if (viewMode == MarketViewMode.GRID) {
                    val rows = filteredProducts.chunked(gridColumns)
                    items(rows, key = { rowItems -> rowItems.first().productId }) { rowItems ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            for (product in rowItems) {
                                Box(modifier = Modifier.weight(1f)) {
                                    ProductCardGrid(
                                        product = product,
                                        preferredCurrency = preferredCurrency,
                                        onClick = { onProductSelect(product) },
                                        onToggleFavorite = { onToggleFavorite?.invoke(product) },
                                        onInquire = { onInquireProduct?.invoke(product) },
                                        onOrderNow = { productToOrderNow = product },
                                        onAddToCart = { addProductToCart(product) }
                                    )
                                }
                            }
                            repeat(gridColumns - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    items(filteredProducts, key = { it.productId }) { product ->
                        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                            ProductCardList(
                                product = product,
                                preferredCurrency = preferredCurrency,
                                onClick = { onProductSelect(product) },
                                onToggleFavorite = { onToggleFavorite?.invoke(product) },
                                onInquire = { onInquireProduct?.invoke(product) },
                                onOrderNow = { productToOrderNow = product },
                                onAddToCart = { addProductToCart(product) }
                            )
                        }
                    }
                }
            }
        }
    }

    // Filter & Sort Bottom Sheet
    if (showFilterSheet) {
        ModalBottomSheet(onDismissRequest = { showFilterSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Sort & Filter", fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
                    TextButton(
                        onClick = {
                            currentSort = MarketSortOption.NEWEST
                            verifiedOnlyFilter = false
                            inStockOnlyFilter = false
                            recentlyListedFilter = false
                            maxPriceFilter = null
                        }
                    ) {
                        Text("Reset All", color = EmeraldPrimary, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "SORT BY",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))

                val sortOptions = listOf(
                    MarketSortOption.NEWEST to "Newest First",
                    MarketSortOption.PRICE_LOW_HIGH to "Price: Low to High",
                    MarketSortOption.PRICE_HIGH_LOW to "Price: High to Low",
                    MarketSortOption.HIGHEST_RATED to "Highest Rated"
                )

                sortOptions.forEach { (option, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { currentSort = option }
                            .padding(vertical = 4.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = (currentSort == option),
                            onClick = { currentSort = option },
                            colors = RadioButtonDefaults.colors(selectedColor = EmeraldPrimary)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = label,
                            fontSize = 14.sp,
                            fontWeight = if (currentSort == option) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                Text(
                    text = "AVAILABILITY & TRUST",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Verified Sellers Only", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            "Show listings from verified business partners",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = verifiedOnlyFilter,
                        onCheckedChange = { verifiedOnlyFilter = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = EmeraldPrimary,
                            checkedTrackColor = EmeraldContainer
                        )
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("In Stock Items Only", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            "Hide out-of-stock listings",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = inStockOnlyFilter,
                        onCheckedChange = { inStockOnlyFilter = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = EmeraldPrimary,
                            checkedTrackColor = EmeraldContainer
                        )
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = { showFilterSheet = false },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Show ${filteredProducts.size} Results", fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Shopping Bucket / Cart Bottom Sheet
    if (showShoppingBucketSheet) {
        ModalBottomSheet(onDismissRequest = { showShoppingBucketSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.ShoppingBag,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Shopping Bucket",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 19.sp,
                        modifier = Modifier.weight(1f)
                    )
                    if (activeCartItems.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                onClearCart?.invoke()
                                localCartItems.clear()
                            }
                        ) {
                            Text("Clear", color = Color(0xFFDC2626), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))

                if (activeCartItems.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.ShoppingBasket,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Your bucket is empty", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Add items from Isoko to check out together.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    val grandTotal = activeCartItems.sumOf { it.first.price * it.second }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(activeCartItems, key = { it.first.productId }) { (prod, qty) ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = prod.title,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${CurrencyFormatter.formatPrice(prod.price, preferredCurrency, prod.currency)} • ${prod.sellerName}",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                val nextQty = qty - 1
                                                if (onUpdateCartQuantity != null) {
                                                    onUpdateCartQuantity.invoke(prod.productId, nextQty)
                                                } else {
                                                    val idx = localCartItems.indexOfFirst { it.first.productId == prod.productId }
                                                    if (idx >= 0) {
                                                        if (nextQty <= 0) localCartItems.removeAt(idx)
                                                        else localCartItems[idx] = localCartItems[idx].copy(second = nextQty)
                                                    }
                                                }
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Default.Remove, contentDescription = "Decrease quantity", modifier = Modifier.size(16.dp))
                                        }
                                        Surface(
                                            color = EmeraldContainer,
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = "$qty",
                                                fontWeight = FontWeight.Bold,
                                                color = EmeraldDark,
                                                fontSize = 12.sp,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                val maxStock = prod.stockCount.coerceAtLeast(1)
                                                val nextQty = (qty + 1).coerceAtMost(maxStock)
                                                if (onUpdateCartQuantity != null) {
                                                    onUpdateCartQuantity.invoke(prod.productId, nextQty)
                                                } else {
                                                    val idx = localCartItems.indexOfFirst { it.first.productId == prod.productId }
                                                    if (idx >= 0) {
                                                        localCartItems[idx] = localCartItems[idx].copy(second = nextQty)
                                                    }
                                                }
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = "Increase quantity", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            onRemoveFromCart?.invoke(prod.productId)
                                            localCartItems.removeIf { it.first.productId == prod.productId }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "Remove",
                                            tint = Color(0xFFDC2626),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Estimated Total", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = CurrencyFormatter.formatPrice(
                                grandTotal,
                                preferredCurrency,
                                activeCartItems.firstOrNull()?.first?.currency ?: "BIF"
                            ),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            color = EmeraldPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = {
                            if (activeCartItems.isNotEmpty()) {
                                checkoutBucketItems = activeCartItems.toList()
                            }
                            showShoppingBucketSheet = false
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldAccent,
                            contentColor = Color.Black
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("proceed_bucket_checkout_button")
                    ) {
                        Text("Proceed to Checkout", fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Seller Storefront Modal Bottom Sheet
    selectedTopSeller?.let { seller ->
        ModalBottomSheet(
            onDismissRequest = { selectedTopSeller = null },
            modifier = Modifier.testTag("seller_storefront_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = EmeraldPrimary,
                        modifier = Modifier.size(54.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = seller.sellerName.take(1).uppercase(),
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 22.sp
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = seller.sellerName,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (seller.isVerified) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Default.Verified,
                                    contentDescription = "Verified Seller",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(
                            text = "${seller.location} • ${String.format(Locale.US, "%.1f", seller.averageRating)}★ (${seller.totalReviews} reviews) • ${seller.listingCount} items",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            selectedSellerFilter = seller.sellerId
                            selectedTopSeller = null
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("View All in Feed", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            val prod = seller.topProduct
                            selectedTopSeller = null
                            onInquireProduct?.invoke(prod)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Default.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Chat Seller", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                HorizontalDivider()

                Text(
                    text = "Storefront Catalog",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(seller.products, key = { it.productId }) { itemProd ->
                        val itemOutOfStock = !itemProd.isAvailable || itemProd.stockCount <= 0
                        Surface(
                            onClick = {
                                selectedTopSeller = null
                                onProductSelect(itemProd)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(EmeraldContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!itemProd.imageUrls.firstOrNull().isNullOrBlank()) {
                                        AsyncImage(
                                            model = itemProd.imageUrls.firstOrNull(),
                                            contentDescription = itemProd.title,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Icon(categoryFallbackIcon(itemProd.category), contentDescription = null, tint = EmeraldPrimary)
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(itemProd.title, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = CurrencyFormatter.formatPrice(itemProd.price, preferredCurrency, itemProd.currency),
                                        color = EmeraldDark,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = if (itemOutOfStock) "Out of stock" else "${itemProd.stockCount} in stock • ★ ${itemProd.rating}",
                                        fontSize = 11.sp,
                                        color = if (itemOutOfStock) Color(0xFFDC2626) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(
                                    onClick = {
                                        selectedTopSeller = null
                                        productToOrderNow = itemProd
                                    },
                                    enabled = !itemOutOfStock,
                                    colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = Color.Black),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                                ) {
                                    Text(if (itemOutOfStock) "Sold" else "Buy", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    // Instant Order Checkout Dialog (single item or full shopping bucket)
    if (productToOrderNow != null || checkoutBucketItems != null) {
        val bucketList = checkoutBucketItems
        val prod = productToOrderNow ?: bucketList?.firstOrNull()?.first
        if (prod != null) {
            OrderCheckoutDialog(
                product = prod,
                bucketItems = bucketList,
                preferredCurrency = preferredCurrency,
                defaultRegion = preferredRegion,
                onDismiss = {
                    productToOrderNow = null
                    checkoutBucketItems = null
                },
                onCheckCheckoutReadiness = onCheckCheckoutReadiness,
                onVerifyAndSubmitOrder = if (onVerifyAndSubmitOrder != null || onVerifyAndSubmitBucketOrders != null) {
                    { qty, delivMethod, address, payment, providerId, payerPhone, paymentRef, notes ->
                        val result = if (!bucketList.isNullOrEmpty()) {
                            if (onVerifyAndSubmitBucketOrders != null) {
                                onVerifyAndSubmitBucketOrders.invoke(
                                    bucketList,
                                    delivMethod,
                                    address,
                                    payment,
                                    providerId,
                                    payerPhone,
                                    paymentRef,
                                    notes
                                )
                            } else {
                                Result.failure(IllegalStateException("Bucket checkout verification is unavailable."))
                            }
                        } else {
                            onVerifyAndSubmitOrder!!.invoke(
                                prod,
                                qty,
                                delivMethod,
                                address,
                                payment,
                                providerId,
                                payerPhone,
                                paymentRef,
                                notes
                            )
                        }
                        if (result.isSuccess) {
                            if (!bucketList.isNullOrEmpty()) {
                                localCartItems.clear()
                            }
                            orderSuccessMessage = "Verified order confirmed! Track delivery in My Orders."
                        }
                        result
                    }
                } else null,
                onConfirmOrder = { qty, address, payment, notes ->
                    if (!bucketList.isNullOrEmpty()) {
                        if (onPlaceBucketOrders != null) {
                            onPlaceBucketOrders.invoke(bucketList, address, payment, notes)
                        } else {
                            bucketList.forEach { (itemProd, itemQty) ->
                                onPlaceOrder?.invoke(itemProd, itemQty, address, payment, notes)
                            }
                            onClearCart?.invoke()
                        }
                        localCartItems.clear()
                    } else {
                        onPlaceOrder?.invoke(prod, qty, address, payment, notes)
                    }
                    orderSuccessMessage = "Order confirmed & sent to seller! Track delivery in My Orders."
                },
                onChatSeller = { p ->
                    productToOrderNow = null
                    checkoutBucketItems = null
                    onInquireProduct?.invoke(p)
                },
                onViewOrders = {
                    productToOrderNow = null
                    checkoutBucketItems = null
                    onOpenMyOrders?.invoke()
                }
            )
        }
    }
}

@Composable
private fun HeroStatPill(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White.copy(alpha = 0.16f),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = GoldLight, modifier = Modifier.size(13.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = text,
                color = Color.White,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TopSellerCard(
    rank: Int,
    seller: SellerRankSummary,
    onClick: () -> Unit
) {
    val rankBg = when (rank) {
        1 -> GoldAccent
        2 -> Color(0xFFE2E8F0)
        3 -> Color(0xFFFED7AA)
        else -> EmeraldContainer
    }
    val rankTextColor = when (rank) {
        1 -> Color.Black
        else -> EmeraldDark
    }
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .width(176.dp)
            .testTag("top_seller_card_${seller.sellerId}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = rankBg
                ) {
                    Text(
                        text = "#$rank",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = rankTextColor,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Star, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = String.format(Locale.US, "%.1f", seller.averageRating),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = EmeraldPrimary.copy(alpha = 0.14f),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = seller.sellerName.take(1).uppercase(),
                            color = EmeraldDark,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = seller.sellerName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (seller.isVerified) {
                            Spacer(modifier = Modifier.width(3.dp))
                            Icon(Icons.Default.Verified, contentDescription = "Verified Seller", tint = EmeraldPrimary, modifier = Modifier.size(13.dp))
                        }
                    }
                    Text(
                        text = seller.location,
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${seller.listingCount} items",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = EmeraldContainer.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = "Visit Shop",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = EmeraldDark,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TopProductCard(
    rank: Int,
    product: ProductEntity,
    preferredCurrency: String,
    onClick: () -> Unit,
    onOrderNow: () -> Unit
) {
    val isOutOfStock = !product.isAvailable || product.stockCount <= 0
    val formattedPrice = remember(product.price, product.currency, preferredCurrency) {
        CurrencyFormatter.formatPrice(product.price, preferredCurrency, product.currency)
    }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .width(168.dp)
            .testTag("top_product_card_${product.productId}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .background(EmeraldContainer.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center
            ) {
                if (!product.imageUrls.firstOrNull().isNullOrBlank()) {
                    AsyncImage(
                        model = product.imageUrls.firstOrNull(),
                        contentDescription = product.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        imageVector = categoryFallbackIcon(product.category),
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (rank <= 3) GoldAccent else Color.Black.copy(alpha = 0.68f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = "TOP #$rank",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (rank <= 3) Color.Black else Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.62f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(11.dp))
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = "${product.rating}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = product.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formattedPrice,
                    color = EmeraldDark,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${product.reviewCount} reviews",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Surface(
                        onClick = onOrderNow,
                        enabled = !isOutOfStock,
                        shape = RoundedCornerShape(8.dp),
                        color = if (isOutOfStock) Color.Gray.copy(alpha = 0.2f) else GoldAccent
                    ) {
                        Text(
                            text = if (isOutOfStock) "Sold" else "Buy",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isOutOfStock) Color.DarkGray else Color.Black,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun categoryChipIcon(category: String): ImageVector = when (category) {
    "ALL" -> Icons.Default.Apps
    "FAVORITES" -> Icons.Default.Favorite
    "Electronics" -> Icons.Default.Devices
    "Food & Grocery" -> Icons.Default.LocalGroceryStore
    "Fashion & Crafts" -> Icons.Default.Checkroom
    "Home & Electronics" -> Icons.Default.Chair
    "Vehicles" -> Icons.Default.DirectionsCar
    "Services" -> Icons.Default.Handyman
    else -> Icons.Default.Category
}

private fun categoryFallbackIcon(category: String) = when (category) {
    "Electronics" -> Icons.Default.Laptop
    "Food & Grocery" -> Icons.Default.LocalGroceryStore
    "Fashion & Crafts" -> Icons.Default.Checkroom
    "Vehicles" -> Icons.Default.DirectionsCar
    "Services" -> Icons.Default.Build
    else -> Icons.Default.ShoppingBag
}

// Clean Grid Product Card
@Composable
fun ProductCardGrid(
    product: ProductEntity,
    preferredCurrency: String = "BIF",
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onInquire: () -> Unit,
    onOrderNow: () -> Unit,
    onAddToCart: () -> Unit
) {
    val formattedPrice = remember(product.price, product.currency, preferredCurrency) {
        CurrencyFormatter.formatPrice(product.price, preferredCurrency, product.currency)
    }

    val isRecentlyListed = remember(product.createdAt) {
        val diff = System.currentTimeMillis() - product.createdAt
        diff in 0L..(24 * 60 * 60 * 1000L)
    }

    val isLowStock = product.isAvailable && product.stockCount in 1..3
    val isOutOfStock = !product.isAvailable || product.stockCount <= 0

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp, pressedElevation = 4.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("product_card_${product.productId}")
    ) {
        Column {
            // Image Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                EmeraldContainer.copy(alpha = 0.55f),
                                EmeraldContainer.copy(alpha = 0.25f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (product.imageUrls.firstOrNull()?.isNotEmpty() == true) {
                    AsyncImage(
                        model = product.imageUrls.firstOrNull(),
                        contentDescription = product.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Surface(
                        shape = CircleShape,
                        color = EmeraldPrimary.copy(alpha = 0.12f),
                        modifier = Modifier.size(60.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = categoryFallbackIcon(product.category),
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                }

                // Subtle bottom scrim for location pill contrast
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.48f))
                            )
                        )
                )

                // Top-left single priority status pill (NEW or Low Stock)
                if (isRecentlyListed) {
                    Surface(
                        color = Color(0xFFFF3D00),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .testTag("new_badge_${product.productId}")
                    ) {
                        Text(
                            text = "NEW",
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                } else if (isLowStock) {
                    Surface(
                        color = Color(0xFFFEF3C7),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "${product.stockCount} LEFT",
                            color = Color(0xFFB45309),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }

                // Top-right Favorite button with 48.dp touch target
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onToggleFavorite)
                        .testTag("favorite_button_${product.productId}"),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.45f),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (product.isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = "Save Item",
                                tint = if (product.isFavorite) Color(0xFFEF4444) else Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }

                // Bottom-left Location Pill (bounded width so it never overflows)
                if (product.location.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                            .widthIn(max = 128.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = GoldLight,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = product.location,
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Out of Stock Overlay
                if (isOutOfStock) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.62f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = Color(0xFFDC2626),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "OUT OF STOCK",
                                color = Color.White,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Card Body
            Column(modifier = Modifier.padding(11.dp)) {
                // Category & Rating
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = product.category.uppercase(),
                        color = EmeraldPrimary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        color = GoldAccent.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = GoldAccent,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "${product.rating}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Title (fixed 2-line height for crisp grid alignment)
                Text(
                    text = product.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(6.dp))

                // Price + Condition
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formattedPrice,
                        color = EmeraldDark,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (product.condition.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(5.dp)
                        ) {
                            Text(
                                text = product.condition,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Seller Row with integrated Chat Seller button
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Storefront,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = product.sellerName,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (product.isVerifiedSeller) {
                        Spacer(modifier = Modifier.width(3.dp))
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = "Verified Seller",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Surface(
                        onClick = onInquire,
                        shape = RoundedCornerShape(8.dp),
                        color = EmeraldContainer.copy(alpha = 0.65f),
                        modifier = Modifier
                            .size(30.dp)
                            .testTag("chat_with_seller_button_${product.productId}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.ChatBubbleOutline,
                                contentDescription = "Chat with Seller",
                                tint = EmeraldDark,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Spacious Action Row: Order + Bucket
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onOrderNow,
                        enabled = !isOutOfStock,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldAccent,
                            contentColor = Color.Black,
                            disabledContainerColor = Color.Gray.copy(alpha = 0.25f),
                            disabledContentColor = Color.DarkGray
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .testTag("order_now_button_${product.productId}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.FlashOn,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = if (isOutOfStock) "Sold Out" else "Order",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }

                    Surface(
                        onClick = onAddToCart,
                        enabled = !isOutOfStock,
                        shape = RoundedCornerShape(10.dp),
                        color = if (isOutOfStock) Color.Gray.copy(alpha = 0.15f) else EmeraldContainer,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("add_to_bucket_button_${product.productId}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.AddShoppingCart,
                                contentDescription = "Add to Bucket",
                                tint = if (isOutOfStock) Color.Gray else EmeraldDark,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// Clean List View Product Card
@Composable
fun ProductCardList(
    product: ProductEntity,
    preferredCurrency: String = "BIF",
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onInquire: () -> Unit,
    onOrderNow: () -> Unit,
    onAddToCart: () -> Unit
) {
    val formattedPrice = remember(product.price, product.currency, preferredCurrency) {
        CurrencyFormatter.formatPrice(product.price, preferredCurrency, product.currency)
    }

    val isRecentlyListed = remember(product.createdAt) {
        val diff = System.currentTimeMillis() - product.createdAt
        diff in 0L..(24 * 60 * 60 * 1000L)
    }

    val isLowStock = product.isAvailable && product.stockCount in 1..3
    val isOutOfStock = !product.isAvailable || product.stockCount <= 0

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp, pressedElevation = 4.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("product_card_list_${product.productId}")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Thumbnail Image
            Box(
                modifier = Modifier
                    .width(108.dp)
                    .height(124.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(EmeraldContainer.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center
            ) {
                if (product.imageUrls.firstOrNull()?.isNotEmpty() == true) {
                    AsyncImage(
                        model = product.imageUrls.firstOrNull(),
                        contentDescription = product.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        imageVector = categoryFallbackIcon(product.category),
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(40.dp)
                    )
                }

                if (isRecentlyListed) {
                    Surface(
                        color = Color(0xFFFF3D00),
                        shape = RoundedCornerShape(bottomEnd = 8.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .testTag("new_badge_list_${product.productId}")
                    ) {
                        Text(
                            text = "NEW",
                            color = Color.White,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                if (product.condition.isNotBlank()) {
                    Surface(
                        color = EmeraldDark.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(topEnd = 6.dp),
                        modifier = Modifier.align(Alignment.BottomStart)
                    ) {
                        Text(
                            text = product.condition.uppercase(),
                            color = Color.White,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }

                if (isOutOfStock) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.6f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = Color(0xFFDC2626),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "SOLD OUT",
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Details Column
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(color = EmeraldContainer, shape = RoundedCornerShape(5.dp)) {
                        Text(
                            text = product.category,
                            color = EmeraldDark,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = GoldLight,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("${product.rating}", fontSize = 11.sp, fontWeight = FontWeight.Bold)

                    if (isLowStock) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${product.stockCount} left",
                            color = Color(0xFFB45309),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (product.isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Save Item",
                            tint = if (product.isFavorite) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = product.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = formattedPrice,
                    color = EmeraldDark,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(2.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = product.sellerName,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (product.isVerifiedSeller) {
                        Spacer(modifier = Modifier.width(3.dp))
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = "Verified Seller",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    if (product.location.isNotBlank()) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "• ${product.location}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Non-overflowing Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onOrderNow,
                        enabled = !isOutOfStock,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldAccent,
                            contentColor = Color.Black,
                            disabledContainerColor = Color.Gray.copy(alpha = 0.25f),
                            disabledContentColor = Color.DarkGray
                        ),
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                    ) {
                        Icon(Icons.Default.FlashOn, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = if (isOutOfStock) "Sold Out" else "Order",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }

                    Surface(
                        onClick = onAddToCart,
                        enabled = !isOutOfStock,
                        shape = RoundedCornerShape(9.dp),
                        color = if (isOutOfStock) Color.Gray.copy(alpha = 0.15f) else EmeraldContainer,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.AddShoppingCart,
                                contentDescription = "Add to Bucket",
                                tint = if (isOutOfStock) Color.Gray else EmeraldDark,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = onInquire,
                        shape = RoundedCornerShape(9.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.6f)),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.ChatBubbleOutline,
                                contentDescription = "Chat with Seller",
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
