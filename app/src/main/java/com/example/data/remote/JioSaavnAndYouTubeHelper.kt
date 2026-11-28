package com.example.data.remote

import android.util.Base64
import com.example.model.AlbumCollection
import com.example.model.AudioQualityTier
import com.example.model.Track
import com.example.model.TrackSource
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

data class YouTubeVideoMatch(
    val videoId: String,
    val title: String,
    val channel: String,
    val durationSec: Long,
    val thumbnailUrl: String
)

object JioSaavnHelper {
    private val desKeySpec = SecretKeySpec("38346591".toByteArray(Charsets.UTF_8), "DES")

    @Volatile
    var preferredQualityTier: AudioQualityTier = AudioQualityTier.HD_STUDIO

    fun searchFullLengthSongs(query: String, limit: Int = 25): List<Track> = runCatching {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val url = "https://www.jiosaavn.com/api.php?__call=search.getResults&_format=json&_marker=0&cc=in&includeMetaTags=1&q=$encoded&n=$limit"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
            .header("Accept", "application/json, text/plain, */*")
            .build()

        NetworkModule.okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@runCatching emptyList()
            val raw = response.body?.string().orEmpty()
            val jsonStart = raw.indexOf('{')
            if (jsonStart < 0) return@runCatching emptyList()
            val root = JSONObject(raw.substring(jsonStart))
            val results = root.optJSONArray("results") ?: return@runCatching emptyList()
            parseSaavnSongsArray(results)
        }
    }.getOrDefault(emptyList())

    fun fetchTrendingBollywoodSongs(limit: Int = 25): List<Track> = runCatching {
        val chartUrl = "https://www.jiosaavn.com/api.php?__call=playlist.getDetails&_format=json&_marker=0&cc=in&listid=110858205"
        val request = Request.Builder()
            .url(chartUrl)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
            .build()

        val chartSongs = NetworkModule.okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) emptyList()
            else {
                val raw = response.body?.string().orEmpty()
                val jsonStart = raw.indexOf('{')
                if (jsonStart < 0) emptyList()
                else {
                    val root = JSONObject(raw.substring(jsonStart))
                    val list = root.optJSONArray("songs") ?: JSONArray()
                    parseSaavnSongsArray(list)
                }
            }
        }
        if (chartSongs.isNotEmpty()) {
            return@runCatching chartSongs.take(limit)
        }

        val combined = mutableListOf<Track>()
        for (q in listOf("Hindi Top 50", "Trending Bollywood 2025", "Punjabi Top Hits")) {
            combined.addAll(searchFullLengthSongs(q, limit = 10))
        }
        combined.distinctBy { it.id }.take(limit)
    }.getOrDefault(emptyList())

    fun searchAlbums(query: String, limit: Int = 10): List<AlbumCollection> = runCatching {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val url = "https://www.jiosaavn.com/api.php?__call=search.getAlbumResults&_format=json&_marker=0&cc=in&includeMetaTags=1&q=$encoded&n=$limit"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
            .header("Accept", "application/json, text/plain, */*")
            .build()

        NetworkModule.okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@runCatching emptyList()
            val raw = response.body?.string().orEmpty()
            val jsonStart = raw.indexOf('{')
            if (jsonStart < 0) return@runCatching emptyList()
            val root = JSONObject(raw.substring(jsonStart))
            val results = root.optJSONArray("results") ?: return@runCatching emptyList()
            (0 until results.length()).mapNotNull { i ->
                val obj = results.optJSONObject(i) ?: return@mapNotNull null
                val albumId = obj.optString("id").ifBlank { obj.optString("albumid") }
                if (albumId.isBlank()) return@mapNotNull null
                val rawTitle = obj.optString("title").ifBlank { obj.optString("name") }
                if (rawTitle.isBlank()) return@mapNotNull null
                val title = decodeHtmlEntities(rawTitle)
                val artist = decodeHtmlEntities(
                    obj.optString("artist")
                        .ifBlank { obj.optJSONObject("more_info")?.optString("artist_name").orEmpty() }
                        .ifBlank { "Bollywood" }
                )
                val year = obj.optString("year").ifBlank { "2024" }
                val image = obj.optString("image")
                    .replace("150x150", "500x500")
                    .replace("50x50", "500x500")
                    .replace("http://", "https://")
                    .takeIf { it.startsWith("https://") }
                val albumSongs = searchFullLengthSongs(title, limit = 8)
                AlbumCollection(
                    id = "saavn_album_$albumId",
                    title = title,
                    artist = artist,
                    year = year,
                    tracks = albumSongs,
                    artworkUrl = image ?: albumSongs.firstOrNull()?.artworkUrl,
                    genre = "Bollywood"
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun parseSaavnSongsArray(results: JSONArray): List<Track> {
        val list = mutableListOf<Track>()
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val track = item.toSaavnTrack() ?: continue
            list.add(track)
        }
        return list
    }

    private fun JSONObject.toSaavnTrack(): Track? {
        val id = optString("id").takeIf { it.isNotBlank() } ?: return null
        val moreInfo = optJSONObject("more_info")
        val encryptedUrl = optString("encrypted_media_url")
            .ifBlank { moreInfo?.optString("encrypted_media_url").orEmpty() }
        if (encryptedUrl.isBlank()) return null

        val tier = preferredQualityTier
        val prefer320 = tier != AudioQualityTier.DATA_SAVER
        val streamUrl = decryptMediaUrl(encryptedUrl, prefer320 = prefer320) ?: return null

        val rawTitle = optString("song")
            .ifBlank { optString("title") }
            .ifBlank { "Untitled" }
        val title = decodeHtmlEntities(rawTitle)

        val artistMap = moreInfo?.optJSONObject("artistMap")
        val primaryFromMap = artistMap?.optJSONArray("primary_artists")?.let { arr ->
            (0 until arr.length())
                .mapNotNull { arr.optJSONObject(it)?.optString("name")?.takeIf { n -> n.isNotBlank() } }
                .joinToString(", ")
        }.orEmpty()
        val rawArtist = optString("primary_artists")
            .ifBlank { primaryFromMap }
            .ifBlank { optString("singers") }
            .ifBlank { optString("music") }
            .ifBlank { "Bollywood Artist" }
        val artist = decodeHtmlEntities(rawArtist)

        val album = decodeHtmlEntities(
            optString("album")
                .ifBlank { moreInfo?.optString("album").orEmpty() }
                .ifBlank { "Bollywood" }
        )

        val durationSec = optString("duration").toLongOrNull()
            ?: moreInfo?.optString("duration")?.toLongOrNull()
            ?: 0L

        val rawImage = optString("image")
            .ifBlank { moreInfo?.optString("image").orEmpty() }
            .ifBlank { moreInfo?.optString("album_url").orEmpty() }
            .trim()

        val artwork = rawImage
            .replace("150x150", "500x500")
            .replace("50x50", "500x500")
            .replace("http://", "https://")
            .takeIf { it.startsWith("https://") && !it.contains("default", ignoreCase = true) }

        return Track(
            id = "saavn_$id",
            title = title,
            artist = artist,
            album = album,
            durationSec = durationSec,
            artworkUrl = artwork,
            streamUrl = streamUrl,
            genre = "Bollywood",
            playCount = optString("play_count").toLongOrNull() ?: 0L,
            source = TrackSource.SAAVN
        )
    }

    private fun decryptMediaUrl(encrypted: String, prefer320: Boolean): String? = runCatching {
        val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, desKeySpec)
        val decoded = Base64.decode(encrypted.trim(), Base64.DEFAULT)
        val plainUrl = String(cipher.doFinal(decoded), Charsets.UTF_8)
            .replace("http://", "https://")
        val upgraded = if (prefer320) {
            plainUrl
                .replace("_96.mp4", "_320.mp4")
                .replace("_160.mp4", "_320.mp4")
        } else {
            plainUrl
                .replace("_320.mp4", "_160.mp4")
                .replace("_96.mp4", "_160.mp4")
        }
        upgraded.takeIf { it.startsWith("https://") }
    }.getOrNull()

    fun buildFallbackStreamUrl(streamUrl: String): String? {
        return when {
            streamUrl.contains("_320.mp4") -> streamUrl.replace("_320.mp4", "_160.mp4")
            streamUrl.contains("_160.mp4") -> streamUrl.replace("_160.mp4", "_96.mp4")
            else -> null
        }
    }

    private fun decodeHtmlEntities(input: String): String {
        return input
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .trim()
    }
}

object YouTubeLookupHelper {
    private val videoIdRegex = Regex(""""videoId":"([a-zA-Z0-9_-]{11})"""")
    private val watchIdRegex = Regex("""(?:watch\?v=|/videos/)([a-zA-Z0-9_-]{11})""")

    fun findBestVideoId(query: String): String? = findCandidateVideoIds(query, limit = 1).firstOrNull()

    fun findCandidateVideoIds(query: String, limit: Int = 5): List<String> {
        val scraped = scrapeYouTubeSearchIds(query, limit = (limit * 2).coerceAtLeast(6))
        if (scraped.isNotEmpty()) return scraped.take(limit)
        return searchPipedVideoIds(query, limit = limit)
    }

    fun findVerifiedEmbeddableVideoIds(queries: List<String>, limit: Int = 5): List<String> {
        val allCandidates = LinkedHashSet<String>()
        for (q in queries) {
            if (q.isBlank()) continue
            val ids = scrapeYouTubeSearchIds(q, limit = (limit * 2).coerceAtLeast(6))
            if (ids.isNotEmpty()) {
                allCandidates.addAll(ids)
                break
            }
        }
        if (allCandidates.isEmpty()) {
            for (q in queries) {
                if (q.isBlank()) continue
                val piped = searchPipedVideoIds(q, limit = limit)
                if (piped.isNotEmpty()) {
                    allCandidates.addAll(piped)
                    break
                }
            }
        }
        return allCandidates.take(limit).toList()
    }

    fun isYouTubeEmbeddable(videoId: String): Boolean = runCatching {
        if (videoId.length != 11) return@runCatching false
        val url = "https://www.youtube.com/embed/$videoId"
        val request = Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
            .build()

        NetworkModule.okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use true
            val html = response.body?.string().orEmpty()
            if (html.contains("Video unavailable", ignoreCase = true) || html.contains("\"playableInEmbed\":false")) {
                false
            } else {
                true
            }
        }
    }.getOrDefault(true)

    internal fun parseEmbeddableHtml(html: String): Boolean {
        if (html.isBlank()) return false
        val blocked = html.contains("\"status\":\"ERROR\"") ||
            html.contains("\"status\":\"UNPLAYABLE\"") ||
            html.contains("\"status\":\"LOGIN_REQUIRED\"") ||
            html.contains("\"playableInEmbed\":false") ||
            html.contains("Video unavailable", ignoreCase = true)
        if (blocked) return false
        return html.contains("\"playableInEmbed\":true") || html.contains("\"status\":\"OK\"")
    }

    private fun scrapeYouTubeSearchIds(query: String, limit: Int): List<String> = runCatching {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val url = "https://www.youtube.com/results?search_query=$encoded"
        val request = Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
            )
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-IN,en;q=0.9,hi;q=0.8")
            .build()

        NetworkModule.okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@runCatching emptyList()
            val html = response.body?.string().orEmpty()
            val rendererIdx = html.indexOf("\"videoRenderer\":")
            val searchSlice = if (rendererIdx >= 0) html.substring(rendererIdx) else html
            val matches = videoIdRegex.findAll(searchSlice)
                .mapNotNull { it.groupValues.getOrNull(1) }
                .distinct()
                .take(limit)
                .toList()
            if (matches.isNotEmpty()) {
                matches
            } else {
                videoIdRegex.findAll(html)
                    .mapNotNull { it.groupValues.getOrNull(1) }
                    .distinct()
                    .take(limit)
                    .toList()
            }
        }
    }.getOrDefault(emptyList())

    private fun searchPipedVideoIds(query: String, limit: Int): List<String> = runCatching {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val endpoints = listOf(
            "https://pipedapi.kavin.rocks/search?q=$encoded&filter=videos",
            "https://pipedapi.tokhmi.xyz/search?q=$encoded&filter=videos"
        )
        for (endpoint in endpoints) {
            val req = Request.Builder()
                .url(endpoint)
                .header("Accept", "application/json")
                .build()
            val ids = runCatching {
                NetworkModule.okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use emptyList()
                    val body = resp.body?.string().orEmpty()
                    val arr = JSONObject(body).optJSONArray("items") ?: return@use emptyList()
                    (0 until arr.length()).mapNotNull { idx ->
                        val url = arr.optJSONObject(idx)?.optString("url").orEmpty()
                        watchIdRegex.find(url)?.groupValues?.getOrNull(1)
                    }.distinct().take(limit)
                }
            }.getOrDefault(emptyList())
            if (ids.isNotEmpty()) return@runCatching ids
        }
        emptyList()
    }.getOrDefault(emptyList())
}
