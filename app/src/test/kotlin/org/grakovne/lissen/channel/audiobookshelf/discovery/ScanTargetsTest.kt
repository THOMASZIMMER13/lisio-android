package org.grakovne.lissen.channel.audiobookshelf.discovery

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.InetAddress

class ScanTargetsTest {
  private fun targets(
    address: String,
    prefix: Int,
  ) = scanTargets(InetAddress.getByName(address), prefix)

  @Test
  fun `a home network is every other address`() {
    val result = targets("192.168.1.57", 24)

    assertEquals(253, result.size)
    assertEquals("192.168.1.1", result.first())
    assertEquals("192.168.1.254", result.last())
    assertTrue("192.168.1.120" in result)
    assertFalse("192.168.1.57" in result)
  }

  @Test
  fun `a network of four ranges is asked whole`() {
    val result = targets("10.0.6.20", 22)

    assertEquals(1021, result.size)
    assertEquals("10.0.4.1", result.first())
    assertEquals("10.0.7.254", result.last())
  }

  @Test
  fun `a huge network is narrowed around the phone`() {
    val result = targets("10.12.200.3", 8)

    assertEquals(253, result.size)
    assertTrue(result.all { it.startsWith("10.12.200.") })
  }

  @Test
  fun `a public address is never searched`() {
    assertEquals(emptyList<String>(), targets("82.64.10.5", 24))
  }

  @Test
  fun `nor Tailscale, IPv6, or a link without neighbours`() {
    assertEquals(emptyList<String>(), targets("100.100.1.2", 24))
    assertEquals(emptyList<String>(), targets("fe80::1", 64))
    assertEquals(emptyList<String>(), targets("192.168.1.57", 32))
    assertEquals(emptyList<String>(), targets("192.168.1.57", 31))
  }
}
