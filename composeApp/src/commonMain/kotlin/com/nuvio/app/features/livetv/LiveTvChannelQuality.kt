package com.nuvio.app.features.livetv

import com.nuvio.app.core.logging.InAppLogger
import com.nuvio.app.totaleclipse.HouseholdCloudStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Clock

/**
 * Total Eclipse (2026-12-03, as on the Apple TVs): each Live TV channel's real picture height,
 * learned when it plays (the full player or a Multiview pane) and kept on this phone. Channel
 * names rarely say, so Sports shows what it has seen and puts the sharper channel first. Nothing
 * is probed: a channel nobody has played stays unknown. Device-local (not per profile, not
 * synced), keyed by the portable channel key ([LiveTvChannel.id]).
 */
internal object LiveTvChannelQuality {
    data class Seen(
        /** Decoded video height in pixels. */
        val height: Int,
        val atMillis: Long,
    )

    const val STORAGE_KEY = "totaleclipse.live.channelQuality.v1"

    /** The newest this many channels are kept. */
    const val CAP = 500

    /** The same height again within this long isn't written again. */
    private const val SAME_HEIGHT_QUIET_MILLIS = 60L * 60L * 1000L

    private val _heights = MutableStateFlow<Map<String, Int>>(emptyMap())

    /** Height by channel id, for the Sports cards and their order. */
    val heights: StateFlow<Map<String, Int>> = _heights.asStateFlow()

    private var seen: Map<String, Seen>? = null

    private fun loaded(): Map<String, Seen> = seen ?: run {
        val restored = parse(runCatching { HouseholdCloudStore.loadLocal(STORAGE_KEY) }.getOrNull())
        seen = restored
        _heights.value = restored.mapValues { it.value.height }
        restored
    }

    fun load() {
        loaded()
    }

    /** Once per play (and again when an adaptive stream steps up), from the player or a pane. */
    fun learn(key: String, height: Int, nowMillis: Long = Clock.System.now().toEpochMilliseconds()) {
        val next = recorded(loaded(), key, height, nowMillis) ?: return
        seen = next
        _heights.value = next.mapValues { it.value.height }
        runCatching { HouseholdCloudStore.saveLocal(STORAGE_KEY, serialize(next)) }
        InAppLogger.info("LiveTvQuality", "channel quality learned: $height lines")
    }

    // Pure ---------------------------------------------------------------------------------------

    /**
     * The store after seeing [key] at [height]: the latest size wins (a channel can change feed);
     * past [cap] the oldest go. Null when nothing changes (no key, no size, or the same size seen
     * within the hour).
     */
    fun recorded(
        seen: Map<String, Seen>,
        key: String,
        height: Int,
        atMillis: Long,
        cap: Int = CAP,
    ): Map<String, Seen>? {
        if (key.isBlank() || height <= 0) return null
        val previous = seen[key]
        if (previous != null && previous.height == height && atMillis - previous.atMillis < SAME_HEIGHT_QUIET_MILLIS) return null
        val next = seen + (key to Seen(height, atMillis))
        if (next.size <= cap) return next
        return next.entries.sortedByDescending { it.value.atMillis }.take(cap).associate { it.key to it.value }
    }

    /** "4K", "1080p", "720p" or "SD"; null when unknown. */
    fun label(height: Int?): String? {
        if (height == null || height <= 0) return null
        return when {
            height >= 2000 -> "4K"
            height >= 1000 -> "1080p"
            height >= 700 -> "720p"
            else -> "SD"
        }
    }

    /**
     * Sort rank, higher first: 4K, 1080p, 720p, then unknown (it may well be HD), then known SD
     * last. Grouped by label, so near sizes (1080 and 1088) keep their other order.
     */
    fun rank(height: Int?): Int = when (label(height)) {
        "4K" -> 4
        "1080p" -> 3
        "720p" -> 2
        null -> 1
        else -> 0
    }

    /** One "key\theight\tmillis" line per channel. */
    fun serialize(seen: Map<String, Seen>): String =
        seen.entries.joinToString("\n") { (key, value) -> "$key\t${value.height}\t${value.atMillis}" }

    fun parse(blob: String?): Map<String, Seen> {
        if (blob.isNullOrBlank()) return emptyMap()
        return blob.lineSequence().mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size != 3 || parts[0].isBlank()) return@mapNotNull null
            val height = parts[1].toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
            val at = parts[2].toLongOrNull() ?: return@mapNotNull null
            parts[0] to Seen(height, at)
        }.toMap()
    }
}
