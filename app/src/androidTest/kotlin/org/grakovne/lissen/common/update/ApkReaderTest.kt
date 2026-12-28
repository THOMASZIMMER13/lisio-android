package org.grakovne.lissen.common.update

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.grakovne.lissen.common.apps.sha256Hex
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/**
 * What Android really answers about APK files, on the emulator: Android 9 is the version whose
 * answers differ. rotated-key.apk is an empty app whose signing key changed, made by
 * tools/ci/make-rotated-apk.sh with keys thrown away since.
 */
class ApkReaderTest {
  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val rotated = File(context.cacheDir, "rotated-key.apk")

  @Before
  fun copyApk() {
    InstrumentationRegistry.getInstrumentation().context.assets.open("rotated-key.apk").use { input ->
      rotated.outputStream().use { input.copyTo(it) }
    }
  }

  @After
  fun deleteApk() {
    rotated.delete()
  }

  @Test
  fun afterAChangeOfKeyOnlyTheNewSignerIsRead() {
    val identity = apkIdentityOf(context, rotated)

    assertEquals("test.rotatedkey", identity?.packageName)
    assertEquals(7L, identity?.versionCode)
    assertEquals(setOf(NEW_SIGNER), identity?.signers)
  }

  /** Why the old field is not used: on Android 9 it holds the key the app no longer uses. */
  @Suppress("DEPRECATION")
  @Test
  fun theOldFieldHoldsTheFormerKeyOnAndroid9() {
    assumeTrue(Build.VERSION.SDK_INT == Build.VERSION_CODES.P)
    val old = context.packageManager.getPackageArchiveInfo(rotated.path, PackageManager.GET_SIGNATURES)

    assertEquals(listOf(OLD_SIGNER), old?.signatures?.map { sha256Hex(it.toByteArray()) })
  }

  /** The installed app read from its own file: the same signers, or no update could pass. */
  @Test
  fun theInstalledAppAndItsFileHaveTheSameSigners() {
    val installed = installedIdentityOf(context)
    val file = apkIdentityOf(context, File(context.applicationInfo.sourceDir))

    assertEquals(1, installed?.signers?.size)
    assertEquals(installed, file)
    // the same version is refused, a newer one is not
    assertNotNull(updateRefusal(file, installed))
    assertNull(updateRefusal(file?.let { it.copy(versionCode = it.versionCode + 1) }, installed))
  }

  @Test
  fun aFileThatIsNotAnAppIsNotRead() {
    rotated.writeText("not an APK")

    assertNull(apkIdentityOf(context, rotated))
  }

  private companion object {
    const val OLD_SIGNER = "a3d4912664bb74d454d55546e4ced9a0eccfe3e1a3eae0f8d5e43eae8972f1d5"
    const val NEW_SIGNER = "71f094f3ea954cb47ecc57add5cdc54b4c68ae96a51cb01db6c809fe86ab7e04"
  }
}
