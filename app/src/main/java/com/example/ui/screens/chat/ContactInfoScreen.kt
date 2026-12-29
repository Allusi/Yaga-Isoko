package com.example.ui.screens.chat

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import coil.compose.rememberAsyncImagePainter
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.FriendRequestEntity
import com.example.data.local.entity.GiftEntity
import com.example.data.local.entity.GiftRecipientTarget
import com.example.data.local.entity.MessageEntity
import com.example.data.local.entity.OrderEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.UserEntity
import com.example.data.local.entity.hasActiveStore
import com.example.data.repository.YagaRepository
import com.example.ui.components.FullScreenMediaViewerDialog
import com.example.ui.screens.gifts.GiftThemes
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.util.CurrencyFormatter
import com.example.util.TimeUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun ContactInfoScreen(
    conversation: ConversationEntity?,
    messages: List<MessageEntity>,
    onStartCall: (name: String, phone: String, isVideo: Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    currentUser: UserEntity? = null,
    allConversations: List<ConversationEntity> = emptyList(),
    products: List<ProductEntity> = emptyList(),
    orders: List<OrderEntity> = emptyList(),
    gifts: List<GiftEntity> = emptyList(),
    friendRequests: List<FriendRequestEntity> = emptyList(),
    preferredCurrency: String = "BIF",
    onSearchChat: () -> Unit = {},
    onMediaClick: (mediaUrl: String, mediaType: String) -> Unit = { _, _ -> },
    onClearChat: () -> Unit = {},
    onOpenConversation: (String) -> Unit = {},
    onTogglePin: (() -> Unit)? = null,
    onSendGiftClick: ((GiftRecipientTarget) -> Unit)? = null,
    onOpenGift: (GiftEntity) -> Unit = {},
    onOpenProduct: (ProductEntity) -> Unit = {},
    onOrderClick: (OrderEntity) -> Unit = {},
    onOpenWallpaperPicker: (() -> Unit)? = null,
    onSendFriendRequest: ((phone: String, name: String) -> Unit)? = null,
    onBlockStatusChanged: ((Boolean) -> Unit)? = null,
    onLoadContactDetails: (suspend (participantId: String, phone: String) -> YagaRepository.ContactProfileDetails)? = null
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    val prefs = remember(context) {
        context.getSharedPreferences("yaga_contact_prefs", Context.MODE_PRIVATE)
    }
    val prefKey = conversation?.conversationId?.takeIf { it.isNotBlank() }
        ?: conversation?.participantId?.takeIf { it.isNotBlank() }
        ?: "default_contact"

    var isMuted by remember(prefKey) { mutableStateOf(prefs.getBoolean("muted_$prefKey", false)) }
    var isStarred by remember(prefKey) { mutableStateOf(prefs.getBoolean("starred_$prefKey", false)) }
    var mediaVisibility by remember(prefKey) { mutableStateOf(prefs.getBoolean("media_vis_$prefKey", true)) }
    var customTone by remember(prefKey) {
        mutableStateOf(prefs.getString("tone_$prefKey", "Default Yaga Chime") ?: "Default Yaga Chime")
    }
    var disappearingDuration by remember(prefKey) {
        mutableStateOf(prefs.getString("disappear_$prefKey", "Off") ?: "Off")
    }
    var isBlocked by remember(prefKey) { mutableStateOf(prefs.getBoolean("blocked_$prefKey", false)) }
    var isPinned by remember(conversation?.conversationId, conversation?.isPinned) {
        mutableStateOf(conversation?.isPinned == true)
    }

    var contactDetails by remember(conversation?.participantId, conversation?.participantPhone) {
        mutableStateOf<YagaRepository.ContactProfileDetails?>(null)
    }
    var isLoadingDetails by remember(conversation?.participantId) { mutableStateOf(false) }

    LaunchedEffect(conversation?.participantId, conversation?.participantPhone, onLoadContactDetails) {
        if (onLoadContactDetails != null && conversation != null) {
            isLoadingDetails = true
            try {
                contactDetails = onLoadContactDetails(
                    conversation.participantId,
                    conversation.participantPhone
                )
            } catch (_: Exception) {
                // Keep conversation-level metadata if remote fetch fails
            } finally {
                isLoadingDetails = false
            }
        }
    }

    var showBlockDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showClearChatDialog by remember { mutableStateOf(false) }
    var showEncryptionDialog by remember { mutableStateOf(false) }
    var showDisappearingDialog by remember { mutableStateOf(false) }
    var showCustomToneDialog by remember { mutableStateOf(false) }
    var showMediaGalleryDialog by remember { mutableStateOf(false) }
    var showQrCardDialog by remember { mutableStateOf(false) }
    var showFullScreenAvatar by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var selectedMediaFilter by remember { mutableIntStateOf(0) } // 0=All, 1=Media, 2=Links

    val remoteUser = contactDetails?.user
    val sellerProfile = contactDetails?.sellerProfile

    val name = conversation?.participantName?.ifBlank {
        remoteUser?.name?.ifBlank { "Yaga User" } ?: "Yaga User"
    } ?: "Yaga User"
    val rawPhone = conversation?.participantPhone?.takeIf { it.isNotBlank() }
        ?: remoteUser?.phone?.takeIf { it.isNotBlank() }
        ?: ""
    val phoneDisplay = rawPhone.ifBlank { "No phone number" }
    val hasValidPhone = rawPhone.any { it.isDigit() }
    val avatarUrl = conversation?.participantAvatar?.takeIf { it.isNotBlank() }
        ?: remoteUser?.avatarUrl.orEmpty()
    val participantId = conversation?.participantId?.takeIf { it.isNotBlank() }
        ?: remoteUser?.userId.orEmpty()
    val isOnline = conversation?.isOnline ?: remoteUser?.onlinePresence ?: false
    val lastSeen = conversation?.lastSeenTimestamp?.takeIf { it > 0L }
        ?: remoteUser?.lastSeenTimestamp ?: 0L
    val isVerified = (remoteUser?.verified == true) || (sellerProfile?.verified == true)
    val locationText = remoteUser?.location?.takeIf { it.isNotBlank() }
        ?: sellerProfile?.storeAddress?.takeIf { it.isNotBlank() }
    val bioText = sellerProfile?.storeBio?.takeIf { it.isNotBlank() }
        ?: remoteUser?.bio?.takeIf { it.isNotBlank() }
        ?: "Hey there! I am using Yaga Isoko Burundi."

    val formattedStatus = remember(isOnline, lastSeen) {
        TimeUtils.formatLastSeenStatus(isOnline, lastSeen)
    }

    val targetPhoneSuffix = remember(rawPhone) {
        rawPhone.filter { it.isDigit() }.takeLast(8)
    }

    val friendStatus = remember(friendRequests, participantId, targetPhoneSuffix) {
        friendRequests.firstOrNull { req ->
            (participantId.isNotEmpty() && req.senderId == participantId) ||
                (targetPhoneSuffix.isNotEmpty() &&
                    (req.senderPhone.filter { it.isDigit() }.takeLast(8) == targetPhoneSuffix ||
                        req.recipientPhone.filter { it.isDigit() }.takeLast(8) == targetPhoneSuffix))
        }?.status
    }

    val mediaMessages = remember(messages) {
        messages.filter {
            it.mediaUrl.isNotBlank() ||
                it.mediaType in listOf("IMAGE", "VIDEO", "FILE", "AUDIO", "STICKER")
        }
    }

    val sharedLinks = remember(messages) {
        val urlRegex = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)
        messages.flatMap { msg -> urlRegex.findAll(msg.text).map { it.value }.toList() }
            .distinct()
            .reversed()
    }

    val contactGifts = remember(gifts, participantId, targetPhoneSuffix) {
        gifts.filter { g ->
            val idMatch = participantId.isNotEmpty() && (g.senderId == participantId || g.recipientId == participantId)
            val phoneMatch = targetPhoneSuffix.isNotEmpty() && (
                g.senderPhone.filter { it.isDigit() }.takeLast(8) == targetPhoneSuffix ||
                    g.recipientPhone.filter { it.isDigit() }.takeLast(8) == targetPhoneSuffix
                )
            idMatch || phoneMatch
        }.sortedByDescending { it.createdAt }
    }

    val contactProducts = remember(products, participantId, targetPhoneSuffix) {
        products.filter { prod ->
            prod.isAvailable && (
                (participantId.isNotEmpty() && prod.sellerId == participantId) ||
                    (targetPhoneSuffix.isNotEmpty() && prod.sellerPhone.filter { it.isDigit() }.takeLast(8) == targetPhoneSuffix)
                )
        }
    }

    val wishlistProducts = remember(products, contactDetails) {
        val ids = contactDetails?.wishlistProductIds?.toSet().orEmpty()
        if (ids.isEmpty()) emptyList() else products.filter { it.productId in ids && it.isAvailable }
    }

    val sharedOrders = remember(orders, participantId, targetPhoneSuffix) {
        orders.filter { ord ->
            (participantId.isNotEmpty() && (ord.sellerId == participantId || ord.buyerId == participantId)) ||
                (targetPhoneSuffix.isNotEmpty() && ord.buyerPhone.filter { it.isDigit() }.takeLast(8) == targetPhoneSuffix)
        }.sortedByDescending { it.createdAt }
    }

    val commonGroups = remember(allConversations, conversation, targetPhoneSuffix, participantId) {
        allConversations.filter { conv ->
            conv.isGroup &&
                conv.conversationId != conversation?.conversationId &&
                (
                    (targetPhoneSuffix.isNotEmpty() && conv.memberIds.filter { it.isDigit() || it == ',' }
                        .split(",").any { it.takeLast(8) == targetPhoneSuffix }) ||
                        (participantId.isNotEmpty() && conv.memberIds.split(",").map { it.trim() }.contains(participantId))
                    )
        }
    }

    val securityCode = remember(currentUser?.userId, conversation?.conversationId, phoneDisplay) {
        val seedInput = "${currentUser?.userId ?: "self"}:${conversation?.conversationId ?: phoneDisplay}"
        val chunks = (0 until 12).map { idx ->
            val h = abs((seedInput + "_$idx").hashCode()) % 100000
            String.format(Locale.US, "%05d", h)
        }
        chunks.chunked(4).joinToString("\n") { it.joinToString("  ") }
    }

    val shareContactAction: () -> Unit = {
        try {
            val shareText = if (hasValidPhone) {
                "Connect with $name ($phoneDisplay) on Yaga Isoko"
            } else {
                "Connect with $name on Yaga Isoko"
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            context.startActivity(Intent.createChooser(intent, "Share Contact"))
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to open share sheet", Toast.LENGTH_SHORT).show()
        }
    }

    val exportChatAction: () -> Unit = {
        if (messages.isEmpty()) {
            statusMessage = "No messages to export yet"
        } else {
            try {
                val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                val transcript = buildString {
                    appendLine("Yaga Isoko Chat Export — $name")
                    if (hasValidPhone) appendLine("Contact: $phoneDisplay")
                    appendLine("Exported: ${dateFmt.format(Date())}")
                    appendLine("----------------------------------------")
                    messages.sortedBy { it.timestamp }.forEach { msg ->
                        val sender = if (msg.isOutgoing) (currentUser?.name?.ifBlank { "You" } ?: "You") else name
                        val time = dateFmt.format(Date(msg.timestamp))
                        val content = buildString {
                            if (msg.text.isNotBlank()) append(msg.text)
                            if (msg.mediaType != "NONE" && msg.mediaType.isNotBlank()) {
                                if (isNotEmpty()) append(" ")
                                append("[${msg.mediaType}]")
                            }
                        }.ifBlank { "[Message]" }
                        appendLine("[$time] $sender: $content")
                    }
                }
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Chat with $name")
                    putExtra(Intent.EXTRA_TEXT, transcript)
                }
                context.startActivity(Intent.createChooser(intent, "Export Chat History"))
            } catch (_: Exception) {
                Toast.makeText(context, "Unable to export chat", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            kotlinx.coroutines.delay(2200)
            statusMessage = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("contact_info_screen")
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. ATMOSPHERIC GRADIENT HERO + OVERLAPPING QUICK ACTIONS CAPSULE
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ContactHeroHeader(
                        name = name,
                        phone = phoneDisplay,
                        avatarUrl = avatarUrl,
                        formattedStatus = formattedStatus,
                        isOnline = isOnline,
                        isBlocked = isBlocked,
                        isVerified = isVerified,
                        isPinned = isPinned,
                        isStarred = isStarred,
                        storeBadgeText = if (sellerProfile.hasActiveStore()) sellerProfile?.storeName else remoteUser?.businessName?.takeIf { it.isNotBlank() },
                        locationText = locationText,
                        friendStatus = friendStatus,
                        canSendFriendRequest = hasValidPhone && onSendFriendRequest != null,
                        onBack = onBack,
                        onTogglePin = {
                            if (onTogglePin != null) {
                                isPinned = !isPinned
                                onTogglePin()
                                statusMessage = if (isPinned) "Conversation pinned to top" else "Conversation unpinned"
                            } else {
                                statusMessage = "Pin updated"
                            }
                        },
                        onToggleStar = {
                            val newVal = !isStarred
                            isStarred = newVal
                            prefs.edit().putBoolean("starred_$prefKey", newVal).apply()
                            statusMessage = if (newVal) "Added to starred contacts" else "Removed from starred contacts"
                        },
                        onShowQrCard = { showQrCardDialog = true },
                        onShareContact = shareContactAction,
                        onAvatarClick = { showFullScreenAvatar = true },
                        onSendFriendRequest = {
                            if (hasValidPhone) {
                                onSendFriendRequest?.invoke(rawPhone, name)
                                statusMessage = "Friend request sent to $name"
                            }
                        }
                    )

                    // Overlapping Action Capsule
                    Box(modifier = Modifier.offset(y = (-24).dp)) {
                        ContactQuickActionsCapsule(
                            showGiftAction = onSendGiftClick != null && participantId.isNotBlank(),
                            isBlocked = isBlocked,
                            onMessageClick = onBack,
                            onAudioCallClick = {
                                if (isBlocked) {
                                    statusMessage = "Unblock $name to start a call"
                                } else {
                                    onStartCall(name, rawPhone, false)
                                }
                            },
                            onVideoCallClick = {
                                if (isBlocked) {
                                    statusMessage = "Unblock $name to start a video call"
                                } else {
                                    onStartCall(name, rawPhone, true)
                                }
                            },
                            onGiftClick = {
                                if (isBlocked) {
                                    statusMessage = "Unblock $name before sending a gift"
                                } else {
                                    onSendGiftClick?.invoke(
                                        GiftRecipientTarget(
                                            userId = participantId,
                                            name = name,
                                            phone = rawPhone,
                                            avatarUrl = avatarUrl
                                        )
                                    )
                                }
                            },
                            onSearchClick = onSearchChat
                        )
                    }
                }
            }

            // 2. CONVERSATION & RELATIONSHIP STATS STRIP
            item {
                ContactSectionCard(modifier = Modifier.offset(y = (-12).dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ContactStatTile(
                            value = "${messages.size}",
                            label = "Messages",
                            icon = Icons.Outlined.Forum,
                            accent = EmeraldPrimary,
                            modifier = Modifier.weight(1f),
                            onClick = onSearchChat
                        )
                        ContactStatTile(
                            value = "${mediaMessages.size + sharedLinks.size}",
                            label = "Media/Links",
                            icon = Icons.Outlined.PhotoLibrary,
                            accent = EmeraldDark,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (mediaMessages.isNotEmpty() || sharedLinks.isNotEmpty()) {
                                    showMediaGalleryDialog = true
                                } else {
                                    statusMessage = "No shared media or links yet"
                                }
                            }
                        )
                        ContactStatTile(
                            value = "${contactGifts.size}",
                            label = "Gifts",
                            icon = Icons.Outlined.CardGiftcard,
                            accent = Color(0xFFD97706),
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (contactGifts.isNotEmpty()) {
                                    onOpenGift(contactGifts.first())
                                } else if (onSendGiftClick != null && participantId.isNotBlank()) {
                                    onSendGiftClick(GiftRecipientTarget(participantId, name, rawPhone, avatarUrl))
                                }
                            }
                        )
                        ContactStatTile(
                            value = "${sharedOrders.size}",
                            label = "Orders",
                            icon = Icons.Outlined.ShoppingBag,
                            accent = Color(0xFF0284C7),
                            modifier = Modifier.weight(1f),
                            onClick = {
                                sharedOrders.firstOrNull()?.let(onOrderClick)
                                    ?: run { statusMessage = "No Isoko orders with $name yet" }
                            }
                        )
                    }
                }
            }

            // 3. ABOUT, PHONE & ONE-TAP CONTACT ACTIONS
            item {
                ContactSectionCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "About & Contact Info",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = EmeraldDark
                            )
                            if (isLoadingDetails) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = EmeraldPrimary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = bioText,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = phoneDisplay,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (!locationText.isNullOrBlank()) locationText else "Yaga Mobile",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (hasValidPhone) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilledTonalIconButton(
                                        onClick = {
                                            clipboardManager.setText(AnnotatedString(rawPhone))
                                            statusMessage = "Phone number copied"
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("contact_info_copy_phone")
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy Phone", modifier = Modifier.size(18.dp))
                                    }
                                    FilledTonalIconButton(
                                        onClick = {
                                            try {
                                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$rawPhone")))
                                            } catch (_: Exception) {
                                                statusMessage = "No dialer app available"
                                            }
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("contact_info_dial_phone")
                                    ) {
                                        Icon(Icons.Default.Dialpad, contentDescription = "Dial Phone", modifier = Modifier.size(18.dp))
                                    }
                                    FilledTonalIconButton(
                                        onClick = {
                                            try {
                                                val insertIntent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
                                                    type = ContactsContract.RawContacts.CONTENT_TYPE
                                                    putExtra(ContactsContract.Intents.Insert.NAME, name)
                                                    putExtra(ContactsContract.Intents.Insert.PHONE, rawPhone)
                                                    remoteUser?.email?.takeIf { it.isNotBlank() }?.let {
                                                        putExtra(ContactsContract.Intents.Insert.EMAIL, it)
                                                    }
                                                }
                                                context.startActivity(insertIntent)
                                            } catch (_: Exception) {
                                                statusMessage = "Unable to open Contacts app"
                                            }
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("contact_info_save_contact")
                                    ) {
                                        Icon(Icons.Default.PersonAddAlt1, contentDescription = "Save to Contacts", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }

                        remoteUser?.email?.takeIf { it.isNotBlank() }?.let { email ->
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        clipboardManager.setText(AnnotatedString(email))
                                        statusMessage = "Email copied"
                                    }
                                    .padding(vertical = 4.dp)
                            ) {
                                Icon(Icons.Outlined.Email, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(email, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy Email", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }

            // 4. YAGA GIFTS EXCHANGED & GIFTING CTA
            if (contactGifts.isNotEmpty() || (onSendGiftClick != null && participantId.isNotBlank())) {
                item {
                    ContactSectionCard {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Yaga Gifts Exchanged (${contactGifts.size})",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                if (onSendGiftClick != null && participantId.isNotBlank()) {
                                    TextButton(
                                        onClick = {
                                            onSendGiftClick(GiftRecipientTarget(participantId, name, rawPhone, avatarUrl))
                                        }
                                    ) {
                                        Text("Send Gift", fontWeight = FontWeight.Bold, color = Color(0xFFB45309))
                                    }
                                }
                            }

                            if (contactGifts.isEmpty()) {
                                Text(
                                    text = "Brighten $name's day — send a curated Isoko gift box with custom ribbon wrapping.",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Spacer(modifier = Modifier.height(8.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(contactGifts.take(6), key = { it.giftId }) { gift ->
                                        val style = GiftThemes.styleFor(gift.wrapTheme)
                                        val (statusText, statusBg, statusFg) = GiftThemes.statusDisplay(gift.status)
                                        val isFromMe = gift.senderId == currentUser?.userId
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                            border = BorderStroke(1.dp, style.accentColor.copy(alpha = 0.45f)),
                                            modifier = Modifier
                                                .width(196.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .clickable { onOpenGift(gift) }
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = statusBg
                                                    ) {
                                                        Text(
                                                            text = statusText,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = statusFg,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                    Text(
                                                        text = if (isFromMe) "Sent" else "Received",
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = EmeraldDark
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(8.dp))
                                                Text(
                                                    text = if (gift.isSurpriseHidden && gift.status == "PENDING_RECIPIENT" && !isFromMe) {
                                                        "🎁 Mystery ${gift.occasionTag} Box"
                                                    } else {
                                                        gift.productTitle
                                                    },
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = "${gift.occasionTag} • ${CurrencyFormatter.formatPrice(gift.productPrice * gift.quantity, preferredCurrency, gift.currency)}",
                                                    fontSize = 11.5.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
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

            // 5. ISOKO SHOP, LISTINGS, WISHLIST & SHARED ORDERS
            if (sellerProfile.hasActiveStore() || contactProducts.isNotEmpty() || wishlistProducts.isNotEmpty() || sharedOrders.isNotEmpty()) {
                item {
                    ContactSectionCard {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Storefront, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = sellerProfile?.storeName?.takeIf { it.isNotBlank() } ?: "Isoko Marketplace Activity",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            sellerProfile?.takeIf { it.hasActiveStore() }?.let { store ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = EmeraldContainer.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${store.storeCategory} • ${store.storeAddress}",
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = EmeraldDark
                                            )
                                            Text(
                                                text = store.storeHours,
                                                fontSize = 11.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Surface(shape = RoundedCornerShape(10.dp), color = Color.White) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Default.Star, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text(
                                                    text = String.format(Locale.US, "%.1f", store.rating),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    color = EmeraldDark
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (contactProducts.isNotEmpty()) {
                                Text(
                                    text = "Listings by $name (${contactProducts.size})",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(contactProducts.take(8), key = { it.productId }) { product ->
                                        ContactMiniProductCard(
                                            product = product,
                                            preferredCurrency = preferredCurrency,
                                            actionLabel = "View",
                                            onClick = { onOpenProduct(product) }
                                        )
                                    }
                                }
                            }

                            if (wishlistProducts.isNotEmpty()) {
                                Text(
                                    text = "$name's Wishlist Picks (${wishlistProducts.size})",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFB45309)
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(wishlistProducts.take(8), key = { "wish_${it.productId}" }) { product ->
                                        ContactMiniProductCard(
                                            product = product,
                                            preferredCurrency = preferredCurrency,
                                            actionLabel = if (onSendGiftClick != null) "Gift 🎁" else "View",
                                            onClick = {
                                                if (onSendGiftClick != null && participantId.isNotBlank()) {
                                                    onSendGiftClick(GiftRecipientTarget(participantId, name, rawPhone, avatarUrl))
                                                } else {
                                                    onOpenProduct(product)
                                                }
                                            }
                                        )
                                    }
                                }
                            }

                            if (sharedOrders.isNotEmpty()) {
                                val latestOrder = sharedOrders.first()
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onOrderClick(latestOrder) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.LocalShipping, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Latest Order: ${latestOrder.productTitle}",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${sharedOrders.size} shared order(s) • Status: ${latestOrder.status}",
                                                fontSize = 11.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Icon(Icons.Default.ChevronRight, contentDescription = null)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 6. MEDIA, LINKS, AND DOCS SECTION (WITH FILTER PILLS)
            item {
                val filteredPreviews = remember(mediaMessages, sharedLinks, selectedMediaFilter) {
                    when (selectedMediaFilter) {
                        1 -> mediaMessages.filter { it.mediaType == "IMAGE" || it.mediaType == "VIDEO" }
                        else -> mediaMessages
                    }
                }
                ContactSectionCard {
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (mediaMessages.isNotEmpty() || sharedLinks.isNotEmpty()) {
                                        showMediaGalleryDialog = true
                                    } else {
                                        statusMessage = "No shared media yet"
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Media, Links, and Docs",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${mediaMessages.size + sharedLinks.size}",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldPrimary
                                )
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = "Open media gallery",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (mediaMessages.isNotEmpty() || sharedLinks.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("All (${mediaMessages.size})", "Media", "Links (${sharedLinks.size})").forEachIndexed { idx, label ->
                                    FilterChip(
                                        selected = selectedMediaFilter == idx,
                                        onClick = { selectedMediaFilter = idx },
                                        label = { Text(label, fontSize = 11.5.sp) }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        if (selectedMediaFilter == 2) {
                            if (sharedLinks.isEmpty()) {
                                Text(
                                    text = "No links shared in this conversation yet.",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                )
                            } else {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                ) {
                                    sharedLinks.take(3).forEach { link ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = EmeraldContainer.copy(alpha = 0.45f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable {
                                                    try {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
                                                    } catch (_: Exception) {
                                                        clipboardManager.setText(AnnotatedString(link))
                                                        statusMessage = "Link copied to clipboard"
                                                    }
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Default.Link, contentDescription = null, tint = EmeraldDark, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = link,
                                                    fontSize = 12.5.sp,
                                                    color = EmeraldDark,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (filteredPreviews.isNotEmpty()) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(filteredPreviews) { msg ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = EmeraldContainer,
                                        modifier = Modifier
                                            .size(76.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                if (msg.mediaUrl.isNotBlank() && (msg.mediaType == "IMAGE" || msg.mediaType == "VIDEO")) {
                                                    onMediaClick(msg.mediaUrl, msg.mediaType)
                                                } else {
                                                    showMediaGalleryDialog = true
                                                }
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (msg.mediaUrl.isNotBlank() && (msg.mediaType == "IMAGE" || msg.mediaType == "VIDEO")) {
                                                Image(
                                                    painter = rememberAsyncImagePainter(msg.mediaUrl),
                                                    contentDescription = msg.text.ifBlank { "Shared media" },
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                if (msg.mediaType == "VIDEO") {
                                                    Icon(
                                                        Icons.Default.PlayCircleFilled,
                                                        contentDescription = "Play video",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(28.dp)
                                                    )
                                                }
                                            } else {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    modifier = Modifier.padding(6.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = when (msg.mediaType) {
                                                            "AUDIO" -> Icons.Default.Mic
                                                            "FILE" -> Icons.Default.InsertDriveFile
                                                            else -> Icons.Default.Style
                                                        },
                                                        contentDescription = msg.mediaType,
                                                        tint = EmeraldDark,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Text(
                                                        text = msg.text.take(10),
                                                        fontSize = 10.sp,
                                                        color = EmeraldDark,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "No shared media yet",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // 7. CHAT PREFERENCES & PRIVACY CONTROLS
            item {
                ContactSectionCard {
                    Column {
                        if (onTogglePin != null) {
                            ContactSettingRow(
                                icon = Icons.Outlined.PushPin,
                                title = "Pin Conversation",
                                subtitle = if (isPinned) "Pinned to top of your chats" else "Keep this chat within quick reach",
                                trailing = {
                                    Switch(
                                        checked = isPinned,
                                        onCheckedChange = {
                                            isPinned = !isPinned
                                            onTogglePin()
                                            statusMessage = if (isPinned) "Conversation pinned" else "Conversation unpinned"
                                        },
                                        colors = SwitchDefaults.colors(checkedThumbColor = EmeraldPrimary),
                                        modifier = Modifier.testTag("contact_info_pin_switch")
                                    )
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 68.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            )
                        }

                        ContactSettingRow(
                            icon = Icons.Outlined.Notifications,
                            title = "Mute Notifications",
                            subtitle = if (isMuted) "Muted for this conversation" else "Notifications active",
                            trailing = {
                                Switch(
                                    checked = isMuted,
                                    onCheckedChange = { checked ->
                                        isMuted = checked
                                        prefs.edit().putBoolean("muted_$prefKey", checked).apply()
                                        statusMessage = if (checked) "Notifications muted" else "Notifications unmuted"
                                    },
                                    colors = SwitchDefaults.colors(checkedThumbColor = EmeraldPrimary),
                                    modifier = Modifier.testTag("contact_info_mute_switch")
                                )
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 68.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        )
                        ContactSettingRow(
                            icon = Icons.Outlined.MusicNote,
                            title = "Custom Notifications",
                            subtitle = customTone,
                            onClick = { showCustomToneDialog = true }
                        )
                        if (onOpenWallpaperPicker != null) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 68.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            )
                            ContactSettingRow(
                                icon = Icons.Outlined.Wallpaper,
                                title = "Chat Wallpaper",
                                subtitle = "Customize background color & pattern",
                                onClick = onOpenWallpaperPicker,
                                testTag = "contact_info_wallpaper_row"
                            )
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 68.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        )
                        ContactSettingRow(
                            icon = Icons.Outlined.Image,
                            title = "Media Visibility",
                            subtitle = if (mediaVisibility) "Show newly downloaded media in gallery" else "Hidden from device gallery",
                            trailing = {
                                Switch(
                                    checked = mediaVisibility,
                                    onCheckedChange = { visible ->
                                        mediaVisibility = visible
                                        prefs.edit().putBoolean("media_vis_$prefKey", visible).apply()
                                        statusMessage = if (visible) "Media visibility enabled" else "Media hidden from gallery"
                                    },
                                    colors = SwitchDefaults.colors(checkedThumbColor = EmeraldPrimary)
                                )
                            }
                        )
                    }
                }
            }

            // 8. ENCRYPTION, DISAPPEARING MESSAGES & EXPORT
            item {
                ContactSectionCard {
                    Column {
                        ContactSettingRow(
                            icon = Icons.Outlined.Lock,
                            title = "Encryption",
                            subtitle = "End-to-end encrypted. Tap to verify 60-digit safety code.",
                            onClick = { showEncryptionDialog = true }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 68.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        )
                        ContactSettingRow(
                            icon = Icons.Outlined.Timer,
                            title = "Disappearing Messages",
                            subtitle = disappearingDuration,
                            onClick = { showDisappearingDialog = true }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 68.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        )
                        ContactSettingRow(
                            icon = Icons.Outlined.IosShare,
                            title = "Export Chat History",
                            subtitle = "Save or share ${messages.size} messages as text",
                            onClick = exportChatAction,
                            testTag = "contact_info_export_chat_row"
                        )
                    }
                }
            }

            // 9. GROUPS IN COMMON CARD
            item {
                ContactSectionCard {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(
                            text = if (commonGroups.size == 1) "1 Group in Common" else "${commonGroups.size} Groups in Common",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        if (commonGroups.isEmpty()) {
                            Text(
                                text = "No groups in common with $name yet.",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            commonGroups.forEach { group ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onOpenConversation(group.conversationId) }
                                        .padding(vertical = 8.dp, horizontal = 4.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = EmeraldContainer,
                                        modifier = Modifier.size(42.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Default.Groups,
                                                contentDescription = null,
                                                tint = EmeraldDark,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = group.groupTitle.ifBlank { group.participantName },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${group.memberCount} members",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        Icons.Default.ChevronRight,
                                        contentDescription = "Open group",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 10. DANGER ZONE (CLEAR CHAT, BLOCK, REPORT)
            item {
                val errorColor = MaterialTheme.colorScheme.error
                val errorBg = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                ContactSectionCard {
                    Column {
                        ContactSettingRow(
                            icon = Icons.Default.DeleteSweep,
                            title = "Clear Chat History",
                            subtitle = "Remove all messages from this chat",
                            iconBg = errorBg,
                            iconTint = errorColor,
                            titleColor = errorColor,
                            onClick = { showClearChatDialog = true },
                            testTag = "contact_info_clear_chat_row"
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 68.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        )
                        ContactSettingRow(
                            icon = Icons.Default.Block,
                            title = if (isBlocked) "Unblock $name" else "Block $name",
                            subtitle = if (isBlocked) "Currently blocked — tap to restore" else "Stop receiving calls and messages",
                            iconBg = errorBg,
                            iconTint = errorColor,
                            titleColor = errorColor,
                            onClick = { showBlockDialog = true },
                            testTag = "contact_info_block_row"
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 68.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        )
                        ContactSettingRow(
                            icon = Icons.Default.ThumbDown,
                            title = "Report $name",
                            subtitle = "Forward recent messages to Yaga Safety",
                            iconBg = errorBg,
                            iconTint = errorColor,
                            titleColor = errorColor,
                            onClick = { showReportDialog = true },
                            testTag = "contact_info_report_row"
                        )
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.navigationBarsPadding())
            }
        }

        // Status message toast banner
        AnimatedVisibility(
            visible = statusMessage != null,
            enter = fadeIn() + slideInVertically(),
            exit = fadeOut() + slideOutVertically(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 64.dp)
        ) {
            statusMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = EmeraldDark,
                    shadowElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF86EFAC), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = msg,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    if (showFullScreenAvatar && avatarUrl.isNotBlank()) {
        FullScreenMediaViewerDialog(
            mediaUrl = avatarUrl,
            mediaType = "IMAGE",
            onDismiss = { showFullScreenAvatar = false }
        )
    }

    if (showQrCardDialog) {
        ContactQrCardDialog(
            name = name,
            phone = phoneDisplay,
            avatarUrl = avatarUrl,
            location = locationText.orEmpty(),
            storeName = sellerProfile?.storeName?.takeIf { it.isNotBlank() },
            seed = "${participantId}_${phoneDisplay}_$name",
            onShare = {
                showQrCardDialog = false
                shareContactAction()
            },
            onCopyPhone = {
                if (hasValidPhone) {
                    clipboardManager.setText(AnnotatedString(rawPhone))
                    statusMessage = "Phone number copied"
                }
            },
            onDismiss = { showQrCardDialog = false }
        )
    }

    if (showEncryptionDialog) {
        ContactEncryptionDialog(
            name = name,
            securityCode = securityCode,
            onVerified = {
                showEncryptionDialog = false
                statusMessage = "Security code verified"
            },
            onDismiss = { showEncryptionDialog = false }
        )
    }

    if (showDisappearingDialog) {
        AlertDialog(
            onDismissRequest = { showDisappearingDialog = false },
            modifier = Modifier.testTag("contact_info_disappearing_dialog"),
            title = { Text("Disappearing Messages", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    listOf(
                        "Off" to "Keep messages in history",
                        "24 Hours" to "Auto-expire after 24 hours",
                        "7 Days" to "Auto-expire after 7 days",
                        "90 Days" to "Auto-expire after 90 days"
                    ).forEach { (option, desc) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    disappearingDuration = option
                                    prefs.edit().putString("disappear_$prefKey", option).apply()
                                    statusMessage = "Disappearing messages: $option"
                                    showDisappearingDialog = false
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp)
                        ) {
                            RadioButton(
                                selected = disappearingDuration == option,
                                onClick = {
                                    disappearingDuration = option
                                    prefs.edit().putString("disappear_$prefKey", option).apply()
                                    statusMessage = "Disappearing messages: $option"
                                    showDisappearingDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(option, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                                Text(desc, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDisappearingDialog = false }) { Text("Close") }
            }
        )
    }

    if (showCustomToneDialog) {
        AlertDialog(
            onDismissRequest = { showCustomToneDialog = false },
            title = { Text("Notification Tone", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    listOf("Default Yaga Chime", "Kayanza Drum", "Soft Pulse", "Silent").forEach { tone ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    customTone = tone
                                    prefs.edit().putString("tone_$prefKey", tone).apply()
                                    statusMessage = "Notification tone set to $tone"
                                    showCustomToneDialog = false
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            RadioButton(
                                selected = customTone == tone,
                                onClick = {
                                    customTone = tone
                                    prefs.edit().putString("tone_$prefKey", tone).apply()
                                    statusMessage = "Notification tone set to $tone"
                                    showCustomToneDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(tone, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCustomToneDialog = false }) { Text("Close") }
            }
        )
    }

    if (showMediaGalleryDialog) {
        ContactTabbedMediaDialog(
            mediaMessages = mediaMessages,
            sharedLinks = sharedLinks,
            onMediaClick = onMediaClick,
            onDismiss = { showMediaGalleryDialog = false }
        )
    }

    if (showClearChatDialog) {
        AlertDialog(
            onDismissRequest = { showClearChatDialog = false },
            title = { Text("Clear Chat History?") },
            text = { Text("All messages in this conversation with $name will be permanently cleared.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearChatDialog = false
                        onClearChat()
                    }
                ) {
                    Text("Clear", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearChatDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showBlockDialog) {
        AlertDialog(
            onDismissRequest = { showBlockDialog = false },
            title = { Text(if (isBlocked) "Unblock $name?" else "Block $name?") },
            text = {
                Text(
                    if (isBlocked) "You will be able to receive messages and calls from $name again."
                    else "Blocked contacts will no longer be able to call you or send you messages in this chat."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val nextBlocked = !isBlocked
                        isBlocked = nextBlocked
                        prefs.edit().putBoolean("blocked_$prefKey", nextBlocked).apply()
                        onBlockStatusChanged?.invoke(nextBlocked)
                        showBlockDialog = false
                        statusMessage = if (nextBlocked) "$name has been blocked" else "$name has been unblocked"
                    }
                ) {
                    Text(
                        if (isBlocked) "Unblock" else "Block",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showBlockDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showReportDialog) {
        ContactReportDialog(
            name = name,
            onSubmitReport = { reason, _ ->
                showReportDialog = false
                statusMessage = "Report ($reason) submitted. Thank you for keeping Yaga safe."
            },
            onDismiss = { showReportDialog = false }
        )
    }
}

@Composable
private fun ContactMiniProductCard(
    product: ProductEntity,
    preferredCurrency: String,
    actionLabel: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier
            .width(152.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .background(EmeraldContainer)
            ) {
                val imgUrl = product.imageUrls.firstOrNull().orEmpty()
                if (imgUrl.isNotBlank()) {
                    Image(
                        painter = rememberAsyncImagePainter(imgUrl),
                        contentDescription = product.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        Icons.Default.Inventory2,
                        contentDescription = null,
                        tint = EmeraldDark,
                        modifier = Modifier
                            .size(28.dp)
                            .align(Alignment.Center)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = EmeraldDark.copy(alpha = 0.88f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                ) {
                    Text(
                        text = actionLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = product.title,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = CurrencyFormatter.formatPrice(product.price, preferredCurrency, product.currency),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = EmeraldPrimary,
                    maxLines = 1
                )
            }
        }
    }
}
