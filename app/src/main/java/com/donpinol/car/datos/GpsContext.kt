package com.donpinol.car.datos

import com.donpinol.car.CarLogic
import com.donpinol.car.HeadingTracker
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Ultima lectura de GPS (solo la ultima: no se guarda historial de posiciones). */
data class GpsFix(
    val lat: Double,
    val lon: Double,
    val accuracyM: Float?,
    val speedKmh: Float?,
    val atElapsedMs: Long,   // SystemClock.elapsedRealtime() al recibirla
    val atWallMs: Long       // hora de reloj, solo para decir "a las HH:mm:ss"
)

/** Calle / barrio / ciudad obtenidos de la geocodificacion inversa (cualquiera puede faltar). */
data class PlaceInfo(val road: String?, val area: String?, val city: String?) {
    val isEmpty: Boolean get() = road == null && area == null && city == null
}

/**
 * Arma lo que Valeria sabe de la posicion. Solo datos reales:
 * si no hay GPS fresco lo dice (estado ausente/obsoleta/imprecisa) y NO se usa una ciudad por defecto.
 * No incluye coordenadas: al servidor/OpenAI solo llega texto (calle, barrio, ciudad) y el estado.
 */
object GpsContext {
    /** Una lectura mas vieja que esto (ms) ya no es "ahora". */
    const val FRESH_MS = 15_000L
    /** Con mas error que esto (m) no se afirma calle ni barrio. */
    const val OK_ACCURACY_M = 50f

    const val NOTE = "Si ubicacion_estado no es 'ok', di claramente que no sabes donde estamos ahora; " +
        "nunca supongas Leon ni otra ciudad. No inventes calle, barrio ni rumbo que no aparezcan aqui."

    fun fields(
        fix: GpsFix?,
        permission: Boolean,
        providerOn: Boolean,
        headingDeg: Float?,
        headingState: HeadingTracker.State,
        place: PlaceInfo?,
        nowElapsedMs: Long,
        tz: TimeZone = TimeZone.getDefault()
    ): Map<String, Any> {
        val o = LinkedHashMap<String, Any>()
        o["nota"] = NOTE
        when {
            !permission -> { o["ubicacion_estado"] = "ausente"; o["motivo"] = "falta el permiso de ubicacion"; return o }
            !providerOn -> { o["ubicacion_estado"] = "ausente"; o["motivo"] = "el GPS esta apagado"; return o }
            fix == null -> { o["ubicacion_estado"] = "ausente"; o["motivo"] = "todavia no hay senal de GPS"; return o }
        }
        fix!!
        val ageS = ((nowElapsedMs - fix.atElapsedMs).coerceAtLeast(0L)) / 1000L
        val hora = SimpleDateFormat("HH:mm:ss", Locale.US).apply { timeZone = tz }.format(java.util.Date(fix.atWallMs))
        o["hora_fijacion"] = hora
        o["hace_seg"] = ageS
        if (nowElapsedMs - fix.atElapsedMs > FRESH_MS) {
            o["ubicacion_estado"] = "obsoleta"
            o["motivo"] = "la ultima lectura de GPS es vieja"
            return o
        }
        val acc = fix.accuracyM
        if (acc != null) o["precision_m"] = Math.round(acc)
        if (acc == null || acc > OK_ACCURACY_M) {
            o["ubicacion_estado"] = "imprecisa"
            o["motivo"] = if (acc == null) "el GPS no informa su precision" else "la precision del GPS es baja"
            return o
        }
        o["ubicacion_estado"] = "ok"

        fix.speedKmh?.let { o["velocidad_kmh"] = Math.round(CarLogic.displayKmh(it / 3.6f, true)) }

        when {
            headingDeg != null && headingState == HeadingTracker.State.LIVE -> {
                o["rumbo_grados"] = Math.round(headingDeg) % 360
                o["rumbo"] = CarLogic.compass(headingDeg)
            }
            headingState == HeadingTracker.State.HELD -> o["rumbo"] = "sin rumbo actual (parado o lectura imprecisa)"
            else -> o["rumbo"] = "no disponible"
        }

        if (place == null || place.isEmpty) {
            o["direccion"] = "no verificable"
        } else {
            place.road?.let { o["calle"] = it }
            place.area?.let { o["barrio"] = it }
            place.city?.let { o["ciudad"] = it }
            o["direccion_fuente"] = "OpenStreetMap, aproximada"
        }
        return o
    }
}
