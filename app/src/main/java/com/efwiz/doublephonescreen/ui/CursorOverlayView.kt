package com.efwiz.doublephonescreen.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View

/**
 * PointerCapture hides Android's hardware cursor. This overlay draws a
 * replacement while the server owns relative mouse movement.
 */
class CursorOverlayView(context: Context) : View(context) {
    private var cursorX = 0f
    private var cursorY = 0f
    private val path = Path()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 2f * resources.displayMetrics.density
    }

    init {
        isClickable = false
        isFocusable = false
        visibility = View.GONE
    }

    fun setCursor(visible: Boolean, x: Float = 0f, y: Float = 0f) {
        cursorX = x.coerceIn(0f, width.toFloat().coerceAtLeast(0f))
        cursorY = y.coerceIn(0f, height.toFloat().coerceAtLeast(0f))
        visibility = if (visible) View.VISIBLE else View.GONE
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (visibility != View.VISIBLE) return
        val d = resources.displayMetrics.density
        val size = 22f * d
        path.reset()
        path.moveTo(cursorX, cursorY)
        path.lineTo(cursorX, cursorY + size)
        path.lineTo(cursorX + size * 0.28f, cursorY + size * 0.72f)
        path.lineTo(cursorX + size * 0.48f, cursorY + size * 1.12f)
        path.lineTo(cursorX + size * 0.67f, cursorY + size * 1.02f)
        path.lineTo(cursorX + size * 0.48f, cursorY + size * 0.63f)
        path.lineTo(cursorX + size * 0.9f, cursorY + size * 0.63f)
        path.close()
        canvas.drawPath(path, fill)
        canvas.drawPath(path, stroke)
    }
}
