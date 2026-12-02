package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.example.util.RealtimeCallMediaManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RealtimeCallMediaManagerTest {

    @Test
    fun `rotates 720p landscape sensor frame by 270 degrees into upright HD portrait`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = RealtimeCallMediaManager(context)
        val sensorBitmap = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
        sensorBitmap.eraseColor(Color.rgb(40, 120, 200))

        val base64 = manager.encodeBitmapToHdJpegBase64(
            source = sensorBitmap,
            rotationDegrees = 270,
            recycleSource = true
        )

        assertNotNull(base64)
        val bytes = Base64.decode(base64, Base64.NO_WRAP)
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertNotNull(decoded)
        assertEquals(720, decoded.width)
        assertEquals(1280, decoded.height)
        assertTrue(decoded.height > decoded.width)
        decoded.recycle()
        manager.release()
    }

    @Test
    fun `scales 1080p frame rotated by 90 degrees cleanly to 720x1280 HD portrait`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = RealtimeCallMediaManager(context)
        val sensorBitmap = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        sensorBitmap.eraseColor(Color.rgb(220, 140, 90))

        val base64 = manager.encodeBitmapToHdJpegBase64(
            source = sensorBitmap,
            rotationDegrees = 90,
            recycleSource = true
        )

        assertNotNull(base64)
        val bytes = Base64.decode(base64, Base64.NO_WRAP)
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertNotNull(decoded)
        assertEquals(720, decoded.width)
        assertEquals(1280, decoded.height)
        decoded.recycle()
        manager.release()
    }
}
