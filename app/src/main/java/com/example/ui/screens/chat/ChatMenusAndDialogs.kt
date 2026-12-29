package com.example.ui.screens.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.MessageEntity
import com.example.ui.components.UserAvatar
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldLight
import com.example.ui.theme.OnlineGreen
import com.example.util.TimeUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatDetailHeaderBar(
    conversation: ConversationEntity?,
    chatTitle: String,
    isGroup: Boolean,
    isMuted: Boolean,
    isBlocked: Boolean,
    isSellerContact: Boolean,
    isVerifiedFriend: Boolean,
    groupMembersPreview: String,
    onBack: () -> Unit,
    onHeaderClick: () -> Unit,
    onVoiceCall: () -> Unit,
    onVideoCall: () -> Unit,
    onOpenMenu: () -> Unit,
    overflowMenuContent: @Composable () -> Unit
) {
    val isOnline = !isGroup && conversation?.isOnline == true
    val isTyping = conversation?.isTyping == true
    val isPinned = conversation?.isPinned == true

    val statusText = remember(
        isOnline,
        conversation?.lastSeenTimestamp,
        isTyping,
        isGroup,
        conversation?.memberCount,
        isBlocked,
        isSellerContact,
        isVerifiedFriend,
        groupMembersPreview
    ) {
        when {
            isTyping -> "typing..."
            isBlocked && !isGroup -> "Blocked · Tap for info"
            isGroup -> {
                val base = "${conversation?.memberCount ?: 1} members"
                if (groupMembersPreview.isNotBlank()) "$base · $groupMembersPreview" else base
            }
            else -> {
                val lastSeen = TimeUtils.formatLastSeenStatus(isOnline, conversation?.lastSeenTimestamp ?: 0L)
                when {
                    isSellerContact && !lastSeen.contains("Seller", ignoreCase = true) -> "$lastSeen · Isoko Seller"
                    isVerifiedFriend -> "$lastSeen · Friend"
                    else -> lastSeen
                }
            }
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "header_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "typing_online_alpha"
    )

    val headerGradient = remember {
        Brush.horizontalGradient(
            colors = listOf(
                EmeraldDark,
                EmeraldPrimary,
                Color(0xFF047857)
            )
        )
    }

    Surface(
        color = Color.Transparent,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerGradient)
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 62.dp)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("chat_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }

                // Tappable Identity & Presence Block
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onHeaderClick)
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                        .testTag("chat_header_contact_info_trigger")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .border(
                                    width = if (isOnline) 1.8.dp else 1.dp,
                                    color = if (isOnline) Color(0xFF86EFAC) else Color.White.copy(alpha = 0.35f),
                                    shape = CircleShape
                                )
                                .padding(2.dp)
                        ) {
                            if (isGroup) {
                                if (!conversation?.groupAvatar.isNullOrBlank()) {
                                    AsyncImage(
                                        model = conversation?.groupAvatar,
                                        contentDescription = chatTitle,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                            .testTag("chat_header_avatar")
                                    )
                                } else {
                                    Surface(
                                        shape = CircleShape,
                                        color = EmeraldContainer,
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Groups,
                                                contentDescription = chatTitle,
                                                tint = EmeraldDark,
                                                modifier = Modifier.size(21.dp)
                                            )
                                        }
                                    }
                                }
                            } else {
                                UserAvatar(
                                    name = chatTitle,
                                    avatarUrl = conversation?.participantAvatar,
                                    size = 40.dp,
                                    testTag = "chat_header_avatar"
                                )
                            }
                        }

                        if (isOnline) {
                            Box(
                                modifier = Modifier
                                    .size(13.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldPrimary)
                                    .padding(2.dp)
                                    .clip(CircleShape)
                                    .background(OnlineGreen)
                                    .align(Alignment.BottomEnd)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = chatTitle,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isSellerContact && !isGroup) {
                                Icon(
                                    imageVector = Icons.Default.Storefront,
                                    contentDescription = "Isoko Seller",
                                    tint = GoldLight,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            if (isPinned) {
                                Icon(
                                    imageVector = Icons.Default.PushPin,
                                    contentDescription = "Pinned chat",
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                            if (isMuted) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsOff,
                                    contentDescription = "Notifications muted",
                                    tint = Color.White.copy(alpha = 0.82f),
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(1.dp))

                        AnimatedContent(
                            targetState = statusText,
                            transitionSpec = {
                                fadeIn(tween(180)) togetherWith fadeOut(tween(150))
                            },
                            label = "header_status_anim"
                        ) { animatedStatus ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isTyping) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .alpha(pulseAlpha)
                                            .clip(CircleShape)
                                            .background(GoldLight)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                } else if (isOnline && !isBlocked) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.5.dp)
                                            .alpha(pulseAlpha)
                                            .clip(CircleShape)
                                            .background(Color(0xFF86EFAC))
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                }
                                Text(
                                    text = animatedStatus,
                                    color = when {
                                        isTyping -> GoldLight
                                        isBlocked && !isGroup -> Color(0xFFFCA5A5)
                                        isOnline -> Color(0xFFA7F3D0)
                                        else -> Color.White.copy(alpha = 0.84f)
                                    },
                                    fontWeight = if (isOnline || isTyping) FontWeight.SemiBold else FontWeight.Normal,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                // Frosted Call Actions Pill + Overflow Anchor
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.White.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onVoiceCall,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_voice_call_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Phone,
                                contentDescription = "Voice Call",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(20.dp)
                                .background(Color.White.copy(alpha = 0.24f))
                        )
                        IconButton(
                            onClick = onVideoCall,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_video_call_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Videocam,
                                contentDescription = "Video Call",
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }

                Box {
                    IconButton(
                        onClick = onOpenMenu,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("chat_more_options_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Options",
                            tint = Color.White
                        )
                    }
                    overflowMenuContent()
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color.White.copy(alpha = 0.12f))
            )
        }
    }
}

@Composable
fun ChatMoreOptionsMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    isGroup: Boolean,
    conversation: ConversationEntity?,
    chatTitle: String,
    starredCount: Int,
    isPinnedChat: Boolean,
    isMuted: Boolean,
    isBlocked: Boolean,
    showQuickReplies: Boolean,
    selectedWallpaperColor: Color,
    selectedWallpaperPattern: String,
    canSendGift: Boolean,
    onViewInfo: () -> Unit,
    onSearchChat: () -> Unit,
    onOpenStarred: () -> Unit,
    onTogglePinChat: (() -> Unit)?,
    onShareProduct: () -> Unit,
    onSendGift: () -> Unit,
    onOpenWallpaper: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleQuickReplies: () -> Unit,
    onCopyTranscript: () -> Unit,
    onToggleBlock: () -> Unit,
    onClearChat: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 10.dp,
        modifier = Modifier
            .widthIn(min = 256.dp, max = 288.dp)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(18.dp)
            )
            .testTag("chat_more_options_menu")
    ) {
        // Contextual Chat Identity Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isGroup) {
                Surface(
                    shape = CircleShape,
                    color = EmeraldContainer,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Groups, contentDescription = null, tint = EmeraldDark, modifier = Modifier.size(18.dp))
                    }
                }
            } else {
                UserAvatar(
                    name = chatTitle,
                    avatarUrl = conversation?.participantAvatar,
                    size = 34.dp
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = chatTitle,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = if (isGroup) "${conversation?.memberCount ?: 1} members" else "End-to-end encrypted",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (isMuted) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.padding(start = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsOff,
                        contentDescription = "Muted",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(5.dp)
                            .size(13.dp)
                    )
                }
            }
        }

        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
            modifier = Modifier.padding(bottom = 4.dp)
        )

        // Section 1: Conversation
        ChatMenuSectionLabel("Conversation")
        ChatMenuActionRow(
            icon = if (isGroup) Icons.Default.Groups else Icons.Default.Person,
            iconTint = EmeraldPrimary,
            iconBg = EmeraldContainer.copy(alpha = 0.7f),
            title = if (isGroup) "Group Info" else "View Contact",
            subtitle = if (isGroup) "Members & media" else "Media, stats & trust",
            testTag = "chat_menu_info_item",
            onClick = {
                onDismiss()
                onViewInfo()
            }
        )
        ChatMenuActionRow(
            icon = Icons.Default.Search,
            iconTint = Color(0xFF0284C7),
            iconBg = Color(0xFF0284C7).copy(alpha = 0.12f),
            title = "Search Chat",
            subtitle = "Jump through matches",
            testTag = "search_chat_menu_item",
            onClick = {
                onDismiss()
                onSearchChat()
            }
        )
        ChatMenuActionRow(
            icon = if (starredCount > 0) Icons.Default.Star else Icons.Outlined.StarBorder,
            iconTint = Color(0xFFB45309),
            iconBg = GoldAccent.copy(alpha = 0.18f),
            title = "Starred Messages",
            subtitle = if (starredCount == 0) "None saved yet" else "$starredCount saved",
            testTag = "chat_menu_starred_item",
            trailingContent = {
                if (starredCount > 0) {
                    Surface(
                        shape = CircleShape,
                        color = GoldAccent.copy(alpha = 0.24f)
                    ) {
                        Text(
                            text = starredCount.toString(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF92400E),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            },
            onClick = {
                onDismiss()
                onOpenStarred()
            }
        )
        if (onTogglePinChat != null) {
            ChatMenuActionRow(
                icon = if (isPinnedChat) Icons.Default.PushPin else Icons.Outlined.PushPin,
                iconTint = EmeraldDark,
                iconBg = EmeraldContainer.copy(alpha = 0.55f),
                title = if (isPinnedChat) "Unpin Chat" else "Pin Chat to Top",
                testTag = "chat_menu_pin_chat_item",
                trailingContent = {
                    MenuStatusPill(active = isPinnedChat, activeText = "PINNED", inactiveText = "OFF")
                },
                onClick = {
                    onDismiss()
                    onTogglePinChat()
                }
            )
        }

        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            modifier = Modifier.padding(vertical = 4.dp)
        )

        // Section 2: Isoko Commerce & Gifts
        ChatMenuSectionLabel("Isoko & Gifts")
        ChatMenuActionRow(
            icon = Icons.Default.Storefront,
            iconTint = Color(0xFFB45309),
            iconBg = GoldAccent.copy(alpha = 0.2f),
            title = "Share Isoko Product",
            testTag = "chat_menu_share_product_item",
            onClick = {
                onDismiss()
                onShareProduct()
            }
        )
        if (canSendGift) {
            ChatMenuActionRow(
                icon = Icons.Default.CardGiftcard,
                iconTint = Color(0xFFDB2777),
                iconBg = Color(0xFFDB2777).copy(alpha = 0.12f),
                title = "Send Gift Box",
                subtitle = "Surprise wrap & private delivery",
                testTag = "chat_menu_send_gift_item",
                onClick = {
                    onDismiss()
                    onSendGift()
                }
            )
        }

        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            modifier = Modifier.padding(vertical = 4.dp)
        )

        // Section 3: Appearance & Preferences
        ChatMenuSectionLabel("Customize")
        ChatMenuActionRow(
            icon = Icons.Default.Wallpaper,
            iconTint = Color(0xFF7C3AED),
            iconBg = Color(0xFF7C3AED).copy(alpha = 0.12f),
            title = "Chat Wallpaper",
            subtitle = selectedWallpaperPattern,
            testTag = "chat_wallpaper_menu_item",
            trailingContent = {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(selectedWallpaperColor)
                        .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                )
            },
            onClick = {
                onDismiss()
                onOpenWallpaper()
            }
        )
        ChatMenuActionRow(
            icon = if (isMuted) Icons.Outlined.NotificationsOff else Icons.Default.NotificationsNone,
            iconTint = if (isMuted) Color(0xFFB45309) else EmeraldPrimary,
            iconBg = if (isMuted) GoldAccent.copy(alpha = 0.16f) else EmeraldContainer.copy(alpha = 0.6f),
            title = "Mute Notifications",
            testTag = "chat_menu_mute_item",
            trailingContent = {
                MenuStatusPill(active = isMuted, activeText = "MUTED", inactiveText = "ON")
            },
            onClick = {
                onDismiss()
                onToggleMute()
            }
        )
        ChatMenuActionRow(
            icon = Icons.Default.Bolt,
            iconTint = Color(0xFF0D9488),
            iconBg = Color(0xFF0D9488).copy(alpha = 0.12f),
            title = "Quick Replies Bar",
            testTag = "chat_menu_quick_replies_item",
            trailingContent = {
                MenuStatusPill(active = showQuickReplies, activeText = "ON", inactiveText = "OFF")
            },
            onClick = {
                onDismiss()
                onToggleQuickReplies()
            }
        )

        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            modifier = Modifier.padding(vertical = 4.dp)
        )

        // Section 4: Actions & Safety
        ChatMenuActionRow(
            icon = Icons.Default.ContentCopy,
            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
            iconBg = MaterialTheme.colorScheme.surfaceVariant,
            title = "Copy Transcript",
            testTag = "chat_menu_export_item",
            onClick = {
                onDismiss()
                onCopyTranscript()
            }
        )
        if (!isGroup && conversation != null) {
            ChatMenuActionRow(
                icon = Icons.Default.Block,
                iconTint = MaterialTheme.colorScheme.error,
                iconBg = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                title = if (isBlocked) "Unblock Contact" else "Block Contact",
                titleColor = MaterialTheme.colorScheme.error,
                testTag = "chat_menu_block_item",
                onClick = {
                    onDismiss()
                    onToggleBlock()
                }
            )
        }
        ChatMenuActionRow(
            icon = Icons.Default.DeleteSweep,
            iconTint = MaterialTheme.colorScheme.error,
            iconBg = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
            title = "Clear Chat",
            titleColor = MaterialTheme.colorScheme.error,
            testTag = "clear_chat_menu_item",
            onClick = {
                onDismiss()
                onClearChat()
            }
        )
    }
}

@Composable
private fun ChatMenuSectionLabel(label: String) {
    Text(
        text = label.uppercase(Locale.getDefault()),
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.7.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 3.dp)
    )
}

@Composable
private fun MenuStatusPill(
    active: Boolean,
    activeText: String,
    inactiveText: String
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (active) EmeraldContainer else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = if (active) activeText else inactiveText,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) EmeraldDark else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun ChatMenuActionRow(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    subtitle: String? = null,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    testTag: String,
    trailingContent: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(iconBg)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(17.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(6.dp))
            trailingContent()
        }
    }
}

@Composable
fun StarredMessagesDialog(
    starredMessages: List<MessageEntity>,
    currentUserId: String,
    chatTitle: String,
    onJumpToMessage: (String) -> Unit,
    onUnstarMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val formatter = remember { SimpleDateFormat("MMM dd • HH:mm", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("starred_messages_dialog"),
        icon = {
            Surface(
                shape = CircleShape,
                color = GoldAccent.copy(alpha = 0.2f),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFB45309))
                }
            }
        },
        title = {
            Text("Starred Messages", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        },
        text = {
            if (starredMessages.isEmpty()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.StarBorder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("No starred messages yet", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        text = "Long-press any message in this chat and tap Star to keep important offers or details here.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(starredMessages, key = { it.messageId }) { msg ->
                        val isMe = msg.isOutgoing || msg.senderId == currentUserId || msg.senderId == "usr_self_101"
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onDismiss()
                                    onJumpToMessage(msg.messageId)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = if (isMe) "You" else chatTitle,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = EmeraldPrimary
                                        )
                                        Text(
                                            text = formatter.format(Date(msg.timestamp)),
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = summarizeMessageForQuote(msg),
                                        fontSize = 13.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                IconButton(
                                    onClick = { onUnstarMessage(msg.messageId) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = "Remove Star",
                                        tint = GoldAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Reply,
                                    contentDescription = "Jump",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
