package com.example

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import com.example.data.SupabaseConfig
import com.example.data.SupabaseService
import com.example.data.local.entity.StoryEntity
import com.example.data.local.entity.UserEntity
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SupabaseSchemaCompatibilityTest {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val capabilities = ShadowNetworkCapabilities.newInstance()
        shadowOf(capabilities).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, capabilities)
        SupabaseConfig.init(context)
        SupabaseConfig.resetBackoff()
        SupabaseConfig.recordSupabaseSuccess()
        SupabaseConfig.accessToken = "test-jwt-token"
    }

    private fun readBody(request: Request): String {
        val body = request.body ?: return ""
        val buffer = Buffer()
        body.writeTo(buffer)
        return buffer.readUtf8()
    }

    private fun jsonResponse(request: Request, code: Int, body: String): Response {
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "Error")
            .body(body.toResponseBody(jsonMediaType))
            .build()
    }

    @Test
    fun `extractMissingColumnName parses PostgREST PGRST204 and Postgres 42703 formats`() {
        val service = SupabaseService()
        assertEquals(
            "onlinePresence",
            service.extractMissingColumnName(
                """{"code":"PGRST204","message":"Could not find the 'onlinePresence' column of 'users' in the schema cache"}"""
            )
        )
        assertEquals(
            "expiresAt",
            service.extractMissingColumnName("column stories.expiresAt does not exist")
        )
        assertEquals(
            "expires_at",
            service.extractMissingColumnName("""column "expires_at" of relation "stories" does not exist""")
        )
        assertNull(service.extractMissingColumnName(""))
        assertNull(service.extractMissingColumnName("""{"code":"42P10","message":"no unique constraint"}"""))
    }

    @Test
    fun `syncUserToSupabase sends exact camelCase columns with snake_case updated_at in 1 request, omits blank phone, and strips missing optional columns`() = runBlocking {
        val schemaColumns = setOf(
            "userId", "name", "email", "phone", "location", "bio", "avatarUrl",
            "accountType", "businessName", "businessCategory", "businessAddress",
            "businessHours", "verified", "updated_at"
        )
        val capturedRequests = mutableListOf<Pair<String, String>>()
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val bodyStr = readBody(req)
                capturedRequests.add("${req.method} ${req.url}" to bodyStr)

                val json = JSONObject(bodyStr)
                val invalidKey = json.keys().asSequence().firstOrNull { it !in schemaColumns }
                if (invalidKey != null) {
                    return@Interceptor jsonResponse(
                        req,
                        400,
                        """{"code":"PGRST204","message":"Could not find the '$invalidKey' column of 'users' in the schema cache"}"""
                    )
                }
                jsonResponse(req, 201, "")
            })
            .build()

        val service = SupabaseService(client)
        val user = UserEntity(
            userId = "9a26ab01-935d-4bf6-8ac8-6f358182e570",
            name = "Jean Claude",
            email = "Jean@Example.com",
            phone = "   ",
            onlinePresence = true,
            lastSeenTimestamp = 1764244707000L
        )

        assertTrue(service.syncUserToSupabase(user))
        assertEquals(1, capturedRequests.size)
        assertTrue(capturedRequests.single().first.startsWith("POST "))
        assertTrue(capturedRequests.single().first.contains("on_conflict=userId"))

        val winningBody = JSONObject(capturedRequests.single().second)
        assertFalse(winningBody.has("phone"))
        assertFalse(winningBody.has("onlinePresence"))
        assertFalse(winningBody.has("lastSeenTimestamp"))
        assertEquals("jean@example.com", winningBody.getString("email"))
        assertTrue(winningBody.getString("updated_at").endsWith("Z"))

        // Second sync when offline writes epoch-zero updated_at in 1 request
        capturedRequests.clear()
        assertTrue(service.syncUserToSupabase(user.copy(onlinePresence = false)))
        assertEquals(1, capturedRequests.size)
        assertEquals("1970-01-01T00:00:00.000Z", JSONObject(capturedRequests.single().second).getString("updated_at"))
    }

    @Test
    fun `syncUserToSupabase strips custom missing optional column and caches stripped set`() = runBlocking {
        val strictColumns = setOf("userId", "name", "email", "updated_at")
        val capturedRequests = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val bodyStr = readBody(req)
                capturedRequests.add(bodyStr)
                val json = JSONObject(bodyStr)
                val invalidKey = json.keys().asSequence().firstOrNull { it !in strictColumns }
                if (invalidKey != null) {
                    return@Interceptor jsonResponse(
                        req,
                        400,
                        """{"code":"PGRST204","message":"Could not find the '$invalidKey' column of 'users' in the schema cache"}"""
                    )
                }
                jsonResponse(req, 201, "")
            })
            .build()

        val service = SupabaseService(client)
        val user = UserEntity(userId = "u_strict", name = "Strict User", email = "strict@example.com")
        assertTrue(service.syncUserToSupabase(user))

        capturedRequests.clear()
        assertTrue(service.syncUserToSupabase(user))
        assertEquals(1, capturedRequests.size)
    }

    @Test
    fun `syncUserToSupabase adapts to snake_case table and strips missing snake_case columns`() = runBlocking {
        val allowedSnakeColumns = setOf(
            "user_id", "name", "email", "phone", "location", "bio", "avatar_url",
            "account_type", "business_name", "business_category", "business_address",
            "business_hours", "verified", "is_onboarded", "updated_at"
        )
        val capturedMethods = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val bodyStr = readBody(req)
                capturedMethods.add("${req.method} ${req.url}")

                val query = req.url.encodedQuery.orEmpty()
                if (query.contains("on_conflict=userId")) {
                    return@Interceptor jsonResponse(
                        req,
                        400,
                        """{"code":"42703","message":"column users.userId does not exist"}"""
                    )
                }

                val json = JSONObject(bodyStr)
                val invalidKey = json.keys().asSequence().firstOrNull { it !in allowedSnakeColumns }
                if (invalidKey != null) {
                    return@Interceptor jsonResponse(
                        req,
                        400,
                        """{"code":"PGRST204","message":"Could not find the '$invalidKey' column of 'users' in the schema cache"}"""
                    )
                }
                jsonResponse(req, 201, "")
            })
            .build()

        val service = SupabaseService(client)
        val user = UserEntity(
            userId = "usr_snake_1",
            name = "Aline",
            email = "aline@example.com",
            phone = "+25779000111",
            onlinePresence = true,
            lastSeenTimestamp = 1764244707000L
        )

        assertTrue(service.syncUserToSupabase(user))

        capturedMethods.clear()
        assertTrue(service.syncUserToSupabase(user))
        assertEquals(1, capturedMethods.size)
        assertTrue(capturedMethods.single().contains("on_conflict=user_id"))
    }

    @Test
    fun `syncUserToSupabase PATCH fallback filters on userId rather than user_id`() = runBlocking {
        val allowedColumns = setOf(
            "userId", "name", "email", "phone", "location", "bio", "avatarUrl",
            "accountType", "businessName", "businessCategory", "businessAddress",
            "businessHours", "verified", "updated_at"
        )
        val requests = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val bodyStr = readBody(req)
                requests.add("${req.method} ${req.url}")

                if (req.method == "POST") {
                    return@Interceptor jsonResponse(req, 409, """{"code":"23505","message":"duplicate key"}""")
                }
                if (req.url.encodedQuery.orEmpty().contains("user_id=")) {
                    return@Interceptor jsonResponse(req, 400, """{"code":"42703","message":"column users.user_id does not exist"}""")
                }
                val json = JSONObject(bodyStr)
                val invalidKey = json.keys().asSequence().firstOrNull { it !in allowedColumns }
                if (invalidKey != null) {
                    return@Interceptor jsonResponse(
                        req,
                        400,
                        """{"code":"PGRST204","message":"Could not find the '$invalidKey' column of 'users' in the schema cache"}"""
                    )
                }
                jsonResponse(req, 204, "")
            })
            .build()

        val service = SupabaseService(client)
        val user = UserEntity(
            userId = "9a26ab01-935d-4bf6-8ac8-6f358182e570",
            name = "Jean Claude",
            email = "jean@example.com",
            onlinePresence = true,
            lastSeenTimestamp = 1764244707000L
        )

        assertTrue(service.syncUserToSupabase(user))
        assertTrue(requests.none { it.contains("user_id=eq.") })
        assertTrue(requests.last().contains("/rest/v1/users?userId=eq.9a26ab01-935d-4bf6-8ac8-6f358182e570"))

        requests.clear()
        assertTrue(service.syncUserToSupabase(user))
        assertEquals(1, requests.size)
        assertTrue(requests.single().startsWith("PATCH "))
        assertTrue(requests.single().contains("/rest/v1/users?userId=eq.9a26ab01-935d-4bf6-8ac8-6f358182e570"))
    }

    @Test
    fun `fetchStoriesFromSupabase falls back when expiresAt column is missing, filters 24h locally, and caches mode`() = runBlocking {
        val now = System.currentTimeMillis()
        val queriedUrls = mutableListOf<String>()

        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val urlStr = req.url.toString()
                queriedUrls.add(urlStr)

                val query = req.url.encodedQuery.orEmpty()
                if (query.contains("user_id=") || query.contains("expires_at=")) {
                    return@Interceptor jsonResponse(
                        req,
                        400,
                        """{"code":"42703","message":"column stories.user_id does not exist"}"""
                    )
                }
                if (query.contains("expiresAt=")) {
                    return@Interceptor jsonResponse(
                        req,
                        400,
                        """{"code":"42703","message":"column stories.expiresAt does not exist"}"""
                    )
                }

                val activeStory = JSONObject().apply {
                    put("storyId", "st_active")
                    put("userId", "u_friend")
                    put("userName", "Keza")
                    put("mediaUrl", "https://cdn.example/story1.jpg")
                    put("caption", "Fresh status")
                    put("timestamp", now - 60_000L)
                }
                val expiredStory = JSONObject().apply {
                    put("storyId", "st_old")
                    put("userId", "u_friend")
                    put("userName", "Keza")
                    put("mediaUrl", "https://cdn.example/story_old.jpg")
                    put("caption", "Expired status")
                    put("timestamp", now - 90_000_000L)
                }
                jsonResponse(req, 200, JSONArray(listOf(activeStory, expiredStory)).toString())
            })
            .build()

        val service = SupabaseService(client)
        val firstResult = service.fetchStoriesFromSupabase(listOf("u_friend"))!!
        assertEquals(1, firstResult.size)
        assertEquals("st_active", firstResult.single().storyId)
        assertTrue(queriedUrls.last().contains("userId=in."))
        assertTrue(queriedUrls.last().contains("timestamp=gt."))

        // Second fetch must immediately use cached CAMEL_TIMESTAMP_ONLY mode in 1 request
        queriedUrls.clear()
        val secondResult = service.fetchStoriesFromSupabase(listOf("u_friend"))!!
        assertEquals(1, secondResult.size)
        assertEquals(1, queriedUrls.size)
        assertFalse(queriedUrls.single().contains("expiresAt"))
        assertFalse(queriedUrls.single().contains("expires_at"))
    }

    @Test
    fun `fetchUsersPresenceFromSupabase parses snake_case updated_at TIMESTAMPTZ`() = runBlocking {
        val now = System.currentTimeMillis()
        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'+00:00'", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        val activeIso = sdf.format(java.util.Date(now - 5_000L))
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val u1 = JSONObject().apply {
                    put("phone", "+25779111222")
                    put("updated_at", activeIso)
                }
                val u2 = JSONObject().apply {
                    put("phone", "+25779333444")
                    put("updated_at", "1970-01-01T00:00:00+00:00")
                }
                jsonResponse(req, 200, JSONArray(listOf(u1, u2)).toString())
            })
            .build()

        val service = SupabaseService(client)
        val result = service.fetchUsersPresenceFromSupabase(listOf("+25779111222", "+25779333444"))
        assertTrue(result["+25779111222"]?.isOnline == true)
        assertFalse(result["+25779333444"]?.isOnline == true)
        assertEquals(0L, result["+25779333444"]?.lastSeen)
    }

    @Test
    fun `sendStoryToSupabase omits expiresAt and viewsCount by default and succeeds in 1 request`() = runBlocking {
        val allowedCamelStoryCols = setOf(
            "storyId", "userId", "userName", "userAvatar", "mediaUrl", "caption", "timestamp"
        )
        val requests = mutableListOf<String>()

        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val bodyStr = readBody(req)
                requests.add("${req.url} :: $bodyStr")

                val json = JSONObject(bodyStr)
                val invalidKey = json.keys().asSequence().firstOrNull { it !in allowedCamelStoryCols }
                if (invalidKey != null) {
                    return@Interceptor jsonResponse(
                        req,
                        400,
                        """{"code":"PGRST204","message":"Could not find the '$invalidKey' column of 'stories' in the schema cache"}"""
                    )
                }
                jsonResponse(req, 201, "")
            })
            .build()

        val service = SupabaseService(client)
        val story = StoryEntity(
            storyId = "st_new_1",
            userId = "u_1",
            userName = "Keza",
            mediaUrl = "https://cdn.example/s.jpg",
            caption = "Hello",
            timestamp = 1764244700000L,
            expiresAt = 1764331100000L,
            viewsCount = 0,
            isMyStory = true
        )

        assertTrue(service.sendStoryToSupabase(story))
        assertEquals(1, requests.size)
        val finalPayload = JSONObject(requests.single().substringAfter(" :: "))
        assertFalse(finalPayload.has("expiresAt"))
        assertFalse(finalPayload.has("viewsCount"))
        assertEquals("st_new_1", finalPayload.getString("storyId"))
    }
}
