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
            val jpegBytes = imageProxy.toJpeg() ?: return null
            val options = BitmapFactory.Options().apply {
                inSampleSize = 2 // downsample
            }
            val originalBitmap = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, options) ?: return null
            
            // Scale to standard small resolution for smooth realtime socket transfer
            val scaleWidth = 180
            val scaleHeight = (originalBitmap.height * (scaleWidth.toFloat() / originalBitmap.width)).toInt()
            val scaledBitmap = Bitmap.createScaledBitmap(originalBitmap, scaleWidth, scaleHeight, true)
            
            val baos = ByteArrayOutputStream()
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 20, baos) // 20% quality is perfect
            
            if (originalBitmap != scaledBitmap) {
                originalBitmap.recycle()
            }
            scaledBitmap.recycle()
            
            val compressedBytes = baos.toByteArray()
            return Base64.encodeToString(compressedBytes, Base64.NO_WRAP)
        } catch (e: Exception) {
            Log.e("RealtimeMedia", "Error processing camera frame: ${e.message}")
            return null
        } finally {
            imageProxy.close()
        }
    }

    private fun ImageProxy.toJpeg(): ByteArray? {
        try {
            val yBuffer = planes[0].buffer
            val uBuffer = planes[1].buffer
            val vBuffer = planes[2].buffer

            val ySize = yBuffer.remaining()
            val uSize = uBuffer.remaining()
            val vSize = vBuffer.remaining()

            val nv21 = ByteArray(ySize + uSize + vSize)

            yBuffer.get(nv21, 0, ySize)
            vBuffer.get(nv21, ySize, vSize)
            uBuffer.get(nv21, ySize + vSize, uSize)

            val yuvImage = YuvImage(nv21, ImageFormat.NV21, this.width, this.height, null)
            val out = ByteArrayOutputStream()
            yuvImage.compressToJpeg(Rect(0, 0, this.width, this.height), 50, out)
            return out.toByteArray()
        } catch (e: Exception) {
            Log.e("RealtimeMedia", "toJpeg failed: ${e.message}")
            return null
        }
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
