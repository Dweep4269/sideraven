/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui.menu

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat.Type.systemBars
import com.google.android.material.R as materialR
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog

private const val MENU_HIDING_FRICTION = 0.9f

/**
 * The transparent, animation-free dialog host for the Sideraven 3-dot menu. Everything that could
 * paint the Material bottom sheet shape before the Compose panel is prepared before show:
 * the window background is transparent (unless the caller supplies the private-home veil), the
 * window animations and dim are off, the sheet background is transparent and its first layout pass
 * (where BottomSheetBehavior installs its own MaterialShapeDrawable) is immediately cleared back
 * to transparent.
 */
open class SideravenMenuDialog(
    context: Context,
    theme: Int,
    private val windowBackground: Drawable? = null,
) : BottomSheetDialog(context, theme) {
    private var sheetLayoutGuardInstalled = false

    init {
        prepareWindow()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prepareWindow()
    }

    override fun setContentView(view: View) {
        super.setContentView(view)
        prepareWindow()
        prepareMenuSheet()
    }

    override fun setContentView(view: View, params: ViewGroup.LayoutParams?) {
        super.setContentView(view, params)
        prepareWindow()
        prepareMenuSheet()
    }

    override fun setContentView(layoutResId: Int) {
        super.setContentView(layoutResId)
        prepareWindow()
        prepareMenuSheet()
    }

    private fun prepareWindow() {
        val currentWindow = window ?: return
        currentWindow.setWindowAnimations(0)
        currentWindow.setBackgroundDrawable(windowBackground ?: ColorDrawable(Color.TRANSPARENT))
        currentWindow.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        currentWindow.setDimAmount(0f)
    }

    private fun prepareMenuSheet() {
        val sheet = findViewById<View?>(materialR.id.design_bottom_sheet) ?: return
        sheet.setBackgroundColor(Color.TRANSPARENT)
        installTransparentSheetGuard(sheet)
        ViewCompat.setOnApplyWindowInsetsListener(sheet) { view, insets ->
            val systemBarInsets = insets.getInsets(systemBars())
            view.setPadding(0, systemBarInsets.top, 0, systemBarInsets.bottom)
            insets
        }
        applySheetBehavior(sheet)
    }

    private fun applySheetBehavior(sheet: View) {
        val metrics = sideravenMenuSheetWindowMetrics(sheet, window)
        BottomSheetBehavior.from(sheet).apply {
            maxWidth = metrics.maxWidthPx
            peekHeight = metrics.peekHeightPx
            maxHeight = metrics.maxHeightPx
            isDraggable = false
            isHideable = false
            skipCollapsed = true
            state = BottomSheetBehavior.STATE_EXPANDED
            hideFriction = MENU_HIDING_FRICTION
        }
    }

    private fun installTransparentSheetGuard(sheet: View) {
        if (sheetLayoutGuardInstalled) return
        sheetLayoutGuardInstalled = true
        // BottomSheetBehavior installs its own MaterialShapeDrawable as the sheet background on
        // its first layout pass. Clear it before that frame is drawn so no bottom-sheet silhouette
        // can flash under the Compose panel.
        sheet.addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
            val background = view.background
            if (background !is ColorDrawable || background.color != Color.TRANSPARENT) {
                view.setBackgroundColor(Color.TRANSPARENT)
            }
        }
    }
}
