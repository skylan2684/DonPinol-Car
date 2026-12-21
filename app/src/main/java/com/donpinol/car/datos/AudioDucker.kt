package com.donpinol.car.datos

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build

/** Baja el volumen de la música mientras habla la voz del carro (y la devuelve al terminar). */
class AudioDucker(ctx: Context) {
    private val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var request: AudioFocusRequest? = null
    private var savedVol = -1
    private val listener = AudioManager.OnAudioFocusChangeListener { }

    @Suppress("DEPRECATION")
    fun request() {
        raiseVolume()
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                val r = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setOnAudioFocusChangeListener(listener)
                    .build()
                request = r
                am.requestAudioFocus(r)
            } else {
                am.requestAudioFocus(listener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            }
        } catch (_: Exception) {}
    }

    @Suppress("DEPRECATION")
    fun abandon() {
        restoreVolume()
        try {
            if (Build.VERSION.SDK_INT >= 26) request?.let { am.abandonAudioFocusRequest(it) }
            else am.abandonAudioFocus(listener)
        } catch (_: Exception) {}
        request = null
    }

    /** Sube el volumen general al 80 % como mínimo mientras habla la voz del carro, y lo devuelve al terminar. */
    private fun raiseVolume() {
        try {
            if (savedVol >= 0) return
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val want = (max * 0.8).toInt()
            if (cur < want) { savedVol = cur; am.setStreamVolume(AudioManager.STREAM_MUSIC, want, 0) }
        } catch (_: Exception) {}
    }

    private fun restoreVolume() {
        try { if (savedVol >= 0) am.setStreamVolume(AudioManager.STREAM_MUSIC, savedVol, 0) } catch (_: Exception) {}
        savedVol = -1
    }
}
