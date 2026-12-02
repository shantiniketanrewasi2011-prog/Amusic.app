package com.example.data.remote

import retrofit2.http.GET
import retrofit2.http.Query

data class ItunesSearchResponse(
    val resultCount: Int = 0,
    val results: List<ItunesTrackDto> = emptyList()
)

data class ItunesTrackDto(
    val trackId: Long? = null,
    val trackName: String? = null,
    val artistName: String? = null,
    val collectionName: String? = null,
    val previewUrl: String? = null,
    val episodeUrl: String? = null,
    val artworkUrl100: String? = null,
    val trackTimeMillis: Long? = null,
    val primaryGenreName: String? = null,
    val releaseDate: String? = null
)

interface ItunesApi {
    @GET("search")
    suspend fun searchSongs(
        @Query("term") term: String,
        @Query("country") country: String = "IN",
        @Query("media") media: String = "music",
        @Query("entity") entity: String = "song",
        @Query("limit") limit: Int = 25
    ): ItunesSearchResponse

    @GET("search")
    suspend fun searchMusicVideos(
        @Query("term") term: String,
        @Query("country") country: String = "IN",
        @Query("media") media: String = "musicVideo",
        @Query("entity") entity: String = "musicVideo",
        @Query("limit") limit: Int = 5
    ): ItunesSearchResponse
}
