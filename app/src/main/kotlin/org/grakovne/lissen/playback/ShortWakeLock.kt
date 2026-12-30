package org.grakovne.lissen.playback

import android.content.Context
import android.os.PowerManager
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the phone awake for a few seconds of work between two moments of playback, when the
 * player holds no lock of its own: without it, a locked phone may sleep before the server has
 * answered, and playback would only start when it wakes up.
 */
@Singleton
class ShortWakeLock
  @Inject
  constructor(
    @param:ApplicationContext private val context: Context,
  ) {
    suspend fun <T> hold(
      timeoutMs: Long,
      action: suspend () -> T,
    ): T {
      val lock =
        runCatching {
          context
            .getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "lisio:playback")
            ?.apply {
              setReferenceCounted(false)
              acquire(timeoutMs)
            }
        }.onFailure { Timber.w(it, "Going on without a wake lock") }.getOrNull()

      return try {
        action()
      } finally {
        // it may have timed out by itself meanwhile
        runCatching { if (lock?.isHeld == true) lock.release() }
      }
    }
  }
