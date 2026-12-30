package org.grakovne.lissen.playback

import org.grakovne.lissen.playback.PlaybackFixtures.podcast
import org.grakovne.lissen.playback.autoskip.AutoSkipConfiguration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** Chapters of 30, 40 and 50 s. */
class ChaptersTimerPlanTest {
  private fun plan(
    position: Double,
    chapters: Int,
    target: String? = null,
    speed: Float = 1f,
    autoSkip: AutoSkipConfiguration = AutoSkipConfiguration.disabled,
  ) = planChaptersTimer(podcast(), position, chapters, target, speed, autoSkip)

  @Test
  fun `one chapter is the end of the one playing`() {
    assertEquals(ChaptersTimerPlan(1, 0, "c0", 20.0), plan(position = 10.0, chapters = 1))
  }

  @Test
  fun `several chapters add up`() {
    assertEquals(ChaptersTimerPlan(2, 1, "c1", 60.0), plan(position = 10.0, chapters = 2))
  }

  @Test
  fun `the speed shortens the wait`() {
    assertEquals(30.0, plan(position = 10.0, chapters = 2, speed = 2f)?.delaySeconds)
  }

  @Test
  fun `more chapters than are left stop at the last one`() {
    assertEquals(ChaptersTimerPlan(2, 2, "c2", 80.0), plan(position = 40.0, chapters = 5))
  }

  @Test
  fun `the target stays as chapters go by`() {
    assertEquals(ChaptersTimerPlan(1, 1, "c1", 40.0), plan(position = 30.0, chapters = 2, target = "c1"))
  }

  @Test
  fun `going back keeps the target, with more chapters to it`() {
    assertEquals(ChaptersTimerPlan(3, 2, "c2", 120.0), plan(position = 0.0, chapters = 1, target = "c2"))
  }

  @Test
  fun `past the target, the chapter playing is the last`() {
    assertEquals(ChaptersTimerPlan(1, 2, "c2", 50.0), plan(position = 70.0, chapters = 2, target = "c0"))
  }

  @Test
  fun `a target of another item is forgotten`() {
    assertEquals(2, plan(position = 0.0, chapters = 2, target = "elsewhere")?.chapters)
  }

  @Test
  fun `skipped intros and outros are not waited for`() {
    val skip = AutoSkipConfiguration(introSeconds = 5, outroSeconds = 3)
    // 10 to 27 in the first, 5 to 37 in the second
    assertEquals(17.0 + 32.0, plan(position = 10.0, chapters = 2, autoSkip = skip)?.delaySeconds)
  }

  @Test
  fun `an item without chapters has no such timer`() {
    assertNull(planChaptersTimer(podcast(chapters = emptyList()), 0.0, 1, null, 1f))
  }
}
