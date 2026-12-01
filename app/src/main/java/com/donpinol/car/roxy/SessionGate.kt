package com.donpinol.car.roxy

/** Decide si toca saludar: una vez por sesión, no cada vez que se vuelve de otra app. */
object SessionGate {
    const val GAP_MS = 90L * 60 * 1000

    /** elapsed = SystemClock.elapsedRealtime(); si baja, la radio se reinició. */
    fun shouldGreet(nowElapsed: Long, lastElapsed: Long, gapMs: Long = GAP_MS): Boolean =
        lastElapsed < 0 || nowElapsed < lastElapsed || nowElapsed - lastElapsed >= gapMs
}
