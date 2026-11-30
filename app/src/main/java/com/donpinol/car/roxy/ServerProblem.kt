package com.donpinol.car.roxy

/** Traduce un fallo del servidor de Roxy a lo que se le dice a Pinol (sin tecnicismos y sin reintentar). */
object ServerProblem {
    class Described(val offline: Boolean, val message: String)

    fun describe(e: Exception?): Described = when {
        e is RoxyHttpException && e.code == 429 ->
            Described(false, "Hoy ya usé todas mis respuestas. Mañana seguimos.")
        e is RoxyHttpException && e.code == 401 ->
            Described(false, "Mi conexión ya no es válida. Toca mi panel para emparejarme otra vez.")
        e is RoxyHttpException && e.code == 403 ->
            Described(false, "Mi servidor no me dejó entrar. Avísale a Sol.")
        e is RoxyHttpException && e.code in 500..599 ->
            Described(false, "Mi servidor todavía no está listo.")
        e is RoxyHttpException ->
            Described(false, "Algo falló con mi servidor.")
        else -> Described(true, "No tengo conexión con mi servidor.")
    }
}
