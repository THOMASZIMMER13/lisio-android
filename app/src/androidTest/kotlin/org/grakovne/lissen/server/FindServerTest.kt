package org.grakovne.lissen.server

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.grakovne.lissen.persistence.preferences.PreferencesReset
import org.grakovne.lissen.ui.PlaybackGraphTeardown
import org.grakovne.lissen.ui.activity.AppActivity
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import javax.inject.Inject

/**
 * "Find my server" on the login screen, for real: the emulator's own network is searched, where
 * the runner's Audiobookshelf answers at 10.0.2.2. Skipped without the "absHost" argument.
 */
@OptIn(ExperimentalTestApi::class)
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class FindServerTest {
  @get:Rule(order = 0)
  val hiltRule = HiltAndroidRule(this)

  @Inject lateinit var preferencesReset: PreferencesReset

  @Inject lateinit var playbackTeardown: PlaybackGraphTeardown

  private val host = InstrumentationRegistry.getArguments().getString("absHost").orEmpty()

  @get:Rule(order = 1)
  val setupRule =
    object : ExternalResource() {
      override fun before() {
        assumeTrue("Needs a server: absHost", host.isNotEmpty())
        hiltRule.inject()
        preferencesReset.clearAll()
      }

      override fun after() {
        if (host.isNotEmpty()) playbackTeardown.run()
      }
    }

  @get:Rule(order = 2)
  val composeRule = createAndroidComposeRule<AppActivity>()

  @Test
  fun theServerIsFoundAndItsAddressFilledIn() {
    composeRule.waitUntilAtLeastOneExists(hasTestTag("findServerButton"), TIMEOUT_MS)
    composeRule.onNodeWithTag("findServerButton").performScrollTo().performClick()

    composeRule.waitUntilAtLeastOneExists(hasTestTag("hostInput") and hasText(host), TIMEOUT_MS)
    composeRule.onNodeWithTag("findServerStatus").assertTextContains(host.substringAfter("://"), substring = true)
  }

  private companion object {
    const val TIMEOUT_MS = 30_000L
  }
}
