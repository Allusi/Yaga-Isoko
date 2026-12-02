package com.example

import com.example.ui.screens.updates.DefaultChannelsCatalog
import com.example.ui.screens.updates.StoryBackdropTheme
import com.example.ui.screens.updates.formatCompactCount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesAndChannelsTest {

    @Test
    fun defaultChannelsCatalog_containsPostsWithComments() {
        assertTrue(DefaultChannelsCatalog.channels.isNotEmpty())
        assertTrue(DefaultChannelsCatalog.posts.isNotEmpty())
        assertTrue(DefaultChannelsCatalog.posts.any { it.initialComments.isNotEmpty() })
    }

    @Test
    fun storyBackdropTheme_resolvesExpectedThemeFromMediaUrl() {
        assertEquals(StoryBackdropTheme.SUNSET, StoryBackdropTheme.fromMediaUrl("theme:sunset"))
        assertEquals(StoryBackdropTheme.OCEAN, StoryBackdropTheme.fromMediaUrl("theme:ocean"))
        assertEquals(StoryBackdropTheme.EMERALD, StoryBackdropTheme.fromMediaUrl("unknown"))
    }

    @Test
    fun formatCompactCount_formatsThousandsAndMillions() {
        assertEquals("412", formatCompactCount(412))
        assertEquals("14.2K", formatCompactCount(14205))
        assertEquals("1.5M", formatCompactCount(1500000))
    }
}
