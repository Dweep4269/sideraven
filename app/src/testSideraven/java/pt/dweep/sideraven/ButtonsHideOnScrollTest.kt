/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import org.junit.Assert.assertEquals
import org.junit.Test

/** Ticket 42's rework: the buttons row follows the finger and tucks itself away behind the sill. */
class ButtonsHideOnScrollTest {
    @Test
    fun `WHEN the list scrolls toward the end THEN the row shrinks by the finger's pixels`() {
        assertEquals(0.5f, buttonsRowProgress(progress = 1f, dy = 24, rowHeightPx = 48f), 0.001f)
    }

    @Test
    fun `WHEN the list scrolls back THEN the row grows by the same rule`() {
        assertEquals(0.25f, buttonsRowProgress(progress = 0f, dy = -12, rowHeightPx = 48f), 0.001f)
    }

    @Test
    fun `WHEN the scroll passes one row-height THEN the row stays fully gone`() {
        assertEquals(0f, buttonsRowProgress(progress = 0.1f, dy = 100, rowHeightPx = 48f), 0.001f)
        assertEquals(1f, buttonsRowProgress(progress = 0.9f, dy = -100, rowHeightPx = 48f), 0.001f)
    }

    @Test
    fun `WHEN the list is at its end THEN a further downward scroll keeps the row hidden`() {
        assertEquals(0f, buttonsRowProgress(progress = 0f, dy = 40, rowHeightPx = 48f), 0.001f)
    }

    @Test
    fun `WHEN the row has no measured height or nothing moved THEN the progress is kept`() {
        assertEquals(0.4f, buttonsRowProgress(progress = 0.4f, dy = 10, rowHeightPx = 0f), 0.001f)
        assertEquals(0.4f, buttonsRowProgress(progress = 0.4f, dy = 0, rowHeightPx = 48f), 0.001f)
    }

    @Test
    fun `WHEN the row is fully shown THEN the list reserves the whole row`() {
        assertEquals(56f, listEndReserve(progress = 1f, rowHeightPx = 56f, breatherPx = 8f), 0.001f)
    }

    @Test
    fun `WHEN the row is halfway THEN the list's end rides its top edge`() {
        assertEquals(28f, listEndReserve(progress = 0.5f, rowHeightPx = 56f, breatherPx = 8f), 0.001f)
    }

    @Test
    fun `WHEN the row is hidden THEN the list keeps only the breather`() {
        assertEquals(8f, listEndReserve(progress = 0f, rowHeightPx = 56f, breatherPx = 8f), 0.001f)
        assertEquals(8f, listEndReserve(progress = 0.1f, rowHeightPx = 56f, breatherPx = 8f), 0.001f)
    }
}
