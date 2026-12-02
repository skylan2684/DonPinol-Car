package com.donpinol.car.roxy

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Habla con el servidor de Roxy (backend/roxy). La llave de OpenAI NUNCA está en la app:
 * la app solo lleva la dirección pública del servidor; el token propio de esta radio sale del emparejamiento.
 */
/** Respuesta de error del servidor de Roxy (por ejemplo 429 limite_diario, 503 contador_no_disponible). */
class RoxyHttpException(val code: Int, val tag: String) : IOException("Servidor de Roxy: HTTP $code $tag")

class RoxyBackend(
    private val url: String,
    private val tokenProvider: () -> String?,
    private val onRejected: () -> Unit = {}
) {
    /** Hay token de esta radio guardado (emparejada). Sin él no se llama al servidor. */
    val isReady: Boolean get() = tokenProvider() != null

    class Turn(val user: String, val reply: String, val action: String, val audio: ByteArray?)

    class RealtimeKey(val secret: String, val model: String, val maxSeconds: Int)

    /** Pide al servidor una llave temporal de OpenAI (2 min) para hablar directo en tiempo real. */
    fun realtimeKey(context: JSONObject): RealtimeKey {
        val r = post(JSONObject().put("mode", "realtime_token").put("context", context), 20000)
        val s = r.optString("secret")
        if (s.isEmpty()) throw RoxyHttpException(502, "sin_llave")
        return RealtimeKey(s, r.optString("model", "gpt-realtime-2.1-mini"), r.optInt("max_seconds", 120))
    }

    /** Solo voz: convierte un texto en audio (para el saludo). */
    fun speak(text: String): ByteArray? {
        val r = post(JSONObject().put("mode", "speak").put("text", text), 25000)
        return decode(r.optString("audio_b64"))
    }

    /** Un turno completo: tu voz -> texto -> respuesta -> voz de Roxy. */
    fun turn(wav: ByteArray, history: List<Pair<String, String>>, context: JSONObject): Turn {
        val h = JSONArray()
        for ((role, text) in history) h.put(JSONObject().put("role", role).put("text", text))
        val body = JSONObject()
            .put("mode", "turn")
            .put("mime", "audio/wav")
            .put("audio_b64", Base64.encodeToString(wav, Base64.NO_WRAP))
            .put("history", h)
            .put("context", context)
        val r = post(body, 45000)
        return Turn(r.optString("user"), r.optString("reply"), r.optString("action", "none"), decode(r.optString("audio_b64")))
    }

    private fun decode(b64: String): ByteArray? =
        if (b64.isEmpty()) null else try { Base64.decode(b64, Base64.DEFAULT) } catch (_: Exception) { null }

    private fun post(body: JSONObject, readTimeoutMs: Int): JSONObject {
        val token = tokenProvider() ?: throw RoxyHttpException(401, "sin_emparejar")
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 6000
            c.readTimeout = readTimeoutMs
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("x-roxy-key", token)
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val tag = try { JSONObject(text).optString("error") } catch (_: Exception) { "" }
                if (code == 401) onRejected()
                throw RoxyHttpException(code, tag)
            }
            return JSONObject(text)
        } finally { c.disconnect() }
    }
}
