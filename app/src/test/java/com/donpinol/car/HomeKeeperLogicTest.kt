package com.donpinol.car

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeKeeperLogicTest {
    private val launchers = setOf("com.fabricante.launcher")
    private val own = "com.donpinol.car"

    private fun go(enabled: Boolean = true, bg: Boolean = true, fg: String? = null, def: Boolean = false) =
        HomeKeeperLogic.shouldBringToFront(enabled, def, bg, fg, launchers, own)

    @Test fun launcherDelFabricanteVisibleNosPonemosAlFrente() = assertTrue(go(fg = "com.fabricante.launcher"))
    @Test fun sinSaberQuienEstaAlFrenteNosPonemosAlFrente() = assertTrue(go(fg = null))
    @Test fun siYaEstamosAlFrenteNoHaceNada() = assertFalse(go(fg = own))
    @Test fun noQuitaElMapaNiLaMusica() = assertFalse(go(fg = "com.google.android.apps.maps"))
    @Test fun desactivadoNoHaceNada() = assertFalse(go(enabled = false))
    @Test fun sinPermisoNoHaceNada() = assertFalse(go(bg = false))
    @Test fun hayVariosIntentos() = assertEquals(4, HomeKeeperLogic.RETRY_DELAYS_MS.size)
    @Test fun siYaEsLaPredeterminadaNoSeTraeAlFrente() = assertFalse(go(fg = "com.fabricante.launcher", def = true))
    @Test fun siYaEsLaPredeterminadaNiSinSaberQuienEsta() = assertFalse(go(fg = null, def = true))
    @Test fun primerIntentoRapido() = assertTrue(HomeKeeperLogic.RETRY_DELAYS_MS[0] <= 300L)
}
