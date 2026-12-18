/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import mozilla.components.feature.contextmenu.R as contextMenuR
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Ticket 42: one Sideraven notice prompt and the context-menu routing into it. */
@RunWith(AndroidJUnit4::class)
class SideravenNoticeTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        SideravenNotice.presenter = null
    }

    @After
    fun tearDown() {
        SideravenNotice.presenter = null
    }

    @Test
    fun `WHEN notices replace each other THEN only the latest prompt and action remain`() {
        val controller = SideravenNoticeController()
        var first = 0
        var second = 0

        controller.show("New tab opened", "Switch") { first++ }
        controller.show("New private tab opened", "Switch") { second++ }

        val prompt = requireNotNull(controller.prompt)
        assertEquals("New private tab opened", prompt.message)
        assertEquals("Switch", prompt.actionLabel)
        assertTrue(controller.isShowing())
        assertTrue(controller.activate())
        assertEquals(0, first)
        assertEquals(1, second)
        assertNull(controller.prompt)
        assertFalse(controller.activate())
    }

    @Test
    fun `WHEN a notice expires THEN only that same notice clears and a replaced one survives`() {
        val controller = SideravenNoticeController()
        controller.show("New tab opened", "Switch") {}
        val firstId = requireNotNull(controller.prompt).id
        controller.show("New private tab opened", "Switch") {}
        val second = requireNotNull(controller.prompt)
        assertTrue(second.id != firstId)

        assertFalse(controller.expire(firstId))
        assertEquals(second, controller.prompt)
        assertTrue(controller.expire(second.id))
        assertNull(controller.prompt)
    }

    @Test
    fun `WHEN a new tab confirmation is offered THEN the notice presenter gets its message action and callback`() {
        val controller = SideravenNoticeController()
        SideravenNotice.presenter = controller
        var switched = 0

        val routed =
            SideravenNotice.offerContextMenuMessage(
                context = context,
                text = contextMenuR.string.mozac_feature_contextmenu_snackbar_new_tab_opened,
                action = contextMenuR.string.mozac_feature_contextmenu_snackbar_action_switch,
                onAction = { switched++ },
            )

        assertTrue(routed)
        val prompt = requireNotNull(controller.prompt)
        assertEquals("New tab opened", prompt.message)
        assertEquals("Switch", prompt.actionLabel)
        assertTrue(controller.activate())
        assertEquals(1, switched)
        assertNull(controller.prompt)

        assertEquals(
            true,
            SideravenNotice.offerContextMenuMessage(
                context = context,
                text = contextMenuR.string.mozac_feature_contextmenu_snackbar_new_private_tab_opened,
                action = contextMenuR.string.mozac_feature_contextmenu_snackbar_action_switch,
                onAction = {},
            ),
        )
        assertEquals("New private tab opened", requireNotNull(controller.prompt).message)
    }

    @Test
    fun `WHEN other context-menu snackbars or no host are present THEN Fenix keeps them`() {
        val controller = SideravenNoticeController()
        SideravenNotice.presenter = controller

        val copied =
            SideravenNotice.offerContextMenuMessage(
                context = context,
                text = contextMenuR.string.mozac_feature_contextmenu_snackbar_link_copied,
                action = 0,
                onAction = null,
            )

        assertFalse(copied)
        assertNull(controller.prompt)

        SideravenNotice.presenter = null
        val newTab =
            SideravenNotice.offerContextMenuMessage(
                context = context,
                text = contextMenuR.string.mozac_feature_contextmenu_snackbar_new_tab_opened,
                action = contextMenuR.string.mozac_feature_contextmenu_snackbar_action_switch,
                onAction = {},
            )
        assertFalse(newTab)
    }
}
