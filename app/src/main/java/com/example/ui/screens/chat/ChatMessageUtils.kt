package com.example.ui.screens.chat

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.MessageEntity
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldLight
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private const val REPLY_SEPARATOR = "\n━━━\n"
private const val EDITED_SUFFIX = " (edited)"

data class ParsedChatMessage(
    val quotedSender: String? = null,
    val quotedExcerpt: String? = null,
    val bodyText: String,
    val isEdited: Boolean = false
)

fun encodeQuotedReply(quotedSender: String, quotedText: String, replyBody: String): String {
    val cleanSender = quotedSender.replace("\n", " ").trim().ifBlank { "Message" }
    val cleanExcerpt = quotedText
        .substringAfter(REPLY_SEPARATOR)
        .replace("\n", " ")
        .trim()
        .take(90)
        .ifBlank { "Attachment" }
    return "↩️ $cleanSender · $cleanExcerpt$REPLY_SEPARATOR$replyBody"
}

fun parseChatMessage(rawText: String): ParsedChatMessage {
    val isEdited = rawText.endsWith(EDITED_SUFFIX)
    val base = if (isEdited) rawText.removeSuffix(EDITED_SUFFIX) else rawText
    return if (base.startsWith("↩️ ") && base.contains(REPLY_SEPARATOR)) {
        val header = base.substringBefore(REPLY_SEPARATOR).removePrefix("↩️ ").trim()
        val body = base.substringAfter(REPLY_SEPARATOR)
        val sender = header.substringBefore(" · ", "Message").trim()
        val excerpt = header.substringAfter(" · ", header).trim()
        ParsedChatMessage(
            quotedSender = sender,
            quotedExcerpt = excerpt,
            bodyText = body,
            isEdited = isEdited
        )
    } else {
        ParsedChatMessage(bodyText = base, isEdited = isEdited)
    }
}

fun markTextAsEdited(rawText: String): String {
    val clean = rawText.trim()
    return if (clean.endsWith(EDITED_SUFFIX)) clean else "$clean$EDITED_SUFFIX"
}

fun summarizeMessageForQuote(msg: MessageEntity): String {
    return when {
        msg.mediaType == "AUDIO" || msg.text.contains("Voice Note") -> "🎤 Voice Note"
        msg.mediaType == "IMAGE" -> msg.text.takeIf { it.isNotBlank() && it != "Photo" } ?: "📷 Photo"
        msg.mediaType == "VIDEO" -> msg.text.takeIf { it.isNotBlank() } ?: "📹 Video"
        msg.mediaType == "FILE" -> "📄 ${msg.text.ifBlank { "Document" }}"
        msg.mediaType == "GIFT" -> "🎁 Yaga Gift Box"
        msg.mediaType == "LOCATION" -> msg.text.ifBlank { "📍 Shared Location" }
        msg.mediaType == "CONTACT" -> msg.text.ifBlank { "👤 Contact Card" }
        else -> parseChatMessage(msg.text).bodyText
    }
}

fun isPureTextMessage(message: MessageEntity): Boolean {
    return message.text.isNotBlank() &&
        message.mediaType != "GIFT" &&
        message.mediaType != "PRODUCT" &&
        !message.text.startsWith("🛍️") &&
        message.mediaType != "FILE" &&
        message.mediaType != "AUDIO" &&
        message.mediaType != "CALL" &&
        message.mediaType != "LOCATION" &&
        !message.text.startsWith("📍") &&
        message.mediaType != "CONTACT" &&
        !message.text.startsWith("👤") &&
        !message.text.contains("Voice Call") &&
        !message.text.contains("Video Call") &&
        !message.text.contains("Missed Call")
}

fun resolveGroupSenderName(
    senderId: String,
    conversation: ConversationEntity?,
    allConversations: List<ConversationEntity>
): String {
    if (senderId.isBlank()) return "Member"
    val directConv = allConversations.firstOrNull {
        !it.isGroup && (it.participantId == senderId || it.participantPhone.filter { c -> c.isDigit() }.takeLast(8) == senderId.filter { c -> c.isDigit() }.takeLast(8))
    }
    if (directConv != null && directConv.participantName.isNotBlank()) {
        return directConv.participantName
    }
    return when {
        senderId.startsWith("usr_") -> "Member ${senderId.removePrefix("usr_").take(6)}"
        senderId.length > 10 -> "Member ${senderId.takeLast(4)}"
        else -> senderId
    }
}

fun senderAccentColor(senderId: String): Color {
    val palette = listOf(
        EmeraldPrimary,
        Color(0xFF0284C7),
        Color(0xFFD97706),
        Color(0xFF9333EA),
        Color(0xFFDB2777),
        Color(0xFF0D9488)
    )
    return palette[abs(senderId.hashCode()) % palette.size]
}

fun buildRichMessageAnnotatedString(
    text: String,
    searchQuery: String,
    linkColor: Color,
    mentionColor: Color = EmeraldDark
): AnnotatedString {
    val urlRegex = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)
    val phoneRegex = Regex("""(?<!\w)(?:\+?\d[\d\s\-]{6,14}\d)(?!\w)""")
    val mentionRegex = Regex("""@[A-Za-z0-9_.-]+""")

    return buildAnnotatedString {
        append(text)

        urlRegex.findAll(text).forEach { match ->
            addLink(
                url = LinkAnnotation.Url(
                    url = match.value,
                    styles = TextLinkStyles(
                        style = SpanStyle(
                            color = linkColor,
                            fontWeight = FontWeight.SemiBold,
                            textDecoration = TextDecoration.Underline
                        )
                    )
                ),
                start = match.range.first,
                end = match.range.last + 1
            )
        }

        phoneRegex.findAll(text).forEach { match ->
            val overlappedByUrl = urlRegex.findAll(text).any { u ->
                match.range.first >= u.range.first && match.range.last <= u.range.last
            }
            if (!overlappedByUrl) {
                val digits = match.value.filter { it.isDigit() || it == '+' }
                if (digits.count { it.isDigit() } >= 7) {
                    addLink(
                        url = LinkAnnotation.Url(
                            url = "tel:$digits",
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = linkColor,
                                    fontWeight = FontWeight.Medium,
                                    textDecoration = TextDecoration.Underline
                                )
                            )
                        ),
                        start = match.range.first,
                        end = match.range.last + 1
                    )
                }
            }
        }

        mentionRegex.findAll(text).forEach { match ->
            addStyle(
                style = SpanStyle(
                    color = mentionColor,
                    fontWeight = FontWeight.Bold
                ),
                start = match.range.first,
                end = match.range.last + 1
            )
        }

        val query = searchQuery.trim()
        if (query.isNotEmpty()) {
            var idx = text.indexOf(query, ignoreCase = true)
            while (idx >= 0) {
                addStyle(
                    style = SpanStyle(
                        background = GoldLight.copy(alpha = 0.65f),
                        color = Color.Black,
                        fontWeight = FontWeight.Bold
                    ),
                    start = idx,
                    end = idx + query.length
                )
                idx = text.indexOf(query, startIndex = idx + query.length, ignoreCase = true)
            }
        }
    }
}

fun copyUriToLocalStorage(context: Context, uri: Uri, prefix: String): Pair<String, String>? {
    return try {
        val rawName = getFileNameFromUri(context, uri)
        val mimeType = try {
            context.contentResolver.getType(uri)
        } catch (_: Exception) {
            null
        }
        val inferredExt = mimeType?.let {
            android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(it)
        } ?: when (prefix) {
            "vid" -> "mp4"
            "img" -> "jpg"
            "aud" -> "m4a"
            else -> "bin"
        }
        val displayName = rawName?.takeIf { it.isNotBlank() } ?: "${prefix}_${System.currentTimeMillis()}.$inferredExt"
        val sanitizedName = com.example.util.MediaCacheUtils.sanitizeStorageFileName(displayName, inferredExt)
        val inputStream = context.contentResolver.openInputStream(uri) ?: return null
        val mediaDir = File(context.filesDir, "sent_media").apply { if (!exists()) mkdirs() }
        val file = File(mediaDir, "${prefix}_${System.currentTimeMillis()}_$sanitizedName")
        inputStream.use { input ->
            FileOutputStream(file).use { outputStream ->
                input.copyTo(outputStream, bufferSize = 64 * 1024)
            }
        }
        Pair(displayName, file.absolutePath)
    } catch (e: Exception) {
        Log.e("ChatDetailScreen", "Error copying uri: ${e.message}")
        null
    }
}

fun getFileNameFromUri(context: Context, uri: Uri): String? {
    var result: String? = null
    if (uri.scheme == "content") {
        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex != -1) {
                        result = cursor.getString(nameIndex)
                    }
                }
            }
        } catch (_: Exception) {
        }
    }
    if (result == null) {
        result = uri.path
        val cut = result?.lastIndexOf('/')
        if (cut != null && cut != -1) {
            result = result?.substring(cut + 1)
        }
    }
    return result
}

fun formatChatDateHeader(timestamp: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
    val today = Calendar.getInstance()
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    return when {
        cal.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) -> "TODAY"
        cal.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR) -> "YESTERDAY"
        else -> SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(Date(timestamp)).uppercase(Locale.getDefault())
    }
}
