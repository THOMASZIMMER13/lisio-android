package org.grakovne.lissen.common.apps

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Request
import okhttp3.Response
import org.grakovne.lissen.R
import org.grakovne.lissen.common.announcement.AnnouncementBus
import org.grakovne.lissen.common.update.AppUpdater
import timber.log.Timber
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** The file received can't be installed, for this [problem]. */
private class Refused(
  val problem: OtherAppProblem,
) : Exception(problem.name)

/**
 * Installs the author's other apps from their releases on GitHub, with the same pieces as
 * Lisio's own update ([AppUpdater]: its HTTP client and Android's installer): the size is asked
 * first and told, the user confirms, the file is downloaded, then checked (size, app, signature)
 * before Android's installer asks the user to confirm in its turn. One app at a time.
 */
@Singleton
class OtherAppsInstaller
  @Inject
  constructor(
    @param:ApplicationContext private val context: Context,
    private val updater: AppUpdater,
    private val announcements: AnnouncementBus,
  ) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var work: Job? = null

    @Volatile
    private var call: Call? = null

    // the address found with the size: the file asked about is the one downloaded
    private val addresses = mutableMapOf<OtherApp, String>()

    // the last quarter said for the download in progress
    private var saidQuarter = 0

    // the app to install once Android lets Lisio install apps (asked in its settings)
    private var waitingForPermission: OtherApp? = null

    private val _states = MutableStateFlow(OtherApp.entries.associateWith { presenceOf(it) })
    val states: StateFlow<Map<OtherApp, OtherAppState>> = _states.asStateFlow()

    private fun set(
      app: OtherApp,
      state: OtherAppState,
    ) = _states.update { it + (app to state) }

    private fun presenceOf(app: OtherApp): OtherAppState = presenceOf(isInstalled(app), Build.VERSION.SDK_INT, app)

    private fun isInstalled(app: OtherApp): Boolean = runCatching { context.packageManager.getPackageInfo(app.packageName, 0) }.isSuccess

    /** How to open [app], when it is installed and has a screen to open. */
    fun launchIntent(app: OtherApp): Intent? =
      context.packageManager.getLaunchIntentForPackage(app.packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * Back on the screen: an app may have been installed (by Android's installer, just now) or
     * removed meanwhile. An installation handed to Android that did not happen is said once.
     */
    fun refresh() {
      waitingForPermission?.let { app ->
        if (updater.canInstall()) {
          waitingForPermission = null
          if (_states.value[app] is OtherAppState.Found) install(app)
        }
      }

      OtherApp.entries.forEach { app ->
        val state = _states.value[app] ?: OtherAppState.Absent
        val present = presenceOf(app)
        when {
          state == OtherAppState.Installing && present == OtherAppState.Installed -> {
            set(app, OtherAppState.Installed)
            announcements.announce(R.string.other_app_announce_installed, app.label)
            folder().deleteRecursively()
          }

          state == OtherAppState.Installing -> {
            set(app, OtherAppState.Failed(OtherAppProblem.NOT_INSTALLED))
            announce(app, OtherAppProblem.NOT_INSTALLED)
            folder().deleteRecursively()
          }

          state in listOf(OtherAppState.Absent, OtherAppState.Installed, OtherAppState.Unsupported) -> {
            set(app, present)
          }

          present == OtherAppState.Installed -> {
            set(app, OtherAppState.Installed)
          }
        }
      }
    }

    /** Asks for the size of [app], to be told before anything is downloaded. */
    fun look(app: OtherApp) {
      if (_states.value.busy()) return
      work =
        scope.launch {
          guarded(app) {
            set(app, OtherAppState.Looking)
            val tag =
              when (needsTag(app)) {
                true -> tagIn(app, destinationOf(latestReleasePage(app))) ?: throw Refused(OtherAppProblem.NOTHING_PUBLISHED)
                false -> null
              }
            val address = addressOf(app, tag, Build.SUPPORTED_ABIS.toList())
            val size = sizeOf(address)
            addresses[app] = address
            set(app, OtherAppState.Found(size))
          }
        }
    }

    /** The user gave up before the download. */
    fun giveUp(app: OtherApp) {
      if (waitingForPermission == app) waitingForPermission = null
      if (_states.value[app] is OtherAppState.Found) set(app, presenceOf(app))
    }

    /** Whether Lisio may hand an APK to Android's installer ("Install unknown apps"). */
    fun mayInstall(): Boolean = updater.canInstall()

    /** Opens the system page where the user lets Lisio install apps; [app] follows on return. */
    fun askPermission(app: OtherApp) {
      waitingForPermission = app
      announcements.announce(R.string.other_app_permission_needed)
      context.startActivity(updater.installPermissionIntent())
    }

    fun install(app: OtherApp) {
      val size = (_states.value[app] as? OtherAppState.Found)?.size ?: return
      val address = addresses[app] ?: return
      if (_states.value.busy()) return
      work =
        scope.launch {
          guarded(app) {
            saidQuarter = 0
            set(app, OtherAppState.Downloading(0))
            val apk = File(folder(), "${app.label}.apk")
            receive(address, apk, size) { percent ->
              set(app, OtherAppState.Downloading(percent))
              val quarter = quarterOf(percent)
              if (quarter > saidQuarter) {
                saidQuarter = quarter
                announcements.announce(R.string.other_app_announce_downloading, app.label, quarter * 25)
              }
            }
            refusalOf(app, size, apk.length(), identityOf(apk))?.let { throw Refused(it) }
            set(app, OtherAppState.Installing)
            withContext(Dispatchers.Main) {
              try {
                context.startActivity(updater.installIntent(apk))
              } catch (e: ActivityNotFoundException) {
                Timber.w(e, "No installer for ${app.label}")
                throw Refused(OtherAppProblem.NOT_INSTALLED)
              }
            }
          }
        }
    }

    /** The page of an app on GitHub, in the browser; said when there is no browser. */
    fun openPage(page: String) {
      try {
        context.startActivity(Intent(Intent.ACTION_VIEW, page.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
      } catch (e: ActivityNotFoundException) {
        Timber.w(e, "No browser for $page")
        announcements.announce(R.string.other_app_no_browser)
      }
    }

    /** Stops the size request or the download in progress. */
    fun cancel() {
      if (_states.value.busy().not()) return
      work?.cancel()
      call?.cancel()
      announcements.announce(R.string.other_app_announce_cancelled)
    }

    private suspend fun guarded(
      app: OtherApp,
      steps: suspend () -> Unit,
    ) {
      try {
        steps()
      } catch (e: CancellationException) {
        throw e
      } catch (e: IOException) {
        // cancelled by the user: the call stopped with an IOException, nothing to tell more
        if (work?.isCancelled == true) return
        Timber.w(e, "${app.label} not downloaded")
        set(app, OtherAppState.Failed(OtherAppProblem.NETWORK))
        announce(app, OtherAppProblem.NETWORK)
      } catch (refused: Refused) {
        Timber.w("${app.label} not installed: ${refused.problem}")
        set(app, OtherAppState.Failed(refused.problem))
        announce(app, refused.problem)
      } finally {
        val state = _states.value[app]
        // cancelled on the way
        if (state is OtherAppState.Downloading || state == OtherAppState.Looking) set(app, presenceOf(app))
        // Android's installer still reads the file while it asks: removed once the user is back
        if (state is OtherAppState.Failed || state is OtherAppState.Downloading) folder().deleteRecursively()
      }
    }

    private fun announce(
      app: OtherApp,
      problem: OtherAppProblem,
    ) = announcements.announce(R.string.other_app_announce_problem, app.label, context.getString(messageOf(problem)))

    private fun request(url: String) = Request.Builder().url(url).header("User-Agent", "Lisio")

    private fun <T> execute(
      request: Request,
      read: (Response) -> T,
    ): T {
      val current = updater.client.newCall(request).also { call = it }
      return current.execute().use { response ->
        if (response.isSuccessful.not()) throw IOException("HTTP ${response.code}")
        read(response)
      }
    }

    /** The size of a file, without receiving it (GitHub redirects to its storage, followed). */
    private fun sizeOf(url: String): Long =
      execute(request(url).head().build()) { response ->
        response.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0 } ?: throw IOException("No size for $url")
      }

    /** Where an address leads after its redirections. */
    private fun destinationOf(url: String): String = execute(request(url).head().build()) { it.request.url.toString() }

    /** [url] into [target]; stops past [size] bytes, so that a bigger file is never kept whole. */
    private suspend fun receive(
      url: String,
      target: File,
      size: Long,
      onPercent: (Int) -> Unit,
    ) = withContext(Dispatchers.IO) {
      val folder = requireNotNull(target.parentFile)
      folder.deleteRecursively()
      folder.mkdirs()
      // the file, then the copy Android's installer makes of it
      if (folder.usableSpace < size * 2) throw Refused(OtherAppProblem.NO_SPACE)
      var received = 0L
      var lastPercent = -1
      execute(request(url).build()) { response ->
        response.body.byteStream().use { input ->
          target.outputStream().use { output ->
            val buffer = ByteArray(BUFFER)
            while (true) {
              ensureActive()
              val read = input.read(buffer)
              if (read < 0) break
              received += read
              if (received > size) break
              output.write(buffer, 0, read)
              val percent = (received * 100 / size).toInt()
              if (percent != lastPercent) {
                lastPercent = percent
                onPercent(percent)
              }
            }
          }
        }
      }
    }

    /** What the file says of itself; null when Android can't read it as an app. */
    private fun identityOf(apk: File): ApkIdentity? {
      val modern = archiveInfo(apk, PackageManager.GET_SIGNING_CERTIFICATES) ?: return null
      val identity = identityOf(modern)
      if (identity.signers.isNotEmpty()) return identity
      // Android 9 leaves the certificates of a file out of the modern answer
      @Suppress("DEPRECATION")
      val old = archiveInfo(apk, PackageManager.GET_SIGNATURES)?.signatures.orEmpty()
      return identity.copy(signers = old.map { sha256Hex(it.toByteArray()) }.toSet())
    }

    @Suppress("DEPRECATION")
    private fun archiveInfo(
      apk: File,
      flags: Int,
    ): PackageInfo? = runCatching { context.packageManager.getPackageArchiveInfo(apk.path, flags) }.getOrNull()

    private fun identityOf(info: PackageInfo) =
      ApkIdentity(
        packageName = info.packageName,
        versionCode = info.longVersionCode,
        signers =
          info.signingInfo
            ?.apkContentsSigners
            .orEmpty()
            .map { sha256Hex(it.toByteArray()) }
            .toSet(),
      )

    private fun folder() = File(context.cacheDir, "other_apps")

    private companion object {
      const val BUFFER = 64 * 1024
    }
  }

/** What is said and shown for [problem]. */
fun messageOf(problem: OtherAppProblem): Int =
  when (problem) {
    OtherAppProblem.NETWORK -> R.string.other_app_problem_network
    OtherAppProblem.NOTHING_PUBLISHED -> R.string.other_app_problem_nothing_published
    OtherAppProblem.NO_SPACE -> R.string.other_app_problem_no_space
    OtherAppProblem.WRONG_SIZE -> R.string.other_app_problem_wrong_size
    OtherAppProblem.NOT_AN_APK -> R.string.other_app_problem_not_an_apk
    OtherAppProblem.OTHER_APP -> R.string.other_app_problem_other_app
    OtherAppProblem.OTHER_SIGNER -> R.string.other_app_problem_other_signer
    OtherAppProblem.NOT_INSTALLED -> R.string.other_app_problem_not_installed
  }
