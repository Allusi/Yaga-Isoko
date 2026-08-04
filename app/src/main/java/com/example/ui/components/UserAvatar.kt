package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.theme.*
import kotlin.math.abs

@Composable
fun UserAvatar(
    name: String,
    avatarUrl: String?,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    testTag: String? = null
) {
    // Generate fallback initials (up to 2 characters)
    val initials = remember(name) {
        val cleanedName = name.trim()
        if (cleanedName.isBlank()) {
            "?"
        } else {
            val words = cleanedName.split(Regex("\\s+")).filter { it.isNotBlank() }
            if (words.isEmpty()) {
                "?"
            } else if (words.size == 1) {
                val first = words[0]
                if (first.length >= 2) {
                    first.take(2).uppercase()
                } else {
                    first.uppercase()
                }
            } else {
                val firstInit = words[0].firstOrNull()?.toString() ?: ""
                val secondInit = words[1].firstOrNull()?.toString() ?: ""
                (firstInit + secondInit).uppercase()
            }
        }
    }

    // Dynamic color pairing matching the app's predefined avatar palette
    val (backgroundColor, textColor) = remember(name) {
        val colors = listOf(
            AvatarIndigoBg to AvatarIndigoText,
            AvatarEmeraldBg to AvatarEmeraldText,
            AvatarOrangeBg to AvatarOrangeText,
            AvatarPinkBg to AvatarPinkText
        )
        if (name.isBlank()) {
            Color.LightGray to Color.DarkGray
        } else {
            val index = abs(name.hashCode()) % colors.size
            colors[index]
        }
    }

    // State to track if image loading succeeded
    var isImageLoaded by remember(avatarUrl) { mutableStateOf(false) }

    val finalModifier = modifier
        .size(size)
        .clip(CircleShape)
        .run {
            if (testTag != null) this.testTag(testTag) else this
        }

    Box(
        modifier = finalModifier,
        contentAlignment = Alignment.Center
    ) {
        // Initials fallback background always rendered as a solid base or direct fallback
        Box(
            modifier = Modifier
                .size(size)
                .background(backgroundColor),
            contentAlignment = Alignment.Center
        ) {
            val fontSize = (size.value * 0.4f).coerceAtLeast(10f).sp
            Text(
                text = initials,
                color = textColor,
                fontSize = fontSize,
                fontWeight = FontWeight.Bold
            )
        }

        // Render profile image on top if a URL is provided
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = "Profile image of $name",
                contentScale = ContentScale.Crop,
                onSuccess = { isImageLoaded = true },
                onError = { isImageLoaded = false },
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
            )
        }
    }
}
