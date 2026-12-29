package com.example.ui.screens.chat

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entity.GiftEntity
import com.example.data.local.entity.MessageEntity
import com.example.data.local.entity.OrderEntity
import com.example.data.local.entity.ProductEntity
import com.example.ui.screens.gifts.GiftChatBubbleCard
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldLight
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalMediaAutoDownloadPolicy
import com.example.ui.theme.ReadBlue
import com.example.util.CurrencyFormatter
import com.example.util.NetworkAndCacheHelper
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun MessageBubble(
    message: MessageEntity,
    currentUserId: String = "usr_self_101",
    isGroup: Boolean = false,
    senderDisplayName: String = "",
    isFirstInGroup: Boolean = true,
    isLastInGroup: Boolean = true,
    isStarred: Boolean = false,
    isPinned: Boolean = false,
    searchQuery: String = "",
    isActiveSearchMatch: Boolean = false,
    isHighlightedPulse: Boolean = false,
    transferState: com.example.util.MediaTransferState? = null,
    onRetryUpload: () -> Unit = {},
    onCancelUpload: () -> Unit = {},
    onDownloadMedia: (url: String, type: String, fileName: String?) -> Unit = { _, _, _ -> },
    onImageClick: (String) -> Unit,
    onVideoClick: (String) -> Unit = {},
    onLongClick: () -> Unit = {},
    onSwipeReply: () -> Unit = {},
    onQuoteClick: (quotedSender: String, quotedExcerpt: String) -> Unit = { _, _ -> },
    onCallClick: (Boolean) -> Unit = {},
    onOrderClick: (OrderEntity) -> Unit = {},
    onOrderNow: (ProductEntity) -> Unit = {},
    orders: List<OrderEntity> = emptyList(),
    products: List<ProductEntity> = emptyList(),
    gifts: List<GiftEntity> = emptyList(),
    onOpenGift: (GiftEntity) -> Unit = {},
    mediaAutoDownload: String = LocalMediaAutoDownloadPolicy.current,
    preferredCurrency: String = "BIF",
    onCallContact: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onDocumentClick: (MessageEntity) -> Unit = {}
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val strings = LocalAppStrings.current
    val formatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val timeStr = remember(message.timestamp) { formatter.format(Date(message.timestamp)) }

    val isOutgoing = message.senderId == currentUserId ||
        message.senderId == "usr_self_101" ||
        (message.senderId.isEmpty() && message.isOutgoing)
    val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.4f
    val baseBubbleColor = if (isOutgoing) {
        if (isDarkSurface) Color(0xFF005C4B) else Color(0xFFE7FFDB)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val bubbleColor by animateColorAsState(
        targetValue = when {
            isHighlightedPulse -> GoldLight.copy(alpha = 0.45f)
            isActiveSearchMatch -> EmeraldContainer.copy(alpha = 0.9f)
            else -> baseBubbleColor
        },
        animationSpec = tween(260),
        label = "bubble_highlight_color"
    )
    val bubbleTextColor = if (isOutgoing && isDarkSurface) Color(0xFFE9EDEF) else MaterialTheme.colorScheme.onSurface
    val timestampColor = if (isOutgoing && isDarkSurface) Color(0xFFAEBAC1) else MaterialTheme.colorScheme.onSurfaceVariant

    var manualDownloadApproved by remember(message.messageId) { mutableStateOf(false) }
    val allowMediaLoad = manualDownloadApproved || isOutgoing ||
        NetworkAndCacheHelper.shouldAutoDownloadMedia(context, message.mediaUrl, mediaAutoDownload)

    val density = LocalDensity.current
    val initialOffsetY = remember { with(density) { 18.dp.toPx() } }
    val animAlpha = remember { Animatable(0f) }
    val animOffsetY = remember { Animatable(initialOffsetY) }

    LaunchedEffect(message.messageId) {
        launch {
            animAlpha.animateTo(1f, tween(durationMillis = 240, easing = LinearOutSlowInEasing))
        }
        launch {
            animOffsetY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium))
        }
    }

    var swipeOffsetX by remember { mutableFloatStateOf(0f) }
    var triggeredSwipeHaptic by remember { mutableStateOf(false) }
    val maxSwipePx = remember(density) { with(density) { 72.dp.toPx() } }
    val triggerSwipePx = remember(density) { with(density) { 48.dp.toPx() } }

    val parsedText = remember(message.text) { parseChatMessage(message.text) }

    val bubbleShape = remember(isOutgoing, isFirstInGroup, isLastInGroup) {
        RoundedCornerShape(
            topStart = if (!isOutgoing && !isFirstInGroup) 5.dp else 16.dp,
            topEnd = if (isOutgoing && !isFirstInGroup) 5.dp else 16.dp,
            bottomStart = if (!isOutgoing && isLastInGroup) 3.dp else if (!isOutgoing) 5.dp else 16.dp,
            bottomEnd = if (isOutgoing && isLastInGroup) 3.dp else if (isOutgoing) 5.dp else 16.dp
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                top = if (isFirstInGroup) 6.dp else 1.dp,
                bottom = if (isLastInGroup) 2.dp else 0.dp
            )
            .pointerInput(message.messageId) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { _, dragAmount ->
                        val next = (swipeOffsetX + dragAmount).coerceIn(0f, maxSwipePx)
                        swipeOffsetX = next
                        if (next >= triggerSwipePx && !triggeredSwipeHaptic) {
                            triggeredSwipeHaptic = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    },
                    onDragEnd = {
                        if (swipeOffsetX >= triggerSwipePx) {
                            onSwipeReply()
                        }
                        swipeOffsetX = 0f
                        triggeredSwipeHaptic = false
                    },
                    onDragCancel = {
                        swipeOffsetX = 0f
                        triggeredSwipeHaptic = false
                    }
                )
            }
    ) {
        // Swipe-to-Reply Indicator behind bubble
        if (swipeOffsetX > 8f) {
            Surface(
                shape = CircleShape,
                color = EmeraldPrimary.copy(alpha = (swipeOffsetX / triggerSwipePx).coerceIn(0.2f, 0.95f)),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 6.dp)
                    .size(34.dp)
                    .alpha((swipeOffsetX / triggerSwipePx).coerceIn(0f, 1f))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Reply,
                        contentDescription = "Reply",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(swipeOffsetX.roundToInt(), 0) }
                .graphicsLayer {
                    alpha = animAlpha.value
                    translationY = animOffsetY.value
                },
            horizontalArrangement = if (isOutgoing) Arrangement.End else Arrangement.Start
        ) {
            Column(
                horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start
            ) {
                Surface(
                    shape = bubbleShape,
                    color = bubbleColor,
                    border = if (isActiveSearchMatch) BorderStroke(1.5.dp, EmeraldPrimary) else null,
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .widthIn(max = 308.dp)
                        .pointerInput(message.messageId) {
                            detectTapGestures(
                                onLongPress = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onLongClick()
                                }
                            )
                        }
                        .testTag("message_bubble_${message.messageId}")
                ) {
                    Column(
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .animateContentSize()
                    ) {
                        // Group Sender Name Header on First Incoming Bubble
                        if (isGroup && !isOutgoing && isFirstInGroup && senderDisplayName.isNotBlank()) {
                            Text(
                                text = senderDisplayName,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = senderAccentColor(message.senderId),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(bottom = 3.dp)
                            )
                        }

                        // Quoted Reply Block (Tap to Jump)
                        if (parsedText.quotedSender != null && parsedText.quotedExcerpt != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isOutgoing) EmeraldDark.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 5.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        onQuoteClick(parsedText.quotedSender, parsedText.quotedExcerpt)
                                    }
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .height(30.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(EmeraldPrimary)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = parsedText.quotedSender,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = EmeraldPrimary,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = parsedText.quotedExcerpt,
                                            fontSize = 11.5.sp,
                                            color = timestampColor,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        // 1. Audio / Voice Note Message Type
                        if (message.mediaType == "AUDIO" || message.text.contains("Voice Note")) {
                            VoiceNoteWaveformPlayer(
                                message = message,
                                isOutgoing = isOutgoing
                            )
                        }

                        // 2. Video Message Type
                        else if (message.mediaType == "VIDEO" || (message.mediaUrl.isNotBlank() && (message.mediaUrl.endsWith(".mp4", ignoreCase = true) || message.mediaUrl.endsWith(".mkv", ignoreCase = true) || message.mediaUrl.endsWith(".mov", ignoreCase = true)))) {
                            ChatVideoMessageCard(
                                message = message,
                                isOutgoing = isOutgoing,
                                allowMediaLoad = allowMediaLoad,
                                mediaAutoDownload = mediaAutoDownload,
                                bubbleTextColor = bubbleTextColor,
                                transferState = transferState,
                                onManualDownloadApproved = { manualDownloadApproved = true },
                                onRetryUpload = onRetryUpload,
                                onCancelUpload = onCancelUpload,
                                onDownloadMedia = onDownloadMedia,
                                onVideoClick = onVideoClick
                            )
                        }

                        // 3. Image Message Type
                        else if (message.mediaType == "IMAGE" || (message.mediaUrl.isNotBlank() && message.mediaType != "PRODUCT" && message.mediaType != "FILE" && message.mediaType != "LOCATION" && message.mediaType != "CONTACT" && message.mediaType != "GIFT")) {
                            ChatImageMessageCard(
                                message = message,
                                isOutgoing = isOutgoing,
                                allowMediaLoad = allowMediaLoad,
                                mediaAutoDownload = mediaAutoDownload,
                                bubbleTextColor = bubbleTextColor,
                                transferState = transferState,
                                onManualDownloadApproved = { manualDownloadApproved = true },
                                onRetryUpload = onRetryUpload,
                                onCancelUpload = onCancelUpload,
                                onDownloadMedia = onDownloadMedia,
                                onImageClick = onImageClick
                            )
                        }

                        // 4. File / Document Message Type
                        else if (message.mediaType == "FILE") {
                            ChatDocumentMessageCard(
                                message = message,
                                isOutgoing = isOutgoing,
                                transferState = transferState,
                                onRetryUpload = onRetryUpload,
                                onCancelUpload = onCancelUpload,
                                onDownloadMedia = onDownloadMedia,
                                onDocumentClick = onDocumentClick
                            )
                        }

                        // 5. Location Card
                        else if (message.mediaType == "LOCATION" || message.text.startsWith("📍")) {
                            val locationQuery = remember(message.text) {
                                message.text.removePrefix("📍 Shared Location:").removePrefix("📍").trim()
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, Color(0xFF009688).copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        val geoUri = Uri.parse("geo:0,0?q=${Uri.encode(locationQuery)}")
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, geoUri))
                                        } catch (_: Exception) {
                                            clipboardManager.setText(AnnotatedString(locationQuery))
                                            Toast.makeText(context, "Location copied: $locationQuery", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                    .testTag("location_message_card_${message.messageId}")
                            ) {
                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Surface(shape = CircleShape, color = Color(0xFF009688).copy(alpha = 0.15f), modifier = Modifier.size(40.dp)) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.LocationOn, contentDescription = "Shared location", tint = Color(0xFF009688), modifier = Modifier.size(22.dp))
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Shared Location", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF009688))
                                        Text(locationQuery.ifBlank { message.text }, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        Text("Tap to open in Maps", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Icon(Icons.Default.Directions, contentDescription = "Directions", tint = Color(0xFF009688), modifier = Modifier.size(20.dp))
                                }
                            }
                        }

                        // 6. Contact Card
                        else if (message.mediaType == "CONTACT" || message.text.startsWith("👤")) {
                            val (contactName, contactPhone) = remember(message.text) {
                                val clean = message.text.removePrefix("👤 Contact:").removePrefix("👤").trim()
                                val openParen = clean.lastIndexOf('(')
                                val closeParen = clean.lastIndexOf(')')
                                if (openParen in 1 until closeParen) {
                                    clean.substring(0, openParen).trim() to clean.substring(openParen + 1, closeParen).trim()
                                } else {
                                    clean to ""
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, Color(0xFF0288D1).copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .testTag("contact_message_card_${message.messageId}")
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Surface(shape = CircleShape, color = Color(0xFF0288D1).copy(alpha = 0.15f), modifier = Modifier.size(38.dp)) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(contactName.take(1).uppercase().ifBlank { "C" }, fontWeight = FontWeight.Bold, color = Color(0xFF0288D1))
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Contact Card", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0288D1))
                                            Text(contactName.ifBlank { message.text }, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                            if (contactPhone.isNotBlank()) {
                                                Text(contactPhone, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                        if (contactPhone.isNotBlank()) {
                                            TextButton(
                                                onClick = { onCallContact(contactName, contactPhone, false) },
                                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                            ) {
                                                Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(16.dp), tint = EmeraldPrimary)
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Call", fontSize = 12.sp, color = EmeraldPrimary, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                        TextButton(
                                            onClick = {
                                                val clipText = if (contactPhone.isNotBlank()) "$contactName ($contactPhone)" else contactName
                                                clipboardManager.setText(AnnotatedString(clipText))
                                                Toast.makeText(context, "Contact copied", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                        ) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF0288D1))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Copy", fontSize = 12.sp, color = Color(0xFF0288D1), fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }

                        // 7. Product Card from Isoko
                        else if (message.mediaType == "PRODUCT" || message.text.startsWith("🛍️")) {
                            val isProductSending = isOutgoing && (message.status == "SENDING" || message.status == "PENDING")
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isDarkSurface) Color(0xFF2B2310) else Color(0xFFFFFBEB),
                                border = BorderStroke(1.dp, GoldAccent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Storefront, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("ISOKO MARKETPLACE ITEM", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = GoldAccent)
                                        if (isProductSending) {
                                            Spacer(modifier = Modifier.weight(1f))
                                            CircularProgressIndicator(modifier = Modifier.size(14.dp), color = GoldAccent, strokeWidth = 1.5.dp)
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    if (message.mediaUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = message.mediaUrl,
                                            contentDescription = "Product Image",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxWidth().height(130.dp).clip(RoundedCornerShape(8.dp))
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                    }
                                    Text(message.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                                    val sharedProduct = products.find { message.text.contains(it.title) }
                                    if (sharedProduct != null) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = CurrencyFormatter.formatPrice(sharedProduct.price, preferredCurrency, sharedProduct.currency),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = EmeraldPrimary
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Button(
                                            onClick = { onOrderNow(sharedProduct) },
                                            colors = ButtonDefaults.buttonColors(containerColor = GoldAccent),
                                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Default.ShoppingCart, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Order Now in Chat", fontSize = 12.sp)
                                        }
                                    }
                                    if (message.text.contains("TRANSACTION COMPLETED") || message.text.contains("DEAL CLOSED")) {
                                        val foundOrder = orders.find { message.text.contains(it.productTitle) || message.text.contains(it.orderId) }
                                        if (foundOrder != null) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Button(
                                                onClick = { onOrderClick(foundOrder) },
                                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(vertical = 4.dp)
                                            ) {
                                                Icon(Icons.Default.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text("Track Order Handling", fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 8. Interactive Yaga Gift Card
                        else if (message.mediaType == "GIFT") {
                            val matchedGift = gifts.firstOrNull { it.giftId == message.mediaUrl }
                            GiftChatBubbleCard(
                                message = message,
                                gift = matchedGift,
                                currentUserId = currentUserId,
                                onOpenGift = onOpenGift
                            )
                        }

                        // 9. Call History Bubble
                        else if (message.mediaType == "CALL" || message.text.contains("Voice Call") || message.text.contains("Video Call") || message.text.contains("Missed Call")) {
                            val isVideo = message.text.contains("Video Call")
                            val isMissed = message.text.contains("Missed")
                            val isUnanswered = isMissed || message.text.contains("No answer", ignoreCase = true) || message.text.contains("(0s)")
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .testTag("call_history_card_${message.messageId}")
                            ) {
                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    isMissed -> MaterialTheme.colorScheme.errorContainer
                                                    isUnanswered -> MaterialTheme.colorScheme.surfaceContainerHighest
                                                    else -> EmeraldContainer
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Phone,
                                            contentDescription = null,
                                            tint = when {
                                                isMissed -> MaterialTheme.colorScheme.error
                                                isUnanswered -> MaterialTheme.colorScheme.onSurfaceVariant
                                                else -> EmeraldPrimary
                                            },
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = message.text,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = if (isMissed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = when {
                                                isMissed -> "Tap to call back"
                                                isUnanswered -> "No answer"
                                                else -> "Call completed"
                                            },
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { onCallClick(isVideo) }, modifier = Modifier.size(48.dp)) {
                                        Icon(
                                            imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Phone,
                                            contentDescription = "Call Back",
                                            tint = EmeraldPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // 10. Rich Text Content (Links, Phones, Mentions, Search Highlight)
                        if (isPureTextMessage(message)) {
                            val linkColor = if (isOutgoing && isDarkSurface) Color(0xFF93C5FD) else Color(0xFF0369A1)
                            val mentionColor = if (isOutgoing && isDarkSurface) GoldLight else EmeraldDark
                            val richText = remember(parsedText.bodyText, searchQuery, linkColor, mentionColor) {
                                buildRichMessageAnnotatedString(
                                    text = parsedText.bodyText,
                                    searchQuery = searchQuery,
                                    linkColor = linkColor,
                                    mentionColor = mentionColor
                                )
                            }
                            Text(
                                text = richText,
                                fontSize = 15.sp,
                                color = bubbleTextColor,
                                lineHeight = 20.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        // Metadata Footer (Pinned, Starred, Edited, Time, Status Ticks)
                        Row(
                            modifier = Modifier.wrapContentWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isPinned) {
                                Icon(Icons.Default.PushPin, contentDescription = "Pinned", tint = EmeraldPrimary, modifier = Modifier.size(11.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                            }
                            if (isStarred) {
                                Icon(Icons.Default.Star, contentDescription = "Starred", tint = GoldAccent, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                            }
                            if (parsedText.isEdited) {
                                Text("edited", fontSize = 9.5.sp, color = timestampColor, modifier = Modifier.padding(end = 4.dp))
                            }
                            Text(
                                text = timeStr,
                                fontSize = 10.sp,
                                color = timestampColor
                            )

                            if (isOutgoing) {
                                Spacer(modifier = Modifier.width(4.dp))
                                val (icon, tint) = when (message.status) {
                                    "SENDING", "PENDING" -> Icons.Default.Schedule to timestampColor
                                    "FAILED" -> Icons.Default.ErrorOutline to MaterialTheme.colorScheme.error
                                    "READ" -> Icons.Default.DoneAll to ReadBlue
                                    "DELIVERED" -> Icons.Default.DoneAll to timestampColor
                                    else -> Icons.Default.Check to timestampColor
                                }
                                Icon(
                                    imageVector = icon,
                                    contentDescription = message.status,
                                    tint = tint,
                                    modifier = Modifier
                                        .size(15.dp)
                                        .testTag("message_status_${message.status.lowercase()}")
                                )
                            }
                        }
                    }
                }

                if (message.reactions.isNotBlank()) {
                    val reactionList = message.reactions.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    if (reactionList.isNotEmpty()) {
                        val groupedReactions = reactionList.groupingBy { it }.eachCount()
                        Row(
                            modifier = Modifier
                                .padding(top = 2.dp, start = 4.dp, end = 4.dp)
                                .testTag("message_reactions_${message.messageId}"),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            groupedReactions.forEach { (emoji, count) ->
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shadowElevation = 1.dp,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { onLongClick() }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(text = emoji, fontSize = 12.sp)
                                        if (count > 1) {
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(text = count.toString(), fontSize = 10.sp, fontWeight = FontWeight.Bold)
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

@Composable
fun MessageActionDialog(
    targetMsg: MessageEntity,
    currentUserId: String,
    isStarred: Boolean,
    isPinned: Boolean,
    onReact: (emoji: String) -> Unit,
    onReply: () -> Unit,
    onCopy: () -> Unit,
    onForward: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleStar: () -> Unit,
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val isOutgoing = targetMsg.senderId == currentUserId ||
        targetMsg.senderId == "usr_self_101" ||
        (targetMsg.senderId.isEmpty() && targetMsg.isOutgoing)

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("reaction_picker_dialog"),
        title = {
            Text(
                text = "Message Actions",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (targetMsg.text.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = parseChatMessage(targetMsg.text).bodyText,
                            fontSize = 12.5.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // Floating-style Reaction Pill Strip
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("❤️", "👍", "😂", "😮", "😢", "🙏", "🔥", "👏").forEach { emoji ->
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable { onReact(emoji) }
                                    .testTag("reaction_emoji_$emoji")
                            ) {
                                Text(text = emoji, fontSize = 19.sp)
                            }
                        }
                    }
                }

                // Action Rows
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    MessageActionRow(
                        icon = Icons.AutoMirrored.Filled.Reply,
                        label = "Reply",
                        onClick = onReply,
                        testTag = "action_reply_message"
                    )
                    if (targetMsg.text.isNotBlank()) {
                        MessageActionRow(
                            icon = Icons.Default.ContentCopy,
                            label = "Copy Text",
                            onClick = onCopy,
                            testTag = "action_copy_message"
                        )
                    }
                    MessageActionRow(
                        icon = Icons.AutoMirrored.Filled.Forward,
                        label = "Forward",
                        onClick = onForward,
                        testTag = "action_forward_message"
                    )
                    MessageActionRow(
                        icon = if (isPinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                        label = if (isPinned) "Unpin Message" else "Pin to Chat",
                        onClick = onTogglePin,
                        testTag = "action_pin_message"
                    )
                    MessageActionRow(
                        icon = if (isStarred) Icons.Default.Star else Icons.Outlined.StarBorder,
                        label = if (isStarred) "Unstar Message" else "Star Message",
                        iconTint = if (isStarred) GoldAccent else EmeraldPrimary,
                        onClick = onToggleStar,
                        testTag = "action_star_message"
                    )
                    if (isOutgoing && onEdit != null) {
                        MessageActionRow(
                            icon = Icons.Default.Edit,
                            label = "Edit Message",
                            onClick = onEdit,
                            testTag = "action_edit_message"
                        )
                    }
                    if (isOutgoing && onDelete != null) {
                        MessageActionRow(
                            icon = Icons.Default.DeleteOutline,
                            label = "Delete Message",
                            iconTint = MaterialTheme.colorScheme.error,
                            textColor = MaterialTheme.colorScheme.error,
                            onClick = onDelete,
                            testTag = "action_delete_message"
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun MessageActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    iconTint: Color = EmeraldPrimary,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = iconTint, modifier = Modifier.size(19.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = textColor)
    }
}
