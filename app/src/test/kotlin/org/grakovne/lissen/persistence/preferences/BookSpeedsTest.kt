package org.grakovne.lissen.persistence.preferences

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class BookSpeedsTest {
  @Test
  fun `a book plays at its own speed, the others at the default one`() {
    val speeds = mapOf("dune" to 1.5f)

    assertEquals(1.5f, speedFor(speeds, "dune", default = 1f))
    assertEquals(1.2f, speedFor(speeds, "fondation", default = 1.2f))
    assertEquals(1.2f, speedFor(speeds, null, default = 1.2f))
  }

  @Test
  fun `a speed set again replaces the old one and becomes the most recent`() {
    val speeds = rememberBookSpeed(mapOf("dune" to 1.5f, "fondation" to 1f), "dune", 2f)

    assertEquals(listOf("fondation", "dune"), speeds.keys.toList())
    assertEquals(2f, speeds["dune"])
  }

  @Test
  fun `past the limit the oldest books are forgotten`() {
    val speeds = rememberBookSpeed(mapOf("a" to 1f, "b" to 1.2f, "c" to 1.5f), "d", 2f, max = 3)

    assertEquals(listOf("b", "c", "d"), speeds.keys.toList())
  }
}
