package org.grakovne.lissen.channel.audiobookshelf

import android.content.Context
import android.net.ConnectivityManager
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.grakovne.lissen.common.NetworkService
import org.grakovne.lissen.domain.NetworkType
import org.grakovne.lissen.domain.connection.LocalUrl
import org.grakovne.lissen.domain.connection.ServerRequestHeader
import org.grakovne.lissen.persistence.preferences.ConnectionPreferences
import org.grakovne.lissen.persistence.preferences.SessionPreferences
import org.grakovne.lissen.ui.screens.common.hasLocalNetworkPermission
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class AudiobookshelfHostProviderTest {
  private val context = mockk<Context>(relaxed = true)
  private val session = mockk<SessionPreferences>(relaxed = true)
  private val connection = mockk<ConnectionPreferences>(relaxed = true)
  private val networkService = mockk<NetworkService>(relaxed = true)

  private lateinit var provider: AudiobookshelfHostProvider

  @BeforeEach
  fun setUp() {
    mockkStatic("org.grakovne.lissen.ui.screens.common.RequestLocalNetworkPermissionKt")
    every { hasLocalNetworkPermission(any()) } returns true

    provider = AudiobookshelfHostProvider(context, session, connection, networkService)
  }

  @AfterEach
  fun tearDown() {
    unmockkAll()
  }

  @Test
  fun `returns null without a configured host`() {
    every { session.getHost() } returns null

    assertNull(provider.provideHost())
  }

  @Test
  fun `serves the external host when no local routes are configured`() {
    every { session.getHost() } returns "https://external.example"
    every { connection.getLocalUrls() } returns emptyList()

    assertEquals(Host("https://external.example", HostType.EXTERNAL), provider.provideHost())
  }

  @Test
  fun `serves the external host over cellular`() {
    every { session.getHost() } returns "https://external.example"
    every { connection.getLocalUrls() } returns listOf(localUrl("HomeWiFi", "http://local.example"))
    every { networkService.getCurrentNetworkType() } returns NetworkType.CELLULAR

    assertEquals(Host("https://external.example", HostType.EXTERNAL), provider.provideHost())
  }

  @Test
  fun `before any check on Wi-Fi the main address is used, whatever the Wi-Fi name`() {
    // the local address is taken only once a check has found it answering (see HostFailoverTest);
    // the Wi-Fi name is never read, so no location permission is asked
    every { session.getHost() } returns "https://external.example"
    every { connection.getLocalUrls() } returns listOf(localUrl("HomeWiFi", "http://local.example"))
    every { networkService.getCurrentNetworkType() } returns NetworkType.WIFI

    assertEquals(Host("https://external.example", HostType.EXTERNAL), provider.provideHost())
  }

  @Test
  fun `a backup address is dropped as soon as the main address is changed`() {
    val localServer = MockWebServer()
    localServer.start()
    try {
      localServer.enqueue(MockResponse.Builder().body("""{"app":"audiobookshelf","serverVersion":"2.37.1"}""").build())
      val local = normalizeAddress(localServer.url("").toString())
      every { context.getSystemService(ConnectivityManager::class.java) } returns null
      every { connection.getClientCertAlias() } returns null
      every { connection.getSslBypass() } returns false
      every { networkService.getCurrentNetworkType() } returns NetworkType.WIFI
      every { connection.getLocalUrls() } returns listOf(localUrl("HomeWiFi", local))
      // the main address does not answer (nothing listens there): the local one is taken
      every { session.getHost() } returns "http://127.0.0.1:9"

      runBlocking { provider.checkReachable() }
      assertEquals(Host(local, HostType.INTERNAL), provider.provideHost())

      // another server typed in the settings: the old local address must not stand in for it
      every { session.getHost() } returns "https://other.example"
      assertEquals(Host("https://other.example", HostType.EXTERNAL), provider.provideHost())
    } finally {
      runCatching { localServer.close() }
    }
  }

  @Test
  fun `addresses are asked with the custom headers and the User-Agent, never the token`() {
    val server = MockWebServer()
    server.start()
    try {
      server.enqueue(MockResponse.Builder().body("""{"app":"audiobookshelf","serverVersion":"2.37.1"}""").build())
      every { context.getSystemService(ConnectivityManager::class.java) } returns null
      every { connection.getClientCertAlias() } returns null
      every { connection.getSslBypass() } returns false
      every { connection.getCustomHeaders() } returns listOf(ServerRequestHeader("CF-Access-Client-Id", "abc"))
      every { connection.getUserAgent() } returns "Lisio/1.1"
      every { networkService.getCurrentNetworkType() } returns NetworkType.WIFI
      every { connection.getLocalUrls() } returns emptyList()
      every { session.getHost() } returns normalizeAddress(server.url("").toString())
      every { session.getToken() } returns "secret-token"

      runBlocking { provider.checkReachable() }

      val request = server.takeRequest()
      assertEquals("/status", request.url.encodedPath)
      assertEquals("abc", request.headers["CF-Access-Client-Id"])
      assertEquals("Lisio/1.1", request.headers["User-Agent"])
      assertNull(request.headers["Authorization"])
    } finally {
      runCatching { server.close() }
    }
  }

  private fun localUrl(
    ssid: String,
    route: String,
  ) = LocalUrl(ssid = ssid, route = route)
}
