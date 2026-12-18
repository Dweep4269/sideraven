/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Stage C: split pane chrome. The header model (tablet vs compact), the focused-pane rule, the
 * card radius from the Corner radius setting, and the pane-card geometry with the header gutter.
 */
class SplitPaneChromeTest {
    private fun model(
        title: String?,
        url: String?,
        mode: SplitPaneHeaderMode,
        canGoBack: Boolean = false,
        canGoForward: Boolean = false,
    ) = splitPaneHeaderModel(
        title = title,
        url = url,
        mode = mode,
        closeLabel = "Close tab",
        copyLabel = "Copy link",
        backLabel = "Back",
        forwardLabel = "Forward",
        closeWithContext = { "Close tab, $it" },
        backWithContext = { "Back, $it" },
        forwardWithContext = { "Forward, $it" },
        canGoBack = canGoBack,
        canGoForward = canGoForward,
    )

    @Test
    fun `GIVEN a tab on tablet THEN the header shows the domain, close, back, forward and copy, with TalkBack reading the full URL`() {
        val header =
            model(
                title = "Norse mythology - Wikipedia",
                url = "  https://en.wikipedia.org/wiki/Norse_mythology  ",
                mode = SplitPaneHeaderMode.Tablet,
                canGoBack = true,
                canGoForward = true,
            )

        assertEquals("en.wikipedia.org", header.displayText)
        assertEquals("https://en.wikipedia.org/wiki/Norse_mythology", header.copyUrl)
        assertTrue(header.showClose)
        assertTrue(header.showBack)
        assertTrue(header.showForward)
        assertTrue(header.showCopy)
        assertTrue(header.canGoBack)
        assertTrue(header.canGoForward)
        assertEquals("Close tab, Norse mythology - Wikipedia", header.closeDescription)
        assertEquals("Back, Norse mythology - Wikipedia", header.backDescription)
        assertEquals("Forward, Norse mythology - Wikipedia", header.forwardDescription)
        assertEquals("Copy link", header.copyDescription)
        assertEquals("https://en.wikipedia.org/wiki/Norse_mythology", header.textDescription)
    }

    @Test
    fun `GIVEN a www web URL on tablet THEN the header shows the host without www, scheme or path`() {
        assertEquals(
            "example.com",
            splitPaneDisplayText("Example", "https://www.example.com/a/b?c=1#d", SplitPaneHeaderMode.Tablet),
        )
        assertEquals(
            "sub.example.co.uk",
            splitPaneDisplayText(null, "http://sub.example.co.uk:8080/path", SplitPaneHeaderMode.Tablet),
        )
        assertEquals("about:home", splitPaneDisplayText(null, " about:home ", SplitPaneHeaderMode.Tablet))
    }

    @Test
    fun `copy feedback events carry the pane index and trimmed URL, and ignore blank URLs`() {
        assertEquals(SplitCopyFeedback(paneIndex = 0, url = "https://one.example/a"), splitCopyFeedback(0, "  https://one.example/a  "))
        assertEquals(SplitCopyFeedback(paneIndex = 2, url = "https://three.example/"), splitCopyFeedback(2, "https://three.example/"))
        assertNull(splitCopyFeedback(1, "   "))
        assertNull(splitCopyFeedback(1, null))
    }

    @Test
    fun `GIVEN a tab on tablet with no history THEN back and forward are shown but disabled`() {
        val header =
            model(
                title = "Norse mythology - Wikipedia",
                url = "https://en.wikipedia.org/wiki/Norse_mythology",
                mode = SplitPaneHeaderMode.Tablet,
            )

        assertTrue(header.showBack)
        assertTrue(header.showForward)
        assertFalse(header.canGoBack)
        assertFalse(header.canGoForward)
    }

    @Test
    fun `GIVEN a tab that can only go forward THEN the enabled flags follow the tab's history`() {
        val header =
            model(
                title = "Norse mythology - Wikipedia",
                url = "https://en.wikipedia.org/wiki/Norse_mythology",
                mode = SplitPaneHeaderMode.Tablet,
                canGoBack = false,
                canGoForward = true,
            )

        assertFalse(header.canGoBack)
        assertTrue(header.canGoForward)
    }

    @Test
    fun `GIVEN a tab on compact phone THEN the header shows the name and copy only, no close or back or forward`() {
        val header =
            model(
                title = "  Norse mythology - Wikipedia  ",
                url = "https://en.wikipedia.org/wiki/Norse_mythology",
                mode = SplitPaneHeaderMode.Compact,
                canGoBack = true,
                canGoForward = true,
            )

        assertEquals("Norse mythology - Wikipedia", header.displayText)
        assertEquals("https://en.wikipedia.org/wiki/Norse_mythology", header.copyUrl)
        assertFalse(header.showClose)
        assertFalse(header.showBack)
        assertFalse(header.showForward)
        assertFalse(header.canGoBack)
        assertFalse(header.canGoForward)
        assertNull(header.closeDescription)
        assertNull(header.backDescription)
        assertNull(header.forwardDescription)
        assertTrue(header.showCopy)
        assertEquals("Copy link", header.copyDescription)
        assertEquals("Norse mythology - Wikipedia", header.textDescription)
    }

    @Test
    fun `GIVEN an untitled tab on compact THEN the header falls back to the URL`() {
        val header =
            model(
                title = "   ",
                url = " https://example.com/a ",
                mode = SplitPaneHeaderMode.Compact,
            )

        assertEquals("https://example.com/a", header.displayText)
        assertEquals("https://example.com/a", header.textDescription)
        assertEquals("https://example.com/a", header.copyUrl)
    }

    @Test
    fun `GIVEN a tablet header THEN it always shows the host even when the tab has a name`() {
        assertEquals(
            "example.com",
            splitPaneDisplayText("Example title", "https://www.example.com/a", SplitPaneHeaderMode.Tablet),
        )
    }

    @Test
    fun `GIVEN a blank URL THEN there is nothing to copy and close falls back to its plain label`() {
        val header = model(title = "  ", url = "   ", mode = SplitPaneHeaderMode.Tablet)

        assertNull(splitPaneCopyUrl("   "))
        assertNull(splitPaneCopyUrl(null))
        assertNull(header.copyUrl)
        assertEquals("", header.displayText)
        assertEquals("Close tab", header.closeDescription)
        assertEquals("Back", header.backDescription)
        assertEquals("Forward", header.forwardDescription)
    }

    @Test
    fun `GIVEN a pane tab context with no title THEN close, back and forward name the URL`() {
        val header = model(title = null, url = "https://example.com/a", mode = SplitPaneHeaderMode.Tablet)

        assertEquals("Close tab, https://example.com/a", header.closeDescription)
        assertEquals("Back, https://example.com/a", header.backDescription)
        assertEquals("Forward, https://example.com/a", header.forwardDescription)
    }

    @Test
    fun `WHEN the selected tab is a pane THEN the focused pane index is its position, otherwise null`() {
        val panes = listOf("a", "b")

        assertEquals(0, focusedPaneIndex(panes, "a"))
        assertEquals(1, focusedPaneIndex(panes, "b"))
        assertNull(focusedPaneIndex(panes, "c"))
        assertNull(focusedPaneIndex(panes, null))
        assertNull(focusedPaneIndex(emptyList(), "a"))
    }

    @Test
    fun `GIVEN the Corner radius setting THEN the pane card radius follows it in px, clamped to 0 to 24 dp`() {
        assertEquals(24f, splitPaneCornerRadiusPx(12f, 2f), 0.001f)
        assertEquals(17f, splitPaneCornerRadiusPx(8f, 2.125f), 0.001f)
        assertEquals(12f, splitPaneCornerRadiusPx(InMemorySidebarModeStore().frameCornerRadius.value, 1f), 0.001f)
        assertEquals(0f, splitPaneCornerRadiusPx(-4f, 2f), 0.001f)
        assertEquals(48f, splitPaneCornerRadiusPx(40f, 2f), 0.001f)
    }

    @Test
    fun `THEN the tablet header is 28 dp and the compact header is 24 dp`() {
        assertEquals(28f, splitPaneHeaderHeightDp(SplitPaneHeaderMode.Tablet), 0.001f)
        assertEquals(24f, splitPaneHeaderHeightDp(SplitPaneHeaderMode.Compact), 0.001f)
    }

    @Test
    fun `GIVEN Fenix's toolbar is visible THEN the split pane headers are hidden and take no height`() {
        assertFalse(splitPaneHeadersShown(toolbarHidden = false))
        assertEquals(0f, splitPaneHeaderHeightDp(SplitPaneHeaderMode.Tablet, showHeaders = false), 0.001f)
        assertEquals(0f, splitPaneHeaderHeightDp(SplitPaneHeaderMode.Compact, showHeaders = false), 0.001f)
    }

    @Test
    fun `GIVEN Fenix's toolbar is hidden in the Sidebar address bar layout THEN the split pane headers show`() {
        assertTrue(splitPaneHeadersShown(toolbarHidden = true))
        assertEquals(28f, splitPaneHeaderHeightDp(SplitPaneHeaderMode.Tablet, showHeaders = true), 0.001f)
        assertEquals(24f, splitPaneHeaderHeightDp(SplitPaneHeaderMode.Compact, showHeaders = true), 0.001f)
    }

    @Test
    fun `GIVEN the shorter headers THEN buttons keep a 48 dp touch width`() {
        assertEquals(48, splitPaneHeaderButtonWidthPx(heightPx = 28, density = 1f))
        assertEquals(96, splitPaneHeaderButtonWidthPx(heightPx = 56, density = 2f))
        assertEquals(48, splitPaneHeaderButtonWidthPx(heightPx = 24, density = 1f))
        assertEquals(120, splitPaneHeaderButtonWidthPx(heightPx = 120, density = 2f))
    }

    @Test
    fun `WHEN a tablet header is 28 dp THEN buttons are 48 dp wide and the domain stays centred`() {
        val placement =
            splitPaneHeaderPlacement(
                width = 500,
                height = 28,
                mode = SplitPaneHeaderMode.Tablet,
                labelNaturalWidth = 140,
                edgePad = 8,
                gap = 4,
                buttonWidth = 48,
            )

        assertEquals(SplitPaneBounds(80, 0, 48, 28), placement.back)
        assertEquals(SplitPaneBounds(128, 0, 48, 28), placement.forward)
        assertEquals(SplitPaneBounds(176, 0, 48, 28), placement.copy)
        assertEquals(SplitPaneBounds(228, 0, 140, 28), placement.label)
        assertEquals(SplitPaneBounds(372, 0, 48, 28), placement.close)
    }

    @Test
    fun `WHEN a compact header is 24 dp THEN the copy button keeps 48 dp touch width and the name truncates`() {
        val placement =
            splitPaneHeaderPlacement(
                width = 200,
                height = 24,
                mode = SplitPaneHeaderMode.Compact,
                labelNaturalWidth = 300,
                edgePad = 8,
                gap = 4,
                buttonWidth = 48,
            )

        assertEquals(SplitPaneBounds(0, 0, 48, 24), placement.copy)
        assertEquals(SplitPaneBounds(52, 0, 140, 24), placement.label)
        assertNull(placement.back)
        assertNull(placement.close)
    }

    @Test
    fun `WHEN a top-down split has 28 dp headers THEN each pane page starts below its header and the cards do not overlap`() {
        val layout =
            splitLayout(
                orientation = SplitOrientation.Vertical,
                areaLeft = 0,
                areaTop = 0,
                areaWidth = 800,
                areaHeight = 600,
                ratios = listOf(0.5f),
                gutterWidth = 12,
                headerHeight = 28,
            )!!

        assertEquals(294, layout.panes[0].card.height)
        assertEquals(SplitPaneBounds(0, 0, 800, 28), layout.panes[0].header)
        assertEquals(SplitPaneBounds(0, 28, 800, 266), layout.panes[0].page)
        assertEquals(SplitPaneBounds(0, 306, 800, 294), layout.panes[1].card)
        assertEquals(SplitPaneBounds(0, 306, 800, 28), layout.panes[1].header)
        assertEquals(SplitPaneBounds(0, 334, 800, 266), layout.panes[1].page)
    }

    @Test
    fun `WHEN the panes are laid out THEN both cards have headers on top, pages below, and a gutter between`() {
        val layout =
            splitPaneLayout(
                areaLeft = 0,
                areaTop = 0,
                areaWidth = 1000,
                areaHeight = 800,
                ratio = 0.5f,
                gutterWidth = 16,
                headerHeight = 88,
            )!!

        assertEquals(SplitPaneBounds(0, 0, 492, 800), layout.mainCard)
        assertEquals(SplitPaneBounds(0, 0, 492, 88), layout.mainHeader)
        assertEquals(SplitPaneBounds(0, 88, 492, 712), layout.mainPage)
        assertEquals(SplitPaneBounds(492, 0, 16, 800), layout.gutter)
        assertEquals(SplitPaneBounds(508, 0, 492, 800), layout.paneCard)
        assertEquals(SplitPaneBounds(508, 0, 492, 88), layout.paneHeader)
        assertEquals(SplitPaneBounds(508, 88, 492, 712), layout.panePage)
        assertEquals(1000, layout.paneCard.left + layout.paneCard.width)
        assertEquals(88, layout.mainHeader.height)
        assertEquals(layout.mainCard.height - 88, layout.mainPage.height)
    }

    @Test
    fun `WHEN the ratio or area changes THEN the cards keep the gutter, header and outer edges`() {
        val layout =
            splitPaneLayout(
                areaLeft = 10,
                areaTop = 20,
                areaWidth = 1016,
                areaHeight = 600,
                ratio = 0.6f,
                gutterWidth = 16,
                headerHeight = 44,
            )!!

        assertEquals(SplitPaneBounds(10, 20, 600, 600), layout.mainCard)
        assertEquals(SplitPaneBounds(10, 64, 600, 556), layout.mainPage)
        assertEquals(SplitPaneBounds(610, 20, 16, 600), layout.gutter)
        assertEquals(SplitPaneBounds(626, 20, 400, 600), layout.paneCard)
        assertEquals(SplitPaneBounds(626, 64, 400, 556), layout.panePage)
    }

    @Test
    fun `GIVEN no room for two cards and a header THEN there is no pane layout`() {
        assertNull(splitPaneLayout(0, 0, 16, 800, 0.5f, 16, 88))
        assertNull(splitPaneLayout(0, 0, 1000, 88, 0.5f, 16, 88))
        assertNull(splitPaneLayout(0, 0, 1000, 0, 0.5f, 16, 88))
    }

    @Test
    fun `GIVEN the legacy splitPaneLayout with a degenerate ratio THEN it returns no layout instead of equalising it`() {
        listOf(0f, 1f, Float.NaN, Float.POSITIVE_INFINITY, -0.1f, 1.1f, 0.0001f).forEach { ratio ->
            assertNull("ratio $ratio should be rejected by the legacy contract", splitPaneLayout(0, 0, 1000, 800, ratio, 16, 88))
        }
        val valid = splitPaneLayout(0, 0, 1016, 800, 0.6f, 16, 88)!!
        assertEquals(SplitPaneBounds(0, 0, 600, 800), valid.mainCard)
        assertEquals(SplitPaneBounds(600, 0, 16, 800), valid.gutter)
        assertEquals(SplitPaneBounds(616, 0, 400, 800), valid.paneCard)
    }

    @Test
    fun `WHEN the headers are hidden THEN the panes start at the area top and fill it without a header strip`() {
        val layout =
            splitPaneLayout(
                areaLeft = 0,
                areaTop = 40,
                areaWidth = 1000,
                areaHeight = 800,
                ratio = 0.5f,
                gutterWidth = 16,
                headerHeight = 0,
            )!!

        assertEquals(SplitPaneBounds(0, 40, 492, 800), layout.mainCard)
        assertEquals(SplitPaneBounds(0, 40, 492, 0), layout.mainHeader)
        assertEquals(SplitPaneBounds(0, 40, 492, 800), layout.mainPage)
        assertEquals(SplitPaneBounds(492, 40, 16, 800), layout.gutter)
        assertEquals(SplitPaneBounds(508, 40, 492, 800), layout.paneCard)
        assertEquals(SplitPaneBounds(508, 40, 492, 0), layout.paneHeader)
        assertEquals(SplitPaneBounds(508, 40, 492, 800), layout.panePage)
    }

    @Test
    fun `WHEN a tablet header is wide THEN back, forward, copy, the domain and close sit centred as one row`() {
        val placement =
            splitPaneHeaderPlacement(
                width = 1000,
                height = 72,
                mode = SplitPaneHeaderMode.Tablet,
                labelNaturalWidth = 200,
                edgePad = 16,
                gap = 8,
            )

        assertEquals(SplitPaneBounds(248, 0, 72, 72), placement.back)
        assertEquals(SplitPaneBounds(320, 0, 72, 72), placement.forward)
        assertEquals(SplitPaneBounds(392, 0, 72, 72), placement.copy)
        assertEquals(SplitPaneBounds(472, 0, 200, 72), placement.label)
        assertEquals(SplitPaneBounds(680, 0, 72, 72), placement.close)
        val close = requireNotNull(placement.close)
        val copy = requireNotNull(placement.copy)
        assertEquals(248, 1000 - (close.left + close.width))
        assertTrue(copy.left < placement.label.left)
        assertTrue(placement.label.left + placement.label.width < close.left)
    }

    @Test
    fun `WHEN a tablet pane is narrow THEN the domain truncates and the centred row keeps its edge padding`() {
        val placement =
            splitPaneHeaderPlacement(
                width = 400,
                height = 72,
                mode = SplitPaneHeaderMode.Tablet,
                labelNaturalWidth = 500,
                edgePad = 16,
                gap = 8,
            )

        val back = requireNotNull(placement.back)
        val close = requireNotNull(placement.close)
        assertEquals(64, placement.label.width)
        assertEquals(16, back.left)
        assertEquals(384, close.left + close.width)
        assertEquals(back.left, 400 - (close.left + close.width))
    }

    @Test
    fun `GIVEN compact phone header THEN copy leads and the name starts after it, unchanged`() {
        val placement =
            splitPaneHeaderPlacement(
                width = 400,
                height = 60,
                mode = SplitPaneHeaderMode.Compact,
                labelNaturalWidth = 500,
                edgePad = 16,
                gap = 8,
            )

        assertEquals(SplitPaneBounds(0, 0, 60, 60), placement.copy)
        assertEquals(SplitPaneBounds(68, 0, 316, 60), placement.label)
        assertNull(placement.back)
        assertNull(placement.forward)
        assertNull(placement.close)
    }

    @Test
    fun `GIVEN the header text colour THEN it is softer than the header text, keeping the same hue`() {
        val soft = splitPaneHeaderTextColor(0xFFFFFFFF.toInt())

        assertEquals(0x00FFFFFF, soft and 0x00FFFFFF)
        val alpha = (soft ushr 24) and 0xFF
        assertTrue(alpha in 180..230)
    }

    @Test
    fun `WHEN a pane chrome draws its outline THEN it spans the full card behind the floating toolbar`() {
        val outline = splitPaneChromeOutline(width = 400f, height = 800f, stroke = 4f)!!
        assertEquals(2f, outline.left, 0.001f)
        assertEquals(2f, outline.top, 0.001f)
        assertEquals(398f, outline.right, 0.001f)
        assertEquals(798f, outline.bottom, 0.001f)

        assertNull(splitPaneChromeOutline(width = 400f, height = 0f, stroke = 4f))
        assertNull(splitPaneChromeOutline(width = 400f, height = 798f, stroke = 800f))
    }
}
