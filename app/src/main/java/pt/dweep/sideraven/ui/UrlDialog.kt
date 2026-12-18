/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import org.mozilla.fenix.R

/** Edits an Essential's or a Pinned Tab's address; a bare domain gets https:// when saved. */
@Composable
internal fun UrlDialog(
    currentUrl: String,
    onDismiss: () -> Unit,
    onSave: (url: String) -> Unit,
) {
    var url by rememberSaveable { mutableStateOf(currentUrl) }
    val normalized = url.trim().let { typed ->
        when {
            typed.isEmpty() -> typed
            typed.contains("://") || typed.startsWith("about:") || typed.startsWith("data:") -> typed
            else -> "https://$typed"
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sideraven_edit_url)) },
        text = {
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                singleLine = true,
                supportingText = { Text(stringResource(R.string.sideraven_edit_url_hint)) },
                modifier = Modifier.fillMaxWidth().testTag(SidebarTestTag.URL_FIELD),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (normalized.isNotEmpty()) onSave(normalized) },
                enabled = normalized.isNotEmpty(),
                modifier = Modifier.testTag(SidebarTestTag.URL_CONFIRM),
            ) { Text(stringResource(R.string.sideraven_space_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.sideraven_cancel)) }
        },
    )
}
