package com.donpinol.car

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeadingLogicTest {

    @Test fun normalizaAlRango0a360() {
        assertEquals(0f, HeadingLogic.normalize(360f), 0f)
        assertEquals(10f, HeadingLogic.normalize(370f), 0f)
        assertEquals(350f, HeadingLogic.normalize(-10f), 0f)
        assertEquals(0f, HeadingLogic.normalize(0f), 0f)
    }

    @Test fun giroCortoCruzandoNorte() {
        assertEquals(2f, HeadingLogic.delta(359f, 1f), 0.001f)
        assertEquals(-2f, HeadingLogic.delta(1f, 359f), 0.001f)
        assertEquals(180f, HeadingLogic.delta(0f, 180f), 0.001f)
    }

    @Test fun suavizadoCruzaElNorteSinDarLaVueltaLarga() {
        val r = HeadingLogic.smooth(359f, 1f, 0.5f)   // debe quedar en 0, no cerca de 180
        assertEquals(0f, r, 0.001f)
        val r2 = HeadingLogic.smooth(1f, 359f, 0.5f)
        assertEquals(0f, r2, 0.001f)
    }

    @Test fun suavizadoConvergeAlObjetivo() {
        var h = 350f
        repeat(30) { h = HeadingLogic.smooth(h, 20f, HeadingLogic.SMOOTH_ALPHA) }
        assertEquals(20f, h, 0.5f)
    }

    @Test fun parado_noHayRumbo() {
        assertFalse(HeadingLogic.isUsable(true, 90f, 0f, 5f, null))
        assertFalse(HeadingLogic.isUsable(true, 90f, 5f, 5f, null))   // justo en el limite no sirve
        assertTrue(HeadingLogic.isUsable(true, 90f, 5.1f, 5f, null))
    }

    @Test fun sinBearingNanOImpreciso_noSirve() {
        assertFalse(HeadingLogic.isUsable(false, 90f, 40f, 5f, null))
        assertFalse(HeadingLogic.isUsable(true, Float.NaN, 40f, 5f, null))
        assertFalse(HeadingLogic.isUsable(true, 90f, 40f, 30f, null))      // precision mala
        assertFalse(HeadingLogic.isUsable(true, 90f, 40f, 5f, 60f))        // error de rumbo grande
        assertTrue(HeadingLogic.isUsable(true, 90f, 40f, null, null))      // GPS que no informa precision
    }

    @Test fun primerRumboValidoSeTomaTalCual() {
        val t = HeadingTracker()
        assertNull(t.heading)
        assertEquals(HeadingTracker.State.NONE, t.state(0L))
        assertTrue(t.update(true, 123f, 30f, 5f, null, 1000L))
        assertEquals(123f, t.heading!!, 0.001f)
        assertEquals(HeadingTracker.State.LIVE, t.state(1000L))
    }

    @Test fun alDetenerseSeConservaElUltimoRumbo() {
        val t = HeadingTracker()
        t.update(true, 200f, 40f, 5f, null, 1000L)
        assertFalse(t.update(true, 17f, 0f, 5f, null, 9000L))   // parado: rumbo basura, se ignora
        assertEquals(200f, t.heading!!, 0.001f)
        assertEquals(HeadingTracker.State.HELD, t.state(9000L))
    }

    @Test fun lecturaImprecisaNoCambiaElRumbo() {
        val t = HeadingTracker()
        t.update(true, 90f, 40f, 5f, null, 1000L)
        assertFalse(t.update(true, 270f, 40f, 80f, null, 2000L))
        assertEquals(90f, t.heading!!, 0.001f)
    }

    @Test fun cruceDe359a0EnElTracker() {
        val t = HeadingTracker()
        t.update(true, 359f, 40f, 5f, null, 1000L)
        t.update(true, 3f, 40f, 5f, null, 2000L)
        val h = t.heading!!
        // 359 + 0.4*4 = 0.6 -> cerca de 0, nunca cerca de 180
        assertTrue("rumbo=$h", h < 5f || h > 355f)
    }

    @Test fun reiniciarOlvidaElRumbo() {
        val t = HeadingTracker()
        t.update(true, 90f, 40f, 5f, null, 1000L)
        t.reset()
        assertNull(t.heading)
        assertEquals(HeadingTracker.State.NONE, t.state(2000L))
    }

    @Test fun perdidaDeSenalDejaElRumboRetenidoNoInventado() {
        val t = HeadingTracker()
        t.update(true, 45f, 40f, 5f, null, 1000L)
        assertEquals(HeadingTracker.State.LIVE, t.state(5000L))
        assertEquals(HeadingTracker.State.HELD, t.state(5001L + 1000L))
        assertEquals(45f, t.heading!!, 0.001f)
    }
}
