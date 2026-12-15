package org.grakovne.lissen.channel.audiobookshelf

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HostFailoverTest {
  private val main = "https://books.example.org:8443"
  private val local = "http://192.168.1.10:13378"

  @Test
  fun `the main address fails, the local ones are tried`() {
    assertEquals(listOf(local), failoverCandidates(current = main, external = main, locals = listOf(local)))
  }

  @Test
  fun `a local address fails, the main one is tried first`() {
    val other = "http://nas.local:13378"

    assertEquals(listOf(main, other), failoverCandidates(current = local, external = main, locals = listOf(local, other)))
  }

  @Test
  fun `addresses are compared without a trailing slash, each tried once`() {
    assertEquals(listOf(local), failoverCandidates(current = "$main/", external = main, locals = listOf("$local/", local, " ")))
  }

  @Test
  fun `the same server is an Audiobookshelf of the main address' version`() {
    val reference = ServerStatus(app = "audiobookshelf", serverVersion = "2.37.1")

    assertTrue(sameServer(ServerStatus("audiobookshelf", "2.37.1"), reference))
    assertFalse(sameServer(ServerStatus("audiobookshelf", "2.20.0"), reference))
    assertFalse(sameServer(ServerStatus("jellyfin", "2.37.1"), reference))
    assertFalse(sameServer(null, reference))
    // the main address never answered yet: any Audiobookshelf the user saved
    assertTrue(sameServer(ServerStatus("audiobookshelf", "2.37.1"), null))
  }

  @Test
  fun `addresses asked together, the preferred one that is the same server wins`() {
    val abs = ServerStatus("audiobookshelf", "2.37.1")
    val candidates = listOf("https://main", "http://192.168.1.120:13378", "http://10.0.0.2")

    // the main address did not answer, the first local one did
    assertEquals(
      "http://192.168.1.120:13378",
      firstSameServer(candidates, mapOf("https://main" to null, "http://192.168.1.120:13378" to abs, "http://10.0.0.2" to abs), abs),
    )
    // an answer that is another server is skipped
    assertEquals(
      "http://10.0.0.2",
      firstSameServer(candidates, mapOf("http://192.168.1.120:13378" to ServerStatus("jellyfin", "10"), "http://10.0.0.2" to abs), abs),
    )
    assertEquals(null, firstSameServer(candidates, emptyMap(), abs))
  }
}
