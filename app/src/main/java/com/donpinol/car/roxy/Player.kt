package com.donpinol.car.roxy

import android.content.Context
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.audiofx.LoudnessEnhancer
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Reproduce la voz de Roxy (mp3 del servidor) y espera a que termine o la interrumpan. */
class Player(private val ctx: Context) {
    @Volatile private var mp: MediaPlayer? = null
    @Volatile private var latch: CountDownLatch? = null

    @Suppress("DEPRECATION")
    fun playBlocking(bytes: ByteArray): Boolean {
        val f = File.createTempFile("roxy", ".mp3", ctx.cacheDir)
        val l = CountDownLatch(1)
        val p = MediaPlayer()
        var boost: LoudnessEnhancer? = null
        return try {
            f.writeBytes(bytes)
            latch = l
            mp = p
            p.setAudioStreamType(AudioManager.STREAM_MUSIC)
            p.setDataSource(f.absolutePath)
            p.setOnCompletionListener { l.countDown() }
            p.setOnErrorListener { _, _, _ -> l.countDown(); true }
            p.prepare()
            p.setVolume(1f, 1f)
            // Más volumen que el normal (+12 dB aprox.) para que se oiga sobre el ruido del carro.
            boost = try { LoudnessEnhancer(p.audioSessionId).apply { setTargetGain(GAIN_MB); enabled = true } } catch (_: Exception) { null }
            p.start()
            l.await(120, TimeUnit.SECONDS)
            true
        } catch (_: Exception) {
            false
        } finally {
            mp = null
            try { boost?.release() } catch (_: Exception) {}
            try { p.release() } catch (_: Exception) {}
            f.delete()
        }
    }

    /** Corta la voz de inmediato (interrupción). */
    fun stop() {
        try { mp?.stop() } catch (_: Exception) {}
        latch?.countDown()
    }

    private companion object { const val GAIN_MB = 1200 }
}
