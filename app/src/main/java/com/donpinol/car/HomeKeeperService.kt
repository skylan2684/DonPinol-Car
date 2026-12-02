package com.donpinol.car

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper

/**
 * Servicio muy liviano: escucha "se encendio la pantalla" y, unos segundos despues, si la radio
 * mostro el launcher del fabricante, trae DonPinol Car al frente. No consume datos ni GPS.
 */
class HomeKeeperService : Service() {

    private val ui = Handler(Looper.getMainLooper())

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { scheduleAttempts() }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundCompat()
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_POWER_CONNECTED)
        }
        registerReceiver(screen, f)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        scheduleAttempts()   // al arrancar la radio
        return START_STICKY
    }

    override fun onDestroy() {
        ui.removeCallbacksAndMessages(null)
        try { unregisterReceiver(screen) } catch (_: Exception) {}
        super.onDestroy()
    }

    private fun scheduleAttempts() {
        ui.removeCallbacksAndMessages(null)
        for (d in HomeKeeperLogic.RETRY_DELAYS_MS) ui.postDelayed({ HomeKeeper.tryBringToFront(this) }, d)
    }

    private fun startForegroundCompat() {
        val chan = "home_keeper"
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel(chan, "Pantalla de inicio", NotificationManager.IMPORTANCE_MIN))
        }
        val n = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, chan) else {
            @Suppress("DEPRECATION") Notification.Builder(this)
        }
        n.setContentTitle("DonPinol Car").setContentText("Pantalla de inicio activa")
            .setSmallIcon(R.mipmap.ic_launcher).setOngoing(true)
        startForeground(41, n.build())
    }
}
