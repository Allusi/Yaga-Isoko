package com.example.ui.screens.updates

import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.entity.StoryEntity
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

// Data Class for interactive public channels
data class MarketChannel(
    val id: String,
    val name: String,
    val description: String,
    val initialFollowers: Int,
    val category: String,
    val avatarInitial: String,
    val avatarBg: Color,
    val posts: List<ChannelPost>
)

data class ChannelPost(
    val postId: String,
    val author: String,
    val text: String,
    val timeAgo: String,
    val likes: Int
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdatesScreen(
    stories: List<StoryEntity>,
    onOpenStory: (StoryEntity) -> Unit,
    onCreateStory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val myStory = stories.firstOrNull { it.isMyStory }
    val friendStories = stories.filter { !it.isMyStory }

    var selectedTab by rememberSaveable { mutableStateOf(0) } // 0: Status Updates, 1: Channels
    var selectedChannelDetail by remember { mutableStateOf<MarketChannel?>(null) }

    // Followed channels state (persisted locally during the session)
    var followedChannelIds by rememberSaveable { mutableStateOf(setOf("chan_isoko_official")) }

    // Prepopulated Channels data
    val channels = remember {
        listOf(
            MarketChannel(
                id = "chan_isoko_official",
                name = "Yaga Isoko Official",
                description = "The official announcement broadcast for Yaga Isoko. Get the latest app features, regional trade updates, safety tips, and promotions.",
                initialFollowers = 14205,
                category = "App Updates",
                avatarInitial = "YI",
                avatarBg = EmeraldPrimary,
                posts = listOf(
                    ChannelPost(
                        "p1",
                        "Yaga Isoko Official",
                        "🚀 Version 2.4 is officially Live! We have upgraded the updates feed to include official public Channels, dynamic notifications, and a fresh UI layout. Let us know your feedback on Isoko Chat!",
                        "1 hour ago",
                        412
                    ),
                    ChannelPost(
                        "p2",
                        "Yaga Isoko Official",
                        "🛡️ Trading Safe Tip: Always verify the seller credentials in the Isoko marketplace. Look for the 'Verified' badge and prefer physical handovers in busy local markets.",
                        "Yesterday",
                        187
                    )
                )
            ),
            MarketChannel(
                id = "chan_bu_agri",
                name = "Bujumbura Agri-Trade",
                description = "Daily crop prices, fresh farm harvest announcements, and wholesale transportation updates directly connecting rural farmers with Bujumbura traders.",
                initialFollowers = 8410,
                category = "Agriculture",
                avatarInitial = "BA",
                avatarBg = Color(0xFF4CAF50),
                posts = listOf(
                    ChannelPost(
                        "p3",
                        "Bujumbura Agri-Trade",
                        "🥑 Sweet Kayanza Avocados are arriving in bulk at Cotebu Market tomorrow! Direct contact details of farmers are posted on Isoko Listings.",
                        "3 hours ago",
                        94
                    ),
                    ChannelPost(
                        "p4",
                        "Bujumbura Agri-Trade",
                        "🌾 Grain Market Report: Beans have seen a slight price drop in Gitega markets (now 2100 BIF/kg) due to the excellent harvesting season.",
                        "2 days ago",
                        122
                    )
                )
            ),
            MarketChannel(
                id = "chan_gitega_crafts",
                name = "Gitega Artisanal Crafts",
                description = "Showcase of exquisite handcrafted items from Gitega Province, including traditional Agaseke baskets, handwoven carpets, and custom pottery.",
                initialFollowers = 3120,
                category = "Handmade & Crafts",
                avatarInitial = "GC",
                avatarBg = Color(0xFFFF9800),
                posts = listOf(
                    ChannelPost(
                        "p5",
                        "Gitega Artisanal Crafts",
                        "✨ Introducing our new hand-carved drum replicas, perfectly polished and tuned. Ideal for cultural gifts or home decor. Check out the listing on Isoko!",
                        "5 hours ago",
                        43
                    )
                )
            )
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Updates", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = EmeraldDark)
                        Text("24h Expiring Status & Broadcast Channels", fontSize = 11.sp, color = TextSecondaryLight)
                    }
                },
                actions = {
                    if (selectedTab == 0) {
                        IconButton(onClick = onCreateStory, modifier = Modifier.testTag("add_story_top_action")) {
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
            // Modern Material 3 TabRow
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
                    text = { Text("Status Feed", fontWeight = FontWeight.Bold, fontSize = 14.sp) },
                    icon = { Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    selectedContentColor = EmeraldPrimary,
                    unselectedContentColor = TextSecondaryLight
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Public Channels", fontWeight = FontWeight.Bold, fontSize = 14.sp) },
                    icon = { Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    selectedContentColor = GoldAccent,
                    unselectedContentColor = TextSecondaryLight
                )
            }

            if (selectedTab == 0) {
                // STATUS UPDATES TAB
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 80.dp)
                ) {
                    // Horizontal Stories Row
                    item {
                        Column(modifier = Modifier.padding(vertical = 12.dp)) {
                            Text(
                                text = "Recent Status Updates",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )

                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                // My Story item
                                item {
                                    MyStoryCircle(
                                        myStory = myStory,
                                        onOpen = { myStory?.let { onOpenStory(it) } ?: onCreateStory() },
                                        onCreate = onCreateStory
                                    )
                                }

                                // Friends Stories
                                items(friendStories, key = { it.storyId }) { story ->
                                    StoryCircle(
                                        story = story,
                                        onClick = { onOpenStory(story) }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    }

                    // Feed section
                    item {
                        Text(
                            text = "Daily Marketplace Log",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }

                    if (stories.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "No active statuses at this time.",
                                    color = TextSecondaryLight,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    } else {
                        items(stories, key = { "feed_${it.storyId}" }) { story ->
                            FeedCard(story = story, onOpen = { onOpenStory(story) })
                        }
                    }
                }
            } else {
                // CHANNELS TAB
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 12.dp, horizontal = 16.dp)
                ) {
                    item {
                        Text(
                            text = "Featured Broadcast Channels",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                    }

                    items(channels, key = { it.id }) { channel ->
                        val isFollowed = followedChannelIds.contains(channel.id)
                        ChannelCard(
                            channel = channel,
                            isFollowed = isFollowed,
                            onToggleFollow = {
                                followedChannelIds = if (isFollowed) {
                                    followedChannelIds - channel.id
                                } else {
                                    followedChannelIds + channel.id
                                }
                            },
                            onClick = { selectedChannelDetail = channel }
                        )
                    }
                }
            }
        }
    }

    // Interactive Channel Details Dialog Overlay
    selectedChannelDetail?.let { channel ->
        val isFollowed = followedChannelIds.contains(channel.id)
        ChannelDetailsDialog(
            channel = channel,
            isFollowed = isFollowed,
            onToggleFollow = {
                followedChannelIds = if (isFollowed) {
                    followedChannelIds - channel.id
                } else {
                    followedChannelIds + channel.id
                }
            },
            onDismiss = { selectedChannelDetail = null }
        )
    }
}

@Composable
fun ChannelCard(
    channel: MarketChannel,
    isFollowed: Boolean,
    onToggleFollow: () -> Unit,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(channel.avatarBg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = channel.avatarInitial,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = channel.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        Icons.Default.Verified,
                        contentDescription = "Verified Channel",
                        tint = GoldAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = "${channel.initialFollowers + (if (isFollowed) 1 else 0)} followers • ${channel.category}",
                    fontSize = 11.sp,
                    color = TextSecondaryLight
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = channel.description,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Button(
                onClick = onToggleFollow,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isFollowed) MaterialTheme.colorScheme.secondaryContainer else EmeraldPrimary,
                    contentColor = if (isFollowed) MaterialTheme.colorScheme.onSecondaryContainer else Color.White
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 1.dp)
            ) {
                Text(
                    text = if (isFollowed) "Following" else "Follow",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelDetailsDialog(
    channel: MarketChannel,
    isFollowed: Boolean,
    onToggleFollow: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            // Channel Info Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(channel.avatarBg),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = channel.avatarInitial,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = channel.name,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            Icons.Default.Verified,
                            contentDescription = "Verified Channel",
                            tint = GoldAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Text(
                        text = "${channel.initialFollowers + (if (isFollowed) 1 else 0)} followers • ${channel.category}",
                        fontSize = 12.sp,
                        color = TextSecondaryLight
                    )
                }

                Button(
                    onClick = onToggleFollow,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isFollowed) MaterialTheme.colorScheme.secondaryContainer else EmeraldPrimary,
                        contentColor = if (isFollowed) MaterialTheme.colorScheme.onSecondaryContainer else Color.White
                    ),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text(if (isFollowed) "Following" else "Follow", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Channel Description Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Text(
                    text = channel.description,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Recent Broadcasts",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            // Post feed inside dialog
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(channel.posts, key = { it.postId }) { post ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = post.author,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = EmeraldPrimary
                                )
                                Text(
                                    text = post.timeAgo,
                                    fontSize = 10.sp,
                                    color = TextSecondaryLight
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = post.text,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Favorite,
                                    contentDescription = "Likes",
                                    tint = Color.Red,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${post.likes}",
                                    fontSize = 11.sp,
                                    color = TextSecondaryLight
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(30.dp))
        }
    }
}

@Composable
fun MyStoryCircle(
    myStory: StoryEntity?,
    onOpen: () -> Unit,
    onCreate: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onOpen() }
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .border(
                        width = if (myStory != null) 3.dp else 0.dp,
                        color = GoldAccent,
                        shape = CircleShape
                    )
                    .padding(3.dp)
                    .background(EmeraldPrimary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("You", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }

            Surface(
                shape = CircleShape,
                color = EmeraldLight,
                modifier = Modifier
                    .size(22.dp)
                    .clickable { onCreate() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(text = "My Status", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
fun StoryCircle(
    story: StoryEntity,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable { onClick() }
            .testTag("story_circle_${story.storyId}")
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .border(
                    width = 3.dp,
                    color = EmeraldPrimary,
                    shape = CircleShape
                )
                .padding(3.dp)
                .background(EmeraldDark, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = story.userName.take(1).uppercase(),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            )
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = story.userName.split(" ").firstOrNull() ?: "",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
fun FeedCard(
    story: StoryEntity,
    onOpen: () -> Unit
) {
    val formatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val timeStr = remember(story.timestamp) { formatter.format(Date(story.timestamp)) }

    Card(
        onClick = onOpen,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = EmeraldPrimary,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(story.userName.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column {
                    Text(story.userName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                    Text("Posted at $timeStr • 24h Expiring", fontSize = 11.sp, color = TextSecondaryLight)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = story.caption,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.RemoveRedEye, contentDescription = null, tint = TextSecondaryLight, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("${story.viewsCount} views", fontSize = 12.sp, color = TextSecondaryLight)
            }
        }
    }
}
