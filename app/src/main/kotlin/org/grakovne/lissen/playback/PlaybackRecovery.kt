package org.grakovne.lissen.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.media3.common.PlaybackException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

/**
 * State of a loaded book after a playback error: playing normally, being retried after a
 * transient failure, stopped until the listener presses play again, or back to normal after
 * an interruption. The book and its position are kept in every case.
 */
enum class PlaybackInterruption {
  NONE,
  RETRYING,
  FAILED,
  RECOVERED,
}

/** Transient network failures, worth retrying from the current position. */
internal fun isRetryablePlaybackError(errorCode: Int): Boolean = errorCode in RETRYABLE_ERROR_CODES

/** Delay before retry [attempt] (0-based), or null once retries are exhausted. */
internal fun playbackRetryDelayMs(attempt: Int): Long? = RETRY_DELAYS_MS.getOrNull(attempt)

/**
 * The state worth announcing when the interruption state goes from [previous] to [current], or
 * null when nothing should be said: the same state again (each retry keeps RETRYING, so only
 * the first one is announced) or a plain reset to NONE (book cleared or replaced).
 */
internal fun interruptionToAnnounce(
  previous: PlaybackInterruption,
  current: PlaybackInterruption,
): PlaybackInterruption? =
  when {
    current == previous -> null
    current == PlaybackInterruption.NONE -> null
    else -> current
  }

private val RETRYABLE_ERROR_CODES =
  setOf(
    PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
    PlaybackException.ERROR_CODE_TIMEOUT,
  )

private val RETRY_DELAYS_MS = listOf(2_000L, 5_000L, 10_000L)

/**
 * After the quick retries, how many slower ones are still made: each waits for the phone to
 * join a network (or for a working connection to come back) and at most [LONG_RETRY_WAIT_MS].
 * 20 × 30 s covers a ten-minute dead zone (train, underground car park) before giving up.
 */
internal const val LONG_RETRY_ATTEMPTS = 20
internal const val LONG_RETRY_WAIT_MS = 30_000L

/** Whether one more slow retry is due after [longAttempt] of them, for this error. */
internal fun shouldRetryLater(
  errorCode: Int,
  longAttempt: Int,
): Boolean = isRetryablePlaybackError(errorCode) && longAttempt < LONG_RETRY_ATTEMPTS

/**
 * Returns as soon as the connection changes for the better (another network becomes the
 * default, or the current one gets working internet again), or after [timeoutMs]. Never throws:
 * without the connectivity service it only waits.
 */
internal suspend fun awaitBetterConnection(
  context: Context,
  timeoutMs: Long,
) {
  val manager = context.getSystemService(ConnectivityManager::class.java)
  if (manager == null) {
    delay(timeoutMs)
    return
  }

  val startNetwork = manager.activeNetwork
  val startValidated =
    manager
      .getNetworkCapabilities(startNetwork)
      ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true

  val changes =
    callbackFlow {
      val callback =
        object : ConnectivityManager.NetworkCallback() {
          override fun onAvailable(network: Network) {
            if (network != startNetwork) trySend(Unit)
          }

          override fun onCapabilitiesChanged(
            network: Network,
            capabilities: NetworkCapabilities,
          ) {
            val validated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            if (validated && (network != startNetwork || !startValidated)) trySend(Unit)
          }
        }

      runCatching { manager.registerDefaultNetworkCallback(callback) }
        .onFailure { Timber.w(it, "Cannot watch the connection, waiting instead") }
      awaitClose { runCatching { manager.unregisterNetworkCallback(callback) } }
    }

  withTimeoutOrNull(timeoutMs) { changes.first() }
}
