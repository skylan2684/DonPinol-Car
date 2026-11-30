package com.donpinol.car

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import com.donpinol.car.roxy.RoxyState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Avatar femenino original de Roxy, dibujado con Canvas (sin imágenes externas).
 * Estados: reposo (respira y parpadea), escuchando (anillo que late), pensando (puntos orbitando),
 * hablando (boca y ondas), sin conexión / sin micrófono (apagada).
 */
class RoxyPortraitView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyle: Int = 0
) : View(context, attrs, defStyle) {

    private var state = RoxyState.REST
    private var enabledRoxy = true
    private var t = 0f // segundos
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()
    private var animator: ValueAnimator? = null

    private val teal = Color.parseColor("#2FE0D0")
    private val skin = Color.parseColor("#E8B592")
    private val skinShade = Color.parseColor("#D39A78")
    private val hair = Color.parseColor("#1B2428")
    private val hairLight = Color.parseColor("#2E4A4C")

    fun setRoxyState(s: RoxyState, on: Boolean = true) {
        state = s
        enabledRoxy = on
        invalidate()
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

    private fun accent(): Int {
        if (!enabledRoxy) return Color.parseColor("#5B7285")
        return when (state) {
            RoxyState.REST -> teal
            RoxyState.LISTENING -> Color.parseColor("#2BE38A")
            RoxyState.THINKING -> Color.parseColor("#FFC857")
            RoxyState.SPEAKING -> Color.parseColor("#FF9B32")
            RoxyState.OFFLINE, RoxyState.MIC_ERROR -> Color.parseColor("#FF5C5C")
        }
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        if (w < 8f || h < 8f) return
        val r = min(w * 0.5f, h * 0.5f)
        val cx = w / 2f
        val breath = 1f + 0.012f * sin(t * 1.6f)
        val cy = h / 2f + 0.012f * r * sin(t * 1.6f)
        val dim = !enabledRoxy || state == RoxyState.OFFLINE || state == RoxyState.MIC_ERROR
        val acc = accent()

        // Halo / anillos según estado
        p.style = Paint.Style.STROKE
        p.strokeWidth = r * 0.035f
        p.color = acc; p.alpha = if (dim) 70 else 150
        c.drawCircle(cx, cy, r * 0.94f, p)
        if (!dim && (state == RoxyState.LISTENING || state == RoxyState.SPEAKING)) {
            val speed = if (state == RoxyState.LISTENING) 1.4f else 2.4f
            for (i in 0..1) {
                val ph = ((t * speed * 0.5f) + i * 0.5f) % 1f
                p.alpha = ((1f - ph) * 140).toInt()
                p.strokeWidth = r * 0.03f
                c.drawCircle(cx, cy, r * (0.80f + 0.20f * ph), p)
            }
        }
        p.alpha = 255

        c.save()
        c.scale(breath, breath, cx, cy)
        val fr = r * 0.80f // radio de referencia de la figura

        // Cabello atrás
        p.style = Paint.Style.FILL
        p.color = hair
        rect.set(cx - fr * 0.62f, cy - fr * 0.78f, cx + fr * 0.62f, cy + fr * 0.30f)
        c.drawRoundRect(rect, fr * 0.6f, fr * 0.6f, p)
        path.reset()
        path.moveTo(cx - fr * 0.62f, cy - fr * 0.10f)
        path.quadTo(cx - fr * 0.78f, cy + fr * 0.75f, cx - fr * 0.40f, cy + fr * 0.95f)
        path.lineTo(cx - fr * 0.30f, cy + fr * 0.20f)
        path.close()
        c.drawPath(path, p)
        path.reset()
        path.moveTo(cx + fr * 0.62f, cy - fr * 0.10f)
        path.quadTo(cx + fr * 0.78f, cy + fr * 0.75f, cx + fr * 0.40f, cy + fr * 0.95f)
        path.lineTo(cx + fr * 0.30f, cy + fr * 0.20f)
        path.close()
        c.drawPath(path, p)

        // Cuello y hombros
        p.color = skinShade
        rect.set(cx - fr * 0.14f, cy + fr * 0.30f, cx + fr * 0.14f, cy + fr * 0.62f)
        c.drawRect(rect, p)
        p.color = if (dim) Color.parseColor("#2A3438") else Color.parseColor("#17363A")
        path.reset()
        path.moveTo(cx - fr * 0.78f, cy + fr * 1.0f)
        path.quadTo(cx - fr * 0.70f, cy + fr * 0.58f, cx, cy + fr * 0.56f)
        path.quadTo(cx + fr * 0.70f, cy + fr * 0.58f, cx + fr * 0.78f, cy + fr * 1.0f)
        path.close()
        c.drawPath(path, p)
        p.color = acc; p.alpha = 200; p.style = Paint.Style.STROKE; p.strokeWidth = fr * 0.02f
        c.drawPath(path, p)
        p.alpha = 255; p.style = Paint.Style.FILL

        // Cara
        p.color = skin
        rect.set(cx - fr * 0.40f, cy - fr * 0.52f, cx + fr * 0.40f, cy + fr * 0.46f)
        c.drawOval(rect, p)
        // Mejillas
        p.color = Color.parseColor("#E39A86"); p.alpha = 70
        c.drawCircle(cx - fr * 0.26f, cy + fr * 0.14f, fr * 0.09f, p)
        c.drawCircle(cx + fr * 0.26f, cy + fr * 0.14f, fr * 0.09f, p)
        p.alpha = 255

        // Flequillo
        p.color = hair
        path.reset()
        path.moveTo(cx - fr * 0.46f, cy - fr * 0.10f)
        path.quadTo(cx - fr * 0.50f, cy - fr * 0.74f, cx, cy - fr * 0.70f)
        path.quadTo(cx + fr * 0.50f, cy - fr * 0.74f, cx + fr * 0.46f, cy - fr * 0.10f)
        path.quadTo(cx + fr * 0.30f, cy - fr * 0.40f, cx + fr * 0.05f, cy - fr * 0.40f)
        path.quadTo(cx - fr * 0.25f, cy - fr * 0.42f, cx - fr * 0.46f, cy - fr * 0.10f)
        path.close()
        c.drawPath(path, p)
        p.color = hairLight; p.style = Paint.Style.STROKE; p.strokeWidth = fr * 0.025f
        path.reset()
        path.moveTo(cx - fr * 0.30f, cy - fr * 0.58f)
        path.quadTo(cx - fr * 0.05f, cy - fr * 0.66f, cx + fr * 0.22f, cy - fr * 0.58f)
        c.drawPath(path, p)
        p.style = Paint.Style.FILL

        // Ojos (parpadeo cada ~4 s; cerrados si está apagada)
        val blinkPhase = (t % 4f)
        val blink = if (blinkPhase > 3.82f) abs(blinkPhase - 3.91f) / 0.09f else 1f
        val open = if (dim && !enabledRoxy) 0.15f else blink.coerceIn(0.05f, 1f)
        val eyeY = cy - fr * 0.04f
        for (sx in floatArrayOf(-1f, 1f)) {
            val ex = cx + sx * fr * 0.17f
            p.color = Color.WHITE
            rect.set(ex - fr * 0.085f, eyeY - fr * 0.055f * open, ex + fr * 0.085f, eyeY + fr * 0.055f * open)
            c.drawOval(rect, p)
            p.color = acc
            c.drawCircle(ex + lookX() * fr * 0.02f, eyeY, fr * 0.04f * max(open, 0.3f), p)
            p.color = hair; p.style = Paint.Style.STROKE; p.strokeWidth = fr * 0.022f
            c.drawLine(ex - fr * 0.10f, eyeY - fr * 0.07f * open - fr * 0.015f, ex + fr * 0.10f, eyeY - fr * 0.07f * open - fr * 0.015f, p)
            p.style = Paint.Style.FILL
        }
        // Cejas
        p.color = hair; p.style = Paint.Style.STROKE; p.strokeWidth = fr * 0.025f
        val browLift = if (state == RoxyState.THINKING) fr * 0.03f else 0f
        c.drawLine(cx - fr * 0.26f, cy - fr * 0.16f - browLift, cx - fr * 0.09f, cy - fr * 0.18f - browLift, p)
        c.drawLine(cx + fr * 0.09f, cy - fr * 0.18f - browLift, cx + fr * 0.26f, cy - fr * 0.16f - browLift, p)
        p.style = Paint.Style.FILL

        // Nariz
        p.color = skinShade; p.style = Paint.Style.STROKE; p.strokeWidth = fr * 0.018f
        c.drawLine(cx, cy + fr * 0.0f, cx - fr * 0.02f, cy + fr * 0.12f, p)
        p.style = Paint.Style.FILL

        // Boca
        val mouthY = cy + fr * 0.27f
        val talk = if (state == RoxyState.SPEAKING && !dim)
            (0.35f + 0.65f * abs(sin(t * 11f) * cos(t * 4.3f))) else 0f
        p.color = Color.parseColor("#B8505A")
        if (talk > 0.05f) {
            rect.set(cx - fr * 0.085f, mouthY - fr * 0.02f, cx + fr * 0.085f, mouthY + fr * 0.075f * talk + fr * 0.02f)
            c.drawOval(rect, p)
            p.color = Color.parseColor("#5A1F27")
            rect.inset(fr * 0.02f, fr * 0.012f)
            c.drawOval(rect, p)
        } else {
            val smile = if (dim) 0f else fr * 0.025f
            p.style = Paint.Style.STROKE; p.strokeWidth = fr * 0.03f; p.strokeCap = Paint.Cap.ROUND
            path.reset()
            path.moveTo(cx - fr * 0.09f, mouthY)
            path.quadTo(cx, mouthY + smile * 2f, cx + fr * 0.09f, mouthY)
            c.drawPath(path, p)
            p.strokeCap = Paint.Cap.BUTT; p.style = Paint.Style.FILL
        }

        // Audífono / diadema turquesa
        p.color = acc; p.style = Paint.Style.STROKE; p.strokeWidth = fr * 0.03f
        rect.set(cx - fr * 0.50f, cy - fr * 0.64f, cx + fr * 0.50f, cy + fr * 0.30f)
        c.drawArc(rect, 200f, 140f, false, p)
        p.style = Paint.Style.FILL
        c.drawCircle(cx - fr * 0.49f, cy - fr * 0.02f, fr * 0.05f, p)
        c.drawCircle(cx + fr * 0.49f, cy - fr * 0.02f, fr * 0.05f, p)
        c.restore()

        // Pensando: tres puntos orbitando arriba
        if (state == RoxyState.THINKING && !dim) {
            p.color = acc
            for (i in 0..2) {
                val a = t * 3.2f + i * (2f * PI.toFloat() / 3f)
                val px = cx + cos(a) * r * 0.16f
                val py = cy - r * 0.92f + sin(a) * r * 0.05f
                p.alpha = (140 + 100 * ((sin(a) + 1f) / 2f)).toInt()
                c.drawCircle(px, py, r * 0.04f, p)
            }
            p.alpha = 255
        }
    }

    private fun lookX(): Float = when (state) {
        RoxyState.THINKING -> sin(t * 1.2f)
        RoxyState.LISTENING -> 0f
        else -> 0.4f * sin(t * 0.5f)
    }
}
