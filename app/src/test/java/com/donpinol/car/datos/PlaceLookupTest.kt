package com.donpinol.car.datos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceLookupTest {
    private val json = """{"place_id":1,"address":{"road":"Calle Rubén Darío","suburb":"Barrio San Felipe","city":"León","state":"León","country":"Nicaragua"}}"""

    @Test fun leeCalleBarrioYCiudad() {
        val p = PlaceParser.parse(json)!!
        assertEquals("Calle Rubén Darío", p.road); assertEquals("Barrio San Felipe", p.area); assertEquals("León", p.city)
    }
    @Test fun usaTownOVillageSiNoHayCity() {
        val p = PlaceParser.parse("""{"address":{"road":"Camino","village":"Telica"}}""")!!
        assertEquals("Telica", p.city); assertNull(p.area)
    }
    @Test fun errorOJsonRotoDevuelveNull() {
        assertNull(PlaceParser.parse("""{"error":"Unable to geocode"}"""))
        assertNull(PlaceParser.parse("no es json"))
        assertNull(PlaceParser.parse("{}"))
    }
    @Test fun distanciaConocida() {
        val d = Geo.distanceM(12.0, -86.0, 12.0, -86.001)   // ~109 m
        assertTrue("d=$d", d in 100.0..120.0)
    }

    private class Fake(var body: String?) { var calls = 0; fun get(a: Double, b: Double): String? { calls++; return body } }

    @Test fun cacheEvitaSegundaConsultaCercaYReciente() {
        var t = 0L; val f = Fake(json)
        val g = ReverseGeocoder(f::get, { t })
        assertNotNull(g.lookup(12.0, -86.0)); t = 5000
        assertNotNull(g.lookup(12.0001, -86.0))   // ~11 m
        assertEquals(1, f.calls)
    }
    @Test fun lejosOViejoVuelveAConsultar() {
        var t = 0L; val f = Fake(json)
        val g = ReverseGeocoder(f::get, { t })
        g.lookup(12.0, -86.0); t = 5000
        g.lookup(12.01, -86.0)                    // ~1,1 km
        assertEquals(2, f.calls)
        t = 5000 + 11 * 60_000L
        g.lookup(12.01, -86.0)                    // cache vencida
        assertEquals(3, f.calls)
    }
    @Test fun fallaPausaYNoMartilla() {
        var t = 0L; val f = Fake(null)
        val g = ReverseGeocoder(f::get, { t })
        assertNull(g.lookup(12.0, -86.0))
        t = 10_000; assertNull(g.lookup(12.0, -86.0)); t = 30_000; assertNull(g.lookup(12.0, -86.0))
        assertEquals(1, f.calls)                  // durante la pausa no se vuelve a llamar
        t = 61_000; f.body = json
        assertNotNull(g.lookup(12.0, -86.0))
        assertEquals(2, f.calls)
    }
    @Test fun respetaMinimoEntreLlamadas() {
        var t = 0L; val f = Fake(json)
        val g = ReverseGeocoder(f::get, { t })
        g.lookup(12.0, -86.0)
        t = 500
        assertNull(g.lookup(12.5, -86.0))         // lejos, pero demasiado pronto
        assertEquals(1, f.calls)
    }
}
