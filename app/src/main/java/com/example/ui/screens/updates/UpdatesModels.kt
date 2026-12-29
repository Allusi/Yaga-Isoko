package com.example.ui.screens.updates

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.example.R
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.Locale

data class ChannelComment(
    val commentId: String,
    val authorName: String,
    val authorAvatar: String = "",
    val isChannelAdmin: Boolean = false,
    val text: String,
    val timeAgo: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val initialLikes: Int = 0
)

data class ChannelPost(
    val postId: String,
    val channelId: String,
    val author: String,
    val categoryTag: String,
    val text: String,
    val timeAgo: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val initialLikes: Int,
    val initialShares: Int = 0,
    @DrawableRes val imageRes: Int? = null,
    val imageUrl: String = "",
    val isPinned: Boolean = false,
    val initialComments: List<ChannelComment> = emptyList()
)

data class MarketChannel(
    val id: String,
    val name: String,
    val handle: String,
    val description: String,
    val initialFollowers: Int,
    val category: String,
    val avatarInitial: String,
    val avatarColorHex: Long,
    val isVerified: Boolean = true,
    val isOwnedByMe: Boolean = false,
    val ownerId: String = ""
) {
    val avatarBg: Color get() = Color(avatarColorHex)
}

enum class StoryBackdropTheme(
    val key: String,
    val label: String,
    val colors: List<Color>
) {
    EMERALD("emerald", "Emerald", listOf(Color(0xFF065F46), Color(0xFF16A34A), Color(0xFF34D399))),
    SUNSET("sunset", "Sunset", listOf(Color(0xFF9A3412), Color(0xFFEA580C), Color(0xFFFBBF24))),
    OCEAN("ocean", "Tanganyika", listOf(Color(0xFF0F172A), Color(0xFF0369A1), Color(0xFF22D3EE))),
    INDIGO("indigo", "Royal", listOf(Color(0xFF312E81), Color(0xFF6366F1), Color(0xFFA855F7))),
    BERRY("berry", "Market Rose", listOf(Color(0xFF881337), Color(0xFFE11D48), Color(0xFFFB7185)));

    fun brush(): Brush = Brush.linearGradient(colors = colors)

    companion object {
        fun fromMediaUrl(mediaUrl: String): StoryBackdropTheme {
            val key = mediaUrl.removePrefix("theme:").trim().lowercase()
            return entries.firstOrNull { it.key == key } ?: EMERALD
        }
    }
}

private data class UpdatesPersistedState(
    val followedChannelIds: Set<String> = setOf("chan_isoko_official", "chan_bu_agri"),
    val lovedPostIds: Set<String> = emptySet(),
    val lovedCommentIds: Set<String> = emptySet(),
    val lovedStoryIds: Set<String> = emptySet(),
    val viewedStoryIds: Set<String> = emptySet(),
    val savedPostIds: Set<String> = emptySet(),
    val customCommentsByPost: Map<String, List<ChannelComment>> = emptyMap(),
    val extraSharesByPost: Map<String, Int> = emptyMap(),
    val customChannels: List<MarketChannel> = emptyList(),
    val customPosts: List<ChannelPost> = emptyList()
)

class UpdatesLocalStore(context: Context) {
    private val prefs = context.getSharedPreferences("yaga_updates_channels_store", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val stateKey = "updates_persisted_state_v1"

    private var cachedState: UpdatesPersistedState = loadStateInternal()

    private fun loadStateInternal(): UpdatesPersistedState {
        val raw = prefs.getString(stateKey, null) ?: return UpdatesPersistedState()
        return try {
            val type = object : TypeToken<UpdatesPersistedState>() {}.type
            gson.fromJson<UpdatesPersistedState>(raw, type) ?: UpdatesPersistedState()
        } catch (_: Exception) {
            UpdatesPersistedState()
        }
    }

    private fun saveState(newState: UpdatesPersistedState) {
        cachedState = newState
        prefs.edit().putString(stateKey, gson.toJson(newState)).apply()
    }

    fun getFollowedChannelIds(): Set<String> = cachedState.followedChannelIds
    fun getLovedPostIds(): Set<String> = cachedState.lovedPostIds
    fun getLovedCommentIds(): Set<String> = cachedState.lovedCommentIds
    fun getLovedStoryIds(): Set<String> = cachedState.lovedStoryIds
    fun getViewedStoryIds(): Set<String> = cachedState.viewedStoryIds
    fun getSavedPostIds(): Set<String> = cachedState.savedPostIds
    fun getCustomCommentsMap(): Map<String, List<ChannelComment>> = cachedState.customCommentsByPost
    fun getExtraSharesMap(): Map<String, Int> = cachedState.extraSharesByPost
    fun getCustomChannels(): List<MarketChannel> = cachedState.customChannels
    fun getCustomPosts(): List<ChannelPost> = cachedState.customPosts

    fun toggleFollowChannel(channelId: String): Set<String> {
        val next = if (cachedState.followedChannelIds.contains(channelId)) {
            cachedState.followedChannelIds - channelId
        } else {
            cachedState.followedChannelIds + channelId
        }
        saveState(cachedState.copy(followedChannelIds = next))
        return next
    }

    fun toggleLovePost(postId: String): Set<String> {
        val next = if (cachedState.lovedPostIds.contains(postId)) {
            cachedState.lovedPostIds - postId
        } else {
            cachedState.lovedPostIds + postId
        }
        saveState(cachedState.copy(lovedPostIds = next))
        return next
    }

    fun toggleLoveComment(commentId: String): Set<String> {
        val next = if (cachedState.lovedCommentIds.contains(commentId)) {
            cachedState.lovedCommentIds - commentId
        } else {
            cachedState.lovedCommentIds + commentId
        }
        saveState(cachedState.copy(lovedCommentIds = next))
        return next
    }

    fun toggleLoveStory(storyId: String): Set<String> {
        val next = if (cachedState.lovedStoryIds.contains(storyId)) {
            cachedState.lovedStoryIds - storyId
        } else {
            cachedState.lovedStoryIds + storyId
        }
        saveState(cachedState.copy(lovedStoryIds = next))
        return next
    }

    fun markStoryViewed(storyId: String): Set<String> {
        if (cachedState.viewedStoryIds.contains(storyId)) return cachedState.viewedStoryIds
        val next = cachedState.viewedStoryIds + storyId
        saveState(cachedState.copy(viewedStoryIds = next))
        return next
    }

    fun toggleSavePost(postId: String): Set<String> {
        val next = if (cachedState.savedPostIds.contains(postId)) {
            cachedState.savedPostIds - postId
        } else {
            cachedState.savedPostIds + postId
        }
        saveState(cachedState.copy(savedPostIds = next))
        return next
    }

    fun addComment(postId: String, comment: ChannelComment): Map<String, List<ChannelComment>> {
        val currentMap = cachedState.customCommentsByPost.toMutableMap()
        val list = (currentMap[postId] ?: emptyList()) + comment
        currentMap[postId] = list
        saveState(cachedState.copy(customCommentsByPost = currentMap))
        return currentMap
    }

    fun incrementShare(postId: String): Map<String, Int> {
        val currentMap = cachedState.extraSharesByPost.toMutableMap()
        currentMap[postId] = (currentMap[postId] ?: 0) + 1
        saveState(cachedState.copy(extraSharesByPost = currentMap))
        return currentMap
    }

    fun addCustomChannel(channel: MarketChannel): List<MarketChannel> {
        val nextChannels = listOf(channel) + cachedState.customChannels
        val nextFollows = cachedState.followedChannelIds + channel.id
        saveState(cachedState.copy(customChannels = nextChannels, followedChannelIds = nextFollows))
        return nextChannels
    }

    fun addCustomPost(post: ChannelPost): List<ChannelPost> {
        val nextPosts = listOf(post) + cachedState.customPosts
        saveState(cachedState.copy(customPosts = nextPosts))
        return nextPosts
    }
}

object DefaultChannelsCatalog {
    val channels: List<MarketChannel> = listOf(
        MarketChannel(
            id = "chan_isoko_official",
            name = "Yaga Isoko Official",
            handle = "@yagaisoko",
            description = "Official updates from Yaga Isoko Burundi. Discover new marketplace features, verified seller spotlights, mobile money payment tips, and safety notices.",
            initialFollowers = 14205,
            category = "App Updates",
            avatarInitial = "YI",
            avatarColorHex = 0xFF16A34A,
            isVerified = true
        ),
        MarketChannel(
            id = "chan_bu_agri",
            name = "Bujumbura Agri-Trade",
            handle = "@buja_agritrade",
            description = "Daily fresh crop prices, Kayanza & Ngozi harvest schedules, and wholesale transport routes connecting local farmers directly with market traders.",
            initialFollowers = 8410,
            category = "Agriculture",
            avatarInitial = "BA",
            avatarColorHex = 0xFF0D9488,
            isVerified = true
        ),
        MarketChannel(
            id = "chan_gitega_crafts",
            name = "Gitega Artisanal Crafts",
            handle = "@gitega_crafts",
            description = "Curated showcase of handmade Burundian Agaseke peace baskets, royal hand-carved drums, pottery, and cultural decor crafted in Gitega.",
            initialFollowers = 3120,
            category = "Handmade & Crafts",
            avatarInitial = "GC",
            avatarColorHex = 0xFFD97706,
            isVerified = true
        ),
        MarketChannel(
            id = "chan_tech_bi",
            name = "Rohero Tech & Deals",
            handle = "@rohero_tech",
            description = "Verified smartphone listings, solar kits, laptop deals, and trusted repair shops across Bujumbura, Gitega, and Ngozi.",
            initialFollowers = 6840,
            category = "Tech & Deals",
            avatarInitial = "RT",
            avatarColorHex = 0xFF4F46E5,
            isVerified = true
        ),
        MarketChannel(
            id = "chan_tanganyika_fresh",
            name = "Tanganyika Fresh Catch",
            handle = "@tanganyika_fresh",
            description = "Morning Mukeke and Ndagala boat arrivals from Rumonge & Nyanza-Lac, plus cold-chain delivery schedules to Bujumbura.",
            initialFollowers = 5390,
            category = "Food & Market",
            avatarInitial = "TF",
            avatarColorHex = 0xFF0284C7,
            isVerified = true
        )
    )

    val posts: List<ChannelPost> = listOf(
        ChannelPost(
            postId = "post_isoko_launch",
            channelId = "chan_isoko_official",
            author = "Yaga Isoko Official",
            categoryTag = "Announcement",
            text = "Version 2.4 is officially live across Burundi! Explore Public Channels with Facebook-style interactive posts, Love reactions, live comments, and verified Lumicash / Ecocash / COD checkout on Isoko.",
            timeAgo = "42m ago",
            timestampMs = System.currentTimeMillis() - 42 * 60 * 1000L,
            initialLikes = 412,
            initialShares = 38,
            imageRes = R.drawable.img_isoko_banner_1785679610011,
            isPinned = true,
            initialComments = listOf(
                ChannelComment(
                    commentId = "c_101",
                    authorName = "Jean-Claude Ndayisenga",
                    text = "Love the new Public Channels layout! Finding verified sellers in Bujumbura is so much faster now.",
                    timeAgo = "28m ago",
                    initialLikes = 19
                ),
                ChannelComment(
                    commentId = "c_102",
                    authorName = "Yaga Isoko Official",
                    isChannelAdmin = true,
                    text = "Murakoze Jean-Claude! Stay tuned — seller live broadcasts are coming next.",
                    timeAgo = "15m ago",
                    initialLikes = 11
                )
            )
        ),
        ChannelPost(
            postId = "post_bu_avocados",
            channelId = "chan_bu_agri",
            author = "Bujumbura Agri-Trade",
            categoryTag = "Harvest Alert",
            text = "Fresh Kayanza Hass avocados and golden mangoes arrive at Cotebu Market tomorrow at 6:30 AM! Wholesale crates start at 38,000 BIF. Tap 'Isoko' to message verified cooperative growers directly.",
            timeAgo = "2h ago",
            timestampMs = System.currentTimeMillis() - 2 * 60 * 60 * 1000L,
            initialLikes = 164,
            initialShares = 29,
            imageRes = R.drawable.img_channel_agri_harvest_1796200990189,
            initialComments = listOf(
                ChannelComment(
                    commentId = "c_201",
                    authorName = "Aline Uwimana",
                    text = "Can we reserve 3 crates for delivery to Kamenge?",
                    timeAgo = "1h ago",
                    initialLikes = 6
                ),
                ChannelComment(
                    commentId = "c_202",
                    authorName = "Bujumbura Agri-Trade",
                    isChannelAdmin = true,
                    text = "Yes Aline! Open the Kayanza Cooperative listing on Isoko to lock in morning delivery.",
                    timeAgo = "49m ago",
                    initialLikes = 8
                )
            )
        ),
        ChannelPost(
            postId = "post_gitega_drums",
            channelId = "chan_gitega_crafts",
            author = "Gitega Artisanal Crafts",
            categoryTag = "Artisan Spotlight",
            text = "New collection of handwoven Agaseke peace baskets and polished hand-carved drums is ready! Every piece is crafted by women's & youth cooperatives in Gitega Province with nationwide delivery.",
            timeAgo = "4h ago",
            timestampMs = System.currentTimeMillis() - 4 * 60 * 60 * 1000L,
            initialLikes = 95,
            initialShares = 14,
            imageRes = R.drawable.img_channel_gitega_crafts_1796200991059,
            initialComments = listOf(
                ChannelComment(
                    commentId = "c_301",
                    authorName = "Diane Kaze",
                    text = "The geometric weaving on those red-and-black baskets is stunning!",
                    timeAgo = "3h ago",
                    initialLikes = 5
                )
            )
        ),
        ChannelPost(
            postId = "post_rohero_solar",
            channelId = "chan_tech_bi",
            author = "Rohero Tech & Deals",
            categoryTag = "Price Watch",
            text = "Weekly Bujumbura Price Watch: 20,000mAh Fast-Charge Solar Power Banks are trending at 65,000 BIF, and refurbished laptops with 6-month shop warranty start at 420,000 BIF. Always verify seller ratings before ordering!",
            timeAgo = "6h ago",
            timestampMs = System.currentTimeMillis() - 6 * 60 * 60 * 1000L,
            initialLikes = 128,
            initialShares = 22,
            initialComments = listOf(
                ChannelComment(
                    commentId = "c_401",
                    authorName = "Patrick Niyonzima",
                    text = "Picked up one of those solar banks last week — holds 4 full phone charges easily.",
                    timeAgo = "4h ago",
                    initialLikes = 9
                )
            )
        ),
        ChannelPost(
            postId = "post_isoko_safety",
            channelId = "chan_isoko_official",
            author = "Yaga Isoko Official",
            categoryTag = "Safety Tip",
            text = "Trading Safely on Isoko: Look for the Gold Verified badge on shops, keep your negotiation messages inside Yaga Chat, and use verified checkout or Pay on Delivery when meeting in public market zones.",
            timeAgo = "Yesterday",
            timestampMs = System.currentTimeMillis() - 22 * 60 * 60 * 1000L,
            initialLikes = 231,
            initialShares = 41,
            initialComments = listOf(
                ChannelComment(
                    commentId = "c_501",
                    authorName = "Eric Habimana",
                    text = "Very helpful reminder for first-time buyers!",
                    timeAgo = "18h ago",
                    initialLikes = 4
                )
            )
        ),
        ChannelPost(
            postId = "post_tanganyika_fish",
            channelId = "chan_tanganyika_fresh",
            author = "Tanganyika Fresh Catch",
            categoryTag = "Morning Catch",
            text = "Rumonge morning boat landing report: Fresh silver Ndagala and Lake Tanganyika Mukeke packed in ice boxes heading to Bujumbura Central & Ruziba markets before noon.",
            timeAgo = "Yesterday",
            timestampMs = System.currentTimeMillis() - 26 * 60 * 60 * 1000L,
            initialLikes = 119,
            initialShares = 17,
            initialComments = emptyList()
        )
    )
}

fun formatCompactCount(count: Int): String {
    return when {
        count >= 1_000_000 -> String.format(Locale.getDefault(), "%.1fM", count / 1_000_000f).replace(".0M", "M")
        count >= 1_000 -> String.format(Locale.getDefault(), "%.1fK", count / 1_000f).replace(".0K", "K")
        else -> count.toString()
    }
}
