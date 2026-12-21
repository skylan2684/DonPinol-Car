package com.donpinol.car

import kotlin.math.abs

/**
 * Hora correcta aunque la radio no tenga internet: la señal GPS trae la hora exacta (UTC).
 * Si el reloj del sistema está corrido más de un minuto respecto al GPS, DonPinol Car muestra
 * la hora del GPS. Lógica pura (sin Android) para poder probarla.
 */
object ClockLogic {
    /** Diferencia mínima para corregir: menos de un minuto no se nota y evita saltos. */
    const val MIN_SKEW_MS = 60_000L

    /** Hora GPS mínima creíble (nov 2023): descarta receptores con fechas viejas (error de semana GPS). */
    const val MIN_SANE_GPS_MS = 1_700_000_000_000L

    fun isSaneGpsTime(gpsTimeMs: Long): Boolean = gpsTimeMs >= MIN_SANE_GPS_MS

    /**
     * Cuánto hay que sumar al reloj del sistema para tener la hora del GPS.
     * @param gpsTimeMs hora UTC de la lectura GPS
     * @param fixAgeMs cuánto hace que se tomó esa lectura
     * @param systemNowMs reloj del sistema ahora
     * @return null si la hora GPS no es creíble
     */
    fun skew(gpsTimeMs: Long, fixAgeMs: Long, systemNowMs: Long): Long? {
        if (!isSaneGpsTime(gpsTimeMs)) return null
        return gpsTimeMs + fixAgeMs.coerceAtLeast(0L) - systemNowMs
    }

    /** Hora a mostrar: la del sistema si está bien, la corregida con el GPS si está corrida. */
    fun now(systemNowMs: Long, skewMs: Long): Long =
        if (abs(skewMs) >= MIN_SKEW_MS) systemNowMs + skewMs else systemNowMs

    /** Milisegundos hasta el próximo cambio de minuto de la hora mostrada. */
    fun msToNextMinute(shownNowMs: Long): Long = 60_000L - Math.floorMod(shownNowMs, 60_000L)
}
