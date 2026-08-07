package com.example.ui.screens.marketplace

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.OrderEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.UserEntity
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SellerDashboardScreen(
    products: List<ProductEntity>,
    orders: List<OrderEntity>,
    userProfile: UserEntity?,
    allConversations: List<ConversationEntity>,
    onCreateListing: () -> Unit,
    onRespondToReview: (orderId: String, response: String) -> Unit,
    onUpdateOrderStatus: (orderId: String, status: String) -> Unit,
    onRefresh: () -> Unit,
    onSelectConversation: (conversationId: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sellerId = userProfile?.userId ?: ""
    val myProducts = products.filter { it.sellerId == sellerId }
    val myOrders = orders.filter { it.sellerId == sellerId }
    val myReviews = myOrders.filter { it.rating != null }

    var selectedTab by remember { mutableStateOf(0) }
    var isRefreshing by remember { mutableStateOf(false) }

    // Draft responses for reviews
    val responseDrafts = remember { mutableStateMapOf<String, String>() }

    // Trigger initial refresh from Supabase
    LaunchedEffect(sellerId) {
        if (sellerId.isNotEmpty()) {
            isRefreshing = true
            onRefresh()
            isRefreshing = false
        }
    }

    // Calculations
    val totalRevenue = myOrders.filter { it.status == "DELIVERED" || it.status == "CONFIRMED" || it.status == "SHIPPED" }
        .sumOf { it.productPrice * it.quantity }
    val totalOrdersCount = myOrders.size
    val avgRating = if (myReviews.isNotEmpty()) {
        myReviews.mapNotNull { it.rating }.average()
    } else {
        4.8
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Seller Hub", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text(
                            text = if (userProfile?.accountType == "BUSINESS") userProfile.businessName else userProfile?.name ?: "Merchant",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            isRefreshing = true
                            onRefresh()
                            isRefreshing = false
                        }
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        floatingActionButton = {
            if (selectedTab == 0) {
                ExtendedFloatingActionButton(
                    onClick = onCreateListing,
                    containerColor = GoldAccent,
                    contentColor = Color.Black,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("List New Item", fontWeight = FontWeight.Bold) }
                )
            }
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Metrics Overview Banner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricCard(
                    title = "Revenue",
                    value = "${totalRevenue.toInt()} BIF",
                    icon = Icons.Default.ShoppingCart,
                    modifier = Modifier.weight(1f),
                    color = EmeraldPrimary
                )
                MetricCard(
                    title = "Orders",
                    value = "$totalOrdersCount",
                    icon = Icons.Default.Info,
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.secondary
                )
                MetricCard(
                    title = "Rating",
                    value = String.format("%.1f ★", avgRating),
                    icon = Icons.Default.Star,
                    modifier = Modifier.weight(1f),
                    color = GoldAccent
                )
            }

            // Tab Navigation
            val tabTitles = listOf("Orders (${myOrders.size})", "My Listings", "Reviews (${myReviews.size})", "Customer Chats", "Shop Profile")
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 16.dp,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = EmeraldPrimary
            ) {
                tabTitles.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(title, fontWeight = FontWeight.SemiBold) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Tab Content
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                when (selectedTab) {
                    0 -> OrdersTab(
                        orders = myOrders,
                        onUpdateStatus = { id, status -> onUpdateOrderStatus(id, status) }
                    )
                    1 -> ListingsTab(myProducts)
                    2 -> ReviewsTab(
                        reviews = myReviews,
                        responseDrafts = responseDrafts,
                        onRespondToReview = onRespondToReview
                    )
                    3 -> ChatsTab(
                        myProducts = myProducts,
                        allConversations = allConversations,
                        onSelectConversation = onSelectConversation
                    )
                    4 -> ShopProfileTab(userProfile)
                }
            }
        }
    }
}

@Composable
fun OrdersTab(
    orders: List<OrderEntity>,
    onUpdateStatus: (String, String) -> Unit
) {
    if (orders.isEmpty()) {
        EmptyStateView(
            icon = Icons.Default.ShoppingCart,
            title = "No Orders Yet",
            description = "When customers buy your items, you will see them here."
        )
    } else {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            items(orders) { order ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(order.productTitle, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text("Customer: ${order.buyerName}", style = MaterialTheme.typography.bodySmall)
                            }
                            Text("${(order.productPrice * order.quantity).toInt()} F", color = EmeraldPrimary, fontWeight = FontWeight.Bold)
                        }
                        
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Status: ", fontSize = 12.sp, color = Color.Gray)
                        Text(order.status, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                        
                        Spacer(modifier = Modifier.height(12.dp))
                        
                        // Status Update Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (order.status == "PENDING") {
                                Button(
                                    onClick = { onUpdateStatus(order.orderId, "CONFIRMED") },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Confirm", fontSize = 12.sp)
                                }
                            }
                            if (order.status == "CONFIRMED") {
                                Button(
                                    onClick = { onUpdateStatus(order.orderId, "SHIPPED") },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Ship Order", fontSize = 12.sp)
                                }
                            }
                            if (order.status == "SHIPPED") {
                                Button(
                                    onClick = { onUpdateStatus(order.orderId, "DELIVERED") },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Mark Delivered", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MetricCard(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
                Text(title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun ListingsTab(myProducts: List<ProductEntity>) {
    if (myProducts.isEmpty()) {
        EmptyStateView(
            icon = Icons.Default.Info,
            title = "No Listings",
            description = "You haven't listed any items for sale yet. Tap 'List New Item' below to start!"
        )
    } else {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            items(myProducts) { product ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (product.imageUrls.isNotEmpty()) {
                            AsyncImage(
                                model = product.imageUrls.firstOrNull(),
                                contentDescription = product.title,
                                modifier = Modifier
                                    .size(70.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(70.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(EmeraldPrimary.copy(alpha = 0.1f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.ShoppingCart, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(30.dp))
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(product.title, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(product.category, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${product.price.toInt()} ${product.currency}",
                                    color = EmeraldPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                ) {
                                    Text(
                                        text = product.condition,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }

                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "Stock: ${product.stockCount}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (product.isAvailable) {
                                Badge(containerColor = EmeraldPrimary.copy(alpha = 0.15f), contentColor = EmeraldPrimary) {
                                    Text("Active", modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            } else {
                                Badge(containerColor = Color.LightGray.copy(alpha = 0.4f), contentColor = Color.DarkGray) {
                                    Text("Sold Out", modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReviewsTab(
    reviews: List<OrderEntity>,
    responseDrafts: MutableMap<String, String>,
    onRespondToReview: (orderId: String, response: String) -> Unit
) {
    if (reviews.isEmpty()) {
        EmptyStateView(
            icon = Icons.Default.Star,
            title = "No Ratings Yet",
            description = "Once customers purchase your items and leave reviews, they will show up here."
        )
    } else {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            items(reviews) { review ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(review.buyerName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text("Bought: ${review.productTitle}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }

                            // Star indicator
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                repeat(5) { starIndex ->
                                    val isFilled = starIndex < (review.rating ?: 0)
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = null,
                                        tint = if (isFilled) GoldAccent else Color.LightGray,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Review comment
                        Text(
                            text = review.reviewComment ?: "No comment provided.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        // Response Section
                        if (review.sellerResponse.isNullOrBlank()) {
                            var responseText by remember { mutableStateOf(responseDrafts[review.orderId] ?: "") }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = responseText,
                                    onValueChange = {
                                        responseText = it
                                        responseDrafts[review.orderId] = it
                                    },
                                    placeholder = { Text("Write a public response...", fontSize = 14.sp) },
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = EmeraldPrimary,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                                    )
                                )

                                Button(
                                    onClick = {
                                        if (responseText.isNotBlank()) {
                                            onRespondToReview(review.orderId, responseText)
                                            responseText = ""
                                            responseDrafts.remove(review.orderId)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Icon(Icons.Default.Send, contentDescription = "Submit", modifier = Modifier.size(16.dp))
                                }
                            }
                        } else {
                            // Already responded
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .padding(12.dp)
                            ) {
                                Column {
                                    Text(
                                        text = "Your Public Response:",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = EmeraldPrimary
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = review.sellerResponse,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChatsTab(
    myProducts: List<ProductEntity>,
    allConversations: List<ConversationEntity>,
    onSelectConversation: (conversationId: String) -> Unit
) {
    // Filter chats related to seller orders/listings
    val sellerChats = allConversations.filter { conv ->
        conv.conversationId.startsWith("conv_order_") || conv.conversationId.contains("_prod_") || conv.conversationId.startsWith("shop_inquiry_")
    }

    if (sellerChats.isEmpty()) {
        EmptyStateView(
            icon = Icons.Default.Email,
            title = "No Customer Inquiries",
            description = "Conversations regarding your marketplace listings will appear here."
        )
    } else {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            items(sellerChats) { chat ->
                val associatedProductId = if (chat.conversationId.startsWith("conv_order_")) {
                    chat.conversationId.removePrefix("conv_order_").substringBefore("_")
                } else if (chat.conversationId.startsWith("shop_inquiry_")) {
                    chat.conversationId.removePrefix("shop_inquiry_").substringBefore("_")
                } else null

                val associatedProduct = myProducts.find { it.productId == associatedProductId }

                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.clickable { onSelectConversation(chat.conversationId) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(EmeraldPrimary.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = chat.participantName.take(1).uppercase(),
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary,
                                fontSize = 18.sp
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(chat.participantName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                if (associatedProduct != null) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        color = GoldAccent.copy(alpha = 0.2f),
                                        shape = RoundedCornerShape(4.dp)
                                    ) {
                                        Text(
                                            text = "INQUIRY",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF92400E),
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                            if (associatedProduct != null) {
                                Text(
                                    text = "Re: ${associatedProduct.title}",
                                    fontSize = 12.sp,
                                    color = EmeraldPrimary,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = chat.lastMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(onClick = { onSelectConversation(chat.conversationId) }) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "Open Chat", tint = Color.Gray)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ShopProfileTab(userProfile: UserEntity?) {
    if (userProfile == null) return

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Business Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (userProfile.avatarUrl.isNotEmpty()) {
                    AsyncImage(
                        model = userProfile.avatarUrl,
                        contentDescription = "Avatar",
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .border(2.dp, EmeraldPrimary, CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(EmeraldPrimary.copy(alpha = 0.2f))
                            .border(2.dp, EmeraldPrimary, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.AccountCircle, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(40.dp))
                    }
                }

                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (userProfile.accountType == "BUSINESS") userProfile.businessName else userProfile.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                        if (userProfile.verified) {
                            VerifiedBadge()
                        }
                    }

                    Text(
                        text = if (userProfile.accountType == "BUSINESS") userProfile.businessCategory else "Independent Seller",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Badge(
                        containerColor = if (userProfile.accountType == "BUSINESS") EmeraldPrimary.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (userProfile.accountType == "BUSINESS") EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    ) {
                        Text(
                            text = userProfile.accountType + " ACCOUNT",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            Divider()

            // Shop Info Rows
            ShopInfoRow(icon = Icons.Default.Info, label = "About", value = userProfile.bio)
            ShopInfoRow(icon = Icons.Default.Phone, label = "Phone Number", value = userProfile.phone.ifEmpty { "Not set" })
            ShopInfoRow(icon = Icons.Default.LocationOn, label = "Shop Location", value = if (userProfile.accountType == "BUSINESS") userProfile.businessAddress.ifEmpty { userProfile.location } else userProfile.location)
            
            if (userProfile.accountType == "BUSINESS") {
                ShopInfoRow(icon = Icons.Default.DateRange, label = "Working Hours", value = userProfile.businessHours.ifEmpty { "Mon - Fri, 8:00 AM - 5:00 PM" })
            }
        }
    }
}

@Composable
fun VerifiedBadge(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = EmeraldPrimary.copy(alpha = 0.1f),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "Verified",
                tint = EmeraldPrimary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = "Verified Seller",
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = EmeraldPrimary
            )
        }
    }
}

@Composable
fun ShopInfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
        Column {
            Text(label, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
fun EmptyStateView(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            modifier = Modifier.size(72.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}
