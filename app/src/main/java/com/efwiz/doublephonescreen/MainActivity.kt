package com.efwiz.doublephonescreen

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import com.efwiz.doublephonescreen.ui.UiFactory
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup

class MainActivity : AppCompatActivity() {

    private val prefs by lazy { getSharedPreferences("double-screen", MODE_PRIVATE) }
    private var clientTop = false
    private lateinit var positionGroup: MaterialButtonToggleGroup
    private var bottomId = View.generateViewId()
    private var topId = View.generateViewId()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        clientTop = prefs.getBoolean(KEY_CLIENT_TOP, false)
        setContentView(createHome())
    }

    private fun createHome(): View {
        val root = UiFactory.column(this, 24)
        root.gravity = android.view.Gravity.CENTER_VERTICAL

        root.addView(UiFactory.title(this, "DoublePhoneScreen", 30f))
        root.addView(UiFactory.body(this, "Объедини два телефона в один большой экран браузера.", 15f).apply {
            setPadding(0, UiFactory.dp(this@MainActivity, 8), 0, UiFactory.dp(this@MainActivity, 26))
        })

        root.addView(UiFactory.roleCard(
            this,
            "Я основной телефон — Сервер",
            "Открывает браузер и передаёт вторую половину экрана."
        ) {
            startActivity(Intent(this, ServerActivity::class.java).putExtra(EXTRA_CLIENT_TOP, clientTop))
        }, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)

        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(1, UiFactory.dp(this@MainActivity, 14))
        }
        root.addView(spacer)

        root.addView(UiFactory.roleCard(
            this,
            "Я второй экран — Клиент",
            "Подключается к серверу и показывает удалённую половину."
        ) {
            startActivity(Intent(this, ClientActivity::class.java))
        }, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)

        val label = UiFactory.body(this, "ПОЗИЦИЯ ВТОРОГО ТЕЛЕФОНА").apply {
            letterSpacing = 0.06f
            setPadding(0, UiFactory.dp(this@MainActivity, 26), 0, UiFactory.dp(this@MainActivity, 10))
        }
        root.addView(label)

        positionGroup = MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            setSelectionRequired(true)
            orientation = LinearLayout.HORIZONTAL
        }
        val bottom = MaterialButton(this).apply {
            id = bottomId
            text = "СНИЗУ"
            isCheckable = true
            isAllCaps = false
        }
        val top = MaterialButton(this).apply {
            id = topId
            text = "СВЕРХУ"
            isCheckable = true
            isAllCaps = false
        }
        positionGroup.addView(bottom, MaterialButtonToggleGroup.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        positionGroup.addView(top, MaterialButtonToggleGroup.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        positionGroup.check(if (clientTop) topId else bottomId)
        positionGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                clientTop = checkedId == topId
                prefs.edit().putBoolean(KEY_CLIENT_TOP, clientTop).apply()
            }
        }
        root.addView(positionGroup)

        root.addView(UiFactory.body(
            this,
            "Сервер и клиент должны быть в одной локальной сети. По умолчанию второй телефон расположен снизу.",
            12f
        ).apply {
            setPadding(0, UiFactory.dp(this@MainActivity, 12), 0, 0)
        })

        return root
    }

    companion object {
        const val EXTRA_CLIENT_TOP = "client_top"
        const val KEY_CLIENT_TOP = "client_top"
    }
}
