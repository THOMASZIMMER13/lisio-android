package org.grakovne.lissen.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.grakovne.lissen.channel.audiobookshelf.Host
import org.grakovne.lissen.channel.audiobookshelf.HostType
import org.grakovne.lissen.common.update.WhatsNewEntry
import org.grakovne.lissen.domain.Book
import org.grakovne.lissen.domain.DetailedItem
import org.grakovne.lissen.domain.Library
import org.grakovne.lissen.domain.LibraryEntry
import org.grakovne.lissen.domain.LibraryType
import org.grakovne.lissen.domain.SeekTime
import org.grakovne.lissen.domain.TimerOption
import org.grakovne.lissen.playback.autoskip.AutoSkipConfiguration
import org.grakovne.lissen.playback.night.NightTimerSettings
import org.grakovne.lissen.ui.components.FindServerContent
import org.grakovne.lissen.ui.navigation.AppNavigationService
import org.grakovne.lissen.ui.screens.library.composables.BookComposable
import org.grakovne.lissen.ui.screens.library.composables.SeriesComposable
import org.grakovne.lissen.ui.screens.player.composable.AutoSkipSettingsContent
import org.grakovne.lissen.ui.screens.player.composable.PlaybackSpeedComposable
import org.grakovne.lissen.ui.screens.player.composable.TabLabel
import org.grakovne.lissen.ui.screens.player.composable.TimerComposable
import org.grakovne.lissen.ui.screens.player.composable.TrackControlComposable
import org.grakovne.lissen.ui.screens.player.composable.placeholder.TrackControlPlaceholderComposable
import org.grakovne.lissen.ui.screens.settings.advanced.NightTimerSettingsContent
import org.grakovne.lissen.ui.screens.settings.advanced.SleepTimerSettingsScreenContent
import org.grakovne.lissen.ui.screens.settings.composable.ServerInfoComposable
import org.grakovne.lissen.ui.screens.settings.composable.WhatsNewDialog
import org.grakovne.lissen.viewmodel.PlayerViewModel
import org.grakovne.lissen.viewmodel.ServerFinderViewModel
import org.grakovne.lissen.viewmodel.SettingsViewModel
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * The main building blocks of Lisio as TalkBack meets them, checked by Google's Accessibility
 * Test Framework: a missing label, a target under 48 dp, too little contrast, or two clickable
 * elements on top of each other fails the test. Runs on the emulator at every push, without a
 * server: each screen part is shown with test data.
 */
@OptIn(ExperimentalTestApi::class)
class AccessibilityChecksTest {
  @get:Rule
  val composeRule = createAndroidComposeRule<ComponentActivity>()

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val imageLoader = ImageLoader.Builder(context).build()
  private val navController = mockk<AppNavigationService>(relaxed = true)

  @Before
  fun enableChecks() {
    composeRule.enableAccessibilityChecks()
  }

  private fun book(id: String = "b1") = Book(id = id, subtitle = null, series = "Dune #1", title = "Dune", author = "Frank Herbert")

  @Test
  fun libraryBookRowWithItsActions() {
    composeRule.setContent {
      BookComposable(
        book = book(),
        imageLoader = imageLoader,
        navController = navController,
        isFavorite = false,
        onToggleFavorite = {},
        onDownload = {},
      )
    }

    composeRule.onRoot().tryPerformAccessibilityChecks()
  }

  @Test
  fun librarySeriesRowExpanded() {
    composeRule.setContent {
      SeriesComposable(
        series =
          LibraryEntry.SeriesEntry(
            id = "ser-1",
            title = "Dune",
            author = "Frank Herbert",
            bookCount = 2,
            coverItemIds = listOf("b1", "b2"),
          ),
        expanded = true,
        loading = false,
        books = listOf(book("b1"), book("b2")),
        imageLoader = imageLoader,
        navController = navController,
        onToggle = {},
        onPrefetch = {},
      )
    }

    composeRule.onRoot().tryPerformAccessibilityChecks()
    composeRule.onNodeWithTag("seriesItem_ser-1").performClick()
  }

  @Test
  fun sleepTimerSettings() {
    val viewModel = mockk<SettingsViewModel>(relaxed = true)
    every { viewModel.sleepTimerFadeEnabled } returns MutableStateFlow(true)
    every { viewModel.sleepTimerFadeSeconds } returns MutableStateFlow(30)
    every { viewModel.shakeToExtendTimer } returns MutableStateFlow(true)
    every { viewModel.defaultTimerOption } returns MutableStateFlow<TimerOption?>(null)
    every { viewModel.preferredLibrary } returns MutableStateFlow<Library?>(null)

    composeRule.setContent {
      SleepTimerSettingsScreenContent(viewModel = viewModel, onBack = {})
    }

    composeRule.onRoot().tryPerformAccessibilityChecks()
  }

  @Test
  fun nightTimerWithItsHours() {
    composeRule.setContent {
      Column { NightTimerSettingsContent(settings = NightTimerSettings(enabled = true), onChange = {}) }
    }

    composeRule.onRoot().tryPerformAccessibilityChecks()
  }

  @Test
  fun skippedPartsOfTheChapters() {
    composeRule.setContent {
      Column { AutoSkipSettingsContent(configuration = AutoSkipConfiguration(introSeconds = 10, outroSeconds = 0), onChange = {}) }
    }

    composeRule.onRoot().tryPerformAccessibilityChecks()
  }

  /** Under a visible label, a tab says its label only: "10:41" has to carry the rest itself. */
  @Test
  fun aPlayerTabSaysWhatItsShortTextMeans() {
    composeRule.setContent {
      NavigationBar {
        NavigationBarItem(
          selected = false,
          onClick = {},
          icon = {},
          label = { TabLabel(text = "10:41", spoken = "Timer, 2 chapters left with this one", style = typography.labelSmall) },
        )
      }
    }

    composeRule.onNodeWithContentDescription("Timer, 2 chapters left with this one").assertHasClickAction()
  }

  private fun settingsViewModel() =
    mockk<SettingsViewModel>(relaxed = true).also {
      every { it.seekTime } returns MutableStateFlow(SeekTime.Default)
      every { it.localUrls } returns MutableStateFlow(emptyList())
      every { it.host } returns MutableStateFlow(Host("https://abs.example", HostType.EXTERNAL))
      every { it.username } returns MutableStateFlow("thomas")
      every { it.serverVersion } returns MutableStateFlow("2.37.2")
    }

  /** Every window on screen (a dialog or a bottom sheet has its own), each checked. */
  private fun checkAllWindows() {
    val roots = composeRule.onAllNodes(isRoot()).fetchSemanticsNodes().size
    repeat(roots) { composeRule.onAllNodes(isRoot())[it].tryPerformAccessibilityChecks() }
  }

  @Test
  fun playerControls() {
    val player = mockk<PlayerViewModel>(relaxed = true)
    every { player.isPlaying } returns MutableStateFlow(false)
    every { player.book } returns MutableStateFlow<DetailedItem?>(null)
    every { player.currentChapterIndex } returns MutableStateFlow(0)
    every { player.currentChapterPosition } returns MutableStateFlow(120.0)
    every { player.currentChapterDuration } returns MutableStateFlow(1_800.0)

    composeRule.setContent {
      TrackControlComposable(viewModel = player, settingsViewModel = settingsViewModel())
    }

    composeRule.onRoot().tryPerformAccessibilityChecks()
  }

  /** Text at twice the size (largest Android setting): buttons must still not overlap. */
  @Test
  fun playerControlsAtTheLargestFontSize() {
    val player = mockk<PlayerViewModel>(relaxed = true)
    every { player.isPlaying } returns MutableStateFlow(true)
    every { player.book } returns MutableStateFlow<DetailedItem?>(null)
    every { player.currentChapterIndex } returns MutableStateFlow(0)
    every { player.currentChapterPosition } returns MutableStateFlow(3_599.0)
    every { player.currentChapterDuration } returns MutableStateFlow(7_200.0)

    composeRule.setContent {
      val density = LocalDensity.current
      CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
        TrackControlComposable(viewModel = player, settingsViewModel = settingsViewModel())
      }
    }

    composeRule.onRoot().tryPerformAccessibilityChecks()
  }

  @Test
  fun playerControlsWhileTheBookLoads() {
    composeRule.setContent { TrackControlPlaceholderComposable(settingsViewModel = settingsViewModel()) }

    composeRule.onRoot().tryPerformAccessibilityChecks()
  }

  @Test
  fun connectionDetailsInTheSettings() {
    composeRule.setContent { ServerInfoComposable(navController = navController, viewModel = settingsViewModel()) }

    composeRule.onRoot().tryPerformAccessibilityChecks()
  }

  @Test
  fun playbackSpeedSheet() {
    composeRule.setContent { PlaybackSpeedComposable(currentSpeed = 1.25f, onSpeedChange = {}, onDismissRequest = {}) }
    composeRule.waitForIdle()

    checkAllWindows()
  }

  @Test
  fun sleepTimerSheet() {
    composeRule.setContent {
      TimerComposable(currentOption = null, libraryType = LibraryType.LIBRARY, onOptionSelected = {}, onDismissRequest = {})
    }
    composeRule.waitForIdle()

    checkAllWindows()
  }

  @Test
  fun whatsNewWindow() {
    composeRule.setContent {
      WhatsNewDialog(
        entries = listOf(WhatsNewEntry("1", "15 décembre 2026", listOf("Chaque livre garde sa vitesse.", "Statistiques d'écoute."))),
        onDismiss = {},
      )
    }
    composeRule.waitForIdle()

    checkAllWindows()
  }

  @Test
  fun findServerWithSeveralServers() {
    showServerSearch(ServerFinderViewModel.State.Several(listOf("http://192.168.1.120:13378", "http://192.168.1.30:13378")), port = null)

    composeRule.onNodeWithTag("findServerButton").assertHasClickAction()
    composeRule.onRoot().tryPerformAccessibilityChecks()
  }

  @Test
  fun findServerAskingForThePort() {
    showServerSearch(ServerFinderViewModel.State.NotFound(), port = "")

    composeRule.onNodeWithTag("findServerPort").assertHasClickAction()
    composeRule.onRoot().tryPerformAccessibilityChecks()
  }

  private fun showServerSearch(
    state: ServerFinderViewModel.State,
    port: String?,
  ) = composeRule.setContent {
    FindServerContent(state = state, port = port, onPortTyped = {}, onPortConfirmed = {}, onSearch = {}, onChoose = {})
  }
}
