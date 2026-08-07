package com.example.ui.screens.marketplace

import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.entity.ProductEntity
import com.example.ui.theme.*
import coil.compose.AsyncImage

enum class MarketSortOption {
    NEWEST,
    PRICE_LOW_HIGH,
    PRICE_HIGH_LOW,
    HIGHEST_RATED
}

enum class MarketViewMode {
    GRID,
    LIST
}

data class BannerSlide(
    val title: String,
    val subtitle: String,
    val tag: String,
    val bgImageRes: Int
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
    onOpenMyOrders: (() -> Unit)? = null,
    cartItems: List<Pair<ProductEntity, Int>> = emptyList(),
    onAddToCart: ((ProductEntity, Int) -> Unit)? = null,
    onRemoveFromCart: ((String) -> Unit)? = null,
    onClearCart: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val categories = listOf("ALL", "FAVORITES", "Electronics", "Fashion & Crafts", "Food & Grocery", "Home & Electronics", "Services", "Vehicles")

    var viewMode by remember { mutableStateOf(MarketViewMode.GRID) }
    var currentSort by remember { mutableStateOf(MarketSortOption.NEWEST) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var verifiedOnlyFilter by remember { mutableStateOf(false) }
    var maxPriceFilter by remember { mutableStateOf<Double?>(null) }
    var inStockOnlyFilter by remember { mutableStateOf(false) }
    var showAiInsights by remember { mutableStateOf(true) }
    var isSearching by remember { mutableStateOf(false) }

    // Modals
    var showShoppingBucketSheet by remember { mutableStateOf(false) }
    var showLiveStreamModal by remember { mutableStateOf(false) }
    var productToOrderNow by remember { mutableStateOf<ProductEntity?>(null) }
    var orderSuccessMessage by remember { mutableStateOf<String?>(null) }

    // Shopping Bucket / Cart state (supports ViewModel sync & local fallback)
    val localCartItems = remember { mutableStateListOf<Pair<ProductEntity, Int>>() }
    val activeCartItems = if (cartItems.isNotEmpty()) cartItems else localCartItems

    val filteredProducts = remember(
        products, searchQuery, selectedCategory, currentSort, verifiedOnlyFilter, maxPriceFilter, inStockOnlyFilter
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
                    prod.sellerName.contains(searchQuery, ignoreCase = true)

            val matchVerified = !verifiedOnlyFilter || prod.isVerifiedSeller
            val matchPrice = maxPriceFilter == null || prod.price <= maxPriceFilter!!
            val matchStock = !inStockOnlyFilter || prod.stockCount > 0

            matchCategory && matchSearch && matchVerified && matchPrice && matchStock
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (isSearching) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = { Text("Search coffee, smartphones...", fontSize = 13.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldPrimary,
                                unfocusedBorderColor = Color.LightGray.copy(0.4f)
                            ),
                            trailingIcon = {
                                IconButton(onClick = { isSearching = false }) {
                                    Icon(Icons.Default.Close, contentDescription = "Close search")
                                }
                            }
                        )
                    } else {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Isoko", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = GoldAccent)
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(color = GoldAccent.copy(0.2f), shape = RoundedCornerShape(6.dp)) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Verified, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(11.dp))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("MARKETPLACE", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = GoldAccent)
                                    }
                                }
                            }
                            Text("${products.size} Live Items • Direct WhatsApp Messaging", fontSize = 11.sp, color = TextSecondaryLight)
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { isSearching = true }) {
                        Icon(Icons.Default.Search, contentDescription = "Search", tint = EmeraldPrimary)
                    }

                    // View Mode Switcher Icon
                    IconButton(
                        onClick = {
                            viewMode = if (viewMode == MarketViewMode.GRID) MarketViewMode.LIST else MarketViewMode.GRID
                        },
                        modifier = Modifier.testTag("toggle_view_mode_button")
                    ) {
                        Icon(
                            imageVector = if (viewMode == MarketViewMode.GRID) Icons.Default.ViewList else Icons.Default.GridView,
                            contentDescription = "Switch View Mode",
                            tint = EmeraldPrimary
                        )
                    }

                    // Sort & Filter Icon
                    IconButton(
                        onClick = { showFilterSheet = true },
                        modifier = Modifier.testTag("open_filter_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (verifiedOnlyFilter || maxPriceFilter != null || inStockOnlyFilter || currentSort != MarketSortOption.NEWEST) {
                                    Badge(containerColor = GoldAccent)
                                }
                            }
                        ) {
                            Icon(Icons.Default.FilterList, contentDescription = "Filter & Sort", tint = EmeraldPrimary)
                        }
                    }

                    // Live Stream Icon
                    IconButton(
                        onClick = { showLiveStreamModal = true },
                        modifier = Modifier.testTag("live_stream_header_button")
                    ) {
                        BadgedBox(
                            badge = {
                                Badge(containerColor = Color.Red) {
                                    Text("LIVE", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                        ) {
                            Icon(Icons.Default.LiveTv, contentDescription = "Live Stream", tint = Color.Red)
                        }
                    }

                    // Shopping Bucket / Cart Icon (Replaced New Listing Icon in Header)
                    IconButton(
                        onClick = { showShoppingBucketSheet = true },
                        modifier = Modifier.testTag("shopping_bucket_header_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (cartTotalItems > 0) {
                                    Badge(containerColor = GoldAccent) {
                                        Text("$cartTotalItems", color = Color.Black, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Default.ShoppingBag, contentDescription = "Shopping Bucket", tint = EmeraldPrimary)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Category Chips Row
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(categories) { category ->
                    val isSelected = category == selectedCategory
                    FilterChip(
                        selected = isSelected,
                        onClick = { onCategorySelect(category) },
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (category == "FAVORITES") {
                                    Icon(
                                        Icons.Default.Favorite,
                                        contentDescription = null,
                                        tint = if (isSelected) Color.White else Color.Red,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Saved ($favoritesCount)", fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                                } else {
                                    Text(category, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                                }
                            }
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldPrimary,
                            selectedLabelColor = Color.White
                        ),
                        shape = RoundedCornerShape(20.dp)
                    )
                }
            }

            // Sub-filter Quick Action Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Verified Seller Quick Pill
                AssistChip(
                    onClick = { verifiedOnlyFilter = !verifiedOnlyFilter },
                    label = { Text("Verified Sellers", fontSize = 11.sp) },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Verified,
                            contentDescription = null,
                            tint = if (verifiedOnlyFilter) EmeraldPrimary else TextSecondaryLight,
                            modifier = Modifier.size(14.dp)
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = if (verifiedOnlyFilter) EmeraldContainer else MaterialTheme.colorScheme.surface
                    ),
                    border = AssistChipDefaults.assistChipBorder(
                        borderColor = if (verifiedOnlyFilter) EmeraldPrimary else Color.LightGray.copy(0.5f),
                        enabled = true
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                // Under 50k BIF Quick Pill
                AssistChip(
                    onClick = {
                        maxPriceFilter = if (maxPriceFilter == 50000.0) null else 50000.0
                    },
                    label = { Text("< 50k BIF", fontSize = 11.sp) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = if (maxPriceFilter == 50000.0) GoldAccent.copy(0.2f) else MaterialTheme.colorScheme.surface
                    ),
                    border = AssistChipDefaults.assistChipBorder(
                        borderColor = if (maxPriceFilter == 50000.0) GoldAccent else Color.LightGray.copy(0.5f),
                        enabled = true
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.weight(1f))

                // Active Items Count Text
                Text(
                    text = "${filteredProducts.size} items",
                    fontSize = 12.sp,
                    color = TextSecondaryLight,
                    fontWeight = FontWeight.Medium
                )
            }

            // Order Success Alert Banner if present
            if (orderSuccessMessage != null) {
                Surface(
                    color = EmeraldContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = orderSuccessMessage!!,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { orderSuccessMessage = null }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondaryLight, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // SCROLLABLE HERO BANNER CAROUSEL
            val banners = listOf(
                BannerSlide("ZERO COMMISSION COMMERCE", "Burundi Direct Marketplace", "Deal directly on Yaga Chat • Zero fees", R.drawable.img_isoko_banner_1785679610011),
                BannerSlide("ISOKO LIVE STREAMING", "Watch Sellers Broadcast Live!", "Interactive video shopping & instant buy", R.drawable.img_isoko_banner_1785679610011),
                BannerSlide("KAYANZA HIGHVALLEY ARABICA", "Fresh Harvest Coffee & Honey", "Sourced from verified local farmers", R.drawable.img_isoko_banner_1785679610011),
                BannerSlide("EXPRESS BURUNDI SHIPPING", "Lumicash & Ecocash Direct", "Same-day Bujumbura courier delivery", R.drawable.img_isoko_banner_1785679610011)
            )

            val pagerState = rememberPagerState(pageCount = { banners.size })

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(125.dp)
                    ) {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize()
                        ) { page ->
                            val slide = banners[page]
                            Box(modifier = Modifier.fillMaxSize().clickable { 
                                if (slide.title == "ISOKO LIVE STREAMING") showLiveStreamModal = true 
                            }) {
                                Image(
                                    painter = painterResource(id = slide.bgImageRes),
                                    contentDescription = slide.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(EmeraldDark.copy(0.92f), Color.Transparent)
                                            )
                                        )
                                        .padding(14.dp)
                                ) {
                                    Column(modifier = Modifier.align(Alignment.CenterStart)) {
                                        Surface(color = GoldAccent, shape = RoundedCornerShape(4.dp)) {
                                            Text(
                                                slide.title,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.Black,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(slide.subtitle, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                        Text(slide.tag, color = Color.White.copy(0.85f), fontSize = 11.sp)
                                    }
                                }
                            }
                        }

                        // Page Indicators (Dots)
                        Row(
                            Modifier
                                .wrapContentHeight()
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 6.dp),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            repeat(pagerState.pageCount) { iteration ->
                                val color = if (pagerState.currentPage == iteration) GoldAccent else Color.White.copy(0.4f)
                                Box(
                                    modifier = Modifier
                                        .padding(2.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                        .size(if (pagerState.currentPage == iteration) 8.dp else 6.dp)
                                )
                            }
                        }
                    }

                    // Smart AI Market Price Insights Strip
                    if (showAiInsights) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(GoldAccent.copy(alpha = 0.12f))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Isoko Fair Price Index: Kayanza Coffee ~28k BIF/kg • Kibira Honey ~18k BIF/L",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { showAiInsights = false }, modifier = Modifier.size(20.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Close insights", tint = TextSecondaryLight, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }

            // Products Display (Grid vs. List)
            if (filteredProducts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(32.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(72.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Storefront, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(36.dp))
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text("No products found", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (selectedCategory == "FAVORITES") "You haven't saved any items to your wishlist yet." else "Try adjusting your search terms or filters, or post your own listing!",
                            fontSize = 12.sp,
                            color = TextSecondaryLight
                        )
                    }
                }
            } else {
                if (viewMode == MarketViewMode.GRID) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredProducts, key = { it.productId }) { product ->
                            ProductCardGrid(
                                product = product,
                                onClick = { onProductSelect(product) },
                                onToggleFavorite = { onToggleFavorite?.invoke(product) },
                                onInquire = { onInquireProduct?.invoke(product) },
                                onOrderNow = { productToOrderNow = product },
                                onAddToCart = {
                                    onAddToCart?.invoke(product, 1)
                                    val idx = localCartItems.indexOfFirst { it.first.productId == product.productId }
                                    if (idx >= 0) {
                                        localCartItems[idx] = localCartItems[idx].copy(second = localCartItems[idx].second + 1)
                                    } else {
                                        localCartItems.add(product to 1)
                                    }
                                    orderSuccessMessage = "Added '${product.title}' to Shopping Bucket!"
                                }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredProducts, key = { it.productId }) { product ->
                            ProductCardList(
                                product = product,
                                onClick = { onProductSelect(product) },
                                onToggleFavorite = { onToggleFavorite?.invoke(product) },
                                onInquire = { onInquireProduct?.invoke(product) },
                                onOrderNow = { productToOrderNow = product },
                                onAddToCart = {
                                    onAddToCart?.invoke(product, 1)
                                    val idx = localCartItems.indexOfFirst { it.first.productId == product.productId }
                                    if (idx >= 0) {
                                        localCartItems[idx] = localCartItems[idx].copy(second = localCartItems[idx].second + 1)
                                    } else {
                                        localCartItems.add(product to 1)
                                    }
                                    orderSuccessMessage = "Added '${product.title}' to Shopping Bucket!"
                                }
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
                    .padding(20.dp)
            ) {
                Text("Sort & Filter Marketplace", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Spacer(modifier = Modifier.height(16.dp))

                Text("SORT PRODUCTS BY", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextSecondaryLight)
                Spacer(modifier = Modifier.height(8.dp))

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
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { currentSort = option }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = (currentSort == option),
                            onClick = { currentSort = option },
                            colors = RadioButtonDefaults.colors(selectedColor = EmeraldPrimary)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(label, fontWeight = if (currentSort == option) FontWeight.Bold else FontWeight.Normal)
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp))

                Text("FILTER BY STATUS", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextSecondaryLight)
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Verified Sellers Only", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Show items sold by verified business partners", fontSize = 12.sp, color = TextSecondaryLight)
                    }
                    Switch(
                        checked = verifiedOnlyFilter,
                        onCheckedChange = { verifiedOnlyFilter = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = EmeraldPrimary, checkedTrackColor = EmeraldContainer)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("In Stock Items Only", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Hide out-of-stock listings", fontSize = 12.sp, color = TextSecondaryLight)
                    }
                    Switch(
                        checked = inStockOnlyFilter,
                        onCheckedChange = { inStockOnlyFilter = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = EmeraldPrimary, checkedTrackColor = EmeraldContainer)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = { showFilterSheet = false },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Apply Filters (${filteredProducts.size} Items)", fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    // Shopping Bucket / Cart Bottom Sheet
    if (showShoppingBucketSheet) {
        ModalBottomSheet(onDismissRequest = { showShoppingBucketSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.ShoppingBag, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("My Isoko Shopping Bucket", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                }
                Spacer(modifier = Modifier.height(14.dp))

                if (activeCartItems.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.ShoppingBasket, contentDescription = null, tint = TextSecondaryLight, modifier = Modifier.size(48.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Your bucket is empty", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("Browse products and tap 'Add to Bucket' or 'Order Now'.", fontSize = 12.sp, color = TextSecondaryLight)
                        }
                    }
                } else {
                    val grandTotal = activeCartItems.sumOf { it.first.price * it.second }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(activeCartItems) { (prod, qty) ->
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(prod.title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text("${prod.price.toInt()} ${prod.currency} • Seller: ${prod.sellerName}", fontSize = 12.sp, color = TextSecondaryLight)
                                    }
                                    Text("x$qty", fontWeight = FontWeight.Bold, color = EmeraldPrimary, fontSize = 14.sp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    IconButton(
                                        onClick = {
                                            onRemoveFromCart?.invoke(prod.productId)
                                            localCartItems.removeIf { it.first.productId == prod.productId }
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Remove", tint = Color.Red, modifier = Modifier.size(18.dp))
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
                        Text("Total Estimated Amount:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.weight(1f))
                        Text("${grandTotal.toInt()} BIF", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = EmeraldPrimary)
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = {
                            val first = activeCartItems.firstOrNull()?.first
                            if (first != null) {
                                productToOrderNow = first
                            }
                            showShoppingBucketSheet = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = Color.Black),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Proceed to Direct Checkout", fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    // Isoko Live Stream Modal Dialog
    if (showLiveStreamModal) {
        ModalBottomSheet(
            onDismissRequest = { showLiveStreamModal = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(color = Color.Red, shape = RoundedCornerShape(6.dp)) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(Color.White))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("LIVE BROADCAST", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Isoko Shopping Live", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    Spacer(modifier = Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.RemoveRedEye, contentDescription = null, tint = TextSecondaryLight, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("1,420 watching", fontSize = 12.sp, color = TextSecondaryLight, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Simulated Live Video Player Box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Black, EmeraldDark)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Videocam, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(48.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Kayanza Specialty Roastery Live", color = Color.White, fontWeight = FontWeight.Bold)
                        Text("Host: Aline Niyonzima • Unboxing fresh Arabica roast", color = Color.White.copy(0.7f), fontSize = 12.sp)
                    }

                    // Pinned Product Overlay
                    Surface(
                        color = Color.Black.copy(0.85f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.LocalOffer, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text("Highland Arabica (1kg)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                Text("28,000 BIF", color = GoldAccent, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Live Stream Comment Feed
                Text("LIVE COMMENTS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondaryLight)
                Spacer(modifier = Modifier.height(6.dp))

                val liveComments = listOf(
                    "Fabrice: Is delivery to Rohero available today?",
                    "Jean-Marie: The aroma looks amazing! Ordering 2kg now.",
                    "SolarBurundi: Top quality coffee beans from Kayanza!"
                )

                liveComments.forEach { comment ->
                    Text(comment, fontSize = 12.sp, modifier = Modifier.padding(vertical = 2.dp))
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        val coffee = products.find { it.title.contains("Coffee", ignoreCase = true) }
                        if (coffee != null) {
                            productToOrderNow = coffee
                        }
                        showLiveStreamModal = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = Color.Black),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Default.FlashOn, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Buy Pinned Live Product Now", fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // Instant Order Checkout Dialog
    if (productToOrderNow != null) {
        val prod = productToOrderNow!!
        OrderCheckoutDialog(
            product = prod,
            onDismiss = { productToOrderNow = null },
            onConfirmOrder = { qty, address, payment, notes ->
                onPlaceOrder?.invoke(prod, qty, address, payment, notes)
                orderSuccessMessage = "Order placed & synced! Reference: #ORD-${System.currentTimeMillis().toString().takeLast(6)}."
            },
            onChatSeller = { p ->
                productToOrderNow = null
                onInquireProduct?.invoke(p)
            },
            onViewOrders = {
                productToOrderNow = null
                onOpenMyOrders?.invoke()
            }
        )
    }
}

// Order Checkout Dialog Component
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderCheckoutDialog(
    product: ProductEntity,
    onDismiss: () -> Unit,
    onConfirmOrder: (quantity: Int, deliveryAddress: String, paymentMethod: String, notes: String) -> Unit,
    onChatSeller: ((ProductEntity) -> Unit)? = null,
    onViewOrders: (() -> Unit)? = null
) {
    var isOrderPlaced by remember { mutableStateOf(false) }
    var placedOrderRef by remember { mutableStateOf("") }
    var quantity by remember { mutableIntStateOf(1) }
    var deliveryProvince by remember { mutableStateOf("Bujumbura Mairie (Rohero/Bwiza/Nyakabiga)") }
    var paymentMethod by remember { mutableStateOf("Pay on Delivery (COD)") }
    var notes by remember { mutableStateOf("") }

    val provinces = listOf(
        "Bujumbura Mairie (Rohero/Bwiza/Nyakabiga)",
        "Gitega City Center",
        "Ngozi Province",
        "Kayanza Town",
        "Rumonge Port"
    )

    data class PaymentOptionItem(
        val id: String,
        val label: String,
        val subtitle: String,
        val isDimmed: Boolean,
        val badgeText: String?
    )

    val paymentOptions = listOf(
        PaymentOptionItem(
            id = "Pay on Delivery (COD)",
            label = "Pay on Delivery (COD)",
            subtitle = "Pay cash/mobile money to driver upon receiving items",
            isDimmed = false,
            badgeText = "Recommended"
        ),
        PaymentOptionItem(
            id = "Lumicash Mobile Money",
            label = "Lumicash Mobile Money",
            subtitle = "Lumitel Gateway (Undergoing gateway maintenance)",
            isDimmed = true,
            badgeText = "Dimmed"
        ),
        PaymentOptionItem(
            id = "Ecocash Mobile Money",
            label = "Ecocash Mobile Money",
            subtitle = "Econet Gateway (Undergoing gateway maintenance)",
            isDimmed = true,
            badgeText = "Dimmed"
        ),
        PaymentOptionItem(
            id = "BCB Bank Transfer",
            label = "BCB Bank Transfer",
            subtitle = "Direct bank deposit or wire to seller BCB account",
            isDimmed = false,
            badgeText = null
        )
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (isOrderPlaced) Icons.Default.CheckCircle else Icons.Default.ShoppingBag,
                    contentDescription = null,
                    tint = if (isOrderPlaced) EmeraldPrimary else GoldAccent
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (isOrderPlaced) "Order Placed Successfully!" else "Instant Order Checkout",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }
        },
        text = {
            if (isOrderPlaced) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(EmeraldContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = "Success",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        "Order Reference: $placedOrderRef",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        color = EmeraldPrimary
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                product.title,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Seller: ${product.sellerName}", fontSize = 12.sp, color = TextSecondaryLight)
                            Text("Quantity: $quantity", fontSize = 12.sp, color = TextSecondaryLight)
                            Text("Delivery: $deliveryProvince", fontSize = 12.sp, color = TextSecondaryLight)
                            Text("Payment: $paymentMethod", fontSize = 12.sp, color = TextSecondaryLight)
                            Spacer(modifier = Modifier.height(6.dp))
                            HorizontalDivider()
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Total Amount:", fontWeight = FontWeight.Medium, fontSize = 13.sp)
                                Text(
                                    "${(product.price * quantity).toInt()} ${product.currency}",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 16.sp,
                                    color = EmeraldPrimary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Surface(
                        color = EmeraldPrimary.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            "Your order has been recorded and synced with ${product.sellerName}. You can track it under My Orders or click below to message the seller directly.",
                            fontSize = 11.sp,
                            color = TextSecondaryLight,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    // Item Details Box
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(product.title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text("Seller: ${product.sellerName} • Location: ${product.location}", fontSize = 12.sp, color = TextSecondaryLight)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "${(product.price * quantity).toInt()} ${product.currency}",
                                color = EmeraldPrimary,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Quantity Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Quantity:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.weight(1f))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedIconButton(
                                onClick = { if (quantity > 1) quantity-- },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease", modifier = Modifier.size(16.dp))
                            }
                            Text("$quantity", fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp), fontSize = 16.sp)
                            OutlinedIconButton(
                                onClick = { if (quantity < product.stockCount) quantity++ },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Increase", modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Delivery Location Selector
                    Text("Delivery Province / Area:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    provinces.forEach { prov ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { deliveryProvince = prov }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = (deliveryProvince == prov),
                                onClick = { deliveryProvince = prov },
                                colors = RadioButtonDefaults.colors(selectedColor = EmeraldPrimary)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(prov, fontSize = 12.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Payment Method Selector
                    Text("Payment Method:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(6.dp))

                    paymentOptions.forEach { opt ->
                        val isSelected = paymentMethod == opt.id
                        val alphaValue = if (opt.isDimmed) 0.45f else 1.0f

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) EmeraldContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            border = androidx.compose.foundation.BorderStroke(
                                width = if (isSelected) 1.5.dp else 0.5.dp,
                                color = if (isSelected) EmeraldPrimary else Color.Gray.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clickable { paymentMethod = opt.id }
                        ) {
                            Row(
                                modifier = Modifier
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                                    .alpha(alphaValue),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = { paymentMethod = opt.id },
                                    colors = RadioButtonDefaults.colors(selectedColor = EmeraldPrimary)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            opt.label,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium
                                        )
                                        opt.badgeText?.let { badge ->
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                color = if (opt.isDimmed) Color.Gray.copy(alpha = 0.2f) else EmeraldPrimary.copy(alpha = 0.15f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    badge,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (opt.isDimmed) Color.Gray else EmeraldPrimary,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(opt.subtitle, fontSize = 10.sp, color = TextSecondaryLight)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        placeholder = { Text("Special delivery instructions...", fontSize = 12.sp) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            if (isOrderPlaced) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onViewOrders != null) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onViewOrders()
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("My Orders", fontSize = 12.sp)
                        }
                    }
                    Button(
                        onClick = {
                            onDismiss()
                            onChatSeller?.invoke(product)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("chat_seller_from_order_success")
                    ) {
                        Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Chat with Seller", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            } else {
                Button(
                    onClick = {
                        onConfirmOrder(quantity, deliveryProvince, paymentMethod, notes)
                        placedOrderRef = "#ORD-${System.currentTimeMillis().toString().takeLast(6)}"
                        isOrderPlaced = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = Color.Black),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("confirm_order_now_button")
                ) {
                    Text("Confirm Order (${(product.price * quantity).toInt()} BIF)", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss
            ) {
                Text(if (isOrderPlaced) "Close" else "Cancel")
            }
        }
    )
}

// Grid View Product Card with Order Now & Chat with Seller
@Composable
fun ProductCardGrid(
    product: ProductEntity,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onInquire: () -> Unit,
    onOrderNow: () -> Unit,
    onAddToCart: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("product_card_${product.productId}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(EmeraldContainer, EmeraldContainer.copy(0.5f))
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
                    Icon(
                        imageVector = when (product.category) {
                            "Electronics" -> Icons.Default.Laptop
                            "Food & Grocery" -> Icons.Default.LocalGroceryStore
                            "Fashion & Crafts" -> Icons.Default.Checkroom
                            "Vehicles" -> Icons.Default.DirectionsCar
                            "Services" -> Icons.Default.Build
                            else -> Icons.Default.ShoppingBag
                        },
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(54.dp)
                    )
                }

                Surface(
                    color = Color.Black.copy(0.65f),
                    shape = RoundedCornerShape(bottomEnd = 10.dp),
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = GoldLight, modifier = Modifier.size(11.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("${product.rating}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onAddToCart,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(GoldAccent)
                            .testTag("add_to_bucket_quick_${product.productId}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddShoppingCart,
                            contentDescription = "Add to Bucket",
                            tint = Color.Black,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(0.45f))
                            .testTag("favorite_button_${product.productId}")
                    ) {
                        Icon(
                            imageVector = if (product.isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Save Item",
                            tint = if (product.isFavorite) Color.Red else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Surface(
                    color = EmeraldDark.copy(0.85f),
                    shape = RoundedCornerShape(topEnd = 8.dp),
                    modifier = Modifier.align(Alignment.BottomStart)
                ) {
                    Text(
                        text = product.condition,
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = product.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 17.sp
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "${product.price.toInt()} ${product.currency}",
                    color = EmeraldPrimary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Storefront, contentDescription = null, tint = TextSecondaryLight, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = product.sellerName,
                        fontSize = 11.sp,
                        color = TextSecondaryLight,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (product.isVerifiedSeller) {
                        Icon(Icons.Default.Verified, contentDescription = "Verified Seller", tint = EmeraldPrimary, modifier = Modifier.size(13.dp))
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Action Buttons: Order Now, + Bucket, Chat Seller
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Button(
                        onClick = onOrderNow,
                        colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = Color.Black),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp),
                        modifier = Modifier
                            .weight(1.1f)
                            .height(34.dp)
                            .testTag("order_now_button_${product.productId}")
                    ) {
                        Text("Order", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                    }

                    Button(
                        onClick = onAddToCart,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldContainer, contentColor = EmeraldPrimary),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp),
                        modifier = Modifier
                            .weight(1.1f)
                            .height(34.dp)
                            .testTag("add_to_bucket_button_${product.productId}")
                    ) {
                        Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(12.dp))
                        Spacer(modifier = Modifier.width(2.dp))
                        Text("Bucket", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = onInquire,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldPrimary),
                        shape = RoundedCornerShape(8.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary),
                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp),
                        modifier = Modifier
                            .weight(0.9f)
                            .height(34.dp)
                            .testTag("chat_with_seller_button_${product.productId}")
                    ) {
                        Text("Chat", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
}

// List View Product Card with Order Now & Chat with Seller & Add to Bucket
@Composable
fun ProductCardList(
    product: ProductEntity,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onInquire: () -> Unit,
    onOrderNow: () -> Unit,
    onAddToCart: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("product_card_list_${product.productId}")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(115.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(EmeraldContainer),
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
                        imageVector = when (product.category) {
                            "Electronics" -> Icons.Default.Laptop
                            "Food & Grocery" -> Icons.Default.LocalGroceryStore
                            "Fashion & Crafts" -> Icons.Default.Checkroom
                            "Vehicles" -> Icons.Default.DirectionsCar
                            "Services" -> Icons.Default.Build
                            else -> Icons.Default.ShoppingBag
                        },
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(48.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(color = EmeraldContainer, shape = RoundedCornerShape(4.dp)) {
                        Text(
                            text = product.category,
                            color = EmeraldPrimary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(Icons.Default.Star, contentDescription = null, tint = GoldLight, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("${product.rating}", fontSize = 11.sp, fontWeight = FontWeight.Bold)

                    Spacer(modifier = Modifier.weight(1f))

                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = if (product.isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Save Item",
                            tint = if (product.isFavorite) Color.Red else TextSecondaryLight,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = product.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = "${product.price.toInt()} ${product.currency}",
                    color = EmeraldPrimary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Seller: ${product.sellerName}",
                        fontSize = 11.sp,
                        color = TextSecondaryLight,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (product.isVerifiedSeller) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(Icons.Default.Verified, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(12.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(
                    onClick = onOrderNow,
                    colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = Color.Black),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Text("Order", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                }

                Button(
                    onClick = onAddToCart,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldContainer, contentColor = EmeraldPrimary),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("Bucket", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onInquire,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldPrimary),
                    shape = RoundedCornerShape(8.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Text("Chat", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
