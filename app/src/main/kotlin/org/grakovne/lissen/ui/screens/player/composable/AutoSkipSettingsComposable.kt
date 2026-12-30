package org.grakovne.lissen.ui.screens.player.composable

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import org.grakovne.lissen.R
import org.grakovne.lissen.playback.autoskip.AutoSkipConfiguration
import org.grakovne.lissen.playback.autoskip.AutoSkipPreferences
import org.grakovne.lissen.ui.screens.settings.advanced.ChoiceSettingsRow
import javax.inject.Inject

@HiltViewModel
class AutoSkipViewModel
  @Inject
  constructor(
    private val preferences: AutoSkipPreferences,
  ) : ViewModel() {
    fun of(bookId: String): Flow<AutoSkipConfiguration> = preferences.flow(bookId)

    fun current(bookId: String): AutoSkipConfiguration = preferences.get(bookId)

    fun save(
      bookId: String,
      configuration: AutoSkipConfiguration,
    ) = preferences.save(bookId, configuration)
  }

/** In a book's details: the seconds to skip at the start and at the end of its chapters. */
@Composable
fun AutoSkipSettingsComposable(
  bookId: String,
  viewModel: AutoSkipViewModel = hiltViewModel(),
) {
  val configuration by remember(bookId) { viewModel.of(bookId) }
    .collectAsStateWithLifecycle(initialValue = viewModel.current(bookId))

  AutoSkipSettingsContent(configuration = configuration, onChange = { viewModel.save(bookId, it) })
}

@Composable
internal fun AutoSkipSettingsContent(
  configuration: AutoSkipConfiguration,
  onChange: (AutoSkipConfiguration) -> Unit,
) {
  val context = LocalContext.current

  fun label(seconds: Int): String =
    when (seconds) {
      0 -> context.getString(R.string.auto_skip_off)
      else -> context.resources.getQuantityString(R.plurals.fade_duration_seconds, seconds, seconds)
    }

  ChoiceSettingsRow(
    title = stringResource(R.string.auto_skip_intro),
    choices = (SKIP_CHOICES + configuration.introSeconds).distinct().sorted(),
    selected = configuration.introSeconds,
    label = ::label,
  ) { onChange(configuration.copy(introSeconds = it)) }

  ChoiceSettingsRow(
    title = stringResource(R.string.auto_skip_outro),
    choices = (SKIP_CHOICES + configuration.outroSeconds).distinct().sorted(),
    selected = configuration.outroSeconds,
    label = ::label,
  ) { onChange(configuration.copy(outroSeconds = it)) }
}

private val SKIP_CHOICES = listOf(0, 3, 5, 8, 10, 12, 15, 20, 25, 30, 40, 50, 60, 90, 120)
