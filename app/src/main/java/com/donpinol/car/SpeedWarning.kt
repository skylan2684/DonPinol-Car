package com.donpinol.car

/**
 * Dos avisos por tramo de velocidad, solo con lecturas válidas (dos seguidas):
 *  - Más de 80 km/h: Roxy dice la velocidad y pide mantenerla estable. Se rearma por debajo de 75.
 *  - Más de 100 km/h: chiste de "modo turbo" que invita a entrar en razón. Se rearma por debajo de 95.
 * Si ya sonó el de 100, no suena además el de 80 en ese tramo. Si Roxy está ocupada (speak devuelve false)
 * el aviso no se gasta y se intenta en la siguiente lectura.
 */
class SpeedWarning {
    private var midFixes = 0
    private var highFixes = 0
    private var midWarned = false
    private var highWarned = false
    private var midPhrase = 0
    private var turboPhrase = 0

    fun observe(kmh: Float, valid: Boolean, speak: (String) -> Boolean) {
        if (!valid || !kmh.isFinite()) { midFixes = 0; highFixes = 0; return }
        if (kmh <= 75f) { midFixes = 0; midWarned = false }
        if (kmh <= 95f) { highFixes = 0; highWarned = false }

        if (kmh > 100f) {
            highFixes = (highFixes + 1).coerceAtMost(2)
            if (!highWarned && highFixes >= 2 && speak(TURBO[turboPhrase])) {
                highWarned = true
                midWarned = true
                turboPhrase = (turboPhrase + 1) % TURBO.size
            }
        } else {
            highFixes = 0
        }

        if (kmh > 80f) {
            midFixes = (midFixes + 1).coerceAtMost(2)
            if (!midWarned && kmh <= 100f && midFixes >= 2 && speak(midText(midPhrase, Math.round(kmh)))) {
                midWarned = true
                midPhrase = (midPhrase + 1) % MID.size
            }
        } else if (kmh > 75f) {
            midFixes = 0
        }
    }

    companion object {
        // Roxy: copiloto amiga, cálida y con chispa. Cada frase dice la velocidad real y pide mantenerla estable.
        private val MID = listOf<(Int) -> String>(
            { n -> "Pinol, vamos muy rápido: $n por hora. Bajemos el ánimo y mantengamos la velocidad estable, que el viaje es para disfrutarlo." },
            { n -> "Ey, mi piloto, $n kilómetros por hora. Dejémosla estable, sin subir ni bajar. Yo te acompaño y voy mirando contigo." },
            { n -> "Vamos a $n por hora, buen ritmo. Ahora mantenela estable y las manos firmes, que yo también quiero llegar." },
            { n -> "Pinol, $n por hora. Rápido sí vamos; ahora mantengamos ese ritmo parejito, sin acelerones." },
            { n -> "Mirá, vamos a $n. El truco es mantenerla estable: ni acelerón ni frenazo, y llegamos fresquitos." },
            { n -> "Ojo, copiloto: $n kilómetros por hora. Vamos muy rápido. Dejémosla estable y respiremos tranquilos." }
        )
        // Más de 100: broma de "modo turbo" que termina invitando a entrar en razón.
        private val TURBO = listOf(
            "¡Alerta, alerta! Activando modo turbo... Ay, no, Pinol, qué turbo ni qué nada. Bajale, que a mí me gusta llegar completica y contigo entero.",
            "Modo turbo en tres, dos, uno... ¡cancelado por tu copiloto! Bajale un poquito, mi piloto, que este carro no tiene alas y yo tampoco.",
            "¿Activando modo turbo, Pinol? Eso solo existe en las películas. Acá hay un carro, una pantalla y una Roxy que quiere verte llegar bien. Bajale.",
            "¡Uy, uy, uy! Se encendió el turbo... y lo apagué yo, no te asustés. Suave, piloto, que nadie nos persigue y lo importante es llegar.",
            "Detecté modo turbo. Recomendación de tu copiloto favorita: bajale dos rayitas y llegamos a tiempo, de una pieza y de buen humor.",
            "Activando modo turbo... ¡mentiras! Soy yo, Roxy, haciéndote entrar en razón. Bajale, que los reflejos son tuyos y yo no puedo frenar por vos."
        )
        private fun midText(i: Int, kmh: Int) = MID[i % MID.size](kmh)
    }
}
