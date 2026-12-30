package com.nuvio.app.totaleclipse

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TotalEclipseTraktRenewalTest {
    private var profile = 1
    private var token: String? = "old"
    private var time = 1_000_000L
    private var renewals = 0
    private var renewsTo: String? = "new"

    private val renewer = TraktRefusedTokenRenewer(
        profileId = { profile },
        accessToken = { token },
        now = { time },
        renew = {
            renewals += 1
            renewsTo?.also { token = it } != null
        },
    )
    private val requests = mutableListOf<HttpRequestData>()
    private val client = HttpClient(
        MockEngine { request ->
            requests += request
            val accepted = request.headers[HttpHeaders.Authorization] == "Bearer new"
            respond(if (accepted) "fine" else "no", if (accepted) HttpStatusCode.OK else HttpStatusCode.Unauthorized)
        },
    ) { install(traktRenewalPlugin(renewer::replacementFor)) }

    @Test
    fun `a refused request is sent again once with the renewed sign-in`() = runTest {
        val response = client.post("https://api.trakt.tv/scrobble/stop") {
            header(HttpHeaders.Authorization, "Bearer old")
            header("trakt-api-version", "2")
            setBody("play")
        }
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("fine", response.bodyAsText())
        assertEquals(listOf("Bearer old", "Bearer new"), requests.map { it.headers[HttpHeaders.Authorization] })
        assertEquals(listOf("play", "play"), requests.map { (it.body as TextContent).text })
        assertEquals("2", requests.last().headers["trakt-api-version"])
        assertEquals(1, renewals)
    }

    @Test
    fun `works for streamed answers too`() = runTest {
        val body = client.preparePost("https://api.trakt.tv/sync/history") {
            header(HttpHeaders.Authorization, "Bearer old")
            setBody("play")
        }.execute { it.bodyAsText() }
        assertEquals("fine", body)
    }

    @Test
    fun `requests refused together share one renewal`() = runTest {
        val statuses = List(4) {
            async { client.get("https://api.trakt.tv/sync/$it") { header(HttpHeaders.Authorization, "Bearer old") }.status }
        }.awaitAll()
        assertEquals(List(4) { HttpStatusCode.OK }, statuses)
        assertEquals(1, renewals)
    }

    @Test
    fun `other sites and requests without a sign-in are left alone`() = runTest {
        client.get("https://example.com/a") { header(HttpHeaders.Authorization, "Bearer old") }
        client.post("https://api.trakt.tv/oauth/token") { setBody("x") }
        assertEquals(2, requests.size)
        assertEquals(0, renewals)
    }

    @Test
    fun `a refused renewal is not repeated for ten minutes`() = runTest {
        renewsTo = null
        assertNull(renewer.replacementFor("old"))
        assertNull(renewer.replacementFor("old"))
        assertEquals(1, renewals)
        time += TraktRefusedTokenRenewer.RETRY_AFTER_MS
        renewsTo = "new"
        assertEquals("new", renewer.replacementFor("old"))
        assertEquals(2, renewals)
    }

    @Test
    fun `another profile's token gets nothing`() = runTest {
        profile = 2
        token = "other"
        assertNull(renewer.replacementFor("old"))
        assertEquals(0, renewals)
    }
}
