package com.donpinol.car.roxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class PairingRulesTest {
    @Test fun normalizaCodigo() {
        assertEquals("ABCD2345", PairingRules.normalize(" abcd-2345 "))
        assertEquals("K7M2Q9XP", PairingRules.normalize("k7m2 q9xp\n"))
    }
    @Test fun validaLargoDelCodigo() {
        assertFalse(PairingRules.isValidCode("ABC12"))
        assertTrue(PairingRules.isValidCode("ABC123"))
        assertTrue(PairingRules.isValidCode("ABCD2345EFGH6789"))
        assertFalse(PairingRules.isValidCode("ABCD2345EFGH67890"))
    }
    @Test fun urlDeEmparejamientoSalDeLaDelServidor() {
        assertEquals("https://x.vercel.app/api/pair", PairingRules.pairUrl("https://x.vercel.app/api/roxy"))
        assertEquals("https://x.vercel.app/api/pair", PairingRules.pairUrl("https://x.vercel.app/api/roxy/"))
        assertNull(PairingRules.pairUrl("https://x.vercel.app/otra"))
    }
    @Test fun tokenPlausible() {
        assertFalse(PairingRules.isPlausibleToken(null))
        assertFalse(PairingRules.isPlausibleToken("corto"))
        assertFalse(PairingRules.isPlausibleToken("con espacios dentro del token largo"))
        assertTrue(PairingRules.isPlausibleToken("a".repeat(43)))
    }
    @Test fun mensajesDeError() {
        assertTrue(PairingRules.messageFor(PairingException(400)).contains("no es correcto"))
        assertTrue(PairingRules.messageFor(PairingException(410)).contains("venció"))
        assertTrue(PairingRules.messageFor(PairingException(429)).contains("intentos"))
        assertTrue(PairingRules.messageFor(PairingException(503)).contains("no está listo"))
        assertTrue(PairingRules.messageFor(PairingException(-1)).contains("credencial"))
        assertTrue(PairingRules.messageFor(IOException("sin red")).contains("internet"))
    }
}
