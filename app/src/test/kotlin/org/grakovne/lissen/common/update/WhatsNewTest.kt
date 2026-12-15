package org.grakovne.lissen.common.update

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class WhatsNewTest {
  private val newest = WhatsNewEntry("2026-12-20", "20 décembre", listOf("C"))
  private val middle = WhatsNewEntry("2026-12-15", "15 décembre", listOf("B"))
  private val oldest = WhatsNewEntry("2026-12-12", "12 décembre", listOf("A"))
  private val entries = listOf(newest, middle, oldest)

  @Test
  fun `a fresh install shows nothing`() {
    assertEquals(emptyList<WhatsNewEntry>(), unseenEntries(entries, seenId = null, freshInstall = true))
  }

  @Test
  fun `an update from a version without the window shows the newest notes only`() {
    assertEquals(listOf(newest), unseenEntries(entries, seenId = null, freshInstall = false))
  }

  @Test
  fun `the notes missed since the last ones seen, newest first`() {
    assertEquals(listOf(newest, middle), unseenEntries(entries, seenId = "2026-12-12", freshInstall = false))
    assertEquals(listOf(newest), unseenEntries(entries, seenId = "2026-12-15", freshInstall = false))
  }

  @Test
  fun `nothing once the newest is seen`() {
    assertEquals(emptyList<WhatsNewEntry>(), unseenEntries(entries, seenId = "2026-12-20", freshInstall = false))
  }

  @Test
  fun `notes seen that no longer exist give the newest only`() {
    assertEquals(listOf(newest), unseenEntries(entries, seenId = "2025-01-01", freshInstall = false))
  }
}
