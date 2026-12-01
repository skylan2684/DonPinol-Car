package com.donpinol.car.roxy

/** Envuelve audio PCM de 16 bits mono en un archivo WAV. */
object WavEncoder {
    fun encode(pcm: ByteArray, sampleRate: Int = 16000): ByteArray {
        val out = ByteArray(44 + pcm.size)
        fun str(o: Int, s: String) { for (i in s.indices) out[o + i] = s[i].code.toByte() }
        fun int32(o: Int, v: Int) { for (i in 0..3) out[o + i] = ((v shr (8 * i)) and 0xFF).toByte() }
        fun int16(o: Int, v: Int) { out[o] = (v and 0xFF).toByte(); out[o + 1] = ((v shr 8) and 0xFF).toByte() }
        str(0, "RIFF"); int32(4, 36 + pcm.size); str(8, "WAVE")
        str(12, "fmt "); int32(16, 16); int16(20, 1); int16(22, 1)
        int32(24, sampleRate); int32(28, sampleRate * 2); int16(32, 2); int16(34, 16)
        str(36, "data"); int32(40, pcm.size)
        System.arraycopy(pcm, 0, out, 44, pcm.size)
        return out
    }
}
