package org.grakovne.lissen.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.grakovne.lissen.R
import org.grakovne.lissen.ui.screens.common.hasLocalNetworkPermission
import org.grakovne.lissen.ui.screens.common.localNetworkPermission
import org.grakovne.lissen.viewmodel.ServerFinderViewModel
import org.grakovne.lissen.viewmodel.ServerFinderViewModel.State

/** "Find my server": looks for Audiobookshelf on the local network, then gives its address. */
@Composable
fun FindServerButton(
  onAddress: (String) -> Unit,
  modifier: Modifier = Modifier,
  viewModel: ServerFinderViewModel = hiltViewModel(),
) {
  val context = LocalContext.current
  val state by viewModel.state.collectAsStateWithLifecycle()
  val chosen by viewModel.chosen.collectAsStateWithLifecycle()
  val currentOnAddress by rememberUpdatedState(onAddress)

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) viewModel.search() else viewModel.onPermissionDenied()
    }

  LaunchedEffect(chosen) {
    chosen?.let {
      currentOnAddress(it)
      viewModel.onChosenUsed()
    }
  }

  FindServerContent(
    state = state,
    onSearch = {
      if (hasLocalNetworkPermission(context)) viewModel.search() else permissionLauncher.launch(localNetworkPermission())
    },
    onChoose = viewModel::choose,
    modifier = modifier,
  )
}

@Composable
fun FindServerContent(
  state: State,
  onSearch: () -> Unit,
  onChoose: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    // never disabled: the screen reader's focus stays on it during the search
    OutlinedButton(
      onClick = onSearch,
      shape = RoundedCornerShape(16.dp),
      modifier = Modifier.fillMaxWidth().testTag("findServerButton"),
    ) {
      Text(stringResource(R.string.find_server_button))
    }

    // always composed (empty at first, so a screen reader skips it): the polite live region then
    // announces the search and its result without moving the focus
    Text(
      text = statusText(state),
      style = typography.bodyMedium,
      color = colorScheme.onBackground,
      textAlign = TextAlign.Center,
      modifier =
        Modifier
          .fillMaxWidth()
          .testTag("findServerStatus")
          .semantics { liveRegion = LiveRegionMode.Polite },
    )

    if (state is State.Several) {
      state.addresses.forEach { address ->
        TextButton(
          onClick = { onChoose(address) },
          modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        ) {
          Text(stringResource(R.string.find_server_choose, shortAddress(address)))
        }
      }
    }
  }
}

@Composable
private fun statusText(state: State): String =
  when (state) {
    State.Idle -> ""
    State.Searching -> stringResource(R.string.find_server_searching)
    State.NoLocalNetwork -> stringResource(R.string.find_server_no_network)
    State.PermissionDenied -> stringResource(R.string.find_server_permission_denied)
    State.NotFound -> stringResource(R.string.find_server_not_found)
    is State.Several -> pluralStringResource(R.plurals.find_server_several, state.addresses.size, state.addresses.size)
    is State.Filled -> stringResource(R.string.find_server_filled, shortAddress(state.address))
  }

/** Without "http://", tedious to hear; the field holds the whole address. */
private fun shortAddress(address: String): String = address.substringAfter("://")
