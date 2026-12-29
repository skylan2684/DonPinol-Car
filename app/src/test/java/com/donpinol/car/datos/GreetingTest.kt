package com.donpinol.car.datos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GreetingTest {
    @Test fun timePhrases() {
        assertEquals("Son las siete de la mañana", Greeting.timePhrase(7, 0))
        assertEquals("Es la una y media de la tarde", Greeting.timePhrase(13, 30))
        assertEquals("Son las doce de la madrugada", Greeting.timePhrase(0, 0))
        assertEquals("Son las once y cuarto de la noche", Greeting.timePhrase(23, 15))
        assertEquals("Son las siete y cinco de la noche", Greeting.timePhrase(19, 5))
        assertEquals("Son las cinco y nueve de la tarde", Greeting.timePhrase(17, 9))
        assertEquals("Son las diez y cuarenta y dos de la mañana", Greeting.timePhrase(10, 42))
        assertEquals("Son las tres y veintiuno de la tarde", Greeting.timePhrase(15, 21))
        assertEquals("Son las ocho y cincuenta de la noche", Greeting.timePhrase(20, 50))
    }

    @Test fun greetingWithClearWeather() {
        val w = Greeting.Weather(26, 0, 10, 0L)
        assertEquals(
            "Hola, Pinol. ¿Hacia dónde vamos hoy? Son las siete de la mañana, tenemos 26 grados y el cielo está despejado. Un clima perfecto para salir.",
            Greeting.build("Pinol", 7, 0, w))
    }

    @Test fun greetingWithoutWeatherDoesNotInventAnything() {
        assertEquals("Hola, Pinol. ¿Hacia dónde vamos hoy? Son las siete de la mañana.", Greeting.build("Pinol", 7, 0, null))
    }

    @Test fun rainChanceIsReported() {
        val s = Greeting.build("Pinol", 14, 0, Greeting.Weather(28, 3, 70, 0L))
        assertTrue(s.contains("70% de probabilidad de lluvia"))
        assertFalse(s.contains("perfecto"))
    }

    @Test fun rainingIsNotPerfect() {
        val s = Greeting.build("Pinol", 14, 0, Greeting.Weather(24, 63, 90, 0L))
        assertTrue(s.contains("está lloviendo"))
        assertFalse(s.contains("perfecto"))
    }

    @Test fun hotDay() {
        val s = Greeting.build("Pinol", 14, 0, Greeting.Weather(35, 0, 0, 0L))
        assertTrue(s.contains("Hace bastante calor"))
        assertFalse(s.contains("perfecto"))
    }

    @Test fun nightIsNotPerfect() {
        assertFalse(Greeting.build("Pinol", 21, 0, Greeting.Weather(25, 0, 0, 0L)).contains("perfecto"))
    }

    @Test fun unknownWeatherCodeIsOmitted() {
        assertNull(Greeting.condition(1234))
        assertEquals("Hola, Pinol. ¿Hacia dónde vamos hoy? Son las siete de la mañana, tenemos 25 grados.",
            Greeting.build("Pinol", 7, 0, Greeting.Weather(25, 1234, null, 0L)))
    }
}
