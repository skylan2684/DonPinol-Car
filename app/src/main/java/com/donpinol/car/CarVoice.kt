package com.donpinol.car

import android.content.Context
import com.donpinol.car.datos.AudioDucker
import com.donpinol.car.datos.LocalTts
import java.util.concurrent.Executors

/**
 * Voz propia del launcher (la del sistema Android, sin internet ni costo): solo avisos de manejo
 * — vueltas de la ruta, «recalculando», «llegaste» y avisos de velocidad. La conversación es de Valeria (app aparte).
 * Crear en el hilo principal.
 */
class CarVoice(ctx: Context) {
    private val tts = LocalTts(ctx)
    private val duck = AudioDucker(ctx)
    private val exec = Executors.newSingleThreadExecutor()
    @Volatile private var busy = false

    /** Dice el aviso si no está diciendo otro. Devuelve false si estaba ocupada (el aviso se puede intentar después). */
    fun say(text: String): Boolean {
        if (busy || exec.isShutdown) return false
        busy = true
        exec.execute {
            duck.request()
            try { tts.speakBlocking(text) } finally { duck.abandon(); busy = false }
        }
        return true
    }

    fun stop() { tts.stop() }

    fun release() {
        tts.stop(); tts.shutdown()
        exec.shutdownNow()
    }
}
