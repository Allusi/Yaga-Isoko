package com.example.ui.screens.updates.dating

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.theme.DateCoralAccent
import com.example.ui.theme.DatePassSlate
import com.example.ui.theme.DateRosePrimary
import com.example.ui.theme.DateSuperBlue
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.LocalHapticsEnabled
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun TinderSwipeDeck(
    candidates: List<DatingProfile>,
    canUndo: Boolean,
    onSwipe: (DatingProfile, SwipeAction) -> Unit,
    onUndo: () -> Unit,
    onInspectProfile: (DatingProfile) -> Unit,
    onReportProfile: (DatingProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val scope = rememberCoroutineScope()

    val topCard = candidates.firstOrNull()
    val secondCard = candidates.getOrNull(1)
    val thirdCard = candidates.getOrNull(2)

    val offset = remember(topCard?.userId) { Animatable(Offset.Zero, Offset.VectorConverter) }
    var isDismissing by remember(topCard?.userId) { mutableStateOf(false) }

    val triggerProgrammaticSwipe: (SwipeAction) -> Unit = { action ->
        val current = topCard
        if (current != null && !isDismissing) {
            isDismissing = true
            if (hapticsEnabled) {
                haptic.performHapticFeedback(
                    if (action == SwipeAction.PASS) HapticFeedbackType.TextHandleMove
                    else HapticFeedbackType.LongPress
                )
            }
            scope.launch {
                val target = when (action) {
                    SwipeAction.LIKE -> Offset(1100f, -60f)
                    SwipeAction.PASS -> Offset(-1100f, -60f)
                    SwipeAction.SUPER_LIKE -> Offset(0f, -1250f)
                }
                offset.animateTo(target, tween(durationMillis = 220))
                onSwipe(current, action)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            val dragThresholdX = (constraints.maxWidth * 0.28f).coerceAtLeast(180f)
            val dragThresholdY = (constraints.maxHeight * 0.22f).coerceAtLeast(160f)

            val swipeProgress = (maxOf(
                abs(offset.value.x) / dragThresholdX,
                (-offset.value.y).coerceAtLeast(0f) / dragThresholdY
            )).coerceIn(0f, 1f)

            if (thirdCard != null) {
                DatingProfileHeroCard(
                    profile = thirdCard,
                    onInspect = {},
                    onReport = {},
                    isInteractive = false,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 18.dp, start = 14.dp, end = 14.dp)
                        .graphicsLayer {
                            val s = 0.91f + (0.04f * swipeProgress)
                            scaleX = s
                            scaleY = s
                            alpha = 0.72f + (0.18f * swipeProgress)
                        }
                )
            }

            if (secondCard != null) {
                DatingProfileHeroCard(
                    profile = secondCard,
                    onInspect = {},
                    onReport = {},
                    isInteractive = false,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 9.dp, start = 7.dp, end = 7.dp)
                        .graphicsLayer {
                            val s = 0.95f + (0.05f * swipeProgress)
                            scaleX = s
                            scaleY = s
                            alpha = 0.88f + (0.12f * swipeProgress)
                        }
                )
            }

            if (topCard != null) {
                val likeAlpha = ((offset.value.x - 24f) / dragThresholdX).coerceIn(0f, 1f)
                val nopeAlpha = ((-offset.value.x - 24f) / dragThresholdX).coerceIn(0f, 1f)
                val superAlpha = if (abs(offset.value.x) < dragThresholdX * 0.55f) {
                    ((-offset.value.y - 36f) / dragThresholdY).coerceIn(0f, 1f)
                } else 0f

                DatingProfileHeroCard(
                    profile = topCard,
                    onInspect = { onInspectProfile(topCard) },
                    onReport = { onReportProfile(topCard) },
                    isInteractive = true,
                    likeStampAlpha = likeAlpha,
                    nopeStampAlpha = nopeAlpha,
                    superStampAlpha = superAlpha,
                    modifier = Modifier
                        .fillMaxSize()
                        .offset {
                            IntOffset(
                                x = offset.value.x.roundToInt(),
                                y = offset.value.y.roundToInt()
                            )
                        }
                        .graphicsLayer {
                            rotationZ = (offset.value.x / 28f).coerceIn(-16f, 16f)
                        }
                        .pointerInput(topCard.userId, isDismissing) {
                            if (isDismissing) return@pointerInput
                            detectDragGestures(
                                onDragEnd = {
                                    scope.launch {
                                        val dx = offset.value.x
                                        val dy = offset.value.y
                                        when {
                                            dx > dragThresholdX -> {
                                                isDismissing = true
                                                if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                offset.animateTo(Offset(1150f, dy - 60f), tween(200))
                                                onSwipe(topCard, SwipeAction.LIKE)
                                            }
                                            dx < -dragThresholdX -> {
                                                isDismissing = true
                                                if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                offset.animateTo(Offset(-1150f, dy - 60f), tween(200))
                                                onSwipe(topCard, SwipeAction.PASS)
                                            }
                                            dy < -dragThresholdY -> {
                                                isDismissing = true
                                                if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                offset.animateTo(Offset(dx * 0.4f, -1250f), tween(200))
                                                onSwipe(topCard, SwipeAction.SUPER_LIKE)
                                            }
                                            else -> {
                                                offset.animateTo(
                                                    Offset.Zero,
                                                    spring(
                                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                                        stiffness = Spring.StiffnessMedium
                                                    )
                                                )
                                            }
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        offset.animateTo(Offset.Zero, spring())
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    scope.launch {
                                        offset.snapTo(offset.value + dragAmount)
                                    }
                                }
                            )
                        }
                        .testTag("dating_top_swipe_card")
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Classic Tinder Action Row (all targets >= 48.dp for accessibility)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Undo last pass
            Surface(
                onClick = onUndo,
                enabled = canUndo,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = if (canUndo) 4.dp else 0.dp,
                border = BorderStroke(
                    1.dp,
                    if (canUndo) GoldAccent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("dating_undo_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Replay,
                        contentDescription = "Undo last pass",
                        tint = if (canUndo) GoldAccent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Pass (Nope)
            Surface(
                onClick = { triggerProgrammaticSwipe(SwipeAction.PASS) },
                enabled = topCard != null && !isDismissing,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp,
                border = BorderStroke(1.5.dp, DatePassSlate.copy(alpha = 0.35f)),
                modifier = Modifier
                    .size(62.dp)
                    .testTag("dating_pass_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Pass",
                        tint = DateRosePrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            // Super Like
            Surface(
                onClick = { triggerProgrammaticSwipe(SwipeAction.SUPER_LIKE) },
                enabled = topCard != null && !isDismissing,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 5.dp,
                border = BorderStroke(1.5.dp, DateSuperBlue.copy(alpha = 0.5f)),
                modifier = Modifier
                    .size(52.dp)
                    .testTag("dating_super_like_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = "Super Like",
                        tint = DateSuperBlue,
                        modifier = Modifier.size(25.dp)
                    )
                }
            }

            // Like
            Surface(
                onClick = { triggerProgrammaticSwipe(SwipeAction.LIKE) },
                enabled = topCard != null && !isDismissing,
                shape = CircleShape,
                color = DateRosePrimary,
                shadowElevation = 7.dp,
                modifier = Modifier
                    .size(64.dp)
                    .testTag("dating_like_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = "Like",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            // Expand Full Profile
            Surface(
                onClick = { topCard?.let(onInspectProfile) },
                enabled = topCard != null,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("dating_inspect_profile_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = "View full profile",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DatingProfileHeroCard(
    profile: DatingProfile,
    onInspect: () -> Unit,
    onReport: () -> Unit,
    isInteractive: Boolean,
    likeStampAlpha: Float = 0f,
    nopeStampAlpha: Float = 0f,
    superStampAlpha: Float = 0f,
    modifier: Modifier = Modifier
) {
    var photoIndex by remember(profile.userId) { mutableIntStateOf(0) }
    val photos = profile.photoUrls
    val activePhoto = photos.getOrNull(photoIndex)

    Surface(
        shape = RoundedCornerShape(26.dp),
        shadowElevation = 8.dp,
        color = Color(0xFF141C1A),
        modifier = modifier
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Photo or warm organic fallback portrait canvas
            if (!activePhoto.isNullOrBlank()) {
                AsyncImage(
                    model = activePhoto,
                    contentDescription = "${profile.displayName}'s photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF3F1D2E),
                                    Color(0xFF1F2A28),
                                    Color(0xFF0E2B22)
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier.size(104.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = profile.displayName.take(1).uppercase(),
                                fontSize = 44.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // Tap zones for previous / next photo
            if (isInteractive && photos.size > 1) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (photoIndex > 0) photoIndex--
                            }
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (photoIndex < photos.lastIndex) photoIndex++
                            }
                    )
                }
            }

            // Multi-photo segmented progress indicator bar
            if (photos.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    photos.forEachIndexed { idx, _ ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.5.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    if (idx == photoIndex) Color.White
                                    else Color.White.copy(alpha = 0.38f)
                                )
                        )
                    }
                }
            }

            // Top-right safety report button
            if (isInteractive) {
                IconButton(
                    onClick = onReport,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 14.dp, end = 6.dp)
                        .testTag("dating_card_report_button")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.42f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Flag,
                            contentDescription = "Report or block",
                            tint = Color.White,
                            modifier = Modifier
                                .padding(7.dp)
                                .size(18.dp)
                        )
                    }
                }
            }

            // Swipe Decision Stamps
            if (likeStampAlpha > 0.05f) {
                SwipeStamp(
                    text = "LIKE",
                    color = EmeraldPrimary,
                    rotation = -14f,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 42.dp, start = 22.dp)
                        .alpha(likeStampAlpha)
                )
            }
            if (nopeStampAlpha > 0.05f) {
                SwipeStamp(
                    text = "NOPE",
                    color = DateRosePrimary,
                    rotation = 14f,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 42.dp, end = 22.dp)
                        .alpha(nopeStampAlpha)
                )
            }
            if (superStampAlpha > 0.05f) {
                SwipeStamp(
                    text = "SUPER LIKE",
                    color = DateSuperBlue,
                    rotation = -6f,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 170.dp)
                        .alpha(superStampAlpha)
                )
            }

            // Rich bottom gradient overlay with profile metadata
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.62f),
                                Color.Black.copy(alpha = 0.90f)
                            )
                        )
                    )
                    .clickable(enabled = isInteractive, onClick = onInspect)
                    .padding(horizontal = 18.dp, vertical = 18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = DateRosePrimary.copy(alpha = 0.9f)
                    ) {
                        Text(
                            text = profile.lookingFor.shortLabel,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                    if (profile.isRecentlyActive) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.Black.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.7f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(EmeraldPrimary)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "Active recently",
                                    color = Color.White,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${profile.displayName}, ${profile.age}",
                        color = Color.White,
                        fontSize = 27.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (profile.isVerified) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = "Verified profile",
                            tint = DateSuperBlue,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = DateCoralAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = profile.locationLabel,
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (profile.bio.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = profile.bio,
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 13.5.sp,
                        lineHeight = 18.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (profile.interests.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        profile.interests.take(3).forEach { tag ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
                            ) {
                                Text(
                                    text = tag,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwipeStamp(
    text: String,
    color: Color,
    rotation: Float,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .rotate(rotation)
            .border(3.5.dp, color, RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.22f), RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 5.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 26.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 2.sp
        )
    }
}
