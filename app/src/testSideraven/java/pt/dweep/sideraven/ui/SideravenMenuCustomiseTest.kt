/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import mozilla.components.compose.base.text.Text as MenuText
import mozilla.components.compose.menu.data.ExpandableMenuItem
import mozilla.components.compose.menu.data.MenuItem
import mozilla.components.compose.menu.data.MenuItemActionButton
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pt.dweep.sideraven.theme.SideravenTheme
import pt.dweep.sideraven.ui.menu.SideravenBrowserMenu
import pt.dweep.sideraven.ui.menu.SideravenMenuForm
import pt.dweep.sideraven.ui.menu.SideravenMenuOrderStore
import pt.dweep.sideraven.ui.menu.SideravenMenuTestTag
import pt.dweep.sideraven.ui.menu.applyMenuOrder
import pt.dweep.sideraven.ui.menu.buildSideravenBrowserMenuDisplay
import pt.dweep.sideraven.ui.menu.menuItemIdentity
import pt.dweep.sideraven.ui.menu.moveMenuKeys

/** Ticket 21b: the 3-dot menu's customise mode, drag-reorder and persisted order. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp")
class SideravenMenuCustomiseTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val events = mutableListOf<MenuEvent>()

    private fun tile(title: String, event: MenuEvent): StandardMenuItem =
        StandardMenuItem(
            title = MenuItemTitle(MenuText.String(title)),
            icon = MenuItemIconRes(iconsR.drawable.mozac_ic_globe_24),
            onClickEvent = event,
        )

    private fun row(title: String, event: MenuEvent): StandardMenuItem =
        StandardMenuItem(
            title = MenuItemTitle(MenuText.String(title)),
            icon = MenuItemIconRes(iconsR.drawable.mozac_ic_globe_24),
            onClickEvent = event,
        )

    private val tiles =
        listOf(
            tile("History", HistoryClicked),
            tile("Bookmarks", BookmarksClicked),
            tile("Downloads", DownloadsClicked),
            tile("Passwords", PasswordsClicked),
        )
    private val rows =
        listOf(
            row("Settings", SettingsClicked),
            row("Quit", QuitClicked),
            row("Customise", CustomiseClicked),
        )
    private val state =
        MenuState(
            menuGroups =
                listOf(
                    MenuItemsGroup.Grid(id = "tiles", items = tiles),
                    MenuItemsGroup.Row(id = "rows", items = rows),
                ),
        )

    private fun newStore(): SideravenMenuOrderStore {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("sideraven_menu_order_test_${System.nanoTime()}", Context.MODE_PRIVATE)
        return SideravenMenuOrderStore(prefs)
    }

    private fun recording(): List<Middleware<MenuState, MenuAction>> =
        listOf { _, next, action ->
            if (action is MenuEvent) events += action
            next(action)
        }

    private fun show(
        store: SideravenMenuOrderStore = newStore(),
        menuState: MenuState = state,
    ): MenuStore {
        val menuStore = MenuStore(initialState = menuState, middleware = recording())
        composeRule.setContent {
            SideravenTheme {
                Box(Modifier.size(360.dp, 720.dp)) {
                    SideravenBrowserMenu(
                        store = menuStore,
                        modifier = Modifier.fillMaxSize(),
                        form = SideravenMenuForm.Tablet,
                        orderStore = store,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        return menuStore
    }

    private fun SemanticsNodeInteraction.actions() =
        fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).orEmpty()

    private fun MenuItem.titleText(): String =
        when (val text = title.text) {
            is MenuText.String -> text.value
            is MenuText.Resource -> "res:${text.value}"
        }

    private fun SemanticsNodeInteraction.act(label: String) {
        actions().single { it.label == label }.action()
        composeRule.waitForIdle()
    }

    @Test
    fun `saved order reorders tiles and rows and appends unknown new items in their default place`() {
        val order =
            listOf(
                menuItemIdentity(tiles[2]),
                menuItemIdentity(tiles[0]),
                menuItemIdentity(tiles[1]),
                menuItemIdentity(rows[2]),
                menuItemIdentity(rows[0]),
            )

        val display = buildSideravenBrowserMenuDisplay(state, order)

        assertEquals(listOf("Downloads", "History", "Bookmarks", "Passwords"), display.tiles.map { it.titleText() })
        assertEquals(
            listOf("Customise", "Settings", "Quit"),
            display.scrollGroups.single().items.map { it.titleText() },
        )
    }

    @Test
    fun `a saved order never resurrects items hidden by section customisation`() {
        val hiddenOrder =
            listOf(
                menuItemIdentity(tiles[0]),
                menuItemIdentity(rows[1]),
                menuItemIdentity(rows[0]),
            )
        val visibleOnly =
            MenuState(menuGroups = listOf(MenuItemsGroup.Row(id = "rows", items = listOf(rows[0], rows[1]))))

        val display = buildSideravenBrowserMenuDisplay(visibleOnly, hiddenOrder)

        assertTrue(display.tiles.isEmpty())
        assertEquals(
            listOf("Quit", "Settings"),
            display.scrollGroups.single().items.map { it.titleText() },
        )
    }

    @Test
    fun `moving visible keys keeps the other groups' relative order`() {
        val tileKeys = tiles.map(::menuItemIdentity)
        val rowKeys = rows.map(::menuItemIdentity)
        val current = tileKeys + rowKeys

        val moved = moveMenuKeys(current, rowKeys, from = 0, to = 2)

        assertEquals(tileKeys + listOf(rowKeys[1], rowKeys[2], rowKeys[0]), moved)
        assertEquals(current, moveMenuKeys(current, rowKeys, from = 1, to = 1))
    }

    @Test
    fun `applyMenuOrder ignores missing keys and keeps relative default order`() {
        val ordered = applyMenuOrder(tiles, listOf(menuItemIdentity(tiles[3]), menuItemIdentity(tiles[1])))

        assertEquals(listOf("Passwords", "Bookmarks", "History", "Downloads"), ordered.map { it.titleText() })
    }

    @Test
    fun `the order store persists and resets the chosen order`() {
        val store = newStore()
        assertTrue(store.load().isEmpty())

        val order = listOf("one", "two", "three")
        store.save(order)

        assertEquals(order, store.load())
        store.reset()
        assertTrue(store.load().isEmpty())
    }

    @Test
    fun `customise mode disables item clicks, moves tiles by TalkBack action and persists the order`() {
        val store = newStore()
        show(store)

        composeRule.onNodeWithTag(SideravenMenuTestTag.CUSTOMISE).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(SideravenMenuTestTag.HINT).assertExists()
        composeRule.onNodeWithTag(SideravenMenuTestTag.DONE).assertExists()
        composeRule.onNodeWithTag(SideravenMenuTestTag.RESET).assertExists()

        val history = composeRule.onNodeWithContentDescription("History")
        assertNull(history.fetchSemanticsNode().config.getOrNull(SemanticsActions.OnClick))
        assertFalse("Move earlier" in history.actions().map { it.label })
        assertEquals(listOf("Move later"), history.actions().map { it.label })

        history.act("Move later")

        val tileKeys = tiles.map(::menuItemIdentity)
        assertEquals(listOf(tileKeys[1], tileKeys[0], tileKeys[2], tileKeys[3]), store.load())
        assertEquals(emptyList<MenuEvent>(), events)
        val bookmarks = composeRule.onNodeWithContentDescription("Bookmarks").getUnclippedBoundsInRoot()
        val historyAfter = composeRule.onNodeWithContentDescription("History").getUnclippedBoundsInRoot()
        assertTrue(bookmarks.left < historyAfter.left)

        composeRule.onNodeWithTag(SideravenMenuTestTag.DONE).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(SideravenMenuTestTag.CUSTOMISE).assertExists()
        composeRule.onNodeWithTag(SideravenMenuTestTag.HINT).assertDoesNotExist()
    }

    @Test
    fun `dragging a tile in customise mode rearranges and persists it`() {
        val store = newStore()
        show(store)
        composeRule.onNodeWithTag(SideravenMenuTestTag.CUSTOMISE).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("History").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(width.toFloat(), 0f), delayMillis = 80)
            moveBy(Offset(width.toFloat(), 0f), delayMillis = 80)
            moveBy(Offset(width.toFloat(), 0f), delayMillis = 80)
            up()
        }
        composeRule.waitForIdle()

        val tileKeys = tiles.map(::menuItemIdentity)
        assertEquals(listOf(tileKeys[1], tileKeys[2], tileKeys[3], tileKeys[0]), store.load())
        val history = composeRule.onNodeWithContentDescription("History").getUnclippedBoundsInRoot()
        val downloads = composeRule.onNodeWithContentDescription("Downloads").getUnclippedBoundsInRoot()
        assertTrue(downloads.left < history.left)
    }

    @Test
    fun `row TalkBack moves reorder text rows and keep the persisted tile order`() {
        val store = newStore()
        store.save(tiles.map(::menuItemIdentity))
        show(store)
        composeRule.onNodeWithTag(SideravenMenuTestTag.CUSTOMISE).performClick()
        composeRule.waitForIdle()

        val quit = composeRule.onNodeWithText("Quit")
        assertNull(quit.fetchSemanticsNode().config.getOrNull(SemanticsActions.OnClick))
        assertTrue("Move earlier" in quit.actions().map { it.label })
        quit.act("Move earlier")

        val tileKeys = tiles.map(::menuItemIdentity)
        val rowKeys = rows.map(::menuItemIdentity)
        assertEquals(tileKeys + listOf(rowKeys[1], rowKeys[0], rowKeys[2]), store.load())
        val settings = composeRule.onNodeWithText("Settings").getUnclippedBoundsInRoot()
        val quitAfter = composeRule.onNodeWithText("Quit").getUnclippedBoundsInRoot()
        assertTrue(quitAfter.top < settings.top)
        assertEquals(emptyList<MenuEvent>(), events)
    }

    @Test
    fun `dragging a text row rearranges it`() {
        val store = newStore()
        show(store)
        composeRule.onNodeWithTag(SideravenMenuTestTag.CUSTOMISE).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Quit").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(0f, -height.toFloat() * 0.7f), delayMillis = 80)
            moveBy(Offset(0f, -height.toFloat() * 0.7f), delayMillis = 80)
            up()
        }
        composeRule.waitForIdle()

        val rowKeys = rows.map(::menuItemIdentity)
        assertEquals(listOf(rowKeys[1], rowKeys[0], rowKeys[2]), store.load())
        val settings = composeRule.onNodeWithText("Settings").getUnclippedBoundsInRoot()
        val quit = composeRule.onNodeWithText("Quit").getUnclippedBoundsInRoot()
        assertTrue(quit.top < settings.top)
    }

    @Test
    fun `vertical swipes in customise mode scroll the list instead of reordering items`() {
        val store = newStore()
        val manyRows =
            MenuState(
                menuGroups =
                    listOf(
                        MenuItemsGroup.Grid(id = "tiles", items = tiles),
                        MenuItemsGroup.Row(
                            id = "rows",
                            items = (0 until 24).map { index -> row("Row $index", QuitClicked) },
                        ),
                    ),
            )
        show(store, manyRows)
        composeRule.onNodeWithTag(SideravenMenuTestTag.CUSTOMISE).performClick()
        composeRule.waitForIdle()

        val firstRowBefore = composeRule.onNodeWithText("Row 0").getUnclippedBoundsInRoot()
        composeRule.onNodeWithText("Row 0").performTouchInput {
            down(center)
            moveBy(Offset(0f, -height.toFloat() * 3f), delayMillis = 90)
            moveBy(Offset(0f, -height.toFloat() * 3f), delayMillis = 90)
            moveBy(Offset(0f, -height.toFloat() * 3f), delayMillis = 90)
            up()
        }
        composeRule.waitForIdle()

        assertTrue("scrolling must not reorder rows", store.load().isEmpty())
        val firstRowAfter = composeRule.onNodeWithText("Row 0").getUnclippedBoundsInRoot()
        assertTrue(
            "vertical swipe should scroll the list up: ${firstRowAfter.top} vs ${firstRowBefore.top}",
            firstRowAfter.top < firstRowBefore.top - 40.dp,
        )
    }

    @Test
    fun `reset order restores the default order and clears storage while Done leaves customise mode`() {
        val store = newStore()
        store.save(listOf(menuItemIdentity(tiles[3]), menuItemIdentity(tiles[0])))
        show(store)
        composeRule.onNodeWithTag(SideravenMenuTestTag.CUSTOMISE).performClick()
        composeRule.waitForIdle()
        val passwordsBefore = composeRule.onNodeWithContentDescription("Passwords").getUnclippedBoundsInRoot()
        val historyBefore = composeRule.onNodeWithContentDescription("History").getUnclippedBoundsInRoot()
        assertTrue(passwordsBefore.left < historyBefore.left)

        composeRule.onNodeWithTag(SideravenMenuTestTag.RESET).performClick()
        composeRule.waitForIdle()

        assertTrue(store.load().isEmpty())
        val historyAfter = composeRule.onNodeWithContentDescription("History").getUnclippedBoundsInRoot()
        val passwordsAfter = composeRule.onNodeWithContentDescription("Passwords").getUnclippedBoundsInRoot()
        assertTrue(historyAfter.left < passwordsAfter.left)
    }

    @Test
    fun `saved order yields to a later fenix section reorder while keeping within-section order`() {
        val rowsA = listOf(row("A1", SettingsClicked), row("A2", QuitClicked))
        val rowsB = listOf(row("B1", HistoryClicked), row("B2", DownloadsClicked))
        val sections = listOf("a", "b")
        val savedOrder =
            listOf(
                menuItemIdentity(rowsA[1]),
                menuItemIdentity(rowsA[0]),
                menuItemIdentity(rowsB[0]),
                menuItemIdentity(rowsB[1]),
            )
        val sameSections = MenuState(menuGroups = listOf(MenuItemsGroup.Row(id = "a", items = rowsA), MenuItemsGroup.Row(id = "b", items = rowsB)))
        val reorderedSections = MenuState(menuGroups = listOf(MenuItemsGroup.Row(id = "b", items = rowsB), MenuItemsGroup.Row(id = "a", items = rowsA)))

        val kept = buildSideravenBrowserMenuDisplay(sameSections, savedOrder, sections)
        val reanchored = buildSideravenBrowserMenuDisplay(reorderedSections, savedOrder, sections)

        assertEquals(listOf("A2", "A1", "B1", "B2"), kept.scrollGroups.single().items.map { it.titleText() })
        assertEquals(listOf("B1", "B2", "A2", "A1"), reanchored.scrollGroups.single().items.map { it.titleText() })
    }

    @Test
    fun `action buttons are gated while customising and work again after Done`() {
        val store = newStore()
        val action =
            MenuItemActionButton(
                icon = iconsR.drawable.mozac_ic_settings_24,
                contentDescription = MenuText.String("Extension settings"),
                onClickEvent = ActionClicked,
            )
        val item =
            StandardMenuItem(
                title = MenuItemTitle(MenuText.String("Extensions")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_extension_24),
                onClickEvent = RowClicked,
                actionButton = action,
            )
        show(store, MenuState(menuGroups = listOf(MenuItemsGroup.Row(id = "rows", items = listOf(item)))))

        composeRule.onNodeWithContentDescription("Extension settings").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf<MenuEvent>(ActionClicked), events)
        events.clear()

        composeRule.onNodeWithTag(SideravenMenuTestTag.CUSTOMISE).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Extension settings").assertIsNotEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals(emptyList<MenuEvent>(), events)

        composeRule.onNodeWithTag(SideravenMenuTestTag.DONE).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Extension settings").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf<MenuEvent>(ActionClicked), events)
    }

    @Test
    fun `expanded row state follows its item identity after a reorder`() {
        val store = newStore()
        fun expandable(title: String, sub: String) =
            ExpandableMenuItem(
                title = MenuItemTitle(MenuText.String(title)),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_globe_24),
                subMenuItems =
                    listOf(
                        StandardMenuItem(
                            title = MenuItemTitle(MenuText.String(sub)),
                            icon = MenuItemIconRes(iconsR.drawable.mozac_ic_globe_24),
                            onClickEvent = QuitClicked,
                        ),
                    ),
                onClickEvent = SettingsClicked,
                hideOnExpand = false,
            )
        val a = expandable("More A", "Sub A")
        val b = expandable("More B", "Sub B")
        val menuStore = show(store, MenuState(menuGroups = listOf(MenuItemsGroup.Row(id = "rows", items = listOf(a, b)))))

        composeRule.onNodeWithText("More A").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Sub A").assertExists()

        composeRule.runOnIdle {
            menuStore.dispatch(MenuAction.Update(listOf(MenuItemsGroup.Row(id = "rows", items = listOf(b, a)))))
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Sub A").assertExists()
        composeRule.onNodeWithText("Sub B").assertDoesNotExist()
    }

    private data object HistoryClicked : MenuEvent

    private data object BookmarksClicked : MenuEvent

    private data object DownloadsClicked : MenuEvent

    private data object PasswordsClicked : MenuEvent

    private data object SettingsClicked : MenuEvent

    private data object QuitClicked : MenuEvent

    private data object RowClicked : MenuEvent

    private data object ActionClicked : MenuEvent

    private data object CustomiseClicked : MenuEvent
}
