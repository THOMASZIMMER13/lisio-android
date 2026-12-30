package org.grakovne.lissen.playback

import org.grakovne.lissen.domain.DetailedItem
import org.grakovne.lissen.playback.autoskip.AutoSkipConfiguration
import org.grakovne.lissen.playback.autoskip.chapterEndSeconds
import org.grakovne.lissen.playback.autoskip.introSecondsOf
import org.grakovne.lissen.playback.service.calculateChapterIndexAndPosition

/** Where a chapter timer stops: [chapters] left, the last one being [targetIndex], reached in about [delaySeconds]. */
internal data class ChaptersTimerPlan(
  val chapters: Int,
  val targetIndex: Int,
  val targetChapterId: String,
  val delaySeconds: Double,
)

/**
 * Plans a chapter timer from [position]. A timer already running keeps its [targetChapterId]
 * wherever playback moves, by id since reordering a podcast moves the index; past it, the
 * chapter being played is the last. Without a target, [chapters] are counted from here, at
 * most down to the end of the item. Null for an item without chapters.
 */
internal fun planChaptersTimer(
  item: DetailedItem,
  position: Double,
  chapters: Int,
  targetChapterId: String?,
  speed: Float,
  autoSkip: AutoSkipConfiguration = AutoSkipConfiguration.disabled,
): ChaptersTimerPlan? {
  val (index, chapterPosition) = calculateChapterIndexAndPosition(item, position)
  val current = item.chapters.getOrNull(index) ?: return null

  val targetIndex =
    item.chapters
      .indexOfFirst { it.id == targetChapterId }
      .takeIf { it >= 0 }
      ?.coerceAtLeast(index)
      ?: (index + chapters - 1).coerceIn(index, item.chapters.lastIndex)

  val inCurrent = (autoSkip.chapterEndSeconds(current, chapterPosition) - chapterPosition).coerceAtLeast(0.0)
  val inNext =
    (index + 1..targetIndex).sumOf {
      autoSkip.chapterEndSeconds(item.chapters[it], 0.0) - autoSkip.introSecondsOf(item.chapters[it])
    }

  return ChaptersTimerPlan(
    chapters = targetIndex - index + 1,
    targetIndex = targetIndex,
    targetChapterId = item.chapters[targetIndex].id,
    delaySeconds = (inCurrent + inNext) / speed,
  )
}
