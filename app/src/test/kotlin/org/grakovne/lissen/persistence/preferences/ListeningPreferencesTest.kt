package org.grakovne.lissen.persistence.preferences

import org.grakovne.lissen.common.moshi
import org.grakovne.lissen.domain.ChaptersTimerOption
import org.grakovne.lissen.domain.DurationTimerOption
import org.grakovne.lissen.domain.TimerOption
import org.grakovne.lissen.playback.night.NightTimerSettings
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ListeningPreferencesTest {
  private val backups = moshi.adapter(ListeningBackup::class.java)
  private val timers = moshi.adapter(TimerOptionDto::class.java)

  private fun roundTrip(settings: NightTimerSettings): NightTimerSettings =
    backups.fromJson(backups.toJson(ListeningBackup(nightTimer = settings.toDto())))!!.nightTimer!!.toSettings()

  private fun stored(json: String): TimerOption? = timers.fromJson(json)?.toTimerOption()

  @Test
  fun `a night timer survives a backup`() {
    val chapters = NightTimerSettings(enabled = true, startMinute = 23 * 60 + 30, endMinute = 7 * 60, option = ChaptersTimerOption(3))
    assertEquals(chapters, roundTrip(chapters))

    val minutes = roundTrip(chapters.copy(option = DurationTimerOption(45)))
    assertEquals(45, (minutes.option as DurationTimerOption).duration)
  }

  @Test
  fun `broken values fall back to the usual ones`() {
    val settings = NightTimerDto(enabled = true, startMinute = 5_000, endMinute = -1, type = "duration", minutes = 0).toSettings()

    assertEquals(22 * 60, settings.startMinute)
    assertEquals(6 * 60, settings.endMinute)
    assertEquals(30, (settings.option as DurationTimerOption).duration)
  }

  @Test
  fun `the end of chapter timer of earlier versions is one chapter`() {
    assertEquals(ChaptersTimerOption(1), stored("""{"type":"episode"}"""))
    assertEquals(ChaptersTimerOption(4), stored("""{"type":"chapters","count":4}"""))
    assertNull(stored("""{"type":"chapters","count":0}"""))
    assertNull(stored("""{"type":"something else"}"""))
  }
}
