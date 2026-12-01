package com.donpinol.car

/**
 * Rumbo (hacia donde avanza el carro) a partir del GPS. No depende de Android,
 * para poder probarlo sin la radio.
 *
 * Reglas: solo se acepta un rumbo si el carro realmente avanza y la lectura es fiable.
 * Si no, se conserva el ultimo rumbo valido (nunca se inventa una direccion).
 */
object HeadingLogic {
    /** Por debajo de esta velocidad el rumbo del GPS no es confiable (estando parado "baila"). */
    const val MIN_SPEED_KMH = 5f
    /** Si el GPS informa el error del rumbo y supera esto (grados), se descarta. */
    const val MAX_BEARING_ERROR_DEG = 45f
    /** Cuanto del giro nuevo se aplica en cada lectura (suavizado, 0..1). */
    const val SMOOTH_ALPHA = 0.4f
    /** Un rumbo valido mas viejo que esto (ms) ya se considera "retenido". */
    const val LIVE_WINDOW_MS = 5000L

    /** Lleva cualquier angulo al rango [0, 360). */
    fun normalize(deg: Float): Float {
        val r = deg % 360f
        val n = if (r < 0f) r + 360f else r
        return if (n >= 360f) 0f else n
    }

    /** Giro mas corto de [from] a [to], en (-180, 180]. Cruza 359°/0° sin dar la vuelta larga. */
    fun delta(from: Float, to: Float): Float {
        var d = (to - from) % 360f
        if (d > 180f) d -= 360f
        if (d <= -180f) d += 360f
        return d
    }

    /** Avanza [current] hacia [target] una fraccion [alpha] por el camino mas corto (circular). */
    fun smooth(current: Float, target: Float, alpha: Float): Float =
        normalize(current + delta(current, target) * alpha.coerceIn(0f, 1f))

    /**
     * ¿Esta lectura sirve para actualizar el rumbo?
     * [accuracyM] y [bearingErrorDeg] son null cuando el GPS no los informa.
     */
    fun isUsable(hasBearing: Boolean, bearing: Float, speedKmh: Float, accuracyM: Float?, bearingErrorDeg: Float?): Boolean {
        if (!hasBearing || bearing.isNaN() || bearing.isInfinite()) return false
        if (speedKmh.isNaN() || speedKmh <= MIN_SPEED_KMH) return false
        if (accuracyM != null && accuracyM >= CarLogic.MAX_ACCURACY_M) return false
        if (bearingErrorDeg != null && (bearingErrorDeg.isNaN() || bearingErrorDeg > MAX_BEARING_ERROR_DEG)) return false
        return true
    }
}

/** Guarda el rumbo suavizado y el momento del ultimo rumbo valido. */
class HeadingTracker {
    enum class State {
        /** Nunca hubo un rumbo valido: no se sabe hacia donde apunta el carro. */
        NONE,
        /** Hay rumbo valido reciente. */
        LIVE,
        /** El ultimo rumbo valido ya es viejo (parado o lectura imprecisa): se conserva, no se inventa. */
        HELD
    }

    /** Rumbo suavizado en grados [0, 360), o null si nunca hubo uno valido. */
    @Volatile var heading: Float? = null
        private set
    @Volatile private var lastValidAtMs = 0L
    @Volatile private var hasValid = false

    /** Procesa una lectura. Devuelve true si el rumbo cambio. */
    fun update(hasBearing: Boolean, bearing: Float, speedKmh: Float, accuracyM: Float?, bearingErrorDeg: Float?, nowMs: Long): Boolean {
        if (!HeadingLogic.isUsable(hasBearing, bearing, speedKmh, accuracyM, bearingErrorDeg)) return false
        val current = heading
        heading = if (current == null) HeadingLogic.normalize(bearing)
        else HeadingLogic.smooth(current, bearing, HeadingLogic.SMOOTH_ALPHA)
        lastValidAtMs = nowMs
        hasValid = true
        return true
    }

    fun state(nowMs: Long): State = when {
        !hasValid -> State.NONE
        nowMs - lastValidAtMs <= HeadingLogic.LIVE_WINDOW_MS -> State.LIVE
        else -> State.HELD
    }

    /** Olvida el rumbo (por ejemplo al reiniciar el GPS). */
    fun reset() { heading = null; hasValid = false; lastValidAtMs = 0L }
}
