package com.m57.hermescontrol.data.voice.gemini

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.m57.hermescontrol.MainActivity
import com.m57.hermescontrol.R

/**
 * Foreground service of type `microphone` for the duration of a Gemini Live call. Without it,
 * Android (Doze / cached-app freezing) cuts the mic and the socket about a minute after the
 * screen turns off. It owns no call state: [GeminiLiveCallManager] starts and stops it, and its
 * notification's hang-up action routes back to the manager.
 */
class VoiceCallService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.voice_call_channel),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (intent?.action == ACTION_HANG_UP) {
            GeminiLiveCallManager.hangUp()
            stopSelf()
            return START_NOT_STICKY
        }
        val open =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val hangUp =
            PendingIntent.getService(
                this,
                1,
                Intent(this, VoiceCallService::class.java).setAction(ACTION_HANG_UP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val notification =
            NotificationCompat
                .Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(getString(R.string.voice_call_notification_title))
                .setContentText(getString(R.string.voice_call_notification_text))
                .setContentIntent(open)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setOngoing(true)
                .addAction(0, getString(R.string.voice_call_hang_up), hangUp)
                .build()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: RuntimeException) {
            // Refused (no mic permission, or started from the background): the call still runs
            // while the app is visible; it just loses Doze protection.
            stopSelf()
        }
        // The call lives in memory: never restart an orphan service after process death.
        return START_NOT_STICKY
    }

    companion object {
        private const val CHANNEL_ID = "voice_call"
        private const val NOTIFICATION_ID = 0x6E11
        private const val ACTION_HANG_UP = "com.m57.hermescontrol.voice.HANG_UP"

        fun start(context: Context) {
            val appContext = context.applicationContext
            runCatching {
                appContext.startForegroundService(Intent(appContext, VoiceCallService::class.java))
            }
        }

        fun stop(context: Context) {
            val appContext = context.applicationContext
            appContext.stopService(Intent(appContext, VoiceCallService::class.java))
        }
    }
}
