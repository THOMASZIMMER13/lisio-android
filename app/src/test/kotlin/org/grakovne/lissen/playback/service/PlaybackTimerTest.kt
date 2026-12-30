package org.grakovne.lissen.playback.service

import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.unmockkConstructor
import io.mockk.verify
import org.grakovne.lissen.domain.ChaptersTimerOption
import org.grakovne.lissen.domain.DurationTimerOption
import org.grakovne.lissen.playback.PlaybackEvent
import org.grakovne.lissen.playback.PlaybackEventBus
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/** The player is driven by hand: one item per chapter. */
class PlaybackTimerTest {
  private val bus = mockk<PlaybackEventBus>(relaxed = true)
  private val player = mockk<ExoPlayer>(relaxed = true)
  private val listeners = mutableListOf<Player.Listener>()
  private var index = 0
  private var pauseAtEnd = false

  private val timer = PlaybackTimer(bus, player)

  @BeforeEach
  fun setUp() {
    mockkConstructor(SuspendableCountDownTimer::class)
    every { anyConstructed<SuspendableCountDownTimer>().start() } returns mockk(relaxed = true)
    every { anyConstructed<SuspendableCountDownTimer>().cancel() } just Runs
    every { anyConstructed<SuspendableCountDownTimer>().pause() } returns 0L
    every { player.addListener(capture(listeners)) } just Runs
    every { player.isPlaying } returns true
    every { player.currentMediaItemIndex } answers { index }
    every { player.pauseAtEndOfMediaItems = any() } answers { pauseAtEnd = firstArg() }
  }

  @AfterEach
  fun tearDown() = unmockkConstructor(SuspendableCountDownTimer::class)

  private fun arriveAt(chapter: Int) {
    val from = position(index)
    index = chapter
    listeners.last().onPositionDiscontinuity(from, position(chapter), Player.DISCONTINUITY_REASON_AUTO_TRANSITION)
  }

  private fun position(chapter: Int) = Player.PositionInfo(null, chapter, null, null, chapter, 0L, 0L, -1, -1)

  @Test
  fun `the player only stops by itself in the last chapter of the timer`() {
    timer.startTimer(100.0, ChaptersTimerOption(3), targetIndex = 2)
    assertFalse(pauseAtEnd)

    arriveAt(1)
    assertFalse(pauseAtEnd)
    assertFalse(timer.isChaptersTimerOnTargetChapter)

    arriveAt(2)
    assertTrue(pauseAtEnd)
    assertTrue(timer.isChaptersTimerOnTargetChapter)
  }

  @Test
  fun `the end of that chapter expires it`() {
    timer.startTimer(100.0, ChaptersTimerOption(1), targetIndex = 0)
    assertTrue(pauseAtEnd)
    listeners.last().onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM)

    verify(exactly = 1) { bus.emit(PlaybackEvent.TimerExpired) }
    assertFalse(pauseAtEnd)
    assertFalse(timer.isChaptersTimerOnTargetChapter)
  }

  @Test
  fun `the skipped outro of an earlier chapter does not`() {
    timer.startTimer(100.0, ChaptersTimerOption(2), targetIndex = 1)
    timer.expireAtOutro()
    verify(exactly = 0) { bus.emit(PlaybackEvent.TimerExpired) }

    arriveAt(1)
    timer.expireAtOutro()
    verify(exactly = 1) { bus.emit(PlaybackEvent.TimerExpired) }
  }

  @Test
  fun `a timer of minutes never stops at a chapter`() {
    timer.startTimer(600.0, DurationTimerOption(10))
    arriveAt(1)

    assertFalse(pauseAtEnd)
    assertFalse(timer.isChaptersTimerOnTargetChapter)
  }

  @Test
  fun `cancelled, it leaves the player alone`() {
    timer.startTimer(100.0, ChaptersTimerOption(1), targetIndex = 0)
    timer.stopTimer()

    assertFalse(pauseAtEnd)
  }
}
