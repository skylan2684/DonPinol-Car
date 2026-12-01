package com.donpinol.car

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import com.donpinol.car.roxy.RoxyState
import kotlin.math.abs
import kotlin.math.sin

/** Onda de estado: puntos en reposo, barras animadas al escuchar / hablar, ondulación lenta al pensar. */
class RoxyWaveView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {
    private var state = RoxyState.REST
    private var on = true
    private var t = 0f
    private var animator: ValueAnimator? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

    fun setRoxyState(s: RoxyState, enabled: Boolean = true) { state = s; on = enabled; invalidate() }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animator = ValueAnimator.ofFloat(0f, 1000f).apply {
            duration = 1_000_000L; interpolator = LinearInterpolator()
            addUpdateListener { t = it.animatedFraction * 1000f; invalidate() }
            start()
        }
    }
    override fun onDetachedFromWindow() { animator?.cancel(); animator = null; super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        if (w < 8f || h < 4f) return
        val n = 31
        val step = w / n
        val active = on && (state == RoxyState.LISTENING || state == RoxyState.SPEAKING)
        val thinking = on && state == RoxyState.THINKING
        p.color = if (!on) Color.parseColor("#5B7285") else if (state == RoxyState.LISTENING) Color.parseColor("#2BE38A") else Color.parseColor("#2FE0D0")
        p.strokeWidth = step * 0.38f
        for (i in 0 until n) {
            val x = step * (i + 0.5f)
            val env = 1f - abs(i - n / 2f) / (n / 2f) // más alta al centro
            val amp = when {
                active -> 0.15f + 0.85f * abs(sin(t * 6f + i * 0.9f)) * (0.35f + 0.65f * env)
                thinking -> 0.12f + 0.25f * (0.5f + 0.5f * sin(t * 2.5f + i * 0.4f)) * env
                else -> 0.04f
            }
            val half = (h / 2f) * amp
            p.alpha = if (active || thinking) 255 else 150
            c.drawLine(x, h / 2f - half, x, h / 2f + half + 0.1f, p)
        }
    }
}
