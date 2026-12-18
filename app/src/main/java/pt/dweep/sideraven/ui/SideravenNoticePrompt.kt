/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import pt.dweep.sideraven.SIDERAVEN_NOTICE_TIMEOUT_MS
import pt.dweep.sideraven.SideravenNoticeController

/**
 * The Sideraven notice prompt host (ticket 42): shows the current notice in the same menu-token
 * panel as the tab-close undo prompt, with its action label and a ~5s timeout. A new notice
 * replaces the visible one and restarts the timeout.
 */
@Composable
fun SideravenNoticeHost(
    controller: SideravenNoticeController,
    modifier: Modifier = Modifier,
) {
    val prompt = controller.prompt
    LaunchedEffect(prompt?.id) {
        val current = prompt ?: return@LaunchedEffect
        delay(SIDERAVEN_NOTICE_TIMEOUT_MS)
        controller.expire(current.id)
    }
    if (prompt != null) {
        SideravenPromptPanel(
            message = prompt.message,
            actionLabel = prompt.actionLabel,
            onAction = { controller.activate() },
            promptTag = SidebarTestTag.NOTICE_PROMPT,
            actionTag = SidebarTestTag.NOTICE_ACTION,
            modifier = modifier,
        )
    }
}
