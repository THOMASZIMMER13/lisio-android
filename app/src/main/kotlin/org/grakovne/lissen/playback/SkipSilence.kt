package org.grakovne.lissen.playback

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.grakovne.lissen.common.RunningComponent
import org.grakovne.lissen.persistence.preferences.ListeningPreferences
import javax.inject.Inject
import javax.inject.Singleton

/** "Skip silences": the player shortens long silences by itself (Media3), as soon as the setting changes. */
@Singleton
@OptIn(UnstableApi::class)
class SkipSilence
  @Inject
  constructor(
    private val player: ExoPlayer,
    private val preferences: ListeningPreferences,
  ) : RunningComponent {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
      scope.launch { preferences.skipSilenceFlow.collect { player.skipSilenceEnabled = it } }
    }
  }

@Module
@InstallIn(SingletonComponent::class)
interface SkipSilenceModule {
  @Binds
  @IntoSet
  fun bindSkipSilence(component: SkipSilence): RunningComponent
}
