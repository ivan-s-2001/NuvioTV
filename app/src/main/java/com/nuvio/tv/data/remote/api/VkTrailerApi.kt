package com.nuvio.tv.data.remote.api

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.Response
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.POST

interface VkTrailerApi {
    @FormUrlEncoded
    @POST("https://api.vk.com/method/video.search")
    suspend fun search(
        @Field("q") query: String,
        @Field("access_token") accessToken: String,
        @Field("v") version: String,
        @Field("count") count: Int = 20
    ): Response<VkTrailerResponse>

    @FormUrlEncoded
    @POST("https://api.vk.com/method/video.get")
    suspend fun get(
        @Field("videos") videos: String,
        @Field("access_token") accessToken: String,
        @Field("v") version: String
    ): Response<VkTrailerResponse>
}

@JsonClass(generateAdapter = true)
data class VkTrailerResponse(
    val response: VkTrailerItems? = null,
    val error: VkTrailerError? = null
)

@JsonClass(generateAdapter = true)
data class VkTrailerItems(
    val items: List<VkTrailerVideo> = emptyList()
)

@JsonClass(generateAdapter = true)
data class VkTrailerVideo(
    val id: Long,
    @Json(name = "owner_id") val ownerId: Long,
    val title: String = "",
    val duration: Int? = null,
    @Json(name = "access_key") val accessKey: String? = null,
    val files: Map<String, Any?>? = null
)

@JsonClass(generateAdapter = true)
data class VkTrailerError(
    @Json(name = "error_code") val code: Int
)
