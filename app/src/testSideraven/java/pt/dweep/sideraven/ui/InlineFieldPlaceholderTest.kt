/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import pt.dweep.sideraven.theme.SideravenTheme

/** The Search Pop-up field's placeholder sits where typed text will. */
@RunWith(AndroidJUnit4::class)
class InlineFieldPlaceholderTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun show(query: String) {
        composeRule.setContent {
            SideravenTheme {
                InlineCompletingField(
                    query = query,
                    preview = null,
                    placeholder = "Search",
                    autocomplete = { null },
                    onTextMirror = {},
                    onCommit = {},
                    onKey = { false },
                    controller = FieldController(),
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun `the placeholder is centred on the field and inset like its text`() {
        show(query = "")
        val field = composeRule.onNodeWithTag(SidebarTestTag.SEARCH_FIELD).getUnclippedBoundsInRoot()
        val placeholder = composeRule.onNodeWithText("Search").getUnclippedBoundsInRoot()
        assertEquals((field.top + field.bottom).value / 2, (placeholder.top + placeholder.bottom).value / 2, 1f)
        assertEquals(field.left + 8.dp, placeholder.left)
    }

    @Test
    fun `with a query there is no placeholder`() {
        show(query = "cats")
        composeRule.onAllNodesWithText("Search").assertCountEquals(0)
    }
}
