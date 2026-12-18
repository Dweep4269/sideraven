/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import org.mozilla.fenix.R

/**
 * The per-pane crash cover: shown inside one pane card (main or extra) while that pane's content
 * process is crashed, while every other pane stays usable. It reuses Fenix's crash-cover wording
 * and offers Restore (reload the pane in place) and Close (the normal pane-removal rules).
 */
class SplitPaneCrashView(context: Context) : LinearLayout(context) {
    var onRestore: (() -> Unit)? = null
    var onClose: (() -> Unit)? = null

    internal val restoreButton: Button
    internal val closeButton: Button
    internal val titleText: String = context.getString(R.string.tab_crash_title_2, context.getString(R.string.app_name))
    private val titleView: TextView
    private val density = resources.displayMetrics.density

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        val pad = (20f * density).toInt()
        setPadding(pad, pad, pad, pad)
        isClickable = true
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setOnClickListener { }
        titleView =
            TextView(context).apply {
                text = titleText
                gravity = Gravity.CENTER
                includeFontPadding = false
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                maxLines = 3
            }
        restoreButton =
            Button(context).apply {
                text = context.getString(R.string.tab_crash_restore)
                contentDescription = context.getString(R.string.tab_crash_restore)
                isAllCaps = false
                setOnClickListener { onRestore?.invoke() }
            }
        closeButton =
            Button(context).apply {
                text = context.getString(R.string.tab_crash_close)
                contentDescription = context.getString(R.string.tab_crash_close)
                isAllCaps = false
                setOnClickListener { onClose?.invoke() }
            }
        addView(titleView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(restoreButton, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = (18f * density).toInt() })
        addView(closeButton, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = (10f * density).toInt() })
    }

    /** Applies the Zen chrome colours so the cover matches the other pane surfaces. */
    fun style(colors: SideravenChromeColors) {
        background =
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(colors.headerBackground)
            }
        titleView.setTextColor(colors.headerText)
        val buttonText = ColorStateList.valueOf(colors.headerText)
        val buttonFill = ColorStateList.valueOf(withAlphaFraction(colors.headerText, 0.16f))
        listOf(restoreButton, closeButton).forEach { button ->
            button.setTextColor(buttonText)
            button.backgroundTintList = buttonFill
        }
    }
}
