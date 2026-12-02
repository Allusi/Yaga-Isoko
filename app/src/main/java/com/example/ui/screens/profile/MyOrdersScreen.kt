package com.example.ui.screens.profile

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.OrderEntity
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.util.CurrencyFormatter
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyOrdersScreen(
    orders: List<OrderEntity>,
    userId: String?,
    onSubmitReview: (OrderEntity, Int, String) -> Unit,
    onTrackOrder: (OrderEntity) -> Unit = {},
    onUpdateOrderStatus: ((String, String) -> Unit)? = null,
    onBack: () -> Unit,
    preferredCurrency: String = "BIF",
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val myOrders = remember(orders, userId) {
        orders.filter { it.buyerId == userId || it.buyerId == "usr_self_101" }
            .sortedByDescending { it.createdAt }
    }
    var selectedFilter by remember { mutableStateOf("ALL") }

    val filteredOrders = remember(myOrders, selectedFilter) {
        when (selectedFilter) {
            "ACTIVE" -> myOrders.filter { it.status in listOf("PENDING", "CONFIRMED", "SHIPPED") }
            "DELIVERED" -> myOrders.filter { it.status == "DELIVERED" }
            "CANCELLED" -> myOrders.filter { it.status == "CANCELLED" }
            else -> myOrders
        }
    }

    var selectedOrderForReview by remember { mutableStateOf<OrderEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("My Orders & Deliveries", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("my_orders_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            val filterTabs = listOf(
                "ALL" to "All (${myOrders.size})",
                "ACTIVE" to "Active (${myOrders.count { it.status in listOf("PENDING", "CONFIRMED", "SHIPPED") }})",
                "DELIVERED" to "Delivered (${myOrders.count { it.status == "DELIVERED" }})",
                "CANCELLED" to "Cancelled (${myOrders.count { it.status == "CANCELLED" }})"
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 12.dp)
            ) {
                items(filterTabs) { (key, label) ->
                    val isSelected = selectedFilter == key
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedFilter = key },
                        label = {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldContainer,
                            selectedLabelColor = EmeraldDark
                        ),
                        modifier = Modifier.testTag("orders_filter_${key.lowercase()}")
                    )
                }
            }

            if (filteredOrders.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.LocalShipping,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (myOrders.isEmpty()) "You have no orders yet." else "No orders in this category.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(filteredOrders, key = { it.orderId }) { order ->
                        val totalFormatted = CurrencyFormatter.formatPrice(
                            amount = order.productPrice * order.quantity,
                            targetCurrency = preferredCurrency,
                            sourceCurrency = "BIF"
                        )
                        val dateText = try {
                            SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(order.createdAt))
                        } catch (_: Exception) {
                            ""
                        }

                        Card(
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onTrackOrder(order) }
                                .testTag("my_order_card_${order.orderId}")
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "#ORD-${order.orderId.takeLast(6).uppercase()}${if (dateText.isNotBlank()) " • $dateText" else ""}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Surface(
                                        color = when (order.status) {
                                            "DELIVERED" -> EmeraldContainer
                                            "CANCELLED" -> MaterialTheme.colorScheme.errorContainer
                                            "SHIPPED" -> Color(0xFFDBEAFE)
                                            else -> GoldAccent.copy(alpha = 0.2f)
                                        },
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = order.status,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = when (order.status) {
                                                "DELIVERED" -> EmeraldDark
                                                "CANCELLED" -> MaterialTheme.colorScheme.error
                                                "SHIPPED" -> Color(0xFF1D4ED8)
                                                else -> Color(0xFF92400E)
                                            }
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = order.productTitle,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = totalFormatted,
                                        color = EmeraldPrimary,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.sp
                                    )
                                }

                                Text(
                                    text = "Qty: ${order.quantity} • Seller: ${order.sellerName}",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = order.deliveryAddress.ifBlank { "Bujumbura Mairie" },
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.Payments, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = order.paymentMethod.ifBlank { "Pay on Delivery (COD)" },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onTrackOrder(order) },
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("track_order_button_${order.orderId}")
                                    ) {
                                        Icon(Icons.Default.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Track", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }

                                    if (order.status == "PENDING" && onUpdateOrderStatus != null) {
                                        OutlinedButton(
                                            onClick = { onUpdateOrderStatus(order.orderId, "CANCELLED") },
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("cancel_order_button_${order.orderId}")
                                        ) {
                                            Text("Cancel Order", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    if (order.status == "SHIPPED" && onUpdateOrderStatus != null) {
                                        Button(
                                            onClick = { onUpdateOrderStatus(order.orderId, "DELIVERED") },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .weight(1.3f)
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("confirm_received_button_${order.orderId}")
                                        ) {
                                            Text("Confirm Received", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                if (order.status == "DELIVERED") {
                                    if (order.rating == null) {
                                        Button(
                                            onClick = { selectedOrderForReview = order },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("leave_review_button_${order.orderId}")
                                        ) {
                                            Text("Leave a Review", fontWeight = FontWeight.Bold)
                                        }
                                    } else {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                repeat(5) { i ->
                                                    Icon(
                                                        imageVector = if (i < order.rating) Icons.Default.Star else Icons.Default.StarBorder,
                                                        contentDescription = null,
                                                        tint = GoldAccent,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = "Your Review",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (!order.reviewComment.isNullOrBlank()) {
                                                Text(order.reviewComment, fontSize = 13.sp)
                                            }
                                            if (!order.sellerResponse.isNullOrBlank()) {
                                                Surface(
                                                    color = EmeraldContainer.copy(alpha = 0.5f),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text(
                                                        text = "Seller reply: ${order.sellerResponse}",
                                                        fontSize = 12.sp,
                                                        color = EmeraldDark,
                                                        modifier = Modifier.padding(8.dp)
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
            }
        }
    }

    if (selectedOrderForReview != null) {
        ReviewDialog(
            order = selectedOrderForReview!!,
            onDismiss = { selectedOrderForReview = null },
            onSubmit = { rating, comment ->
                onSubmitReview(selectedOrderForReview!!, rating, comment)
                selectedOrderForReview = null
            }
        )
    }
}

@Composable
fun ReviewDialog(
    order: OrderEntity,
    onDismiss: () -> Unit,
    onSubmit: (Int, String) -> Unit
) {
    var rating by remember { mutableIntStateOf(5) }
    var comment by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Review '${order.productTitle}'") },
        text = {
            Column {
                Text("Rate your purchase out of 5 stars:", fontSize = 14.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Row {
                    repeat(5) { i ->
                        val isSelected = i < rating
                        val scale by animateFloatAsState(
                            targetValue = if (isSelected) 1.25f else 1.0f,
                            animationSpec = spring(dampingRatio = 0.4f, stiffness = 400f),
                            label = "star_scale_$i"
                        )
                        IconButton(onClick = { rating = i + 1 }) {
                            Icon(
                                imageVector = if (isSelected) Icons.Default.Star else Icons.Default.StarBorder,
                                contentDescription = "Rate ${i + 1} stars",
                                tint = GoldAccent,
                                modifier = Modifier
                                    .size(32.dp)
                                    .graphicsLayer(scaleX = scale, scaleY = scale)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Add a comment (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSubmit(rating, comment) }, colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)) {
                Text("Submit Review")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
