package org.grakovne.lissen.persistence.preferences

/**
 * The speeds chosen in the player, one per book, the most recent last. Setting a book's speed
 * moves it to the end; past [max] books, the oldest are forgotten (they go back to the default
 * speed of the settings).
 */
internal fun rememberBookSpeed(
  speeds: Map<String, Float>,
  bookId: String,
  speed: Float,
  max: Int = MAX_BOOK_SPEEDS,
): Map<String, Float> {
  val updated = LinkedHashMap(speeds)
  updated.remove(bookId)
  updated[bookId] = speed
  return updated.entries
    .toList()
    .takeLast(max)
    .associateTo(LinkedHashMap()) { it.key to it.value }
}

/** The speed a book plays at: its own when the player set one, else the default of the settings. */
internal fun speedFor(
  speeds: Map<String, Float>,
  bookId: String?,
  default: Float,
): Float = bookId?.let { speeds[it] } ?: default

internal const val MAX_BOOK_SPEEDS = 200
