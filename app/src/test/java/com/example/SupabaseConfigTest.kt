package com.example

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import com.example.data.SupabaseConfig
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.io.IOException
import java.net.UnknownHostException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SupabaseConfigTest {

    private lateinit var connectivityManager: ConnectivityManager

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val capabilities = ShadowNetworkCapabilities.newInstance()
        shadowOf(capabilities).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        shadowOf(connectivityManager).setNetworkCapabilities(connectivityManager.activeNetwork, capabilities)

        SupabaseConfig.resetBackoff()
        SupabaseConfig.recordSupabaseSuccess()
    }

    @Test
    fun `detects UnknownHostException and wrapped DNS IOException as network exceptions`() {
        assertTrue(SupabaseConfig.isNetworkException(UnknownHostException("Unable to resolve host")))
        assertTrue(
            SupabaseConfig.isNetworkException(
                RuntimeException("wrapped", IOException("Unable to resolve host \"gfudajafubzrljnwbtik.supabase.co\": No address associated with hostname"))
            )
        )
        assertFalse(SupabaseConfig.isNetworkException(IllegalStateException("Unexpected JSON error")))
    }

    @Test
    fun `circuit breaker backs off after DNS failure and recovers on reset or success`() {
        assertTrue(SupabaseConfig.canAttemptSupabaseCall())
        assertTrue(SupabaseConfig.isCloudReachable.value)

        SupabaseConfig.recordSupabaseNetworkFailure(
            UnknownHostException("Unable to resolve host \"gfudajafubzrljnwbtik.supabase.co\""),
            tag = "Test",
            action = "test fetch"
        )

        assertFalse(SupabaseConfig.canAttemptSupabaseCall())
        assertFalse(SupabaseConfig.isCloudReachable.value)
        assertTrue(SupabaseConfig.getRemainingBackoffMs() > 0L)

        SupabaseConfig.resetBackoff()
        assertTrue(SupabaseConfig.canAttemptSupabaseCall())

        SupabaseConfig.recordSupabaseSuccess()
        assertTrue(SupabaseConfig.isCloudReachable.value)
    }

    @Test
    fun `blocks Supabase calls when device has no internet capability`() {
        val offlineCapabilities = ShadowNetworkCapabilities.newInstance()
        shadowOf(connectivityManager).setNetworkCapabilities(connectivityManager.activeNetwork, offlineCapabilities)

        assertFalse(SupabaseConfig.isNetworkAvailable())
        assertFalse(SupabaseConfig.canAttemptSupabaseCall())
        assertFalse(SupabaseConfig.isCloudReachable.value)
    }
}
