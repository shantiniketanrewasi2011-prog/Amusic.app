package com.example.data.remote

import com.squareup.moshi.Json
import retrofit2.http.GET
import retrofit2.http.Query

data class AudiusTrackListResponse(
    val data: List<AudiusTrackDto> = emptyList()
)

data class AudiusTrackDto(
    val id: String,
    val title: String = "Untitled",
    val duration: Long = 0L,
    val genre: String? = null,
    val mood: String? = null,
    val artwork: AudiusArtworkDto? = null,
    val user: AudiusUserDto? = null,
    @Json(name = "play_count") val playCount: Long = 0L,
    @Json(name = "is_streamable") val isStreamable: Boolean = true
)

data class AudiusArtworkDto(
    @Json(name = "150x150") val small: String? = null,
    @Json(name = "480x480") val medium: String? = null,
    @Json(name = "1000x1000") val large: String? = null
)

data class AudiusUserDto(
    val id: String = "",
    val name: String = "Unknown Artist",
    val handle: String = "",
    @Json(name = "profile_picture") val profilePicture: AudiusArtworkDto? = null
)

interface AudiusApi {
    @GET("v1/tracks/trending")
    suspend fun getTrendingTracks(
        @Query("genre") genre: String? = null,
        @Query("time") time: String = "week",
        @Query("limit") limit: Int = 25,
        @Query("app_name") appName: String = "Amusic"
    ): AudiusTrackListResponse

    @GET("v1/tracks/trending/underground")
    suspend fun getUndergroundTrending(
        @Query("limit") limit: Int = 15,
        @Query("app_name") appName: String = "Amusic"
    ): AudiusTrackListResponse

    @GET("v1/tracks/search")
    suspend fun searchTracks(
        @Query("query") query: String,
        @Query("limit") limit: Int = 25,
        @Query("app_name") appName: String = "Amusic"
    ): AudiusTrackListResponse
}
