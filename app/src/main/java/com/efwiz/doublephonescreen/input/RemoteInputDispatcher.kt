package com.efwiz.doublephonescreen.input

import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.webkit.WebView
import com.efwiz.doublephonescreen.network.RemoteInput

/**
 * Converts normalized coordinates from the remote half into events in the
 * one, full-height WebView. Gesture down-times are kept across MOVE events;
 * using a new down-time for every event breaks Chromium's scroll recognizer.
 */
object RemoteInputDispatcher {
    private var touchDownTime = 0L
    private var mouseDownTime = 0L

    fun dispatch(
        input: RemoteInput,
        webView: WebView,
        targetHalfOffset: Int,
        halfHeight: Int
    ) {
        val width = webView.width.coerceAtLeast(1)
        when (input) {
            is RemoteInput.Touch -> dispatchTouch(input, webView, width, targetHalfOffset, halfHeight)
            is RemoteInput.Key -> {
                val now = SystemClock.uptimeMillis()
                webView.dispatchKeyEvent(
                    KeyEvent(now, now, input.action, input.keyCode, input.repeatCount, input.metaState)
                )
            }
            is RemoteInput.Pointer -> dispatchPointer(input, webView, width, targetHalfOffset, halfHeight)
        }
    }

    private fun dispatchTouch(
        input: RemoteInput.Touch,
        webView: WebView,
        width: Int,
        halfOffset: Int,
        halfHeight: Int
    ) {
        val now = SystemClock.uptimeMillis()
        if (input.action == MotionEvent.ACTION_DOWN) touchDownTime = now
        val downTime = touchDownTime.takeIf { it != 0L } ?: now
        val x = input.x.coerceIn(0f, 1f) * width
        val y = halfOffset + input.y.coerceIn(0f, 1f) * halfHeight

        val event = MotionEvent.obtain(downTime, now, input.action, x, y, input.metaState)
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        try {
            webView.dispatchTouchEvent(event)
        } finally {
            event.recycle()
        }

        if (input.action == MotionEvent.ACTION_UP || input.action == MotionEvent.ACTION_CANCEL) {
            touchDownTime = 0L
        }
    }

    private fun dispatchPointer(
        input: RemoteInput.Pointer,
        webView: WebView,
        width: Int,
        halfOffset: Int,
        halfHeight: Int
    ) {
        val now = SystemClock.uptimeMillis()
        var action = input.action

        // Android reports mouse button changes separately from pointer movement.
        // Chromium/WebView expects a normal down/up pair with the button state.
        when (action) {
            MotionEvent.ACTION_BUTTON_PRESS -> {
                action = MotionEvent.ACTION_DOWN
                mouseDownTime = now
            }
            MotionEvent.ACTION_BUTTON_RELEASE -> action = MotionEvent.ACTION_UP
            MotionEvent.ACTION_DOWN -> mouseDownTime = now
            MotionEvent.ACTION_MOVE -> {
                if (input.buttonState == 0) action = MotionEvent.ACTION_HOVER_MOVE
            }
        }

        val downTime = mouseDownTime.takeIf { it != 0L } ?: now
        val x = input.x.coerceIn(0f, 1f) * width
        val y = halfOffset + input.y.coerceIn(0f, 1f) * halfHeight
        val properties = MotionEvent.PointerProperties().apply {
            id = 0
            toolType = MotionEvent.TOOL_TYPE_MOUSE
        }
        val coordinates = MotionEvent.PointerCoords().apply {
            this.x = x
            this.y = y
            pressure = if (input.buttonState == 0) 0f else 1f
            size = 1f
            setAxisValue(MotionEvent.AXIS_HSCROLL, input.horizontalScroll)
            setAxisValue(MotionEvent.AXIS_VSCROLL, input.verticalScroll)
        }
        val event = MotionEvent.obtain(
            downTime,
            now,
            action,
            1,
            arrayOf(properties),
            arrayOf(coordinates),
            input.metaState,
            input.buttonState,
            1f,
            1f,
            0,
            0,
            InputDevice.SOURCE_MOUSE,
            0
        )

        try {
            when (action) {
                MotionEvent.ACTION_HOVER_MOVE,
                MotionEvent.ACTION_HOVER_ENTER,
                MotionEvent.ACTION_HOVER_EXIT,
                MotionEvent.ACTION_SCROLL -> webView.dispatchGenericMotionEvent(event)
                else -> webView.dispatchTouchEvent(event)
            }
        } finally {
            event.recycle()
        }

        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            mouseDownTime = 0L
        }
    }
}
