package com.donpinol.car

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedWarningTest {
    private fun run(gate: SpeedWarning, vararg speeds: Float): MutableList<String> {
        val heard = mutableListOf<String>()
        speeds.forEach { gate.observe(it, true) { p -> heard.add(p); true } }
        return heard
    }

    @Test fun masDe80DiceLaVelocidadYSeRearmaPorDebajoDe75() {
        val gate = SpeedWarning()
        val heard = mutableListOf<String>()
        val speak: (String) -> Boolean = { heard.add(it); true }
        listOf(79f, 80f, 81f, 82f, 90f, 99f).forEach { gate.observe(it, true, speak) }
        assertEquals(1, heard.size)
        assertTrue(heard[0].contains("82"))
        assertTrue(heard[0].contains("estable"))
        listOf(76f, 85f, 86f).forEach { gate.observe(it, true, speak) } // sin bajar de 75 no se rearma
        assertEquals(1, heard.size)
        listOf(74f, 81f, 82f).forEach { gate.observe(it, true, speak) }
        assertEquals(2, heard.size)
        assertFalse(heard[0] == heard[1])
    }

    @Test fun masDe100EsElChisteDelTurbo() {
        val gate = SpeedWarning()
        val heard = mutableListOf<String>()
        val speak: (String) -> Boolean = { heard.add(it); true }
        listOf(101f, 102f, 103f, 96f, 105f, 106f).forEach { gate.observe(it, true, speak) }
        assertEquals(1, heard.size)
        assertTrue(heard[0].contains("turbo", ignoreCase = true))
        listOf(94f, 105f, 106f).forEach { gate.observe(it, true, speak) }
        assertEquals(2, heard.size)
        assertFalse(heard[0] == heard[1])
    }

    @Test fun pasandoPor80YLuegoPor100SuenanLosDos() {
        val heard = run(SpeedWarning(), 85f, 86f, 90f, 101f, 102f)
        assertEquals(2, heard.size)
        assertTrue(heard[0].contains("estable"))
        assertTrue(heard[1].contains("turbo", ignoreCase = true))
    }

    @Test fun siSubeDirectoAMasDe100SoloSuenaElTurbo() {
        val heard = run(SpeedWarning(), 110f, 110f, 90f, 90f)
        assertEquals(1, heard.size)
        assertTrue(heard[0].contains("turbo", ignoreCase = true))
    }

    @Test fun lecturaInvalidaYRoxyOcupadaNoGastanElAviso() {
        val gate = SpeedWarning()
        var count = 0
        gate.observe(110f, true) { count++; true }
        gate.observe(110f, false) { count++; true }
        gate.observe(110f, true) { count++; true }
        assertEquals(0, count)
        gate.observe(110f, true) { false }
        gate.observe(110f, true) { count++; true }
        assertEquals(1, count)
    }
}
