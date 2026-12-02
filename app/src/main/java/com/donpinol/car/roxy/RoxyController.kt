package com.donpinol.car.roxy

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * Orquesta la conversación: saludo, escucha, IA, voz y comandos. Todo el trabajo pesado va en un hilo propio;
 * los avisos a la pantalla (RoxyListener) y las acciones (RoxyActions) llegan en el hilo principal.
 * Crear en el hilo principal.
 */
class RoxyController(
    ctx: Context,
    private val backendRaw: RoxyBackend?,
    private val listener: RoxyListener,
    private val actions: RoxyActions,
    private val contextProvider: () -> JSONObject
) {
    /** Sin emparejar no hay servidor: Roxy habla con la voz local y no pide nada por internet. */
    private val backend: RoxyBackend? get() = backendRaw?.takeIf { it.isReady }
    private val ui = Handler(Looper.getMainLooper())
    private val exec = Executors.newSingleThreadExecutor()
    private val duck = AudioDucker(ctx)
    private val tts = LocalTts(ctx)
    private val player = Player(ctx)
    private val history = ArrayList<Pair<String, String>>()
    @Volatile private var active = false
    @Volatile private var mic: Mic? = null
    @Volatile var state = RoxyState.REST
        private set

    val isBusy: Boolean get() = active

    /** Dice el saludo; si [listenAfter], abre la ventana de escucha para que respondas hablando. */
    fun greet(text: String, listenAfter: Boolean) {
        if (active) return
        active = true
        exec.execute {
            duck.request()
            try {
                speak(text)
                if (active && listenAfter && backend != null) loop()
            } finally { finish() }
        }
    }

    /** Local safety warning: never calls OpenAI, never starts the microphone. Call on UI thread. */
    fun warnLocally(text: String): Boolean {
        if (active || exec.isShutdown) return false
        active = true
        exec.execute {
            duck.request()
            try {
                set(RoxyState.SPEAKING)
                ui.post { listener.onRoxyText(text) }
                if (active) tts.speakBlocking(text)
            } finally { finish() }
        }
        return true
    }

    fun startConversation() {
        if (active || backend == null) return
        active = true
        exec.execute {
            duck.request()
            try { loop() } finally { finish() }
        }
    }

    @Volatile private var direct: RealtimeSession? = null

    /** Prueba directa: la radio habla con OpenAI en tiempo real con una llave temporal del servidor. */
    fun startDirect() {
        val b = backend
        if (active || b == null) return
        active = true
        exec.execute {
            duck.request()
            try {
                set(RoxyState.THINKING)
                val key = try { b.realtimeKey(contextProvider()) } catch (e: Exception) {
                    val p = ServerProblem.describe(e)
                    set(if (p.offline) RoxyState.OFFLINE else RoxyState.REST)
                    ui.post { listener.onRoxyText(p.message) }
                    tts.speakBlocking(p.message)
                    return@execute
                }
                if (!active) return@execute
                val s = RealtimeSession(key, { st -> set(st) }, { t -> ui.post { listener.onUserText(t) } }, { t -> ui.post { listener.onRoxyText(t) } })
                direct = s
                s.run()
                direct = null
                if (s.didFail && active) {
                    val m = "Se cortó la conversación directa. Intenta otra vez."
                    ui.post { listener.onRoxyText(m) }
                    tts.speakBlocking(m)
                }
            } finally { finish() }
        }
    }

    /** Corta lo que Roxy está diciendo; la conversación sigue y vuelve a escucharte. */
    fun interrupt() { player.stop(); tts.stop() }

    /** Termina la conversación ya. */
    fun stop() { active = false; direct?.stop(); mic?.cancel(); player.stop(); tts.stop() }

    fun release() { stop(); exec.shutdown(); tts.shutdown() }

    private fun set(s: RoxyState) { state = s; ui.post { listener.onState(s) } }

    private fun speak(text: String) {
        set(RoxyState.SPEAKING)
        ui.post { listener.onRoxyText(text) }
        val audio = try { backend?.speak(text) } catch (_: Exception) { null }
        playOrFallback(audio, text)
    }

    private fun playOrFallback(audio: ByteArray?, text: String) {
        if (!active) return
        if (audio == null || !player.playBlocking(audio)) { if (active) tts.speakBlocking(text) }
    }

    private fun loop() {
        val b = backend ?: return
        var empty = 0
        while (active) {
            set(RoxyState.LISTENING)
            val m = Mic()
            mic = m
            val res = m.capture()
            mic = null
            if (!active) return
            if (res is MicResult.Error) { set(RoxyState.MIC_ERROR); return }
            if (res !is MicResult.Audio) { if (++empty >= 2) return else continue }

            set(RoxyState.THINKING)
            var failure: Exception? = null
            val turn = try { b.turn(res.wav, history.toList(), contextProvider()) } catch (e: Exception) { failure = e; null }
            if (!active) return
            if (turn == null) {
                // Sin reintentos: cada intento podría gastar. Se avisa la causa real con la voz local.
                val p = ServerProblem.describe(failure)
                set(if (p.offline) RoxyState.OFFLINE else RoxyState.REST)
                ui.post { listener.onRoxyText(p.message) }
                tts.speakBlocking(p.message)
                return
            }
            if (turn.user.isBlank()) { if (++empty >= 2) return else continue }
            empty = 0
            ui.post { listener.onUserText(turn.user) }

            if (LocalCommands.isRest(turn.user)) { speak("Hasta luego, aquí estaré."); return }

            history.add("user" to turn.user)
            history.add("assistant" to turn.reply)
            while (history.size > 12) history.removeAt(0)

            set(RoxyState.SPEAKING)
            ui.post { listener.onRoxyText(turn.reply) }
            playOrFallback(turn.audio, turn.reply)
            if (!active) return
            runAction(turn.action)
        }
    }

    /** Solo acciones de la lista blanca; cualquier otra cosa se ignora. */
    private fun runAction(action: String) {
        val parts = action.split(":", limit = 2)
        val kind = parts[0]
        val arg = parts.getOrNull(1) ?: ""
        when (kind) {
            "navigate" -> if (arg == "home" || arg == "work") ui.post { actions.navigate(arg) }
            "music" -> if (arg in MUSIC) ui.post { actions.music(arg) }
            "open" -> if (arg in APPS) ui.post { actions.open(arg) }
            "call" -> com.donpinol.car.ContactBook.sanitizeSpoken(arg).let { n -> if (n.isNotEmpty()) ui.post { actions.call(n) } }
            "saveplace" -> com.donpinol.car.ContactBook.sanitizeSpoken(arg).let { n -> if (n.isNotEmpty()) ui.post { actions.savePlace(n) } }
            "goto" -> com.donpinol.car.ContactBook.sanitizeSpoken(arg).let { n -> if (n.isNotEmpty()) ui.post { actions.goTo(n) } }
            "stop" -> active = false
        }
    }

    private fun finish() {
        duck.abandon()
        active = false
        val s = state
        if (s == RoxyState.OFFLINE || s == RoxyState.MIC_ERROR) ui.postDelayed({ if (!active) set(RoxyState.REST) }, 4000)
        else set(RoxyState.REST)
    }

    companion object {
        private val MUSIC = setOf("play", "pause", "next", "prev")
        private val APPS = setOf("radio", "phone", "maps", "music")
    }
}
