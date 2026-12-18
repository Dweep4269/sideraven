/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.Looper
import android.view.View
import android.view.View.MeasureSpec
import android.view.WindowManager
import com.google.android.material.R as materialR
import com.google.android.material.bottomsheet.BottomSheetBehavior
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import androidx.test.ext.junit.runners.AndroidJUnit4
import pt.dweep.sideraven.ui.menu.SideravenMenuDialog
import org.mozilla.fenix.R as fenixR

/** Ticket 28: the menu dialog never paints a bottom-sheet silhouette before the Compose panel. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp")
class SideravenMenuDialogTest {
    @Test
    fun `menu dialog window and sheet are transparent before show and stay transparent after layout`() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val dialog = SiderarenMenuDialogForTest(activity)
        try {
            dialog.setContentView(View(activity))
            val window = dialog.window!!
            assertTrue("window background must be transparent", window.decorView.background.isTransparent())
            assertTrue("window must not dim behind", window.attributes.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND == 0)
            val sheetBefore = dialog.findViewById<View>(materialR.id.design_bottom_sheet)!!
            assertTrue("sheet background must be transparent before show", sheetBefore.background.isTransparent())

            dialog.show()
            shadowOf(Looper.getMainLooper()).idle()
            val decor = window.decorView
            decor.measure(
                MeasureSpec.makeMeasureSpec(1280, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(800, MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, 1280, 800)
            shadowOf(Looper.getMainLooper()).idle()

            val sheet = dialog.findViewById<View>(materialR.id.design_bottom_sheet)!!
            assertEquals(0, window.attributes.windowAnimations)
            assertTrue("window background must stay transparent after layout", decor.background.isTransparent())
            assertTrue("sheet background must stay transparent after first layout", sheet.background.isTransparent())
            val behavior = BottomSheetBehavior.from(sheet)
            assertEquals(BottomSheetBehavior.STATE_EXPANDED, behavior.state)
            assertFalse(behavior.isDraggable)
            assertFalse(behavior.isHideable)
            assertTrue(behavior.skipCollapsed)
        } finally {
            dialog.dismiss()
        }
    }

    private fun SiderarenMenuDialogForTest(activity: Activity) =
        SideravenMenuDialog(activity, fenixR.style.BottomSheet)

    private fun Drawable?.isTransparent(): Boolean {
        if (this == null) return true
        if (this !is ColorDrawable) return false
        return Color.alpha(color) == 0
    }
}
