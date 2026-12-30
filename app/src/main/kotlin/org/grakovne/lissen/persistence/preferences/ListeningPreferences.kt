package org.grakovne.lissen.persistence.preferences

import androidx.annotation.Keep
import com.squareup.moshi.JsonClass
import kotlinx.coroutines.flow.Flow
import org.grakovne.lissen.common.moshi
import org.grakovne.lissen.domain.DurationTimerOption
import org.grakovne.lissen.domain.TimerOption
import org.grakovne.lissen.playback.night.NightTimerSettings
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lisio's own listening options (all off by default), kept out of [PlaybackPreferences], which
 * follows upstream: the sleep timer that starts by itself at night, the next book of a series
 * that follows on its own, silences skipped.
 */
@Singleton
class ListeningPreferences
  @Inject
  constructor(
    private val store: SecurePreferenceStore,
  ) {
    val nightTimerFlow: Flow<NightTimerSettings> = store.asFlow(KEY_NIGHT_TIMER, ::getNightTimer)
    val nextInSeriesFlow: Flow<Boolean> = store.asFlow(KEY_NEXT_IN_SERIES, ::isNextInSeriesPlayed)
    val skipSilenceFlow: Flow<Boolean> = store.asFlow(KEY_SKIP_SILENCE, ::isSilenceSkipped)

    fun getNightTimer(): NightTimerSettings =
      store
        .getString(KEY_NIGHT_TIMER)
        ?.let { json ->
          runCatching { nightTimerAdapter.fromJson(json) }
            .onFailure { Timber.w("Stored night timer is unreadable, using the default one: ${it.message}") }
            .getOrNull()
        }?.toSettings()
        ?: NightTimerSettings()

    fun saveNightTimer(settings: NightTimerSettings) = store.putString(KEY_NIGHT_TIMER, nightTimerAdapter.toJson(settings.toDto()))

    /** Whether the next book of a series starts by itself when one ends. */
    fun isNextInSeriesPlayed(): Boolean = store.getBoolean(KEY_NEXT_IN_SERIES, false)

    fun saveNextInSeriesPlayed(enabled: Boolean) = store.putBoolean(KEY_NEXT_IN_SERIES, enabled)

    fun isSilenceSkipped(): Boolean = store.getBoolean(KEY_SKIP_SILENCE, false)

    fun saveSilenceSkipped(enabled: Boolean) = store.putBoolean(KEY_SKIP_SILENCE, enabled)

    internal fun export(): ListeningBackup =
      ListeningBackup(
        nightTimer = getNightTimer().toDto(),
        nextInSeries = isNextInSeriesPlayed(),
        skipSilence = isSilenceSkipped(),
      )

    internal fun import(backup: ListeningBackup) {
      backup.nightTimer?.let { saveNightTimer(it.toSettings()) }
      backup.nextInSeries?.let { saveNextInSeriesPlayed(it) }
      backup.skipSilence?.let { saveSilenceSkipped(it) }
    }

    private companion object {
      const val KEY_NIGHT_TIMER = "lisio_night_timer"
      const val KEY_NEXT_IN_SERIES = "lisio_next_in_series_played"
      const val KEY_SKIP_SILENCE = "lisio_skip_silence"

      val nightTimerAdapter = moshi.adapter(NightTimerDto::class.java)
    }
  }

/** [ListeningPreferences] in a settings backup. */
@Keep
@JsonClass(generateAdapter = true)
data class ListeningBackup(
  val nightTimer: NightTimerDto? = null,
  val nextInSeries: Boolean? = null,
  val skipSilence: Boolean? = null,
)

@Keep
@JsonClass(generateAdapter = true)
data class NightTimerDto(
  val enabled: Boolean = false,
  val startMinute: Int? = null,
  val endMinute: Int? = null,
  val type: String? = null,
  val minutes: Int? = null,
  val count: Int? = null,
) {
  internal fun toSettings(): NightTimerSettings {
    val default = NightTimerSettings()
    val option: TimerOption? = type?.let { TimerOptionDto(type = it, minutes = minutes, count = count).toTimerOption() }
    return NightTimerSettings(
      enabled = enabled,
      startMinute = startMinute?.takeIf { it in MINUTES_OF_DAY } ?: default.startMinute,
      endMinute = endMinute?.takeIf { it in MINUTES_OF_DAY } ?: default.endMinute,
      option = option?.takeUnless { it is DurationTimerOption && it.duration < 1 } ?: default.option,
    )
  }
}

internal fun NightTimerSettings.toDto(): NightTimerDto {
  val option = option.toDto()
  return NightTimerDto(
    enabled = enabled,
    startMinute = startMinute,
    endMinute = endMinute,
    type = option.type,
    minutes = option.minutes,
    count = option.count,
  )
}

private val MINUTES_OF_DAY = 0 until 24 * 60
