package org.grakovne.lissen.playback

import org.grakovne.lissen.domain.CurrentEpisodeTimerOption
import org.grakovne.lissen.domain.DurationTimerOption
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ShakeToExtendTimerTest {
  @Test
  fun `a phone at rest or turned over is not a shake, a firm shake is`() {
    // at rest: gravity only
    assertFalse(isShake(0f, 0f, 9.81f))
    // turned over or carried while walking: a little more
    assertFalse(isShake(6f, 4f, 12f))
    // a deliberate shake: well over twice gravity
    assertTrue(isShake(22f, 14f, 9f))
  }

  @Test
  fun `only a timed sleep timer in its last minute listens, with the setting on`() {
    val thirtyMinutes = DurationTimerOption(30)

    assertTrue(listensForShake(enabled = true, option = thirtyMinutes, remainingSeconds = 45))
    assertTrue(listensForShake(enabled = true, option = thirtyMinutes, remainingSeconds = SHAKE_WINDOW_SECONDS))
    // not before the last minute, nor once over
    assertFalse(listensForShake(enabled = true, option = thirtyMinutes, remainingSeconds = 300))
    assertFalse(listensForShake(enabled = true, option = thirtyMinutes, remainingSeconds = 0))
    // a chapter-end timer, no timer, or the setting off
    assertFalse(listensForShake(enabled = true, option = CurrentEpisodeTimerOption, remainingSeconds = 45))
    assertFalse(listensForShake(enabled = true, option = null, remainingSeconds = 45))
    assertFalse(listensForShake(enabled = false, option = thirtyMinutes, remainingSeconds = 45))
  }
}
