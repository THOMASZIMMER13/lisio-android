package org.grakovne.lissen.playback.service

import org.grakovne.lissen.domain.TimerOption
import org.grakovne.lissen.persistence.preferences.PlaybackPreferences
import org.grakovne.lissen.playback.night.NightTimer
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultTimerActivator
  @Inject
  constructor(
    private val preferences: PlaybackPreferences,
    private val nightTimer: NightTimer,
  ) {
    private var pending = true

    fun onPlaybackStarted(
      running: TimerOption?,
      onNightTimer: () -> Unit = {},
      applyTimer: (TimerOption) -> Unit,
    ) {
      nightTimer.onPlaybackStarted(running)?.let {
        pending = false
        applyTimer(it)
        onNightTimer()
        return
      }

      if (!pending) return
      pending = false
      preferences.getDefaultTimerOption()?.let { applyTimer(it) }
    }

    fun onTimerManuallySet() {
      nightTimer.onTimerChosen()
      pending = false
    }

    fun onTimerExpired() {
      nightTimer.onTimerExpired()
      pending = true
    }

    fun onNewBookPrepared() {
      pending = true
    }
  }
