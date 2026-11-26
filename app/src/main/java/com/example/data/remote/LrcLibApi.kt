package com.example.data.remote

import com.example.model.LyricLine
import retrofit2.http.GET
import retrofit2.http.Query

data class LrcLibRecordDto(
    val id: Long = 0L,
    val trackName: String? = null,
    val artistName: String? = null,
    val albumName: String? = null,
    val duration: Double? = null,
    val instrumental: Boolean = false,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null
)

interface LrcLibApi {
    @GET("api/get")
    suspend fun getLyrics(
        @Query("artist_name") artistName: String,
        @Query("track_name") trackName: String,
        @Query("album_name") albumName: String? = null,
        @Query("duration") duration: Int? = null
    ): LrcLibRecordDto

    @GET("api/search")
    suspend fun searchLyrics(
        @Query("q") query: String
    ): List<LrcLibRecordDto>
}

object LrcParser {
    private val lineRegex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?]\s*(.*)""")

    fun parse(rawLrc: String?): List<LyricLine> {
        if (rawLrc.isNullOrBlank()) return emptyList()
        val parsed = mutableListOf<LyricLine>()
        for (rawLine in rawLrc.lines()) {
            val matches = lineRegex.findAll(rawLine).toList()
            if (matches.isEmpty()) continue
            val text = matches.last().groupValues[4].trim()
            if (text.isEmpty()) continue
            for (match in matches) {
                val mins = match.groupValues[1].toLongOrNull() ?: 0L
                val secs = match.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = match.groupValues[3]
                val millis = when (fracRaw.length) {
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    3 -> fracRaw.toLongOrNull() ?: 0L
                    else -> 0L
                }
                val timestampMs = (mins * 60_000L) + (secs * 1_000L) + millis
                parsed.add(LyricLine(timestampMs = timestampMs, text = text))
            }
        }
        return parsed.sortedBy { it.timestampMs }
    }
}
