package com.example.ui.screens.gifts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entity.GiftEntity
import com.example.data.local.entity.ProductEntity
import com.example.ui.theme.*
import com.example.util.CurrencyFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyGiftsScreen(
    gifts: List<GiftEntity>,
    products: List<ProductEntity>,
    currentUserId: String,
    preferredCurrency: String = "BIF",
    onOpenGift: (GiftEntity) -> Unit,
    onSendNewGift: () -> Unit,
    onOpenProduct: (ProductEntity) -> Unit,
    onToggleFavorite: (ProductEntity) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Received, 1: Sent, 2: Wishlist

    val receivedGifts = remember(gifts, currentUserId) {
        gifts.filter { it.recipientId == currentUserId || it.senderId != currentUserId }
            .sortedByDescending { it.createdAt }
    }
    val sentGifts = remember(gifts, currentUserId) {
        gifts.filter { it.senderId == currentUserId }
            .sortedByDescending { it.createdAt }
    }
    val wishlistProducts = remember(products) {
        products.filter { it.isFavorite }
    }
    val pendingUnwrapCount = remember(receivedGifts) {
        receivedGifts.count { it.status == "PENDING_RECIPIENT" }
    }
    val totalSentBif = remember(sentGifts) {
        sentGifts.sumOf { it.productPrice * it.quantity }
    }
    val thankYouMemories = remember(gifts) {
        gifts.filter { it.thankYouNote.isNotBlank() }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets.statusBars,
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("my_gifts_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Yaga Gifts & Wishlist",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 20.sp
                        )
                        Text(
                            text = "Zero-address surprises & gift hints",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("my_gifts_refresh_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Gifts", tint = EmeraldPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onSendNewGift,
                containerColor = GoldAccent,
                contentColor = Color.Black,
                modifier = Modifier
                    .navigationBarsPadding()
                    .testTag("my_gifts_send_fab")
            ) {
                Icon(Icons.Default.CardGiftcard, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Send a Gift", fontWeight = FontWeight.ExtraBold)
            }
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Hero Banner
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Brush.linearGradient(colors = listOf(BrandForestDeep, EmeraldDark, EmeraldPrimary)))
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GiftStatPill(
                            count = "${receivedGifts.size}",
                            label = if (pendingUnwrapCount > 0) "$pendingUnwrapCount Unwrap" else "Received",
                            highlight = pendingUnwrapCount > 0,
                            onClick = { selectedTab = 0 },
                            modifier = Modifier.weight(1f)
                        )
                        GiftStatPill(
                            count = "${sentGifts.size}",
                            label = "Sent",
                            highlight = false,
                            onClick = { selectedTab = 1 },
                            modifier = Modifier.weight(1f)
                        )
                        GiftStatPill(
                            count = "${wishlistProducts.size}",
                            label = "Wishlist",
                            highlight = false,
                            onClick = { selectedTab = 2 },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Segmented Tab Row
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        Triple(0, "Received (${receivedGifts.size})", "gifts_tab_received"),
                        Triple(1, "Sent (${sentGifts.size})", "gifts_tab_sent"),
                        Triple(2, "Wishlist (${wishlistProducts.size})", "gifts_tab_wishlist"),
                        Triple(3, "Memories 🏆", "gifts_tab_memories")
                    ).forEach { (idx, label, tag) ->
                        val active = selectedTab == idx
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) MaterialTheme.colorScheme.surface else Color.Transparent,
                            shadowElevation = if (active) 2.dp else 0.dp,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedTab = idx }
                                .testTag(tag)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 42.dp)
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = if (active) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        if (receivedGifts.isEmpty()) {
                            item {
                                GiftsEmptyStateCard(
                                    icon = Icons.Default.Redeem,
                                    title = "No Gifts Received Yet",
                                    subtitle = "Add your favorite Isoko items to your Gift Wishlist (tap the heart on any item) so friends know what you love!",
                                    actionLabel = "Browse Wishlist",
                                    onAction = { selectedTab = 2 }
                                )
                            }
                        } else {
                            items(receivedGifts, key = { it.giftId }) { gift ->
                                GiftHubCard(
                                    gift = gift,
                                    isSenderView = false,
                                    preferredCurrency = preferredCurrency,
                                    onClick = { onOpenGift(gift) }
                                )
                            }
                        }
                    }

                    1 -> {
                        if (sentGifts.isEmpty()) {
                            item {
                                GiftsEmptyStateCard(
                                    icon = Icons.Default.CardGiftcard,
                                    title = "Spread a Little Joy",
                                    subtitle = "Surprise a friend or family member anywhere in Burundi — no need to ask for their address first!",
                                    actionLabel = "Send Your First Gift",
                                    onAction = onSendNewGift
                                )
                            }
                        } else {
                            items(sentGifts, key = { it.giftId }) { gift ->
                                GiftHubCard(
                                    gift = gift,
                                    isSenderView = true,
                                    preferredCurrency = preferredCurrency,
                                    onClick = { onOpenGift(gift) }
                                )
                            }
                        }
                    }

                    2 -> {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = EmeraldContainer.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Default.Favorite, contentDescription = null, tint = EmeraldDark)
                                    Text(
                                        text = "Items you heart in Isoko Market appear here automatically so friends gifting you get helpful wishlist hints.",
                                        fontSize = 12.sp,
                                        color = EmeraldDark
                                    )
                                }
                            }
                        }
                        if (wishlistProducts.isEmpty()) {
                            item {
                                GiftsEmptyStateCard(
                                    icon = Icons.Default.FavoriteBorder,
                                    title = "Your Gift Wishlist is Empty",
                                    subtitle = "Tap the heart icon on any product in Isoko Marketplace to save it here as a gift hint for friends.",
                                    actionLabel = "Send a Gift Instead",
                                    onAction = onSendNewGift
                                )
                            }
                        } else {
                            items(wishlistProducts, key = { it.productId }) { item ->
                                Card(
                                    onClick = { onOpenProduct(item) },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("gift_wishlist_item_${item.productId}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        if (item.imageUrls.firstOrNull()?.isNotBlank() == true) {
                                            AsyncImage(
                                                model = item.imageUrls.first(),
                                                contentDescription = item.title,
                                                modifier = Modifier
                                                    .size(60.dp)
                                                    .clip(RoundedCornerShape(12.dp)),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = EmeraldContainer,
                                                modifier = Modifier.size(60.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Default.ShoppingBag, contentDescription = null, tint = EmeraldPrimary)
                                                }
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                text = CurrencyFormatter.formatPrice(item.price, preferredCurrency, item.currency),
                                                fontWeight = FontWeight.ExtraBold,
                                                color = EmeraldPrimary,
                                                fontSize = 13.sp
                                            )
                                            Text(item.sellerName, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        IconButton(
                                            onClick = { onToggleFavorite(item) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.Default.Favorite, contentDescription = "Remove from Wishlist", tint = Color.Red)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    3 -> {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = BrandForestDeep,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(24.dp))
                                        Text("Gifter Level & Achievements", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                                    }
                                    Text(
                                        text = "Celebrate shared joy, warm memories, and unlock generosity trophies on Yaga Isoko.",
                                        color = Color.White.copy(alpha = 0.85f),
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color.White.copy(alpha = 0.12f),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Text("Total Gifted", fontSize = 11.sp, color = Color.White.copy(alpha = 0.8f))
                                                Text(
                                                    CurrencyFormatter.formatPrice(totalSentBif, preferredCurrency, "BIF"),
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 14.sp,
                                                    color = GoldAccent
                                                )
                                            }
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color.White.copy(alpha = 0.12f),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Text("Memories Kept", fontSize = 11.sp, color = Color.White.copy(alpha = 0.8f))
                                                Text(
                                                    "${thankYouMemories.size} Notes",
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 14.sp,
                                                    color = Color.White
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Text("Earned Badges", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }

                        item {
                            val badges = listOf(
                                Triple("First Spark 🎁", "Sent 1st surprise gift", sentGifts.isNotEmpty()),
                                Triple("Generous Soul 💖", "Sent 3+ surprise gifts", sentGifts.size >= 3),
                                Triple("Yaga Santa 🎅", "Sent 5+ surprise gifts", sentGifts.size >= 5),
                                Triple("Heart of Gratitude 🌟", "Replied with thank-you notes", receivedGifts.any { it.thankYouNote.isNotBlank() }),
                                Triple("Time Capsule ⏳", "Sent a countdown-locked gift", sentGifts.any { it.unlockTimestamp != null })
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                badges.forEach { (name, desc, unlocked) ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (unlocked) EmeraldContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                        border = BorderStroke(1.dp, if (unlocked) EmeraldPrimary.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = if (unlocked) GoldAccent else MaterialTheme.colorScheme.outlineVariant,
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        if (unlocked) Icons.Default.Check else Icons.Default.Lock,
                                                        contentDescription = null,
                                                        tint = if (unlocked) Color.Black else Color.Gray,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                Text(desc, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = if (unlocked) EmeraldPrimary else Color.Transparent
                                            ) {
                                                Text(
                                                    text = if (unlocked) "UNLOCKED" else "LOCKED",
                                                    color = if (unlocked) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Text("Thank-You Notes Scrapbook 💌", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }

                        if (thankYouMemories.isEmpty()) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Default.FavoriteBorder, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(32.dp))
                                        Text("No Thank-You Notes Yet", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text(
                                            text = "When friends receive your surprise gifts and write a warm thank-you note, they will be preserved here forever.",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                        )
                                    }
                                }
                            }
                        } else {
                            items(thankYouMemories, key = { "memory_${it.giftId}" }) { mGift ->
                                Card(
                                    onClick = { onOpenGift(mGift) },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(Icons.Default.FormatQuote, contentDescription = null, tint = EmeraldPrimary)
                                            Text(
                                                text = if (mGift.senderId == currentUserId) "From ${mGift.recipientName}" else "Your note to ${mGift.senderName}",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                        }
                                        Text(
                                            text = "“${mGift.thankYouNote}”",
                                            fontStyle = FontStyle.Italic,
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Gift: ${mGift.productTitle} (${mGift.occasionTag})",
                                            fontSize = 11.5.sp,
                                            color = EmeraldPrimary,
                                            fontWeight = FontWeight.SemiBold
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

@Composable
private fun GiftStatPill(
    count: String,
    label: String,
    highlight: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (highlight) GoldAccent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.14f),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(count, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
            Text(
                text = label,
                color = if (highlight) GoldLight else Color.White.copy(alpha = 0.85f),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun GiftHubCard(
    gift: GiftEntity,
    isSenderView: Boolean,
    preferredCurrency: String,
    onClick: () -> Unit
) {
    val wrapStyle = GiftThemes.styleFor(gift.wrapTheme)
    val isMysteryLocked = !isSenderView && gift.isSurpriseHidden && gift.status == "PENDING_RECIPIENT"
    val (statusLabel, statusBg, statusText) = GiftThemes.statusDisplay(gift.status)
    val senderDisplay = if (!isSenderView && gift.isSecretAdmirer && gift.status != "DELIVERED") {
        "Secret Admirer"
    } else {
        gift.senderName
    }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, wrapStyle.accentColor.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("my_gift_card_${gift.giftId}")
    ) {
        Column {
            // Gradient Top Ribbon
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(wrapStyle.brush())
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = wrapStyle.accentColor, modifier = Modifier.size(18.dp))
                    Text(
                        text = "${gift.occasionTag} • ${if (isSenderView) "To ${gift.recipientName}" else "From $senderDisplay"}",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(shape = RoundedCornerShape(8.dp), color = statusBg) {
                    Text(
                        text = statusLabel,
                        color = statusText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isMysteryLocked) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = wrapStyle.badgeBg,
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Redeem, contentDescription = "Mystery Gift", tint = wrapStyle.badgeText, modifier = Modifier.size(28.dp))
                        }
                    }
                } else if (gift.productImageUrl.isNotBlank()) {
                    AsyncImage(
                        model = gift.productImageUrl,
                        contentDescription = gift.productTitle,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = EmeraldContainer,
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.ShoppingBag, contentDescription = null, tint = EmeraldPrimary)
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isMysteryLocked) "Surprise Wrapped Gift" else gift.productTitle,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isSenderView) {
                        Text(
                            text = "Paid: ${CurrencyFormatter.formatPrice(gift.productPrice * gift.quantity, preferredCurrency, gift.currency)} • ${gift.paymentMethod}",
                            fontSize = 12.sp,
                            color = EmeraldPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        Text(
                            text = if (isMysteryLocked) "Tap to unwrap & enter private delivery" else "Qty ${gift.quantity} • Prepaid by $senderDisplay",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (gift.personalNote.isNotBlank()) {
                        Text(
                            text = "“${gift.personalNote}”",
                            fontSize = 11.5.sp,
                            fontStyle = FontStyle.Italic,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (gift.isLockedBySchedule()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFFFFD700).copy(alpha = 0.25f)
                        ) {
                            Text(
                                text = "⏳ Scheduled Countdown",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFB8860B),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (gift.includeHandwrittenCard) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFFFFFBEB)
                        ) {
                            Text(
                                text = "💌 Card Attached",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFD97706),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (gift.thankYouNote.isNotBlank()) {
                        Text(
                            text = "Thank-You: “${gift.thankYouNote}”",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = EmeraldDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Icon(Icons.Default.ChevronRight, contentDescription = "Open Gift", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun GiftsEmptyStateCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = EmeraldContainer,
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = EmeraldDark, modifier = Modifier.size(32.dp))
                }
            }
            Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            Text(
                text = subtitle,
                fontSize = 12.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 18.sp
            )
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(actionLabel, fontWeight = FontWeight.Bold)
            }
        }
    }
}
