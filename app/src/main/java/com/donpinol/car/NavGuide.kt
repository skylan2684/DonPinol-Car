package com.donpinol.car

import java.util.Locale

/** Avance sobre la ruta: dónde vas, cuánto falta, cuándo llegas y cuál es la siguiente maniobra. */
class NavProgress(
    val stepIndex: Int,            // tramo actual (el que se recorre ahora)
    val metersToManeuver: Double,  // metros hasta la siguiente maniobra
    val nextText: String,          // frase de la siguiente maniobra, ya en español
    val remainingM: Double,
    val remainingS: Double         // estimación a velocidad media de la ruta (sin tráfico en tiempo real)
)

/**
 * Indicaciones de giro y avance sobre la ruta. Sin Android, para poder probarlo.
 * La hora de llegada es una ESTIMACIÓN por la velocidad media de la ruta: no hay datos de tráfico.
 */
object NavGuide {
    fun instruction(s: NavStep): String {
        val on = if (s.name.isNotBlank()) " en ${s.name}" else ""
        val side = when (s.modifier) { "left", "slight left", "sharp left" -> " a la izquierda"; "right", "slight right", "sharp right" -> " a la derecha"; else -> "" }
        return when (s.type) {
            "arrive" -> "Llegas a tu destino$side"
            "depart" -> if (s.name.isNotBlank()) "Avanza por ${s.name}" else "Comienza a avanzar"
            "roundabout", "rotary" -> if (s.exit != null) "En la rotonda toma la salida ${s.exit}$on" else "Entra a la rotonda$on"
            else -> when (s.modifier) {
                "left" -> "Gira a la izquierda$on"
                "right" -> "Gira a la derecha$on"
                "slight left" -> "Gira ligeramente a la izquierda$on"
                "slight right" -> "Gira ligeramente a la derecha$on"
                "sharp left" -> "Gira cerrado a la izquierda$on"
                "sharp right" -> "Gira cerrado a la derecha$on"
                "uturn" -> "Da la vuelta$on"
                "straight" -> "Sigue recto$on"
                else -> "Continúa$on"
            }
        }
    }

    /** "300 m", "1,2 km" para leer en pantalla y en voz. */
    fun distanceText(m: Double): String =
        if (m < 1000) "${(Math.round(m / 10.0) * 10).toInt().coerceAtLeast(10)} m"
        else String.format(Locale("es"), "%.1f km", m / 1000.0)

    private fun segLen(a: Pair<Double, Double>, b: Pair<Double, Double>): Double {
        val kx = 111320.0 * Math.cos(Math.toRadians((a.first + b.first) / 2))
        return Math.hypot((b.second - a.second) * kx, (b.first - a.first) * 110540.0)
    }

    /**
     * Metros recorridos sobre el camino dibujado y distancia lateral, buscando el tramo más cercano.
     * [minAlongM] evita saltar hacia atrás (rutas que se cruzan o regresan por la misma calle).
     */
    fun alongRoute(lat: Double, lon: Double, pts: List<Pair<Double, Double>>, minAlongM: Double = 0.0): Pair<Double, Double> {
        if (pts.size < 2) return 0.0 to Double.MAX_VALUE
        val kx = 111320.0 * Math.cos(Math.toRadians(lat))
        val ky = 110540.0
        var cum = 0.0
        var bestD = Double.MAX_VALUE
        var bestAlong = 0.0
        for (i in 0 until pts.size - 1) {
            val a = pts[i]; val b = pts[i + 1]
            val len = segLen(a, b)
            if (cum + len >= minAlongM - 30.0) {
                val ax = (a.second - lon) * kx; val ay = (a.first - lat) * ky
                val bx = (b.second - lon) * kx; val by = (b.first - lat) * ky
                val dx = bx - ax; val dy = by - ay
                val l2 = dx * dx + dy * dy
                val t = if (l2 == 0.0) 0.0 else Math.max(0.0, Math.min(1.0, -(ax * dx + ay * dy) / l2))
                val d = Math.hypot(ax + t * dx, ay + t * dy)
                if (d < bestD) { bestD = d; bestAlong = cum + t * len }
            }
            cum += len
        }
        return bestAlong to bestD
    }

    private fun polylineLength(pts: List<Pair<Double, Double>>): Double {
        var c = 0.0
        for (i in 0 until pts.size - 1) c += segLen(pts[i], pts[i + 1])
        return c
    }

    /** Null si la ruta no trae maniobras (entonces solo se muestra distancia y tiempo totales). */
    fun progress(lat: Double, lon: Double, r: RouteResult, minAlongM: Double = 0.0): NavProgress? {
        if (r.steps.isEmpty() || r.points.size < 2) return null
        val polyLen = polylineLength(r.points)
        if (polyLen <= 0.0) return null
        val scale = if (r.meters > 0.0) r.meters / polyLen else 1.0
        val along = (alongRoute(lat, lon, r.points, minAlongM / scale).first * scale).coerceIn(0.0, r.meters)
        var start = 0.0
        var idx = r.steps.size - 1
        for (i in r.steps.indices) {
            val end = start + r.steps[i].meters
            if (along < end || i == r.steps.size - 1) { idx = i; break }
            start = end
        }
        val end = start + r.steps[idx].meters
        val toManeuver = (end - along).coerceAtLeast(0.0)
        val next = r.steps.getOrNull(idx + 1)
        val remaining = (r.meters - along).coerceAtLeast(0.0)
        val remS = if (r.meters > 0.0) r.seconds * remaining / r.meters else 0.0
        return NavProgress(idx, toManeuver, next?.let { instruction(it) } ?: "Llegas a tu destino", remaining, remS)
    }

    /** Metros recorridos (en metros de ruta OSRM) para no retroceder en la próxima lectura. */
    fun alongMeters(lat: Double, lon: Double, r: RouteResult, minAlongM: Double = 0.0): Double {
        val polyLen = polylineLength(r.points)
        if (polyLen <= 0.0) return 0.0
        val scale = if (r.meters > 0.0) r.meters / polyLen else 1.0
        return alongRoute(lat, lon, r.points, minAlongM / scale).first * scale
    }
}

/**
 * Avisos de voz de la ruta: uno a ~300 m y otro a ~60 m de cada maniobra, cada uno UNA sola vez.
 * La voz es local (no usa OpenAI). Si el primer dato de un tramo ya está cerca, solo se dice el aviso cercano.
 */
class NavVoice(private val farM: Double = 300.0, private val nearM: Double = 60.0) {
    private var stepIdx = -1
    private var spokeFar = false
    private var spokeNear = false

    fun reset() { stepIdx = -1; spokeFar = false; spokeNear = false }

    fun next(stepIndex: Int, metersToManeuver: Double, text: String, isLastStep: Boolean): String? {
        if (stepIndex != stepIdx) { stepIdx = stepIndex; spokeFar = false; spokeNear = false }
        if (isLastStep) return null   // la llegada la anuncia otra parte
        if (metersToManeuver <= nearM && !spokeNear) {
            spokeNear = true; spokeFar = true
            return text
        }
        if (metersToManeuver <= farM && metersToManeuver > nearM && !spokeFar) {
            spokeFar = true
            val m = (Math.round(metersToManeuver / 50.0) * 50).toInt().coerceAtLeast(50)
            return "En $m metros, " + text.replaceFirstChar { it.lowercase() }
        }
        return null
    }
}
