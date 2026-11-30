package com.donpinol.car

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeedWarningTest {
    @Test fun thresholdAndRearm() {
        val gate = SpeedWarning()
        val heard = mutableListOf<String>()
        val speak: (String) -> Boolean = { heard.add(it); true }
        listOf(99f, 100f, 101f, 102f, 120f, 99f, 105f, 106f).forEach { gate.observe(it, true, speak) }
        assertEquals(1, heard.size)
        listOf(95f, 101f, 102f).forEach { gate.observe(it, true, speak) }
        assertEquals(2, heard.size)
        assertEquals(false, heard[0] == heard[1])
    }
    @Test fun invalidFixAndBusyDoNotConsumeWarning() {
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
