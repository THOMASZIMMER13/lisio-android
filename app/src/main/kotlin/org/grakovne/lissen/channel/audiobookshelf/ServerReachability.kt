package org.grakovne.lissen.channel.audiobookshelf

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * What the screens need to know of the server's address: whether the check made at launch (and
 * after a network change) is over, so their first request goes to an address that answers, and
 * when a check finds the server again, so a screen left offline reloads by itself.
 */
interface ServerReachability {
  /** Waits for the address check in progress, at most [timeoutMs] (no wait when there is none). */
  suspend fun awaitAddressChecked(timeoutMs: Long)

  /** Emits each time a check finds an address of the server that answers. */
  val serverReachable: Flow<Unit>

  companion object {
    /** No check at all (tests, and screens built without one). */
    val NONE: ServerReachability =
      object : ServerReachability {
        override suspend fun awaitAddressChecked(timeoutMs: Long) = Unit

        override val serverReachable: Flow<Unit> = emptyFlow()
      }
  }
}

@Module
@InstallIn(SingletonComponent::class)
interface ServerReachabilityModule {
  @Binds
  fun bindServerReachability(provider: AudiobookshelfHostProvider): ServerReachability
}
