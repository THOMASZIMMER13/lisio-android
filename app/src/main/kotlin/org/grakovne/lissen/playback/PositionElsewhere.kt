package org.grakovne.lissen.playback

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.grakovne.lissen.content.LissenMediaProvider
import org.grakovne.lissen.domain.DetailedItem
import org.grakovne.lissen.playback.service.PlaybackSynchronizationService
import org.grakovne.lissen.playback.service.calculateChapterIndexAndPosition
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Asks the server whether the book in the player was listened to further elsewhere, for
 * [CatchUpPlayer]. Only ever forward, and a position listened to offline and not sent yet
 * still wins (see [LissenMediaProvider.fetchBook]).
 */
@Singleton
@OptIn(UnstableApi::class)
class PositionElsewhere
  @Inject
  constructor(
    private val player: ExoPlayer,
    private val mediaProvider: LissenMediaProvider,
    private val synchronization: PlaybackSynchronizationService,
    private val wakeLock: ShortWakeLock,
  ) {
    suspend fun find(): CatchUpTarget? {
      val item = synchronization.item?.takeIf { it.chapters.size == player.mediaItemCount } ?: return null
      val index = player.currentMediaItemIndex
      val positionMs = player.currentPosition

      val fetched =
        wakeLock.hold(WAKE_LOCK_TIMEOUT_MS) {
          withContext(Dispatchers.IO) { mediaProvider.fetchBook(item.id, item.libraryType) }
        }

      return fetched
        .fold(onSuccess = { it }, onFailure = { null })
        ?.let { catchUpTarget(item, index, positionMs, it) }
    }

    private companion object {
      const val WAKE_LOCK_TIMEOUT_MS = 5_000L
    }
  }

/** Where [playing], at [positionMs] of chapter [index], should move to match [fetched], or null to stay. */
internal fun catchUpTarget(
  playing: DetailedItem,
  index: Int,
  positionMs: Long,
  fetched: DetailedItem,
): CatchUpTarget? {
  if (fetched.id != playing.id) return null
  // read in another order (a podcast sorted meanwhile), the number would mean another place
  if (fetched.chapters.map { it.id } != playing.chapters.map { it.id }) return null

  val chapter = playing.chapters.getOrNull(index) ?: return null
  val target = positionToAdopt(chapter.start + positionMs / MILLIS, fetched.progress?.currentTime) ?: return null

  // finished elsewhere: starting over by itself, or ending at once, would both surprise
  if (fetched.progress?.isFinished == true || playing.isInRestartWindow(target)) return null

  val (targetIndex, targetPosition) = calculateChapterIndexAndPosition(playing, target)
  if (playing.chapters.getOrNull(targetIndex)?.available != true) return null

  return CatchUpTarget(targetIndex, (targetPosition * MILLIS).toLong())
}

private const val MILLIS = 1000.0
