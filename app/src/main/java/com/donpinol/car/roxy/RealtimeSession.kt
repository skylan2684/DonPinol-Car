package com.donpinol.car.roxy

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.LoudnessEnhancer
import android.util.Base64
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Prueba directa: la radio habla con OpenAI en tiempo real (WebSocket) usando la llave TEMPORAL que entrega
 * el servidor de Roxy. La llave real de OpenAI nunca está en la app. Una sola sesión (máx. ~2 min).
 * Por turnos (medio dúplex): mientras Roxy habla no se envía el micrófono, para que no se oiga a sí misma.
 */
class RealtimeSession(
    private val key: RoxyBackend.RealtimeKey,
    private val onState: (RoxyState) -> Unit,
    private val onUserText: (String) -> Unit,
    private val onRoxyText: (String) -> Unit
) {
    @Volatile private var stopped = false
    @Volatile private var speaking = false
    @Volatile private var lastAudioAt = 0L
    private val done = CountDownLatch(1)
    private var ws: WebSocket? = null
    private var track: AudioTrack? = null
    private var boost: LoudnessEnhancer? = null
    private val reply = StringBuilder()
    @Volatile private var failed = false

    val didFail: Boolean get() = failed

    fun stop() { stopped = true; done.countDown() }

    /** Bloquea hasta que termina la sesión (silencio largo, límite de tiempo, error o stop()). */
    @SuppressLint("MissingPermission")
    fun run() {
        val rate = 24000
        val minOut = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(maxOf(minOut, rate)) // ~0,5 s
            .setTransferMode(AudioTrack.MODE_STREAM).build()
        track = t
        boost = try { LoudnessEnhancer(t.audioSessionId).apply { setTargetGain(1200); enabled = true } } catch (_: Exception) { null }
        t.play()

        val minIn = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(minIn, rate / 5 * 2))
        } catch (_: Exception) { null }
        if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) { rec?.release(); cleanup(); failed = true; onState(RoxyState.MIC_ERROR); return }

        val client = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(0, TimeUnit.MILLISECONDS).build()
        val req = Request.Builder()
            .url("wss://api.openai.com/v1/realtime?model=" + key.model)
            .addHeader("Sec-WebSocket-Protocol", "realtime, openai-insecure-api-key." + key.secret)
            .build()
        val socket = client.newWebSocket(req, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) { handle(text) }
            override fun onFailure(webSocket: WebSocket, tr: Throwable, response: Response?) { failed = true; done.countDown() }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { done.countDown() }
        })
        ws = socket

        val deadline = System.currentTimeMillis() + key.maxSeconds * 1000L
        var lastActivity = System.currentTimeMillis()
        onState(RoxyState.LISTENING)
        // Primer saludo corto para que se note la latencia desde el primer momento.
        socket.send(JSONObject().put("type", "response.create").put("response", JSONObject()
            .put("instructions", "Saluda a Pinol en una frase corta y cálida y pregúntale qué tal va el viaje.")).toString())
        try {
            rec.startRecording()
            val buf = ByteArray(rate / 25 * 2) // 40 ms
            while (!stopped && !failed && System.currentTimeMillis() < deadline && done.count > 0) {
                val n = rec.read(buf, 0, buf.size)
                if (n <= 0) continue
                val now = System.currentTimeMillis()
                // Medio dúplex: no se manda micrófono mientras ella habla (ni 600 ms después, por el eco).
                if (speaking || now - lastAudioAt < 600) { lastActivity = maxOf(lastActivity, lastAudioAt); continue }
                socket.send(JSONObject().put("type", "input_audio_buffer.append")
                    .put("audio", Base64.encodeToString(buf, 0, n, Base64.NO_WRAP)).toString())
                if (now - lastActivity > 25000) break // 25 s sin que nadie hable: se cierra
            }
        } catch (_: Exception) {
            failed = true
        } finally {
            try { rec.stop() } catch (_: Exception) {}
            rec.release()
            try { socket.close(1000, null) } catch (_: Exception) {}
            client.dispatcher.executorService.shutdown()
            cleanup()
        }
    }

    private fun cleanup() {
        try { boost?.release() } catch (_: Exception) {}
        try { track?.stop() } catch (_: Exception) {}
        try { track?.release() } catch (_: Exception) {}
        track = null
    }

    private fun handle(text: String) {
        val e = try { JSONObject(text) } catch (_: Exception) { return }
        when (e.optString("type")) {
            "input_audio_buffer.speech_started" -> onState(RoxyState.LISTENING)
            "input_audio_buffer.speech_stopped" -> onState(RoxyState.THINKING)
            "conversation.item.input_audio_transcription.completed" -> e.optString("transcript").trim().takeIf { it.isNotEmpty() }?.let(onUserText)
            "response.output_audio.delta", "response.audio.delta" -> {
                val bytes = try { Base64.decode(e.optString("delta"), Base64.DEFAULT) } catch (_: Exception) { return }
                if (!speaking) { speaking = true; reply.setLength(0); onState(RoxyState.SPEAKING) }
                lastAudioAt = System.currentTimeMillis()
                try { track?.write(bytes, 0, bytes.size) } catch (_: Exception) {}
            }
            "response.output_audio_transcript.delta", "response.audio_transcript.delta" -> {
                reply.append(e.optString("delta")); onRoxyText(reply.toString())
            }
            "response.done" -> {
                speaking = false
                lastAudioAt = System.currentTimeMillis() + 400 // lo que queda en el buffer de salida
                onState(RoxyState.LISTENING)
            }
            "error" -> { failed = true; done.countDown() }
        }
    }
}
