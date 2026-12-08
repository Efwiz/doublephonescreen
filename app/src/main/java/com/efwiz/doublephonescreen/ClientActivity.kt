package com.efwiz.doublephonescreen

import android.graphics.Color
import android.graphics.Bitmap
import android.os.Bundle
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.efwiz.doublephonescreen.network.NetworkScanner
import com.efwiz.doublephonescreen.network.TcpDisplayClient
import com.efwiz.doublephonescreen.ui.StreamView
import com.efwiz.doublephonescreen.ui.UiFactory
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.launch

class ClientActivity : AppCompatActivity() {

    private val prefs by lazy { getSharedPreferences("double-screen", MODE_PRIVATE) }
    private var displayClient: TcpDisplayClient? = null
    private var streamView: StreamView? = null
    private var isStreaming = false
    private lateinit var connectionStatus: TextView
    private lateinit var addressField: TextInputEditText
    private lateinit var connectButton: MaterialButton
    private lateinit var searchButton: MaterialButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(createConnectScreen())
    }

    private fun createConnectScreen(): View {
        val root = UiFactory.column(this, 24)
        root.gravity = Gravity.CENTER_VERTICAL

        root.addView(UiFactory.title(this, "Подключение", 28f))
        root.addView(UiFactory.body(
            this,
            "Введите IP основного телефона или выполните автоматический поиск в локальной сети.",
            14f
        ).apply {
            setPadding(0, UiFactory.dp(this@ClientActivity, 8), 0, UiFactory.dp(this@ClientActivity, 22))
        })

        val cardContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                UiFactory.dp(this@ClientActivity, 18),
                UiFactory.dp(this@ClientActivity, 18),
                UiFactory.dp(this@ClientActivity, 18),
                UiFactory.dp(this@ClientActivity, 18)
            )
        }

        val inputLayout = TextInputLayout(this).apply {
            hint = "IP-адрес сервера"
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
        }
        addressField = TextInputEditText(this).apply {
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setText(prefs.getString(KEY_LAST_IP, ""))
        }
        inputLayout.addView(addressField)
        cardContent.addView(inputLayout)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, UiFactory.dp(this@ClientActivity, 8), 0, 0)
        }
        searchButton = UiFactory.button(this, "Автопоиск")
        connectButton = UiFactory.button(this, "Подключиться")
        actions.addView(searchButton, LinearLayout.LayoutParams(0, UiFactory.dp(this, 48), 1f).apply {
            marginEnd = UiFactory.dp(this@ClientActivity, 6)
        })
        actions.addView(connectButton, LinearLayout.LayoutParams(0, UiFactory.dp(this, 48), 1f).apply {
            marginStart = UiFactory.dp(this@ClientActivity, 6)
        })
        cardContent.addView(actions)

        connectionStatus = UiFactory.body(this, "Порт подключения: 8888", 12f).apply {
            setPadding(0, UiFactory.dp(this@ClientActivity, 12), 0, 0)
        }
        cardContent.addView(connectionStatus)

        val card = MaterialCardView(this).apply {
            radius = UiFactory.dp(this@ClientActivity, 22).toFloat()
            cardElevation = UiFactory.dp(this@ClientActivity, 2).toFloat()
            strokeWidth = UiFactory.dp(this@ClientActivity, 1)
            strokeColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant, Color.GRAY)
            addView(cardContent)
        }
        root.addView(card, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        searchButton.setOnClickListener { searchForServer() }
        connectButton.setOnClickListener { connectToServer() }
        return root
    }

    private fun searchForServer() {
        searchButton.isEnabled = false
        connectionStatus.text = "Поиск сервера в локальной сети…"
        lifecycleScope.launch {
            val address = NetworkScanner.findServer()
            searchButton.isEnabled = true
            if (address != null) {
                addressField.setText(address)
                connectionStatus.text = "Сервер найден: $address"
            } else {
                connectionStatus.text = "Не найден. Проверьте сеть или введите IP вручную."
            }
        }
    }

    private fun connectToServer() {
        val address = addressField.text?.toString()?.trim().orEmpty()
        if (address.isBlank()) {
            connectionStatus.text = "Введите IP-адрес сервера."
            return
        }
        prefs.edit().putString(KEY_LAST_IP, address).apply()
        connectButton.isEnabled = false
        connectionStatus.text = "Подключение к $address…"

        displayClient?.close()
        displayClient = TcpDisplayClient(
            onConnectionChanged = { connected, error ->
                runOnUiThread {
                    connectButton.isEnabled = true
                    if (connected) {
                        isStreaming = true
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        showStreamScreen()
                    } else if (error != null) {
                        isStreaming = false
                        connectionStatus.text = "Ошибка: $error"
                    }
                }
            },
            onFrame = { bitmap ->
                runOnUiThread {
                    streamView?.setFrame(bitmap) ?: run {
                        if (!bitmap.isRecycled) bitmap.recycle()
                    }
                }
            },
            onCursor = { visible, x, y ->
                runOnUiThread { streamView?.setCursor(visible, x, y) }
            }
        ).also { it.connect(address) }
    }

    private fun showStreamScreen() {
        enableImmersive()
        val root = android.widget.FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val view = StreamView(this)
        streamView = view
        view.onTouch = { action, x, y, meta ->
            lifecycleScope.launch { displayClient?.sendTouch(action, x, y, meta) }
        }
        view.onPointer = { event ->
            val x = if (view.width > 0) event.x / view.width else 0f
            val y = if (view.height > 0) event.y / view.height else 0f
            lifecycleScope.launch {
                displayClient?.sendPointer(
                    event.action,
                    x,
                    y,
                    event.buttonState,
                    event.metaState,
                    event.getAxisValue(MotionEvent.AXIS_HSCROLL),
                    event.getAxisValue(MotionEvent.AXIS_VSCROLL)
                )
            }
        }
        root.addView(view, android.widget.FrameLayout.LayoutParams(
            android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
            android.widget.FrameLayout.LayoutParams.MATCH_PARENT
        ))

        val disconnect = UiFactory.button(this, "×").apply {
            minWidth = UiFactory.dp(this@ClientActivity, 46)
            textSize = 20f
            alpha = 0.78f
            setOnClickListener {
                displayClient?.close()
                isStreaming = false
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                streamView = null
                setContentView(createConnectScreen())
                WindowCompat.setDecorFitsSystemWindows(window, true)
            }
        }
        root.addView(disconnect, android.widget.FrameLayout.LayoutParams(
            UiFactory.dp(this, 52),
            UiFactory.dp(this, 48),
            Gravity.TOP or Gravity.END
        ).apply {
            val margin = UiFactory.dp(this@ClientActivity, 10)
            setMargins(margin, margin, margin, margin)
        })
        setContentView(root)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (isStreaming) {
            lifecycleScope.launch {
                displayClient?.sendKey(event.keyCode, event.action, event.metaState, event.repeatCount)
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (isStreaming && event.source and InputDevice.SOURCE_MOUSE == InputDevice.SOURCE_MOUSE) {
            streamView?.let { view ->
                val x = if (view.width > 0) event.x / view.width else 0f
                val y = if (view.height > 0) event.y / view.height else 0f
                lifecycleScope.launch {
                    displayClient?.sendPointer(
                        event.action,
                        x,
                        y,
                        event.buttonState,
                        event.metaState,
                        event.getAxisValue(MotionEvent.AXIS_HSCROLL),
                        event.getAxisValue(MotionEvent.AXIS_VSCROLL)
                    )
                }
            }
            return true
        }
        return super.dispatchGenericMotionEvent(event)
    }

    private fun enableImmersive() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && isStreaming) enableImmersive()
    }

    override fun onDestroy() {
        displayClient?.close()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onDestroy()
    }

    companion object {
        private const val KEY_LAST_IP = "last_ip"
    }
}
