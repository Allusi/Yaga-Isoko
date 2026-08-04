package com.example.ui.screens.chat

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.widget.Toast
import com.example.util.WhatsAppRingtonePlayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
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
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.compose.ui.graphics.asImageBitmap
import com.example.data.local.entity.CallLogEntity
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun ActiveCallScreen(
    call: CallLogEntity,
    onAcceptCall: () -> Unit,
    onEndCall: () -> Unit,
    onVideoFrame: (androidx.camera.core.ImageProxy) -> Unit,
    remoteVideoFrame: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isVideo = call.type == "VIDEO"

    // Interaction states
    var isMuted by remember { mutableStateOf(false) }
    var isSpeakerOn by remember { mutableStateOf(true) } // Default speaker to true so call & ringtone are audible
    var isCameraOn by remember { mutableStateOf(isVideo) }
    var lensFacing by remember { mutableStateOf(CameraSelector.LENS_FACING_FRONT) }
    var isSwapped by remember { mutableStateOf(false) }
    var isScreenSharing by remember { mutableStateOf(false) }
    var activeFilter by remember { mutableStateOf("NONE") } // NONE, SEPIA, NOIR, CYBERPUNK, NIGHT_VISION
    var showControls by remember { mutableStateOf(true) }
    var activeStatusMessage by remember { mutableStateOf<String?>(null) }

    // Check camera permission
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    // Permission launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            hasCameraPermission = granted
            if (!granted) {
                isCameraOn = false
                activeStatusMessage = "Camera permission denied"
            } else {
                isCameraOn = true
                activeStatusMessage = "Camera permission granted"
            }
        }
    )

    // Automatically request camera permission for video calls when started or ringing
    LaunchedEffect(call.type) {
        if (isVideo && !hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val ringtonePlayer = remember { WhatsAppRingtonePlayer(context) }
    var liveDurationSeconds by remember { mutableIntStateOf(maxOf(0, call.durationSeconds)) }

    // Audio routing and mode
    DisposableEffect(Unit) {
        try {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            audioManager.isSpeakerphoneOn = isSpeakerOn
            audioManager.isMicrophoneMute = isMuted
        } catch (e: Exception) {
            // ignore
        }
        onDispose {
            try {
                audioManager.mode = AudioManager.MODE_NORMAL
                ringtonePlayer.stop()
            } catch (e: Exception) {
                // ignore
            }
        }
    }

    // Dynamic audio speaker / mute updates
    LaunchedEffect(isSpeakerOn, isMuted) {
        try {
            audioManager.isSpeakerphoneOn = isSpeakerOn
            audioManager.isMicrophoneMute = isMuted
        } catch (e: Exception) {
            // ignore
        }
    }

    val isRinging = call.direction == "INCOMING" && call.durationSeconds < 0
    val isOutgoingCalling = call.direction == "OUTGOING" && call.durationSeconds < 0

    // Ringtone management effect
    LaunchedEffect(isRinging, isOutgoingCalling, call.durationSeconds) {
        if (isRinging) {
            ringtonePlayer.startIncomingRingtone()
        } else if (isOutgoingCalling) {
            ringtonePlayer.startOutgoingRingtone()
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
        // BACKGROUND FULL-SCREEN STREAM
        if (isVideo && call.durationSeconds >= 0) {
            if (!isSwapped) {
                // Background is Remote Video (Simulated Feed)
                RemoteFeedView(
                    participantName = call.participantName,
                    isScreenSharing = isScreenSharing,
                    remoteVideoFrame = remoteVideoFrame,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                // Background is Local Camera View (Live Preview)
                Box(modifier = Modifier.fillMaxSize()) {
                    LocalCameraViewContainer(
                        hasPermission = hasCameraPermission,
                        isCameraOn = isCameraOn,
                        lensFacing = lensFacing,
                        activeFilter = activeFilter,
                        onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        onVideoFrame = onVideoFrame,
                        modifier = Modifier.fillMaxSize()
                    )
                    
                    // Tiny indicator that this is you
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
        } else {
            // Standard Audio Screen/Calling layout (or pre-accepted Video Ring layout)
            StandardCallingBackground(
                call = call,
                isRinging = isRinging,
                durationText = durationText,
                hasCameraPermission = hasCameraPermission,
                isCameraOn = isCameraOn,
                lensFacing = lensFacing,
                activeFilter = activeFilter,
                onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) }
            )
        }

        // FLOATING PICTURE-IN-PICTURE (PIP) CARD (Only for active video call)
        if (isVideo && call.durationSeconds >= 0) {
            var pipOffset by remember { mutableStateOf(IntOffset(0, 0)) }
            
            Box(
                modifier = Modifier
                    .padding(16.dp)
                    .size(115.dp, 165.dp)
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
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.5.dp, EmeraldPrimary.copy(alpha = 0.8f), RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.9f))
                    .clickable { isSwapped = !isSwapped }
                    .align(Alignment.TopEnd)
                    .testTag("floating_pip_window")
            ) {
                if (!isSwapped) {
                    // Local Camera view inside Floating PiP
                    LocalCameraViewContainer(
                        hasPermission = hasCameraPermission,
                        isCameraOn = isCameraOn,
                        lensFacing = lensFacing,
                        activeFilter = activeFilter,
                        onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        onVideoFrame = onVideoFrame,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    // Remote Avatar inside PiP
                    RemotePiPView(
                        participantName = call.participantName,
                        isScreenSharing = isScreenSharing,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // INVISIBLE TOUCH TO TOGGLE CONTROLS (Tapping on empty screen area)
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
                isRinging = isRinging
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

        // REAL-TIME SCREEN SHARING GLOW BORDER
        if (isVideo && call.durationSeconds >= 0 && isScreenSharing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(3.dp, Color(0xFF00FF00), RoundedCornerShape(0.dp))
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 180.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF00FF00))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.ScreenShare, contentDescription = null, tint = Color.Black, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sharing Screen Live", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Black)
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
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                        )
                    )
                    .padding(horizontal = 24.dp, vertical = 32.dp)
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
                        isScreenSharing = isScreenSharing,
                        activeFilter = activeFilter,
                        onToggleMute = {
                            isMuted = !isMuted
                            activeStatusMessage = if (isMuted) "Microphone Muted" else "Microphone Unmuted"
                        },
                        onToggleSpeaker = {
                            isSpeakerOn = !isSpeakerOn
                            activeStatusMessage = if (isSpeakerOn) "Speakerphone On" else "Earpiece Audio Mode"
                        },
                        onToggleCamera = {
                            isCameraOn = !isCameraOn
                            activeStatusMessage = if (isCameraOn) "Camera Stream On" else "Camera Off"
                        },
                        onFlipCamera = {
                            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
                                CameraSelector.LENS_FACING_BACK
                            } else {
                                CameraSelector.LENS_FACING_FRONT
                            }
                            activeStatusMessage = if (lensFacing == CameraSelector.LENS_FACING_FRONT) "Front Camera Selected" else "Rear Camera Selected"
                        },
                        onSwapViews = {
                            isSwapped = !isSwapped
                        },
                        onToggleScreenShare = {
                            isScreenSharing = !isScreenSharing
                            activeStatusMessage = if (isScreenSharing) "Sharing phone screen..." else "Stopped screen sharing"
                        },
                        onCycleFilter = {
                            activeFilter = when (activeFilter) {
                                "NONE" -> "SEPIA"
                                "SEPIA" -> "NOIR"
                                "NOIR" -> "CYBERPUNK"
                                "CYBERPUNK" -> "NIGHT_VISION"
                                else -> "NONE"
                            }
                            activeStatusMessage = "Filter: $activeFilter"
                        },
                        onEndCall = onEndCall
                    )
                }
            }
        }
    }
}

@Composable
fun TopHUDBar(
    call: CallLogEntity,
    durationText: String,
    isRinging: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 40.dp, start = 20.dp, end = 20.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = 0.5f))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (isRinging) Color(0xFFFFB300) else Color(0xFF22C55E))
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = call.participantName,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    text = if (isRinging) "Incoming Call" else durationText,
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 11.sp
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.Security,
                contentDescription = "Secure",
                tint = EmeraldPrimary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "End-to-End Encrypted",
                color = EmeraldPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun StandardCallingBackground(
    call: CallLogEntity,
    isRinging: Boolean,
    durationText: String,
    hasCameraPermission: Boolean,
    isCameraOn: Boolean,
    lensFacing: Int,
    activeFilter: String,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isVideo = call.type == "VIDEO"
    val isPendingAccept = call.durationSeconds < 0
    
    if (isVideo && isPendingAccept && hasCameraPermission) {
        // Full screen camera on calling/ringing screen
        Box(modifier = modifier.fillMaxSize()) {
            CameraPreview(
                lensFacing = lensFacing,
                isCameraOn = isCameraOn,
                modifier = Modifier.fillMaxSize()
            )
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
                    if (isVideo) "Incoming WebRTC Video Call..." else "Incoming WebRTC Voice Call..."
                } else {
                    if (isVideo) "WebRTC Video • $durationText" else "WebRTC Voice • $durationText"
                },
                color = if (isRinging) Color(0xFFFFB300) else Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun LocalCameraViewContainer(
    hasPermission: Boolean,
    isCameraOn: Boolean,
    lensFacing: Int,
    activeFilter: String,
    onRequestPermission: () -> Unit,
    onVideoFrame: ((androidx.camera.core.ImageProxy) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.background(Color.Black)) {
        if (hasPermission) {
            if (isCameraOn) {
                CameraPreview(
                    lensFacing = lensFacing,
                    isCameraOn = isCameraOn,
                    onVideoFrame = onVideoFrame,
                    modifier = Modifier.fillMaxSize()
                )
                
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
    isScreenSharing: Boolean,
    remoteVideoFrame: String?,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        if (isScreenSharing) {
            // Simulated Screen Sharing view (high-fidelity design)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF1E1E1E)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PresentToAll,
                        contentDescription = null,
                        tint = Color(0xFF00FF00),
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "$participantName's Screen",
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 20.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "1080p Stream • 60 FPS • 12ms Latency",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 12.sp
                    )
                    
                    Spacer(modifier = Modifier.height(24.dp))
                    
                    // Code editor representation
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(150.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color.Red))
                                Spacer(modifier = Modifier.width(4.dp))
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color.Yellow))
                                Spacer(modifier = Modifier.width(4.dp))
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color.Green))
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("class YagaMessengerApplication {", color = Color(0xFF22C55E), fontSize = 10.sp)
                            Text("    fun initiateSecureCall() {", color = Color(0xFF38BDF8), fontSize = 10.sp)
                            Text("        val routing = BurundianLocalNetwork.route()", color = Color(0xFFF1F5F9), fontSize = 10.sp)
                            Text("        println(\"Connected securely with $participantName\")", color = Color(0xFFF59E0B), fontSize = 10.sp)
                            Text("    }", color = Color(0xFF38BDF8), fontSize = 10.sp)
                            Text("}", color = Color(0xFF22C55E), fontSize = 10.sp)
                        }
                    }
                }
            }
        } else {
            val remoteBitmap = remember(remoteVideoFrame) {
                if (remoteVideoFrame != null) {
                    try {
                        val decodedBytes = android.util.Base64.decode(remoteVideoFrame, android.util.Base64.DEFAULT)
                        android.graphics.BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
                    } catch (e: Exception) {
                        null
                    }
                } else {
                    null
                }
            }

            if (remoteBitmap != null) {
                androidx.compose.foundation.Image(
                    bitmap = remoteBitmap.asImageBitmap(),
                    contentDescription = "Remote Video Stream",
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                // High-fidelity Mock Remote Video stream (ambient motion)
                val infiniteTransition = rememberInfiniteTransition(label = "remote_stream")
            val waveOffset by infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(4000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "wave"
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF0F1B15), Color(0xFF1E332B), Color(0xFF0D1612))
                        )
                    )
            ) {
                // Moving wave grid lines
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
                    Text(
                        text = "Remote Camera Active",
                        color = Color(0xFF22C55E),
                        fontSize = 11.sp,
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
                    Text("HD Stream • 60 FPS", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
}

@Composable
fun RemotePiPView(
    participantName: String,
    isScreenSharing: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.background(Color(0xFF11221B)),
        contentAlignment = Alignment.Center
    ) {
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
                text = if (isScreenSharing) "Screen Feed" else participantName,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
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
    isScreenSharing: Boolean,
    activeFilter: String,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit,
    onFlipCamera: () -> Unit,
    onSwapViews: () -> Unit,
    onToggleScreenShare: () -> Unit,
    onCycleFilter: () -> Unit,
    onEndCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        // Secondary features toolbar (Only shown for video call)
        if (isVideo) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Live Filters Toggle
                IconButton(
                    onClick = onCycleFilter,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (activeFilter != "NONE") EmeraldPrimary.copy(alpha = 0.35f) else Color.Transparent)
                        .testTag("cycle_camera_filters_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "Camera Filters",
                        tint = if (activeFilter != "NONE") Color.White else Color.White.copy(alpha = 0.7f)
                    )
                }

                // Swap Views (PiP Swap)
                IconButton(
                    onClick = onSwapViews,
                    modifier = Modifier.size(44.dp).testTag("swap_views_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Cached,
                        contentDescription = "Swap Feeds",
                        tint = Color.White.copy(alpha = 0.7f)
                    )
                }

                // Flip Camera lens (Front/Back)
                IconButton(
                    onClick = onFlipCamera,
                    enabled = isCameraOn,
                    modifier = Modifier.size(44.dp).testTag("flip_camera_lens_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Cameraswitch,
                        contentDescription = "Flip Lens",
                        tint = if (isCameraOn) Color.White.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.25f)
                    )
                }

                // Screen Share Toggle
                IconButton(
                    onClick = onToggleScreenShare,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (isScreenSharing) Color(0xFF00FF00).copy(alpha = 0.25f) else Color.Transparent)
                        .testTag("toggle_screen_sharing_button")
                ) {
                    Icon(
                        imageVector = if (isScreenSharing) Icons.Default.StopScreenShare else Icons.Default.ScreenShare,
                        contentDescription = "Share Screen",
                        tint = if (isScreenSharing) Color(0xFF00FF00) else Color.White.copy(alpha = 0.7f)
                    )
                }
            }
        }

        // Primary calling toolbar (Mute, Camera, Speaker, End)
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
fun CameraPreview(
    modifier: Modifier = Modifier,
    lensFacing: Int = CameraSelector.LENS_FACING_FRONT,
    isCameraOn: Boolean = true,
    onVideoFrame: ((androidx.camera.core.ImageProxy) -> Unit)? = null
) {
    val baseContext = LocalContext.current
    val context = remember(baseContext) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            baseContext.createAttributionContext("call_media")
        } else {
            baseContext
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Set up camera provider
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    LaunchedEffect(context) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            try {
                cameraProvider = providerFuture.get()
            } catch (exc: Exception) {
                android.util.Log.e("CameraPreview", "Failed to retrieve ProcessCameraProvider", exc)
            }
        }, ContextCompat.getMainExecutor(context))
    }
    
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    // Decouple camera use-case binding from Compose recomposition updates
    LaunchedEffect(lifecycleOwner, cameraProvider, isCameraOn, lensFacing, onVideoFrame) {
        val provider = cameraProvider ?: return@LaunchedEffect
        provider.unbindAll()

        if (!isCameraOn) return@LaunchedEffect

        try {
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }

            val imageAnalysis = if (onVideoFrame != null) {
                androidx.camera.core.ImageAnalysis.Builder()
                    .setBackpressureStrategy(androidx.camera.core.ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(androidx.camera.core.ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                    .build()
                    .apply {
                        setAnalyzer(
                            ContextCompat.getMainExecutor(context)
                        ) { imageProxy ->
                            onVideoFrame(imageProxy)
                        }
                    }
            } else {
                null
            }

            val cameraSelector = CameraSelector.Builder()
                .requireLensFacing(lensFacing)
                .build()

            if (imageAnalysis != null) {
                provider.bindToLifecycle(
                    lifecycleOwner,
                    cameraSelector,
                    preview,
                    imageAnalysis
                )
            } else {
                provider.bindToLifecycle(
                    lifecycleOwner,
                    cameraSelector,
                    preview
                )
            }
        } catch (exc: Exception) {
            android.util.Log.e("CameraPreview", "Use case binding failed", exc)
        }
    }

    DisposableEffect(lifecycleOwner, cameraProvider) {
        onDispose {
            cameraProvider?.unbindAll()
        }
    }

    if (isCameraOn && cameraProvider != null) {
        AndroidView(
            factory = { previewView },
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.VideocamOff,
                contentDescription = "Camera Off",
                tint = Color.White.copy(alpha = 0.6f),
                modifier = Modifier.size(36.dp)
            )
        }
    }
}

@Composable
fun FilterOverlay(filter: String, modifier: Modifier = Modifier) {
    when (filter) {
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
