package com.donpinol.car

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import com.donpinol.car.roxy.RoxyState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Retrato circular de Roxy (imagen aprobada, res/drawable-nodpi/roxy_portrait.png) con anillo de estado:
 * reposo (anillo fijo), escuchando (anillos que laten), pensando (puntos orbitando),
 * hablando (anillos rápidos), apagada / sin conexión / sin micrófono (atenuada).
 */
class RoxyPortraitView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyle: Int = 0
) : View(context, attrs, defStyle) {

    private var state = RoxyState.REST
    private var on = true
    private var t = 0f
    private var animator: ValueAnimator? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect = RectF()
    private val bmp: Bitmap? = BitmapFactory.decodeResource(resources, R.drawable.roxy_portrait)
    private val gray = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0.15f) })

    fun setRoxyState(s: RoxyState, enabled: Boolean = true) {
        state = s; on = enabled; invalidate()
    }

    private fun dim() = !on || state == RoxyState.OFFLINE || state == RoxyState.MIC_ERROR

    private fun accent(): Int {
        if (!on) return Color.parseColor("#5B7285")
        return when (state) {
            RoxyState.REST -> Color.parseColor("#2FE0D0")
            RoxyState.LISTENING -> Color.parseColor("#2BE38A")
            RoxyState.THINKING -> Color.parseColor("#FFC857")
            RoxyState.SPEAKING -> Color.parseColor("#2FE0D0")
            RoxyState.OFFLINE, RoxyState.MIC_ERROR -> Color.parseColor("#FF5C5C")
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animator = ValueAnimator.ofFloat(0f, 1000f).apply {
            duration = 1_000_000L
            interpolator = LinearInterpolator()
            addUpdateListener { t = it.animatedFraction * 1000f; invalidate() }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel(); animator = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        if (w < 8f || h < 8f) return
        val cx = w / 2f; val cy = h / 2f
        val r = min(w, h) / 2f
        val acc = accent()
        val face = r * 0.84f

        // Anillos que laten
        if (!dim() && (state == RoxyState.LISTENING || state == RoxyState.SPEAKING)) {
            val speed = if (state == RoxyState.LISTENING) 0.7f else 1.2f
            p.style = Paint.Style.STROKE; p.colorFilter = null
            for (i in 0..1) {
                val ph = (t * speed + i * 0.5f) % 1f
                p.color = acc; p.alpha = ((1f - ph) * 150).toInt(); p.strokeWidth = r * 0.04f
                c.drawCircle(cx, cy, face + (r - face) * ph, p)
            }
        }
        // Retrato
        val b = bmp
        if (b != null) {
            p.alpha = 255; p.style = Paint.Style.FILL
            p.colorFilter = if (dim()) gray else null
            rect.set(cx - face, cy - face, cx + face, cy + face)
            c.drawBitmap(b, null, rect, p)
            p.colorFilter = null
        }
        // Anillo de estado
        p.style = Paint.Style.STROKE; p.color = acc; p.alpha = if (dim()) 120 else 255
        p.strokeWidth = r * 0.06f
        c.drawCircle(cx, cy, face, p)
        p.alpha = 255

        if (state == RoxyState.THINKING && !dim()) {
            p.style = Paint.Style.FILL; p.color = acc
            for (i in 0..2) {
                val a = t * 3.2f + i * (2f * PI.toFloat() / 3f)
                c.drawCircle(cx + cos(a) * face * 1.0f, cy + sin(a) * face * 1.0f, r * 0.055f, p)
            }
        }
    }
}
