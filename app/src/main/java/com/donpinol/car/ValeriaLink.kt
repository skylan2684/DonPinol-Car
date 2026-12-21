package com.donpinol.car

import android.content.Context
import android.content.Intent
import org.json.JSONObject

/**
 * Valeria (app aparte, com.donpinol.valeriapantalla) en la pantalla del carro (pedido de Pinol, 21 dic 2026).
 * El launcher la abre (voz o video), le pasa dónde va el carro y recibe de ella las rutas («llevame a casa»).
 * A Valeria solo le llega texto (calle, barrio, ciudad, velocidad, ruta) y la posición para buscar lugares cerca.
 */
object ValeriaLink {
    const val PKG = "com.donpinol.valeriapantalla"
    const val ACTION_DATOS = "com.donpinol.valeria.CARRO"
    /** Más que esto (km/h) es «en marcha»: la videollamada no abre. */
    const val PARKED_KMH = 5f

    fun installed(ctx: Context): Boolean = try { ctx.packageManager.getPackageInfo(PKG, 0); true } catch (_: Exception) { false }

    /** accion = "voz" (llamada de voz) o "video" (videollamada) o null (su chat). */
    fun open(ctx: Context, accion: String?, datos: JSONObject?): Boolean {
        val i = Intent(Intent.ACTION_MAIN).setClassName(PKG, "$PKG.MainActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        accion?.let { i.putExtra("accion", it) }
        datos?.let { i.putExtra("carro", it.toString()) }
        return AppLauncher.start(ctx, i)
    }

    fun send(ctx: Context, datos: JSONObject) {
        try { ctx.sendBroadcast(Intent(ACTION_DATOS).setPackage(PKG).putExtra("datos", datos.toString())) } catch (_: Exception) {}
    }

    /** ¿Se puede abrir la videollamada? Solo con el carro parado (o sin dato de velocidad). */
    fun videoAllowed(kmh: Float?): Boolean = kmh == null || kmh <= PARKED_KMH
}
