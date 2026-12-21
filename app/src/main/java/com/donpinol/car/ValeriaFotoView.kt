package com.donpinol.car

import android.content.Context
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView

/** Foto oficial de Valeria en círculo, con aro turquesa y punto verde (lista) o gris (no instalada). */
class ValeriaFotoView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : ImageView(ctx, attrs) {
    private val d = resources.displayMetrics.density
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3 * d; color = 0xFF2FE0D0.toInt() }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3CDC78.toInt() }
    private val dotEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3 * d; color = 0xFF101D22.toInt() }
    var ready = true
        set(v) { field = v; dot.color = if (v) 0xFF3CDC78.toInt() else 0xFF5B7285.toInt(); alpha = if (v) 1f else 0.55f; invalidate() }

    init {
        scaleType = ScaleType.CENTER_CROP
        val pad = (5 * d).toInt()
        setPadding(pad, pad, pad, pad)
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) { o.setOval(0, 0, v.width, v.height) }
        }
        clipToOutline = false
    }

    override fun onMeasure(w: Int, h: Int) {
        super.onMeasure(w, h)
        val s = minOf(measuredWidth, measuredHeight)
        setMeasuredDimension(s, s)
    }

    override fun onDraw(c: Canvas) {
        val r = width / 2f
        val save = c.save()
        val path = android.graphics.Path().apply { addCircle(r, r, r - 5 * d, android.graphics.Path.Direction.CW) }
        c.clipPath(path)
        super.onDraw(c)
        c.restoreToCount(save)
        c.drawCircle(r, r, r - 2 * d, ring)
        val dr = 7 * d
        val cx = width - dr - 3 * d; val cy = height - dr - 3 * d
        c.drawCircle(cx, cy, dr, dot); c.drawCircle(cx, cy, dr, dotEdge)
    }
}
