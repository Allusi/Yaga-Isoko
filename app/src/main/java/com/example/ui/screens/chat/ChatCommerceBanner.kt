package com.example.ui.screens.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.GiftEntity
import com.example.data.local.entity.MessageEntity
import com.example.data.local.entity.NegotiationEntity
import com.example.data.local.entity.OrderEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.UserEntity
import com.example.ui.components.NegotiationView
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.util.CurrencyFormatter

@Composable
fun PinnedMessageBanner(
    pinnedMessage: MessageEntity,
    onJumpToPinned: () -> Unit,
    onUnpin: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onJumpToPinned)
            .testTag("chat_pinned_message_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(28.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(EmeraldPrimary)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(Icons.Default.PushPin, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Pinned Message", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                Text(
                    text = summarizeMessageForQuote(pinnedMessage),
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(onClick = onUnpin, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Unpin", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
fun PendingGiftBanner(
    gift: GiftEntity,
    onOpenGift: (GiftEntity) -> Unit
) {
    val isLocked = gift.isLockedBySchedule()
    Surface(
        color = Color(0xFFFEF3C7),
        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenGift(gift) }
            .testTag("chat_pending_gift_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isLocked) "⏳ Scheduled ${gift.occasionTag} Gift Waiting" else "🎁 You have a ${gift.occasionTag} gift from ${if (gift.isSecretAdmirer) "Secret Admirer" else gift.senderName}!",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF78350F),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFB45309)
            ) {
                Text(
                    text = if (isLocked) "View" else "Unwrap",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun ChatOrderAndInquiryHeader(
    conversation: ConversationEntity?,
    products: List<ProductEntity>,
    orders: List<OrderEntity>,
    negotiations: List<NegotiationEntity>,
    currentUser: UserEntity?,
    preferredCurrency: String,
    onOrderClick: (OrderEntity) -> Unit,
    onProposeBid: (productId: String, bidPrice: Double) -> Unit,
    onUpdateNegotiationStatus: (negotiationId: String, status: String) -> Unit,
    onOpenCheckoutForNegotiation: (ProductEntity, NegotiationEntity) -> Unit,
    onSendMessage: (text: String, mediaUrl: String, mediaType: String) -> Unit
) {
    val matchedOrderForChat = remember(conversation, orders) {
        val id = conversation?.conversationId ?: ""
        if (id.startsWith("conv_order_")) {
            val rest = id.removePrefix("conv_order_")
            orders.find { order ->
                rest == order.orderId ||
                    rest.startsWith("${order.orderId}_") ||
                    (order.productId.isNotBlank() && (rest == order.productId || rest.startsWith("${order.productId}_")))
            }
        } else null
    }

    val associatedProduct = remember(conversation, products, matchedOrderForChat) {
        val id = conversation?.conversationId ?: ""
        val convRest = when {
            id.startsWith("shop_inquiry_") -> id.removePrefix("shop_inquiry_")
            id.startsWith("conv_order_") -> id.removePrefix("conv_order_")
            else -> ""
        }
        if (convRest.isNotEmpty()) {
            products
                .filter { convRest == it.productId || convRest.startsWith("${it.productId}_") }
                .maxByOrNull { it.productId.length }
                ?: matchedOrderForChat?.let { ord -> products.find { it.productId == ord.productId } }
        } else null
    }

    if (matchedOrderForChat != null && associatedProduct == null) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOrderClick(matchedOrderForChat) }
                .testTag("chat_order_tracking_banner")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.LocalShipping, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = matchedOrderForChat.productTitle,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Order • ${matchedOrderForChat.status} • ${CurrencyFormatter.formatPrice(matchedOrderForChat.productPrice * matchedOrderForChat.quantity, preferredCurrency, "BIF")}",
                        fontSize = 11.sp,
                        color = EmeraldPrimary
                    )
                }
                TextButton(onClick = { onOrderClick(matchedOrderForChat) }) {
                    Text("Track", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (associatedProduct != null) {
        val buyerId = remember(conversation, associatedProduct, currentUser, matchedOrderForChat) {
            val id = conversation?.conversationId ?: ""
            when {
                id.startsWith("shop_inquiry_") -> {
                    id.removePrefix("shop_inquiry_${associatedProduct.productId}_")
                        .ifBlank { currentUser?.userId ?: "usr_self_101" }
                }
                id.startsWith("conv_order_") -> {
                    matchedOrderForChat?.buyerId?.takeIf { it.isNotBlank() }
                        ?: id.removePrefix("conv_order_${associatedProduct.productId}_")
                            .takeIf { it.isNotBlank() && it != id }
                        ?: currentUser?.userId ?: "usr_self_101"
                }
                else -> currentUser?.userId ?: "usr_self_101"
            }
        }

        val activeNegotiation = remember(negotiations, associatedProduct, buyerId) {
            negotiations.find { it.productId == associatedProduct.productId && it.buyerId == buyerId }
                ?: negotiations.find { it.productId == associatedProduct.productId }
        }

        val isSeller = remember(currentUser, associatedProduct) {
            currentUser?.userId == associatedProduct.sellerId
        }

        var userRole by remember(isSeller) {
            mutableStateOf(if (isSeller) "SELLER" else "BUYER")
        }

        // Start collapsed when negotiation is absent or confirmed, expand automatically if an action is pending
        var isExpanded by remember(associatedProduct.productId, activeNegotiation?.status) {
            mutableStateOf(activeNegotiation?.status == "PENDING" || activeNegotiation?.status == "ACCEPTED")
        }

        val formatProdAmount: (Double) -> String = { amount ->
            CurrencyFormatter.formatCompactPrice(
                amountBif = CurrencyFormatter.toBif(amount, associatedProduct.currency),
                targetCurrency = preferredCurrency
            )
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                // Compact Always-Visible Summary Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { isExpanded = !isExpanded },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(EmeraldContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        val thumb = associatedProduct.imageUrls.firstOrNull().orEmpty()
                        if (thumb.isNotBlank()) {
                            AsyncImage(
                                model = thumb,
                                contentDescription = associatedProduct.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Default.Storefront, contentDescription = null, tint = EmeraldDark, modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = associatedProduct.title,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val priceLabel = if (activeNegotiation != null) {
                            "${formatProdAmount(activeNegotiation.bidPrice)} • ${activeNegotiation.status}"
                        } else {
                            "${formatProdAmount(associatedProduct.price)} • Tap to bargain"
                        }
                        Text(
                            text = priceLabel,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = EmeraldPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (matchedOrderForChat != null) {
                        Surface(
                            shape = CircleShape,
                            color = EmeraldContainer,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .clickable { onOrderClick(matchedOrderForChat) }
                                .testTag("chat_order_track_chip")
                        ) {
                            Text(
                                text = "Track",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldDark,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (isExpanded) "Hide" else "Bargain",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (isExpanded) "Collapse" else "Expand",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Expandable Bargaining & Checkout Controls
                AnimatedVisibility(
                    visible = isExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(modifier = Modifier.padding(top = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Inquiry Bargain • Isoko Shop",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (isSeller) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (userRole == "BUYER") Color(0xFFEFF6FF) else Color(0xFFFEF3C7),
                                    modifier = Modifier
                                        .clickable { userRole = if (userRole == "BUYER") "SELLER" else "BUYER" }
                                        .testTag("inquiry_role_switcher")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.SwapHoriz,
                                            contentDescription = "Switch Role",
                                            tint = if (userRole == "BUYER") Color(0xFF2563EB) else Color(0xFFD97706),
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (userRole == "BUYER") "Buyer" else "Seller",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                            color = if (userRole == "BUYER") Color(0xFF2563EB) else Color(0xFFB45309)
                                        )
                                    }
                                }
                            } else {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFFEFF6FF),
                                    modifier = Modifier.testTag("inquiry_role_badge")
                                ) {
                                    Text(
                                        text = "Buyer",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        color = Color(0xFF2563EB),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        if (userRole == "BUYER") {
                            NegotiationView(
                                product = associatedProduct,
                                currentBid = activeNegotiation?.bidPrice,
                                status = activeNegotiation?.status,
                                preferredCurrency = preferredCurrency,
                                onBidProposed = { bidPrice ->
                                    onProposeBid(associatedProduct.productId, bidPrice)
                                    onSendMessage(
                                        "🏷️ PROPOSAL: I would like to negotiate a discount for '${associatedProduct.title}'. Can we do ${formatProdAmount(bidPrice)} instead of ${formatProdAmount(associatedProduct.price)}? 😊",
                                        "",
                                        ""
                                    )
                                }
                            )

                            if (activeNegotiation?.status == "ACCEPTED") {
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = {
                                        onOpenCheckoutForNegotiation(
                                            associatedProduct.copy(price = activeNegotiation.bidPrice),
                                            activeNegotiation
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("finalize_checkout_button")
                                ) {
                                    Icon(Icons.Default.ShoppingBag, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Finalize Order & Checkout (${formatProdAmount(activeNegotiation.bidPrice)})", fontWeight = FontWeight.Bold)
                                }
                            } else if (activeNegotiation?.status == "ORDER_CONFIRMED") {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = EmeraldContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldPrimary)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Deal Closed! Purchased for ${formatProdAmount(activeNegotiation.bidPrice)}. Shipping is underway! 📦",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = EmeraldDark
                                        )
                                    }
                                }
                            }
                        } else {
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Storefront, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Seller Bargaining Desk", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    if (activeNegotiation == null) {
                                        Text(
                                            text = "Waiting for buyer to send a negotiation offer...",
                                            fontSize = 11.sp,
                                            fontStyle = FontStyle.Italic,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        when (activeNegotiation.status) {
                                            "PENDING" -> {
                                                Text(
                                                    text = "Buyer proposed: ${formatProdAmount(activeNegotiation.bidPrice)} (Original: ${formatProdAmount(associatedProduct.price)})",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Spacer(modifier = Modifier.height(10.dp))
                                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                                    Button(
                                                        onClick = {
                                                            onUpdateNegotiationStatus(activeNegotiation.negotiationId, "ACCEPTED")
                                                            onSendMessage(
                                                                "✅ DISCOUNT APPROVED: Seller agreed to price of ${formatProdAmount(activeNegotiation.bidPrice)}! You can finalize your order below. 🤝",
                                                                "",
                                                                ""
                                                            )
                                                        },
                                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("accept_bid_button")
                                                    ) { Text("Accept Offer", fontWeight = FontWeight.Bold, fontSize = 12.sp) }

                                                    Button(
                                                        onClick = {
                                                            onUpdateNegotiationStatus(activeNegotiation.negotiationId, "DECLINED")
                                                            onSendMessage(
                                                                "❌ OFFER COUNTERED: Seller did not accept offer of ${formatProdAmount(activeNegotiation.bidPrice)}. Let's negotiate again.",
                                                                "",
                                                                ""
                                                            )
                                                        },
                                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("decline_bid_button")
                                                    ) { Text("Decline", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                                                }
                                            }
                                            "ACCEPTED" -> {
                                                Surface(shape = RoundedCornerShape(8.dp), color = EmeraldContainer, modifier = Modifier.fillMaxWidth()) {
                                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Text("Accepted ${formatProdAmount(activeNegotiation.bidPrice)}. Waiting for buyer checkout.", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = EmeraldDark)
                                                    }
                                                }
                                            }
                                            "DECLINED" -> {
                                                Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(Icons.Default.Cancel, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Text("Declined ${formatProdAmount(activeNegotiation.bidPrice)}. Waiting for new offer.", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onErrorContainer)
                                                    }
                                                }
                                            }
                                            "ORDER_CONFIRMED" -> {
                                                Surface(shape = RoundedCornerShape(10.dp), color = EmeraldContainer, modifier = Modifier.fillMaxWidth()) {
                                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Text("🎉 Checkout completed at ${formatProdAmount(activeNegotiation.bidPrice)}! 📦", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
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
    }
}
