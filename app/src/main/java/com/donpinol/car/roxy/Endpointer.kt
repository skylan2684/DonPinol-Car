package com.donpinol.car.roxy

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Detecta cuándo empieza y termina de hablar el usuario, por volumen (sin IA ni internet).
 * Se alimenta con un fotograma de audio cada [frameMs] milisegundos.
 */
class Endpointer(
    private val frameMs: Int = 20,
    private val calibrateFrames: Int = 15,
    private val startFrames: Int = 5,
    private val endSilenceMs: Int = 900,
    private val noSpeechTimeoutMs: Int = 7000,
    private val maxSpeechMs: Int = 15000
) {
    enum class Event { NONE, SPEECH_START, SPEECH_END, NO_SPEECH, MAX_LENGTH }

    private var frames = 0
    private var noise = 0.0
    private var loudRun = 0
    private var speechFrames = 0
    private var silenceFrames = 0
    var speaking = false
        private set

    fun threshold(): Double = max(noise * 2.5, MIN_THRESHOLD)

    fun feed(rms: Double): Event {
        frames++
        if (frames <= calibrateFrames) {
            noise += (min(rms, NOISE_CAP) - noise) / frames
            return Event.NONE
        }
        val th = threshold()
        if (!speaking) {
            if (rms > th) loudRun++ else {
                loudRun = 0
                noise = noise * 0.95 + min(rms, NOISE_CAP) * 0.05
            }
            if (loudRun >= startFrames) {
                speaking = true
                speechFrames = loudRun
                silenceFrames = 0
                return Event.SPEECH_START
            }
            return if (frames * frameMs >= noSpeechTimeoutMs) Event.NO_SPEECH else Event.NONE
        }
        speechFrames++
        if (rms > th) silenceFrames = 0 else silenceFrames++
        if (silenceFrames * frameMs >= endSilenceMs) return Event.SPEECH_END
        if (speechFrames * frameMs >= maxSpeechMs) return Event.MAX_LENGTH
        return Event.NONE
    }

    companion object {
        const val MIN_THRESHOLD = 450.0
        const val NOISE_CAP = 800.0

        fun rms(samples: ShortArray, n: Int): Double {
            if (n <= 0) return 0.0
            var sum = 0.0
            for (i in 0 until n) { val v = samples[i].toDouble(); sum += v * v }
            return sqrt(sum / n)
        }
    }
}
