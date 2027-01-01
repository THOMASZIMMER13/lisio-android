package org.grakovne.lissen.ui.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class WithPortTest {
  @Test
  fun `the port follows the address as it is typed`() {
    assertEquals("http://192.168.1.120:8", withPort("http://192.168.1.120", "8"))
    assertEquals("http://192.168.1.120:80", withPort("http://192.168.1.120:8", "80"))
    assertEquals("http://192.168.1.120", withPort("http://192.168.1.120:80", ""))
    assertEquals("192.168.1.120:8080", withPort("192.168.1.120", "8080"))
    assertEquals("http://10.0.0.5:8080/livres", withPort("http://10.0.0.5:13378/livres", "8080"))
  }

  @Test
  fun `a name, a public address or an empty field is left alone`() {
    assertNull(withPort("https://livres.example.com", "8080"))
    assertNull(withPort("http://82.64.10.5", "8080"))
    assertNull(withPort("", "8080"))
  }
}
