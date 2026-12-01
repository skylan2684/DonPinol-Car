package com.donpinol.car

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaceBookTest {
    private val book = listOf(SavedPlace("Casa de Dania", 12.4401, -86.8802), SavedPlace("Taller de Marvin", 12.4500, -86.8700), SavedPlace("Taller Central", 12.4600, -86.8600))

    @Test fun casaYTrabajoSonLosLugaresFijos() {
        assertEquals(PlaceBook.Fixed.HOME, PlaceBook.fixedPlace("mi casa"))
        assertEquals(PlaceBook.Fixed.HOME, PlaceBook.fixedPlace("Casa"))
        assertEquals(PlaceBook.Fixed.WORK, PlaceBook.fixedPlace("el trabajo"))
        assertNull(PlaceBook.fixedPlace("la casa de Dania"))
    }
    @Test fun encuentraPorNombre() {
        assertEquals(12.4401, PlaceBook.find(book, "la casa de Dania")!!.lat, 0.0)
        assertEquals(12.4401, PlaceBook.find(book, "casa de dania")!!.lat, 0.0)
        assertEquals(12.4500, PlaceBook.find(book, "taller de marvin")!!.lat, 0.0)
    }
    @Test fun conDudaNoVaANingunLado() {
        assertNull(PlaceBook.find(book, "taller")) // dos talleres
        assertNull(PlaceBook.find(book, "hospital"))
        assertNull(PlaceBook.find(book, ""))
    }
    @Test fun guardarConElMismoNombreReemplaza() {
        val nueva = PlaceBook.upsert(book, SavedPlace("casa de dánia", 1.0, 2.0))
        assertEquals(3, nueva.size)
        assertEquals(1.0, PlaceBook.find(nueva, "casa de Dania")!!.lat, 0.0)
    }
    @Test fun guardaYLeeLaLista() {
        val back = PlaceBook.parse(PlaceBook.serialize(book))
        assertEquals(3, back.size)
        assertEquals("Casa de Dania", back[0].name)
        assertEquals(12.4401, back[0].lat, 1e-6)
        assertEquals(-86.8802, back[0].lon, 1e-6)
        assertEquals(0, PlaceBook.parse(null).size)
        assertEquals(0, PlaceBook.parse("sin barra\n|1,2\nx|no es coordenada").size)
    }
}
