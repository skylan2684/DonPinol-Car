package com.donpinol.car

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs
import kotlin.math.sin

/** Onda de voz decorativa (quieta, sin gastar batería ni CPU de la radio). */
class OndaView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    private val d = resources.displayMetrics.density
    private val on = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2FE0D0.toInt(); strokeCap = Paint.Cap.ROUND }
    private val off = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF245A56.toInt(); strokeCap = Paint.Cap.ROUND }

    override fun onDraw(c: Canvas) {
        val n = 36
        val gap = width / n.toFloat()
        val mid = height / 2f
        on.strokeWidth = maxOf(2f, gap * 0.45f); off.strokeWidth = on.strokeWidth
        for (i in 0 until n) {
            val a = (0.18f + 0.82f * abs(sin(i * 0.55f)) * (0.4f + 0.6f * abs(sin(i * 0.13f)))) * (mid - 2 * d)
            val x = gap * (i + 0.5f)
            c.drawLine(x, mid - a, x, mid + a, if (i in 8..27) on else off)
        }
    }
}
