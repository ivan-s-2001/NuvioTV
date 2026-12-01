package com.nuvio.tv.core.network

import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/** A configured gateway must supply its own upstream TMDB credentials. */
class TmdbApiMirrorInterceptor(private val gateway: () -> HttpUrl?) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val base = gateway()
        if (base == null || !base.isHttps || base.username.isNotEmpty() ||
            base.password.isNotEmpty() || base.query != null ||
            request.method != "GET" || request.url.host != "api.themoviedb.org" ||
            !request.url.encodedPath.startsWith("/3/")) return chain.proceed(request)

        // Never proxy account/session operations or arbitrary query credentials.
        val path = request.url.pathSegments.drop(1)
        if (path.firstOrNull() !in setOf("movie", "tv", "person", "search", "discover",
                "trending", "genre", "configuration", "find", "collection", "network", "company") ||
            request.url.queryParameterNames.any {
                it.lowercase() in setOf("session_id", "guest_session_id", "access_token", "request_token")
            }) return chain.proceed(request)

        try {
            val response = chain.proceed(request)
            if (response.code !in setOf(403, 451, 500, 502, 503, 504)) return response
            response.close()
        } catch (e: IOException) {
            if (chain.call().isCanceled()) throw e
        }
        if (chain.call().isCanceled()) throw IOException("Canceled")
        val url = base.newBuilder().apply {
            path.forEach { addPathSegment(it) }
            for (name in request.url.queryParameterNames) {
                if (name.lowercase() in setOf("api_key", "email")) continue
                request.url.queryParameterValues(name).forEach { addQueryParameter(name, it) }
            }
        }.build()
        return chain.proceed(okhttp3.Request.Builder().url(url)
            .header("Accept", "application/json").get().build())
    }
}
