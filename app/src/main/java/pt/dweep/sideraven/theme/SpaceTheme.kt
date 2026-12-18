/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.theme

import androidx.compose.foundation.background
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/**
 * The frame's colours under a Space theme: a vertical gradient from [top] to [bottom]. The frame is
 * the Sidebar, the gutter around the page and Fenix's toolbar beside it.
 */
data class FrameTint(
    val top: Color,
    val bottom: Color,
) {
    val brush: Brush get() = Brush.verticalGradient(listOf(top, bottom))

    /** The colour halfway down, for small pieces that can't carry the gradient (the Sidebar Flap). */
    val middle: Color get() = lerp(top, bottom, 0.5f)
}

/**
 * Space themes: the current Space's colours, as Zen desktop paints them behind its sidebar, laid
 * faintly over the frame's surface. A Space from Zen brings its gradient; a Space made here, its accent.
 */
object SpaceThemes {
    /** How much of the Space's colour shows through. Light surfaces show colour more, so they take less. */
    private const val DARK_STRENGTH = 0.22f
    private const val LIGHT_STRENGTH = 0.16f

    /** The frame for a Space with [gradient] (top to bottom; empty for none) or else [accent], over [surface]. */
    fun tint(
        surface: Color,
        accent: Color,
        gradient: List<Color>,
        dark: Boolean,
    ): FrameTint {
        val strength = if (dark) DARK_STRENGTH else LIGHT_STRENGTH
        val first = gradient.firstOrNull() ?: accent
        val last = gradient.lastOrNull() ?: accent
        return FrameTint(lerp(surface, first, strength), lerp(surface, last, strength))
    }
}

/**
 * Pure black, for OLED screens in the dark theme: the frame and the page's surroundings are black,
 * the raised surfaces near-black greys, and the accent stays.
 */
fun ColorScheme.pureBlack(): ColorScheme =
    copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF0A0A0B),
        surfaceContainer = Color(0xFF111113),
        surfaceContainerHigh = Color(0xFF1A1A1D),
        surfaceContainerHighest = Color(0xFF242428),
        surfaceBright = Color(0xFF242428),
        surfaceVariant = Color(0xFF1A1A1D),
    )

/** The current Space theme's frame, or null for a plain surface (pure black, Private, or themes off). */
val LocalFrameTint = staticCompositionLocalOf<FrameTint?> { null }

/** Whether the Darkest (pure black) theme is on, for Sideraven pieces that need their own fallback. */
val LocalPureBlack = staticCompositionLocalOf { false }

/** How opaque the split group's backdrop overlay is over the Space-tinted Sidebar (20-30%). */
const val SPLIT_GROUP_BACKDROP_ALPHA = 0.26f

/** In the Darkest (pure black) theme a black overlay would vanish; a faint white lift still shows. */
private const val SPLIT_GROUP_BACKDROP_PURE_BLACK_ALPHA = 0.08f

/**
 * The split group's backdrop colour (ticket 14): a rounded container behind the two linked tab
 * rows, drawn as a translucent overlay over the Sidebar's own background (the Space-tinted frame,
 * or the plain surface). On a dark background it is black at [SPLIT_GROUP_BACKDROP_ALPHA], so the
 * Space colour behind shows through as a darker shade; on a light one it is white at the same
 * opacity. The Darkest (pure black) theme lifts with a faint white so the group still shows against
 * black; Private Mode uses the plain surface (dark overlay).
 */
fun splitGroupBackdropColor(
    surface: Color,
    spaceColour: Color?,
    dark: Boolean,
    isPrivate: Boolean = false,
    pureBlack: Boolean = false,
): Color {
    if (pureBlack) return Color.White.copy(alpha = SPLIT_GROUP_BACKDROP_PURE_BLACK_ALPHA)
    val background = spaceColour?.takeUnless { isPrivate }?.let { lerp(surface, it, 0.22f) } ?: surface
    val light = !dark && background.luminance() >= 0.5f
    return (if (light) Color.White else Color.Black).copy(alpha = SPLIT_GROUP_BACKDROP_ALPHA)
}

/**
 * How strongly a raised piece of the Sidebar (an Essential tile, the address bar, a selected row) stands
 * out from the panel. Under a Space theme it's a see-through layer of the text colour, so the gradient
 * shows through and each piece takes the colour of where it sits; otherwise the theme's container colour.
 */
enum class SidebarFill(
    internal val alpha: Float,
) {
    Container(0.06f),
    High(0.10f),
    Highest(0.14f),
}

/** The colour of a raised piece of the Sidebar at [level] (see [SidebarFill]). */
@Composable
fun sidebarFill(level: SidebarFill): Color {
    val colors = MaterialTheme.colorScheme
    if (LocalFrameTint.current != null) return colors.onSurface.copy(alpha = level.alpha)
    return when (level) {
        SidebarFill.Container -> colors.surfaceContainer
        SidebarFill.High -> colors.surfaceContainerHigh
        SidebarFill.Highest -> colors.surfaceContainerHighest
    }
}

/** The frame's background: the Space theme's gradient, else the surface colour. */
@Composable
fun Modifier.frameBackground(): Modifier = LocalFrameTint.current?.let { background(it.brush) } ?: background(MaterialTheme.colorScheme.surface)

/**
 * The frame's gradient aligned to where this piece sits in it (ticket 45): [topInFramePx] of
 * [frameHeightPx], plus [slidePx] of travel, gives the exact colour of the frame behind the piece
 * — so a small piece that has to cover what scrolls under it (the buttons row over the Tab List)
 * is indistinguishable from the frame. Falls back to the surface where there is no frame theme.
 */
@Composable
fun Modifier.frameAlignedBackground(
    topInFramePx: () -> Float,
    frameHeightPx: () -> Float,
    slidePx: () -> Float = { 0f },
): Modifier {
    val tint = LocalFrameTint.current ?: return background(MaterialTheme.colorScheme.surface)
    return drawBehind {
        val frame = frameHeightPx()
        if (frame > 0f) {
            val top = ((topInFramePx() + slidePx()) / frame).coerceIn(0f, 1f)
            val bottom = (top + size.height / frame).coerceIn(top, 1f)
            drawRect(
                Brush.verticalGradient(
                    listOf(lerp(tint.top, tint.bottom, top), lerp(tint.top, tint.bottom, bottom)),
                ),
            )
        }
    }
}
