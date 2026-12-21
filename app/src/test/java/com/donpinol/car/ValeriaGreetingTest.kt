package com.donpinol.car

import com.donpinol.car.datos.Greeting
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ValeriaGreetingTest {
    @Test fun mananaDiceBuenosDiasOHola() {
        val t = ValeriaGreeting.build("Pinol", 7, 30, 0, null)
        assertTrue(t.contains("Pinol"))
        assertTrue(t.contains("Son las siete y media de la mañana"))
    }
    @Test fun sinClimaNoLoInventa() = assertFalse(ValeriaGreeting.build("Pinol", 15, 0, 1, null).contains("grados"))
    @Test fun conClima() {
        val w = Greeting.Weather(34, 0, null, 0L)
        val t = ValeriaGreeting.build("Pinol", 14, 0, 0, w)
        assertTrue(t.contains("34 grados"))
        assertTrue(t.contains("calor"))
    }
    @Test fun noRepiteLaUltimaFrase() {
        for (seed in 0..20) {
            val last = ValeriaGreeting.pick(20, seed, -1)
            assertNotEquals(last, ValeriaGreeting.pick(20, seed, last))
        }
    }
    @Test fun todasLasHorasTienenFrases() {
        for (h in 0..23) assertTrue(ValeriaGreeting.lines(h).isNotEmpty())
    }
    @Test fun nombreReemplazado() {
        for (h in 0..23) for (i in ValeriaGreeting.lines(h).indices)
            assertFalse(ValeriaGreeting.build("Pinol", h, 5, i, null).contains("{n}"))
    }
}
