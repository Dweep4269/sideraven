/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Stage F (ticket 25): phone presentation, limits, layout, menu and snap rules. */
@RunWith(AndroidJUnit4::class)
class SplitPhoneTest {
    @Before
    fun setUp() {
        SplitView.attach(SplitGroupStore(InMemorySettingsBackend()))
    }

    @After
    fun tearDown() {
        SplitView.dissolve()
    }

    @Test
    fun `smallest width gate keeps a large phone in landscape on phone presentation and tablet as tablet`() {
        assertEquals(SplitPresentation.Phone, splitPresentation(360))
        assertEquals(SplitPresentation.Phone, splitPresentation(412))
        assertEquals(SplitPresentation.Phone, splitPresentation(599))
        assertEquals(SplitPresentation.Tablet, splitPresentation(600))
        assertEquals(SplitPresentation.Tablet, splitPresentation(800))
        assertEquals(SplitPresentation.Tablet, splitPresentation(1280))
        // A 900x412dp large phone in landscape is still the LargePhone tier and phone presentation.
        assertEquals(SidebarTier.LargePhone, SidebarTier.resolve(widthDp = 900, smallestWidthDp = 412, phoneSidebar = true))
        assertTrue(isSplitPhone(412))
        assertEquals(SidebarTier.Tablet, SidebarTier.resolve(widthDp = 1280, smallestWidthDp = 800, phoneSidebar = true))
        assertFalse(isSplitPhone(800))
        assertEquals(3, splitMaxPanes(phone = true))
        assertEquals(3, splitMaxPanes(phone = false))
        assertEquals(120f, splitMinPaneMainDp(phone = true), 0.001f)
        assertEquals(220f, splitMinPaneMainDp(phone = false), 0.001f)
    }

    @Test
    fun `a new phone split puts the narrow pane on the left and the main tab on the right at the default ratio`() {
        val group = splitStartGroup(firstTabId = "main", secondTabId = "other", phone = true)!!

        assertEquals(listOf("other", "main"), group.paneIds)
        assertEquals(SplitOrientation.Horizontal, group.orientation)
        assertEquals(listOf(SPLIT_PHONE_DEFAULT_LEFT_RATIO), group.ratios)
        assertTrue(SPLIT_PHONE_DEFAULT_LEFT_RATIO in 0.35f..0.40f)
        assertTrue(group.ratios.single() < 0.5f)
    }

    @Test
    fun `starting a phone split from the Sidebar focuses the main tab and keeps the group horizontal`() {
        val prefs = InMemorySettingsBackend()
        SplitView.attach(SplitGroupStore(prefs))

        var selected: String? = null
        val moves = mutableListOf<Triple<String, String, Boolean>>()
        startSplitFromSidebar(
            firstTabId = "main",
            secondTabId = "other",
            currentSelectedTabId = "main",
            selectTab = { selected = it },
            moveTab = { tabId, targetId, placeAfter -> moves += Triple(tabId, targetId, placeAfter) },
            phone = true,
        )

        val group = SplitView.group.value!!
        assertEquals(listOf("other", "main"), group.paneIds)
        assertEquals(listOf(SPLIT_PHONE_DEFAULT_LEFT_RATIO), group.ratios)
        assertNull(selected)
        assertEquals(listOf(Triple("main", "other", false)), moves)
    }

    @Test
    fun `a new phone vertical split keeps the main tab on top with the narrow pane below at the default ratio`() {
        val group = splitStartGroup(firstTabId = "main", secondTabId = "other", phone = true, orientation = SplitOrientation.Vertical)!!

        assertEquals(listOf("main", "other"), group.paneIds)
        assertEquals(SplitOrientation.Vertical, group.orientation)
        assertEquals(listOf(SPLIT_PHONE_DEFAULT_TOP_RATIO), group.ratios)
        assertTrue(SPLIT_PHONE_DEFAULT_TOP_RATIO in 0.58f..0.66f)
        assertTrue(group.ratio > 0.5f)
    }

    @Test
    fun `starting a phone vertical split from the Sidebar focuses the main tab and gathers the other below it`() {
        SplitView.attach(SplitGroupStore(InMemorySettingsBackend()))
        var selected: String? = null
        val moves = mutableListOf<Triple<String, String, Boolean>>()
        startSplitFromSidebar(
            firstTabId = "main",
            secondTabId = "other",
            currentSelectedTabId = "main",
            selectTab = { selected = it },
            moveTab = { tabId, targetId, placeAfter -> moves += Triple(tabId, targetId, placeAfter) },
            phone = true,
            orientation = SplitOrientation.Vertical,
        )

        val group = SplitView.group.value!!
        assertEquals(listOf("main", "other"), group.paneIds)
        assertEquals(SplitOrientation.Vertical, group.orientation)
        assertEquals(listOf(SPLIT_PHONE_DEFAULT_TOP_RATIO), group.ratios)
        assertNull(selected)
        assertEquals(listOf(Triple("other", "main", false)), moves)
    }

    @Test
    fun `phone content drop honours the left right top and bottom zones`() {
        val left = phoneContentDropStart("main", "dragged", SplitSnapZone.Left)!!
        val leftGroup = splitStartGroup(left.first, left.second, phone = true)!!
        assertEquals(listOf("dragged", "main"), leftGroup.paneIds)

        val right = phoneContentDropStart("main", "dragged", SplitSnapZone.Right)!!
        val rightGroup = splitStartGroup(right.first, right.second, phone = true)!!
        assertEquals(listOf("main", "dragged"), rightGroup.paneIds)

        val top = phoneContentDropStart("main", "dragged", SplitSnapZone.Top)!!
        val topGroup =
            splitStartGroup(top.first, top.second, phone = true, orientation = SplitOrientation.Vertical)!!
        assertEquals(listOf("dragged", "main"), topGroup.paneIds)
        assertEquals(SplitOrientation.Vertical, topGroup.orientation)
        assertEquals(listOf(SPLIT_PHONE_DEFAULT_TOP_RATIO), topGroup.ratios)

        val bottom = phoneContentDropStart("main", "dragged", SplitSnapZone.Bottom)!!
        val bottomGroup =
            splitStartGroup(bottom.first, bottom.second, phone = true, orientation = SplitOrientation.Vertical)!!
        assertEquals(listOf("main", "dragged"), bottomGroup.paneIds)
        assertEquals(SplitOrientation.Vertical, bottomGroup.orientation)
        assertEquals(listOf(SPLIT_PHONE_DEFAULT_TOP_RATIO), bottomGroup.ratios)

        assertNull(phoneContentDropStart("same", "same", SplitSnapZone.Left))
        assertNull(phoneContentDropStart("same", "same", SplitSnapZone.Bottom))
    }

    @Test
    fun `phone groups keep the full split suite - three panes, mixed trees, orientations and ratios`() {
        val horizontal = SplitGroup(listOf("a", "b"), SplitOrientation.Horizontal, 0.62f)
        assertEquals(horizontal, phoneSplitGroup(horizontal))

        val vertical = SplitGroup(listOf("a", "b"), SplitOrientation.Vertical, 0.4f)
        assertEquals(vertical, phoneSplitGroup(vertical))

        val trio = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, listOf(0.3f, 0.7f))
        assertEquals(trio, phoneSplitGroup(trio, selectedTabId = "c"))

        val verticalTrio = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Vertical, listOf(0.3f, 0.7f))
        assertEquals(verticalTrio, phoneSplitGroup(verticalTrio, selectedTabId = "c"))

        // A three-pane mixed tree (the corner-snap layout) is preserved on phones too.
        val mixed =
            SplitGroup(
                SplitNode.Branch(
                    SplitOrientation.Vertical,
                    SplitNode.Pane("a"),
                    SplitNode.Branch(SplitOrientation.Horizontal, SplitNode.Pane("b"), SplitNode.Pane("c"), 0.5f),
                    0.5f,
                ),
            )
        assertEquals(mixed, phoneSplitGroup(mixed, selectedTabId = "b"))
    }

    @Test
    fun `phone focus falls back to the first pane and phone pin keeps three panes and mixed trees`() {
        val horizontal = SplitGroup(listOf("other", "main"), SplitOrientation.Horizontal, SPLIT_PHONE_DEFAULT_LEFT_RATIO)
        assertEquals("other", splitPhoneFocus(horizontal, selectedTabId = "outside"))
        assertEquals("other", splitPhoneFocus(horizontal, selectedTabId = null))
        assertEquals("main", splitPhoneFocus(horizontal, selectedTabId = "main"))

        val persisted = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Vertical, listOf(0.3f, 0.7f))
        val pinned = phonePinGroup(persisted, selectedTabId = "c", availableTabIds = setOf("a", "b", "c"))!!
        assertEquals(listOf("a", "b", "c"), pinned.paneIds)
        assertEquals(SplitOrientation.Vertical, pinned.orientation)
        assertEquals(listOf(0.3f, 0.7f), pinned.ratios)
        assertNull(phonePinGroup(persisted, selectedTabId = "c", availableTabIds = setOf("a", "b")))

        val mixed =
            SplitGroup(
                SplitNode.Branch(
                    SplitOrientation.Vertical,
                    SplitNode.Pane("a"),
                    SplitNode.Branch(SplitOrientation.Horizontal, SplitNode.Pane("b"), SplitNode.Pane("c"), 0.5f),
                    0.5f,
                ),
            )
        assertEquals(mixed, phonePinGroup(mixed, selectedTabId = "b", availableTabIds = setOf("a", "b", "c")))
    }

    @Test
    fun `phone chrome keeps compact headers and drives the dynamic toolbar unless the Sidebar address bar hides it`() {
        val phone = splitPhoneChromePlan(phone = true, toolbarHidden = false)
        assertTrue(phone.compactHeaders)
        assertTrue(phone.dynamicToolbar)

        val phoneHeaderOnly = splitPhoneChromePlan(phone = true, toolbarHidden = true)
        assertTrue(phoneHeaderOnly.compactHeaders)
        assertFalse(phoneHeaderOnly.dynamicToolbar)

        val tablet = splitPhoneChromePlan(phone = false, toolbarHidden = false)
        assertFalse(tablet.compactHeaders)
        assertTrue(tablet.dynamicToolbar)

        val tabletHeaderOnly = splitPhoneChromePlan(phone = false, toolbarHidden = true)
        assertFalse(tabletHeaderOnly.compactHeaders)
        assertFalse(tabletHeaderOnly.dynamicToolbar)
    }

    @Test
    fun `phone split area uses the dynamic toolbar geometry and full height like tablet`() {
        val topExpanded = splitToolbarGeometry(SplitToolbarPosition.Top, topToolbarHeight = 64, bottomToolbarHeight = 0, translationY = 0f)
        val topHidden = splitToolbarGeometry(SplitToolbarPosition.Top, topToolbarHeight = 64, bottomToolbarHeight = 0, translationY = -64f)
        val bottomExpanded = splitToolbarGeometry(SplitToolbarPosition.Bottom, topToolbarHeight = 0, bottomToolbarHeight = 64, translationY = 0f)
        val bottomHidden = splitToolbarGeometry(SplitToolbarPosition.Bottom, topToolbarHeight = 0, bottomToolbarHeight = 64, translationY = 64f)

        assertEquals(64f, topExpanded.cardTranslationY, 0.001f)
        assertEquals(0f, topHidden.cardTranslationY, 0.001f)
        assertEquals(0f, bottomExpanded.cardTranslationY, 0.001f)
        assertEquals(0f, bottomHidden.cardTranslationY, 0.001f)
        assertEquals(-64, topHidden.verticalClipping)
        assertEquals(-64, bottomHidden.verticalClipping)

        // Dynamic toolbar on either edge: no reserved band on phones or tablets.
        assertEquals(
            SplitPaneAreaInsets(0, 0),
            splitPaneAreaInsets(
                dynamicToolbar = true,
                toolbarHidden = false,
                headerOnlyTop = 20,
                headerOnlyBottom = 30,
                fixedTop = 40,
                fixedBottom = 50,
            ),
        )
        // Sidebar Address Bar layout (Fenix's toolbar hidden): the header-only path keeps its margins.
        assertEquals(
            SplitPaneAreaInsets(20, 30),
            splitPaneAreaInsets(
                dynamicToolbar = false,
                toolbarHidden = true,
                headerOnlyTop = 20,
                headerOnlyBottom = 30,
                fixedTop = 40,
                fixedBottom = 50,
            ),
        )
        // A visible fixed toolbar reserves its bands.
        assertEquals(
            SplitPaneAreaInsets(40, 50),
            splitPaneAreaInsets(
                dynamicToolbar = false,
                toolbarHidden = false,
                headerOnlyTop = 20,
                headerOnlyBottom = 30,
                fixedTop = 40,
                fixedBottom = 50,
            ),
        )
    }

    @Test
    fun `leaving a split restores Fenix swipe behavior unless the toolbar is hidden`() {
        assertTrue(splitToolbarRestoreSwipeBehavior(toolbarHidden = false))
        assertFalse(splitToolbarRestoreSwipeBehavior(toolbarHidden = true))
        // The phone toolbar restore follows the toolbar layout, not the always-visible compact headers.
        assertTrue(splitPaneHeadersShown(toolbarHidden = false, phone = true))
        assertTrue(splitToolbarRestoreSwipeBehavior(toolbarHidden = false))
    }

    @Test
    fun `phone headers are always shown while tablet headers still follow the toolbar layout`() {
        assertTrue(splitPaneHeadersShown(toolbarHidden = false, phone = true))
        assertTrue(splitPaneHeadersShown(toolbarHidden = true, phone = true))
        assertFalse(splitPaneHeadersShown(toolbarHidden = false, phone = false))
        assertTrue(splitPaneHeadersShown(toolbarHidden = true, phone = false))
    }

    @Test
    fun `phone snap zones include corners with three panes and allow all snap moves up to three panes`() {
        val area = SplitPaneBounds(left = 0, top = 0, width = 1000, height = 800)
        assertEquals(
            listOf(SplitSnapZone.Left, SplitSnapZone.Right, SplitSnapZone.Top, SplitSnapZone.Bottom, SplitSnapZone.Center),
            splitSnapZoneOrder(phone = true),
        )
        assertEquals(9, splitSnapZoneOrder(phone = true, corners = true).size)

        val zones = splitSnapZones(area, phone = true)!!
        assertEquals(250, zones.left.width)
        assertEquals(800, zones.left.height)
        assertEquals(250, zones.right.width)
        assertEquals(200, zones.top.height)
        assertEquals(200, zones.bottom.height)
        assertEquals(500, zones.center.width)
        assertEquals(400, zones.center.height)

        assertEquals(SplitSnapZone.Left, splitSnapZoneAt(100f, 400f, area, phone = true))
        assertEquals(SplitSnapZone.Right, splitSnapZoneAt(900f, 400f, area, phone = true))
        assertEquals(SplitSnapZone.Top, splitSnapZoneAt(500f, 20f, area, phone = true))
        assertEquals(SplitSnapZone.Bottom, splitSnapZoneAt(500f, 780f, area, phone = true))
        assertEquals(SplitSnapZone.Center, splitSnapZoneAt(500f, 400f, area, phone = true))

        val cornerZones = splitSnapZones(area, phone = true, corners = true)!!
        assertEquals(333, cornerZones.topLeft.width)
        assertEquals(266, cornerZones.topLeft.height)
        assertEquals(SplitSnapZone.TopLeft, splitSnapZoneAt(100f, 50f, area, phone = true, corners = true))
        assertEquals(SplitSnapZone.BottomRight, splitSnapZoneAt(900f, 760f, area, phone = true, corners = true))

        val group = SplitGroup(listOf("a", "b"), SplitOrientation.Horizontal, 0.38f)
        val top = snapTarget(SplitSnapZone.Top, "a", group, phone = true)!!
        assertEquals(SplitOrientation.Vertical, top.orientation)
        assertEquals(listOf("a", "b"), top.paneIds)
        val bottom = snapTarget(SplitSnapZone.Bottom, "b", group, phone = true)!!
        assertEquals(SplitOrientation.Vertical, bottom.orientation)
        assertEquals(listOf("a", "b"), bottom.paneIds)
        // Corners need a third pane.
        assertNull(snapTarget(SplitSnapZone.TopLeft, "a", group, phone = true))
        assertEquals(
            SplitGroup(listOf("b", "a"), SplitOrientation.Horizontal, 0.62f),
            snapTarget(SplitSnapZone.Right, "a", group, phone = true),
        )
        assertEquals(
            SplitGroup(listOf("b", "a"), SplitOrientation.Horizontal, 0.38f),
            snapTarget(SplitSnapZone.Center, "a", group, phone = true),
        )
        assertEquals(SplitOrientation.Vertical, snapTarget(SplitSnapZone.Top, "a", group, phone = false)?.orientation)

        val three = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, listOf(0.3f, 0.7f))
        val corner = snapTarget(SplitSnapZone.TopLeft, "c", three, phone = true)!!
        assertEquals("c", corner.paneIds.first())
        assertEquals(setOf("a", "b", "c"), corner.paneIds.toSet())
        assertEquals(3, corner.paneIds.size)
    }

    @Test
    fun `phone divider menu offers Add pane until three panes and toggles vertical Canvas split`() {
        assertEquals(
            listOf(
                SplitDividerMenuAction.Expand,
                SplitDividerMenuAction.Close,
                SplitDividerMenuAction.Adjust,
                SplitDividerMenuAction.AddPane,
            ),
            splitDividerMenuItems(paneCount = 2, phone = true),
        )
        assertEquals(
            listOf(
                SplitDividerMenuAction.Expand,
                SplitDividerMenuAction.Close,
                SplitDividerMenuAction.Adjust,
                SplitDividerMenuAction.AddPane,
                SplitDividerMenuAction.CanvasSplit,
            ),
            splitDividerMenuItems(paneCount = 2, phone = true, branchOrientation = SplitOrientation.Vertical),
        )
        assertEquals(
            listOf(SplitDividerMenuAction.Expand, SplitDividerMenuAction.Close, SplitDividerMenuAction.Adjust),
            splitDividerMenuItems(paneCount = 3, phone = true),
        )
        assertEquals(
            SplitDividerMenuCommand.AddPane,
            splitDividerMenuCommand(SplitDividerMenuAction.AddPane, listOf("a", "b"), "a", phone = true),
        )
        assertEquals(
            SplitDividerMenuCommand.None,
            splitDividerMenuCommand(SplitDividerMenuAction.AddPane, listOf("a", "b", "c"), "a", phone = true),
        )
        assertEquals(
            SplitDividerMenuCommand.ToggleCanvas(SplitOrientation.Vertical, true),
            splitDividerMenuCommand(
                SplitDividerMenuAction.CanvasSplit,
                listOf("a", "b"),
                "a",
                phone = true,
                branchOrientation = SplitOrientation.Vertical,
                canvasOn = false,
            ),
        )
    }

    @Test
    fun `phone layout clamps both panes to the phone minimum width and fills the full height behind the floating bar`() {
        val density = 2f
        val layout =
            splitLayout(
                orientation = SplitOrientation.Horizontal,
                areaLeft = 0,
                areaTop = 0,
                areaWidth = 720,
                areaHeight = 1500,
                ratios = listOf(SPLIT_PHONE_DEFAULT_LEFT_RATIO),
                gutterWidth = 16,
                headerHeight = 60,
                minPaneMainSizePx = (splitMinPaneMainDp(phone = true) * density).toInt(),
            )!!

        assertEquals(2, layout.panes.size)
        val left = layout.panes[0].card
        val right = layout.panes[1].card
        assertTrue(left.width >= 240)
        assertTrue(right.width >= 240)
        assertTrue(left.width < right.width)
        assertEquals(60, layout.panes[0].header.height)
        assertEquals(SplitOrientation.Horizontal, layout.orientation)
        // The floating bottom URL bar overlays full-height panes instead of reserving a band.
        layout.panes.forEach { pane ->
            assertEquals(1500, pane.card.height)
            assertEquals(1500, pane.card.top + pane.card.height)
        }

        val squeezed =
            splitLayout(
                orientation = SplitOrientation.Horizontal,
                areaLeft = 0,
                areaTop = 0,
                areaWidth = 720,
                areaHeight = 1500,
                ratios = listOf(0.1f),
                gutterWidth = 16,
                headerHeight = 60,
                minPaneMainSizePx = (splitMinPaneMainDp(phone = true) * density).toInt(),
            )!!
        assertTrue(squeezed.panes[0].card.width >= 240)
        assertTrue(squeezed.panes[1].card.width >= 240)
    }

    @Test
    fun `phone vertical split lays out top and bottom panes with compact headers at full height behind the floating bar`() {
        val density = 2f
        val layout =
            splitLayout(
                orientation = SplitOrientation.Vertical,
                areaLeft = 0,
                areaTop = 0,
                areaWidth = 720,
                areaHeight = 1500,
                ratios = listOf(SPLIT_PHONE_DEFAULT_TOP_RATIO),
                gutterWidth = 16,
                headerHeight = 60,
                minPaneMainSizePx = (splitMinPaneMainDp(phone = true) * density).toInt(),
            )!!

        assertEquals(2, layout.panes.size)
        val top = layout.panes[0]
        val bottom = layout.panes[1]
        assertEquals(SplitOrientation.Vertical, layout.orientation)
        assertTrue(top.card.width == 720 && bottom.card.width == 720)
        assertTrue(top.card.height > bottom.card.height)
        assertTrue(top.card.height >= 240 && bottom.card.height >= 240)
        assertEquals(60, top.header.height)
        assertEquals(top.card.top + top.card.height, layout.gutters[0].top)
        assertEquals(layout.gutters[0].top + layout.gutters[0].height, bottom.card.top)
        assertEquals(1500, bottom.card.top + bottom.card.height)
    }

    @Test
    fun `phone vertical canvas fills the full area and its sliver rendering extends behind the floating bottom bar`() {
        val areaHeight = 1500
        val group = SplitGroup(listOf("main", "other"), SplitOrientation.Vertical, SPLIT_PHONE_DEFAULT_TOP_RATIO)
        val canvas =
            splitCanvasLayout(
                group = group,
                focusedTabId = "main",
                areaLeft = 0,
                areaTop = 0,
                areaWidth = 720,
                areaHeight = areaHeight,
                gutterWidth = 16,
                headerHeight = 48,
                minPaneMainSizePx = (splitMinPaneMainDp(phone = true) * 2f).toInt(),
                horizontalCanvas = true,
                verticalCanvas = true,
            )!!

        assertEquals(2, canvas.layout.panes.size)
        assertTrue(canvas.translations["main"] != null)
        assertTrue(canvas.translations["other"] != null)
        assertTrue(canvas.slivers.isNotEmpty())
        canvas.slivers.forEach { sliver ->
            assertEquals("sliver ${sliver.bounds} reaches the full area bottom", areaHeight, sliver.bounds.top + sliver.bounds.height)
        }
        // The bottom sliver and its dimming extend behind the floating bottom bar band (140 px).
        val bottomSliver = canvas.slivers.first { it.edge == SplitCanvasSliverEdge.Bottom }
        assertTrue(bottomSliver.bounds.top + bottomSliver.bounds.height == areaHeight)
        assertTrue(bottomSliver.bounds.top >= areaHeight - 140)
        // Vertical canvas off leaves the normal top/down split inside the same full area.
        assertNull(
            splitCanvasLayout(
                group = group,
                focusedTabId = "main",
                areaLeft = 0,
                areaTop = 0,
                areaWidth = 720,
                areaHeight = areaHeight,
                gutterWidth = 16,
                headerHeight = 48,
                minPaneMainSizePx = (splitMinPaneMainDp(phone = true) * 2f).toInt(),
                horizontalCanvas = true,
                verticalCanvas = false,
            ),
        )
    }

    @Test
    fun `phone three-pane mixed tree lays out all panes with the phone minimum and compact headers`() {
        val mixed =
            SplitGroup(
                SplitNode.Branch(
                    SplitOrientation.Vertical,
                    SplitNode.Pane("a"),
                    SplitNode.Branch(SplitOrientation.Horizontal, SplitNode.Pane("b"), SplitNode.Pane("c"), 0.5f),
                    0.5f,
                ),
            )
        val layout =
            splitTreeLayout(
                tree = mixed.tree,
                areaLeft = 0,
                areaTop = 0,
                areaWidth = 720,
                areaHeight = 1500,
                gutterWidth = 16,
                headerHeight = 48,
                minPaneMainSizePx = (splitMinPaneMainDp(phone = true) * 2f).toInt(),
            )!!

        assertEquals(3, layout.panes.size)
        assertEquals(2, layout.branches.size)
        layout.panes.forEach { pane ->
            assertTrue("pane ${pane.card} should keep the phone minimum", pane.card.width >= 240)
            assertEquals(48, pane.header.height)
            assertTrue(pane.page.height > 0)
        }
    }

    @Test
    fun `phone Add pane allows a third pane and blocks a fourth, with same-Space candidates`() {
        SplitView.start("a", "b")
        assertTrue(SplitView.addPane("c", phone = true))
        assertEquals(listOf("a", "b", "c"), SplitView.group.value?.paneIds)
        assertFalse(SplitView.addPane("d", phone = true))
        assertEquals(listOf("a", "b", "c"), SplitView.group.value?.paneIds)

        SplitView.dissolve()
        SplitView.start("a", "b")
        val tabs =
            listOf(
                mozilla.components.browser.state.state.createTab("https://a.example", id = "a"),
                mozilla.components.browser.state.state.createTab("https://b.example", id = "b"),
                mozilla.components.browser.state.state.createTab("https://c.example", id = "c"),
            )
        assertEquals(listOf("c"), splitAddPaneCandidates(tabs, listOf("a", "b"), spaceOf = { null }, phone = true).map { it.id })
        assertTrue(splitAddPaneCandidates(tabs, listOf("a", "b", "c"), spaceOf = { null }, phone = true).isEmpty())
        assertEquals(listOf("c"), splitAddPaneCandidates(tabs, listOf("a", "b"), spaceOf = { null }, phone = false).map { it.id })
    }

    @Test
    fun `phone divider drag keeps the edge dissolve range with the phone minimum clamp`() {
        val usable = 1000 - 16
        val drag =
            SplitDividerDrag(
                startCentreX = 400f,
                areaWidth = 1000,
                gutterWidth = 16,
                boundaryIndex = 0,
                boundaryCount = 1,
                ratios = listOf(SPLIT_PHONE_DEFAULT_LEFT_RATIO),
                minPaneMainSize = (240 * 0.5f).toInt().let { (usable * 0.24f).toInt() },
            )
        assertEquals(SplitDividerRelease.Dissolve, drag.release(20f))
        val settled = drag.release(500f)
        assertNotNull(settled)
        assertTrue(settled is SplitDividerRelease.Settle)
    }
}
