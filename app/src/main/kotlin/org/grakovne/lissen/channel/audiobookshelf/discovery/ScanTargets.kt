package org.grakovne.lissen.channel.audiobookshelf.discovery

import java.net.Inet4Address
import java.net.InetAddress

/**
 * The other addresses of the phone's local network, in order, or none when [own] is not a private
 * address: a search never leaves the home network. A network larger than 1022 devices (rare at
 * home) is narrowed to the 254 addresses around the phone.
 */
internal fun scanTargets(
  own: InetAddress,
  prefixLength: Int,
): List<String> {
  if (own !is Inet4Address || own.isSiteLocalAddress.not()) return emptyList()
  // 31 and 32: a link to one other machine, or to none
  if (prefixLength !in 1..30) return emptyList()

  val size = 1 shl (32 - if (prefixLength < SMALLEST_PREFIX) NARROWED_PREFIX else prefixLength)
  val address = own.address.fold(0) { value, byte -> (value shl 8) or (byte.toInt() and 0xFF) }
  val network = address and (size - 1).inv()

  // without the first and the last one: the network itself and the broadcast address
  return (1..size - 2)
    .map { network + it }
    .filter { it != address }
    .map { value -> listOf(24, 16, 8, 0).joinToString(".") { ((value ushr it) and 0xFF).toString() } }
}

private const val SMALLEST_PREFIX = 22
private const val NARROWED_PREFIX = 24
