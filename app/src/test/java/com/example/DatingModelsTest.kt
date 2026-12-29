package com.example

import com.example.ui.screens.updates.dating.DatingCatalog
import com.example.ui.screens.updates.dating.DatingFilter
import com.example.ui.screens.updates.dating.DatingGender
import com.example.ui.screens.updates.dating.DatingIntent
import com.example.ui.screens.updates.dating.DatingProfile
import com.example.ui.screens.updates.dating.DatingSwipe
import com.example.ui.screens.updates.dating.SwipeAction
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DatingModelsTest {

    @Test
    fun profileUpsertJsonRoundTrip_clampsAgeTo18PlusAndPreservesFields() {
        val original = DatingProfile(
            userId = "u_100",
            displayName = "Aline",
            age = 15, // Should clamp to 18
            gender = DatingGender.WOMAN,
            interestedIn = listOf(DatingGender.MAN),
            lookingFor = DatingIntent.MARRIAGE,
            city = "Gitega",
            neighborhood = "Magarama",
            bio = "Coffee lover and weekend hiker.",
            interests = listOf("Coffee", "Nature", "Coffee"), // Duplicate removed
            photoUrls = listOf("https://example.com/1.jpg", "https://example.com/2.jpg"),
            isActive = true,
            isVerified = true,
            hidePhoneUntilShared = true,
            ageConfirmed18Plus = true,
            minAgePref = 16, // Should clamp to 18
            maxAgePref = 35
        )

        val json = original.toUpsertJson()
        assertEquals(18, json.getInt("age"))
        assertEquals(18, json.getInt("min_age_pref"))
        assertEquals(2, json.getJSONArray("interests").length())

        val parsed = DatingProfile.fromJson(json)
        assertNotNull(parsed)
        assertEquals("u_100", parsed!!.userId)
        assertEquals("Aline", parsed.displayName)
        assertEquals(18, parsed.age)
        assertEquals(DatingGender.WOMAN, parsed.gender)
        assertEquals(listOf(DatingGender.MAN), parsed.interestedIn)
        assertEquals(DatingIntent.MARRIAGE, parsed.lookingFor)
        assertEquals("Gitega", parsed.city)
        assertEquals("Magarama, Gitega", parsed.locationLabel)
        assertTrue(parsed.isVerified)
        assertTrue(parsed.hidePhoneUntilShared)
        assertEquals(2, parsed.photoUrls.size)
    }

    @Test
    fun profileFromJson_returnsNullWhenIdOrNameMissing() {
        assertNull(DatingProfile.fromJson(JSONObject().put("display_name", "NoId")))
        assertNull(DatingProfile.fromJson(JSONObject().put("user_id", "u1")))
    }

    @Test
    fun filterDiscoverDeck_excludesSelfInactiveSwipedBlockedAndAppliesFilters() {
        val now = System.currentTimeMillis()
        val old = now - (48L * 60L * 60L * 1000L)

        val profiles = listOf(
            DatingProfile(userId = "me", displayName = "Me", age = 26, gender = DatingGender.MAN, city = "Bujumbura", lastActiveAtMs = now),
            DatingProfile(userId = "inactive", displayName = "Paused", age = 24, gender = DatingGender.WOMAN, city = "Bujumbura", isActive = false, lastActiveAtMs = now),
            DatingProfile(userId = "swiped", displayName = "Swiped", age = 24, gender = DatingGender.WOMAN, city = "Bujumbura", lastActiveAtMs = now),
            DatingProfile(userId = "blocked", displayName = "Blocked", age = 24, gender = DatingGender.WOMAN, city = "Bujumbura", lastActiveAtMs = now),
            DatingProfile(userId = "otherCity", displayName = "GitegaGirl", age = 24, gender = DatingGender.WOMAN, city = "Gitega", lastActiveAtMs = now),
            DatingProfile(userId = "tooOld", displayName = "Older", age = 40, gender = DatingGender.WOMAN, city = "Bujumbura", lastActiveAtMs = now),
            DatingProfile(userId = "stale", displayName = "Stale", age = 25, gender = DatingGender.WOMAN, city = "Bujumbura", lookingFor = DatingIntent.SERIOUS, isVerified = true, lastActiveAtMs = old),
            DatingProfile(
                userId = "matchNoPhoto",
                displayName = "NoPhoto",
                age = 25,
                gender = DatingGender.WOMAN,
                city = "Bujumbura",
                lookingFor = DatingIntent.SERIOUS,
                isVerified = false,
                photoUrls = emptyList(),
                lastActiveAtMs = now
            ),
            DatingProfile(
                userId = "matchPhoto",
                displayName = "WithPhoto",
                age = 25,
                gender = DatingGender.WOMAN,
                city = "Bujumbura",
                lookingFor = DatingIntent.SERIOUS,
                isVerified = false,
                photoUrls = listOf("https://example.com/a.jpg"),
                lastActiveAtMs = now - 1000L
            ),
            DatingProfile(
                userId = "matchVerified",
                displayName = "Verified",
                age = 25,
                gender = DatingGender.WOMAN,
                city = "Bujumbura",
                lookingFor = DatingIntent.SERIOUS,
                isVerified = true,
                photoUrls = emptyList(),
                lastActiveAtMs = now - 2000L
            )
        )

        val filter = DatingFilter(
            city = "Bujumbura",
            minAge = 20,
            maxAge = 30,
            intent = DatingIntent.SERIOUS,
            interestedIn = setOf(DatingGender.WOMAN),
            verifiedOnly = false,
            recentlyActiveOnly = true
        )

        val result = DatingCatalog.filterDiscoverDeck(
            allProfiles = profiles,
            myUserId = "me",
            swipedOutIds = setOf("swiped"),
            blockedUserIds = setOf("blocked"),
            filter = filter
        )

        assertEquals(listOf("matchVerified", "matchPhoto", "matchNoPhoto"), result.map { it.userId })
    }

    @Test
    fun buildOrderedMatchKey_isSymmetric() {
        assertEquals("a" to "b", DatingCatalog.buildOrderedMatchKey("b", "a"))
        assertEquals("a" to "b", DatingCatalog.buildOrderedMatchKey("a", "b"))
    }

    @Test
    fun parseMatchRow_resolvesOtherUserAndIgnoresInactiveOrUnrelated() {
        val otherProfile = DatingProfile(userId = "u_b", displayName = "Diane", age = 23)
        val profilesById = mapOf("u_b" to otherProfile)

        val activeRow = JSONObject()
            .put("match_id", "m_1")
            .put("user_a_id", "u_a")
            .put("user_b_id", "u_b")
            .put("conversation_id", "conv_date_u_a_u_b")
            .put("is_super_match", true)
            .put("is_active", true)

        val matchForA = DatingCatalog.parseMatchRow(activeRow, "u_a", profilesById)
        assertNotNull(matchForA)
        assertEquals("u_b", matchForA!!.otherUserId)
        assertEquals("conv_date_u_a_u_b", matchForA.conversationId)
        assertTrue(matchForA.isSuperMatch)
        assertEquals("Diane", matchForA.profile?.displayName)

        val matchForB = DatingCatalog.parseMatchRow(activeRow, "u_b", profilesById)
        assertNotNull(matchForB)
        assertEquals("u_a", matchForB!!.otherUserId)

        assertNull(DatingCatalog.parseMatchRow(activeRow, "u_stranger", profilesById))

        val inactiveRow = JSONObject(activeRow.toString()).put("is_active", false)
        assertNull(DatingCatalog.parseMatchRow(inactiveRow, "u_a", profilesById))
    }

    @Test
    fun swipeFromJson_validatesAction() {
        val valid = JSONObject()
            .put("swiper_id", "u_1")
            .put("target_id", "u_2")
            .put("action", "SUPER_LIKE")
        val parsed = DatingSwipe.fromJson(valid)
        assertNotNull(parsed)
        assertEquals(SwipeAction.SUPER_LIKE, parsed!!.action)

        val invalid = JSONObject(valid.toString()).put("action", "MAYBE")
        assertNull(DatingSwipe.fromJson(invalid))
    }

    @Test
    fun activeFilterCount_countsOnlyNonDefaultFilters() {
        assertEquals(0, DatingFilter().activeFilterCount)
        assertFalse(DatingFilter().verifiedOnly)
        val populated = DatingFilter(
            city = "Gitega",
            minAge = 21,
            maxAge = 40,
            intent = DatingIntent.CASUAL,
            interestedIn = setOf(DatingGender.WOMAN),
            verifiedOnly = true,
            recentlyActiveOnly = true
        )
        assertEquals(6, populated.activeFilterCount)
    }
}
