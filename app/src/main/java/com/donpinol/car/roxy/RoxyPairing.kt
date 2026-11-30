package com.donpinol.car.roxy

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.annotation.RequiresApi
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Reglas puras del código de emparejamiento (se prueban sin Android). */
object PairingRules {
    /** "abcd-2345 " -> "ABCD2345". */
    fun normalize(raw: String): String = raw.uppercase().filter { it.isLetterOrDigit() }

    fun isValidCode(code: String): Boolean = code.length in 6..16

    /** De .../api/roxy saca .../api/pair. Null si la dirección no tiene la forma esperada. */
    fun pairUrl(roxyUrl: String): String? {
        val u = roxyUrl.trim().trimEnd('/')
        return if (u.endsWith("/roxy")) u.removeSuffix("/roxy") + "/pair" else null
    }

    /** Un token razonable: sin espacios y de largo suficiente. */
    fun isPlausibleToken(t: String?): Boolean = t != null && t.length >= 20 && t.none { it.isWhitespace() }

    fun messageFor(e: Exception?): String = when {
        e is PairingException && e.http == 400 || e is PairingException && e.http == 404 ->
            "Ese código no es correcto. Revísalo y vuelve a escribirlo."
        e is PairingException && e.http == 410 ->
            "Ese código ya se usó o venció. Pide uno nuevo."
        e is PairingException && e.http == 429 ->
            "Demasiados intentos. Espera unos minutos y pide un código nuevo."
        e is PairingException && e.http in 500..599 ->
            "El servidor de Roxy todavía no está listo para emparejar."
        e is PairingException && e.http == -1 ->
            "El servidor no devolvió una credencial válida. Avísale a Sol."
        e is PairingException ->
            "No se pudo emparejar (error ${e.http})."
        else -> "Sin conexión con el servidor. Revisa el internet de la radio."
    }
}

class PairingException(val http: Int) : IOException("Emparejamiento: HTTP $http")

/** Pide al servidor un token propio de esta radio a cambio del código de un solo uso. */
object PairingClient {
    fun pair(pairUrl: String, code: String, device: String): String {
        val c = URL(pairUrl).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 8000
            c.readTimeout = 15000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            val body = JSONObject().put("code", code).put("device", device).toString()
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val http = c.responseCode
            if (http !in 200..299) throw PairingException(http)
            val text = c.inputStream.bufferedReader().use { it.readText() }
            val token = try { JSONObject(text).optString("token") } catch (_: Exception) { "" }
            if (!PairingRules.isPlausibleToken(token)) throw PairingException(-1)
            return token
        } finally { c.disconnect() }
    }
}

/**
 * Guarda el token de esta radio cifrado con una llave del Android Keystore (no sale del equipo).
 * Nunca se escribe en texto claro: si el Keystore falla, no se guarda y hay que emparejar de nuevo.
 */
class TokenStore(ctx: Context) {
    private val prefs = ctx.applicationContext.getSharedPreferences("roxy_pair", Context.MODE_PRIVATE)

    fun isPaired(): Boolean = prefs.contains(KEY_TOKEN)

    fun save(token: String): Boolean {
        if (Build.VERSION.SDK_INT < 23) return false
        return try {
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            val ct = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
            val packed = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP)
            prefs.edit().putString(KEY_TOKEN, packed).commit()
        } catch (_: Exception) { false }
    }

    fun get(): String? {
        val packed = prefs.getString(KEY_TOKEN, null) ?: return null
        if (Build.VERSION.SDK_INT < 23) return null
        return try {
            val (iv, ct) = packed.split(":").let { it[0] to it[1] }
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
            String(cipher.doFinal(Base64.decode(ct, Base64.NO_WRAP)), Charsets.UTF_8)
        } catch (_: Exception) { clear(); null }
    }

    fun clear() { prefs.edit().remove(KEY_TOKEN).apply() }

    @RequiresApi(23)
    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private companion object {
        const val ALIAS = "roxy_pair_key"
        const val KEY_TOKEN = "tk"
        const val TRANSFORM = "AES/GCM/NoPadding"
    }
}
