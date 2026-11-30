package com.donpinol.car.roxy

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build

/** Baja el volumen de la música mientras Roxy conversa (y la devuelve al terminar). */
class AudioDucker(ctx: Context) {
    private val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var request: AudioFocusRequest? = null
    private val listener = AudioManager.OnAudioFocusChangeListener { }

    @Suppress("DEPRECATION")
    fun request() {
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
        try {
            if (Build.VERSION.SDK_INT >= 26) request?.let { am.abandonAudioFocusRequest(it) }
            else am.abandonAudioFocus(listener)
        } catch (_: Exception) {}
        request = null
    }
}
