/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import pt.dweep.sideraven.ui.DragSource
import pt.dweep.sideraven.ui.DragZone
import pt.dweep.sideraven.ui.SidebarDragState

/** Device-test feedback: Pin vs Unpin while dragging. */
class PageEdgesTest {
    @Test
    fun `GIVEN an Essential is dragged and the Pin target sits over the Tab List THEN Unpin starts below Pin`() {
        val drag =
            SidebarDragState().apply {
                tabList = Rect(0f, 100f, 200f, 600f)
                pinTarget = Rect(0f, 104f, 200f, 144f)
            }
        drag.start(pt.dweep.sideraven.ui.DragItem(DragSource.Essential, "Mail", "https://mail.example", null), Offset(50f, 120f))

        assertEquals(DragZone.Pin, drag.hovered)
        assertEquals(144f, drag.unpinArea.top)
        drag.move(Offset(50f, 130f))
        assertEquals(DragZone.Pin, drag.hovered)
        drag.move(Offset(50f, 300f))
        assertEquals(DragZone.Unpin, drag.hovered)
        drag.move(Offset(50f, 700f))
        assertNull(drag.hovered)
    }
}
