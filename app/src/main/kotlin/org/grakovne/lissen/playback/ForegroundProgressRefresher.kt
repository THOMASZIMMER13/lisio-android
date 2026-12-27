package org.grakovne.lissen.playback

import androidx.annotation.OptIn
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.media3.common.util.UnstableApi
import dagger.Binds
import dagger.Lazy
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.grakovne.lissen.common.RunningComponent
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * When Lisio comes back to the screen with a paused book still loaded, the book may have been
 * listened to elsewhere in the meantime (the web player, another phone). Its position is asked
 * again from the server and the player moves forward to it, so that play does not restart
 * from the old spot and then send that old spot back over the newer one. Adapted from
 * upstream GrakovNe/lissen-android#619. Opted in to Media3's unstable API, which MediaRepository
 * is built on.
 */
@OptIn(UnstableApi::class)
@Singleton
class ForegroundProgressRefresher
  @Inject
  constructor(
    // lazy: the repository connects to the player, which a start without the screen (Android
    // Auto, a headset button) must not do on this account
    private val mediaRepository: Lazy<MediaRepository>,
  ) : RunningComponent {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var refreshJob: Job? = null

    override fun onCreate() {
      ProcessLifecycleOwner
        .get()
        .lifecycle
        .addObserver(
          LifecycleEventObserver { _, event ->
            when (event) {
              Lifecycle.Event.ON_START -> onForeground()
              Lifecycle.Event.ON_STOP -> refreshJob?.cancel()
              else -> Unit
            }
          },
        )
    }

    private fun onForeground() {
      if (refreshJob?.isActive == true) return
      refreshJob =
        scope.launch {
          runCatching { mediaRepository.get().refreshPausedPositionFromServer() }
            .onFailure { Timber.w(it, "Could not refresh the paused position") }
        }
    }
  }

/**
 * The position the paused player should move to, or null to stay. Only forward, and only by
 * more than a moment: an answer from the cache, or one the server has not updated yet, must
 * never move the listener back.
 */
internal fun positionToAdopt(
  playerPosition: Double,
  serverPosition: Double?,
): Double? =
  serverPosition
    ?.takeIf { it.isFinite() }
    ?.takeIf { it - playerPosition > FOREGROUND_REFRESH_THRESHOLD_S }

private const val FOREGROUND_REFRESH_THRESHOLD_S = 2.0

@Module
@InstallIn(SingletonComponent::class)
interface ForegroundProgressRefresherModule {
  @Binds
  @IntoSet
  fun bindForegroundProgressRefresher(refresher: ForegroundProgressRefresher): RunningComponent
}
