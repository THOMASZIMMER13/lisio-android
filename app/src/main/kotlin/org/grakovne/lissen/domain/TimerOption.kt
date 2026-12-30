package org.grakovne.lissen.domain

import java.io.Serializable

sealed interface TimerOption : Serializable

class DurationTimerOption(
  val duration: Int,
) : TimerOption

/** Stops at the end of the [chapters]-th chapter from the current one, which counts as the first. */
data class ChaptersTimerOption(
  val chapters: Int,
) : TimerOption {
  init {
    require(chapters >= 1) { "Chapters timer must cover at least one chapter" }
  }
}
