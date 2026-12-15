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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.grakovne.lissen.R
import org.grakovne.lissen.ui.screens.settings.advanced.AdvancedSettingsSimpleItemComposable
import org.grakovne.lissen.viewmodel.ListeningStats
import org.grakovne.lissen.viewmodel.ListeningStatsState
import org.grakovne.lissen.viewmodel.ListeningStatsViewModel

/** The settings row "Listening statistics", opening the statistics window. */
@Composable
fun ListeningStatsComposable(viewModel: ListeningStatsViewModel = hiltViewModel()) {
  var open by remember { mutableStateOf(false) }

  AdvancedSettingsSimpleItemComposable(
    title = stringResource(R.string.listening_stats_title),
    description = stringResource(R.string.listening_stats_description),
    onclick = {
      viewModel.load()
      open = true
    },
  )

  if (open) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ListeningStatsDialog(state = state, onDismiss = { open = false })
  }
}

@Composable
private fun ListeningStatsDialog(
  state: ListeningStatsState,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.listening_stats_title)) },
    text = {
      Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        when (state) {
          ListeningStatsState.Loading -> {
            StatsLine(stringResource(R.string.listening_stats_loading), polite = true)
          }

          ListeningStatsState.Unavailable -> {
            StatsLine(stringResource(R.string.listening_stats_unavailable), polite = true)
          }

          is ListeningStatsState.Loaded -> {
            StatsContent(state.stats)
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.listening_stats_close)) } },
  )
}

@Composable
private fun StatsContent(stats: ListeningStats) {
  // each line one sentence, read in one go by TalkBack
  StatsLine(stringResource(R.string.listening_stats_today, listeningTime(stats.todaySeconds)), polite = true)
  StatsLine(stringResource(R.string.listening_stats_last_7_days, listeningTime(stats.last7DaysSeconds)))
  StatsLine(stringResource(R.string.listening_stats_last_30_days, listeningTime(stats.last30DaysSeconds)))
  StatsLine(stringResource(R.string.listening_stats_total, listeningTime(stats.totalSeconds)))
  StatsLine(pluralStringResource(R.plurals.listening_stats_streak, stats.streakDays, stats.streakDays))

  if (stats.topBooks.isNotEmpty()) {
    Text(
      text = stringResource(R.string.listening_stats_top_books),
      style = typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
      modifier = Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() },
    )
    stats.topBooks.forEach { book ->
      StatsLine(stringResource(R.string.listening_stats_book, book.title, listeningTime(book.seconds)))
    }
  }
}

@Composable
private fun StatsLine(
  text: String,
  polite: Boolean = false,
) {
  Text(
    text = text,
    style = typography.bodyMedium,
    modifier =
      Modifier
        .padding(bottom = 8.dp)
        // the first line is said when the figures arrive
        .semantics { if (polite) liveRegion = LiveRegionMode.Polite },
  )
}

/** "1 h 25 min", "45 min", or "moins d'une minute". */
@Composable
private fun listeningTime(seconds: Long): String {
  val minutes = seconds / SECONDS_PER_MINUTE
  val hours = minutes / MINUTES_PER_HOUR
  return when {
    minutes < 1 -> stringResource(R.string.listening_stats_less_than_a_minute)
    hours < 1 -> stringResource(R.string.listening_stats_minutes, minutes)
    else -> stringResource(R.string.listening_stats_hours_minutes, hours, minutes % MINUTES_PER_HOUR)
  }
}

private const val SECONDS_PER_MINUTE = 60L
private const val MINUTES_PER_HOUR = 60L
