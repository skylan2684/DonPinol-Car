package com.donpinol.car.roxy

import org.junit.Assert.assertEquals
import org.junit.Test

class EndpointerTest {
    private fun feedN(ep: Endpointer, rms: Double, n: Int): List<Endpointer.Event> = (1..n).map { ep.feed(rms) }

    @Test fun detectsStartAndEndOfSpeech() {
        val ep = Endpointer()
        assertEquals(List(20) { Endpointer.Event.NONE }, feedN(ep, 100.0, 20))
        val loud = feedN(ep, 3000.0, 5)
        assertEquals(Endpointer.Event.SPEECH_START, loud.last())
        assertEquals(List(44) { Endpointer.Event.NONE }, feedN(ep, 100.0, 44))
        assertEquals(Endpointer.Event.SPEECH_END, ep.feed(100.0))
    }

    @Test fun shortPausesDoNotCutTheSentence() {
        val ep = Endpointer()
        feedN(ep, 100.0, 20); feedN(ep, 3000.0, 5)
        feedN(ep, 100.0, 20) // 400 ms de pausa
        assertEquals(Endpointer.Event.NONE, ep.feed(3000.0))
    }

    @Test fun noSpeechTimesOutAfterSevenSeconds() {
        val ep = Endpointer()
        assertEquals(List(349) { Endpointer.Event.NONE }, feedN(ep, 100.0, 349))
        assertEquals(Endpointer.Event.NO_SPEECH, ep.feed(100.0))
    }

    @Test fun veryLongSpeechIsCutAtFifteenSeconds() {
        val ep = Endpointer()
        feedN(ep, 100.0, 20); feedN(ep, 3000.0, 5)
        val events = feedN(ep, 3000.0, 745)
        assertEquals(Endpointer.Event.MAX_LENGTH, events.last())
    }

    @Test fun singleNoiseSpikeIsNotSpeech() {
        val ep = Endpointer()
        feedN(ep, 100.0, 20)
        assertEquals(Endpointer.Event.NONE, ep.feed(5000.0))
        assertEquals(false, ep.speaking)
    }

    @Test fun noisyEngineRaisesThreshold() {
        val ep = Endpointer()
        feedN(ep, 700.0, 20)
        assertEquals(true, ep.threshold() >= 1700.0)
    }
}
