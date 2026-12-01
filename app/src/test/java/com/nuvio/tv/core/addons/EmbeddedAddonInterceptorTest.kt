package com.nuvio.tv.core.addons

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class EmbeddedAddonInterceptorTest {
    private val requests = mutableListOf<okhttp3.HttpUrl>()
    private fun client(): OkHttpClient {
        val upstream = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests.add(request.url)
            val payload = if (request.url.encodedPath.endsWith("/search/keyword"))
                """{"results":[{"id":456,"name":"time travel"}]}"""
            else """{"results":[{"id":123,"title":"Фильм","poster_path":"/test.jpg","release_date":"2026-01-01"},{"id":124,"adult":true,"title":"Hidden"}]}"""
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK")
                .body(payload.toResponseBody("application/json".toMediaType())).build()
        }.build()
        return OkHttpClient.Builder().addInterceptor(
            EmbeddedAddonInterceptor(upstream, "test-key", { LocalDate.of(2026, 12, 2) })
        ).build()
    }
    private fun get(client: OkHttpClient, url: String): JsonObject =
        client.newCall(Request.Builder().url(url).build()).execute().use {
            assertEquals(200, it.code)
            JsonParser.parseString(it.body!!.string()).asJsonObject
        }

    @Test fun manifestsAreLocalAndUnique() {
        val client = client()
        val manifests = EmbeddedAddonInterceptor.defaults.map { get(client, it + "/manifest.json") }
        assertEquals(4, manifests.map { it["id"].asString }.distinct().size)
        assertTrue(manifests.all { it.getAsJsonArray("catalogs").size() > 0 })
        assertTrue(requests.isEmpty())
    }

    @Test fun digitalReleaseWindowIsDynamicAndIdsAreCompatible() {
        val data = get(client(), EmbeddedAddonInterceptor.DISCOVERY + "/catalog/movie/digital.json")
        val url = requests.single()
        assertEquals("4|5|6", url.queryParameter("with_release_type"))
        assertEquals("2026-12-02", url.queryParameter("release_date.lte"))
        assertEquals("2026-09-03", url.queryParameter("release_date.gte"))
        assertEquals("ru-RU", url.queryParameter("language"))
        val metas = data.getAsJsonArray("metas")
        assertEquals("tmdb:123", metas[0].asJsonObject["id"].asString)
        assertTrue(metas[1].isJsonNull)
    }

    @Test fun paginationAndSearchPreserveEncodedArguments() {
        val client = client()
        get(client, EmbeddedAddonInterceptor.DISCOVERY + "/catalog/movie/search/search=Tom%20%26%20Jerry&skip=20.json")
        assertEquals("Tom & Jerry", requests.single().queryParameter("query"))
        assertEquals("2", requests.single().queryParameter("page"))
    }

    @Test fun catalogResultsAreCached() {
        val client = client()
        repeat(2) { get(client, EmbeddedAddonInterceptor.DISCOVERY + "/catalog/movie/digital.json") }
        assertEquals(1, requests.size)
    }

    @Test fun thematicCollectionsResolveKeywordDynamically() {
        val data = get(client(), EmbeddedAddonInterceptor.COLLECTIONS + "/catalog/movie/theme-time-travel.json")
        assertEquals(2, requests.size)
        assertEquals("time travel", requests[0].queryParameter("query"))
        assertEquals("456", requests[1].queryParameter("with_keywords"))
        assertEquals("tmdb:123", data.getAsJsonArray("metas")[0].asJsonObject["id"].asString)
    }

    @Test fun previousYearUsesCurrentClock() {
        get(client(), EmbeddedAddonInterceptor.COLLECTIONS + "/catalog/movie/last-year.json")
        assertEquals("2025-01-01", requests.single().queryParameter("primary_release_date.gte"))
        assertEquals("2025-12-31", requests.single().queryParameter("primary_release_date.lte"))
    }

    @Test fun yearSelectionUsesRequestedYear() {
        get(client(), EmbeddedAddonInterceptor.COLLECTIONS + "/catalog/movie/by-year/genre=1999.json")
        assertEquals("1999-01-01", requests.single().queryParameter("primary_release_date.gte"))
        assertEquals("1999-12-31", requests.single().queryParameter("primary_release_date.lte"))
    }

    @Test fun recentEpisodeCatalogUsesRollingWeek() {
        get(client(), EmbeddedAddonInterceptor.DISCOVERY + "/catalog/series/recent-episodes.json")
        assertEquals("2026-11-25", requests.single().queryParameter("air_date.gte"))
        assertEquals("2026-12-02", requests.single().queryParameter("air_date.lte"))
    }

    @Test fun suggestedOrderLeavesExternalSlotsUnchanged() {
        val first = EmbeddedAddonInterceptor.preferredHomeOrder[0]
        val second = EmbeddedAddonInterceptor.preferredHomeOrder[1]
        assertEquals(listOf(first, "external", second),
            EmbeddedAddonInterceptor.suggestHomeOrder(listOf(second, "external", first)))
    }

    @Test fun unknownResourceNeverLeavesDevice() {
        client().newCall(Request.Builder().url(EmbeddedAddonInterceptor.DISCOVERY + "/unknown").build())
            .execute().use { assertEquals(404, it.code) }
        assertTrue(requests.isEmpty())
    }
}
