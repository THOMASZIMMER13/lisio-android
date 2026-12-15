package org.grakovne.lissen.common.update

import android.content.Context
import androidx.annotation.Keep
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Types
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.grakovne.lissen.common.moshi
import timber.log.Timber
import javax.inject.Inject

/** One update's notes: an id (its date), a title to read, and what changed. */
@Keep
@JsonClass(generateAdapter = true)
data class WhatsNewEntry(
  val id: String,
  val title: String,
  val items: List<String>,
)

/**
 * The notes to show at launch: those newer than the last ones seen ([entries] come newest
 * first). Nothing on a fresh install (the user has seen nothing "new" yet), nor once the newest
 * is seen. A user updating from a version without this window sees the newest notes only.
 */
internal fun unseenEntries(
  entries: List<WhatsNewEntry>,
  seenId: String?,
  freshInstall: Boolean,
): List<WhatsNewEntry> {
  if (freshInstall || entries.isEmpty()) return emptyList()
  if (seenId == null) return entries.take(1)
  val seenIndex = entries.indexOfFirst { it.id == seenId }
  return when {
    seenIndex < 0 -> entries.take(1)
    else -> entries.take(seenIndex)
  }
}

/**
 * "What's new": the notes shipped with the app (assets/whats_new.json), shown once after an
 * update, and on demand from the update settings.
 */
@HiltViewModel
class WhatsNewViewModel
  @Inject
  constructor(
    @param:ApplicationContext private val context: Context,
  ) : ViewModel() {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    val entries: List<WhatsNewEntry> = load()

    private val _shown =
      MutableStateFlow(
        unseenEntries(entries, prefs.getString(SEEN_KEY, null), freshInstall()).also { if (freshInstall()) markSeen() },
      )

    /** The notes to show now (empty: no window). */
    val shown: StateFlow<List<WhatsNewEntry>> = _shown.asStateFlow()

    /** "What's new" asked from the settings: every update's notes. */
    fun showAll() {
      _shown.value = entries
    }

    fun dismiss() {
      markSeen()
      _shown.value = emptyList()
    }

    private fun markSeen() {
      entries.firstOrNull()?.let { newest -> prefs.edit { putString(SEEN_KEY, newest.id) } }
    }

    // installed and never updated since: no notes on the very first launch
    private fun freshInstall(): Boolean =
      runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.firstInstallTime == info.lastUpdateTime
      }.getOrDefault(false)

    private fun load(): List<WhatsNewEntry> =
      runCatching {
        val type = Types.newParameterizedType(List::class.java, WhatsNewEntry::class.java)
        val json =
          context.assets
            .open(ASSET)
            .bufferedReader()
            .use { it.readText() }
        moshi.adapter<List<WhatsNewEntry>>(type).fromJson(json).orEmpty()
      }.onFailure { Timber.w(it, "What's new notes not read") }
        .getOrDefault(emptyList())

    private companion object {
      const val ASSET = "whats_new.json"
      const val PREFS = "lisio_whats_new"
      const val SEEN_KEY = "seen_id"
    }
  }
