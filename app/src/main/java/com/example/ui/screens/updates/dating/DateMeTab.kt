package com.example.ui.screens.updates.dating

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.HeartBroken
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entity.UserEntity
import com.example.ui.theme.DateCoralAccent
import com.example.ui.theme.DateRoseContainer
import com.example.ui.theme.DateRosePrimary
import com.example.ui.theme.DateSuperBlue
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.viewmodel.DatingViewModel

private enum class DateMeSection(val label: String) {
    DISCOVER("Discover"),
    LIKES("Likes You"),
    MATCHES("Matches"),
    PROFILE("My Profile")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DateMeTab(
    currentUser: UserEntity?,
    viewModel: DatingViewModel,
    onOpenMatchChat: (DatingMatch, String?) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val userId = currentUser?.userId.orEmpty()
    val defaultCity = remember(currentUser?.location) {
        currentUser?.location
            ?.substringBefore(",")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "Bujumbura"
    }

    var activeSection by rememberSaveable { mutableStateOf(DateMeSection.DISCOVER) }
    var showEditorSheet by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showSafetySheet by remember { mutableStateOf(false) }
    var inspectingProfile by remember { mutableStateOf<DatingProfile?>(null) }
    var reportingTarget by remember { mutableStateOf<DatingProfile?>(null) }
    var unmatchTarget by remember { mutableStateOf<DatingMatch?>(null) }

    LaunchedEffect(userId) {
        if (userId.isNotBlank()) {
            viewModel.ensureLoaded(userId)
        }
    }

    LaunchedEffect(uiState.errorMessage, uiState.infoMessage) {
        val msg = uiState.errorMessage ?: uiState.infoMessage
        if (!msg.isNullOrBlank()) {
            onNotify(msg)
            viewModel.clearMessages()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Signed-out gate
        if (userId.isBlank()) {
            DateMeStatusCard(
                icon = Icons.Default.Lock,
                iconTint = DateRosePrimary,
                title = "Sign in to use Date Me",
                body = "Create your Yaga account to opt in, browse real local profiles, and chat safely after a mutual match.",
                primaryLabel = null,
                onPrimaryClick = {}
            )
            return@Column
        }

        // Loading first fetch
        if (uiState.isLoading && uiState.lastSyncedAtMs == 0L) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = DateRosePrimary)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Loading Date Me...",
                        fontSize = 13.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            return@Column
        }

        // Schema missing card
        if (uiState.schemaMissing) {
            DateMeStatusCard(
                icon = Icons.Default.CloudOff,
                iconTint = DateRosePrimary,
                title = "Date Me Setup Needed",
                body = "The Date Me tables are not yet deployed in Supabase. Run supabase/dating_schema.sql in your Supabase SQL Editor to enable real profiles, mutual matches, and photo uploads.",
                primaryLabel = "Retry Connection",
                onPrimaryClick = { viewModel.refresh(userId) }
            )
            return@Column
        }

        // 18+ Opt-In Welcome Card if user hasn't created a dating profile yet
        if (uiState.myProfile == null) {
            DateMeOptInWelcome(
                onCreateProfile = { showEditorSheet = true },
                onShowSafetyTips = { showSafetySheet = true },
                onRefresh = { viewModel.refresh(userId) }
            )
        } else {
            // Compact inner pill navigation bar + Filter / Safety quick actions
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DateMeSection.entries.forEach { section ->
                        val selected = activeSection == section
                        val badgeCount = when (section) {
                            DateMeSection.LIKES -> uiState.incomingLikes.size
                            DateMeSection.MATCHES -> uiState.matches.size
                            else -> 0
                        }
                        Surface(
                            onClick = { activeSection = section },
                            shape = RoundedCornerShape(20.dp),
                            color = if (selected) DateRosePrimary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("date_me_section_${section.name.lowercase()}")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                            ) {
                                Box(contentAlignment = Alignment.TopEnd) {
                                    val icon = when (section) {
                                        DateMeSection.DISCOVER -> Icons.Default.Style
                                        DateMeSection.LIKES -> Icons.Default.Favorite
                                        DateMeSection.MATCHES -> Icons.Default.ChatBubble
                                        DateMeSection.PROFILE -> Icons.Default.Person
                                    }
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = section.label,
                                        tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    if (badgeCount > 0) {
                                        Surface(
                                            shape = CircleShape,
                                            color = if (selected) Color.White else DateRosePrimary,
                                            modifier = Modifier.offset(x = 9.dp, y = (-5).dp)
                                        ) {
                                            Text(
                                                text = if (badgeCount > 99) "99+" else "$badgeCount",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (selected) DateRosePrimary else Color.White,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = when (section) {
                                        DateMeSection.LIKES -> "Likes"
                                        DateMeSection.PROFILE -> "Profile"
                                        else -> section.label
                                    },
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            when (activeSection) {
                DateMeSection.DISCOVER -> {
                    // Compact Filter & Safety strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val filterCount = uiState.filter.activeFilterCount
                        Surface(
                            onClick = { showFilterSheet = true },
                            shape = RoundedCornerShape(18.dp),
                            color = if (filterCount > 0) DateRoseContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            border = BorderStroke(
                                1.dp,
                                if (filterCount > 0) DateRosePrimary.copy(alpha = 0.5f) else Color.Transparent
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("dating_open_filters_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    Icons.Default.Tune,
                                    contentDescription = null,
                                    tint = if (filterCount > 0) DateRosePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (filterCount > 0) "Filters ($filterCount)" else uiState.filter.city.let { if (it == "All") "All Burundi" else it },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (filterCount > 0) DateRosePrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (uiState.myProfile?.isActive == false) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.errorContainer
                            ) {
                                Text(
                                    text = "Paused",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = { showSafetySheet = true },
                            modifier = Modifier.testTag("dating_safety_tips_button")
                        ) {
                            Icon(
                                Icons.Default.Security,
                                contentDescription = "Safety tips",
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (uiState.discoverCandidates.isEmpty()) {
                        DiscoverEmptyState(
                            hasActiveFilters = uiState.filter.activeFilterCount > 0,
                            canUndo = uiState.lastPassedProfile != null,
                            onResetFilters = { viewModel.resetFilters(userId) },
                            onUndo = { viewModel.undoLastPass(userId) },
                            onRefresh = { viewModel.refresh(userId) }
                        )
                    } else {
                        TinderSwipeDeck(
                            candidates = uiState.discoverCandidates,
                            canUndo = uiState.lastPassedProfile != null,
                            onSwipe = { profile, action -> viewModel.swipe(userId, profile, action) },
                            onUndo = { viewModel.undoLastPass(userId) },
                            onInspectProfile = { inspectingProfile = it },
                            onReportProfile = { reportingTarget = it },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                DateMeSection.LIKES -> {
                    LikesYouGrid(
                        likes = uiState.incomingLikes,
                        onInspect = { inspectingProfile = it },
                        onLikeBack = { profile -> viewModel.swipe(userId, profile, SwipeAction.LIKE) },
                        onPass = { profile -> viewModel.swipe(userId, profile, SwipeAction.PASS) },
                        onRefresh = { viewModel.refresh(userId) }
                    )
                }

                DateMeSection.MATCHES -> {
                    MatchesList(
                        matches = uiState.matches,
                        onStartChat = { match, prompt -> onOpenMatchChat(match, prompt) },
                        onInspect = { profile -> inspectingProfile = profile },
                        onUnmatchRequest = { match -> unmatchTarget = match },
                        onReportRequest = { profile -> reportingTarget = profile },
                        onExplore = { activeSection = DateMeSection.DISCOVER }
                    )
                }

                DateMeSection.PROFILE -> {
                    val myProfile = uiState.myProfile!!
                    MyDatingProfileSection(
                        profile = myProfile,
                        isSaving = uiState.isSavingProfile,
                        onToggleActive = { active -> viewModel.toggleProfileActive(userId, active) },
                        onEditProfile = { showEditorSheet = true },
                        onShowSafetyTips = { showSafetySheet = true }
                    )
                }
            }
        }
    }

    // Profile Editor Modal
    if (showEditorSheet && userId.isNotBlank()) {
        DatingProfileEditorSheet(
            userId = userId,
            defaultName = currentUser?.name.orEmpty(),
            defaultCity = defaultCity,
            existingProfile = uiState.myProfile,
            isSaving = uiState.isSavingProfile,
            isUploadingPhoto = uiState.isUploadingPhoto,
            onUploadPhoto = { uri, onUploaded ->
                viewModel.uploadPhotoFromUri(userId, uri, onUploaded)
            },
            onSave = { profile ->
                viewModel.saveProfile(profile) {
                    showEditorSheet = false
                }
            },
            onDismiss = { showEditorSheet = false }
        )
    }

    // Full Profile Detail Sheet
    inspectingProfile?.let { profile ->
        val isSelf = profile.userId == userId
        DatingProfileDetailSheet(
            profile = profile,
            onAction = if (isSelf) null else { action ->
                viewModel.swipe(userId, profile, action)
            },
            onReport = {
                if (!isSelf) reportingTarget = profile
            },
            onDismiss = { inspectingProfile = null }
        )
    }

    // Discovery Filters Sheet
    if (showFilterSheet) {
        DatingFilterSheet(
            currentFilter = uiState.filter,
            onApply = { filter -> viewModel.updateFilter(userId, filter) },
            onReset = { viewModel.resetFilters(userId) },
            onDismiss = { showFilterSheet = false }
        )
    }

    // Match Celebration Dialog
    uiState.freshMatch?.let { fresh ->
        MatchCelebrationDialog(
            match = fresh,
            myPhotoUrl = uiState.myProfile?.photoUrls?.firstOrNull(),
            myName = uiState.myProfile?.displayName ?: currentUser?.name.orEmpty().ifBlank { "You" },
            onStartChat = { match, icebreaker ->
                viewModel.dismissFreshMatch()
                onOpenMatchChat(match, icebreaker)
            },
            onDismiss = { viewModel.dismissFreshMatch() }
        )
    }

    // Report / Block Dialog
    reportingTarget?.let { target ->
        ReportBlockUserDialog(
            targetName = target.displayName,
            onSubmit = { block, reason, details ->
                viewModel.blockOrReportUser(
                    reporterId = userId,
                    targetId = target.userId,
                    targetName = target.displayName,
                    block = block,
                    reason = reason,
                    details = details
                )
            },
            onDismiss = { reportingTarget = null }
        )
    }

    // Unmatch Confirmation Dialog
    unmatchTarget?.let { match ->
        val name = match.profile?.displayName ?: "this person"
        AlertDialog(
            onDismissRequest = { unmatchTarget = null },
            title = { Text("Unmatch $name?", fontWeight = FontWeight.Bold) },
            text = { Text("They will be removed from your Matches list.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.unmatch(match)
                        unmatchTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Unmatch")
                }
            },
            dismissButton = {
                TextButton(onClick = { unmatchTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Safety Tips Sheet
    if (showSafetySheet) {
        DatingSafetyTipsSheet(onDismiss = { showSafetySheet = false })
    }
}

@Composable
private fun DateMeOptInWelcome(
    onCreateProfile: () -> Unit,
    onShowSafetyTips: () -> Unit,
    onRefresh: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color.Transparent,
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF4C0519), DateRosePrimary)
                        )
                    )
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.18f),
                    modifier = Modifier.size(68.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Welcome to Date Me",
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Meet real singles across Burundi. Swipe, match mutually, see who likes you for free, and chat safely inside Yaga.",
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.14f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WelcomeBullet("18+ opt-in only — separate from your Isoko store")
                        WelcomeBullet("Phone number stays hidden until you share it")
                        WelcomeBullet("Free Likes You grid — no paywall")
                        WelcomeBullet("One-tap Report, Block & Unmatch anytime")
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = onCreateProfile,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = DateRosePrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("date_me_create_profile_cta")
                ) {
                    Text("Create Date Me Profile", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(onClick = onShowSafetyTips) {
                Icon(Icons.Default.Security, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Safety Tips", color = EmeraldPrimary, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = onRefresh) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Refresh")
            }
        }
    }
}

@Composable
private fun WelcomeBullet(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Default.Verified,
            contentDescription = null,
            tint = Color(0xFFFECDD3),
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun DiscoverEmptyState(
    hasActiveFilters: Boolean,
    canUndo: Boolean,
    onResetFilters: () -> Unit,
    onUndo: () -> Unit,
    onRefresh: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = DateRoseContainer,
            modifier = Modifier.size(74.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = null,
                    tint = DateRosePrimary,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = if (hasActiveFilters) "No matches for these filters" else "You're all caught up!",
            fontSize = 19.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (hasActiveFilters) {
                "Try widening your city, age range, or intent filters to see more singles."
            } else {
                "Check back soon as new people join Date Me, or review your Likes You tab."
            },
            fontSize = 13.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (hasActiveFilters) {
                Button(
                    onClick = onResetFilters,
                    colors = ButtonDefaults.buttonColors(containerColor = DateRosePrimary),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Reset Filters", fontWeight = FontWeight.Bold)
                }
            }
            if (canUndo) {
                OutlinedButton(
                    onClick = onUndo,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Undo")
                }
            }
            OutlinedButton(
                onClick = onRefresh,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Refresh")
            }
        }
    }
}

@Composable
private fun LikesYouGrid(
    likes: List<DatingIncomingLike>,
    onInspect: (DatingProfile) -> Unit,
    onLikeBack: (DatingProfile) -> Unit,
    onPass: (DatingProfile) -> Unit,
    onRefresh: () -> Unit
) {
    if (likes.isEmpty()) {
        DateMeStatusCard(
            icon = Icons.Default.Favorite,
            iconTint = DateRosePrimary,
            title = "No incoming likes yet",
            body = "When someone likes or super-likes your profile, they appear right here for free — no paywall.",
            primaryLabel = "Refresh",
            onPrimaryClick = onRefresh
        )
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(likes, key = { it.profile.userId }) { incoming ->
            val p = incoming.profile
            Surface(
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 3.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onInspect(p) }
                    .testTag("dating_incoming_like_card_${p.userId}")
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .background(Color(0xFF1F2A28))
                    ) {
                        val photo = p.photoUrls.firstOrNull()
                        if (!photo.isNullOrBlank()) {
                            AsyncImage(
                                model = photo,
                                contentDescription = p.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = p.displayName.take(1).uppercase(),
                                    color = Color.White,
                                    fontSize = 36.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }

                        if (incoming.action == SwipeAction.SUPER_LIKE) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = DateSuperBlue,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Icon(Icons.Default.Star, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("Super", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                                    )
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "${p.displayName}, ${p.age}",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = p.city,
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        IconButton(onClick = { onPass(p) }) {
                            Icon(Icons.Default.Close, contentDescription = "Pass", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onLikeBack(p) }) {
                            Icon(Icons.Default.Favorite, contentDescription = "Like back", tint = DateRosePrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchesList(
    matches: List<DatingMatch>,
    onStartChat: (DatingMatch, String?) -> Unit,
    onInspect: (DatingProfile) -> Unit,
    onUnmatchRequest: (DatingMatch) -> Unit,
    onReportRequest: (DatingProfile) -> Unit,
    onExplore: () -> Unit
) {
    if (matches.isEmpty()) {
        DateMeStatusCard(
            icon = Icons.Default.ChatBubble,
            iconTint = DateRosePrimary,
            title = "No mutual matches yet",
            body = "Keep swiping in Discover. When both of you like each other, your match unlocks private Yaga chat here.",
            primaryLabel = "Start Swiping",
            onPrimaryClick = onExplore
        )
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(matches, key = { it.matchId }) { match ->
            val profile = match.profile
            val name = profile?.displayName ?: "Match"
            var menuOpen by remember { mutableStateOf(false) }

            Surface(
                shape = RoundedCornerShape(18.dp),
                tonalElevation = 1.dp,
                shadowElevation = 2.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = profile != null) { profile?.let(onInspect) }
                    .testTag("dating_match_row_${match.matchId}")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(58.dp)) {
                        val photo = profile?.photoUrls?.firstOrNull()
                        if (!photo.isNullOrBlank()) {
                            AsyncImage(
                                model = photo,
                                contentDescription = name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(DateRoseContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = name.take(1).uppercase(),
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = DateRosePrimary
                                )
                            }
                        }
                        if (match.isSuperMatch) {
                            Surface(
                                shape = CircleShape,
                                color = DateSuperBlue,
                                modifier = Modifier
                                    .size(20.dp)
                                    .align(Alignment.BottomEnd)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Star, contentDescription = "Super match", tint = Color.White, modifier = Modifier.size(12.dp))
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (profile != null) "$name, ${profile.age}" else name,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (profile?.isVerified == true) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(Icons.Default.Verified, contentDescription = "Verified", tint = DateSuperBlue, modifier = Modifier.size(15.dp))
                            }
                        }
                        Text(
                            text = profile?.locationLabel ?: "Matched on Date Me",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }

                    Button(
                        onClick = { onStartChat(match, null) },
                        colors = ButtonDefaults.buttonColors(containerColor = DateRosePrimary),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.ChatBubble, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Chat", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }

                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Match options")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            if (profile != null) {
                                DropdownMenuItem(
                                    text = { Text("View Profile") },
                                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                                    onClick = { menuOpen = false; onInspect(profile) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Report or Block", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = { menuOpen = false; onReportRequest(profile) }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Unmatch", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Default.HeartBroken, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                onClick = { menuOpen = false; onUnmatchRequest(match) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MyDatingProfileSection(
    profile: DatingProfile,
    isSaving: Boolean,
    onToggleActive: (Boolean) -> Unit,
    onEditProfile: () -> Unit,
    onShowSafetyTips: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            shadowElevation = 4.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .background(Color(0xFF1F2A28))
                ) {
                    val photo = profile.photoUrls.firstOrNull()
                    if (!photo.isNullOrBlank()) {
                        AsyncImage(
                            model = photo,
                            contentDescription = profile.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = profile.displayName.take(1).uppercase(),
                                fontSize = 54.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (profile.isActive) EmeraldPrimary else MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = if (profile.isActive) "Visible in Discover" else "Paused",
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                                )
                            )
                            .padding(16.dp)
                    ) {
                        Text(
                            text = "${profile.displayName}, ${profile.age}",
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.LocationOn, contentDescription = null, tint = DateCoralAccent, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(profile.locationLabel, color = Color.White.copy(alpha = 0.9f), fontSize = 12.5.sp)
                        }
                    }
                }

                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = profile.lookingFor.label,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = DateRosePrimary
                    )
                    if (profile.bio.isNotBlank()) {
                        Text(profile.bio, fontSize = 13.5.sp, lineHeight = 19.sp)
                    }
                    if (profile.interests.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            profile.interests.forEach { tag ->
                                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                    Text(tag, fontSize = 11.5.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                                }
                            }
                        }
                    }
                    Button(
                        onClick = onEditProfile,
                        colors = ButtonDefaults.buttonColors(containerColor = DateRosePrimary),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("date_me_edit_profile_button")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Edit Profile & Photos", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Show me in Date Me", fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                    Text(
                        text = "Turn off anytime to pause your card while keeping your existing matches.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = profile.isActive,
                    enabled = !isSaving,
                    onCheckedChange = onToggleActive,
                    modifier = Modifier.testTag("date_me_active_switch")
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = EmeraldContainer.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = EmeraldDark, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Privacy protection active: your phone number and email are hidden until you choose to share them.",
                    fontSize = 12.sp,
                    color = EmeraldDark,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        OutlinedButton(
            onClick = onShowSafetyTips,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Icon(Icons.Default.Security, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Read Date Me Safety Tips", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DateMeStatusCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    title: String,
    body: String,
    primaryLabel: String?,
    onPrimaryClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = iconTint.copy(alpha = 0.14f),
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(34.dp))
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(title, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = body,
            fontSize = 13.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            lineHeight = 19.sp
        )
        if (!primaryLabel.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onPrimaryClick,
                colors = ButtonDefaults.buttonColors(containerColor = DateRosePrimary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(primaryLabel, fontWeight = FontWeight.Bold)
            }
        }
    }
}
