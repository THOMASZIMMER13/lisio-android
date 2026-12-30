package org.grakovne.lissen.playback

import androidx.media3.common.Player
import androidx.media3.common.Timeline
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CatchUpPlayerTest {
  private val wrapped = mockk<Player>(relaxed = true)
  private val listeners = mutableListOf<Player.Listener>()
  private val scope = TestScope(StandardTestDispatcher())
  private var now = 0L
  private var asked = 0
  private var moved = 0
  private var answer: suspend () -> CatchUpTarget? = { null }

  private lateinit var player: CatchUpPlayer

  @BeforeEach
  fun setUp() {
    every { wrapped.addListener(capture(listeners)) } just Runs
    every { wrapped.playbackState } returns Player.STATE_READY
    every { wrapped.playWhenReady } returns false
    every { wrapped.mediaItemCount } returns 3
    every { wrapped.currentMediaItemIndex } returns 0

    player =
      CatchUpPlayer(
        player = wrapped,
        scope = scope,
        now = { now },
        newerPosition = {
          asked++
          answer()
        },
        onMoved = { moved++ },
      )
  }

  private fun pausedFor(ms: Long) {
    listeners.first().onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
    now += ms
  }

  @Test
  fun `after a short pause playback starts at once`() {
    pausedFor(30_000L)
    player.play()

    verify(exactly = 1) { wrapped.play() }
    assertEquals(0, asked)
  }

  @Test
  fun `after a long pause playback starts from the newer position`() {
    answer = { CatchUpTarget(2, 5_000L) }
    pausedFor(600_000L)
    player.play()
    verify(exactly = 0) { wrapped.play() }

    scope.runCurrent()

    verifyOrder {
      wrapped.seekTo(2, 5_000L)
      wrapped.play()
    }
    assertEquals(1, moved)
  }

  @Test
  fun `the way the system asks to play counts as well`() {
    answer = { CatchUpTarget(2, 5_000L) }
    pausedFor(600_000L)
    player.setPlayWhenReady(true)
    scope.runCurrent()

    verify(exactly = 1) { wrapped.seekTo(2, 5_000L) }
  }

  @Test
  fun `nothing newer, playback starts where it was`() {
    pausedFor(600_000L)
    player.play()
    scope.runCurrent()

    verify(exactly = 1) { wrapped.play() }
    verify(exactly = 0) { wrapped.seekTo(any<Int>(), any<Long>()) }
  }

  @Test
  fun `a server that does not answer holds playback two seconds at most`() {
    answer = { awaitCancellation() }
    pausedFor(600_000L)
    player.play()
    scope.advanceTimeBy(1_900L)
    verify(exactly = 0) { wrapped.play() }

    scope.advanceTimeBy(200L)

    verify(exactly = 1) { wrapped.play() }
  }

  @Test
  fun `a failure to ask does not stop playback`() {
    answer = { error("no network") }
    pausedFor(600_000L)
    player.play()
    scope.runCurrent()

    verify(exactly = 1) { wrapped.play() }
  }

  @Test
  fun `pausing while waiting cancels it`() {
    answer = { awaitCancellation() }
    pausedFor(600_000L)
    player.play()
    scope.runCurrent()
    player.pause()
    scope.advanceTimeBy(5_000L)

    verify(exactly = 0) { wrapped.play() }
  }

  @Test
  fun `pressing play twice asks once`() {
    answer = { awaitCancellation() }
    pausedFor(600_000L)
    player.play()
    scope.runCurrent()
    player.play()
    scope.advanceTimeBy(5_000L)

    assertEquals(1, asked)
    verify(exactly = 1) { wrapped.play() }
  }

  @Test
  fun `a place chosen while waiting is kept`() {
    val pending = CompletableDeferred<CatchUpTarget?>()
    answer = { pending.await() }
    pausedFor(600_000L)
    player.play()
    scope.runCurrent()
    listeners.first().onPositionDiscontinuity(mockk(), mockk(), Player.DISCONTINUITY_REASON_SEEK)
    pending.complete(CatchUpTarget(2, 5_000L))
    scope.runCurrent()

    verify(exactly = 0) { wrapped.seekTo(any<Int>(), any<Long>()) }
    verify(exactly = 1) { wrapped.play() }
  }

  @Test
  fun `a book just opened is at the position just read`() {
    pausedFor(600_000L)
    listeners.first().onTimelineChanged(Timeline.EMPTY, Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED)
    player.play()

    assertEquals(0, asked)
    verify(exactly = 1) { wrapped.play() }
  }

  @Test
  fun `a finished book starts over without asking`() {
    every { wrapped.playbackState } returns Player.STATE_ENDED
    pausedFor(600_000L)
    player.play()

    assertEquals(0, asked)
    verify(exactly = 1) { wrapped.play() }
  }
}
