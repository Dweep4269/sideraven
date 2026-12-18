/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import mozilla.components.compose.base.text.Text as MenuText
import mozilla.components.compose.menu.data.MenuItem
import mozilla.components.compose.menu.data.MenuItemTitle
import mozilla.components.compose.menu.data.MenuItemsGroup
import mozilla.components.compose.menu.data.StandardMenuItem
import mozilla.components.compose.menu.store.MenuAction
import mozilla.components.compose.menu.store.MenuEvent
import mozilla.components.compose.menu.store.MenuState
import mozilla.components.compose.menu.store.MenuStore
import mozilla.components.compose.menu.ui.MenuItemIconRes
import mozilla.components.lib.state.Middleware
import mozilla.components.ui.icons.R as iconsR
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pt.dweep.sideraven.theme.SideravenTheme
import pt.dweep.sideraven.ui.menu.SideravenBrowserMenu
import pt.dweep.sideraven.ui.menu.SideravenMenuForm
import pt.dweep.sideraven.ui.menu.SideravenMenuTestTag

/** Ticket 49: phone 3-dot menu tiles fill/centre the panel and scale their icons; tablet stays compact. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp")
class SideravenMenuTileScaleTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun tile(index: Int): MenuItem =
        StandardMenuItem(
            title = MenuItemTitle(MenuText.String("Tile $index")),
            icon = MenuItemIconRes(iconsR.drawable.mozac_ic_globe_24),
            onClickEvent = OtherClicked,
        )

    private fun show(
        form: SideravenMenuForm,
        width: Dp,
        count: Int = 5,
    ) {
        val items = (1..count).map(::tile)
        val store =
            MenuStore(
                initialState = MenuState(menuGroups = listOf(MenuItemsGroup.Grid(id = "grid", items = items))),
                middleware = listOf<Middleware<MenuState, MenuAction>> { _, next, action -> next(action) },
            )
        composeRule.setContent {
            SideravenTheme {
                Box(Modifier.size(width, 600.dp)) {
                    SideravenBrowserMenu(
                        store = store,
                        modifier = Modifier.fillMaxSize(),
                        form = form,
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun iconSizeDp(tag: String): Float {
        val nodes = composeRule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
        val density = nodes.first().layoutInfo.density
        return with(density) { nodes.first().size.width.toDp().value }
    }

    @Test
    fun `phone portrait tiles fill the panel width and their icons scale with them`() {
        show(SideravenMenuForm.Phone, width = 411.dp)

        val first = composeRule.onNodeWithContentDescription("Tile 1").getUnclippedBoundsInRoot()
        val fifth = composeRule.onNodeWithContentDescription("Tile 5").getUnclippedBoundsInRoot()
        val tileWidth = (fifth.right - fifth.left).value

        // 411dp panel minus 2 x 16dp padding = 379dp for five 8dp-gapped columns: 69.4dp each
        // (within a dp of px rounding at the test density).
        assertEquals(69.4f, tileWidth, 1.1f)
        assertEquals(16f, first.left.value, 1.1f)
        assertEquals(395f, fifth.right.value, 1.1f)
        assertEquals(69.4f * 22f / 58f, iconSizeDp(SideravenMenuTestTag.TILE_ICON), 1.1f)
    }

    @Test
    fun `phone landscape tiles stop at 72dp and the grid is centered instead of left anchored`() {
        show(SideravenMenuForm.Phone, width = 780.dp)

        val first = composeRule.onNodeWithContentDescription("Tile 1").getUnclippedBoundsInRoot()
        val fifth = composeRule.onNodeWithContentDescription("Tile 5").getUnclippedBoundsInRoot()
        val tileWidth = (fifth.right - fifth.left).value

        // 780dp panel minus 32dp padding = 748dp content. Five 72dp tiles and four 8dp gaps are 392dp,
        // centered: 16 + (748 - 392) / 2 = 194dp.
        assertEquals(72f, tileWidth, 0.6f)
        assertEquals(194f, first.left.value, 0.6f)
        assertEquals(586f, fifth.right.value, 0.6f)
        assertEquals(72f * 22f / 58f, iconSizeDp(SideravenMenuTestTag.TILE_ICON), 0.6f)
        assertEquals(72f * 18f / 58f, iconSizeDp(SideravenMenuTestTag.CUSTOMISE_ICON), 0.6f)
    }

    @Test
    fun `tablet tiles keep the compact 58dp look and fixed icon and customise glyph sizes`() {
        show(SideravenMenuForm.Tablet, width = 340.dp)

        val first = composeRule.onNodeWithContentDescription("Tile 1").getUnclippedBoundsInRoot()
        val fifth = composeRule.onNodeWithContentDescription("Tile 5").getUnclippedBoundsInRoot()
        val tileWidth = (fifth.right - fifth.left).value

        // Tablet keeps its left-aligned 4-column grid at the panel padding with 58dp capped tiles.
        assertEquals(58f, tileWidth, 0.6f)
        assertEquals(20f, first.left.value, 0.6f)
        assertEquals(22f, iconSizeDp(SideravenMenuTestTag.TILE_ICON), 0.6f)
        assertEquals(18f, iconSizeDp(SideravenMenuTestTag.CUSTOMISE_ICON), 0.6f)
    }

    private data object OtherClicked : MenuEvent
}
