package com.donpinol.car.roxy

import java.text.Normalizer

/** Comandos que se entienden en el teléfono, sin gastar IA. */
object LocalCommands {
    private val REST = Regex("\\bdescansa\\b")

    fun normalize(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    /** «Roxy, descansa». No confunde con «descansar». */
    fun isRest(text: String): Boolean = REST.containsMatchIn(normalize(text))
}
