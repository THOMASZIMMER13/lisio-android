package org.grakovne.lissen.playback.service

import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import org.grakovne.lissen.domain.ChaptersTimerOption
import org.grakovne.lissen.domain.DurationTimerOption
import org.grakovne.lissen.domain.TimerOption
import org.grakovne.lissen.playback.PlaybackEvent
import org.grakovne.lissen.playback.PlaybackEventBus
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackTimer
  @Inject
  constructor(
    private val playbackEventBus: PlaybackEventBus,
    private val exoPlayer: ExoPlayer,
  ) {
    private var option: TimerOption? = null
    private var timer: SuspendableCountDownTimer? = null

    // a chapter timer expires when the player actually stops at the end of its last chapter (one
    // player item per chapter), not when the countdown (thrown off by buffering while
    // streaming) reaches zero
    private var targetIndex: Int? = null

    /** A chapter timer runs and its last chapter is playing. */
    val isChaptersTimerOnTargetChapter: Boolean
      get() = targetIndex != null && exoPlayer.currentMediaItemIndex == targetIndex

    private val playerListener =
      object : Player.Listener {
        override fun onPlayWhenReadyChanged(
          playWhenReady: Boolean,
          reason: Int,
        ) {
          if (shouldExpireAtChapterEnd(targetIndex != null, playWhenReady, reason)) {
            Timber.d("Chapter ended with a chapter-end timer, expiring")
            expire()
          }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
          val currentTimer = timer ?: return

          if (option is ChaptersTimerOption) {
            when (isPlaying) {
              true -> {
                timer = currentTimer.resume()
              }

              false -> {
                currentTimer.pause()
                playbackEventBus.emit(PlaybackEvent.TimerPaused)
              }
            }
          }
        }

        override fun onPositionDiscontinuity(
          oldPosition: Player.PositionInfo,
          newPosition: Player.PositionInfo,
          reason: Int,
        ) {
          if (newPosition.mediaItemIndex != oldPosition.mediaItemIndex) pauseAtTheTargetsEnd()
        }
      }

    @OptIn(UnstableApi::class)
    fun startTimer(
      delayInSeconds: Double,
      option: TimerOption,
      targetIndex: Int? = null,
    ) {
      Timber.d("Starting timer: ${delayInSeconds.toInt()}s, option=$option, targetIndex=$targetIndex")
      stopTimer()

      val totalMillis = (delayInSeconds * 1000).toLong()
      if (totalMillis <= 0L) return

      broadcastRemaining(delayInSeconds.toLong())

      timer =
        SuspendableCountDownTimer(
          totalMillis = totalMillis,
          intervalMillis = 500L,
          onTickSeconds = { seconds -> broadcastRemaining(seconds) },
          onFinished = {
            when (option) {
              // the countdown only drives the display and the fade; the player pauses itself
              // at the chapter's actual end, which then expires the timer
              is ChaptersTimerOption -> Timber.d("Chapter countdown over, waiting for the chapter to end")

              is DurationTimerOption -> expire()
            }
          },
        ).also { it.start() }

      exoPlayer.removeListener(playerListener)
      exoPlayer.addListener(playerListener)

      this.option = option
      this.targetIndex = targetIndex.takeIf { option is ChaptersTimerOption }
      pauseAtTheTargetsEnd()

      if (exoPlayer.isPlaying.not() && option is ChaptersTimerOption) {
        timer?.pause()
      }
    }

    /** Media3 pauses exactly at the end of an item, when asked to: only for the timer's last chapter. */
    @OptIn(UnstableApi::class)
    private fun pauseAtTheTargetsEnd() {
      exoPlayer.pauseAtEndOfMediaItems = isChaptersTimerOnTargetChapter
    }

    /** The outro of the timer's last chapter begins, and it is skipped: the chapter ends here. */
    fun expireAtOutro() {
      if (isChaptersTimerOnTargetChapter) expire()
    }

    private fun broadcastRemaining(seconds: Long) {
      playbackEventBus.emit(PlaybackEvent.TimerTick(seconds))
    }

    private fun expire() {
      Timber.d("Timer expired, broadcasting")
      // An expiry is not a cancellation: drop the timer first so stopTimer() below
      // does not emit TimerCancelled and make the fade revert the volume at the pause.
      timer?.cancel()
      timer = null
      playbackEventBus.emit(PlaybackEvent.TimerExpired)
      stopTimer()
    }

    @OptIn(UnstableApi::class)
    fun stopTimer() {
      Timber.d("Stopping timer")
      timer?.let { playbackEventBus.emit(PlaybackEvent.TimerCancelled) }
      timer?.cancel()
      timer = null

      targetIndex = null
      exoPlayer.pauseAtEndOfMediaItems = false
      exoPlayer.removeListener(playerListener)
    }
  }

/**
 * Whether a pause reported by the player is the end of the chapter a chapter-end timer waits
 * for: the player stopped by itself at the end of the current item, not a pause by the listener.
 */
internal fun shouldExpireAtChapterEnd(
  waitingForChapterEnd: Boolean,
  playWhenReady: Boolean,
  reason: Int,
): Boolean = waitingForChapterEnd && !playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM
