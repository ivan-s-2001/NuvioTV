package com.nuvio.tv.core.network

import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/** A configured gateway must supply its own upstream TMDB credentials. */
class TmdbApiMirrorInterceptor(private val gateways: List<HttpUrl>, private val preferences: android.content.SharedPreferences) : Interceptor {
    @Volatile private var preferred: HttpUrl? = null
    private val cooldown = java.util.concurrent.ConcurrentHashMap<HttpUrl, Long>()
    private val direct = okhttp3.HttpUrl.Builder().scheme("https").host("api.themoviedb.org").addPathSegment("3").addPathSegment("").build()

    init {
        preferred = (listOf(direct) + gateways).firstOrNull {
            it.toString() == preferences.getString("tmdb_api_mirror", null)
        }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (gateways.isEmpty() ||
            request.method != "GET" || request.url.host != "api.themoviedb.org" ||
            !request.url.encodedPath.startsWith("/3/")) return chain.proceed(request)

        // Never proxy account/session operations or arbitrary query credentials.
        val path = request.url.pathSegments.drop(1)
        if (path.firstOrNull() !in setOf("movie", "tv", "person", "search", "discover",
                "trending", "genre", "configuration", "find", "collection", "network", "company") ||
            request.url.queryParameterNames.any {
                it.lowercase() in setOf("session_id", "guest_session_id", "access_token", "request_token")
            }) return chain.proceed(request)

        val routes = (listOfNotNull(preferred, direct) + gateways).distinct()
        val now = System.nanoTime()
        val ready = routes.filter { (cooldown[it] ?: 0L) <= now }.ifEmpty { routes.take(1) }
        var failure: IOException? = null
        for ((index, base) in ready.withIndex()) {
            if (chain.call().isCanceled()) throw IOException("Canceled")
            if (!base.isHttps || base.username.isNotEmpty() || base.password.isNotEmpty() || base.query != null) continue
            val outgoing = if (base == direct) request else {
                val url = base.newBuilder().apply {
                    path.forEach { addPathSegment(it) }
                    for (name in request.url.queryParameterNames) {
                        if (name.lowercase() in setOf("api_key", "email")) continue
                        request.url.queryParameterValues(name).forEach { addQueryParameter(name, it) }
                    }
                }.build()
                okhttp3.Request.Builder().url(url).header("Accept", "application/json").get().build()
            }
            try {
                val response = chain.proceed(outgoing)
                if (response.isSuccessful && (base == direct ||
                        response.header("Content-Type")?.contains("json", ignoreCase = true) == true)) {
                    if (preferred != base) {
                        preferred = base
                        preferences.edit().putString("tmdb_api_mirror", base.toString()).apply()
                    }
                    cooldown.remove(base)
                    return response
                }
                if (base == direct && response.code !in setOf(403, 451, 500, 502, 503, 504)) return response
                cooldown[base] = System.nanoTime() + 60_000_000_000L
                if (index == ready.lastIndex && !response.isSuccessful) return response
                response.close()
            } catch (e: IOException) {
                if (chain.call().isCanceled()) throw e
                failure = e
                cooldown[base] = System.nanoTime() + 60_000_000_000L
            }
        }
        throw failure ?: IOException("TMDB API routes unavailable")
    }
}
