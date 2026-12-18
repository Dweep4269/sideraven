/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import mozilla.components.compose.base.text.Text as MenuText
import mozilla.components.compose.menu.data.BannerMenuItem
import mozilla.components.compose.menu.data.ExpandableMenuItem
import mozilla.components.compose.menu.data.MenuAttribution
import mozilla.components.compose.menu.data.MenuItem
import mozilla.components.compose.menu.data.MenuItemActionButton
import mozilla.components.compose.menu.data.MenuItemBadge
import mozilla.components.compose.menu.data.MenuItemSummary
import mozilla.components.compose.menu.data.MenuItemTitle
import mozilla.components.compose.menu.data.MenuItemsGroup
import mozilla.components.compose.menu.data.StandardMenuItem
import mozilla.components.compose.menu.store.MenuAction
import mozilla.components.compose.menu.store.MenuEvent
import mozilla.components.compose.menu.store.MenuState
import mozilla.components.compose.menu.store.MenuStore
import mozilla.components.compose.menu.ui.MenuItemIconBitmap
import mozilla.components.compose.menu.ui.MenuItemIconDrawable
import mozilla.components.compose.menu.ui.MenuItemIconRes
import mozilla.components.compose.menu.ui.MenuItemState
import mozilla.components.lib.state.Middleware
import mozilla.components.ui.icons.R as iconsR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.components.menu.MenuTestTag
import org.robolectric.annotation.Config
import pt.dweep.sideraven.theme.SideravenTheme
import pt.dweep.sideraven.ui.menu.SideravenBrowserMenu
import pt.dweep.sideraven.ui.menu.SideravenMenuForm
import pt.dweep.sideraven.ui.menu.SideravenMenuTestTag
import pt.dweep.sideraven.ui.menu.buildSideravenBrowserMenuDisplay

/** The Sideraven 3-dot panel over Fenix's MenuState (menu 02). */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp")
class SideravenBrowserMenuTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val events = mutableListOf<MenuEvent>()

    private fun setMenu(
        groups: List<MenuItemsGroup>,
        attribution: MenuAttribution? = null,
        form: SideravenMenuForm = SideravenMenuForm.Tablet,
        width: Dp = 360.dp,
        height: Dp = 600.dp,
    ): MenuStore {
        val store =
            MenuStore(
                initialState = MenuState(menuGroups = groups, attribution = attribution),
                middleware = recording(events),
            )
        composeRule.setContent {
            SideravenTheme(darkTheme = true) {
                Box(Modifier.size(width, height)) {
                    SideravenBrowserMenu(
                        store = store,
                        modifier = Modifier.fillMaxSize().testTag(MenuTestTag.MAIN_MENU),
                        form = form,
                    )
                }
            }
        }
        return store
    }

    private fun recording(tracker: MutableList<MenuEvent>): List<Middleware<MenuState, MenuAction>> =
        listOf { _, next, action ->
            if (action is MenuEvent) tracker += action
            next(action)
        }

    @Test
    fun `rows render title summary badge new indicator and trailing icon with the main menu tag`() {
        val item =
            StandardMenuItem(
                title = MenuItemTitle(MenuText.String("IP Protection")),
                summary = MenuItemSummary(MenuText.String("Protected")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_globe_24),
                badge = MenuItemBadge(MenuText.String("ACTIVE")),
                showNewIndicator = true,
                trailingIcon = iconsR.drawable.mozac_ic_chevron_right_24,
                onClickEvent = OnClick,
            )
        setMenu(listOf(MenuItemsGroup.Row(id = "rows", items = listOf(item))))

        composeRule.onNodeWithTag(MenuTestTag.MAIN_MENU).assertExists()
        composeRule.onNodeWithText("IP Protection").assertIsDisplayed()
        composeRule.onNodeWithText("Protected").assertExists()
        composeRule.onNodeWithText("ACTIVE").assertExists()
        composeRule.onNodeWithText("New").assertExists()
    }

    @Test
    fun `switch rows announce the badge as their state and keep their role`() {
        val item =
            StandardMenuItem(
                title = MenuItemTitle(MenuText.String("Wi-Fi only")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_globe_24),
                role = Role.Switch,
                badge = MenuItemBadge(MenuText.String("On")),
                onClickEvent = OnClick,
            )
        setMenu(listOf(MenuItemsGroup.Row(id = "rows", items = listOf(item))))

        composeRule
            .onNodeWithText("Wi-Fi only")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "On"))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
    }

    @Test
    fun `clicking a row dispatches its exact MenuEvent`() {
        val item =
            StandardMenuItem(
                title = MenuItemTitle(MenuText.String("Settings")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_settings_24),
                onClickEvent = RowClicked,
            )
        setMenu(listOf(MenuItemsGroup.Row(id = "rows", items = listOf(item))))

        composeRule.onNodeWithText("Settings").performClick()

        assertEquals(listOf<MenuEvent>(RowClicked), events)
    }

    @Test
    fun `long clicking a row dispatches its long click event and shown event fires on first show`() {
        val item =
            StandardMenuItem(
                title = MenuItemTitle(MenuText.String("Back")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_back_24),
                onClickEvent = RowClicked,
                onLongClickEvent = RowLongClicked,
                onShownEvent = RowShown,
            )
        setMenu(listOf(MenuItemsGroup.Row(id = "rows", items = listOf(item))))

        composeRule.onNodeWithText("Back").performTouchInput { longClick() }

        assertTrue(RowShown in events)
        assertTrue(RowLongClicked in events)
        assertTrue(RowClicked !in events)
    }

    @Test
    fun `long clicking a row ticks once with one haptic through combinedClickable`() {
        val ticks = mutableListOf<HapticFeedbackType>()
        val fake =
            object : HapticFeedback {
                override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                    ticks += hapticFeedbackType
                }
            }
        val item =
            StandardMenuItem(
                title = MenuItemTitle(MenuText.String("Back")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_back_24),
                onClickEvent = RowClicked,
                onLongClickEvent = RowLongClicked,
            )
        val store =
            MenuStore(
                initialState = MenuState(menuGroups = listOf(MenuItemsGroup.Row(id = "rows", items = listOf(item)))),
                middleware = recording(events),
            )
        composeRule.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides fake) {
                SideravenTheme(darkTheme = true) {
                    Box(Modifier.size(360.dp, 600.dp)) {
                        SideravenBrowserMenu(
                            store = store,
                            modifier = Modifier.fillMaxSize().testTag(MenuTestTag.MAIN_MENU),
                            form = SideravenMenuForm.Tablet,
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithText("Back").performTouchInput { longClick() }
        composeRule.waitForIdle()

        assertTrue(RowLongClicked in events)
        assertEquals(listOf<HapticFeedbackType>(HapticFeedbackType.LongPress), ticks)
    }

    @Test
    fun `disabled row exposes disabled semantics and ignores clicks`() {
        val item =
            StandardMenuItem(
                title = MenuItemTitle(MenuText.String("Disabled item")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_globe_24),
                onClickEvent = RowClicked,
                state = MenuItemState.DISABLED,
            )
        setMenu(listOf(MenuItemsGroup.Row(id = "rows", items = listOf(item))))

        composeRule.onNodeWithText("Disabled item").assertIsNotEnabled().performClick()

        assertTrue(events.isEmpty())
    }

    @Test
    fun `action button dispatches only its own event and does not trigger the row`() {
        val action =
            MenuItemActionButton(
                icon = iconsR.drawable.mozac_ic_settings_24,
                contentDescription = MenuText.String("Extension settings"),
                onClickEvent = ActionClicked,
                showDivider = true,
            )
        val item =
            StandardMenuItem(
                title = MenuItemTitle(MenuText.String("Extensions")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_extension_24),
                onClickEvent = RowClicked,
                actionButton = action,
            )
        setMenu(listOf(MenuItemsGroup.Row(id = "rows", items = listOf(item))))

        composeRule.onNodeWithContentDescription("Extension settings").performClick()

        assertEquals(listOf<MenuEvent>(ActionClicked), events)
    }

    @Test
    fun `expandable item expands and collapses in place and dispatches its header event`() {
        val sub =
            StandardMenuItem(
                title = MenuItemTitle(MenuText.String("Summarize page")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_globe_24),
                onClickEvent = SubClicked,
                onShownEvent = SubShown,
            )
        val item =
            ExpandableMenuItem(
                title = MenuItemTitle(MenuText.String("More")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_ellipsis_horizontal_24),
                subMenuItems = listOf(sub),
                onClickEvent = HeaderClicked,
                hideOnExpand = false,
            )
        setMenu(listOf(MenuItemsGroup.Row(id = "rows", items = listOf(item))))

        composeRule.onNodeWithText("Summarize page").assertDoesNotExist()
        assertTrue(SubShown !in events)
        composeRule.onNodeWithText("More").performClick()
        composeRule.onNodeWithText("Summarize page").assertExists().performClick()
        composeRule.onNodeWithText("More").performClick()
        composeRule.onNodeWithText("Summarize page").assertDoesNotExist()
        assertEquals(listOf<MenuEvent>(HeaderClicked, SubClicked, HeaderClicked), events.filter { it !== SubShown })
        assertTrue(SubShown in events)
    }

    @Test
    fun `hideOnExpand expandable item replaces its header with the submenu`() {
        val sub =
            StandardMenuItem(
                title = MenuItemTitle(MenuText.String("Print")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_globe_24),
                onClickEvent = SubClicked,
            )
        val item =
            ExpandableMenuItem(
                title = MenuItemTitle(MenuText.String("More")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_ellipsis_horizontal_24),
                subMenuItems = listOf(sub),
                onClickEvent = HeaderClicked,
                hideOnExpand = true,
            )
        setMenu(listOf(MenuItemsGroup.Row(id = "rows", items = listOf(item))))

        composeRule.onNodeWithText("More").performClick()

        composeRule.onNodeWithText("More").assertDoesNotExist()
        composeRule.onNodeWithText("Print").assertExists()
        assertEquals(listOf<MenuEvent>(HeaderClicked), events)
    }

    @Test
    fun `banner click and dismiss dispatch their own events`() {
        val banner =
            BannerMenuItem(
                title = MenuItemTitle(MenuText.String("Banner title")),
                summary = MenuItemSummary(MenuText.String("Banner subtitle")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_globe_24),
                onClickEvent = BannerClicked,
                onDismissEvent = BannerDismissed,
            )
        setMenu(listOf(MenuItemsGroup.Row(id = "banner", items = listOf(banner))))

        composeRule.onNodeWithText("Banner title").assertIsDisplayed()
        composeRule.onNodeWithText("Banner subtitle").assertIsDisplayed()
        composeRule.onNodeWithText("Banner title").performClick()
        composeRule.onNodeWithContentDescription("Dismiss promotion").performClick()

        assertEquals(listOf<MenuEvent>(BannerClicked, BannerDismissed), events)
    }

    @Test
    fun `grid sections and quick toggles become the top tile grid and leave plain rows below`() {
        val grid =
            MenuItemsGroup.Grid(
                id = "navigation",
                items =
                    listOf(
                        tile("Back", iconsR.drawable.mozac_ic_back_24, BackClicked),
                        tile("Forward", iconsR.drawable.mozac_ic_forward_24, ForwardClicked),
                        tile("Share", iconsR.drawable.mozac_ic_share_android_24, ShareClicked),
                        tile("Refresh", iconsR.drawable.mozac_ic_arrow_clockwise_24, RefreshClicked),
                    ),
                isSticky = true,
            )
        val rows =
            MenuItemsGroup.Row(
                id = "rows",
                items =
                    listOf(
                        tile("Bookmark", iconsR.drawable.mozac_ic_bookmark_24, BookmarkClicked),
                        StandardMenuItem(
                            title = MenuItemTitle(MenuText.String("Find in page")),
                            icon = MenuItemIconRes(iconsR.drawable.mozac_ic_search_24),
                            onClickEvent = FindClicked,
                        ),
                        tile("Desktop site", iconsR.drawable.mozac_ic_device_desktop_24, DesktopClicked),
                    ),
            )
        setMenu(listOf(grid, rows))

        composeRule.onNodeWithContentDescription("Back").assertExists()
        composeRule.onNodeWithContentDescription("Bookmark").assertExists()
        composeRule.onNodeWithContentDescription("Desktop site").assertExists()
        composeRule.onNodeWithText("Find in page").assertExists()
        composeRule.onNodeWithContentDescription("Bookmark").performClick()
        composeRule.onNodeWithContentDescription("Desktop site").performClick()
        assertEquals(listOf<MenuEvent>(BookmarkClicked, DesktopClicked), events)

        val bookmarkBounds = composeRule.onNodeWithContentDescription("Bookmark").getUnclippedBoundsInRoot()
        val rowBounds = composeRule.onNodeWithText("Find in page").getUnclippedBoundsInRoot()
        assertTrue(bookmarkBounds.bottom <= rowBounds.top)
    }

    @Test
    fun `phone layout uses five tile columns and tablet layout uses four`() {
        val items =
            (1..6).map { index ->
                StandardMenuItem(
                    title = MenuItemTitle(MenuText.String("Tile $index")),
                    icon = MenuItemIconRes(iconsR.drawable.mozac_ic_globe_24),
                    onClickEvent = OtherClicked,
                )
            }
        setMenu(
            groups = listOf(MenuItemsGroup.Grid(id = "grid", items = items)),
            form = SideravenMenuForm.Phone,
            width = 360.dp,
        )

        val first = composeRule.onNodeWithContentDescription("Tile 1").getUnclippedBoundsInRoot()
        val fifth = composeRule.onNodeWithContentDescription("Tile 5").getUnclippedBoundsInRoot()
        val sixth = composeRule.onNodeWithContentDescription("Tile 6").getUnclippedBoundsInRoot()
        assertEquals(first.top, fifth.top)
        assertTrue(sixth.top > first.bottom)
    }

    @Test
    fun `tablet layout uses four tile columns`() {
        val items =
            (1..5).map { index ->
                StandardMenuItem(
                    title = MenuItemTitle(MenuText.String("Tile $index")),
                    icon = MenuItemIconRes(iconsR.drawable.mozac_ic_globe_24),
                    onClickEvent = OtherClicked,
                )
            }
        setMenu(
            groups = listOf(MenuItemsGroup.Grid(id = "grid", items = items)),
            form = SideravenMenuForm.Tablet,
            width = 280.dp,
        )

        val first = composeRule.onNodeWithContentDescription("Tile 1").getUnclippedBoundsInRoot()
        val fourth = composeRule.onNodeWithContentDescription("Tile 4").getUnclippedBoundsInRoot()
        val fifth = composeRule.onNodeWithContentDescription("Tile 5").getUnclippedBoundsInRoot()
        assertEquals(first.top, fourth.top)
        assertTrue(fifth.top > first.bottom)
    }

    @Test
    fun `tablet pencil sits in the empty grid slot right of the trailing tiles with no header row`() {
        val items =
            (1..10).map { index ->
                tile("Tile $index", iconsR.drawable.mozac_ic_globe_24, OtherClicked)
            }
        setMenu(
            groups = listOf(MenuItemsGroup.Grid(id = "grid", items = items)),
            form = SideravenMenuForm.Tablet,
            width = 360.dp,
        )

        val first = composeRule.onNodeWithContentDescription("Tile 1").getUnclippedBoundsInRoot()
        val ninth = composeRule.onNodeWithContentDescription("Tile 9").getUnclippedBoundsInRoot()
        val tenth = composeRule.onNodeWithContentDescription("Tile 10").getUnclippedBoundsInRoot()
        val pencil = composeRule.onNodeWithContentDescription("Customise menu").getUnclippedBoundsInRoot()

        assertTrue("the grid starts at the panel padding, without a separate pencil row", first.top < 24.dp)
        assertEquals(ninth.top.value, pencil.top.value, 1f)
        assertEquals(tenth.top.value, pencil.top.value, 1f)
        assertTrue("pencil must be immediately right of the trailing tile", pencil.left >= tenth.right)
        assertEquals(10f, (pencil.left - tenth.right).value, 1.5f)
        assertEquals((tenth.right - tenth.left).value, (pencil.right - pencil.left).value, 1f)
        assertTrue(pencil.right - pencil.left < 58.1.dp)
    }

    @Test
    fun `phone pencil follows the trailing tile in the next empty grid slot`() {
        val items =
            (1..10).map { index ->
                tile("Tile $index", iconsR.drawable.mozac_ic_globe_24, OtherClicked)
            }
        setMenu(
            groups = listOf(MenuItemsGroup.Grid(id = "grid", items = items)),
            form = SideravenMenuForm.Phone,
            width = 360.dp,
        )

        val first = composeRule.onNodeWithContentDescription("Tile 1").getUnclippedBoundsInRoot()
        val tenth = composeRule.onNodeWithContentDescription("Tile 10").getUnclippedBoundsInRoot()
        val pencil = composeRule.onNodeWithContentDescription("Customise menu").getUnclippedBoundsInRoot()

        assertTrue("pencil moves to the next phone row after a full row", pencil.top > tenth.bottom)
        assertEquals(first.left.value, pencil.left.value, 1f)
        assertEquals((tenth.right - tenth.left).value, (pencil.right - pencil.left).value, 1f)
        composeRule
            .onNodeWithContentDescription("Customise menu")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
    }

    @Test
    fun `pencil button enters customise mode and then Done restores it`() {
        val items =
            listOf(
                tile("History", iconsR.drawable.mozac_ic_globe_24, OtherClicked),
                tile("Bookmarks", iconsR.drawable.mozac_ic_globe_24, OtherClicked),
            )
        setMenu(groups = listOf(MenuItemsGroup.Grid(id = "grid", items = items)))

        composeRule.onNodeWithTag(SideravenMenuTestTag.CUSTOMISE).assertExists()
        composeRule.onNodeWithContentDescription("Customise menu").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(SideravenMenuTestTag.HINT).assertExists()
        composeRule.onNodeWithTag(SideravenMenuTestTag.DONE).assertExists()
        composeRule.onNodeWithTag(SideravenMenuTestTag.RESET).assertExists()
        composeRule.onNodeWithTag(SideravenMenuTestTag.CUSTOMISE).assertDoesNotExist()

        composeRule.onNodeWithTag(SideravenMenuTestTag.DONE).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(SideravenMenuTestTag.CUSTOMISE).assertExists()
    }

    @Test
    fun `sticky header and footer stay outside the scrolling list`() {
        val header =
            MenuItemsGroup.Grid(
                id = "header",
                items = listOf(tile("Header", iconsR.drawable.mozac_ic_globe_24, HeaderClickedSticky)),
                isSticky = true,
            )
        val body =
            MenuItemsGroup.Row(
                id = "body",
                items =
                    (0 until 20).map { index ->
                        StandardMenuItem(
                            title = MenuItemTitle(MenuText.String("Item $index")),
                            icon = MenuItemIconRes(iconsR.drawable.mozac_ic_globe_24),
                            onClickEvent = OtherClicked,
                        )
                    },
            )
        val footer =
            MenuItemsGroup.Grid(
                id = "footer",
                items = listOf(tile("Footer", iconsR.drawable.mozac_ic_globe_24, FooterClicked)),
                isSticky = true,
            )
        setMenu(listOf(header, body, footer), height = 300.dp)

        val headerBefore = composeRule.onNodeWithContentDescription("Header").getUnclippedBoundsInRoot()
        val footerBefore = composeRule.onNodeWithContentDescription("Footer").getUnclippedBoundsInRoot()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Item 19"))

        composeRule.onNodeWithContentDescription("Header").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Footer").assertIsDisplayed()
        composeRule.onNodeWithText("Item 19").assertIsDisplayed()
        val headerAfter = composeRule.onNodeWithContentDescription("Header").getUnclippedBoundsInRoot()
        val footerAfter = composeRule.onNodeWithContentDescription("Footer").getUnclippedBoundsInRoot()
        val listBounds = composeRule.onNode(hasScrollAction()).getUnclippedBoundsInRoot()
        val lastBounds = composeRule.onNodeWithText("Item 19").getUnclippedBoundsInRoot()
        assertEquals(headerBefore.top, headerAfter.top)
        assertEquals(footerBefore.bottom, footerAfter.bottom)
        assertTrue(listBounds.bottom <= footerAfter.top + 0.5.dp)
        assertTrue(lastBounds.bottom <= listBounds.bottom + 0.5.dp)
    }

    @Test
    fun `attribution and alternative icon types render`() {
        val drawable = MenuItemIconDrawable(android.graphics.drawable.ColorDrawable(0xFF00FF00.toInt()))
        val bitmap = MenuItemIconBitmap(Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888))
        val items =
            listOf(
                StandardMenuItem(
                    title = MenuItemTitle(MenuText.String("Drawable icon")),
                    icon = drawable,
                    onClickEvent = OtherClicked,
                ),
                StandardMenuItem(
                    title = MenuItemTitle(MenuText.String("Bitmap icon")),
                    icon = bitmap,
                    onClickEvent = OtherClicked,
                ),
                StandardMenuItem(
                    title = MenuItemTitle(MenuText.String("Warning state")),
                    summary = MenuItemSummary(MenuText.String("Needs attention"), state = MenuItemState.WARNING),
                    icon = MenuItemIconRes(iconsR.drawable.mozac_ic_globe_24, isHighlighted = true),
                    state = MenuItemState.WARNING,
                    onClickEvent = OtherClicked,
                ),
            )
        setMenu(
            groups = listOf(MenuItemsGroup.Row(id = "rows", items = items)),
            attribution = MenuAttribution(title = MenuText.String("Powered by Mozilla"), icon = null, showAtTop = false),
        )

        composeRule.onNodeWithText("Drawable icon").assertExists()
        composeRule.onNodeWithText("Bitmap icon").assertExists()
        composeRule.onNodeWithText("Warning state").assertExists()
        composeRule.onNodeWithText("Needs attention").assertExists()
        composeRule.onNodeWithText("Powered by Mozilla").assertExists()
    }

    @Test
    fun `empty menu state renders without failure`() {
        setMenu(emptyList())
        composeRule.onNodeWithTag(MenuTestTag.MAIN_MENU).assertExists()
        composeRule.onAllNodesWithText("Back").assertCountEquals(0)
    }

    @Test
    fun `grid items without icons and banners fall back into rows and still dispatch`() {
        val textOnly =
            StandardMenuItem(
                title = MenuItemTitle(MenuText.String("Text only")),
                onClickEvent = TextOnlyClicked,
            )
        val banner =
            BannerMenuItem(
                title = MenuItemTitle(MenuText.String("Grid banner")),
                summary = MenuItemSummary(MenuText.String("Grid banner detail")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_globe_24),
                onClickEvent = BannerClicked,
                onDismissEvent = BannerDismissed,
            )
        val grid =
            MenuItemsGroup.Grid(
                id = "grid",
                items = listOf(tile("Share", iconsR.drawable.mozac_ic_share_android_24, ShareClicked), textOnly, banner),
            )
        val display = buildSideravenBrowserMenuDisplay(MenuState(menuGroups = listOf(grid)))
        assertEquals(1, display.tiles.size)
        val fallback = display.scrollGroups.single()
        assertEquals(listOf<MenuItem>(textOnly, banner), fallback.items)

        setMenu(listOf(grid))

        composeRule.onNodeWithContentDescription("Share").assertExists()
        composeRule.onNodeWithText("Text only").assertIsDisplayed()
        composeRule.onNodeWithText("Grid banner").assertIsDisplayed()
        composeRule.onNodeWithText("Grid banner detail").assertExists()
        composeRule.onNodeWithText("Text only").performClick()
        composeRule.onNodeWithText("Grid banner").performClick()

        assertEquals(listOf<MenuEvent>(TextOnlyClicked, BannerClicked), events)
    }

    @Test
    fun `equal title submenu rows use index keys and both dispatch`() {
        val first =
            StandardMenuItem(
                title = MenuItemTitle(MenuText.String("Duplicate")),
                summary = MenuItemSummary(MenuText.String("First summary")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_globe_24),
                onClickEvent = SubClicked,
            )
        val second =
            StandardMenuItem(
                title = MenuItemTitle(MenuText.String("Duplicate")),
                summary = MenuItemSummary(MenuText.String("Second summary")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_globe_24),
                onClickEvent = OtherClicked,
            )
        val item =
            ExpandableMenuItem(
                title = MenuItemTitle(MenuText.String("More")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_ellipsis_horizontal_24),
                subMenuItems = listOf(first, second),
                onClickEvent = HeaderClicked,
                hideOnExpand = false,
            )
        setMenu(listOf(MenuItemsGroup.Row(id = "rows", items = listOf(item))))

        composeRule.onNodeWithText("More").performClick()
        composeRule.onAllNodesWithText("Duplicate").assertCountEquals(2)
        composeRule.onNodeWithText("First summary").performClick()
        composeRule.onNodeWithText("Second summary").performClick()

        assertEquals(listOf<MenuEvent>(HeaderClicked, SubClicked, OtherClicked), events)
    }

    @Test
    fun `equal title rows in a row group use index keys and both dispatch`() {
        val first =
            StandardMenuItem(
                title = MenuItemTitle(MenuText.String("Same title")),
                summary = MenuItemSummary(MenuText.String("First row")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_globe_24),
                onClickEvent = SubClicked,
            )
        val second =
            StandardMenuItem(
                title = MenuItemTitle(MenuText.String("Same title")),
                summary = MenuItemSummary(MenuText.String("Second row")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_globe_24),
                onClickEvent = OtherClicked,
            )
        setMenu(listOf(MenuItemsGroup.Row(id = "rows", items = listOf(first, second))))

        composeRule.onAllNodesWithText("Same title").assertCountEquals(2)
        composeRule.onNodeWithText("First row").performClick()
        composeRule.onNodeWithText("Second row").performClick()

        assertEquals(listOf<MenuEvent>(SubClicked, OtherClicked), events)
    }

    @Test
    fun `shown events fire once for tiles and do not repeat when quick toggles reorder`() {
        val bookmarked =
            StandardMenuItem(
                title = MenuItemTitle(MenuText.String("Bookmarked")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_bookmark_fill_24),
                onClickEvent = OtherClicked,
                onShownEvent = BookmarkedShown,
            )
        val bookmark =
            StandardMenuItem(
                title = MenuItemTitle(MenuText.String("Bookmark")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_bookmark_24),
                onClickEvent = BookmarkClicked,
                onShownEvent = BookmarkShown,
            )
        val row =
            StandardMenuItem(
                title = MenuItemTitle(MenuText.String("Find in page")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_search_24),
                onClickEvent = FindClicked,
                onShownEvent = RowShown,
            )
        val store = setMenu(listOf(MenuItemsGroup.Row(id = "rows", items = listOf(bookmarked, bookmark, row))))
        composeRule.waitForIdle()

        assertEquals(1, events.count { it === BookmarkedShown })
        assertEquals(1, events.count { it === BookmarkShown })
        assertEquals(1, events.count { it === RowShown })

        composeRule.runOnIdle {
            store.dispatch(
                MenuAction.Update(
                    listOf(MenuItemsGroup.Row(id = "rows", items = listOf(bookmark, row, bookmarked))),
                ),
            )
        }
        composeRule.waitForIdle()

        assertEquals(1, events.count { it === BookmarkedShown })
        assertEquals(1, events.count { it === BookmarkShown })
        assertEquals(1, events.count { it === RowShown })
    }

    @Test
    fun `submenu shown event fires when expanded and only once per menu open`() {
        val sub =
            StandardMenuItem(
                title = MenuItemTitle(MenuText.String("Summarize page")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_globe_24),
                onClickEvent = SubClicked,
                onShownEvent = SubShown,
            )
        val item =
            ExpandableMenuItem(
                title = MenuItemTitle(MenuText.String("More")),
                icon = MenuItemIconRes(iconsR.drawable.mozac_ic_ellipsis_horizontal_24),
                subMenuItems = listOf(sub),
                onClickEvent = HeaderClicked,
                hideOnExpand = false,
            )
        setMenu(listOf(MenuItemsGroup.Row(id = "rows", items = listOf(item))))
        composeRule.waitForIdle()
        assertTrue(SubShown !in events)

        composeRule.onNodeWithText("More").performClick()
        composeRule.waitForIdle()
        assertEquals(1, events.count { it === SubShown })

        composeRule.onNodeWithText("More").performClick()
        composeRule.onNodeWithText("More").performClick()
        composeRule.waitForIdle()
        assertEquals(1, events.count { it === SubShown })
    }

    private fun tile(title: String, icon: Int, event: MenuEvent): StandardMenuItem =
        StandardMenuItem(
            title = MenuItemTitle(MenuText.String(title)),
            icon = MenuItemIconRes(icon),
            onClickEvent = event,
        )

    private data object OnClick : MenuEvent

    private data object RowClicked : MenuEvent

    private data object RowLongClicked : MenuEvent

    private data object RowShown : MenuEvent

    private data object ActionClicked : MenuEvent

    private data object HeaderClicked : MenuEvent

    private data object SubClicked : MenuEvent

    private data object SubShown : MenuEvent

    private data object BannerClicked : MenuEvent

    private data object BannerDismissed : MenuEvent

    private data object BackClicked : MenuEvent

    private data object ForwardClicked : MenuEvent

    private data object ShareClicked : MenuEvent

    private data object RefreshClicked : MenuEvent

    private data object BookmarkClicked : MenuEvent

    private data object DesktopClicked : MenuEvent

    private data object FindClicked : MenuEvent

    private data object OtherClicked : MenuEvent

    private data object HeaderClickedSticky : MenuEvent

    private data object FooterClicked : MenuEvent

    private data object TextOnlyClicked : MenuEvent

    private data object BookmarkShown : MenuEvent

    private data object BookmarkedShown : MenuEvent
}
