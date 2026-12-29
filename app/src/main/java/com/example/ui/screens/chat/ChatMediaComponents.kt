package com.example.ui.screens.chat

import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.local.entity.MessageEntity
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.ReadBlue
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun ChatPatternBackground(
    bgColor: Color,
    pattern: String,
    modifier: Modifier = Modifier
) {
    val isDark = bgColor.luminance() < 0.35f
    val inkPrimary = if (isDark) Color.White.copy(alpha = 0.085f) else Color.Black.copy(alpha = 0.055f)
    val inkSecondary = if (isDark) EmeraldContainer.copy(alpha = 0.07f) else EmeraldPrimary.copy(alpha = 0.06f)
    val warmGlow = if (isDark) EmeraldPrimary.copy(alpha = 0.14f) else GoldAccent.copy(alpha = 0.11f)
    val coolGlow = if (isDark) Color(0xFF38BDF8).copy(alpha = 0.09f) else EmeraldPrimary.copy(alpha = 0.08f)

    val topTint = if (isDark) lerp(bgColor, Color(0xFF020617), 0.18f) else lerp(bgColor, Color.White, 0.22f)
    val midTint = bgColor
    val bottomTint = if (isDark) lerp(bgColor, Color(0xFF064E3B), 0.22f) else lerp(bgColor, EmeraldContainer, 0.18f)

    val gradientBrush = Brush.linearGradient(
        colors = listOf(topTint, midTint, bottomTint)
    )

    Box(
        modifier = modifier
            .clipToBounds()
            .background(gradientBrush)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Subtle Dual Ambient Atmospheric Blooms
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(warmGlow, Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.14f),
                    radius = size.minDimension * 0.72f
                ),
                radius = size.minDimension * 0.72f,
                center = Offset(size.width * 0.88f, size.height * 0.14f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(coolGlow, Color.Transparent),
                    center = Offset(size.width * 0.14f, size.height * 0.84f),
                    radius = size.minDimension * 0.8f
                ),
                radius = size.minDimension * 0.8f,
                center = Offset(size.width * 0.14f, size.height * 0.84f)
            )

            when (pattern) {
                "Dots" -> {
                    val step = 36.dp.toPx()
                    val dotRadius = 1.9.dp.toPx()
                    val ringRadius = 4.2.dp.toPx()
                    val ringStroke = Stroke(width = 1.dp.toPx())
                    var row = 0
                    var y = step * 0.5f
                    while (y < size.height + step) {
                        val xOffset = if (row % 2 == 1) step * 0.5f else 0f
                        var col = 0
                        var x = step * 0.5f + xOffset
                        while (x < size.width + step) {
                            if ((row + col) % 4 == 0) {
                                drawCircle(color = inkSecondary, radius = ringRadius, center = Offset(x, y), style = ringStroke)
                            } else {
                                drawCircle(color = inkPrimary, radius = dotRadius, center = Offset(x, y))
                            }
                            col++
                            x += step
                        }
                        row++
                        y += step
                    }
                }
                "Grid" -> {
                    val step = 42.dp.toPx()
                    val strokeW = 0.8.dp.toPx()
                    val crossArm = 3.5.dp.toPx()
                    var x = 0f
                    while (x <= size.width + step) {
                        drawLine(color = inkPrimary, start = Offset(x, 0f), end = Offset(x, size.height), strokeWidth = strokeW)
                        x += step
                    }
                    var y = 0f
                    while (y <= size.height + step) {
                        drawLine(color = inkPrimary, start = Offset(0f, y), end = Offset(size.width, y), strokeWidth = strokeW)
                        var ix = 0f
                        while (ix <= size.width + step) {
                            drawLine(
                                color = inkSecondary,
                                start = Offset(ix - crossArm, y),
                                end = Offset(ix + crossArm, y),
                                strokeWidth = 1.2.dp.toPx()
                            )
                            drawLine(
                                color = inkSecondary,
                                start = Offset(ix, y - crossArm),
                                end = Offset(ix, y + crossArm),
                                strokeWidth = 1.2.dp.toPx()
                            )
                            ix += step
                        }
                        y += step
                    }
                }
                "Geometric" -> {
                    // East African Imigongo-inspired rhythmic diamond & inner lozenge lattice
                    val cell = 56.dp.toPx()
                    val half = cell / 2f
                    val inner = half * 0.45f
                    val outerStroke = Stroke(width = 1.2.dp.toPx(), join = StrokeJoin.Miter)
                    val innerStroke = Stroke(width = 0.9.dp.toPx(), join = StrokeJoin.Miter)
                    val path = Path()
                    val innerPath = Path()
                    var row = -1
                    while (row * half < size.height + cell) {
                        val cy = row * half
                        val xShift = if (row % 2 != 0) half else 0f
                        var col = -1
                        while (col * cell < size.width + cell) {
                            val cx = col * cell + xShift
                            path.reset()
                            path.moveTo(cx, cy - half)
                            path.lineTo(cx + half, cy)
                            path.lineTo(cx, cy + half)
                            path.lineTo(cx - half, cy)
                            path.close()
                            drawPath(path = path, color = inkPrimary, style = outerStroke)

                            if ((row + col) % 2 == 0) {
                                innerPath.reset()
                                innerPath.moveTo(cx, cy - inner)
                                innerPath.lineTo(cx + inner, cy)
                                innerPath.lineTo(cx, cy + inner)
                                innerPath.lineTo(cx - inner, cy)
                                innerPath.close()
                                drawPath(path = innerPath, color = inkSecondary, style = innerStroke)
                            }
                            col++
                        }
                        row++
                    }
                }
                "Waves" -> {
                    val rowGap = 38.dp.toPx()
                    val amplitude = 10.dp.toPx()
                    val waveLen = 96.dp.toPx()
                    val stroke = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round)
                    val path = Path()
                    var idx = 0
                    var baseY = rowGap * 0.5f
                    while (baseY < size.height + rowGap) {
                        path.reset()
                        val phase = if (idx % 2 == 0) 0f else PI.toFloat() * 0.5f
                        var x = 0f
                        var first = true
                        while (x <= size.width + 16f) {
                            val y = baseY + sin((x / waveLen) * 2f * PI.toFloat() + phase) * amplitude
                            if (first) {
                                path.moveTo(x, y)
                                first = false
                            } else {
                                path.lineTo(x, y)
                            }
                            x += 12.dp.toPx()
                        }
                        drawPath(
                            path = path,
                            color = if (idx % 3 == 0) inkSecondary else inkPrimary,
                            style = stroke
                        )
                        idx++
                        baseY += rowGap
                    }
                }
                "Doodles" -> {
                    val tile = 64.dp.toPx()
                    val stroke = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val path = Path()
                    var row = 0
                    var y = tile * 0.45f
                    while (y < size.height + tile) {
                        val offsetX = if (row % 2 == 1) tile * 0.5f else 0f
                        var col = 0
                        var x = tile * 0.45f + offsetX
                        while (x < size.width + tile) {
                            val motif = (row * 3 + col) % 4
                            val color = if ((row + col) % 3 == 0) inkSecondary else inkPrimary
                            when (motif) {
                                0 -> {
                                    // Mini rounded speech bubble
                                    val w = 15.dp.toPx()
                                    val h = 11.dp.toPx()
                                    drawRoundRect(
                                        color = color,
                                        topLeft = Offset(x - w / 2f, y - h / 2f),
                                        size = Size(w, h),
                                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                        style = stroke
                                    )
                                    path.reset()
                                    path.moveTo(x - w * 0.25f, y + h / 2f)
                                    path.lineTo(x - w * 0.4f, y + h / 2f + 4.dp.toPx())
                                    path.lineTo(x + w * 0.05f, y + h / 2f)
                                    drawPath(path = path, color = color, style = stroke)
                                }
                                1 -> {
                                    // 4-point sparkle star
                                    val r = 7.dp.toPx()
                                    val innerR = 2.4.dp.toPx()
                                    path.reset()
                                    path.moveTo(x, y - r)
                                    path.quadraticTo(x + innerR, y - innerR, x + r, y)
                                    path.quadraticTo(x + innerR, y + innerR, x, y + r)
                                    path.quadraticTo(x - innerR, y + innerR, x - r, y)
                                    path.quadraticTo(x - innerR, y - innerR, x, y - r)
                                    drawPath(path = path, color = color, style = stroke)
                                }
                                2 -> {
                                    // Delicate heart
                                    val s = 6.5.dp.toPx()
                                    path.reset()
                                    path.moveTo(x, y + s * 0.85f)
                                    path.cubicTo(x - s * 1.4f, y, x - s * 0.8f, y - s * 1.1f, x, y - s * 0.35f)
                                    path.cubicTo(x + s * 0.8f, y - s * 1.1f, x + s * 1.4f, y, x, y + s * 0.85f)
                                    drawPath(path = path, color = color, style = stroke)
                                }
                                else -> {
                                    // Gift / Isoko diamond tag
                                    val r = 6.dp.toPx()
                                    drawCircle(color = color, radius = r, center = Offset(x, y), style = stroke)
                                    drawCircle(color = color, radius = 1.6.dp.toPx(), center = Offset(x, y))
                                }
                            }
                            col++
                            x += tile
                        }
                        row++
                        y += tile
                    }
                }
            }
        }
    }
}

private data class WallpaperThemeChoice(
    val label: String,
    val color: Color
)

@Composable
fun WallpaperPickerDialog(
    currentBgColor: Color,
    currentPattern: String,
    onWallpaperSelected: (Color, String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedColor by remember { mutableStateOf(currentBgColor) }
    var selectedPattern by remember { mutableStateOf(currentPattern) }

    val colorChoices = remember {
        listOf(
            WallpaperThemeChoice("Linen", Color(0xFFEFEAE2)),
            WallpaperThemeChoice("Mint", Color(0xFFDCF8C6)),
            WallpaperThemeChoice("Sky", Color(0xFFE3F2FD)),
            WallpaperThemeChoice("Rose", Color(0xFFFCE4EC)),
            WallpaperThemeChoice("Sand", Color(0xFFFEF3C7)),
            WallpaperThemeChoice("Obsidian", Color(0xFF1E293B)),
            WallpaperThemeChoice("Indigo", Color(0xFF312E81)),
            WallpaperThemeChoice("Forest", Color(0xFF064E3B))
        )
    }

    val patterns = remember {
        listOf("None", "Doodles", "Geometric", "Waves", "Dots", "Grid")
    }

    val isDarkPreview = selectedColor.luminance() < 0.35f

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("wallpaper_picker_dialog"),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Chat Wallpaper", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                TextButton(
                    onClick = {
                        selectedColor = Color(0xFFEFEAE2)
                        selectedPattern = "Doodles"
                    }
                ) {
                    Text("Reset", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = EmeraldPrimary)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Live Mini Chat Preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(126.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                ) {
                    ChatPatternBackground(
                        bgColor = selectedColor,
                        pattern = selectedPattern,
                        modifier = Modifier.fillMaxSize()
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                            ) {
                                Text(
                                    "TODAY",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomEnd = 12.dp, bottomStart = 3.dp),
                            color = MaterialTheme.colorScheme.surface,
                            shadowElevation = 1.dp
                        ) {
                            Text(
                                "Bwakeye! Ready to meet in Rohero?",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Surface(
                                shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 12.dp, bottomEnd = 3.dp),
                                color = if (isDarkPreview) Color(0xFF005C4B) else Color(0xFFE7FFDB),
                                shadowElevation = 1.dp
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        "On my way now!",
                                        fontSize = 11.5.sp,
                                        color = if (isDarkPreview) Color.White else Color(0xFF111B21)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(Icons.Default.DoneAll, contentDescription = null, tint = ReadBlue, modifier = Modifier.size(13.dp))
                                }
                            }
                        }
                    }
                }

                Text("Color Theme", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    colorChoices.chunked(4).forEachIndexed { rowIdx, rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            rowItems.forEachIndexed { colIdx, choice ->
                                val index = rowIdx * 4 + colIdx
                                val isSelected = selectedColor.toArgb() == choice.color.toArgb()
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.width(56.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(choice.color)
                                            .border(
                                                width = if (isSelected) 2.5.dp else 1.dp,
                                                color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant,
                                                shape = CircleShape
                                            )
                                            .clickable { selectedColor = choice.color }
                                            .testTag("wallpaper_color_$index")
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "Selected",
                                                tint = if (choice.color.luminance() < 0.35f) Color.White else EmeraldDark,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = choice.label,
                                        fontSize = 10.sp,
                                        color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                Text("Canvas Pattern", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    patterns.chunked(3).forEach { rowPats ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowPats.forEach { pat ->
                                val selected = selectedPattern == pat
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedPattern = pat },
                                    label = {
                                        Text(
                                            text = pat,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldContainer,
                                        selectedLabelColor = EmeraldDark
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("wallpaper_pattern_$pat")
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onWallpaperSelected(selectedColor, selectedPattern)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                modifier = Modifier.testTag("apply_wallpaper_button")
            ) {
                Text("Apply Wallpaper")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun VoiceNoteWaveformPlayer(
    message: MessageEntity,
    isOutgoing: Boolean,
    modifier: Modifier = Modifier
) {
    var isPlaying by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var preparedSource by remember { mutableStateOf<String?>(null) }

    val totalSeconds = remember(message.text) {
        val regex = Regex("""\((\d+):(\d+)\)""")
        val match = regex.find(message.text)
        if (match != null) {
            val mins = match.groupValues[1].toIntOrNull() ?: 0
            val secs = match.groupValues[2].toIntOrNull() ?: 0
            (mins * 60 + secs).coerceAtLeast(1)
        } else {
            14
        }
    }

    val barAmplitudes = remember(message.messageId) {
        val seed = message.messageId.hashCode()
        val random = Random(seed)
        List(26) { random.nextFloat().coerceIn(0.2f, 1.0f) }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                mediaPlayer?.stop()
                mediaPlayer?.release()
                mediaPlayer = null
                preparedSource = null
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(isPlaying, playbackSpeed) {
        if (isPlaying) {
            val audioPath = message.mediaUrl
            val isNetwork = audioPath.startsWith("http")
            val audioFile = if (audioPath.isNotBlank() && !isNetwork) File(audioPath) else null
            if (isNetwork || (audioFile != null && audioFile.exists())) {
                try {
                    val mp = if (mediaPlayer != null && preparedSource == audioPath) {
                        mediaPlayer!!.apply {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                playbackParams = playbackParams.setSpeed(playbackSpeed)
                            }
                            if (!this.isPlaying) start()
                        }
                    } else {
                        mediaPlayer?.release()
                        MediaPlayer().apply {
                            setDataSource(audioPath)
                            prepare()
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                playbackParams = playbackParams.setSpeed(playbackSpeed)
                            }
                            if (progress > 0f && duration > 0) {
                                seekTo((progress * duration).toInt())
                            }
                            start()
                        }.also {
                            mediaPlayer = it
                            preparedSource = audioPath
                        }
                    }
                    val durationMs = mp.duration.coerceAtLeast(1000)
                    while (isPlaying && mp.isPlaying) {
                        progress = (mp.currentPosition.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        delay(50)
                    }
                    if (!mp.isPlaying && isPlaying) {
                        isPlaying = false
                        progress = 0f
                        try {
                            mp.seekTo(0)
                        } catch (_: Exception) {}
                    }
                } catch (_: Exception) {
                    isPlaying = false
                }
            } else {
                val durationMs = (totalSeconds * 1000L / playbackSpeed).toLong().coerceAtLeast(500L)
                val initialElapsed = (progress * durationMs).toLong()
                val startTime = System.currentTimeMillis() - initialElapsed
                while (isPlaying) {
                    val elapsed = System.currentTimeMillis() - startTime
                    progress = (elapsed.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    if (progress >= 1f) {
                        isPlaying = false
                        progress = 0f
                        break
                    }
                    delay(50)
                }
            }
        } else {
            try {
                if (mediaPlayer?.isPlaying == true) {
                    mediaPlayer?.pause()
                }
            } catch (_: Exception) {}
        }
    }

    val activeColor = if (isOutgoing) Color(0xFF1E3A8A) else EmeraldPrimary
    val isSending = isOutgoing && (message.status == "SENDING" || message.status == "PENDING")
    val displaySeconds = remember(progress, totalSeconds, isPlaying) {
        if (progress > 0f) ((1f - progress) * totalSeconds).toInt().coerceAtLeast(0) else totalSeconds
    }
    val formattedTotalTime = remember(displaySeconds) {
        val m = displaySeconds / 60
        val s = displaySeconds % 60
        "$m:${String.format(Locale.getDefault(), "%02d", s)}"
    }

    Column(
        modifier = modifier
            .width(236.dp)
            .padding(4.dp)
            .testTag("voice_note_player_${message.messageId}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { if (!isSending) isPlaying = !isPlaying },
                enabled = !isSending,
                modifier = Modifier
                    .size(48.dp)
                    .padding(4.dp)
                    .clip(CircleShape)
                    .background(activeColor.copy(alpha = 0.2f), CircleShape)
                    .testTag("voice_note_play_button_${message.messageId}")
            ) {
                if (isSending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = activeColor,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = activeColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(30.dp)
                    .pointerInput(message.messageId, isSending) {
                        if (!isSending) {
                            detectTapGestures { offset ->
                                val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                progress = ratio
                                try {
                                    mediaPlayer?.let { mp ->
                                        if (mp.duration > 0) {
                                            mp.seekTo((ratio * mp.duration).toInt())
                                        }
                                    }
                                } catch (_: Exception) {}
                            }
                        }
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                barAmplitudes.forEachIndexed { index, amp ->
                    val barProgress = index.toFloat() / barAmplitudes.size.toFloat()
                    val isPassed = barProgress <= progress
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height((amp * 26).dp.coerceAtLeast(4.dp))
                            .background(
                                color = if (isSending) activeColor.copy(alpha = 0.4f) else if (isPassed) activeColor else activeColor.copy(alpha = 0.3f),
                                shape = RoundedCornerShape(1.5.dp)
                            )
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isSending) {
                    Icon(Icons.Default.Schedule, contentDescription = null, tint = activeColor, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = if (isSending) "Sending voice note..." else "$formattedTotalTime • Voice Note",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = activeColor.copy(alpha = 0.15f),
                modifier = Modifier
                    .clickable {
                        playbackSpeed = when (playbackSpeed) {
                            1.0f -> 1.5f
                            1.5f -> 2.0f
                            else -> 1.0f
                        }
                    }
                    .testTag("voice_note_speed_button_${message.messageId}")
            ) {
                Text(
                    text = if (playbackSpeed == 1.0f) "1x" else if (playbackSpeed == 1.5f) "1.5x" else "2x",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = activeColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

data class PendingMediaUpload(
    val mediaUrl: String,
    val mediaType: String,
    val defaultTitle: String
)

@Composable
fun MediaSendPreviewDialog(
    pendingMedia: PendingMediaUpload,
    recipientName: String,
    onSend: (caption: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var caption by remember(pendingMedia) { mutableStateOf("") }
    var videoMeta by remember(pendingMedia.mediaUrl) {
        mutableStateOf<com.example.util.VideoMetadataInfo?>(null)
    }
    LaunchedEffect(pendingMedia.mediaUrl, pendingMedia.mediaType) {
        if (pendingMedia.mediaType == "VIDEO") {
            videoMeta = com.example.util.MediaCacheUtils.extractVideoMetadata(context, pendingMedia.mediaUrl)
        }
    }
    val fileSizeLabel = remember(pendingMedia.mediaUrl) {
        val len = runCatching { java.io.File(pendingMedia.mediaUrl).length() }.getOrDefault(0L)
        if (len > 0L) com.example.util.MediaCacheUtils.formatBytes(len) else ""
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color(0xFF0A120F),
            modifier = Modifier
                .fillMaxSize()
                .testTag("media_send_preview_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Discard", tint = Color.White)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (pendingMedia.mediaType == "VIDEO") "Preview Video" else "Preview Photo",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        val infoParts = buildList {
                            if ((videoMeta?.durationMs ?: 0L) > 0L) {
                                add(com.example.util.MediaCacheUtils.formatDuration(videoMeta!!.durationMs))
                            }
                            if (fileSizeLabel.isNotBlank()) {
                                add(fileSizeLabel)
                            }
                        }
                        if (infoParts.isNotEmpty()) {
                            Text(
                                text = infoParts.joinToString(" · "),
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 11.sp
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = EmeraldPrimary.copy(alpha = 0.25f)
                    ) {
                        Text(
                            text = recipientName,
                            color = Color.White,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (pendingMedia.mediaType == "VIDEO" && videoMeta?.thumbnail != null) {
                        Image(
                            bitmap = videoMeta!!.thumbnail!!.asImageBitmap(),
                            contentDescription = pendingMedia.defaultTitle,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(16.dp))
                        )
                    } else {
                        AsyncImage(
                            model = pendingMedia.mediaUrl,
                            contentDescription = pendingMedia.defaultTitle,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(16.dp))
                        )
                    }
                    if (pendingMedia.mediaType == "VIDEO") {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.65f),
                            border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.7f)),
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Videocam, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = caption,
                        onValueChange = { caption = it },
                        placeholder = { Text("Add a caption...", color = Color.White.copy(alpha = 0.65f)) },
                        maxLines = 3,
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldPrimary,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedContainerColor = Color.White.copy(alpha = 0.08f),
                            unfocusedContainerColor = Color.White.copy(alpha = 0.08f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("media_caption_input")
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    IconButton(
                        onClick = { onSend(caption.trim()) },
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(EmeraldPrimary)
                            .testTag("confirm_send_media_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send Media", tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
fun VideoPlayerDialog(
    videoUrl: String,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        val uri = Uri.parse(videoUrl)
                        setVideoURI(uri)
                        setMediaController(MediaController(ctx))
                        start()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
            )

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .size(48.dp)
                    .background(Color.Black.copy(alpha = 0.6f), CircleShape)
            ) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
            }
        }
    }
}

@Composable
fun DocumentPreviewDialog(
    message: MessageEntity,
    transferState: com.example.util.MediaTransferState? = null,
    onDownload: (url: String, fileName: String) -> Unit = { _, _ -> },
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    val fileName = remember(message.text, message.mediaUrl) {
        if (message.text.isNotBlank() && !message.text.startsWith("file_") && !message.text.startsWith("doc_")) {
            message.text
        } else {
            java.io.File(message.mediaUrl).name.substringAfterLast('/').ifBlank { "Document" }
        }
    }
    val fileExt = remember(fileName, message.mediaUrl) {
        com.example.util.MediaCacheUtils.extractExtension(
            if (fileName.contains('.')) fileName else message.mediaUrl,
            "FILE"
        ).uppercase(java.util.Locale.US).let { if (it == "BIN") "FILE" else it }
    }
    val cachedFile = remember(message.mediaUrl, fileName, transferState) {
        com.example.util.MediaCacheUtils.resolveLocalOrCachedFile(context, message.mediaUrl, fileName, "FILE")
    }
    val mimeType = remember(fileName, message.mediaUrl) {
        com.example.util.MediaCacheUtils.detectMimeType(
            if (fileName.contains('.')) fileName else message.mediaUrl,
            "FILE"
        )
    }
    val fileSizeStr = remember(cachedFile, transferState) {
        val len = cachedFile?.length()?.takeIf { it > 0L }
            ?: (transferState as? com.example.util.MediaTransferState.Downloading)?.totalBytes?.takeIf { it > 0L }
            ?: (transferState as? com.example.util.MediaTransferState.Uploading)?.totalBytes?.takeIf { it > 0L }
            ?: 0L
        when {
            len > 0L -> "${com.example.util.MediaCacheUtils.formatBytes(len)} · $fileExt"
            message.mediaUrl.startsWith("http") -> "Cloud $fileExt · Ready to download"
            else -> "$fileExt Document"
        }
    }
    val isDownloading = transferState is com.example.util.MediaTransferState.Downloading

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("document_preview_dialog"),
        icon = {
            Surface(
                shape = CircleShape,
                color = EmeraldPrimary.copy(alpha = 0.14f),
                modifier = Modifier.size(52.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Description, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(26.dp))
                }
            }
        },
        title = { Text(fileName, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(fileSizeStr, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (isDownloading) {
                    val dl = transferState as com.example.util.MediaTransferState.Downloading
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (dl.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { dl.progress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                                color = EmeraldPrimary
                            )
                            Text(
                                text = "Downloading ${(dl.progress * 100).toInt()}% · ${com.example.util.MediaCacheUtils.formatBytes(dl.bytesRead)} / ${com.example.util.MediaCacheUtils.formatBytes(dl.totalBytes)}",
                                fontSize = 11.5.sp,
                                color = EmeraldPrimary
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = EmeraldPrimary)
                            Text("Downloading document...", fontSize = 11.5.sp, color = EmeraldPrimary)
                        }
                    }
                } else if (cachedFile != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EmeraldPrimary.copy(alpha = 0.1f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                            Text("Saved locally and ready to open or share", fontSize = 12.sp, color = EmeraldDark)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (cachedFile != null) {
                    OutlinedButton(
                        onClick = {
                            com.example.util.MediaCacheUtils.shareFileWithSystem(context, cachedFile, mimeType)
                        }
                    ) {
                        Text("Share")
                    }
                    Button(
                        onClick = {
                            com.example.util.MediaCacheUtils.openFileWithSystemViewer(context, cachedFile, mimeType)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Text("Open")
                    }
                } else if (message.mediaUrl.startsWith("http")) {
                    Button(
                        enabled = !isDownloading,
                        onClick = { onDownload(message.mediaUrl, fileName) },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Text(if (isDownloading) "Downloading..." else "Download")
                    }
                } else {
                    Button(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(message.mediaUrl.ifBlank { fileName }))
                            Toast.makeText(context, "Document reference copied", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Text("Copy Name")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
