package com.donpinol.car.datos

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Clima real de Open-Meteo (gratis, sin llave). Si falla, devuelve null: nunca se inventa. */
object WeatherClient {
    fun fetch(lat: Double, lon: Double): Greeting.Weather? = try {
        val url = URL("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,weather_code&daily=precipitation_probability_max&forecast_days=1&timezone=auto")
        val c = url.openConnection() as HttpURLConnection
        c.connectTimeout = 4000
        c.readTimeout = 4000
        c.setRequestProperty("User-Agent", "DonPinolCar")
        try {
            if (c.responseCode != 200) null
            else parse(c.inputStream.bufferedReader().use { it.readText() }, System.currentTimeMillis())
        } finally { c.disconnect() }
    } catch (_: Exception) { null }

    fun parse(json: String, nowMillis: Long): Greeting.Weather? = try {
        val o = JSONObject(json)
        val cur = o.optJSONObject("current")
        if (cur == null || !cur.has("temperature_2m") || !cur.has("weather_code")) null
        else {
            val rain = o.optJSONObject("daily")?.optJSONArray("precipitation_probability_max")?.let {
                if (it.length() > 0 && !it.isNull(0)) it.getInt(0) else null
            }
            Greeting.Weather(Math.round(cur.getDouble("temperature_2m")).toInt(), cur.getInt("weather_code"), rain, nowMillis)
        }
    } catch (_: Exception) { null }
}
