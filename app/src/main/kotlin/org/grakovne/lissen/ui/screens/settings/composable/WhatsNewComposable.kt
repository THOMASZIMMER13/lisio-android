package org.grakovne.lissen.ui.screens.settings.composable

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.grakovne.lissen.R
import org.grakovne.lissen.common.update.WhatsNewEntry
import org.grakovne.lissen.common.update.WhatsNewViewModel

/**
 * The "What's new" window, when there are notes to show: after an update (once), or asked from
 * the settings. Each update is a heading (TalkBack's heading navigation goes from one to the
 * next), each change a line of its own.
 */
@Composable
fun WhatsNewHost(viewModel: WhatsNewViewModel = hiltViewModel()) {
  val shown by viewModel.shown.collectAsStateWithLifecycle()
  if (shown.isNotEmpty()) WhatsNewDialog(entries = shown, onDismiss = viewModel::dismiss)
}

/** The "What's new" button of the update settings, with its window. */
@Composable
fun WhatsNewButton(viewModel: WhatsNewViewModel = hiltViewModel()) {
  TextButton(onClick = viewModel::showAll) { Text(stringResource(R.string.whats_new_open)) }
  WhatsNewHost(viewModel)
}

@Composable
fun WhatsNewDialog(
  entries: List<WhatsNewEntry>,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.whats_new_title)) },
    text = {
      Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        entries.forEach { entry ->
          Text(
            text = entry.title,
            style = typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp).semantics { heading() },
          )
          entry.items.forEach { item ->
            Text(text = "• $item", style = typography.bodyMedium, modifier = Modifier.padding(bottom = 6.dp))
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.whats_new_close)) } },
  )
}
