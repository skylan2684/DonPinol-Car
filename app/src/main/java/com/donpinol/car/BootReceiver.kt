package com.donpinol.car

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Al arrancar la radio (o tras instalar una version nueva) arranca el servicio de pantalla de inicio. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        HomeKeeper.startService(c)
    }
}
