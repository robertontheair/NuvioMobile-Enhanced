package com.nuvio.app.totaleclipse

import com.nuvio.app.features.addons.RawHttpResponse
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.trakt.TraktExternalIds
import com.nuvio.app.features.trakt.TraktScrobbleItem
import com.nuvio.app.features.trakt.TraktScrobbleRepository
import com.nuvio.app.features.trakt.TraktWriteHttp
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** A finished title is kept for later whenever Trakt can't take it for a reason of the sign-in's. */
class TraktLostPlayTest {
    private val repository = TraktScrobbleRepository
    private val realHeaders = repository.authorizedHeaders
    private val realHttp = repository.http
    private val profile get() = ProfileRepository.activeProfileId
    private val key get() = "totaleclipse.trakt.outbox.$profile"

    @BeforeTest
    fun setUp() = HouseholdCloudStore.saveLocal(key, "[]")

    @AfterTest
    fun tearDown() {
        repository.authorizedHeaders = realHeaders
        repository.http = realHttp
        HouseholdCloudStore.saveLocal(key, "[]")
    }

    private fun answer(status: Int) {
        repository.authorizedHeaders = { emptyMap() }
        repository.http = TraktWriteHttp { _, url, _, _ -> RawHttpResponse(status, "", url, "", emptyMap()) }
    }

    private fun kept(imdb: String) = HouseholdCloudStore.loadLocal(key).orEmpty().contains("\"imdb\":\"$imdb\"")

    // Not scrobbleStop: the background time it asks iOS for needs a main loop, which tests lack.
    private suspend fun send(action: String, item: TraktScrobbleItem, percent: Float) =
        repository.sendScrobbleNow(profile, action, item, percent)

    private fun film(imdb: String) = TraktScrobbleItem.Movie("Film", 2009, TraktExternalIds(imdb = imdb))

    @Test
    fun `kept when the sign-in is refused`() = runTest {
        answer(401)
        send("stop", film("tt101"), 97f)
        assertEquals(true, kept("tt101"))
    }

    @Test
    fun `kept when the sign-in could not be renewed`() = runTest {
        repository.authorizedHeaders = { null }
        send("stop", film("tt102"), 97f)
        assertEquals(true, kept("tt102"))
    }

    @Test
    fun `an unfinished one or one Trakt took is not`() = runTest {
        answer(401)
        send("stop", film("tt103"), 40f)
        answer(201)
        send("stop", film("tt104"), 97f)
        assertEquals("[]", HouseholdCloudStore.loadLocal(key))
    }

    @Test
    fun `a pause says whether Trakt took it`() = runTest {
        answer(401)
        assertEquals(false, send("pause", film("tt105"), 40f))
        answer(201)
        assertEquals(true, send("pause", film("tt106"), 40f))
    }
}
