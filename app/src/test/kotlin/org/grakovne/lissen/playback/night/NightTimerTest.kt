package org.grakovne.lissen.playback.night

import io.mockk.every
import io.mockk.mockk
import org.grakovne.lissen.domain.ChaptersTimerOption
import org.grakovne.lissen.domain.DurationTimerOption
import org.grakovne.lissen.domain.TimerOption
import org.grakovne.lissen.persistence.preferences.ListeningPreferences
import org.grakovne.lissen.persistence.preferences.PlaybackPreferences
import org.grakovne.lissen.playback.service.DefaultTimerActivator
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime

class NightTimerTest {
  private val evening = LocalDate.of(2026, 12, 30)
  private var now: LocalDateTime = evening.atTime(23, 0)
  private var settings = NightTimerSettings(enabled = true, startMinute = 22 * 60, endMinute = 6 * 60, option = ChaptersTimerOption(2))

  private val preferences = mockk<ListeningPreferences> { every { getNightTimer() } answers { settings } }
  private val usual = mockk<PlaybackPreferences> { every { getDefaultTimerOption() } returns null }
  private val timer = NightTimer(preferences).apply { clock = { now } }

  @Test
  fun `the hours may pass midnight, and the night keeps its name`() {
    assertEquals(evening, settings.nightAt(evening.atTime(22, 0)))
    assertEquals(evening, settings.nightAt(evening.plusDays(1).atTime(5, 59)))
    assertNull(settings.nightAt(evening.plusDays(1).atTime(6, 0)))
    assertNull(settings.nightAt(evening.atTime(21, 59)))
  }

  @Test
  fun `the hours may stay within a day`() {
    val nap = settings.copy(startMinute = 13 * 60, endMinute = 15 * 60)
    assertEquals(evening, nap.nightAt(evening.atTime(13, 0)))
    assertNull(nap.nightAt(evening.atTime(15, 0)))
    assertNull(nap.nightAt(evening.atTime(2, 0)))
  }

  @Test
  fun `the same hour at both ends is the whole day`() {
    assertNotNull(settings.copy(startMinute = 0, endMinute = 0).nightAt(evening.atTime(12, 0)))
  }

  @Test
  fun `playback at night starts it, once`() {
    assertEquals(ChaptersTimerOption(2), timer.onPlaybackStarted(running = null))
    assertNull(timer.onPlaybackStarted(running = null))
  }

  @Test
  fun `neither off nor in the daytime`() {
    now = evening.atTime(12, 0)
    assertNull(timer.onPlaybackStarted(running = null))

    now = evening.atTime(23, 0)
    settings = settings.copy(enabled = false)
    assertNull(timer.onPlaybackStarted(running = null))
  }

  @Test
  fun `a timer already running is left alone`() {
    assertNull(timer.onPlaybackStarted(running = DurationTimerOption(60)))
    assertNull(timer.onPlaybackStarted(running = null))
  }

  @Test
  fun `cancelled by the listener, it stays off until the next night`() {
    timer.onPlaybackStarted(running = null)
    timer.onTimerChosen()
    now = evening.plusDays(1).atTime(3, 0)
    assertNull(timer.onPlaybackStarted(running = null))

    now = evening.plusDays(1).atTime(22, 30)
    assertNotNull(timer.onPlaybackStarted(running = null))
  }

  @Test
  fun `once it has stopped playback, playing again starts it again`() {
    timer.onPlaybackStarted(running = null)
    timer.onTimerExpired()
    assertNotNull(timer.onPlaybackStarted(running = null))
  }

  @Test
  fun `turned on during the evening, it works the same evening`() {
    settings = settings.copy(enabled = false)
    timer.onTimerChosen()
    settings = settings.copy(enabled = true)
    assertNotNull(timer.onPlaybackStarted(running = null))
  }

  @Test
  fun `at night it takes the place of the usual timer, by day the usual one remains`() {
    every { usual.getDefaultTimerOption() } returns DurationTimerOption(60)
    val activator = DefaultTimerActivator(usual, timer)
    val applied = mutableListOf<TimerOption>()
    var announced = 0

    // as MediaRepository does: applying a timer goes through onTimerManuallySet
    fun start() =
      activator.onPlaybackStarted(running = null, onNightTimer = { announced++ }) {
        applied += it
        activator.onTimerManuallySet()
      }

    start()
    start()
    assertEquals(listOf<TimerOption>(ChaptersTimerOption(2)), applied)
    assertEquals(1, announced)

    now = evening.plusDays(1).atTime(12, 0)
    activator.onNewBookPrepared()
    start()
    assertEquals(60, (applied.last() as DurationTimerOption).duration)
    assertEquals(1, announced)
  }
}
