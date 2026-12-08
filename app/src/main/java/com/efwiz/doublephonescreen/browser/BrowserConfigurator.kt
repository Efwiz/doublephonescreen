package com.efwiz.doublephonescreen.browser

import android.graphics.Color
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient

object BrowserConfigurator {

    fun configure(webView: WebView) {
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        webView.setBackgroundColor(Color.WHITE)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            mediaPlaybackRequiresUserGesture = false
            javaScriptCanOpenWindowsAutomatically = true

            // Reuse the Chromium version shipped with this device's WebView,
            // but advertise a desktop Windows browser rather than a mobile one.
            userAgentString = toDesktopUserAgent(userAgentString)
        }

        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, true)
        }

        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = WebViewClient()
    }

    private fun toDesktopUserAgent(original: String): String {
        var result = original.replace(
            Regex("\\(Linux; Android [^)]*\\)"),
            "(Windows NT 10.0; Win64; x64)"
        )
        result = result.replace(" Version/4.0", "")
            .replace(" Mobile Safari/", " Safari/")
            .replace("; wv", "")
        return result
    }
}
