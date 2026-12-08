package com.efwiz.doublephonescreen

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.efwiz.doublephonescreen.browser.BrowserConfigurator
import com.efwiz.doublephonescreen.input.RemoteInputDispatcher
import com.efwiz.doublephonescreen.input.VirtualCursorManager
import com.efwiz.doublephonescreen.network.NetworkAddress
import com.efwiz.doublephonescreen.network.RemoteInput
import com.efwiz.doublephonescreen.network.TcpDisplayServer
import com.efwiz.doublephonescreen.stream.WebViewFrameCapturer
import com.efwiz.doublephonescreen.ui.CursorOverlayView
import com.efwiz.doublephonescreen.ui.MouseCaptureFrame
import com.efwiz.doublephonescreen.ui.UiFactory
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.color.MaterialColors
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ServerActivity : AppCompatActivity() {

    private lateinit var browserViewport: MouseCaptureFrame
    private lateinit var webView: WebView
    private lateinit var cursorOverlay: CursorOverlayView
    private lateinit var statusChip: Chip
    private lateinit var controlsPanel: MaterialCardView
    private lateinit var addressField: TextInputEditText

    private var displayServer: TcpDisplayServer? = null
    private val capturer = WebViewFrameCapturer(1280)
    private val virtualCursor = VirtualCursorManager()
    private var clientTop = false
    private var halfHeight = 0
    private var serverHalfOffset = 0
    private var remoteHalfOffset = 0
    private var pointerCaptured = false
    private var pointerCapturePending = false
    private var lastCursorRemote = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        clientTop = intent.getBooleanExtra(MainActivity.EXTRA_CLIENT_TOP, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableImmersive()
        setContentView(createBrowserLayout())

        browserViewport.post {
            configureVirtualCanvas()
            startNetworkServer()
            startFrameLoop()
        }
    }

    private fun createBrowserLayout(): View {
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            clipChildren = true
            clipToPadding = true
        }

        browserViewport = MouseCaptureFrame(this).apply {
            clipChildren = true
            clipToPadding = true
            isFocusable = true
            isFocusableInTouchMode = true
        }
        webView = WebView(this).apply {
            BrowserConfigurator.configure(this)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.TOP
            )
            loadUrl("https://www.google.com")
        }
        browserViewport.addView(webView)
        browserViewport.capturedPointerHandler = ::handleCapturedPointer

        cursorOverlay = CursorOverlayView(this)
        browserViewport.pointerCaptureChanged = { captured ->
            pointerCaptured = captured
            pointerCapturePending = false
            if (!captured) {
                cursorOverlay.setCursor(false)
                if (lastCursorRemote) {
                    lastCursorRemote = false
                    lifecycleScope.launch(Dispatchers.IO) {
                        displayServer?.sendCursor(false, 0f, 0f)
                    }
                }
            }
        }

        root.addView(
            browserViewport,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        root.addView(
            cursorOverlay,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        statusChip = Chip(this).apply {
            text = "Запуск сервера…"
            isClickable = false
            isCheckable = false
            setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.WHITE))
        }
        root.addView(statusChip, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.START
        ).apply {
            setMargins(UiFactory.dp(this@ServerActivity, 12), UiFactory.dp(this@ServerActivity, 12), 0, 0)
        })

        controlsPanel = buildControlsPanel()
        root.addView(controlsPanel, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply {
            val margin = UiFactory.dp(this@ServerActivity, 12)
            setMargins(margin, 0, margin, margin)
        })
        controlsPanel.visibility = View.GONE

        val menuButton = UiFactory.button(this, "Браузер").apply {
            minWidth = UiFactory.dp(this@ServerActivity, 92)
            setOnClickListener {
                controlsPanel.visibility = if (controlsPanel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            }
        }
        root.addView(menuButton, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.END
        ).apply {
            val margin = UiFactory.dp(this@ServerActivity, 14)
            setMargins(margin, margin, margin, margin)
        })

        return root
    }

    private fun buildControlsPanel(): MaterialCardView {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                UiFactory.dp(this@ServerActivity, 12),
                UiFactory.dp(this@ServerActivity, 10),
                UiFactory.dp(this@ServerActivity, 12),
                UiFactory.dp(this@ServerActivity, 10)
            )
        }
        val urlLayout = TextInputLayout(this).apply {
            hint = "Адрес сайта"
            endIconMode = TextInputLayout.END_ICON_CLEAR_TEXT
        }
        addressField = TextInputEditText(urlLayout.context).apply {
            setSingleLine(true)
            setText("https://www.google.com")
            textSize = 14f
        }
        urlLayout.addView(addressField)
        content.addView(urlLayout, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val goButton = UiFactory.button(this, "Перейти")
        goButton.setOnClickListener { navigateToAddress() }
        content.addView(goButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("Назад", "Вперёд", "Обновить", "Скрыть меню").forEachIndexed { index, label ->
            val button = UiFactory.button(this, label)
            button.textSize = 11f
            button.setPadding(UiFactory.dp(this, 4), 0, UiFactory.dp(this, 4), 0)
            button.setOnClickListener {
                when (index) {
                    0 -> if (webView.canGoBack()) webView.goBack()
                    1 -> if (webView.canGoForward()) webView.goForward()
                    2 -> webView.reload()
                    3 -> controlsPanel.visibility = View.GONE
                }
            }
            actions.addView(button, LinearLayout.LayoutParams(0, UiFactory.dp(this, 42), 1f))
        }
        content.addView(actions)
        return MaterialCardView(this).apply {
            radius = UiFactory.dp(this@ServerActivity, 20).toFloat()
            cardElevation = UiFactory.dp(this@ServerActivity, 6).toFloat()
            alpha = 0.94f
            setCardBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface, Color.DKGRAY))
            addView(content)
        }
    }

    private fun navigateToAddress() {
        var address = addressField.text?.toString()?.trim().orEmpty()
        if (address.isBlank()) return
        if (!address.contains("://")) address = "https://" + address
        webView.loadUrl(address)
        controlsPanel.visibility = View.GONE
    }

    private fun configureVirtualCanvas() {
        halfHeight = browserViewport.height.coerceAtLeast(1)
        serverHalfOffset = if (clientTop) halfHeight else 0
        remoteHalfOffset = if (clientTop) 0 else halfHeight

        webView.layoutParams = webView.layoutParams.apply {
            height = halfHeight * 2
            width = FrameLayout.LayoutParams.MATCH_PARENT
        }
        webView.translationY = -serverHalfOffset.toFloat()
        webView.requestLayout()
    }

    private fun startNetworkServer() {
        val ip = NetworkAddress.currentIpv4() ?: "IP не определён"
        statusChip.text = "Ожидание • " + ip + ":8888"
        displayServer = TcpDisplayServer(
            onClientChanged = { connected ->
                runOnUiThread {
                    statusChip.text = if (connected) "Клиент подключён" else "Ожидание • " + ip + ":8888"
                }
            },
            onInput = { input ->
                runOnUiThread {
                    if (halfHeight > 0) {
                        RemoteInputDispatcher.dispatch(input, webView, remoteHalfOffset, halfHeight)
                    }
                }
            }
        ).also { it.start() }
    }

    private fun startFrameLoop() {
        lifecycleScope.launch {
            while (isActive) {
                val server = displayServer
                if (server?.isConnected == true && halfHeight > 0) {
                    // Capture on UI thread: local and remote slices come from the same
                    // WebView layout and the same scroll position.
                    val frame = withContext(Dispatchers.Main.immediate) {
                        capturer.capture(webView, halfHeight, remoteHalfOffset)
                    }
                    if (frame != null) server.sendFrame(frame)
                }
                delay(40L)
            }
        }
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        val isMouse = event.source and InputDevice.SOURCE_MOUSE == InputDevice.SOURCE_MOUSE
        if (
            isMouse &&
            event.actionMasked == MotionEvent.ACTION_HOVER_MOVE &&
            !pointerCaptured &&
            !pointerCapturePending &&
            halfHeight > 0
        ) {
            val edge = UiFactory.dp(this, 24).toFloat()
            val nearRemoteEdge = if (clientTop) event.y <= edge else event.y >= halfHeight - edge
            if (nearRemoteEdge) {
                virtualCursor.initialize(
                    event.x,
                    event.y,
                    serverHalfOffset,
                    browserViewport.width,
                    halfHeight
                )
                cursorOverlay.setCursor(true, event.x, event.y)
                browserViewport.requestFocus()
                pointerCapturePending = true
                browserViewport.requestPointerCapture()
                browserViewport.postDelayed({
                    if (!browserViewport.hasPointerCapture()) pointerCapturePending = false
                }, 250L)
                return true
            }
        }
        return super.dispatchGenericMotionEvent(event)
    }

    private fun handleCapturedPointer(event: MotionEvent): Boolean {
        if (halfHeight <= 0 || !pointerCaptured) return true

        // In Android pointer-capture mode getX()/getY() are the relative deltas.
        // AXIS_RELATIVE_X/Y are not populated consistently on the supported API range.
        val route = if (event.actionMasked == MotionEvent.ACTION_MOVE) {
            virtualCursor.moveRelative(
                event.x,
                event.y,
                browserViewport.width,
                halfHeight,
                clientTop,
                serverHalfOffset
            )
        } else {
            // Button and wheel events must not move the virtual cursor.
            virtualCursor.route(
                browserViewport.width,
                halfHeight,
                clientTop,
                serverHalfOffset
            )
        }

        val targetOffset: Int
        val targetY: Float
        if (route.remote) {
            targetOffset = remoteHalfOffset
            targetY = route.normalizedY
            cursorOverlay.setCursor(false)
            lastCursorRemote = true
            lifecycleScope.launch(Dispatchers.IO) {
                displayServer?.sendCursor(true, route.normalizedX, route.normalizedY)
            }
        } else {
            targetOffset = serverHalfOffset
            targetY = (route.y / halfHeight.coerceAtLeast(1)).coerceIn(0f, 1f)
            if (lastCursorRemote) {
                lastCursorRemote = false
                lifecycleScope.launch(Dispatchers.IO) {
                    displayServer?.sendCursor(false, 0f, 0f)
                }
            }
            cursorOverlay.setCursor(true, route.x, route.y)
        }

        RemoteInputDispatcher.dispatch(
            RemoteInput.Pointer(
                action = event.actionMasked,
                x = route.normalizedX,
                y = targetY,
                buttonState = event.buttonState,
                metaState = event.metaState,
                actionButton = if (
                    event.actionMasked == MotionEvent.ACTION_BUTTON_PRESS ||
                    event.actionMasked == MotionEvent.ACTION_BUTTON_RELEASE
                ) event.actionButton else 0,
                horizontalScroll = event.getAxisValue(MotionEvent.AXIS_HSCROLL),
                verticalScroll = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
            ),
            webView,
            targetOffset,
            halfHeight
        )

        // Keep relative pointer capture active across both halves. The custom
        // overlay cursor remains visible locally; the client draws it remotely.
        return true
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (
            pointerCaptured &&
            event.action == android.view.KeyEvent.ACTION_DOWN &&
            event.keyCode == android.view.KeyEvent.KEYCODE_ESCAPE
        ) {
            browserViewport.releasePointerCapture()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun enableImmersive() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enableImmersive()
    }

    override fun onDestroy() {
        if (::browserViewport.isInitialized && browserViewport.hasPointerCapture()) {
            browserViewport.releasePointerCapture()
        }
        displayServer?.close()
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }
}
