package com.example.ui.screens.marketplace

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.ProductEntity
import com.example.ui.theme.*
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale

enum class ProductDetailTab {
    OVERVIEW,
    SPECS,
    SHIPPING,
    REVIEWS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductDetailScreen(
    product: ProductEntity,
    onPlaceOrder: (quantity: Int, deliveryAddress: String, paymentMethod: String, notes: String) -> Unit,
    onToggleFavorite: (() -> Unit)? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isLiked by remember { mutableStateOf(product.isFavorite) }
    var selectedTab by remember { mutableStateOf(ProductDetailTab.OVERVIEW) }
    var showCheckoutDialog by remember { mutableStateOf(false) }
    var selectedImageIndex by remember { mutableIntStateOf(0) }
    var orderSuccessNotice by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text(product.title, maxLines = 1, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
                actions = {
                    IconButton(
                        onClick = {
                            isLiked = !isLiked
                            onToggleFavorite?.invoke()
                        }
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (isLiked) Color.Red else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = { }) {
                        Icon(Icons.Default.Share, contentDescription = "Share")
                    }
                }
            )
        },
        bottomBar = {
            Surface(shadowElevation = 16.dp, color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Call Button
                    OutlinedIconButton(
                        onClick = { /* Simulated Call */ },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Phone, contentDescription = "Call Seller", tint = EmeraldPrimary)
                    }

                    // Chat with Seller Button
                    OutlinedButton(
                        onClick = { onPlaceOrder(1, product.location, "Pay on Delivery (COD)", "") },
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("chat_with_seller_detail_button")
                    ) {
                        Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Chat Seller", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    // Order Now Button (Instant Purchase)
                    Button(
                        onClick = { showCheckoutDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = Color.Black),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.2f)
                            .height(48.dp)
                            .testTag("order_now_detail_button")
                    ) {
                        Icon(Icons.Default.ShoppingBag, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Order Now", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    }
                }
            }
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
        ) {
            // Hero Image Gallery Display (Carousel)
            val pagerState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { product.imageUrls.size.coerceAtLeast(1) })
            
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(EmeraldContainer, EmeraldContainer.copy(0.4f))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (product.imageUrls.isNotEmpty()) {
                    androidx.compose.foundation.pager.HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        AsyncImage(
                            model = product.imageUrls[page],
                            contentDescription = "${product.title} ${page + 1}",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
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
                        modifier = Modifier.size(88.dp)
                    )
                }

                // Category Tag (Bottom Left)
                Surface(
                    color = EmeraldDark.copy(0.88f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.LocalOffer, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = product.category,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Condition Pill (Bottom Right)
                Surface(
                    color = GoldAccent,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                ) {
                    Text(
                        text = product.condition,
                        color = Color.Black,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // Image Thumbnails Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                repeat(4) { index ->
                    val isSelected = selectedImageIndex == index
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) EmeraldContainer else MaterialTheme.colorScheme.surfaceVariant)
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) EmeraldPrimary else Color.LightGray.copy(0.5f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { selectedImageIndex = index },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when (index) {
                                0 -> Icons.Default.Image
                                1 -> Icons.Default.ZoomIn
                                2 -> Icons.Default.AspectRatio
                                else -> Icons.Default.Verified
                            },
                            contentDescription = "Angle $index",
                            tint = if (isSelected) EmeraldPrimary else TextSecondaryLight,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                // Price & Stock Tag
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${product.price.toInt()} ${product.currency}",
                        color = EmeraldPrimary,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Surface(
                        color = OnlineGreen.copy(0.15f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(OnlineGreen))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("In Stock (${product.stockCount} left)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = OnlineGreen)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = product.title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 26.sp
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Location & Ratings Row
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = TextSecondaryLight, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = product.location, fontSize = 13.sp, color = TextSecondaryLight, fontWeight = FontWeight.Medium)

                    Spacer(modifier = Modifier.width(16.dp))

                    Icon(Icons.Default.Star, contentDescription = null, tint = GoldLight, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = "${product.rating} (${product.reviewCount} reviews)", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }

                if (orderSuccessNotice != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(color = EmeraldContainer, shape = RoundedCornerShape(10.dp)) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(orderSuccessNotice!!, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

                // Feature Highlights
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FeatureHighlightBox(icon = Icons.Default.LocalShipping, label = "Express Delivery", subtitle = "Bujumbura & Provinces", modifier = Modifier.weight(1f))
                    FeatureHighlightBox(icon = Icons.Default.Shield, label = "Safe Direct Deal", subtitle = "Zero Middleman Fees", modifier = Modifier.weight(1f))
                    FeatureHighlightBox(icon = Icons.Default.VerifiedUser, label = "Verified Seller", subtitle = "100% Response Rate", modifier = Modifier.weight(1f))
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

                // ENHANCED SECTION TABS
                ScrollableTabRow(
                    selectedTabIndex = selectedTab.ordinal,
                    edgePadding = 0.dp,
                    divider = {},
                    containerColor = Color.Transparent
                ) {
                    Tab(
                        selected = selectedTab == ProductDetailTab.OVERVIEW,
                        onClick = { selectedTab = ProductDetailTab.OVERVIEW },
                        text = { Text("Overview", fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = selectedTab == ProductDetailTab.SPECS,
                        onClick = { selectedTab = ProductDetailTab.SPECS },
                        text = { Text("Specs & Details", fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = selectedTab == ProductDetailTab.SHIPPING,
                        onClick = { selectedTab = ProductDetailTab.SHIPPING },
                        text = { Text("Shipping & Guarantee", fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = selectedTab == ProductDetailTab.REVIEWS,
                        onClick = { selectedTab = ProductDetailTab.REVIEWS },
                        text = { Text("Seller Reviews (${product.reviewCount})", fontWeight = FontWeight.Bold) }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Tab Content Display
                when (selectedTab) {
                    ProductDetailTab.OVERVIEW -> {
                        Column {
                            Text(
                                text = product.description,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onBackground.copy(0.85f),
                                lineHeight = 22.sp
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(color = GoldAccent.copy(0.12f), shape = RoundedCornerShape(10.dp)) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Verified, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Authenticity Guarantee: Verified authentic local listing in ${product.location}.", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                    ProductDetailTab.SPECS -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SpecRow("Category", product.category)
                            SpecRow("Condition", product.condition)
                            SpecRow("Available Quantity", "${product.stockCount} units")
                            SpecRow("Seller Name", product.sellerName)
                            SpecRow("Seller Verification", if (product.isVerifiedSeller) "Verified Isoko Partner" else "Standard Seller")
                            SpecRow("Listing Location", product.location)
                        }
                    }
                    ProductDetailTab.SHIPPING -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.DirectionsBus, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text("Express Courier Delivery", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text("Same-day in Bujumbura Mairie • 24-48h to Gitega, Ngozi, Kayanza", fontSize = 12.sp, color = TextSecondaryLight)
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text("Supported Payments", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text("Lumicash, Ecocash, Cash on Delivery, BCB Bank Transfer", fontSize = 12.sp, color = TextSecondaryLight)
                                }
                            }
                        }
                    }
                    ProductDetailTab.REVIEWS -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${product.rating}", fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, color = GoldAccent)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Row {
                                        repeat(5) {
                                            Icon(Icons.Default.Star, contentDescription = null, tint = GoldLight, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    Text("Based on ${product.reviewCount} customer ratings", fontSize = 11.sp, color = TextSecondaryLight)
                                }
                            }

                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("Gérard M. • Verified Buyer", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text("“Excellent product condition and fast response on Yaga Chat! Handled payment via Lumicash smoothly.”", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

                // Seller Card
                Text(text = "Seller Information", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(modifier = Modifier.height(10.dp))

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = EmeraldPrimary,
                            modifier = Modifier.size(52.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = product.sellerName.take(1).uppercase(),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(text = product.sellerName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                if (product.isVerifiedSeller) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(Icons.Default.Verified, contentDescription = "Verified", tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(text = product.sellerPhone, fontSize = 13.sp, color = TextSecondaryLight)
                            Text(text = "Active seller • Fast response", fontSize = 11.sp, color = EmeraldPrimary)
                        }

                        Surface(
                            color = EmeraldPrimary.copy(0.12f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "VERIFIED",
                                color = EmeraldPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    // Instant Order Checkout Dialog from Product Detail
    if (showCheckoutDialog) {
        OrderCheckoutDialog(
            product = product,
            onDismiss = { showCheckoutDialog = false },
            onConfirmOrder = { qty, address, payment, notes ->
                onPlaceOrder(qty, address, payment, notes)
                orderSuccessNotice = "Order placed & synced to Supabase! Seller ${product.sellerName} notified on Yaga Chat."
                showCheckoutDialog = false
            }
        )
    }
}

@Composable
fun SpecRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 12.sp, color = TextSecondaryLight)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun FeatureHighlightBox(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.height(6.dp))
            Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(subtitle, fontSize = 9.sp, color = TextSecondaryLight, maxLines = 1)
        }
    }
}
