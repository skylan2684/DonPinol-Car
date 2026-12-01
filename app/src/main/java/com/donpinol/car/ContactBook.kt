package com.donpinol.car

import java.text.Normalizer

class Contact(val name: String, val number: String)

/**
 * Los contactos de Roxy: una lista corta de nombre y número que Pinol guarda en la app.
 * Nada de esto sale del equipo: el servidor solo devuelve el nombre hablado y aquí se busca el número.
 */
object ContactBook {
    private val LEADING = Regex("^(a|mi|mis|la|el|los|las)\\s+")

    /** "Mamá", "mi mamá", "A Mamá!" -> "mama". */
    fun normalize(s: String): String {
        val noAccents = Normalizer.normalize(s.lowercase().trim(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        var t = noAccents.replace(Regex("[^a-z0-9ñ ]"), " ").replace(Regex("\\s+"), " ").trim()
        while (LEADING.containsMatchIn(t)) t = t.replace(LEADING, "")
        return t
    }

    /** Del texto que llega por voz deja solo letras y espacios (máximo 30). */
    fun sanitizeSpoken(raw: String): String =
        raw.filter { it.isLetter() || it == ' ' }.trim().take(30)

    /** Solo dígitos y un + al inicio; entre 5 y 15 dígitos. Null si no sirve. */
    fun cleanNumber(raw: String): String? {
        val t = raw.trim()
        val digits = t.filter { it.isDigit() }
        if (digits.length !in 5..15) return null
        return (if (t.startsWith("+")) "+" else "") + digits
    }

    fun parse(text: String?): List<Contact> =
        (text ?: "").lines().mapNotNull { line ->
            val i = line.lastIndexOf('|')
            if (i <= 0) null else {
                val n = line.substring(0, i).trim()
                val num = cleanNumber(line.substring(i + 1))
                if (n.isEmpty() || num == null) null else Contact(n, num)
            }
        }

    fun serialize(list: List<Contact>): String = list.joinToString("\n") { it.name.replace("|", " ").replace("\n", " ") + "|" + it.number }

    /** Coincidencia exacta del nombre; si no, una sola coincidencia parcial. Si hay duda, null (no se llama a nadie). */
    fun find(list: List<Contact>, spoken: String): Contact? {
        val q = normalize(spoken)
        if (q.isEmpty()) return null
        list.firstOrNull { normalize(it.name) == q }?.let { return it }
        val partial = list.filter { val n = normalize(it.name); n.contains(q) || q.contains(n) }
        return if (partial.size == 1) partial[0] else null
    }
}
