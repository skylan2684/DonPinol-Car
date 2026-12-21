package com.donpinol.car

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClockLogicTest {
    private val real = 1_797_868_800_000L   // 21 dic 2026

    @Test fun relojBienNoSeCorrige() {
        val s = ClockLogic.skew(real, 0, real + 5_000)!!
        assertEquals(real + 5_000, ClockLogic.now(real + 5_000, s))
    }
    @Test fun relojAtrasadoSeCorrigeConGps() {
        val sys = real - 3 * 3_600_000L          // la radio cree que son 3 horas antes
        val s = ClockLogic.skew(real, 0, sys)!!
        assertEquals(real, ClockLogic.now(sys, s))
    }
    @Test fun relojDe2020SeCorrige() {
        val sys = 1_577_836_800_000L              // 1 ene 2020: radio sin hora guardada
        val s = ClockLogic.skew(real, 0, sys)!!
        assertEquals(real + 1_000, ClockLogic.now(sys + 1_000, s))
    }
    @Test fun cuentaLaEdadDeLaLectura() {
        val sys = real - 600_000L
        val s = ClockLogic.skew(real - 2_000, 2_000, sys)!!
        assertEquals(real, ClockLogic.now(sys, s))
    }
    @Test fun horaGpsViejaSeIgnora() = assertNull(ClockLogic.skew(1_200_000_000_000L, 0, real))
    @Test fun proximoMinuto() = assertEquals(15_000L, ClockLogic.msToNextMinute(real + 45_000))
    @Test fun justoEnElMinuto() = assertEquals(60_000L, ClockLogic.msToNextMinute(real))
}
