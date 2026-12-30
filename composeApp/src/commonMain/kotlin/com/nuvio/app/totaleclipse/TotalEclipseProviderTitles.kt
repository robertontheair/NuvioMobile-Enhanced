package com.nuvio.app.totaleclipse

/** Xtream paths for movies, episodes and catch-up: /movie/user/password/123.mkv */
private val XtreamTitlePath = Regex("""^https?://[^/]+/(?:.+/)?(?:movie|series|timeshift)/[^/]+/[^/]+/.+""", RegexOption.IGNORE_CASE)

/**
 * True when a title streams from the IPTV provider (On Demand, a replay, or an add-on that hands out
 * the provider's own links). Providers limit how many streams a household may open at once, so the
 * player keeps to one connection for these. A link hidden behind a proxy can't be recognised.
 */
internal fun isIptvProviderTitle(contentType: String?, parentMetaType: String?, url: String?): Boolean =
    contentType.equals("vod", ignoreCase = true) ||
        contentType.equals("live", ignoreCase = true) ||
        parentMetaType.equals("live", ignoreCase = true) ||
        (url != null && XtreamTitlePath.containsMatchIn(url))
