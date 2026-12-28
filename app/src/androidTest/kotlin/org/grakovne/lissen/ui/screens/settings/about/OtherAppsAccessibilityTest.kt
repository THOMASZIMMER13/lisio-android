package org.grakovne.lissen.ui.screens.settings.about

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import org.grakovne.lissen.common.apps.OtherApp
import org.grakovne.lissen.common.apps.OtherAppProblem
import org.grakovne.lissen.common.apps.OtherAppState
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * "My other apps" as TalkBack meets it: Google's Accessibility Test Framework on each state, one
 * stop for the name, the description and the state, the buttons read with the app's name, and a
 * question with the size before any download. Shown with test states: no network at all.
 */
@OptIn(ExperimentalTestApi::class)
class OtherAppsAccessibilityTest {
  @get:Rule
  val composeRule = createAndroidComposeRule<ComponentActivity>()

  private val looked = mutableListOf<OtherApp>()
  private val confirmed = mutableListOf<OtherApp>()
  private val pages = mutableListOf<String>()
  private var cancelled = 0

  @Before
  fun enableChecks() {
    composeRule.enableAccessibilityChecks()
  }

  private fun show(states: Map<OtherApp, OtherAppState>) {
    composeRule.setContent {
      Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        OtherAppsContent(
          states = states,
          onInstall = { looked += it },
          onConfirm = { confirmed += it },
          onGiveUp = {},
          onCancel = { cancelled++ },
          onOpen = { _, _ -> },
          onOpenPage = { pages += it },
        )
      }
    }
  }

  @Test
  fun absentInstalledAndTooOld() {
    show(
      mapOf(
        OtherApp.INDEXNOTES to OtherAppState.Absent,
        OtherApp.XFILES to OtherAppState.Unsupported,
        OtherApp.JELLYACCESS to OtherAppState.Installed,
      ),
    )

    composeRule.onRoot().tryPerformAccessibilityChecks()
    composeRule
      .onNodeWithContentDescription("Install, IndexNotes")
      .performScrollTo()
      .assertIsEnabled()
      .performClick()
    composeRule.onNodeWithContentDescription("Open, JellyAccess").performScrollTo().assertIsEnabled()
    // too old an Android: said in its state, and no button at all
    composeRule.onNodeWithTag("otherApp_XFILES").performScrollTo()
    composeRule.onNode(hasText("Needs Android 11 or later", substring = true)).assertExists()
    assertEquals(0, composeRule.onAllNodesWithContentDescription("Install, XFiles").fetchSemanticsNodes().size)
    assertEquals(listOf(OtherApp.INDEXNOTES), looked)
  }

  @Test
  fun nameDescriptionAndStateAreOneStop() {
    show(
      OtherApp.entries.associateWith<OtherApp, OtherAppState> { OtherAppState.Absent } + (OtherApp.JELLYACCESS to OtherAppState.Installed),
    )

    val stop = composeRule.onNode(hasText("Installed.")).fetchSemanticsNode()
    val texts = stop.config[SemanticsProperties.Text].map { it.text }

    assertEquals(listOf("JellyAccess", "Films, series and live TV from a Jellyfin server.", "Installed."), texts)
  }

  @Test
  fun downloadingOffersToCancelAndHoldsTheOtherInstalls() {
    show(
      mapOf(
        OtherApp.INDEXNOTES to OtherAppState.Absent,
        OtherApp.XFILES to OtherAppState.Downloading(50),
        OtherApp.JELLYACCESS to OtherAppState.Absent,
      ),
    )

    composeRule.onRoot().tryPerformAccessibilityChecks()
    composeRule.onNode(hasText("Downloading: 50%")).assertExists()
    composeRule.onNodeWithContentDescription("Install, IndexNotes").performScrollTo().assertIsNotEnabled()
    composeRule.onNodeWithContentDescription("Cancel, XFiles").performScrollTo().performClick()
    assertEquals(1, cancelled)
  }

  @Test
  fun aFailureSaysWhyAndOffersTheGitHubPage() {
    show(
      mapOf(
        OtherApp.INDEXNOTES to OtherAppState.Failed(OtherAppProblem.OTHER_SIGNER),
        OtherApp.XFILES to OtherAppState.Absent,
        OtherApp.JELLYACCESS to OtherAppState.Absent,
      ),
    )

    composeRule.onRoot().tryPerformAccessibilityChecks()
    composeRule.onNode(hasText("not signed by its author", substring = true)).assertExists()
    composeRule.onNodeWithContentDescription("Install, IndexNotes").performScrollTo().assertIsEnabled()
    composeRule.onNodeWithContentDescription("GitHub page, IndexNotes").performScrollTo().performClick()
    assertEquals(listOf("https://github.com/THOMASZIMMER13/indexnotes-android"), pages)
  }

  @Test
  fun theSizeIsToldBeforeAnyDownload() {
    show(
      mapOf(
        OtherApp.INDEXNOTES to OtherAppState.Absent,
        OtherApp.XFILES to OtherAppState.Found(37_001_716),
        OtherApp.JELLYACCESS to OtherAppState.Absent,
      ),
    )
    composeRule.waitForIdle()

    composeRule.onNode(isDialog()).assertExists()
    composeRule.onNode(hasText("Install XFiles?")).assertExists()
    composeRule.onNode(hasText("MB", substring = true).and(hasAnyAncestor(isDialog()))).assertExists()
    composeRule.onNode(hasText("Install").and(hasAnyAncestor(isDialog()))).performClick()
    assertEquals(listOf(OtherApp.XFILES), confirmed)
  }
}
