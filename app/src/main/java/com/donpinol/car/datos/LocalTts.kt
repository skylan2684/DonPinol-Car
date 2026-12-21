package com.donpinol.car.datos

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Voz del sistema Android: plan B cuando no hay internet o el servidor falla. Crear en el hilo principal. */
class LocalTts(ctx: Context) {
    private val initLatch = CountDownLatch(1)
    @Volatile private var ready = false
    @Volatile private var current: CountDownLatch? = null
    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(ctx.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                val t = tts
                if (t != null && t.setLanguage(Locale("es", "MX")) < TextToSpeech.LANG_AVAILABLE) t.setLanguage(Locale("es"))
            }
            initLatch.countDown()
        }
    }

    fun speakBlocking(text: String) {
        initLatch.await(5, TimeUnit.SECONDS)
        val t = tts
        if (!ready || t == null) return
        val done = CountDownLatch(1)
        current = done
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { done.countDown() }
            @Deprecated("Requerido por la API")
            override fun onError(utteranceId: String?) { done.countDown() }
        })
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "carro" + System.nanoTime())
        done.await(60, TimeUnit.SECONDS)
    }

    fun stop() {
        try { tts?.stop() } catch (_: Exception) {}
        current?.countDown()
    }

    fun shutdown() {
        try { tts?.shutdown() } catch (_: Exception) {}
    }
}
