package org.grakovne.lissen.channel.audiobookshelf

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.grakovne.lissen.common.RunningComponent
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Checks, at launch and whenever a network becomes available, that the server's address in use
 * answers, and takes a backup address of the same server when it does not, before the screens
 * ask: Home and the Library then reach the server instead of going offline.
 */
@Singleton
class HostReachabilityMonitor
  @Inject
  constructor(
    @ApplicationContext private val context: Context,
    private val hostProvider: AudiobookshelfHostProvider,
  ) : RunningComponent {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pending: Job? = null

    override fun onCreate() {
      // at launch, at once: Home waits for this check before its first request
      pending = scope.launch { runCheck() }

      runCatching {
        context
          .getSystemService(ConnectivityManager::class.java)
          ?.registerNetworkCallback(
            NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),
            object : ConnectivityManager.NetworkCallback() {
              override fun onAvailable(network: Network) = onNetworkAvailable()
            },
          )
      }.onFailure { Timber.w(it, "Network changes not followed for the server address") }
    }

    /**
     * A network came up. Registering the callback reports the current network at once: that
     * one is already being checked by the launch check, which is not restarted. A real change
     * settles for a moment; one check per burst of changes, the screens waiting for it.
     */
    private fun onNetworkAvailable() {
      if (launchCheckRunning) return
      pending?.cancel()
      pending =
        scope.launch {
          // after the cancelled check has ended, so its end does not hide this one
          hostProvider.checkStarting()
          delay(SETTLE_MS)
          runCheck()
        }
    }

    @Volatile
    private var launchCheckRunning = true

    private suspend fun runCheck() {
      runCatching { hostProvider.checkReachable() }
        .onFailure { Timber.w(it, "Server address check failed") }
      launchCheckRunning = false
    }

    private companion object {
      const val SETTLE_MS = 1_500L
    }
  }

@Module
@InstallIn(SingletonComponent::class)
interface HostReachabilityMonitorModule {
  @Binds
  @IntoSet
  fun bindHostReachabilityMonitor(monitor: HostReachabilityMonitor): RunningComponent
}
