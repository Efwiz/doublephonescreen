package com.efwiz.doublephonescreen.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View

class StreamView(context: Context) : View(context) {

    var onTouch: ((Int, Float, Float, Int) -> Unit)? = null
    var onPointer: ((MotionEvent) -> Unit)? = null

    private var frame: Bitmap? = null
    private var cursorVisible = false
    private var cursorX = 0f
    private var cursorY = 0f

    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val cursorFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val cursorStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * resources.displayMetrics.density
    }
    private val cursorPath = Path()

    fun setFrame(bitmap: Bitmap) {
        val old = frame
        frame = bitmap
        if (old !== bitmap && old?.isRecycled == false) old.recycle()
        invalidate()
    }

    fun setCursor(visible: Boolean, x: Float, y: Float) {
        cursorVisible = visible
        cursorX = x.coerceIn(0f, 1f)
        cursorY = y.coerceIn(0f, 1f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.BLACK)
        frame?.takeUnless { it.isRecycled }?.let {
            // Both displays show slices of one WebView; FIT_XY keeps the seam aligned.
            canvas.drawBitmap(it, null, RectF(0f, 0f, width.toFloat(), height.toFloat()), imagePaint)
        }

        if (cursorVisible) {
            val x = cursorX * width
            val y = cursorY * height
            val size = 22f * resources.displayMetrics.density
            cursorPath.reset()
            cursorPath.moveTo(x, y)
            cursorPath.lineTo(x, y + size)
            cursorPath.lineTo(x + size * 0.28f, y + size * 0.72f)
            cursorPath.lineTo(x + size * 0.48f, y + size * 1.12f)
            cursorPath.lineTo(x + size * 0.67f, y + size * 1.02f)
            cursorPath.lineTo(x + size * 0.48f, y + size * 0.63f)
            cursorPath.lineTo(x + size * 0.9f, y + size * 0.63f)
            cursorPath.close()
            canvas.drawPath(cursorPath, cursorFill)
            canvas.drawPath(cursorPath, cursorStroke)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.source and InputDevice.SOURCE_MOUSE == InputDevice.SOURCE_MOUSE) {
            onPointer?.invoke(event)
            return true
        }

        // This build intentionally forwards one-finger scroll gestures. Extra
        // pointer transitions are ignored rather than corrupting the active drag.
        if (event.actionMasked == MotionEvent.ACTION_POINTER_DOWN ||
            event.actionMasked == MotionEvent.ACTION_POINTER_UP
        ) return true

        if (width > 0 && height > 0) {
            onTouch?.invoke(
                event.actionMasked,
                (event.x / width).coerceIn(0f, 1f),
                (event.y / height).coerceIn(0f, 1f),
                event.metaState
            )
        }
        return true
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.source and InputDevice.SOURCE_MOUSE == InputDevice.SOURCE_MOUSE) {
            onPointer?.invoke(event)
            return true
        }
        return super.dispatchGenericMotionEvent(event)
    }

    override fun onDetachedFromWindow() {
        frame?.takeUnless { it.isRecycled }?.recycle()
        frame = null
        super.onDetachedFromWindow()
    }
}
