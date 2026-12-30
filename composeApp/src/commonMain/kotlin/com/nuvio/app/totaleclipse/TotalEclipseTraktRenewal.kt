package com.nuvio.app.totaleclipse

import com.nuvio.app.core.logging.InAppLogger
import com.nuvio.app.features.trakt.TraktAuthRepository
import com.nuvio.app.features.trakt.TraktPlatformClock
import io.ktor.client.plugins.api.ClientPlugin
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.takeFrom
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Total Eclipse: Trakt can refuse a sign-in (401) well before its stated expiry. The app only
 * renewed one that had expired, so everything failed quietly until then (a TV held ten plays that
 * way for four days). As on the Apple TVs (HomeTV 96c8d409e): renew it once and send the request
 * again. When Trakt refuses the renewal too, TraktAuthRepository signs out and Settings says so.
 */
internal class TraktRefusedTokenRenewer(
    private val profileId: () -> Int,
    private val accessToken: () -> String?,
    private val now: () -> Long,
    private val renew: suspend (profileId: Int) -> Boolean,
) {
    private val mutex = Mutex()
    private val lastTries = HashMap<Int, Long>()
    private var replaced: Pair<String, String>? = null

    /**
     * The token to send again with, or null when there is none. Requests that failed together
     * share one renewal. A token that isn't the active profile's gets nothing, so a request
     * is never repeated on another profile's account.
     */
    suspend fun replacementFor(refused: String): String? = mutex.withLock {
        val current = accessToken()?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        replaced?.let { (old, new) -> if (old == refused) return new.takeIf { it == current } }
        if (current != refused) return null
        val profile = profileId()
        val at = now()
        if (lastTries[profile]?.let { at - it in 0 until RETRY_AFTER_MS } == true) return null
        lastTries[profile] = at
        val renewed = renew(profile) && profileId() == profile
        InAppLogger.warn(TAG, "Trakt refused the sign-in early; renewal ${if (renewed) "worked" else "failed"}")
        if (!renewed) return null
        accessToken()?.trim()?.takeIf { it.isNotEmpty() && it != refused }?.also { replaced = refused to it }
    }

    companion object {
        private const val TAG = "TotalEclipse/Trakt"
        const val RETRY_AFTER_MS = 10L * 60 * 1000
    }
}

internal object TotalEclipseTraktRenewal {
    private val renewer = TraktRefusedTokenRenewer(
        profileId = { TraktAuthRepository.loadedProfileId },
        accessToken = { TraktAuthRepository.loadedAccessToken },
        now = TraktPlatformClock::nowEpochMs,
        renew = { TraktAuthRepository.renewToken(it) },
    )

    /** For the add-on HTTP client, which every Trakt call uses. */
    val plugin = traktRenewalPlugin(renewer::replacementFor)
}

private const val BEARER = "Bearer "

internal fun traktRenewalPlugin(replacementFor: suspend (String) -> String?): ClientPlugin<Unit> =
    createClientPlugin("TotalEclipseTraktRenewal") {
        on(Send) { request ->
            val call = proceed(request)
            if (call.response.status != HttpStatusCode.Unauthorized || request.url.host != "api.trakt.tv") return@on call
            // The renewal itself carries no token, so it never lands here.
            val refused = request.headers[HttpHeaders.Authorization]
                ?.takeIf { it.startsWith(BEARER) }?.removePrefix(BEARER)?.trim() ?: return@on call
            val token = replacementFor(refused) ?: return@on call
            val again = HttpRequestBuilder().takeFrom(request)
            again.headers.remove(HttpHeaders.Authorization)
            again.headers.append(HttpHeaders.Authorization, BEARER + token)
            // As Ktor's own retry does: the second try ends, or is cancelled, with the first.
            val job = again.executionContext as CompletableJob
            request.executionContext.invokeOnCompletion { cause ->
                if (cause == null) job.complete() else job.completeExceptionally(cause)
            }
            proceed(again)
        }
    }
