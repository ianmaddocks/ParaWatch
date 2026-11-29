package com.paravario.parawatch

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.wear.ongoing.OngoingActivity

/**
 * The "session". While it runs the watch's processor stays awake, so Bluetooth data keeps being
 * read and the vibration works with the screen off.
 */
class FlightService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null
    private val model get() = (application as ParaApp).model

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            showOngoing()
        } catch (e: Exception) {
            // Usually a permission that has been taken away.
            model.problem = "Cannot start: ${e.message}"
            stopSelf()
            return START_NOT_STICKY
        }
        if (wakeLock == null) {
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ParaWatch:session")
                .apply { acquire() }    // released when the session ends
        }
        model.startSession()
        return START_STICKY
    }

    override fun onDestroy() {
        model.stopSession()
        wakeLock?.release()
        wakeLock = null
        super.onDestroy()
    }

    private fun showOngoing() {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Session", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_ongoing)
            .setContentTitle("ParaWatch")
            .setContentText("Session running")
            .setContentIntent(open)
            .setOngoing(true)
        OngoingActivity.Builder(this, ID, notification)
            .setStaticIcon(R.drawable.ic_ongoing)
            .setTouchIntent(open)
            .build()
            .apply(this)
        startForeground(ID, notification.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
    }

    companion object {
        private const val CHANNEL = "session"
        private const val ID = 1

        fun start(context: Context) {
            context.startForegroundService(Intent(context, FlightService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FlightService::class.java))
        }
    }
}
