package com.donpinol.car

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavGuideTest {
    private fun st(type: String, mod: String?, name: String, m: Double, lat: Double = 0.0, lon: Double = 0.0, exit: Int? = null) =
        NavStep(type, mod, name, m, lat, lon, exit)

    @Test fun frasesDeGiro() {
        assertEquals("Gira a la derecha en Calle Real", NavGuide.instruction(st("turn", "right", "Calle Real", 0.0)))
        assertEquals("Gira a la izquierda", NavGuide.instruction(st("turn", "left", "", 0.0)))
        assertEquals("Gira ligeramente a la derecha", NavGuide.instruction(st("turn", "slight right", "", 0.0)))
        assertEquals("Sigue recto en Avenida", NavGuide.instruction(st("new name", "straight", "Avenida", 0.0)))
        assertEquals("Da la vuelta", NavGuide.instruction(st("turn", "uturn", "", 0.0)))
        assertEquals("En la rotonda toma la salida 2", NavGuide.instruction(st("roundabout", null, "", 0.0, exit = 2)))
        assertEquals("Llegas a tu destino a la derecha", NavGuide.instruction(st("arrive", "right", "", 0.0)))
        assertEquals("Continúa", NavGuide.instruction(st("something", null, "", 0.0)))
    }

    @Test fun distanciaEnTexto() {
        assertEquals("300 m", NavGuide.distanceText(298.0))
        assertEquals("10 m", NavGuide.distanceText(2.0))
        assertEquals("1,2 km", NavGuide.distanceText(1234.0))
    }

    // Ruta recta hacia el norte de ~1100 m (0.01 grados de latitud), con giro a los 600 m.
    private val pts = listOf(12.00 to -86.0, 12.005 to -86.0, 12.01 to -86.0)
    private val route = RouteResult(pts, 1105.0, 220.0, listOf(
        st("depart", null, "Calle A", 600.0, 12.0, -86.0),
        st("turn", "right", "Calle B", 505.0, 12.0054, -86.0),
        st("arrive", null, "", 0.0, 12.01, -86.0)))

    @Test fun alInicioFaltaTodoYLaSiguienteEsElGiro() {
        val p = NavGuide.progress(12.0, -86.0, route)!!
        assertEquals(0, p.stepIndex)
        assertEquals(600.0, p.metersToManeuver, 15.0)
        assertEquals("Gira a la derecha en Calle B", p.nextText)
        assertEquals(1105.0, p.remainingM, 15.0)
        assertEquals(220.0, p.remainingS, 5.0)
    }
    @Test fun alAvanzarBajaLoQueFalta() {
        val p = NavGuide.progress(12.0045, -86.0, route)!!   // ~500 m
        assertEquals(0, p.stepIndex)
        assertEquals(100.0, p.metersToManeuver, 20.0)
        assertTrue(p.remainingM in 590.0..620.0)
        assertEquals(p.remainingM / 1105.0 * 220.0, p.remainingS, 0.5)
    }
    @Test fun despuesDelGiroLaSiguienteEsLaLlegada() {
        val p = NavGuide.progress(12.0075, -86.0, route)!!
        assertEquals(1, p.stepIndex)
        assertEquals("Llegas a tu destino", p.nextText)
    }
    @Test fun rutaSinManiobrasNoDaProgresoDeGiro() {
        assertNull(NavGuide.progress(12.0, -86.0, RouteResult(pts, 1105.0, 220.0)))
    }
    @Test fun noRetrocedeEnRutasQueRegresanPorLaMismaCalle() {
        // Va y vuelve por la misma calle: el punto de regreso esta sobre el tramo de ida.
        val loop = listOf(12.0 to -86.0, 12.01 to -86.0, 12.0 to -86.0)
        val r = RouteResult(loop, 2210.0, 400.0, listOf(st("depart", null, "", 1105.0), st("turn", "uturn", "", 1105.0), st("arrive", null, "", 0.0)))
        val inicial = NavGuide.alongMeters(12.002, -86.0, r)                 // ida
        val vuelta = NavGuide.alongMeters(12.002, -86.0, r, minAlongM = 1500.0) // ya va de regreso
        assertTrue("ida=$inicial", inicial < 400.0)
        assertTrue("vuelta=$vuelta", vuelta > 1900.0)
    }

    @Test fun vozAvisaUnaVezLejosYUnaVezCerca() {
        val v = NavVoice()
        assertNull(v.next(0, 800.0, "Gira a la derecha", false))
        val lejos = v.next(0, 290.0, "Gira a la derecha", false)
        assertEquals("En 300 metros, gira a la derecha", lejos)
        assertNull(v.next(0, 250.0, "Gira a la derecha", false))          // no repite
        assertEquals("Gira a la derecha", v.next(0, 55.0, "Gira a la derecha", false))
        assertNull(v.next(0, 30.0, "Gira a la derecha", false))           // no repite
    }
    @Test fun vozEnTramoCortoSoloDiceElAvisoCercano() {
        val v = NavVoice()
        assertEquals("Gira a la izquierda", v.next(3, 50.0, "Gira a la izquierda", false))
        assertNull(v.next(3, 40.0, "Gira a la izquierda", false))
    }
    @Test fun vozReiniciaEnCadaTramoYNoAnunciaLaLlegada() {
        val v = NavVoice()
        v.next(0, 50.0, "A", false)
        assertEquals("B", v.next(1, 50.0, "B", false))
        assertNull(v.next(2, 20.0, "Llegas a tu destino", true))
    }
    @Test fun reiniciarPermiteAnunciarDeNuevo() {
        val v = NavVoice()
        v.next(0, 50.0, "A", false); v.reset()
        assertEquals("A", v.next(0, 50.0, "A", false))
    }
}
