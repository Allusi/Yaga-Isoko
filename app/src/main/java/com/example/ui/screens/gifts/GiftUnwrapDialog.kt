package com.example.ui.screens.gifts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.local.entity.GiftEntity
import com.example.ui.theme.EmeraldContainer
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun GiftUnwrapDialog(
    gift: GiftEntity,
    currentUserId: String,
    defaultRegion: String = "Bujumbura",
    defaultPhone: String = "",
    onAcceptGift: suspend (giftId: String, deliveryMethod: String, deliveryAddress: String, recipientPhone: String, variantPreference: String) -> Result<GiftEntity>,
    onDeclineGift: suspend (giftId: String, reason: String) -> Result<GiftEntity>,
    onSendThankYou: suspend (giftId: String, note: String) -> Result<GiftEntity>,
    onOpenProduct: ((productId: String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val wrapStyle = GiftThemes.styleFor(gift.wrapTheme)
    val isSender = gift.senderId == currentUserId
    val isRecipient = !isSender
    var isUnwrapped by remember(gift.giftId, gift.status) {
        mutableStateOf(!gift.isSurpriseHidden || gift.status != "PENDING_RECIPIENT" || isSender)
    }

    val provinces = remember {
        listOf(
            "Bujumbura Mairie",
            "Gitega City",
            "Ngozi",
            "Kayanza",
            "Rumonge",
            "Muyinga",
            "Makamba"
        )
    }
    var selectedProvince by remember(defaultRegion) {
        mutableStateOf(
            provinces.firstOrNull { it.startsWith(defaultRegion, ignoreCase = true) } ?: provinces.first()
        )
    }
    var deliveryMethod by remember(gift.deliveryMethod) {
        mutableStateOf(gift.deliveryMethod.ifBlank { "STANDARD" })
    }
    var streetDetails by remember { mutableStateOf("") }
    var recipientPhoneInput by remember(gift.recipientPhone, defaultPhone) {
        mutableStateOf(gift.recipientPhone.ifBlank { defaultPhone })
    }
    var variantPreferenceInput by remember(gift.variantPreference) {
        mutableStateOf(gift.variantPreference)
    }
    var thankYouDraft by remember { mutableStateOf("") }
    var isProcessing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }
    var showDeclineConfirm by remember { mutableStateOf(false) }
    var showConfetti by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    var currentTime by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(gift.unlockTimestamp) {
        if (gift.unlockTimestamp != null && gift.unlockTimestamp > System.currentTimeMillis()) {
            while (true) {
                delay(1000L)
                currentTime = System.currentTimeMillis()
            }
        }
    }
    val isScheduledLocked = gift.isLockedBySchedule(currentTime) && isRecipient

    val boxScale by animateFloatAsState(
        targetValue = if (isUnwrapped) 1.0f else 0.96f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "unwrap_scale"
    )

    val (statusLabel, statusBg, statusText) = GiftThemes.statusDisplay(gift.status)
    val senderDisplay = if (gift.isSecretAdmirer && isRecipient && gift.status != "DELIVERED") {
        "Secret Admirer"
    } else {
        gift.senderName
    }

    Dialog(
        onDismissRequest = { if (!isProcessing) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 680.dp)
                .scale(boxScale)
                .testTag("gift_unwrap_dialog")
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                // Festive Wrapped Banner Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(wrapStyle.brush())
                        .padding(horizontal = 18.dp, vertical = 16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CardGiftcard,
                                    contentDescription = null,
                                    tint = wrapStyle.accentColor,
                                    modifier = Modifier.size(24.dp)
                                )
                                Column {
                                    Text(
                                        text = "${gift.occasionTag} Gift",
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 18.sp
                                    )
                                    Text(
                                        text = if (isSender) "To ${gift.recipientName}" else "From $senderDisplay",
                                        color = Color.White.copy(alpha = 0.88f),
                                        fontSize = 12.sp
                                    )
                                }
                            }
                            IconButton(
                                onClick = { if (!isProcessing) onDismiss() },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = statusBg
                        ) {
                            Text(
                                text = statusLabel,
                                color = statusText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (!isUnwrapped) {
                        // Mystery Surprise Cover
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, wrapStyle.accentColor.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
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
                                            .background(wrapStyle.brush()),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Redeem,
                                            contentDescription = "Surprise Gift Box",
                                            tint = wrapStyle.accentColor,
                                            modifier = Modifier.size(38.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "A Surprise Gift Awaits!",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 18.sp,
                                    textAlign = TextAlign.Center
                                )
                                if (gift.personalNote.isNotBlank()) {
                                    Text(
                                        text = "“${gift.personalNote}”",
                                        fontStyle = FontStyle.Italic,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                if (isScheduledLocked) {
                                    val remaining = ((gift.unlockTimestamp ?: 0L) - currentTime).coerceAtLeast(0L)
                                    val remSeconds = (remaining / 1000) % 60
                                    val remMinutes = (remaining / (1000 * 60)) % 60
                                    val remHours = (remaining / (1000 * 60 * 60)) % 24
                                    val remDays = remaining / (1000 * 60 * 60 * 24)

                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color.Black.copy(alpha = 0.28f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(Icons.Default.HourglassTop, contentDescription = null, tint = Color(0xFFFFD700), modifier = Modifier.size(16.dp))
                                                Text("Scheduled Surprise Countdown", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = Color(0xFFFFD700))
                                            }
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                listOf(
                                                    "${remDays}d" to "Days",
                                                    "${remHours}h" to "Hours",
                                                    "${remMinutes}m" to "Mins",
                                                    "${remSeconds}s" to "Secs"
                                                ).forEach { (valStr, unit) ->
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = Color.White.copy(alpha = 0.18f),
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Column(
                                                            modifier = Modifier.padding(vertical = 6.dp),
                                                            horizontalAlignment = Alignment.CenterHorizontally
                                                        ) {
                                                            Text(valStr, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = Color.White)
                                                            Text(unit, fontSize = 9.5.sp, color = Color.White.copy(alpha = 0.75f))
                                                        }
                                                    }
                                                }
                                            }
                                            Text(
                                                text = "Scheduled by ${gift.senderName} to unlock on ${java.text.SimpleDateFormat("dd MMM yyyy, HH:mm", java.util.Locale.US).format(java.util.Date(gift.unlockTimestamp ?: 0L))}. No peeking early!",
                                                fontSize = 11.sp,
                                                color = Color.White.copy(alpha = 0.85f),
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                } else if (isSender && gift.isLockedBySchedule()) {
                                    Text(
                                        text = "You scheduled this gift for ${gift.recipientName} to open on ${java.text.SimpleDateFormat("dd MMM yyyy, HH:mm", java.util.Locale.US).format(java.util.Date(gift.unlockTimestamp ?: 0L))}. You can preview it anytime.",
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                Button(
                                    onClick = {
                                        if (!isScheduledLocked) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            showConfetti = true
                                            isUnwrapped = true
                                        }
                                    },
                                    enabled = !isScheduledLocked,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isScheduledLocked) Color.Gray else EmeraldPrimary,
                                        disabledContainerColor = Color.Gray.copy(alpha = 0.5f)
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .testTag("unwrap_reveal_button")
                                ) {
                                    Icon(
                                        if (isScheduledLocked) Icons.Default.Lock else Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        if (isScheduledLocked) "Locked Until Scheduled Date 🔒" else "Tap to Unwrap Surprise 🎁",
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    } else {
                        // Revealed Gift Details
                        AnimatedVisibility(
                            visible = isUnwrapped,
                            enter = fadeIn() + scaleIn(initialScale = 0.94f)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = onOpenProduct != null) {
                                            onOpenProduct?.invoke(gift.productId)
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        if (gift.productImageUrl.isNotBlank()) {
                                            AsyncImage(
                                                model = gift.productImageUrl,
                                                contentDescription = gift.productTitle,
                                                modifier = Modifier
                                                    .size(72.dp)
                                                    .clip(RoundedCornerShape(12.dp)),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = EmeraldContainer,
                                                modifier = Modifier.size(72.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Default.ShoppingBag, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(32.dp))
                                                }
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = gift.productTitle,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 15.sp
                                            )
                                            Text(
                                                text = "Quantity: ${gift.quantity} • Seller: ${gift.sellerName}",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = EmeraldContainer
                                            ) {
                                                Text(
                                                    text = "Fully Prepaid • No Payment on Delivery",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = EmeraldDark,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                if (gift.personalNote.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = wrapStyle.badgeBg.copy(alpha = 0.55f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(Icons.Default.FormatQuote, contentDescription = null, tint = wrapStyle.badgeText)
                                            Column {
                                                Text(
                                                    text = "Personal Message",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = wrapStyle.badgeText
                                                )
                                                Text(
                                                    text = gift.personalNote,
                                                    fontSize = 13.sp,
                                                    fontStyle = FontStyle.Italic
                                                )
                                            }
                                        }
                                    }
                                }

                                if (gift.includeHandwrittenCard && gift.customCardMessage.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFFFFFBEB),
                                        border = BorderStroke(1.dp, Color(0xFFD97706).copy(alpha = 0.5f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.MarkunreadMailbox, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(20.dp))
                                            Column {
                                                Text("Physical Handwritten Card Attached:", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = Color(0xFF92400E))
                                                Text("“${gift.customCardMessage}”", fontStyle = FontStyle.Italic, fontSize = 12.sp, color = Color(0xFF451A03))
                                            }
                                        }
                                    }
                                }

                                if (gift.variantPreference.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(Icons.Default.Tune, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                                            Text(
                                                text = "Recipient Choice: ${gift.variantPreference}",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }

                                // Fulfillment Timeline
                                GiftProgressTimeline(status = gift.status)

                                // Zero-Address Privacy Confirmation for Recipient
                                if (isRecipient && gift.status == "PENDING_RECIPIENT") {
                                    HorizontalDivider()
                                    Text(
                                        text = "Confirm Private Delivery",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.sp
                                    )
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
                                            Icon(Icons.Default.Lock, contentDescription = null, tint = EmeraldDark, modifier = Modifier.size(16.dp))
                                            Text(
                                                text = "Your address is shared only with the seller/courier, never with the sender.",
                                                fontSize = 11.sp,
                                                color = EmeraldDark,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf(
                                            "STANDARD" to "Courier",
                                            "EXPRESS" to "Express",
                                            "PICKUP" to "Self-Pickup"
                                        ).forEach { (id, label) ->
                                            FilterChip(
                                                selected = deliveryMethod == id,
                                                onClick = { deliveryMethod = id },
                                                label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("gift_delivery_mode_$id")
                                            )
                                        }
                                    }

                                    if (deliveryMethod != "PICKUP") {
                                        Text("Province / City", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            provinces.take(4).forEach { prov ->
                                                FilterChip(
                                                    selected = selectedProvince == prov,
                                                    onClick = { selectedProvince = prov },
                                                    label = { Text(prov.substringBefore(" "), fontSize = 11.sp) }
                                                )
                                            }
                                        }
                                        OutlinedTextField(
                                            value = streetDetails,
                                            onValueChange = { streetDetails = it; errorMessage = null },
                                            label = { Text("Neighborhood, Street or Landmark") },
                                            placeholder = { Text("e.g., Rohero II, Ave de l'Université...") },
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("gift_recipient_address_input")
                                        )
                                    }

                                    OutlinedTextField(
                                        value = recipientPhoneInput,
                                        onValueChange = { recipientPhoneInput = it },
                                        label = { Text("Courier Contact Phone") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("gift_recipient_phone_input")
                                    )

                                    OutlinedTextField(
                                        value = variantPreferenceInput,
                                        onValueChange = { variantPreferenceInput = it },
                                        label = { Text("Color / Size / Seller Instructions (Optional)") },
                                        placeholder = { Text("e.g. Size 42, Black variant, or delivery hint") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("gift_variant_preference_input")
                                    )
                                }

                                // Say Thank You Section (Recipient after acceptance)
                                if (isRecipient && gift.status != "PENDING_RECIPIENT" && gift.status != "DECLINED") {
                                    HorizontalDivider()
                                    if (gift.thankYouNote.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = EmeraldContainer.copy(alpha = 0.55f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp)) {
                                                Text(
                                                    text = "Your Thank-You Sent",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = EmeraldDark
                                                )
                                                Text(
                                                    text = "“${gift.thankYouNote}”",
                                                    fontSize = 13.sp,
                                                    fontStyle = FontStyle.Italic
                                                )
                                            }
                                        }
                                    } else {
                                        Text(
                                            text = "Send a Thank-You Note",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 14.sp
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            listOf(
                                                "Thank you so much!",
                                                "Made my day!",
                                                "Murakoze cane!"
                                            ).forEach { quick ->
                                                AssistChip(
                                                    onClick = { thankYouDraft = quick },
                                                    label = { Text(quick, fontSize = 11.sp) }
                                                )
                                            }
                                        }
                                        OutlinedTextField(
                                            value = thankYouDraft,
                                            onValueChange = { thankYouDraft = it; errorMessage = null },
                                            placeholder = { Text("Write a warm thank-you message...") },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("gift_thank_you_input")
                                        )
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    isProcessing = true
                                                    val res = onSendThankYou(gift.giftId, thankYouDraft)
                                                    isProcessing = false
                                                    res.onSuccess {
                                                        successMessage = "Thank-you sent to $senderDisplay!"
                                                    }.onFailure { err ->
                                                        errorMessage = err.message ?: "Could not send thank-you."
                                                    }
                                                }
                                            },
                                            enabled = !isProcessing && thankYouDraft.isNotBlank(),
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("send_gift_thank_you_button")
                                        ) {
                                            Icon(Icons.Default.Favorite, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Send Thank You", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                // Sender Privacy Notice
                                if (isSender) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(Icons.Default.Shield, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                                            Text(
                                                text = if (gift.status == "PENDING_RECIPIENT") {
                                                    "Waiting for ${gift.recipientName} to unwrap & enter their private delivery address."
                                                } else {
                                                    "${gift.recipientName} confirmed private delivery. Their exact street address stays private."
                                                },
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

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

                    if (successMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = EmeraldContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = successMessage!!,
                                color = EmeraldDark,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }

                // Bottom Sticky Buttons
                if (isUnwrapped && isRecipient && gift.status == "PENDING_RECIPIENT") {
                    HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showDeclineConfirm = true },
                            enabled = !isProcessing,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("decline_gift_button")
                        ) {
                            Text("Decline", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    isProcessing = true
                                    errorMessage = null
                                    val fullAddress = if (deliveryMethod == "PICKUP") {
                                        "Self-Pickup"
                                    } else {
                                        "$selectedProvince — ${streetDetails.trim()}"
                                    }
                                    val res = onAcceptGift(
                                        gift.giftId,
                                        deliveryMethod,
                                        fullAddress,
                                        recipientPhoneInput,
                                        variantPreferenceInput
                                    )
                                    isProcessing = false
                                    res.onSuccess {
                                        successMessage = "Delivery confirmed! Seller ${gift.sellerName} can now dispatch your gift."
                                    }.onFailure { err ->
                                        errorMessage = err.message ?: "Could not confirm delivery."
                                    }
                                }
                            },
                            enabled = !isProcessing,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.6f)
                                .heightIn(min = 48.dp)
                                .testTag("accept_gift_delivery_button")
                        ) {
                            if (isProcessing) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Accept & Confirm", fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }
            GiftConfettiOverlay(
                visible = showConfetti,
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(24.dp))
            )
        }
    }
}

    if (showDeclineConfirm) {
        AlertDialog(
            onDismissRequest = { showDeclineConfirm = false },
            title = { Text("Decline Gift?", fontWeight = FontWeight.Bold) },
            text = { Text("Declining before shipping will cancel the order and restore item stock with the seller.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeclineConfirm = false
                        scope.launch {
                            isProcessing = true
                            onDeclineGift(gift.giftId, "Declined before dispatch")
                            isProcessing = false
                            onDismiss()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Decline Gift")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeclineConfirm = false }) {
                    Text("Keep Gift")
                }
            }
        )
    }
}

@Composable
private fun GiftProgressTimeline(status: String) {
    val steps = listOf("Unwrapped", "Confirmed", "In Transit", "Delivered")
    val activeStep = when (status) {
        "PENDING_RECIPIENT" -> -1
        "ACCEPTED" -> 0
        "CONFIRMED" -> 1
        "SHIPPED" -> 2
        "DELIVERED" -> 3
        else -> -1
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        steps.forEachIndexed { index, label ->
            val done = activeStep >= index
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (done) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (done) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = label,
                    fontSize = 10.sp,
                    fontWeight = if (done) FontWeight.Bold else FontWeight.Normal,
                    color = if (done) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            if (index < steps.size - 1) {
                HorizontalDivider(
                    modifier = Modifier
                        .weight(0.6f)
                        .padding(bottom = 14.dp),
                    thickness = 2.dp,
                    color = if (activeStep > index) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant
                )
            }
        }
    }
}

@Composable
fun GiftConfettiOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    if (!visible) return
    val progress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 2600),
        label = "confetti_fall"
    )
    val particles = remember {
        val colors = listOf(
            Color(0xFFFFD700), // Gold
            Color(0xFF10B981), // Emerald
            Color(0xFFEF4444), // Crimson
            Color(0xFF3B82F6), // Azure
            Color(0xFFA855F7), // Purple
            Color(0xFFF59E0B)  // Amber
        )
        List(42) { index ->
            val angle = (index * (360f / 42) + (index * 13) % 20) * (Math.PI / 180f)
            val speed = 220f + (index % 10) * 40f
            val size = 6f + (index % 5) * 3f
            val color = colors[index % colors.size]
            Triple(angle, speed, Pair(size, color))
        }
    }

    val alpha = (1f - (progress - 0.65f) / 0.35f).coerceIn(0f, 1f)

    Canvas(modifier = modifier.fillMaxSize()) {
        val centerX = size.width / 2f
        val startY = size.height * 0.35f
        particles.forEach { (angle, speed, style) ->
            val (pSize, pColor) = style
            val distance = speed * progress
            val x = centerX + (Math.cos(angle) * distance).toFloat()
            val y = startY + (Math.sin(angle) * distance * 0.7f).toFloat() + (progress * progress * 300f)
            if (x in 0f..size.width && y in 0f..size.height) {
                drawRect(
                    color = pColor.copy(alpha = alpha),
                    topLeft = Offset(x, y),
                    size = Size(pSize, pSize * 1.5f)
                )
            }
        }
    }
}
