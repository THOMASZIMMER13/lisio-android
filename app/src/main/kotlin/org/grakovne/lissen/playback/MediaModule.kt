package org.grakovne.lissen.playback

import android.content.Context
import android.widget.Toast
import android.widget.Toast.LENGTH_SHORT
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import org.grakovne.lissen.R
import org.grakovne.lissen.channel.audiobookshelf.common.api.RequestHeadersProvider
import org.grakovne.lissen.common.AudioFocusLossPolicy
import org.grakovne.lissen.content.LissenMediaProvider
import org.grakovne.lissen.persistence.preferences.ConnectionPreferences
import org.grakovne.lissen.persistence.preferences.PlaybackPreferences
import org.grakovne.lissen.persistence.preferences.SessionPreferences
import org.grakovne.lissen.playback.service.LissenDataSourceFactory
import org.grakovne.lissen.playback.service.LissenMediaSourceFactory
import org.grakovne.lissen.playback.service.playbackExtractorsFactory
import timber.log.Timber
import java.io.File
import javax.inject.Singleton

@UnstableApi
@Module
@InstallIn(SingletonComponent::class)
object MediaModule {
  @OptIn(UnstableApi::class)
  @Provides
  @Singleton
  fun provideMediaCache(
    @ApplicationContext context: Context,
  ): Cache {
    val baseFolder =
      context
        .externalCacheDir
        ?.takeIf { it.exists() && it.canWrite() }
        ?: context.cacheDir

    return SimpleCache(
      File(baseFolder, "playback_cache"),
      LeastRecentlyUsedCacheEvictor(buildPlaybackCacheLimit(context)),
      StandaloneDatabaseProvider(context),
    )
  }

  @OptIn(UnstableApi::class)
  @Provides
  @Singleton
  fun provideExoPlayer(
    @ApplicationContext context: Context,
    playbackPreferences: PlaybackPreferences,
    sessionPreferences: SessionPreferences,
    connectionPreferences: ConnectionPreferences,
    mediaCache: Cache,
    requestHeadersProvider: RequestHeadersProvider,
    mediaProvider: LissenMediaProvider,
  ): ExoPlayer {
    val renderersFactory =
      when (playbackPreferences.getSoftwareCodecsEnabled()) {
        true -> SoftwareCodecRendersFactory(context)
        false -> DefaultRenderersFactory(context)
      }

    val player =
      ExoPlayer
        .Builder(context)
        .setHandleAudioBecomingNoisy(true)
        // Keeps the CPU and Wi-Fi awake only while playing, so streaming does not stall on a
        // locked screen (typically at a chapter boundary). WAKE_LOCK is already declared.
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .setAudioAttributes(
          AudioAttributes
            .Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(
              when (playbackPreferences.getAudioFocusLossPolicy()) {
                AudioFocusLossPolicy.LOWER_VOLUME -> C.AUDIO_CONTENT_TYPE_MUSIC
                AudioFocusLossPolicy.PAUSE -> C.AUDIO_CONTENT_TYPE_SPEECH
              },
            ).build(),
          true,
        ).setRenderersFactory(renderersFactory)
        // Media3's default (50 s ahead) is tuned for video; an audiobook is light, so a few
        // minutes ahead ride out a tunnel, a lift or a Wi-Fi handover without a cut.
        .setLoadControl(audiobookLoadControl())
        .setMediaSourceFactory(
          LissenMediaSourceFactory(
            mediaSourceFactory =
              DefaultMediaSourceFactory(
                LissenDataSourceFactory(
                  baseContext = context,
                  mediaCache = mediaCache,
                  requestHeadersProvider = requestHeadersProvider,
                  session = sessionPreferences,
                  connection = connectionPreferences,
                  mediaProvider = mediaProvider,
                ),
                playbackExtractorsFactory(),
              ),
          ),
        ).build()

    player.addAnalyticsListener(mediaCodecListener(context))
    return player
  }

  @OptIn(UnstableApi::class)
  internal fun audiobookLoadControl(): DefaultLoadControl =
    DefaultLoadControl
      .Builder()
      .setBufferDurationsMs(
        AUDIO_MIN_BUFFER_MS,
        AUDIO_MAX_BUFFER_MS,
        DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_MS,
        DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS,
      )
      // a cap in memory for very high bitrates (lossless files): a few minutes of 128 kb/s
      // weigh about 5 MB, the cap only matters above roughly 1 Mb/s
      .setTargetBufferBytes(AUDIO_TARGET_BUFFER_BYTES)
      .setPrioritizeTimeOverSizeThresholds(false)
      .build()

  private fun buildPlaybackCacheLimit(ctx: Context): Long {
    val baseFolder =
      ctx
        .externalCacheDir
        ?.takeIf { it.exists() && it.canWrite() }
        ?: ctx.cacheDir

    val stat = android.os.StatFs(baseFolder.path)
    val available = stat.availableBytes
    val dynamicCap = (available - KEEP_FREE_BYTES).coerceAtLeast(MIN_CACHE_BYTES)

    return minOf(MAX_CACHE_BYTES, dynamicCap)
  }

  private const val MAX_CACHE_BYTES = 128L * 1024 * 1024
  private const val KEEP_FREE_BYTES = 20L * 1024 * 1024
  private const val MIN_CACHE_BYTES = 10L * 1024 * 1024

  internal const val AUDIO_MIN_BUFFER_MS = 120_000
  internal const val AUDIO_MAX_BUFFER_MS = 300_000
  private const val AUDIO_TARGET_BUFFER_BYTES = 32 * 1024 * 1024
}

@UnstableApi
private fun mediaCodecListener(context: Context): AnalyticsListener =
  object : AnalyticsListener {
    override fun onAudioDecoderInitialized(
      eventTime: AnalyticsListener.EventTime,
      decoderName: String,
      initializedTimestampMs: Long,
      initializationDurationMs: Long,
    ) {
      Timber.d("Audio decoder initialized: $decoderName")
    }

    override fun onAudioCodecError(
      eventTime: AnalyticsListener.EventTime,
      audioCodecError: Exception,
    ) {
      Toast
        .makeText(
          context,
          context.getString(R.string.codes_not_supported_warning_toast),
          LENGTH_SHORT,
        ).show()

      super.onAudioCodecError(eventTime, audioCodecError)
    }
  }
