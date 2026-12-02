package com.example.ui.screens.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.OrderEntity
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.util.CurrencyFormatter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderHandlingScreen(
    order: OrderEntity,
    currentUserId: String? = null,
    onUpdateStatus: ((String, String) -> Unit)? = null,
    onBack: () -> Unit,
    preferredCurrency: String = "BIF"
) {
    BackHandler { onBack() }

    val totalAmount = remember(order.productPrice, order.quantity, preferredCurrency) {
        CurrencyFormatter.formatPrice(order.productPrice * order.quantity, preferredCurrency, "BIF")
    }
    val unitPriceFormatted = remember(order.productPrice, preferredCurrency) {
        CurrencyFormatter.formatPrice(order.productPrice, preferredCurrency, "BIF")
    }
    val formattedDate = remember(order.createdAt) {
        try {
            SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.US).format(Date(order.createdAt))
        } catch (_: Exception) {
            "Recent Order"
        }
    }

    val isSeller = currentUserId != null && currentUserId == order.sellerId
    val isBuyer = currentUserId != null && !isSeller && (currentUserId == order.buyerId || order.buyerId == "usr_self_101")
    val isCancelled = order.status.equals("CANCELLED", ignoreCase = true)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Order & Delivery Tracking", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("order_handling_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = EmeraldPrimary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Order Summary & Payment/Delivery Details Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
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
                            Column {
                                Text(
                                    text = "#ORD-${order.orderId.takeLast(6).uppercase()}",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 18.sp
                                )
                                Text(
                                    text = formattedDate,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = when (order.status) {
                                    "DELIVERED" -> EmeraldContainer
                                    "CANCELLED" -> MaterialTheme.colorScheme.errorContainer
                                    "SHIPPED" -> Color(0xFFDBEAFE)
                                    else -> GoldAccent.copy(alpha = 0.2f)
                                }
                            ) {
                                Text(
                                    text = order.status,
                                    color = when (order.status) {
                                        "DELIVERED" -> EmeraldDark
                                        "CANCELLED" -> MaterialTheme.colorScheme.error
                                        "SHIPPED" -> Color(0xFF1D4ED8)
                                        else -> Color(0xFF92400E)
                                    },
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        HorizontalDivider()

                        Text(order.productTitle, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Qty ${order.quantity} × $unitPriceFormatted",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = totalAmount,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                color = EmeraldPrimary
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DetailRow(
                                    icon = Icons.Default.Storefront,
                                    label = "Seller",
                                    value = order.sellerName
                                )
                                DetailRow(
                                    icon = Icons.Default.Person,
                                    label = "Buyer",
                                    value = buildString {
                                        append(order.buyerName.ifBlank { "Customer" })
                                        if (order.buyerPhone.isNotBlank()) append(" (${order.buyerPhone})")
                                    }
                                )
                                DetailRow(
                                    icon = Icons.Default.LocationOn,
                                    label = "Delivery",
                                    value = order.deliveryAddress.ifBlank { "Bujumbura Mairie" }
                                )
                                DetailRow(
                                    icon = Icons.Default.Payments,
                                    label = "Payment",
                                    value = order.paymentMethod.ifBlank { "Pay on Delivery (COD)" }
                                )
                                if (order.notes.isNotBlank()) {
                                    DetailRow(
                                        icon = Icons.Default.Notes,
                                        label = "Instructions",
                                        value = order.notes
                                    )
                                }
                            }
                        }

                        // Action Buttons for Seller or Buyer
                        if (onUpdateStatus != null && !isCancelled && order.status != "DELIVERED") {
                            if (isSeller) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (order.status == "PENDING") {
                                        OutlinedButton(
                                            onClick = { onUpdateStatus(order.orderId, "CANCELLED") },
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("seller_decline_order_button")
                                        ) {
                                            Text("Decline", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Button(
                                            onClick = { onUpdateStatus(order.orderId, "CONFIRMED") },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1.4f)
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("seller_confirm_order_button")
                                        ) {
                                            Text("Confirm Order", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    if (order.status == "CONFIRMED") {
                                        Button(
                                            onClick = { onUpdateStatus(order.orderId, "SHIPPED") },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("seller_ship_order_button")
                                        ) {
                                            Icon(Icons.Default.LocalShipping, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Dispatch & Ship Order", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    if (order.status == "SHIPPED") {
                                        Button(
                                            onClick = { onUpdateStatus(order.orderId, "DELIVERED") },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("seller_deliver_order_button")
                                        ) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Mark Delivered", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            } else if (isBuyer) {
                                Spacer(modifier = Modifier.height(4.dp))
                                if (order.status == "PENDING") {
                                    OutlinedButton(
                                        onClick = { onUpdateStatus(order.orderId, "CANCELLED") },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("buyer_cancel_order_button")
                                    ) {
                                        Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Cancel Order", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                if (order.status == "SHIPPED") {
                                    Button(
                                        onClick = { onUpdateStatus(order.orderId, "DELIVERED") },
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("buyer_confirm_delivery_button")
                                    ) {
                                        Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Confirm Delivery Received", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Delivery Progress Section
            if (isCancelled) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("order_cancelled_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Cancel,
                                contentDescription = "Cancelled",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Order Cancelled",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = "This order was cancelled and product stock has been restored.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
            } else {
                item {
                    Text("Delivery Progress", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(modifier = Modifier.height(12.dp))

                    val steps = listOf("Order Placed", "Confirmed", "Shipped", "Delivered")
                    val statusMap = mapOf(
                        "PENDING" to 0,
                        "CONFIRMED" to 1,
                        "SHIPPED" to 2,
                        "DELIVERED" to 3
                    )
                    val currentIndex = statusMap[order.status] ?: 0

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                            HorizontalDivider(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp),
                                thickness = 2.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            HorizontalDivider(
                                modifier = Modifier
                                    .fillMaxWidth(fraction = (currentIndex.toFloat() / (steps.size - 1)).coerceAtLeast(0.01f))
                                    .padding(horizontal = 24.dp),
                                thickness = 2.dp,
                                color = EmeraldPrimary
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                steps.forEachIndexed { index, _ ->
                                    Surface(
                                        shape = CircleShape,
                                        color = if (index <= currentIndex) EmeraldPrimary else MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(2.dp, if (index <= currentIndex) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.size(16.dp)
                                    ) {}
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            steps.forEachIndexed { index, label ->
                                Text(
                                    text = label,
                                    fontSize = 10.sp,
                                    fontWeight = if (index == currentIndex) FontWeight.Bold else FontWeight.Normal,
                                    color = if (index <= currentIndex) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(68.dp),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Fulfillment Timeline", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }

                val stepsDisplay = listOf(
                    "Order Placed" to "Order submitted to ${order.sellerName}",
                    "Confirmed" to "Seller verified availability & payment details",
                    "Dispatched / Shipped" to "Package en route to ${order.deliveryAddress.ifBlank { "destination" }}",
                    "Delivered" to "Package received and order completed"
                )
                val statusMap = mapOf("PENDING" to 0, "CONFIRMED" to 1, "SHIPPED" to 2, "DELIVERED" to 3)
                val currentIdx = statusMap[order.status] ?: 0

                items(stepsDisplay.size) { index ->
                    val (title, subtitle) = stepsDisplay[index]
                    val reached = index <= currentIdx
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (reached) Icons.Default.CheckCircle else Icons.Default.Schedule,
                                contentDescription = null,
                                tint = if (reached) EmeraldPrimary else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = title,
                                    fontWeight = if (reached) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 14.sp,
                                    color = if (reached) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = subtitle,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (index < stepsDisplay.size - 1) {
                            Box(
                                modifier = Modifier
                                    .padding(start = 11.dp, top = 4.dp, bottom = 4.dp)
                                    .width(2.dp)
                                    .height(20.dp)
                                    .background(if (index < currentIdx) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = EmeraldPrimary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Text(
            text = "$label:",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(74.dp)
        )
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}
