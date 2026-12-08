package com.efwiz.doublephonescreen.input

import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.webkit.WebView
import com.efwiz.doublephonescreen.network.RemoteInput

object RemoteInputDispatcher {

    fun dispatch(
        input: RemoteInput,
        webView: WebView,
        remoteHalfOffset: Int,
        halfHeight: Int
    ) {
        val width = webView.width.coerceAtLeast(1)
        when (input) {
            is RemoteInput.Touch -> {
                val x = input.x.coerceIn(0f, 1f) * width
                val y = remoteHalfOffset + input.y.coerceIn(0f, 1f) * halfHeight
                val now = SystemClock.uptimeMillis()
                val event = MotionEvent.obtain(now, now, input.action, x, y, input.metaState)
                event.source = InputDevice.SOURCE_TOUCHSCREEN
                webView.dispatchTouchEvent(event)
                event.recycle()
            }

            is RemoteInput.Key -> {
                val now = SystemClock.uptimeMillis()
                val event = KeyEvent(now, now, input.action, input.keyCode, input.repeatCount, input.metaState)
                webView.dispatchKeyEvent(event)
            }

            is RemoteInput.Pointer -> {
                val x = input.x.coerceIn(0f, 1f) * width
                val y = remoteHalfOffset + input.y.coerceIn(0f, 1f) * halfHeight
                val properties = MotionEvent.PointerProperties().apply {
                    id = 0
                    toolType = MotionEvent.TOOL_TYPE_MOUSE
                }
                val coordinates = MotionEvent.PointerCoords().apply {
                    this.x = x
                    this.y = y
                    pressure = 1f
                    size = 1f
                    setAxisValue(MotionEvent.AXIS_HSCROLL, input.horizontalScroll)
                    setAxisValue(MotionEvent.AXIS_VSCROLL, input.verticalScroll)
                }
                val now = SystemClock.uptimeMillis()
                val event = MotionEvent.obtain(
                    now,
                    now,
                    input.action,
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
                webView.dispatchGenericMotionEvent(event)
                if (input.action == MotionEvent.ACTION_DOWN || input.action == MotionEvent.ACTION_UP) {
                    webView.dispatchTouchEvent(event)
                }
                event.recycle()
            }
        }
    }
}
