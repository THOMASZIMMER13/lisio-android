package org.grakovne.lissen.ui.components

import android.content.Context
import org.grakovne.lissen.R
import org.grakovne.lissen.domain.ChaptersTimerOption
import org.grakovne.lissen.domain.DurationTimerOption
import org.grakovne.lissen.domain.LibraryType
import org.grakovne.lissen.domain.TimerOption

/** What a sleep timer is called wherever it is chosen or shown: "30 minutes", "When the chapter ends", "After 3 chapters". */
internal fun TimerOption?.timerOptionText(
  context: Context,
  libraryType: LibraryType,
): String {
  val podcast = libraryType != LibraryType.LIBRARY

  return when (this) {
    null -> {
      context.getString(R.string.timer_option_disabled)
    }

    is DurationTimerOption -> {
      context.resources.getQuantityString(R.plurals.timer_option_after_time, duration, duration)
    }

    is ChaptersTimerOption -> {
      when {
        chapters == 1 && podcast -> context.getString(R.string.timer_option_after_current_episode)
        chapters == 1 -> context.getString(R.string.timer_option_after_current_chapter)
        podcast -> context.resources.getQuantityString(R.plurals.timer_option_after_episodes, chapters, chapters)
        else -> context.resources.getQuantityString(R.plurals.timer_option_after_chapters, chapters, chapters)
      }
    }
  }
}
