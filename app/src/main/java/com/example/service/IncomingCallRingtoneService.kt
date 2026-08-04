package com.example.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Binder
import android.os.IBinder
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sin

class IncomingCallRingtoneService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private val binder = LocalBinder()

    inner class LocalBinder : Binder() {
        fun getService(): IncomingCallRingtoneService = this@IncomingCallRingtoneService
    }

    override fun onBind(intent: Intent?): IBinder {
        return binder
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_INCOMING_RINGTONE -> startIncomingRingtone(this)
            ACTION_START_OUTGOING_RINGTONE -> startOutgoingRingtone(this)
            ACTION_STOP_RINGTONE -> stopRingtone()
        }
        return START_NOT_STICKY
    }

    fun startIncomingRingtone(context: Context) {
        stopRingtone()
        try {
            val player = MediaPlayer()
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )

            var uriLoaded = false
            val defaultRingtoneUri: Uri? = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

            if (defaultRingtoneUri != null) {
                try {
                    player.setDataSource(context, defaultRingtoneUri)
                    player.prepare()
                    uriLoaded = true
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to load default system ringtone URI into MediaPlayer: ${e.message}")
                }
            }

            if (!uriLoaded) {
                // Fallback to custom generated ringtone WAV file using MediaPlayer
                val customWavFile = generateCustomIncomingRingtoneWav(context)
                player.setDataSource(customWavFile.absolutePath)
                player.prepare()
            }

            player.isLooping = true
            player.setVolume(1.0f, 1.0f)
            player.start()
            mediaPlayer = player
            Log.d(TAG, "Incoming call ringtone started playing via MediaPlayer")
        } catch (e: Exception) {
            Log.e(TAG, "Error starting incoming call ringtone: ${e.message}", e)
        }
    }

    fun startOutgoingRingtone(context: Context) {
        stopRingtone()
        try {
            val player = MediaPlayer()
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )

            val customWavFile = generateCustomOutgoingRingtoneWav(context)
            player.setDataSource(customWavFile.absolutePath)
            player.prepare()
            player.isLooping = true
            player.setVolume(0.8f, 0.8f)
            player.start()
            mediaPlayer = player
            Log.d(TAG, "Outgoing call ringtone started playing via MediaPlayer")
        } catch (e: Exception) {
            Log.e(TAG, "Error starting outgoing call ringtone: ${e.message}", e)
        }
    }

    fun stopRingtone() {
        try {
            mediaPlayer?.let {
                if (it.isPlaying) {
                    it.stop()
                }
                it.reset()
                it.release()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping ringtone: ${e.message}")
        } finally {
            mediaPlayer = null
        }
    }

    override fun onDestroy() {
        stopRingtone()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "RingtoneMediaService"
        const val ACTION_START_INCOMING_RINGTONE = "com.example.service.START_INCOMING_RINGTONE"
        const val ACTION_START_OUTGOING_RINGTONE = "com.example.service.START_OUTGOING_RINGTONE"
        const val ACTION_STOP_RINGTONE = "com.example.service.STOP_RINGTONE"

        private var instance: IncomingCallRingtoneService? = null

        fun startIncomingRingtone(context: Context) {
            val intent = Intent(context, IncomingCallRingtoneService::class.java).apply {
                action = ACTION_START_INCOMING_RINGTONE
            }
            try {
                context.startService(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start service via intent: ${e.message}")
            }
            // Direct call fallback
            if (instance == null) {
                instance = IncomingCallRingtoneService()
            }
            instance?.startIncomingRingtone(context)
        }

        fun startOutgoingRingtone(context: Context) {
            val intent = Intent(context, IncomingCallRingtoneService::class.java).apply {
                action = ACTION_START_OUTGOING_RINGTONE
            }
            try {
                context.startService(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start service via intent: ${e.message}")
            }
            if (instance == null) {
                instance = IncomingCallRingtoneService()
            }
            instance?.startOutgoingRingtone(context)
        }

        fun stopRingtone(context: Context) {
            val intent = Intent(context, IncomingCallRingtoneService::class.java).apply {
                action = ACTION_STOP_RINGTONE
            }
            try {
                context.startService(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to stop service via intent: ${e.message}")
            }
            instance?.stopRingtone()
        }

        private fun generateCustomIncomingRingtoneWav(context: Context): File {
            val file = File(context.cacheDir, "incoming_ringtone_custom.wav")
            if (file.exists() && file.length() > 1000) return file

            val sampleRate = 44100
            val melody = listOf(659.25, 830.61, 987.77, 1318.51, 987.77, 830.61) // E5, G#5, B5, E6, B5, G#5
            val noteDurationMs = 180
            val gapDurationMs = 40
            val phrasePauseMs = 600

            val samplesList = mutableListOf<Short>()

            for (freq in melody) {
                val numSamples = sampleRate * noteDurationMs / 1000
                for (i in 0 until numSamples) {
                    val t = i.toDouble() / sampleRate
                    val envelope = if (i < 200) i / 200.0 else if (i > numSamples - 200) (numSamples - i) / 200.0 else 1.0
                    val wave = sin(2.0 * Math.PI * freq * t) * envelope
                    samplesList.add((wave * Short.MAX_VALUE * 0.8).toInt().toShort())
                }
                val gapSamples = sampleRate * gapDurationMs / 1000
                for (i in 0 until gapSamples) {
                    samplesList.add(0)
                }
            }
            val pauseSamples = sampleRate * phrasePauseMs / 1000
            for (i in 0 until pauseSamples) {
                samplesList.add(0)
            }

            val pcmData = ShortArray(samplesList.size) { samplesList[it] }
            writeWavFile(file, pcmData, sampleRate)
            return file
        }

        private fun generateCustomOutgoingRingtoneWav(context: Context): File {
            val file = File(context.cacheDir, "outgoing_ringtone_custom.wav")
            if (file.exists() && file.length() > 1000) return file

            val sampleRate = 44100
            val durationMs = 1000
            val pauseMs = 2000
            val numSamples = sampleRate * durationMs / 1000
            val samplesList = mutableListOf<Short>()

            for (i in 0 until numSamples) {
                val t = i.toDouble() / sampleRate
                val freq1 = 440.0
                val freq2 = 480.0
                val envelope = if (i < 200) i / 200.0 else if (i > numSamples - 200) (numSamples - i) / 200.0 else 1.0
                val wave = ((sin(2.0 * Math.PI * freq1 * t) + sin(2.0 * Math.PI * freq2 * t)) / 2.0) * envelope
                samplesList.add((wave * Short.MAX_VALUE * 0.7).toInt().toShort())
            }
            val pauseSamples = sampleRate * pauseMs / 1000
            for (i in 0 until pauseSamples) {
                samplesList.add(0)
            }

            val pcmData = ShortArray(samplesList.size) { samplesList[it] }
            writeWavFile(file, pcmData, sampleRate)
            return file
        }

        private fun writeWavFile(file: File, pcmData: ShortArray, sampleRate: Int) {
            val totalAudioLen = (pcmData.size * 2).toLong()
            val totalDataLen = totalAudioLen + 36
            val channels = 1
            val byteRate = (sampleRate * channels * 2).toLong()

            val header = ByteArray(44)
            header[0] = 'R'.code.toByte()
            header[1] = 'I'.code.toByte()
            header[2] = 'F'.code.toByte()
            header[3] = 'F'.code.toByte()
            header[4] = (totalDataLen and 0xff).toByte()
            header[5] = (totalDataLen shr 8 and 0xff).toByte()
            header[6] = (totalDataLen shr 16 and 0xff).toByte()
            header[7] = (totalDataLen shr 24 and 0xff).toByte()
            header[8] = 'W'.code.toByte()
            header[9] = 'A'.code.toByte()
            header[10] = 'V'.code.toByte()
            header[11] = 'E'.code.toByte()
            header[12] = 'f'.code.toByte()
            header[13] = 'm'.code.toByte()
            header[14] = 't'.code.toByte()
            header[15] = ' '.code.toByte()
            header[16] = 16
            header[17] = 0
            header[18] = 0
            header[19] = 0
            header[20] = 1
            header[21] = 0
            header[22] = channels.toByte()
            header[23] = 0
            header[24] = (sampleRate.toLong() and 0xff).toByte()
            header[25] = (sampleRate.toLong() shr 8 and 0xff).toByte()
            header[26] = (sampleRate.toLong() shr 16 and 0xff).toByte()
            header[27] = (sampleRate.toLong() shr 24 and 0xff).toByte()
            header[28] = (byteRate and 0xff).toByte()
            header[29] = (byteRate shr 8 and 0xff).toByte()
            header[30] = (byteRate shr 16 and 0xff).toByte()
            header[31] = (byteRate shr 24 and 0xff).toByte()
            header[32] = (channels * 2).toByte()
            header[33] = 0
            header[34] = 16
            header[35] = 0
            header[36] = 'd'.code.toByte()
            header[37] = 'a'.code.toByte()
            header[38] = 't'.code.toByte()
            header[39] = 'a'.code.toByte()
            header[40] = (totalAudioLen and 0xff).toByte()
            header[41] = (totalAudioLen shr 8 and 0xff).toByte()
            header[42] = (totalAudioLen shr 16 and 0xff).toByte()
            header[43] = (totalAudioLen shr 24 and 0xff).toByte()

            FileOutputStream(file).use { out ->
                out.write(header)
                val buffer = ByteBuffer.allocate(pcmData.size * 2).order(ByteOrder.LITTLE_ENDIAN)
                for (sample in pcmData) {
                    buffer.putShort(sample)
                }
                out.write(buffer.array())
            }
        }
    }
}
