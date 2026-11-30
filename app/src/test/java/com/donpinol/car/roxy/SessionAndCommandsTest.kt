package com.donpinol.car.roxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionAndCommandsTest {
    @Test fun greetsOnFirstEverRun() = assertTrue(SessionGate.shouldGreet(1000, -1))
    @Test fun doesNotGreetWhenReturningFromAnotherApp() = assertFalse(SessionGate.shouldGreet(10 * 60_000L, 1000))
    @Test fun greetsAfterLongGap() = assertTrue(SessionGate.shouldGreet(3 * 3_600_000L, 1000))
    @Test fun greetsAfterReboot() = assertTrue(SessionGate.shouldGreet(5_000, 9_000_000))

    @Test fun restCommand() {
        assertTrue(LocalCommands.isRest("Roxy, descansa."))
        assertTrue(LocalCommands.isRest("DESCANSA"))
        assertFalse(LocalCommands.isRest("voy a descansar un rato"))
        assertFalse(LocalCommands.isRest("vamos al trabajo"))
    }

    @Test fun wavHeader() {
        val wav = WavEncoder.encode(ByteArray(100), 16000)
        assertEquals(144, wav.size)
        assertEquals("RIFF", String(wav, 0, 4))
        assertEquals("WAVE", String(wav, 8, 4))
        assertEquals(136, (wav[4].toInt() and 0xFF) or ((wav[5].toInt() and 0xFF) shl 8))
        assertEquals(100, wav[40].toInt() and 0xFF)
    }

    @Test fun weatherParsing() {
        val json = """{"current":{"temperature_2m":26.4,"weather_code":0},"daily":{"precipitation_probability_max":[35]}}"""
        val w = WeatherClient.parse(json, 123L)
        assertNotNull(w)
        assertEquals(26, w!!.tempC)
        assertEquals(0, w.code)
        assertEquals(35, w.rainChancePct)
    }

    @Test fun weatherParsingWithoutRainData() {
        val w = WeatherClient.parse("""{"current":{"temperature_2m":30.6,"weather_code":3}}""", 1L)
        assertEquals(31, w!!.tempC)
        assertNull(w.rainChancePct)
    }

    @Test fun badWeatherJsonGivesNull() {
        assertNull(WeatherClient.parse("no es json", 1L))
        assertNull(WeatherClient.parse("""{"current":{}}""", 1L))
    }
}
