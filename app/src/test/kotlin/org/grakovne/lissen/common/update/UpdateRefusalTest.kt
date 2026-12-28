package org.grakovne.lissen.common.update

import org.grakovne.lissen.common.apps.ApkIdentity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class UpdateRefusalTest {
  private val key = "a".repeat(64)
  private val otherKey = "b".repeat(64)
  private val installed = ApkIdentity("lisio", versionCode = 100, signers = setOf(key))
  private val update = installed.copy(versionCode = 101)

  @Test
  fun `a newer version signed with the same key is accepted`() {
    assertNull(updateRefusal(update, installed))
  }

  @Test
  fun `another key is refused, alone or beside the right one`() {
    assertEquals("signed with another key", updateRefusal(update.copy(signers = setOf(otherKey)), installed))
    assertEquals("signed with another key", updateRefusal(update.copy(signers = setOf(key, otherKey)), installed))
  }

  @Test
  fun `a signature that can't be read is refused, in the file or in the installed app`() {
    assertEquals("its signature can't be read", updateRefusal(update.copy(signers = emptySet()), installed))
    assertEquals(
      "the signature of the installed app can't be read",
      updateRefusal(update, installed.copy(signers = emptySet())),
    )
    // two empty signatures are equal, and still refused
    assertNotNull(updateRefusal(update.copy(signers = emptySet()), installed.copy(signers = emptySet())))
  }

  @Test
  fun `the same version or an older one is refused`() {
    assertNotNull(updateRefusal(update.copy(versionCode = 100), installed))
    assertNotNull(updateRefusal(update.copy(versionCode = 99), installed))
  }

  @Test
  fun `another app, a file that is not an app and an unreadable installed app are refused`() {
    assertNotNull(updateRefusal(update.copy(packageName = "other"), installed))
    assertNotNull(updateRefusal(null, installed))
    assertNotNull(updateRefusal(update, null))
  }
}
