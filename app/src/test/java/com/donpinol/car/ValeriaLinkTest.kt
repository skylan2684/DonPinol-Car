package com.donpinol.car

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ValeriaLinkTest {
    @Test fun videoSoloParado() {
        assertTrue(ValeriaLink.videoAllowed(null))     // sin GPS no se sabe: no se bloquea
        assertTrue(ValeriaLink.videoAllowed(0f))
        assertTrue(ValeriaLink.videoAllowed(5f))
        assertFalse(ValeriaLink.videoAllowed(5.5f))
        assertFalse(ValeriaLink.videoAllowed(60f))
    }
}
