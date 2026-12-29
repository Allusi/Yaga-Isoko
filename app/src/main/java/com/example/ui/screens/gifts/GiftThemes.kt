package com.example.ui.screens.gifts

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldLight

data class GiftWrapThemeStyle(
    val id: String,
    val label: String,
    val gradientColors: List<Color>,
    val accentColor: Color,
    val badgeBg: Color,
    val badgeText: Color
) {
    fun brush(): Brush = Brush.linearGradient(colors = gradientColors)
}

object GiftThemes {
    val occasions = listOf(
        "Birthday",
        "Celebration",
        "Thank You",
        "Wedding",
        "Just Because"
    )

    val wrapStyles = listOf(
        GiftWrapThemeStyle(
            id = "ROYAL_GOLD",
            label = "Royal Gold",
            gradientColors = listOf(Color(0xFF78350F), Color(0xFFB45309), GoldAccent),
            accentColor = GoldLight,
            badgeBg = Color(0xFFFEF3C7),
            badgeText = Color(0xFF92400E)
        ),
        GiftWrapThemeStyle(
            id = "EMERALD_SILK",
            label = "Emerald Silk",
            gradientColors = listOf(Color(0xFF064E3B), EmeraldDark, EmeraldPrimary),
            accentColor = GoldLight,
            badgeBg = Color(0xFFD1FAE5),
            badgeText = Color(0xFF065F46)
        ),
        GiftWrapThemeStyle(
            id = "ROSE_VELVET",
            label = "Rose Velvet",
            gradientColors = listOf(Color(0xFF881337), Color(0xFFBE123C), Color(0xFFE11D48)),
            accentColor = Color(0xFFFDE68A),
            badgeBg = Color(0xFFFFE4E6),
            badgeText = Color(0xFF9F1239)
        ),
        GiftWrapThemeStyle(
            id = "STARLIGHT_BLUE",
            label = "Starlight Blue",
            gradientColors = listOf(Color(0xFF1E1B4B), Color(0xFF312E81), Color(0xFF4338CA)),
            accentColor = Color(0xFFFDE047),
            badgeBg = Color(0xFFE0E7FF),
            badgeText = Color(0xFF3730A3)
        )
    )

    fun styleFor(themeId: String): GiftWrapThemeStyle {
        return wrapStyles.firstOrNull { it.id.equals(themeId, ignoreCase = true) } ?: wrapStyles.first()
    }

    fun statusDisplay(status: String): Triple<String, Color, Color> {
        return when (status) {
            "PENDING_RECIPIENT" -> Triple("Awaiting Unwrap", Color(0xFFFEF3C7), Color(0xFF92400E))
            "ACCEPTED" -> Triple("Delivery Confirmed", Color(0xFFDBEAFE), Color(0xFF1E40AF))
            "CONFIRMED" -> Triple("Seller Preparing", Color(0xFFE0E7FF), Color(0xFF3730A3))
            "SHIPPED" -> Triple("On the Way", Color(0xFFEDE9FE), Color(0xFF5B21B6))
            "DELIVERED" -> Triple("Delivered", Color(0xFFD1FAE5), Color(0xFF065F46))
            "DECLINED" -> Triple("Declined", Color(0xFFFEE2E2), Color(0xFF991B1B))
            else -> Triple(status, Color(0xFFF3F4F6), Color(0xFF374151))
        }
    }
}
