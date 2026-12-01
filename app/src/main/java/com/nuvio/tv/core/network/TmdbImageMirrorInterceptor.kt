package com.nuvio.tv.core.network

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** Public artwork only. Never forwards API credentials or cookies to mirrors. */
class TmdbImageMirrorInterceptor(private val preferences: android.content.SharedPreferences) : Interceptor {
    private val unavailableUntil = ConcurrentHashMap<String, Long>()
    @Volatile private var lastWorkingHost: String? = null
    private val mirrors = listOf("imagetmdb.com", "nl.imagetmdb.com", "de.imagetmdb.com", "pl.imagetmdb.com")

    init {
        lastWorkingHost = preferences.getString("tmdb_img_mirror", null)
            ?.takeIf { it in mirrors || it == "image.tmdb.org" || it == "lampa.byskaz.ru" }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (original.method != "GET" || original.url.host != "image.tmdb.org" ||
            original.url.scheme != "https" || !original.url.encodedPath.startsWith("/t/p/") ||
            original.url.query != null || original.header("Authorization") != null ||
            original.header("Cookie") != null) return chain.proceed(original)

        var failure: IOException? = null
        val hosts = (listOfNotNull(lastWorkingHost, original.url.host) + mirrors + "lampa.byskaz.ru").distinct()
        for ((index, host) in hosts.withIndex()) {
            if (chain.call().isCanceled()) throw IOException("Canceled")
            if (index != hosts.lastIndex &&
                (unavailableUntil[host] ?: 0L) > System.nanoTime()) continue
            val request = if (host == original.url.host) original else original.newBuilder()
                .url(original.url.newBuilder().host(host).apply {
                    if (host == "lampa.byskaz.ru") encodedPath("/tmdb/img" + original.url.encodedPath)
                }.build())
                .removeHeader("Referer")
                .removeHeader("Authorization")
                .removeHeader("Cookie")
                .build()
            try {
                val response = chain.proceed(request)
                if (response.isSuccessful) {
                    if (lastWorkingHost != host) {
                        lastWorkingHost = host
                        preferences.edit().putString("tmdb_img_mirror", host).apply()
                    }
                    unavailableUntil.remove(host)
                    return response
                }
                if (response.code !in listOf(403, 429, 451, 500, 502, 503, 504) ||
                    index == hosts.lastIndex) return response
                response.close()
            } catch (e: IOException) {
                if (chain.call().isCanceled()) throw e
                failure = e
            }
            unavailableUntil[host] = System.nanoTime() + 60_000_000_000L
        }
        throw failure ?: IOException("TMDB artwork routes unavailable")
    }
}
