package com.example.ui.screens.gifts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.FriendRequestEntity
import com.example.data.local.entity.GiftEntity
import com.example.data.local.entity.GiftRecipientTarget
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.UserEntity
import com.example.ui.components.UserAvatar
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.util.CurrencyFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun GiftComposerDialog(
    initialProduct: ProductEntity?,
    initialRecipient: GiftRecipientTarget?,
    products: List<ProductEntity>,
    conversations: List<ConversationEntity>,
    friendRequests: List<FriendRequestEntity>,
    currentUser: UserEntity?,
    preferredCurrency: String = "BIF",
    onSearchUsers: suspend (String) -> List<UserEntity>,
    onLoadFriendWishlist: suspend (String) -> List<String>,
    onSendGift: suspend (
        product: ProductEntity,
        quantity: Int,
        recipientId: String,
        recipientName: String,
        recipientPhone: String,
        occasionTag: String,
        wrapTheme: String,
        personalNote: String,
        isSurpriseHidden: Boolean,
        isSecretAdmirer: Boolean,
        paymentMethod: String,
        paymentProviderId: String,
        payerPhone: String,
        paymentReference: String,
        deliveryMethod: String,
        unlockTimestamp: Long?,
        includeHandwrittenCard: Boolean,
        customCardMessage: String
    ) -> Result<GiftEntity>,
    onOpenChatWithRecipient: (GiftRecipientTarget) -> Unit,
    onOpenMyGifts: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val myId = currentUser?.userId.orEmpty()

    // Merge friend targets from 1-on-1 conversations & accepted friend requests
    val friendTargets = remember(conversations, friendRequests, myId) {
        val map = LinkedHashMap<String, GiftRecipientTarget>()
        conversations
            .filter {
                !it.isGroup &&
                    !it.conversationId.startsWith("shop_inquiry_") &&
                    !it.conversationId.startsWith("conv_order_") &&
                    it.participantId.isNotBlank() &&
                    it.participantId != myId
            }
            .forEach { conv ->
                map[conv.participantId] = GiftRecipientTarget(
                    userId = conv.participantId,
                    name = conv.participantName.ifBlank { "Yaga Friend" },
                    phone = conv.participantPhone,
                    avatarUrl = conv.participantAvatar
                )
            }
        friendRequests
            .filter { it.status == "ACCEPTED" && !it.isOutgoing }
            .forEach { req ->
                val otherId = req.senderId
                val otherPhone = req.senderPhone
                val otherName = req.senderName.ifBlank { req.senderPhone }
                if (otherId.isNotBlank() && otherId != myId && !map.containsKey(otherId)) {
                    map[otherId] = GiftRecipientTarget(
                        userId = otherId,
                        name = otherName,
                        phone = otherPhone,
                        avatarUrl = req.senderAvatar
                    )
                }
            }
        map.values.toList()
    }

    var selectedRecipient by remember(initialRecipient) { mutableStateOf(initialRecipient) }
    var recipientSearchQuery by remember { mutableStateOf("") }
    var searchedUsers by remember { mutableStateOf<List<UserEntity>>(emptyList()) }
    var isSearchingUsers by remember { mutableStateOf(false) }

    var recipientWishlistIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isLoadingWishlist by remember { mutableStateOf(false) }

    var selectedProduct by remember(initialProduct) { mutableStateOf(initialProduct) }
    var productSearchQuery by remember { mutableStateOf("") }
    var quantity by remember(initialProduct) { mutableIntStateOf(1) }

    var selectedOccasion by remember { mutableStateOf(GiftThemes.occasions.first()) }
    var selectedWrapTheme by remember { mutableStateOf(GiftThemes.wrapStyles.first().id) }
    var personalNote by remember { mutableStateOf("") }
    var isSurpriseHidden by remember { mutableStateOf(true) }
    var isSecretAdmirer by remember { mutableStateOf(false) }
    var isScheduledCountdown by remember { mutableStateOf(false) }
    var selectedUnlockOption by remember { mutableStateOf("TOMORROW") } // "TOMORROW", "3DAYS", "WEEK", "NEWYEAR"
    var includeHandwrittenCard by remember { mutableStateOf(false) }
    var customCardMessage by remember { mutableStateOf("") }

    var deliveryMethod by remember { mutableStateOf("STANDARD") }
    var paymentProviderId by remember { mutableStateOf("LUMICASH") }
    var payerPhone by remember(currentUser?.phone) { mutableStateOf(currentUser?.phone.orEmpty()) }
    var paymentReference by remember { mutableStateOf("") }

    var isSending by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var sentGift by remember { mutableStateOf<GiftEntity?>(null) }

    // Fetch recipient's wishlist whenever recipient changes
    LaunchedEffect(selectedRecipient?.userId) {
        val targetId = selectedRecipient?.userId.orEmpty()
        if (targetId.isBlank()) {
            recipientWishlistIds = emptySet()
            return@LaunchedEffect
        }
        isLoadingWishlist = true
        recipientWishlistIds = onLoadFriendWishlist(targetId).toSet()
        isLoadingWishlist = false
    }

    // Live user directory search
    LaunchedEffect(recipientSearchQuery) {
        val q = recipientSearchQuery.trim()
        if (q.length < 2) {
            searchedUsers = emptyList()
            isSearchingUsers = false
            return@LaunchedEffect
        }
        delay(280)
        isSearchingUsers = true
        searchedUsers = onSearchUsers(q).filter { it.userId.isNotBlank() && it.userId != myId }
        isSearchingUsers = false
    }

    val eligibleProducts = remember(products, myId, productSearchQuery, recipientWishlistIds) {
        val q = productSearchQuery.trim()
        products
            .filter { p ->
                p.isAvailable &&
                    p.stockCount > 0 &&
                    (myId.isBlank() || p.sellerId != myId) &&
                    (q.isBlank() || p.title.contains(q, ignoreCase = true) || p.category.contains(q, ignoreCase = true))
            }
            .sortedWith(
                compareByDescending<ProductEntity> { recipientWishlistIds.contains(it.productId) }
                    .thenByDescending { it.rating }
            )
    }

    val wrapStyle = GiftThemes.styleFor(selectedWrapTheme)
    val deliveryFeeBif = when (deliveryMethod) {
        "EXPRESS" -> 5000.0
        "PICKUP" -> 0.0
        else -> 2000.0
    }
    val cardAddonFeeBif = if (includeHandwrittenCard) 2000.0 else 0.0
    val itemSubtotal = (selectedProduct?.price ?: 0.0) * quantity

    val unlockTimestamp = remember(isScheduledCountdown, selectedUnlockOption) {
        if (!isScheduledCountdown) null
        else {
            val now = System.currentTimeMillis()
            when (selectedUnlockOption) {
                "TOMORROW" -> now + 24 * 3600 * 1000L
                "3DAYS" -> now + 3 * 24 * 3600 * 1000L
                "WEEK" -> now + 7 * 24 * 3600 * 1000L
                "NEWYEAR" -> {
                    val cal = java.util.Calendar.getInstance()
                    cal.set(2027, java.util.Calendar.JANUARY, 1, 0, 0, 0)
                    cal.timeInMillis
                }
                else -> now + 24 * 3600 * 1000L
            }
        }
    }

    val paymentMethodLabel = when (paymentProviderId) {
        "LUMICASH" -> "Lumicash Mobile Money"
        "ECOCASH" -> "Ecocash Mobile Money"
        "CARD" -> "Prepaid Visa / Mastercard"
        else -> "BCB Bank Transfer"
    }

    Dialog(
        onDismissRequest = { if (!isSending) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 710.dp)
                .testTag("gift_composer_dialog")
        ) {
            if (sentGift != null) {
                val created = sentGift!!
                val createdStyle = GiftThemes.styleFor(created.wrapTheme)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Transparent,
                        modifier = Modifier.size(76.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(createdStyle.brush()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Redeem, contentDescription = null, tint = createdStyle.accentColor, modifier = Modifier.size(38.dp))
                        }
                    }
                    Text(
                        text = "Gift Box Sent!",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Your prepaid ${created.occasionTag} gift box was delivered to ${created.recipientName}'s chat. Once they unwrap and confirm their private delivery address, ${created.sellerName} will ship it.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = EmeraldContainer.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(created.productTitle, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("Qty: ${created.quantity} • Ref: ${created.paymentReference}", fontSize = 12.sp, color = EmeraldDark)
                            Text("Status: Awaiting Unwrap", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = EmeraldPrimary)
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = {
                            val target = GiftRecipientTarget(
                                userId = created.recipientId,
                                name = created.recipientName,
                                phone = created.recipientPhone
                            )
                            onDismiss()
                            onOpenChatWithRecipient(target)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("gift_sent_open_chat_button")
                    ) {
                        Icon(Icons.Default.ChatBubble, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("View Gift in Chat", fontWeight = FontWeight.ExtraBold)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenMyGifts()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("gift_sent_my_gifts_button")
                        ) {
                            Text("My Gifts", fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Done", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header Banner
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(wrapStyle.brush())
                            .padding(horizontal = 18.dp, vertical = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.2f),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = wrapStyle.accentColor)
                                    }
                                }
                                Column {
                                    Text(
                                        text = "Send an Isoko Gift",
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 18.sp
                                    )
                                    Text(
                                        text = "Prepaid • Recipient confirms private address",
                                        color = Color.White.copy(alpha = 0.88f),
                                        fontSize = 11.5.sp
                                    )
                                }
                            }
                            IconButton(
                                onClick = { if (!isSending) onDismiss() },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                            }
                        }
                    }

                    // Body Form
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // 1. RECIPIENT SECTION
                        Text("1. Choose Recipient", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                        if (selectedRecipient != null) {
                            val rec = selectedRecipient!!
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = EmeraldContainer.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    UserAvatar(name = rec.name, avatarUrl = rec.avatarUrl, size = 40.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(rec.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text(
                                            text = if (isLoadingWishlist) {
                                                "Checking friend's wishlist..."
                                            } else if (recipientWishlistIds.isNotEmpty()) {
                                                "${recipientWishlistIds.size} item(s) on their Gift Wishlist"
                                            } else {
                                                rec.phone.ifBlank { "Yaga Friend" }
                                            },
                                            fontSize = 11.5.sp,
                                            color = EmeraldDark
                                        )
                                    }
                                    TextButton(
                                        onClick = { selectedRecipient = null },
                                        modifier = Modifier.heightIn(min = 42.dp)
                                    ) {
                                        Text("Change", fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                                    }
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = recipientSearchQuery,
                                onValueChange = { recipientSearchQuery = it },
                                placeholder = { Text("Search friend by name or phone (+257...)") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = EmeraldPrimary) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("gift_recipient_search_input")
                            )

                            if (isSearchingUsers) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = EmeraldPrimary)
                            }

                            val candidateList = remember(recipientSearchQuery, friendTargets, searchedUsers) {
                                if (recipientSearchQuery.isBlank()) {
                                    friendTargets
                                } else {
                                    val combined = LinkedHashMap<String, GiftRecipientTarget>()
                                    friendTargets.filter {
                                        it.name.contains(recipientSearchQuery, ignoreCase = true) ||
                                            it.phone.contains(recipientSearchQuery, ignoreCase = true)
                                    }.forEach { combined[it.userId] = it }
                                    searchedUsers.forEach { u ->
                                        if (!combined.containsKey(u.userId)) {
                                            combined[u.userId] = GiftRecipientTarget(u.userId, u.name, u.phone, u.avatarUrl)
                                        }
                                    }
                                    combined.values.toList()
                                }
                            }

                            if (candidateList.isEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (recipientSearchQuery.isBlank()) {
                                            "No friends in chat yet — type a name or phone number above to find any Yaga user."
                                        } else {
                                            "No Yaga users matched \"$recipientSearchQuery\"."
                                        },
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            } else {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(candidateList, key = { it.userId }) { target ->
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                            modifier = Modifier
                                                .widthIn(min = 120.dp, max = 180.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable {
                                                    selectedRecipient = target
                                                    errorMessage = null
                                                }
                                                .testTag("gift_select_recipient_${target.userId}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                UserAvatar(name = target.name, avatarUrl = target.avatarUrl, size = 32.dp)
                                                Column {
                                                    Text(
                                                        text = target.name,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = target.phone.ifBlank { "Tap to select" },
                                                        fontSize = 10.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider()

                        // 2. GIFT ITEM SECTION
                        Text("2. Select Gift Item", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                        if (selectedProduct != null) {
                            val prod = selectedProduct!!
                            val isOnWishlist = recipientWishlistIds.contains(prod.productId)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, if (isOnWishlist) GoldAccent else MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        if (prod.imageUrls.firstOrNull()?.isNotBlank() == true) {
                                            AsyncImage(
                                                model = prod.imageUrls.first(),
                                                contentDescription = prod.title,
                                                modifier = Modifier
                                                    .size(56.dp)
                                                    .clip(RoundedCornerShape(10.dp)),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = EmeraldContainer,
                                                modifier = Modifier.size(56.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Default.ShoppingBag, contentDescription = null, tint = EmeraldPrimary)
                                                }
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            if (isOnWishlist) {
                                                Text(
                                                    text = "ON RECIPIENT'S WISHLIST",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = Color(0xFFB45309)
                                                )
                                            }
                                            Text(prod.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                text = "${CurrencyFormatter.formatPrice(prod.price, preferredCurrency, prod.currency)} • ${prod.sellerName}",
                                                fontSize = 12.sp,
                                                color = EmeraldPrimary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        TextButton(onClick = { selectedProduct = null }) {
                                            Text("Swap", fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    // Quantity stepper
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Quantity (Max ${prod.stockCount})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            FilledTonalIconButton(
                                                onClick = { if (quantity > 1) quantity-- },
                                                enabled = quantity > 1,
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(Icons.Default.Remove, contentDescription = "Decrease quantity", modifier = Modifier.size(16.dp))
                                            }
                                            Text(
                                                text = "$quantity",
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 15.sp,
                                                modifier = Modifier.padding(horizontal = 12.dp)
                                            )
                                            FilledTonalIconButton(
                                                onClick = { if (quantity < prod.stockCount) quantity++ },
                                                enabled = quantity < prod.stockCount,
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(Icons.Default.Add, contentDescription = "Increase quantity", modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = productSearchQuery,
                                onValueChange = { productSearchQuery = it },
                                placeholder = { Text("Search Isoko items to gift...") },
                                leadingIcon = { Icon(Icons.Default.Storefront, contentDescription = null, tint = EmeraldPrimary) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("gift_product_search_input")
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(eligibleProducts.take(20), key = { it.productId }) { item ->
                                    val wishlisted = recipientWishlistIds.contains(item.productId)
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        border = BorderStroke(
                                            width = if (wishlisted) 1.5.dp else 1.dp,
                                            color = if (wishlisted) GoldAccent else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .width(156.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable {
                                                selectedProduct = item
                                                quantity = 1
                                                errorMessage = null
                                            }
                                            .testTag("gift_select_product_${item.productId}")
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (wishlisted) {
                                                Surface(shape = RoundedCornerShape(6.dp), color = GoldAccent.copy(alpha = 0.25f)) {
                                                    Text(
                                                        text = "Wishlist Hint",
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = Color(0xFF92400E),
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            if (item.imageUrls.firstOrNull()?.isNotBlank() == true) {
                                                AsyncImage(
                                                    model = item.imageUrls.first(),
                                                    contentDescription = item.title,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(78.dp)
                                                        .clip(RoundedCornerShape(10.dp)),
                                                    contentScale = ContentScale.Crop
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(78.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(EmeraldContainer),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(Icons.Default.ShoppingBag, contentDescription = null, tint = EmeraldPrimary)
                                                }
                                            }
                                            Text(item.title, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                text = CurrencyFormatter.formatPrice(item.price, preferredCurrency, item.currency),
                                                color = EmeraldPrimary,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider()

                        // 3. OCCASION, WRAP THEME & NOTE
                        Text("3. Gift Wrap & Personal Touch", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(GiftThemes.occasions) { occasion ->
                                FilterChip(
                                    selected = selectedOccasion == occasion,
                                    onClick = { selectedOccasion = occasion },
                                    label = { Text(occasion, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                                )
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(GiftThemes.wrapStyles) { style ->
                                val isSel = selectedWrapTheme == style.id
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.Transparent,
                                    border = BorderStroke(if (isSel) 2.5.dp else 1.dp, if (isSel) style.accentColor else MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { selectedWrapTheme = style.id }
                                        .testTag("gift_wrap_theme_${style.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .background(style.brush())
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isSel) Icons.Default.CheckCircle else Icons.Default.CardGiftcard,
                                            contentDescription = null,
                                            tint = style.accentColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(style.label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = personalNote,
                            onValueChange = { personalNote = it },
                            label = { Text("Personal Gift Card Message (Optional)") },
                            placeholder = { Text("Write a warm note for their unwrap card...") },
                            minLines = 2,
                            maxLines = 3,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gift_personal_note_input")
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Surprise Mode", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text("Hide the item name & photo until they tap Unwrap", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Switch(
                                        checked = isSurpriseHidden,
                                        onCheckedChange = { isSurpriseHidden = it },
                                        modifier = Modifier.testTag("gift_surprise_mode_switch")
                                    )
                                }
                                HorizontalDivider()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Secret Admirer", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text("Show as “Secret Admirer” until delivered", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Switch(
                                        checked = isSecretAdmirer,
                                        onCheckedChange = { isSecretAdmirer = it },
                                        modifier = Modifier.testTag("gift_secret_admirer_switch")
                                    )
                                }
                                HorizontalDivider()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Schedule Countdown Lock ⏳", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text("Locks the unwrap button with a live countdown timer until a chosen day", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Switch(
                                        checked = isScheduledCountdown,
                                        onCheckedChange = { isScheduledCountdown = it },
                                        modifier = Modifier.testTag("gift_schedule_switch")
                                    )
                                }
                                AnimatedVisibility(visible = isScheduledCountdown) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text("Unlock Date Preset:", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = EmeraldPrimary)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            listOf(
                                                "TOMORROW" to "24h (Tomorrow)",
                                                "3DAYS" to "In 3 Days",
                                                "WEEK" to "1 Week",
                                                "NEWYEAR" to "New Year 2027"
                                            ).forEach { (optId, optLabel) ->
                                                FilterChip(
                                                    selected = selectedUnlockOption == optId,
                                                    onClick = { selectedUnlockOption = optId },
                                                    label = { Text(optLabel, fontSize = 10.5.sp, fontWeight = FontWeight.Bold) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }
                                HorizontalDivider()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Handwritten Card & Luxury Ribbon 💌", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text("Seller writes a physical card & wraps with satin ribbon (+2,000 F)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Switch(
                                        checked = includeHandwrittenCard,
                                        onCheckedChange = { includeHandwrittenCard = it },
                                        modifier = Modifier.testTag("gift_card_addon_switch")
                                    )
                                }
                                AnimatedVisibility(visible = includeHandwrittenCard) {
                                    OutlinedTextField(
                                        value = customCardMessage,
                                        onValueChange = { customCardMessage = it },
                                        label = { Text("Note to write on physical card") },
                                        placeholder = { Text("e.g. Happy Birthday Chantal! From Eric with love.") },
                                        maxLines = 2,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 6.dp)
                                            .testTag("gift_custom_card_message_input")
                                    )
                                }
                            }
                        }

                        HorizontalDivider()

                        // 4. PREPAID DELIVERY TIER & PAYMENT (NO COD!)
                        Text("4. Prepaid Delivery & Payment", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                Triple("STANDARD", "Courier", "2,000 F"),
                                Triple("EXPRESS", "Express", "5,000 F"),
                                Triple("PICKUP", "Self-Pickup", "Free")
                            ).forEach { (id, title, fee) ->
                                FilterChip(
                                    selected = deliveryMethod == id,
                                    onClick = { deliveryMethod = id },
                                    label = { Text("$title ($fee)", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = EmeraldContainer.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = EmeraldDark, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "Gifts are strictly prepaid so the courier never asks your recipient for cash. They privately provide their delivery address when unwrapping.",
                                    fontSize = 11.sp,
                                    color = EmeraldDark
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "LUMICASH" to "Lumicash",
                                "ECOCASH" to "Ecocash",
                                "CARD" to "Card",
                                "BCB" to "BCB Bank"
                            ).forEach { (id, label) ->
                                FilterChip(
                                    selected = paymentProviderId == id,
                                    onClick = { paymentProviderId = id },
                                    label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("gift_payment_provider_$id")
                                )
                            }
                        }

                        AnimatedVisibility(visible = paymentProviderId == "LUMICASH" || paymentProviderId == "ECOCASH") {
                            OutlinedTextField(
                                value = payerPhone,
                                onValueChange = { payerPhone = it; errorMessage = null },
                                label = {
                                    Text(
                                        if (paymentProviderId == "LUMICASH") "Lumicash Number (*163#)" else "Ecocash Number (*150#)"
                                    )
                                },
                                placeholder = { Text("+257 6X XXX XXX") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("gift_payer_phone_input")
                            )
                        }

                        OutlinedTextField(
                            value = paymentReference,
                            onValueChange = { paymentReference = it },
                            label = { Text("Payment Reference (Optional)") },
                            placeholder = { Text("Transaction ID or leave blank for auto-ref") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gift_payment_ref_input")
                        )

                        if (errorMessage != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorMessage!!,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }

                    // Bottom Action Bar
                    HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            val totalDisplay = if (selectedProduct != null) {
                                val src = selectedProduct!!.currency.ifBlank { "BIF" }
                                val feeInSrc = if (src == "BIF") (deliveryFeeBif + cardAddonFeeBif) else 0.0
                                CurrencyFormatter.formatPrice(itemSubtotal + feeInSrc, preferredCurrency, src)
                            } else {
                                "Select item"
                            }
                            Text("Prepaid Total", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(totalDisplay, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = EmeraldPrimary)
                        }

                        Button(
                            onClick = {
                                val target = selectedRecipient
                                val item = selectedProduct
                                if (target == null) {
                                    errorMessage = "Please choose a recipient first."
                                    return@Button
                                }
                                if (item == null) {
                                    errorMessage = "Please select an Isoko item to gift."
                                    return@Button
                                }
                                if ((paymentProviderId == "LUMICASH" || paymentProviderId == "ECOCASH") && payerPhone.filter { it.isDigit() }.length < 6) {
                                    errorMessage = "Enter a valid mobile money phone number to prepay."
                                    return@Button
                                }
                                scope.launch {
                                    isSending = true
                                    errorMessage = null
                                    val result = onSendGift(
                                        item,
                                        quantity,
                                        target.userId,
                                        target.name,
                                        target.phone,
                                        selectedOccasion,
                                        selectedWrapTheme,
                                        personalNote,
                                        isSurpriseHidden,
                                        isSecretAdmirer,
                                        paymentMethodLabel,
                                        paymentProviderId,
                                        payerPhone,
                                        paymentReference,
                                        deliveryMethod,
                                        unlockTimestamp,
                                        includeHandwrittenCard,
                                        customCardMessage
                                    )
                                    isSending = false
                                    result.onSuccess { created ->
                                        sentGift = created
                                    }.onFailure { err ->
                                        errorMessage = err.message ?: "Failed to send gift."
                                    }
                                }
                            },
                            enabled = !isSending && selectedRecipient != null && selectedProduct != null,
                            colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = Color.Black),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .heightIn(min = 50.dp)
                                .testTag("confirm_send_gift_button")
                        ) {
                            if (isSending) {
                                CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.CardGiftcard, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Pay & Send Gift", fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }
        }
    }
}
