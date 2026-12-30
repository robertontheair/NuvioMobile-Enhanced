package com.nuvio.app.totaleclipse

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TotalEclipseProviderTitlesTest {
    @Test
    fun on_demand_replays_and_live_events_count_as_the_provider() {
        assertTrue(isIptvProviderTitle("vod", "live", "http://host/anything"))
        assertTrue(isIptvProviderTitle("live", "live", null))
        assertTrue(isIptvProviderTitle("events", "live", "https://host/x.m3u8"))
    }

    @Test
    fun provider_links_from_an_add_on_count_as_the_provider() {
        assertTrue(isIptvProviderTitle("movie", "movie", "http://host:8080/movie/user/pass/123.mkv"))
        assertTrue(isIptvProviderTitle("series", "series", "https://host/series/user/pass/9.mp4"))
        assertTrue(isIptvProviderTitle("series", "series", "https://host/timeshift/user/pass/60/2026-12-30:10-00/5.ts"))
    }

    @Test
    fun ordinary_movie_and_show_links_keep_the_background_pictures() {
        assertFalse(isIptvProviderTitle("movie", "movie", "https://cdn.example/dl/abc/Avatar.2009.1080p.mkv"))
        assertFalse(isIptvProviderTitle("series", "series", "https://addon.example/playback/series/tt0094540"))
        assertFalse(isIptvProviderTitle("movie", "movie", "https://addon.example/movie/tt0499549.mkv"))
        assertFalse(isIptvProviderTitle("movie", "movie", null))
    }
}
