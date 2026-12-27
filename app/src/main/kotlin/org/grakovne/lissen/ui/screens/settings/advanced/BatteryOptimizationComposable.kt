package org.grakovne.lissen.ui.screens.settings.advanced

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import org.grakovne.lissen.R
import timber.log.Timber

/**
 * Whether Android's battery optimization applies to Lisio. Some phones (Samsung, Xiaomi, Huawei
 * among others) stop a long playback or a download once the screen has been off for a while
 * when it does: the setting says so and turns it off in one step, the system asking to
 * confirm. Read again each time the screen comes back, since the answer is given elsewhere.
 */
@Composable
fun BatteryOptimizationComposable() {
  val context = LocalContext.current
  var unrestricted by remember { mutableStateOf(isIgnoringBatteryOptimizations(context)) }

  LifecycleResumeEffect(Unit) {
    unrestricted = isIgnoringBatteryOptimizations(context)
    onPauseOrDispose {}
  }

  AdvancedSettingsSimpleItemComposable(
    title = stringResource(R.string.battery_optimization_title),
    description =
      when (unrestricted) {
        true -> stringResource(R.string.battery_optimization_off)
        false -> stringResource(R.string.battery_optimization_on)
      },
    onclick = { openBatteryOptimization(context, unrestricted) },
  )
}

internal fun isIgnoringBatteryOptimizations(context: Context): Boolean =
  runCatching {
    context
      .getSystemService(PowerManager::class.java)
      ?.isIgnoringBatteryOptimizations(context.packageName)
  }.getOrNull() ?: true

// a media app the user installed on purpose, outside any store: asking directly is the point
@SuppressLint("BatteryLife")
private fun openBatteryOptimization(
  context: Context,
  unrestricted: Boolean,
) {
  val intents =
    listOfNotNull(
      Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
        .setData("package:${context.packageName}".toUri())
        .takeIf { unrestricted.not() },
      // already off, or the request is not offered: the list where it can be changed by hand
      Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
      Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData("package:${context.packageName}".toUri()),
    )

  intents.firstOrNull { intent ->
    try {
      context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
      true
    } catch (e: ActivityNotFoundException) {
      Timber.w(e, "No screen for ${intent.action}")
      false
    } catch (e: SecurityException) {
      Timber.w(e, "Not allowed to open ${intent.action}")
      false
    }
  }
}
