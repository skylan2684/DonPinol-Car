package com.donpinol.car.roxy

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Habla con el servidor de Roxy (backend/roxy). La llave de OpenAI NUNCA está en la app:
 * la app solo lleva la dirección del servidor y una clave de acceso limitada.
 */
/** Respuesta de error del servidor de Roxy (por ejemplo 429 limite_diario, 503 contador_no_disponible). */
class RoxyHttpException(val code: Int, val tag: String) : IOException("Servidor de Roxy: HTTP $code $tag")

class RoxyBackend(private val url: String, private val appKey: String) {
    class Turn(val user: String, val reply: String, val action: String, val audio: ByteArray?)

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
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 6000
            c.readTimeout = readTimeoutMs
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("x-roxy-key", appKey)
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val tag = try { JSONObject(text).optString("error") } catch (_: Exception) { "" }
                throw RoxyHttpException(code, tag)
            }
            return JSONObject(text)
        } finally { c.disconnect() }
    }
}
