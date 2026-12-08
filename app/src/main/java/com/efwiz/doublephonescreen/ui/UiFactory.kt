package com.efwiz.doublephonescreen.ui

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors

object UiFactory {
    fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    fun column(context: Context, padding: Int = 24): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, padding), dp(context, padding), dp(context, padding), dp(context, padding))
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }

    fun title(context: Context, value: String, size: Float = 26f): TextView =
        TextView(context).apply {
            text = value
            textSize = size
            setTextColor(MaterialColors.getColor(this, R.attr.colorOnSurface, Color.WHITE))
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        }

    fun body(context: Context, value: String, size: Float = 14f): TextView =
        TextView(context).apply {
            text = value
            textSize = size
            setTextColor(MaterialColors.getColor(this, R.attr.colorOnSurfaceVariant, Color.LTGRAY))
        }

    fun button(context: Context, value: String, style: Int? = null): MaterialButton =
        if (style == null) {
            MaterialButton(context).apply {
                text = value
                isAllCaps = false
                minHeight = dp(context, 48)
            }
        } else {
            MaterialButton(context, null, style).apply {
                text = value
                isAllCaps = false
                minHeight = dp(context, 48)
            }
        }

    fun roleCard(context: Context, heading: String, description: String, onClick: () -> Unit): MaterialCardView {
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 22), dp(context, 19), dp(context, 22), dp(context, 19))
            addView(title(context, heading, 18f))
            addView(body(context, description).apply {
                setPadding(0, dp(context, 6), 0, 0)
            })
        }
        return MaterialCardView(context).apply {
            radius = dp(context, 22).toFloat()
            cardElevation = dp(context, 1).toFloat()
            strokeWidth = dp(context, 1)
            strokeColor = MaterialColors.getColor(this, R.attr.colorOutlineVariant, Color.GRAY)
            isClickable = true
            isFocusable = true
            addView(content)
            setOnClickListener { onClick() }
        }
    }

    fun spaced(height: Int): View = View(contextPlaceholder()).apply {
        layoutParams = LinearLayout.LayoutParams(1, height)
    }

    // Only used as a fallback by layouts that need a real spacer view.
    private fun contextPlaceholder(): Context =
        throw IllegalStateException("Use a regular View with explicit LayoutParams for spacing")
}
