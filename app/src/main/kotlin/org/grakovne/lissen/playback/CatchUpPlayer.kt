package org.grakovne.lissen.playback

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import kotlin.coroutines.cancellation.CancellationException

/** Where a resumed book should go: a chapter (one player item each) and a position in it. */
data class CatchUpTarget(
  val mediaItemIndex: Int,
  val positionMs: Long,
)

/**
 * The player as the media session sees it, so whatever resumes a book goes through here: the
 * lock screen, a headset, the car, a widget, Lisio itself. After a long enough pause the book
 * may have been listened to elsewhere: its position is asked first, for at most
 * [ANSWER_TIMEOUT_MS], and playback starts from the newer one. Without an answer it starts
 * where it was. A short pause starts at once.
 *
 * (Resuming when Lisio was closed is not concerned: the book is then fetched anew.)
 */
@OptIn(UnstableApi::class)
class CatchUpPlayer(
  player: Player,
  private val scope: CoroutineScope,
  private val now: () -> Long = SystemClock::elapsedRealtime,
  private val newerPosition: suspend () -> CatchUpTarget?,
  private val onMoved: () -> Unit,
) : ForwardingPlayer(player) {
  private var idleSince: Long? = null
  private var waiting: Job? = null
  private var movedMeanwhile = false

  init {
    player.addListener(
      object : Player.Listener {
        override fun onPlayWhenReadyChanged(
          playWhenReady: Boolean,
          reason: Int,
        ) {
          idleSince = if (playWhenReady) null else now()
        }

        // a queue just built is at the position just read from the server
        override fun onTimelineChanged(
          timeline: Timeline,
          reason: Int,
        ) {
          if (reason != Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) return
          waiting?.cancel()
          idleSince = now()
        }

        override fun onPositionDiscontinuity(
          oldPosition: Player.PositionInfo,
          newPosition: Player.PositionInfo,
          reason: Int,
        ) {
          // the listener chose where to resume while the server was being asked
          if (reason == Player.DISCONTINUITY_REASON_SEEK && waiting?.isActive == true) movedMeanwhile = true
        }
      },
    )
  }

  override fun play() = resume()

  override fun setPlayWhenReady(playWhenReady: Boolean) {
    if (playWhenReady) resume() else pause()
  }

  override fun pause() {
    waiting?.cancel()
    super.pause()
  }

  override fun stop() {
    waiting?.cancel()
    super.stop()
  }

  private fun resume() {
    // a second press while waiting is the same request
    if (waiting?.isActive == true) return

    if (pausedForLong().not()) {
      super.play()
      return
    }

    movedMeanwhile = false
    waiting =
      scope.launch {
        val target =
          try {
            withTimeoutOrNull(ANSWER_TIMEOUT_MS) { newerPosition() }
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            Timber.w(e, "Position elsewhere unknown, resuming where the book was")
            null
          }

        if (target != null && movedMeanwhile.not()) {
          Timber.d("Listened elsewhere meanwhile: resuming at chapter=${target.mediaItemIndex}, ms=${target.positionMs}")
          wrappedPlayer.seekTo(target.mediaItemIndex, target.positionMs)
          onMoved()
        }
        wrappedPlayer.play()
      }
  }

  private fun pausedForLong(): Boolean {
    val since = idleSince ?: return false
    val settled = playbackState == Player.STATE_READY || playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_IDLE
    return settled &&
      playWhenReady.not() &&
      currentMediaItemIndex != C.INDEX_UNSET &&
      mediaItemCount > 0 &&
      now() - since >= LONG_PAUSE_MS
  }

  companion object {
    const val LONG_PAUSE_MS = 60_000L
    const val ANSWER_TIMEOUT_MS = 2_000L
  }
}
