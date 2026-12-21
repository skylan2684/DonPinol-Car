package com.donpinol.car.datos

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/** Distancia entre dos puntos (metros). */
object Geo {
    fun distanceM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val p1 = Math.toRadians(lat1); val p2 = Math.toRadians(lat2)
        val dp = p2 - p1; val dl = Math.toRadians(lon2 - lon1)
        val a = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2)
        return 2 * r * Math.asin(Math.min(1.0, Math.sqrt(a)))
    }
}

/** Lee la respuesta de Nominatim (OpenStreetMap, formato jsonv2 con addressdetails). */
object PlaceParser {
    private fun first(a: JSONObject, vararg keys: String): String? {
        for (k in keys) {
            val v = a.optString(k, "").trim()
            if (v.isNotEmpty()) return v
        }
        return null
    }

    fun parse(json: String): PlaceInfo? = try {
        val o = JSONObject(json)
        if (o.has("error")) null
        else {
            val a = o.optJSONObject("address")
            if (a == null) null
            else PlaceInfo(
                road = first(a, "road", "pedestrian", "residential", "footway", "path"),
                area = first(a, "suburb", "neighbourhood", "quarter", "city_district", "hamlet"),
                city = first(a, "city", "town", "village", "municipality")
            )
        }
    } catch (_: Exception) { null }
}

/** Guarda la ultima direccion resuelta: solo un punto, nada de historial de recorridos. */
class PlaceCache(private val maxMeters: Double = 100.0, private val maxAgeMs: Long = 10 * 60_000L) {
    private var lat = 0.0; private var lon = 0.0; private var at = 0L
    private var place: PlaceInfo? = null
    private var has = false

    fun get(la: Double, lo: Double, nowMs: Long): PlaceInfo? {
        if (!has || nowMs - at > maxAgeMs) return null
        return if (Geo.distanceM(lat, lon, la, lo) <= maxMeters) place else null
    }
    fun put(la: Double, lo: Double, p: PlaceInfo, nowMs: Long) { lat = la; lon = lo; at = nowMs; place = p; has = true }
    fun clear() { has = false; place = null }
}

/**
 * Geocodificacion inversa BAJO DEMANDA (solo cuando Valeria la necesita), con cache,
 * al menos [minGapMs] entre llamadas y una pausa [backoffMs] tras un fallo.
 * [fetch] devuelve el JSON o null; no hace falta red para probarlo.
 */
class ReverseGeocoder(
    private val fetch: (Double, Double) -> String?,
    private val clock: () -> Long,
    private val minGapMs: Long = 1100L,
    private val backoffMs: Long = 60_000L,
    private val cache: PlaceCache = PlaceCache()
) {
    private var lastCallAt = Long.MIN_VALUE / 2
    private var blockedUntil = Long.MIN_VALUE / 2
    @Volatile var networkCalls = 0
        private set

    @Synchronized
    fun lookup(lat: Double, lon: Double): PlaceInfo? {
        val now = clock()
        cache.get(lat, lon, now)?.let { return it }
        if (now < blockedUntil) return null
        if (now - lastCallAt < minGapMs) return null
        lastCallAt = now
        networkCalls++
        val place = fetch(lat, lon)?.let { PlaceParser.parse(it) }
        if (place == null) { blockedUntil = now + backoffMs; return null }
        cache.put(lat, lon, place, now)
        return place
    }
}

/** Nominatim publico de OpenStreetMap: sin llave ni costo, pero con politica de uso (1 consulta/s, identificarse). */
object NominatimClient {
    fun fetch(lat: Double, lon: Double, userAgent: String): String? = try {
        val url = URL(String.format(Locale.US,
            "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=%.6f&lon=%.6f&zoom=18&addressdetails=1&accept-language=es", lat, lon))
        val c = url.openConnection() as HttpURLConnection
        c.connectTimeout = 4000
        c.readTimeout = 4000
        c.setRequestProperty("User-Agent", userAgent)
        try {
            if (c.responseCode != 200) null else c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    } catch (_: Exception) { null }
}
