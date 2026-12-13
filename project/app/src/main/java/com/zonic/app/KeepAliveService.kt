package com.zonic.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager

class KeepAliveService : Service() {
    private var wl: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            VoiceBus.stopHook?.invoke()
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel("zonic_listen", "ZONIC baatcheet", NotificationManager.IMPORTANCE_LOW))
            val open = PendingIntent.getActivity(
                this, 0,
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE
            )
            val stop = PendingIntent.getService(
                this, 1,
                Intent(this, KeepAliveService::class.java).setAction("STOP"),
                PendingIntent.FLAG_IMMUTABLE
            )
            val n = Notification.Builder(this, "zonic_listen")
                .setContentTitle("ZONIC sun rahi hai")
                .setContentText("Baatcheet chal rahi hai")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setOngoing(true)
                .setContentIntent(open)
                .addAction(Notification.Action.Builder(0, "Roko", stop).build())
                .build()
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(1, n)
            }
            if (wl == null) {
                val pm = getSystemService(POWER_SERVICE) as PowerManager
                wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "zonic:listen")
                wl?.acquire(60 * 60 * 1000L)
            }
        } catch (e: Exception) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        try {
            wl?.release()
        } catch (e: Exception) {
        }
        wl = null
        super.onDestroy()
    }
}
