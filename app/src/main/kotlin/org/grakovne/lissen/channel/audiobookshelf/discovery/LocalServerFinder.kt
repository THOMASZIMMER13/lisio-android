package org.grakovne.lissen.channel.audiobookshelf.discovery

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkAddress
import android.net.NetworkCapabilities
import androidx.annotation.Keep
import com.squareup.moshi.JsonClass
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.grakovne.lissen.common.moshi
import timber.log.Timber
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/** What the search for a server on the local network gave. */
sealed interface ServerSearch {
  /** Not on Wi-Fi nor on a wired network: nothing was asked. */
  data object NoLocalNetwork : ServerSearch

  /** The addresses of the Audiobookshelf servers that answered, empty when there is none. */
  data class Done(
    val addresses: List<String>,
  ) : ServerSearch
}

/**
 * Looks for Audiobookshelf on the local network. The server does not announce itself, so each
 * address of the network is asked its public status page, which names the application. Only on
 * demand, never beyond the local network, and without any token, cookie or custom header.
 */
@Singleton
class LocalServerFinder
  @Inject
  constructor(
    @ApplicationContext private val context: Context,
  ) {
    private val statusAdapter = moshi.adapter(ServerStatus::class.java)

    private val client by lazy {
      OkHttpClient
        .Builder()
        .dispatcher(Dispatcher().apply { maxRequests = PARALLEL_REQUESTS })
        .connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))
        .connectTimeout(1, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
        .followRedirects(false)
        .retryOnConnectionFailure(false)
        .build()
    }

    /** Looks on [port], or on the usual ports of Audiobookshelf without one. */
    suspend fun find(port: Int? = null): ServerSearch =
      withContext(Dispatchers.IO) {
        val targets = localAddresses().flatMap { scanTargets(it.address, it.prefixLength) }.distinct()
        if (targets.isEmpty()) return@withContext ServerSearch.NoLocalNetwork

        val found = if (port == null) searchUsualPorts(targets) else servers(probe(targets, listOf(port)))
        Timber.d("Search on the local network: ${targets.size} devices at most, ${found.size} servers found")
        ServerSearch.Done(found)
      }

    private suspend fun searchUsualPorts(hosts: List<String>): List<String> {
      val first = probe(hosts, listOf(DEFAULT_PORT))
      servers(first).takeIf { it.isNotEmpty() }?.let { return it }

      // the devices that answered something come first: the others are mostly unused addresses,
      // each one a second of waiting
      val (present, silent) = first.partition { it.answer != Answer.NONE }

      return servers(probe(present.map { it.host }, OTHER_PORTS))
        .ifEmpty { servers(probe(silent.map { it.host }, OTHER_PORTS)) }
    }

    private fun servers(probes: List<Probe>) = probes.filter { it.answer == Answer.SERVER }.map { it.address }

    private suspend fun probe(
      hosts: List<String>,
      ports: List<Int>,
    ): List<Probe> =
      coroutineScope {
        hosts
          .flatMap { host -> ports.map { port -> host to serverAddress(host, port) } }
          .map { (host, address) -> async { Probe(host, address, ask(address)) } }
          .awaitAll()
      }

    /** What answers at [address]. */
    internal suspend fun ask(address: String): Answer =
      suspendCancellableCoroutine { continuation ->
        val call = client.newCall(Request.Builder().url("$address/status").build())
        continuation.invokeOnCancellation { call.cancel() }

        call.enqueue(
          object : Callback {
            override fun onFailure(
              call: Call,
              e: IOException,
            ) = continuation.resume(if (e.isRefusal()) Answer.OTHER else Answer.NONE)

            override fun onResponse(
              call: Call,
              response: Response,
            ) = continuation.resume(if (response.use(::isStatusOfAudiobookshelf)) Answer.SERVER else Answer.OTHER)
          },
        )
      }

    // a device is there, with nothing on this port
    private fun IOException.isRefusal(): Boolean =
      generateSequence<Throwable>(this) { it.cause }
        .take(5)
        .any { it.message.orEmpty().contains("refused", ignoreCase = true) }

    // any device may answer here: a page that is not this small JSON is simply not a server
    private fun isStatusOfAudiobookshelf(response: Response): Boolean =
      runCatching {
        response.code == 200 &&
          statusAdapter.fromJson(response.peekBody(MAX_STATUS_BYTES).string())?.app.equals(APP_NAME, ignoreCase = true)
      }.getOrDefault(false)

    /** The phone's addresses on Wi-Fi and wired networks; not the ones of a VPN or of the mobile network. */
    @Suppress("DEPRECATION")
    private fun localAddresses(): List<LinkAddress> {
      val manager = context.getSystemService(ConnectivityManager::class.java) ?: return emptyList()

      return manager.allNetworks
        .filter { network -> manager.getNetworkCapabilities(network)?.isLocal() == true }
        .flatMap { network -> manager.getLinkProperties(network)?.linkAddresses.orEmpty() }
    }

    private fun NetworkCapabilities.isLocal(): Boolean =
      hasTransport(NetworkCapabilities.TRANSPORT_VPN).not() &&
        (hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))

    private companion object {
      const val APP_NAME = "audiobookshelf"
      const val DEFAULT_PORT = 13378

      // 80: the server has its own address; 3333: the server's own default; 30067: TrueNAS
      val OTHER_PORTS = listOf(80, 3333, 30067)
      const val PARALLEL_REQUESTS = 128
      const val MAX_STATUS_BYTES = 16L * 1024
    }
  }

internal enum class Answer { SERVER, OTHER, NONE }

private data class Probe(
  val host: String,
  val address: String,
  val answer: Answer,
)

@Keep
@JsonClass(generateAdapter = true)
internal data class ServerStatus(
  val app: String?,
)

private fun serverAddress(
  host: String,
  port: Int,
): String = if (port == 80) "http://$host" else "http://$host:$port"
