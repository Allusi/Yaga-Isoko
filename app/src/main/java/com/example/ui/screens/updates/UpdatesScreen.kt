package com.example.ui.screens.updates

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.entity.StoryEntity
import com.example.data.local.entity.UserEntity
import com.example.ui.screens.updates.dating.DateMeTab
import com.example.ui.screens.updates.dating.DatingMatch
import com.example.ui.theme.DateRoseContainer
import com.example.ui.theme.DateRosePrimary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.LocalAppStrings
import com.example.ui.viewmodel.DatingViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdatesScreen(
    stories: List<StoryEntity>,
    onOpenStory: (StoryEntity) -> Unit,
    onCreateStory: () -> Unit,
    modifier: Modifier = Modifier,
    currentUser: UserEntity? = null,
    onReplyToStory: (StoryEntity, String) -> Unit = { _, _ -> },
    lovedStoryIdsOverride: Set<String>? = null,
    onToggleLoveStoryOverride: ((String) -> Unit)? = null,
    isSyncing: Boolean = false,
    lastSyncedAtMs: Long = 0L,
    statusMessage: String? = null,
    onClearStatusMessage: () -> Unit = {},
    onRefreshUpdates: () -> Unit = {},
    onDeleteStory: (StoryEntity) -> Unit = {},
    remoteChannels: List<MarketChannel> = emptyList(),
    remotePosts: List<ChannelPost> = emptyList(),
    remoteCommentsByPost: Map<String, List<ChannelComment>> = emptyMap(),
    onCreateChannelRemote: (MarketChannel) -> Unit = {},
    onPublishChannelPostRemote: (ChannelPost) -> Unit = {},
    onSubmitChannelCommentRemote: (String, ChannelComment) -> Unit = { _, _ -> },
    onSyncChannelFollowRemote: (String, Int) -> Unit = { _, _ -> },
    onSyncPostEngagementRemote: (String, Int?, Int?) -> Unit = { _, _, _ -> },
    onOpenDatingChat: (DatingMatch, String?) -> Unit = { _, _ -> },
    datingViewModel: DatingViewModel = viewModel()
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val datingUiState by datingViewModel.uiState.collectAsState()

    val store = remember(context) { UpdatesLocalStore(context) }

    LaunchedEffect(statusMessage) {
        if (!statusMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(statusMessage)
            onClearStatusMessage()
        }
    }

    // Persisted reactive states
    var followedChannelIds by remember { mutableStateOf(store.getFollowedChannelIds()) }
    var lovedPostIds by remember { mutableStateOf(store.getLovedPostIds()) }
    var lovedCommentIds by remember { mutableStateOf(store.getLovedCommentIds()) }
    var localLovedStoryIds by remember { mutableStateOf(store.getLovedStoryIds()) }
    val lovedStoryIds = lovedStoryIdsOverride ?: localLovedStoryIds
    var viewedStoryIds by remember { mutableStateOf(store.getViewedStoryIds()) }
    LaunchedEffect(stories) {
        viewedStoryIds = store.getViewedStoryIds()
    }
    var savedPostIds by remember { mutableStateOf(store.getSavedPostIds()) }
    var customCommentsByPost by remember { mutableStateOf(store.getCustomCommentsMap()) }
    var extraSharesByPost by remember { mutableStateOf(store.getExtraSharesMap()) }
    var customChannels by remember { mutableStateOf(store.getCustomChannels()) }
    var customPosts by remember { mutableStateOf(store.getCustomPosts()) }

    val allChannels = remember(remoteChannels, customChannels, currentUser?.userId) {
        val uid = currentUser?.userId.orEmpty()
        (remoteChannels + customChannels + DefaultChannelsCatalog.channels)
            .distinctBy { it.id }
            .map { ch ->
                if (ch.ownerId.isNotBlank() && uid.isNotBlank() && ch.ownerId == uid) {
                    ch.copy(isOwnedByMe = true)
                } else {
                    ch
                }
            }
    }
    val allPosts = remember(remotePosts, customPosts) {
        (remotePosts + customPosts + DefaultChannelsCatalog.posts)
            .distinctBy { it.postId }
            .sortedByDescending { it.timestampMs }
    }

    val mergedCommentsForPost: (ChannelPost) -> List<ChannelComment> = { post ->
        val remoteComments = remoteCommentsByPost[post.postId].orEmpty()
        val localComments = customCommentsByPost[post.postId].orEmpty()
        (post.initialComments + remoteComments + localComments)
            .distinctBy { it.commentId }
            .sortedBy { it.timestampMs }
    }

    var selectedTab by rememberSaveable { mutableStateOf(0) } // 0: Status Feed, 1: Date Me
    var statusFilter by rememberSaveable { mutableStateOf("All") } // All, Friends, Mine
    var channelSearchQuery by rememberSaveable { mutableStateOf("") }
    var selectedChannelCategory by rememberSaveable { mutableStateOf("All") }
    var channelSortMode by rememberSaveable { mutableStateOf("LATEST") } // LATEST or TRENDING

    // Modals / Sheets
    var selectedChannelDetail by remember { mutableStateOf<MarketChannel?>(null) }
    var activeCommentsPost by remember { mutableStateOf<ChannelPost?>(null) }
    var lightboxPost by remember { mutableStateOf<ChannelPost?>(null) }
    var showCreateChannelDialog by remember { mutableStateOf(false) }
    var createPostTargetChannel by remember { mutableStateOf<MarketChannel?>(null) }
    var quickReplyStoryTarget by remember { mutableStateOf<StoryEntity?>(null) }
    var deleteStoryTarget by remember { mutableStateOf<StoryEntity?>(null) }

    val myStory = stories.firstOrNull { it.isMyStory }
    val friendStories = stories.filter { !it.isMyStory }

    val filteredStories = remember(stories, statusFilter) {
        when (statusFilter) {
            "Friends" -> stories.filter { !it.isMyStory }
            "Mine" -> stories.filter { it.isMyStory }
            else -> stories
        }
    }

    val channelCategories = remember(allChannels) {
        listOf("All", "Following", "Saved") + allChannels.map { it.category }.distinct()
    }

    val filteredChannels = remember(allChannels, selectedChannelCategory, channelSearchQuery, followedChannelIds) {
        allChannels.filter { chan ->
            val matchesCat = when (selectedChannelCategory) {
                "All", "Saved" -> true
                "Following" -> followedChannelIds.contains(chan.id)
                else -> chan.category.equals(selectedChannelCategory, ignoreCase = true)
            }
            val matchesQuery = channelSearchQuery.isBlank() ||
                chan.name.contains(channelSearchQuery, ignoreCase = true) ||
                chan.description.contains(channelSearchQuery, ignoreCase = true) ||
                chan.category.contains(channelSearchQuery, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }

    val filteredPosts = remember(
        allPosts,
        filteredChannels,
        channelSearchQuery,
        selectedChannelCategory,
        followedChannelIds,
        savedPostIds,
        lovedPostIds,
        extraSharesByPost,
        channelSortMode
    ) {
        val allowedChannelIds = filteredChannels.map { it.id }.toSet()
        val matched = allPosts.filter { post ->
            val matchesChannel = allowedChannelIds.contains(post.channelId) ||
                (channelSearchQuery.isNotBlank() && post.text.contains(channelSearchQuery, ignoreCase = true))
            val matchesSpecial = when (selectedChannelCategory) {
                "Following" -> followedChannelIds.contains(post.channelId)
                "Saved" -> savedPostIds.contains(post.postId)
                else -> true
            }
            matchesChannel && matchesSpecial
        }
        if (channelSortMode == "TRENDING") {
            matched.sortedByDescending { p ->
                val likes = p.initialLikes + (if (lovedPostIds.contains(p.postId)) 1 else 0)
                val shares = p.initialShares + (extraSharesByPost[p.postId] ?: 0)
                likes + (mergedCommentsForPost(p).size * 3) + (shares * 2)
            }
        } else {
            matched.sortedWith(
                compareByDescending<ChannelPost> { it.isPinned }.thenByDescending { it.timestampMs }
            )
        }
    }

    val handleOpenStory: (StoryEntity) -> Unit = { story ->
        viewedStoryIds = store.markStoryViewed(story.storyId)
        onOpenStory(story)
    }

    val handleSharePost: (ChannelPost) -> Unit = { post ->
        extraSharesByPost = store.incrementShare(post.postId)
        val shareText = "${post.author} on Yaga Isoko:\n\n${post.text}"
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "${post.author} • Yaga Isoko")
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        try {
            context.startActivity(Intent.createChooser(sendIntent, "Share Channel Post"))
        } catch (_: Exception) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Ready to share ${post.author}'s post")
            }
        }
    }

    val handleShareChannel: (MarketChannel) -> Unit = { chan ->
        val shareText = "Follow ${chan.name} (${chan.handle}) on Yaga Isoko!\n\n${chan.description}"
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "${chan.name} on Yaga Isoko")
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        try {
            context.startActivity(Intent.createChooser(sendIntent, "Share Channel"))
        } catch (_: Exception) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Ready to share ${chan.name}")
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Column {
                        Text(
                            text = strings.updatesTitle,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 23.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = strings.updatesSubtitle,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (selectedTab == 0) {
                                onRefreshUpdates()
                            } else {
                                currentUser?.userId?.takeIf { it.isNotBlank() }?.let { datingViewModel.refresh(it) }
                            }
                        },
                        enabled = if (selectedTab == 0) !isSyncing else !datingUiState.isLoading,
                        modifier = Modifier.testTag("updates_sync_refresh_button")
                    ) {
                        val spinning = if (selectedTab == 0) isSyncing else datingUiState.isLoading
                        if (spinning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = if (selectedTab == 0) EmeraldPrimary else DateRosePrimary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = if (selectedTab == 0) "Sync Updates with Supabase" else "Refresh Date Me",
                                tint = if (selectedTab == 0) EmeraldPrimary else DateRosePrimary
                            )
                        }
                    }
                    if (selectedTab == 0) {
                        IconButton(
                            onClick = onCreateStory,
                            modifier = Modifier.testTag("add_story_top_action")
                        ) {
                            Icon(Icons.Default.AddCircle, contentDescription = "New Status", tint = EmeraldPrimary)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        floatingActionButton = {
            if (selectedTab == 0) {
                FloatingActionButton(
                    onClick = onCreateStory,
                    containerColor = EmeraldPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("create_status_fab")
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = "Add Status")
                }
            }
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Material 3 TabRow
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = EmeraldPrimary,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = if (selectedTab == 0) EmeraldPrimary else DateRosePrimary
                    )
                }
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(strings.statusFeedTab, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            if (stories.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = CircleShape,
                                    color = if (selectedTab == 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = "${stories.size}",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selectedTab == 0) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    },
                    icon = { Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    selectedContentColor = EmeraldPrimary,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("updates_status_tab")
                )
                val dateBadgeCount = datingUiState.matches.size + datingUiState.incomingLikes.size
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(strings.dateMeTab, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            if (dateBadgeCount > 0) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = CircleShape,
                                    color = if (selectedTab == 1) DateRoseContainer else MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = if (dateBadgeCount > 99) "99+" else "$dateBadgeCount",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selectedTab == 1) DateRosePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    },
                    icon = { Icon(Icons.Default.Favorite, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    selectedContentColor = DateRosePrimary,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("updates_date_me_tab")
                )
            }

            // Compact Supabase Cloud Sync Banner (shown on Status Feed tab)
            if (selectedTab == 0) {
            val syncLabel = when {
                isSyncing -> "Syncing updates with Supabase..."
                lastSyncedAtMs > 0L -> {
                    val minsAgo = ((System.currentTimeMillis() - lastSyncedAtMs) / 60_000L).coerceAtLeast(0L)
                    if (minsAgo < 1L) "Supabase Cloud Synced • Just now" else "Supabase Cloud Synced • ${minsAgo}m ago"
                }
                else -> "Tap to sync statuses with Supabase"
            }
            Surface(
                color = if (isSyncing) EmeraldContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !isSyncing) { onRefreshUpdates() }
                    .testTag("updates_cloud_sync_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isSyncing) Icons.Default.CloudSync else Icons.Default.CloudDone,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = syncLabel,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!isSyncing) {
                        Text(
                            text = "Sync",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldPrimary
                        )
                    }
                }
            }
            }

            if (selectedTab == 0) {
                // ==========================================
                // TAB 0: ENHANCED 24H STATUS UPDATES FEED
                // ==========================================
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 92.dp)
                ) {
                    item {
                        QuickStatusComposerCard(
                            currentUser = currentUser,
                            onCreateStory = onCreateStory
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                    }

                    // Horizontal Stories Ring Carousel
                    item {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Recent Status Updates",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "${friendStories.size} active",
                                    fontSize = 12.sp,
                                    color = EmeraldPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                item {
                                    MyStoryCircle(
                                        myStory = myStory,
                                        currentUser = currentUser,
                                        onOpen = { myStory?.let(handleOpenStory) ?: onCreateStory() },
                                        onCreate = onCreateStory
                                    )
                                }

                                items(friendStories, key = { it.storyId }) { story ->
                                    StoryCircle(
                                        story = story,
                                        isViewed = viewedStoryIds.contains(story.storyId),
                                        onClick = { handleOpenStory(story) }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 14.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    }

                    // Status Feed Header + Filter Pills
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Daily Status Stream",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(listOf("All", "Friends", "Mine")) { filter ->
                                FilterChip(
                                    selected = statusFilter == filter,
                                    onClick = { statusFilter = filter },
                                    label = { Text(filter, fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
                                )
                            }
                        }
                    }

                    if (filteredStories.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.History,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "No active statuses right now",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Post a 24h photo or announcement to share with your Yaga contacts.",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Button(
                                        onClick = onCreateStory,
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                                    ) {
                                        Text("Post First Status", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    } else {
                        items(filteredStories, key = { "feed_${it.storyId}" }) { story ->
                            EnhancedStatusFeedCard(
                                story = story,
                                isLoved = lovedStoryIds.contains(story.storyId),
                                isViewed = viewedStoryIds.contains(story.storyId),
                                onOpen = { handleOpenStory(story) },
                                onToggleLove = {
                                    if (onToggleLoveStoryOverride != null) {
                                        onToggleLoveStoryOverride(story.storyId)
                                    } else {
                                        localLovedStoryIds = store.toggleLoveStory(story.storyId)
                                    }
                                },
                                onQuickReply = { quickReplyStoryTarget = story },
                                onDeleteStory = if (story.isMyStory) {
                                    { deleteStoryTarget = story }
                                } else {
                                    null
                                }
                            )
                        }
                    }
                }
            } else {
                DateMeTab(
                    currentUser = currentUser,
                    viewModel = datingViewModel,
                    onOpenMatchChat = onOpenDatingChat,
                    onNotify = { msg ->
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(msg)
                        }
                    }
                )
            }
        }
    }

    // Channel Page Bottom Sheet
    selectedChannelDetail?.let { channel ->
        val channelPosts = allPosts.filter { it.channelId == channel.id }
        val isFollowed = followedChannelIds.contains(channel.id)
        val combinedCommentsMap = remember(channelPosts, remoteCommentsByPost, customCommentsByPost) {
            channelPosts.associate { post ->
                post.postId to (remoteCommentsByPost[post.postId].orEmpty() + customCommentsByPost[post.postId].orEmpty())
                    .distinctBy { it.commentId }
                    .sortedBy { it.timestampMs }
            }
        }
        ChannelDetailsSheet(
            channel = channel,
            posts = channelPosts,
            isFollowed = isFollowed,
            lovedPostIds = lovedPostIds,
            savedPostIds = savedPostIds,
            commentsByPost = combinedCommentsMap,
            extraSharesByPost = extraSharesByPost,
            onToggleFollow = {
                followedChannelIds = store.toggleFollowChannel(channel.id)
                val nowFollowed = followedChannelIds.contains(channel.id)
                onSyncChannelFollowRemote(channel.id, channel.initialFollowers + (if (nowFollowed) 1 else 0))
            },
            onToggleLovePost = { postId ->
                lovedPostIds = store.toggleLovePost(postId)
                val target = channelPosts.firstOrNull { it.postId == postId }
                if (target != null) {
                    val nowLoved = lovedPostIds.contains(postId)
                    onSyncPostEngagementRemote(postId, target.initialLikes + (if (nowLoved) 1 else 0), null)
                }
            },
            onOpenComments = { post -> activeCommentsPost = post },
            onSharePost = { post ->
                handleSharePost(post)
                val nextShares = post.initialShares + (extraSharesByPost[post.postId] ?: 0)
                onSyncPostEngagementRemote(post.postId, null, nextShares)
            },
            onToggleSavePost = { postId ->
                savedPostIds = store.toggleSavePost(postId)
            },
            onCreatePostClick = { createPostTargetChannel = channel },
            onShareChannel = { handleShareChannel(channel) },
            onOpenImage = { post -> lightboxPost = post },
            onDismiss = { selectedChannelDetail = null }
        )
    }

    lightboxPost?.let { post ->
        ChannelMediaLightboxDialog(
            post = post,
            onDismiss = { lightboxPost = null }
        )
    }

    // Facebook-Style Comments Bottom Sheet
    activeCommentsPost?.let { post ->
        val comments = mergedCommentsForPost(post)
        ChannelCommentsSheet(
            post = post,
            comments = comments,
            isPostLoved = lovedPostIds.contains(post.postId),
            lovedCommentIds = lovedCommentIds,
            currentUser = currentUser,
            onToggleLovePost = {
                lovedPostIds = store.toggleLovePost(post.postId)
                val nowLoved = lovedPostIds.contains(post.postId)
                onSyncPostEngagementRemote(post.postId, post.initialLikes + (if (nowLoved) 1 else 0), null)
            },
            onToggleLoveComment = { commentId ->
                lovedCommentIds = store.toggleLoveComment(commentId)
            },
            onSubmitComment = { text ->
                val newComment = ChannelComment(
                    commentId = "comm_${System.currentTimeMillis()}",
                    authorName = currentUser?.name?.takeIf { it.isNotBlank() } ?: "You",
                    authorAvatar = currentUser?.avatarUrl.orEmpty(),
                    isChannelAdmin = allChannels.any { it.id == post.channelId && it.isOwnedByMe },
                    text = text,
                    timeAgo = "Just now",
                    timestampMs = System.currentTimeMillis()
                )
                customCommentsByPost = store.addComment(post.postId, newComment)
                onSubmitChannelCommentRemote(post.postId, newComment)
            },
            onDismiss = { activeCommentsPost = null }
        )
    }

    // Create Public Channel Dialog
    if (showCreateChannelDialog) {
        CreateChannelDialog(
            onCreateChannel = { name, category, desc, colorHex ->
                val handle = "@" + name.lowercase().replace(Regex("[^a-z0-9]"), "_").take(18)
                val initial = name.split(" ").filter { it.isNotBlank() }.take(2)
                    .joinToString("") { it.take(1).uppercase() }.ifEmpty { "CH" }
                val newChannel = MarketChannel(
                    id = "chan_custom_${System.currentTimeMillis()}",
                    name = name,
                    handle = handle,
                    description = desc,
                    initialFollowers = 1,
                    category = category,
                    avatarInitial = initial,
                    avatarColorHex = colorHex,
                    isVerified = true,
                    isOwnedByMe = true,
                    ownerId = currentUser?.userId.orEmpty()
                )
                customChannels = store.addCustomChannel(newChannel)
                followedChannelIds = store.getFollowedChannelIds()
                onCreateChannelRemote(newChannel)
                showCreateChannelDialog = false
                selectedChannelDetail = newChannel
            },
            onDismiss = { showCreateChannelDialog = false }
        )
    }

    // Publish Channel Post Dialog
    createPostTargetChannel?.let { targetChannel ->
        CreateChannelPostDialog(
            channel = targetChannel,
            onPublishPost = { text, categoryTag, imageUrl ->
                val newPost = ChannelPost(
                    postId = "post_custom_${System.currentTimeMillis()}",
                    channelId = targetChannel.id,
                    author = targetChannel.name,
                    categoryTag = categoryTag,
                    text = text,
                    timeAgo = "Just now",
                    timestampMs = System.currentTimeMillis(),
                    initialLikes = 0,
                    initialShares = 0,
                    imageUrl = imageUrl
                )
                customPosts = store.addCustomPost(newPost)
                onPublishChannelPostRemote(newPost)
                createPostTargetChannel = null
            },
            onDismiss = { createPostTargetChannel = null }
        )
    }

    // Confirm Delete Status Dialog
    deleteStoryTarget?.let { storyToDelete ->
        AlertDialog(
            onDismissRequest = { deleteStoryTarget = null },
            title = { Text("Delete Status?", fontWeight = FontWeight.Bold) },
            text = { Text("This 24h status will be deleted from Supabase and removed from your friends' feeds.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteStory(storyToDelete)
                        deleteStoryTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_feed_story_button")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteStoryTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Quick Reply to Status Dialog
    quickReplyStoryTarget?.let { targetStory ->
        var replyDraft by remember(targetStory.storyId) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { quickReplyStoryTarget = null },
            title = { Text("Reply to ${targetStory.userName}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "\"${targetStory.caption}\"",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    OutlinedTextField(
                        value = replyDraft,
                        onValueChange = { replyDraft = it },
                        label = { Text("Message") },
                        placeholder = { Text("Send a reply to Yaga Chat...") },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (replyDraft.isNotBlank()) {
                            onReplyToStory(targetStory, replyDraft.trim())
                            quickReplyStoryTarget = null
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Reply sent to ${targetStory.userName}")
                            }
                        }
                    },
                    enabled = replyDraft.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text("Send")
                }
            },
            dismissButton = {
                TextButton(onClick = { quickReplyStoryTarget = null }) { Text("Cancel") }
            }
        )
    }
}
