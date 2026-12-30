package org.grakovne.lissen.ui.components.slider

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.grakovne.lissen.domain.ChaptersTimerOption
import org.grakovne.lissen.domain.DurationTimerOption
import org.grakovne.lissen.domain.LibraryType
import org.grakovne.lissen.domain.TimerOption
import org.grakovne.lissen.ui.components.timerOptionText
import kotlin.math.roundToInt

@Composable
fun SleepTimerSlider(
  context: Context,
  libraryType: LibraryType,
  option: TimerOption?,
  modifier: Modifier = Modifier,
  onUpdate: (TimerOption?) -> Unit,
) {
  val floatRange = INTERNAL_MIN_VALUE.toFloat()..INTERNAL_MAX_VALUE.toFloat()

  CommonSlider(
    internalValue = option.toInternalValue(),
    range = INTERNAL_MIN_VALUE..INTERNAL_MAX_VALUE,
    formatHeader = { it.coerceIn(floatRange).toTimerOption().timerOptionText(context, libraryType) },
    formatIndex = { it.toLabelIcon() },
    modifier = modifier,
    labeledIndexes = labeledIndexes,
    onUpdate = { sliderValue -> onUpdate(sliderValue.coerceIn(floatRange).toTimerOption()) },
  )
}

private fun TimerOption?.toInternalValue(): Int =
  when (this) {
    null -> INTERNAL_DISABLED
    is DurationTimerOption -> duration.coerceIn(1, INTERNAL_MAX_VALUE)
    is ChaptersTimerOption -> -chapters.coerceIn(1, MAX_CHAPTERS)
  }

private fun Float.toTimerOption(): TimerOption? {
  val value = roundToInt().coerceIn(INTERNAL_MIN_VALUE, INTERNAL_MAX_VALUE)

  return when {
    value == INTERNAL_DISABLED -> null
    value < INTERNAL_DISABLED -> ChaptersTimerOption(-value)
    else -> DurationTimerOption(value)
  }
}

// left of "off", the chapters: one (the end of this chapter), two...
private fun Int.toLabelIcon(): Any =
  when {
    this == INTERNAL_DISABLED -> Icons.Outlined.Close
    this == INTERNAL_CHAPTER_END -> Icons.Outlined.MusicNote
    this < INTERNAL_CHAPTER_END -> -this
    else -> this
  }

private const val MAX_CHAPTERS = 10
private const val INTERNAL_MIN_VALUE = -MAX_CHAPTERS
private const val INTERNAL_MAX_VALUE = 120
private const val INTERNAL_DISABLED = 0
private const val INTERNAL_CHAPTER_END = -1

private val labeledIndexes =
  (INTERNAL_MIN_VALUE..INTERNAL_DISABLED).toList() + (5..INTERNAL_MAX_VALUE step 5)
