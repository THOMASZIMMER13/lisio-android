package org.grakovne.lissen.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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

    // what is typed when the usual ports gave nothing, null while it is not asked
    private val _port = MutableStateFlow<String?>(null)
    val port: StateFlow<String?> = _port.asStateFlow()

    private var searchJob: Job? = null

    fun search() {
      if (_state.value == State.Searching) return
      Timber.d("User action: search for the server on the local network")
      _port.value = null
      launchSearch(port = null)
    }

    /**
     * Each digit restarts a short wait, then the port is searched: nothing to confirm. The search
     * is not announced, only its result, so that it never talks over the typing.
     */
    fun onPortTyped(text: String) {
      val digits = text.filter { it in '0'..'9' }.take(MAX_PORT_DIGITS)
      if (digits == _port.value) return
      _port.value = digits

      searchJob?.cancel()
      if (digits.length >= MIN_PORT_DIGITS) launchSearch(port = digits.toInt(), wait = TYPING_PAUSE, announced = false)
    }

    /** The keyboard's Search key. */
    fun searchPort() {
      val port = _port.value?.toIntOrNull() ?: return
      launchSearch(port)
    }

    private fun launchSearch(
      port: Int?,
      wait: Long = 0,
      announced: Boolean = true,
    ) {
      searchJob?.cancel()
      if (announced) _state.value = State.Searching

      searchJob =
        viewModelScope.launch {
          delay(wait)
          when {
            port != null && port !in VALID_PORTS -> {
              _state.value = State.NotFound(port)
            }

            else -> {
              when (val result = finder.find(port)) {
                ServerSearch.NoLocalNetwork -> _state.value = State.NoLocalNetwork
                is ServerSearch.Done -> onFound(result.addresses, port)
              }
            }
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

    private fun onFound(
      addresses: List<String>,
      port: Int?,
    ) {
      when (addresses.size) {
        0 -> {
          _state.value = State.NotFound(port)
          if (_port.value == null) _port.value = ""
        }

        1 -> {
          choose(addresses.single())
        }

        else -> {
          _state.value = State.Several(addresses)
        }
      }
    }

    sealed interface State {
      data object Idle : State

      data object Searching : State

      data object NoLocalNetwork : State

      data object PermissionDenied : State

      /** Nothing on [port], or on the usual ports when it is null. */
      data class NotFound(
        val port: Int? = null,
      ) : State

      data class Several(
        val addresses: List<String>,
      ) : State

      data class Filled(
        val address: String,
      ) : State
    }

    private companion object {
      const val MIN_PORT_DIGITS = 2
      const val MAX_PORT_DIGITS = 5
      const val TYPING_PAUSE = 1_200L
      val VALID_PORTS = 1..65535
    }
  }
