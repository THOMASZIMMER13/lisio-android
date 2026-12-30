package org.grakovne.lissen.ui.screens.settings.advanced

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import org.grakovne.lissen.R
import org.grakovne.lissen.domain.ChaptersTimerOption
import org.grakovne.lissen.domain.DurationTimerOption
import org.grakovne.lissen.domain.LibraryType
import org.grakovne.lissen.domain.TimerOption
import org.grakovne.lissen.persistence.preferences.ListeningPreferences
import org.grakovne.lissen.playback.night.NightTimerSettings
import org.grakovne.lissen.ui.components.timerOptionText
import org.grakovne.lissen.ui.screens.settings.composable.CommonSettingsItem
import org.grakovne.lissen.ui.screens.settings.composable.CommonSettingsItemComposable
import org.grakovne.lissen.ui.screens.settings.composable.SettingsToggleItem
import org.grakovne.lissen.ui.screens.settings.composable.settingsItem
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import javax.inject.Inject

/** Lisio's own listening options (see [ListeningPreferences]) for the settings screens. */
@HiltViewModel
class ListeningOptionsViewModel
  @Inject
  constructor(
    private val preferences: ListeningPreferences,
  ) : ViewModel() {
    private val started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS)

    val nightTimer: StateFlow<NightTimerSettings> =
      preferences.nightTimerFlow.stateIn(viewModelScope, started, preferences.getNightTimer())

    val nextInSeries: StateFlow<Boolean> =
      preferences.nextInSeriesFlow.stateIn(viewModelScope, started, preferences.isNextInSeriesPlayed())

    val skipSilence: StateFlow<Boolean> =
      preferences.skipSilenceFlow.stateIn(viewModelScope, started, preferences.isSilenceSkipped())

    fun saveNightTimer(settings: NightTimerSettings) = preferences.saveNightTimer(settings)

    fun preferNextInSeries(enabled: Boolean) = preferences.saveNextInSeriesPlayed(enabled)

    fun preferSkipSilence(enabled: Boolean) = preferences.saveSilenceSkipped(enabled)

    private companion object {
      const val STOP_TIMEOUT_MS = 5_000L
    }
  }

/** Settings > Playback: "Play the next book of the series" and "Skip silences". */
@Composable
fun ListeningOptionsSettings(viewModel: ListeningOptionsViewModel = hiltViewModel()) {
  val nextInSeries by viewModel.nextInSeries.collectAsStateWithLifecycle()
  val skipSilence by viewModel.skipSilence.collectAsStateWithLifecycle()

  SettingsToggleItem(
    title = stringResource(R.string.next_in_series_title),
    description = stringResource(R.string.next_in_series_description),
    initialState = nextInSeries,
  ) { viewModel.preferNextInSeries(it) }

  SettingsToggleItem(
    title = stringResource(R.string.skip_silence_title),
    description = stringResource(R.string.skip_silence_description),
    initialState = skipSilence,
  ) { viewModel.preferSkipSilence(it) }
}

@Composable
fun NightTimerSettingsComposable(viewModel: ListeningOptionsViewModel = hiltViewModel()) {
  val settings by viewModel.nightTimer.collectAsStateWithLifecycle()
  NightTimerSettingsContent(settings = settings, onChange = viewModel::saveNightTimer)
}

/** Settings > Playback > Timer settings: "Night timer", then its hours and its length once it is on. */
@Composable
internal fun NightTimerSettingsContent(
  settings: NightTimerSettings,
  onChange: (NightTimerSettings) -> Unit,
) {
  val context = LocalContext.current
  val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()

  SettingsToggleItem(
    title = stringResource(R.string.night_timer_title),
    description = stringResource(R.string.night_timer_description),
    initialState = settings.enabled,
  ) { onChange(settings.copy(enabled = it)) }

  if (settings.enabled.not()) return

  ChoiceSettingsRow(
    title = stringResource(R.string.night_timer_start),
    // an hour restored from a backup that is not on the half hour stays on the list
    choices = (HALF_HOURS + settings.startMinute).distinct().sorted(),
    selected = settings.startMinute,
    label = { timeOfDay(it, locale) },
  ) { onChange(settings.copy(startMinute = it)) }

  ChoiceSettingsRow(
    title = stringResource(R.string.night_timer_end),
    choices = (HALF_HOURS + settings.endMinute).distinct().sorted(),
    selected = settings.endMinute,
    label = { timeOfDay(it, locale) },
  ) { onChange(settings.copy(endMinute = it)) }

  ChoiceSettingsRow(
    title = stringResource(R.string.night_timer_length),
    choices = NIGHT_OPTIONS,
    selected = settings.option,
    label = { it.timerOptionText(context, LibraryType.LIBRARY) },
    isSame = { a, b -> a.sameAs(b) },
  ) { onChange(settings.copy(option = it)) }
}

/** A settings row showing its value, that opens the list of [choices]. */
@Composable
internal fun <T> ChoiceSettingsRow(
  title: String,
  choices: List<T>,
  selected: T,
  label: (T) -> String,
  modifier: Modifier = Modifier,
  isSame: (T, T) -> Boolean = { a, b -> a == b },
  onChoose: (T) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .settingsItem(onClickLabel = stringResource(R.string.a11y_action_change)) { expanded = true }
        .padding(horizontal = 24.dp, vertical = 12.dp),
  ) {
    Text(
      text = title,
      style = typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
      modifier = Modifier.padding(bottom = 4.dp),
      color = colorScheme.onBackground,
    )
    Text(
      text = label(selected),
      style = typography.bodyMedium,
      color = colorScheme.onSurfaceVariant,
    )
  }

  if (expanded) {
    val items = choices.mapIndexed { index, choice -> CommonSettingsItem(index.toString(), label(choice), null) }
    CommonSettingsItemComposable(
      items = items,
      selectedItem = items.getOrNull(choices.indexOfFirst { isSame(it, selected) }),
      onDismissRequest = { expanded = false },
      onItemSelected = { item -> choices.getOrNull(item.id.toInt())?.let(onChoose) },
    )
  }
}

/** "22:30", or "10:30 PM" where hours are written so. */
private fun timeOfDay(
  minute: Int,
  locale: Locale,
): String = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(LocalTime.of(minute / 60, minute % 60))

private fun TimerOption.sameAs(other: TimerOption): Boolean =
  when (this) {
    is DurationTimerOption -> other is DurationTimerOption && other.duration == duration
    is ChaptersTimerOption -> this == other
  }

private val HALF_HOURS = (0 until 24 * 60 step 30).toList()

private val NIGHT_OPTIONS: List<TimerOption> =
  listOf(10, 15, 20, 30, 45, 60, 90).map { DurationTimerOption(it) } + listOf(1, 2, 3).map { ChaptersTimerOption(it) }
