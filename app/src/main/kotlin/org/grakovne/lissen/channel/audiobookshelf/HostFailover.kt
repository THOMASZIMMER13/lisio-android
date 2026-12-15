package org.grakovne.lissen.channel.audiobookshelf

import androidx.annotation.Keep
import com.squareup.moshi.JsonClass

/** Audiobookshelf's public /status (no token): enough to know it is an Audiobookshelf, and which version. */
@Keep
@JsonClass(generateAdapter = true)
data class ServerStatus(
  val app: String? = null,
  val serverVersion: String? = null,
)

internal fun normalizeAddress(url: String): String = url.trim().trimEnd('/')

/**
 * The addresses to try once [current] does not answer, in order: the main address, then the
 * local addresses the user saved (whatever the Wi-Fi), each once, the failing one left out.
 */
internal fun failoverCandidates(
  current: String?,
  external: String,
  locals: List<String>,
): List<String> {
  val failing = current?.let(::normalizeAddress)
  return (listOf(external) + locals)
    .map(::normalizeAddress)
    .filter { it.isNotBlank() }
    .distinct()
    .filterNot { it == failing }
}

/**
 * Whether [candidate] is the user's server: an Audiobookshelf, of the same version as the main
 * address when that is known. Checked before any request carrying the token goes there.
 */
internal fun sameServer(
  candidate: ServerStatus?,
  reference: ServerStatus?,
): Boolean {
  if (candidate == null || candidate.app.equals(AUDIOBOOKSHELF, ignoreCase = true).not()) return false
  val expected = reference?.serverVersion ?: return true
  return candidate.serverVersion == expected
}

private const val AUDIOBOOKSHELF = "audiobookshelf"

/**
 * Among [candidates] (in order of preference, as [failoverCandidates] gives them), the first
 * whose /status answered in [statuses] and is the user's server; null when none is. The
 * addresses are asked at the same time, so the choice waits for one probe, not one per address.
 */
internal fun firstSameServer(
  candidates: List<String>,
  statuses: Map<String, ServerStatus?>,
  reference: ServerStatus?,
): String? = candidates.firstOrNull { sameServer(statuses[it], reference) }

/**
 * The address to use once every known address has been asked at the same time ([statuses]).
 * With [preferLocal] (a check at launch or on a new network, off mobile data): a local address
 * that answers and is the user's server comes first, faster and working without Internet;
 * no Wi-Fi name (and so no location permission) is needed to know the phone is at home.
 * Otherwise, or when no local one answers: [current] if it answers, else the first other
 * address that is the same server. Null when none answers.
 */
internal fun chooseAddress(
  current: String?,
  external: String,
  locals: List<String>,
  statuses: Map<String, ServerStatus?>,
  reference: ServerStatus?,
  preferLocal: Boolean,
): String? {
  val currentKey = current?.let(::normalizeAddress)
  if (preferLocal) {
    firstSameServer(locals.map(::normalizeAddress).distinct(), statuses, reference)?.let { return it }
  }
  if (currentKey != null && statuses[currentKey] != null) return currentKey
  return firstSameServer(failoverCandidates(currentKey, external, locals), statuses, reference)
}
