package com.donpinol.car

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteLogicTest {
    @Test fun leeCoordenadasGuardadas() {
        assertEquals(12.4379 to -86.878, RouteLogic.parseCoords("12.4379,-86.8780"))
        assertEquals(12.4379 to -86.878, RouteLogic.parseCoords(" 12.4379, -86.878 "))
        assertNull(RouteLogic.parseCoords("Barrio San Felipe, León"))
        assertNull(RouteLogic.parseCoords("95.0,10.0"))
        assertNull(RouteLogic.parseCoords("10.0,200.0"))
    }
    @Test fun coordenadasVuelvenIgual() {
        val t = RouteLogic.coordsText(12.4379, -86.878)
        assertEquals("12.437900,-86.878000", t)
        assertEquals(12.4379 to -86.878, RouteLogic.parseCoords(t))
    }
    @Test fun leeRespuestaDeNominatim() {
        val ok = """[{"place_id":1,"lat":"12.4412345","lon":"-86.8798765","display_name":"León"}]"""
        assertEquals(12.4412345 to -86.8798765, RouteLogic.parseGeocode(ok))
        assertNull(RouteLogic.parseGeocode("[]"))
        assertNull(RouteLogic.parseGeocode("no es json"))
    }
    @Test fun leeRespuestaDeOsrm() {
        val ok = """{"code":"Ok","routes":[{"distance":4213.4,"duration":512.0,"geometry":{"type":"LineString","coordinates":[[-86.878,12.4379],[-86.8775,12.4381],[-86.877,12.439]]}}],"waypoints":[]}"""
        val r = RouteLogic.parseRoute(ok)
        assertNotNull(r)
        assertEquals(3, r!!.points.size)
        assertEquals(12.4379 to -86.878, r.points[0])
        assertEquals(4213.4, r.meters, 0.01)
        assertEquals(512.0, r.seconds, 0.01)
    }
    @Test fun respuestasMalasDeOsrmNoDanRuta() {
        assertNull(RouteLogic.parseRoute("""{"code":"NoRoute","routes":[]}"""))
        assertNull(RouteLogic.parseRoute("""{"code":"Ok","routes":[]}"""))
        assertNull(RouteLogic.parseRoute("""{"code":"Ok","routes":[{"distance":1,"duration":1,"geometry":{"coordinates":[[-86.8,12.4]]}}]}"""))
        assertNull(RouteLogic.parseRoute("basura"))
    }
    @Test fun resumenDeLaRuta() {
        assertEquals("4.2 km · 9 min", RouteLogic.summary(4213.4, 512.0))
        assertEquals("850 m · 2 min", RouteLogic.summary(851.0, 61.0))
        assertEquals("35.0 km · 1 h 5 min", RouteLogic.summary(35000.0, 3900.0))
        assertEquals("0 m · 1 min", RouteLogic.summary(0.0, 0.0))
    }
    @Test fun llegada() {
        assertTrue(RouteLogic.arrived(30f))
        assertFalse(RouteLogic.arrived(60f))
        assertFalse(RouteLogic.arrived(500f))
    }
    @Test fun urlsBienFormadas() {
        val g = RouteLogic.geocodeUrl("Barrio San Felipe, León", 12.4379, -86.878)
        assertTrue(g.startsWith("https://nominatim.openstreetmap.org/search?format=json&limit=1"))
        assertTrue(g.contains("q=Barrio+San+Felipe%2C+Le%C3%B3n"))
        assertTrue(g.contains("&viewbox=-87.8780,13.4379,-85.8780,11.4379"))
        assertFalse(RouteLogic.geocodeUrl("casa", null, null).contains("viewbox"))
        assertEquals("https://router.project-osrm.org/route/v1/driving/-86.878000,12.437900;-86.870000,12.440000?overview=full&geometries=geojson&steps=true",
            RouteLogic.routeUrl(12.4379, -86.878, 12.44, -86.87))
    }

    private val calle = listOf(12.4379 to -86.8780, 12.4379 to -86.8700) // recta hacia el este

    @Test fun distanciaAlCamino() {
        // Sobre la línea
        assertEquals(0.0, RouteLogic.distanceToRoute(12.4379, -86.8750, calle), 1.0)
        // ~55 m al norte de la línea (0.0005 grados de latitud)
        val d = RouteLogic.distanceToRoute(12.4384, -86.8750, calle)
        assertTrue("d=$d", d in 50.0..60.0)
        // Pasado el final: mide al extremo
        assertTrue(RouteLogic.distanceToRoute(12.4379, -86.8680, calle) > 200.0)
    }
    @Test fun noRecalculaDentroDelCamino() {
        val t = OffRouteTracker()
        repeat(10) { assertFalse(t.update(10.0, 8f, 100_000L + it * 1000L)) }
    }
    @Test fun recalculaTrasVariasLecturasFueraDelCamino() {
        val t = OffRouteTracker()
        assertFalse(t.update(120.0, 8f, 100_000L))
        assertFalse(t.update(130.0, 8f, 101_000L))
        assertTrue(t.update(140.0, 8f, 102_000L))
    }
    @Test fun volverAlCaminoReiniciaLaCuenta() {
        val t = OffRouteTracker()
        assertFalse(t.update(120.0, 8f, 100_000L))
        assertFalse(t.update(120.0, 8f, 101_000L))
        assertFalse(t.update(10.0, 8f, 102_000L))
        assertFalse(t.update(120.0, 8f, 103_000L))
        assertFalse(t.update(120.0, 8f, 104_000L))
        assertTrue(t.update(120.0, 8f, 105_000L))
    }
    @Test fun esperaEntreRecalculos() {
        val t = OffRouteTracker()
        t.update(120.0, 8f, 100_000L); t.update(120.0, 8f, 101_000L)
        assertTrue(t.update(120.0, 8f, 102_000L))
        repeat(5) { assertFalse(t.update(120.0, 8f, 103_000L + it * 1000L)) }
        assertTrue(t.update(120.0, 8f, 125_000L))
    }
    @Test fun gpsPocoPreciso_noCuenta() {
        val t = OffRouteTracker()
        repeat(6) { assertFalse(t.update(500.0, 80f, 100_000L + it * 1000L)) }
    }
    @Test fun reiniciarDaGraciaEntreRutas() {
        val t = OffRouteTracker()
        t.reset(100_000L)
        t.update(120.0, 8f, 101_000L); t.update(120.0, 8f, 102_000L)
        assertFalse(t.update(120.0, 8f, 103_000L)) // aún dentro del tiempo de espera
    }
    @Test fun leeLasManiobrasDeOsrm() {
        val ok = """{"code":"Ok","routes":[{"distance":900.0,"duration":120.0,"geometry":{"type":"LineString","coordinates":[[-86.0,12.0],[-86.0,12.008]]},"legs":[{"steps":[
            {"distance":500.0,"name":"Calle A","maneuver":{"type":"depart","location":[-86.0,12.0]}},
            {"distance":400.0,"name":"Calle B","maneuver":{"type":"turn","modifier":"right","location":[-86.0,12.0045]}},
            {"distance":0.0,"name":"","maneuver":{"type":"roundabout","exit":2,"location":[-86.0,12.008]}}]}]}]}"""
        val r = RouteLogic.parseRoute(ok)!!
        assertEquals(3, r.steps.size)
        assertEquals("turn", r.steps[1].type); assertEquals("right", r.steps[1].modifier); assertEquals("Calle B", r.steps[1].name)
        assertEquals(12.0045, r.steps[1].lat, 1e-9); assertEquals(-86.0, r.steps[1].lon, 1e-9)
        assertEquals(2, r.steps[2].exit); assertNull(r.steps[0].modifier)
    }
    @Test fun laUrlDeRutaPideManiobras() {
        assertTrue(RouteLogic.routeUrl(12.0, -86.0, 12.1, -86.1).contains("steps=true"))
    }
}
