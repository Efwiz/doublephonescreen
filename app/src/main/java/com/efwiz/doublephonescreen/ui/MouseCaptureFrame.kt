package com.efwiz.doublephonescreen.ui

import android.content.Context
import android.view.MotionEvent
import android.widget.FrameLayout

class MouseCaptureFrame(context: Context) : FrameLayout(context) {
    var capturedPointerHandler: ((MotionEvent) -> Boolean)? = null
    var pointerCaptureChanged: ((Boolean) -> Unit)? = null

    override fun onCapturedPointerEvent(event: MotionEvent): Boolean {
        return capturedPointerHandler?.invoke(event) ?: super.onCapturedPointerEvent(event)
    }

    override fun onPointerCaptureChange(hasCapture: Boolean) {
        super.onPointerCaptureChange(hasCapture)
        pointerCaptureChanged?.invoke(hasCapture)
    }
}
