package com.example.data

import android.util.Log
import com.example.ui.screens.updates.dating.DatingCatalog
import com.example.ui.screens.updates.dating.DatingIncomingLike
import com.example.ui.screens.updates.dating.DatingMatch
import com.example.ui.screens.updates.dating.DatingProfile
import com.example.ui.screens.updates.dating.DatingSwipe
import com.example.ui.screens.updates.dating.ReportReason
import com.example.ui.screens.updates.dating.SwipeAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class DatingWorkspaceSnapshot(
    val myProfile: DatingProfile?,
    val allActiveProfiles: List<DatingProfile>,
    val incomingLikes: List<DatingIncomingLike>,
    val swipedOutIds: Set<String>,
    val matches: List<DatingMatch>,
    val blockedUserIds: Set<String>
)

sealed interface DatingFetchResult {
    data class Success(val snapshot: DatingWorkspaceSnapshot) : DatingFetchResult
    data object SchemaMissing : DatingFetchResult
    data class Error(val message: String) : DatingFetchResult
}

sealed interface DatingSwipeResult {
    data class Recorded(val matched: DatingMatch?) : DatingSwipeResult
    data object SchemaMissing : DatingSwipeResult
    data class Error(val message: String) : DatingSwipeResult
}

class DatingSupabaseService(
    private val storageService: SupabaseService = SupabaseService(),
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    private val tag = "DatingSupabaseService"
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun bearerToken(): String =
        SupabaseConfig.accessToken?.takeIf { it.isNotBlank() } ?: SupabaseConfig.key

    private fun restUrl(path: String): String =
        "${SupabaseConfig.url.trimEnd('/')}/rest/v1/$path"

    private fun encode(value: String): String =
        URLEncoder.encode(value.trim(), "UTF-8").replace("+", "%20")

    private fun isMissingTableResponse(code: Int, body: String): Boolean {
        return code == 404 ||
            body.contains("PGRST205", ignoreCase = true) ||
            body.contains("42P01", ignoreCase = true) ||
            body.contains("does not exist", ignoreCase = true) ||
            body.contains("Could not find the table", ignoreCase = true)
    }

    private fun executeGet(path: String): Pair<Int, String> {
        val req = Request.Builder()
            .url(restUrl(path))
            .addHeader("apikey", SupabaseConfig.key)
            .addHeader("Authorization", "Bearer ${bearerToken()}")
            .get()
            .build()
        return client.newCall(req).execute().use { resp ->
            resp.code to (resp.body?.string().orEmpty())
        }
    }

    suspend fun fetchWorkspace(myUserId: String): DatingFetchResult = withContext(Dispatchers.IO) {
        if (myUserId.isBlank()) return@withContext DatingFetchResult.Error("Sign in to use Date Me.")
        if (!SupabaseConfig.canAttemptSupabaseCall(forceRetry = true)) {
            return@withContext DatingFetchResult.Error("Offline — connect to internet to browse Date Me.")
        }

        try {
            val encMe = encode(myUserId)

            // 1. Fetch active profiles + my own profile
            val (profCode, profBody) = executeGet(
                "dating_profiles?or=(is_active.eq.true,user_id.eq.$encMe)&select=*&order=last_active_at.desc&limit=120"
            )
            if (isMissingTableResponse(profCode, profBody)) {
                return@withContext DatingFetchResult.SchemaMissing
            }
            if (profCode !in 200..299) {
                return@withContext DatingFetchResult.Error("Could not load Date Me profiles (HTTP $profCode).")
            }

            SupabaseConfig.recordSupabaseSuccess()
            val profArr = runCatching { JSONArray(profBody) }.getOrNull() ?: JSONArray()
            val allProfiles = buildList {
                for (i in 0 until profArr.length()) {
                    profArr.optJSONObject(i)?.let { DatingProfile.fromJson(it)?.let(::add) }
                }
            }
            val myProfile = allProfiles.firstOrNull { it.userId == myUserId }
            val profilesById = allProfiles.associateBy { it.userId }

            // 2. Fetch blocks & reports authored by me
            val blockedIds = mutableSetOf<String>()
            val (blkCode, blkBody) = executeGet(
                "dating_blocks_reports?reporter_id=eq.$encMe&action_type=eq.BLOCK&select=target_id"
            )
            if (blkCode in 200..299) {
                val blkArr = runCatching { JSONArray(blkBody) }.getOrNull() ?: JSONArray()
                for (i in 0 until blkArr.length()) {
                    val tid = blkArr.optJSONObject(i)?.optString("target_id", "").orEmpty().trim()
                    if (tid.isNotBlank()) blockedIds.add(tid)
                }
            }

            // 3. Fetch my outgoing swipes + incoming likes
            val swipedOutIds = mutableSetOf<String>()
            val incomingRaw = mutableListOf<DatingSwipe>()
            val (swCode, swBody) = executeGet(
                "dating_swipes?or=(swiper_id.eq.$encMe,and(target_id.eq.$encMe,action.in.(LIKE,SUPER_LIKE)))&select=*&order=created_at.desc&limit=400"
            )
            if (swCode in 200..299) {
                val swArr = runCatching { JSONArray(swBody) }.getOrNull() ?: JSONArray()
                for (i in 0 until swArr.length()) {
                    val sw = swArr.optJSONObject(i)?.let { DatingSwipe.fromJson(it) } ?: continue
                    if (sw.swiperId == myUserId) {
                        swipedOutIds.add(sw.targetId)
                    } else if (sw.targetId == myUserId && (sw.action == SwipeAction.LIKE || sw.action == SwipeAction.SUPER_LIKE)) {
                        incomingRaw.add(sw)
                    }
                }
            }

            // 4. Fetch mutual active matches
            val matches = mutableListOf<DatingMatch>()
            val matchedPeerIds = mutableSetOf<String>()
            val (mCode, mBody) = executeGet(
                "dating_matches?or=(user_a_id.eq.$encMe,user_b_id.eq.$encMe)&is_active=eq.true&select=*&order=matched_at.desc&limit=150"
            )
            if (mCode in 200..299) {
                val mArr = runCatching { JSONArray(mBody) }.getOrNull() ?: JSONArray()
                for (i in 0 until mArr.length()) {
                    val match = mArr.optJSONObject(i)?.let {
                        DatingCatalog.parseMatchRow(it, myUserId, profilesById)
                    } ?: continue
                    if (match.otherUserId !in blockedIds) {
                        matches.add(match)
                        matchedPeerIds.add(match.otherUserId)
                    }
                }
            }

            // Incoming likes exclude already-matched, already-swiped, and blocked peers
            val incomingLikes = incomingRaw
                .filter { it.swiperId !in blockedIds && it.swiperId !in swipedOutIds && it.swiperId !in matchedPeerIds }
                .distinctBy { it.swiperId }
                .mapNotNull { sw ->
                    val p = profilesById[sw.swiperId] ?: return@mapNotNull null
                    DatingIncomingLike(profile = p, action = sw.action, likedAtMs = sw.createdAtMs)
                }

            DatingFetchResult.Success(
                DatingWorkspaceSnapshot(
                    myProfile = myProfile,
                    allActiveProfiles = allProfiles.filter { it.isActive },
                    incomingLikes = incomingLikes,
                    swipedOutIds = swipedOutIds,
                    matches = matches,
                    blockedUserIds = blockedIds
                )
            )
        } catch (e: Exception) {
            Log.w(tag, "fetchWorkspace error: ${e.message}")
            DatingFetchResult.Error("Unable to reach Supabase. Check your connection and retry.")
        }
    }

    suspend fun upsertProfile(profile: DatingProfile): Result<DatingProfile> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall(forceRetry = true)) {
            return@withContext Result.failure(IllegalStateException("Offline — reconnect to save your Date Me profile."))
        }
        return@withContext try {
            val req = Request.Builder()
                .url(restUrl("dating_profiles?on_conflict=user_id"))
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${bearerToken()}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "resolution=merge-duplicates,return=representation")
                .post(profile.toUpsertJson().toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    val saved = runCatching {
                        val arr = JSONArray(body)
                        if (arr.length() > 0) DatingProfile.fromJson(arr.getJSONObject(0)) else null
                    }.getOrNull() ?: profile
                    Result.success(saved)
                } else if (isMissingTableResponse(resp.code, body)) {
                    Result.failure(IllegalStateException("Date Me tables aren't deployed yet. Run supabase/dating_schema.sql in Supabase."))
                } else {
                    Result.failure(IllegalStateException("Could not save profile (HTTP ${resp.code})."))
                }
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "Failed to save profile."))
        }
    }

    suspend fun recordSwipe(
        swiperId: String,
        targetId: String,
        action: SwipeAction,
        targetProfile: DatingProfile?
    ): DatingSwipeResult = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall(forceRetry = true)) {
            return@withContext DatingSwipeResult.Error("Offline — swipe could not be saved.")
        }
        try {
            val payload = JSONObject().apply {
                put("swiper_id", swiperId)
                put("target_id", targetId)
                put("action", action.wireValue)
            }.toString()

            val req = Request.Builder()
                .url(restUrl("dating_swipes?on_conflict=swiper_id,target_id"))
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${bearerToken()}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "resolution=merge-duplicates,return=minimal")
                .post(payload.toRequestBody(jsonMediaType))
                .build()

            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (isMissingTableResponse(resp.code, body)) {
                    return@withContext DatingSwipeResult.SchemaMissing
                }
                if (!resp.isSuccessful) {
                    return@withContext DatingSwipeResult.Error("Could not record swipe (HTTP ${resp.code}).")
                }
            }

            if (action == SwipeAction.PASS) {
                return@withContext DatingSwipeResult.Recorded(null)
            }

            // Check if the server-side trigger created/reactivated a mutual match
            val (aId, bId) = DatingCatalog.buildOrderedMatchKey(swiperId, targetId)
            val (mCode, mBody) = executeGet(
                "dating_matches?user_a_id=eq.${encode(aId)}&user_b_id=eq.${encode(bId)}&is_active=eq.true&select=*&limit=1"
            )
            val matched = if (mCode in 200..299) {
                val arr = runCatching { JSONArray(mBody) }.getOrNull()
                val obj = arr?.optJSONObject(0)
                if (obj != null) {
                    val map = if (targetProfile != null) mapOf(targetProfile.userId to targetProfile) else emptyMap()
                    DatingCatalog.parseMatchRow(obj, swiperId, map)
                } else null
            } else null

            DatingSwipeResult.Recorded(matched)
        } catch (e: Exception) {
            DatingSwipeResult.Error(e.message ?: "Network error while saving swipe.")
        }
    }

    suspend fun undoPassSwipe(swiperId: String, targetId: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall(forceRetry = true)) return@withContext false
        return@withContext try {
            val req = Request.Builder()
                .url(restUrl("dating_swipes?swiper_id=eq.${encode(swiperId)}&target_id=eq.${encode(targetId)}&action=eq.PASS"))
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${bearerToken()}")
                .delete()
                .build()
            client.newCall(req).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun unmatch(matchId: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall(forceRetry = true)) return@withContext false
        return@withContext try {
            val body = JSONObject().apply { put("is_active", false) }.toString()
            val req = Request.Builder()
                .url(restUrl("dating_matches?match_id=eq.${encode(matchId)}"))
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${bearerToken()}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "return=minimal")
                .patch(body.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun submitBlockOrReport(
        reporterId: String,
        targetId: String,
        actionType: String,
        reason: ReportReason,
        details: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.canAttemptSupabaseCall(forceRetry = true)) return@withContext false
        return@withContext try {
            val body = JSONObject().apply {
                put("reporter_id", reporterId)
                put("target_id", targetId)
                put("action_type", actionType)
                put("reason", reason.wireValue)
                put("details", details.trim().take(500))
            }.toString()
            val req = Request.Builder()
                .url(restUrl("dating_blocks_reports"))
                .addHeader("apikey", SupabaseConfig.key)
                .addHeader("Authorization", "Bearer ${bearerToken()}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "return=minimal")
                .post(body.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun uploadDatingPhoto(
        userId: String,
        bytes: ByteArray,
        mimeType: String = "image/jpeg"
    ): String? {
        val ext = when {
            mimeType.contains("png", true) -> "png"
            mimeType.contains("webp", true) -> "webp"
            else -> "jpg"
        }
        val fileName = "${System.currentTimeMillis()}_${(1000..9999).random()}.$ext"
        val primary = storageService.uploadToStorageBucket(
            bucketName = "dating_photos",
            path = "$userId/$fileName",
            fileBytes = bytes,
            mimeType = mimeType
        )
        if (!primary.isNullOrBlank()) return primary
        return storageService.uploadToStorageBucket(
            bucketName = "media_uploads",
            path = "dating/$userId/$fileName",
            fileBytes = bytes,
            mimeType = mimeType
        )
    }
}
