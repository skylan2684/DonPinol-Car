package com.donpinol.car

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * «Valeria, llevame a casa» (pedido de Pinol, 21 dic 2026): Valeria pide la ruta y el launcher la dibuja en su mapa.
 * Si la pantalla principal está viva la traza ya; si no, queda pendiente unos minutos y se traza al volver.
 */
class RutaReceptor : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        if (i.action != ACTION) return
        val dest = i.getStringExtra("destino")?.trim()?.take(120)?.takeIf { it.isNotEmpty() } ?: return
        val l = listener
        if (l != null) l(dest)
        else ctx.getSharedPreferences("donpinol", Context.MODE_PRIVATE).edit()
            .putString("ruta_pedida", dest).putLong("ruta_pedida_t", System.currentTimeMillis()).apply()
    }

    companion object {
        const val ACTION = "com.donpinol.car.RUTA"
        /** La pantalla principal se anota aquí mientras existe. */
        @Volatile var listener: ((String) -> Unit)? = null
        /** Una ruta pedida vale 10 minutos. */
        const val VALID_MS = 10 * 60_000L
    }
}
