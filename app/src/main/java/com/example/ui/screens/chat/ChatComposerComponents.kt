package com.example.ui.screens.chat

import android.content.Context
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.FriendRequestEntity
import com.example.data.local.entity.GiftRecipientTarget
import com.example.data.local.entity.MessageEntity
import com.example.data.local.entity.ProductEntity
import com.example.ui.components.UserAvatar
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.util.CurrencyFormatter
import java.util.Locale

@Composable
fun ChatInputComposer(
    textInput: String,
    onTextChange: (String) -> Unit,
    enterToSend: Boolean,
    hapticsEnabled: Boolean,
    showEmojiPicker: Boolean,
    onToggleEmojiPicker: () -> Unit,
    onToggleAttachmentSheet: () -> Unit,
    onLaunchCamera: () -> Unit,
    onSendText: () -> Unit,
    onStartVoiceRecording: () -> Unit,
    isBlocked: Boolean,
    isGroup: Boolean,
    onUnblockClick: () -> Unit,
    replyingToMessage: MessageEntity?,
    replyingSenderName: String,
    onCancelReply: () -> Unit,
    editingMessage: MessageEntity?,
    onCancelEdit: () -> Unit,
    showQuickReplies: Boolean,
    onQuickReplySelect: (String) -> Unit,
    groupMentionCandidates: List<String>,
    isRecordingVoiceNote: Boolean,
    isRecordingPaused: Boolean,
    voiceTimerSeconds: Int,
    voiceAmplitudes: List<Float>,
    onTogglePauseRecording: () -> Unit,
    onCancelRecording: () -> Unit,
    onSendRecording: () -> Unit
) {
    val haptic = LocalHapticFeedback.current

    // @Mention autocomplete query when typing in a group
    val activeMentionQuery = remember(textInput, isGroup) {
        if (!isGroup) null
        else {
            val lastToken = textInput.substringAfterLast(' ').substringAfterLast('\n')
            if (lastToken.startsWith("@") && lastToken.length <= 24) {
                lastToken.removePrefix("@")
            } else null
        }
    }
    val matchingMentions = remember(activeMentionQuery, groupMentionCandidates) {
        if (activeMentionQuery == null) emptyList()
        else groupMentionCandidates.filter {
            activeMentionQuery.isEmpty() || it.contains(activeMentionQuery, ignoreCase = true)
        }.take(6)
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            if (isBlocked && !isGroup) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onUnblockClick)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("chat_blocked_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Block,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "You blocked this contact · Tap to unblock",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                return@Column
            }

            // Reply Quote Banner
            AnimatedVisibility(visible = replyingToMessage != null && editingMessage == null) {
                replyingToMessage?.let { quoted ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(EmeraldContainer.copy(alpha = 0.4f))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("chat_reply_preview_banner"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.5.dp)
                                .height(34.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(EmeraldPrimary)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Icon(
                            Icons.AutoMirrored.Filled.Reply,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Replying to $replyingSenderName",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldDark
                            )
                            Text(
                                text = summarizeMessageForQuote(quoted),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onCancelReply, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel Reply", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Edit Message Banner
            AnimatedVisibility(visible = editingMessage != null) {
                editingMessage?.let { editing ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(GoldAccent.copy(alpha = 0.16f))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("chat_edit_preview_banner"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.5.dp)
                                .height(34.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(GoldAccent)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Icon(Icons.Default.Edit, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Editing Message",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFB45309)
                            )
                            Text(
                                text = parseChatMessage(editing.text).bodyText,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onCancelEdit, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel Edit", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Group @Mention Autocomplete Strip
            AnimatedVisibility(visible = matchingMentions.isNotEmpty() && !isRecordingVoiceNote) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(matchingMentions) { memberName ->
                        SuggestionChip(
                            onClick = {
                                val lastAt = textInput.lastIndexOf('@')
                                if (lastAt >= 0) {
                                    val prefix = textInput.substring(0, lastAt)
                                    val handle = memberName.replace(" ", "_")
                                    onTextChange("$prefix@$handle ")
                                }
                            },
                            label = {
                                Text("@$memberName", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = EmeraldDark)
                            },
                            icon = {
                                Icon(Icons.Default.AlternateEmail, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(14.dp))
                            }
                        )
                    }
                }
            }

            // Quick Reply / Commerce Chips Strip
            AnimatedVisibility(
                visible = showQuickReplies && textInput.isBlank() && !isRecordingVoiceNote && replyingToMessage == null && editingMessage == null
            ) {
                val quickPhrases = remember {
                    listOf(
                        "On my way 🚚",
                        "Is this available?",
                        "Best price?",
                        "Murakoze 🙏"
                    )
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(quickPhrases) { phrase ->
                        AssistChip(
                            onClick = { onQuickReplySelect(phrase) },
                            label = { Text(phrase, fontSize = 11.5.sp) },
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.28f))
                        )
                    }
                }
            }

            if (isRecordingVoiceNote) {
                val timerFormatted = remember(voiceTimerSeconds) {
                    "${voiceTimerSeconds / 60}:${String.format(Locale.US, "%02d", voiceTimerSeconds % 60)}"
                }
                var slideDragX by remember { mutableFloatStateOf(0f) }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onHorizontalDrag = { _, dragAmount ->
                                    slideDragX = (slideDragX + dragAmount).coerceAtMost(0f)
                                    if (slideDragX < -140f) {
                                        slideDragX = 0f
                                        onCancelRecording()
                                    }
                                },
                                onDragEnd = { slideDragX = 0f },
                                onDragCancel = { slideDragX = 0f }
                            )
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isRecordingPaused) Icons.Default.PauseCircle else Icons.Default.Mic,
                            contentDescription = "Recording",
                            tint = if (isRecordingPaused) GoldAccent else Color.Red,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                text = if (isRecordingPaused) "Paused $timerFormatted" else timerFormatted,
                                fontWeight = FontWeight.Bold,
                                color = if (isRecordingPaused) Color(0xFFB45309) else Color.Red,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "← Slide to cancel",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Live Mic Amplitude Waveform
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp)
                    ) {
                        voiceAmplitudes.takeLast(16).forEach { amp ->
                            val barH = (amp.coerceIn(0.15f, 1f) * 24f).dp
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(barH)
                                    .background(
                                        if (isRecordingPaused) MaterialTheme.colorScheme.onSurfaceVariant else EmeraldPrimary,
                                        CircleShape
                                    )
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onTogglePauseRecording,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = if (isRecordingPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = if (isRecordingPaused) "Resume" else "Pause",
                                tint = EmeraldPrimary
                            )
                        }
                        IconButton(
                            onClick = onCancelRecording,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Discard Voice Note",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                        IconButton(
                            onClick = onSendRecording,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(EmeraldPrimary)
                                .testTag("send_voice_note_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send Voice Note",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            } else {
                // Modern Pill Composer Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    IconButton(
                        onClick = onToggleAttachmentSheet,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("attach_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddCircleOutline,
                            contentDescription = "Attach",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(25.dp)
                        )
                    }

                    OutlinedTextField(
                        value = textInput,
                        onValueChange = onTextChange,
                        placeholder = {
                            Text(
                                if (editingMessage != null) "Edit message..." else "Message...",
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        singleLine = enterToSend,
                        maxLines = if (enterToSend) 1 else 4,
                        keyboardOptions = KeyboardOptions(
                            imeAction = if (enterToSend) ImeAction.Send else ImeAction.Default
                        ),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (enterToSend && textInput.isNotBlank()) {
                                    if (hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onSendText()
                                }
                            }
                        ),
                        leadingIcon = {
                            IconButton(
                                onClick = onToggleEmojiPicker,
                                modifier = Modifier.testTag("emoji_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (showEmojiPicker) Icons.Default.Keyboard else Icons.Default.SentimentSatisfiedAlt,
                                    contentDescription = "Emojis",
                                    tint = if (showEmojiPicker) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        trailingIcon = {
                            if (textInput.isBlank() && editingMessage == null) {
                                IconButton(
                                    onClick = onLaunchCamera,
                                    modifier = Modifier.testTag("camera_input_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CameraAlt,
                                        contentDescription = "Camera",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(26.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldPrimary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_input_field")
                    )

                    Spacer(modifier = Modifier.width(6.dp))

                    IconButton(
                        onClick = {
                            if (textInput.isNotBlank()) {
                                if (hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onSendText()
                            } else if (editingMessage == null) {
                                onStartVoiceRecording()
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (editingMessage != null) GoldAccent else EmeraldPrimary)
                            .testTag("send_message_button")
                    ) {
                        AnimatedContent(
                            targetState = when {
                                editingMessage != null -> 2
                                textInput.isNotBlank() -> 1
                                else -> 0
                            },
                            label = "send_mic_morph"
                        ) { mode ->
                            when (mode) {
                                2 -> Icon(Icons.Default.Check, contentDescription = "Save Edit", tint = Color.Black, modifier = Modifier.size(22.dp))
                                1 -> Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White, modifier = Modifier.size(20.dp))
                                else -> Icon(Icons.Default.Mic, contentDescription = "Voice Note", tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChatAttachmentSheet(
    isGroup: Boolean,
    conversation: ConversationEntity?,
    onDocumentClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onVideoClick: () -> Unit,
    onCameraClick: () -> Unit,
    onProductClick: () -> Unit,
    onVoiceClick: () -> Unit,
    onLocationClick: () -> Unit,
    onContactClick: () -> Unit,
    onSendGiftClick: ((GiftRecipientTarget) -> Unit)?,
    onDismissSheet: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 12.dp,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chat_attachment_sheet")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Share Content",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                AttachmentOptionItem(
                    icon = Icons.Default.InsertDriveFile,
                    label = "Document",
                    color = Color(0xFF7F66FF),
                    testTag = "attach_document_option"
                ) {
                    onDismissSheet()
                    onDocumentClick()
                }
                AttachmentOptionItem(
                    icon = Icons.Default.Image,
                    label = "Gallery",
                    color = Color(0xFFC2185B),
                    testTag = "attach_gallery_option"
                ) {
                    onDismissSheet()
                    onGalleryClick()
                }
                AttachmentOptionItem(
                    icon = Icons.Default.Videocam,
                    label = "Video",
                    color = Color(0xFF00897B),
                    testTag = "attach_video_option"
                ) {
                    onDismissSheet()
                    onVideoClick()
                }
                AttachmentOptionItem(
                    icon = Icons.Default.CameraAlt,
                    label = "Camera",
                    color = Color(0xFFD81B60),
                    testTag = "attach_camera_option"
                ) {
                    onDismissSheet()
                    onCameraClick()
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                AttachmentOptionItem(
                    icon = Icons.Default.Storefront,
                    label = "Isoko Item",
                    color = GoldAccent,
                    testTag = "attach_product_option"
                ) {
                    onDismissSheet()
                    onProductClick()
                }
                AttachmentOptionItem(
                    icon = Icons.Default.Mic,
                    label = "Voice Note",
                    color = Color(0xFFF57C00),
                    testTag = "attach_voice_option"
                ) {
                    onDismissSheet()
                    onVoiceClick()
                }
                AttachmentOptionItem(
                    icon = Icons.Default.LocationOn,
                    label = "Location",
                    color = Color(0xFF009688),
                    testTag = "attach_location_option"
                ) {
                    onDismissSheet()
                    onLocationClick()
                }
                AttachmentOptionItem(
                    icon = Icons.Default.Person,
                    label = "Contact",
                    color = Color(0xFF0288D1),
                    testTag = "attach_contact_option"
                ) {
                    onDismissSheet()
                    onContactClick()
                }
            }
            if (!isGroup && conversation != null && onSendGiftClick != null && conversation.participantId.isNotBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = GoldAccent.copy(alpha = 0.16f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            onDismissSheet()
                            onSendGiftClick(
                                GiftRecipientTarget(
                                    userId = conversation.participantId,
                                    name = conversation.participantName,
                                    phone = conversation.participantPhone,
                                    avatarUrl = conversation.participantAvatar
                                )
                            )
                        }
                        .testTag("attach_gift_option")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = Color(0xFFB45309))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Send a Surprise Isoko Gift", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                            Text("Prepay now — ${conversation.participantName} enters their private address", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null)
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachmentOptionItem(
    icon: ImageVector,
    label: String,
    color: Color,
    testTag: String = "",
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
            .clickable { onClick() }
            .padding(4.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = color,
            modifier = Modifier.size(50.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun EmojiPickerSheet(
    onEmojiSelected: (String) -> Unit,
    onStickerSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("yaga_chat_prefs", Context.MODE_PRIVATE) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Emojis, 1: Stickers, 2: GIFs
    var emojiSearch by remember { mutableStateOf("") }

    var recentEmojis by remember {
        val saved = prefs.getString("recent_emojis", "❤️,👍,😂,🔥,🙏,🎉")?.split(",")?.filter { it.isNotBlank() }.orEmpty()
        mutableStateOf(saved)
    }

    val recordAndSelectEmoji: (String) -> Unit = { emoji ->
        val updated = (listOf(emoji) + recentEmojis.filter { it != emoji }).take(10)
        recentEmojis = updated
        prefs.edit().putString("recent_emojis", updated.joinToString(",")).apply()
        onEmojiSelected(emoji)
    }

    val emojisWithKeywords = remember {
        listOf(
            "😀" to "smile happy", "😃" to "smile grin", "😄" to "happy laugh", "😁" to "grin",
            "😆" to "laugh", "😅" to "sweat laugh", "😂" to "joy funny", "🤣" to "rofl laugh",
            "😊" to "blush warm", "😇" to "angel", "🙂" to "slight smile", "😉" to "wink",
            "😌" to "relieved", "😍" to "love heart eyes", "🥰" to "love hearts", "😘" to "kiss",
            "😋" to "yum", "😛" to "tongue", "😜" to "wink tongue", "🤓" to "nerd",
            "😎" to "cool", "🤩" to "star wow", "🥳" to "party celebrate", "😏" to "smirk",
            "😒" to "unamused", "😔" to "sad", "🥺" to "pleading", "😢" to "cry",
            "😭" to "sob", "😤" to "triumph", "😡" to "angry", "🤯" to "mind blown",
            "😳" to "flushed", "😱" to "scream", "🤗" to "hug", "🤔" to "think",
            "🫡" to "salute", "🤫" to "shh", "😴" to "sleep", "🤤" to "drool",
            "👍" to "thumbs up yes", "👎" to "thumbs down no", "👏" to "clap bravo",
            "🙌" to "celebrate hands", "🤝" to "handshake deal", "🙏" to "pray thanks murakoze",
            "✌️" to "peace", "👌" to "ok", "💪" to "strong", "👋" to "wave hello",
            "❤️" to "heart love", "🧡" to "orange heart", "💛" to "yellow heart", "💚" to "green heart yaga",
            "💙" to "blue heart", "💜" to "purple heart", "💔" to "broken heart", "💖" to "sparkle heart",
            "🛍️" to "shop bag isoko", "🏷️" to "tag price discount", "📦" to "package delivery order",
            "💳" to "card pay", "📱" to "phone mobile", "💼" to "business", "🔥" to "fire hot",
            "💯" to "100 perfect", "🎉" to "party confetti", "🇧🇮" to "burundi",
            "💰" to "money price", "🛒" to "cart shop", "💎" to "gem diamond", "👑" to "crown king",
            "🚀" to "rocket fast", "⚡" to "lightning fast", "✨" to "sparkles", "🏆" to "trophy win",
            "🎁" to "gift surprise box"
        )
    }

    val filteredEmojis = remember(emojiSearch, emojisWithKeywords) {
        val q = emojiSearch.trim()
        if (q.isEmpty()) emojisWithKeywords.map { it.first }
        else emojisWithKeywords.filter { (e, kw) -> e.contains(q) || kw.contains(q, ignoreCase = true) }.map { it.first }
    }

    val stickers = remember {
        listOf(
            "Isoko Express 🚚" to "🚚 Fast Express Delivery",
            "Deal Approved 🔥" to "🔥 Hot Deal Approved!",
            "Order Shipped 📦" to "📦 Package On Its Way",
            "Best Price 💰" to "💰 Best Price Guaranteed",
            "Verified Seller ✅" to "✅ Verified Premium Seller",
            "Top Quality ⭐" to "⭐ 5-Star Quality Item",
            "Call Me 📞" to "📞 Let's Speak On Call",
            "Discount Alert 🏷️" to "🏷️ Special Price Drop!",
            "Thank You 🙏" to "🙏 Murakoze / Thank You",
            "Burundi Pride 🇧🇮" to "🇧🇮 Crafted in Burundi"
        )
    }

    val gifs = remember {
        listOf(
            "Deal Closed! 🎉" to "🎉 High-five! Deal is completed smoothly.",
            "Shopping Spree 🛒" to "🛒 Loading basket with awesome items!",
            "Mind Blown 🤯" to "🤯 Unbelievable quality and speed!",
            "Fire Offer 🔥" to "🔥 This offer is burning hot!",
            "Laughing Out Loud 😂" to "😂 Pure joy & humor in conversation",
            "Dancing Celebration 🕺" to "🕺 Celebrating successful transaction!"
        )
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .height(296.dp)
            .testTag("emoji_sticker_sheet")
    ) {
        Column(modifier = Modifier.padding(6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TabRow(
                    selectedTabIndex = selectedTab,
                    modifier = Modifier.weight(1f),
                    containerColor = Color.Transparent,
                    contentColor = EmeraldPrimary,
                    divider = {}
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Emojis", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Stickers", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("GIFs", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    )
                }

                IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            when (selectedTab) {
                0 -> {
                    OutlinedTextField(
                        value = emojiSearch,
                        onValueChange = { emojiSearch = it },
                        placeholder = { Text("Search emoji (e.g. heart, shop, gift)...", fontSize = 12.sp) },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                    if (recentEmojis.isNotEmpty() && emojiSearch.isBlank()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(recentEmojis) { rEmoji ->
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { recordAndSelectEmoji(rEmoji) }
                                ) {
                                    Text(rEmoji, fontSize = 18.sp, modifier = Modifier.padding(6.dp))
                                }
                            }
                        }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 38.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredEmojis) { emoji ->
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { recordAndSelectEmoji(emoji) }
                                    .padding(4.dp)
                            ) {
                                Text(text = emoji, fontSize = 22.sp)
                            }
                        }
                    }
                }
                1 -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                    ) {
                        items(stickers) { (title, subtitle) ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.3f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onStickerSelected(title) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(EmeraldContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(title.takeLast(2), fontSize = 18.sp)
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                                        Text(subtitle, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                    ) {
                        items(gifs) { (title, subtitle) ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                shadowElevation = 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onStickerSelected("GIF: $title") }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = GoldAccent.copy(alpha = 0.2f)
                                    ) {
                                        Text(
                                            "GIF",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Black,
                                            color = EmeraldPrimary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                        Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Send GIF",
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProductShareDialog(
    products: List<ProductEntity>,
    preferredCurrency: String = "BIF",
    onProductSelected: (ProductEntity) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("product_share_dialog"),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Storefront, contentDescription = null, tint = GoldAccent)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Share Product from Isoko", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            if (products.isEmpty()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp)
                ) {
                    Icon(
                        Icons.Default.Inventory2,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("No Isoko products listed yet", fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Browse or create a listing in Isoko to share products directly in chat.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(products) { prod ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onProductSelected(prod) }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(EmeraldContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (prod.imageUrls.firstOrNull()?.isNotBlank() == true) {
                                        AsyncImage(
                                            model = prod.imageUrls.first(),
                                            contentDescription = prod.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(Icons.Default.ShoppingBag, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(24.dp))
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = prod.title,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${CurrencyFormatter.formatPrice(prod.price, preferredCurrency, prod.currency)} • ${prod.category}",
                                        fontSize = 12.sp,
                                        color = EmeraldPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Button(
                                    onClick = { onProductSelected(prod) },
                                    colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = Color.Black),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text("Share", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun LocationShareDialog(
    defaultRegion: String,
    onShareLocation: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val quickPlaces = remember(defaultRegion) {
        listOf(
            "$defaultRegion Center",
            "Bujumbura Mairie",
            "Rohero Avenue",
            "Kamenge Market",
            "Gitega Central",
            "Ngozi Town"
        ).distinct()
    }
    var addressInput by remember(defaultRegion) { mutableStateOf("$defaultRegion, Burundi") }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("location_picker_dialog"),
        icon = { Icon(Icons.Default.LocationOn, contentDescription = null, tint = Color(0xFF009688), modifier = Modifier.size(30.dp)) },
        title = { Text("Share Location", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter an address, quarter, or meeting point in Burundi:",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = addressInput,
                    onValueChange = { addressInput = it },
                    label = { Text("Location / Landmark") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = EmeraldPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("location_address_input")
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    quickPlaces.chunked(2).forEach { rowPlaces ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            rowPlaces.forEach { place ->
                                FilterChip(
                                    selected = addressInput.equals(place, ignoreCase = true),
                                    onClick = { addressInput = place },
                                    label = { Text(place, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.weight(1f)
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
                    val loc = addressInput.trim().ifBlank { "$defaultRegion, Burundi" }
                    onShareLocation(loc)
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                modifier = Modifier.testTag("confirm_send_location_button")
            ) {
                Text("Send Location")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ContactShareDialog(
    conversations: List<ConversationEntity>,
    friendRequests: List<FriendRequestEntity>,
    currentConversationId: String?,
    onShareContact: (name: String, phone: String) -> Unit,
    onDismiss: () -> Unit
) {
    val savedContacts = remember(conversations, friendRequests, currentConversationId) {
        val list = mutableListOf<Pair<String, String>>()
        conversations.forEach { conv ->
            if (!conv.isGroup &&
                conv.conversationId != currentConversationId &&
                conv.participantName.isNotBlank() &&
                conv.participantPhone.isNotBlank()
            ) {
                list.add(conv.participantName to conv.participantPhone)
            }
        }
        friendRequests.filter { it.status == "ACCEPTED" }.forEach { req ->
            val phone = if (req.isOutgoing) req.recipientPhone else req.senderPhone
            val name = if (req.isOutgoing) phone else req.senderName
            if (name.isNotBlank() && phone.isNotBlank()) {
                list.add(name to phone)
            }
        }
        list.distinctBy { it.second.filter { c -> c.isDigit() }.takeLast(8).ifEmpty { it.first } }
    }

    var contactName by remember { mutableStateOf("") }
    var contactPhone by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("contact_picker_dialog"),
        icon = { Icon(Icons.Default.Person, contentDescription = null, tint = Color(0xFF0288D1), modifier = Modifier.size(30.dp)) },
        title = { Text("Share Contact Card", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (savedContacts.isNotEmpty()) {
                    Text("Your Yaga Contacts", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 160.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(savedContacts) { (cName, cPhone) ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onShareContact(cName, cPhone) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(shape = CircleShape, color = EmeraldContainer, modifier = Modifier.size(36.dp)) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(cName.take(1).uppercase(), fontWeight = FontWeight.Bold, color = EmeraldDark)
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(cName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text(cPhone, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Share contact", tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                Text("Or enter contact details", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = contactName,
                    onValueChange = { contactName = it },
                    label = { Text("Contact Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = EmeraldPrimary),
                    modifier = Modifier.fillMaxWidth().testTag("share_contact_name_input")
                )
                OutlinedTextField(
                    value = contactPhone,
                    onValueChange = { contactPhone = it },
                    label = { Text("Phone Number") },
                    placeholder = { Text("+257 79 123 456") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = EmeraldPrimary),
                    modifier = Modifier.fillMaxWidth().testTag("share_contact_phone_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedName = contactName.trim()
                    val trimmedPhone = contactPhone.trim().let { p ->
                        if (p.isNotBlank() && !p.startsWith("+")) "+257 $p" else p
                    }
                    if (trimmedName.isNotBlank() && trimmedPhone.isNotBlank()) {
                        onShareContact(trimmedName, trimmedPhone)
                    }
                },
                enabled = contactName.isNotBlank() && contactPhone.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                modifier = Modifier.testTag("confirm_send_contact_button")
            ) {
                Text("Send Contact")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ForwardMessageDialog(
    conversations: List<ConversationEntity>,
    currentConversationId: String?,
    onForwardTo: (targetConversation: ConversationEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    val candidates = remember(conversations, currentConversationId, search) {
        conversations.filter { conv ->
            conv.conversationId != currentConversationId &&
                (search.isBlank() ||
                    conv.participantName.contains(search, ignoreCase = true) ||
                    conv.groupTitle.contains(search, ignoreCase = true))
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("forward_message_dialog"),
        title = { Text("Forward Message", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search chats...") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth()
                )
                if (candidates.isEmpty()) {
                    Text("No other chats available to forward to.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(candidates, key = { it.conversationId }) { conv ->
                            val title = if (conv.isGroup) conv.groupTitle.ifBlank { conv.participantName } else conv.participantName
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onForwardTo(conv) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    UserAvatar(name = title, avatarUrl = conv.participantAvatar, size = 38.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(title, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(if (conv.isGroup) "${conv.memberCount} members" else conv.participantPhone, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Forward", tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
