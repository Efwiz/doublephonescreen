package com.efwiz.doublephonescreen.ui

import android.content.Context
import android.view.MotionEvent
import android.widget.FrameLayout

class MouseCaptureFrame(context: Context) : FrameLayout(context) {
    var capturedPointerHandler: ((MotionEvent) -> Boolean)? = null

    override fun onCapturedPointerEvent(event: MotionEvent): Boolean {
        return capturedPointerHandler?.invoke(event) ?: super.onCapturedPointerEvent(event)
    }
}
