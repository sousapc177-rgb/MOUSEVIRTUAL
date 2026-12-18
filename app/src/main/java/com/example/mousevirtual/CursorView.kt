package com.example.mousevirtual

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View

class CursorView(context: Context) : View(context) {

    private val density = context.resources.displayMetrics.density
    private val scale = density * 1.2f
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.BLACK
        strokeWidth = 1.6f
    }
    private val arrow = Path().apply {
        moveTo(0f, 0f)
        lineTo(0f, 24f)
        lineTo(6f, 18f)
        lineTo(11f, 29f)
        lineTo(15f, 27f)
        lineTo(10f, 17f)
        lineTo(18f, 17f)
        close()
    }

    var holding: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension((20 * scale).toInt(), (31 * scale).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        fill.color = if (holding) Color.RED else Color.WHITE
        canvas.save()
        canvas.scale(scale, scale)
        canvas.drawPath(arrow, fill)
        canvas.drawPath(arrow, stroke)
        canvas.restore()
    }
}
