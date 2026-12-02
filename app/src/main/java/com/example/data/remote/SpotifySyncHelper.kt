package com.example.data.remote

import android.net.Uri
import android.util.Base64
import com.example.BuildConfig
import com.example.model.SpotifySyncProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.FormBody
import okhttp3.Request
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

data class SpotifyPkceChallenge(
    val codeVerifier: String,
    val codeChallenge: String,
    val state: String
)

data class SpotifyTokenResult(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSec: Long
)

data class SpotifyPublicScrapeResult(
    val displayName: String,
    val artists: List<String>,
    val tracks: List<String>
)

object SpotifySyncHelper {
    const val REDIRECT_URI = "arythm://spotify-callback"
    private const val ACCOUNTS_AUTHORIZE_URL = "https://accounts.spotify.com/authorize"
    private const val ACCOUNTS_TOKEN_URL = "https://accounts.spotify.com/api/token"
    private const val API_BASE = "https://api.spotify.com/v1"
    private const val SCOPES = "user-top-read user-read-recently-played playlist-read-private user-library-read"

    fun configuredBuildClientId(): String =
        BuildConfig.SPOTIFY_CLIENT_ID
            .trim()
            .takeIf { it.isNotBlank() && !it.contains("PLACEHOLDER", ignoreCase = true) }
            .orEmpty()

    fun generatePkceChallenge(): SpotifyPkceChallenge {
        val random = SecureRandom()
        val verifierBytes = ByteArray(48)
        random.nextBytes(verifierBytes)
        val verifier = encodeBase64UrlSafe(verifierBytes)
        val challenge = computeCodeChallengeS256(verifier)
        val stateBytes = ByteArray(16)
        random.nextBytes(stateBytes)
        val state = encodeBase64UrlSafe(stateBytes)
        return SpotifyPkceChallenge(
            codeVerifier = verifier,
            codeChallenge = challenge,
            state = state
        )
    }

    internal fun computeCodeChallengeS256(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(verifier.toByteArray(Charsets.US_ASCII))
        return encodeBase64UrlSafe(digest)
    }

    private fun encodeBase64UrlSafe(bytes: ByteArray): String {
        val androidEncoded = runCatching {
            Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        }.getOrNull()
        if (!androidEncoded.isNullOrBlank()) return androidEncoded

        // Pure JVM fallback for unit tests where android.util.Base64 returns null
        val table = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        val out = StringBuilder((bytes.size * 4 + 2) / 3)
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val hasB1 = i + 1 < bytes.size
            val hasB2 = i + 2 < bytes.size
            val b1 = if (hasB1) bytes[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) bytes[i + 2].toInt() and 0xFF else 0
            out.append(table[(b0 ushr 2) and 0x3F])
            out.append(table[((b0 and 0x03) shl 4) or ((b1 ushr 4) and 0x0F)])
            if (hasB1) out.append(table[((b1 and 0x0F) shl 2) or ((b2 ushr 6) and 0x03)])
            if (hasB2) out.append(table[b2 and 0x3F])
            i += 3
        }
        return out.toString()
    }

    fun buildAuthorizeUrl(
        clientId: String,
        codeChallenge: String,
        state: String,
        redirectUri: String = REDIRECT_URI
    ): String {
        fun enc(v: String) = URLEncoder.encode(v, "UTF-8")
        return "$ACCOUNTS_AUTHORIZE_URL?" +
            "client_id=${enc(clientId.trim())}" +
            "&response_type=code" +
            "&redirect_uri=${enc(redirectUri)}" +
            "&code_challenge_method=S256" +
            "&code_challenge=${enc(codeChallenge)}" +
            "&scope=${enc(SCOPES)}" +
            "&state=${enc(state)}" +
            "&show_dialog=true"
    }

    private val jsonParser = Json { ignoreUnknownKeys = true }

    suspend fun exchangeCodeForTokens(
        clientId: String,
        code: String,
        codeVerifier: String,
        redirectUri: String = REDIRECT_URI
    ): Result<SpotifyTokenResult> = withContext(Dispatchers.IO) {
        runCatching {
            val body = FormBody.Builder()
                .add("grant_type", "authorization_code")
                .add("code", code)
                .add("redirect_uri", redirectUri)
                .add("client_id", clientId.trim())
                .add("code_verifier", codeVerifier)
                .build()
            val request = Request.Builder()
                .url(ACCOUNTS_TOKEN_URL)
                .post(body)
                .header("Accept", "application/json")
                .build()
            NetworkModule.okHttpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val errDesc = runCatching {
                        jsonParser.parseToJsonElement(raw).jsonObject["error_description"]?.jsonPrimitive?.contentOrNull
                    }.getOrNull()
                    error(errDesc?.ifBlank { null } ?: "Spotify sign-in failed (HTTP ${response.code})")
                }
                val json = jsonParser.parseToJsonElement(raw).jsonObject
                val accessToken = json["access_token"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (accessToken.isBlank()) error("Spotify did not return an access token")
                SpotifyTokenResult(
                    accessToken = accessToken,
                    refreshToken = json["refresh_token"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
                    expiresInSec = json["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600L
                )
            }
        }
    }

    suspend fun refreshAccessToken(
        clientId: String,
        refreshToken: String
    ): Result<SpotifyTokenResult> = withContext(Dispatchers.IO) {
        runCatching {
            val body = FormBody.Builder()
                .add("grant_type", "refresh_token")
                .add("refresh_token", refreshToken)
                .add("client_id", clientId.trim())
                .build()
            val request = Request.Builder()
                .url(ACCOUNTS_TOKEN_URL)
                .post(body)
                .header("Accept", "application/json")
                .build()
            NetworkModule.okHttpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("Spotify token refresh failed (HTTP ${response.code})")
                }
                val json = jsonParser.parseToJsonElement(raw).jsonObject
                val accessToken = json["access_token"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (accessToken.isBlank()) error("Spotify refresh missing access token")
                SpotifyTokenResult(
                    accessToken = accessToken,
                    refreshToken = json["refresh_token"]?.jsonPrimitive?.contentOrNull?.trim()?.ifBlank { null } ?: refreshToken,
                    expiresInSec = json["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600L
                )
            }
        }
    }

    suspend fun fetchUserSpotifyTaste(
        accessToken: String,
        refreshToken: String = "",
        expiresAtMs: Long = System.currentTimeMillis() + 3600_000L,
        customClientId: String = ""
    ): Result<SpotifySyncProfile> = withContext(Dispatchers.IO) {
        runCatching {
            fun getEndpoint(url: String): String? {
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $accessToken")
                    .header("Accept", "application/json")
                    .build()
                return NetworkModule.okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) null else resp.body?.string()
                }
            }

            val (meRaw, topArtistsRaw, topTracksRaw, recentRaw) = coroutineScope {
                val meDef = async { getEndpoint("$API_BASE/me") }
                val artistsDef = async { getEndpoint("$API_BASE/me/top/artists?limit=15&time_range=short_term") }
                val tracksDef = async { getEndpoint("$API_BASE/me/top/tracks?limit=20&time_range=short_term") }
                val recentDef = async { getEndpoint("$API_BASE/me/player/recently-played?limit=20") }
                listOf(meDef.await(), artistsDef.await(), tracksDef.await(), recentDef.await())
            }

            if (meRaw == null && topArtistsRaw == null && topTracksRaw == null && recentRaw == null) {
                error("Could not read Spotify profile — please reconnect Spotify")
            }

            val displayName = meRaw?.let { raw ->
                runCatching {
                    jsonParser.parseToJsonElement(raw).jsonObject["display_name"]?.jsonPrimitive?.contentOrNull?.trim()
                }.getOrNull()
            }.orEmpty().ifBlank { "Spotify Listener" }

            val (parsedArtists, parsedGenres) = topArtistsRaw?.let { parseTopArtistsJson(it) }
                ?: (emptyList<String>() to emptyList())
            val topTracks = topTracksRaw?.let { parseTopTracksJson(it) }.orEmpty()
            val recentTracks = recentRaw?.let { parseRecentlyPlayedJson(it) }.orEmpty()

            val combinedTracks = (topTracks.map { it.first } + recentTracks.map { it.first })
                .distinctBy { it.lowercase() }
                .take(25)
            val derivedArtists = (parsedArtists + topTracks.mapNotNull { it.second } + recentTracks.mapNotNull { it.second })
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase() }
                .take(15)

            SpotifySyncProfile(
                isConnected = true,
                connectionMethod = "OAUTH",
                displayName = displayName,
                customClientId = customClientId,
                accessToken = accessToken,
                refreshToken = refreshToken,
                tokenExpiresAtMs = expiresAtMs,
                topArtists = derivedArtists,
                topTracks = combinedTracks,
                topGenres = parsedGenres.distinctBy { it.lowercase() }.take(10),
                syncedAtMs = System.currentTimeMillis()
            )
        }
    }

    internal fun parseTopArtistsJson(rawJson: String): Pair<List<String>, List<String>> {
        val items = runCatching {
            jsonParser.parseToJsonElement(rawJson).jsonObject["items"]?.jsonArray
        }.getOrNull() ?: return emptyList<String>() to emptyList()
        val artists = mutableListOf<String>()
        val genres = mutableListOf<String>()
        for (elem in items) {
            val obj = runCatching { elem.jsonObject }.getOrNull() ?: continue
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (name.isNotBlank()) artists.add(name)
            val genreArr = runCatching { obj["genres"]?.jsonArray }.getOrNull() ?: continue
            for (g in genreArr) {
                val genre = runCatching { g.jsonPrimitive.contentOrNull?.trim() }.getOrNull().orEmpty()
                if (genre.isNotBlank()) genres.add(genre)
            }
        }
        return artists.distinctBy { it.lowercase() } to genres.distinctBy { it.lowercase() }
    }

    internal fun parseTopTracksJson(rawJson: String): List<Pair<String, String?>> {
        val items = runCatching {
            jsonParser.parseToJsonElement(rawJson).jsonObject["items"]?.jsonArray
        }.getOrNull() ?: return emptyList()
        return items.mapNotNull { elem ->
            val obj = runCatching { elem.jsonObject }.getOrNull() ?: return@mapNotNull null
            val title = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (title.isBlank()) return@mapNotNull null
            val artist = runCatching {
                obj["artists"]?.jsonArray?.firstOrNull()?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull?.trim()
            }.getOrNull().orEmpty()
            val query = if (artist.isNotBlank()) "$title $artist" else title
            query to artist.takeIf { it.isNotBlank() }
        }
    }

    internal fun parseRecentlyPlayedJson(rawJson: String): List<Pair<String, String?>> {
        val items = runCatching {
            jsonParser.parseToJsonElement(rawJson).jsonObject["items"]?.jsonArray
        }.getOrNull() ?: return emptyList()
        return items.mapNotNull { elem ->
            val trackObj = runCatching { elem.jsonObject["track"]?.jsonObject }.getOrNull() ?: return@mapNotNull null
            val title = trackObj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (title.isBlank()) return@mapNotNull null
            val artist = runCatching {
                trackObj["artists"]?.jsonArray?.firstOrNull()?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull?.trim()
            }.getOrNull().orEmpty()
            val query = if (artist.isNotBlank()) "$title $artist" else title
            query to artist.takeIf { it.isNotBlank() }
        }
    }

    fun normalizeSpotifyPublicUrl(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return null
        if (trimmed.startsWith("spotify:")) {
            val parts = trimmed.split(":")
            if (parts.size >= 3) {
                return "https://open.spotify.com/${parts[1]}/${parts[2]}"
            }
        }
        val candidate = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val parsed = runCatching { Uri.parse(candidate) }.getOrNull()
        val host = parsed?.host?.lowercase()
            ?: Regex("""^https?://([^/?#]+)""").find(candidate)?.groupValues?.getOrNull(1)?.lowercase()
            ?: return null
        if (!host.contains("spotify.com") && !host.contains("spotify.link")) return null
        return candidate.substringBefore("?").trimEnd('/')
    }

    suspend fun syncFromPublicSpotifyUrl(rawUrl: String): Result<SpotifySyncProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedUrl = normalizeSpotifyPublicUrl(rawUrl)
                ?: error("Enter a valid open.spotify.com playlist, album, artist, or profile link")

            val (pageHtml, oembedTitle) = coroutineScope {
                val htmlDef = async {
                    val req = Request.Builder()
                        .url(normalizedUrl)
                        .header(
                            "User-Agent",
                            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
                        )
                        .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                        .build()
                    runCatching {
                        NetworkModule.okHttpClient.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) null else resp.body?.string()
                        }
                    }.getOrNull()
                }
                val oembedDef = async {
                    val encoded = URLEncoder.encode(normalizedUrl, "UTF-8")
                    val req = Request.Builder()
                        .url("https://open.spotify.com/oembed?url=$encoded")
                        .header("Accept", "application/json")
                        .build()
                    runCatching {
                        NetworkModule.okHttpClient.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) null
                            else runCatching {
                                jsonParser.parseToJsonElement(resp.body?.string().orEmpty())
                                    .jsonObject["title"]?.jsonPrimitive?.contentOrNull?.trim()
                            }.getOrNull()?.takeIf { it.isNotBlank() }
                        }
                    }.getOrNull()
                }
                htmlDef.await() to oembedDef.await()
            }

            // If normal page returned sparse track info for a playlist/album/artist, also try embed page HTML
            val embedUrl = normalizedUrl.replace("open.spotify.com/", "open.spotify.com/embed/")
            val embedHtml = if (pageHtml.isNullOrBlank() || !pageHtml.contains("\"track\"", ignoreCase = true)) {
                runCatching {
                    val req = Request.Builder()
                        .url(embedUrl)
                        .header(
                            "User-Agent",
                            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
                        )
                        .build()
                    NetworkModule.okHttpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) null else resp.body?.string()
                    }
                }.getOrNull()
            } else {
                null
            }

            val primaryParsed = pageHtml?.let { parseSpotifyPublicHtml(it, normalizedUrl) }
            val embedParsed = embedHtml?.let { parseSpotifyPublicHtml(it, embedUrl) }

            val artists = ((primaryParsed?.artists.orEmpty()) + (embedParsed?.artists.orEmpty()))
                .map { it.trim() }
                .filter { it.length in 2..60 }
                .distinctBy { it.lowercase() }
                .take(15)

            val tracks = ((primaryParsed?.tracks.orEmpty()) + (embedParsed?.tracks.orEmpty()))
                .map { it.trim() }
                .filter { it.length >= 3 }
                .distinctBy { it.lowercase() }
                .take(25)

            val displayName = oembedTitle?.takeIf { it.isNotBlank() }
                ?: primaryParsed?.displayName?.takeIf { it.isNotBlank() }
                ?: embedParsed?.displayName?.takeIf { it.isNotBlank() }
                ?: "Spotify Playlist Sync"

            if (artists.isEmpty() && tracks.isEmpty() && oembedTitle.isNullOrBlank()) {
                error("Could not extract public tracks from this Spotify link. Make sure the playlist or profile is Public.")
            }

            val inferredArtists = if (artists.isNotEmpty()) {
                artists
            } else if (!oembedTitle.isNullOrBlank() && normalizedUrl.contains("/artist/")) {
                listOf(oembedTitle)
            } else {
                emptyList()
            }
            val inferredTracks = if (tracks.isNotEmpty()) {
                tracks
            } else if (!oembedTitle.isNullOrBlank()) {
                listOf(oembedTitle)
            } else {
                emptyList()
            }

            SpotifySyncProfile(
                isConnected = true,
                connectionMethod = "LINK",
                displayName = displayName,
                sourceUrl = normalizedUrl,
                topArtists = inferredArtists,
                topTracks = inferredTracks,
                topGenres = emptyList(),
                syncedAtMs = System.currentTimeMillis()
            )
        }
    }

    internal fun parseSpotifyPublicHtml(html: String, sourceUrl: String): SpotifyPublicScrapeResult {
        val ogTitle = Regex(
            """<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        ).find(html)?.groupValues?.getOrNull(1)?.let(::decodeHtml).orEmpty()

        val ogDesc = Regex(
            """<meta[^>]+(?:property|name)=["'](?:og:description|description)["'][^>]+content=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        ).find(html)?.groupValues?.getOrNull(1)?.let(::decodeHtml).orEmpty()

        val tracks = LinkedHashSet<String>()
        val artists = LinkedHashSet<String>()

        // 1. Parse embed/Next.js JSON trackList / entities if present in the HTML
        val nextDataMatch = Regex(
            """<script[^>]+id=["'](?:__NEXT_DATA__|initial-state|resource)["'][^>]*>(.*?)</script>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        ).find(html)?.groupValues?.getOrNull(1)
        if (!nextDataMatch.isNullOrBlank()) {
            val pairRegex = Regex(""""title"\s*:\s*"([^"]{2,90})"[^\}]{0,220}"subtitle"\s*:\s*"([^"]{2,90})"""")
            pairRegex.findAll(nextDataMatch).take(30).forEach { m ->
                val title = decodeJsonEscapes(m.groupValues[1]).trim()
                val subtitle = decodeJsonEscapes(m.groupValues[2]).trim()
                if (title.isNotBlank() && subtitle.isNotBlank() && !subtitle.equals("Spotify", true)) {
                    val leadArtist = subtitle.split(",", "&").firstOrNull()?.trim().orEmpty()
                    if (leadArtist.length in 2..50) artists.add(leadArtist)
                    tracks.add("$title $leadArtist".trim())
                }
            }
        }

        // 2. Parse Spotify track/artist anchor or aria/json pairs in SSR HTML
        val metaMusicSongRegex = Regex(
            """<meta[^>]+name=["']music:song["'][^>]+content=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )
        if (sourceUrl.contains("/artist/") && ogTitle.isNotBlank()) {
            artists.add(ogTitle.substringBefore(" |").substringBefore(" -").trim())
        }

        // 3. Parse og:description lists like "Listen to ... on Spotify · Song · Artist · 2024" or "Playlist · 45 songs · Artist1, Artist2"
        if (ogDesc.isNotBlank()) {
            val cleaned = ogDesc
                .replace(Regex("""Listen to .+ on Spotify\.?\s*""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""Playlist\s*·\s*\d+\s*songs?\s*·?""", RegexOption.IGNORE_CASE), "")
            cleaned.split("·", "•", ",").map { it.trim() }.forEach { token ->
                val cleanToken = token
                    .removeSuffix(" and more")
                    .removePrefix("and ")
                    .trim()
                if (cleanToken.length in 3..45 &&
                    !cleanToken.equals("Spotify", ignoreCase = true) &&
                    !cleanToken.contains("playlist", ignoreCase = true) &&
                    !cleanToken.contains("saves", ignoreCase = true) &&
                    !cleanToken.contains("listeners", ignoreCase = true) &&
                    !cleanToken.all { it.isDigit() }
                ) {
                    if (sourceUrl.contains("/track/")) {
                        tracks.add("$ogTitle $cleanToken".trim())
                    }
                    artists.add(cleanToken)
                }
            }
        }

        // 4. Fallback JSON track/artist names scattered inside HTML scripts
        val trackByArtistRegex = Regex(""""track"\s*:\s*\{[^\}]{0,300}"name"\s*:\s*"([^"]{2,80})"[^\}]{0,400}"artists"\s*:\s*\[\s*\{[^\}]{0,160}"name"\s*:\s*"([^"]{2,60})"""")
        trackByArtistRegex.findAll(html).take(25).forEach { m ->
            val tName = decodeJsonEscapes(m.groupValues[1]).trim()
            val aName = decodeJsonEscapes(m.groupValues[2]).trim()
            if (tName.isNotBlank() && aName.isNotBlank()) {
                artists.add(aName)
                tracks.add("$tName $aName")
            }
        }

        if (tracks.isEmpty() && metaMusicSongRegex.containsMatchIn(html) && ogTitle.isNotBlank()) {
            tracks.add(ogTitle)
        }

        val cleanDisplay = ogTitle
            .substringBefore(" | Spotify")
            .substringBefore(" - playlist by")
            .substringBefore(" - Album by")
            .trim()
            .ifBlank { "Spotify Sync" }

        return SpotifyPublicScrapeResult(
            displayName = cleanDisplay,
            artists = artists.toList().take(15),
            tracks = tracks.toList().take(25)
        )
    }

    private fun decodeHtml(s: String): String = s
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#039;", "'")
        .replace("&#x27;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .trim()

    private fun decodeJsonEscapes(s: String): String = s
        .replace("\\\"", "\"")
        .replace("\\/", "/")
        .replace("\\u0026", "&")
        .replace("\\u0027", "'")
}
