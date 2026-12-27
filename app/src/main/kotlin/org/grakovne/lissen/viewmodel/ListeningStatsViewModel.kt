package org.grakovne.lissen.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.grakovne.lissen.channel.audiobookshelf.common.api.AudioBookshelfRepository
import org.grakovne.lissen.channel.audiobookshelf.common.model.stats.ListeningStatsResponse
import java.time.LocalDate
import javax.inject.Inject

/** A book among the most listened, and how long. */
data class ListenedBook(
  val title: String,
  val seconds: Long,
)

/** What the listening statistics say, in seconds and days. */
data class ListeningStats(
  val todaySeconds: Long,
  val last7DaysSeconds: Long,
  val last30DaysSeconds: Long,
  val totalSeconds: Long,
  // days in a row with some listening, up to today (or yesterday when nothing yet today)
  val streakDays: Int,
  val topBooks: List<ListenedBook>,
)

/** The statistics from Audiobookshelf's answer, as of [today]. */
internal fun summarize(
  response: ListeningStatsResponse,
  today: LocalDate,
  topCount: Int = TOP_BOOKS,
): ListeningStats {
  val days = response.days.orEmpty()

  fun secondsOn(day: LocalDate): Double = days[day.toString()] ?: 0.0

  fun lastDays(count: Int): Long = (0 until count).sumOf { secondsOn(today.minusDays(it.toLong())) }.toLong()

  val todaySeconds = (response.today ?: secondsOn(today)).toLong()
  val streakStart = if (secondsOn(today) > 0 || todaySeconds > 0) today else today.minusDays(1)
  val streak = generateSequence(streakStart) { it.minusDays(1) }.takeWhile { secondsOn(it) > 0 }.count()

  val topBooks =
    response.items
      .orEmpty()
      .values
      .mapNotNull { item ->
        val title = item.mediaMetadata?.title?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val seconds = item.timeListening?.toLong()?.takeIf { it > 0 } ?: return@mapNotNull null
        ListenedBook(title, seconds)
      }.sortedByDescending { it.seconds }
      .take(topCount)

  return ListeningStats(
    todaySeconds = todaySeconds,
    last7DaysSeconds = lastDays(7),
    last30DaysSeconds = lastDays(30),
    totalSeconds = (response.totalTime ?: days.values.sum()).toLong(),
    streakDays = streak,
    topBooks = topBooks,
  )
}

private const val TOP_BOOKS = 5

/**
 * "Today" as the server counts it: its days are dated in its own time zone, which may not be
 * the phone's (a server abroad, a phone on holiday, the hour around midnight). A day after the
 * phone's date in the answer means the server is already there; no entry for the phone's date,
 * while the server's "today" matches the day before, means it is not there yet.
 */
internal fun serverToday(
  response: ListeningStatsResponse,
  phoneToday: LocalDate,
): LocalDate {
  val days = response.days.orEmpty()
  val tomorrow = phoneToday.plusDays(1)
  if (days.containsKey(tomorrow.toString())) return tomorrow

  val yesterday = phoneToday.minusDays(1)
  val todaySeconds = response.today?.takeIf { it > 0 } ?: return phoneToday
  val behind = days.containsKey(phoneToday.toString()).not() && days[yesterday.toString()] == todaySeconds
  return if (behind) yesterday else phoneToday
}

sealed interface ListeningStatsState {
  data object Loading : ListeningStatsState

  data class Loaded(
    val stats: ListeningStats,
  ) : ListeningStatsState

  /** The server did not answer (offline, or an older Audiobookshelf). */
  data object Unavailable : ListeningStatsState
}

/** Settings > Listening statistics: asked to the server each time the window opens. */
@HiltViewModel
class ListeningStatsViewModel
  @Inject
  constructor(
    private val repository: AudioBookshelfRepository,
  ) : ViewModel() {
    private val _state = MutableStateFlow<ListeningStatsState>(ListeningStatsState.Loading)
    val state: StateFlow<ListeningStatsState> = _state.asStateFlow()

    fun load() {
      _state.value = ListeningStatsState.Loading
      viewModelScope.launch {
        _state.value =
          repository.fetchListeningStats().fold(
            onSuccess = { ListeningStatsState.Loaded(summarize(it, serverToday(it, LocalDate.now()))) },
            onFailure = { ListeningStatsState.Unavailable },
          )
      }
    }
  }
