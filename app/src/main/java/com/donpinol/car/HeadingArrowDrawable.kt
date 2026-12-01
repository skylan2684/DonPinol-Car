package com.donpinol.car

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable

/**
 * Flecha naranja de alto contraste: la punta (arriba) marca el rumbo.
 * Con el mapa girado segun el rumbo, la flecha siempre apunta hacia arriba de la pantalla.
 */
class HeadingArrowDrawable(
    private val sizePx: Int,
    private val fillColor: Int,
    private val outlinePx: Float
) : Drawable() {
    private val path = Path()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = fillColor }
    private val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = 0xFF101820.toInt(); strokeJoin = Paint.Join.ROUND
        strokeWidth = outlinePx * 2.6f
    }
    private val white = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = 0xFFFFFFFF.toInt(); strokeJoin = Paint.Join.ROUND
        strokeWidth = outlinePx * 1.4f
    }

    override fun getIntrinsicWidth() = sizePx
    override fun getIntrinsicHeight() = sizePx

    override fun draw(canvas: Canvas) {
        val b = bounds
        val pad = outlinePx * 1.6f
        val w = b.width() - 2 * pad
        val h = b.height() - 2 * pad
        val x0 = b.left + pad
        val y0 = b.top + pad
        path.reset()
        path.moveTo(x0 + w * 0.50f, y0)               // punta (rumbo)
        path.lineTo(x0 + w * 0.90f, y0 + h)           // esquina derecha
        path.lineTo(x0 + w * 0.50f, y0 + h * 0.72f)   // muesca de la cola
        path.lineTo(x0 + w * 0.10f, y0 + h)           // esquina izquierda
        path.close()
        canvas.drawPath(path, dark)
        canvas.drawPath(path, white)
        canvas.drawPath(path, fill)
    }

    override fun setAlpha(alpha: Int) { fill.alpha = alpha; white.alpha = alpha; dark.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { fill.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
