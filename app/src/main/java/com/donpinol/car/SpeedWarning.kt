package com.donpinol.car

/** One warning per overspeed episode. Two consecutive valid fixes; rearm below 95 km/h. */
class SpeedWarning {
    private var highFixes = 0
    private var warned = false
    private var nextPhrase = 0
    fun observe(kmh: Float, valid: Boolean, speak: (String) -> Boolean) {
        if (!valid || !kmh.isFinite()) { highFixes = 0; return }
        if (kmh <= 95f) { highFixes = 0; warned = false; return }
        if (kmh <= 100f) { highFixes = 0; return }
        highFixes = (highFixes + 1).coerceAtMost(2)
        if (!warned && highFixes >= 2 && speak(phrases[nextPhrase])) {
            warned = true
            nextPhrase = (nextPhrase + 1) % phrases.size
        }
    }
    companion object {
        private val phrases = listOf(
            "¡Ey, Pinol! Bajale al gas, que esto no es Rápidos y Furiosos.",
            "Suave, piloto. Este carro todavía no tiene alas.",
            "¡Muchacho! Que lleguemos temprano, no que lleguemos volando.",
            "Bajale dos rayitas al acelerador, que todavía nos quedan muchos viajes juntos."
        )
    }
}
