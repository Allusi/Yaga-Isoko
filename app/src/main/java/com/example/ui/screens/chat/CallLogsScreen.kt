package com.example.ui.screens.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.CallLogEntity
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallLogsScreen(
    callLogs: List<CallLogEntity>,
    onStartCall: (String, String, Boolean) -> Unit,
    onClearCallLogs: () -> Unit,
    onTriggerSimulatedIncomingCall: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Call History", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = EmeraldDark)
                        Text("Voice & Video Logs", fontSize = 12.sp, color = TextSecondaryLight)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("call_logs_back_button")) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (callLogs.isNotEmpty()) {
                        IconButton(onClick = onClearCallLogs, modifier = Modifier.testTag("clear_call_logs_button")) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Clear History", tint = Color.Red.copy(alpha = 0.8f))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Simulator Quick Action Card
            Card(
                colors = CardDefaults.cardColors(containerColor = EmeraldContainer),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Test WebRTC calling features!",
                            fontWeight = FontWeight.Bold,
                            color = EmeraldDark,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Simulate an incoming WebRTC voice/video call.",
                            color = EmeraldDark.copy(alpha = 0.8f),
                            fontSize = 11.sp
                        )
                    }
                    Button(
                        onClick = onTriggerSimulatedIncomingCall,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("simulate_incoming_call_button")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Simulate", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (callLogs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(EmeraldContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.PhoneCallback, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(36.dp))
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("No call history yet", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimaryLight)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Start a secure WebRTC voice or video call from any chat conversation, or tap 'Simulate' above to test the system!",
                            fontSize = 12.sp,
                            color = TextSecondaryLight,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(callLogs, key = { it.callId }) { log ->
                        CallLogCard(
                            log = log,
                            onDialBack = { name, phone, isVideo -> onStartCall(name, phone, isVideo) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CallLogCard(
    log: CallLogEntity,
    onDialBack: (String, String, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val isMissed = log.direction == "MISSED"
    val isIncoming = log.direction == "INCOMING"
    val isVideo = log.type == "VIDEO"

    val directionIcon = when {
        isMissed -> Icons.Default.CallMissed
        isIncoming -> Icons.AutoMirrored.Filled.CallReceived
        else -> Icons.Default.CallMade
    }

    val directionTint = when {
        isMissed -> Color.Red
        isIncoming -> EmeraldPrimary
        else -> Color(0xFF1E88E5)
    }

    val initial = if (log.participantName.isNotBlank()) log.participantName.first().uppercase() else "F"

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable { onDialBack(log.participantName, log.participantPhone, isVideo) }
            .testTag("call_log_item_${log.callId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar with Initial
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(EmeraldContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initial,
                    color = EmeraldDark,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Info Column
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = log.participantName,
                    fontWeight = FontWeight.Bold,
                    color = if (isMissed) Color.Red else TextPrimaryLight,
                    fontSize = 15.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = directionIcon,
                        contentDescription = log.direction,
                        tint = directionTint,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = buildString {
                            append(if (isVideo) "Video call" else "Voice call")
                            append(" • ")
                            when {
                                isMissed -> append("Missed")
                                log.direction == "OUTGOING" && log.durationSeconds <= 0 -> append("No answer")
                                else -> append(formatDuration(log.durationSeconds))
                            }
                        },
                        fontSize = 12.sp,
                        color = TextSecondaryLight
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = formatCallTime(log.timestamp),
                    fontSize = 11.sp,
                    color = TextSecondaryLight.copy(alpha = 0.8f)
                )
            }

            // Quick dial button
            IconButton(
                onClick = { onDialBack(log.participantName, log.participantPhone, isVideo) },
                modifier = Modifier.testTag("quick_dial_${log.callId}")
            ) {
                Icon(
                    imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
                    contentDescription = "Call back",
                    tint = EmeraldPrimary
                )
            }
        }
    }
}

private fun formatCallTime(timestamp: Long): String {
    val sdf = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
    return sdf.format(Date(timestamp))
}

private fun formatDuration(seconds: Int): String {
    if (seconds <= 0) return "0s"
    val mins = seconds / 60
    val secs = seconds % 60
    return if (mins > 0) "${mins}m ${secs}s" else "${secs}s"
}
