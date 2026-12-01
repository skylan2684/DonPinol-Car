package com.donpinol.car

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/** Una maniobra de la ruta (OSRM): tipo, modificador, calle, metros del tramo que empieza ahi y punto de la maniobra. */
class NavStep(val type: String, val modifier: String?, val name: String, val meters: Double, val lat: Double, val lon: Double, val exit: Int?)

class RouteResult(val points: List<Pair<Double, Double>>, val meters: Double, val seconds: Double, val steps: List<NavStep> = emptyList())

class RouteException(val kind: Kind) : Exception("Ruta: $kind") {
    enum class Kind { ADDRESS_NOT_FOUND, NO_ROUTE, OFFLINE, SERVER }
}

/**
 * Ruta por calles dentro del mapa integrado. Todo con servicios abiertos y sin llaves:
 * Nominatim (OpenStreetMap) para buscar la dirección y OSRM para calcular el camino.
 * Las partes puras (leer respuestas, formatear) se prueban sin Android.
 */
object RouteLogic {
    private const val UA = "DonPinolCar/1.0 (launcher personal del carro; github.com/skylan2684/DonPinol-Car)"
    private val COORDS = Regex("""^\s*(-?\d{1,2}(?:\.\d+)?)\s*[,; ]\s*(-?\d{1,3}(?:\.\d+)?)\s*$""")

    /** "12.4379,-86.8780" -> (12.4379, -86.8780). Null si el texto no son coordenadas. */
    fun parseCoords(text: String): Pair<Double, Double>? {
        val m = COORDS.matchEntire(text) ?: return null
        val lat = m.groupValues[1].toDoubleOrNull() ?: return null
        val lon = m.groupValues[2].toDoubleOrNull() ?: return null
        return if (lat in -90.0..90.0 && lon in -180.0..180.0) lat to lon else null
    }

    fun coordsText(lat: Double, lon: Double): String = String.format(Locale.US, "%.6f,%.6f", lat, lon)

    /** Respuesta de Nominatim (format=json): primer resultado, o null si no hay. */
    fun parseGeocode(json: String): Pair<Double, Double>? = try {
        val arr = JSONArray(json)
        if (arr.length() == 0) null else {
            val o = arr.getJSONObject(0)
            o.getString("lat").toDouble() to o.getString("lon").toDouble()
        }
    } catch (_: Exception) { null }

    /** Respuesta de OSRM (geometries=geojson): puntos (lat, lon), metros y segundos. */
    fun parseRoute(json: String): RouteResult? = try {
        val obj = JSONObject(json)
        val routes = obj.optJSONArray("routes")
        if (obj.optString("code") != "Ok" || routes == null || routes.length() == 0) null else {
            val r = routes.getJSONObject(0)
            val c = r.getJSONObject("geometry").getJSONArray("coordinates")
            val pts = ArrayList<Pair<Double, Double>>(c.length())
            for (i in 0 until c.length()) {
                val p = c.getJSONArray(i)
                pts.add(p.getDouble(1) to p.getDouble(0))
            }
            if (pts.size < 2) null else RouteResult(pts, r.optDouble("distance", 0.0), r.optDouble("duration", 0.0), parseSteps(r))
        }
    } catch (_: Exception) { null }

    /** Maniobras de la ruta (legs[].steps[]), en orden. Vacio si la respuesta no las trae. */
    private fun parseSteps(route: JSONObject): List<NavStep> = try {
        val out = ArrayList<NavStep>()
        val legs = route.optJSONArray("legs")
        if (legs != null) for (i in 0 until legs.length()) {
            val steps = legs.getJSONObject(i).optJSONArray("steps") ?: continue
            for (j in 0 until steps.length()) {
                val st = steps.getJSONObject(j)
                val m = st.getJSONObject("maneuver")
                val loc = m.getJSONArray("location")
                out.add(NavStep(m.optString("type"), m.optString("modifier").ifEmpty { null }, st.optString("name"),
                    st.optDouble("distance", 0.0), loc.getDouble(1), loc.getDouble(0), if (m.has("exit")) m.optInt("exit") else null))
            }
        }
        out
    } catch (_: Exception) { emptyList() }

    /** "4.2 km · 9 min", "850 m · 2 min", "35 km · 1 h 5 min". */
    fun summary(meters: Double, seconds: Double): String {
        val dist = if (meters < 1000) "${(Math.round(meters / 10.0) * 10).toInt()} m"
        else String.format(Locale.US, "%.1f km", meters / 1000.0)
        val mins = Math.max(1, Math.ceil(seconds / 60.0).toInt())
        val time = if (mins >= 60) "${mins / 60} h ${mins % 60} min" else "$mins min"
        return "$dist · $time"
    }

    /** Distancia (m) de un punto al camino dibujado (aproximación plana, suficiente para decenas de metros). */
    fun distanceToRoute(lat: Double, lon: Double, pts: List<Pair<Double, Double>>): Double {
        if (pts.isEmpty()) return Double.MAX_VALUE
        val kx = 111320.0 * Math.cos(Math.toRadians(lat))
        val ky = 110540.0
        fun x(p: Pair<Double, Double>) = (p.second - lon) * kx
        fun y(p: Pair<Double, Double>) = (p.first - lat) * ky
        if (pts.size == 1) return Math.hypot(x(pts[0]), y(pts[0]))
        var best = Double.MAX_VALUE
        for (i in 0 until pts.size - 1) {
            val ax = x(pts[i]); val ay = y(pts[i]); val bx = x(pts[i + 1]); val by = y(pts[i + 1])
            val dx = bx - ax; val dy = by - ay
            val len2 = dx * dx + dy * dy
            val t = if (len2 == 0.0) 0.0 else Math.max(0.0, Math.min(1.0, -(ax * dx + ay * dy) / len2))
            val d = Math.hypot(ax + t * dx, ay + t * dy)
            if (d < best) best = d
        }
        return best
    }

    /** Llegaste: a menos de 60 m del destino. */
    fun arrived(metersToDestination: Float): Boolean = metersToDestination < 60f

    fun geocodeUrl(address: String, nearLat: Double?, nearLon: Double?): String {
        val q = URLEncoder.encode(address.trim(), "UTF-8")
        val bias = if (nearLat != null && nearLon != null)
            "&viewbox=" + String.format(Locale.US, "%.4f,%.4f,%.4f,%.4f", nearLon - 1.0, nearLat + 1.0, nearLon + 1.0, nearLat - 1.0)
        else ""
        return "https://nominatim.openstreetmap.org/search?format=json&limit=1&accept-language=es&q=$q$bias"
    }

    fun routeUrl(fromLat: Double, fromLon: Double, toLat: Double, toLon: Double): String =
        String.format(Locale.US, "https://router.project-osrm.org/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=full&geometries=geojson&steps=true", fromLon, fromLat, toLon, toLat)

    fun messageFor(e: RouteException): String = when (e.kind) {
        RouteException.Kind.ADDRESS_NOT_FOUND -> "No encontré esa dirección en el mapa. Mantén presionado el botón y guarda «Mi ubicación aquí»."
        RouteException.Kind.NO_ROUTE -> "No encontré un camino por calles hasta ese lugar."
        RouteException.Kind.OFFLINE -> "Sin internet para calcular la ruta."
        RouteException.Kind.SERVER -> "El servicio de rutas no respondió. Intenta otra vez."
    }

    // ------------------------------------------------------------ Red (no se prueba aquí)

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 8000
            c.readTimeout = 15000
            c.setRequestProperty("User-Agent", UA)
            val code = c.responseCode
            if (code !in 200..299) throw RouteException(RouteException.Kind.SERVER)
            return c.inputStream.bufferedReader().use { it.readText() }
        } catch (e: RouteException) { throw e
        } catch (_: IOException) { throw RouteException(RouteException.Kind.OFFLINE)
        } finally { c.disconnect() }
    }

    /** Coordenadas guardadas tal cual, o búsqueda de la dirección. */
    fun geocode(address: String, nearLat: Double?, nearLon: Double?): Pair<Double, Double> {
        parseCoords(address)?.let { return it }
        return parseGeocode(get(geocodeUrl(address, nearLat, nearLon))) ?: throw RouteException(RouteException.Kind.ADDRESS_NOT_FOUND)
    }

    fun route(fromLat: Double, fromLon: Double, toLat: Double, toLon: Double): RouteResult =
        parseRoute(get(routeUrl(fromLat, fromLon, toLat, toLon))) ?: throw RouteException(RouteException.Kind.NO_ROUTE)
}

/**
 * Decide cuándo recalcular: te saliste del camino varias lecturas seguidas y pasó un tiempo desde el último
 * recálculo. Una lectura de GPS poco precisa no cuenta, para no recalcular por un salto del GPS.
 */
class OffRouteTracker(
    private val thresholdM: Double = 60.0,
    private val needFixes: Int = 3,
    private val cooldownMs: Long = 20000L
) {
    private var off = 0
    private var lastReroute = Long.MIN_VALUE / 2

    fun update(distToRouteM: Double, accuracyM: Float, nowMs: Long): Boolean {
        if (accuracyM > 40f) return false
        if (distToRouteM <= Math.max(thresholdM, accuracyM * 1.5)) { off = 0; return false }
        off++
        if (off >= needFixes && nowMs - lastReroute >= cooldownMs) {
            off = 0
            lastReroute = nowMs
            return true
        }
        return false
    }

    /** Ruta nueva: se empieza de cero. */
    fun reset(nowMs: Long) { off = 0; lastReroute = nowMs }
}
