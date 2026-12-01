package com.donpinol.car.roxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ServerProblemTest {
    @Test fun presupuestoAgotadoNoEsSinConexion() {
        val d = ServerProblem.describe(RoxyHttpException(429, "presupuesto"))
        assertFalse(d.offline)
        assertEquals("Por ahora no tengo respuestas disponibles. Avísale a Sol.", d.message)
    }
    @Test fun contadorNoDisponibleDiceServidorNoListo() {
        val d = ServerProblem.describe(RoxyHttpException(503, "contador_no_disponible"))
        assertFalse(d.offline)
        assertTrue(d.message.contains("no está listo"))
    }
    @Test fun tokenRechazadoPideEmparejar() {
        val d = ServerProblem.describe(RoxyHttpException(401, "no_autorizado"))
        assertFalse(d.offline)
        assertTrue(d.message.contains("emparejarme"))
    }
    @Test fun prohibidoAvisaASol() {
        assertTrue(ServerProblem.describe(RoxyHttpException(403, "")).message.contains("Sol"))
    }
    @Test fun sinRedEsOffline() {
        assertTrue(ServerProblem.describe(IOException("timeout")).offline)
        assertTrue(ServerProblem.describe(null).offline)
    }
}
