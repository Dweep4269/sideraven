/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui.menu

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import mozilla.components.ui.icons.R as iconsR
import org.mozilla.fenix.R
import pt.dweep.sideraven.theme.SideravenMotion

/**
 * The shared Sideraven menu panel. Material3 [DropdownMenu] stays the position, focus and
 * dismiss host; the panel itself wears the Zen tokens (surfaceContainer, hairline border, 20dp
 * corners, 7dp elevation, no tonal tint).
 */
@Composable
fun SideravenMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = sideravenMenuColors()
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.padding(horizontal = SideravenMenuTokens.PanelPadding),
        scrollState = scrollState,
        shape = RoundedCornerShape(SideravenMenuTokens.PanelCorner),
        containerColor = colors.panel,
        tonalElevation = 0.dp,
        shadowElevation = SideravenMenuTokens.PanelElevation,
        border = sideravenMenuBorder(colors),
        content = content,
    )
}

/**
 * One row of a [SideravenMenu]. Rows are plain (a transparent background that fills with
 * `surfaceContainerHigh` only while pressed), at least 48dp tall, with a line icon on every row
 * and an optional supporting line. [testTag] goes on the clickable row node so existing tests
 * keep addressing the same logical item.
 */
@Composable
fun SideravenMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    supportingText: String? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    testTag: String? = null,
    active: Boolean = false,
    indent: Dp = 0.dp,
    stateDescription: String? = null,
) {
    val colors = sideravenMenuColors()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val contentColor =
        when {
            !enabled -> colors.disabled
            active -> colors.active
            else -> colors.text
        }
    val supportingColor = if (enabled) colors.supportingText else colors.disabled
    val iconColor =
        when {
            !enabled -> colors.disabled
            active -> colors.active
            else -> colors.icon
        }
    val shape = RoundedCornerShape(SideravenMenuTokens.RowCorner)
    val rowModifier =
        modifier
            .fillMaxWidth()
            .widthIn(
                min = SideravenMenuTokens.RowMinWidth,
                max = SideravenMenuTokens.RowMaxWidth,
            ).heightIn(min = SideravenMenuTokens.RowMinHeight)
            .clip(shape)
            .background(if (pressed && enabled) colors.rowPressed else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ).semantics(mergeDescendants = true) {
                stateDescription?.let { this.stateDescription = it }
            }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(
                start = SideravenMenuTokens.RowHorizontalPadding + indent,
                end = SideravenMenuTokens.RowHorizontalPadding,
                top = SideravenMenuTokens.RowVerticalPadding,
                bottom = SideravenMenuTokens.RowVerticalPadding,
            )
    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            CompositionLocalProvider(LocalContentColor provides iconColor) {
                Box(
                    modifier = Modifier.size(SideravenMenuTokens.LeadingIconSize),
                    contentAlignment = Alignment.Center,
                ) {
                    leadingIcon()
                }
            }
            Spacer(Modifier.width(SideravenMenuTokens.LeadingIconGap))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = text,
                style =
                    MaterialTheme.typography.bodyMedium.copy(
                        fontSize = SideravenMenuTokens.TitleSize,
                        lineHeight = SideravenMenuTokens.TitleLineHeight,
                    ),
                color = contentColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (supportingText != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = supportingText,
                    style =
                        MaterialTheme.typography.bodySmall.copy(
                            fontSize = SideravenMenuTokens.SupportingSize,
                            lineHeight = SideravenMenuTokens.SupportingLineHeight,
                        ),
                    color = supportingColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailingIcon != null) {
            Spacer(Modifier.width(SideravenMenuTokens.TrailingIconGap))
            CompositionLocalProvider(LocalContentColor provides iconColor) {
                Box(
                    modifier = Modifier.size(SideravenMenuTokens.TrailingIconSize),
                    contentAlignment = Alignment.Center,
                ) {
                    trailingIcon()
                }
            }
        }
    }
}

/**
 * A row that expands its submenu in place, with a trailing chevron that rotates on expand.
 * Nested rows follow with [SideravenMenuItem]'s `indent` set to [SideravenMenuTokens.NestedIndent]
 * (or more for deeper folder trees).
 */
@Composable
fun SideravenMenuExpandableItem(
    label: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    icon: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    testTag: String? = null,
    active: Boolean = false,
    indent: Dp = 0.dp,
) {
    val rotation by
        animateFloatAsState(
            targetValue = if (expanded) 180f else 0f,
            animationSpec = androidx.compose.animation.core.tween(SideravenMotion.CHEVRON_ROTATE_MS),
            label = "menuExpandableChevron",
        )
    val expandedLabel = stringResource(R.string.sideraven_expanded)
    val collapsedLabel = stringResource(R.string.sideraven_collapsed)
    SideravenMenuItem(
        text = label,
        onClick = onToggle,
        modifier = modifier,
        enabled = enabled,
        leadingIcon = icon,
        trailingIcon = {
            Icon(
                painter = painterResource(iconsR.drawable.mozac_ic_chevron_down_24),
                contentDescription = null,
                modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = rotation },
            )
        },
        testTag = testTag,
        active = active,
        indent = indent,
        stateDescription = if (expanded) expandedLabel else collapsedLabel,
    )
}

/** A hairline between groups (used before "Close all tabs" in the tab menu). */
@Composable
fun SideravenMenuDivider(modifier: Modifier = Modifier) {
    val colors = sideravenMenuColors()
    HorizontalDivider(
        modifier =
            modifier.padding(
                horizontal = SideravenMenuTokens.DividerHorizontalPadding,
                vertical = SideravenMenuTokens.DividerVerticalPadding,
            ),
        thickness = SideravenMenuTokens.DividerThickness,
        color = colors.divider,
    )
}

/** A plain line icon in a menu row, tinted by the row's content colour. */
@Composable
fun SideravenMenuIcon(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
) {
    Icon(
        painter = painterResource(icon),
        contentDescription = null,
        modifier = modifier.size(SideravenMenuTokens.LeadingIconSize),
        tint = LocalContentColor.current,
    )
}

/** A non-clickable section label inside a menu panel (e.g. the Space's or search engine's name). */
@Composable
fun SideravenMenuHeader(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = sideravenMenuColors()
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = colors.supportingText,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            modifier.padding(
                horizontal = SideravenMenuTokens.RowHorizontalPadding,
                vertical = SideravenMenuTokens.RowVerticalPadding,
            ),
    )
}
