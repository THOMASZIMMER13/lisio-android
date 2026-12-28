package org.grakovne.lissen.common.apps

import androidx.annotation.StringRes
import org.grakovne.lissen.R
import java.security.MessageDigest

/**
 * The other apps of the author, offered in Settings > About. The list is part of the app:
 * nothing is asked to the network to show it, only once the user taps Install.
 */
enum class OtherApp(
  val label: String,
  val packageName: String,
  /** SHA-256 of the certificate that signs it: a file signed by anyone else is refused. */
  val signer: String,
  /** The oldest Android it accepts (API level). */
  val minSdk: Int,
  /** Its repository on GitHub, also offered when an installation fails. */
  val page: String,
  @param:StringRes val description: Int,
) {
  INDEXNOTES(
    label = "IndexNotes",
    packageName = "fr.tzimmer.indexnotes",
    signer = "f27d4274941cfc8463a84af85312bbeb3d7733eea5c716e4c76adc24060af4b3",
    minSdk = 28,
    page = "https://github.com/THOMASZIMMER13/indexnotes-android",
    description = R.string.other_app_indexnotes_description,
  ),
  XFILES(
    label = "XFiles",
    packageName = "io.github.thomaszimmer13.xfiles",
    signer = "e2c44162a4d2cd48f13b9a9579dc2eb5168c980952c6cf2de3f41099db55a028",
    minSdk = 30,
    page = "https://github.com/THOMASZIMMER13/xfiles",
    description = R.string.other_app_xfiles_description,
  ),

  // Still signed with the sample key of React Native, which anyone has (December 2026): for this
  // one the check only proves it is the expected app; where it comes from rests on the address of
  // its repository, over https. To replace by its own key's digest once it is published with it.
  JELLYACCESS(
    label = "JellyAccess",
    packageName = "com.tzimmer.jellyaccess",
    signer = "fac61745dc0903786fb9ede62a962b399f7348f0bb6f899b8332667591033b9c",
    minSdk = 24,
    page = "https://github.com/THOMASZIMMER13/jellyaccess",
    description = R.string.other_app_jellyaccess_description,
  ),
}

/** Why an app could not be installed, told to the user with a way out (its GitHub page). */
enum class OtherAppProblem {
  /** No connection, or GitHub did not answer. */
  NETWORK,

  /** No version published (XFiles: no release tag found). */
  NOTHING_PUBLISHED,
  NO_SPACE,

  /** Shorter or longer than the size announced before the download. */
  WRONG_SIZE,

  /** Not an APK Android can read. */
  NOT_AN_APK,

  /** Another app than the one asked for. */
  OTHER_APP,

  /** Signed by someone else than its author. */
  OTHER_SIGNER,

  /** Android's installer could not be opened, or the app is still missing afterwards. */
  NOT_INSTALLED,
}

sealed interface OtherAppState {
  data object Absent : OtherAppState

  data object Installed : OtherAppState

  /** This phone's Android is older than the app accepts. */
  data object Unsupported : OtherAppState

  /** Its size is being asked for, to be told before anything is downloaded. */
  data object Looking : OtherAppState

  /** Found: the user is asked, with the size, before the download. */
  data class Found(
    val size: Long,
  ) : OtherAppState

  data class Downloading(
    val percent: Int,
  ) : OtherAppState

  /** Handed to Android's installer, which asks the user to confirm. */
  data object Installing : OtherAppState

  data class Failed(
    val problem: OtherAppProblem,
  ) : OtherAppState
}

/** Whether a download or a size request is running: one app at a time. */
internal fun Map<OtherApp, OtherAppState>.busy(): Boolean = values.any { it is OtherAppState.Downloading || it == OtherAppState.Looking }

/** What this phone says of [app], without the network. */
internal fun presenceOf(
  installed: Boolean,
  sdk: Int,
  app: OtherApp,
): OtherAppState =
  when {
    installed -> OtherAppState.Installed
    sdk < app.minSdk -> OtherAppState.Unsupported
    else -> OtherAppState.Absent
  }

/** "7", "9", "11": the Android version that introduced API level [sdk], as people know it. */
internal fun androidVersionOf(sdk: Int): String =
  when (sdk) {
    24 -> "7"

    25 -> "7.1"

    26 -> "8"

    27 -> "8.1"

    28 -> "9"

    29 -> "10"

    30 -> "11"

    31 -> "12"

    32 -> "12L"

    // 33 is Android 13, 34 is 14, and so on
    else -> (sdk - 20).toString()
  }

/**
 * Where the latest APK of [app] is, from the links its releases always have: never the API of
 * GitHub, which answers 60 times an hour for one address. XFiles names its files after its
 * version ([tag], read where /releases/latest leads) and the processor ([processors], in the
 * phone's order of preference); without a known processor, its universal file.
 */
internal fun addressOf(
  app: OtherApp,
  tag: String?,
  processors: List<String>,
): String =
  when (app) {
    OtherApp.INDEXNOTES -> {
      "${app.page}/releases/latest/download/IndexNotes.apk"
    }

    OtherApp.XFILES -> {
      val version = requireNotNull(tag) { "XFiles needs its release tag" }.removePrefix("v")
      val processor =
        processors.firstNotNullOfOrNull {
          when (it) {
            "arm64-v8a" -> "-arm64"
            "armeabi-v7a" -> "-armv7"
            "x86_64" -> "-x86_64"
            else -> null
          }
        }
      "${app.page}/releases/download/$tag/xfiles-$version${processor.orEmpty()}.apk"
    }

    OtherApp.JELLYACCESS -> {
      "${app.page}/releases/download/android-latest/app-release.apk"
    }
  }

/** Whether [app] needs the tag of its latest release to name its file. */
internal fun needsTag(app: OtherApp): Boolean = app == OtherApp.XFILES

/** The page /releases/latest leads to. */
internal fun latestReleasePage(app: OtherApp): String = "${app.page}/releases/latest"

/** The tag in the address of a release (".../releases/tag/v1.1.0"); null for any other page. */
internal fun tagIn(
  app: OtherApp,
  address: String,
): String? = address.removePrefix("${app.page}/releases/tag/").takeIf { it != address && TAG.matches(it) }

private val TAG = Regex("""v\d+\.\d+\.\d+""")

/** What an APK file says about itself. */
data class ApkIdentity(
  val packageName: String,
  val versionCode: Long,
  /** SHA-256 of the certificates that signed it, in lower-case hexadecimal. */
  val signers: Set<String>,
)

/**
 * Why the file received for [app] must not be installed; null when it may. [identity] is null
 * when Android could not read it as an APK.
 */
internal fun refusalOf(
  app: OtherApp,
  expectedSize: Long,
  receivedSize: Long,
  identity: ApkIdentity?,
): OtherAppProblem? =
  when {
    receivedSize != expectedSize -> OtherAppProblem.WRONG_SIZE
    identity == null -> OtherAppProblem.NOT_AN_APK
    identity.packageName != app.packageName -> OtherAppProblem.OTHER_APP
    identity.signers != setOf(app.signer) -> OtherAppProblem.OTHER_SIGNER
    else -> null
  }

internal fun sha256Hex(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

/** The quarter (1 to 3) worth announcing when the download reaches [percent]; 0 below 25 %. */
internal fun quarterOf(percent: Int): Int = (percent / 25).coerceIn(0, 3)
