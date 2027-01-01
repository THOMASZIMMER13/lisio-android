package org.grakovne.lissen.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.grakovne.lissen.R
import org.grakovne.lissen.common.isLocalHost
import org.grakovne.lissen.ui.screens.common.hasLocalNetworkPermission
import org.grakovne.lissen.ui.screens.common.localNetworkPermission
import org.grakovne.lissen.viewmodel.ServerFinderViewModel
import org.grakovne.lissen.viewmodel.ServerFinderViewModel.State

/** "Find my server": looks for Audiobookshelf on the local network, then gives its address. */
@Composable
fun FindServerButton(
  address: String,
  onAddress: (String) -> Unit,
  modifier: Modifier = Modifier,
  viewModel: ServerFinderViewModel = hiltViewModel(),
) {
  val context = LocalContext.current
  val state by viewModel.state.collectAsStateWithLifecycle()
  val port by viewModel.port.collectAsStateWithLifecycle()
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
    port = port,
    onPortTyped = { typed ->
      viewModel.onPortTyped(typed)
      withPort(address, viewModel.port.value.orEmpty())?.let(onAddress)
    },
    onPortConfirmed = viewModel::searchPort,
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
  port: String?,
  onPortTyped: (String) -> Unit,
  onPortConfirmed: () -> Unit,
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

    // only asked when the usual ports gave nothing
    if (port != null) {
      OutlinedTextField(
        value = port,
        onValueChange = onPortTyped,
        label = { Text(stringResource(R.string.find_server_port)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onPortConfirmed() }),
        shape = RoundedCornerShape(16.dp),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).testTag("findServerPort"),
      )
    }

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
    is State.NotFound -> notFoundText(state.port)
    is State.Several -> pluralStringResource(R.plurals.find_server_several, state.addresses.size, state.addresses.size)
    is State.Filled -> stringResource(R.string.find_server_filled, shortAddress(state.address))
  }

@Composable
private fun notFoundText(port: Int?): String =
  when (port) {
    null -> stringResource(R.string.find_server_not_found)
    else -> stringResource(R.string.find_server_not_found_on_port, port.toString())
  }

/**
 * [address] with [port] after its ":", or without one when [port] is empty. Null when it is not
 * an address of the local network typed in numbers: the name of a server is never changed.
 */
internal fun withPort(
  address: String,
  port: String,
): String? {
  val (scheme, host, path) = NUMERIC_ADDRESS.matchEntire(address.trim())?.destructured ?: return null
  if (isLocalHost(host).not()) return null

  return scheme + host + (if (port.isEmpty()) "" else ":$port") + path
}

private val NUMERIC_ADDRESS = Regex("""(https?://)?(\d+\.\d+\.\d+\.\d+)(?::\d*)?(/.*)?""")

/** Without "http://", tedious to hear; the field holds the whole address. */
private fun shortAddress(address: String): String = address.substringAfter("://")
