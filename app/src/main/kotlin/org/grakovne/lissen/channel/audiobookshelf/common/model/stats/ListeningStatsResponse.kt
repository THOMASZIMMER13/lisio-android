package org.grakovne.lissen.channel.audiobookshelf.common.model.stats

import androidx.annotation.Keep
import com.squareup.moshi.JsonClass

/**
 * Audiobookshelf's /api/me/listening-stats: seconds listened in all, today, per day
 * ("2026-12-15" to seconds) and per library item. Every field may be missing.
 */
@Keep
@JsonClass(generateAdapter = true)
data class ListeningStatsResponse(
  val totalTime: Double? = null,
  val today: Double? = null,
  val days: Map<String, Double>? = null,
  val items: Map<String, ListeningStatsItemResponse>? = null,
)

@Keep
@JsonClass(generateAdapter = true)
data class ListeningStatsItemResponse(
  val id: String? = null,
  val timeListening: Double? = null,
  val mediaMetadata: ListeningStatsMetadataResponse? = null,
)

@Keep
@JsonClass(generateAdapter = true)
data class ListeningStatsMetadataResponse(
  val title: String? = null,
  val authorName: String? = null,
)
