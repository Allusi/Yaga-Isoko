package com.example.ui.screens.marketplace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.local.entity.OrderEntity
import com.example.data.local.entity.ProductEntity
import com.example.ui.theme.*
import com.example.util.CurrencyFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Computes order revenue in BIF using the matching product's currency when available.
 */
fun computeOrdersRevenueBif(
    orders: List<OrderEntity>,
    products: List<ProductEntity>
): Double {
    val currencyByProductId = products.associate { it.productId to it.currency.ifBlank { "BIF" } }
    return orders.sumOf { order ->
        val srcCurrency = currencyByProductId[order.productId] ?: "BIF"
        CurrencyFormatter.toBif(order.productPrice * order.quantity, srcCurrency)
    }
}

@Composable
fun MerchantHeroCommandCard(
    totalRevenueBif: Double,
    completedOrdersCount: Int,
    totalOrdersCount: Int,
    pendingOrdersCount: Int,
    avgRating: Double?,
    reviewsCount: Int,
    activeProductsCount: Int,
    totalProductsCount: Int,
    lowStockCount: Int,
    preferredCurrency: String,
    onOpenAnalytics: () -> Unit,
    onNavigateTab: (Int, String?) -> Unit
) {
    val formattedRevenue = remember(totalRevenueBif, preferredCurrency) {
        CurrencyFormatter.formatPrice(totalRevenueBif, preferredCurrency, "BIF")
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = EmeraldDark),
        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.4f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("seller_hub_hero_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF064E3B), EmeraldDark, EmeraldPrimary)
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.TrendingUp,
                                contentDescription = null,
                                tint = GoldLight,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "MERCHANT REVENUE",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White.copy(alpha = 0.8f),
                                letterSpacing = 0.8.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = formattedRevenue,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$completedOrdersCount active/settled of $totalOrdersCount orders",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White.copy(alpha = 0.16f),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenAnalytics() }
                            .testTag("seller_analytics_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Analytics,
                                contentDescription = "Open Store Analytics",
                                tint = GoldLight,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Analytics",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }

                // 3-KPI Compact Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HeroKpiPill(
                        label = "Orders",
                        value = "$totalOrdersCount",
                        sub = if (pendingOrdersCount > 0) "$pendingOrdersCount pending" else "Up to date",
                        highlight = pendingOrdersCount > 0,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onNavigateTab(0, if (pendingOrdersCount > 0) "PENDING" else "ALL") }
                    )
                    HeroKpiPill(
                        label = "Rating",
                        value = if (avgRating != null && reviewsCount > 0) String.format(Locale.US, "%.1f ★", avgRating) else "New",
                        sub = if (reviewsCount > 0) "$reviewsCount reviews" else "No reviews yet",
                        highlight = false,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onNavigateTab(2, null) }
                    )
                    HeroKpiPill(
                        label = "Catalog",
                        value = "$activeProductsCount/$totalProductsCount",
                        sub = if (lowStockCount > 0) "$lowStockCount low stock" else "Healthy",
                        highlight = lowStockCount > 0,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onNavigateTab(1, if (lowStockCount > 0) "LOW_STOCK" else "ALL") }
                    )
                }
            }
        }
    }
}

@Composable
fun MerchantAnalyticsDialog(
    totalRevenueBif: Double,
    deliveredRevenueBif: Double,
    pendingRevenueBif: Double,
    orders: List<OrderEntity>,
    products: List<ProductEntity>,
    preferredCurrency: String,
    onDismiss: () -> Unit
) {
    val nonCancelledCount = remember(orders) { orders.count { it.status != "CANCELLED" } }
    val deliveredCount = remember(orders) { orders.count { it.status == "DELIVERED" } }
    val cancelledCount = remember(orders) { orders.count { it.status == "CANCELLED" } }
    val fulfillmentRatio = if (nonCancelledCount > 0) {
        (deliveredCount.toFloat() / nonCancelledCount.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val codCount = orders.count { it.paymentMethod.contains("COD", ignoreCase = true) || it.paymentMethod.contains("Delivery", ignoreCase = true) || it.paymentMethod.isBlank() }
    val momoCount = orders.count { it.paymentMethod.contains("Lumicash", ignoreCase = true) || it.paymentMethod.contains("Ecocash", ignoreCase = true) }
    val bankCount = orders.count { it.paymentMethod.contains("BCB", ignoreCase = true) }
    val avgOrderBif = if (nonCancelledCount > 0) {
        computeOrdersRevenueBif(orders.filter { it.status != "CANCELLED" }, products) / nonCancelledCount
    } else 0.0

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("seller_analytics_dialog")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(EmeraldContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Analytics, contentDescription = null, tint = EmeraldDark, modifier = Modifier.size(20.dp))
                        }
                        Column {
                            Text("Store Analytics", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                            Text("Live sales & fulfillment breakdown", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close Analytics")
                    }
                }

                // Revenue split
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = EmeraldContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AnalyticsStatRow("Active & Settled Revenue", CurrencyFormatter.formatPrice(totalRevenueBif, preferredCurrency, "BIF"), EmeraldDark)
                        AnalyticsStatRow("Delivered Revenue", CurrencyFormatter.formatPrice(deliveredRevenueBif, preferredCurrency, "BIF"), EmeraldPrimary)
                        AnalyticsStatRow("Pending Confirmation", CurrencyFormatter.formatPrice(pendingRevenueBif, preferredCurrency, "BIF"), Color(0xFF92400E))
                        AnalyticsStatRow("Average Order Value", CurrencyFormatter.formatPrice(avgOrderBif, preferredCurrency, "BIF"), MaterialTheme.colorScheme.onSurface)
                    }
                }

                // Fulfillment Rate
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Fulfillment Rate", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("${(fulfillmentRatio * 100).roundToInt()}% ($deliveredCount/$nonCancelledCount)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                    }
                    LinearProgressIndicator(
                        progress = { fulfillmentRatio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = EmeraldPrimary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    if (cancelledCount > 0) {
                        Text("$cancelledCount cancelled order(s) excluded", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                // Payment Mix
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Payment Method Mix", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("COD: $codCount", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("Mobile Money: $momoCount", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = EmeraldDark)
                            Text("BCB: $bankCount", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF92400E))
                        }
                    }
                }

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Done", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AnalyticsStatRow(
    label: String,
    value: String,
    valueColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = valueColor)
    }
}

@Composable
private fun HeroKpiPill(
    label: String,
    value: String,
    sub: String,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = if (highlight) 0.22f else 0.13f),
        border = if (highlight) BorderStroke(1.dp, GoldLight.copy(alpha = 0.7f)) else null,
        modifier = modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = label,
                fontSize = 10.sp,
                color = Color.White.copy(alpha = 0.75f),
                maxLines = 1
            )
            Text(
                text = value,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (highlight) GoldLight else Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SellerActionAlertsRow(
    pendingOrdersCount: Int,
    lowStockCount: Int,
    outOfStockCount: Int,
    unrepliedReviewsCount: Int,
    inquiriesCount: Int,
    onCreateListing: () -> Unit,
    onViewPendingOrders: () -> Unit,
    onViewLowStock: () -> Unit,
    onViewUnrepliedReviews: () -> Unit,
    onViewInquiries: () -> Unit,
    onViewShopProfile: () -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            SellerShortcutPill(
                icon = Icons.Default.Add,
                label = "New Listing",
                containerColor = GoldAccent.copy(alpha = 0.22f),
                contentColor = Color(0xFF92400E),
                onClick = onCreateListing
            )
        }

        if (pendingOrdersCount > 0) {
            item {
                SellerShortcutPill(
                    icon = Icons.Default.Schedule,
                    label = "$pendingOrdersCount Pending Orders",
                    containerColor = Color(0xFFEF4444).copy(alpha = 0.14f),
                    contentColor = Color(0xFFB91C1C),
                    onClick = onViewPendingOrders
                )
            }
        }

        if (lowStockCount + outOfStockCount > 0) {
            item {
                SellerShortcutPill(
                    icon = Icons.Default.Inventory2,
                    label = "${lowStockCount + outOfStockCount} Stock Alerts",
                    containerColor = GoldAccent.copy(alpha = 0.18f),
                    contentColor = Color(0xFF92400E),
                    onClick = onViewLowStock
                )
            }
        }

        if (unrepliedReviewsCount > 0) {
            item {
                SellerShortcutPill(
                    icon = Icons.Default.RateReview,
                    label = "$unrepliedReviewsCount Needs Reply",
                    containerColor = Color(0xFFDBEAFE),
                    contentColor = Color(0xFF1D4ED8),
                    onClick = onViewUnrepliedReviews
                )
            }
        }

        item {
            SellerShortcutPill(
                icon = Icons.Default.ChatBubble,
                label = if (inquiriesCount > 0) "$inquiriesCount Buyer Chats" else "Customer Chats",
                containerColor = EmeraldContainer,
                contentColor = EmeraldDark,
                onClick = onViewInquiries
            )
        }

        item {
            SellerShortcutPill(
                icon = Icons.Default.Storefront,
                label = "Store Profile",
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                onClick = onViewShopProfile
            )
        }
    }
}

@Composable
private fun SellerShortcutPill(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = containerColor,
        modifier = Modifier
            .defaultMinSize(minHeight = 40.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )
        }
    }
}
