package com.example.ui.screens.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.*
import kotlinx.coroutines.launch

data class SlideData(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val badge: String,
    val highlights: List<String>,
    val useHeroArtwork: Boolean = false
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WelcomeSplashScreen(
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val slides = listOf(
        SlideData(
            title = "Chat & Trade on Yaga Isoko",
            description = "Fast 1-on-1 messaging, HD audio & video calls, and Burundi's vibrant social marketplace in one trusted space.",
            icon = Icons.Default.ChatBubble,
            badge = "WELCOME TO YAGA ISOKO",
            highlights = listOf("HD Calls", "Isoko Shop", "MoMo Ready"),
            useHeroArtwork = true
        ),
        SlideData(
            title = "Discover Isoko Marketplace",
            description = "Browse local crafts, electronics, and essentials. Chat directly with verified sellers and pay with Lumicash, Ecocash, or COD.",
            icon = Icons.Default.ShoppingBag,
            badge = "SOCIAL COMMERCE",
            highlights = listOf("Direct Seller Chat", "BIF & USD", "Order Tracking")
        ),
        SlideData(
            title = "24h Status & Live Catalogs",
            description = "Share daily updates, highlight fresh arrivals on your store status, and keep customers engaged in real time.",
            icon = Icons.Default.Storefront,
            badge = "SELLER HUB & STORIES",
            highlights = listOf("24h Stories", "Live Stock", "Analytics")
        ),
        SlideData(
            title = "Secure & Community Verified",
            description = "Switch smoothly between Personal and Business profiles with private contact discovery and encrypted authentication.",
            icon = Icons.Default.Lock,
            badge = "PRIVACY FIRST",
            highlights = listOf("Encrypted Auth", "Verified Shops", "Full Control")
        )
    )

    val pagerState = rememberPagerState(pageCount = { slides.size })
    val scope = rememberCoroutineScope()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        DeepForestEmerald,
                        RichEmeraldMid,
                        Color(0xFF04261E)
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .align(Alignment.Center)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Brand Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BrandSealBadge()
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = GoldAccent.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, GoldLight.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "BURUNDI",
                            color = GoldLight,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                TextButton(
                    onClick = onNext,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("welcome_skip_button")
                ) {
                    Text(
                        text = "Skip",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Swipeable Pager Content
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
                val slide = slides[page]
                WelcomeSlidePage(
                    slide = slide,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Bottom Pager Dots + Trust Caption + Primary CTA
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 12.dp)
                ) {
                    slides.indices.forEach { index ->
                        val isSelected = index == pagerState.currentPage
                        val width by animateDpAsState(
                            targetValue = if (isSelected) 28.dp else 8.dp,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "dotWidth"
                        )
                        val color by animateColorAsState(
                            targetValue = if (isSelected) GoldAccent else Color.White.copy(alpha = 0.3f),
                            label = "dotColor"
                        )
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .height(8.dp)
                                .width(width)
                                .clip(RoundedCornerShape(4.dp))
                                .background(color)
                                .clickable {
                                    scope.launch { pagerState.animateScrollToPage(index) }
                                }
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(bottom = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = GoldLight,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Trusted messaging & commerce across Burundi",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 12.sp
                    )
                }

                val isLastPage = pagerState.currentPage == slides.size - 1
                Button(
                    onClick = {
                        if (!isLastPage) {
                            scope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage + 1)
                            }
                        } else {
                            onNext()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("welcome_next_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GoldAccent,
                        contentColor = DeepForestEmerald
                    )
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isLastPage) "Get Started" else "Continue",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeSlidePage(
    slide: SlideData,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier) {
        val isCompact = maxHeight < 380.dp
        val artHeight = if (isCompact) 118.dp else 210.dp
        val haloSize = if (isCompact) 104.dp else 156.dp
        val medallionSize = if (isCompact) 76.dp else 106.dp
        val iconSize = if (isCompact) 34.dp else 46.dp

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(vertical = if (isCompact) 4.dp else 8.dp)
        ) {
            if (slide.useHeroArtwork) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.5.dp, GoldLight.copy(alpha = 0.45f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0A3D2F)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(artHeight)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_onboarding_welcome_hero_1795785445969),
                            contentDescription = "Yaga Isoko Community and Marketplace Illustration",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            DeepForestEmerald.copy(alpha = 0.5f)
                                        )
                                    )
                                )
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(haloSize)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    GoldAccent.copy(alpha = 0.25f),
                                    EmeraldPrimary.copy(alpha = 0.14f),
                                    Color.Transparent
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0C4A38),
                        border = BorderStroke(2.dp, GoldLight.copy(alpha = 0.55f)),
                        shadowElevation = 12.dp,
                        modifier = Modifier.size(medallionSize)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = slide.icon,
                                contentDescription = null,
                                tint = GoldLight,
                                modifier = Modifier.size(iconSize)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(if (isCompact) 10.dp else 20.dp))

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = GoldAccent.copy(alpha = 0.18f),
                border = BorderStroke(1.dp, GoldLight.copy(alpha = 0.35f))
            ) {
                Text(
                    text = slide.badge,
                    color = GoldLight,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(if (isCompact) 6.dp else 12.dp))

            Text(
                text = slide.title,
                style = if (isCompact) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displayMedium,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(if (isCompact) 4.dp else 10.dp))

            Text(
                text = slide.description,
                style = if (isCompact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.82f),
                textAlign = TextAlign.Center,
                lineHeight = if (isCompact) 17.sp else 22.sp,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            Spacer(modifier = Modifier.height(if (isCompact) 8.dp else 16.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                slide.highlights.forEach { tag ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                    ) {
                        Text(
                            text = tag,
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}
