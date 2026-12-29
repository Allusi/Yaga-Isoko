package com.example.ui.screens.chat

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.PaymentGatewayHealth
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.FriendRequestEntity
import com.example.data.local.entity.GiftEntity
import com.example.data.local.entity.GiftRecipientTarget
import com.example.data.local.entity.MessageEntity
import com.example.data.local.entity.NegotiationEntity
import com.example.data.local.entity.OrderEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.UserEntity
import com.example.data.repository.YagaRepository
import com.example.ui.components.FullScreenMediaViewerDialog
import com.example.ui.components.OrderCheckoutDialog
import com.example.ui.components.UserAvatar
import com.example.ui.theme.*
import com.example.util.CurrencyFormatter
import com.example.util.TimeUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun ChatDetailScreen(
    conversation: ConversationEntity? = null,
    messages: List<MessageEntity> = emptyList(),
    products: List<ProductEntity> = emptyList(),
    orders: List<OrderEntity> = emptyList(),
    currentUser: UserEntity? = null,
    negotiations: List<NegotiationEntity> = emptyList(),
    mediaTransfers: Map<String, com.example.util.MediaTransferState> = emptyMap(),
    onSendMessage: (text: String, mediaUrl: String, mediaType: String) -> Unit = { _, _, _ -> },
    onRetryMessageSend: (messageId: String) -> Unit = {},
    onCancelMediaUpload: (messageId: String) -> Unit = {},
    onDownloadMedia: (messageId: String, mediaUrl: String, mediaType: String, fileName: String?) -> Unit = { _, _, _, _ -> },
    onToggleReaction: (messageId: String, emoji: String) -> Unit = { _, _ -> },
    onStartCall: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onStartGroupCall: (conversationId: String, groupTitle: String, memberPhones: List<String>, isVideo: Boolean) -> Unit = { _, _, _, _ -> },
    onUpdateGroupMembers: (conversationId: String, memberIds: String, adminIds: String, count: Int) -> Unit = { _, _, _, _ -> },
    onUpdateGroupDetails: (conversationId: String, title: String, description: String) -> Unit = { _, _, _ -> },
    onOrderClick: (OrderEntity) -> Unit = {},
    onOrderNow: (ProductEntity) -> Unit = {},
    onPlaceOrder: (ProductEntity, Int, String, String, String) -> Unit = { _, _, _, _, _ -> },
    onCheckCheckoutReadiness: (suspend () -> PaymentGatewayHealth)? = null,
    onVerifyAndSubmitOrder: (suspend (
        ProductEntity,
        Int,
        String,
        String,
        String,
        String,
        String,
        String,
        String
    ) -> Result<String>)? = null,
    onTypingStatusChanged: (Boolean) -> Unit = {},
    onClearChat: () -> Unit = {},
    onProposeBid: (productId: String, bidPrice: Double) -> Unit = { _, _ -> },
    onUpdateNegotiationStatus: (negotiationId: String, status: String) -> Unit = { _, _ -> },
    onUpdateWallpaper: (color: String, pattern: String) -> Unit = { _, _ -> },
    mediaAutoDownload: String = LocalMediaAutoDownloadPolicy.current,
    allConversations: List<ConversationEntity> = emptyList(),
    friendRequests: List<FriendRequestEntity> = emptyList(),
    preferredCurrency: String = "BIF",
    defaultRegion: String = "Bujumbura",
    gifts: List<GiftEntity> = emptyList(),
    onSendGiftClick: ((GiftRecipientTarget) -> Unit)? = null,
    onOpenGift: (GiftEntity) -> Unit = {},
    onTogglePin: (() -> Unit)? = null,
    onSendFriendRequest: ((phone: String, name: String) -> Unit)? = null,
    onLoadContactDetails: (suspend (participantId: String, phone: String) -> YagaRepository.ContactProfileDetails)? = null,
    onOpenConversation: (String) -> Unit = {},
    onEditMessage: (messageId: String, newText: String) -> Unit = { _, _ -> },
    onDeleteMessage: (messageId: String) -> Unit = {},
    onForwardMessage: (targetConversationId: String, text: String, mediaUrl: String, mediaType: String) -> Unit = { _, _, _, _ -> },
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    ChatDetailScreenContent(
        conversation = conversation,
        messages = messages,
        products = products,
        orders = orders,
        currentUser = currentUser,
        negotiations = negotiations,
        mediaTransfers = mediaTransfers,
        onSendMessage = onSendMessage,
        onRetryMessageSend = onRetryMessageSend,
        onCancelMediaUpload = onCancelMediaUpload,
        onDownloadMedia = onDownloadMedia,
        onToggleReaction = onToggleReaction,
        onStartCall = onStartCall,
        onStartGroupCall = onStartGroupCall,
        onUpdateGroupMembers = onUpdateGroupMembers,
        onUpdateGroupDetails = onUpdateGroupDetails,
        onOrderClick = onOrderClick,
        onOrderNow = onOrderNow,
        onPlaceOrder = onPlaceOrder,
        onCheckCheckoutReadiness = onCheckCheckoutReadiness,
        onVerifyAndSubmitOrder = onVerifyAndSubmitOrder,
        onTypingStatusChanged = onTypingStatusChanged,
        onClearChat = onClearChat,
        onProposeBid = onProposeBid,
        onUpdateNegotiationStatus = onUpdateNegotiationStatus,
        onUpdateWallpaper = onUpdateWallpaper,
        mediaAutoDownload = mediaAutoDownload,
        allConversations = allConversations,
        friendRequests = friendRequests,
        preferredCurrency = preferredCurrency,
        defaultRegion = defaultRegion,
        gifts = gifts,
        onSendGiftClick = onSendGiftClick,
        onOpenGift = onOpenGift,
        onTogglePin = onTogglePin,
        onSendFriendRequest = onSendFriendRequest,
        onLoadContactDetails = onLoadContactDetails,
        onOpenConversation = onOpenConversation,
        onEditMessage = onEditMessage,
        onDeleteMessage = onDeleteMessage,
        onForwardMessage = onForwardMessage,
        onBack = onBack,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreenContent(
    conversation: ConversationEntity?,
    messages: List<MessageEntity>,
    products: List<ProductEntity> = emptyList(),
    orders: List<OrderEntity> = emptyList(),
    currentUser: UserEntity? = null,
    negotiations: List<NegotiationEntity> = emptyList(),
    mediaTransfers: Map<String, com.example.util.MediaTransferState> = emptyMap(),
    onSendMessage: (text: String, mediaUrl: String, mediaType: String) -> Unit,
    onRetryMessageSend: (messageId: String) -> Unit = {},
    onCancelMediaUpload: (messageId: String) -> Unit = {},
    onDownloadMedia: (messageId: String, mediaUrl: String, mediaType: String, fileName: String?) -> Unit = { _, _, _, _ -> },
    onToggleReaction: (messageId: String, emoji: String) -> Unit = { _, _ -> },
    onStartCall: (String, String, Boolean) -> Unit,
    onStartGroupCall: (conversationId: String, groupTitle: String, memberPhones: List<String>, isVideo: Boolean) -> Unit = { _, _, _, _ -> },
    onUpdateGroupMembers: (conversationId: String, memberIds: String, adminIds: String, count: Int) -> Unit = { _, _, _, _ -> },
    onUpdateGroupDetails: (conversationId: String, title: String, description: String) -> Unit = { _, _, _ -> },
    onOrderClick: (OrderEntity) -> Unit = {},
    onTypingStatusChanged: (Boolean) -> Unit = {},
    onClearChat: () -> Unit = {},
    onProposeBid: (productId: String, bidPrice: Double) -> Unit = { _, _ -> },
    onUpdateNegotiationStatus: (negotiationId: String, status: String) -> Unit = { _, _ -> },
    onOrderNow: (ProductEntity) -> Unit = {},
    onPlaceOrder: (ProductEntity, Int, String, String, String) -> Unit = { _, _, _, _, _ -> },
    onCheckCheckoutReadiness: (suspend () -> PaymentGatewayHealth)? = null,
    onVerifyAndSubmitOrder: (suspend (
        ProductEntity,
        Int,
        String,
        String,
        String,
        String,
        String,
        String,
        String
    ) -> Result<String>)? = null,
    onUpdateWallpaper: (color: String, pattern: String) -> Unit = { _, _ -> },
    mediaAutoDownload: String = LocalMediaAutoDownloadPolicy.current,
    enterToSend: Boolean = LocalEnterToSendPolicy.current,
    hapticsEnabled: Boolean = LocalHapticsEnabled.current,
    allConversations: List<ConversationEntity> = emptyList(),
    friendRequests: List<FriendRequestEntity> = emptyList(),
    preferredCurrency: String = "BIF",
    defaultRegion: String = "Bujumbura",
    gifts: List<GiftEntity> = emptyList(),
    onSendGiftClick: ((GiftRecipientTarget) -> Unit)? = null,
    onOpenGift: (GiftEntity) -> Unit = {},
    onTogglePin: (() -> Unit)? = null,
    onSendFriendRequest: ((phone: String, name: String) -> Unit)? = null,
    onLoadContactDetails: (suspend (participantId: String, phone: String) -> YagaRepository.ContactProfileDetails)? = null,
    onOpenConversation: (String) -> Unit = {},
    onEditMessage: (messageId: String, newText: String) -> Unit = { _, _ -> },
    onDeleteMessage: (messageId: String) -> Unit = {},
    onForwardMessage: (targetConversationId: String, text: String, mediaUrl: String, mediaType: String) -> Unit = { _, _, _, _ -> },
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val currentUserId = currentUser?.userId ?: "usr_self_101"
    val convIdKey = conversation?.conversationId?.takeIf { it.isNotBlank() } ?: "default_conv"

    val chatPrefs = remember(context) {
        context.getSharedPreferences("yaga_chat_prefs", Context.MODE_PRIVATE)
    }
    val contactPrefs = remember(context) {
        context.getSharedPreferences("yaga_contact_prefs", Context.MODE_PRIVATE)
    }

    // Per-chat Draft Persistence
    var textInput by remember(convIdKey) {
        mutableStateOf(chatPrefs.getString("draft_$convIdKey", "") ?: "")
    }
    var showQuickReplies by remember {
        mutableStateOf(chatPrefs.getBoolean("show_quick_replies", true))
    }

    // Per-chat Pinned & Starred Messages
    var pinnedMessageId by remember(convIdKey) {
        mutableStateOf(chatPrefs.getString("pinned_msg_id_$convIdKey", null))
    }
    var starredMessageIds by remember(convIdKey) {
        mutableStateOf(chatPrefs.getStringSet("starred_msgs_$convIdKey", emptySet())?.toSet() ?: emptySet())
    }

    // Active Message Interactions
    var replyingToMessage by remember { mutableStateOf<MessageEntity?>(null) }
    var editingMessage by remember { mutableStateOf<MessageEntity?>(null) }
    var messageToForward by remember { mutableStateOf<MessageEntity?>(null) }
    var messageToDelete by remember { mutableStateOf<MessageEntity?>(null) }
    var selectedReactionMessageId by remember { mutableStateOf<String?>(null) }
    var highlightedPulseMsgId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(highlightedPulseMsgId) {
        if (highlightedPulseMsgId != null) {
            delay(1400L)
            highlightedPulseMsgId = null
        }
    }

    // Typing Broadcast + Draft Sync
    var lastSentTypingState by remember { mutableStateOf(false) }
    LaunchedEffect(convIdKey, textInput, editingMessage) {
        if (editingMessage == null) {
            if (textInput.isBlank()) {
                chatPrefs.edit().remove("draft_$convIdKey").apply()
            } else {
                chatPrefs.edit().putString("draft_$convIdKey", textInput).apply()
            }
        }
        if (textInput.isNotEmpty() && editingMessage == null) {
            if (!lastSentTypingState) {
                lastSentTypingState = true
                onTypingStatusChanged(true)
            }
            delay(3000)
            if (lastSentTypingState) {
                lastSentTypingState = false
                onTypingStatusChanged(false)
            }
        } else if (lastSentTypingState) {
            lastSentTypingState = false
            onTypingStatusChanged(false)
        }
    }

    // Sheets, Pickers, & Sub-Screens
    var previewImageUrl by remember { mutableStateOf<String?>(null) }
    var previewVideoUrl by remember { mutableStateOf<String?>(null) }
    var documentToPreview by remember { mutableStateOf<MessageEntity?>(null) }
    var pendingMediaUpload by remember { mutableStateOf<PendingMediaUpload?>(null) }
    var showAttachmentSheet by remember { mutableStateOf(false) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var showProductPickerModal by remember { mutableStateOf(false) }
    var showLocationPickerDialog by remember { mutableStateOf(false) }
    var showContactPickerDialog by remember { mutableStateOf(false) }
    var productForQuickOrder by remember { mutableStateOf<ProductEntity?>(null) }
    var negotiationForCheckout by remember { mutableStateOf<Pair<ProductEntity, NegotiationEntity>?>(null) }
    var showWallpaperPicker by remember { mutableStateOf(false) }
    var showContactInfoScreen by remember { mutableStateOf(false) }
    var showGroupInfoScreen by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var isSearchingChat by remember { mutableStateOf(false) }
    var chatSearchQuery by remember { mutableStateOf("") }
    var activeMatchCursor by remember { mutableIntStateOf(0) }
    var showClearChatConfirmation by remember { mutableStateOf(false) }
    var showStarredMessagesDialog by remember { mutableStateOf(false) }

    var selectedBgColor by remember(currentUser?.chatWallpaperColor) {
        val colorStr = currentUser?.chatWallpaperColor ?: "0xFFEFEAE2"
        try {
            mutableStateOf(Color(android.graphics.Color.parseColor(colorStr.replace("0x", "#"))))
        } catch (_: Exception) {
            mutableStateOf(Color(0xFFEFEAE2))
        }
    }
    var selectedPattern by remember(currentUser?.chatWallpaperPattern) {
        mutableStateOf(currentUser?.chatWallpaperPattern ?: "None")
    }

    val blockPrefKey = conversation?.conversationId?.takeIf { it.isNotBlank() }
        ?: conversation?.participantId?.takeIf { it.isNotBlank() }
        ?: "default_contact"
    var isContactBlocked by remember(blockPrefKey, showContactInfoScreen) {
        mutableStateOf(contactPrefs.getBoolean("blocked_$blockPrefKey", false))
    }
    var isContactMuted by remember(blockPrefKey, showContactInfoScreen) {
        mutableStateOf(contactPrefs.getBoolean("muted_$blockPrefKey", false))
    }

    // Voice Note Recording State & MediaRecorder
    var isRecordingVoiceNote by remember { mutableStateOf(false) }
    var isRecordingPaused by remember { mutableStateOf(false) }
    var voiceTimerSeconds by remember { mutableIntStateOf(0) }
    var voiceAmplitudes by remember { mutableStateOf<List<Float>>(emptyList()) }
    var currentRecordedFile by remember { mutableStateOf<File?>(null) }
    var mediaRecorder by remember { mutableStateOf<MediaRecorder?>(null) }

    val isGroup = conversation?.isGroup == true
    val callTargetName = remember(conversation, isGroup) {
        if (isGroup) conversation?.groupTitle?.ifBlank { conversation?.participantName } ?: "Group Chat"
        else conversation?.participantName ?: "Chat"
    }

    val groupMentionCandidates = remember(conversation, allConversations, isGroup) {
        if (!isGroup) emptyList()
        else {
            val memberIds = conversation?.memberIds?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty()
            memberIds.map { id -> resolveGroupSenderName(id, conversation, allConversations) }.distinct()
        }
    }

    // Pending Gift Banner for 1-on-1 recipient
    val pendingGiftForChat = remember(gifts, conversation, isGroup, currentUserId) {
        if (isGroup || conversation == null) null
        else {
            val convPhoneDigits = conversation.participantPhone.filter { it.isDigit() }.takeLast(8)
            gifts.firstOrNull { g ->
                g.status == "PENDING_RECIPIENT" &&
                    g.recipientId == currentUserId &&
                    (g.senderId == conversation.participantId ||
                        (convPhoneDigits.isNotEmpty() && g.senderPhone.filter { it.isDigit() }.takeLast(8) == convPhoneDigits))
            }
        }
    }

    // Grouped Entries (always keep full timeline, highlight matches when searching)
    val groupedEntries = remember(messages) {
        val dayKeyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val entries = mutableListOf<Any>()
        var lastDayKey = ""
        messages.forEach { msg ->
            val dayKey = dayKeyFormat.format(Date(msg.timestamp))
            if (dayKey != lastDayKey) {
                lastDayKey = dayKey
                entries.add(formatChatDateHeader(msg.timestamp))
            }
            entries.add(msg)
        }
        entries
    }

    val lazyIndexByMessageId = remember(groupedEntries) {
        val map = HashMap<String, Int>(groupedEntries.size)
        groupedEntries.forEachIndexed { idx, entry ->
            if (entry is MessageEntity) {
                map[entry.messageId] = idx
            }
        }
        map
    }

    val matchedMessageIds = remember(messages, isSearchingChat, chatSearchQuery) {
        if (!isSearchingChat || chatSearchQuery.isBlank()) emptyList()
        else messages.filter { it.text.contains(chatSearchQuery.trim(), ignoreCase = true) }.map { it.messageId }
    }

    LaunchedEffect(matchedMessageIds.size, chatSearchQuery) {
        activeMatchCursor = if (matchedMessageIds.isNotEmpty()) matchedMessageIds.lastIndex else 0
    }

    val activeSearchMatchId = matchedMessageIds.getOrNull(activeMatchCursor)

    LaunchedEffect(activeSearchMatchId, lazyIndexByMessageId) {
        if (activeSearchMatchId != null) {
            val targetIdx = lazyIndexByMessageId[activeSearchMatchId]
            if (targetIdx != null) {
                listState.animateScrollToItem(targetIdx)
            }
        }
    }

    // Near-bottom detection & unread badge while scrolled up
    val isNearBottom by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val total = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total == 0 || lastVisible >= (total - 2).coerceAtLeast(0)
        }
    }

    var previousMessageCount by remember(convIdKey) { mutableIntStateOf(0) }
    var unseenNewCount by remember(convIdKey) { mutableIntStateOf(0) }

    LaunchedEffect(isNearBottom) {
        if (isNearBottom) unseenNewCount = 0
    }

    LaunchedEffect(convIdKey, messages.size) {
        if (messages.isEmpty()) {
            previousMessageCount = 0
            unseenNewCount = 0
            return@LaunchedEffect
        }
        val latest = messages.lastOrNull()
        val isFirstBatch = previousMessageCount == 0
        val addedCount = (messages.size - previousMessageCount).coerceAtLeast(0)
        previousMessageCount = messages.size

        if (isFirstBatch || isNearBottom || latest?.isOutgoing == true || latest?.senderId == currentUserId) {
            val targetIndex = (groupedEntries.size - 1).coerceAtLeast(0)
            listState.animateScrollToItem(targetIndex)
            unseenNewCount = 0
        } else if (addedCount > 0 && latest != null && !latest.isOutgoing) {
            unseenNewCount += addedCount
        }
    }

    val jumpToMessage: (String) -> Unit = { msgId ->
        val idx = lazyIndexByMessageId[msgId]
        if (idx != null) {
            coroutineScope.launch {
                listState.animateScrollToItem(idx)
                highlightedPulseMsgId = msgId
            }
        }
    }

    BackHandler(
        enabled = showContactInfoScreen || showGroupInfoScreen || showWallpaperPicker ||
            showProductPickerModal || showLocationPickerDialog || showContactPickerDialog ||
            documentToPreview != null || previewImageUrl != null || previewVideoUrl != null ||
            pendingMediaUpload != null || messageToForward != null || messageToDelete != null ||
            selectedReactionMessageId != null || showClearChatConfirmation ||
            showStarredMessagesDialog || isSearchingChat || showEmojiPicker ||
            showAttachmentSheet || replyingToMessage != null || editingMessage != null
    ) {
        when {
            previewImageUrl != null -> previewImageUrl = null
            previewVideoUrl != null -> previewVideoUrl = null
            documentToPreview != null -> documentToPreview = null
            pendingMediaUpload != null -> pendingMediaUpload = null
            messageToForward != null -> messageToForward = null
            messageToDelete != null -> messageToDelete = null
            selectedReactionMessageId != null -> selectedReactionMessageId = null
            showClearChatConfirmation -> showClearChatConfirmation = false
            showStarredMessagesDialog -> showStarredMessagesDialog = false
            showWallpaperPicker -> showWallpaperPicker = false
            showProductPickerModal -> showProductPickerModal = false
            showLocationPickerDialog -> showLocationPickerDialog = false
            showContactPickerDialog -> showContactPickerDialog = false
            showContactInfoScreen -> showContactInfoScreen = false
            showGroupInfoScreen -> showGroupInfoScreen = false
            isSearchingChat -> {
                isSearchingChat = false
                chatSearchQuery = ""
            }
            showEmojiPicker -> showEmojiPicker = false
            showAttachmentSheet -> showAttachmentSheet = false
            editingMessage != null -> {
                editingMessage = null
                textInput = chatPrefs.getString("draft_$convIdKey", "") ?: ""
            }
            replyingToMessage != null -> replyingToMessage = null
        }
    }

    // Play-policy compliant Activity Result Launchers for real media & files
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri?.let {
            val result = copyUriToLocalStorage(context, it, "img")
            pendingMediaUpload = if (result != null) {
                PendingMediaUpload(mediaUrl = result.second, mediaType = "IMAGE", defaultTitle = "Photo: ${result.first}")
            } else {
                PendingMediaUpload(mediaUrl = it.toString(), mediaType = "IMAGE", defaultTitle = "Photo")
            }
        }
    }

    val videoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri?.let {
            val result = copyUriToLocalStorage(context, it, "vid")
            pendingMediaUpload = if (result != null) {
                PendingMediaUpload(mediaUrl = result.second, mediaType = "VIDEO", defaultTitle = "📹 Video: ${result.first}")
            } else {
                PendingMediaUpload(mediaUrl = it.toString(), mediaType = "VIDEO", defaultTitle = "📹 Video")
            }
        }
    }

    val documentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            val result = copyUriToLocalStorage(context, it, "doc")
            if (result != null) {
                onSendMessage(result.first, result.second, "FILE")
            } else {
                val name = getFileNameFromUri(context, it) ?: "Document.pdf"
                onSendMessage(name, it.toString(), "FILE")
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        bitmap?.let {
            try {
                val file = File(context.filesDir, "cam_${System.currentTimeMillis()}.jpg")
                FileOutputStream(file).use { out ->
                    it.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
                pendingMediaUpload = PendingMediaUpload(mediaUrl = file.absolutePath, mediaType = "IMAGE", defaultTitle = "Photo")
            } catch (e: Exception) {
                Log.e("ChatDetailScreen", "Error saving camera photo: ${e.message}")
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            cameraLauncher.launch(null)
        } else {
            Toast.makeText(context, "Camera permission is required to capture photos", Toast.LENGTH_SHORT).show()
        }
    }

    val launchCameraWithPermission: () -> Unit = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            cameraLauncher.launch(null)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            isRecordingVoiceNote = true
        } else {
            Toast.makeText(context, "Microphone permission is required to record voice notes", Toast.LENGTH_SHORT).show()
        }
    }

    // Voice Recording Lifecycle + Live Amplitude Sampling
    LaunchedEffect(isRecordingVoiceNote) {
        if (isRecordingVoiceNote) {
            isRecordingPaused = false
            voiceTimerSeconds = 0
            voiceAmplitudes = emptyList()
            val file = File(context.cacheDir, "vn_rec_${System.currentTimeMillis()}.m4a")
            currentRecordedFile = file
            try {
                val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    MediaRecorder(context)
                } else {
                    @Suppress("DEPRECATION")
                    MediaRecorder()
                }
                mr.setAudioSource(MediaRecorder.AudioSource.MIC)
                mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                mr.setOutputFile(file.absolutePath)
                mr.prepare()
                mr.start()
                mediaRecorder = mr
            } catch (e: Exception) {
                Log.e("ChatDetailScreen", "MediaRecorder setup: ${e.message}")
            }
            var elapsedMs = 0L
            while (isRecordingVoiceNote) {
                delay(125L)
                if (!isRecordingPaused) {
                    elapsedMs += 125L
                    voiceTimerSeconds = (elapsedMs / 1000L).toInt()
                    val rawAmp = try {
                        mediaRecorder?.maxAmplitude ?: 0
                    } catch (_: Exception) {
                        0
                    }
                    val normalized = if (rawAmp > 0) {
                        (rawAmp / 18000f).coerceIn(0.18f, 1.0f)
                    } else {
                        0.22f + (((elapsedMs / 125L) % 4) * 0.08f)
                    }
                    voiceAmplitudes = (voiceAmplitudes + normalized).takeLast(24)
                }
            }
        } else {
            try {
                mediaRecorder?.stop()
                mediaRecorder?.release()
                mediaRecorder = null
            } catch (_: Exception) {
            }
        }
    }

    val sendComposedText: (String) -> Unit = { rawBody ->
        val trimmed = rawBody.trim()
        if (trimmed.isNotEmpty()) {
            val activeEdit = editingMessage
            if (activeEdit != null) {
                val originalParsed = parseChatMessage(activeEdit.text)
                val updatedPayload = if (originalParsed.quotedSender != null && originalParsed.quotedExcerpt != null) {
                    markTextAsEdited(encodeQuotedReply(originalParsed.quotedSender, originalParsed.quotedExcerpt, trimmed))
                } else {
                    markTextAsEdited(trimmed)
                }
                onEditMessage(activeEdit.messageId, updatedPayload)
                editingMessage = null
                textInput = chatPrefs.getString("draft_$convIdKey", "") ?: ""
            } else {
                val activeReply = replyingToMessage
                val payload = if (activeReply != null) {
                    val replySender = if (activeReply.isOutgoing || activeReply.senderId == currentUserId) {
                        "You"
                    } else if (isGroup) {
                        resolveGroupSenderName(activeReply.senderId, conversation, allConversations)
                    } else {
                        callTargetName
                    }
                    encodeQuotedReply(replySender, summarizeMessageForQuote(activeReply), trimmed)
                } else {
                    trimmed
                }
                onSendMessage(payload, "", "NONE")
                replyingToMessage = null
                textInput = ""
                chatPrefs.edit().remove("draft_$convIdKey").apply()
            }
            showEmojiPicker = false
        }
    }

    val isSellerContact = remember(products, conversation, isGroup, callTargetName) {
        !isGroup && conversation != null && products.any { prod ->
            (conversation.participantId.isNotBlank() && prod.sellerId == conversation.participantId) ||
                (prod.sellerName.isNotBlank() && prod.sellerName.equals(callTargetName, ignoreCase = true))
        }
    }
    val isVerifiedFriend = remember(friendRequests, conversation, isGroup) {
        if (isGroup || conversation == null) false
        else {
            val phoneTail = conversation.participantPhone.filter { it.isDigit() }.takeLast(8)
            friendRequests.any { req ->
                req.status == "ACCEPTED" && (
                    (conversation.participantId.isNotBlank() && req.senderId == conversation.participantId) ||
                        (phoneTail.isNotEmpty() && (
                            req.senderPhone.filter { it.isDigit() }.takeLast(8) == phoneTail ||
                                req.recipientPhone.filter { it.isDigit() }.takeLast(8) == phoneTail
                            ))
                    )
            }
        }
    }
    val groupMembersPreview = remember(groupMentionCandidates, isGroup) {
        if (!isGroup || groupMentionCandidates.isEmpty()) ""
        else groupMentionCandidates.take(3).joinToString(", ")
    }

    Scaffold(
        topBar = {
            ChatDetailHeaderBar(
                conversation = conversation,
                chatTitle = callTargetName,
                isGroup = isGroup,
                isMuted = isContactMuted,
                isBlocked = isContactBlocked,
                isSellerContact = isSellerContact,
                isVerifiedFriend = isVerifiedFriend,
                groupMembersPreview = groupMembersPreview,
                onBack = onBack,
                onHeaderClick = {
                    if (isGroup) showGroupInfoScreen = true else showContactInfoScreen = true
                },
                onVoiceCall = {
                    if (conversation != null) {
                        if (isGroup) {
                            val phones = conversation.memberIds.split(",").map { it.trim() }.filter { it.isNotBlank() }
                            onStartGroupCall(conversation.conversationId, callTargetName, phones, false)
                        } else {
                            onStartCall(callTargetName, conversation.participantPhone, false)
                        }
                    }
                },
                onVideoCall = {
                    if (conversation != null) {
                        if (isGroup) {
                            val phones = conversation.memberIds.split(",").map { it.trim() }.filter { it.isNotBlank() }
                            onStartGroupCall(conversation.conversationId, callTargetName, phones, true)
                        } else {
                            onStartCall(callTargetName, conversation.participantPhone, true)
                        }
                    }
                },
                onOpenMenu = { showMenu = !showMenu },
                overflowMenuContent = {
                    ChatMoreOptionsMenu(
                        expanded = showMenu,
                        onDismiss = { showMenu = false },
                        isGroup = isGroup,
                        conversation = conversation,
                        chatTitle = callTargetName,
                        starredCount = starredMessageIds.size,
                        isPinnedChat = conversation?.isPinned == true,
                        isMuted = isContactMuted,
                        isBlocked = isContactBlocked,
                        showQuickReplies = showQuickReplies,
                        selectedWallpaperColor = selectedBgColor,
                        selectedWallpaperPattern = selectedPattern,
                        canSendGift = !isGroup && conversation != null && onSendGiftClick != null && conversation.participantId.isNotBlank(),
                        onViewInfo = {
                            if (isGroup) showGroupInfoScreen = true else showContactInfoScreen = true
                        },
                        onSearchChat = {
                            isSearchingChat = !isSearchingChat
                            if (!isSearchingChat) chatSearchQuery = ""
                        },
                        onOpenStarred = { showStarredMessagesDialog = true },
                        onTogglePinChat = onTogglePin,
                        onShareProduct = { showProductPickerModal = true },
                        onSendGift = {
                            if (conversation != null && onSendGiftClick != null) {
                                onSendGiftClick(
                                    GiftRecipientTarget(
                                        userId = conversation.participantId,
                                        name = conversation.participantName,
                                        phone = conversation.participantPhone,
                                        avatarUrl = conversation.participantAvatar
                                    )
                                )
                            }
                        },
                        onOpenWallpaper = { showWallpaperPicker = true },
                        onToggleMute = {
                            val next = !isContactMuted
                            isContactMuted = next
                            contactPrefs.edit().putBoolean("muted_$blockPrefKey", next).apply()
                            Toast.makeText(
                                context,
                                if (next) "Notifications muted for $callTargetName" else "Notifications unmuted",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onToggleQuickReplies = {
                            val next = !showQuickReplies
                            showQuickReplies = next
                            chatPrefs.edit().putBoolean("show_quick_replies", next).apply()
                        },
                        onCopyTranscript = {
                            val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
                            val transcript = if (messages.isEmpty()) {
                                "No messages in conversation with $callTargetName."
                            } else {
                                buildString {
                                    append("Yaga Chat — $callTargetName\n")
                                    append("────────────────────\n")
                                    messages.takeLast(50).forEach { msg ->
                                        val who = if (msg.isOutgoing || msg.senderId == currentUserId) "You" else if (isGroup) {
                                            resolveGroupSenderName(msg.senderId, conversation, allConversations)
                                        } else {
                                            callTargetName
                                        }
                                        append("[${timeFmt.format(Date(msg.timestamp))}] $who: ${summarizeMessageForQuote(msg)}\n")
                                    }
                                }
                            }
                            clipboardManager.setText(AnnotatedString(transcript))
                            Toast.makeText(context, "Conversation transcript copied", Toast.LENGTH_SHORT).show()
                        },
                        onToggleBlock = {
                            val next = !isContactBlocked
                            isContactBlocked = next
                            contactPrefs.edit().putBoolean("blocked_$blockPrefKey", next).apply()
                            Toast.makeText(
                                context,
                                if (next) "$callTargetName blocked" else "$callTargetName unblocked",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onClearChat = { showClearChatConfirmation = true }
                    )
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            ChatPatternBackground(
                bgColor = selectedBgColor,
                pattern = selectedPattern,
                modifier = Modifier.fillMaxSize()
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
            ) {
                // Collapsible Isoko Inquiry Bargaining / Order Tracking Header
                ChatOrderAndInquiryHeader(
                    conversation = conversation,
                    products = products,
                    orders = orders,
                    negotiations = negotiations,
                    currentUser = currentUser,
                    preferredCurrency = preferredCurrency,
                    onOrderClick = onOrderClick,
                    onProposeBid = onProposeBid,
                    onUpdateNegotiationStatus = onUpdateNegotiationStatus,
                    onOpenCheckoutForNegotiation = { prod, neg ->
                        negotiationForCheckout = Pair(prod, neg)
                    },
                    onSendMessage = onSendMessage
                )

                // Pending Gift Banner
                if (pendingGiftForChat != null) {
                    PendingGiftBanner(
                        gift = pendingGiftForChat,
                        onOpenGift = onOpenGift
                    )
                }

                // Pinned Message Banner
                val pinnedMessage = remember(messages, pinnedMessageId) {
                    pinnedMessageId?.let { id -> messages.firstOrNull { it.messageId == id } }
                }
                if (pinnedMessage != null) {
                    PinnedMessageBanner(
                        pinnedMessage = pinnedMessage,
                        onJumpToPinned = { jumpToMessage(pinnedMessage.messageId) },
                        onUnpin = {
                            pinnedMessageId = null
                            chatPrefs.edit().remove("pinned_msg_id_$convIdKey").apply()
                        }
                    )
                }

                // In-Chat Search Bar with Match Stepper
                if (isSearchingChat) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            OutlinedTextField(
                                value = chatSearchQuery,
                                onValueChange = { chatSearchQuery = it },
                                placeholder = { Text("Find in chat...", fontSize = 13.sp) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = EmeraldPrimary) },
                                trailingIcon = {
                                    if (chatSearchQuery.isNotBlank()) {
                                        Text(
                                            text = if (matchedMessageIds.isEmpty()) "0/0" else "${activeMatchCursor + 1}/${matchedMessageIds.size}",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (matchedMessageIds.isEmpty()) MaterialTheme.colorScheme.error else EmeraldPrimary,
                                            modifier = Modifier.padding(end = 8.dp)
                                        )
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("chat_message_search_input")
                            )
                            if (matchedMessageIds.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        activeMatchCursor = if (activeMatchCursor > 0) activeMatchCursor - 1 else matchedMessageIds.lastIndex
                                    },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous Match", tint = EmeraldPrimary)
                                }
                                IconButton(
                                    onClick = {
                                        activeMatchCursor = if (activeMatchCursor < matchedMessageIds.lastIndex) activeMatchCursor + 1 else 0
                                    },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next Match", tint = EmeraldPrimary)
                                }
                            }
                            IconButton(
                                onClick = {
                                    isSearchingChat = false
                                    chatSearchQuery = ""
                                },
                                modifier = Modifier.testTag("close_chat_message_search")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close Search", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                // Conversation Timeline + Jump-to-Bottom FAB
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (messages.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFFFF9C4),
                                shadowElevation = 1.dp,
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Lock,
                                        contentDescription = "End-to-end encrypted",
                                        tint = Color(0xFF8D6E63),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Messages and calls are end-to-end encrypted. Send a message, voice note, or product from Isoko to start chatting!",
                                        fontSize = 12.sp,
                                        color = Color(0xFF5D4037)
                                    )
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            groupedEntries.forEachIndexed { idx, entry ->
                                when (entry) {
                                    is String -> {
                                        item(key = "date_hdr_${idx}_$entry") {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                                    shadowElevation = 1.dp
                                                ) {
                                                    Text(
                                                        text = entry,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    is MessageEntity -> {
                                        val prevMsg = groupedEntries.getOrNull(idx - 1) as? MessageEntity
                                        val nextMsg = groupedEntries.getOrNull(idx + 1) as? MessageEntity
                                        val isFirstInGroup = prevMsg == null ||
                                            prevMsg.isOutgoing != entry.isOutgoing ||
                                            prevMsg.senderId != entry.senderId ||
                                            abs(entry.timestamp - prevMsg.timestamp) > 180_000L
                                        val isLastInGroup = nextMsg == null ||
                                            nextMsg.isOutgoing != entry.isOutgoing ||
                                            nextMsg.senderId != entry.senderId ||
                                            abs(nextMsg.timestamp - entry.timestamp) > 180_000L
                                        val senderDisplayName = if (isGroup && !entry.isOutgoing) {
                                            resolveGroupSenderName(entry.senderId, conversation, allConversations)
                                        } else ""

                                        item(key = entry.messageId) {
                                            MessageBubble(
                                                message = entry,
                                                currentUserId = currentUserId,
                                                isGroup = isGroup,
                                                senderDisplayName = senderDisplayName,
                                                isFirstInGroup = isFirstInGroup,
                                                isLastInGroup = isLastInGroup,
                                                isStarred = starredMessageIds.contains(entry.messageId),
                                                isPinned = pinnedMessageId == entry.messageId,
                                                searchQuery = if (isSearchingChat) chatSearchQuery else "",
                                                isActiveSearchMatch = entry.messageId == activeSearchMatchId,
                                                isHighlightedPulse = entry.messageId == highlightedPulseMsgId,
                                                transferState = mediaTransfers[entry.messageId],
                                                onRetryUpload = { onRetryMessageSend(entry.messageId) },
                                                onCancelUpload = { onCancelMediaUpload(entry.messageId) },
                                                onDownloadMedia = { url, type, fileName ->
                                                    onDownloadMedia(entry.messageId, url, type, fileName)
                                                },
                                                onImageClick = { url -> previewImageUrl = url },
                                                onVideoClick = { url -> previewVideoUrl = url },
                                                onLongClick = { selectedReactionMessageId = entry.messageId },
                                                onSwipeReply = {
                                                    editingMessage = null
                                                    replyingToMessage = entry
                                                },
                                                onQuoteClick = { _, quotedExcerpt ->
                                                    val needle = quotedExcerpt.take(28).trim()
                                                    val target = messages.firstOrNull { cand ->
                                                        cand.messageId != entry.messageId &&
                                                            needle.isNotBlank() &&
                                                            (summarizeMessageForQuote(cand).contains(needle, ignoreCase = true) ||
                                                                cand.text.contains(needle, ignoreCase = true))
                                                    }
                                                    if (target != null) {
                                                        jumpToMessage(target.messageId)
                                                    }
                                                },
                                                onCallClick = { isVideoCall ->
                                                    if (conversation != null) {
                                                        if (isGroup) {
                                                            val phones = conversation.memberIds.split(",").map { it.trim() }.filter { it.isNotBlank() }
                                                            onStartGroupCall(conversation.conversationId, callTargetName, phones, isVideoCall)
                                                        } else {
                                                            onStartCall(callTargetName, conversation.participantPhone, isVideoCall)
                                                        }
                                                    }
                                                },
                                                onOrderClick = onOrderClick,
                                                onOrderNow = { prod -> productForQuickOrder = prod },
                                                orders = orders,
                                                products = products,
                                                gifts = gifts,
                                                onOpenGift = onOpenGift,
                                                mediaAutoDownload = mediaAutoDownload,
                                                preferredCurrency = preferredCurrency,
                                                onCallContact = { cName, cPhone, isVid ->
                                                    onStartCall(cName, cPhone, isVid)
                                                },
                                                onDocumentClick = { docMsg ->
                                                    documentToPreview = docMsg
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            if (conversation?.isTyping == true) {
                                item(key = "typing_indicator") {
                                    Row(
                                        modifier = Modifier
                                            .padding(vertical = 6.dp, horizontal = 4.dp)
                                            .fillMaxWidth(),
                                        horizontalArrangement = Arrangement.Start
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            shadowElevation = 1.dp
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                            ) {
                                                Text(
                                                    text = "typing",
                                                    fontSize = 13.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = "...",
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = EmeraldPrimary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Jump-to-Bottom FloatingActionButton with Unread Badge
                        androidx.compose.animation.AnimatedVisibility(
                            visible = !isNearBottom,
                            enter = scaleIn() + fadeIn(),
                            exit = scaleOut() + fadeOut(),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(14.dp)
                        ) {
                            Box(contentAlignment = Alignment.TopEnd) {
                                SmallFloatingActionButton(
                                    onClick = {
                                        coroutineScope.launch {
                                            val lastIdx = (groupedEntries.size - 1).coerceAtLeast(0)
                                            listState.animateScrollToItem(lastIdx)
                                            unseenNewCount = 0
                                        }
                                    },
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    contentColor = EmeraldPrimary,
                                    modifier = Modifier.testTag("chat_scroll_to_bottom_fab")
                                ) {
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Scroll to bottom")
                                }
                                if (unseenNewCount > 0) {
                                    Surface(
                                        shape = CircleShape,
                                        color = EmeraldPrimary,
                                        modifier = Modifier.offset(x = 2.dp, y = (-6).dp)
                                    ) {
                                        Text(
                                            text = if (unseenNewCount > 99) "99+" else unseenNewCount.toString(),
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Expandable Attachment Sheet
                AnimatedVisibility(
                    visible = showAttachmentSheet,
                    enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
                ) {
                    ChatAttachmentSheet(
                        isGroup = isGroup,
                        conversation = conversation,
                        onDocumentClick = {
                            documentLauncher.launch(arrayOf("*/*"))
                        },
                        onGalleryClick = {
                            galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onVideoClick = {
                            videoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        },
                        onCameraClick = { launchCameraWithPermission() },
                        onProductClick = { showProductPickerModal = true },
                        onVoiceClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                isRecordingVoiceNote = true
                            } else {
                                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        onLocationClick = { showLocationPickerDialog = true },
                        onContactClick = { showContactPickerDialog = true },
                        onSendGiftClick = onSendGiftClick,
                        onDismissSheet = { showAttachmentSheet = false }
                    )
                }

                // Searchable Emoji, Sticker & GIF Sheet
                AnimatedVisibility(visible = showEmojiPicker) {
                    EmojiPickerSheet(
                        onEmojiSelected = { emoji -> textInput += emoji },
                        onStickerSelected = { stickerText ->
                            onSendMessage(stickerText, "", "NONE")
                            showEmojiPicker = false
                        },
                        onDismiss = { showEmojiPicker = false }
                    )
                }

                val replyingSenderName = remember(replyingToMessage, isGroup, conversation, allConversations, callTargetName, currentUserId) {
                    val q = replyingToMessage ?: return@remember ""
                    when {
                        q.isOutgoing || q.senderId == currentUserId -> "You"
                        isGroup -> resolveGroupSenderName(q.senderId, conversation, allConversations)
                        else -> callTargetName
                    }
                }

                // Composer Bar (Reply / Edit banners, @mentions, Quick Replies, Live Recorder)
                ChatInputComposer(
                    textInput = textInput,
                    onTextChange = { textInput = it },
                    enterToSend = enterToSend,
                    hapticsEnabled = hapticsEnabled,
                    showEmojiPicker = showEmojiPicker,
                    onToggleEmojiPicker = {
                        showAttachmentSheet = false
                        showEmojiPicker = !showEmojiPicker
                    },
                    onToggleAttachmentSheet = {
                        showEmojiPicker = false
                        showAttachmentSheet = !showAttachmentSheet
                    },
                    onLaunchCamera = launchCameraWithPermission,
                    onSendText = { sendComposedText(textInput) },
                    onStartVoiceRecording = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            isRecordingVoiceNote = true
                        } else {
                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    isBlocked = isContactBlocked,
                    isGroup = isGroup,
                    onUnblockClick = {
                        contactPrefs.edit().putBoolean("blocked_$blockPrefKey", false).apply()
                        isContactBlocked = false
                        Toast.makeText(context, "$callTargetName unblocked", Toast.LENGTH_SHORT).show()
                    },
                    replyingToMessage = replyingToMessage,
                    replyingSenderName = replyingSenderName,
                    onCancelReply = { replyingToMessage = null },
                    editingMessage = editingMessage,
                    onCancelEdit = {
                        editingMessage = null
                        textInput = chatPrefs.getString("draft_$convIdKey", "") ?: ""
                    },
                    showQuickReplies = showQuickReplies,
                    onQuickReplySelect = { phrase -> sendComposedText(phrase) },
                    groupMentionCandidates = groupMentionCandidates,
                    isRecordingVoiceNote = isRecordingVoiceNote,
                    isRecordingPaused = isRecordingPaused,
                    voiceTimerSeconds = voiceTimerSeconds,
                    voiceAmplitudes = voiceAmplitudes,
                    onTogglePauseRecording = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                            try {
                                if (isRecordingPaused) {
                                    mediaRecorder?.resume()
                                } else {
                                    mediaRecorder?.pause()
                                }
                                isRecordingPaused = !isRecordingPaused
                            } catch (_: Exception) {
                            }
                        } else {
                            Toast.makeText(context, "Pause requires Android 7+", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onCancelRecording = {
                        try {
                            mediaRecorder?.stop()
                            mediaRecorder?.release()
                            mediaRecorder = null
                        } catch (_: Exception) {
                        }
                        try {
                            currentRecordedFile?.delete()
                        } catch (_: Exception) {
                        }
                        isRecordingVoiceNote = false
                    },
                    onSendRecording = {
                        val duration = if (voiceTimerSeconds == 0) 2 else voiceTimerSeconds
                        val filePath = currentRecordedFile?.absolutePath ?: ""
                        try {
                            mediaRecorder?.stop()
                            mediaRecorder?.release()
                            mediaRecorder = null
                        } catch (_: Exception) {
                        }
                        val durText = "${duration / 60}:${String.format(Locale.US, "%02d", duration % 60)}"
                        onSendMessage("🎤 Voice Note ($durText)", filePath, "AUDIO")
                        isRecordingVoiceNote = false
                    }
                )
            }
        }
    }

    // Clear Chat Confirmation
    if (showClearChatConfirmation) {
        AlertDialog(
            onDismissRequest = { showClearChatConfirmation = false },
            modifier = Modifier.testTag("clear_chat_dialog"),
            icon = { Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = Color.Red, modifier = Modifier.size(36.dp)) },
            title = { Text("Clear Chat Messages?", fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to clear all messages in this conversation? This action cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearChatConfirmation = false
                        pinnedMessageId = null
                        chatPrefs.edit().remove("pinned_msg_id_$convIdKey").apply()
                        onClearChat()
                        Toast.makeText(context, "Chat history cleared", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red),
                    modifier = Modifier.testTag("confirm_clear_chat_button")
                ) {
                    Text("Clear", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearChatConfirmation = false },
                    modifier = Modifier.testTag("cancel_clear_chat_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Delete Single Message Confirmation
    if (messageToDelete != null) {
        val target = messageToDelete!!
        AlertDialog(
            onDismissRequest = { messageToDelete = null },
            modifier = Modifier.testTag("delete_single_message_dialog"),
            icon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(32.dp)) },
            title = { Text("Delete Message?", fontWeight = FontWeight.Bold) },
            text = { Text("Delete this message from the conversation?") },
            confirmButton = {
                Button(
                    onClick = {
                        messageToDelete = null
                        if (pinnedMessageId == target.messageId) {
                            pinnedMessageId = null
                            chatPrefs.edit().remove("pinned_msg_id_$convIdKey").apply()
                        }
                        onDeleteMessage(target.messageId)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_message_button")
                ) {
                    Text("Delete", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { messageToDelete = null }) { Text("Cancel") }
            }
        )
    }

    // Forward Message Dialog
    if (messageToForward != null) {
        val fwdMsg = messageToForward!!
        ForwardMessageDialog(
            conversations = allConversations,
            currentConversationId = conversation?.conversationId,
            onForwardTo = { targetConv ->
                messageToForward = null
                val forwardedText = if (fwdMsg.mediaType == "NONE" && fwdMsg.text.isNotBlank()) {
                    "↪️ Forwarded: ${parseChatMessage(fwdMsg.text).bodyText}"
                } else {
                    fwdMsg.text
                }
                onForwardMessage(targetConv.conversationId, forwardedText, fwdMsg.mediaUrl, fwdMsg.mediaType)
                val targetName = if (targetConv.isGroup) targetConv.groupTitle.ifBlank { targetConv.participantName } else targetConv.participantName
                Toast.makeText(context, "Forwarded to $targetName", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { messageToForward = null }
        )
    }

    // Message Action + Reaction Dialog
    if (selectedReactionMessageId != null) {
        val targetMsg = messages.firstOrNull { it.messageId == selectedReactionMessageId }
        if (targetMsg != null) {
            val isOutgoing = targetMsg.isOutgoing || targetMsg.senderId == currentUserId || targetMsg.senderId == "usr_self_101"
            val canEdit = isOutgoing && isPureTextMessage(targetMsg)
            MessageActionDialog(
                targetMsg = targetMsg,
                currentUserId = currentUserId,
                isStarred = starredMessageIds.contains(targetMsg.messageId),
                isPinned = pinnedMessageId == targetMsg.messageId,
                onReact = { emoji ->
                    onToggleReaction(targetMsg.messageId, emoji)
                    selectedReactionMessageId = null
                },
                onReply = {
                    editingMessage = null
                    replyingToMessage = targetMsg
                    selectedReactionMessageId = null
                },
                onCopy = {
                    val textToCopy = parseChatMessage(targetMsg.text).bodyText
                    clipboardManager.setText(AnnotatedString(textToCopy))
                    Toast.makeText(context, "Message copied to clipboard", Toast.LENGTH_SHORT).show()
                    selectedReactionMessageId = null
                },
                onForward = {
                    selectedReactionMessageId = null
                    messageToForward = targetMsg
                },
                onTogglePin = {
                    val nextPinned = if (pinnedMessageId == targetMsg.messageId) null else targetMsg.messageId
                    pinnedMessageId = nextPinned
                    if (nextPinned == null) {
                        chatPrefs.edit().remove("pinned_msg_id_$convIdKey").apply()
                        Toast.makeText(context, "Message unpinned", Toast.LENGTH_SHORT).show()
                    } else {
                        chatPrefs.edit().putString("pinned_msg_id_$convIdKey", nextPinned).apply()
                        Toast.makeText(context, "Message pinned to chat", Toast.LENGTH_SHORT).show()
                    }
                    selectedReactionMessageId = null
                },
                onToggleStar = {
                    val updated = starredMessageIds.toMutableSet()
                    val added = if (updated.contains(targetMsg.messageId)) {
                        updated.remove(targetMsg.messageId)
                        false
                    } else {
                        updated.add(targetMsg.messageId)
                        true
                    }
                    starredMessageIds = updated
                    chatPrefs.edit().putStringSet("starred_msgs_$convIdKey", updated.toSet()).apply()
                    Toast.makeText(context, if (added) "Message starred" else "Star removed", Toast.LENGTH_SHORT).show()
                    selectedReactionMessageId = null
                },
                onEdit = if (canEdit) {
                    {
                        replyingToMessage = null
                        editingMessage = targetMsg
                        textInput = parseChatMessage(targetMsg.text).bodyText
                        selectedReactionMessageId = null
                    }
                } else null,
                onDelete = if (isOutgoing) {
                    {
                        selectedReactionMessageId = null
                        messageToDelete = targetMsg
                    }
                } else null,
                onDismiss = { selectedReactionMessageId = null }
            )
        }
    }

    // Media Send Preview with Caption
    if (pendingMediaUpload != null) {
        val upload = pendingMediaUpload!!
        MediaSendPreviewDialog(
            pendingMedia = upload,
            recipientName = callTargetName,
            onSend = { caption ->
                val textPayload = if (caption.isNotBlank()) caption else upload.defaultTitle
                onSendMessage(textPayload, upload.mediaUrl, upload.mediaType)
                pendingMediaUpload = null
            },
            onDismiss = { pendingMediaUpload = null }
        )
    }

    // Starred Messages Dialog
    if (showStarredMessagesDialog) {
        val starredList = remember(messages, starredMessageIds) {
            messages.filter { starredMessageIds.contains(it.messageId) }
        }
        StarredMessagesDialog(
            starredMessages = starredList,
            currentUserId = currentUserId,
            chatTitle = callTargetName,
            onJumpToMessage = { msgId -> jumpToMessage(msgId) },
            onUnstarMessage = { msgId ->
                val updated = starredMessageIds.toMutableSet().apply { remove(msgId) }
                starredMessageIds = updated
                chatPrefs.edit().putStringSet("starred_msgs_$convIdKey", updated.toSet()).apply()
            },
            onDismiss = { showStarredMessagesDialog = false }
        )
    }

    // Chat Wallpaper Customizer Dialog
    if (showWallpaperPicker) {
        WallpaperPickerDialog(
            currentBgColor = selectedBgColor,
            currentPattern = selectedPattern,
            onWallpaperSelected = { color, pattern ->
                selectedBgColor = color
                selectedPattern = pattern
                showWallpaperPicker = false
                val hexColor = "0x" + Integer.toHexString(color.toArgb()).uppercase(Locale.US)
                onUpdateWallpaper(hexColor, pattern)
            },
            onDismiss = { showWallpaperPicker = false }
        )
    }

    if (showContactInfoScreen) {
        ContactInfoScreen(
            conversation = conversation,
            messages = messages,
            onStartCall = onStartCall,
            onBack = { showContactInfoScreen = false },
            currentUser = currentUser,
            allConversations = allConversations,
            products = products,
            orders = orders,
            gifts = gifts,
            friendRequests = friendRequests,
            preferredCurrency = preferredCurrency,
            onSearchChat = {
                showContactInfoScreen = false
                isSearchingChat = true
            },
            onMediaClick = { url, type ->
                showContactInfoScreen = false
                if (type == "VIDEO") previewVideoUrl = url else previewImageUrl = url
            },
            onClearChat = {
                showContactInfoScreen = false
                onClearChat()
            },
            onOpenConversation = { targetId ->
                showContactInfoScreen = false
                onOpenConversation(targetId)
            },
            onTogglePin = onTogglePin,
            onSendGiftClick = onSendGiftClick?.let { callback ->
                { target ->
                    showContactInfoScreen = false
                    callback(target)
                }
            },
            onOpenGift = { gift ->
                showContactInfoScreen = false
                onOpenGift(gift)
            },
            onOpenProduct = { product ->
                showContactInfoScreen = false
                onOrderNow(product)
            },
            onOrderClick = { order ->
                showContactInfoScreen = false
                onOrderClick(order)
            },
            onOpenWallpaperPicker = {
                showContactInfoScreen = false
                showWallpaperPicker = true
            },
            onSendFriendRequest = onSendFriendRequest,
            onBlockStatusChanged = { blocked ->
                isContactBlocked = blocked
            },
            onLoadContactDetails = onLoadContactDetails
        )
    }

    if (showGroupInfoScreen) {
        GroupInfoScreen(
            conversation = conversation,
            currentUser = currentUser,
            messages = messages,
            onUpdateGroupMembers = onUpdateGroupMembers,
            onUpdateGroupDetails = onUpdateGroupDetails,
            onStartCall = onStartCall,
            onStartGroupCall = onStartGroupCall,
            onBack = { showGroupInfoScreen = false },
            onMediaClick = { url, type ->
                showGroupInfoScreen = false
                if (type == "VIDEO") previewVideoUrl = url else previewImageUrl = url
            },
            onSearchChat = {
                showGroupInfoScreen = false
                isSearchingChat = true
            }
        )
    }

    if (productForQuickOrder != null) {
        val quickProd = productForQuickOrder!!
        OrderCheckoutDialog(
            product = quickProd,
            initialBuyerPhone = currentUser?.phone ?: "",
            preferredCurrency = preferredCurrency,
            defaultRegion = defaultRegion,
            onDismiss = { productForQuickOrder = null },
            onCheckCheckoutReadiness = onCheckCheckoutReadiness,
            onVerifyAndSubmitOrder = if (onVerifyAndSubmitOrder != null) {
                { qty, delivMethod, addr, pay, providerId, payerPhone, paymentRef, notes ->
                    onVerifyAndSubmitOrder.invoke(
                        quickProd,
                        qty,
                        delivMethod,
                        addr,
                        pay,
                        providerId,
                        payerPhone,
                        paymentRef,
                        notes
                    )
                }
            } else null,
            onConfirmOrder = { qty, addr, pay, notes ->
                onPlaceOrder(quickProd, qty, addr, pay, notes)
            }
        )
    }

    if (negotiationForCheckout != null) {
        val (negotiatedProduct, negotiation) = negotiationForCheckout!!
        val formattedDealPrice = CurrencyFormatter.formatCompactPrice(
            CurrencyFormatter.toBif(negotiatedProduct.price, negotiatedProduct.currency),
            preferredCurrency
        )
        OrderCheckoutDialog(
            product = negotiatedProduct,
            initialBuyerPhone = currentUser?.phone ?: "",
            preferredCurrency = preferredCurrency,
            defaultRegion = defaultRegion,
            onDismiss = { negotiationForCheckout = null },
            onCheckCheckoutReadiness = onCheckCheckoutReadiness,
            onVerifyAndSubmitOrder = if (onVerifyAndSubmitOrder != null) {
                { qty, delivMethod, addr, pay, providerId, payerPhone, paymentRef, notes ->
                    val res = onVerifyAndSubmitOrder.invoke(
                        negotiatedProduct,
                        qty,
                        delivMethod,
                        addr,
                        pay,
                        providerId,
                        payerPhone,
                        paymentRef,
                        notes
                    )
                    if (res.isSuccess) {
                        onUpdateNegotiationStatus(negotiation.negotiationId, "ORDER_CONFIRMED")
                        onSendMessage(
                            "🛒 TRANSACTION COMPLETED: Order placed for '${negotiatedProduct.title}' at negotiated price of $formattedDealPrice ($pay • $addr)! 🎉",
                            "",
                            ""
                        )
                    }
                    res
                }
            } else null,
            onConfirmOrder = { qty, addr, pay, notes ->
                onPlaceOrder(negotiatedProduct, qty, addr, pay, notes)
                onUpdateNegotiationStatus(negotiation.negotiationId, "ORDER_CONFIRMED")
                onSendMessage(
                    "🛒 TRANSACTION COMPLETED: Order placed for '${negotiatedProduct.title}' at negotiated price of $formattedDealPrice ($pay • $addr)! 🎉",
                    "",
                    ""
                )
            }
        )
    }

    if (showProductPickerModal) {
        ProductShareDialog(
            products = products,
            preferredCurrency = preferredCurrency,
            onProductSelected = { prod ->
                showProductPickerModal = false
                val formattedPrice = CurrencyFormatter.formatPrice(prod.price, preferredCurrency, prod.currency)
                onSendMessage(
                    "🛍️ ${prod.title}\nPrice: $formattedPrice\nSeller: ${prod.sellerName}",
                    prod.imageUrls.firstOrNull() ?: "",
                    "PRODUCT"
                )
            },
            onDismiss = { showProductPickerModal = false }
        )
    }

    if (showLocationPickerDialog) {
        LocationShareDialog(
            defaultRegion = defaultRegion,
            onShareLocation = { locationText ->
                showLocationPickerDialog = false
                onSendMessage("📍 Shared Location: $locationText", "", "LOCATION")
            },
            onDismiss = { showLocationPickerDialog = false }
        )
    }

    if (showContactPickerDialog) {
        ContactShareDialog(
            conversations = allConversations,
            friendRequests = friendRequests,
            currentConversationId = conversation?.conversationId,
            onShareContact = { cName, cPhone ->
                showContactPickerDialog = false
                onSendMessage("👤 Contact: $cName ($cPhone)", "", "CONTACT")
            },
            onDismiss = { showContactPickerDialog = false }
        )
    }

    if (documentToPreview != null) {
        val docMsg = documentToPreview!!
        DocumentPreviewDialog(
            message = docMsg,
            transferState = mediaTransfers[docMsg.messageId],
            onDownload = { url, fileName ->
                onDownloadMedia(docMsg.messageId, url, "FILE", fileName)
            },
            onDismiss = { documentToPreview = null }
        )
    }

    if (previewImageUrl != null) {
        val imgSource = com.example.util.MediaCacheUtils.resolveLocalOrCachedFile(
            context,
            previewImageUrl!!,
            mediaType = "IMAGE"
        )?.absolutePath ?: previewImageUrl!!
        FullScreenMediaViewerDialog(
            mediaUrl = imgSource,
            mediaType = "IMAGE",
            title = callTargetName,
            onDismiss = { previewImageUrl = null }
        )
    }

    if (previewVideoUrl != null) {
        val vidSource = com.example.util.MediaCacheUtils.resolveLocalOrCachedFile(
            context,
            previewVideoUrl!!,
            mediaType = "VIDEO"
        )?.absolutePath ?: previewVideoUrl!!
        FullScreenMediaViewerDialog(
            mediaUrl = vidSource,
            mediaType = "VIDEO",
            title = callTargetName,
            onDismiss = { previewVideoUrl = null }
        )
    }
}
