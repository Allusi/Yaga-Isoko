package com.example.ui.screens.gifts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
import com.example.data.local.entity.GiftEntity
import com.example.data.local.entity.MessageEntity

@Composable
fun GiftChatBubbleCard(
    message: MessageEntity,
    gift: GiftEntity?,
    currentUserId: String,
    onOpenGift: (GiftEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val wrapStyle = GiftThemes.styleFor(gift?.wrapTheme ?: "ROYAL_GOLD")
    val isSender = gift?.senderId == currentUserId || message.isOutgoing
    val isRecipient = gift != null && !isSender
    val isMysteryLocked = gift != null &&
        isRecipient &&
        gift.isSurpriseHidden &&
        gift.status == "PENDING_RECIPIENT"

    val senderDisplay = when {
        gift == null -> "A Friend"
        gift.isSecretAdmirer && !isSender && gift.status != "DELIVERED" -> "Secret Admirer"
        else -> gift.senderName
    }

    val (statusLabel, statusBg, statusText) = GiftThemes.statusDisplay(gift?.status ?: "PENDING_RECIPIENT")

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        border = BorderStroke(1.5.dp, wrapStyle.accentColor.copy(alpha = 0.65f)),
        shadowElevation = 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = gift != null) {
                if (gift != null) onOpenGift(gift)
            }
            .testTag("gift_chat_bubble_${gift?.giftId ?: message.messageId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(wrapStyle.brush())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header: Occasion + Status Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.2f),
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.CardGiftcard,
                                contentDescription = "Gift",
                                tint = wrapStyle.accentColor,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "${gift?.occasionTag ?: "Surprise"} Gift",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = if (isSender) "Sent to ${gift?.recipientName ?: "Friend"}" else "From $senderDisplay",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 11.sp
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (gift != null && gift.isLockedBySchedule()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFFFD700).copy(alpha = 0.9f)
                        ) {
                            Text(
                                text = "⏳ Locked",
                                color = Color.Black,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = statusBg
                    ) {
                        Text(
                            text = statusLabel,
                            color = statusText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (gift != null && gift.isLockedBySchedule()) {
                val remaining = (gift.unlockTimestamp ?: 0L) - System.currentTimeMillis()
                val remSeconds = (remaining / 1000) % 60
                val remMinutes = (remaining / (1000 * 60)) % 60
                val remHours = (remaining / (1000 * 60 * 60)) % 24
                val remDays = remaining / (1000 * 60 * 60 * 24)
                val timeStr = if (remDays > 0) "${remDays}d ${remHours}h ${remMinutes}m" else "${remHours}h ${remMinutes}m ${remSeconds}s"

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.Black.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.HourglassTop, contentDescription = null, tint = Color(0xFFFFD700), modifier = Modifier.size(15.dp))
                        Text(
                            text = "Opens in: $timeStr • Scheduled Surprise!",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (gift != null && gift.includeHandwrittenCard) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White.copy(alpha = 0.18f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.MarkunreadMailbox, contentDescription = null, tint = wrapStyle.accentColor, modifier = Modifier.size(13.dp))
                        Text(
                            text = "Handwritten Card & Ribbon Included",
                            color = Color.White,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Item Preview or Mystery Box Cover
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.Black.copy(alpha = 0.24f),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (gift == null) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Redeem, contentDescription = null, tint = wrapStyle.accentColor, modifier = Modifier.size(28.dp))
                        Text(
                            text = message.text,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else if (isMysteryLocked) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Redeem,
                                    contentDescription = "Mystery Gift",
                                    tint = wrapStyle.accentColor,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Surprise Wrapped Item",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "Tap Unwrap to reveal your gift & confirm private delivery.",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 11.sp,
                                lineHeight = 14.sp
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (gift.productImageUrl.isNotBlank()) {
                            AsyncImage(
                                model = gift.productImageUrl,
                                contentDescription = gift.productTitle,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White.copy(alpha = 0.16f),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.ShoppingBag, contentDescription = null, tint = Color.White)
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = gift.productTitle,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Qty: ${gift.quantity} • Prepaid by $senderDisplay",
                                color = Color.White.copy(alpha = 0.82f),
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            if (gift != null && gift.personalNote.isNotBlank()) {
                Text(
                    text = "“${gift.personalNote}”",
                    color = Color.White.copy(alpha = 0.94f),
                    fontSize = 12.sp,
                    fontStyle = FontStyle.Italic,
                    lineHeight = 16.sp
                )
            }

            if (gift != null && gift.thankYouNote.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White.copy(alpha = 0.16f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Thank-You Note: “${gift.thankYouNote}”",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }

            if (gift != null) {
                Button(
                    onClick = { onOpenGift(gift) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF111827)
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 42.dp)
                        .testTag("gift_bubble_action_${gift.giftId}")
                ) {
                    Icon(
                        imageVector = if (isRecipient && gift.status == "PENDING_RECIPIENT") {
                            Icons.Default.Redeem
                        } else if (isRecipient && gift.thankYouNote.isBlank() && gift.status != "DECLINED") {
                            Icons.Default.Favorite
                        } else {
                            Icons.Default.Visibility
                        },
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            isRecipient && gift.status == "PENDING_RECIPIENT" -> "Unwrap & Confirm Delivery"
                            isRecipient && gift.thankYouNote.isBlank() && gift.status != "DECLINED" -> "Track Gift & Say Thanks"
                            else -> "View Gift Status"
                        },
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}
