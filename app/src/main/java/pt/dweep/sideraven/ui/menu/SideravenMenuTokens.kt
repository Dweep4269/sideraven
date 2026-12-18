/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui.menu

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The Sideraven menu language (menu redesign, ticket 01), derived from the Stage D divider pill:
 * one flat panel with 20dp corners, a 1dp hairline and plain rows whose only fill is the pressed
 * state. Shared by the Sidebar menus now and the 3-dot browser panel in Stage 02.
 */
object SideravenMenuTokens {
    val PanelCorner: Dp = 20.dp
    val PanelStroke: Dp = 1.dp
    val PanelPadding: Dp = 6.dp
    val PanelElevation: Dp = 7.dp

    val RowMinHeight: Dp = 48.dp
    val RowMinWidth: Dp = 112.dp
    val RowMaxWidth: Dp = 280.dp
    val RowCorner: Dp = 14.dp
    val RowHorizontalPadding: Dp = 12.dp
    val RowVerticalPadding: Dp = 8.dp

    val LeadingIconSize: Dp = 22.dp
    val LeadingIconGap: Dp = 12.dp
    val TrailingIconSize: Dp = 18.dp
    val TrailingIconGap: Dp = 8.dp
    val NestedIndent: Dp = 12.dp

    val TitleSize: TextUnit = 15.sp
    val TitleLineHeight: TextUnit = 20.sp
    val SupportingSize: TextUnit = 12.sp
    val SupportingLineHeight: TextUnit = 16.sp

    val DividerThickness: Dp = 1.dp
    val DividerHorizontalPadding: Dp = 4.dp
    val DividerVerticalPadding: Dp = 4.dp

    /** Disabled text and icons are 38% of `onSurface`. */
    const val DisabledAlpha: Float = 0.38f
}

/** The resolved colours of a Sideraven menu panel, built from the current Material theme. */
@Immutable
data class SideravenMenuColors(
    val panel: Color,
    val border: Color,
    val rowPressed: Color,
    val text: Color,
    val supportingText: Color,
    val icon: Color,
    val active: Color,
    val disabled: Color,
    val divider: Color,
)

/** The menu colours for the current theme (including Private, Darkest and Space accents). */
@Composable
fun sideravenMenuColors(): SideravenMenuColors {
    val scheme = MaterialTheme.colorScheme
    return SideravenMenuColors(
        panel = scheme.surfaceContainer,
        border = scheme.outlineVariant,
        rowPressed = scheme.surfaceContainerHigh,
        text = scheme.onSurface,
        supportingText = scheme.onSurfaceVariant,
        icon = scheme.onSurfaceVariant,
        active = scheme.primary,
        disabled = scheme.onSurface.copy(alpha = SideravenMenuTokens.DisabledAlpha),
        divider = scheme.outlineVariant,
    )
}

/** The panel stroke at the shared token width. */
internal fun sideravenMenuBorder(colors: SideravenMenuColors): BorderStroke =
    BorderStroke(SideravenMenuTokens.PanelStroke, colors.border)
