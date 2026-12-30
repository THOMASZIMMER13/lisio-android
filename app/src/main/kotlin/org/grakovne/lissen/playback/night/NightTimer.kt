package org.grakovne.lissen.playback.night

import org.grakovne.lissen.domain.DurationTimerOption
import org.grakovne.lissen.domain.TimerOption
import org.grakovne.lissen.persistence.preferences.ListeningPreferences
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

/** Between [startMinute] and [endMinute] (minutes of the day, maybe past midnight), playback starts with [option]. */
data class NightTimerSettings(
  val enabled: Boolean = false,
  val startMinute: Int = 22 * 60,
  val endMinute: Int = 6 * 60,
  val option: TimerOption = DurationTimerOption(30),
)

/**
 * The night [now] belongs to, named by the day it starts, or null outside the hours. The same
 * hour at both ends means the whole day.
 */
internal fun NightTimerSettings.nightAt(now: LocalDateTime): LocalDate? {
  val minute = now.hour * 60 + now.minute
  val today = now.toLocalDate()

  return when {
    startMinute < endMinute -> today.takeIf { minute in startMinute until endMinute }
    minute >= startMinute -> today
    minute < endMinute -> today.minusDays(1)
    else -> null
  }
}

/**
 * The sleep timer that starts by itself when a book is played at night. Once per night: a timer
 * the listener cancels or replaces stays as they left it until the next night. Only when the
 * timer has run to its end does playing again, still awake, start it once more.
 */
@Singleton
class NightTimer
  @Inject
  constructor(
    private val preferences: ListeningPreferences,
  ) {
    internal var clock: () -> LocalDateTime = LocalDateTime::now

    private var settledNight: LocalDate? = null

    /** The timer to start now that playback starts, or null: off, daytime, one running, or night already settled. */
    fun onPlaybackStarted(running: TimerOption?): TimerOption? {
      val settings = preferences.getNightTimer().takeIf { it.enabled } ?: return null
      val night = settings.nightAt(clock()) ?: return null
      if (settledNight == night) return null

      settledNight = night
      return settings.option.takeIf { running == null }
    }

    /** The listener chose a timer, or none: tonight is settled. */
    fun onTimerChosen() {
      settledNight = preferences.getNightTimer().takeIf { it.enabled }?.nightAt(clock())
    }

    fun onTimerExpired() {
      settledNight = null
    }
  }
