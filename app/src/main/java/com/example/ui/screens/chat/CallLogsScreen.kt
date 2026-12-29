package com.example.ui.screens.chat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import com.example.data.local.entity.CallLogEntity
import com.example.data.local.entity.ConversationEntity
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

private enum class CallHistoryFilter(val label: String) {
    ALL("All"),
    MISSED("Missed"),
    VIDEO("Video"),
    VOICE("Voice")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallLogsScreen(
    callLogs: List<CallLogEntity>,
    contacts: List<ConversationEntity> = emptyList(),
    onStartCall: (String, String, Boolean) -> Unit,
    onDeleteCallLog: (CallLogEntity) -> Unit = {},
    onClearCallLogs: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    var selectedFilter by remember { mutableStateOf(CallHistoryFilter.ALL) }
    var isSearchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var showNewCallSheet by remember { mutableStateOf(false) }
    var selectedLogForAction by remember { mutableStateOf<CallLogEntity?>(null) }

    val contactsByPhoneOrName = remember(contacts) {
        buildMap {
            for (c in contacts) {
                val cleanPhone = c.participantPhone.filter { it.isDigit() }
                if (cleanPhone.isNotBlank()) put(cleanPhone, c)
                put(c.participantName.lowercase(Locale.getDefault()), c)
            }
        }
    }

    val missedCount = remember(callLogs) { callLogs.count { it.direction == "MISSED" } }
    val videoCount = remember(callLogs) { callLogs.count { it.type == "VIDEO" } }
    val totalDurationMins = remember(callLogs) {
        callLogs.sumOf { maxOf(0, it.durationSeconds) } / 60
    }

    val filteredLogs = remember(callLogs, selectedFilter, searchQuery) {
        val query = searchQuery.trim().lowercase(Locale.getDefault())
        callLogs.filter { log ->
            val matchesFilter = when (selectedFilter) {
                CallHistoryFilter.ALL -> true
                CallHistoryFilter.MISSED -> log.direction == "MISSED"
                CallHistoryFilter.VIDEO -> log.type == "VIDEO"
                CallHistoryFilter.VOICE -> log.type != "VIDEO"
            }
            val matchesQuery = query.isEmpty() ||
                log.participantName.lowercase(Locale.getDefault()).contains(query) ||
                log.participantPhone.lowercase(Locale.getDefault()).contains(query)
            matchesFilter && matchesQuery
        }
    }

    val groupedLogs = remember(filteredLogs) {
        filteredLogs.groupBy { formatDateSection(it.timestamp) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Calls",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 21.sp,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = EmeraldContainer
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = EmeraldDark,
                                        modifier = Modifier.size(10.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = "HD",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = EmeraldDark
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (callLogs.isEmpty()) "Voice & Video" else "${callLogs.size} recent ${if (callLogs.size == 1) "call" else "calls"}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("call_logs_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    if (callLogs.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                isSearchVisible = !isSearchVisible
                                if (!isSearchVisible) searchQuery = ""
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("call_logs_search_button")
                        ) {
                            Icon(
                                imageVector = if (isSearchVisible) Icons.Default.Close else Icons.Default.Search,
                                contentDescription = if (isSearchVisible) "Close search" else "Search calls"
                            )
                        }
                        IconButton(
                            onClick = { showClearConfirmDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("clear_call_logs_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = "Clear History",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            if (contacts.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { showNewCallSheet = true },
                    containerColor = EmeraldPrimary,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    icon = {
                        Icon(
                            imageVector = Icons.Default.AddIcCall,
                            contentDescription = "New call"
                        )
                    },
                    text = {
                        Text(
                            text = "New Call",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    },
                    modifier = Modifier
                        .navigationBarsPadding()
                        .testTag("new_call_fab")
                )
            }
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Collapsible Search Input
            AnimatedVisibility(
                visible = isSearchVisible,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search name or phone number...") },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("call_logs_search_input")
                )
            }

            if (callLogs.isNotEmpty()) {
                // Summary metrics strip
                CallSummaryBanner(
                    totalCalls = callLogs.size,
                    missedCount = missedCount,
                    videoCount = videoCount,
                    totalMinutes = totalDurationMins,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )

                // Filter Chips Row
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(CallHistoryFilter.entries) { filter ->
                        val isSelected = selectedFilter == filter
                        val chipLabel = if (filter == CallHistoryFilter.MISSED && missedCount > 0) {
                            "${filter.label} ($missedCount)"
                        } else {
                            filter.label
                        }
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedFilter = filter },
                            label = {
                                Text(
                                    text = chipLabel,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 13.sp
                                )
                            },
                            leadingIcon = {
                                val icon = when (filter) {
                                    CallHistoryFilter.ALL -> Icons.Default.History
                                    CallHistoryFilter.MISSED -> Icons.Default.CallMissed
                                    CallHistoryFilter.VIDEO -> Icons.Default.Videocam
                                    CallHistoryFilter.VOICE -> Icons.Default.Call
                                }
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldContainer,
                                selectedLabelColor = EmeraldDark,
                                selectedLeadingIconColor = EmeraldDark
                            ),
                            modifier = Modifier.testTag("call_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }

            if (callLogs.isEmpty()) {
                EmptyCallsState(
                    hasContacts = contacts.isNotEmpty(),
                    onStartNewCall = { showNewCallSheet = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            } else if (filteredLogs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.SearchOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "No matching calls",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Try a different filter or search term.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (selectedFilter != CallHistoryFilter.ALL || searchQuery.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            TextButton(
                                onClick = {
                                    selectedFilter = CallHistoryFilter.ALL
                                    searchQuery = ""
                                }
                            ) {
                                Text("Show All Calls", color = EmeraldPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    groupedLogs.forEach { (dateLabel, logsInSection) ->
                        item(key = "section_$dateLabel") {
                            Text(
                                text = dateLabel,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp, start = 4.dp)
                            )
                        }
                        items(logsInSection, key = { it.callId }) { log ->
                            val cleanPhone = log.participantPhone.filter { it.isDigit() }
                            val matchedContact = contactsByPhoneOrName[cleanPhone]
                                ?: contactsByPhoneOrName[log.participantName.lowercase(Locale.getDefault())]
                            CallLogCard(
                                log = log,
                                avatarUrl = matchedContact?.participantAvatar.orEmpty(),
                                isPeerOnline = matchedContact?.isOnline ?: false,
                                onVoiceCall = { onStartCall(log.participantName, log.participantPhone, false) },
                                onVideoCall = { onStartCall(log.participantName, log.participantPhone, true) },
                                onLongClick = { selectedLogForAction = log }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.DeleteSweep,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Clear call history?", fontWeight = FontWeight.Bold) },
            text = { Text("This will remove all voice and video call records from your history.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirmDialog = false
                        onClearCallLogs()
                    },
                    modifier = Modifier.testTag("confirm_clear_call_logs")
                ) {
                    Text("Clear All", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    selectedLogForAction?.let { log ->
        AlertDialog(
            onDismissRequest = { selectedLogForAction = null },
            title = {
                Text(
                    text = log.participantName,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "${if (log.type == "VIDEO") "Video" else "Voice"} • ${formatCallTime(log.timestamp)}",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(
                        onClick = {
                            selectedLogForAction = null
                            onStartCall(log.participantName, log.participantPhone, false)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Call, contentDescription = null, tint = EmeraldPrimary)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Voice Call", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
                    }
                    TextButton(
                        onClick = {
                            selectedLogForAction = null
                            onStartCall(log.participantName, log.participantPhone, true)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = null, tint = EmeraldPrimary)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Video Call", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
                    }
                    TextButton(
                        onClick = {
                            selectedLogForAction = null
                            onDeleteCallLog(log)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Delete Entry", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedLogForAction = null }) {
                    Text("Close")
                }
            }
        )
    }

    if (showNewCallSheet) {
        NewCallBottomSheet(
            contacts = contacts,
            onStartCall = { name, phone, isVideo ->
                showNewCallSheet = false
                onStartCall(name, phone, isVideo)
            },
            onDismiss = { showNewCallSheet = false }
        )
    }
}

@Composable
private fun CallSummaryBanner(
    totalCalls: Int,
    missedCount: Int,
    videoCount: Int,
    totalMinutes: Int,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            EmeraldContainer.copy(alpha = 0.55f),
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CallStatPill(
                label = "Total",
                value = totalCalls.toString(),
                accent = EmeraldDark
            )
            VerticalDivider(modifier = Modifier.height(26.dp), color = MaterialTheme.colorScheme.outlineVariant)
            CallStatPill(
                label = "Video",
                value = videoCount.toString(),
                accent = EmeraldPrimary
            )
            VerticalDivider(modifier = Modifier.height(26.dp), color = MaterialTheme.colorScheme.outlineVariant)
            CallStatPill(
                label = "Talk Time",
                value = if (totalMinutes > 0) "${totalMinutes}m" else "<1m",
                accent = MaterialTheme.colorScheme.onSurface
            )
            VerticalDivider(modifier = Modifier.height(26.dp), color = MaterialTheme.colorScheme.outlineVariant)
            CallStatPill(
                label = "Missed",
                value = missedCount.toString(),
                accent = if (missedCount > 0) Color(0xFFDC2626) else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CallStatPill(
    label: String,
    value: String,
    accent: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            fontSize = 16.sp,
            fontWeight = FontWeight.ExtraBold,
            color = accent
        )
        Text(
            text = label,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun EmptyCallsState(
    hasContacts: Boolean,
    onStartNewCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(86.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(EmeraldContainer, EmeraldPrimary.copy(alpha = 0.22f))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PhoneInTalk,
                    contentDescription = null,
                    tint = EmeraldDark,
                    modifier = Modifier.size(40.dp)
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "No calls yet",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 19.sp,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Make crystal-clear HD voice and video calls with your contacts directly from here or any chat.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                lineHeight = 19.sp
            )
            if (hasContacts) {
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = onStartNewCall,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("empty_start_call_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.AddIcCall,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Start a Call", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CallLogCard(
    log: CallLogEntity,
    avatarUrl: String = "",
    isPeerOnline: Boolean = false,
    onVoiceCall: () -> Unit = {},
    onVideoCall: () -> Unit = {},
    onLongClick: () -> Unit = {},
    onDialBack: ((String, String, Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isMissed = log.direction == "MISSED"
    val isIncoming = log.direction == "INCOMING"
    val isVideo = log.type == "VIDEO"

    val directionIcon = when {
        isMissed -> Icons.Default.CallMissed
        isIncoming -> Icons.AutoMirrored.Filled.CallReceived
        else -> Icons.AutoMirrored.Filled.CallMade
    }

    val directionTint = when {
        isMissed -> Color(0xFFDC2626)
        isIncoming -> EmeraldPrimary
        else -> Color(0xFF0284C7)
    }

    val initial = if (log.participantName.isNotBlank()) log.participantName.first().uppercase() else "Y"

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isMissed) Color(0xFFDC2626).copy(alpha = 0.2f) else MaterialTheme.colorScheme.outlineVariant
        ),
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = {
                    if (onDialBack != null) {
                        onDialBack(log.participantName, log.participantPhone, isVideo)
                    } else if (isVideo) {
                        onVideoCall()
                    } else {
                        onVoiceCall()
                    }
                },
                onLongClick = onLongClick
            )
            .testTag("call_log_item_${log.callId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar with online indicator + call type badge
            Box(modifier = Modifier.size(50.dp)) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(EmeraldContainer, EmeraldPrimary.copy(alpha = 0.25f))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (avatarUrl.isNotBlank()) {
                        AsyncImage(
                            model = avatarUrl,
                            contentDescription = log.participantName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = initial,
                            color = EmeraldDark,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp
                        )
                    }
                }

                if (isPeerOnline) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .align(Alignment.TopEnd)
                            .clip(CircleShape)
                            .background(OnlineGreen)
                            .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .align(Alignment.BottomEnd)
                        .clip(CircleShape)
                        .background(if (isMissed) Color(0xFFFEE2E2) else EmeraldContainer)
                        .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
                        contentDescription = null,
                        tint = if (isMissed) Color(0xFFDC2626) else EmeraldDark,
                        modifier = Modifier.size(10.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Info Column
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = log.participantName,
                    fontWeight = FontWeight.Bold,
                    color = if (isMissed) Color(0xFFDC2626) else MaterialTheme.colorScheme.onSurface,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = directionIcon,
                        contentDescription = log.direction,
                        tint = directionTint,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = buildString {
                            append(if (isVideo) "HD Video" else "Voice")
                            append(" • ")
                            when {
                                isMissed -> append("Missed")
                                log.direction == "OUTGOING" && log.durationSeconds <= 0 -> append("No answer")
                                else -> append(formatDuration(log.durationSeconds))
                            }
                        },
                        fontSize = 12.sp,
                        fontWeight = if (isMissed) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isMissed) Color(0xFFDC2626).copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = formatCallTime(log.timestamp),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                )
            }

            // Dual 48dp quick-dial actions (Voice & Video)
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(
                    onClick = {
                        if (onDialBack != null) onDialBack(log.participantName, log.participantPhone, false)
                        else onVoiceCall()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("quick_dial_voice_${log.callId}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(EmeraldContainer.copy(alpha = 0.75f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Call,
                            contentDescription = "Voice call ${log.participantName}",
                            tint = EmeraldDark,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                IconButton(
                    onClick = {
                        if (onDialBack != null) onDialBack(log.participantName, log.participantPhone, true)
                        else onVideoCall()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("quick_dial_${log.callId}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(EmeraldPrimary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Videocam,
                            contentDescription = "Video call ${log.participantName}",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewCallBottomSheet(
    contacts: List<ConversationEntity>,
    onStartCall: (String, String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filteredContacts = remember(contacts, query) {
        val q = query.trim().lowercase(Locale.getDefault())
        if (q.isEmpty()) contacts
        else contacts.filter {
            it.participantName.lowercase(Locale.getDefault()).contains(q) ||
                it.participantPhone.lowercase(Locale.getDefault()).contains(q)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Start a New Call",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Choose a contact for an encrypted HD voice or video call.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (contacts.size > 4) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Filter contacts...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredContacts, key = { it.conversationId }) { contact ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                if (contact.participantAvatar.isNotBlank()) {
                                    AsyncImage(
                                        model = contact.participantAvatar,
                                        contentDescription = contact.participantName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Text(
                                        text = contact.participantName.firstOrNull()?.uppercase() ?: "Y",
                                        color = EmeraldDark,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = contact.participantName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (contact.isOnline) "Online" else contact.participantPhone,
                                    fontSize = 12.sp,
                                    color = if (contact.isOnline) OnlineGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = {
                                    onStartCall(contact.participantName, contact.participantPhone, false)
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Call,
                                    contentDescription = "Voice call ${contact.participantName}",
                                    tint = EmeraldDark
                                )
                            }
                            IconButton(
                                onClick = {
                                    onStartCall(contact.participantName, contact.participantPhone, true)
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Videocam,
                                    contentDescription = "Video call ${contact.participantName}",
                                    tint = EmeraldPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatDateSection(timestamp: Long): String {
    val cal = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = timestamp }
    val sameYear = cal.get(Calendar.YEAR) == target.get(Calendar.YEAR)
    val dayDiff = cal.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR)
    return when {
        sameYear && dayDiff == 0 -> "Today"
        sameYear && dayDiff == 1 -> "Yesterday"
        else -> SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(timestamp))
    }
}

private fun formatCallTime(timestamp: Long): String {
    val sdf = SimpleDateFormat("h:mm a", Locale.getDefault())
    return sdf.format(Date(timestamp))
}

private fun formatDuration(seconds: Int): String {
    if (seconds <= 0) return "0s"
    val mins = seconds / 60
    val secs = seconds % 60
    return if (mins > 0) "${mins}m ${secs}s" else "${secs}s"
}
