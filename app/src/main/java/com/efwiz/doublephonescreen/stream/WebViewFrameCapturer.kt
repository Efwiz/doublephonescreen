package com.efwiz.doublephonescreen.stream

import android.graphics.Bitmap
import android.graphics.Canvas
import android.webkit.WebView

class WebViewFrameCapturer(
    private val maximumWidth: Int = 1280
) {
    fun capture(
        webView: WebView,
        halfHeight: Int,
        remoteHalfOffset: Int
    ): Bitmap? {
        val sourceWidth = webView.width
        if (sourceWidth <= 0 || halfHeight <= 0 || webView.height < halfHeight * 2) return null

        val targetWidth = minOf(maximumWidth, sourceWidth).coerceAtLeast(1)
        val scale = targetWidth.toFloat() / sourceWidth.toFloat()
        val targetHeight = (halfHeight * scale).toInt().coerceAtLeast(1)
        val frame = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)

        return try {
            val canvas = Canvas(frame)
            canvas.scale(scale, scale)
            canvas.translate(0f, -remoteHalfOffset.toFloat())
            webView.draw(canvas)
            frame
        } catch (_: Exception) {
            frame.recycle()
            null
        }
    }
}
