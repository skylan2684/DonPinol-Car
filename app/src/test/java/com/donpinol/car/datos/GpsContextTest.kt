package com.donpinol.car.datos

import com.donpinol.car.HeadingTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class GpsContextTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private fun fix(acc: Float? = 8f, speed: Float? = 40f, at: Long = 100_000L) =
        GpsFix(12.0, -86.0, acc, speed, at, 15L * 3600_000 + 5 * 60_000 + 9_000)
    private fun f(fix: GpsFix?, perm: Boolean = true, on: Boolean = true, h: Float? = 90f,
                  hs: HeadingTracker.State = HeadingTracker.State.LIVE, place: PlaceInfo? = null, now: Long = 103_000L) =
        GpsContext.fields(fix, perm, on, h, hs, place, now, utc)

    @Test fun sinPermisoEstaAusenteYNoHayDatos() {
        val m = f(fix(), perm = false)
        assertEquals("ausente", m["ubicacion_estado"])
        assertFalse(m.containsKey("calle")); assertFalse(m.containsKey("rumbo"))
    }
    @Test fun gpsApagadoEstaAusente() { assertEquals("ausente", f(fix(), on = false)["ubicacion_estado"]) }
    @Test fun sinLecturaEstaAusente() { assertEquals("ausente", f(null)["ubicacion_estado"]) }

    @Test fun lecturaVieja_esObsoletaYNoDaCalleNiRumbo() {
        val m = f(fix(at = 100_000L), place = PlaceInfo("Calle 1", null, "Leon"), now = 100_000L + 15_001L)
        assertEquals("obsoleta", m["ubicacion_estado"])
        assertEquals("15:05:09", m["hora_fijacion"])
        assertEquals(15L, m["hace_seg"])
        assertFalse(m.containsKey("calle")); assertFalse(m.containsKey("rumbo"))
    }
    @Test fun justoEnElLimiteSigueFresca() { assertEquals("ok", f(fix(at = 100_000L), now = 115_000L)["ubicacion_estado"]) }

    @Test fun precisionMala_esImprecisaYNoAfirmaCalle() {
        val m = f(fix(acc = 80f), place = PlaceInfo("Calle 1", null, null))
        assertEquals("imprecisa", m["ubicacion_estado"])
        assertEquals(80, m["precision_m"])
        assertFalse(m.containsKey("calle"))
    }
    @Test fun precisionDesconocidaEsImprecisa() { assertEquals("imprecisa", f(fix(acc = null))["ubicacion_estado"]) }

    @Test fun okConTodo() {
        val m = f(fix(), place = PlaceInfo("Avenida Central", "Barrio Sutiava", "Leon"))
        assertEquals("ok", m["ubicacion_estado"])
        assertEquals(8, m["precision_m"]); assertEquals(40, m["velocidad_kmh"])
        assertEquals(90, m["rumbo_grados"]); assertEquals("E", m["rumbo"])
        assertEquals("Avenida Central", m["calle"]); assertEquals("Barrio Sutiava", m["barrio"]); assertEquals("Leon", m["ciudad"])
    }
    @Test fun noSeEnvianCoordenadas() {
        val m = f(fix(), place = PlaceInfo("X", null, null))
        assertFalse(m.keys.any { it.contains("lat") || it.contains("lon") || it.contains("coord") })
    }
    @Test fun sinDireccionDiceNoVerificable() {
        assertEquals("no verificable", f(fix(), place = null)["direccion"])
        assertEquals("no verificable", f(fix(), place = PlaceInfo(null, null, null))["direccion"])
    }
    @Test fun rumboRetenidoNoDaGrados() {
        val m = f(fix(speed = 0f), hs = HeadingTracker.State.HELD)
        assertFalse(m.containsKey("rumbo_grados")); assertTrue(m["rumbo"].toString().startsWith("sin rumbo"))
        assertEquals(0, m["velocidad_kmh"])
    }
    @Test fun sinRumboNuncaDiceNoDisponible() {
        assertEquals("no disponible", f(fix(), h = null, hs = HeadingTracker.State.NONE)["rumbo"])
    }
    @Test fun siempreIncluyeLaNotaDeNoInventar() { assertTrue(f(null)["nota"].toString().contains("nunca supongas Leon")) }
}
