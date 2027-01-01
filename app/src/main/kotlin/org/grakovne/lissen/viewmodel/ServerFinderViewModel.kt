package org.grakovne.lissen.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.grakovne.lissen.channel.audiobookshelf.discovery.LocalServerFinder
import org.grakovne.lissen.channel.audiobookshelf.discovery.ServerSearch
import timber.log.Timber
import javax.inject.Inject

/** The "Find my server" button: the search, then the address to write in the field. */
@HiltViewModel
class ServerFinderViewModel
  @Inject
  constructor(
    private val finder: LocalServerFinder,
  ) : ViewModel() {
    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    // given once: coming back to the screen never overwrites what was typed since
    private val _chosen = MutableStateFlow<String?>(null)
    val chosen: StateFlow<String?> = _chosen.asStateFlow()

    fun search() {
      if (_state.value == State.Searching) return
      Timber.d("User action: search for the server on the local network")
      _state.value = State.Searching

      viewModelScope.launch {
        when (val result = finder.find()) {
          ServerSearch.NoLocalNetwork -> _state.value = State.NoLocalNetwork
          is ServerSearch.Done -> onFound(result.addresses)
        }
      }
    }

    fun choose(address: String) {
      _chosen.value = address
      _state.value = State.Filled(address)
    }

    fun onChosenUsed() {
      _chosen.value = null
    }

    fun onPermissionDenied() {
      _state.value = State.PermissionDenied
    }

    private fun onFound(addresses: List<String>) {
      when (addresses.size) {
        0 -> _state.value = State.NotFound
        1 -> choose(addresses.single())
        else -> _state.value = State.Several(addresses)
      }
    }

    sealed interface State {
      data object Idle : State

      data object Searching : State

      data object NoLocalNetwork : State

      data object PermissionDenied : State

      data object NotFound : State

      data class Several(
        val addresses: List<String>,
      ) : State

      data class Filled(
        val address: String,
      ) : State
    }
  }
