package com.donpinol.car.roxy

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.ByteArrayOutputStream

sealed class MicResult {
    class Audio(val wav: ByteArray) : MicResult()
    object Silence : MicResult()
    class Error(val msg: String) : MicResult()
}

/** Graba UNA frase del micrófono: empieza cuando hablas y termina cuando callas. No guarda nada si no hay voz. */
class Mic {
    @Volatile private var cancelled = false

    fun cancel() { cancelled = true }

    @SuppressLint("MissingPermission")
    fun capture(): MicResult {
        val rate = 16000
        val frameSamples = rate / 50 // 20 ms
        val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) return MicResult.Error("Sin micrófono")
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, frameSamples * 2 * 8))
        } catch (e: Exception) { return MicResult.Error("No se pudo abrir el micrófono") }
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); return MicResult.Error("Micrófono no disponible") }

        try {
            rec.startRecording()
            val ep = Endpointer()
            val frame = ShortArray(frameSamples)
            val out = ByteArrayOutputStream()
            val pre = ArrayDeque<ByteArray>()
            var zeroReads = 0
            while (!cancelled) {
                val n = rec.read(frame, 0, frameSamples)
                if (n < 0) return MicResult.Error("Error leyendo el micrófono")
                if (n == 0) { if (++zeroReads > 50) return MicResult.Error("El micrófono no entrega audio"); continue }
                zeroReads = 0
                val bytes = ByteArray(n * 2)
                for (i in 0 until n) {
                    bytes[2 * i] = (frame[i].toInt() and 0xFF).toByte()
                    bytes[2 * i + 1] = ((frame[i].toInt() shr 8) and 0xFF).toByte()
                }
                val wasSpeaking = ep.speaking
                val ev = ep.feed(Endpointer.rms(frame, n))
                if (!wasSpeaking && ev != Endpointer.Event.SPEECH_START) {
                    pre.addLast(bytes)
                    while (pre.size > 25) pre.removeFirst() // 500 ms antes de empezar
                } else {
                    if (ev == Endpointer.Event.SPEECH_START) { for (b in pre) out.write(b); pre.clear() }
                    out.write(bytes)
                }
                when (ev) {
                    Endpointer.Event.SPEECH_END, Endpointer.Event.MAX_LENGTH ->
                        return MicResult.Audio(WavEncoder.encode(out.toByteArray(), rate))
                    Endpointer.Event.NO_SPEECH -> return MicResult.Silence
                    else -> {}
                }
            }
            return MicResult.Silence
        } catch (e: Exception) {
            return MicResult.Error("Error del micrófono")
        } finally {
            try { rec.stop() } catch (_: Exception) {}
            rec.release()
        }
    }
}
