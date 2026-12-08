package com.efwiz.doublephonescreen.stream

import android.graphics.Bitmap
import android.graphics.Canvas
import android.webkit.WebView
import kotlin.math.roundToInt

class WebViewFrameCapturer(
    private val maximumWidth: Int = 1280
) {
    fun capture(
        webView: WebView,
        halfHeight: Int,
        remoteHalfOffset: Int
    ): Bitmap? {
        val sourceWidth = webView.width
        val sourceHeight = webView.height
        if (
            sourceWidth <= 0 ||
            halfHeight <= 0 ||
            sourceHeight < halfHeight * 2 ||
            remoteHalfOffset !in 0..halfHeight
        ) return null

        val targetWidth = minOf(maximumWidth, sourceWidth).coerceAtLeast(1)
        val scale = targetWidth.toFloat() / sourceWidth.toFloat()
        val targetHeight = (halfHeight * scale).roundToInt().coerceAtLeast(1)
        val frame = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)

        return try {
            val canvas = Canvas(frame)
            val save = canvas.save()
            // The WebView is deliberately twice as tall as the viewport. Draw its
            // un-translated local coordinates and crop the remote slice from the
            // same full-height view that is visible on the server phone.
            canvas.scale(scale, scale)
            canvas.translate(0f, -remoteHalfOffset.toFloat())
            webView.draw(canvas)
            canvas.restoreToCount(save)
            frame
        } catch (_: Exception) {
            frame.recycle()
            null
        }
    }
}
