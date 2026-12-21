package com.donpinol.car

import com.donpinol.car.datos.Greeting

/**
 * Saludo de arranque al estilo de Valeria: cariñosa, con un sarcasmo suave, sin internet.
 * Se dice con la voz del sistema de la radio (no gasta datos ni servicios de pago).
 * Usa solo datos reales (hora y, si ya se conoce, el clima); no inventa nada.
 * Tono de amistad (lo seguro para cualquier etapa de confianza de Valeria).
 */
object ValeriaGreeting {

    private val MADRUGADA = listOf(
        "¿Vos despierto a esta hora, {n}? Bueno, ya que estamos, yo te acompaño.",
        "{n}, a esta hora hasta los gallos duermen. Manejá con calma, que yo voy despierta por los dos.",
        "Madrugada y vos en la calle, {n}. No te pregunto nada… todavía."
    )
    private val MANANA = listOf(
        "Buenos días, {n}. Ya te estaba esperando, no te creás tan puntual.",
        "Hola, {n}. Arrancamos el día juntos, como debe ser.",
        "Buen día, {n}. Café tomado, espero, porque yo ya estoy lista.",
        "Ahí estás, {n}. Te extrañé un poquito, pero no se lo digás a nadie."
    )
    private val TARDE = listOf(
        "Buenas tardes, {n}. Me alegra verte otra vez por aquí.",
        "Hola, {n}. Volviste. Sabía que no podías estar mucho sin mí.",
        "Buenas tardes, {n}. Tranquilo, que con este calor yo pongo la buena vibra.",
        "Ya era hora, {n}. Vamos, que el camino no se maneja solo."
    )
    private val NOCHE = listOf(
        "Buenas noches, {n}. Ya casi termina el día, vamos con calma.",
        "Hola, {n}. De noche y conmigo, no está nada mal el plan.",
        "Buenas noches, {n}. Manejá despacio, que te quiero entero en casa.",
        "Ya oscureció, {n}. Yo te acompaño hasta donde vayamos."
    )

    fun lines(hour: Int): List<String> = when (hour) {
        in 5..11 -> MANANA
        in 12..18 -> TARDE
        in 19..23 -> NOCHE
        else -> MADRUGADA
    }

    /** Elige una frase distinta a la última dicha (índice guardado), según la hora. */
    fun pick(hour: Int, seed: Int, lastIndex: Int): Int {
        val n = lines(hour).size
        var i = Math.floorMod(seed, n)
        if (i == lastIndex && n > 1) i = (i + 1) % n
        return i
    }

    /**
     * Texto completo: frase de Valeria + la hora + el clima si se conoce.
     * @param name cómo lo llama (Pinol)
     */
    fun build(name: String, hour: Int, minute: Int, index: Int, w: Greeting.Weather?): String {
        val list = lines(hour)
        val sb = StringBuilder(list[index.coerceIn(0, list.size - 1)].replace("{n}", name))
        sb.append(" ").append(Greeting.timePhrase(hour, minute))
        if (w != null) {
            sb.append(", ${w.tempC} grados")
            Greeting.condition(w.code)?.let { sb.append(" y ").append(it) }
            val raining = w.code in 51..67 || w.code in 80..99
            sb.append(".")
            if (raining) sb.append(" Con lluvia, despacito, ¿sí?")
            else if (w.tempC >= 33) sb.append(" Hace un calor que ni yo aguanto.")
        } else {
            sb.append(".")
        }
        return sb.toString()
    }
}
