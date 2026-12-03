package com.example.ui.screens.marketplace

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.OrderEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.SellerProfileEntity
import com.example.data.local.entity.UserEntity
import com.example.ui.theme.*
import java.util.Locale

fun LazyListScope.reviewsTabItems(
    reviews: List<OrderEntity>,
    filteredReviews: List<OrderEntity>,
    avgRating: Double?,
    reviewFilter: String,
    onReviewFilterSelected: (String) -> Unit,
    responseDrafts: MutableMap<String, String>,
    onRespondToReview: (orderId: String, response: String) -> Unit
) {
    item(key = "reviews_summary_and_filters") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (avgRating != null && reviews.isNotEmpty()) String.format(Locale.US, "%.1f", avgRating) else "—",
                            fontSize = 36.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            repeat(5) { starIndex ->
                                val isFilled = starIndex < (avgRating?.toInt() ?: 0)
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = if (isFilled) GoldAccent else Color.LightGray,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${reviews.size} total reviews",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    VerticalDivider(
                        modifier = Modifier
                            .height(60.dp)
                            .padding(horizontal = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )

                    Column(
                        modifier = Modifier.weight(1.5f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        for (star in 5 downTo 1) {
                            val count = reviews.count { it.rating == star }
                            val ratio = if (reviews.isNotEmpty()) count.toFloat() / reviews.size else 0f
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("$star★", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = GoldAccent,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                                Text("$count", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            val unrepliedCount = remember(reviews) { reviews.count { it.sellerResponse.isNullOrBlank() } }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 4.dp)
            ) {
                item {
                    FilterChip(
                        selected = reviewFilter == "ALL",
                        onClick = { onReviewFilterSelected("ALL") },
                        label = { Text("All (${reviews.size})", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = EmeraldContainer, selectedLabelColor = EmeraldDark)
                    )
                }
                item {
                    FilterChip(
                        selected = reviewFilter == "NEEDS_REPLY",
                        onClick = { onReviewFilterSelected("NEEDS_REPLY") },
                        label = { Text("Needs Reply ($unrepliedCount)", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFFDBEAFE), selectedLabelColor = Color(0xFF1D4ED8))
                    )
                }
                item {
                    val fiveStarCount = reviews.count { it.rating == 5 }
                    FilterChip(
                        selected = reviewFilter == "5_STARS",
                        onClick = { onReviewFilterSelected("5_STARS") },
                        label = { Text("5 Stars ($fiveStarCount)", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = GoldAccent.copy(alpha = 0.2f), selectedLabelColor = Color(0xFF92400E))
                    )
                }
            }
        }
    }

    if (filteredReviews.isEmpty()) {
        item(key = "reviews_empty") {
            EmptyStateView(
                icon = Icons.Default.Star,
                title = "No Reviews Found",
                description = "Customer reviews and product feedback will appear here once orders are completed."
            )
        }
    } else {
        items(filteredReviews, key = { it.orderId }) { review ->
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                ModernReviewCard(
                    review = review,
                    responseDraft = responseDrafts[review.orderId] ?: "",
                    onDraftChange = { text -> responseDrafts[review.orderId] = text },
                    onSendResponse = { text ->
                        onRespondToReview(review.orderId, text)
                        responseDrafts.remove(review.orderId)
                    }
                )
            }
        }
    }
}

@Composable
private fun ModernReviewCard(
    review: OrderEntity,
    responseDraft: String,
    onDraftChange: (String) -> Unit,
    onSendResponse: (String) -> Unit
) {
    var isReplying by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(EmeraldContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = review.buyerName.take(1).uppercase(),
                            fontWeight = FontWeight.Bold,
                            color = EmeraldDark,
                            fontSize = 16.sp
                        )
                    }

                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = review.buyerName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = "Verified Buyer",
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = "Item: ${review.productTitle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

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

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "\"${review.reviewComment?.ifBlank { "Great purchase and quick delivery!" } ?: "Great purchase and quick delivery!"}\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(12.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (!review.sellerResponse.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EmeraldContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Storefront, contentDescription = null, tint = EmeraldDark, modifier = Modifier.size(14.dp))
                            Text(
                                text = "Your Merchant Response:",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = EmeraldDark
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = review.sellerResponse,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            } else {
                if (!isReplying && responseDraft.isBlank()) {
                    OutlinedButton(
                        onClick = { isReplying = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldPrimary)
                    ) {
                        Icon(Icons.Default.ChatBubble, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reply as Merchant", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(bottom = 8.dp)
                        ) {
                            val templates = listOf(
                                "Thank you for shopping with us! 🎉",
                                "We appreciate your 5-star review! ⭐",
                                "Glad you loved the product!"
                            )
                            items(templates) { template ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = EmeraldContainer,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 36.dp)
                                        .clickable { onDraftChange(template) }
                                ) {
                                    Text(
                                        text = template,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = EmeraldDark,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = responseDraft,
                                onValueChange = onDraftChange,
                                placeholder = { Text("Write a public response...", fontSize = 13.sp) },
                                modifier = Modifier.weight(1f),
                                maxLines = 3,
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = EmeraldPrimary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                                )
                            )

                            Button(
                                onClick = {
                                    if (responseDraft.isNotBlank()) {
                                        onSendResponse(responseDraft)
                                        isReplying = false
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                shape = RoundedCornerShape(10.dp),
                                enabled = responseDraft.isNotBlank(),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Publish", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

fun LazyListScope.chatsTabItems(
    myProducts: List<ProductEntity>,
    sellerChats: List<ConversationEntity>,
    onSelectConversation: (conversationId: String) -> Unit
) {
    if (sellerChats.isEmpty()) {
        item(key = "chats_empty") {
            EmptyStateView(
                icon = Icons.Default.ChatBubble,
                title = "No Customer Inquiries Yet",
                description = "When buyers click 'Chat with Seller' on your listings or order inquiries, messages will appear here."
            )
        }
    } else {
        items(sellerChats, key = { it.conversationId }) { chat ->
            val convRest = if (chat.conversationId.startsWith("conv_order_")) {
                chat.conversationId.removePrefix("conv_order_")
            } else if (chat.conversationId.startsWith("shop_inquiry_")) {
                chat.conversationId.removePrefix("shop_inquiry_")
            } else ""

            val associatedProduct = if (convRest.isNotEmpty()) {
                myProducts.filter { convRest == it.productId || convRest.startsWith("${it.productId}_") }
                    .maxByOrNull { it.productId.length }
            } else null

            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.clickable { onSelectConversation(chat.conversationId) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(EmeraldContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = chat.participantName.take(1).uppercase(),
                                fontWeight = FontWeight.Bold,
                                color = EmeraldDark,
                                fontSize = 18.sp
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = chat.participantName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )

                                Surface(
                                    color = if (chat.conversationId.startsWith("conv_order_")) EmeraldContainer else GoldAccent.copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        text = if (chat.conversationId.startsWith("conv_order_")) "ORDER" else "INQUIRY",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (chat.conversationId.startsWith("conv_order_")) EmeraldDark else Color(0xFF92400E),
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            if (associatedProduct != null) {
                                Text(
                                    text = "Re: ${associatedProduct.title}",
                                    fontSize = 12.sp,
                                    color = EmeraldPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.height(2.dp))

                            Text(
                                text = chat.lastMessage.ifBlank { "Tapped chat on product listing." },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = { onSelectConversation(chat.conversationId) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "Open Chat", tint = Color.Gray)
                        }
                    }
                }
            }
        }
    }
}

fun LazyListScope.shopProfileTabItems(
    sellerProfile: SellerProfileEntity?,
    userProfile: UserEntity?,
    sellerProductsCount: Int,
    completedOrdersCount: Int,
    avgRating: Double?,
    onEditShopProfile: (() -> Unit)?
) {
    val activeStoreName = sellerProfile?.storeName?.takeIf { it.isNotBlank() } ?: return
    val activeLogoUrl = sellerProfile.storeLogoUrl
    val activeBio = sellerProfile.storeBio.ifBlank { "Welcome to our store on Yaga Isoko! We provide quality items with speedy delivery." }
    val activePhone = sellerProfile.storePhone.ifBlank { "+257 69 00 00 00" }
    val activeAddress = sellerProfile.storeAddress.ifBlank { "Bujumbura, Burundi" }
    val activeHours = sellerProfile.storeHours.ifBlank { "Mon - Sat: 8:00 AM - 6:00 PM" }
    val activeCategory = sellerProfile.storeCategory.ifBlank { "General Store" }
    val activeSellerId = sellerProfile.sellerId.ifBlank { userProfile?.userId ?: "" }

    item(key = "shop_profile_card") {
        val context = LocalContext.current
        val clipboardManager = LocalClipboardManager.current

        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(90.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(EmeraldDark, EmeraldPrimary, GoldAccent)
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .offset(y = (-40).dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            if (activeLogoUrl.isNotEmpty()) {
                                AsyncImage(
                                    model = activeLogoUrl,
                                    contentDescription = "Store Logo",
                                    modifier = Modifier
                                        .size(80.dp)
                                        .clip(CircleShape)
                                        .border(3.dp, Color.White, CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(80.dp)
                                        .clip(CircleShape)
                                        .background(EmeraldContainer)
                                        .border(3.dp, Color.White, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Storefront,
                                        contentDescription = null,
                                        tint = EmeraldDark,
                                        modifier = Modifier.size(44.dp)
                                    )
                                }
                            }

                            Column(modifier = Modifier.padding(bottom = 4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = activeStoreName,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 18.sp
                                    )
                                    if (sellerProfile.verified) {
                                        Icon(
                                            Icons.Default.Verified,
                                            contentDescription = "Verified",
                                            tint = EmeraldPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = "$activeCategory • $sellerProductsCount listings • $completedOrdersCount orders",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = EmeraldContainer
                            ) {
                                Text(
                                    text = if (sellerProfile.verified) "VERIFIED STORE" else "ACTIVE STORE",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = EmeraldDark,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = GoldAccent.copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = if (avgRating != null) String.format(Locale.US, "%.1f ★ RATED", avgRating) else "NEW STORE",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF92400E),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .offset(y = (-20).dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        ShopInfoRow(
                            icon = Icons.Default.Info,
                            label = "About the Store",
                            value = activeBio
                        )

                        ShopInfoRow(
                            icon = Icons.Default.Phone,
                            label = "Store Customer Service Phone",
                            value = activePhone
                        )

                        ShopInfoRow(
                            icon = Icons.Default.LocationOn,
                            label = "Physical Shop / Pickup Location",
                            value = activeAddress
                        )

                        ShopInfoRow(
                            icon = Icons.Default.DateRange,
                            label = "Operating Hours",
                            value = activeHours
                        )

                        ShopInfoRow(
                            icon = Icons.Default.Payments,
                            label = "Accepted Payment Methods",
                            value = "Cash on Delivery (COD) • Lumicash • Ecocash • BCB"
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (onEditShopProfile != null) {
                                OutlinedButton(
                                    onClick = onEditShopProfile,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Edit Store", fontWeight = FontWeight.Bold)
                                }
                            }
                            Button(
                                onClick = {
                                    val link = "https://isoko.yaga.bi/shop/$activeSellerId"
                                    clipboardManager.setText(AnnotatedString(link))
                                    Toast.makeText(context, "Shop link copied to clipboard!", Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Share Store Link", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VerifiedBadge(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = EmeraldContainer,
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
                tint = EmeraldDark,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = "Verified Seller",
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = EmeraldDark
            )
        }
    }
}

@Composable
fun ShopInfoRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(EmeraldContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = EmeraldDark, modifier = Modifier.size(16.dp))
        }
        Column {
            Text(label, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(1.dp))
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    description: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = EmeraldPrimary,
                modifier = Modifier.size(40.dp)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
