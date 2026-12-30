package org.grakovne.lissen.playback

import org.grakovne.lissen.domain.MediaProgress
import org.grakovne.lissen.playback.PlaybackFixtures.chapter
import org.grakovne.lissen.playback.PlaybackFixtures.podcast
import org.grakovne.lissen.playback.PlaybackFixtures.progress
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** Chapters of 30, 40 and 50 s; the player is 10 s into the first. */
class CatchUpTargetTest {
  private val playing = podcast()

  private fun target(fetched: org.grakovne.lissen.domain.DetailedItem) = catchUpTarget(playing, 0, 10_000L, fetched)

  @Test
  fun `a book listened further elsewhere resumes there, in its chapter`() {
    assertEquals(CatchUpTarget(1, 15_000L), target(podcast(progress = progress(45.0))))
  }

  @Test
  fun `an older position, the same one or none keeps the place`() {
    assertNull(target(podcast(progress = progress(5.0))))
    assertNull(target(podcast(progress = progress(10.5))))
    assertNull(target(podcast()))
  }

  @Test
  fun `a book finished elsewhere stays where it is`() {
    assertNull(target(podcast(progress = MediaProgress(currentTime = 120.0, isFinished = true, lastUpdate = 1L))))
    assertNull(target(podcast(progress = progress(118.0))))
  }

  @Test
  fun `another item or another order is not a place in this one`() {
    assertNull(target(podcast(id = "another", progress = progress(45.0))))
    assertNull(target(podcast(progress = progress(45.0), chapters = playing.chapters.reversed())))
  }

  @Test
  fun `a chapter that is not on the phone is not jumped to`() {
    val partial = podcast(chapters = listOf(chapter("c0", 0, 30.0, 1L), chapter("c1", 1, 40.0, 2L, available = false)))
    assertNull(catchUpTarget(partial, 0, 10_000L, partial.copy(progress = progress(45.0))))
  }
}
