package org.grakovne.lissen.playback

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.receiveAsFlow
import org.grakovne.lissen.domain.TimerOption
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackEventBus
  @Inject
  constructor() {
    private val _events = MutableSharedFlow<PlaybackEvent>(replay = 1, extraBufferCapacity = 8)
    val events: SharedFlow<PlaybackEvent> = _events.asSharedFlow()

    private val _commands = Channel<PlaybackCommand>(Channel.BUFFERED)
    val commands: Flow<PlaybackCommand> = _commands.receiveAsFlow()

    fun emit(event: PlaybackEvent) {
      _events.tryEmit(event)
    }

    fun send(command: PlaybackCommand) {
      _commands.trySendBlocking(command)
    }
  }

sealed class PlaybackEvent {
  data object PlaybackReady : PlaybackEvent()

  data object TimerExpired : PlaybackEvent()

  data object TimerCancelled : PlaybackEvent()

  /** A chapter-end timer stopped counting because playback paused (a duration timer never does). */
  data object TimerPaused : PlaybackEvent()

  data class TimerTick(
    val remainingSeconds: Long,
  ) : PlaybackEvent()
}

sealed class PlaybackCommand {
  data object PreparePlayback : PlaybackCommand()

  data class SetTimer(
    val delay: Double,
    val option: TimerOption,
    // the last chapter of a chapter timer: the index of its player item
    val targetIndex: Int? = null,
  ) : PlaybackCommand()

  data object CancelTimer : PlaybackCommand()
}
