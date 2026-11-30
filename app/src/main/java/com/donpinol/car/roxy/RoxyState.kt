package com.donpinol.car.roxy

/** Estados de Roxy que el frontend (avatar) debe mostrar. Contrato en docs/ROXY-CONTRATO.md. */
enum class RoxyState { REST, LISTENING, THINKING, SPEAKING, OFFLINE, MIC_ERROR }

/** Eventos hacia la pantalla. Siempre se llaman en el hilo principal. */
interface RoxyListener {
    fun onState(state: RoxyState)
    fun onUserText(text: String) {}
    fun onRoxyText(text: String) {}
}

/** Acciones que Roxy puede pedirle al launcher. Solo estas; todo lo demás se ignora. */
interface RoxyActions {
    /** place: "home" o "work". */
    fun navigate(place: String)
    /** cmd: "play", "pause", "next" o "prev". */
    fun music(cmd: String)
    /** app: "radio", "phone", "maps" o "music". */
    fun open(app: String)
    /** Nombre hablado de un contacto de Roxy (sin números ni símbolos). */
    fun call(name: String)
    /** Guarda la ubicación actual con ese nombre hablado. */
    fun savePlace(name: String)
    /** Lleva a un lugar guardado (ruta en el mapa). */
    fun goTo(name: String)
}
