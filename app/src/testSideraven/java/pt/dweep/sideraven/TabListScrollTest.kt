/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import org.junit.Assert.assertEquals
import org.junit.Test

/** Ticket 40: where the Tab List lands when it opens. */
class TabListScrollTest {
    @Test
    fun `GIVEN the active tab has a row THEN the list targets it`() {
        assertEquals(5, listScrollTarget(activeIndex = 2, tabsCount = 5, tabsStart = 3, bottomUp = false, newTabsAtEnd = false))
        assertEquals(5, listScrollTarget(activeIndex = 2, tabsCount = 5, tabsStart = 3, bottomUp = true, newTabsAtEnd = true))
    }

    @Test
    fun `GIVEN the active tab is a pin or Essential with new tabs at the end THEN the list targets the new-tab end`() {
        assertEquals(4, listScrollTarget(activeIndex = null, tabsCount = 2, tabsStart = 3, bottomUp = true, newTabsAtEnd = true))
    }

    @Test
    fun `GIVEN no ordinary tabs and new tabs at the end THEN the target still lands inside the list`() {
        assertEquals(2, listScrollTarget(activeIndex = null, tabsCount = 0, tabsStart = 3, bottomUp = true, newTabsAtEnd = true))
        assertEquals(0, listScrollTarget(activeIndex = null, tabsCount = 0, tabsStart = 1, bottomUp = false, newTabsAtEnd = true))
    }

    @Test
    fun `GIVEN new tabs at the start THEN the list targets the start end`() {
        assertEquals(3, listScrollTarget(activeIndex = null, tabsCount = 4, tabsStart = 3, bottomUp = true, newTabsAtEnd = false))
        assertEquals(0, listScrollTarget(activeIndex = null, tabsCount = 4, tabsStart = 1, bottomUp = false, newTabsAtEnd = false))
    }

    @Test
    fun `GIVEN the active row above the viewport THEN the pill points up`() {
        assertEquals(ActiveOverflow.Above, activeOverflow(activeRow = 2, firstVisible = 10, lastVisible = 20))
    }

    @Test
    fun `GIVEN the active row below the viewport THEN the pill points down`() {
        assertEquals(ActiveOverflow.Below, activeOverflow(activeRow = 30, firstVisible = 10, lastVisible = 20))
    }

    @Test
    fun `GIVEN the active row inside the viewport THEN no pill is needed`() {
        assertEquals(ActiveOverflow.None, activeOverflow(activeRow = 15, firstVisible = 10, lastVisible = 20))
    }

    @Test
    fun `GIVEN no active row or no viewport THEN no pill`() {
        assertEquals(ActiveOverflow.None, activeOverflow(activeRow = null, firstVisible = 10, lastVisible = 20))
        assertEquals(ActiveOverflow.None, activeOverflow(activeRow = 15, firstVisible = null, lastVisible = null))
    }
}
