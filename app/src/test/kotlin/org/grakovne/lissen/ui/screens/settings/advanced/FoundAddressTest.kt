package org.grakovne.lissen.ui.screens.settings.advanced

import org.grakovne.lissen.domain.connection.LocalUrl
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FoundAddressTest {
  private val found = "http://192.168.1.120:13378"

  private fun routes(vararg routes: String) = withFoundAddress(routes.map { LocalUrl("", it) }, found).map { it.route }

  @Test
  fun `it goes into the first empty field`() {
    assertEquals(listOf("http://nas", found), routes("http://nas", ""))
  }

  @Test
  fun `without an empty field, it is added and nothing is replaced`() {
    assertEquals(listOf("http://nas", found), routes("http://nas"))
  }

  @Test
  fun `an address already there is not added again`() {
    assertEquals(listOf("$found/"), routes("$found/"))
  }
}
