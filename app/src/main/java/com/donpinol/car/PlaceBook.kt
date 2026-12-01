package com.donpinol.car

class SavedPlace(val name: String, val lat: Double, val lon: Double)

/**
 * Lugares importantes que Pinol guarda con la voz ("guárdame esta ubicación como la casa de Dania").
 * Se guardan solo en la radio. "casa" y "trabajo" son los lugares fijos de los botones.
 */
object PlaceBook {
    enum class Fixed { HOME, WORK }

    /** "mi casa" / "la casa" / "casa" -> HOME; "trabajo" / "mi trabajo" -> WORK; otro nombre -> null. */
    fun fixedPlace(spoken: String): Fixed? = when (ContactBook.normalize(spoken)) {
        "casa" -> Fixed.HOME
        "trabajo" -> Fixed.WORK
        else -> null
    }

    fun parse(text: String?): List<SavedPlace> =
        (text ?: "").lines().mapNotNull { line ->
            val i = line.lastIndexOf('|')
            if (i <= 0) null else {
                val c = RouteLogic.parseCoords(line.substring(i + 1))
                val n = line.substring(0, i).trim()
                if (n.isEmpty() || c == null) null else SavedPlace(n, c.first, c.second)
            }
        }

    fun serialize(list: List<SavedPlace>): String =
        list.joinToString("\n") { it.name.replace("|", " ").replace("\n", " ") + "|" + RouteLogic.coordsText(it.lat, it.lon) }

    /** Agrega o reemplaza por nombre (sin importar acentos ni mayúsculas). */
    fun upsert(list: List<SavedPlace>, p: SavedPlace): List<SavedPlace> =
        list.filter { ContactBook.normalize(it.name) != ContactBook.normalize(p.name) } + p

    /** Coincidencia exacta del nombre; si no, una sola coincidencia parcial. Si hay duda, null (no se va a ningún lado). */
    fun find(list: List<SavedPlace>, spoken: String): SavedPlace? {
        val q = ContactBook.normalize(spoken)
        if (q.isEmpty()) return null
        list.firstOrNull { ContactBook.normalize(it.name) == q }?.let { return it }
        val partial = list.filter { val n = ContactBook.normalize(it.name); n.contains(q) || q.contains(n) }
        return if (partial.size == 1) partial[0] else null
    }
}
