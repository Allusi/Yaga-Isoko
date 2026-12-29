package com.example.ui.screens.chat

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.MessageEntity
import com.example.ui.components.UserAvatar
import com.example.ui.theme.BrandEmeraldRich
import com.example.ui.theme.BrandForestDeep
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldLight
import com.example.ui.theme.OnlineGreen
import kotlin.math.abs

@Composable
internal fun ContactHeroHeader(
    name: String,
    phone: String,
    avatarUrl: String,
    formattedStatus: String,
    isOnline: Boolean,
    isBlocked: Boolean,
    isVerified: Boolean,
    isPinned: Boolean,
    isStarred: Boolean,
    storeBadgeText: String?,
    locationText: String?,
    friendStatus: String?,
    canSendFriendRequest: Boolean,
    onBack: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleStar: () -> Unit,
    onShowQrCard: () -> Unit,
    onShareContact: () -> Unit,
    onAvatarClick: () -> Unit,
    onSendFriendRequest: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        BrandForestDeep,
                        EmeraldDark,
                        BrandEmeraldRich
                    )
                )
            )
    ) {
        // Subtle atmospheric geometric motif
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.05f),
                radius = size.width * 0.42f,
                center = Offset(size.width * 0.88f, size.height * 0.14f)
            )
            drawCircle(
                color = GoldLight.copy(alpha = 0.06f),
                radius = size.width * 0.30f,
                center = Offset(size.width * 0.10f, size.height * 0.78f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.04f),
                radius = size.width * 0.18f,
                center = Offset(size.width * 0.50f, size.height * 0.32f)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp, bottom = 44.dp)
        ) {
            // Top bar overlay controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                HeroGlassIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack,
                    testTag = "contact_info_back_button"
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroGlassIconButton(
                        icon = if (isPinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                        contentDescription = if (isPinned) "Unpin Chat" else "Pin Chat",
                        tint = if (isPinned) GoldLight else Color.White,
                        onClick = onTogglePin,
                        testTag = "contact_info_pin_button"
                    )
                    HeroGlassIconButton(
                        icon = if (isStarred) Icons.Default.Star else Icons.Outlined.StarBorder,
                        contentDescription = "Star Contact",
                        tint = if (isStarred) GoldLight else Color.White,
                        onClick = onToggleStar,
                        testTag = "contact_info_star_button"
                    )
                    HeroGlassIconButton(
                        icon = Icons.Default.QrCode2,
                        contentDescription = "Contact Card & QR",
                        onClick = onShowQrCard,
                        testTag = "contact_info_qr_button"
                    )
                    HeroGlassIconButton(
                        icon = Icons.Default.Share,
                        contentDescription = "Share Contact",
                        onClick = onShareContact,
                        testTag = "contact_info_share_button"
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Glowing avatar container
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(122.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.sweepGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.7f),
                                    GoldLight.copy(alpha = 0.85f),
                                    Color.White.copy(alpha = 0.55f),
                                    GoldLight.copy(alpha = 0.85f)
                                )
                            )
                        )
                        .padding(3.dp)
                        .clip(CircleShape)
                        .background(BrandForestDeep)
                        .padding(2.dp)
                        .clickable(enabled = avatarUrl.isNotBlank()) { onAvatarClick() }
                ) {
                    UserAvatar(
                        name = name,
                        avatarUrl = avatarUrl,
                        size = 106.dp,
                        testTag = "contact_info_avatar"
                    )
                }

                if (isOnline && !isBlocked) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .align(Alignment.BottomEnd)
                            .offset(x = (-6).dp, y = (-6).dp)
                            .clip(CircleShape)
                            .background(BrandForestDeep)
                            .padding(3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(Color(0xFF4ADE80))
                        )
                    }
                } else if (isVerified) {
                    Surface(
                        shape = CircleShape,
                        color = BrandForestDeep,
                        modifier = Modifier
                            .size(26.dp)
                            .align(Alignment.BottomEnd)
                            .offset(x = (-4).dp, y = (-4).dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = "Verified User",
                                tint = GoldLight,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Name + Verified badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (isVerified) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = "Verified",
                        tint = GoldLight,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Phone & Region line
            val subtitleLine = buildString {
                append(phone)
                if (!locationText.isNullOrBlank()) {
                    append("  •  ")
                    append(locationText)
                }
            }
            Text(
                text = subtitleLine,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f),
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Status & Friend / Seller Pills Row
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = when {
                        isBlocked -> Color(0xFFDC2626).copy(alpha = 0.90f)
                        isOnline -> Color(0xFF16A34A).copy(alpha = 0.92f)
                        else -> Color.White.copy(alpha = 0.16f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isBlocked) Color(0xFFFCA5A5) else Color.White.copy(alpha = 0.25f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isBlocked -> Color.White
                                        isOnline -> Color(0xFFBBF7D0)
                                        else -> Color.White.copy(alpha = 0.7f)
                                    }
                                )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isBlocked) "Blocked" else formattedStatus,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }

                if (!storeBadgeText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = GoldAccent.copy(alpha = 0.26f),
                        border = BorderStroke(1.dp, GoldLight.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Storefront,
                                contentDescription = null,
                                tint = GoldLight,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = storeBadgeText,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else if (friendStatus == "ACCEPTED") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.HowToReg,
                                contentDescription = null,
                                tint = Color(0xFFBBF7D0),
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Connected",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                } else if (canSendFriendRequest && friendStatus != "PENDING") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(onClick = onSendFriendRequest)
                            .testTag("contact_info_add_friend_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.PersonAdd,
                                contentDescription = "Add Friend",
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Add Friend",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String,
    tint: Color = Color.White
) {
    Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.24f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@Composable
internal fun ContactQuickActionsCapsule(
    showGiftAction: Boolean,
    isBlocked: Boolean,
    onMessageClick: () -> Unit,
    onAudioCallClick: () -> Unit,
    onVideoCallClick: () -> Unit,
    onGiftClick: () -> Unit,
    onSearchClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ContactActionButton(
                icon = Icons.Default.ChatBubbleOutline,
                label = "Message",
                containerColor = EmeraldContainer,
                iconTint = EmeraldDark,
                onClick = onMessageClick,
                testTag = "contact_info_action_message"
            )
            ContactActionButton(
                icon = Icons.Default.Call,
                label = "Audio",
                containerColor = if (isBlocked) MaterialTheme.colorScheme.surfaceVariant else EmeraldContainer,
                iconTint = if (isBlocked) MaterialTheme.colorScheme.onSurfaceVariant else EmeraldDark,
                onClick = onAudioCallClick,
                testTag = "contact_info_action_audio"
            )
            ContactActionButton(
                icon = Icons.Default.Videocam,
                label = "Video",
                containerColor = if (isBlocked) MaterialTheme.colorScheme.surfaceVariant else EmeraldContainer,
                iconTint = if (isBlocked) MaterialTheme.colorScheme.onSurfaceVariant else EmeraldDark,
                onClick = onVideoCallClick,
                testTag = "contact_info_action_video"
            )
            if (showGiftAction) {
                ContactActionButton(
                    icon = Icons.Default.CardGiftcard,
                    label = "Gift",
                    containerColor = GoldAccent.copy(alpha = 0.22f),
                    iconTint = Color(0xFFB45309),
                    labelColor = Color(0xFFB45309),
                    onClick = onGiftClick,
                    testTag = "contact_info_action_gift"
                )
            }
            ContactActionButton(
                icon = Icons.Default.Search,
                label = "Search",
                containerColor = EmeraldContainer,
                iconTint = EmeraldDark,
                onClick = onSearchClick,
                testTag = "contact_info_action_search"
            )
        }
    }
}

@Composable
internal fun ContactActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
    containerColor: Color = EmeraldContainer,
    iconTint: Color = EmeraldDark,
    labelColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag(testTag)
    ) {
        Surface(
            shape = CircleShape,
            color = containerColor,
            modifier = Modifier.size(48.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = iconTint, modifier = Modifier.size(21.dp))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = labelColor,
            maxLines = 1
        )
    }
}

@Composable
internal fun ContactSectionCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shadowElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
internal fun ContactStatTile(
    value: String,
    label: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.09f),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun ContactSettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    iconBg: Color = EmeraldContainer.copy(alpha = 0.65f),
    iconTint: Color = EmeraldDark,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    testTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = iconBg,
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = title, tint = iconTint, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = titleColor
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        } else if (onClick != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
internal fun ContactQrCardDialog(
    name: String,
    phone: String,
    avatarUrl: String,
    location: String,
    storeName: String?,
    seed: String,
    onShare: () -> Unit,
    onCopyPhone: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("contact_info_qr_dialog"),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.QrCode2, contentDescription = null, tint = EmeraldPrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Yaga Contact Card", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = EmeraldContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        UserAvatar(name = name, avatarUrl = avatarUrl, size = 58.dp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(name, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                        if (!storeName.isNullOrBlank()) {
                            Text(storeName, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
                        }
                        Text(phone, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (location.isNotBlank()) {
                            Text(location, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White,
                            shadowElevation = 2.dp
                        ) {
                            MiniQrCodeCanvas(
                                seed = seed,
                                modifier = Modifier
                                    .padding(14.dp)
                                    .size(144.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Share or save this Yaga profile card",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onShare,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Share")
            }
        },
        dismissButton = {
            Row {
                if (phone != "No phone number") {
                    TextButton(onClick = onCopyPhone) { Text("Copy #") }
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}

@Composable
private fun MiniQrCodeCanvas(seed: String, modifier: Modifier = Modifier) {
    val grid = remember(seed) {
        val size = 15
        Array(size) { r ->
            BooleanArray(size) { c ->
                val inTopLeftFinder = r < 4 && c < 4
                val inTopRightFinder = r < 4 && c >= size - 4
                val inBottomLeftFinder = r >= size - 4 && c < 4
                when {
                    inTopLeftFinder -> r == 0 || r == 3 || c == 0 || c == 3 || (r in 1..2 && c in 1..2)
                    inTopRightFinder -> r == 0 || r == 3 || c == size - 4 || c == size - 1 || (r in 1..2 && c in (size - 3)..(size - 2))
                    inBottomLeftFinder -> r == size - 4 || r == size - 1 || c == 0 || c == 3 || (r in (size - 3)..(size - 2) && c in 1..2)
                    else -> abs((seed + "_${r}_$c").hashCode()) % 10 < 5
                }
            }
        }
    }

    Canvas(modifier = modifier) {
        val count = grid.size
        val cell = size.width / count
        for (r in 0 until count) {
            for (c in 0 until count) {
                if (grid[r][c]) {
                    drawRoundRect(
                        color = BrandForestDeep,
                        topLeft = Offset(c * cell + cell * 0.08f, r * cell + cell * 0.08f),
                        size = Size(cell * 0.84f, cell * 0.84f),
                        cornerRadius = CornerRadius(cell * 0.22f, cell * 0.22f)
                    )
                }
            }
        }
    }
}

@Composable
internal fun ContactEncryptionDialog(
    name: String,
    securityCode: String,
    onVerified: () -> Unit,
    onDismiss: () -> Unit
) {
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("contact_info_encryption_dialog"),
        icon = {
            Surface(shape = CircleShape, color = EmeraldContainer, modifier = Modifier.size(48.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(26.dp))
                }
            }
        },
        title = { Text("Verify Security Code", fontWeight = FontWeight.Bold) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Your messages and calls with $name are secured with end-to-end encryption. Compare this 60-digit safety number on both devices:",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.2f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = securityCode,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 22.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(securityCode))
                            Toast.makeText(context, "Safety code copied", Toast.LENGTH_SHORT).show()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy Code", fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onVerified,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Text("Mark Verified")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
internal fun ContactTabbedMediaDialog(
    mediaMessages: List<MessageEntity>,
    sharedLinks: List<String>,
    onMediaClick: (mediaUrl: String, mediaType: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("All", "Media", "Docs & Audio", "Links")

    val visualMedia = remember(mediaMessages) {
        mediaMessages.filter { it.mediaType == "IMAGE" || it.mediaType == "VIDEO" }
    }
    val docsAndAudio = remember(mediaMessages) {
        mediaMessages.filter { it.mediaType != "IMAGE" && it.mediaType != "VIDEO" }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("contact_info_media_dialog"),
        title = {
            Text(
                "Shared Content (${mediaMessages.size + sharedLinks.size})",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(tabs.indices.toList()) { idx ->
                        FilterChip(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            label = { Text(tabs[idx], fontSize = 12.sp) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (selectedTab == 0 || selectedTab == 1) {
                        items(if (selectedTab == 0) mediaMessages else visualMedia) { msg ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (msg.mediaUrl.isNotBlank() && (msg.mediaType == "IMAGE" || msg.mediaType == "VIDEO")) {
                                            onDismiss()
                                            onMediaClick(msg.mediaUrl, msg.mediaType)
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = when (msg.mediaType) {
                                            "VIDEO" -> Icons.Default.Videocam
                                            "AUDIO" -> Icons.Default.Mic
                                            "FILE" -> Icons.Default.InsertDriveFile
                                            else -> Icons.Default.Image
                                        },
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = msg.text.ifBlank { msg.mediaType },
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = msg.mediaType,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (selectedTab == 2) {
                        if (docsAndAudio.isEmpty()) {
                            item {
                                Text(
                                    "No documents or voice notes shared yet.",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(docsAndAudio) { msg ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = if (msg.mediaType == "AUDIO") Icons.Default.Mic else Icons.Default.InsertDriveFile,
                                            contentDescription = null,
                                            tint = EmeraldPrimary
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(msg.text.ifBlank { msg.mediaType }, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    if (selectedTab == 0 || selectedTab == 3) {
                        if (selectedTab == 3 && sharedLinks.isEmpty()) {
                            item {
                                Text(
                                    "No links shared in this chat yet.",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(sharedLinks) { url ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = EmeraldContainer.copy(alpha = 0.5f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            try {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                            } catch (_: Exception) {
                                                clipboard.setText(AnnotatedString(url))
                                                Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Link, contentDescription = null, tint = EmeraldDark, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = url,
                                            fontSize = 12.5.sp,
                                            color = EmeraldDark,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(Icons.Default.OpenInNew, contentDescription = "Open link", tint = EmeraldDark, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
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
internal fun ContactReportDialog(
    name: String,
    onSubmitReport: (reason: String, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    val reasons = listOf("Spam or Ads", "Harassment", "Suspected Scam", "Impersonation", "Other")
    var selectedReason by remember { mutableStateOf(reasons.first()) }
    var extraNote by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(Icons.Default.Flag, contentDescription = null, tint = MaterialTheme.colorScheme.error)
        },
        title = { Text("Report $name?", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "The last 5 messages will be reviewed by Yaga Trust & Safety. $name will not be notified.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(reasons) { reason ->
                        FilterChip(
                            selected = selectedReason == reason,
                            onClick = { selectedReason = reason },
                            label = { Text(reason, fontSize = 11.5.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = extraNote,
                    onValueChange = { extraNote = it },
                    label = { Text("Additional details (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmitReport(selectedReason, extraNote.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("Submit Report", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
