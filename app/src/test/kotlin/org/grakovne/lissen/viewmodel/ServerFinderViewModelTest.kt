package org.grakovne.lissen.viewmodel

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.grakovne.lissen.channel.audiobookshelf.discovery.LocalServerFinder
import org.grakovne.lissen.channel.audiobookshelf.discovery.ServerSearch
import org.grakovne.lissen.viewmodel.ServerFinderViewModel.State
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ServerFinderViewModelTest {
  private val finder = mockk<LocalServerFinder>()
  private val scheduler = TestCoroutineScheduler()
  private lateinit var viewModel: ServerFinderViewModel

  @BeforeEach
  fun setup() {
    Dispatchers.setMain(UnconfinedTestDispatcher(scheduler))
    viewModel = ServerFinderViewModel(finder)
  }

  @AfterEach
  fun teardown() = Dispatchers.resetMain()

  private fun found(vararg addresses: String) = coEvery { finder.find(any()) } returns ServerSearch.Done(addresses.toList())

  @Test
  fun `nothing is searched before the button is used`() {
    assertEquals(State.Idle, viewModel.state.value)
    coVerify(exactly = 0) { finder.find(any()) }
  }

  @Test
  fun `the only server fills the address, once`() {
    found(NAS)
    viewModel.search()

    assertEquals(State.Filled(NAS), viewModel.state.value)
    assertEquals(NAS, viewModel.chosen.value)

    viewModel.onChosenUsed()
    assertNull(viewModel.chosen.value)
    assertEquals(State.Filled(NAS), viewModel.state.value)
  }

  @Test
  fun `several servers wait for a choice`() {
    found(NAS, PC)
    viewModel.search()

    assertEquals(State.Several(listOf(NAS, PC)), viewModel.state.value)
    assertNull(viewModel.chosen.value)

    viewModel.choose(PC)
    assertEquals(PC, viewModel.chosen.value)
    assertEquals(State.Filled(PC), viewModel.state.value)
  }

  @Test
  fun `no server, no network, no permission are told apart`() {
    found()
    viewModel.search()
    assertEquals(State.NotFound(), viewModel.state.value)

    coEvery { finder.find(any()) } returns ServerSearch.NoLocalNetwork
    viewModel.search()
    assertEquals(State.NoLocalNetwork, viewModel.state.value)

    viewModel.onPermissionDenied()
    assertEquals(State.PermissionDenied, viewModel.state.value)
  }

  @Test
  fun `a second tap does not start a second search`() {
    val answer = CompletableDeferred<ServerSearch>()
    coEvery { finder.find(any()) } coAnswers { answer.await() }

    viewModel.search()
    viewModel.search()
    assertEquals(State.Searching, viewModel.state.value)
    answer.complete(ServerSearch.Done(listOf(NAS)))

    coVerify(exactly = 1) { finder.find(any()) }
    assertEquals(State.Filled(NAS), viewModel.state.value)
  }

  @Test
  fun `the port is asked only when the usual ones gave nothing`() {
    assertNull(viewModel.port.value)

    found()
    viewModel.search()
    assertEquals("", viewModel.port.value)

    found(NAS)
    viewModel.search()
    assertNull(viewModel.port.value)
  }

  @Test
  fun `the typed port is searched by itself after a pause, and fills the address`() {
    found()
    viewModel.search()
    coEvery { finder.find(8080) } returns ServerSearch.Done(listOf(OTHER_PORT))

    "8080".indices.forEach { viewModel.onPortTyped("8080".take(it + 1)) }
    coVerify(exactly = 0) { finder.find(8080) }
    scheduler.advanceUntilIdle()

    coVerify(exactly = 1) { finder.find(8080) }
    coVerify(exactly = 0) { finder.find(80) }
    assertEquals(State.Filled(OTHER_PORT), viewModel.state.value)
    assertEquals(OTHER_PORT, viewModel.chosen.value)
    assertEquals("8080", viewModel.port.value)
  }

  @Test
  fun `the search of a typed port is silent until its result`() {
    found()
    viewModel.search()
    viewModel.onPortTyped("8080")

    assertEquals(State.NotFound(), viewModel.state.value)
    scheduler.advanceUntilIdle()
    assertEquals(State.NotFound(8080), viewModel.state.value)
  }

  @Test
  fun `only digits are kept, and an impossible port is not searched`() {
    found()
    viewModel.search()
    viewModel.onPortTyped(":99 999 9")
    scheduler.advanceUntilIdle()

    assertEquals("99999", viewModel.port.value)
    assertEquals(State.NotFound(99999), viewModel.state.value)
    coVerify(exactly = 0) { finder.find(99999) }
  }

  private companion object {
    const val OTHER_PORT = "http://192.168.1.120:8080"

    const val NAS = "http://192.168.1.120:13378"
    const val PC = "http://192.168.1.30:13378"
  }
}
