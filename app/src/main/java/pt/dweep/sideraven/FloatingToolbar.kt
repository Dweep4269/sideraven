/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Side inset of the floating toolbar pill from the content edges. */
const val FLOATING_TOOLBAR_SIDE_DP = 8f

/** Gap between the floating toolbar pill and the screen edge and the page. */
const val FLOATING_TOOLBAR_GAP_DP = 4f

private const val FLOATING_TOOLBAR_OUTLINE_DP = 1f
private const val CAPSULE_LIFT = 0.14f
private const val CUSTOM_OUTLINE_TINT = 0.22f

/** The resolved colours of the floating Zen toolbar pill (ticket 22). */
data class FloatingToolbarColors(
    val pill: Color,
    val urlCapsule: Color,
    val outline: Color,
)

/**
 * The pill colours for the current Fenix/Zen colour scheme: an opaque menu-style `surfaceContainer`
 * pill, the `surfaceContainerHighest` URL capsule (darker in light, lifted in dark), and an
 * `outlineVariant` hairline. A custom tab keeps its own toolbar colour for the pill and derives a
 * legible capsule and outline from it; a transparent wallpaper/custom surface falls back to an
 * opaque pill so the toolbar never disappears.
 */
fun floatingToolbarColors(
    base: ColorScheme,
    customTab: Boolean = false,
    customTabToolbar: Color? = null,
): FloatingToolbarColors {
    val custom = customTabToolbar?.takeIf { it.alpha > 0f }
    val fallback = base.surfaceContainer.takeIf { it.alpha > 0f } ?: base.surface
    val opaqueFallback = if (fallback.alpha > 0f) fallback.copy(alpha = 1f) else Color(0xFF1C1B20)
    val pill =
        if (custom == null) {
            opaqueFallback
        } else {
            lerp(opaqueFallback, custom.copy(alpha = 1f), custom.alpha).copy(alpha = 1f)
        }
    return if (customTab || custom != null) {
        FloatingToolbarColors(
            pill = pill,
            urlCapsule = lerp(pill, base.onSurface, CAPSULE_LIFT).copy(alpha = 1f),
            outline = lerp(pill, base.onSurface, CUSTOM_OUTLINE_TINT).copy(alpha = 1f),
        )
    } else {
        FloatingToolbarColors(
            pill = pill,
            urlCapsule = base.surfaceContainerHighest.copy(alpha = 1f),
            outline = base.outlineVariant.copy(alpha = 1f),
        )
    }
}

/** Extra outer height (px) the floating pill's top/bottom gaps add to Fenix's toolbar height. */
fun floatingToolbarExtraHeightPx(density: Float): Int =
    (FLOATING_TOOLBAR_GAP_DP * 2f * density).roundToInt().coerceAtLeast(0)

/** [floatingToolbarExtraHeightPx] for [context]'s display density. */
fun floatingToolbarExtraHeightPx(context: Context): Int =
    floatingToolbarExtraHeightPx(context.resources.displayMetrics.density)

/**
 * Wraps Fenix's composable [mozilla.components.compose.browser.toolbar.BrowserToolbar] in the
 * floating Zen capsule: an opaque rounded pill with a hairline outline, inset from the sides and
 * the toolbar edge. The inner URL capsule is restyled through the ambient [ColorScheme] (no
 * android-components edits): `surface` becomes transparent so the stock toolbar paints no
 * full-width background, and `surfaceContainerHighest` becomes the pill's inner capsule colour.
 */
@Composable
fun FloatingToolbar(
    modifier: Modifier = Modifier,
    customTab: Boolean = false,
    customTabToolbar: Color? = null,
    content: @Composable () -> Unit,
) {
    val base = MaterialTheme.colorScheme
    val colors = remember(base, customTab, customTabToolbar) {
        floatingToolbarColors(base, customTab, customTabToolbar)
    }
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = FLOATING_TOOLBAR_SIDE_DP.dp, vertical = FLOATING_TOOLBAR_GAP_DP.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(colors.pill, shape)
                    .border(FLOATING_TOOLBAR_OUTLINE_DP.dp, colors.outline, shape),
        ) {
            MaterialTheme(
                colorScheme =
                    base.copy(
                        surface = Color.Transparent,
                        surfaceContainerHighest = colors.urlCapsule,
                    ),
            ) {
                content()
            }
        }
    }
}
