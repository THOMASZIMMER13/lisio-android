package org.grakovne.lissen.viewmodel

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
  private lateinit var viewModel: ServerFinderViewModel

  @BeforeEach
  fun setup() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    viewModel = ServerFinderViewModel(finder)
  }

  @AfterEach
  fun teardown() = Dispatchers.resetMain()

  private fun found(vararg addresses: String) = coEvery { finder.find() } returns ServerSearch.Done(addresses.toList())

  @Test
  fun `nothing is searched before the button is used`() {
    assertEquals(State.Idle, viewModel.state.value)
    coVerify(exactly = 0) { finder.find() }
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
    assertEquals(State.NotFound, viewModel.state.value)

    coEvery { finder.find() } returns ServerSearch.NoLocalNetwork
    viewModel.search()
    assertEquals(State.NoLocalNetwork, viewModel.state.value)

    viewModel.onPermissionDenied()
    assertEquals(State.PermissionDenied, viewModel.state.value)
  }

  @Test
  fun `a second tap does not start a second search`() {
    val answer = CompletableDeferred<ServerSearch>()
    coEvery { finder.find() } coAnswers { answer.await() }

    viewModel.search()
    viewModel.search()
    assertEquals(State.Searching, viewModel.state.value)
    answer.complete(ServerSearch.Done(listOf(NAS)))

    coVerify(exactly = 1) { finder.find() }
    assertEquals(State.Filled(NAS), viewModel.state.value)
  }

  private companion object {
    const val NAS = "http://192.168.1.120:13378"
    const val PC = "http://192.168.1.30:13378"
  }
}
