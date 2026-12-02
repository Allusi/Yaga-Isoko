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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.StoryEntity
import com.example.data.local.entity.UserEntity
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.LocalAppStrings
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
    onToggleLoveStoryOverride: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val store = remember(context) { UpdatesLocalStore(context) }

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

    val allChannels = remember(customChannels) { customChannels + DefaultChannelsCatalog.channels }
    val allPosts = remember(customPosts) {
        (customPosts + DefaultChannelsCatalog.posts).sortedByDescending { it.timestampMs }
    }

    var selectedTab by rememberSaveable { mutableStateOf(0) } // 0: Status Feed, 1: Public Channels
    var statusFilter by rememberSaveable { mutableStateOf("All") } // All, Friends, Mine
    var channelSearchQuery by rememberSaveable { mutableStateOf("") }
    var selectedChannelCategory by rememberSaveable { mutableStateOf("All") }

    // Modals / Sheets
    var selectedChannelDetail by remember { mutableStateOf<MarketChannel?>(null) }
    var activeCommentsPost by remember { mutableStateOf<ChannelPost?>(null) }
    var showCreateChannelDialog by remember { mutableStateOf(false) }
    var createPostTargetChannel by remember { mutableStateOf<MarketChannel?>(null) }
    var quickReplyStoryTarget by remember { mutableStateOf<StoryEntity?>(null) }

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
        listOf("All", "Following") + allChannels.map { it.category }.distinct()
    }

    val filteredChannels = remember(allChannels, selectedChannelCategory, channelSearchQuery, followedChannelIds) {
        allChannels.filter { chan ->
            val matchesCat = when (selectedChannelCategory) {
                "All" -> true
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

    val filteredPosts = remember(allPosts, filteredChannels, channelSearchQuery, selectedChannelCategory, followedChannelIds) {
        val allowedChannelIds = filteredChannels.map { it.id }.toSet()
        allPosts.filter { post ->
            val matchesChannel = allowedChannelIds.contains(post.channelId) ||
                (channelSearchQuery.isNotBlank() && post.text.contains(channelSearchQuery, ignoreCase = true))
            val matchesFollowIfNeeded = if (selectedChannelCategory == "Following") {
                followedChannelIds.contains(post.channelId)
            } else {
                true
            }
            matchesChannel && matchesFollowIfNeeded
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
                    if (selectedTab == 0) {
                        IconButton(
                            onClick = onCreateStory,
                            modifier = Modifier.testTag("add_story_top_action")
                        ) {
                            Icon(Icons.Default.AddCircle, contentDescription = "New Status", tint = EmeraldPrimary)
                        }
                    } else {
                        TextButton(
                            onClick = { showCreateChannelDialog = true },
                            modifier = Modifier.testTag("create_channel_top_action")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Channel", fontWeight = FontWeight.Bold, color = EmeraldPrimary, fontSize = 13.sp)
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
            } else {
                FloatingActionButton(
                    onClick = {
                        val owned = allChannels.firstOrNull { it.isOwnedByMe }
                        if (owned != null) {
                            createPostTargetChannel = owned
                        } else {
                            showCreateChannelDialog = true
                        }
                    },
                    containerColor = EmeraldPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("create_channel_fab")
                ) {
                    Icon(
                        imageVector = if (allChannels.any { it.isOwnedByMe }) Icons.Default.Add else Icons.Default.Campaign,
                        contentDescription = "New Channel or Post"
                    )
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
                        color = if (selectedTab == 0) EmeraldPrimary else GoldAccent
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
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(strings.publicChannelsTab, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = CircleShape,
                                color = if (selectedTab == 1) GoldAccent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = "${allChannels.size}",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selectedTab == 1) Color(0xFFB45309) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    },
                    icon = { Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    selectedContentColor = GoldAccent,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("updates_channels_tab")
                )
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
                                onQuickReply = { quickReplyStoryTarget = story }
                            )
                        }
                    }
                }
            } else {
                // =========================================================
                // TAB 1: PUBLIC CHANNELS + FACEBOOK-LIKE POSTS FEED
                // =========================================================
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Search Channels & Posts
                    item {
                        OutlinedTextField(
                            value = channelSearchQuery,
                            onValueChange = { channelSearchQuery = it },
                            placeholder = { Text("Search channels, topics, or posts...", fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (channelSearchQuery.isNotEmpty()) {
                                    IconButton(onClick = { channelSearchQuery = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .testTag("channels_search_input")
                        )
                    }

                    // Category Filter Chips
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(channelCategories) { cat ->
                                FilterChip(
                                    selected = selectedChannelCategory == cat,
                                    onClick = { selectedChannelCategory = cat },
                                    label = { Text(cat, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                                )
                            }
                        }
                    }

                    // Discover Channels Horizontal Carousel
                    item {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Public Channels",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.5.sp,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "${followedChannelIds.size} followed",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = EmeraldPrimary
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(filteredChannels, key = { it.id }) { channel ->
                                    val isFollowed = followedChannelIds.contains(channel.id)
                                    ChannelDirectoryCard(
                                        channel = channel,
                                        isFollowed = isFollowed,
                                        onToggleFollow = {
                                            followedChannelIds = store.toggleFollowChannel(channel.id)
                                        },
                                        onClick = { selectedChannelDetail = channel }
                                    )
                                }
                            }
                        }
                    }

                    // Facebook-Style Public Channel Posts Feed Header
                    item {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Channel Posts Feed",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 16.sp,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "Love, comment & share broadcasts from channels",
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (filteredPosts.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Campaign,
                                        contentDescription = null,
                                        tint = GoldAccent,
                                        modifier = Modifier.size(42.dp)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("No matching channel posts", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text(
                                        text = "Try switching category filters or follow more channels above.",
                                        fontSize = 12.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(filteredPosts, key = { it.postId }) { post ->
                            val channel = allChannels.firstOrNull { it.id == post.channelId }
                            val isFollowed = followedChannelIds.contains(post.channelId)
                            val postComments = post.initialComments + (customCommentsByPost[post.postId] ?: emptyList())

                            ChannelPostCard(
                                post = post,
                                channel = channel,
                                isLoved = lovedPostIds.contains(post.postId),
                                isSaved = savedPostIds.contains(post.postId),
                                isFollowed = isFollowed,
                                showFollowInHeader = true,
                                comments = postComments,
                                extraShares = extraSharesByPost[post.postId] ?: 0,
                                onToggleLove = {
                                    lovedPostIds = store.toggleLovePost(post.postId)
                                },
                                onOpenComments = { activeCommentsPost = post },
                                onShare = { handleSharePost(post) },
                                onToggleSave = {
                                    savedPostIds = store.toggleSavePost(post.postId)
                                },
                                onToggleFollow = {
                                    followedChannelIds = store.toggleFollowChannel(post.channelId)
                                },
                                onOpenChannel = {
                                    if (channel != null) selectedChannelDetail = channel
                                },
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Channel Page Bottom Sheet
    selectedChannelDetail?.let { channel ->
        val channelPosts = allPosts.filter { it.channelId == channel.id }
        val isFollowed = followedChannelIds.contains(channel.id)
        ChannelDetailsSheet(
            channel = channel,
            posts = channelPosts,
            isFollowed = isFollowed,
            lovedPostIds = lovedPostIds,
            savedPostIds = savedPostIds,
            commentsByPost = customCommentsByPost,
            extraSharesByPost = extraSharesByPost,
            onToggleFollow = {
                followedChannelIds = store.toggleFollowChannel(channel.id)
            },
            onToggleLovePost = { postId ->
                lovedPostIds = store.toggleLovePost(postId)
            },
            onOpenComments = { post -> activeCommentsPost = post },
            onSharePost = handleSharePost,
            onToggleSavePost = { postId ->
                savedPostIds = store.toggleSavePost(postId)
            },
            onCreatePostClick = { createPostTargetChannel = channel },
            onDismiss = { selectedChannelDetail = null }
        )
    }

    // Facebook-Style Comments Bottom Sheet
    activeCommentsPost?.let { post ->
        val comments = post.initialComments + (customCommentsByPost[post.postId] ?: emptyList())
        ChannelCommentsSheet(
            post = post,
            comments = comments,
            isPostLoved = lovedPostIds.contains(post.postId),
            lovedCommentIds = lovedCommentIds,
            currentUser = currentUser,
            onToggleLovePost = {
                lovedPostIds = store.toggleLovePost(post.postId)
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
                    isOwnedByMe = true
                )
                customChannels = store.addCustomChannel(newChannel)
                followedChannelIds = store.getFollowedChannelIds()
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
                createPostTargetChannel = null
            },
            onDismiss = { createPostTargetChannel = null }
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

@Composable
private fun ChannelDirectoryCard(
    channel: MarketChannel,
    isFollowed: Boolean,
    onToggleFollow: () -> Unit,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .width(172.dp)
            .testTag("channel_directory_card_${channel.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(channel.avatarBg, channel.avatarBg.copy(alpha = 0.78f))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = channel.avatarInitial,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = channel.name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (channel.isVerified) {
                    Spacer(modifier = Modifier.width(3.dp))
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = "Verified Channel",
                        tint = GoldAccent,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = "${formatCompactCount(channel.initialFollowers + (if (isFollowed) 1 else 0))} followers",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = onToggleFollow,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isFollowed) MaterialTheme.colorScheme.secondaryContainer else EmeraldPrimary,
                    contentColor = if (isFollowed) MaterialTheme.colorScheme.onSecondaryContainer else Color.White
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 40.dp)
                    .testTag("follow_channel_button_${channel.id}")
            ) {
                Text(
                    text = if (isFollowed) "Following" else "Follow",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
