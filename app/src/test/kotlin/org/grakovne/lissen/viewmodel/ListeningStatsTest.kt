package org.grakovne.lissen.viewmodel

import org.grakovne.lissen.channel.audiobookshelf.common.model.stats.ListeningStatsItemResponse
import org.grakovne.lissen.channel.audiobookshelf.common.model.stats.ListeningStatsMetadataResponse
import org.grakovne.lissen.channel.audiobookshelf.common.model.stats.ListeningStatsResponse
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.LocalDate

class ListeningStatsTest {
  private val today = LocalDate.of(2026, 12, 15)

  private fun item(
    title: String?,
    seconds: Double?,
  ) = ListeningStatsItemResponse(timeListening = seconds, mediaMetadata = ListeningStatsMetadataResponse(title = title))

  @Test
  fun `days are summed over the last 7 and 30 days`() {
    val response =
      ListeningStatsResponse(
        totalTime = 100_000.0,
        today = 600.0,
        days =
          mapOf(
            "2026-12-15" to 600.0,
            "2026-12-10" to 1_200.0,
            // 8 days ago: in the last 30 days, not the last 7
            "2026-12-07" to 3_000.0,
            // 40 days ago: in neither
            "2026-11-05" to 9_000.0,
          ),
      )

    val stats = summarize(response, today)

    assertEquals(600, stats.todaySeconds)
    assertEquals(1_800, stats.last7DaysSeconds)
    assertEquals(4_800, stats.last30DaysSeconds)
    assertEquals(100_000, stats.totalSeconds)
  }

  @Test
  fun `a streak counts the days in a row, from yesterday when nothing yet today`() {
    val days = mapOf("2026-12-14" to 60.0, "2026-12-13" to 60.0, "2026-12-11" to 60.0)

    assertEquals(2, summarize(ListeningStatsResponse(days = days), today).streakDays)
    assertEquals(3, summarize(ListeningStatsResponse(days = days + ("2026-12-15" to 30.0)), today).streakDays)
    assertEquals(0, summarize(ListeningStatsResponse(days = mapOf("2026-12-12" to 60.0)), today).streakDays)
  }

  @Test
  fun `the books listened most, without the untitled or the unlistened`() {
    val response =
      ListeningStatsResponse(
        items =
          mapOf(
            "a" to item("Dune", 7_200.0),
            "b" to item("Fondation", 9_000.0),
            "c" to item(null, 50_000.0),
            "d" to item("Hypérion", 0.0),
          ),
      )

    assertEquals(listOf("Fondation", "Dune"), summarize(response, today).topBooks.map { it.title })
    assertEquals(1, summarize(response, today, topCount = 1).topBooks.size)
  }

  @Test
  fun `an empty answer gives zeros`() {
    val stats = summarize(ListeningStatsResponse(), today)

    assertEquals(0, stats.totalSeconds)
    assertEquals(0, stats.streakDays)
    assertEquals(emptyList<ListenedBook>(), stats.topBooks)
  }

  @Test
  fun `a server already past midnight counts its own today`() {
    val response = ListeningStatsResponse(today = 300.0, days = mapOf("2026-12-15" to 900.0, "2026-12-16" to 300.0))

    assertEquals(LocalDate.of(2026, 12, 16), serverToday(response, today))
  }

  @Test
  fun `a server not yet past midnight counts the day before`() {
    val response = ListeningStatsResponse(today = 900.0, days = mapOf("2026-12-14" to 900.0))

    assertEquals(LocalDate.of(2026, 12, 14), serverToday(response, today))
  }

  @Test
  fun `on the same day, or with nothing listened today, the phone's date is kept`() {
    assertEquals(today, serverToday(ListeningStatsResponse(today = 600.0, days = mapOf("2026-12-15" to 600.0)), today))
    assertEquals(today, serverToday(ListeningStatsResponse(today = 0.0, days = mapOf("2026-12-14" to 0.0)), today))
    assertEquals(today, serverToday(ListeningStatsResponse(), today))
  }
}
