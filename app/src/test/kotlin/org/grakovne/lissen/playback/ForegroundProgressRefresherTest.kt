package org.grakovne.lissen.playback

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ForegroundProgressRefresherTest {
  @Test
  fun `a book listened further elsewhere moves forward to the server position`() {
    assertEquals(1_800.0, positionToAdopt(playerPosition = 600.0, serverPosition = 1_800.0))
  }

  @Test
  fun `an older or equal server position never moves the listener back`() {
    assertNull(positionToAdopt(playerPosition = 600.0, serverPosition = 300.0))
    assertNull(positionToAdopt(playerPosition = 600.0, serverPosition = 600.0))
  }

  @Test
  fun `a difference of a moment is ignored`() {
    assertNull(positionToAdopt(playerPosition = 600.0, serverPosition = 601.5))
  }

  @Test
  fun `no position or a broken one leaves the player alone`() {
    assertNull(positionToAdopt(playerPosition = 600.0, serverPosition = null))
    assertNull(positionToAdopt(playerPosition = 600.0, serverPosition = Double.NaN))
  }
}
