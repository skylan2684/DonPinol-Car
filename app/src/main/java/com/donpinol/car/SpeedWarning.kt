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
        private val MID = listOf<(Int) -> String>(
            { n -> "Vamos muy rápido, Pinol: $n kilómetros por hora. Mantengamos la velocidad estable." },
            { n -> "Ojo, vamos a $n kilómetros por hora. Dejémosla estable y tranquila." },
            { n -> "Vamos a $n por hora. Mantenela estable, que así llegamos mejor." }
        )
        private val TURBO = listOf(
            "Activando modo turbo... ¡es broma, Pinol! Bajale, que llegar bien es mejor que llegar primero.",
            "Modo turbo en tres, dos... cancelado. Este carro y yo queremos llegar enteros.",
            "¡Alerta! Turbo encendido. Ya, ya, es chiste: el turbo solo sirve en las películas. Bajale y llegamos tranquilos.",
            "Modo turbo activado... y desactivado por tu bien. Suave, piloto, que nadie nos espera con cronómetro."
        )
        private fun midText(i: Int, kmh: Int) = MID[i % MID.size](kmh)
    }
}
