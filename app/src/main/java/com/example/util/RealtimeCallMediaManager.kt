package com.example.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Base64
import android.util.Log
import androidx.camera.core.ImageProxy
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream

class RealtimeCallMediaManager(private val context: Context) {

    private val sampleRate = 8000
    private val channelConfigIn = AudioFormat.CHANNEL_IN_MONO
    private val channelConfigOut = AudioFormat.CHANNEL_OUT_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT

    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var recordingJob: Job? = null
    private val coroutineScope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    // Callback for when audio frame is recorded
    var onAudioFrameRecorded: ((String) -> Unit)? = null

    // Call state
    var isRecording = false
        private set

    private fun ensureAudioTrackStarted() {
        if (audioTrack != null) return
        try {
            val minBufSize = AudioTrack.getMinBufferSize(sampleRate, channelConfigOut, audioFormat)
            audioTrack = AudioTrack(
                AudioManager.STREAM_VOICE_CALL,
                sampleRate,
                channelConfigOut,
                audioFormat,
                minBufSize,
                AudioTrack.MODE_STREAM
            ).apply {
                play()
            }
            Log.d("RealtimeMedia", "AudioTrack initialized successfully")
        } catch (e: Exception) {
            Log.e("RealtimeMedia", "Failed to initialize AudioTrack: ${e.message}")
        }
    }

    fun startRecording() {
        if (isRecording) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Log.w("RealtimeMedia", "Missing RECORD_AUDIO permission")
            return
        }

        try {
            ensureAudioTrackStarted()
            val minBufSize = AudioRecord.getMinBufferSize(sampleRate, channelConfigIn, audioFormat)
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelConfigIn,
                audioFormat,
                minBufSize
            )

            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                Log.e("RealtimeMedia", "AudioRecord could not be initialized")
                return
            }

            audioRecord?.startRecording()
            isRecording = true
            Log.d("RealtimeMedia", "AudioRecord started successfully")

            recordingJob = coroutineScope.launch {
                val buffer = ByteArray(2048)
                while (isRecording && isActive) {
                    val readBytes = audioRecord?.read(buffer, 0, buffer.size) ?: 0
                    if (readBytes > 0) {
                        val base64Data = Base64.encodeToString(buffer, 0, readBytes, Base64.NO_WRAP)
                        onAudioFrameRecorded?.invoke(base64Data)
                    }
                    delay(30) // ~30ms audio chunks
                }
            }
        } catch (e: Exception) {
            Log.e("RealtimeMedia", "Error starting AudioRecord: ${e.message}")
        }
    }

    fun stopRecording() {
        isRecording = false
        recordingJob?.cancel()
        recordingJob = null
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (e: Exception) {
            // ignore
        }
        audioRecord = null
        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (e: Exception) {
            // ignore
        }
        audioTrack = null
        Log.d("RealtimeMedia", "AudioRecord and AudioTrack stopped")
    }

    fun playAudioFrame(base64Data: String) {
        ensureAudioTrackStarted()
        val track = audioTrack ?: return
        try {
            val pcmBytes = Base64.decode(base64Data, Base64.DEFAULT)
            track.write(pcmBytes, 0, pcmBytes.size)
        } catch (e: Exception) {
            Log.e("RealtimeMedia", "Error playing audio frame: ${e.message}")
        }
    }

    fun processCameraFrame(imageProxy: ImageProxy): String? {
        try {
            val rawBitmap = imageProxyToBitmap(imageProxy) ?: return null
            val rotationDegrees = imageProxy.imageInfo.rotationDegrees
            return encodeBitmapToHdJpegBase64(
                source = rawBitmap,
                rotationDegrees = rotationDegrees,
                maxLongSide = HD_MAX_LONG_SIDE,
                initialQuality = HD_JPEG_QUALITY,
                recycleSource = true
            )
        } catch (e: Exception) {
            Log.e("RealtimeMedia", "Error processing camera frame: ${e.message}")
            return null
        } finally {
            imageProxy.close()
        }
    }

    private fun imageProxyToBitmap(imageProxy: ImageProxy): Bitmap? {
        try {
            return imageProxy.toBitmap()
        } catch (t: Throwable) {
            Log.w("RealtimeMedia", "ImageProxy.toBitmap() fallback triggered: ${t.message}")
        }
        return decodeYuv420888Fallback(imageProxy)
    }

    private fun decodeYuv420888Fallback(imageProxy: ImageProxy): Bitmap? {
        if (imageProxy.format != ImageFormat.YUV_420_888 || imageProxy.planes.size < 3) {
            return null
        }
        return try {
            val nv21 = yuv420888ToNv21(imageProxy)
            val yuvImage = YuvImage(nv21, ImageFormat.NV21, imageProxy.width, imageProxy.height, null)
            val out = ByteArrayOutputStream()
            yuvImage.compressToJpeg(Rect(0, 0, imageProxy.width, imageProxy.height), 92, out)
            val jpegBytes = out.toByteArray()
            BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
        } catch (e: Exception) {
            Log.e("RealtimeMedia", "YUV fallback decode failed: ${e.message}")
            null
        }
    }

    internal fun yuv420888ToNv21(image: ImageProxy): ByteArray {
        val width = image.width
        val height = image.height
        val ySize = width * height
        val uvSize = ySize / 2
        val nv21 = ByteArray(ySize + uvSize)

        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val yBuffer = yPlane.buffer.duplicate().apply { rewind() }
        val uBuffer = uPlane.buffer.duplicate().apply { rewind() }
        val vBuffer = vPlane.buffer.duplicate().apply { rewind() }

        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride

        var pos = 0
        if (yRowStride == width && yPixelStride == 1) {
            yBuffer.get(nv21, 0, ySize)
            pos = ySize
        } else {
            for (row in 0 until height) {
                val rowStart = row * yRowStride
                if (yPixelStride == 1) {
                    yBuffer.position(rowStart)
                    yBuffer.get(nv21, pos, width)
                    pos += width
                } else {
                    for (col in 0 until width) {
                        nv21[pos++] = yBuffer.get(rowStart + col * yPixelStride)
                    }
                }
            }
        }

        val chromaHeight = height / 2
        val chromaWidth = width / 2
        val vRowStride = vPlane.rowStride
        val vPixelStride = vPlane.pixelStride
        val uRowStride = uPlane.rowStride
        val uPixelStride = uPlane.pixelStride

        for (row in 0 until chromaHeight) {
            val vRowStart = row * vRowStride
            val uRowStart = row * uRowStride
            for (col in 0 until chromaWidth) {
                nv21[pos++] = vBuffer.get(vRowStart + col * vPixelStride)
                nv21[pos++] = uBuffer.get(uRowStart + col * uPixelStride)
            }
        }

        return nv21
    }

    internal fun encodeBitmapToHdJpegBase64(
        source: Bitmap,
        rotationDegrees: Int,
        maxLongSide: Int = HD_MAX_LONG_SIDE,
        initialQuality: Int = HD_JPEG_QUALITY,
        recycleSource: Boolean = false
    ): String? {
        val normRotation = ((rotationDegrees % 360) + 360) % 360
        val swapsAxes = normRotation == 90 || normRotation == 270
        val rotatedWidth = if (swapsAxes) source.height else source.width
        val rotatedHeight = if (swapsAxes) source.width else source.height
        val longSide = maxOf(rotatedWidth, rotatedHeight)
        val scale = if (longSide > maxLongSide && longSide > 0) {
            maxLongSide.toFloat() / longSide.toFloat()
        } else {
            1f
        }

        val outputBitmap = if (normRotation != 0 || scale != 1f) {
            val matrix = android.graphics.Matrix().apply {
                if (normRotation != 0) postRotate(normRotation.toFloat())
                if (scale != 1f) postScale(scale, scale)
            }
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        } else {
            source
        }

        return try {
            val baos = ByteArrayOutputStream()
            outputBitmap.compress(Bitmap.CompressFormat.JPEG, initialQuality, baos)
            if (baos.size() > MAX_WS_FRAME_BYTES) {
                baos.reset()
                outputBitmap.compress(Bitmap.CompressFormat.JPEG, FALLBACK_JPEG_QUALITY, baos)
            }
            Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        } finally {
            if (outputBitmap !== source) {
                outputBitmap.recycle()
            }
            if (recycleSource && !source.isRecycled) {
                source.recycle()
            }
        }
    }

    companion object {
        private const val HD_MAX_LONG_SIDE = 1280
        private const val HD_JPEG_QUALITY = 80
        private const val FALLBACK_JPEG_QUALITY = 66
        private const val MAX_WS_FRAME_BYTES = 160_000
    }

    fun release() {
        stopRecording()
        coroutineScope.cancel()
        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (e: Exception) {
            // ignore
        }
        audioTrack = null
        Log.d("RealtimeMedia", "Released RealtimeCallMediaManager")
    }
}
