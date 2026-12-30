package org.grakovne.lissen.server

import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.grakovne.lissen.channel.common.OperationError
import org.grakovne.lissen.channel.common.OperationResult
import org.grakovne.lissen.content.LissenMediaProvider
import org.grakovne.lissen.domain.Book
import org.grakovne.lissen.domain.ChaptersTimerOption
import org.grakovne.lissen.persistence.preferences.LibraryPreferences
import org.grakovne.lissen.persistence.preferences.ListeningPreferences
import org.grakovne.lissen.persistence.preferences.PlaybackPreferences
import org.grakovne.lissen.persistence.preferences.PreferencesReset
import org.grakovne.lissen.persistence.preferences.SessionPreferences
import org.grakovne.lissen.playback.CatchUpPlayer
import org.grakovne.lissen.playback.MediaRepository
import org.grakovne.lissen.playback.SkipSilence
import org.grakovne.lissen.playback.autoskip.AutoSkipConfiguration
import org.grakovne.lissen.playback.autoskip.AutoSkipPreferences
import org.grakovne.lissen.playback.autoskip.AutoSkipService
import org.grakovne.lissen.playback.night.NightTimerSettings
import org.grakovne.lissen.ui.PlaybackGraphTeardown
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject

/**
 * Lisio against a real Audiobookshelf server with generated books (tools/ci/abs-server.sh,
 * fork_server.yml): signing in, tokens, positions, and what playback does by itself. Another
 * device is played by plain requests. Skipped everywhere else: it needs the "absHost" argument.
 *
 * "Aube" and "Zenith" (a series): 4 chapters of 20 s. "Longue route": 10 chapters of 60 s.
 */
@UnstableApi
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class RealServerTest {
  @get:Rule(order = 0)
  val hiltRule = HiltAndroidRule(this)

  @Inject lateinit var preferencesReset: PreferencesReset

  @Inject lateinit var session: SessionPreferences

  @Inject lateinit var libraryPreferences: LibraryPreferences

  @Inject lateinit var listeningPreferences: ListeningPreferences

  @Inject lateinit var playbackPreferences: PlaybackPreferences

  @Inject lateinit var autoSkipPreferences: AutoSkipPreferences

  @Inject lateinit var mediaProvider: LissenMediaProvider

  @Inject lateinit var mediaRepository: MediaRepository

  @Inject lateinit var player: ExoPlayer

  // started by the application, which the tests replace
  @Inject lateinit var autoSkipService: AutoSkipService

  @Inject lateinit var skipSilence: SkipSilence

  @Inject lateinit var playbackTeardown: PlaybackGraphTeardown

  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val arguments = InstrumentationRegistry.getArguments()
  private val host = arguments.getString("absHost").orEmpty()
  private val otherDevice by lazy { OtherDevice(host, USER, PASSWORD) }

  @get:Rule(order = 1)
  val setupRule =
    object : ExternalResource() {
      override fun before() {
        assumeTrue("Needs a server: absHost", host.isNotEmpty())
        hiltRule.inject()
        preferencesReset.clearAll()
        listeningPreferences.saveNextInSeriesPlayed(false)
        listeningPreferences.saveSilenceSkipped(false)
        listeningPreferences.saveNightTimer(NightTimerSettings())
        playbackPreferences.saveDefaultTimerOption(null)
        onMain {
          autoSkipService.onCreate()
          skipSilence.onCreate()
        }
      }

      override fun after() {
        if (host.isNotEmpty()) playbackTeardown.run()
      }
    }

  // --- tokens

  @Test
  fun signingInReadsTheLibrary() {
    signIn()

    assertNotNull("an access token", session.getAccessToken())
    assertNotNull("a refresh token", session.getRefreshToken())
    assertEquals(30, books().size)
  }

  @Test
  fun anExpiredAccessTokenIsRenewed() {
    signIn()
    val first = session.getAccessToken()
    // 40 s on this server
    Thread.sleep(45_000L)

    assertEquals(30, books().size)
    assertNotEquals("the token was renewed", first, session.getAccessToken())
  }

  @Test
  fun aSessionOpenedOnVersion2GoesOn() {
    val oldRefresh = arguments.getString("oldRefreshToken").orEmpty()
    assumeTrue("Needs the tokens of the server before its update", oldRefresh.isNotEmpty())

    session.saveHost(host)
    session.saveUsername(USER)
    session.saveToken(arguments.getString("oldToken").orEmpty())
    session.saveAccessToken(arguments.getString("oldAccessToken").orEmpty())
    session.saveRefreshToken(oldRefresh)

    val libraries = runBlocking { mediaProvider.fetchLibraries() }

    assertTrue("read with a session of version 2: $libraries", libraries is OperationResult.Success)
    assertNotEquals("its tokens were renewed", oldRefresh, session.getRefreshToken())
  }

  @Test
  fun thePermanentTokenOfVersion2IsRefusedWithoutBreakingAnything() {
    val oldToken = arguments.getString("oldToken").orEmpty()
    assumeTrue("Needs the tokens of the server before its update", oldToken.isNotEmpty())

    session.saveHost(host)
    session.saveUsername(USER)
    session.saveToken(oldToken)

    val libraries = runBlocking { mediaProvider.fetchLibraries() }

    assertEquals(OperationError.Unauthorized, (libraries as OperationResult.Error).code)
  }

  // --- positions

  @Test
  fun theHeadsetResumesWhereAnotherDeviceStopped() {
    signIn()
    val book = open("Longue route", at = 10.0)
    play()
    awaitUntil("playback") { mediaRepository.totalPosition.value > 13.0 }
    pause()
    Thread.sleep(5_000L)
    otherDevice.listenTo(book.id, at = 200.0, duration = 600.0)
    Thread.sleep(CatchUpPlayer.LONG_PAUSE_MS)

    pressPlayOnTheHeadset()

    awaitUntil("playback again") { mediaRepository.isPlaying.value && mediaRepository.totalPosition.value > 201.0 }
    assertTrue("resumed at ${position()}", position() in 201.0..215.0)
    assertEquals("in the right chapter", 3, onMain { player.currentMediaItemIndex })

    // and the server never got the old position back
    pause()
    Thread.sleep(3_000L)
    assertTrue("server at ${otherDevice.positionOf(book.id)}", otherDevice.positionOf(book.id) >= 200.0)
  }

  @Test
  fun aShortPauseResumesAtOnceWhereItWas() {
    signIn()
    val book = open("Longue route", at = 10.0)
    play()
    awaitUntil("playback") { mediaRepository.totalPosition.value > 13.0 }
    pause()
    Thread.sleep(3_000L)
    otherDevice.listenTo(book.id, at = 300.0, duration = 600.0)

    pressPlayOnTheHeadset()

    awaitUntil("playback again") { mediaRepository.isPlaying.value }
    assertTrue("resumed at ${position()}", position() < 60.0)
  }

  // --- timers

  @Test
  fun aTimerOfTwoChaptersStopsAtTheEndOfTheSecond() {
    signIn()
    open("Aube", at = 12.0)
    play()
    awaitUntil("playback") { mediaRepository.isPlaying.value }
    onMain { mediaRepository.updateTimer(ChaptersTimerOption(2)) }

    awaitUntil("the second chapter, still playing") { mediaRepository.isPlaying.value && position() > 21.0 }
    assertEquals("one chapter left", ChaptersTimerOption(1), mediaRepository.timerOption.value)

    awaitUntil("the stop") { mediaRepository.isPlaying.value.not() && position() > 38.0 }
    Thread.sleep(2_000L)
    assertFalse("still stopped", mediaRepository.isPlaying.value)
    assertTrue("stopped at ${position()}", position() in 39.0..41.0)
    assertNull("the timer is over", mediaRepository.timerOption.value)
  }

  @Test
  fun theNightTimerStartsByItselfAndACancelledOneStaysOff() {
    signIn()
    // the same hour at both ends: the whole day, whatever the time of the test
    listeningPreferences.saveNightTimer(NightTimerSettings(enabled = true, startMinute = 0, endMinute = 0, option = ChaptersTimerOption(3)))
    open("Longue route", at = 10.0)
    play()

    awaitUntil("the night timer") { mediaRepository.timerOption.value == ChaptersTimerOption(3) }

    onMain { mediaRepository.updateTimer(null) }
    pause()
    play()
    awaitUntil("playback again") { mediaRepository.isPlaying.value }
    Thread.sleep(2_000L)
    assertNull(mediaRepository.timerOption.value)
  }

  // --- what follows, what is skipped

  @Test
  fun theNextBookOfTheSeriesFollows() {
    signIn()
    listeningPreferences.saveNextInSeriesPlayed(true)
    val next = book("Zenith")
    open("Aube", at = 70.0)
    play()

    awaitUntil("the next book") { mediaRepository.playingBook.value?.id == next.id && mediaRepository.isPlaying.value }
    assertEquals(
      next.id,
      mediaRepository.followedBy.value
        ?.next
        ?.id,
    )
  }

  @Test
  fun withoutTheSettingTheNextBookIsOnlyOffered() {
    signIn()
    val next = book("Zenith")
    val ending = open("Aube", at = 70.0)
    play()

    awaitUntil("the offer") { mediaRepository.nextInSeries.value?.id == next.id }
    Thread.sleep(3_000L)
    assertEquals(ending.id, mediaRepository.playingBook.value?.id)
    assertFalse(mediaRepository.isPlaying.value)
  }

  @Test
  fun aSleepTimerInTheLastChapterKeepsTheNextBookFromStarting() {
    signIn()
    listeningPreferences.saveNextInSeriesPlayed(true)
    val ending = open("Aube", at = 66.0)
    play()
    awaitUntil("playback") { mediaRepository.isPlaying.value }
    onMain { mediaRepository.updateTimer(ChaptersTimerOption(1)) }

    awaitUntil("the end") { mediaRepository.isPlaying.value.not() && position() > 78.0 }
    Thread.sleep(8_000L)
    assertEquals(ending.id, mediaRepository.playingBook.value?.id)
    assertFalse(mediaRepository.isPlaying.value)
  }

  @Test
  fun theStartAndTheEndOfTheChaptersAreSkipped() {
    signIn()
    open("Aube", at = 10.0, autoSkip = AutoSkipConfiguration(introSeconds = 5, outroSeconds = 5))
    play()

    // out of the first chapter at 15 s, into the second at 25 s
    val seen = mutableListOf<Double>()
    awaitUntil("the second chapter") {
      seen += position()
      position() > 27.0
    }
    val skipped = seen.filter { it > 16.5 && it < 24.5 }
    assertTrue("heard inside what is skipped: $skipped", skipped.isEmpty())
  }

  @Test
  fun aTimerStopsWhereTheSkippedEndBeginsAndPlayMovesOn() {
    signIn()
    open("Aube", at = 8.0, autoSkip = AutoSkipConfiguration(introSeconds = 5, outroSeconds = 5))
    play()
    awaitUntil("playback") { mediaRepository.isPlaying.value }
    onMain { mediaRepository.updateTimer(ChaptersTimerOption(1)) }

    awaitUntil("the stop") { mediaRepository.isPlaying.value.not() && position() > 14.0 }
    assertTrue("stopped at ${position()}", position() in 14.5..17.0)

    play()
    awaitUntil("the next chapter") { mediaRepository.isPlaying.value && position() > 25.0 }
    assertTrue("went on at ${position()}", position() < 30.0)
  }

  @Test
  fun silencesAreSkippedAsSoonAsTheSettingChanges() {
    signIn()
    assertFalse(onMain { player.skipSilenceEnabled })
    listeningPreferences.saveSilenceSkipped(true)
    awaitUntil("the player to skip silences") { player.skipSilenceEnabled }
  }

  // --- helpers

  private fun signIn() {
    val result = runBlocking { mediaProvider.authorize(host, USER, PASSWORD) }
    assertTrue("signed in: $result", result is OperationResult.Success)
  }

  private fun books(): List<Book> =
    runBlocking {
      val library = checkNotNull(libraryPreferences.getPreferredLibrary()) { "no library" }
      when (val result = mediaProvider.fetchBooks(library.id, pageSize = 100, pageNumber = 0)) {
        is OperationResult.Success -> result.data.items
        is OperationResult.Error -> error("Books: ${result.code}")
      }
    }

  private fun book(title: String): Book = books().single { it.title == title }

  /** Opens a book as if last listened to at [at], and waits for the player. */
  private fun open(
    title: String,
    at: Double,
    autoSkip: AutoSkipConfiguration = AutoSkipConfiguration.disabled,
  ): Book {
    val book = book(title)
    autoSkipPreferences.save(book.id, autoSkip)
    otherDevice.listenTo(book.id, at = at, duration = if (title == "Longue route") 600.0 else 80.0)
    onMain { mediaRepository.clearPlayingBook() }
    runBlocking { mediaRepository.preparePlayback(book.id) }
    awaitUntil("$title ready") { mediaRepository.isPlaybackReady.value && mediaRepository.playingBook.value?.id == book.id }
    return book
  }

  private fun play() = onMain { if (mediaRepository.isPlaying.value.not()) mediaRepository.togglePlayPause() }

  private fun pause() {
    onMain { if (mediaRepository.isPlaying.value) mediaRepository.togglePlayPause() }
    awaitUntil("the pause") { mediaRepository.isPlaying.value.not() }
  }

  private fun pressPlayOnTheHeadset() {
    val audio = instrumentation.targetContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))
    audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY))
  }

  private fun position(): Double = mediaRepository.totalPosition.value

  private fun <T> onMain(action: () -> T): T {
    var result: Result<T>? = null
    instrumentation.runOnMainSync { result = runCatching(action) }
    return checkNotNull(result).getOrThrow()
  }

  private fun awaitUntil(
    what: String,
    condition: () -> Boolean,
  ) {
    val deadline = System.currentTimeMillis() + TIMEOUT_MS
    while (onMain(condition).not()) {
      if (System.currentTimeMillis() > deadline) {
        val state =
          "book=${mediaRepository.playingBook.value?.title}, position=${position()}, playing=${mediaRepository.isPlaying.value}, " +
            "ready=${mediaRepository.isPlaybackReady.value}, timer=${mediaRepository.timerOption.value}"
        throw AssertionError("Waited too long for: $what ($state)")
      }
      Thread.sleep(100L)
    }
  }

  private companion object {
    const val USER = "lisio"
    const val PASSWORD = "lisio-test-server"
    const val TIMEOUT_MS = 60_000L
  }
}

/** The same account elsewhere: the web player, another phone. */
private class OtherDevice(
  private val host: String,
  private val user: String,
  private val password: String,
) {
  fun listenTo(
    bookId: String,
    at: Double,
    duration: Double,
  ) {
    request(
      "PATCH",
      "/api/me/progress/$bookId",
      JSONObject()
        .put("currentTime", at)
        .put("duration", duration)
        .put("progress", at / duration)
        .put("isFinished", false),
    )
  }

  fun positionOf(bookId: String): Double = JSONObject(request("GET", "/api/me/progress/$bookId", null)).getDouble("currentTime")

  private fun signIn(): String =
    JSONObject(
      send("POST", "/login", JSONObject().put("username", user).put("password", password), mapOf("x-return-tokens" to "true")),
    ).getJSONObject("user").getString("accessToken")

  private fun request(
    method: String,
    path: String,
    body: JSONObject?,
  ): String = send(method, path, body, mapOf("Authorization" to "Bearer ${signIn()}"))

  private fun send(
    method: String,
    path: String,
    body: JSONObject?,
    headers: Map<String, String>,
  ): String {
    val connection = URL(host + path).openConnection() as HttpURLConnection
    connection.requestMethod = method
    connection.setRequestProperty("Content-Type", "application/json")
    headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
    if (body != null) {
      connection.doOutput = true
      connection.outputStream.use { it.write(body.toString().toByteArray()) }
    }
    check(connection.responseCode in 200..299) { "$method $path: ${connection.responseCode}" }
    return connection.inputStream.bufferedReader().use { it.readText() }
  }
}
