package org.grakovne.lissen.ui.screens.settings.about

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import org.grakovne.lissen.R
import org.grakovne.lissen.common.apps.OtherApp
import org.grakovne.lissen.common.apps.OtherAppState
import org.grakovne.lissen.common.apps.OtherAppsInstaller
import org.grakovne.lissen.common.apps.androidVersionOf
import org.grakovne.lissen.common.apps.busy
import org.grakovne.lissen.common.apps.messageOf
import org.grakovne.lissen.ui.screens.settings.composable.SettingsSectionHeaderComposable
import javax.inject.Inject

@HiltViewModel
class OtherAppsViewModel
  @Inject
  constructor(
    private val installer: OtherAppsInstaller,
  ) : ViewModel() {
    val states: StateFlow<Map<OtherApp, OtherAppState>> = installer.states

    fun refresh() = installer.refresh()

    fun look(app: OtherApp) = installer.look(app)

    fun giveUp(app: OtherApp) = installer.giveUp(app)

    /** Downloads [app]; Android first lets Lisio install apps, from its settings, if needed. */
    fun install(app: OtherApp) =
      when (installer.mayInstall()) {
        true -> installer.install(app)
        false -> installer.askPermission(app)
      }

    fun cancel() = installer.cancel()

    fun openPage(page: String) = installer.openPage(page)

    fun open(
      context: Context,
      app: OtherApp,
    ) {
      val intent = installer.launchIntent(app) ?: return installer.refresh()
      context.startActivity(intent)
    }
  }

/**
 * "My other apps", the end of Settings > About. For each app two TalkBack stops: its name, what
 * it does and where it stands, read together, then its button, read with the app's name
 * ("Install, XFiles") so that the buttons never sound the same.
 */
@Composable
fun OtherAppsComposable(viewModel: OtherAppsViewModel = hiltViewModel()) {
  val states by viewModel.states.collectAsStateWithLifecycle()

  // back from Android's installer, from its settings, or from the app just installed
  LifecycleResumeEffect(viewModel) {
    viewModel.refresh()
    onPauseOrDispose { }
  }

  OtherAppsContent(
    states = states,
    onInstall = viewModel::look,
    onConfirm = viewModel::install,
    onGiveUp = viewModel::giveUp,
    onCancel = viewModel::cancel,
    onOpen = viewModel::open,
    onOpenPage = viewModel::openPage,
  )
}

/** The section itself, apart from where its states come from (tests show it with their own). */
@Composable
fun OtherAppsContent(
  states: Map<OtherApp, OtherAppState>,
  onInstall: (OtherApp) -> Unit,
  onConfirm: (OtherApp) -> Unit,
  onGiveUp: (OtherApp) -> Unit,
  onCancel: () -> Unit,
  onOpen: (Context, OtherApp) -> Unit,
  onOpenPage: (String) -> Unit,
) {
  val busy = states.busy()

  SettingsSectionHeaderComposable(title = stringResource(R.string.other_apps_title))
  Text(
    text = stringResource(R.string.other_apps_intro),
    style = typography.bodyMedium,
    color = colorScheme.onSurfaceVariant,
    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
  )

  OtherApp.entries.forEach { app ->
    OtherAppRow(
      app = app,
      state = states[app] ?: OtherAppState.Absent,
      busy = busy,
      onInstall = onInstall,
      onConfirm = onConfirm,
      onGiveUp = onGiveUp,
      onCancel = onCancel,
      onOpen = onOpen,
      onOpenPage = onOpenPage,
    )
  }
}

@Composable
private fun OtherAppRow(
  app: OtherApp,
  state: OtherAppState,
  busy: Boolean,
  onInstall: (OtherApp) -> Unit,
  onConfirm: (OtherApp) -> Unit,
  onGiveUp: (OtherApp) -> Unit,
  onCancel: () -> Unit,
  onOpen: (Context, OtherApp) -> Unit,
  onOpenPage: (String) -> Unit,
) {
  val context = LocalContext.current
  val status = statusOf(app, state)

  Column(modifier = Modifier.fillMaxWidth().testTag("otherApp_${app.name}").padding(horizontal = 24.dp, vertical = 8.dp)) {
    // first stop: what it is and where it stands
    Column(modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }) {
      Text(
        text = app.label,
        style = typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
        color = colorScheme.onBackground,
      )
      Text(
        text = stringResource(app.description),
        style = typography.bodyMedium,
        color = colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 2.dp),
      )
      status?.let {
        Text(
          text = it,
          style = typography.bodyMedium,
          color = if (state is OtherAppState.Failed) colorScheme.error else colorScheme.onBackground,
          modifier = Modifier.padding(top = 2.dp),
        )
      }
    }

    // second stop: its button
    when (state) {
      OtherAppState.Installed -> {
        AppButton(stringResource(R.string.other_app_open), app) { onOpen(context, app) }
      }

      is OtherAppState.Downloading, OtherAppState.Looking -> {
        AppButton(stringResource(R.string.other_app_cancel), app) { onCancel() }
      }

      // said in its state; nothing to tap
      OtherAppState.Unsupported -> {
        Unit
      }

      OtherAppState.Absent, OtherAppState.Installing, is OtherAppState.Found -> {
        AppButton(stringResource(R.string.other_app_install), app, enabled = busy.not()) { onInstall(app) }
      }

      is OtherAppState.Failed -> {
        AppButton(stringResource(R.string.other_app_install), app, enabled = busy.not()) { onInstall(app) }
        AppButton(stringResource(R.string.other_app_page), app) { onOpenPage(app.page) }
      }
    }
  }

  if (state is OtherAppState.Found) {
    AlertDialog(
      onDismissRequest = { onGiveUp(app) },
      title = { Text(stringResource(R.string.other_app_question_title, app.label)) },
      text = {
        Text(stringResource(R.string.other_app_question_text, app.label, Formatter.formatShortFileSize(context, state.size)))
      },
      confirmButton = {
        TextButton(onClick = { onConfirm(app) }) { Text(stringResource(R.string.other_app_install)) }
      },
      dismissButton = {
        TextButton(onClick = { onGiveUp(app) }) { Text(stringResource(R.string.other_app_dialog_cancel)) }
      },
    )
  }
}

@Composable
private fun AppButton(
  label: String,
  app: OtherApp,
  enabled: Boolean = true,
  onClick: () -> Unit,
) {
  val spoken = stringResource(R.string.other_app_button, label, app.label)
  OutlinedButton(
    onClick = onClick,
    enabled = enabled,
    modifier =
      Modifier
        .padding(top = 8.dp)
        .heightIn(min = 48.dp)
        .semantics { contentDescription = spoken },
  ) { Text(label) }
}

@Composable
private fun statusOf(
  app: OtherApp,
  state: OtherAppState,
): String? =
  when (state) {
    OtherAppState.Absent, is OtherAppState.Found -> null
    OtherAppState.Installed -> stringResource(R.string.other_app_status_installed)
    OtherAppState.Unsupported -> stringResource(R.string.other_app_status_unsupported, androidVersionOf(app.minSdk))
    OtherAppState.Looking -> stringResource(R.string.other_app_status_looking)
    is OtherAppState.Downloading -> stringResource(R.string.other_app_status_downloading, state.percent)
    OtherAppState.Installing -> stringResource(R.string.other_app_status_installing)
    is OtherAppState.Failed -> stringResource(messageOf(state.problem))
  }
