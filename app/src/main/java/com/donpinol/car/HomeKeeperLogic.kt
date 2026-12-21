package com.donpinol.car

/**
 * Decide si DonPinol Car debe ponerse al frente cuando se enciende la pantalla o arranca la radio.
 * Es logica pura (sin Android) para poder probarla.
 */
object HomeKeeperLogic {

    /** Pausas (ms) tras el evento: el launcher del fabricante suele abrirse unos segundos despues. */
    val RETRY_DELAYS_MS = longArrayOf(300L, 1200L, 2500L, 5000L)

    /**
     * @param enabled el usuario no lo desactivo
     * @param isDefaultHome DonPinol Car ya es la pantalla de inicio predeterminada: Android la abre solo,
     *   asi que no hay que "traerla al frente" (eso era lo que hacia ver los dos launchers a la vez)
     * @param canStartFromBackground permiso de "mostrar sobre otras apps" (o Android < 10)
     * @param foregroundPkg app que se ve ahora; null si no se puede saber
     * @param launcherPkgs paquetes que son launchers (pantallas de inicio) en la radio
     * @param ownPkg paquete de DonPinol Car
     */
    fun shouldBringToFront(
        enabled: Boolean,
        isDefaultHome: Boolean,
        canStartFromBackground: Boolean,
        foregroundPkg: String?,
        launcherPkgs: Set<String>,
        ownPkg: String
    ): Boolean {
        if (!enabled || isDefaultHome || !canStartFromBackground) return false
        if (foregroundPkg == ownPkg) return false
        // Si sabemos que hay otra app (mapa, musica, llamada), no se la quitamos.
        if (foregroundPkg != null && foregroundPkg !in launcherPkgs) return false
        return true
    }
}
