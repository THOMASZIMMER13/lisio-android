package org.grakovne.lissen.playback

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.media3.common.util.UnstableApi
import dagger.Binds
import dagger.Lazy
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.grakovne.lissen.common.RunningComponent
import org.grakovne.lissen.domain.DurationTimerOption
import org.grakovne.lissen.persistence.preferences.PlaybackPreferences
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt

/** Whether an accelerometer reading (m/s²) is a deliberate shake, not walking or turning over. */
internal fun isShake(
  x: Float,
  y: Float,
  z: Float,
): Boolean = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH > SHAKE_G_FORCE

/**
 * Whether the phone is listened to for a shake: a sleep timer of a set duration in its last
 * minute, with the setting on. A chapter-end timer stops at the chapter's end, where the
 * player pauses by itself, so it is not extended.
 */
internal fun listensForShake(
  enabled: Boolean,
  option: Any?,
  remainingSeconds: Long,
): Boolean = enabled && option is DurationTimerOption && remainingSeconds in 1..SHAKE_WINDOW_SECONDS

private const val SHAKE_G_FORCE = 2.5f
internal const val SHAKE_WINDOW_SECONDS = 60L

/**
 * Falling asleep and not quite there: in the last minute of the sleep timer, shaking the phone
 * starts the same timer again, with a short vibration to confirm. The accelerometer is only
 * listened to during that minute.
 */
@Singleton
@OptIn(UnstableApi::class)
class ShakeToExtendTimer
  @Inject
  constructor(
    @param:ApplicationContext private val context: Context,
    private val playbackEventBus: PlaybackEventBus,
    // loaded when a timer runs, not at the app's start
    private val mediaRepositoryLazy: Lazy<MediaRepository>,
    private val preferences: PlaybackPreferences,
  ) : RunningComponent,
    SensorEventListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val sensorManager by lazy { context.getSystemService(SensorManager::class.java) }
    private var listening = false
    private var lastShakeAt = 0L
    private val mediaRepository: MediaRepository get() = mediaRepositoryLazy.get()

    override fun onCreate() {
      scope.launch {
        playbackEventBus.events.collect { event ->
          when (event) {
            is PlaybackEvent.TimerTick -> {
              val listen = listensForShake(preferences.isShakeToExtendTimer(), mediaRepository.timerOption.value, event.remainingSeconds)
              if (listen) startListening() else stopListening()
            }

            PlaybackEvent.TimerExpired, PlaybackEvent.TimerCancelled -> {
              stopListening()
            }

            else -> {
              Unit
            }
          }
        }
      }
    }

    override fun onSensorChanged(event: SensorEvent) {
      if (isShake(event.values[0], event.values[1], event.values[2]).not()) return
      val now = System.currentTimeMillis()
      if (now - lastShakeAt < DEBOUNCE_MS) return
      lastShakeAt = now

      val option = mediaRepository.timerOption.value as? DurationTimerOption ?: return
      Timber.d("Shake in the sleep timer's last minute: starting it again (${option.duration} min)")
      stopListening()
      mediaRepository.updateTimer(option)
      vibrate()
    }

    override fun onAccuracyChanged(
      sensor: Sensor?,
      accuracy: Int,
    ) = Unit

    private fun startListening() {
      if (listening) return
      val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
      listening = sensorManager?.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI) == true
    }

    private fun stopListening() {
      if (listening.not()) return
      sensorManager?.unregisterListener(this)
      listening = false
    }

    private fun vibrate() {
      runCatching {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) modernVibrator() else legacyVibrator()
        vibrator?.vibrate(VibrationEffect.createOneShot(VIBRATION_MS, VibrationEffect.DEFAULT_AMPLITUDE))
      }.onFailure { Timber.w(it, "No vibration for the extended sleep timer") }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun modernVibrator(): Vibrator? = context.getSystemService(VibratorManager::class.java)?.defaultVibrator

    @Suppress("DEPRECATION")
    private fun legacyVibrator(): Vibrator? = context.getSystemService(Vibrator::class.java)

    private companion object {
      const val DEBOUNCE_MS = 1_500L
      const val VIBRATION_MS = 150L
    }
  }

@Module
@InstallIn(SingletonComponent::class)
interface ShakeToExtendTimerModule {
  @Binds
  @IntoSet
  fun bindShakeToExtendTimer(component: ShakeToExtendTimer): RunningComponent
}
