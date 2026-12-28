package org.grakovne.lissen.common.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.annotation.Keep
import androidx.core.content.FileProvider
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.grakovne.lissen.BuildConfig
import org.grakovne.lissen.common.moshi
import timber.log.Timber
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Keep
@JsonClass(generateAdapter = true)
data class GithubRelease(
  // the release's title, "Lisio 1.1.70"
  val name: String? = null,
  @param:Json(name = "target_commitish") val targetCommitish: String? = null,
  @param:Json(name = "published_at") val publishedAt: String? = null,
  val assets: List<GithubAsset>? = null,
)

@Keep
@JsonClass(generateAdapter = true)
data class GithubAsset(
  val name: String,
  @param:Json(name = "browser_download_url") val downloadUrl: String,
  val size: Long = 0,
)

/** A newer Lisio: the commit it was built from, where to get it, its size and its version. */
data class AvailableUpdate(
  val commit: String,
  val downloadUrl: String,
  val sizeBytes: Long,
  // "1.1.70", read from the release's title "Lisio 1.1.70"; null for an older release
  val version: String? = null,
)

/** The version in a release title ("Lisio 1.1.70" gives "1.1.70"); null when there is none. */
internal fun versionFromTitle(title: String?): String? = title?.let { VERSION_IN_TITLE.find(it)?.value }

private val VERSION_IN_TITLE = Regex("""\d+\.\d+\.\d+""")

sealed interface UpdateCheck {
  data object UpToDate : UpdateCheck

  data class Available(
    val update: AvailableUpdate,
  ) : UpdateCheck

  data object Failed : UpdateCheck
}

/**
 * Whether the "lisio-latest" release is another build than the installed one: the release
 * targets the commit it was built from, the app knows its own (BuildConfig.GIT_SHA; "dev" for a
 * local build, never up to date). A release without an APK is a failure, not an update.
 */
internal fun updateFrom(
  release: GithubRelease,
  installedCommit: String,
): UpdateCheck {
  val apk = release.assets?.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) } ?: return UpdateCheck.Failed
  val commit = release.targetCommitish?.takeIf { it.isNotBlank() } ?: return UpdateCheck.Failed

  return when (commit.equals(installedCommit, ignoreCase = true)) {
    true -> {
      UpdateCheck.UpToDate
    }

    false -> {
      UpdateCheck.Available(
        AvailableUpdate(
          commit = commit,
          downloadUrl = apk.downloadUrl,
          sizeBytes = apk.size,
          version = versionFromTitle(release.name),
        ),
      )
    }
  }
}

/**
 * Lisio updates itself from the "lisio-latest" release of its repository (public: no token),
 * which the CI publishes once a build passed its tests: it asks GitHub for it, downloads the
 * APK into the cache, and hands it to Android's installer, which asks the user to confirm. The
 * APK is signed with the same fixed key, so it installs over the app and keeps its data.
 */
@Singleton
class AppUpdater
  @Inject
  constructor(
    @param:ApplicationContext private val context: Context,
  ) {
    // shared with the installation of the author's other apps (Settings > About)
    internal val client =
      OkHttpClient
        .Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val adapter = moshi.adapter(GithubRelease::class.java)

    /** The commit of this build, shortened as shown to the user. */
    fun installedCommit(): String = BuildConfig.GIT_SHA

    /**
     * Asks for the newest versioned release (the one marked latest, never missing: the CI
     * publishes the next one before anything else changes), and the "lisio-latest" one only if
     * GitHub does not answer that.
     */
    suspend fun check(): UpdateCheck =
      withContext(Dispatchers.IO) {
        removeLeftovers()
        fetchRelease(LATEST_RELEASE_URL)?.let { return@withContext updateFrom(it, installedCommit()) }
        fetchRelease(LEGACY_RELEASE_URL)?.let { updateFrom(it, installedCommit()) } ?: UpdateCheck.Failed
      }

    private fun fetchRelease(url: String): GithubRelease? =
      runCatching {
        val request =
          Request
            .Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .build()

        client.newCall(request).execute().use { response ->
          if (response.isSuccessful.not()) return@use null
          response.body.string().let { adapter.fromJson(it) }
        }
      }.onFailure { Timber.w(it, "Update check failed for $url") }
        .getOrNull()

    /**
     * Downloads the APK into the cache ([onProgress] from 0 to 100), written to a temporary
     * file then renamed, so a cut download is never handed to the installer. Null on failure.
     */
    suspend fun download(
      update: AvailableUpdate,
      onProgress: (Int) -> Unit,
    ): File? =
      withContext(Dispatchers.IO) {
        runCatching {
          val folder = File(context.cacheDir, UPDATE_FOLDER).apply { mkdirs() }
          val target = File(folder, APK_NAME)
          val temporary = File(folder, "$APK_NAME.part")

          client.newCall(Request.Builder().url(update.downloadUrl).build()).execute().use { response ->
            if (response.isSuccessful.not()) return@use null
            val body = response.body
            val total = body.contentLength().takeIf { it > 0 } ?: update.sizeBytes

            body.byteStream().use { input ->
              temporary.outputStream().use { output ->
                val buffer = ByteArray(BUFFER_SIZE)
                var copied = 0L
                while (true) {
                  val read = input.read(buffer)
                  if (read < 0) break
                  output.write(buffer, 0, read)
                  copied += read
                  if (total > 0) onProgress(((copied * 100) / total).toInt().coerceIn(0, 100))
                }
              }
            }

            // a download shorter than announced is not an APK to install
            if (total > 0 && temporary.length() != total) {
              temporary.delete()
              return@use null
            }

            // the whole file arrived: it must also be Lisio, signed with the same key, and newer
            // than this one, or the installer would fail only after the user confirmed
            if (isInstallableUpdate(temporary).not()) {
              temporary.delete()
              return@use null
            }

            target.delete()
            temporary.renameTo(target)
            target
          }
        }.onFailure { Timber.w(it, "Update download failed") }
          .getOrNull()
      }

    /** Same app, same signing key, a higher version: what Android installs over this one. */
    private fun isInstallableUpdate(apk: File): Boolean {
      val packageManager = context.packageManager
      val archive =
        packageManager.getPackageArchiveInfo(apk.path, PackageManager.GET_SIGNING_CERTIFICATES)
          ?: return false.also { Timber.w("Update rejected: not an APK") }
      if (archive.packageName != context.packageName) {
        Timber.w("Update rejected: another app (${archive.packageName})")
        return false
      }

      val installed = packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
      if (archive.longVersionCode <= installed.longVersionCode) {
        Timber.w("Update rejected: version ${archive.longVersionCode} is not newer than ${installed.longVersionCode}")
        return false
      }

      // some Android versions read no certificate from an archive: the installer still checks
      val archiveSigners = archive.signingInfo?.apkContentsSigners?.toSet() ?: return true
      val installedSigners = installed.signingInfo?.apkContentsSigners?.toSet() ?: return true
      return (archiveSigners == installedSigners).also { same ->
        if (same.not()) Timber.w("Update rejected: signed with another key")
      }
    }

    /**
     * An update downloaded earlier and since installed (or abandoned, or cut short) would stay
     * in the cache for good, about 30 MB: it is removed once it is not newer than this build.
     */
    fun removeLeftovers() {
      runCatching {
        val folder = File(context.cacheDir, UPDATE_FOLDER)
        folder.listFiles()?.forEach { file ->
          val stillUseful = file.name == APK_NAME && isInstallableUpdate(file)
          if (stillUseful.not()) file.delete()
        }
      }.onFailure { Timber.w(it, "Could not clean the update folder") }
    }

    /** Whether Lisio may hand an APK to the installer ("Install unknown apps" granted). */
    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    /** Opens the system page where the user allows Lisio to install apps. */
    fun installPermissionIntent(): Intent =
      Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
        .setData(android.net.Uri.parse("package:${context.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Android's installer for the downloaded APK; it asks the user to confirm. */
    fun installIntent(apk: File): Intent {
      val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
      return Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private companion object {
      const val LATEST_RELEASE_URL = "https://api.github.com/repos/THOMASZIMMER13/lisio-android/releases/latest"
      const val LEGACY_RELEASE_URL = "https://api.github.com/repos/THOMASZIMMER13/lisio-android/releases/tags/lisio-latest"
      const val UPDATE_FOLDER = "updates"
      const val APK_NAME = "Lisio.apk"
      const val BUFFER_SIZE = 64 * 1024
    }
  }
