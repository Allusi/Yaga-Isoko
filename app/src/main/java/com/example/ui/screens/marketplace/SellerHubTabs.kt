package com.example.ui.screens.marketplace

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entity.OrderEntity
import com.example.data.local.entity.ProductEntity
import com.example.ui.theme.*
import com.example.util.CurrencyFormatter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun LazyListScope.ordersTabItems(
    orders: List<OrderEntity>,
    filteredOrders: List<OrderEntity>,
    products: List<ProductEntity>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    selectedFilter: String,
    onFilterSelected: (String) -> Unit,
    onUpdateStatus: (String, String) -> Unit,
    onOrderClick: (OrderEntity) -> Unit,
    onChatWithBuyer: (OrderEntity) -> Unit,
    preferredCurrency: String,
    context: Context
) {
    item(key = "orders_search_and_filters") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                placeholder = { Text("Search by buyer, item, or Order ID...", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = EmeraldPrimary) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = EmeraldPrimary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                )
            )

            val filterOptions = listOf("ALL", "PENDING", "CONFIRMED", "SHIPPED", "DELIVERED", "CANCELLED")
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 4.dp)
            ) {
                items(filterOptions) { filter ->
                    val count = when (filter) {
                        "ALL" -> orders.size
                        else -> orders.count { it.status == filter }
                    }
                    val isSelected = selectedFilter == filter
                    FilterChip(
                        selected = isSelected,
                        onClick = { onFilterSelected(filter) },
                        label = {
                            Text(
                                text = when (filter) {
                                    "ALL" -> "All ($count)"
                                    "PENDING" -> "Pending ($count)"
                                    "CONFIRMED" -> "Confirmed ($count)"
                                    "SHIPPED" -> "Shipped ($count)"
                                    "DELIVERED" -> "Delivered ($count)"
                                    "CANCELLED" -> "Cancelled ($count)"
                                    else -> "$filter ($count)"
                                },
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 12.sp
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldContainer,
                            selectedLabelColor = EmeraldDark
                        )
                    )
                }
            }
        }
    }

    if (filteredOrders.isEmpty()) {
        item(key = "orders_empty") {
            EmptyStateView(
                icon = Icons.Default.LocalShipping,
                title = if (searchQuery.isNotEmpty()) "No Matching Orders" else "No Orders Found",
                description = if (searchQuery.isNotEmpty()) "Try searching for a different buyer name or product title." else "When customers buy your items, you will see them here with complete shipping details."
            )
        }
    } else {
        items(filteredOrders, key = { it.orderId }) { order ->
            val matchedProduct = products.find { it.productId == order.productId }
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                ModernOrderCard(
                    order = order,
                    product = matchedProduct,
                    onUpdateStatus = onUpdateStatus,
                    onOrderClick = onOrderClick,
                    onCallBuyer = { phone ->
                        if (phone.isNotBlank()) {
                            try {
                                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
                                context.startActivity(intent)
                            } catch (e: Exception) {
                                Toast.makeText(context, "Cannot open dialer: $phone", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            Toast.makeText(context, "No phone number available for this buyer", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onChatBuyer = { onChatWithBuyer(order) },
                    preferredCurrency = preferredCurrency
                )
            }
        }
    }
}

fun LazyListScope.listingsTabItems(
    myProducts: List<ProductEntity>,
    filteredProducts: List<ProductEntity>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    stockFilter: String,
    onStockFilterSelected: (String) -> Unit,
    preferredCurrency: String,
    onEditProduct: (ProductEntity) -> Unit,
    onQuickUpdateStock: ((ProductEntity, Int, Boolean) -> Unit)?
) {
    item(key = "listings_header_and_filters") {
        val totalUnits = remember(myProducts) { myProducts.sumOf { it.stockCount.coerceAtLeast(0) } }
        val catalogValueBif = remember(myProducts) {
            myProducts.sumOf { prod ->
                CurrencyFormatter.toBif(prod.price * prod.stockCount.coerceAtLeast(0), prod.currency.ifBlank { "BIF" })
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            if (myProducts.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = EmeraldContainer.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$totalUnits total units across ${myProducts.size} items",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = EmeraldDark
                        )
                        Text(
                            text = "Est. ${CurrencyFormatter.formatCompactPrice(catalogValueBif, preferredCurrency)}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = EmeraldDark
                        )
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                placeholder = { Text("Search your catalog...", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = EmeraldPrimary) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = EmeraldPrimary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                )
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 4.dp)
            ) {
                item {
                    FilterChip(
                        selected = stockFilter == "ALL",
                        onClick = { onStockFilterSelected("ALL") },
                        label = { Text("All (${myProducts.size})", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = EmeraldContainer, selectedLabelColor = EmeraldDark)
                    )
                }
                item {
                    val activeCount = myProducts.count { it.isAvailable && it.stockCount > 0 }
                    FilterChip(
                        selected = stockFilter == "ACTIVE",
                        onClick = { onStockFilterSelected("ACTIVE") },
                        label = { Text("Active ($activeCount)", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = EmeraldContainer, selectedLabelColor = EmeraldDark)
                    )
                }
                item {
                    val lowCount = myProducts.count { it.stockCount in 1..4 && it.isAvailable }
                    FilterChip(
                        selected = stockFilter == "LOW_STOCK",
                        onClick = { onStockFilterSelected("LOW_STOCK") },
                        label = { Text("Low Stock ($lowCount)", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = GoldAccent.copy(alpha = 0.2f), selectedLabelColor = Color(0xFF92400E))
                    )
                }
                item {
                    val outCount = myProducts.count { it.stockCount == 0 || !it.isAvailable }
                    FilterChip(
                        selected = stockFilter == "OUT_OF_STOCK",
                        onClick = { onStockFilterSelected("OUT_OF_STOCK") },
                        label = { Text("Out of Stock ($outCount)", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFFFEE2E2), selectedLabelColor = Color(0xFFB91C1C))
                    )
                }
            }
        }
    }

    if (filteredProducts.isEmpty()) {
        item(key = "listings_empty") {
            EmptyStateView(
                icon = Icons.Default.Inventory,
                title = if (myProducts.isEmpty()) "No Items Listed Yet" else "No Matching Items",
                description = if (myProducts.isEmpty()) "Tap '+ List New Item' to add your first product with photos and pricing." else "Try clearing your search query or choosing another stock filter."
            )
        }
    } else {
        items(filteredProducts, key = { it.productId }) { product ->
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                ModernListingCard(
                    product = product,
                    preferredCurrency = preferredCurrency,
                    onEdit = { onEditProduct(product) },
                    onQuickUpdateStock = onQuickUpdateStock
                )
            }
        }
    }
}

@Composable
private fun ModernOrderCard(
    order: OrderEntity,
    product: ProductEntity?,
    onUpdateStatus: (String, String) -> Unit,
    onOrderClick: (OrderEntity) -> Unit,
    onCallBuyer: (String) -> Unit,
    onChatBuyer: () -> Unit,
    preferredCurrency: String = "BIF"
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val sourceCurrency = remember(product?.currency) { product?.currency?.ifBlank { "BIF" } ?: "BIF" }
    val unitPriceFormatted = remember(order.productPrice, sourceCurrency, preferredCurrency) {
        CurrencyFormatter.formatPrice(order.productPrice, preferredCurrency, sourceCurrency)
    }
    val totalAmountFormatted = remember(order.productPrice, order.quantity, sourceCurrency, preferredCurrency) {
        CurrencyFormatter.formatPrice(order.productPrice * order.quantity, preferredCurrency, sourceCurrency)
    }
    val orderDate = remember(order.createdAt) {
        try {
            SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.US).format(Date(order.createdAt))
        } catch (e: Exception) {
            "Recent Order"
        }
    }
    val isExpress = order.deliveryAddress.contains("Express", ignoreCase = true)
    val isGiftOrder = order.notes.contains("[GIFT:") || order.paymentMethod.contains("Gift", ignoreCase = true)
    val isAwaitingGiftAddress = isGiftOrder && order.deliveryAddress.contains("Awaiting recipient", ignoreCase = true)
    val isPrepaid = order.paymentMethod.contains("Lumicash", ignoreCase = true) ||
        order.paymentMethod.contains("Ecocash", ignoreCase = true) ||
        order.paymentMethod.contains("BCB", ignoreCase = true) ||
        order.paymentMethod.contains("Prepaid", ignoreCase = true) ||
        order.paymentMethod.contains("Card", ignoreCase = true)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (order.status == "PENDING") 1.3.dp else 1.dp,
            color = if (order.status == "PENDING") GoldAccent.copy(alpha = 0.65f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOrderClick(order) }
            .testTag("seller_order_card_${order.orderId}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "#ORD-${order.orderId.takeLast(6).uppercase()}",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (isGiftOrder) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = GoldAccent
                            ) {
                                Text(
                                    text = "GIFT",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.Black,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (isExpress) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFFEF3C7)
                            ) {
                                Text(
                                    text = "EXPRESS",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFFB45309),
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isPrepaid) EmeraldContainer else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = if (isPrepaid) "PREPAID" else "COD",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isPrepaid) EmeraldDark else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = orderDate,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OrderStatusBadge(status = order.status)
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val imageUrl = product?.imageUrls?.firstOrNull()
                if (!imageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = order.productTitle,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(EmeraldContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.ShoppingCart,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = order.productTitle,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Qty: ${order.quantity} × $unitPriceFormatted",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = totalAmountFormatted,
                    color = EmeraldPrimary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = order.buyerName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            IconButton(
                                onClick = {
                                    val summary = "#ORD-${order.orderId.takeLast(6).uppercase()} | ${order.buyerName} | ${order.productTitle} x${order.quantity} | ${order.deliveryAddress} | ${order.paymentMethod}"
                                    clipboardManager.setText(AnnotatedString(summary))
                                    Toast.makeText(context, "Order summary copied!", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "Copy Order Summary",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            if (order.buyerPhone.isNotBlank()) {
                                IconButton(
                                    onClick = { onCallBuyer(order.buyerPhone) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        Icons.Default.Phone,
                                        contentDescription = "Call Buyer",
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = onChatBuyer,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    Icons.Default.Chat,
                                    contentDescription = "Chat Buyer",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = Color.Gray,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = order.deliveryAddress.ifBlank { "Bujumbura Mairie" },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Payments,
                            contentDescription = null,
                            tint = GoldAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = order.paymentMethod.ifBlank { "Cash on Delivery (COD)" },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF92400E)
                        )
                    }

                    if (order.notes.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Buyer Note: \"${order.notes}\"",
                            fontSize = 11.sp,
                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            OrderFulfillmentStepper(status = order.status)

            Spacer(modifier = Modifier.height(10.dp))

            if (isAwaitingGiftAddress && order.status == "PENDING") {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFEF3C7),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.LockClock, contentDescription = null, tint = Color(0xFF92400E), modifier = Modifier.size(16.dp))
                        Text(
                            text = "Waiting for gift recipient to unwrap & enter private delivery address before dispatch.",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF92400E)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (order.status) {
                    "PENDING" -> {
                        OutlinedButton(
                            onClick = { onUpdateStatus(order.orderId, "CANCELLED") },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("seller_decline_order_${order.orderId}"),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444))
                        ) {
                            Text("Decline", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }

                        Button(
                            onClick = { onUpdateStatus(order.orderId, "CONFIRMED") },
                            enabled = !isAwaitingGiftAddress,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.5f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("seller_confirm_order_${order.orderId}")
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isAwaitingGiftAddress) "Awaiting Unwrap" else "Confirm Order",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    "CONFIRMED" -> {
                        Button(
                            onClick = { onUpdateStatus(order.orderId, "SHIPPED") },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("seller_ship_order_${order.orderId}")
                        ) {
                            Icon(Icons.Default.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Mark as Dispatched / Shipped", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    "SHIPPED" -> {
                        Button(
                            onClick = { onUpdateStatus(order.orderId, "DELIVERED") },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("seller_deliver_order_${order.orderId}")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Confirm Delivered to Buyer", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    "DELIVERED" -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = EmeraldContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldDark, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (order.rating != null) {
                                        "Fulfilled • Rated ${order.rating}★ by Buyer"
                                    } else {
                                        "Order Fulfilled & Closed"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldDark
                                )
                            }
                        }
                    }
                    else -> {
                        Text(
                            text = "Order Status: ${order.status}",
                            fontSize = 12.sp,
                            color = Color.Gray,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderStatusBadge(status: String) {
    val (bgColor, textColor, label) = when (status) {
        "PENDING" -> Triple(Color(0xFFFEF3C7), Color(0xFFB45309), "PENDING")
        "CONFIRMED" -> Triple(Color(0xFFDBEAFE), Color(0xFF1D4ED8), "CONFIRMED")
        "SHIPPED" -> Triple(Color(0xFFEDE9FE), Color(0xFF6D28D9), "IN TRANSIT")
        "DELIVERED" -> Triple(EmeraldContainer, EmeraldDark, "DELIVERED")
        "CANCELLED" -> Triple(Color(0xFFFEE2E2), Color(0xFFB91C1C), "CANCELLED")
        else -> Triple(Color(0xFFF3F4F6), Color(0xFF374151), status)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun OrderFulfillmentStepper(status: String) {
    val steps = listOf("Placed", "Confirmed", "Shipped", "Delivered")
    val currentStep = when (status) {
        "PENDING" -> 0
        "CONFIRMED" -> 1
        "SHIPPED" -> 2
        "DELIVERED" -> 3
        else -> -1
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        steps.forEachIndexed { index, title ->
            val isDone = currentStep >= index
            val isCurrent = currentStep == index

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(
                            if (isDone) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isDone) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = title,
                    fontSize = 9.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                    color = if (isDone) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (index < steps.size - 1) {
                HorizontalDivider(
                    modifier = Modifier
                        .weight(0.8f)
                        .padding(bottom = 14.dp),
                    color = if (currentStep > index) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant,
                    thickness = 2.dp
                )
            }
        }
    }
}

@Composable
private fun ModernListingCard(
    product: ProductEntity,
    preferredCurrency: String = "BIF",
    onEdit: () -> Unit,
    onQuickUpdateStock: ((ProductEntity, Int, Boolean) -> Unit)? = null
) {
    val formattedPrice = remember(product.price, product.currency, preferredCurrency) {
        CurrencyFormatter.formatPrice(
            amount = product.price,
            targetCurrency = preferredCurrency,
            sourceCurrency = product.currency.ifBlank { "BIF" }
        )
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onEdit() }
            .testTag("seller_listing_card_${product.productId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(72.dp)) {
                    if (product.imageUrls.isNotEmpty()) {
                        AsyncImage(
                            model = product.imageUrls.first(),
                            contentDescription = product.title,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(EmeraldContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.ShoppingBag,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(4.dp)
                    ) {
                        Text(
                            text = product.condition.take(4).uppercase(),
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = product.title,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )

                        val isRecentlyListed = remember(product.createdAt) {
                            val diff = System.currentTimeMillis() - product.createdAt
                            diff in 0L..(48 * 60 * 60 * 1000L)
                        }
                        if (isRecentlyListed) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xFFFF3D00).copy(alpha = 0.15f)
                            ) {
                                Text(
                                    text = "NEW",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFFFF3D00),
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = "${product.category} • ${product.location}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = formattedPrice,
                            color = EmeraldPrimary,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )

                        when {
                            !product.isAvailable && product.stockCount > 0 -> {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = "Paused (${product.stockCount})",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            !product.isAvailable || product.stockCount == 0 -> {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFFEE2E2)
                                ) {
                                    Text(
                                        text = "Sold Out",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFB91C1C),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            product.stockCount in 1..4 -> {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = GoldAccent.copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        text = "Only ${product.stockCount} left!",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF92400E),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            else -> {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = EmeraldContainer
                                ) {
                                    Text(
                                        text = "${product.stockCount} in stock",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldDark,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                FilledTonalIconButton(
                    onClick = onEdit,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = "Edit Listing",
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (onQuickUpdateStock != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Stock:",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        IconButton(
                            onClick = {
                                val nextStock = (product.stockCount - 1).coerceAtLeast(0)
                                onQuickUpdateStock(product, nextStock, nextStock > 0 && product.isAvailable)
                            },
                            enabled = product.stockCount > 0,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("seller_stock_minus_${product.productId}")
                        ) {
                            Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Decrease Stock", modifier = Modifier.size(20.dp))
                        }
                        Text(
                            text = "${product.stockCount}",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )
                        IconButton(
                            onClick = {
                                val nextStock = product.stockCount + 1
                                onQuickUpdateStock(product, nextStock, true)
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("seller_stock_plus_${product.productId}")
                        ) {
                            Icon(Icons.Default.AddCircleOutline, contentDescription = "Increase Stock", tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            if (product.stockCount == 0 && !product.isAvailable) {
                                onQuickUpdateStock(product, 1, true)
                            } else {
                                onQuickUpdateStock(product, product.stockCount, !product.isAvailable)
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .testTag("seller_toggle_available_${product.productId}")
                    ) {
                        Icon(
                            imageVector = if (product.isAvailable && product.stockCount > 0) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = when {
                                product.stockCount == 0 -> "Restock +1"
                                product.isAvailable -> "Pause"
                                else -> "Resume"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
