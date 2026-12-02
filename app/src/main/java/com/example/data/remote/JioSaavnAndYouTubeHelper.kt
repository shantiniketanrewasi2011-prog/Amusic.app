package com.example.data.remote

import android.util.Base64
import com.example.model.AlbumCollection
import com.example.model.AudioQualityTier
import com.example.model.Track
import com.example.model.TrackSource
import com.example.model.artistsShareToken
import com.example.model.cleanTrackDisplayTitle
import com.example.model.extractReleaseYear
import com.example.model.isGenericCompilationArtwork
import com.example.model.isJunkCompilationAlbum
import com.example.model.isVersionNoiseTitle
import com.example.model.normalizeSongKey
import com.example.model.normalizeTrackKey
import com.example.model.titlesLooselyMatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

data class YouTubeVideoMatch(
    val videoId: String,
    val title: String,
    val channel: String,
    val durationSec: Long,
    val thumbnailUrl: String
)

data class YtMusicTrackStub(
    val title: String,
    val artist: String,
    val durationSec: Long = 0L,
    val videoId: String? = null,
    val artworkUrl: String? = null
)

object JioSaavnHelper {
    private val desKeySpec = SecretKeySpec("38346591".toByteArray(Charsets.UTF_8), "DES")

    @Volatile
    var preferredQualityTier: AudioQualityTier = AudioQualityTier.HD_STUDIO

    fun searchFullLengthSongs(query: String, limit: Int = 25, page: Int = 1): List<Track> = runCatching {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val url = "https://www.jiosaavn.com/api.php?__call=search.getResults&_format=json&_marker=0&cc=in&includeMetaTags=1&q=$encoded&p=$page&n=$limit"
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
        for (q in listOf("Arijit Singh Pritam", "Karan Aujla", "Pritam Shreya Ghoshal")) {
            combined.addAll(searchFullLengthSongs(q, limit = 10))
        }
        combined.distinctBy { it.id }.take(limit)
    }.getOrDefault(emptyList())

    fun searchAlbums(query: String, limit: Int = 8, allowCompilations: Boolean = false): List<AlbumCollection> = runCatching {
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
                val moreInfo = obj.optJSONObject("more_info")
                val artist = decodeHtmlEntities(
                    obj.optString("artist")
                        .ifBlank { moreInfo?.optString("music").orEmpty() }
                        .ifBlank { moreInfo?.optString("artist_name").orEmpty() }
                        .ifBlank { "Bollywood" }
                )
                val year = obj.optString("year").ifBlank { moreInfo?.optString("year").orEmpty() }
                val image = obj.optString("image")
                    .replace("150x150", "500x500")
                    .replace("50x50", "500x500")
                    .replace("http://", "https://")
                    .takeIf { it.startsWith("https://") && !it.contains("default", ignoreCase = true) }
                if (!allowCompilations && isJunkCompilationAlbum(title, artist)) {
                    return@mapNotNull null
                }
                AlbumCollection(
                    id = "saavn_album_$albumId",
                    title = title,
                    artist = artist,
                    artworkUrl = image,
                    subtitle = if (year.isNotBlank()) "JioSaavn · $year" else "Album · JioSaavn",
                    year = year,
                    tracks = emptyList(),
                    browseId = null,
                    sourceLabel = "JioSaavn"
                )
            }
        }
    }.getOrDefault(emptyList())

    fun fetchAlbumDetails(albumId: String): List<Track> = runCatching {
        val cleanId = albumId.removePrefix("saavn_album_").trim()
        if (cleanId.isBlank()) return@runCatching emptyList()
        val url = "https://www.jiosaavn.com/api.php?__call=content.getAlbumDetails&_format=json&_marker=0&cc=in&albumid=$cleanId"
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
            val songs = root.optJSONArray("songs") ?: return@runCatching emptyList()
            parseSaavnSongsArray(songs)
        }
    }.getOrDefault(emptyList())

    suspend fun fetchArtistCatalogSongs(query: String, targetCount: Int = 70): List<Track> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val artistSearchUrl = "https://www.jiosaavn.com/api.php?__call=search.getArtistResults&_format=json&_marker=0&cc=in&includeMetaTags=1&q=$encoded&n=5"
        val artistId = runCatching {
            val request = Request.Builder()
                .url(artistSearchUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
                .header("Accept", "application/json, text/plain, */*")
                .build()
            NetworkModule.okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching null
                val raw = response.body?.string().orEmpty()
                val jsonStart = raw.indexOf('{')
                if (jsonStart < 0) return@runCatching null
                val root = JSONObject(raw.substring(jsonStart))
                val results = root.optJSONArray("results") ?: return@runCatching null
                val normQuery = trimmed.lowercase().replace(Regex("[^a-z0-9]"), "")
                var matchedId: String? = null
                for (i in 0 until results.length()) {
                    val obj = results.optJSONObject(i) ?: continue
                    val id = obj.optString("artistid").ifBlank { obj.optString("id") }
                    val name = decodeHtmlEntities(obj.optString("name").ifBlank { obj.optString("title") })
                    if (id.isBlank() || name.isBlank()) continue
                    val normName = name.lowercase().replace(Regex("[^a-z0-9]"), "")
                    val isStrongMatch = normName == normQuery ||
                        normName.startsWith(normQuery) ||
                        normQuery.startsWith(normName) ||
                        artistsShareToken(name, trimmed)
                    if (isStrongMatch) {
                        matchedId = id
                        break
                    }
                }
                matchedId
            }
        }.getOrNull() ?: return@withContext emptyList()

        val pages = coroutineScope {
            val detailsDeferred = async {
                fetchRawJson("https://www.jiosaavn.com/api.php?__call=artist.getArtistPageDetails&_format=json&_marker=0&cc=in&artistId=$artistId&n_song=80&n_album=25&category=popularity&sort_order=desc")
                    ?.let { parseArtistPageSongsJson(it) }
                    .orEmpty()
            }
            val more0Deferred = async {
                fetchRawJson("https://www.jiosaavn.com/api.php?__call=artist.getArtistMoreSongs&_format=json&_marker=0&cc=in&artistId=$artistId&page=0&category=popularity&sort_order=desc")
                    ?.let { parseArtistPageSongsJson(it) }
                    .orEmpty()
            }
            val more1Deferred = async {
                fetchRawJson("https://www.jiosaavn.com/api.php?__call=artist.getArtistMoreSongs&_format=json&_marker=0&cc=in&artistId=$artistId&page=1&category=popularity&sort_order=desc")
                    ?.let { parseArtistPageSongsJson(it) }
                    .orEmpty()
            }
            detailsDeferred.await() + more0Deferred.await() + more1Deferred.await()
        }
        pages.take(targetCount)
    }

    private fun fetchRawJson(url: String): String? = runCatching {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
            .header("Accept", "application/json, text/plain, */*")
            .build()
        NetworkModule.okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@runCatching null
            response.body?.string()
        }
    }.getOrNull()

    internal fun parseArtistPageSongsJson(rawJson: String): List<Track> = runCatching {
        val jsonStart = rawJson.indexOf('{')
        if (jsonStart < 0) return@runCatching emptyList()
        val root = JSONObject(rawJson.substring(jsonStart))
        val topSongsDirect = root.optJSONArray("topSongs")
        val topSongsNested = root.optJSONObject("topSongs")?.optJSONArray("songs")
        val moreSongs = root.optJSONArray("songs")
        val results = root.optJSONArray("results")
        val collected = ArrayList<Track>()
        if (topSongsDirect != null) collected.addAll(parseSaavnSongsArray(topSongsDirect))
        if (topSongsNested != null) collected.addAll(parseSaavnSongsArray(topSongsNested))
        if (moreSongs != null) collected.addAll(parseSaavnSongsArray(moreSongs))
        if (results != null) collected.addAll(parseSaavnSongsArray(results))
        collected
    }.getOrDefault(emptyList())

    private fun parseSaavnSongsArray(results: JSONArray): List<Track> {
        val byKey = LinkedHashMap<String, Track>()
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val track = item.toSaavnTrack() ?: continue
            val key = normalizeTrackKey(track).ifBlank { track.id }
            val existing = byKey[key]
            if (existing == null) {
                byKey[key] = track
            } else {
                // Replace a generic compilation/mashup/remix/lofi version with the track's official studio release
                val existingLowPriority = isGenericCompilationArtwork(existing.artworkUrl, existing.album) ||
                    isJunkCompilationAlbum(existing.album, existing.artist) ||
                    isVersionNoiseTitle(existing.title)
                val incomingClean = !isGenericCompilationArtwork(track.artworkUrl, track.album) &&
                    !isJunkCompilationAlbum(track.album, track.artist) &&
                    !isVersionNoiseTitle(track.title)
                if (existingLowPriority && incomingClean) {
                    byKey[key] = track
                }
            }
        }
        return byKey.values.toList()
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

        val rawYear = optString("year")
            .ifBlank { moreInfo?.optString("year").orEmpty() }
            .ifBlank { optString("release_date") }
            .ifBlank { moreInfo?.optString("release_date").orEmpty() }
        val releaseYear = extractReleaseYear(rawYear)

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
            releaseYear = releaseYear,
            source = TrackSource.SAAVN
        )
    }

    private fun decryptMediaUrl(encrypted: String, prefer320: Boolean): String? = runCatching {
        val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, desKeySpec)
        val decoded = decodeBase64Safe(encrypted.trim())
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

    private fun decodeBase64Safe(input: String): ByteArray {
        val androidDecoded = runCatching { Base64.decode(input, Base64.DEFAULT) }.getOrNull()
        if (androidDecoded != null && androidDecoded.isNotEmpty()) return androidDecoded
        // Pure Kotlin Base64 fallback for pure-JVM unit tests where android.util.Base64 is unmocked
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val cleaned = input.filter { it == '=' || it in alphabet }
        val out = ArrayList<Byte>((cleaned.length * 3) / 4)
        var i = 0
        while (i + 3 < cleaned.length) {
            val c0 = alphabet.indexOf(cleaned[i])
            val c1 = alphabet.indexOf(cleaned[i + 1])
            val c2 = if (cleaned[i + 2] == '=') -1 else alphabet.indexOf(cleaned[i + 2])
            val c3 = if (cleaned[i + 3] == '=') -1 else alphabet.indexOf(cleaned[i + 3])
            if (c0 < 0 || c1 < 0) break
            out.add(((c0 shl 2) or (c1 ushr 4)).toByte())
            if (c2 >= 0) {
                out.add((((c1 and 0x0F) shl 4) or (c2 ushr 2)).toByte())
                if (c3 >= 0) {
                    out.add((((c2 and 0x03) shl 6) or c3).toByte())
                }
            }
            i += 4
        }
        return out.toByteArray()
    }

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

data class YtMusicSongMatch(
    val title: String,
    val artist: String,
    val album: String,
    val artworkUrl: String,
    val videoId: String? = null
)

object YouTubeMusicHelper {
    private const val YTM_SEARCH_URL = "https://music.youtube.com/youtubei/v1/search?prettyPrint=false"
    private const val YTM_BROWSE_URL = "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false"
    private const val YTM_NEXT_URL = "https://music.youtube.com/youtubei/v1/next?prettyPrint=false"
    private const val ALBUM_SEARCH_PARAMS = "EgWKAQIYAWoKEAMQBBAJEAoQBQ=="
    private const val SONG_SEARCH_PARAMS = "EgWKAQIQAWoKEAMQBBAJEAoQBQ=="
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val yearRegex = Regex("""\b(19\d{2}|20\d{2})\b""")
    private val thumbSizeRegex = Regex("""=w\d+-h\d+[^&\s]*""")
    private val songNoiseRegex = Regex(
        """\b(?:mashup|jukebox|megamix|karaoke|instrumental|8d audio|slowed|reverb|lofi|lo-fi|unplugged|reprise|remix|dj|cover|tribute|lyrical|lyric|reaction|whatsapp|ringtone|status|sped up|nightcore|bgm)\b""",
        RegexOption.IGNORE_CASE
    )

    private val albumSearchCache = ConcurrentHashMap<String, List<AlbumCollection>>()
    private val albumTracksCache = ConcurrentHashMap<String, List<Track>>()
    private val songMetaCache = ConcurrentHashMap<String, YtMusicSongMatch>()
    private val songMetaMisses = ConcurrentHashMap<String, Long>()
    private val videoMetaCache = ConcurrentHashMap<String, YtMusicSongMatch>()
    private val videoMetaMisses = ConcurrentHashMap<String, Long>()
    private val upNextCache = ConcurrentHashMap<String, List<String>>()
    @Volatile
    private var ytmBrowseAlbumsCache: Pair<Long, List<AlbumCollection>>? = null

    private fun buildWebRemixContext(): JSONObject = JSONObject().put(
        "client",
        JSONObject()
            .put("clientName", "WEB_REMIX")
            .put("clientVersion", "1.20241120.01.00")
            .put("hl", "en")
            .put("gl", "IN")
    )

    fun searchAlbums(
        query: String,
        limit: Int = 8,
        allowCompilations: Boolean = false
    ): List<AlbumCollection> {
        val normalized = "${query.trim().lowercase()}|$allowCompilations"
        if (query.isBlank()) return emptyList()
        albumSearchCache[normalized]?.let { cached ->
            if (cached.isNotEmpty()) return cached.take(limit)
        }

        val parsed = runCatching {
            val payload = JSONObject()
                .put("context", buildWebRemixContext())
                .put("query", query.trim())
                .put("params", ALBUM_SEARCH_PARAMS)
                .toString()

            val request = Request.Builder()
                .url(YTM_SEARCH_URL)
                .post(payload.toRequestBody(jsonMediaType))
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
                .header("Referer", "https://music.youtube.com/")
                .header("Origin", "https://music.youtube.com")
                .header("Accept", "application/json")
                .build()

            NetworkModule.okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val raw = response.body?.string().orEmpty()
                parseSearchAlbumsJson(raw, limit, allowCompilations)
            }
        }.getOrDefault(emptyList())

        if (parsed.isNotEmpty()) {
            albumSearchCache[normalized] = parsed
        }
        return parsed
    }

    suspend fun fetchYtmHomeAndNewReleaseAlbums(
        limit: Int = 14,
        forceRefresh: Boolean = false
    ): List<AlbumCollection> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            ytmBrowseAlbumsCache?.let { (ts, cached) ->
                if (now - ts < 20 * 60_000L && cached.isNotEmpty()) {
                    return@withContext cached.take(limit)
                }
            }
        }
        val browseIds = listOf("FEmusic_new_releases_albums", "FEmusic_home")
        val collected = coroutineScope {
            browseIds.map { bId ->
                async {
                    runCatching {
                        val payload = JSONObject()
                            .put("context", buildWebRemixContext())
                            .put("browseId", bId)
                            .toString()
                        val request = Request.Builder()
                            .url(YTM_BROWSE_URL)
                            .post(payload.toRequestBody(jsonMediaType))
                            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
                            .header("Referer", "https://music.youtube.com/")
                            .header("Origin", "https://music.youtube.com")
                            .header("Accept", "application/json")
                            .build()
                        NetworkModule.okHttpClient.newCall(request).execute().use { response ->
                            if (!response.isSuccessful) return@use emptyList()
                            val raw = response.body?.string().orEmpty()
                            parseSearchAlbumsJson(raw, limit = limit, allowCompilations = false)
                        }
                    }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }
            .filter { !isJunkCompilationAlbum(it.title, it.artist) }
            .distinctBy { it.title.trim().lowercase() }

        if (collected.isNotEmpty()) {
            ytmBrowseAlbumsCache = now to collected
        }
        collected.take(limit)
    }

    suspend fun fetchFeaturedOfficialAlbums(
        seedQueries: List<String> = emptyList(),
        limit: Int = 12,
        forceRefresh: Boolean = false
    ): List<AlbumCollection> = withContext(Dispatchers.IO) {
        val cleanSeeds = seedQueries
            .map { it.trim() }
            .filter { it.isNotBlank() && !isJunkCompilationAlbum(it) }
            .distinctBy { it.lowercase() }

        val curatedOfficialAlbumQueries = listOf(
            "Making Memories Karan Aujla",
            "Glory Diljit Dosanjh",
            "Russian Bandana Dhanda Nyoliwala",
            "Sinki Masoom Sharma",
            "Animal Manan Bhardwaj",
            "Stree 2 Sachin Jigar",
            "Pawan Singh Hits Bhojpuri",
            "Khesari Lal Yadav Superhit",
            "Tauba Tauba Badshah",
            "Arijit Singh Latest Hits"
        )
        // Prioritize user-taste seeds first; only pad with generic curated defaults if seeds are sparse
        val mergedQueries = if (cleanSeeds.size >= 4) {
            cleanSeeds.take(8)
        } else {
            (cleanSeeds + curatedOfficialAlbumQueries)
                .distinctBy { it.lowercase() }
                .take(8)
        }

        val semaphore = Semaphore(4)
        val (browseAlbums, searchedAlbums) = coroutineScope {
            val browseDeferred = async {
                if (cleanSeeds.size >= 4) emptyList()
                else fetchYtmHomeAndNewReleaseAlbums(limit = limit, forceRefresh = forceRefresh)
            }
            val searchDeferred = mergedQueries.map { q ->
                async {
                    semaphore.withPermit {
                        searchAlbums(q, limit = 4, allowCompilations = false)
                    }
                }
            }
            browseDeferred.await() to searchDeferred.awaitAll().flatten()
        }
        val combined = (searchedAlbums + browseAlbums)
            .filter { !isJunkCompilationAlbum(it.title, it.artist) }
            .distinctBy { it.title.trim().lowercase() }

        // Ensure each album card shows its own distinct artwork URL
        val seenArt = HashSet<String>()
        val distinctArtAlbums = combined.filter { album ->
            val artKey = album.artworkUrl?.trim()?.lowercase()
            if (artKey.isNullOrBlank()) true else seenArt.add(artKey)
        }
        (if (distinctArtAlbums.size >= limit / 2) distinctArtAlbums else combined).take(limit)
    }

    suspend fun fetchUpNextRecommendations(
        videoId: String,
        limit: Int = 10
    ): List<String> = withContext(Dispatchers.IO) {
        val cleanId = videoId.trim()
        if (cleanId.length != 11) return@withContext emptyList()
        upNextCache[cleanId]?.let { cached ->
            if (cached.isNotEmpty()) return@withContext cached.take(limit)
        }
        val parsed = runCatching {
            val payload = JSONObject()
                .put("context", buildWebRemixContext())
                .put("videoId", cleanId)
                .put("playlistId", "RDAMVM$cleanId")
                .put("isAudioOnly", true)
                .toString()
            val request = Request.Builder()
                .url(YTM_NEXT_URL)
                .post(payload.toRequestBody(jsonMediaType))
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
                .header("Referer", "https://music.youtube.com/")
                .header("Origin", "https://music.youtube.com")
                .header("Accept", "application/json")
                .build()
            NetworkModule.okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val raw = response.body?.string().orEmpty()
                parseUpNextRecommendationsJson(raw, currentVideoId = cleanId, limit = limit)
            }
        }.getOrDefault(emptyList())

        if (parsed.isNotEmpty()) {
            upNextCache[cleanId] = parsed
        }
        parsed
    }

    internal fun parseUpNextRecommendationsJson(
        rawJson: String,
        currentVideoId: String,
        limit: Int = 10
    ): List<String> {
        val root = runCatching { Json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return emptyList()
        val items = mutableListOf<JsonObject>()
        collectJsonRenderers(root, "playlistPanelVideoRenderer", items)
        val queries = mutableListOf<String>()
        val seenKeys = HashSet<String>()
        for (item in items) {
            val vId = item["videoId"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (vId.isNotBlank() && vId == currentVideoId) continue
            val title = extractRunsText(item["title"] as? JsonObject).trim()
            if (title.isBlank() || songNoiseRegex.containsMatchIn(title)) continue
            val byline = extractRunsText(
                (item["longBylineText"] as? JsonObject) ?: (item["shortBylineText"] as? JsonObject)
            )
            val artist = byline.split("•", "·")
                .map { it.trim() }
                .firstOrNull { token ->
                    token.isNotBlank() &&
                        !yearRegex.matches(token) &&
                        !(token.contains(":") && token.replace(":", "").all(Char::isDigit))
                }
                .orEmpty()
            val key = normalizeSongKey(title)
            if (key.isBlank() || !seenKeys.add(key)) continue
            val query = listOf(cleanTrackDisplayTitle(title), artist)
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .trim()
            if (query.isNotBlank()) {
                queries.add(query)
                if (queries.size >= limit) break
            }
        }
        return queries
    }

    private fun executeYtmSearch(query: String, params: String? = null): String? = runCatching {
        val payloadObj = JSONObject()
            .put("context", buildWebRemixContext())
            .put("query", query)
        if (!params.isNullOrBlank()) {
            payloadObj.put("params", params)
        }
        val request = Request.Builder()
            .url(YTM_SEARCH_URL)
            .post(payloadObj.toString().toRequestBody(jsonMediaType))
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
            .header("Referer", "https://music.youtube.com/")
            .header("Origin", "https://music.youtube.com")
            .header("Accept", "application/json")
            .build()

        NetworkModule.okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            response.body?.string()
        }
    }.getOrNull()

    fun searchSongMetadata(title: String, artist: String): YtMusicSongMatch? {
        val cleanTitle = cleanTrackDisplayTitle(title)
        val cleanArtist = artist.trim()
            .takeIf {
                !it.equals("Bollywood Artist", true) &&
                    !it.equals("Unknown", true) &&
                    !it.equals("Unknown Artist", true) &&
                    !it.equals("Various Artists", true)
            }
            .orEmpty()
        val leadArtist = cleanArtist.split(",").firstOrNull()?.trim().orEmpty()
        if (cleanTitle.isBlank()) return null
        val cacheKey = "${normalizeSongKey(cleanTitle)}|${leadArtist.lowercase()}"
        songMetaCache[cacheKey]?.let { return it }
        val missedAt = songMetaMisses[cacheKey]
        if (missedAt != null && System.currentTimeMillis() - missedAt < 10 * 60_000L) {
            return null
        }

        val query = "$cleanTitle $leadArtist".trim()
        val filteredMatch = executeYtmSearch(query, SONG_SEARCH_PARAMS)
            ?.let { parseSongMetadataJson(it, cleanTitle, cleanArtist, includeTopResult = false) }
        val match = filteredMatch ?: executeYtmSearch(query, null)
            ?.let { parseSongMetadataJson(it, cleanTitle, cleanArtist, includeTopResult = true) }

        if (match != null) {
            songMetaCache[cacheKey] = match
        } else {
            songMetaMisses[cacheKey] = System.currentTimeMillis()
        }
        return match
    }

    fun searchYtmTracks(query: String, limit: Int = 40): List<Track> = runCatching {
        val rawJson = executeYtmSearch(query, null) ?: return@runCatching emptyList()
        val root = Json.parseToJsonElement(rawJson) as? JsonObject ?: return@runCatching emptyList()
        val renderers = extractSongRenderers(root)
        val tracks = mutableListOf<Track>()
        for (renderer in renderers) {
            val flexColumns = renderer["flexColumns"] as? JsonArray ?: continue
            val title = extractRunsText(
                (flexColumns.getOrNull(0) as? JsonObject)
                    ?.get("musicResponsiveListItemFlexColumnRenderer")?.let { it as? JsonObject }
                    ?.get("text") as? JsonObject
            ).trim()
            if (title.isBlank()) continue

            val sub1 = extractRunsText(
                (flexColumns.getOrNull(1) as? JsonObject)
                    ?.get("musicResponsiveListItemFlexColumnRenderer")?.let { it as? JsonObject }
                    ?.get("text") as? JsonObject
            )
            val rawTokens = sub1.split("•", "·").map { it.trim() }.filter { it.isNotBlank() }
            val subTokens = rawTokens.filterNot { token ->
                token.equals("Song", ignoreCase = true) ||
                    token.equals("Video", ignoreCase = true) ||
                    token.equals("Single", ignoreCase = true) ||
                    token.equals("EP", ignoreCase = true) ||
                    token.equals("Album", ignoreCase = true) ||
                    token.contains("plays", ignoreCase = true) ||
                    token.contains("views", ignoreCase = true) ||
                    yearRegex.matches(token) ||
                    (token.contains(":") && token.replace(":", "").all(Char::isDigit))
            }
            val artist = subTokens.firstOrNull().orEmpty().ifBlank { "YouTube Music" }
            val album = subTokens.getOrNull(1).orEmpty()
            val artUrl = upgradeYtThumbUrl(extractBestThumbnailFromNode(renderer["thumbnail"] as? JsonObject))
                ?: "https://i.ytimg.com/vi/placeholder/hqdefault.jpg"
            val videoId = (renderer["playlistItemData"] as? JsonObject)
                ?.get("videoId")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?: findNestedVideoId(renderer)
                ?: continue

            tracks.add(
                Track(
                    id = "ytm_search_$videoId",
                    title = title,
                    artist = artist,
                    album = album.ifBlank { "YouTube Music" },
                    artworkUrl = artUrl,
                    streamUrl = "https://www.youtube.com/watch?v=$videoId",
                    youtubeVideoId = videoId,
                    source = TrackSource.YOUTUBE,
                    genre = "YouTube Music"
                )
            )
            if (tracks.size >= limit) break
        }
        tracks
    }.getOrDefault(emptyList())

    fun searchVideoFallback(title: String, artist: String): YtMusicSongMatch? {
        val cleanTitle = cleanTrackDisplayTitle(title)
        val cleanArtist = artist.trim()
            .takeIf {
                !it.equals("Bollywood Artist", true) &&
                    !it.equals("Unknown", true) &&
                    !it.equals("Unknown Artist", true) &&
                    !it.equals("Various Artists", true)
            }
            .orEmpty()
        val leadArtist = cleanArtist.split(",").firstOrNull()?.trim().orEmpty()
        if (cleanTitle.isBlank()) return null
        val cacheKey = "${normalizeSongKey(cleanTitle)}|${leadArtist.lowercase()}"
        videoMetaCache[cacheKey]?.let { return it }
        val missedAt = videoMetaMisses[cacheKey]
        if (missedAt != null && System.currentTimeMillis() - missedAt < 10 * 60_000L) {
            return null
        }

        val query = "$cleanTitle $leadArtist".trim()
        val match = executeYtmSearch(query, null)
            ?.let { parseVideoFallbackJson(it, cleanTitle, cleanArtist) }

        if (match != null) {
            videoMetaCache[cacheKey] = match
        } else {
            videoMetaMisses[cacheKey] = System.currentTimeMillis()
        }
        return match
    }

    suspend fun fetchAlbumTracks(
        browseId: String,
        albumTitle: String,
        albumArtist: String,
        albumArtworkUrl: String?
    ): List<Track> = withContext(Dispatchers.IO) {
        if (browseId.isBlank()) return@withContext emptyList()
        albumTracksCache[browseId]?.let { cached ->
            if (cached.isNotEmpty()) return@withContext cached
        }

        val stubs = runCatching {
            val payload = JSONObject()
                .put("context", buildWebRemixContext())
                .put("browseId", browseId)
                .toString()

            val request = Request.Builder()
                .url(YTM_BROWSE_URL)
                .post(payload.toRequestBody(jsonMediaType))
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
                .header("Referer", "https://music.youtube.com/")
                .header("Origin", "https://music.youtube.com")
                .header("Accept", "application/json")
                .build()

            NetworkModule.okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val raw = response.body?.string().orEmpty()
                parseAlbumTracksJson(raw)
            }
        }.getOrDefault(emptyList())

        val effectiveStubs = if (stubs.isNotEmpty()) stubs.take(18) else emptyList()
        val semaphore = Semaphore(4)
        val resolved = coroutineScope {
            effectiveStubs.map { stub ->
                async {
                    semaphore.withPermit {
                        resolveStubToPlayableTrack(
                            stub = stub,
                            albumTitle = albumTitle,
                            albumArtist = albumArtist,
                            albumArtworkUrl = albumArtworkUrl
                        )
                    }
                }
            }.awaitAll().filterNotNull()
        }

        if (resolved.isNotEmpty()) {
            albumTracksCache[browseId] = resolved
            return@withContext resolved
        }

        // Direct fallback search by album title + artist if browse stubs yielded no tracks
        val fallbackSongs = JioSaavnHelper.searchFullLengthSongs("$albumTitle $albumArtist", limit = 15)
            .map { track ->
                track.copy(
                    album = albumTitle,
                    artworkUrl = track.artworkUrl ?: albumArtworkUrl
                )
            }
        if (fallbackSongs.isNotEmpty()) {
            albumTracksCache[browseId] = fallbackSongs
        }
        fallbackSongs
    }

    private suspend fun resolveStubToPlayableTrack(
        stub: YtMusicTrackStub,
        albumTitle: String,
        albumArtist: String,
        albumArtworkUrl: String?
    ): Track? {
        val artistQuery = stub.artist.ifBlank { albumArtist }.split(",").firstOrNull()?.trim().orEmpty()
        val cleanTitle = cleanTrackDisplayTitle(stub.title)
        val targetKey = normalizeSongKey(stub.title)
        val effectiveArtist = stub.artist.ifBlank { albumArtist }
            .takeIf { it.isNotBlank() && !it.equals("Various Artists", ignoreCase = true) }
            .orEmpty()
        val saavnCandidates = JioSaavnHelper.searchFullLengthSongs("$cleanTitle $artistQuery", limit = 6)
        val saavnMatch = saavnCandidates.firstOrNull { cand ->
            val keyMatches = normalizeSongKey(cand.title) == targetKey
            val artistOk = effectiveArtist.isBlank() || artistsShareToken(cand.artist, effectiveArtist)
            keyMatches && artistOk
        } ?: saavnCandidates.firstOrNull { cand ->
            val looseTitleOk = titlesLooselyMatch(cand.title, stub.title)
            val artistOk = effectiveArtist.isBlank() || artistsShareToken(cand.artist, effectiveArtist)
            looseTitleOk && artistOk
        }

        // Preserve each song's individual artwork instead of sharing a single cover across every track
        val normalizedAlbumArt = albumArtworkUrl?.trim()
        val stubDistinctArt = stub.artworkUrl
            ?.trim()
            ?.takeIf { it.isNotBlank() && !isGenericCompilationArtwork(it) && it != normalizedAlbumArt }
        val ytmSingleArt = if (stubDistinctArt == null) {
            runCatching { searchSongMetadata(cleanTitle, effectiveArtist)?.artworkUrl }
                .getOrNull()
                ?.takeIf { it.isNotBlank() && !isGenericCompilationArtwork(it) }
        } else null

        if (saavnMatch != null) {
            val saavnDistinctArt = saavnMatch.artworkUrl
                ?.takeIf { !isGenericCompilationArtwork(it, saavnMatch.album) && it != normalizedAlbumArt }
            val perSongArt = stubDistinctArt
                ?: ytmSingleArt
                ?: saavnDistinctArt
                ?: stub.artworkUrl?.takeIf { it.isNotBlank() }
                ?: saavnMatch.artworkUrl
                ?: stub.videoId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }
                ?: albumArtworkUrl
            return saavnMatch.copy(
                title = stub.title.ifBlank { saavnMatch.title },
                artist = stub.artist.ifBlank { saavnMatch.artist },
                album = albumTitle.ifBlank { saavnMatch.album },
                durationSec = if (stub.durationSec > 0L) stub.durationSec else saavnMatch.durationSec,
                artworkUrl = perSongArt,
                youtubeVideoId = stub.videoId ?: saavnMatch.youtubeVideoId
            )
        }

        val itunesMatch = runCatching {
            NetworkModule.itunesApi.searchSongs(term = "$cleanTitle $artistQuery", limit = 6).results
                .firstOrNull { dto ->
                    val stream = dto.previewUrl
                    val candTitle = dto.trackName.orEmpty()
                    val candArtist = dto.artistName.orEmpty()
                    val candAlbum = dto.collectionName.orEmpty()
                    val titleOk = normalizeSongKey(candTitle) == targetKey || titlesLooselyMatch(candTitle, stub.title)
                    val artistOk = effectiveArtist.isBlank() || artistsShareToken(candArtist, effectiveArtist)
                    !stream.isNullOrBlank() &&
                        !isJunkCompilationAlbum(candAlbum, candArtist) &&
                        titleOk &&
                        artistOk
                }
        }.getOrNull() ?: return null

        val stream = itunesMatch.previewUrl ?: return null
        val itunesArt = itunesMatch.artworkUrl100?.replace("100x100bb", "600x600bb")
        val perSongArt = stubDistinctArt
            ?: ytmSingleArt
            ?: itunesArt
            ?: stub.videoId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }
            ?: albumArtworkUrl
        return Track(
            id = "ytm_${stub.videoId ?: itunesMatch.trackId ?: cleanTitle.hashCode()}",
            title = stub.title.ifBlank { itunesMatch.trackName ?: cleanTitle },
            artist = stub.artist.ifBlank { itunesMatch.artistName ?: artistQuery },
            album = albumTitle,
            durationSec = 30L,
            artworkUrl = perSongArt,
            streamUrl = stream,
            youtubeVideoId = stub.videoId,
            genre = itunesMatch.primaryGenreName ?: "Bollywood",
            source = TrackSource.ITUNES
        )
    }

    private fun extractAlbumBrowseIdFromEndpoint(endpointHolder: JsonObject?): String? {
        if (endpointHolder == null) return null
        val direct = (endpointHolder["browseEndpoint"] as? JsonObject)
            ?.get("browseId")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.startsWith("MPREb_") || it.startsWith("OLAK5uy_") }
        if (direct != null) return direct
        val nestedNav = (endpointHolder["navigationEndpoint"] as? JsonObject)
            ?.get("browseEndpoint")?.let { it as? JsonObject }
            ?.get("browseId")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.startsWith("MPREb_") || it.startsWith("OLAK5uy_") }
        return nestedNav
    }

    private fun extractAlbumBrowseId(renderer: JsonObject): String? {
        extractAlbumBrowseIdFromEndpoint(renderer["navigationEndpoint"] as? JsonObject)?.let { return it }
        extractAlbumBrowseIdFromEndpoint(renderer["onTap"] as? JsonObject)?.let { return it }

        val titleRuns = (renderer["title"] as? JsonObject)?.get("runs") as? JsonArray
        if (titleRuns != null) {
            for (run in titleRuns) {
                extractAlbumBrowseIdFromEndpoint(run as? JsonObject)?.let { return it }
            }
        }

        val flexColumns = renderer["flexColumns"] as? JsonArray
        if (flexColumns != null) {
            for (col in flexColumns) {
                val runs = (col as? JsonObject)
                    ?.get("musicResponsiveListItemFlexColumnRenderer")?.let { it as? JsonObject }
                    ?.get("text")?.let { it as? JsonObject }
                    ?.get("runs") as? JsonArray
                    ?: continue
                for (run in runs) {
                    extractAlbumBrowseIdFromEndpoint(run as? JsonObject)?.let { return it }
                }
            }
        }

        val menuItems = (renderer["menu"] as? JsonObject)
            ?.get("menuRenderer")?.let { it as? JsonObject }
            ?.get("items") as? JsonArray
        if (menuItems != null) {
            for (item in menuItems) {
                val menuItem = (item as? JsonObject)?.get("menuNavigationItemRenderer") as? JsonObject
                extractAlbumBrowseIdFromEndpoint(menuItem)?.let { return it }
            }
        }
        return null
    }

    internal fun parseSearchAlbumsJson(
        rawJson: String,
        limit: Int = 8,
        allowCompilations: Boolean = false
    ): List<AlbumCollection> {
        val root = runCatching { Json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return emptyList()
        val listRenderers = mutableListOf<JsonObject>()
        collectJsonRenderers(root, "musicResponsiveListItemRenderer", listRenderers)
        val twoRowRenderers = mutableListOf<JsonObject>()
        collectJsonRenderers(root, "musicTwoRowItemRenderer", twoRowRenderers)

        val candidates = mutableListOf<Pair<Boolean, AlbumCollection>>()
        val seenTitles = HashSet<String>()

        for (renderer in listRenderers) {
            val browseId = extractAlbumBrowseId(renderer) ?: continue

            val flexColumns = renderer["flexColumns"] as? JsonArray ?: continue
            val title = extractRunsText(
                (flexColumns.getOrNull(0) as? JsonObject)
                    ?.get("musicResponsiveListItemFlexColumnRenderer")?.let { it as? JsonObject }
                    ?.get("text") as? JsonObject
            ).trim()
            if (title.isBlank()) continue

            val subtitleText = extractRunsText(
                (flexColumns.getOrNull(1) as? JsonObject)
                    ?.get("musicResponsiveListItemFlexColumnRenderer")?.let { it as? JsonObject }
                    ?.get("text") as? JsonObject
            )
            val tokens = subtitleText.split("•", "·").map { it.trim() }.filter { it.isNotBlank() }
            val isSingle = tokens.any { it.equals("Single", ignoreCase = true) }
            val filteredTokens = tokens.filterNot {
                it.equals("Album", ignoreCase = true) ||
                    it.equals("EP", ignoreCase = true) ||
                    it.equals("Single", ignoreCase = true)
            }
            val year = filteredTokens.firstOrNull { yearRegex.matches(it) }
                ?: yearRegex.find(subtitleText)?.groupValues?.getOrNull(1).orEmpty()
            val artist = filteredTokens.firstOrNull { !yearRegex.matches(it) }
                ?.ifBlank { "Various Artists" }
                ?: "Various Artists"

            if (!allowCompilations && isJunkCompilationAlbum(title, artist)) continue
            val normalizedKey = title.lowercase()
            if (!seenTitles.add(normalizedKey)) continue

            val artUrl = upgradeYtThumbUrl(extractBestThumbnail(renderer))
            candidates.add(
                isSingle to AlbumCollection(
                    id = "ytm_album_$browseId",
                    title = title,
                    artist = artist,
                    artworkUrl = artUrl,
                    subtitle = if (year.isNotBlank()) "Arythm Studio · $year" else "Arythm Studio · Album",
                    year = year,
                    tracks = emptyList(),
                    browseId = browseId,
                    sourceLabel = "Arythm Studio"
                )
            )
        }

        for (renderer in twoRowRenderers) {
            val browseId = extractAlbumBrowseId(renderer) ?: continue
            val title = extractRunsText(renderer["title"] as? JsonObject).trim()
            if (title.isBlank()) continue
            val subtitleText = extractRunsText(renderer["subtitle"] as? JsonObject)
            val tokens = subtitleText.split("•", "·").map { it.trim() }.filter { it.isNotBlank() }
            val isSingle = tokens.any { it.equals("Single", ignoreCase = true) }
            val filteredTokens = tokens.filterNot {
                it.equals("Album", ignoreCase = true) ||
                    it.equals("EP", ignoreCase = true) ||
                    it.equals("Single", ignoreCase = true)
            }
            val year = filteredTokens.firstOrNull { yearRegex.matches(it) }
                ?: yearRegex.find(subtitleText)?.groupValues?.getOrNull(1).orEmpty()
            val artist = filteredTokens.firstOrNull { !yearRegex.matches(it) }
                ?.ifBlank { "Various Artists" }
                ?: "Various Artists"

            if (!allowCompilations && isJunkCompilationAlbum(title, artist)) continue
            val normalizedKey = title.lowercase()
            if (!seenTitles.add(normalizedKey)) continue

            val artUrl = upgradeYtThumbUrl(extractBestThumbnailFromNode(renderer["thumbnailRenderer"] as? JsonObject))
            candidates.add(
                isSingle to AlbumCollection(
                    id = "ytm_album_$browseId",
                    title = title,
                    artist = artist,
                    artworkUrl = artUrl,
                    subtitle = if (year.isNotBlank()) "Arythm Studio · $year" else "Arythm Studio · Album",
                    year = year,
                    tracks = emptyList(),
                    browseId = browseId,
                    sourceLabel = "Arythm Studio"
                )
            )
        }

        // Prefer full Album / EP releases over Singles whenever full albums are available
        val fullAlbums = candidates.filter { !it.first }.map { it.second }
        val finalAlbums = if (fullAlbums.isNotEmpty()) fullAlbums else candidates.map { it.second }
        return finalAlbums.take(limit)
    }

    internal fun parseSongMetadataJson(
        rawJson: String,
        targetTitle: String,
        targetArtist: String,
        includeTopResult: Boolean = false
    ): YtMusicSongMatch? {
        val root = runCatching { Json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return null
        val targetKey = normalizeSongKey(targetTitle)
        val cleanTargetArtist = targetArtist.trim()
            .takeIf {
                !it.equals("Bollywood Artist", true) &&
                    !it.equals("Unknown", true) &&
                    !it.equals("Unknown Artist", true) &&
                    !it.equals("Various Artists", true)
            }
            .orEmpty()
        val wantNoise = songNoiseRegex.containsMatchIn(targetTitle)
        var bestMatch: YtMusicSongMatch? = null
        var bestScore = -1

        if (includeTopResult) {
            val topCards = mutableListOf<JsonObject>()
            collectJsonRenderers(root, "musicCardShelfRenderer", topCards)
            for (card in topCards) {
                val cardTitle = extractRunsText(card["title"] as? JsonObject).trim()
                if (cardTitle.isBlank()) continue
                if (!wantNoise && songNoiseRegex.containsMatchIn(cardTitle)) continue
                val candKey = normalizeSongKey(cardTitle)
                val titleExact = candKey.isNotEmpty() && candKey == targetKey
                val titleLoose = !titleExact && targetKey.length >= 7 && titlesLooselyMatch(cardTitle, targetTitle)
                if (!titleExact && !titleLoose) continue

                val subText = extractRunsText(card["subtitle"] as? JsonObject)
                val rawTokens = subText.split("•", "·").map { it.trim() }.filter { it.isNotBlank() }
                if (rawTokens.any {
                        it.equals("Playlist", true) ||
                            it.equals("Podcast", true) ||
                            it.equals("Episode", true) ||
                            it.equals("Artist", true) ||
                            it.equals("Album", true) ||
                            it.equals("Video", true)
                    }
                ) continue

                val subTokens = rawTokens.filterNot { token ->
                    token.equals("Song", ignoreCase = true) ||
                        token.equals("Single", ignoreCase = true) ||
                        token.equals("EP", ignoreCase = true) ||
                        token.contains("plays", ignoreCase = true) ||
                        token.contains("views", ignoreCase = true) ||
                        yearRegex.matches(token) ||
                        (token.contains(":") && token.replace(":", "").all(Char::isDigit))
                }
                val artist = subTokens.firstOrNull().orEmpty()
                val artistMatches = if (cleanTargetArtist.isBlank()) {
                    artist.isNotBlank()
                } else {
                    artist.isNotBlank() && artistsShareToken(artist, cleanTargetArtist)
                }
                if (cleanTargetArtist.isNotBlank() && !artistMatches) continue

                val album = subTokens.getOrNull(1).orEmpty()
                if (album.isNotBlank() && isJunkCompilationAlbum(album, artist)) continue
                val artUrl = upgradeYtThumbUrl(extractSquareYtmArtFromNode(card["thumbnail"] as? JsonObject)) ?: continue
                if (isGenericCompilationArtwork(artUrl, album)) continue
                val videoId = (card["onTap"] as? JsonObject)
                    ?.get("watchEndpoint")?.let { it as? JsonObject }
                    ?.get("videoId")?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.isNotBlank() }
                val score = (if (titleExact) 12 else 4) +
                    (if (!isVersionNoiseTitle(cardTitle)) 3 else 0) +
                    (if (artistMatches) 4 else 0) +
                    (if (album.isNotBlank()) 3 else 0)
                if (score > bestScore) {
                    bestScore = score
                    bestMatch = YtMusicSongMatch(
                        title = cardTitle,
                        artist = artist.ifBlank { cleanTargetArtist },
                        album = album,
                        artworkUrl = artUrl,
                        videoId = videoId
                    )
                }
            }
        }

        val renderers = extractSongRenderers(root)
        for (renderer in renderers) {
            val flexColumns = renderer["flexColumns"] as? JsonArray ?: continue
            val title = extractRunsText(
                (flexColumns.getOrNull(0) as? JsonObject)
                    ?.get("musicResponsiveListItemFlexColumnRenderer")?.let { it as? JsonObject }
                    ?.get("text") as? JsonObject
            ).trim()
            if (title.isBlank()) continue
            if (!wantNoise && songNoiseRegex.containsMatchIn(title)) continue

            val candKey = normalizeSongKey(title)
            val titleExact = candKey.isNotEmpty() && candKey == targetKey
            val titleLoose = !titleExact && targetKey.length >= 7 && titlesLooselyMatch(title, targetTitle)
            if (!titleExact && !titleLoose) continue

            val sub1 = extractRunsText(
                (flexColumns.getOrNull(1) as? JsonObject)
                    ?.get("musicResponsiveListItemFlexColumnRenderer")?.let { it as? JsonObject }
                    ?.get("text") as? JsonObject
            )
            val rawTokens = sub1.split("•", "·").map { it.trim() }.filter { it.isNotBlank() }
            val isExplicitVideo = rawTokens.any { it.equals("Video", ignoreCase = true) }
            val isPlaylistOrPodcast = rawTokens.any {
                it.equals("Playlist", ignoreCase = true) ||
                    it.equals("Podcast", ignoreCase = true) ||
                    it.equals("Episode", ignoreCase = true)
            }
            if (isPlaylistOrPodcast) continue

            val subTokens = rawTokens.filterNot { token ->
                token.equals("Song", ignoreCase = true) ||
                    token.equals("Video", ignoreCase = true) ||
                    token.equals("Single", ignoreCase = true) ||
                    token.equals("EP", ignoreCase = true) ||
                    token.equals("Album", ignoreCase = true) ||
                    token.contains("plays", ignoreCase = true) ||
                    token.contains("views", ignoreCase = true) ||
                    yearRegex.matches(token) ||
                    (token.contains(":") && token.replace(":", "").all(Char::isDigit))
            }

            val artist = subTokens.firstOrNull().orEmpty()
            val artistMatches = if (cleanTargetArtist.isBlank()) {
                artist.isNotBlank()
            } else {
                artist.isNotBlank() && artistsShareToken(artist, cleanTargetArtist)
            }
            // Never accept a song with a mismatched artist when targetArtist is known
            if (cleanTargetArtist.isNotBlank() && !artistMatches) continue

            val album = subTokens.getOrNull(1).orEmpty()
            if (isExplicitVideo && album.isBlank()) continue
            if (album.isNotBlank() && isJunkCompilationAlbum(album, artist)) continue

            val artUrl = upgradeYtThumbUrl(extractBestThumbnail(renderer, requireSquare = true)) ?: continue
            if (isGenericCompilationArtwork(artUrl, album)) continue

            val videoId = (renderer["playlistItemData"] as? JsonObject)
                ?.get("videoId")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?: findNestedVideoId(renderer)

            val cleanStudioTitle = !isVersionNoiseTitle(title)
            val score = (if (titleExact) 10 else 2) +
                (if (cleanStudioTitle) 3 else 0) +
                (if (artistMatches) 4 else 0) +
                (if (album.isNotBlank()) 3 else 0) +
                (if (!isExplicitVideo) 2 else 0)

            val minRequiredScore = if (cleanTargetArtist.isNotBlank()) 13 else 11
            if (score >= minRequiredScore && score > bestScore) {
                bestScore = score
                bestMatch = YtMusicSongMatch(
                    title = title,
                    artist = artist.ifBlank { cleanTargetArtist },
                    album = album,
                    artworkUrl = artUrl,
                    videoId = videoId
                )
            }
        }
        return bestMatch
    }

    internal fun parseVideoFallbackJson(
        rawJson: String,
        targetTitle: String,
        targetArtist: String
    ): YtMusicSongMatch? {
        val root = runCatching { Json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return null
        val targetKey = normalizeSongKey(targetTitle)
        val cleanTargetArtist = targetArtist.trim()
            .takeIf {
                !it.equals("Bollywood Artist", true) &&
                    !it.equals("Unknown", true) &&
                    !it.equals("Unknown Artist", true) &&
                    !it.equals("Various Artists", true)
            }
            .orEmpty()
        val wantNoise = songNoiseRegex.containsMatchIn(targetTitle)

        val renderers = mutableListOf<JsonObject>()
        collectJsonRenderers(root, "musicResponsiveListItemRenderer", renderers)

        var bestMatch: YtMusicSongMatch? = null
        var bestScore = -1
        for (renderer in renderers) {
            val flexColumns = renderer["flexColumns"] as? JsonArray ?: continue
            val title = extractRunsText(
                (flexColumns.getOrNull(0) as? JsonObject)
                    ?.get("musicResponsiveListItemFlexColumnRenderer")?.let { it as? JsonObject }
                    ?.get("text") as? JsonObject
            ).trim()
            if (title.isBlank()) continue
            if (!wantNoise && songNoiseRegex.containsMatchIn(title)) continue

            val candKey = normalizeSongKey(title)
            val titleExact = candKey.isNotEmpty() && candKey == targetKey
            val titleLoose = !titleExact && targetKey.length >= 6 && titlesLooselyMatch(title, targetTitle)
            if (!titleExact && !titleLoose) continue

            val sub1 = extractRunsText(
                (flexColumns.getOrNull(1) as? JsonObject)
                    ?.get("musicResponsiveListItemFlexColumnRenderer")?.let { it as? JsonObject }
                    ?.get("text") as? JsonObject
            )
            val rawTokens = sub1.split("•", "·").map { it.trim() }.filter { it.isNotBlank() }
            if (rawTokens.any {
                    it.equals("Playlist", true) ||
                        it.equals("Podcast", true) ||
                        it.equals("Episode", true) ||
                        it.equals("Album", true)
                }
            ) continue

            val artist = rawTokens.firstOrNull { token ->
                !token.equals("Video", true) &&
                    !token.equals("Song", true) &&
                    !token.contains("views", true) &&
                    !token.contains("plays", true) &&
                    !yearRegex.matches(token)
            }.orEmpty()

            val artistInSub = cleanTargetArtist.isNotBlank() && artistsShareToken(artist, cleanTargetArtist)
            val artistInTitle = cleanTargetArtist.isNotBlank() && artistsShareToken(title, cleanTargetArtist)
            val officialLabelOrTopic = artist.contains("topic", true) ||
                artist.contains("t-series", true) ||
                artist.contains("sony", true) ||
                artist.contains("zee", true) ||
                artist.contains("tips", true) ||
                artist.contains("saregama", true) ||
                artist.contains("yrf", true) ||
                artist.contains("speed records", true) ||
                artist.contains("vevo", true)
            if (cleanTargetArtist.isNotBlank() && !artistInSub && !artistInTitle && !(officialLabelOrTopic && titleExact)) {
                continue
            }

            val videoId = (renderer["playlistItemData"] as? JsonObject)
                ?.get("videoId")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.length == 11 }
                ?: findNestedVideoId(renderer)?.takeIf { it.length == 11 }
            val rawThumb = upgradeYtThumbUrl(extractBestThumbnail(renderer, requireSquare = false))
            val artUrl = when {
                rawThumb != null && (rawThumb.contains("lh3.googleusercontent.com") || rawThumb.contains("ggpht.com")) -> rawThumb
                videoId != null -> "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                else -> rawThumb
            } ?: continue
            if (isGenericCompilationArtwork(artUrl, "")) continue

            val isSquareArt = artUrl.contains("lh3.googleusercontent.com") || artUrl.contains("ggpht.com")
            val score = (if (titleExact) 14 else 5) +
                (if (artistInSub || artistInTitle) 8 else 2) +
                (if (isSquareArt) 6 else 0) +
                (if (!isVersionNoiseTitle(title)) 3 else 0)
            if (score > bestScore) {
                bestScore = score
                bestMatch = YtMusicSongMatch(
                    title = title,
                    artist = artist.ifBlank { cleanTargetArtist },
                    album = "",
                    artworkUrl = artUrl,
                    videoId = videoId
                )
            }
        }
        return bestMatch
    }

    private fun extractSquareYtmArtFromNode(node: JsonObject?): String? {
        val thumbs = node
            ?.get("musicThumbnailRenderer")?.let { it as? JsonObject }
            ?.get("thumbnail")?.let { it as? JsonObject }
            ?.get("thumbnails") as? JsonArray
            ?: return null
        var bestUrl: String? = null
        var bestW = -1
        for (item in thumbs) {
            val obj = item as? JsonObject ?: continue
            val url = obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") } ?: continue
            if (!url.contains("lh3.googleusercontent.com", true) && !url.contains("ggpht.com", true)) continue
            val w = obj["width"]?.jsonPrimitive?.intOrNull ?: 0
            val h = obj["height"]?.jsonPrimitive?.intOrNull ?: 0
            if (w > 0 && h > 0 && kotlin.math.abs(w - h) > 24) continue
            if (w >= bestW) {
                bestW = w
                bestUrl = url
            }
        }
        return bestUrl
    }

    private fun extractSongRenderers(root: JsonObject): List<JsonObject> {
        val shelves = mutableListOf<JsonObject>()
        collectJsonRenderers(root, "musicShelfRenderer", shelves)
        if (shelves.isEmpty()) {
            val fallback = mutableListOf<JsonObject>()
            collectJsonRenderers(root, "musicResponsiveListItemRenderer", fallback)
            return fallback
        }
        val preferred = mutableListOf<JsonObject>()
        val fallback = mutableListOf<JsonObject>()
        for (shelf in shelves) {
            val shelfTitle = extractRunsText(shelf["title"] as? JsonObject).trim().lowercase()
            if (shelfTitle.contains("video") ||
                shelfTitle.contains("playlist") ||
                shelfTitle.contains("podcast") ||
                shelfTitle.contains("episode") ||
                shelfTitle.contains("artist") ||
                shelfTitle.contains("profile")
            ) {
                continue
            }
            val items = mutableListOf<JsonObject>()
            collectJsonRenderers(shelf, "musicResponsiveListItemRenderer", items)
            if (shelfTitle == "songs" || shelfTitle.isBlank()) {
                preferred.addAll(items)
            } else {
                fallback.addAll(items)
            }
        }
        return if (preferred.isNotEmpty()) preferred else fallback
    }

    private fun extractBestThumbnailFromNode(node: JsonObject?): String? {
        val thumbs = node
            ?.get("musicThumbnailRenderer")?.let { it as? JsonObject }
            ?.get("thumbnail")?.let { it as? JsonObject }
            ?.get("thumbnails") as? JsonArray
            ?: return null
        if (thumbs.isEmpty()) return null
        var bestUrl: String? = null
        var bestW = -1
        for (item in thumbs) {
            val obj = item as? JsonObject ?: continue
            val url = obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") } ?: continue
            val w = obj["width"]?.jsonPrimitive?.intOrNull ?: 0
            if (w >= bestW) {
                bestW = w
                bestUrl = url
            }
        }
        return bestUrl
    }

    internal fun parseAlbumTracksJson(rawJson: String): List<YtMusicTrackStub> {
        val root = runCatching { Json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return emptyList()
        val headerArtists = extractHeaderSubtitleArtist(root)
        val renderers = mutableListOf<JsonObject>()
        collectJsonRenderers(root, "musicResponsiveListItemRenderer", renderers)

        val tracks = mutableListOf<YtMusicTrackStub>()
        val seenKeys = HashSet<String>()
        for (renderer in renderers) {
            val videoId = (renderer["playlistItemData"] as? JsonObject)
                ?.get("videoId")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?: findNestedVideoId(renderer)

            val flexColumns = renderer["flexColumns"] as? JsonArray ?: continue
            val title = extractRunsText(
                (flexColumns.getOrNull(0) as? JsonObject)
                    ?.get("musicResponsiveListItemFlexColumnRenderer")?.let { it as? JsonObject }
                    ?.get("text") as? JsonObject
            ).trim()
            if (title.isBlank()) continue
            val key = normalizeSongKey(title).ifBlank { title.lowercase() }
            if (!seenKeys.add(key)) continue

            val sub1 = extractRunsText(
                (flexColumns.getOrNull(1) as? JsonObject)
                    ?.get("musicResponsiveListItemFlexColumnRenderer")?.let { it as? JsonObject }
                    ?.get("text") as? JsonObject
            )
            val fixedCols = renderer["fixedColumns"] as? JsonArray
            val fixedDurationText = (fixedCols?.getOrNull(0) as? JsonObject)
                ?.get("musicResponsiveListItemFixedColumnRenderer")?.let { it as? JsonObject }
                ?.get("text")?.let { it as? JsonObject }
                ?.let { extractRunsText(it) }
                .orEmpty()

            val subTokens = sub1.split("•", "·").map { it.trim() }.filter { it.isNotBlank() }
            val durationFromSub = subTokens.firstOrNull { it.contains(":") && it.replace(":", "").all(Char::isDigit) }
            val durationSec = parseDurationToSec(fixedDurationText.ifBlank { durationFromSub.orEmpty() })
            val artist = subTokens
                .filterNot { it.contains("plays", ignoreCase = true) || (it.contains(":") && it.replace(":", "").all(Char::isDigit)) }
                .joinToString(", ")
                .ifBlank { headerArtists }
                .ifBlank { "Various Artists" }

            val trackArt = upgradeYtThumbUrl(extractBestThumbnail(renderer))
                ?: videoId?.takeIf { it.length == 11 }?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }

            tracks.add(
                YtMusicTrackStub(
                    title = title,
                    artist = artist,
                    durationSec = durationSec,
                    videoId = videoId,
                    artworkUrl = trackArt
                )
            )
        }
        return tracks
    }

    private fun extractHeaderSubtitleArtist(root: JsonObject): String {
        val headers = mutableListOf<JsonObject>()
        collectJsonRenderers(root, "musicResponsiveHeaderRenderer", headers)
        val header = headers.firstOrNull() ?: return ""
        val subtitle = extractRunsText(header["subtitle"] as? JsonObject)
        return subtitle.split("•", "·")
            .map { it.trim() }
            .firstOrNull {
                it.isNotBlank() &&
                    !it.equals("Album", ignoreCase = true) &&
                    !it.equals("EP", ignoreCase = true) &&
                    !yearRegex.matches(it)
            }.orEmpty()
    }

    private fun collectJsonRenderers(node: JsonElement?, targetKey: String, out: MutableList<JsonObject>) {
        when (node) {
            is JsonObject -> {
                val matched = node[targetKey] as? JsonObject
                if (matched != null) {
                    out.add(matched)
                }
                for ((k, v) in node) {
                    if (k != targetKey) {
                        collectJsonRenderers(v, targetKey, out)
                    }
                }
            }
            is JsonArray -> {
                for (item in node) {
                    collectJsonRenderers(item, targetKey, out)
                }
            }
            else -> Unit
        }
    }

    private fun extractRunsText(textObj: JsonObject?): String {
        if (textObj == null) return ""
        val simple = textObj["simpleText"]?.jsonPrimitive?.contentOrNull
        if (!simple.isNullOrBlank()) return simple
        val runs = textObj["runs"] as? JsonArray ?: return ""
        return runs.mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull }
            .joinToString("")
    }

    private fun extractBestThumbnail(renderer: JsonObject, requireSquare: Boolean = false): String? {
        val thumbs = (renderer["thumbnail"] as? JsonObject)
            ?.get("musicThumbnailRenderer")?.let { it as? JsonObject }
            ?.get("thumbnail")?.let { it as? JsonObject }
            ?.get("thumbnails") as? JsonArray
            ?: return null
        if (thumbs.isEmpty()) return null
        var bestUrl: String? = null
        var bestW = -1
        for (item in thumbs) {
            val obj = item as? JsonObject ?: continue
            val url = obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") } ?: continue
            if (requireSquare) {
                if (url.contains("i.ytimg.com", ignoreCase = true) || url.contains("img.youtube.com", ignoreCase = true)) {
                    continue
                }
                val isYtmArt = url.contains("lh3.googleusercontent.com", ignoreCase = true) || url.contains("ggpht.com", ignoreCase = true)
                if (!isYtmArt) continue
                val w = obj["width"]?.jsonPrimitive?.intOrNull ?: 0
                val h = obj["height"]?.jsonPrimitive?.intOrNull ?: 0
                if (w > 0 && h > 0 && kotlin.math.abs(w - h) > 24) continue
            }
            val w = obj["width"]?.jsonPrimitive?.intOrNull ?: 0
            if (w >= bestW) {
                bestW = w
                bestUrl = url
            }
        }
        return bestUrl
    }

    private fun upgradeYtThumbUrl(url: String?): String? {
        val clean = url?.trim()?.takeIf { it.startsWith("http") } ?: return null
        return if (clean.contains("lh3.googleusercontent.com") || clean.contains("ggpht.com")) {
            if (thumbSizeRegex.containsMatchIn(clean)) {
                thumbSizeRegex.replace(clean, "=w544-h544-l90-rj")
            } else {
                clean
            }
        } else {
            clean
        }
    }

    private fun findNestedVideoId(renderer: JsonObject): String? {
        val overlayId = (renderer["overlay"] as? JsonObject)
            ?.get("musicItemThumbnailOverlayRenderer")?.let { it as? JsonObject }
            ?.get("content")?.let { it as? JsonObject }
            ?.get("musicPlayButtonRenderer")?.let { it as? JsonObject }
            ?.get("playNavigationEndpoint")?.let { it as? JsonObject }
            ?.get("watchEndpoint")?.let { it as? JsonObject }
            ?.get("videoId")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
        if (overlayId != null) return overlayId

        val menuItems = (renderer["menu"] as? JsonObject)
            ?.get("menuRenderer")?.let { it as? JsonObject }
            ?.get("items") as? JsonArray
            ?: return null
        for (item in menuItems) {
            val vId = (item as? JsonObject)
                ?.get("menuNavigationItemRenderer")?.let { it as? JsonObject }
                ?.get("navigationEndpoint")?.let { it as? JsonObject }
                ?.get("watchEndpoint")?.let { it as? JsonObject }
                ?.get("videoId")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
            if (vId != null) return vId
        }
        return null
    }

    private fun parseDurationToSec(text: String): Long {
        val parts = text.trim().split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60L + parts[1]
            3 -> parts[0] * 3600L + parts[1] * 60L + parts[2]
            else -> 0L
        }
    }
}

object YouTubeLookupHelper {
    private val videoIdRegex = Regex(""""videoId":"([a-zA-Z0-9_-]{11})"""")
    private val watchIdRegex = Regex("""(?:watch\?v=|/videos/)([a-zA-Z0-9_-]{11})""")
    private val ytNoiseRegex = Regex(
        """\b(?:mashup|jukebox|megamix|karaoke|instrumental|8d audio|slowed|reverb|lofi|lo-fi|unplugged|reprise|remix|dj|cover|tribute|reaction|whatsapp|ringtone|status|sped up|nightcore|vlog|podcast|interview|making of|behind the scenes|shorts)\b""",
        RegexOption.IGNORE_CASE
    )
    private val songThumbCache = ConcurrentHashMap<String, YouTubeVideoMatch>()
    private val songThumbMisses = ConcurrentHashMap<String, Long>()

    fun findBestVideoId(query: String): String? = findCandidateVideoIds(query, limit = 1).firstOrNull()

    fun findSongThumbnailMatch(title: String, artist: String): YouTubeVideoMatch? {
        val cleanTitle = cleanTrackDisplayTitle(title)
        val cleanArtist = artist.trim()
            .takeIf {
                !it.equals("Bollywood Artist", true) &&
                    !it.equals("Unknown", true) &&
                    !it.equals("Unknown Artist", true) &&
                    !it.equals("Various Artists", true)
            }
            .orEmpty()
        val leadArtist = cleanArtist.split(",").firstOrNull()?.trim().orEmpty()
        if (cleanTitle.isBlank()) return null

        val cacheKey = "${normalizeSongKey(cleanTitle)}|${leadArtist.lowercase()}"
        songThumbCache[cacheKey]?.let { return it }
        val missedAt = songThumbMisses[cacheKey]
        if (missedAt != null && System.currentTimeMillis() - missedAt < 10 * 60_000L) {
            return null
        }

        val query = "$cleanTitle $leadArtist song".trim()
        val html = fetchYouTubeSearchHtml(query)
        val match = html?.let { parseSongThumbnailHtml(it, cleanTitle, cleanArtist) }
        if (match != null) {
            songThumbCache[cacheKey] = match
        } else {
            songThumbMisses[cacheKey] = System.currentTimeMillis()
        }
        return match
    }

    internal fun parseSongThumbnailHtml(
        html: String,
        targetTitle: String,
        targetArtist: String
    ): YouTubeVideoMatch? {
        if (html.isBlank()) return null
        val jsonText = extractYtInitialDataJson(html) ?: return null
        val root = runCatching { Json.parseToJsonElement(jsonText) as? JsonObject }.getOrNull() ?: return null
        val renderers = mutableListOf<JsonObject>()
        collectVideoRenderers(root, renderers)
        if (renderers.isEmpty()) return null

        val targetKey = normalizeSongKey(targetTitle)
        val cleanTargetArtist = targetArtist.trim()
            .takeIf {
                !it.equals("Bollywood Artist", true) &&
                    !it.equals("Unknown", true) &&
                    !it.equals("Unknown Artist", true) &&
                    !it.equals("Various Artists", true)
            }
            .orEmpty()
        val wantNoise = ytNoiseRegex.containsMatchIn(targetTitle)

        var best: YouTubeVideoMatch? = null
        var bestScore = -1
        for (vr in renderers) {
            val videoId = vr["videoId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.length == 11 } ?: continue
            val videoTitle = extractYtText(vr["title"] as? JsonObject).trim()
            if (videoTitle.isBlank()) continue
            if (!wantNoise && ytNoiseRegex.containsMatchIn(videoTitle)) continue

            val candKey = normalizeSongKey(videoTitle)
            val titleExact = candKey.isNotEmpty() && candKey == targetKey
            val titleContainsAll = targetKey.length >= 5 && candKey.contains(targetKey)
            val titleLoose = !titleExact && targetKey.length >= 6 && titlesLooselyMatch(videoTitle, targetTitle)
            if (!titleExact && !titleLoose && !titleContainsAll) continue

            val channel = extractYtText(
                (vr["ownerText"] as? JsonObject) ?: (vr["longBylineText"] as? JsonObject)
            ).trim()
            val lengthText = extractYtText(vr["lengthText"] as? JsonObject).trim()
            val durationSec = parseYtDuration(lengthText)

            val artistInChannel = cleanTargetArtist.isNotBlank() && artistsShareToken(channel, cleanTargetArtist)
            val artistInTitle = cleanTargetArtist.isNotBlank() && artistsShareToken(videoTitle, cleanTargetArtist)
            val isTopic = channel.endsWith("- Topic", ignoreCase = true)
            val isOfficialLabel = channel.contains("t-series", true) ||
                channel.contains("sony music", true) ||
                channel.contains("zee music", true) ||
                channel.contains("tips", true) ||
                channel.contains("saregama", true) ||
                channel.contains("yrf", true) ||
                channel.contains("speed records", true) ||
                channel.contains("vevo", true) ||
                videoTitle.contains("official", true)

            if (cleanTargetArtist.isNotBlank() && !artistInChannel && !artistInTitle && !(isTopic || isOfficialLabel)) {
                continue
            }

            val score = (if (titleExact) 25 else if (titleLoose) 16 else 10) +
                (if (artistInChannel || artistInTitle) 15 else 0) +
                (if (isTopic) 14 else if (isOfficialLabel) 8 else 0) +
                (if (!isVersionNoiseTitle(videoTitle)) 4 else 0)

            val minScore = if (cleanTargetArtist.isNotBlank()) 24 else 16
            if (score >= minScore && score > bestScore) {
                bestScore = score
                best = YouTubeVideoMatch(
                    videoId = videoId,
                    title = videoTitle,
                    channel = channel,
                    durationSec = durationSec,
                    thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                )
            }
        }
        return best
    }

    private fun extractYtInitialDataJson(html: String): String? {
        val markerIdx = listOf(
            html.indexOf("var ytInitialData = "),
            html.indexOf("window[\"ytInitialData\"] = "),
            html.indexOf("ytInitialData = ")
        ).firstOrNull { it >= 0 } ?: return null
        val braceStart = html.indexOf('{', markerIdx)
        if (braceStart < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in braceStart until html.length) {
            val ch = html[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && inString) {
                escaped = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (ch == '{') depth++
                else if (ch == '}') {
                    depth--
                    if (depth == 0) {
                        return html.substring(braceStart, i + 1)
                    }
                }
            }
        }
        return null
    }

    private fun collectVideoRenderers(node: JsonElement?, out: MutableList<JsonObject>) {
        when (node) {
            is JsonObject -> {
                val matched = node["videoRenderer"] as? JsonObject
                if (matched != null) out.add(matched)
                for ((k, v) in node) {
                    if (k != "videoRenderer") collectVideoRenderers(v, out)
                }
            }
            is JsonArray -> {
                for (item in node) collectVideoRenderers(item, out)
            }
            else -> Unit
        }
    }

    private fun extractYtText(textObj: JsonObject?): String {
        if (textObj == null) return ""
        val simple = textObj["simpleText"]?.jsonPrimitive?.contentOrNull
        if (!simple.isNullOrBlank()) return simple
        val runs = textObj["runs"] as? JsonArray ?: return ""
        return runs.mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull }
            .joinToString("")
    }

    private fun parseYtDuration(text: String): Long {
        val parts = text.trim().split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60L + parts[1]
            3 -> parts[0] * 3600L + parts[1] * 60L + parts[2]
            else -> 0L
        }
    }

    private fun fetchYouTubeSearchHtml(query: String): String? = runCatching {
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
            if (!response.isSuccessful) null else response.body?.string()
        }
    }.getOrNull()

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
