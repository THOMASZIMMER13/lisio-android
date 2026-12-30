package org.grakovne.lissen.server

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.media3.common.util.UnstableApi
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.grakovne.lissen.channel.common.OperationResult
import org.grakovne.lissen.content.LissenMediaProvider
import org.grakovne.lissen.persistence.preferences.LibraryPreferences
import org.grakovne.lissen.persistence.preferences.ListeningPreferences
import org.grakovne.lissen.persistence.preferences.PreferencesReset
import org.grakovne.lissen.playback.MediaRepository
import org.grakovne.lissen.ui.PlaybackGraphTeardown
import org.grakovne.lissen.ui.activity.AppActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import javax.inject.Inject

/** The player's screen when a book of a series ends, against the server of [RealServerTest]. */
@OptIn(ExperimentalTestApi::class)
@UnstableApi
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class NextInSeriesScreenTest {
  @get:Rule(order = 0)
  val hiltRule = HiltAndroidRule(this)

  @Inject lateinit var preferencesReset: PreferencesReset

  @Inject lateinit var libraryPreferences: LibraryPreferences

  @Inject lateinit var listeningPreferences: ListeningPreferences

  @Inject lateinit var mediaProvider: LissenMediaProvider

  @Inject lateinit var mediaRepository: MediaRepository

  @Inject lateinit var playbackTeardown: PlaybackGraphTeardown

  private val host = InstrumentationRegistry.getArguments().getString("absHost").orEmpty()

  // signed in, with "Aube" a few seconds from its end, before the app opens
  @get:Rule(order = 1)
  val setupRule =
    object : ExternalResource() {
      override fun before() {
        assumeTrue("Needs a server: absHost", host.isNotEmpty())
        hiltRule.inject()
        preferencesReset.clearAll()
        listeningPreferences.saveNextInSeriesPlayed(false)

        runBlocking {
          mediaProvider.authorize(host, SERVER_USER, SERVER_PASSWORD)
          val library = checkNotNull(libraryPreferences.getPreferredLibrary()) { "not signed in" }
          val books = (mediaProvider.fetchBooks(library.id, 100, 0) as OperationResult.Success).data.items
          val ending = books.single { it.title == "Aube" }
          OtherDevice(host).listenTo(ending.id, at = 68.0, duration = 80.0)
          mediaRepository.preparePlayback(ending.id)
        }
      }

      override fun after() {
        if (host.isNotEmpty()) playbackTeardown.run()
      }
    }

  @get:Rule(order = 2)
  val composeRule = createAndroidComposeRule<AppActivity>()

  private fun openThePlayerAndPlay() {
    composeRule.waitUntilAtLeastOneExists(hasTestTag("miniPlayer"), TIMEOUT_MS)
    composeRule.onNodeWithTag("miniPlayer").performClick()
    composeRule.waitUntilAtLeastOneExists(hasTestTag("playerScreen"), TIMEOUT_MS)
    composeRule.runOnUiThread { mediaRepository.togglePlayPause() }
  }

  private fun awaitZenith() =
    composeRule.waitUntil(TIMEOUT_MS) { mediaRepository.playingBook.value?.title == "Zenith" && mediaRepository.isPlaying.value }

  @Test
  fun theScreenFollowsTheNextBook() {
    listeningPreferences.saveNextInSeriesPlayed(true)
    openThePlayerAndPlay()
    awaitZenith()
    composeRule.waitUntilAtLeastOneExists(hasText("Zenith"), TIMEOUT_MS)

    // opened again (a rotation), the screen must not go back to the book that ended
    composeRule.activityRule.scenario.recreate()
    composeRule.waitUntilAtLeastOneExists(hasTestTag("playerScreen"), TIMEOUT_MS)
    Thread.sleep(3_000L)

    assertEquals("Zenith", mediaRepository.playingBook.value?.title)
    assertTrue("still playing", mediaRepository.isPlaying.value)
  }

  @Test
  fun theButtonPlaysTheNextBook() {
    openThePlayerAndPlay()

    val button = hasText("Play the next book: Zenith")
    composeRule.waitUntilAtLeastOneExists(button, TIMEOUT_MS)
    composeRule.onNode(button).performClick()

    awaitZenith()
  }

  private companion object {
    const val TIMEOUT_MS = 45_000L
  }
}
