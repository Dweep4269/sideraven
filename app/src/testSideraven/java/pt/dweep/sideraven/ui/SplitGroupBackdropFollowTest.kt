/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import pt.dweep.sideraven.SidebarTab
import pt.dweep.sideraven.SplitConnector

/** Ticket 14: split geometry follows the group rows by key as other tabs reorder around them. */
class SplitGroupBackdropFollowTest {
    private fun pane(
        id: String,
        connector: SplitConnector = SplitConnector.Below,
        focused: Boolean = false,
        selected: Boolean = false,
    ) = SidebarTab(
        id = id,
        title = id,
        url = "https://$id.example",
        icon = null,
        isSelected = selected,
        split = true,
        splitConnector = connector,
        splitFocused = focused,
    )

    private fun boundsFor(
        model: SplitGroupBackdropModel,
        visible: Map<String, SplitGroupRowSpan>,
        width: Float = 300f,
        height: Float = 800f,
    ) = splitGroupBackdropBounds(
        rowKeys = model.rowKeys,
        visibleRows = visible,
        rowHeight = 48f,
        rowGap = 2f,
        rowInset = 8f,
        rowVerticalPadding = 2f,
        backdropPadding = 4f,
        cornerRadius = 10f,
        viewportWidth = width,
        viewportHeight = height,
    )

    private fun centersFor(
        model: SplitGroupBackdropModel,
        visible: Map<String, SplitGroupRowSpan>,
    ) = splitGroupLinkCenters(
        rowKeys = model.rowKeys,
        visibleRows = visible,
        rowHeight = 48f,
        rowGap = 2f,
    )

    @Test
    fun `WHEN a group is gathered THEN the model carries its row keys and focused key, not list indices`() {
        val tabs =
            listOf(
                SidebarTab("x", "X", "https://x.example", icon = null, isSelected = false),
                pane("a", focused = true, selected = true),
                pane("b", connector = SplitConnector.Above),
                SidebarTab("y", "Y", "https://y.example", icon = null, isSelected = false),
            )

        val model = splitGroupBackdropModel(tabs, displayed = true)!!

        assertEquals(listOf("a", "b"), model.rowKeys)
        assertEquals("a", model.focusedKey)
        assertEquals(true, model.displayed)
        assertNull(
            splitGroupBackdropModel(
                tabs.map { it.copy(split = false, splitConnector = SplitConnector.None, splitFocused = false) },
                displayed = false,
            ),
        )
    }

    @Test
    fun `WHEN an unrelated row moves above the group THEN its keys resolve to the moved group rows`() {
        val tabs =
            listOf(
                SidebarTab("x", "X", "https://x.example", icon = null, isSelected = false),
                pane("a", focused = true, selected = true),
                pane("b", connector = SplitConnector.Above),
            )
        val model = splitGroupBackdropModel(tabs, displayed = true)!!
        // Reordered list: unrelated x is index 0, but is not a group key. The group rows are now
        // at list indices 1 and 2 (offsets 50/100), not their old 0/50 or fixed 50/100 slots.
        val visible =
            mapOf(
                "x" to SplitGroupRowSpan(offset = 0f, size = 48f),
                "a" to SplitGroupRowSpan(offset = 50f, size = 48f),
                "b" to SplitGroupRowSpan(offset = 100f, size = 48f),
            )

        val bounds = boundsFor(model, visible)!!
        assertEquals(48f, bounds.top, 0.001f)
        assertEquals(150f, bounds.bottom, 0.001f)
        assertEquals(99f, bounds.linkCenterY, 0.001f)
        assertEquals(listOf(99f), centersFor(model, visible))
    }

    @Test
    fun `WHEN the old model indices still exist THEN group keys ignore unrelated rows standing in those slots`() {
        val model =
            SplitGroupBackdropModel(
                rowKeys = listOf("a", "b", "c"),
                focusedKey = "b",
                displayed = true,
            )
        val visible =
            mapOf(
                "a" to SplitGroupRowSpan(offset = 0f, size = 48f),
                "b" to SplitGroupRowSpan(offset = 50f, size = 48f),
                "c" to SplitGroupRowSpan(offset = 100f, size = 48f),
                "x" to SplitGroupRowSpan(offset = 150f, size = 48f),
            )

        val bounds = boundsFor(model, visible)!!
        assertEquals(150f, bounds.bottom, 0.001f)
        assertEquals(74f, bounds.linkCenterY, 0.001f)
        assertEquals(listOf(49f, 99f), centersFor(model, visible))
    }

    @Test
    fun `WHEN the group scrolls out of view THEN missing row keys derive geometry or yield none`() {
        val model = SplitGroupBackdropModel(rowKeys = listOf("a", "b"), focusedKey = "a", displayed = true)

        val partial =
            mapOf(
                "a" to SplitGroupRowSpan(offset = 720f, size = 48f),
                "x" to SplitGroupRowSpan(offset = 0f, size = 48f),
            )
        val bounds = boundsFor(model, partial)!!
        assertEquals(718f, bounds.top, 0.001f)
        assertEquals(800f, bounds.bottom, 0.001f)

        assertNull(boundsFor(model, mapOf("x" to SplitGroupRowSpan(offset = 0f, size = 48f))))
        assertEquals(emptyList<Float>(), centersFor(model, emptyMap()))
    }
}
