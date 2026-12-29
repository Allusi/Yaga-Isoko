package com.example.ui.screens.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.ui.theme.EmeraldPrimary
import com.example.util.rtc.CallQualityRating
import com.example.util.rtc.CallQualitySnapshot
import com.example.util.rtc.SfuParticipantTile
import io.livekit.android.renderer.SurfaceViewRenderer as LiveKitSurfaceRenderer
import io.livekit.android.room.Room
import io.livekit.android.room.track.VideoTrack as LiveKitVideoTrack
import livekit.org.webrtc.RendererCommon

@Composable
fun LiveKitVideoSurface(
    room: Room?,
    videoTrack: LiveKitVideoTrack?,
    mirror: Boolean,
    isOverlay: Boolean,
    fitContent: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (room == null || videoTrack == null) return

    key(room, videoTrack, isOverlay, fitContent) {
        var attachedTrack by remember { mutableStateOf<LiveKitVideoTrack?>(null) }
        var rendererRef by remember { mutableStateOf<LiveKitSurfaceRenderer?>(null) }

        DisposableEffect(videoTrack, rendererRef) {
            val renderer = rendererRef
            if (renderer != null && attachedTrack !== videoTrack) {
                try {
                    attachedTrack?.removeRenderer(renderer)
                    videoTrack.addRenderer(renderer)
                    attachedTrack = videoTrack
                } catch (_: Throwable) {
                }
            }
            onDispose {
                val r = rendererRef
                if (r != null) {
                    try {
                        attachedTrack?.removeRenderer(r)
                    } catch (_: Throwable) {
                    }
                }
                attachedTrack = null
            }
        }

        AndroidView(
            factory = { ctx ->
                LiveKitSurfaceRenderer(ctx).apply {
                    room.initVideoRenderer(this)
                    setScalingType(
                        if (fitContent) {
                            RendererCommon.ScalingType.SCALE_ASPECT_FIT
                        } else {
                            RendererCommon.ScalingType.SCALE_ASPECT_FILL
                        }
                    )
                    setEnableHardwareScaler(true)
                    setZOrderMediaOverlay(isOverlay)
                    setMirror(mirror)
                    rendererRef = this
                }
            },
            update = { renderer ->
                renderer.setMirror(mirror)
            },
            onRelease = { renderer ->
                try {
                    attachedTrack?.removeRenderer(renderer)
                } catch (_: Throwable) {
                }
                attachedTrack = null
                try {
                    renderer.clearImage()
                    renderer.release()
                } catch (_: Throwable) {
                }
                rendererRef = null
            },
            modifier = modifier
        )
    }
}

@Composable
fun SfuGroupCallStage(
    room: Room?,
    participants: List<SfuParticipantTile>,
    isScreenSharingLocal: Boolean,
    isGridLayout: Boolean,
    callTitle: String,
    provisionWarning: String?,
    onStopLocalScreenShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeScreenTile = remember(participants) {
        participants.firstOrNull { !it.isLocal && it.screenShareTrack != null }
            ?: participants.firstOrNull { it.screenShareTrack != null }
    }
    val speakingOrPrimaryTile = remember(participants) {
        participants.firstOrNull { !it.isLocal && it.isSpeaking }
            ?: participants.firstOrNull { !it.isLocal && it.cameraTrack != null }
            ?: participants.firstOrNull { !it.isLocal }
            ?: participants.firstOrNull()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF090E0C))
    ) {
        when {
            activeScreenTile != null && activeScreenTile.screenShareTrack != null -> {
                // Screen-share primary stage (SCALE_ASPECT_FIT preserves readable UI/text)
                Box(modifier = Modifier.fillMaxSize()) {
                    LiveKitVideoSurface(
                        room = room,
                        videoTrack = activeScreenTile.screenShareTrack,
                        mirror = false,
                        isOverlay = false,
                        fitContent = true,
                        modifier = Modifier.fillMaxSize()
                    )

                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .padding(top = 82.dp, start = 16.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.7f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.ScreenShare,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (activeScreenTile.isLocal) "You are sharing screen" else "${activeScreenTile.displayName} is sharing screen",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // Bottom camera thumbnail strip alongside screen share
                    val cameraTiles = participants.filter { it.cameraTrack != null || !it.isLocal }
                    if (cameraTiles.isNotEmpty()) {
                        LazyRow(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(bottom = 148.dp, start = 12.dp, end = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(cameraTiles, key = { it.identity }) { tile ->
                                SfuParticipantThumbnailCard(
                                    room = room,
                                    tile = tile,
                                    isOverlay = true,
                                    modifier = Modifier.size(width = 104.dp, height = 136.dp)
                                )
                            }
                        }
                    }
                }
            }

            isScreenSharingLocal -> {
                // Local screen sharing active before remote tiles confirm
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = CircleShape,
                        color = EmeraldPrimary.copy(alpha = 0.18f),
                        modifier = Modifier.size(84.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.ScreenShare,
                                contentDescription = "Screen Share Active",
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Your screen is being shared",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Camera feed automatically downshifted to keep call audio & display crisp.",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = onStopLocalScreenShare,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("sfu_stop_screen_share_banner_btn")
                    ) {
                        Text(stringResource(R.string.call_stop_share))
                    }
                }
            }

            participants.isEmpty() -> {
                // Connecting / Waiting room state for LiveKit SFU
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(28.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = EmeraldPrimary, modifier = Modifier.size(40.dp))
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = callTitle,
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = provisionWarning ?: "Joining SFU group room...",
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 13.sp
                    )
                }
            }

            isGridLayout && participants.size >= 2 -> {
                // Adaptive 2-column grid for 3-8 peers
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(top = 82.dp, bottom = 148.dp, start = 12.dp, end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(participants, key = { it.identity }) { tile ->
                        SfuParticipantThumbnailCard(
                            room = room,
                            tile = tile,
                            isOverlay = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(210.dp)
                        )
                    }
                }
            }

            else -> {
                // Active speaker spotlight + scrollable thumbnail strip
                Box(modifier = Modifier.fillMaxSize()) {
                    val primary = speakingOrPrimaryTile
                    if (primary != null) {
                        SfuParticipantThumbnailCard(
                            room = room,
                            tile = primary,
                            isOverlay = false,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    val stripPeers = participants.filter { it.identity != primary?.identity }
                    if (stripPeers.isNotEmpty()) {
                        LazyRow(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(bottom = 148.dp, start = 12.dp, end = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(stripPeers, key = { it.identity }) { tile ->
                                SfuParticipantThumbnailCard(
                                    room = room,
                                    tile = tile,
                                    isOverlay = true,
                                    modifier = Modifier.size(width = 108.dp, height = 144.dp)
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
private fun SfuParticipantThumbnailCard(
    room: Room?,
    tile: SfuParticipantTile,
    isOverlay: Boolean,
    modifier: Modifier = Modifier
) {
    val borderColor = if (tile.isSpeaking) EmeraldPrimary else Color.White.copy(alpha = 0.16f)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF11201A),
        border = BorderStroke(if (tile.isSpeaking) 2.dp else 1.dp, borderColor),
        modifier = modifier
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (tile.isCameraEnabled && tile.cameraTrack != null) {
                LiveKitVideoSurface(
                    room = room,
                    videoTrack = tile.cameraTrack,
                    mirror = tile.isLocal,
                    isOverlay = isOverlay,
                    fitContent = false,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1A3429)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tile.displayName.firstOrNull()?.uppercase() ?: "Y",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (tile.isLocal) "You" else tile.displayName,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (tile.isMuted) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.MicOff,
                        contentDescription = "Muted",
                        tint = Color(0xFFEF4444),
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallDiagnosticsBottomSheet(
    snapshot: CallQualitySnapshot,
    provisionWarning: String?,
    onForceIceRestart: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF101916),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.call_diagnostics_title),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                val badgeColor = when (snapshot.rating) {
                    CallQualityRating.EXCELLENT, CallQualityRating.GOOD -> Color(0xFF22C55E)
                    CallQualityRating.FAIR -> Color(0xFFF59E0B)
                    CallQualityRating.POOR -> Color(0xFFEF4444)
                    CallQualityRating.CONNECTING -> Color(0xFF94A3B8)
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = badgeColor.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = snapshot.rating.label.uppercase(),
                        color = badgeColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (!provisionWarning.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f))
                ) {
                    Text(
                        text = provisionWarning,
                        color = Color(0xFFFDE68A),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            DiagnosticRow("Topology", "${snapshot.topologyMode.wireName} • ${snapshot.targetProfileLabel}")
            DiagnosticRow("ICE Route / Relay", "${snapshot.iceRouteType.label} (${snapshot.turnProvider})")
            DiagnosticRow("RTT / Jitter", "${snapshot.rttMs} ms • ${"%.1f".format(snapshot.jitterMs)} ms jitter")
            DiagnosticRow("Packet Loss", "${"%.2f".format(snapshot.packetLossPct)}% • Audio conceal ${"%.1f".format(snapshot.audioConcealmentPct)}%")
            DiagnosticRow("Send Video", "${snapshot.txResolution} @ ${snapshot.txFps}fps • ${snapshot.txBitrateKbps} kbps")
            DiagnosticRow("Receive Video", "${snapshot.rxResolution} @ ${snapshot.rxFps}fps • ${snapshot.rxBitrateKbps} kbps")
            DiagnosticRow("Video Codec", "${snapshot.activeVideoCodec} (${if (snapshot.isHardwareEncoder) "Hardware" else "Software"})")
            DiagnosticRow("Audio Codec", "${snapshot.activeAudioCodec} (FEC + DTX)")
            DiagnosticRow("Quality Limiter", snapshot.qualityLimitationReason)
            DiagnosticRow(
                "Device Health",
                "Thermal: ${snapshot.thermalStatusLabel} • Mem: ${snapshot.memoryPssMb} MB" +
                    if (snapshot.batteryPct >= 0) " • Batt: ${snapshot.batteryPct}%" else ""
            )

            Button(
                onClick = onForceIceRestart,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("force_ice_restart_button")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.call_force_ice_restart))
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp)
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
