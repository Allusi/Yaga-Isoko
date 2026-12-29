package com.example.ui.screens.chat

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.widget.Toast
import com.example.R
import com.example.util.WhatsAppRingtonePlayer
import com.example.util.rtc.CallQualityRating
import com.example.util.rtc.CallQualitySnapshot
import com.example.util.rtc.CallTopologyMode
import com.example.util.rtc.SfuParticipantTile
import io.livekit.android.room.Room
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.data.local.entity.CallLogEntity
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.webrtc.EglBase
import org.webrtc.PeerConnection
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import kotlin.math.roundToInt

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun ActiveCallScreen(
    call: CallLogEntity,
    onAcceptCall: () -> Unit,
    onEndCall: () -> Unit,
    remoteVideoFrame: String? = null,
    localVideoTrack: VideoTrack? = null,
    remoteVideoTrack: VideoTrack? = null,
    eglBaseContext: EglBase.Context? = null,
    isFrontCamera: Boolean = true,
    iceConnectionState: PeerConnection.IceConnectionState = PeerConnection.IceConnectionState.NEW,
    isRemoteCameraOn: Boolean = true,
    isRemoteMuted: Boolean = false,
    topologyMode: CallTopologyMode = CallTopologyMode.DIRECT_P2P,
    isGroupCall: Boolean = false,
    sfuRoom: Room? = null,
    sfuParticipants: List<SfuParticipantTile> = emptyList(),
    isScreenSharing: Boolean = false,
    callQualitySnapshot: CallQualitySnapshot = CallQualitySnapshot(),
    provisionWarning: String? = null,
    incomingReactions: Flow<String> = emptyFlow(),
    onPermissionsUpdated: (cameraGranted: Boolean, audioGranted: Boolean) -> Unit = { _, _ -> },
    onToggleMuteSignal: (Boolean) -> Unit = {},
    onToggleSpeakerSignal: (Boolean) -> Unit = {},
    onToggleCameraSignal: (Boolean) -> Unit = {},
    onFlipCameraSignal: () -> Unit = {},
    onSendReactionSignal: (String) -> Unit = {},
    onStartScreenShare: (Intent) -> Unit = {},
    onStopScreenShare: () -> Unit = {},
    onRemoteViewportChanged: (widthPx: Int, heightPx: Int, isPiP: Boolean, isVisible: Boolean) -> Unit = { _, _, _, _ -> },
    onForceIceRestart: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isVideo = call.type == "VIDEO"

    // Interaction states
    var isMuted by remember(call.callId) { mutableStateOf(false) }
    var isSpeakerOn by remember(call.callId) { mutableStateOf(true) }
    var isCameraOn by remember(call.callId) { mutableStateOf(isVideo) }
    var lensFacing by remember(call.callId) { mutableIntStateOf(if (isFrontCamera) 0 else 1) }
    var isSwapped by remember(call.callId) { mutableStateOf(false) }
    var activeFilter by remember(call.callId) { mutableStateOf("NONE") }
    var showControls by remember { mutableStateOf(true) }
    var activeStatusMessage by remember { mutableStateOf<String?>(null) }
    var layoutMode by remember { mutableStateOf(CallLayoutMode.PIP) }
    var isRingLightOn by remember { mutableStateOf(false) }
    var showReactionsBar by remember { mutableStateOf(false) }
    var showQuickMessagesSheet by remember { mutableStateOf(false) }
    var showDiagnosticsSheet by remember { mutableStateOf(false) }
    var floatingReactions by remember { mutableStateOf(listOf<FloatingCallReaction>()) }

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            onStartScreenShare(data)
            activeStatusMessage = "Starting Screen Share..."
        } else {
            activeStatusMessage = "Screen share permission cancelled"
        }
    }

    val launchScreenSharePrompt = {
        val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (mgr != null) {
            screenCaptureLauncher.launch(mgr.createScreenCaptureIntent())
        } else {
            Toast.makeText(context, "Screen sharing is not supported on this device.", Toast.LENGTH_SHORT).show()
        }
    }

    // Collect incoming floating reactions from peer
    LaunchedEffect(incomingReactions, call.callId) {
        incomingReactions.collect { emoji ->
            floatingReactions = floatingReactions + FloatingCallReaction(emoji = emoji)
        }
    }

    // Periodically prune completed floating reaction animations
    LaunchedEffect(floatingReactions) {
        if (floatingReactions.isNotEmpty()) {
            delay(2400)
            val now = System.currentTimeMillis()
            floatingReactions = floatingReactions.filter { now - it.id < 2400 }
        }
    }

    // Check camera & microphone permissions
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    // Permission launcher for Camera & Microphone
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = { results ->
            val camGranted = results[Manifest.permission.CAMERA] ?: hasCameraPermission
            val micGranted = results[Manifest.permission.RECORD_AUDIO] ?: hasAudioPermission
            hasCameraPermission = camGranted
            hasAudioPermission = micGranted
            onPermissionsUpdated(camGranted, micGranted)

            if (isVideo && !camGranted) {
                isCameraOn = false
                activeStatusMessage = "Camera permission denied"
            } else if (isVideo && camGranted) {
                isCameraOn = true
            }
            if (!micGranted) {
                activeStatusMessage = "Microphone permission required for call audio"
            }
        }
    )

    // Automatically request required call permissions on launch
    LaunchedEffect(call.callId, call.type) {
        val needed = buildList {
            if (isVideo && !hasCameraPermission) add(Manifest.permission.CAMERA)
            if (!hasAudioPermission) add(Manifest.permission.RECORD_AUDIO)
        }
        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        } else {
            onPermissionsUpdated(hasCameraPermission, hasAudioPermission)
        }
    }

    val ringtonePlayer = remember { WhatsAppRingtonePlayer(context) }
    var liveDurationSeconds by remember { mutableIntStateOf(maxOf(0, call.durationSeconds)) }

    DisposableEffect(call.callId) {
        onDispose {
            try {
                ringtonePlayer.stop()
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(call.callId, isSpeakerOn) {
        onToggleSpeakerSignal(isSpeakerOn)
    }

    val isRinging = call.direction == "INCOMING" && call.durationSeconds < 0
    val isOutgoingCalling = call.direction == "OUTGOING" && call.durationSeconds < 0

    // Ringtone management & immediate offline cancellation
    LaunchedEffect(isRinging, isOutgoingCalling, call.durationSeconds) {
        if (isRinging) {
            ringtonePlayer.startIncomingRingtone()
        } else if (isOutgoingCalling) {
            if (com.example.util.NetworkAndCacheHelper.isNetworkConnected(context)) {
                ringtonePlayer.startOutgoingRingtone()
            } else {
                ringtonePlayer.stop()
                Toast.makeText(context, "No internet connection available. Call cancelled.", Toast.LENGTH_SHORT).show()
                onEndCall()
            }
        } else {
            ringtonePlayer.stop()
        }
    }

    // Call duration timer effect
    LaunchedEffect(call.durationSeconds, isRinging, isOutgoingCalling) {
        if (!isRinging && !isOutgoingCalling) {
            while (true) {
                delay(1000L)
                liveDurationSeconds++
            }
        }
    }

    // Timer to auto-hide call controls in active call mode after 5 seconds of inactivity
    LaunchedEffect(showControls, isRinging) {
        if (showControls && !isRinging && !isOutgoingCalling) {
            delay(5000)
            showControls = false
        }
    }

    // Timer to clear status message
    LaunchedEffect(activeStatusMessage) {
        if (activeStatusMessage != null) {
            delay(2000)
            activeStatusMessage = null
        }
    }

    val durationText = if (isRinging) {
        "Ringing..."
    } else if (isOutgoingCalling) {
        "Calling..."
    } else {
        val totalSecs = maxOf(0, liveDurationSeconds)
        val mins = totalSecs / 60
        val secs = totalSecs % 60
        String.format("%02d:%02d", mins, secs)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF090E0C)) // Ultra dark background for high-contrast video
    ) {
        val requestCallPermissions = {
            val toRequest = buildList {
                if (isVideo) add(Manifest.permission.CAMERA)
                add(Manifest.permission.RECORD_AUDIO)
            }.toTypedArray()
            permissionLauncher.launch(toRequest)
        }

        // VIDEO CALL CANVAS: LIVEKIT SFU GROUP/SCREEN-SHARE OR 1:1 DIRECT P2P
        val isSfuStage = topologyMode == CallTopologyMode.LIVEKIT_SFU || isGroupCall || isScreenSharing
        if (isSfuStage && call.durationSeconds >= 0) {
            SfuGroupCallStage(
                room = sfuRoom,
                participants = sfuParticipants,
                isScreenSharingLocal = isScreenSharing,
                isGridLayout = layoutMode == CallLayoutMode.SPLIT_SCREEN,
                callTitle = call.participantName,
                provisionWarning = provisionWarning,
                onStopLocalScreenShare = onStopScreenShare,
                modifier = Modifier.fillMaxSize()
            )
        } else if (isVideo && call.durationSeconds >= 0) {
            if (layoutMode == CallLayoutMode.SPLIT_SCREEN) {
                SplitScreenVideoLayout(
                    call = call,
                    localVideoTrack = localVideoTrack,
                    remoteVideoTrack = remoteVideoTrack,
                    eglBaseContext = eglBaseContext,
                    isFrontCamera = isFrontCamera,
                    isRemoteCameraOn = isRemoteCameraOn,
                    isRemoteMuted = isRemoteMuted,
                    iceConnectionState = iceConnectionState,
                    hasCameraPermission = hasCameraPermission,
                    isCameraOn = isCameraOn,
                    activeFilter = activeFilter,
                    isMuted = isMuted,
                    onRequestPermission = requestCallPermissions,
                    onRemoteViewportChanged = { w, h -> onRemoteViewportChanged(w, h, false, true) },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                if (!isSwapped) {
                    RemoteFeedView(
                        participantName = call.participantName,
                        remoteVideoTrack = remoteVideoTrack,
                        eglBaseContext = eglBaseContext,
                        isRemoteCameraOn = isRemoteCameraOn,
                        isRemoteMuted = isRemoteMuted,
                        iceConnectionState = iceConnectionState,
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { size ->
                                if (size.width > 0 && size.height > 0) {
                                    onRemoteViewportChanged(size.width, size.height, false, true)
                                }
                            }
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        LocalCameraViewContainer(
                            hasPermission = hasCameraPermission,
                            isCameraOn = isCameraOn,
                            activeFilter = activeFilter,
                            localVideoTrack = localVideoTrack,
                            eglBaseContext = eglBaseContext,
                            isFrontCamera = isFrontCamera,
                            isOverlay = false,
                            onRequestPermission = requestCallPermissions,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 16.dp, bottom = 100.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.6f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("Your Feed (Local)", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            StandardCallingBackground(
                call = call,
                isRinging = isRinging,
                durationText = durationText,
                hasCameraPermission = hasCameraPermission,
                hasAudioPermission = hasAudioPermission,
                isCameraOn = isCameraOn,
                lensFacing = lensFacing,
                activeFilter = activeFilter,
                localVideoTrack = localVideoTrack,
                eglBaseContext = eglBaseContext,
                isFrontCamera = isFrontCamera,
                onRequestPermission = requestCallPermissions
            )
        }

        // FLOATING PICTURE-IN-PICTURE (PIP) CARD (1:1 Video Calls in PiP mode)
        if (!isSfuStage && isVideo && call.durationSeconds >= 0 && layoutMode == CallLayoutMode.PIP) {
            var pipOffset by remember { mutableStateOf(IntOffset(0, 0)) }

            Box(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(top = 74.dp, start = 16.dp, end = 16.dp, bottom = 16.dp)
                    .size(116.dp, 168.dp)
                    .offset { pipOffset }
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            pipOffset = IntOffset(
                                x = (pipOffset.x + dragAmount.x).roundToInt(),
                                y = (pipOffset.y + dragAmount.y).roundToInt()
                            )
                        }
                    }
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.5.dp, EmeraldPrimary.copy(alpha = 0.85f), RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.9f))
                    .clickable { isSwapped = !isSwapped }
                    .align(Alignment.TopEnd)
                    .testTag("floating_pip_window")
            ) {
                if (!isSwapped) {
                    LocalCameraViewContainer(
                        hasPermission = hasCameraPermission,
                        isCameraOn = isCameraOn,
                        activeFilter = activeFilter,
                        localVideoTrack = localVideoTrack,
                        eglBaseContext = eglBaseContext,
                        isFrontCamera = isFrontCamera,
                        isOverlay = true,
                        onRequestPermission = requestCallPermissions,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    RemotePiPView(
                        participantName = call.participantName,
                        remoteVideoTrack = remoteVideoTrack,
                        eglBaseContext = eglBaseContext,
                        isRemoteCameraOn = isRemoteCameraOn,
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { size ->
                                if (size.width > 0 && size.height > 0) {
                                    onRemoteViewportChanged(size.width, size.height, true, true)
                                }
                            }
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapVert,
                        contentDescription = "Swap video view",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }

        // SOFT ILLUMINATION RING LIGHT BORDER
        if (isVideo && isRingLightOn && call.durationSeconds >= 0) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(24.dp, Color(0xFFFFFBEB).copy(alpha = 0.96f))
            )
        }

        // FLOATING LIVE EMOJI REACTIONS OVERLAY
        FloatingReactionOverlay(reactions = floatingReactions)

        // INVISIBLE TOUCH TO TOGGLE CONTROLS
        if (call.durationSeconds >= 0) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        onClick = { showControls = !showControls },
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    )
            )
        }

        // TOP HUD STATUS BAR
        AnimatedVisibility(
            visible = showControls || isRinging,
            enter = fadeIn() + slideInVertically(),
            exit = fadeOut() + slideOutVertically(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            TopHUDBar(
                call = call,
                durationText = durationText,
                isRinging = isRinging,
                iceConnectionState = iceConnectionState,
                callQualitySnapshot = callQualitySnapshot,
                onOpenDiagnostics = { showDiagnosticsSheet = true }
            )
        }

        // BEAUTIFUL FLOATING TRANSITIONAL MESSAGES
        AnimatedVisibility(
            visible = activeStatusMessage != null,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            activeStatusMessage?.let { msg ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = EmeraldPrimary.copy(alpha = 0.95f)),
                    shape = RoundedCornerShape(24.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = msg,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }

        // BOTTOM CALL CONTROLS BAR
        AnimatedVisibility(
            visible = showControls || isRinging,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 20.dp)
            ) {
                if (isRinging) {
                    // Incoming ringing controls
                    IncomingCallControls(
                        onEndCall = onEndCall,
                        onAcceptCall = onAcceptCall
                    )
                } else {
                    // Connected active controls
                    ActiveCallControls(
                        isVideo = isVideo,
                        isMuted = isMuted,
                        isSpeakerOn = isSpeakerOn,
                        isCameraOn = isCameraOn,
                        lensFacing = lensFacing,
                        activeFilter = activeFilter,
                        onToggleMute = {
                            isMuted = !isMuted
                            onToggleMuteSignal(isMuted)
                            activeStatusMessage = if (isMuted) "Microphone Muted" else "Microphone Unmuted"
                        },
                        onToggleSpeaker = {
                            isSpeakerOn = !isSpeakerOn
                            onToggleSpeakerSignal(isSpeakerOn)
                            activeStatusMessage = if (isSpeakerOn) "Speakerphone On" else "Earpiece Audio Mode"
                        },
                        onToggleCamera = {
                            isCameraOn = !isCameraOn
                            onToggleCameraSignal(isCameraOn)
                            activeStatusMessage = if (isCameraOn) "Camera Stream On" else "Camera Off"
                        },
                        onFlipCamera = {
                            lensFacing = if (lensFacing == 0) 1 else 0
                            onFlipCameraSignal()
                            activeStatusMessage = if (lensFacing == 0) "Front Camera Selected" else "Rear Camera Selected"
                        },
                        onSwapViews = {
                            isSwapped = !isSwapped
                        },
                        onCycleFilter = {
                            activeFilter = when (activeFilter) {
                                "NONE" -> "BEAUTY"
                                "BEAUTY" -> "WARM"
                                "WARM" -> "SEPIA"
                                "SEPIA" -> "NOIR"
                                "NOIR" -> "CYBERPUNK"
                                "CYBERPUNK" -> "NIGHT_VISION"
                                else -> "NONE"
                            }
                            val filterName = when (activeFilter) {
                                "BEAUTY" -> "Beauty Glow"
                                "WARM" -> "Warm Sunset"
                                "SEPIA" -> "Sepia"
                                "NOIR" -> "Noir"
                                "CYBERPUNK" -> "Cyberpunk"
                                "NIGHT_VISION" -> "Night Vision"
                                else -> "Natural"
                            }
                            activeStatusMessage = "Filter: $filterName"
                        },
                        layoutMode = layoutMode,
                        isRingLightOn = isRingLightOn,
                        showReactionsBar = showReactionsBar,
                        isScreenSharing = isScreenSharing,
                        onToggleScreenShare = {
                            if (isScreenSharing) {
                                onStopScreenShare()
                                activeStatusMessage = "Screen share stopped"
                            } else {
                                launchScreenSharePrompt()
                            }
                        },
                        onToggleLayoutMode = {
                            layoutMode = if (layoutMode == CallLayoutMode.PIP) CallLayoutMode.SPLIT_SCREEN else CallLayoutMode.PIP
                            activeStatusMessage = if (layoutMode == CallLayoutMode.SPLIT_SCREEN) "Grid / Split Mode" else "Spotlight / PiP Mode"
                        },
                        onToggleRingLight = {
                            isRingLightOn = !isRingLightOn
                            activeStatusMessage = if (isRingLightOn) "Face Ring Light On" else "Face Ring Light Off"
                        },
                        onToggleReactionsBar = {
                            showReactionsBar = !showReactionsBar
                        },
                        onOpenQuickMessages = {
                            showQuickMessagesSheet = true
                        },
                        onSendReaction = { emoji ->
                            val newReaction = FloatingCallReaction(emoji = emoji)
                            floatingReactions = floatingReactions + newReaction
                            onSendReactionSignal(emoji)
                            activeStatusMessage = "Sent reaction $emoji"
                        },
                        onEndCall = onEndCall
                    )
                }
            }
        }

        if (showQuickMessagesSheet) {
            QuickCallMessagesSheet(
                onSelectMessage = { msg ->
                    activeStatusMessage = msg
                    showQuickMessagesSheet = false
                },
                onDismiss = { showQuickMessagesSheet = false }
            )
        }

        if (showDiagnosticsSheet) {
            CallDiagnosticsBottomSheet(
                snapshot = callQualitySnapshot,
                provisionWarning = provisionWarning,
                onForceIceRestart = {
                    onForceIceRestart()
                    activeStatusMessage = "Reconnecting ICE..."
                },
                onDismiss = { showDiagnosticsSheet = false }
            )
        }
    }
}

@Composable
fun TopHUDBar(
    call: CallLogEntity,
    durationText: String,
    isRinging: Boolean,
    iceConnectionState: PeerConnection.IceConnectionState = PeerConnection.IceConnectionState.NEW,
    callQualitySnapshot: CallQualitySnapshot = CallQualitySnapshot(),
    onOpenDiagnostics: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isLiveConnected = iceConnectionState == PeerConnection.IceConnectionState.CONNECTED ||
        iceConnectionState == PeerConnection.IceConnectionState.COMPLETED ||
        callQualitySnapshot.topologyMode == CallTopologyMode.LIVEKIT_SFU
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 10.dp, start = 16.dp, end = 16.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF0A1410).copy(alpha = 0.78f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f, fill = false)
        ) {
            val infiniteTransition = rememberInfiniteTransition(label = "hud_pulse")
            val dotAlpha by infiniteTransition.animateFloat(
                initialValue = 0.4f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(800, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "dot_alpha"
            )
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(if (isRinging) Color(0xFFFFB300) else Color(0xFF22C55E).copy(alpha = dotAlpha))
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = call.participantName,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Text(
                    text = if (isRinging) "Incoming Call..." else durationText,
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 11.sp
                )
            }
        }

        // Interactive Signal Quality & Topology Diagnostics Pill
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!isRinging) {
                val badgeTint = when (callQualitySnapshot.rating) {
                    CallQualityRating.EXCELLENT, CallQualityRating.GOOD -> Color(0xFF86EFAC)
                    CallQualityRating.FAIR -> Color(0xFFFDE047)
                    CallQualityRating.POOR -> Color(0xFFFCA5A5)
                    CallQualityRating.CONNECTING -> Color.White.copy(alpha = 0.8f)
                }
                val modeTag = if (callQualitySnapshot.topologyMode == CallTopologyMode.LIVEKIT_SFU) "SFU" else "P2P"
                val statsSnippet = if (callQualitySnapshot.rttMs > 0) {
                    "$modeTag • ${callQualitySnapshot.rttMs}ms"
                } else if (isLiveConnected) {
                    "$modeTag • LIVE"
                } else {
                    modeTag
                }
                Surface(
                    onClick = onOpenDiagnostics,
                    shape = RoundedCornerShape(10.dp),
                    color = EmeraldDark.copy(alpha = 0.65f),
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("call_diagnostics_pill")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        NetworkSignalBars()
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = statsSnippet,
                            color = badgeTint,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = "Secure",
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = "DTLS",
                    color = EmeraldPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
fun WebRtcVideoSurface(
    videoTrack: VideoTrack?,
    eglContext: EglBase.Context,
    mirror: Boolean,
    isOverlay: Boolean,
    modifier: Modifier = Modifier
) {
    key(videoTrack, isOverlay) {
        var attachedTrack by remember { mutableStateOf<VideoTrack?>(null) }
        var rendererRef by remember { mutableStateOf<SurfaceViewRenderer?>(null) }

        DisposableEffect(videoTrack, rendererRef) {
            val renderer = rendererRef
            if (renderer != null && videoTrack != null && attachedTrack !== videoTrack) {
                attachedTrack?.removeSink(renderer)
                videoTrack.addSink(renderer)
                attachedTrack = videoTrack
            }
            onDispose {
                val currentRenderer = rendererRef
                if (currentRenderer != null) {
                    attachedTrack?.removeSink(currentRenderer)
                }
                attachedTrack = null
            }
        }

        AndroidView(
            factory = { ctx ->
                SurfaceViewRenderer(ctx).apply {
                    init(eglContext, null)
                    setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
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
                attachedTrack?.removeSink(renderer)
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
fun StandardCallingBackground(
    call: CallLogEntity,
    isRinging: Boolean,
    durationText: String,
    hasCameraPermission: Boolean,
    hasAudioPermission: Boolean = true,
    isCameraOn: Boolean,
    lensFacing: Int,
    activeFilter: String,
    localVideoTrack: VideoTrack? = null,
    eglBaseContext: EglBase.Context? = null,
    isFrontCamera: Boolean = true,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isVideo = call.type == "VIDEO"
    val isPendingAccept = call.durationSeconds < 0
    
    if (isVideo && isPendingAccept && hasCameraPermission && isCameraOn) {
        // Full screen camera on calling/ringing screen
        Box(modifier = modifier.fillMaxSize()) {
            if (eglBaseContext != null && localVideoTrack != null) {
                WebRtcVideoSurface(
                    videoTrack = localVideoTrack,
                    eglContext = eglBaseContext,
                    mirror = isFrontCamera,
                    isOverlay = false,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0E1512)))
            }
            FilterOverlay(filter = activeFilter, modifier = Modifier.fillMaxSize())
            
            // Blur / dark overlay to keep the call details visible
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
            )
        }
    }

    // Centered Info block
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp)
    ) {
        // Pulsing Circle Avatar
        val infiniteTransition = rememberInfiniteTransition(label = "pulse_background")
        val pulseScale by infiniteTransition.animateFloat(
            initialValue = 1f,
            targetValue = 1.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(1600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "pulse_scale"
        )
        val pulseAlpha by infiniteTransition.animateFloat(
            initialValue = 0.4f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = tween(1600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "pulse_alpha"
        )

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(170.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .background(EmeraldPrimary.copy(alpha = pulseAlpha))
            )

            Box(
                modifier = Modifier
                    .size(115.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF162B21)),
                contentAlignment = Alignment.Center
            ) {
                val initial = if (call.participantName.isNotBlank()) call.participantName.first().uppercase() else "Y"
                Text(
                    text = initial,
                    color = Color.White,
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        Text(
            text = call.participantName,
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 26.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = call.participantPhone,
            color = Color.White.copy(alpha = 0.5f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(if (isRinging) Color(0x30FFB300) else Color(0x20FFFFFF))
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
                contentDescription = null,
                tint = if (isRinging) Color(0xFFFFB300) else EmeraldPrimary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isRinging) {
                    if (isVideo) "Incoming Video Call..." else "Incoming Voice Call..."
                } else {
                    if (isVideo) "HD Video • $durationText" else "Voice Call • $durationText"
                },
                color = if (isRinging) Color(0xFFFFB300) else Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (!hasAudioPermission) {
            Spacer(modifier = Modifier.height(14.dp))
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFFDC2626).copy(alpha = 0.25f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.6f)),
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { onRequestPermission() }
                    .testTag("grant_mic_permission_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MicOff,
                        contentDescription = null,
                        tint = Color(0xFFFCA5A5),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Microphone blocked • Tap to enable",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
fun LocalCameraViewContainer(
    hasPermission: Boolean,
    isCameraOn: Boolean,
    activeFilter: String,
    localVideoTrack: VideoTrack? = null,
    eglBaseContext: EglBase.Context? = null,
    isFrontCamera: Boolean = true,
    isOverlay: Boolean = false,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.background(Color.Black)) {
        if (hasPermission) {
            if (isCameraOn) {
                if (eglBaseContext != null && localVideoTrack != null) {
                    WebRtcVideoSurface(
                        videoTrack = localVideoTrack,
                        eglContext = eglBaseContext,
                        mirror = isFrontCamera,
                        isOverlay = isOverlay,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF0E1512)),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = EmeraldPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Color grading filter overlays
                FilterOverlay(filter = activeFilter, modifier = Modifier.fillMaxSize())
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF111111)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.VideocamOff,
                            contentDescription = "Camera Off",
                            tint = Color.White.copy(alpha = 0.5f),
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Camera Off", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF1E2522))
                    .clickable { onRequestPermission() }
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = "Grant Camera",
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Grant Camera Access",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
fun RemoteFeedView(
    participantName: String,
    remoteVideoTrack: VideoTrack? = null,
    eglBaseContext: EglBase.Context? = null,
    isRemoteCameraOn: Boolean = true,
    isRemoteMuted: Boolean = false,
    iceConnectionState: PeerConnection.IceConnectionState = PeerConnection.IceConnectionState.NEW,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        if (isRemoteCameraOn && eglBaseContext != null && remoteVideoTrack != null) {
            // Live hardware-accelerated HD video track
            WebRtcVideoSurface(
                videoTrack = remoteVideoTrack,
                eglContext = eglBaseContext,
                mirror = false,
                isOverlay = false,
                modifier = Modifier.fillMaxSize()
            )
            if (isRemoteMuted) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 16.dp, bottom = 110.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.MicOff, contentDescription = "Muted", tint = Color(0xFFEF4444), modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("$participantName muted mic", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        } else {
            // Waiting for WebRTC remote video track or peer camera paused
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF0F1B15), Color(0xFF1E332B), Color(0xFF0D1612))
                        )
                    )
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val scaleX = size.width / 10
                    val scaleY = size.height / 15
                    for (i in 0..10) {
                        drawLine(
                            color = Color(0xFF2E7D32).copy(alpha = 0.08f),
                            start = androidx.compose.ui.geometry.Offset(i * scaleX, 0f),
                            end = androidx.compose.ui.geometry.Offset(i * scaleX, size.height),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                    for (j in 0..15) {
                        drawLine(
                            color = Color(0xFF2E7D32).copy(alpha = 0.08f),
                            start = androidx.compose.ui.geometry.Offset(0f, j * scaleY),
                            end = androidx.compose.ui.geometry.Offset(size.width, j * scaleY),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                }

                // Centered Remote Avatar & Status
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(110.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF11251E))
                            .border(2.dp, EmeraldPrimary.copy(alpha = 0.5f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        val initial = if (participantName.isNotBlank()) participantName.first().uppercase() else "F"
                        Text(
                            text = initial,
                            color = Color.White,
                            fontSize = 38.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = participantName,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    val statusLabel = when {
                        !isRemoteCameraOn -> "Camera Paused"
                        iceConnectionState == PeerConnection.IceConnectionState.FAILED -> "Reconnecting HD Video..."
                        iceConnectionState == PeerConnection.IceConnectionState.DISCONNECTED -> "Reconnecting..."
                        else -> "Connecting HD Video Stream..."
                    }
                    Text(
                        text = statusLabel,
                        color = if (!isRemoteCameraOn) Color.White.copy(alpha = 0.65f) else Color(0xFF22C55E),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Bottom Left Signal info
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.6f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.SignalCellularAlt,
                        contentDescription = null,
                        tint = Color(0xFF22C55E),
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (iceConnectionState == PeerConnection.IceConnectionState.CONNECTED ||
                            iceConnectionState == PeerConnection.IceConnectionState.COMPLETED
                        ) "HD Connected" else "Connecting...",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun RemotePiPView(
    participantName: String,
    remoteVideoTrack: VideoTrack? = null,
    eglBaseContext: EglBase.Context? = null,
    isRemoteCameraOn: Boolean = true,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.background(Color(0xFF11221B)),
        contentAlignment = Alignment.Center
    ) {
        if (isRemoteCameraOn && eglBaseContext != null && remoteVideoTrack != null) {
            WebRtcVideoSurface(
                videoTrack = remoteVideoTrack,
                eglContext = eglBaseContext,
                mirror = false,
                isOverlay = true,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF163226)),
                    contentAlignment = Alignment.Center
                ) {
                    val initial = if (participantName.isNotBlank()) participantName.first().uppercase() else "F"
                    Text(
                        text = initial,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (!isRemoteCameraOn) "Camera Off" else participantName,
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun IncomingCallControls(
    onEndCall: () -> Unit,
    onAcceptCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Decline (Red)
        Button(
            onClick = onEndCall,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
            shape = CircleShape,
            modifier = Modifier
                .size(68.dp)
                .testTag("decline_call_button")
        ) {
            Icon(
                imageVector = Icons.Default.CallEnd,
                contentDescription = "Decline",
                tint = Color.White,
                modifier = Modifier.size(30.dp)
            )
        }

        // Accept (Green)
        Button(
            onClick = onAcceptCall,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
            shape = CircleShape,
            modifier = Modifier
                .size(68.dp)
                .testTag("accept_call_button")
        ) {
            Icon(
                imageVector = Icons.Default.Call,
                contentDescription = "Accept",
                tint = Color.White,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

@Composable
fun ActiveCallControls(
    isVideo: Boolean,
    isMuted: Boolean,
    isSpeakerOn: Boolean,
    isCameraOn: Boolean,
    lensFacing: Int,
    activeFilter: String,
    layoutMode: CallLayoutMode = CallLayoutMode.PIP,
    isRingLightOn: Boolean = false,
    showReactionsBar: Boolean = false,
    isScreenSharing: Boolean = false,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit,
    onFlipCamera: () -> Unit,
    onSwapViews: () -> Unit,
    onCycleFilter: () -> Unit,
    onToggleScreenShare: () -> Unit = {},
    onToggleLayoutMode: () -> Unit = {},
    onToggleRingLight: () -> Unit = {},
    onToggleReactionsBar: () -> Unit = {},
    onOpenQuickMessages: () -> Unit = {},
    onSendReaction: (String) -> Unit = {},
    onEndCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        // Quick Reactions Bar (when toggled on)
        AnimatedVisibility(
            visible = showReactionsBar,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it })
        ) {
            QuickReactionsBar(onSendReaction = onSendReaction)
        }

        // Secondary features toolbar (screen share, layout, camera filters, reactions, quick chat)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Screen Share Toggle (supported in 1:1 -> SFU escalation & group calls)
            IconButton(
                onClick = onToggleScreenShare,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (isScreenSharing) Color(0xFFDC2626).copy(alpha = 0.8f) else Color.Transparent)
                    .testTag("toggle_screen_share_button")
            ) {
                Icon(
                    imageVector = if (isScreenSharing) Icons.Default.StopScreenShare else Icons.Default.ScreenShare,
                    contentDescription = if (isScreenSharing) "Stop Screen Share" else "Share Screen",
                    tint = if (isScreenSharing) Color.White else Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(21.dp)
                )
            }

            if (isVideo) {
                // Live Filters Toggle
                IconButton(
                    onClick = onCycleFilter,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (activeFilter != "NONE") EmeraldPrimary.copy(alpha = 0.35f) else Color.Transparent)
                        .testTag("cycle_camera_filters_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "Camera Filters",
                        tint = if (activeFilter != "NONE") Color.White else Color.White.copy(alpha = 0.75f),
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Layout Mode Toggle (PiP/Spotlight vs Split/Grid)
                IconButton(
                    onClick = onToggleLayoutMode,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (layoutMode == CallLayoutMode.SPLIT_SCREEN) EmeraldPrimary.copy(alpha = 0.35f) else Color.Transparent)
                        .testTag("toggle_layout_mode_button")
                ) {
                    Icon(
                        imageVector = if (layoutMode == CallLayoutMode.PIP) Icons.Default.ViewAgenda else Icons.Default.PictureInPicture,
                        contentDescription = "Toggle Grid/PiP",
                        tint = if (layoutMode == CallLayoutMode.SPLIT_SCREEN) Color.White else Color.White.copy(alpha = 0.75f),
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Flip Camera lens (Front/Back)
                IconButton(
                    onClick = onFlipCamera,
                    enabled = isCameraOn,
                    modifier = Modifier.size(48.dp).testTag("flip_camera_lens_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Cameraswitch,
                        contentDescription = "Flip Lens",
                        tint = if (isCameraOn) Color.White.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.25f),
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Face Ring Light (Illumination)
                IconButton(
                    onClick = onToggleRingLight,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (isRingLightOn) Color(0xFFFBBF24).copy(alpha = 0.3f) else Color.Transparent)
                        .testTag("toggle_ring_light_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Highlight,
                        contentDescription = "Face Ring Light",
                        tint = if (isRingLightOn) Color(0xFFFBBF24) else Color.White.copy(alpha = 0.75f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Live Emoji Reactions Toggle
            IconButton(
                onClick = onToggleReactionsBar,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (showReactionsBar) EmeraldPrimary.copy(alpha = 0.35f) else Color.Transparent)
                    .testTag("toggle_reactions_button")
            ) {
                Icon(
                    imageVector = Icons.Default.AddReaction,
                    contentDescription = "Reactions",
                    tint = if (showReactionsBar) Color.White else Color.White.copy(alpha = 0.75f),
                    modifier = Modifier.size(20.dp)
                )
            }

            // Quick In-Call Chat Messages
            IconButton(
                onClick = onOpenQuickMessages,
                modifier = Modifier.size(48.dp).testTag("quick_call_messages_button")
            ) {
                Icon(
                    imageVector = Icons.Default.ChatBubbleOutline,
                    contentDescription = "Quick Messages",
                    tint = Color.White.copy(alpha = 0.75f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Primary calling toolbar (Mute, Camera, End, Speaker)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Audio Mic Mute Button
            IconButton(
                onClick = onToggleMute,
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(if (isMuted) Color.White else Color.White.copy(alpha = 0.12f))
                    .testTag("mute_call_button")
            ) {
                Icon(
                    imageVector = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                    contentDescription = "Mute Microphone",
                    tint = if (isMuted) Color.Black else Color.White
                )
            }

            // Camera Toggle (Only for Video calls)
            if (isVideo) {
                IconButton(
                    onClick = onToggleCamera,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(if (!isCameraOn) Color.Red.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.12f))
                        .testTag("toggle_video_camera_button")
                ) {
                    Icon(
                        imageVector = if (isCameraOn) Icons.Default.Videocam else Icons.Default.VideocamOff,
                        contentDescription = "Camera Toggle",
                        tint = Color.White
                    )
                }
            }

            // End Call Button (Large Red button)
            Button(
                onClick = onEndCall,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                shape = CircleShape,
                modifier = Modifier
                    .size(64.dp)
                    .testTag("end_call_button")
            ) {
                Icon(
                    imageVector = Icons.Default.CallEnd,
                    contentDescription = "End Call",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }

            // Audio Speaker Toggle Button
            IconButton(
                onClick = onToggleSpeaker,
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(if (isSpeakerOn) Color.White else Color.White.copy(alpha = 0.12f))
                    .testTag("speaker_call_button")
            ) {
                Icon(
                    imageVector = if (isSpeakerOn) Icons.Default.VolumeUp else Icons.Default.VolumeDown,
                    contentDescription = "Toggle Speaker",
                    tint = if (isSpeakerOn) Color.Black else Color.White
                )
            }
        }
    }
}

@Composable
fun FilterOverlay(filter: String, modifier: Modifier = Modifier) {
    when (filter) {
        "BEAUTY" -> {
            Box(
                modifier = modifier
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFFE4E6).copy(alpha = 0.14f),
                                Color(0xFFFEF2F2).copy(alpha = 0.08f)
                            )
                        )
                    )
            )
        }
        "WARM" -> {
            Box(
                modifier = modifier
                    .background(Color(0xFFF59E0B).copy(alpha = 0.15f))
            )
        }
        "SEPIA" -> {
            Box(
                modifier = modifier
                    .background(Color(0xFF8B5A2B).copy(alpha = 0.22f))
            )
        }
        "CYBERPUNK" -> {
            Box(
                modifier = modifier
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFFF007F).copy(alpha = 0.15f),
                                Color(0xFF00E5FF).copy(alpha = 0.15f)
                            )
                        )
                    )
            )
        }
        "NIGHT_VISION" -> {
            Box(
                modifier = modifier
                    .background(Color(0xFF00FF00).copy(alpha = 0.18f))
            ) {
                // Render fine scanning horizontal lines using a canvas overlay
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val lineCount = 35
                    val step = size.height / lineCount
                    for (i in 0 until lineCount) {
                        drawLine(
                            color = Color.Green.copy(alpha = 0.15f),
                            start = androidx.compose.ui.geometry.Offset(0f, i * step),
                            end = androidx.compose.ui.geometry.Offset(size.width, i * step),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                }
            }
        }
        "NOIR" -> {
            Box(
                modifier = modifier
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.45f)
                            )
                        )
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF323232).copy(alpha = 0.2f))
                )
            }
        }
        else -> { /* NONE - Clean Feed */ }
    }
}

enum class CallLayoutMode {
    PIP,
    SPLIT_SCREEN
}

data class FloatingCallReaction(
    val id: Long = System.currentTimeMillis() + (0..1000000).random(),
    val emoji: String,
    val xOffsetFraction: Float = 0.5f
)

@Composable
fun NetworkSignalBars(modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .width(2.5.dp)
                .height(5.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(Color(0xFF86EFAC))
        )
        Box(
            modifier = Modifier
                .width(2.5.dp)
                .height(8.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(Color(0xFF86EFAC))
        )
        Box(
            modifier = Modifier
                .width(2.5.dp)
                .height(11.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(Color(0xFF86EFAC))
        )
    }
}

@Composable
fun QuickReactionsBar(
    onSendReaction: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(Color.Black.copy(alpha = 0.78f))
            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(24.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        val emojis = listOf("❤️", "👍", "👏", "😂", "🔥", "🎉")
        emojis.forEach { emoji ->
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.12f),
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .clickable { onSendReaction(emoji) }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(text = emoji, fontSize = 18.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickCallMessagesSheet(
    onSelectMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF161F1A),
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Quick In-Call Messages",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = Color.White
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White.copy(alpha = 0.7f))
                }
            }
            Spacer(modifier = Modifier.height(14.dp))

            val quickOptions = listOf(
                "Can you hear me? 🎙️",
                "Be right back! ⏱️",
                "I'm in a noisy room 🔇",
                "My camera is paused ⏸️",
                "Great seeing you! 👋",
                "Call you back in 5 mins 📞"
            )

            quickOptions.forEach { msg ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectMessage(msg) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = msg,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
fun FloatingReactionOverlay(
    reactions: List<FloatingCallReaction>,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        reactions.forEach { reaction ->
            key(reaction.id) {
                FloatingReactionBubble(reaction)
            }
        }
    }
}

@Composable
fun FloatingReactionBubble(reaction: FloatingCallReaction) {
    val animProgress = remember { Animatable(0f) }

    LaunchedEffect(reaction.id) {
        animProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 2200, easing = LinearEasing)
        )
    }

    val progress = animProgress.value
    if (progress < 1f) {
        val yOffset = -progress * 440f
        val xWobble = kotlin.math.sin(progress * 3 * Math.PI.toFloat()) * 26f
        val alpha = if (progress < 0.15f) progress / 0.15f else 1f - ((progress - 0.15f) / 0.85f)
        val scale = 0.8f + progress * 0.6f

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = xWobble
                    translationY = yOffset
                    this.alpha = alpha
                    scaleX = scale
                    scaleY = scale
                },
            contentAlignment = Alignment.BottomCenter
        ) {
            Text(
                text = reaction.emoji,
                fontSize = 36.sp,
                modifier = Modifier.padding(bottom = 150.dp)
            )
        }
    }
}

@Composable
fun SplitScreenVideoLayout(
    call: CallLogEntity,
    localVideoTrack: VideoTrack? = null,
    remoteVideoTrack: VideoTrack? = null,
    eglBaseContext: EglBase.Context? = null,
    isFrontCamera: Boolean = true,
    isRemoteCameraOn: Boolean = true,
    isRemoteMuted: Boolean = false,
    iceConnectionState: PeerConnection.IceConnectionState = PeerConnection.IceConnectionState.NEW,
    hasCameraPermission: Boolean,
    isCameraOn: Boolean,
    activeFilter: String,
    isMuted: Boolean,
    onRequestPermission: () -> Unit,
    onRemoteViewportChanged: (Int, Int) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 92.dp, bottom = 120.dp, start = 12.dp, end = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // TOP HALF: REMOTE VIDEO
        Card(
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { size ->
                    if (size.width > 0 && size.height > 0) {
                        onRemoteViewportChanged(size.width, size.height)
                    }
                },
            border = androidx.compose.foundation.BorderStroke(1.5.dp, Color.White.copy(alpha = 0.15f))
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                RemoteFeedView(
                    participantName = call.participantName,
                    remoteVideoTrack = remoteVideoTrack,
                    eglBaseContext = eglBaseContext,
                    isRemoteCameraOn = isRemoteCameraOn,
                    isRemoteMuted = isRemoteMuted,
                    iceConnectionState = iceConnectionState,
                    modifier = Modifier.fillMaxSize()
                )
                // Participant label overlay
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = call.participantName,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = if (isRemoteMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = if (isRemoteMuted) "Audio Muted" else "Audio Live",
                        tint = if (isRemoteMuted) Color.Red else EmeraldPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        // BOTTOM HALF: LOCAL CAMERA
        Card(
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            border = androidx.compose.foundation.BorderStroke(1.5.dp, EmeraldPrimary.copy(alpha = 0.4f))
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                LocalCameraViewContainer(
                    hasPermission = hasCameraPermission,
                    isCameraOn = isCameraOn,
                    activeFilter = activeFilter,
                    localVideoTrack = localVideoTrack,
                    eglBaseContext = eglBaseContext,
                    isFrontCamera = isFrontCamera,
                    isOverlay = false,
                    onRequestPermission = onRequestPermission,
                    modifier = Modifier.fillMaxSize()
                )
                // You label overlay
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "You (Local)",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (isMuted) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.MicOff,
                            contentDescription = "Muted",
                            tint = Color.Red,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    if (activeFilter != "NONE") {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "• $activeFilter",
                            color = EmeraldPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
