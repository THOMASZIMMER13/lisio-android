package org.grakovne.lissen.channel.audiobookshelf.discovery

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkAddress
import android.net.Network
import android.net.NetworkCapabilities
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.net.InetAddress

class LocalServerFinderTest {
  private val manager = mockk<ConnectivityManager>()
  private val context = mockk<Context> { every { getSystemService(ConnectivityManager::class.java) } returns manager }
  private val finder = LocalServerFinder(context)
  private val server = MockWebServer()

  @BeforeEach
  fun start() = server.start()

  @AfterEach
  fun stop() = server.close()

  private fun address() = server.url("").toString().trimEnd('/')

  private fun answer(
    body: String,
    code: Int = 200,
  ) = server.enqueue(
    MockResponse
      .Builder()
      .code(code)
      .body(body)
      .build(),
  )

  @Test
  fun `Audiobookshelf 3 is recognised`() =
    runBlocking {
      answer("""{"app":"audiobookshelf","serverVersion":"3.0.1","isInit":true,"language":"fr","authMethods":["local"]}""")

      assertTrue(finder.isAudiobookshelf(address()))

      val request = server.takeRequest()
      assertEquals("/status", request.url.encodedPath)
      assertNull(request.headers["Authorization"])
      assertNull(request.headers["Cookie"])
    }

  @Test
  fun `another application, a web page or an error is not`() =
    runBlocking {
      answer("""{"app":"another","serverVersion":"1.0"}""")
      assertFalse(finder.isAudiobookshelf(address()))

      answer("""{"status":"ok"}""")
      assertFalse(finder.isAudiobookshelf(address()))

      answer("<html><body>Ma box</body></html>")
      assertFalse(finder.isAudiobookshelf(address()))

      answer("""{"app":"audiobookshelf"}""", code = 404)
      assertFalse(finder.isAudiobookshelf(address()))
    }

  @Test
  fun `a redirect is not followed`() =
    runBlocking {
      server.enqueue(
        MockResponse
          .Builder()
          .code(302)
          .addHeader("Location", "/elsewhere")
          .build(),
      )

      assertFalse(finder.isAudiobookshelf(address()))
      assertEquals(1, server.requestCount)
    }

  @Test
  fun `a closed port is not`() =
    runBlocking {
      val closed = address()
      server.close()

      assertFalse(finder.isAudiobookshelf(closed))
    }

  @Test
  fun `a VPN or the mobile network is not a local network`() =
    runBlocking {
      val vpn = network(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.TRANSPORT_VPN)
      val mobile = network(NetworkCapabilities.TRANSPORT_CELLULAR)
      every { manager.allNetworks } returns arrayOf(vpn, mobile)

      assertEquals(ServerSearch.NoLocalNetwork, finder.find())
    }

  private fun network(vararg transports: Int): Network {
    val network = mockk<Network>()
    val link =
      mockk<LinkAddress> {
        every { address } returns InetAddress.getByName("192.168.1.57")
        every { prefixLength } returns 24
      }
    every { manager.getNetworkCapabilities(network) } returns
      mockk { every { hasTransport(any()) } answers { firstArg<Int>() in transports } }
    every { manager.getLinkProperties(network) } returns mockk { every { linkAddresses } returns listOf(link) }
    return network
  }
}
