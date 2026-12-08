package com.efwiz.doublephonescreen

import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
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
    private lateinit var statusChip: Chip
    private lateinit var controlsPanel: MaterialCardView
    private lateinit var menuButton: MaterialButton
    private lateinit var addressField: TextInputEditText

    private var displayServer: TcpDisplayServer? = null
    private val capturer = WebViewFrameCapturer(1280)
    private val virtualCursor = VirtualCursorManager()
    private var clientTop = false
    private var halfHeight = 0
    private var serverHalfOffset = 0
    private var remoteHalfOffset = 0
    private var pointerCaptured = false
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
        browserViewport.capturedPointerHandler = { event -> handleCapturedPointer(event) }
        root.addView(
            browserViewport,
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

        menuButton = UiFactory.button(this, "Браузер").apply {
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
        if (isMouse && event.action == MotionEvent.ACTION_HOVER_MOVE && !pointerCaptured && halfHeight > 0) {
            val nearRemoteEdge = if (clientTop) {
                event.y <= UiFactory.dp(this, 16).toFloat()
            } else {
                event.y >= halfHeight - UiFactory.dp(this, 16)
            }
            if (nearRemoteEdge) {
                virtualCursor.initialize(event.x, event.y, serverHalfOffset, browserViewport.width, halfHeight)
                browserViewport.requestPointerCapture()
                pointerCaptured = true
                return true
            }
        }
        return super.dispatchGenericMotionEvent(event)
    }

    private fun handleCapturedPointer(event: MotionEvent): Boolean {
        if (halfHeight <= 0) return true
        val route = virtualCursor.moveRelative(
            event.getAxisValue(MotionEvent.AXIS_RELATIVE_X),
            event.getAxisValue(MotionEvent.AXIS_RELATIVE_Y),
            browserViewport.width,
            halfHeight,
            clientTop,
            serverHalfOffset
        )

        val pointerAction = when (event.action) {
            MotionEvent.ACTION_BUTTON_PRESS -> MotionEvent.ACTION_DOWN
            MotionEvent.ACTION_BUTTON_RELEASE -> MotionEvent.ACTION_UP
            else -> event.action
        }

        if (route.remote) {
            lastCursorRemote = true
            displayServer?.let { server ->
                lifecycleScope.launch {
                    server.sendCursor(true, route.normalizedX, route.normalizedY)
                }
            }
            RemoteInputDispatcher.dispatch(
                RemoteInput.Pointer(
                    pointerAction,
                    route.normalizedX,
                    route.normalizedY,
                    event.buttonState,
                    event.metaState,
                    event.getAxisValue(MotionEvent.AXIS_HSCROLL),
                    event.getAxisValue(MotionEvent.AXIS_VSCROLL)
                ),
                webView,
                remoteHalfOffset,
                halfHeight
            )
            return true
        }

        if (lastCursorRemote) {
            lastCursorRemote = false
            lifecycleScope.launch { displayServer?.sendCursor(false, 0f, 0f) }
        }

        val threshold = UiFactory.dp(this, 28).toFloat()
        val safelyInsideLocal = if (clientTop) {
            route.y > threshold
        } else {
            route.y < halfHeight - threshold
        }
        if (safelyInsideLocal) {
            pointerCaptured = false
            browserViewport.releasePointerCapture()
        }
        dispatchLocalPointer(event, route.x, route.y)
        return true
    }

    private fun dispatchLocalPointer(source: MotionEvent, x: Float, localY: Float) {
        val now = SystemClock.uptimeMillis()
        val properties = MotionEvent.PointerProperties().apply {
            id = 0
            toolType = MotionEvent.TOOL_TYPE_MOUSE
        }
        val coordinates = MotionEvent.PointerCoords().apply {
            this.x = x
            this.y = localY + serverHalfOffset
            pressure = 1f
            size = 1f
            setAxisValue(MotionEvent.AXIS_HSCROLL, source.getAxisValue(MotionEvent.AXIS_HSCROLL))
            setAxisValue(MotionEvent.AXIS_VSCROLL, source.getAxisValue(MotionEvent.AXIS_VSCROLL))
        }
        val event = MotionEvent.obtain(
            now, now, source.action, 1, arrayOf(properties), arrayOf(coordinates),
            source.metaState, source.buttonState, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0
        )
        if (source.action == MotionEvent.ACTION_SCROLL || source.action == MotionEvent.ACTION_HOVER_MOVE) {
            webView.dispatchGenericMotionEvent(event)
        } else {
            webView.dispatchTouchEvent(event)
        }
        event.recycle()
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
        displayServer?.close()
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }
}
