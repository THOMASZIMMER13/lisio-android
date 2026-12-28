package org.grakovne.lissen.common.update

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import org.grakovne.lissen.common.apps.ApkIdentity
import org.grakovne.lissen.common.apps.sha256Hex
import timber.log.Timber
import java.io.File

/**
 * What the file [apk] says of itself; null when Android can't read it as an app. Its signers are
 * empty when Android gives none: the callers refuse such a file.
 *
 * Both flags are asked at once. Android 9 only reads the certificates of a file when
 * GET_SIGNATURES is there, and then fills signingInfo too. The old "signatures" field itself is
 * never used: after a change of key it holds the first certificate, not the current one.
 */
@Suppress("DEPRECATION")
@SuppressLint("PackageManagerGetSignatures")
internal fun apkIdentityOf(
  context: Context,
  apk: File,
): ApkIdentity? =
  runCatching {
    context.packageManager.getPackageArchiveInfo(
      apk.path,
      PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES,
    )
  }.onFailure { Timber.w(it, "Could not read ${apk.name}") }
    .getOrNull()
    ?.toIdentity()

/** What the installed Lisio says of itself; null when Android does not answer. */
internal fun installedIdentityOf(context: Context): ApkIdentity? =
  runCatching {
    context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
  }.onFailure { Timber.w(it, "Could not read the installed app") }
    .getOrNull()
    ?.toIdentity()

private fun PackageInfo.toIdentity() =
  ApkIdentity(
    packageName = packageName,
    versionCode = longVersionCode,
    signers =
      signingInfo
        ?.apkContentsSigners
        .orEmpty()
        .map { sha256Hex(it.toByteArray()) }
        .toSet(),
  )

/**
 * Why [archive] must not be installed over [installed], for the log; null when it may: the same
 * app, a higher version, the same signers. A signature that can't be read is a refusal.
 */
internal fun updateRefusal(
  archive: ApkIdentity?,
  installed: ApkIdentity?,
): String? =
  when {
    archive == null -> "not an APK"
    installed == null -> "the installed app can't be read"
    archive.packageName != installed.packageName -> "another app (${archive.packageName})"
    archive.versionCode <= installed.versionCode -> "version ${archive.versionCode} is not newer than ${installed.versionCode}"
    archive.signers.isEmpty() -> "its signature can't be read"
    installed.signers.isEmpty() -> "the signature of the installed app can't be read"
    archive.signers != installed.signers -> "signed with another key"
    else -> null
  }
