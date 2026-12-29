package com.example.ui.screens.updates.dating

import org.json.JSONArray
import org.json.JSONObject

enum class DatingGender(val wireValue: String, val label: String) {
    WOMAN("WOMAN", "Woman"),
    MAN("MAN", "Man"),
    NON_BINARY("NON_BINARY", "Non-binary"),
    OTHER("OTHER", "Other");

    companion object {
        fun fromWire(raw: String): DatingGender =
            entries.firstOrNull { it.wireValue.equals(raw.trim(), ignoreCase = true) } ?: OTHER
    }
}

enum class DatingIntent(val wireValue: String, val label: String, val shortLabel: String) {
    SERIOUS("SERIOUS", "Serious Relationship", "Serious"),
    MARRIAGE("MARRIAGE", "Marriage-Minded", "Marriage"),
    FRIENDSHIP("FRIENDSHIP", "Friendship First", "Friends"),
    CASUAL("CASUAL", "Casual Dating", "Casual");

    companion object {
        fun fromWire(raw: String): DatingIntent =
            entries.firstOrNull { it.wireValue.equals(raw.trim(), ignoreCase = true) } ?: SERIOUS
    }
}

enum class SwipeAction(val wireValue: String) {
    LIKE("LIKE"),
    PASS("PASS"),
    SUPER_LIKE("SUPER_LIKE");

    companion object {
        fun fromWire(raw: String): SwipeAction? =
            entries.firstOrNull { it.wireValue.equals(raw.trim(), ignoreCase = true) }
    }
}

enum class ReportReason(val wireValue: String, val label: String) {
    HARASSMENT("HARASSMENT", "Harassment or abusive messages"),
    FAKE_PROFILE("FAKE_PROFILE", "Fake profile or impersonation"),
    SPAM("SPAM", "Spam or scam attempt"),
    UNDERAGE("UNDERAGE", "Appears to be under 18"),
    INAPPROPRIATE_CONTENT("INAPPROPRIATE_CONTENT", "Inappropriate photos or bio"),
    SAFETY_CONCERN("SAFETY_CONCERN", "Offline safety concern"),
    OTHER("OTHER", "Other reason")
}

data class DatingProfile(
    val userId: String,
    val displayName: String,
    val age: Int,
    val gender: DatingGender = DatingGender.OTHER,
    val interestedIn: List<DatingGender> = listOf(DatingGender.WOMAN, DatingGender.MAN),
    val lookingFor: DatingIntent = DatingIntent.SERIOUS,
    val city: String = "Bujumbura",
    val neighborhood: String = "",
    val bio: String = "",
    val interests: List<String> = emptyList(),
    val photoUrls: List<String> = emptyList(),
    val isActive: Boolean = true,
    val isVerified: Boolean = false,
    val hidePhoneUntilShared: Boolean = true,
    val ageConfirmed18Plus: Boolean = false,
    val minAgePref: Int = 18,
    val maxAgePref: Int = 50,
    val lastActiveAtMs: Long = System.currentTimeMillis()
) {
    val isRecentlyActive: Boolean
        get() = (System.currentTimeMillis() - lastActiveAtMs) in 0L..(24L * 60L * 60L * 1000L)

    val locationLabel: String
        get() = if (neighborhood.isNotBlank()) "$neighborhood, $city" else city

    fun toUpsertJson(): JSONObject = JSONObject().apply {
        put("user_id", userId)
        put("display_name", displayName.trim().take(40))
        put("age", age.coerceIn(18, 99))
        put("gender", gender.wireValue)
        put("interested_in", JSONArray(interestedIn.map { it.wireValue }.distinct()))
        put("looking_for", lookingFor.wireValue)
        put("city", city.trim().ifBlank { "Bujumbura" })
        put("neighborhood", neighborhood.trim().take(60))
        put("bio", bio.trim().take(400))
        put("interests", JSONArray(interests.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(8)))
        put("photo_urls", JSONArray(photoUrls.filter { it.isNotBlank() }.distinct().take(6)))
        put("is_active", isActive)
        put("is_verified", isVerified)
        put("hide_phone_until_shared", hidePhoneUntilShared)
        put("age_confirmed_18_plus", ageConfirmed18Plus)
        put("min_age_pref", minAgePref.coerceIn(18, 99))
        put("max_age_pref", maxAgePref.coerceIn(minAgePref.coerceIn(18, 99), 99))
    }

    companion object {
        fun fromJson(obj: JSONObject): DatingProfile? {
            val uid = obj.optString("user_id", "").trim()
            val name = obj.optString("display_name", "").trim()
            if (uid.isBlank() || name.isBlank()) return null

            val interestedArr = obj.optJSONArray("interested_in")
            val interestedList = buildList {
                if (interestedArr != null) {
                    for (i in 0 until interestedArr.length()) {
                        add(DatingGender.fromWire(interestedArr.optString(i)))
                    }
                }
            }.distinct().ifEmpty { listOf(DatingGender.WOMAN, DatingGender.MAN) }

            val interestsArr = obj.optJSONArray("interests")
            val interestsList = buildList {
                if (interestsArr != null) {
                    for (i in 0 until interestsArr.length()) {
                        interestsArr.optString(i).trim().takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                }
            }

            val photosArr = obj.optJSONArray("photo_urls")
            val photosList = buildList {
                if (photosArr != null) {
                    for (i in 0 until photosArr.length()) {
                        photosArr.optString(i).trim().takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                }
            }

            val lastActiveRaw = obj.optString("last_active_at", obj.optString("updated_at", ""))
            val lastActiveMs = parseIsoTimestampMs(lastActiveRaw)

            val minPref = obj.optInt("min_age_pref", 18).coerceIn(18, 99)
            val maxPref = obj.optInt("max_age_pref", 50).coerceIn(minPref, 99)

            return DatingProfile(
                userId = uid,
                displayName = name,
                age = obj.optInt("age", 18).coerceIn(18, 99),
                gender = DatingGender.fromWire(obj.optString("gender", "OTHER")),
                interestedIn = interestedList,
                lookingFor = DatingIntent.fromWire(obj.optString("looking_for", "SERIOUS")),
                city = obj.optString("city", "Bujumbura").ifBlank { "Bujumbura" },
                neighborhood = obj.optString("neighborhood", ""),
                bio = obj.optString("bio", ""),
                interests = interestsList,
                photoUrls = photosList,
                isActive = obj.optBoolean("is_active", true),
                isVerified = obj.optBoolean("is_verified", false),
                hidePhoneUntilShared = obj.optBoolean("hide_phone_until_shared", true),
                ageConfirmed18Plus = obj.optBoolean("age_confirmed_18_plus", true),
                minAgePref = minPref,
                maxAgePref = maxPref,
                lastActiveAtMs = lastActiveMs
            )
        }
    }
}

data class DatingSwipe(
    val swiperId: String,
    val targetId: String,
    val action: SwipeAction,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    companion object {
        fun fromJson(obj: JSONObject): DatingSwipe? {
            val swiper = obj.optString("swiper_id", "").trim()
            val target = obj.optString("target_id", "").trim()
            val action = SwipeAction.fromWire(obj.optString("action", "")) ?: return null
            if (swiper.isBlank() || target.isBlank()) return null
            return DatingSwipe(
                swiperId = swiper,
                targetId = target,
                action = action,
                createdAtMs = parseIsoTimestampMs(obj.optString("created_at", ""))
            )
        }
    }
}

data class DatingIncomingLike(
    val profile: DatingProfile,
    val action: SwipeAction,
    val likedAtMs: Long
)

data class DatingMatch(
    val matchId: String,
    val otherUserId: String,
    val conversationId: String,
    val isSuperMatch: Boolean,
    val matchedAtMs: Long,
    val profile: DatingProfile?
)

data class DatingFilter(
    val city: String = "All",
    val minAge: Int = 18,
    val maxAge: Int = 60,
    val intent: DatingIntent? = null,
    val interestedIn: Set<DatingGender> = emptySet(),
    val verifiedOnly: Boolean = false,
    val recentlyActiveOnly: Boolean = false
) {
    val activeFilterCount: Int
        get() = listOf(
            city != "All",
            minAge > 18 || maxAge < 60,
            intent != null,
            interestedIn.isNotEmpty(),
            verifiedOnly,
            recentlyActiveOnly
        ).count { it }
}

data class DatingUiState(
    val isLoading: Boolean = false,
    val isSavingProfile: Boolean = false,
    val isUploadingPhoto: Boolean = false,
    val schemaMissing: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val myProfile: DatingProfile? = null,
    val discoverCandidates: List<DatingProfile> = emptyList(),
    val incomingLikes: List<DatingIncomingLike> = emptyList(),
    val matches: List<DatingMatch> = emptyList(),
    val swipedOutIds: Set<String> = emptySet(),
    val blockedUserIds: Set<String> = emptySet(),
    val filter: DatingFilter = DatingFilter(),
    val lastPassedProfile: DatingProfile? = null,
    val freshMatch: DatingMatch? = null,
    val lastSyncedAtMs: Long = 0L
)

object DatingCatalog {
    val cities: List<String> = listOf(
        "Bujumbura",
        "Gitega",
        "Ngozi",
        "Muyinga",
        "Rumonge",
        "Bururi",
        "Kayanza",
        "Makamba",
        "Ruyigi",
        "Cibitoke",
        "Cankuzo",
        "Bubanza",
        "Kirundo",
        "Mwaro",
        "Rutana"
    )

    val interests: List<String> = listOf(
        "Coffee", "Music", "Travel", "Football", "Lake Tanganyika",
        "Cooking", "Business", "Tech", "Photography", "Reading",
        "Fitness", "Dancing", "Faith", "Movies", "Nature", "Fashion"
    )

    val icebreakers: List<String> = listOf(
        "Hey! Best spot for coffee or brochettes in town?",
        "Your profile caught my eye — how's your week going?",
        "Weekend plans: Lake Tanganyika chill or city vibes?",
        "Hi! What's one song you never skip?"
    )

    val safetyTips: List<String> = listOf(
        "Keep chatting inside Yaga until you feel comfortable — your phone number stays hidden by default.",
        "Use Yaga audio or video calls for a quick vibe check before meeting in person.",
        "For first dates, meet in busy public places during daylight and tell a trusted friend where you are.",
        "Never send money, mobile money transfers, or OTP codes to someone you just matched with.",
        "Use Report or Block anytime if someone makes you uncomfortable or asks for suspicious links."
    )

    fun filterDiscoverDeck(
        allProfiles: List<DatingProfile>,
        myUserId: String,
        swipedOutIds: Set<String>,
        blockedUserIds: Set<String>,
        filter: DatingFilter
    ): List<DatingProfile> {
        return allProfiles
            .asSequence()
            .filter { it.isActive }
            .filter { it.userId != myUserId }
            .filter { it.userId !in swipedOutIds }
            .filter { it.userId !in blockedUserIds }
            .filter { filter.city == "All" || it.city.equals(filter.city, ignoreCase = true) }
            .filter { it.age in filter.minAge..filter.maxAge }
            .filter { filter.intent == null || it.lookingFor == filter.intent }
            .filter { filter.interestedIn.isEmpty() || it.gender in filter.interestedIn }
            .filter { !filter.verifiedOnly || it.isVerified }
            .filter { !filter.recentlyActiveOnly || it.isRecentlyActive }
            .sortedWith(
                compareByDescending<DatingProfile> { it.isVerified }
                    .thenByDescending { it.photoUrls.isNotEmpty() }
                    .thenByDescending { it.lastActiveAtMs }
            )
            .toList()
    }

    fun buildOrderedMatchKey(userIdOne: String, userIdTwo: String): Pair<String, String> {
        return if (userIdOne <= userIdTwo) userIdOne to userIdTwo else userIdTwo to userIdOne
    }

    fun parseMatchRow(
        obj: JSONObject,
        myUserId: String,
        profilesById: Map<String, DatingProfile>
    ): DatingMatch? {
        if (!obj.optBoolean("is_active", true)) return null
        val userA = obj.optString("user_a_id", "").trim()
        val userB = obj.optString("user_b_id", "").trim()
        if (userA.isBlank() || userB.isBlank()) return null
        val otherId = when (myUserId) {
            userA -> userB
            userB -> userA
            else -> return null
        }
        val matchId = obj.optString("match_id", "match_${userA}_$userB")
        val convId = obj.optString("conversation_id", "conv_date_${userA}_$userB")
        return DatingMatch(
            matchId = matchId,
            otherUserId = otherId,
            conversationId = convId,
            isSuperMatch = obj.optBoolean("is_super_match", false),
            matchedAtMs = parseIsoTimestampMs(obj.optString("matched_at", "")),
            profile = profilesById[otherId]
        )
    }
}

internal fun parseIsoTimestampMs(raw: String): Long {
    val clean = raw.trim()
    if (clean.isBlank() || clean.equals("null", ignoreCase = true)) {
        return System.currentTimeMillis()
    }
    return try {
        val normalized = clean.replace("Z", "+00:00")
        val formats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss"
        )
        for (pattern in formats) {
            try {
                val sdf = java.text.SimpleDateFormat(pattern, java.util.Locale.US)
                val parsed = sdf.parse(normalized)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        System.currentTimeMillis()
    } catch (_: Throwable) {
        System.currentTimeMillis()
    }
}
