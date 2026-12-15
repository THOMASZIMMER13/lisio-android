package org.grakovne.lissen.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.grakovne.lissen.domain.Book
import org.grakovne.lissen.domain.Library
import org.grakovne.lissen.domain.LibraryEntry
import org.grakovne.lissen.domain.TimerOption
import org.grakovne.lissen.ui.navigation.AppNavigationService
import org.grakovne.lissen.ui.screens.library.composables.BookComposable
import org.grakovne.lissen.ui.screens.library.composables.SeriesComposable
import org.grakovne.lissen.ui.screens.settings.advanced.SleepTimerSettingsScreenContent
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
}
