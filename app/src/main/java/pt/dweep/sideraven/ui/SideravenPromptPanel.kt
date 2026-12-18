/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pt.dweep.sideraven.ui.menu.SideravenMenuTokens
import pt.dweep.sideraven.ui.menu.sideravenMenuColors

/**
 * The shared Sideraven prompt panel: a rounded menu-token surface at the bottom with one message
 * and one action. Used by the tab-close undo prompt and the new-tab notice prompt.
 */
@Composable
fun SideravenPromptPanel(
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
    promptTag: String,
    actionTag: String,
    modifier: Modifier = Modifier,
) {
    val colors = sideravenMenuColors()
    Box(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier =
                Modifier
                    .widthIn(max = 560.dp)
                    .testTag(promptTag)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            shape = RoundedCornerShape(SideravenMenuTokens.PanelCorner),
            color = colors.panel,
            border = BorderStroke(SideravenMenuTokens.PanelStroke, colors.border),
            tonalElevation = 0.dp,
            shadowElevation = SideravenMenuTokens.PanelElevation,
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = message,
                    modifier = Modifier.weight(1f),
                    color = colors.text,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    maxLines = 2,
                )
                TextButton(
                    onClick = onAction,
                    modifier =
                        Modifier
                            .testTag(actionTag)
                            .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = actionLabel,
                        color = colors.active,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
