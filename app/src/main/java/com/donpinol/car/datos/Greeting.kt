package com.donpinol.car.datos

/** Texto del saludo de arranque. Solo usa datos reales; si no hay clima, no lo inventa. */
object Greeting {
    data class Weather(val tempC: Int, val code: Int, val rainChancePct: Int?, val fetchedAtMillis: Long)

    private val HOURS = arrayOf("doce", "una", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez", "once")

    fun period(hour: Int): String = when (hour) {
        in 5..11 -> "de la mañana"
        in 12..18 -> "de la tarde"
        in 19..23 -> "de la noche"
        else -> "de la madrugada"
    }

    private val UNITS = arrayOf("", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve",
        "diez", "once", "doce", "trece", "catorce", "quince", "dieciséis", "diecisiete", "dieciocho", "diecinueve",
        "veinte", "veintiuno", "veintidós", "veintitrés", "veinticuatro", "veinticinco", "veintiséis", "veintisiete",
        "veintiocho", "veintinueve")
    private val TENS = arrayOf("", "", "", "treinta", "cuarenta", "cincuenta")

    /** Minutos (1 a 59) en palabras, para que se lean y se escuchen bien: 9 -> "nueve", 42 -> "cuarenta y dos". */
    fun minuteWords(m: Int): String {
        val v = m.coerceIn(0, 59)
        if (v < 30) return UNITS[v]
        val t = TENS[v / 10]
        val u = v % 10
        return if (u == 0) t else "$t y ${UNITS[u]}"
    }

    fun timePhrase(hour: Int, minute: Int): String {
        val h12 = hour % 12
        val verb = if (h12 == 1) "Es la" else "Son las"
        val mins = when (minute) {
            0 -> ""
            15 -> " y cuarto"
            30 -> " y media"
            else -> " y " + minuteWords(minute)
        }
        return "$verb ${HOURS[h12]}$mins ${period(hour)}"
    }

    /** Código WMO de Open-Meteo a frase; null si no lo conocemos (no inventamos). */
    fun condition(code: Int): String? = when (code) {
        0 -> "el cielo está despejado"
        1, 2 -> "está parcialmente nublado"
        3 -> "está nublado"
        45, 48 -> "hay niebla"
        in 51..57 -> "hay llovizna"
        in 61..67 -> "está lloviendo"
        in 80..82 -> "hay chubascos"
        in 95..99 -> "hay tormenta"
        else -> null
    }

    fun build(name: String, hour: Int, minute: Int, w: Weather?): String {
        val sb = StringBuilder("Hola, $name. ¿Hacia dónde vamos hoy? ")
        sb.append(timePhrase(hour, minute))
        if (w == null) return sb.append(".").toString()

        sb.append(", tenemos ${w.tempC} grados")
        condition(w.code)?.let { sb.append(" y ").append(it) }
        sb.append(".")

        val raining = w.code in 51..67 || w.code in 80..99
        val chance = w.rainChancePct ?: 0
        if (!raining && chance >= 60) sb.append(" Hay $chance% de probabilidad de lluvia hoy.")
        if (w.tempC >= 33) sb.append(" Hace bastante calor.")
        else if (!raining && w.code <= 1 && w.tempC in 20..31 && hour in 5..18 && chance < 60) {
            sb.append(" Un clima perfecto para salir.")
        }
        return sb.toString()
    }
}
