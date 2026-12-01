package com.donpinol.car

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Futuristic native gauge. The number is real GPS speed; only the arc is limited to its scale. */
class GaugeView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {
    private val start = 135f
    private val sweep = 270f
    private val maxSpeed = 200f
    private var shown = 0f
    private var target = 0f
    private var animator: ValueAnimator? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val digits = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F3F8FF")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
    }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#9DB5B3")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    var noSignal = true
        set(value) {
            field = value
            contentDescription = if (value) "Velocidad GPS no disponible" else "Velocidad GPS"
            invalidate()
        }

    fun setSpeed(kmh: Float) {
        val next = if (kmh.isFinite()) kmh.coerceAtLeast(0f) else 0f
        if (next == target) return
        target = next
        animator?.cancel()
        animator = ValueAnimator.ofFloat(shown, next).apply {
            duration = 350
            addUpdateListener {
                shown = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        shown = target
        super.onDetachedFromWindow()
    }

    private fun stroke(color: String, width: Float) {
        p.style = Paint.Style.STROKE
        p.color = Color.parseColor(color)
        p.strokeWidth = width
        p.strokeCap = Paint.Cap.BUTT
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val r = min(w * .43f, h * .48f)
        if (r <= 2f) return
        val cx = w * .5f
        val cy = h * .54f
        rect.set(cx-r, cy-r, cx+r, cy+r)
        stroke("#34474F", r*.10f)
        p.strokeCap = Paint.Cap.ROUND
        canvas.drawArc(rect, start, sweep, false, p)

        val amount = if (noSignal) 0f else (shown/maxSpeed).coerceIn(0f,1f)
        if (amount > 0f) {
            val active = sweep*amount
            stroke("#39EBDB", r*.10f)
            p.strokeCap = Paint.Cap.ROUND
            canvas.drawArc(rect, start, active, false, p)
        }

        for (i in 0..20) {
            val a = Math.toRadians((start+sweep*i/20f).toDouble())
            val x = cos(a).toFloat()
            val y = sin(a).toFloat()
            val inner = if(i%5==0) r*.73f else r*.82f
            stroke(if(i/20f<=amount && !noSignal) "#68F5E9" else "#587078", if(i%5==0) r*.013f else r*.007f)
            canvas.drawLine(cx+x*inner,cy+y*inner,cx+x*r*.88f,cy+y*r*.88f,p)
        }
        digits.textSize = r*.80f
        val number = if(noSignal) "--" else Math.round(target).toString()
        canvas.drawText(number,cx,cy+r*.055f,digits)
        label.textSize = r*.18f
        canvas.drawText("km/h",cx,cy+r*.34f,label)
    }
}
