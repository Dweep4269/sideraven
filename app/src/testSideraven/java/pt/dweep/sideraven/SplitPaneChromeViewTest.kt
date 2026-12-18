/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** Ticket 29: pane chrome keeps its full bounds behind the floating toolbar. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SplitPaneChromeViewTest {
    @Test
    fun `WHEN a focused pane chrome draws THEN its outline runs to the bottom edge behind the toolbar`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val view =
            SplitPaneChromeView(context).apply {
                style(
                    radiusPx = 24f,
                    colors =
                        SideravenChromeColors(
                            frameTop = Color.BLUE,
                            frameBottom = Color.BLUE,
                            headerBackground = Color.BLACK,
                            headerText = Color.WHITE,
                            accent = Color.RED,
                            outline = Color.GRAY,
                            divider = Color.DKGRAY,
                        ),
                )
                setFocused(true)
                layout(0, 0, 400, 800)
            }
        val bitmap = Bitmap.createBitmap(400, 800, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))

        val outlinePixel = bitmap.getPixel(200, 799)
        assertEquals(Color.RED, outlinePixel)
        // The corner mask still reaches the real bottom corner of the pane, not a toolbar inset.
        assertEquals(Color.BLUE, bitmap.getPixel(0, 799))
    }
}
