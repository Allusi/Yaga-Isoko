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
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.entity.StoryEntity
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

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

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Updates", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = EmeraldDark)
                        Text("24h Expiring Status & News Feed", fontSize = 11.sp, color = TextSecondaryLight)
                    }
                },
                actions = {
                    IconButton(onClick = onCreateStory, modifier = Modifier.testTag("add_story_top_action")) {
                        Icon(Icons.Default.AddCircle, contentDescription = "New Status", tint = EmeraldPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onCreateStory,
                containerColor = EmeraldPrimary,
                contentColor = Color.White,
                modifier = Modifier.testTag("create_status_fab")
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = "Add Status")
            }
        },
        modifier = modifier
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            // Horizontal Stories Row
            item {
                Column(modifier = Modifier.padding(vertical = 12.dp)) {
                    Text(
                        text = "Status Updates",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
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

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            }

            // Updates / News Feed Section
            item {
                Text(
                    text = "Recent Updates & Channels",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            // Feed Items
            items(stories, key = { "feed_${it.storyId}" }) { story ->
                FeedCard(story = story, onOpen = { onOpenStory(story) })
            }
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
        Text(text = "My Status", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
        Text(text = story.userName.split(" ").firstOrNull() ?: "", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                        Text(story.userName.take(1), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column {
                    Text(story.userName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("Posted at $timeStr • 24h Expiring", fontSize = 11.sp, color = TextSecondaryLight)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = story.caption,
                fontSize = 14.sp,
                lineHeight = 20.sp
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.RemoveRedEye, contentDescription = null, tint = TextSecondaryLight, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("${story.viewsCount} views", fontSize = 12.sp, color = TextSecondaryLight)
            }
        }
    }
}
