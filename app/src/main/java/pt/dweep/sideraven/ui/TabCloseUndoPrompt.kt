/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.delay
import pt.dweep.sideraven.TabCloseUndoController
import pt.dweep.sideraven.TAB_CLOSE_UNDO_TIMEOUT_MS
import org.mozilla.fenix.R

/**
 * The one Sideraven tab-close undo prompt (ticket 12): a rounded rectangle in the menu language,
 * centred at the bottom above the toolbar, with the close context text and an Undo button. It
 * lives in the full-width host overlay so every close path (Sidebar, split pane header/divider,
 * Space delete) shows the same prompt; a new close replaces the visible one and restarts timeout.
 */
@Composable
fun SideravenUndoHost(
    controller: TabCloseUndoController,
    modifier: Modifier = Modifier,
) {
    val prompt = controller.prompt
    LaunchedEffect(prompt?.id) {
        val current = prompt ?: return@LaunchedEffect
        delay(TAB_CLOSE_UNDO_TIMEOUT_MS)
        controller.expire(current.id)
    }
    if (prompt != null) {
        SideravenUndoPrompt(
            message = prompt.message,
            onUndo = { controller.undo() },
            modifier = modifier,
        )
    }
}

/** The visible prompt itself, separated for previews and UI tests. */
@Composable
fun SideravenUndoPrompt(
    message: String,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SideravenPromptPanel(
        message = message,
        actionLabel = stringResource(R.string.sideraven_undo_action),
        onAction = onUndo,
        promptTag = SidebarTestTag.UNDO_PROMPT,
        actionTag = SidebarTestTag.UNDO_ACTION,
        modifier = modifier,
    )
}
