/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Full screen setting: switching tabs must not re-show the hidden system bars. */
class SidebarFullScreenTest {
    @Test
    fun `GIVEN no video is fullscreen THEN a tab switch does not exit fullscreen`() {
        assertFalse(tabSwitchLeavesFullScreen(sideravenFullScreen = false, featureFullScreen = false))
    }

    @Test
    fun `GIVEN a video is fullscreen THEN a tab switch leaves fullscreen`() {
        assertTrue(tabSwitchLeavesFullScreen(sideravenFullScreen = true, featureFullScreen = false))
        assertTrue(tabSwitchLeavesFullScreen(sideravenFullScreen = false, featureFullScreen = true))
        assertTrue(tabSwitchLeavesFullScreen(sideravenFullScreen = true, featureFullScreen = true))
    }
}
