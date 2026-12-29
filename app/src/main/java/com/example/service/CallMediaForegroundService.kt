package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Android 14+ compliant Foreground Service supporting active call media
 * (`camera|microphone`) and elevated `mediaProjection` screen sharing.
 *
 * Critical Android 14+ ordering: [startForScreenShare] MUST be invoked only after
 * receiving a valid RESULT_OK Intent from MediaProjectionManager and BEFORE
 * creating/starting the MediaProjection or LiveKit screen share track.
 */
class CallMediaForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_SERVICE -> {
                _isRunning.value = false
                _isScreenSharingActive.value = false
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_USER_STOP_SCREEN_SHARE -> {
                _isScreenSharingActive.value = false
                _stopScreenShareRequests.tryEmit(Unit)
                val title = intent.getStringExtra(EXTRA_CALLER_NAME).orEmpty()
                val isVideo = intent.getBooleanExtra(EXTRA_IS_VIDEO, false)
                promoteForeground(
                    callerName = title,
                    isVideo = isVideo,
                    isScreenSharing = false
                )
                return START_NOT_STICKY
            }
            ACTION_START_CALL_MEDIA, ACTION_START_SCREEN_SHARE -> {
                val callerName = intent.getStringExtra(EXTRA_CALLER_NAME).orEmpty()
                val isVideo = intent.getBooleanExtra(EXTRA_IS_VIDEO, false)
                val isScreenShare = intent.action == ACTION_START_SCREEN_SHARE ||
                    intent.getBooleanExtra(EXTRA_IS_SCREEN_SHARE, false)
                _isRunning.value = true
                _isScreenSharingActive.value = isScreenShare
                promoteForeground(
                    callerName = callerName,
                    isVideo = isVideo,
                    isScreenSharing = isScreenShare
                )
                return START_NOT_STICKY
            }
            else -> {
                promoteForeground(callerName = "", isVideo = false, isScreenSharing = false)
                return START_NOT_STICKY
            }
        }
    }

    override fun onDestroy() {
        _isRunning.value = false
        _isScreenSharingActive.value = false
        super.onDestroy()
    }

    private fun promoteForeground(
        callerName: String,
        isVideo: Boolean,
        isScreenSharing: Boolean
    ) {
        ensureNotificationChannel()
        val notification = buildNotification(callerName, isScreenSharing)

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var mask = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            if (isVideo) {
                mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            }
            if (isScreenSharing) {
                mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            }
            mask
        } else {
            0
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, fgsType)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (t: Throwable) {
            // Fallback: if microphone/camera permission wasn't granted yet when escalating
            // MediaProjection on Android 14+, retry with strict MEDIA_PROJECTION type only.
            Log.w(TAG, "Primary startForeground(type=$fgsType) failed: ${t.message}")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && isScreenSharing) {
                try {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                    )
                } catch (inner: Throwable) {
                    Log.e(TAG, "MediaProjection startForeground failed: ${inner.message}", inner)
                }
            }
        }
    }

    private fun buildNotification(callerName: String, isScreenSharing: Boolean): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            101,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (isScreenSharing) {
            getString(R.string.call_fgs_title_sharing)
        } else {
            getString(R.string.call_fgs_title_active)
        }
        val body = when {
            isScreenSharing && callerName.isNotBlank() -> "Live screen & call with $callerName"
            isScreenSharing -> "Your screen is visible to call participants"
            callerName.isNotBlank() -> "Connected with $callerName"
            else -> "Tap to return to active call"
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentPendingIntent)

        if (isScreenSharing) {
            val stopShareIntent = Intent(this, CallMediaForegroundService::class.java).apply {
                action = ACTION_USER_STOP_SCREEN_SHARE
                putExtra(EXTRA_CALLER_NAME, callerName)
            }
            val stopSharePending = PendingIntent.getService(
                this,
                102,
                stopShareIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                0,
                getString(R.string.call_fgs_stop_share),
                stopSharePending
            )
        }

        return builder.build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.call_fgs_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.call_fgs_channel_desc)
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun stopForegroundCompat() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (_: Throwable) {
        }
    }

    companion object {
        private const val TAG = "CallMediaFgs"
        private const val CHANNEL_ID = "yaga_call_media_channel"
        private const val NOTIFICATION_ID = 4401

        const val ACTION_START_CALL_MEDIA = "com.example.service.START_CALL_MEDIA"
        const val ACTION_START_SCREEN_SHARE = "com.example.service.START_SCREEN_SHARE"
        const val ACTION_USER_STOP_SCREEN_SHARE = "com.example.service.USER_STOP_SCREEN_SHARE"
        const val ACTION_STOP_SERVICE = "com.example.service.STOP_CALL_MEDIA"

        private const val EXTRA_CALLER_NAME = "extra_caller_name"
        private const val EXTRA_IS_VIDEO = "extra_is_video"
        private const val EXTRA_IS_SCREEN_SHARE = "extra_is_screen_share"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _isScreenSharingActive = MutableStateFlow(false)
        val isScreenSharingActive: StateFlow<Boolean> = _isScreenSharingActive.asStateFlow()

        private val _stopScreenShareRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
        val stopScreenShareRequests: SharedFlow<Unit> = _stopScreenShareRequests.asSharedFlow()

        fun startForCall(context: Context, callerName: String, isVideo: Boolean) {
            val intent = Intent(context.applicationContext, CallMediaForegroundService::class.java).apply {
                action = ACTION_START_CALL_MEDIA
                putExtra(EXTRA_CALLER_NAME, callerName)
                putExtra(EXTRA_IS_VIDEO, isVideo)
                putExtra(EXTRA_IS_SCREEN_SHARE, false)
            }
            dispatchServiceStart(context.applicationContext, intent)
        }

        fun startForScreenShare(context: Context, callerName: String, isVideo: Boolean) {
            val intent = Intent(context.applicationContext, CallMediaForegroundService::class.java).apply {
                action = ACTION_START_SCREEN_SHARE
                putExtra(EXTRA_CALLER_NAME, callerName)
                putExtra(EXTRA_IS_VIDEO, isVideo)
                putExtra(EXTRA_IS_SCREEN_SHARE, true)
            }
            dispatchServiceStart(context.applicationContext, intent)
        }

        fun downgradeFromScreenShare(context: Context, callerName: String, isVideo: Boolean) {
            if (!_isRunning.value) return
            startForCall(context, callerName, isVideo)
        }

        fun stop(context: Context) {
            _isRunning.value = false
            _isScreenSharingActive.value = false
            val appCtx = context.applicationContext
            try {
                appCtx.stopService(Intent(appCtx, CallMediaForegroundService::class.java))
            } catch (_: Throwable) {
            }
        }

        private fun dispatchServiceStart(appCtx: Context, intent: Intent) {
            try {
                ContextCompat.startForegroundService(appCtx, intent)
            } catch (t: Throwable) {
                Log.w(TAG, "startForegroundService failed: ${t.message}")
                try {
                    appCtx.startService(intent)
                } catch (_: Throwable) {
                }
            }
        }
    }
}
