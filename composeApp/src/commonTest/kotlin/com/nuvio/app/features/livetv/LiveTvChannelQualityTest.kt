package com.nuvio.app.features.livetv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Total Eclipse (2026-12-03): channel picture sizes learned when played, badges and order. */
class LiveTvChannelQualityTest {
    private val q = LiveTvChannelQuality

    @Test
    fun labelThresholds() {
        assertNull(q.label(null))
        assertNull(q.label(0))
        assertEquals("4K", q.label(2160))
        assertEquals("4K", q.label(2000))
        assertEquals("1080p", q.label(1999))
        assertEquals("1080p", q.label(1080))
        assertEquals("1080p", q.label(1000))
        assertEquals("720p", q.label(999))
        assertEquals("720p", q.label(720))
        assertEquals("720p", q.label(700))
        assertEquals("SD", q.label(699))
        assertEquals("SD", q.label(480))
        assertEquals("SD", q.label(1))
    }

    @Test
    fun rankPutsUnknownBetween720pAndSd() {
        assertEquals(listOf(4, 3, 2, 1, 0), listOf(2160, 1080, 720, null, 480).map(q::rank))
    }

    @Test
    fun recordAndOverwrite() {
        var seen = q.recorded(emptyMap(), "ch:a", 720, 0L)!!
        assertEquals(720, seen["ch:a"]?.height)
        seen = q.recorded(seen, "ch:a", 1080, 10L)!!
        assertEquals(1080, seen["ch:a"]?.height, "the latest size wins")
        assertNull(q.recorded(seen, "ch:b", 0, 20L), "nothing for no size")
        assertNull(q.recorded(seen, "", 1080, 20L), "nothing for no key")
        assertNull(q.recorded(seen, "ch:a", 1080, 30L), "the same size within the hour isn't written again")
        assertNotNull(q.recorded(seen, "ch:a", 1080, 10L + 3_600_000L), "an hour later it is")
    }

    @Test
    fun keepsTheNewestUpToTheCap() {
        var seen = emptyMap<String, LiveTvChannelQuality.Seen>()
        for (i in 0 until q.CAP + 5) {
            seen = q.recorded(seen, "ch:$i", 1080, 1_000_000L + i)!!
        }
        assertEquals(q.CAP, seen.size)
        for (i in 0 until 5) assertNull(seen["ch:$i"], "the oldest go first")
        assertNotNull(seen["ch:5"])
        assertNotNull(seen["ch:${q.CAP + 4}"])
        // Seeing an old one again makes it new.
        seen = q.recorded(seen, "ch:5", 720, 2_000_000L)!!
        seen = q.recorded(seen, "ch:new", 720, 2_000_001L)!!
        assertEquals(720, seen["ch:5"]?.height)
        assertNull(seen["ch:6"])
    }

    @Test
    fun storeRoundTrips() {
        val seen = mapOf(
            "ch:abc" to LiveTvChannelQuality.Seen(1080, 123L),
            "ch:def:2" to LiveTvChannelQuality.Seen(480, 456L),
        )
        assertEquals(seen, q.parse(q.serialize(seen)))
        assertEquals(emptyMap(), q.parse(null))
        assertEquals(mapOf("ch:ok" to LiveTvChannelQuality.Seen(720, 1L)), q.parse("bad\nch:x\t0\t1\nch:ok\t720\t1"))
    }

    // Ordering --------------------------------------------------------------------------------

    private val nfl = liveTvSportsLeagues.first { it.id == "nfl" }

    private fun channel(id: String, name: String) = LiveTvChannel(id = id, name = name, streamUrl = "https://example.test/$id.ts")

    private fun game(broadcasts: List<String> = emptyList()) = LiveTvSportsEvent(
        id = "g",
        league = nfl,
        name = "Las Vegas Raiders at Cleveland Browns",
        startMillis = 2_000_000L,
        state = LiveTvSportsState.Live,
        statusDetail = "",
        competitors = listOf(
            LiveTvSportsCompetitor("Las Vegas Raiders", "Raiders", null, null, isHome = false, isWinner = false),
            LiveTvSportsCompetitor("Cleveland Browns", "Browns", null, null, isHome = true, isWinner = false),
        ),
        broadcasts = broadcasts,
    )

    private fun match(event: LiveTvSportsEvent, channels: List<LiveTvChannel>, heights: Map<String, Int>) =
        LiveTvSportsMatcher(channels, emptyMap()) { heights[it.id] }.match(listOf(event))[event.key].orEmpty().map { it.channel.id }

    @Test
    fun sharperChannelsFirstAmongEquals() {
        val channels = listOf(
            channel("a", "Raiders vs Browns A"),
            channel("b", "Raiders vs Browns B"),
            channel("c", "Raiders vs Browns C"),
            channel("d", "Raiders vs Browns D"),
            channel("e", "Raiders vs Browns E"),
        )
        val heights = mapOf("a" to 480, "b" to 720, "d" to 1080, "e" to 2160)
        assertEquals(listOf("e", "d", "b", "c", "a"), match(game(), channels, heights), "4K, 1080p, 720p, unknown, then SD")
        assertEquals(listOf("a", "b", "c", "d", "e"), match(game(), channels, emptyMap()), "nothing known: as before")
    }

    @Test
    fun betterMatchStillLeadsAndSameLabelKeepsItsOrder() {
        val event = game(broadcasts = listOf("NBC"))
        val channels = listOf(
            channel("hd", "NBC Sports BA"),
            channel("nbc", "NBC"),
            channel("near", "NBC Sports Philly"),
        )
        val heights = mapOf("hd" to 1080, "nbc" to 720, "near" to 1088)
        assertEquals(
            listOf("nbc", "hd", "near"),
            match(event, channels, heights),
            "the exact network first even at 720p; 1080 and 1088 are both 1080p, so shorter name first",
        )
    }
}
