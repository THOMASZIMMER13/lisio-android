package org.grakovne.lissen.common.apps

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File

class OtherAppsTest {
  @Nested
  inner class TheList {
    @Test
    fun `the three apps, with their packages, signatures and oldest Android`() {
      assertEquals(listOf("IndexNotes", "XFiles", "JellyAccess"), OtherApp.entries.map { it.label })
      assertEquals(
        listOf("fr.tzimmer.indexnotes", "io.github.thomaszimmer13.xfiles", "com.tzimmer.jellyaccess"),
        OtherApp.entries.map { it.packageName },
      )
      assertEquals(listOf(28, 30, 24), OtherApp.entries.map { it.minSdk })
      assertEquals("f27d4274941cfc8463a84af85312bbeb3d7733eea5c716e4c76adc24060af4b3", OtherApp.INDEXNOTES.signer)
      assertEquals("e2c44162a4d2cd48f13b9a9579dc2eb5168c980952c6cf2de3f41099db55a028", OtherApp.XFILES.signer)
      assertEquals("0c66f241989af1c936214db698ec874d883020ad430ab1c1b206e67346166453", OtherApp.JELLYACCESS.signer)
    }

    @Test
    fun `no app is trusted on the public sample key of React Native`() {
      assertTrue(OtherApp.entries.none { it.signer.startsWith("fac61745dc09") })
    }

    @Test
    fun `every signature is a SHA-256 in lower-case hexadecimal`() {
      OtherApp.entries.forEach { assertTrue(Regex("[0-9a-f]{64}").matches(it.signer), it.label) }
    }

    @Test
    fun `every app is declared in the queries of the manifest, or it would always look absent`() {
      val manifest = File("src/main/AndroidManifest.xml").takeIf { it.exists() } ?: File("app/src/main/AndroidManifest.xml")
      val queries = manifest.readText().substringAfter("<queries>").substringBefore("</queries>")

      OtherApp.entries.forEach { assertTrue(queries.contains("android:name=\"${it.packageName}\""), it.label) }
    }

    @Test
    fun `Lisio does not offer itself`() {
      assertTrue(OtherApp.entries.none { it.packageName.startsWith("org.grakovne.lissen") })
    }
  }

  @Nested
  inner class Addresses {
    @Test
    fun `IndexNotes and JellyAccess come from their fixed links`() {
      assertEquals(
        "https://github.com/THOMASZIMMER13/indexnotes-android/releases/latest/download/IndexNotes.apk",
        addressOf(OtherApp.INDEXNOTES, tag = null, processors = listOf("arm64-v8a")),
      )
      assertEquals(
        "https://github.com/THOMASZIMMER13/jellyaccess/releases/download/android-latest/app-release.apk",
        addressOf(OtherApp.JELLYACCESS, tag = null, processors = listOf("arm64-v8a")),
      )
      assertFalse(needsTag(OtherApp.INDEXNOTES))
      assertFalse(needsTag(OtherApp.JELLYACCESS))
    }

    @Test
    fun `XFiles is named after its version and the phone's processor`() {
      val base = "https://github.com/THOMASZIMMER13/xfiles/releases/download/v1.1.0/xfiles-1.1.0"

      assertTrue(needsTag(OtherApp.XFILES))
      assertEquals("$base-arm64.apk", addressOf(OtherApp.XFILES, "v1.1.0", listOf("arm64-v8a", "armeabi-v7a")))
      assertEquals("$base-armv7.apk", addressOf(OtherApp.XFILES, "v1.1.0", listOf("armeabi-v7a", "armeabi")))
      assertEquals("$base-x86_64.apk", addressOf(OtherApp.XFILES, "v1.1.0", listOf("x86_64", "x86")))
      // an unknown processor: its universal file
      assertEquals("$base.apk", addressOf(OtherApp.XFILES, "v1.1.0", listOf("riscv64")))
    }

    @Test
    fun `the version of XFiles is read where its latest release leads`() {
      assertEquals("https://github.com/THOMASZIMMER13/xfiles/releases/latest", latestReleasePage(OtherApp.XFILES))
      assertEquals("v1.1.0", tagIn(OtherApp.XFILES, "https://github.com/THOMASZIMMER13/xfiles/releases/tag/v1.1.0"))
      assertEquals("v12.0.3", tagIn(OtherApp.XFILES, "https://github.com/THOMASZIMMER13/xfiles/releases/tag/v12.0.3"))
    }

    @Test
    fun `any other page than a release gives no version`() {
      // no release yet: /releases/latest leads to the list of releases
      assertNull(tagIn(OtherApp.XFILES, "https://github.com/THOMASZIMMER13/xfiles/releases"))
      assertNull(tagIn(OtherApp.XFILES, "https://github.com/login?return_to=xfiles"))
      assertNull(tagIn(OtherApp.XFILES, "https://github.com/THOMASZIMMER13/xfiles/releases/tag/nightly"))
      assertNull(tagIn(OtherApp.XFILES, "https://github.com/someone/xfiles/releases/tag/v1.1.0"))
    }
  }

  @Nested
  inner class Checks {
    private val xfiles = ApkIdentity("io.github.thomaszimmer13.xfiles", 43, setOf(OtherApp.XFILES.signer))

    @Test
    fun `the file asked for, of the size announced and signed by its author, may be installed`() {
      assertNull(refusalOf(OtherApp.XFILES, expectedSize = 1_000, receivedSize = 1_000, identity = xfiles))
    }

    @Test
    fun `a file of another size is refused before anything else`() {
      assertEquals(OtherAppProblem.WRONG_SIZE, refusalOf(OtherApp.XFILES, 1_000, 999, xfiles))
      assertEquals(OtherAppProblem.WRONG_SIZE, refusalOf(OtherApp.XFILES, 1_000, 1_001, xfiles))
    }

    @Test
    fun `a file Android can't read is not an app`() {
      assertEquals(OtherAppProblem.NOT_AN_APK, refusalOf(OtherApp.XFILES, 1_000, 1_000, identity = null))
    }

    @Test
    fun `another app is refused, even signed by the same author`() {
      val indexNotes = xfiles.copy(packageName = "fr.tzimmer.indexnotes")

      assertEquals(OtherAppProblem.OTHER_APP, refusalOf(OtherApp.XFILES, 1_000, 1_000, indexNotes))
    }

    @Test
    fun `another signature, a missing one or one more are refused`() {
      val other = "0".repeat(64)

      assertEquals(OtherAppProblem.OTHER_SIGNER, refusalOf(OtherApp.XFILES, 1_000, 1_000, xfiles.copy(signers = setOf(other))))
      assertEquals(OtherAppProblem.OTHER_SIGNER, refusalOf(OtherApp.XFILES, 1_000, 1_000, xfiles.copy(signers = emptySet())))
      assertEquals(
        OtherAppProblem.OTHER_SIGNER,
        refusalOf(OtherApp.XFILES, 1_000, 1_000, xfiles.copy(signers = setOf(OtherApp.XFILES.signer, other))),
      )
    }

    @Test
    fun `the SHA-256 is written like the ones of the list`() {
      assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", sha256Hex(ByteArray(0)))
    }
  }

  @Nested
  inner class States {
    @Test
    fun `installed, too old an Android, or absent`() {
      assertEquals(OtherAppState.Installed, presenceOf(installed = true, sdk = 28, app = OtherApp.XFILES))
      assertEquals(OtherAppState.Unsupported, presenceOf(installed = false, sdk = 29, app = OtherApp.XFILES))
      assertEquals(OtherAppState.Absent, presenceOf(installed = false, sdk = 30, app = OtherApp.XFILES))
      assertEquals(OtherAppState.Absent, presenceOf(installed = false, sdk = 28, app = OtherApp.INDEXNOTES))
    }

    @Test
    fun `the oldest Android is told by its version, not its API level`() {
      assertEquals("7", androidVersionOf(24))
      assertEquals("9", androidVersionOf(28))
      assertEquals("11", androidVersionOf(30))
      assertEquals("12L", androidVersionOf(32))
      assertEquals("13", androidVersionOf(33))
      assertEquals("14", androidVersionOf(34))
      assertEquals("16", androidVersionOf(36))
    }

    @Test
    fun `only one size request or download at a time`() {
      val idle = OtherApp.entries.associateWith<OtherApp, OtherAppState> { OtherAppState.Absent }

      assertFalse(idle.busy())
      assertTrue((idle + (OtherApp.XFILES to OtherAppState.Looking)).busy())
      assertTrue((idle + (OtherApp.XFILES to OtherAppState.Downloading(40))).busy())
      assertFalse((idle + (OtherApp.XFILES to OtherAppState.Found(1_000))).busy())
      assertFalse((idle + (OtherApp.XFILES to OtherAppState.Installing)).busy())
    }

    @Test
    fun `the progress is said at each quarter only`() {
      assertEquals(listOf(0, 0, 1, 1, 2, 3, 3), listOf(0, 24, 25, 49, 50, 75, 100).map { quarterOf(it) })
    }
  }
}
