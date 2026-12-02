package com.example.ai

import android.util.Log
import com.example.BuildConfig
import com.example.model.MoodReadingResult
import com.example.model.SongDnaResult
import com.example.model.Track
import com.example.model.isJunkCompilationAlbum
import com.example.model.normalizeSongKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Collections
import java.util.concurrent.TimeUnit

private const val TAG = "ArythmFreeModelAi"

private fun safeLogError(message: String, throwable: Throwable? = null) {
    runCatching {
        if (throwable != null) Log.e(TAG, message, throwable) else Log.e(TAG, message)
    }
}

private fun safeLogWarn(message: String, throwable: Throwable? = null) {
    runCatching {
        if (throwable != null) Log.w(TAG, message, throwable) else Log.w(TAG, message)
    }
}

data class TinyFishSearchItem(
    val title: String,
    val url: String,
    val description: String,
    val snippet: String
)

data class AutoTasteRecommendation(
    val tasteProfileLabel: String,
    val subtitle: String,
    val songQueries: List<String>,
    val albumQueries: List<String>,
    val similarArtists: List<String>
)

class TinyFishAiService(
    private val forceOfflineFallback: Boolean = false
) {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    @Volatile
    private var cachedFreeModelId: String? = null

    private val autoTasteCache: MutableMap<String, AutoTasteRecommendation> =
        Collections.synchronizedMap(
            object : LinkedHashMap<String, AutoTasteRecommendation>(24, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, AutoTasteRecommendation>?): Boolean {
                    return size > 24
                }
            }
        )

    fun hasConfiguredApiKey(): Boolean {
        if (forceOfflineFallback) return false
        val key = BuildConfig.TINYFISH_API_KEY.trim()
        return key.isNotBlank() && key != PLACEHOLDER_KEY
    }

    fun hasConfiguredFreeModelKey(): Boolean {
        if (forceOfflineFallback) return false
        val key = BuildConfig.FREEMODEL_API_KEY.trim()
        return key.isNotBlank() && key != FREEMODEL_PLACEHOLDER_KEY
    }

    private fun fetchAvailableFreeModelId(apiKey: String): String? {
        val request = Request.Builder()
            .url("$FREEMODEL_BASE_URL/models")
            .header("Authorization", "Bearer $apiKey")
            .header("Accept", "application/json")
            .get()
            .build()

        return runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val raw = response.body?.string().orEmpty()
                val arr = JSONObject(raw).optJSONArray("data") ?: return@use null
                val ids = (0 until arr.length()).mapNotNull { idx ->
                    arr.optJSONObject(idx)?.optString("id")?.trim()?.takeIf { it.isNotBlank() }
                }
                ids.firstOrNull { id ->
                    val lower = id.lowercase()
                    !lower.contains("whisper") &&
                        !lower.contains("tts") &&
                        !lower.contains("embedding") &&
                        !lower.contains("embed") &&
                        !lower.contains("dall-e") &&
                        !lower.contains("image") &&
                        !lower.contains("moderation") &&
                        !lower.contains("audio")
                } ?: ids.firstOrNull()
            }
        }.getOrNull()
    }

    private fun extractChatChoiceContent(raw: String): String? = runCatching {
        val root = JSONObject(raw)
        val firstChoice = root.optJSONArray("choices")?.optJSONObject(0) ?: return@runCatching null
        val messageObj = firstChoice.optJSONObject("message")
        val content = messageObj?.opt("content")
        when (content) {
            is String -> content.trim().takeIf { it.isNotBlank() }
            is JSONArray -> buildString {
                for (i in 0 until content.length()) {
                    val part = content.optJSONObject(i)
                    val partText = part?.optString("text").orEmpty()
                    if (partText.isNotBlank()) append(partText)
                }
            }.trim().takeIf { it.isNotBlank() }
            else -> firstChoice.optString("text").trim().takeIf { it.isNotBlank() }
        }
    }.getOrNull()

    private fun executeFreeModelChat(
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        userPrompt: String,
        temperature: Float,
        maxTokens: Int
    ): Pair<Int, String?> {
        return runCatching {
            val messages = JSONArray().apply {
                if (systemPrompt.isNotBlank()) {
                    put(JSONObject().put("role", "system").put("content", systemPrompt))
                }
                put(JSONObject().put("role", "user").put("content", userPrompt))
            }
            val payload = JSONObject().apply {
                put("model", modelId)
                put("messages", messages)
                put("temperature", temperature.toDouble())
                put("max_tokens", maxTokens)
                put("stream", false)
            }.toString()

            val request = Request.Builder()
                .url("$FREEMODEL_BASE_URL/chat/completions")
                .header("Authorization", "Bearer $apiKey")
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    safeLogWarn("FreeModel HTTP ${response.code} for model=$modelId: ${raw.take(200)}")
                    return@runCatching response.code to null
                }
                return@runCatching response.code to extractChatChoiceContent(raw)
            }
        }.getOrDefault(-1 to null)
    }

    private fun completeWithFreeModel(
        systemPrompt: String,
        userPrompt: String,
        temperature: Float = 0.7f,
        maxTokens: Int = 900
    ): String? {
        if (!hasConfiguredFreeModelKey()) return null
        val apiKey = BuildConfig.FREEMODEL_API_KEY.trim()
        val initialModel = cachedFreeModelId ?: "auto"
        val (code, text) = executeFreeModelChat(
            apiKey = apiKey,
            modelId = initialModel,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            temperature = temperature,
            maxTokens = maxTokens
        )
        if (!text.isNullOrBlank()) {
            if (initialModel != "auto") cachedFreeModelId = initialModel
            return text
        }
        if (code == 400 || code == 404 || initialModel != "auto") {
            val discovered = fetchAvailableFreeModelId(apiKey)
            if (!discovered.isNullOrBlank() && discovered != initialModel) {
                val (retryCode, retryText) = executeFreeModelChat(
                    apiKey = apiKey,
                    modelId = discovered,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    temperature = temperature,
                    maxTokens = maxTokens
                )
                if (!retryText.isNullOrBlank()) {
                    cachedFreeModelId = discovered
                    return retryText
                }
                safeLogWarn("FreeModel retry failed HTTP $retryCode for model=$discovered")
            }
        }
        return null
    }

    private fun streamWithFreeModel(
        systemPrompt: String,
        userPrompt: String,
        temperature: Float = 0.6f,
        maxTokens: Int = 1000
    ): Flow<String> = flow {
        if (!hasConfiguredFreeModelKey()) return@flow
        val apiKey = BuildConfig.FREEMODEL_API_KEY.trim()
        val modelId = cachedFreeModelId ?: "auto"

        suspend fun attemptStream(targetModel: String): Pair<Boolean, Int> {
            val messages = JSONArray().apply {
                if (systemPrompt.isNotBlank()) {
                    put(JSONObject().put("role", "system").put("content", systemPrompt))
                }
                put(JSONObject().put("role", "user").put("content", userPrompt))
            }
            val payload = JSONObject().apply {
                put("model", targetModel)
                put("messages", messages)
                put("temperature", temperature.toDouble())
                put("max_tokens", maxTokens)
                put("stream", true)
            }.toString()

            val request = Request.Builder()
                .url("$FREEMODEL_BASE_URL/chat/completions")
                .header("Authorization", "Bearer $apiKey")
                .header("Content-Type", "application/json")
                .header("Accept", "text/event-stream")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val err = response.body?.string().orEmpty()
                    safeLogWarn("FreeModel stream HTTP ${response.code} for model=$targetModel: ${err.take(200)}")
                    return false to response.code
                }
                val body = response.body ?: return false to response.code
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                if (contentType.contains("application/json") && !contentType.contains("event-stream")) {
                    val full = extractChatChoiceContent(body.string())
                    if (!full.isNullOrBlank()) {
                        emit(full)
                        return true to response.code
                    }
                    return false to response.code
                }

                val source = body.source()
                val acc = StringBuilder()
                while (!source.exhausted()) {
                    val line = source.readUtf8Line() ?: break
                    val trimmed = line.trim()
                    if (!trimmed.startsWith("data:")) continue
                    val data = trimmed.removePrefix("data:").trim()
                    if (data.isEmpty() || data == "[DONE]") {
                        if (data == "[DONE]") break
                        continue
                    }
                    val piece = runCatching {
                        val obj = JSONObject(data)
                        val choice = obj.optJSONArray("choices")?.optJSONObject(0)
                        val delta = choice?.optJSONObject("delta")?.optString("content").orEmpty()
                        delta.ifEmpty {
                            choice?.optJSONObject("message")?.optString("content").orEmpty()
                        }
                    }.getOrNull().orEmpty()
                    if (piece.isNotEmpty()) {
                        acc.append(piece)
                        emit(acc.toString())
                    }
                }
                return acc.isNotBlank() to response.code
            }
        }

        val (ok, code) = attemptStream(modelId)
        if (ok) return@flow

        val fallbackModel = if (code == 400 || code == 404 || modelId != "auto") {
            fetchAvailableFreeModelId(apiKey)?.also { cachedFreeModelId = it }
        } else {
            null
        }

        val nonStreamText = if (fallbackModel != null && fallbackModel != modelId) {
            executeFreeModelChat(
                apiKey = apiKey,
                modelId = fallbackModel,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                temperature = temperature,
                maxTokens = maxTokens
            ).second
        } else {
            completeWithFreeModel(systemPrompt, userPrompt, temperature, maxTokens)
        }
        if (!nonStreamText.isNullOrBlank()) {
            emit(nonStreamText)
        }
    }.flowOn(Dispatchers.IO)

    private fun searchTinyFishIfConfigured(
        query: String,
        numResults: Int = 10,
        country: String = "in"
    ): List<TinyFishSearchItem> {
        if (!hasConfiguredApiKey()) return emptyList()
        return runCatching {
            searchTinyFish(query, numResults, country)
        }.getOrDefault(emptyList())
    }

    private fun searchTinyFish(query: String, numResults: Int = 10, country: String = "in"): List<TinyFishSearchItem> {
        val key = BuildConfig.TINYFISH_API_KEY.trim()
        if (key.isBlank() || key == PLACEHOLDER_KEY) {
            return emptyList()
        }
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val url = "https://api.search.tinyfish.ai?query=$encoded&num_results=$numResults&country=$country"
        val request = Request.Builder()
            .url(url)
            .header("X-API-Key", key)
            .header("Accept", "application/json")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                return emptyList()
            }
            val root = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyList()
            val arr = root.optJSONArray("items") ?: return emptyList()
            return (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val title = obj.optString("title").trim()
                val itemUrl = obj.optString("url").trim()
                val desc = obj.optString("description").trim()
                val snippet = obj.optString("snippet").trim()
                if (title.isBlank() && snippet.isBlank()) null
                else TinyFishSearchItem(title, itemUrl, desc, snippet)
            }
        }
    }

    private fun fetchTinyFishPage(targetUrl: String): String? {
        val key = BuildConfig.TINYFISH_API_KEY.trim()
        if (key.isBlank() || key == PLACEHOLDER_KEY) return null
        val payload = JSONObject().put("url", targetUrl).toString()
        val request = Request.Builder()
            .url("https://api.fetch.tinyfish.ai")
            .header("X-API-Key", key)
            .header("Accept", "application/json")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()

        return runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val raw = response.body?.string().orEmpty()
                val root = runCatching { JSONObject(raw) }.getOrNull()
                root?.optString("markdown")
                    ?.ifBlank { root.optString("content") }
                    ?.ifBlank { root.optString("text") }
                    ?.ifBlank { raw }
                    ?: raw.takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }

    /**
     * Automatic TinyFish AI music taste & similarity engine.
     * Triggers passively as the user listens — analyzes currently playing track, listening history,
     * and favorites to generate similar song queries, curated album recommendations, and similar singers.
     */
    suspend fun suggestSimilarMusicAuto(
        currentTrack: Track?,
        recentHistory: List<Track>,
        favorites: List<Track>,
        hourOfDay: Int,
        refreshSalt: Int = 0,
        spotifyArtists: List<String> = emptyList(),
        spotifyTracks: List<String> = emptyList()
    ): AutoTasteRecommendation = withContext(Dispatchers.IO) {
        val seedTrack = currentTrack ?: recentHistory.firstOrNull() ?: favorites.firstOrNull()
        val primaryArtist = seedTrack?.artist
            ?.split(",")
            ?.firstOrNull()
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals("Bollywood Artist", ignoreCase = true) && !it.equals("Unknown", ignoreCase = true) }
            ?: spotifyArtists.firstOrNull()?.trim()?.takeIf { it.isNotBlank() }

        val topHistoryArtists = ((recentHistory + favorites)
            .mapNotNull { t ->
                t.artist.split(",").firstOrNull()?.trim()?.takeIf {
                    it.isNotBlank() && !it.equals("Bollywood Artist", ignoreCase = true) && !it.equals("Unknown", ignoreCase = true)
                }
            } + spotifyArtists)
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key }
            .distinctBy { it.lowercase() }
            .take(6)

        val historyDigest = recentHistory.take(4).joinToString(",") { it.id }
        val favDigest = favorites.take(3).joinToString(",") { it.id }
        val spotifyDigest = spotifyArtists.take(3).joinToString(",")
        val cacheKey = "${seedTrack?.id.orEmpty()}|$historyDigest|$favDigest|$spotifyDigest|${topHistoryArtists.take(2).joinToString(",")}|${hourOfDay / 4}|$refreshSalt"
        autoTasteCache[cacheKey]?.let { return@withContext it }

        val indianContext = if (seedTrack == null && recentHistory.isEmpty() && favorites.isEmpty() && spotifyArtists.isEmpty() && spotifyTracks.isEmpty()) {
            true
        } else {
            isSouthAsianContext(
                seedTrack?.title,
                seedTrack?.artist,
                seedTrack?.album,
                seedTrack?.genre,
                recentHistory.take(6).joinToString(" ") { "${it.title} ${it.artist} ${it.genre}" },
                favorites.take(4).joinToString(" ") { "${it.title} ${it.artist} ${it.genre}" },
                topHistoryArtists.joinToString(" "),
                spotifyTracks.take(6).joinToString(" ")
            )
        }

        val freeModelTaste = tryFreeModelAutoTaste(
            seedTrack = seedTrack,
            recentHistory = recentHistory,
            favorites = favorites,
            topHistoryArtists = topHistoryArtists,
            spotifyArtists = spotifyArtists,
            spotifyTracks = spotifyTracks,
            hourOfDay = hourOfDay,
            preferIndian = indianContext
        )

        val liveQuery = if (seedTrack != null && primaryArtist != null) {
            if (indianContext) {
                "songs and albums similar to ${seedTrack.title} $primaryArtist hindi bollywood punjabi haryanvi"
            } else {
                "songs and studio albums similar to ${seedTrack.title} $primaryArtist"
            }
        } else if (topHistoryArtists.isNotEmpty()) {
            if (indianContext) {
                "best official studio albums similar to ${topHistoryArtists.first()} hindi punjabi haryanvi bhojpuri"
            } else {
                "best official studio albums and songs similar to ${topHistoryArtists.first()}"
            }
        } else {
            "acclaimed Indian studio albums and songs Bollywood Punjabi Haryanvi Bhojpuri"
        }

        val liveItems = searchTinyFishIfConfigured(liveQuery, numResults = 8, country = "in")
        val aiExtracted = extractSongQueriesFromItems(liveItems)

        val expansion = buildSimilarityGraph(
            seedTrack = seedTrack,
            primaryArtist = primaryArtist,
            historyArtists = topHistoryArtists,
            spotifyArtists = spotifyArtists,
            hourOfDay = hourOfDay
        )

        val rng = kotlin.random.Random(System.nanoTime() xor refreshSalt.toLong())
        val spotifySeeds = (spotifyTracks.take(6) + spotifyArtists.take(4).map { "$it top songs" })
        val combinedSongs = ((freeModelTaste?.songQueries.orEmpty()) + aiExtracted + spotifySeeds + expansion.songQueries)
            .map { it.trim() }
            .filter { it.length >= 4 }
            .distinctBy { normalizeSongKey(it).ifBlank { it.lowercase() } }
            .let { list ->
                val aiTop = freeModelTaste?.songQueries.orEmpty()
                if (aiTop.isNotEmpty()) (aiTop + list.filterNot { it in aiTop }) else list.shuffled(rng)
            }
            .take(24)

        val spotifyAlbumSeeds = spotifyArtists.take(4).map { "$it album" }
        val combinedAlbums = ((freeModelTaste?.albumQueries.orEmpty()) + spotifyAlbumSeeds + expansion.albumQueries)
            .map { it.trim() }
            .filter { it.length >= 4 && !isJunkCompilationAlbum(it) }
            .distinctBy { it.lowercase() }
            .take(8)

        val combinedArtists = ((freeModelTaste?.similarArtists.orEmpty()) + topHistoryArtists + spotifyArtists + expansion.similarArtists)
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals("Unknown", true) && !it.equals("Bollywood Artist", true) }
            .distinctBy { it.lowercase() }
            .take(6)

        val subtitle = freeModelTaste?.subtitle?.takeIf { it.isNotBlank() } ?: when {
            seedTrack != null && primaryArtist != null ->
                "FreeModel AI · Because you played ${seedTrack.title} · $primaryArtist"
            spotifyArtists.isNotEmpty() ->
                "FreeModel AI · Synced from your Spotify (${spotifyArtists.take(2).joinToString(", ")})"
            primaryArtist != null ->
                "FreeModel AI · Tailored from your $primaryArtist plays"
            recentHistory.isNotEmpty() ->
                "FreeModel AI · Tuned to your recent listening history"
            else ->
                "FreeModel AI · Personalized Indian hits for ${timeVibeLabel(hourOfDay)}"
        }

        val recommendation = AutoTasteRecommendation(
            tasteProfileLabel = freeModelTaste?.tasteProfileLabel?.takeIf { it.isNotBlank() } ?: expansion.tasteProfileLabel,
            subtitle = subtitle,
            songQueries = combinedSongs,
            albumQueries = combinedAlbums,
            similarArtists = combinedArtists
        )
        autoTasteCache[cacheKey] = recommendation
        recommendation
    }

    private suspend fun tryFreeModelAutoTaste(
        seedTrack: Track?,
        recentHistory: List<Track>,
        favorites: List<Track>,
        topHistoryArtists: List<String>,
        spotifyArtists: List<String>,
        spotifyTracks: List<String>,
        hourOfDay: Int,
        preferIndian: Boolean
    ): AutoTasteRecommendation? {
        if (!hasConfiguredFreeModelKey()) return null
        val historyLines = recentHistory.take(8)
            .joinToString("; ") { "${it.title} by ${it.artist.split(",").firstOrNull()?.trim().orEmpty()} [${it.album}]" }
            .ifBlank { "Fresh listener (no history yet)" }
        val favLines = favorites.take(6)
            .joinToString("; ") { "${it.title} by ${it.artist.split(",").firstOrNull()?.trim().orEmpty()}" }
            .ifBlank { "None saved yet" }
        val spotifyArtistLine = spotifyArtists.take(8).joinToString(", ").ifBlank { "Not connected" }
        val spotifyTrackLine = spotifyTracks.take(8).joinToString("; ").ifBlank { "None" }
        val timeLabel = timeVibeLabel(hourOfDay)

        val systemPrompt = """
            You are a personal AI music tastemaker crafting a unique home screen for an individual listener.
            CRITICAL RULE: Strictly match the exact genre, language, and vibe the listener plays (e.g. Haryanvi -> Haryanvi songs & albums, Bhojpuri -> Bhojpuri songs & albums, Punjabi -> Punjabi, Romantic Hindi -> Romantic Hindi, Global Pop/Rock -> matching Pop/Rock). Default to Indian music (Bollywood, Punjabi, Haryanvi, Bhojpuri) unless history/Spotify shows foreign/Western music.
            Respond strictly in valid raw JSON (no markdown fences):
            {
              "tasteProfileLabel": "2-4 word personal vibe label (e.g. 'Desi Drive & Punjabi', 'Haryanvi Swag & Beats')",
              "subtitle": "1 concise personalized line explaining why these picks fit their previous plays",
              "songQueries": ["14 to 18 distinct real songs formatted 'Song Title Artist' strictly matching their history & taste"],
              "albumQueries": ["4 to 6 real studio albums or film soundtracks with artist name matching their exact genre/language (no mashup compilations)"],
              "similarArtists": ["4 to 5 real artist names closely matching their listening history"]
            }
        """.trimIndent()

        val userPrompt = buildString {
            appendLine("Listener context:")
            appendLine("- Time of day: $timeLabel (${hourOfDay}:00)")
            appendLine("- Current/Latest track: ${seedTrack?.let { "${it.title} by ${it.artist} (${it.album}, genre=${it.genre})" } ?: "None"}")
            appendLine("- Recent listening history: $historyLines")
            appendLine("- Liked tracks: $favLines")
            appendLine("- Spotify top artists: $spotifyArtistLine")
            appendLine("- Spotify top tracks: $spotifyTrackLine")
            appendLine("- Top artists: ${topHistoryArtists.joinToString(", ").ifBlank { "Fresh listener" }}")
            appendLine("- Regional/language bias: ${if (preferIndian) "Indian (strictly match sub-genre: Haryanvi / Bhojpuri / Punjabi / Bollywood)" else "Match the listener's Western/Global history style"}")
            appendLine("Do not repeat any track already in recent listening history.")
        }

        return try {
            val raw = withTimeout(18_000L) {
                completeWithFreeModel(
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    temperature = 0.65f,
                    maxTokens = 1050
                )
            } ?: return null
            val obj = JSONObject(extractJsonObject(raw))
            fun jsonStringList(key: String, max: Int): List<String> {
                val arr = obj.optJSONArray(key) ?: return emptyList()
                return (0 until arr.length())
                    .mapNotNull { arr.optString(it).trim().takeIf { s -> s.length >= 2 } }
                    .distinct()
                    .take(max)
            }
            val songs = jsonStringList("songQueries", 18)
            val albums = jsonStringList("albumQueries", 6)
            val artists = jsonStringList("similarArtists", 5)
            if (songs.isEmpty() && albums.isEmpty()) null else AutoTasteRecommendation(
                tasteProfileLabel = obj.optString("tasteProfileLabel").trim(),
                subtitle = obj.optString("subtitle").trim(),
                songQueries = songs,
                albumQueries = albums,
                similarArtists = artists
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            safeLogWarn("FreeModel auto taste skipped, using local similarity graph", e)
            null
        }
    }

    /**
     * Generates a tailored, real-song AI Queue plan directly from spoken or typed natural language
     * (Hindi, Hinglish, Punjabi, English, mood, activity, singer, or era) using FreeModel AI.
     */
    suspend fun generateAiQueueFromPrompt(
        userPrompt: String,
        recentTracks: List<Track>,
        hourOfDay: Int
    ): MoodReadingResult = withContext(Dispatchers.IO) {
        val cleanPrompt = userPrompt.trim()
        tryFreeModelQueuePlan(cleanPrompt, recentTracks, hourOfDay)
            ?: readListenerMoodFallback(cleanPrompt, recentTracks, hourOfDay)
    }

    private suspend fun tryFreeModelQueuePlan(
        cleanPrompt: String,
        recentTracks: List<Track>,
        hourOfDay: Int
    ): MoodReadingResult? {
        if (!hasConfiguredFreeModelKey()) return null
        val recentHints = recentTracks
            .take(6)
            .joinToString(", ") { "${it.title} by ${it.artist.split(",").firstOrNull()?.trim().orEmpty()}" }
            .ifBlank { "No recent history yet" }
        val timeLabel = timeVibeLabel(hourOfDay)

        val systemPrompt = """
            You are an expert Indian music curator DJ specializing in Bollywood, Punjabi, Haryanvi, and Bhojpuri music.
            CRITICAL RULE: Always default strictly to Indian music (Bollywood, Hindi, Punjabi, Haryanvi, Bhojpuri) unless the user prompt explicitly requests foreign, western, K-pop, or global music (e.g. English, Spanish, K-pop).
            Always reply with strictly valid raw JSON and no markdown fences or commentary.
            Required JSON structure:
            {
              "playlistTitle": "Short, catchy queue title (max 5 words)",
              "detectedMood": "1 to 3 word mood label",
              "moodSummary": "One helpful sentence describing this curated listening queue",
              "songQueries": ["22 to 25 distinct real tracks in 'Song Title Artist' format (ZERO repeats)"],
              "albumQueries": ["3 to 5 official studio albums or film soundtracks with artist"]
            }
        """.trimIndent()

        val userPrompt = buildString {
            appendLine("The user spoke or typed this music request (may be Hindi, Hinglish, Punjabi, Haryanvi, Bhojpuri, or English):")
            if (cleanPrompt.isNotBlank()) {
                appendLine("USER REQUEST: \"$cleanPrompt\"")
            } else {
                appendLine("USER REQUEST: Auto-read my mood from my listening history and current time of day ($timeLabel).")
            }
            appendLine("Context - Time of day: $timeLabel (${hourOfDay}:00)")
            appendLine("Context - Recent tracks: $recentHints")
            appendLine("Instructions:")
            appendLine("- IMPORTANT: Unless the user explicitly asks for foreign, western, or English music, ALWAYS curate Indian music: Bollywood, Punjabi, Haryanvi, or Bhojpuri songs.")
            appendLine("- Return 22 to 25 distinct, real, well-known songs matching the exact vibe, language, era, artist, or activity requested (prioritize newest 2023-2026 hits first).")
            appendLine("- Never include remixes, mashups, slowed+reverb, or lofi flips unless the user specifically asked for them.")
            appendLine("- Format every entry in songQueries cleanly as 'Song Title Artist' (e.g., 'Channa Mereya Arijit Singh', 'Softly Karan Aujla', '5 Foot 8 Inch Haryanvi', 'Lollypop Lagelu Pawan Singh').")
            appendLine("- Never repeat any song title.")
            appendLine("- Suggest 3 to 5 official studio albums or film soundtracks in albumQueries (never compilation playlists).")
        }

        val result = try {
            val rawJson = withTimeout(22_000L) {
                completeWithFreeModel(
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    temperature = 0.7f,
                    maxTokens = 1450
                )
            }
            if (!rawJson.isNullOrBlank()) {
                parseStructuredQueueJson(rawJson, fallbackTitle = cleanPrompt)
            } else {
                null
            }
        } catch (e: TimeoutCancellationException) {
            safeLogError("FreeModel voice queue generation timed out", e)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            safeLogError("FreeModel voice queue generation failed", e)
            null
        }

        return result?.takeIf { it.searchQueries.isNotEmpty() }
    }

    internal fun extractJsonObject(raw: String): String {
        val stripped = raw.trim()
            .replace(Regex("^```(?:json|JSON)?\\s*"), "")
            .replace(Regex("\\s*```$"), "")
            .trim()
        val start = stripped.indexOf('{')
        val end = stripped.lastIndexOf('}')
        return if (start >= 0 && end > start) {
            stripped.substring(start, end + 1)
        } else {
            stripped
        }
    }

    internal fun parseStructuredQueueJson(
        rawJson: String,
        fallbackTitle: String = ""
    ): MoodReadingResult? = runCatching {
        val obj = JSONObject(extractJsonObject(rawJson))
        val playlistTitle = obj.optString("playlistTitle")
            .trim()
            .ifBlank { fallbackTitle.ifBlank { "AI Curated Queue" } }
        val detectedMood = obj.optString("detectedMood")
            .trim()
            .ifBlank { "AI Match" }
        val moodSummary = obj.optString("moodSummary")
            .trim()
            .ifBlank { "Curated automatically for \"$playlistTitle\"." }
        val songsArr = obj.optJSONArray("songQueries")
        val songs = if (songsArr != null) {
            (0 until songsArr.length())
                .mapNotNull { idx -> songsArr.optString(idx).trim().takeIf { it.length >= 3 } }
                .distinctBy { normalizeSongKey(it).ifBlank { it.lowercase() } }
                .take(25)
        } else {
            emptyList()
        }
        val albumsArr = obj.optJSONArray("albumQueries")
        val albums = if (albumsArr != null) {
            (0 until albumsArr.length())
                .mapNotNull { idx -> albumsArr.optString(idx).trim().takeIf { it.length >= 3 } }
                .distinctBy { it.lowercase() }
                .take(5)
        } else {
            emptyList()
        }
        if (songs.isEmpty()) null
        else MoodReadingResult(
            detectedMood = detectedMood,
            moodSummary = moodSummary,
            playlistTitle = playlistTitle,
            searchQueries = songs,
            albumQueries = albums
        )
    }.onFailure { err ->
        safeLogError("Failed to parse FreeModel queue JSON", err)
    }.getOrNull()

    suspend fun readListenerMood(
        userMoodPrompt: String,
        recentTracks: List<Track>,
        hourOfDay: Int
    ): MoodReadingResult = withContext(Dispatchers.IO) {
        val cleanPrompt = userMoodPrompt.trim()
        tryFreeModelQueuePlan(cleanPrompt, recentTracks, hourOfDay)
            ?: readListenerMoodFallback(cleanPrompt, recentTracks, hourOfDay)
    }

    private suspend fun readListenerMoodFallback(
        userMoodPrompt: String,
        recentTracks: List<Track>,
        hourOfDay: Int
    ): MoodReadingResult {
        val vibeProfile = classifyMoodProfile(userMoodPrompt, recentTracks, hourOfDay)
        val searchQuery = buildString {
            val prompt = userMoodPrompt.trim()
            if (prompt.isNotBlank()) {
                append(prompt)
                if (!prompt.contains("songs", ignoreCase = true) && !prompt.contains("playlist", ignoreCase = true)) {
                    append(" songs playlist")
                }
            } else {
                append(vibeProfile.searchSeed)
                append(" best songs playlist")
            }
        }

        val items = try {
            searchTinyFishIfConfigured(searchQuery, numResults = 10, country = "in")
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }

        val extractedQueries = extractSongQueriesFromItems(items)
        val combinedQueries = (extractedQueries + vibeProfile.fallbackQueries)
            .map { it.trim() }
            .filter { it.length >= 4 }
            .distinctBy { normalizeSongKey(it).ifBlank { it.lowercase() } }
            .take(25)

        val liveInsight = items
            .mapNotNull { it.snippet.ifBlank { it.description }.takeIf { s -> s.length > 24 } }
            .firstOrNull()
            ?.replace(Regex("\\s+"), " ")
            ?.take(150)

        val summary = buildString {
            append(vibeProfile.summary)
            if (!liveInsight.isNullOrBlank()) {
                append(" Matched: ")
                append(liveInsight)
                if (!liveInsight.endsWith(".")) append(".")
            }
        }

        return MoodReadingResult(
            detectedMood = vibeProfile.moodTitle,
            moodSummary = summary,
            playlistTitle = vibeProfile.playlistTitle,
            searchQueries = combinedQueries,
            albumQueries = vibeProfile.albumQueries
        )
    }

    suspend fun analyzeSongDna(track: Track): SongDnaResult = withContext(Dispatchers.IO) {
        val indianSeed = isSouthAsianContext(track.title, track.artist, track.album, track.genre)
        val leadArtist = track.artist.split(",").firstOrNull()?.trim().orEmpty()
        val query = "\"${track.title}\" \"$leadArtist\" song mood genre meaning"
        val items = try {
            searchTinyFishIfConfigured(query, numResults = 6, country = if (indianSeed) "in" else "us")
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }

        val corpus = items.joinToString(" ") { "${it.title} ${it.description} ${it.snippet}" } +
            " ${track.title} ${track.artist} ${track.album} ${track.genre}"
        val lowerCorpus = corpus.lowercase()

        val detectedTags = buildList {
            if (lowerCorpus.contains("romant") || lowerCorpus.contains("love") || lowerCorpus.contains("ishq") ||
                lowerCorpus.contains("tum") || lowerCorpus.contains("kesariya") || lowerCorpus.contains("ballad")
            ) add("Romantic")
            if (lowerCorpus.contains("sad") || lowerCorpus.contains("heartbreak") || lowerCorpus.contains("emotional") ||
                lowerCorpus.contains("melanchol") || lowerCorpus.contains("channa") || lowerCorpus.contains("alone")
            ) add("Soulful & Deep")
            if (lowerCorpus.contains("dance") || lowerCorpus.contains("party") || lowerCorpus.contains("club") ||
                lowerCorpus.contains("upbeat") || lowerCorpus.contains("tauba") || lowerCorpus.contains("dhurandhar") ||
                lowerCorpus.contains("workout") || lowerCorpus.contains("banger")
            ) add("High Energy")
            if (lowerCorpus.contains("synth") || lowerCorpus.contains("80s") || lowerCorpus.contains("retro") ||
                lowerCorpus.contains("weeknd") || lowerCorpus.contains("pop") || lowerCorpus.contains("electronic")
            ) add("Synth & Pop")
            if (lowerCorpus.contains("rock") || lowerCorpus.contains("indie") || lowerCorpus.contains("guitar") ||
                lowerCorpus.contains("alternative") || lowerCorpus.contains("coldplay") || lowerCorpus.contains("tame impala")
            ) add("Indie & Rock")
            if (lowerCorpus.contains("sufi") || lowerCorpus.contains("spiritual") || lowerCorpus.contains("qawwali") ||
                lowerCorpus.contains("kun")
            ) add("Sufi Aura")
            if (lowerCorpus.contains("punjabi") || lowerCorpus.contains("aujla") || lowerCorpus.contains("diljit") ||
                lowerCorpus.contains("shubh") || lowerCorpus.contains("ap dhillon")
            ) add("Punjabi Groove")
            if (lowerCorpus.contains("hip hop") || lowerCorpus.contains("hip-hop") || lowerCorpus.contains("rap") ||
                lowerCorpus.contains("trap") || lowerCorpus.contains("r&b") || lowerCorpus.contains("kendrick") ||
                lowerCorpus.contains("drake") || lowerCorpus.contains("badshah")
            ) add("Hip-Hop & R&B")
            if (lowerCorpus.contains("acoustic") || lowerCorpus.contains("chill") || lowerCorpus.contains("lofi") ||
                lowerCorpus.contains("lo-fi") || lowerCorpus.contains("ambient") || lowerCorpus.contains("piano") ||
                lowerCorpus.contains("anuv")
            ) add("Warm Acoustic")
            if (lowerCorpus.contains("90s") || lowerCorpus.contains("classic") || lowerCorpus.contains("evergreen") ||
                lowerCorpus.contains("kumar sanu")
            ) add("Golden Nostalgia")

            if (isEmpty()) {
                val cleanGenre = track.genre.trim().takeIf { it.isNotBlank() && !it.equals("Music", true) }
                if (cleanGenre != null) add(cleanGenre)
                add(if (indianSeed) "Melodic Cinema" else "Modern Groove")
                add("Midnight Rotation")
            }
        }.distinct().take(5)

        val cleanedSnippet = items
            .asSequence()
            .map { it.snippet.ifBlank { it.description } }
            .map { raw ->
                raw.replace(Regex("https?://\\S+"), "")
                    .replace(Regex("(?i)\\b(read more|full lyrics|lyrics meaning|genius|spotify|youtube music|watch official video)\\b[:|\\-– ]*"), "")
                    .replace(Regex("\\s+"), " ")
                    .trim(' ', '-', '|', '·', '.', '•')
            }
            .firstOrNull { s ->
                s.length in 45..240 &&
                    !s.equals(track.title, ignoreCase = true) &&
                    !s.lowercase().startsWith("listen to ")
            }

        val fallbackAlbumCtx = track.album.takeIf { it.isNotBlank() && !it.equals("Bollywood", true) }
            ?: track.genre.ifBlank { if (indianSeed) "contemporary cinema" else "modern production" }
        val vibeSummary = cleanedSnippet ?: when {
            detectedTags.contains("High Energy") || detectedTags.contains("Punjabi Groove") ->
                "\"${track.title}\" by $leadArtist drives forward with punchy low-end percussion, crisp vocal hooks, and kinetic momentum rooted in $fallbackAlbumCtx."
            detectedTags.contains("Warm Acoustic") || detectedTags.contains("Sufi Aura") ->
                "\"${track.title}\" by $leadArtist leans into intimate vocal phrasing, spacious harmonics, and warm organic textures from $fallbackAlbumCtx."
            detectedTags.contains("Synth & Pop") ->
                "\"${track.title}\" by $leadArtist pairs shimmering synth layers with a nocturnal, radio-ready chorus anchored by $fallbackAlbumCtx."
            detectedTags.contains("Indie & Rock") ->
                "\"${track.title}\" by $leadArtist balances atmospheric guitars and dynamic crescendos with expressive vocal storytelling from $fallbackAlbumCtx."
            else ->
                "\"${track.title}\" by $leadArtist weaves expressive ${track.genre.ifBlank { "melodic" }} phrasing with memorable melodic hooks from $fallbackAlbumCtx."
        }

        val energyScore = when {
            detectedTags.any { it in listOf("High Energy", "Hip-Hop & R&B", "Punjabi Groove") } -> 0.88f
            detectedTags.any { it in listOf("Synth & Pop", "Indie & Rock") } -> 0.74f
            detectedTags.any { it in listOf("Romantic", "Golden Nostalgia") } -> 0.52f
            detectedTags.any { it in listOf("Warm Acoustic", "Soulful & Deep", "Sufi Aura") } -> 0.36f
            else -> 0.62f
        }
        val emotionScore = when {
            detectedTags.any { it in listOf("Soulful & Deep", "Romantic", "Sufi Aura") } -> 0.90f
            detectedTags.any { it in listOf("Golden Nostalgia", "Warm Acoustic") } -> 0.80f
            detectedTags.any { it in listOf("Indie & Rock", "Synth & Pop") } -> 0.68f
            else -> 0.56f
        }
        val grooveScore = when {
            detectedTags.any { it in listOf("Punjabi Groove", "Hip-Hop & R&B", "High Energy") } -> 0.91f
            detectedTags.any { it in listOf("Synth & Pop") } -> 0.82f
            detectedTags.any { it in listOf("Indie & Rock", "Romantic") } -> 0.58f
            else -> 0.42f
        }
        val acousticScore = when {
            detectedTags.any { it in listOf("Warm Acoustic", "Sufi Aura", "Golden Nostalgia") } -> 0.86f
            detectedTags.any { it in listOf("Indie & Rock", "Romantic", "Soulful & Deep") } -> 0.66f
            detectedTags.any { it in listOf("High Energy", "Synth & Pop", "Hip-Hop & R&B") } -> 0.28f
            else -> 0.48f
        }

        val sonicArchetype = when {
            detectedTags.contains("Sufi Aura") -> "Sufi & Spiritual Resonance"
            detectedTags.contains("Punjabi Groove") -> "Punjabi Urban Bass"
            detectedTags.contains("Hip-Hop & R&B") -> "Trap & R&B Pulse"
            detectedTags.contains("Synth & Pop") -> "Nocturnal Synth-Pop"
            detectedTags.contains("Indie & Rock") -> "Indie & Guitar Horizon"
            detectedTags.contains("Warm Acoustic") -> "Intimate Acoustic Glow"
            detectedTags.contains("High Energy") -> "Peak-Hour Anthem"
            detectedTags.contains("Soulful & Deep") -> "Soulful Heartbeat Ballad"
            detectedTags.contains("Romantic") -> "Velvet Melodic Romance"
            else -> "Contemporary Studio Cut"
        }

        val eraOrOrigin = when {
            detectedTags.contains("Golden Nostalgia") -> "Classic Evergreen"
            indianSeed && detectedTags.contains("Punjabi Groove") -> "Punjabi Urban"
            indianSeed -> "South Asian Studio"
            detectedTags.contains("Indie & Rock") -> "Alt & Indie"
            detectedTags.contains("Hip-Hop & R&B") -> "Hip-Hop & R&B"
            else -> track.genre.ifBlank { "Global Studio" }
        }

        val musicalElements = buildString {
            append(track.genre.ifBlank { "Contemporary" })
            if (track.album.isNotBlank() && !track.album.equals("Bollywood", true)) append(" · ${track.album}")
            if (track.durationSec > 0L) {
                val mins = track.durationSec / 60
                val secs = track.durationSec % 60
                append(" · ${mins}:${secs.toString().padStart(2, '0')}")
            }
            append(" · $leadArtist")
        }

        val bestMoment = when {
            detectedTags.any { it.contains("High Energy") || it.contains("Groove") || it.contains("Hip-Hop") } ->
                "Late-evening drives, workouts, pre-game hype, and high-tempo celebration queues."
            detectedTags.any { it.contains("Soulful") || it.contains("Acoustic") || it.contains("Sufi") } ->
                "Rainy evenings, deep focus sessions, and midnight headphone listening."
            detectedTags.contains("Synth & Pop") ->
                "Neon city night drives, creative flow sessions, and weekend chill mixes."
            else ->
                "Anytime mood rotation, golden-hour unwind, or singing along with synced lyrics."
        }

        val seedNorm = normalizeSongKey(track.title)
        val extractedSimilar = extractSongQueriesFromItems(items)
        val expansion = buildSimilarityGraph(
            seedTrack = track,
            primaryArtist = leadArtist,
            historyArtists = emptyList(),
            hourOfDay = 20
        )
        val similarQueries = (extractedSimilar + expansion.songQueries)
            .map { it.trim() }
            .filter { q ->
                if (q.length < 3) return@filter false
                val qNorm = normalizeSongKey(q)
                !(seedNorm.isNotEmpty() && (qNorm == seedNorm || qNorm.contains(seedNorm))) &&
                    !q.equals("${track.title} ${track.artist}", ignoreCase = true) &&
                    !q.equals("${track.title} $leadArtist", ignoreCase = true)
            }
            .distinctBy { it.lowercase() }
            .take(8)

        SongDnaResult(
            trackTitle = track.title,
            vibeSummary = vibeSummary,
            moodTags = detectedTags,
            musicalElements = musicalElements,
            bestMoment = bestMoment,
            similarQueries = similarQueries,
            energyScore = energyScore,
            emotionScore = emotionScore,
            grooveScore = grooveScore,
            acousticScore = acousticScore,
            sonicArchetype = sonicArchetype,
            eraOrOrigin = eraOrOrigin
        )
    }

    suspend fun generateRadioQueries(
        seedTrack: Track,
        recentTracks: List<Track> = emptyList(),
        excludeTitles: List<String> = emptyList(),
        vibeTag: String? = null
    ): List<String> = withContext(Dispatchers.IO) {
        val indianSeed = isSouthAsianContext(seedTrack.title, seedTrack.artist, seedTrack.album, seedTrack.genre)
        val leadArtist = seedTrack.artist.split(",").firstOrNull()?.trim().orEmpty()
        val query = if (indianSeed) {
            "songs similar to ${seedTrack.title} ${seedTrack.artist} hindi punjabi haryanvi songs"
        } else {
            "songs similar to ${seedTrack.title} ${seedTrack.artist}"
        }
        val items = try {
            searchTinyFishIfConfigured(query, numResults = 10, country = "in")
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }

        val excludedNorms = (listOf(seedTrack.title) + excludeTitles)
            .mapNotNull { t -> normalizeSongKey(t).takeIf { it.isNotBlank() } }
            .toSet()

        fun isExcludedQuery(q: String): Boolean {
            val qNorm = normalizeSongKey(q)
            if (qNorm.isNotEmpty() && excludedNorms.any { ex -> qNorm == ex || (ex.length >= 5 && qNorm.contains(ex)) }) {
                return true
            }
            return com.example.model.titlesLooselyMatch(q, seedTrack.title) ||
                excludeTitles.any { com.example.model.titlesLooselyMatch(q, it) } ||
                q.equals("${seedTrack.title} ${seedTrack.artist}", ignoreCase = true) ||
                q.equals("${seedTrack.title} $leadArtist", ignoreCase = true)
        }

        val historyContext = recentTracks
            .take(6)
            .joinToString(", ") { "${it.title} by ${it.artist.split(",").firstOrNull()?.trim().orEmpty()}" }
        val cleanVibe = vibeTag?.trim()?.takeIf { it.isNotBlank() && !it.equals("Auto Match", true) }
        val avoidList = (listOf(seedTrack.title) + excludeTitles).distinct().take(12).joinToString(", ")

        val freeModelQueries = if (hasConfiguredFreeModelKey()) {
            try {
                val systemPrompt = buildString {
                    append("You are an AI Auto-Queue DJ engine. ")
                    if (indianSeed) {
                        append("Keep tracks strictly Indian (Bollywood, Punjabi, Haryanvi, or Bhojpuri) matching the seed song's energy and language unless foreign music is explicitly seeded. ")
                    } else {
                        append("Match the exact language, sonic mood, and global style of the seed song (do NOT inject Bollywood/Indian tracks unless the seed itself is Indian). ")
                    }
                    append("Reply strictly with raw JSON: {\"songQueries\": [\"Song Title Artist\", ...]}.")
                }
                val prompt = buildString {
                    append("Recommend 24 distinct, real studio songs for continuous AI Auto-Queue after \"${seedTrack.title}\" by ${seedTrack.artist} (album: ${seedTrack.album}, genre: ${seedTrack.genre}). ")
                    if (cleanVibe != null) append("Target vibe: $cleanVibe. ")
                    if (historyContext.isNotBlank()) append("Listener's recent plays for taste continuity: $historyContext. ")
                    append("Prioritize newest/most-updated hits first. Format each as 'Song Title Artist'. NEVER repeat or include any of: $avoidList. No remixes or mashups.")
                }
                val raw = withTimeout(18_000L) {
                    completeWithFreeModel(
                        systemPrompt = systemPrompt,
                        userPrompt = prompt,
                        temperature = 0.72f,
                        maxTokens = 1350
                    )
                }
                val arr = raw?.let { JSONObject(extractJsonObject(it)).optJSONArray("songQueries") }
                if (arr != null) {
                    (0 until arr.length()).mapNotNull { arr.optString(it).trim().takeIf { s -> s.length >= 3 } }
                } else emptyList()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                safeLogWarn("FreeModel radio fallback to local graph", e)
                emptyList()
            }
        } else {
            emptyList()
        }

        val extracted = extractSongQueriesFromItems(items)
            .filterNot(::isExcludedQuery)

        val historyArtists = recentTracks
            .mapNotNull { it.artist.split(",").firstOrNull()?.trim()?.takeIf { a -> a.isNotBlank() } }
            .distinct()
            .take(4)

        val expansion = buildSimilarityGraph(
            seedTrack = seedTrack,
            primaryArtist = leadArtist.takeIf { it.isNotBlank() },
            historyArtists = historyArtists,
            hourOfDay = 19
        )
        (freeModelQueries + extracted + expansion.songQueries)
            .filterNot(::isExcludedQuery)
            .distinctBy { normalizeSongKey(it).ifBlank { it.lowercase() } }
            .take(25)
    }

    suspend fun generateFlowQueries(
        seedTrack: Track,
        vibeTag: String? = null,
        recentTracks: List<Track> = emptyList(),
        excludeTitles: List<String> = emptyList()
    ): List<String> = withContext(Dispatchers.IO) {
        val indianSeed = isSouthAsianContext(seedTrack.title, seedTrack.artist, seedTrack.album, seedTrack.genre)
        val leadArtist = seedTrack.artist.split(",").firstOrNull()?.trim().orEmpty()
            .ifBlank { if (indianSeed) "Arijit Singh" else "The Weeknd" }
        val cleanVibe = vibeTag?.trim().orEmpty()
        if (cleanVibe.isNotBlank() && !cleanVibe.equals("Auto Match", ignoreCase = true)) {
            val excludedNorms = (listOf(seedTrack.title) + excludeTitles)
                .mapNotNull { normalizeSongKey(it).takeIf { k -> k.isNotBlank() } }
                .toSet()
            fun isExcluded(q: String): Boolean {
                val qNorm = normalizeSongKey(q)
                return (qNorm.isNotEmpty() && excludedNorms.any { ex -> qNorm == ex || (ex.length >= 5 && qNorm.contains(ex)) }) ||
                    com.example.model.titlesLooselyMatch(q, seedTrack.title) ||
                    excludeTitles.any { com.example.model.titlesLooselyMatch(q, it) }
            }

            val freeModelFlow = if (hasConfiguredFreeModelKey()) {
                try {
                    val systemPrompt = "You are an AI Flow DJ. Curate 22 to 25 real zero-repeat studio tracks matching the requested vibe and language. Always favor Bollywood, Punjabi, Haryanvi, or Bhojpuri music when Indian vibe or Indian seed is present, or global music when the seed is Western. Prioritize newest songs first. Return strictly raw JSON: {\"songQueries\": [\"Song Title Artist\", ...]}."
                    val avoid = (listOf(seedTrack.title) + excludeTitles).distinct().take(15).joinToString(", ")
                    val userPrompt = "Generate 24 distinct songs for vibe '$cleanVibe' flowing seamlessly from '${seedTrack.title}' by $leadArtist. Avoid: $avoid."
                    val raw = withTimeout(18_000L) {
                        completeWithFreeModel(systemPrompt, userPrompt, temperature = 0.72f, maxTokens = 1250)
                    }
                    val arr = raw?.let { JSONObject(extractJsonObject(it)).optJSONArray("songQueries") }
                    if (arr != null) {
                        (0 until arr.length()).mapNotNull { arr.optString(it).trim().takeIf { s -> s.length >= 3 } }
                    } else emptyList()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
            } else {
                emptyList()
            }

            val vibeQuery = if (indianSeed || cleanVibe.lowercase() in setOf("punjabi", "haryanvi", "bhojpuri", "bollywood")) {
                "best $cleanVibe indian songs similar to ${seedTrack.title} $leadArtist"
            } else {
                "best $cleanVibe songs similar to ${seedTrack.title} $leadArtist"
            }
            val items = searchTinyFishIfConfigured(vibeQuery, numResults = 8, country = "in")
            val extracted = extractSongQueriesFromItems(items).filterNot(::isExcluded)
            val fallback = when (cleanVibe.lowercase()) {
                "haryanvi" -> listOf(
                    "5 Foot 8 Inch Haryanvi",
                    "Bahu Kale Ki Ajay Hooda",
                    "52 Gaj Ka Daman Renuka Panwar",
                    "Teri Aakhya Ka Yo Kajal Sapna Choudhary",
                    "Solid Body Ajay Hooda",
                    "Filter Shot Gulzaar Chhaniwala",
                    "Moto Diler Kharkiya",
                    "Koka Khasa Aala Chahar",
                    "Jale 2 Sapna Choudhary",
                    "Kabootar Renuka Panwar",
                    "Gypsy GD Kaur Dhanda Nyoliwala",
                    "Up To U Dhanda Nyoliwala",
                    "Russian Bandana Dhanda Nyoliwala",
                    "Pistol Masoom Sharma",
                    "2 Numbari Masoom Sharma",
                    "Chambal Ke Daku Masoom Sharma",
                    "Kalaastar Yo Yo Honey Singh",
                    "Blender Masoom Sharma",
                    "Dada Sahu Diler Kharkiya",
                    "Laad Piya Ke Raju Punjabi",
                    "Gajban Pani Ne Chali Sapna",
                    "Chatak Matak Sapna Choudhary"
                )
                "bhojpuri" -> listOf(
                    "Lollypop Lagelu Pawan Singh",
                    "Raat Diya Butake Pawan Singh",
                    "Saj Ke Sawar Ke Khesari Lal Yadav",
                    "Nadiya Ke Teere Shilpi Raj",
                    "Raja Ji Ke Dilwa Khesari Lal Yadav",
                    "Bhatar Aiehe Holi Ke Baad Khesari",
                    "Kamariya Hila Rahi Hai Pawan Singh",
                    "Marad Abhi Baccha Ba Khesari Lal",
                    "Nathuniya Khesari Lal Yadav",
                    "Hari Hari Odhani Pawan Singh",
                    "Palangiya Sone Na Diya Pawan Singh",
                    "Lehenga Lucknowa Khesari Lal Yadav",
                    "Aamrapali Tohre Khatir Nirahua",
                    "Dilwa Le Gaili Pawan Singh",
                    "Kala Sari Shilpi Raj",
                    "Raja Raja Kareja Me Samaja Khesari",
                    "Pudina Ae Haseena Pawan Singh",
                    "Tuntuna Bajawata Pawan Singh",
                    "Devarji Chhod Di Khesari Lal",
                    "Bhojpuriya Don Pawan Singh",
                    "Patna Ke Pani Shilpi Raj",
                    "Lalki Odhaniya Khesari Lal Yadav"
                )
                "bollywood" -> listOf(
                    "Aaj Ki Raat Sachin Jigar",
                    "Tauba Tauba Karan Aujla",
                    "Satranga Arijit Singh",
                    "Pehle Bhi Main Vishal Mishra",
                    "O Maahi Arijit Singh",
                    "Sajni Arijit Singh",
                    "Chaleya Arijit Singh",
                    "Apna Bana Le Arijit Singh",
                    "Kesariya Arijit Singh",
                    "Ve Kamleya Arijit Singh",
                    "Heeriye Jasleen Royal Arijit",
                    "Akhiyaan Gulaab Mitraz",
                    "Tere Vaaste Sachin Jigar",
                    "Teri Baaton Mein Aisa Uljha Jiya",
                    "Naina Diljit Dosanjh",
                    "Tujhe Kitna Chahne Lage Arijit",
                    "Raataan Lambiyan Jubin Nautiyal",
                    "Tum Hi Ho Arijit Singh",
                    "Channa Mereya Arijit Singh",
                    "Shayad Arijit Singh",
                    "Hawayein Arijit Singh",
                    "Phir Aur Kya Chahiye Arijit"
                )
                "energy boost" -> if (indianSeed) listOf(
                    "Karan Aujla Tauba Tauba",
                    "Badshah Kar Gayi Chull",
                    "Diljit Dosanjh Proper Patola",
                    "Yo Yo Honey Singh Brown Rang",
                    "Sidhu Moose Wala 295",
                    "Zinda Bhaag Milkha Bhaag",
                    "Cheques Shubh",
                    "Millionaire Yo Yo Honey Singh",
                    "Aaj Ki Raat Stree 2",
                    "Khalasi Aditya Gadhvi",
                    "Lutt Putt Gaya Arijit Singh",
                    "Ghungroo Vishal Shekhar",
                    "Badtameez Dil Benny Dayal",
                    "Malhari Vishal Dadlani",
                    "Zingaat Ajay Atul",
                    "Saturday Saturday Badshah",
                    "Garmi Badshah Neha Kakkar",
                    "Kala Chashma Badshah",
                    "London Thumakda Amit Trivedi",
                    "Jai Jai Shivshankar Vishal Shekhar",
                    "Hass Hass Diljit Dosanjh",
                    "Winning Speech Karan Aujla"
                ) else listOf(
                    "The Weeknd Blinding Lights",
                    "Dua Lipa Levitating",
                    "Imagine Dragons Believer",
                    "Eminem Lose Yourself",
                    "Daft Punk Harder Better Faster Stronger",
                    "Bruno Mars Uptown Funk",
                    "Calvin Harris Summer",
                    "Kanye West Stronger",
                    "Eminem Till I Collapse",
                    "Lady Gaga Poker Face",
                    "Rihanna Don't Stop the Music",
                    "David Guetta Titanium",
                    "Avicii Levels",
                    "OneRepublic Counting Stars",
                    "Coldplay Adventure of a Lifetime",
                    "Travis Scott FE!N",
                    "Post Malone Sunflower",
                    "Pharrell Williams Happy",
                    "Justin Timberlake Can't Stop the Feeling",
                    "The Chainsmokers Closer"
                )
                "midnight chill" -> if (indianSeed) listOf(
                    "Anuv Jain Husn",
                    "Prateek Kuhad Cold Mess",
                    "Arijit Singh Shayad",
                    "Kun Faya Kun A R Rahman",
                    "Tu Hai Kahan AUR",
                    "Tere Hawaale Arijit Singh",
                    "Jo Tum Mere Ho Anuv Jain",
                    "Sahiba Aditya Rikhari",
                    "Akhiyaan Gulaab Mitraz",
                    "Baarishein Anuv Jain",
                    "Kasoor Prateek Kuhad",
                    "Alag Aasmaan Anuv Jain",
                    "Ilahi Arijit Singh",
                    "Agar Tum Saath Ho Alka Yagnik",
                    "Safarnama Lucky Ali",
                    "O Sanam Lucky Ali",
                    "Choo Lo The Local Train",
                    "Gul Anuv Jain",
                    "Khamoshiyan Arijit Singh",
                    "Aayat Arijit Singh",
                    "Qaafirana Arijit Singh",
                    "Iraaday Abdul Hannan"
                ) else listOf(
                    "Joji Slow Dancing in the Dark",
                    "The Weeknd Out of Time",
                    "Cigarettes After Sex Apocalypse",
                    "Billie Eilish Birds of a Feather",
                    "Frank Ocean Pink + White",
                    "Arctic Monkeys 505",
                    "Lord Huron The Night We Met",
                    "Lana Del Rey Summertime Sadness",
                    "SZA Snooze",
                    "Brent Faiyaz Dead Man Walking",
                    "Daniel Caesar Get You",
                    "Bon Iver Holocene",
                    "The Neighbourhood Sweater Weather",
                    "Tame Impala The Less I Know The Better",
                    "Beach House Space Song",
                    "Childish Gambino Redbone",
                    "Khalid Location",
                    "John Mayer Slow Dancing in a Burning Room",
                    "Clairo Sofia",
                    "Kali Uchis Telepatia"
                )
                "romantic" -> if (indianSeed) listOf(
                    "Tum Hi Ho Arijit Singh",
                    "Apna Bana Le Bhediya",
                    "Atif Aslam Tera Hone Laga Hoon",
                    "Shreya Ghoshal Teri Meri",
                    "Kesariya Brahmastra",
                    "Pehle Bhi Main Vishal Mishra",
                    "Sajni Arijit Singh",
                    "Ve Kamleya Arijit Singh",
                    "Heeriye Jasleen Royal",
                    "Chaleya Arijit Singh",
                    "Satranga Arijit Singh",
                    "Raataan Lambiyan Jubin Nautiyal",
                    "Tera Ban Jaunga Kabir Singh",
                    "Tujhe Kitna Chahne Lage Arijit",
                    "Pehli Nazar Mein Atif Aslam",
                    "Tere Sang Yaara Atif Aslam",
                    "Raabta Arijit Singh",
                    "Dekha Tenu Mohammad Faiz",
                    "Tum Se Hi Mohit Chauhan",
                    "Hawayein Arijit Singh",
                    "O Maahi Arijit Singh",
                    "Zaalima Arijit Singh"
                ) else listOf(
                    "Ed Sheeran Perfect",
                    "Die With A Smile Lady Gaga Bruno Mars",
                    "Taylor Swift Lover",
                    "John Legend All of Me",
                    "Stephen Sanchez Until I Found You",
                    "Daniel Caesar Best Part",
                    "Ed Sheeran Thinking Out Loud",
                    "Adele Make You Feel My Love",
                    "James Arthur Say You Won't Let Go",
                    "Bruno Mars Just the Way You Are",
                    "Shawn Mendes Senorita",
                    "Christina Perri A Thousand Years",
                    "Ellie Goulding Love Me Like You Do",
                    "Elvis Presley Can't Help Falling in Love",
                    "Coldplay Yellow",
                    "Alicia Keys If I Ain't Got You",
                    "Lauv I Like Me Better",
                    "Benson Boone Beautiful Things",
                    "Lewis Capaldi Before You Go",
                    "Lana Del Rey Young and Beautiful"
                )
                "punjabi" -> listOf(
                    "Softly Karan Aujla",
                    "Lover Diljit Dosanjh",
                    "Cheques Shubh",
                    "Excuses AP Dhillon",
                    "295 Sidhu Moose Wala",
                    "Libaas Kaka",
                    "Winning Speech Karan Aujla",
                    "Admiring You Karan Aujla",
                    "Tauba Tauba Karan Aujla",
                    "Naina Diljit Dosanjh",
                    "Born to Shine Diljit Dosanjh",
                    "One Love Shubh",
                    "No Love Shubh",
                    "With You AP Dhillon",
                    "Brown Munde AP Dhillon",
                    "So High Sidhu Moose Wala",
                    "The Last Ride Sidhu Moose Wala",
                    "Kale Je Libaas Kaka",
                    "Bijlee Bijlee Harrdy Sandhu",
                    "Qismat Ammy Virk",
                    "Mann Bharryaa B Praak",
                    "Kya Baat Ay Harrdy Sandhu"
                )
                else -> listOf("$leadArtist $cleanVibe hits", "$cleanVibe top songs") +
                    buildSimilarityGraph(seedTrack, leadArtist, emptyList(), 19).songQueries
            }
            return@withContext (freeModelFlow + extracted + fallback)
                .filterNot(::isExcluded)
                .distinctBy { normalizeSongKey(it).ifBlank { it.lowercase() } }
                .take(25)
        }
        generateRadioQueries(
            seedTrack = seedTrack,
            recentTracks = recentTracks,
            excludeTitles = excludeTitles,
            vibeTag = vibeTag
        )
    }

    fun streamLyricsTranslation(
        track: Track,
        lyricsText: String,
        targetLanguage: String
    ): Flow<String> = flow {
        val lines = lyricsText.lines().map { it.trim() }.filter { it.isNotBlank() }.take(36)
        val trimmedLyrics = lines.joinToString("\n")
        val prompt = """
            Translate and explain the meaning of these song lyrics into $targetLanguage.
            Song: "${track.title}" by ${track.artist}
            Keep it concise, poetic, and easy to read (2-sentence meaning summary followed by line-by-line $targetLanguage translation).

            Lyrics:
            $trimmedLyrics
        """.trimIndent()

        var streamedAny = false
        val buffer = StringBuilder()
        if (hasConfiguredFreeModelKey()) {
            try {
                withTimeout(45_000L) {
                    streamWithFreeModel(
                        systemPrompt = "You are a poetic, accurate multilingual music lyric translator.",
                        userPrompt = prompt,
                        temperature = 0.5f,
                        maxTokens = 1100
                    ).collect { accumulated ->
                        if (accumulated.isNotBlank()) {
                            streamedAny = true
                            buffer.clear()
                            buffer.append(accumulated)
                            emit(accumulated)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                safeLogWarn("FreeModel lyrics translation fallback", e)
            }
        }

        if (streamedAny && buffer.isNotBlank()) return@flow

        val builder = StringBuilder()
        builder.append("$targetLanguage Context & Meaning\n")
        builder.append("${track.title} — ${track.artist}\n\n")
        builder.append("Theme & Interpretation ($targetLanguage):\n")
        builder.append("• \"${track.title}\" expresses the signature emotional atmosphere of ${track.artist}, from ${track.album.ifBlank { "this release" }}.\n\n")
        emit(builder.toString())

        if (lines.isNotEmpty()) {
            builder.append("Original Lyrics Reference:\n")
            lines.take(18).forEach { line ->
                builder.append(line).append("\n")
            }
            emit(builder.toString())
        }
    }.flowOn(Dispatchers.IO)

    private data class SimilarityExpansion(
        val tasteProfileLabel: String,
        val songQueries: List<String>,
        val albumQueries: List<String>,
        val similarArtists: List<String>
    )

    private fun buildSimilarityGraph(
        seedTrack: Track?,
        primaryArtist: String?,
        historyArtists: List<String>,
        hourOfDay: Int,
        spotifyArtists: List<String> = emptyList()
    ): SimilarityExpansion {
        val signature = (listOfNotNull(
            seedTrack?.title,
            seedTrack?.artist,
            seedTrack?.album,
            seedTrack?.genre,
            primaryArtist
        ) + historyArtists + spotifyArtists).joinToString(" ").lowercase()

        return when {
            signature.contains("arijit") || signature.contains("pritam") || signature.contains("aashiqui") || signature.contains("brahmastra") ->
                SimilarityExpansion(
                    tasteProfileLabel = "Soulful Bollywood Romance",
                    songQueries = listOf(
                        "Satranga Arijit Singh",
                        "Sajni Arijit Singh",
                        "O Maahi Arijit Singh",
                        "Pehle Bhi Main Vishal Mishra",
                        "Apna Bana Le Arijit Singh",
                        "Chaleya Arijit Singh",
                        "Ve Kamleya Arijit Singh",
                        "Heeriye Jasleen Royal Arijit",
                        "Kesariya Brahmastra",
                        "Akhiyaan Gulaab Mitraz",
                        "Tere Hawaale Arijit Singh",
                        "Phir Aur Kya Chahiye Arijit",
                        "Tum Hi Ho Arijit Singh",
                        "Channa Mereya Arijit Singh",
                        "Agar Tum Saath Ho Alka Yagnik",
                        "Shayad Arijit Singh",
                        "Hawayein Arijit Singh",
                        "Tujhe Kitna Chahne Lage Arijit",
                        "Raataan Lambiyan Jubin Nautiyal",
                        "Tera Ban Jaunga Kabir Singh",
                        "Pehli Nazar Mein Atif Aslam",
                        "Tere Sang Yaara Atif Aslam",
                        "Raabta Arijit Singh",
                        "Khairiyat Arijit Singh",
                        "Zaalima Arijit Singh"
                    ),
                    albumQueries = listOf(
                        "Aashiqui 2",
                        "Yeh Jawaani Hai Deewani",
                        "Ae Dil Hai Mushkil",
                        "Animal"
                    ),
                    similarArtists = listOf("Arijit Singh", "Pritam", "Atif Aslam", "Vishal Mishra", "Shreya Ghoshal")
                )

            signature.contains("aujla") || signature.contains("sidhu") || signature.contains("diljit") || signature.contains("shubh") || signature.contains("ap dhillon") || signature.contains("punjabi") ->
                SimilarityExpansion(
                    tasteProfileLabel = "Punjabi Urban & Bass",
                    songQueries = listOf(
                        "Tauba Tauba Karan Aujla",
                        "Winning Speech Karan Aujla",
                        "Softly Karan Aujla",
                        "Admirin You Karan Aujla",
                        "Naina Diljit Dosanjh",
                        "Lover Diljit Dosanjh",
                        "Born to Shine Diljit Dosanjh",
                        "Hass Hass Diljit Dosanjh",
                        "Cheques Shubh",
                        "One Love Shubh",
                        "No Love Shubh",
                        "King Shit Shubh",
                        "Excuses AP Dhillon",
                        "Brown Munde AP Dhillon",
                        "With You AP Dhillon",
                        "Insane AP Dhillon",
                        "295 Sidhu Moose Wala",
                        "The Last Ride Sidhu Moose Wala",
                        "So High Sidhu Moose Wala",
                        "Libaas Kaka",
                        "Temporary Pyar Kaka",
                        "Wishes Hasan Raheem Talwiinder",
                        "Khayaal Talwiinder",
                        "Bijlee Bijlee Harrdy Sandhu",
                        "Qismat Ammy Virk"
                    ),
                    albumQueries = listOf(
                        "Making Memories Karan Aujla",
                        "MoonChild Era Diljit Dosanjh",
                        "Moosetape Sidhu Moose Wala",
                        "Ghost Diljit Dosanjh"
                    ),
                    similarArtists = listOf("Karan Aujla", "Diljit Dosanjh", "Shubh", "AP Dhillon", "Talwiinder")
                )

            signature.contains("anuv") || signature.contains("prateek") || signature.contains("aur") || signature.contains("mitraz") || signature.contains("aditya rikhari") ->
                SimilarityExpansion(
                    tasteProfileLabel = "Hindi Indie & Warm Acoustic",
                    songQueries = listOf(
                        "Jo Tum Mere Ho Anuv Jain",
                        "Husn Anuv Jain",
                        "Sahiba Aditya Rikhari",
                        "Akhiyaan Gulaab Mitraz",
                        "Tu Hai Kahan AUR",
                        "Baarishein Anuv Jain",
                        "Alag Aasmaan Anuv Jain",
                        "Gul Anuv Jain",
                        "Mazaak Anuv Jain",
                        "Kasoor Prateek Kuhad",
                        "Cold Mess Prateek Kuhad",
                        "Kho Gaye Hum Kahan Jasleen Royal",
                        "Iraaday Abdul Hannan",
                        "Jhol Maanu Annural Khalid",
                        "Choo Lo The Local Train",
                        "Aaoge Tum Kabhi The Local Train",
                        "Wishes Hasan Raheem",
                        "Gumaan Young Stunners",
                        "Safarnama Lucky Ali",
                        "O Sanam Lucky Ali",
                        "Rihaee De Mitraz",
                        "Faasle Aditya Rikhari",
                        "Sham Tanha Agnee",
                        "Kya Karein Mitraz"
                    ),
                    albumQueries = listOf(
                        "Cold Mess Prateek Kuhad",
                        "Kasoor Prateek Kuhad",
                        "Rockstar A R Rahman",
                        "Tamasha A R Rahman"
                    ),
                    similarArtists = listOf("Anuv Jain", "Prateek Kuhad", "AUR", "Aditya Rikhari", "Mitraz")
                )

            signature.contains("badshah") || signature.contains("honey") || signature.contains("raftaar") || signature.contains("divine") || signature.contains("dhurandhar") || signature.contains("desi hip hop") ->
                SimilarityExpansion(
                    tasteProfileLabel = "Desi Hip-Hop & Bass",
                    songQueries = listOf(
                        "Millionaire Yo Yo Honey Singh",
                        "Kalaastar Yo Yo Honey Singh",
                        "Desi Kalakaar Yo Yo Honey Singh",
                        "Brown Rang Yo Yo Honey Singh",
                        "Dope Shope Yo Yo Honey Singh",
                        "Paani Paani Badshah",
                        "Jugnu Badshah",
                        "Genda Phool Badshah",
                        "Kar Gayi Chull Badshah",
                        "Mercy Badshah",
                        "Big Dawgs Hanumankind",
                        "Mirchi DIVINE",
                        "3 59 AM DIVINE",
                        "Kohinoor DIVINE",
                        "Tu Aake Dekhle King",
                        "Maan Meri Jaan King",
                        "Nalla Freestyle Seedhe Maut",
                        "Khatta Flow Seedhe Maut KRSNA",
                        "Saza E Maut Raftaar",
                        "Swag Mera Desi Raftaar",
                        "Machayenge Emiway Bantai",
                        "Tauba Tauba Karan Aujla",
                        "Winning Speech Karan Aujla",
                        "One Love Shubh"
                    ),
                    albumQueries = listOf(
                        "Glory Yo Yo Honey Singh",
                        "Ek Tha Raja Badshah",
                        "Kohinoor DIVINE",
                        "Punya Paap DIVINE"
                    ),
                    similarArtists = listOf("Badshah", "Yo Yo Honey Singh", "DIVINE", "Karan Aujla", "King")
                )

            signature.contains("shreya") || signature.contains("kumar sanu") || signature.contains("alka") || signature.contains("udit") || signature.contains("sonu") || signature.contains("kishore") ->
                SimilarityExpansion(
                    tasteProfileLabel = "Golden Melody & Classics",
                    songQueries = listOf(
                        "Ve Kamleya Shreya Ghoshal",
                        "Ami Je Tomar Shreya Ghoshal",
                        "Param Sundari Shreya Ghoshal",
                        "Teri Meri Shreya Ghoshal",
                        "Sunn Raha Hai Shreya Ghoshal",
                        "Deewani Mastani Shreya Ghoshal",
                        "Ghoomar Shreya Ghoshal",
                        "Abhi Mujh Mein Kahin Sonu Nigam",
                        "Kal Ho Naa Ho Sonu Nigam",
                        "Suraj Hua Maddham Sonu Nigam",
                        "Main Agar Kahoon Sonu Nigam",
                        "Zara Sa KK",
                        "Khuda Jaane KK",
                        "Tadap Tadap KK",
                        "Tu Hi Meri Shab Hai KK",
                        "Tujhe Dekha To Kumar Sanu",
                        "Do Dil Mil Rahe Hain Kumar Sanu",
                        "Mera Dil Bhi Kitna Pagal Hai Kumar Sanu",
                        "Pehla Nasha Udit Narayan",
                        "Mitwa Udit Narayan",
                        "Agar Tum Saath Ho Alka Yagnik",
                        "Tip Tip Barsa Pani Alka Yagnik",
                        "Mere Mehboob Qayamat Hogi Kishore Kumar",
                        "O Mere Dil Ke Chain Kishore Kumar"
                    ),
                    albumQueries = listOf(
                        "Rockstar",
                        "Veer Zaara",
                        "Dilwale Dulhania Le Jayenge",
                        "Kal Ho Naa Ho"
                    ),
                    similarArtists = listOf("Shreya Ghoshal", "Sonu Nigam", "KK", "Mohit Chauhan", "Udit Narayan")
                )

            signature.contains("rahman") || signature.contains("sufi") || signature.contains("nusrat") || signature.contains("rahat") ->
                SimilarityExpansion(
                    tasteProfileLabel = "Sufi Soul & Cinema Scores",
                    songQueries = listOf(
                        "Kun Faya Kun A R Rahman",
                        "Nadaan Parinde A R Rahman",
                        "Tum Ho Mohit Chauhan",
                        "Phir Se Ud Chala Mohit Chauhan",
                        "Sadda Haq Mohit Chauhan",
                        "Agar Tum Saath Ho A R Rahman",
                        "Tum Tak A R Rahman",
                        "Raanjhanaa A R Rahman",
                        "Tere Bina A R Rahman",
                        "Khwaja Mere Khwaja A R Rahman",
                        "Afreen Afreen Rahat Fateh Ali Khan",
                        "O Re Piya Rahat Fateh Ali Khan",
                        "Tere Mast Mast Do Nain Rahat",
                        "Jag Ghoomeya Rahat Fateh Ali Khan",
                        "Mere Rashke Qamar Nusrat Fateh Ali",
                        "Tumhe Dillagi Nusrat Fateh Ali Khan",
                        "Teri Deewani Kailash Kher",
                        "Saiyyan Kailash Kher",
                        "Allah Ke Bande Kailash Kher",
                        "Namo Namo Amit Trivedi",
                        "Iktara Amit Trivedi",
                        "Monta Re Amit Trivedi",
                        "Qaafirana Amit Trivedi",
                        "Tajdar e Haram Atif Aslam"
                    ),
                    albumQueries = listOf(
                        "Rockstar A R Rahman",
                        "Raanjhanaa",
                        "Jodhaa Akbar",
                        "Lootera Amit Trivedi"
                    ),
                    similarArtists = listOf("A.R. Rahman", "Mohit Chauhan", "Rahat Fateh Ali Khan", "Amit Trivedi")
                )

            signature.contains("weeknd") || signature.contains("dua lipa") || signature.contains("billie eilish") || signature.contains("taylor swift") || signature.contains("bruno mars") || signature.contains("ed sheeran") || signature.contains("post malone") || signature.contains("ariana") || signature.contains("pop") ->
                SimilarityExpansion(
                    tasteProfileLabel = "Global Pop & Midnight Synth",
                    songQueries = listOf(
                        "${primaryArtist ?: "The Weeknd"} top hits",
                        "Die With A Smile Lady Gaga Bruno Mars",
                        "Birds of a Feather Billie Eilish",
                        "Espresso Sabrina Carpenter",
                        "The Weeknd Blinding Lights",
                        "The Weeknd Starboy",
                        "The Weeknd Save Your Tears",
                        "Dua Lipa Levitating",
                        "Dua Lipa Houdini",
                        "Dua Lipa Don't Start Now",
                        "Post Malone Circles",
                        "Post Malone Sunflower",
                        "Taylor Swift Cruel Summer",
                        "Taylor Swift Anti Hero",
                        "Ariana Grande We Can't Be Friends",
                        "Bruno Mars Locked Out of Heaven",
                        "Ed Sheeran Shivers",
                        "Harry Styles As It Was",
                        "Chappell Roan Good Luck Babe",
                        "Miley Cyrus Flowers",
                        "SZA Kill Bill",
                        "Olivia Rodrigo Vampire",
                        "Benson Boone Beautiful Things",
                        "Teddy Swims Lose Control"
                    ),
                    albumQueries = listOf(
                        "After Hours The Weeknd",
                        "Future Nostalgia Dua Lipa",
                        "Hit Me Hard and Soft Billie Eilish",
                        "Starboy The Weeknd"
                    ),
                    similarArtists = listOf("The Weeknd", "Dua Lipa", "Billie Eilish", "Post Malone", "Bruno Mars")
                )

            signature.contains("coldplay") || signature.contains("arctic monkeys") || signature.contains("tame impala") || signature.contains("imagine dragons") || signature.contains("linkin park") || signature.contains("queen") || signature.contains("nirvana") || signature.contains("cigarettes after sex") || signature.contains("rock") || signature.contains("metal") ->
                SimilarityExpansion(
                    tasteProfileLabel = "Alternative, Rock & Indie",
                    songQueries = listOf(
                        "${primaryArtist ?: "Coldplay"} best songs",
                        "Coldplay Yellow",
                        "Coldplay The Scientist",
                        "Coldplay Fix You",
                        "Coldplay Hymn for the Weekend",
                        "Arctic Monkeys Do I Wanna Know",
                        "Arctic Monkeys 505",
                        "Arctic Monkeys R U Mine",
                        "Tame Impala The Less I Know The Better",
                        "Tame Impala Borderline",
                        "Imagine Dragons Believer",
                        "Imagine Dragons Thunder",
                        "Imagine Dragons Demons",
                        "Cigarettes After Sex Apocalypse",
                        "Cigarettes After Sex Sunsetz",
                        "Linkin Park Numb",
                        "Linkin Park In The End",
                        "Radiohead Creep",
                        "The Neighbourhood Sweater Weather",
                        "Queen Bohemian Rhapsody",
                        "Nirvana Smells Like Teen Spirit",
                        "Oasis Wonderwall",
                        "Muse Supermassive Black Hole",
                        "Keane Somewhere Only We Know"
                    ),
                    albumQueries = listOf(
                        "AM Arctic Monkeys",
                        "Currents Tame Impala",
                        "Parachutes Coldplay",
                        "Meteora Linkin Park"
                    ),
                    similarArtists = listOf("Coldplay", "Arctic Monkeys", "Tame Impala", "Imagine Dragons", "Cigarettes After Sex")
                )

            signature.contains("kendrick") || signature.contains("drake") || signature.contains("travis scott") || signature.contains("eminem") || signature.contains("sza") || signature.contains("kanye") || signature.contains("metro boomin") || signature.contains("hip hop") || signature.contains("rap") ->
                SimilarityExpansion(
                    tasteProfileLabel = "Hip-Hop, Trap & R&B",
                    songQueries = listOf(
                        "${primaryArtist ?: "Kendrick Lamar"} top songs",
                        "Kendrick Lamar HUMBLE",
                        "Kendrick Lamar Not Like Us",
                        "Kendrick Lamar Money Trees",
                        "Travis Scott Goosebumps",
                        "Travis Scott FE!N",
                        "Travis Scott SICKO MODE",
                        "SZA Kill Bill",
                        "SZA Snooze",
                        "Drake God's Plan",
                        "Drake One Dance",
                        "Drake Passionfruit",
                        "Eminem Lose Yourself",
                        "Eminem Mockingbird",
                        "Eminem Without Me",
                        "Metro Boomin Creepin",
                        "Metro Boomin Like That",
                        "Future Mask Off",
                        "21 Savage Redrum",
                        "J Cole No Role Modelz",
                        "Kanye West Flashing Lights",
                        "Frank Ocean Nights",
                        "Post Malone Rockstar",
                        "Lil Baby Drip Too Hard"
                    ),
                    albumQueries = listOf(
                        "DAMN Kendrick Lamar",
                        "Astroworld Travis Scott",
                        "SOS SZA",
                        "Take Care Drake"
                    ),
                    similarArtists = listOf("Kendrick Lamar", "Drake", "SZA", "Travis Scott", "Eminem")
                )

            signature.contains("haryanvi") || signature.contains("dhanda") || signature.contains("nyoliwala") || signature.contains("sapna choudhary") || signature.contains("pranjal dahiya") || signature.contains("gulzaar chhaniwala") || signature.contains("masoom sharma") || signature.contains("renuka panwar") || signature.contains("ajay hooda") || signature.contains("diler kharkiya") || signature.contains("khasa aala") ->
                SimilarityExpansion(
                    tasteProfileLabel = "Haryanvi Swag & Beats",
                    songQueries = listOf(
                        "5 Foot 8 Inch Haryanvi",
                        "Up To U Dhanda Nyoliwala",
                        "Russian Bandana Dhanda Nyoliwala",
                        "2 Numbari Masoom Sharma",
                        "Pistol Masoom Sharma",
                        "Blender Masoom Sharma",
                        "Chambal Ke Daku Masoom Sharma",
                        "52 Gaj Ka Daman Renuka Panwar",
                        "Bahu Kale Ki Ajay Hooda",
                        "Filter Shot Gulzaar Chhaniwala",
                        "Jug Jug Jeeve Gulzaar Chhaniwala",
                        "Yamraj Gulzaar Chhaniwala",
                        "Moto Diler Kharkiya",
                        "Dada Sahu Diler Kharkiya",
                        "Koka Khasa Aala Chahar",
                        "Loot Liya Khasa Aala Chahar",
                        "Teri Aakhya Ka Yo Kajal Sapna Choudhary",
                        "Jale 2 Sapna Choudhary",
                        "Chatak Matak Sapna Choudhary",
                        "Gajban Pani Ne Chali Sapna Choudhary",
                        "Solid Body Ajay Hooda",
                        "Gypsy GD Kaur Dhanda Nyoliwala",
                        "Kabootar Renuka Panwar",
                        "Laad Piya Ke Raju Punjabi",
                        "Balam Thanedar Pranjal Dahiya"
                    ),
                    albumQueries = listOf(
                        "Gulzaar Chhaniwala Haryanvi hits",
                        "Pranjal Dahiya top songs",
                        "Masoom Sharma Haryanvi Collection",
                        "Dhanda Nyoliwala Hits"
                    ),
                    similarArtists = listOf("Masoom Sharma", "Gulzaar Chhaniwala", "Dhanda Nyoliwala", "Renuka Panwar", "Pranjal Dahiya")
                )

            signature.contains("bhojpuri") || signature.contains("pawan singh") || signature.contains("khesari") || signature.contains("shilpi raj") || signature.contains("ritesh pandey") || signature.contains("arvind akela") || signature.contains("neelkamal") || signature.contains("nirahua") ->
                SimilarityExpansion(
                    tasteProfileLabel = "Bhojpuri Dhamaka & Folk",
                    songQueries = listOf(
                        "Aayi Nai Pawan Singh Stree 2",
                        "Raja Ji Ke Dilwa Khesari Lal Yadav",
                        "Nathuniya Khesari Lal Yadav",
                        "Nadiya Ke Teere Shilpi Raj",
                        "Kala Sari Shilpi Raj",
                        "Lollypop Lagelu Pawan Singh",
                        "Raat Diya Butake Pawan Singh",
                        "Hari Hari Odhani Pawan Singh",
                        "Palangiya Sone Na Diya Pawan Singh",
                        "Kamariya Hila Rahi Hai Pawan Singh",
                        "Pudina Ae Haseena Pawan Singh",
                        "Saj Ke Sawar Ke Khesari Lal Yadav",
                        "Lehenga Lucknowa Khesari Lal Yadav",
                        "Marad Abhi Baccha Ba Khesari Lal",
                        "Raja Raja Kareja Me Samaja Khesari",
                        "Bhatar Aiehe Holi Ke Baad Khesari",
                        "Lalki Odhaniya Khesari Lal Yadav",
                        "Patna Ke Pani Shilpi Raj",
                        "Hello Kaun Ritesh Pandey",
                        "Piya Ji Ke Muski Neelkamal Singh",
                        "Aamrapali Tohre Khatir Nirahua",
                        "Kamariya Gore Gore Arvind Akela Kallu",
                        "Dilwa Le Gaili Pawan Singh",
                        "Saree Se Tadi Pramod Premi Yadav",
                        "Theke Wali Pawan Singh"
                    ),
                    albumQueries = listOf(
                        "Pawan Singh Superhits",
                        "Khesari Lal Yadav Top Songs",
                        "Shilpi Raj Bhojpuri Collection",
                        "Stree 2 Sachin Jigar"
                    ),
                    similarArtists = listOf("Pawan Singh", "Khesari Lal Yadav", "Shilpi Raj", "Neelkamal Singh", "Ritesh Pandey")
                )

            signature.contains("einaudi") || signature.contains("zimmer") || signature.contains("yiruma") || signature.contains("nujabes") || signature.contains("joji") || signature.contains("lofi") || signature.contains("lo-fi") || signature.contains("ambient") || signature.contains("classical") || signature.contains("instrumental") ->
                SimilarityExpansion(
                    tasteProfileLabel = "Ambient, Lo-Fi & Instrumental",
                    songQueries = listOf(
                        "${primaryArtist ?: "Ludovico Einaudi"} calm",
                        "Ludovico Einaudi Experience",
                        "Ludovico Einaudi Nuvole Bianche",
                        "Ludovico Einaudi Una Mattina",
                        "Joji Glimpse of Us",
                        "Joji Slow Dancing in the Dark",
                        "Joji Sanctuary",
                        "Yiruma River Flows in You",
                        "Yiruma Kiss the Rain",
                        "Hans Zimmer Time",
                        "Hans Zimmer Cornfield Chase",
                        "Nujabes Feather",
                        "Nujabes Luv(sic)",
                        "Max Richter On The Nature of Daylight",
                        "Olafur Arnalds Near Light",
                        "Yann Tiersen Comptine d'un autre ete",
                        "Dustin O'Halloran Opus 23",
                        "Nils Frahm Says",
                        "Jhene Aiko Chill",
                        "Frank Ocean White Ferrari",
                        "Brian Eno An Ending Ascent",
                        "Ryuichi Sakamoto Merry Christmas Mr Lawrence"
                    ),
                    albumQueries = listOf(
                        "In a Time Lapse Ludovico Einaudi",
                        "Nectar Joji",
                        "Modal Soul Nujabes",
                        "Interstellar Hans Zimmer"
                    ),
                    similarArtists = listOf("Ludovico Einaudi", "Joji", "Hans Zimmer", "Yiruma", "Nujabes")
                )

            else -> {
                val lead = primaryArtist ?: historyArtists.firstOrNull()
                val indianLead = isSouthAsianContext(signature)
                if (indianLead || lead.isNullOrBlank()) {
                    val artist = lead ?: "Arijit Singh"
                    SimilarityExpansion(
                        tasteProfileLabel = "${timeVibeLabel(hourOfDay)} Desi Mix",
                        songQueries = listOfNotNull(
                            "$artist latest songs",
                            "$artist top songs",
                            seedTrack?.album?.takeIf { it.isNotBlank() && !it.equals("Bollywood", ignoreCase = true) }?.let { "$it songs" },
                            "Aaj Ki Raat Sachin Jigar",
                            "Tauba Tauba Karan Aujla",
                            "Satranga Arijit Singh",
                            "Pehle Bhi Main Vishal Mishra",
                            "Jo Tum Mere Ho Anuv Jain",
                            "Softly Karan Aujla",
                            "Apna Bana Le Arijit Singh",
                            "Sajni Arijit Singh",
                            "Akhiyaan Gulaab Mitraz",
                            "Heeriye Jasleen Royal",
                            "Kesariya Arijit Singh",
                            "Chaleya Arijit Singh",
                            "Naina Diljit Dosanjh",
                            "Cheques Shubh",
                            "Millionaire Yo Yo Honey Singh",
                            "Husn Anuv Jain",
                            "Sahiba Aditya Rikhari",
                            "5 Foot 8 Inch Haryanvi",
                            "2 Numbari Masoom Sharma",
                            "Lollypop Lagelu Pawan Singh",
                            "Ve Kamleya Arijit Singh"
                        ),
                        albumQueries = listOf(
                            "Aashiqui 2 Mithoon",
                            "Rockstar A.R. Rahman",
                            "Making Memories Karan Aujla",
                            "Stree 2 Sachin Jigar"
                        ),
                        similarArtists = (listOfNotNull(primaryArtist) + historyArtists + listOf("Arijit Singh", "Karan Aujla", "Shreya Ghoshal", "Diljit Dosanjh")).distinct().take(5)
                    )
                } else {
                    SimilarityExpansion(
                        tasteProfileLabel = "${timeVibeLabel(hourOfDay)} Flow",
                        songQueries = listOfNotNull(
                            "$lead top songs",
                            "$lead best tracks",
                            seedTrack?.album?.takeIf { it.isNotBlank() }?.let { "$it $lead songs" },
                            "songs similar to $lead",
                            "The Weeknd Blinding Lights",
                            "Die With A Smile Lady Gaga Bruno Mars",
                            "Birds of a Feather Billie Eilish",
                            "Coldplay Viva La Vida",
                            "Arctic Monkeys Do I Wanna Know",
                            "Dua Lipa Levitating",
                            "Post Malone Circles",
                            "Tame Impala The Less I Know The Better",
                            "Harry Styles As It Was",
                            "SZA Kill Bill",
                            "Benson Boone Beautiful Things",
                            "Ed Sheeran Shivers",
                            "Cigarettes After Sex Apocalypse",
                            "Teddy Swims Lose Control",
                            "Kendrick Lamar HUMBLE",
                            "Imagine Dragons Believer",
                            "Joji Glimpse of Us",
                            "Taylor Swift Cruel Summer"
                        ),
                        albumQueries = listOfNotNull(
                            seedTrack?.album?.takeIf { it.isNotBlank() }?.let { "$it $lead" },
                            lead,
                            "After Hours The Weeknd",
                            "Currents Tame Impala"
                        ).distinct(),
                        similarArtists = (listOfNotNull(primaryArtist) + historyArtists).distinct().take(5)
                    )
                }
            }
        }
    }

    private fun isSouthAsianContext(vararg fields: String?): Boolean {
        val text = fields.filterNotNull().joinToString(" ").lowercase()
        if (text.isBlank()) return false
        val markers = listOf(
            "bollywood", "hindi", "punjabi", "haryanvi", "bhojpuri", "desi", "sufi", "ghazal", "qawwali", "bhangra",
            "tollywood", "kollywood", "tamil", "telugu", "marathi", "bengali", "indian",
            "arijit", "pritam", "rahman", "shreya", "sonu nigam", "kumar sanu", "alka yagnik",
            "udit narayan", "kishore", "atif aslam", "mohit chauhan", "vishal mishra", "jubin",
            "darshan raval", "mithoon", "amit trivedi", "vishal-shekhar", "badshah", "honey singh",
            "karan aujla", "diljit", "sidhu moose", "shubh", "ap dhillon", "anuv jain",
            "prateek kuhad", "talwiinder", "rahat fateh", "nusrat", "kaka", "zain zohaib",
            "b praak", "jaani", "guru randhawa", "hardy sandhu", "jass manak", "parmish", "ammy virk",
            "sapna choudhary", "pranjal dahiya", "masoom sharma", "gulzaar chhaniwala", "renuka panwar",
            "diler kharkiya", "ajay hooda", "khasa aala", "khesari", "pawan singh", "shilpi raj",
            "neelkamal", "arvind akela", "ritesh pandey", "nirahua", "akshara singh", "sachin jigar", "sachin-jigar",
            "sunidhi", "shankar ehsaan loy", "aashiqui", "yeh jawaani", "tamasha", "kabir singh",
            "brahmastra", "baarish", "shaadi", "iskq", "ishq", "pyar", "pyaar", "tum hi", "kesariya"
        )
        return markers.any { text.contains(it) }
    }

    private fun timeVibeLabel(hourOfDay: Int): String = when (hourOfDay) {
        in 5..11 -> "Morning Acoustic"
        in 12..16 -> "Afternoon Drive"
        in 17..20 -> "Evening Golden Hour"
        else -> "Midnight Lounge"
    }

    private data class MoodProfile(
        val moodTitle: String,
        val summary: String,
        val playlistTitle: String,
        val searchSeed: String,
        val fallbackQueries: List<String>,
        val albumQueries: List<String>
    )

    private fun classifyMoodProfile(
        userPrompt: String,
        recentTracks: List<Track>,
        hourOfDay: Int
    ): MoodProfile {
        val cleanPrompt = userPrompt.trim()
        val text = cleanPrompt.lowercase()
        val recentArtists = recentTracks
            .map { it.artist.split(",").firstOrNull()?.trim().orEmpty() }
            .filter { it.isNotBlank() && !it.equals("Bollywood Artist", ignoreCase = true) }
            .distinct()
            .take(3)
        val recentHint = recentArtists.firstOrNull()
        val explicitForeign = listOf(
            "english", "western", "foreign", "hollywood", "taylor swift", "justin bieber",
            "the weeknd", "drake", "ed sheeran", "adele", "coldplay", "bts", "k-pop",
            "billie eilish", "travis scott", "kendrick", "post malone", "ariana grande"
        ).any { text.contains(it) }

        // Unless explicit foreign music is requested, strictly default to Indian music (Bollywood, Punjabi, Haryanvi, Bhojpuri, Podcasts)
        if (!explicitForeign) {
            return when {
                text.contains("podcast") || text.contains("kahani") || text.contains("story") || text.contains("ranveer show") || text.contains("audio show") ->
                    MoodProfile(
                        moodTitle = "Indian Podcasts & Stories",
                        summary = "Curated Hindi podcasts, motivational talks, and engaging audio stories.",
                        playlistTitle = "Top Indian Podcasts & Audio Shows",
                        searchSeed = "Hindi Podcast The Ranveer Show Kahaniyan",
                        fallbackQueries = listOf(
                            "The Ranveer Show Hindi Podcast",
                            "Raj Shamani Figuring Out Podcast",
                            "Nikhil Kamath WTF Podcast India",
                            "Prakhar Ke Pravachan Podcast",
                            "BeerBiceps Hindi Motivation",
                            "Hindi Kahaniyan Horror Mystery Podcast",
                            "Chanakya Neeti Audio Hindi",
                            "Mahabharat Stories Hindi Audio",
                            "Sandeep Maheshwari Motivation Hindi",
                            "Bhagavad Gita Hindi Audio Podcast",
                            "Ek Kahani Aisi Bhi Hindi",
                            "Finshots Daily Business Podcast",
                            "Cyrus Says Podcast India",
                            "Kissa Kahani Hindi Audio",
                            "Mythology Tales Hindi Podcast",
                            "Neelesh Misra Yaadon Ka Idiot Box",
                            "Mindset & Productivity Hindi Podcast",
                            "Indian History Stories Hindi Audio",
                            "Suspense Thriller Audio Story Hindi",
                            "Spiritual & Meditation Hindi Talk",
                            "The Seen and the Unseen Podcast",
                            "Dostcast Vinamre Kasanaa Podcast",
                            "Desi True Crime Podcast Hindi",
                            "Paisa Vaisa Personal Finance Podcast"
                        ),
                        albumQueries = listOf("The Ranveer Show", "Yaadon Ka Idiot Box", "Ek Kahani Aisi Bhi")
                    )

                text.contains("90s") || text.contains("rain") || text.contains("nostalg") || text.contains("baarish") ->
                    MoodProfile(
                        moodTitle = "90s Monsoon Nostalgia",
                        summary = "Warm golden-era Hindi classics selected for a nostalgic, comforting atmosphere.",
                        playlistTitle = "Chai, Baarish & 90s Classics",
                        searchSeed = "90s hindi romantic Kumar Sanu Alka Yagnik",
                        fallbackQueries = listOf(
                            "Tujhe Dekha To Kumar Sanu",
                            "Tip Tip Barsa Pani Alka Yagnik",
                            "Pehla Nasha Udit Narayan",
                            "Rim Jhim Gire Sawan Kishore Kumar",
                            "Kuch Kuch Hota Hai Udit Narayan",
                            "Chura Ke Dil Mera Kumar Sanu",
                            "Do Dil Mil Rahe Hain Kumar Sanu",
                            "Mera Dil Bhi Kitna Pagal Hai Kumar Sanu",
                            "Bahon Ke Darmiyan Alka Yagnik",
                            "Ek Ladki Ko Dekha Kumar Sanu",
                            "Aaye Ho Meri Zindagi Mein Udit Narayan",
                            "Tu Mile Dil Khile Kumar Sanu",
                            "Pardesi Pardesi Udit Narayan",
                            "Chaiyya Chaiyya Sukhwinder Singh",
                            "Taal Se Taal Mila Alka Yagnik",
                            "Dil To Pagal Hai Lata Mangeshkar",
                            "Koi Mil Gaya Udit Narayan",
                            "Dholna Udit Narayan",
                            "Tere Naam Udit Narayan",
                            "Kal Ho Naa Ho Sonu Nigam",
                            "Main Yahaan Hoon Udit Narayan"
                        ),
                        albumQueries = listOf("Dilwale Dulhania Le Jayenge", "Kuch Kuch Hota Hai", "1942 A Love Story", "Dil To Pagal Hai")
                    )

                text.contains("sad") || text.contains("heartbreak") || text.contains("breakup") || text.contains("cry") || text.contains("lonely") ->
                    MoodProfile(
                        moodTitle = "Soulful Hindi & Punjabi Heartbreak",
                        summary = "Deep emotional Bollywood and Punjabi ballads curated to match reflective feelings.",
                        playlistTitle = "Midnight Hindi Heartbreak",
                        searchSeed = "Arijit Singh sad hindi heartbreak",
                        fallbackQueries = listOf(
                            "Channa Mereya Arijit Singh",
                            "Agar Tum Saath Ho Alka Yagnik Arijit",
                            "Hamari Adhuri Kahani Arijit Singh",
                            "Tadap Tadap KK",
                            "Phir Bhi Tumko Chaahunga Arijit Singh",
                            "Banjaara Mohammed Irfan",
                            "Mann Bharryaa B Praak",
                            "Filhall B Praak",
                            "Pachtaoge Arijit Singh",
                            "Ae Dil Hai Mushkil Arijit Singh",
                            "Bekhayali Sachet Tandon",
                            "Tujhe Kitna Chahne Lage Arijit Singh",
                            "Kabira Tochi Raina",
                            "Bhula Dena Mustafa Zahid",
                            "Humsafar Akhil Sachdeva",
                            "Naina Dangal Arijit Singh",
                            "Khairiyat Arijit Singh",
                            "Kalank Title Track Arijit Singh",
                            "Thodi Jagah Arijit Singh",
                            "Duniyaa Akhil Dhvani Bhanushali",
                            "Qismat Ammy Virk"
                        ),
                        albumQueries = listOf("Aashiqui 2", "Ae Dil Hai Mushkil", "Kabir Singh", "Rockstar A R Rahman")
                    )

                text.contains("gym") || text.contains("workout") || text.contains("energy") || text.contains("pump") || text.contains("party") || text.contains("hype") || text.contains("dance") ->
                    MoodProfile(
                        moodTitle = "High-Voltage Desi & Haryanvi Pump",
                        summary = "Explosive Punjabi, Haryanvi and Bollywood bangers built to keep momentum locked at peak energy.",
                        playlistTitle = "Desi Gym & Party Ignition",
                        searchSeed = "Karan Aujla Sidhu Moose Wala Haryanvi party gym",
                        fallbackQueries = listOf(
                            "Tauba Tauba Karan Aujla",
                            "Winning Speech Karan Aujla",
                            "Softly Karan Aujla",
                            "295 Sidhu Moose Wala",
                            "5 Foot 8 Inch Haryanvi",
                            "Up To U Dhanda Nyoliwala",
                            "Russian Bandana Dhanda Nyoliwala",
                            "2 Numbari Masoom Sharma",
                            "Millionaire Yo Yo Honey Singh",
                            "Aaj Ki Raat Sachin Jigar",
                            "Proper Patola Diljit Dosanjh",
                            "Kar Gayi Chull Badshah",
                            "Cheques Shubh",
                            "King Shit Shubh",
                            "Brown Munde AP Dhillon",
                            "Zinda Bhaag Milkha Bhaag",
                            "Malhari Vishal Dadlani",
                            "Kala Chashma Badshah",
                            "Badtameez Dil Benny Dayal",
                            "Ghungroo Vishal Shekhar",
                            "52 Gaj Ka Daman Renuka Panwar",
                            "Bahu Kale Ki Ajay Hooda"
                        ),
                        albumQueries = listOf("Making Memories Karan Aujla", "MoonChild Era Diljit Dosanjh", "Moosetape Sidhu Moose Wala", "Glory Yo Yo Honey Singh")
                    )

                text.contains("bhojpuri") || text.contains("bhojpuria") || text.contains("pawan singh") || text.contains("khesari") || text.contains("nirahua") ->
                    MoodProfile(
                        moodTitle = "Bhojpuri Party & Folk Dhamaka",
                        summary = "High-energy Bhojpuri chartbusters and dance anthems.",
                        playlistTitle = "Bhojpuri Dhamaka Mix",
                        searchSeed = "Pawan Singh Khesari Lal Yadav hit songs",
                        fallbackQueries = listOf(
                            "Aayi Nai Pawan Singh Stree 2",
                            "Raja Ji Ke Dilwa Khesari Lal Yadav",
                            "Nathuniya Khesari Lal Yadav",
                            "Nadiya Ke Teere Shilpi Raj",
                            "Lollypop Lagelu Pawan Singh",
                            "Raja Raja Kareja Me Samaja Khesari Lal",
                            "Kamariya Hila Rahi Hai Pawan Singh",
                            "Theke Wali Pawan Singh",
                            "Raat Diya Butake Pawan Singh",
                            "Hari Hari Odhani Pawan Singh",
                            "Palangiya Sone Na Diya Pawan Singh",
                            "Saj Ke Sawar Ke Khesari Lal Yadav",
                            "Lehenga Lucknowa Khesari Lal Yadav",
                            "Marad Abhi Baccha Ba Khesari Lal",
                            "Kala Sari Shilpi Raj",
                            "Patna Ke Pani Shilpi Raj",
                            "Hello Kaun Ritesh Pandey",
                            "Piya Ji Ke Muski Neelkamal Singh",
                            "Pudina Ae Haseena Pawan Singh",
                            "Dilwa Le Gaili Pawan Singh",
                            "Lalki Odhaniya Khesari Lal Yadav"
                        ),
                        albumQueries = listOf("Pawan Singh Superhits", "Khesari Lal Hits", "Bhojpuri Dhamaka")
                    )

                text.contains("haryanvi") || text.contains("desi") || text.contains("jaat") || text.contains("sapna") ->
                    MoodProfile(
                        moodTitle = "Haryanvi Folk & Desi Beats",
                        summary = "Top Haryanvi chartbusters and energetic folk-infused tracks.",
                        playlistTitle = "Haryanvi Top Beats",
                        searchSeed = "Haryanvi DJ song Pranjal Dahiya Sapna Choudhary",
                        fallbackQueries = listOf(
                            "5 Foot 8 Inch Haryanvi",
                            "Up To U Dhanda Nyoliwala",
                            "Russian Bandana Dhanda Nyoliwala",
                            "2 Numbari Masoom Sharma",
                            "Pistol Masoom Sharma",
                            "Blender Masoom Sharma",
                            "Chambal Ke Daku Masoom Sharma",
                            "52 Gaj Ka Daman Renuka Panwar",
                            "Bahu Kale Ki Ajay Hooda",
                            "Jale 2 Haryanvi",
                            "Kabootar Haryanvi Song",
                            "Laad Piya Ke Haryanvi",
                            "Ghani Bawri Haryanvi",
                            "Filter Shot Gulzaar Chhaniwala",
                            "Moto Diler Kharkiya",
                            "Koka Khasa Aala Chahar",
                            "Teri Aakhya Ka Yo Kajal Sapna Choudhary",
                            "Gypsy GD Kaur Dhanda Nyoliwala",
                            "Balam Thanedar Pranjal Dahiya",
                            "Chatak Matak Sapna Choudhary",
                            "Gajban Pani Ne Chali Sapna Choudhary",
                            "Solid Body Ajay Hooda"
                        ),
                        albumQueries = listOf("Haryanvi Superhits", "Desi Haryanvi Party", "Ghani Bawri")
                    )

                text.contains("night") || text.contains("drive") || text.contains("chill") || text.contains("indie") || text.contains("focus") || text.contains("calm") ->
                    MoodProfile(
                        moodTitle = if (text.contains("focus") || text.contains("calm")) "Calm Focus & Acoustic" else "Late Night Hindi Chill",
                        summary = "Smooth acoustic melodies and atmospheric grooves tuned for calm focus and late-night listening.",
                        playlistTitle = if (text.contains("focus") || text.contains("calm")) "Calm Focus & Acoustic Flow" else "Midnight Drive · Hindi Indie",
                        searchSeed = "Anuv Jain Prateek Kuhad AUR midnight chill",
                        fallbackQueries = listOf(
                            "Jo Tum Mere Ho Anuv Jain",
                            "Husn Anuv Jain",
                            "Sahiba Aditya Rikhari",
                            "Kasoor Prateek Kuhad",
                            "Kun Faya Kun A R Rahman",
                            "Tu Hai Kahan AUR",
                            "Shayad Arijit Singh",
                            "Akhiyaan Gulaab Mitraz",
                            "Baarishein Anuv Jain",
                            "Alag Aasmaan Anuv Jain",
                            "Cold Mess Prateek Kuhad",
                            "Iraaday Abdul Hannan",
                            "Choo Lo The Local Train",
                            "Safarnama Lucky Ali",
                            "O Sanam Lucky Ali",
                            "Iktara Amit Trivedi",
                            "Ilahi Arijit Singh",
                            "Gul Anuv Jain",
                            "Qaafirana Arijit Singh",
                            "Kho Gaye Hum Kahan Jasleen Royal",
                            "Ludovico Einaudi Experience"
                        ),
                        albumQueries = listOf("Cold Mess Prateek Kuhad", "Rockstar A R Rahman", "Tamasha A R Rahman", "In a Time Lapse Ludovico Einaudi")
                    )

                text.contains("love") || text.contains("romant") ->
                    MoodProfile(
                        moodTitle = "Timeless Hindi Romance",
                        summary = "Velvet duets and soulful Hindi love anthems curated for an uplifting romantic mood.",
                        playlistTitle = "Velvet Hindi Love Songs",
                        searchSeed = "Shreya Ghoshal Arijit Singh Atif Aslam romantic",
                        fallbackQueries = listOf(
                            "Satranga Arijit Singh",
                            "Sajni Arijit Singh",
                            "O Maahi Arijit Singh",
                            "Apna Bana Le Arijit Singh",
                            "Pehle Bhi Main Vishal Mishra",
                            "Chaleya Arijit Singh",
                            "Ve Kamleya Arijit Singh",
                            "Heeriye Jasleen Royal",
                            "Kesariya Arijit Singh",
                            "Tum Hi Ho Arijit Singh",
                            "Pehli Nazar Mein Atif Aslam",
                            "Tera Ban Jaunga Akhil Sachdeva",
                            "Raabta Arijit Singh",
                            "Tere Sang Yaara Atif Aslam",
                            "Raataan Lambiyan Jubin Nautiyal",
                            "Dekha Tenu Mohammad Faiz",
                            "Tum Se Hi Mohit Chauhan",
                            "Hawayein Arijit Singh",
                            "Tujhe Kitna Chahne Lage Arijit Singh",
                            "Tera Hone Laga Hoon Atif Aslam",
                            "Subhanallah Pritam",
                            "Jeene Laga Hoon Atif Aslam"
                        ),
                        albumQueries = listOf("Aashiqui 2", "Veer Zaara", "Yeh Jawaani Hai Deewani", "Kabir Singh")
                    )

                cleanPrompt.isNotBlank() ->
                    MoodProfile(
                        moodTitle = cleanPrompt.replaceFirstChar { it.uppercase() }.take(42),
                        summary = "Top Indian & vibe-matched studio tracks curated for \"$cleanPrompt\".",
                        playlistTitle = "Arythm · ${cleanPrompt.take(30)} Mix",
                        searchSeed = "$cleanPrompt Indian hits",
                        fallbackQueries = listOf(
                            cleanPrompt,
                            "$cleanPrompt latest songs",
                            "$cleanPrompt top hits",
                            "Aaj Ki Raat Sachin Jigar",
                            "Tauba Tauba Karan Aujla",
                            "Satranga Arijit Singh",
                            "Pehle Bhi Main Vishal Mishra",
                            "Jo Tum Mere Ho Anuv Jain",
                            "Softly Karan Aujla",
                            "Apna Bana Le Arijit Singh",
                            "Sajni Arijit Singh",
                            "Kesariya Arijit Singh",
                            "Cheques Shubh",
                            "Naina Diljit Dosanjh",
                            "Millionaire Yo Yo Honey Singh",
                            "Husn Anuv Jain",
                            "Sahiba Aditya Rikhari",
                            "5 Foot 8 Inch Haryanvi",
                            "2 Numbari Masoom Sharma",
                            "Lollypop Lagelu Pawan Singh",
                            "Tum Hi Ho Arijit Singh",
                            "Kun Faya Kun A R Rahman"
                        ),
                        albumQueries = listOf(cleanPrompt, "Rockstar A R Rahman", "Aashiqui 2", "Making Memories Karan Aujla")
                    )

                else -> {
                    val seed = recentHint ?: "Arijit Singh"
                    val extraQueries = recentArtists.map { "$it latest top songs" }
                    MoodProfile(
                        moodTitle = "${timeVibeLabel(hourOfDay)} Indian Hit Mix",
                        summary = "Curated top Bollywood, Punjabi, Haryanvi and Bhojpuri hits for your day.",
                        playlistTitle = "Arythm Mix · $seed & Friends",
                        searchSeed = "$seed best songs",
                        fallbackQueries = (extraQueries + listOf(
                            "Aaj Ki Raat Sachin Jigar",
                            "Tauba Tauba Karan Aujla",
                            "Satranga Arijit Singh",
                            "Pehle Bhi Main Vishal Mishra",
                            "Jo Tum Mere Ho Anuv Jain",
                            "Softly Karan Aujla",
                            "Apna Bana Le Arijit Singh",
                            "Sajni Arijit Singh",
                            "Kesariya Arijit Singh",
                            "Cheques Shubh",
                            "Naina Diljit Dosanjh",
                            "Millionaire Yo Yo Honey Singh",
                            "Husn Anuv Jain",
                            "Sahiba Aditya Rikhari",
                            "Ve Kamleya Arijit Singh",
                            "Heeriye Jasleen Royal",
                            "5 Foot 8 Inch Haryanvi",
                            "2 Numbari Masoom Sharma",
                            "Lollypop Lagelu Pawan Singh",
                            "Tum Hi Ho Arijit Singh",
                            "Kun Faya Kun A R Rahman"
                        )).distinct(),
                        albumQueries = listOf("Rockstar A R Rahman", "Aashiqui 2", "Making Memories Karan Aujla", "Stree 2 Sachin Jigar")
                    )
                }
            }
        }

        val explicitDesi = isSouthAsianContext(cleanPrompt)
        val historySouthAsianCount = recentTracks.count {
            isSouthAsianContext(it.title, it.artist, it.album, it.genre)
        }
        val preferDesiForAuto = cleanPrompt.isBlank() &&
            recentTracks.isNotEmpty() &&
            historySouthAsianCount >= (recentTracks.size + 1) / 2

        return when {
            explicitDesi -> when {
                text.contains("90s") || text.contains("rain") || text.contains("nostalg") || text.contains("baarish") ->
                    MoodProfile(
                        moodTitle = "90s Monsoon Nostalgia",
                        summary = "Warm golden-era Hindi classics selected for a nostalgic, comforting atmosphere.",
                        playlistTitle = "Chai, Baarish & 90s Classics",
                        searchSeed = "90s hindi romantic Kumar Sanu Alka Yagnik",
                        fallbackQueries = listOf(
                            "Tujhe Dekha To Kumar Sanu",
                            "Tip Tip Barsa Pani Alka Yagnik",
                            "Pehla Nasha Udit Narayan",
                            "Rim Jhim Gire Sawan Kishore Kumar",
                            "Kuch Kuch Hota Hai Udit Narayan",
                            "Chura Ke Dil Mera Kumar Sanu"
                        ),
                        albumQueries = listOf("Dilwale Dulhania Le Jayenge", "Kuch Kuch Hota Hai", "1942 A Love Story", "Dil To Pagal Hai")
                    )

                text.contains("sad") || text.contains("heartbreak") || text.contains("breakup") || text.contains("cry") ->
                    MoodProfile(
                        moodTitle = "Soulful Heartbreak",
                        summary = "Deep emotional Hindi and Punjabi ballads curated to match reflective feelings.",
                        playlistTitle = "Midnight Hindi Heartbreak",
                        searchSeed = "Arijit Singh sad hindi heartbreak",
                        fallbackQueries = listOf(
                            "Channa Mereya Arijit Singh",
                            "Agar Tum Saath Ho Alka Yagnik Arijit",
                            "Hamari Adhuri Kahani Arijit Singh",
                            "Tadap Tadap KK",
                            "Phir Bhi Tumko Chaahunga Arijit Singh",
                            "Banjaara Mohammed Irfan"
                        ),
                        albumQueries = listOf("Aashiqui 2", "Ae Dil Hai Mushkil", "Kabir Singh", "Rockstar A R Rahman")
                    )

                text.contains("gym") || text.contains("workout") || text.contains("energy") || text.contains("pump") || text.contains("party") ->
                    MoodProfile(
                        moodTitle = "High-Voltage Desi Pump",
                        summary = "Explosive Punjabi and Hindi bangers built to keep momentum locked at peak energy.",
                        playlistTitle = "Desi Gym & Party Ignition",
                        searchSeed = "Karan Aujla Sidhu Moose Wala Diljit party gym",
                        fallbackQueries = listOf(
                            "Softly Karan Aujla",
                            "295 Sidhu Moose Wala",
                            "Tauba Tauba Karan Aujla",
                            "Proper Patola Diljit Dosanjh",
                            "Kar Gayi Chull Badshah",
                            "Zinda Siddharth Mahadevan"
                        ),
                        albumQueries = listOf("Making Memories Karan Aujla", "MoonChild Era Diljit Dosanjh", "Moosetape Sidhu Moose Wala", "Glory Yo Yo Honey Singh")
                    )

                text.contains("night") || text.contains("drive") || text.contains("chill") || text.contains("indie") ->
                    MoodProfile(
                        moodTitle = "Late Night Hindi Chill",
                        summary = "Smooth late-night Hindi indie and atmospheric grooves tuned for after-hours listening.",
                        playlistTitle = "Midnight Drive · Hindi Indie",
                        searchSeed = "Anuv Jain Prateek Kuhad AUR midnight chill",
                        fallbackQueries = listOf(
                            "Husn Anuv Jain",
                            "Kasoor Prateek Kuhad",
                            "Kun Faya Kun A R Rahman",
                            "Tu Hai Kahan AUR",
                            "Shayad Arijit Singh",
                            "Sahiba Aditya Rikhari"
                        ),
                        albumQueries = listOf("Cold Mess Prateek Kuhad", "Rockstar A R Rahman", "Tamasha A R Rahman", "Yeh Jawaani Hai Deewani")
                    )

                text.contains("love") || text.contains("romant") ->
                    MoodProfile(
                        moodTitle = "Timeless Hindi Romance",
                        summary = "Velvet duets and soulful Hindi love anthems curated for an uplifting romantic mood.",
                        playlistTitle = "Velvet Hindi Love Songs",
                        searchSeed = "Shreya Ghoshal Arijit Singh Atif Aslam romantic",
                        fallbackQueries = listOf(
                            "Tum Hi Ho Arijit Singh",
                            "Pehli Nazar Mein Atif Aslam",
                            "Tera Ban Jaunga Akhil Sachdeva",
                            "Apna Bana Le Arijit Singh",
                            "Raabta Arijit Singh",
                            "Tere Sang Yaara Atif Aslam"
                        ),
                        albumQueries = listOf("Aashiqui 2", "Veer Zaara", "Yeh Jawaani Hai Deewani", "Kabir Singh")
                    )

                else ->
                    MoodProfile(
                        moodTitle = cleanPrompt.replaceFirstChar { it.uppercase() }.take(42),
                        summary = "Official tracks and albums matched directly to \"$cleanPrompt\".",
                        playlistTitle = "Arythm · ${cleanPrompt.take(30)}",
                        searchSeed = cleanPrompt,
                        fallbackQueries = listOf(
                            cleanPrompt,
                            "$cleanPrompt top songs",
                            "Kesariya Arijit Singh",
                            "Softly Karan Aujla",
                            "Tum Hi Ho Arijit Singh",
                            "Kun Faya Kun A R Rahman"
                        ),
                        albumQueries = listOf(cleanPrompt, "Rockstar A R Rahman", "Aashiqui 2", "Making Memories Karan Aujla")
                    )
            }

            text.contains("focus") || text.contains("study") || text.contains("work") || text.contains("coding") || text.contains("deep") ->
                MoodProfile(
                    moodTitle = "Deep Focus & Flow State",
                    summary = "Distraction-free instrumental, neo-classical, and ambient soundscapes built for concentration.",
                    playlistTitle = "Deep Focus · Instrumental & Ambient",
                    searchSeed = "deep focus instrumental ambient study music",
                    fallbackQueries = listOf(
                        "Ludovico Einaudi Experience",
                        "Hans Zimmer Time",
                        "Nujabes Feather",
                        "Yiruma River Flows in You",
                        "Olafur Arnalds Near Light",
                        "Max Richter On The Nature of Daylight"
                    ),
                    albumQueries = listOf("In a Time Lapse Ludovico Einaudi", "Modal Soul Nujabes", "Interstellar Hans Zimmer", "Elements Ludovico Einaudi")
                )

            text.contains("calm") || text.contains("sleep") || text.contains("relax") || text.contains("peace") || text.contains("meditat") || text.contains("rain") || text.contains("soft") ->
                MoodProfile(
                    moodTitle = "Calm & Peaceful Escape",
                    summary = "Soft acoustic textures, dreamy indie, and gentle piano melodies to help you unwind.",
                    playlistTitle = "Quiet Hours · Calm & Acoustic",
                    searchSeed = "calm relaxing soft acoustic ambient music",
                    fallbackQueries = listOf(
                        "Cigarettes After Sex Apocalypse",
                        "Bon Iver Holocene",
                        "Lord Huron The Night We Met",
                        "Billie Eilish Everything I Wanted",
                        "Yiruma River Flows in You",
                        "Arijit Singh Shayad"
                    ),
                    albumQueries = listOf("Cry Cigarettes After Sex", "For Emma Forever Ago Bon Iver", "Strange Trails Lord Huron", "After Hours The Weeknd")
                )

            text.contains("gym") || text.contains("workout") || text.contains("energy") || text.contains("pump") || text.contains("run") || text.contains("cardio") || text.contains("hype") || text.contains("phonk") ->
                MoodProfile(
                    moodTitle = "High-Voltage Adrenaline",
                    summary = "Hard-hitting hip-hop, synth-pop, and stadium anthems tuned for maximum workout momentum.",
                    playlistTitle = "Peak Power · Workout & Pump",
                    searchSeed = "high energy workout pump hip hop electronic songs",
                    fallbackQueries = listOf(
                        "Eminem Till I Collapse",
                        "The Weeknd Blinding Lights",
                        "Imagine Dragons Believer",
                        "Kendrick Lamar HUMBLE",
                        "Karan Aujla Tauba Tauba",
                        "Daft Punk Harder Better Faster Stronger"
                    ),
                    albumQueries = listOf("After Hours The Weeknd", "Discovery Daft Punk", "DAMN Kendrick Lamar", "Evolve Imagine Dragons")
                )

            text.contains("sad") || text.contains("heartbreak") || text.contains("breakup") || text.contains("cry") || text.contains("lonely") || text.contains("hurt") ->
                MoodProfile(
                    moodTitle = "Heartbreak & Midnight Blues",
                    summary = "Raw emotional ballads and introspective soul tracks crafted for reflective listening.",
                    playlistTitle = "Late Night Tears & Soul Ballads",
                    searchSeed = "emotional heartbreak ballads sad songs",
                    fallbackQueries = listOf(
                        "Adele Someone Like You",
                        "Joji Glimpse of Us",
                        "Coldplay Fix You",
                        "Lewis Capaldi Someone You Loved",
                        "Billie Eilish What Was I Made For",
                        "Channa Mereya Arijit Singh"
                    ),
                    albumQueries = listOf("21 Adele", "Smithereens Joji", "A Rush of Blood to the Head Coldplay", "Aashiqui 2")
                )

            text.contains("night") || text.contains("drive") || text.contains("chill") || text.contains("lofi") || text.contains("lo-fi") || text.contains("neon") ->
                MoodProfile(
                    moodTitle = "Midnight Neon Drive",
                    summary = "Atmospheric R&B, dreamy synthwave, and smooth after-hours grooves for night drives.",
                    playlistTitle = "After Hours · Night Drive Chill",
                    searchSeed = "midnight drive chill r&b synthwave songs",
                    fallbackQueries = listOf(
                        "The Weeknd Starboy",
                        "Joji Slow Dancing in the Dark",
                        "Frank Ocean Pink + White",
                        "Tame Impala The Less I Know The Better",
                        "Arctic Monkeys 505",
                        "Anuv Jain Husn"
                    ),
                    albumQueries = listOf("After Hours The Weeknd", "Currents Tame Impala", "Blonde Frank Ocean", "AM Arctic Monkeys")
                )

            text.contains("happy") || text.contains("feel good") || text.contains("party") || text.contains("dance") || text.contains("summer") || text.contains("upbeat") || text.contains("fun") ->
                MoodProfile(
                    moodTitle = "Feel-Good & Euphoria",
                    summary = "Bright pop, nu-disco, and feel-good anthems to lift the room immediately.",
                    playlistTitle = "Golden Hour · Feel-Good Pop",
                    searchSeed = "feel good upbeat pop funk dance songs",
                    fallbackQueries = listOf(
                        "Dua Lipa Levitating",
                        "Bruno Mars Uptown Funk",
                        "Harry Styles As It Was",
                        "The Weeknd Save Your Tears",
                        "Daft Punk Get Lucky",
                        "Softly Karan Aujla"
                    ),
                    albumQueries = listOf("Future Nostalgia Dua Lipa", "Harry's House Harry Styles", "Random Access Memories Daft Punk", "Dawn FM The Weeknd")
                )

            text.contains("love") || text.contains("romant") || text.contains("crush") || text.contains("date") ->
                MoodProfile(
                    moodTitle = "Velvet Romance",
                    summary = "Intimate love songs, warm R&B duets, and timeless acoustic declarations.",
                    playlistTitle = "Velvet Romance & Slow Jams",
                    searchSeed = "romantic love duets r&b acoustic songs",
                    fallbackQueries = listOf(
                        "Lady Gaga Bruno Mars Die With A Smile",
                        "Ed Sheeran Perfect",
                        "Taylor Swift Lover",
                        "Stephen Sanchez Until I Found You",
                        "Daniel Caesar Best Part",
                        "Tum Hi Ho Arijit Singh"
                    ),
                    albumQueries = listOf("Divide Ed Sheeran", "Lover Taylor Swift", "Freudian Daniel Caesar", "Aashiqui 2")
                )

            text.contains("rock") || text.contains("metal") || text.contains("punk") || text.contains("grunge") || text.contains("guitar") || text.contains("indie") ->
                MoodProfile(
                    moodTitle = "Electric Guitars & Indie Soul",
                    summary = "Driving guitars, stadium hooks, and timeless alternative & indie albums.",
                    playlistTitle = "Modern Rock & Indie Anthems",
                    searchSeed = "alternative rock indie guitar songs",
                    fallbackQueries = listOf(
                        "Arctic Monkeys Do I Wanna Know",
                        "Queen Bohemian Rhapsody",
                        "Coldplay Viva La Vida",
                        "Linkin Park Numb",
                        "Tame Impala Borderline",
                        "Nirvana Smells Like Teen Spirit"
                    ),
                    albumQueries = listOf("AM Arctic Monkeys", "Currents Tame Impala", "Meteora Linkin Park", "Parachutes Coldplay")
                )

            text.contains("hip hop") || text.contains("hip-hop") || text.contains("rap") || text.contains("trap") || text.contains("drill") || text.contains("r&b") || text.contains("rnb") ->
                MoodProfile(
                    moodTitle = "Urban Rhythm, Rap & R&B",
                    summary = "Crisp percussion, heavy basslines, and acclaimed rap & R&B releases.",
                    playlistTitle = "Midnight Bars & Velvet R&B",
                    searchSeed = "hip hop rap r&b top songs",
                    fallbackQueries = listOf(
                        "Kendrick Lamar HUMBLE",
                        "SZA Snooze",
                        "Travis Scott Goosebumps",
                        "Drake God's Plan",
                        "Metro Boomin Creepin",
                        "Eminem Lose Yourself"
                    ),
                    albumQueries = listOf("SOS SZA", "DAMN Kendrick Lamar", "Astroworld Travis Scott", "Take Care Drake")
                )

            cleanPrompt.isNotBlank() ->
                MoodProfile(
                    moodTitle = cleanPrompt.replaceFirstChar { it.uppercase() }.take(42),
                    summary = "Curated tracks and official studio albums matched directly to \"$cleanPrompt\".",
                    playlistTitle = "Arythm · ${cleanPrompt.take(32)} Mix",
                    searchSeed = cleanPrompt,
                    fallbackQueries = listOf(
                        cleanPrompt,
                        "$cleanPrompt best songs",
                        "$cleanPrompt top hits",
                        "$cleanPrompt acoustic",
                        "$cleanPrompt essentials"
                    ),
                    albumQueries = listOf(
                        cleanPrompt,
                        "$cleanPrompt album"
                    )
                )

            preferDesiForAuto -> {
                val seed = recentHint ?: "Arijit Singh"
                val extraQueries = recentArtists.map { "$it top songs" }
                MoodProfile(
                    moodTitle = "${timeVibeLabel(hourOfDay)} Taste Read",
                    summary = "Auto-read from your recent listening (${recentHint ?: "Hindi & Punjabi"}) and current time of day.",
                    playlistTitle = "Arythm Mix · $seed & Friends",
                    searchSeed = "$seed best songs",
                    fallbackQueries = (extraQueries + listOf(
                        "Kesariya Arijit Singh",
                        "Softly Karan Aujla",
                        "Husn Anuv Jain",
                        "Satranga Arijit Singh",
                        "Kun Faya Kun A R Rahman"
                    )).distinct(),
                    albumQueries = listOf("Rockstar A R Rahman", "Aashiqui 2", "Making Memories Karan Aujla", "Yeh Jawaani Hai Deewani")
                )
            }

            else -> {
                val seed = recentHint ?: timeVibeLabel(hourOfDay)
                val extraQueries = recentArtists.map { "$it top songs" }
                val timeSongs = when (hourOfDay) {
                    in 5..11 -> listOf("Ed Sheeran Photograph", "Anuv Jain Husn", "Coldplay Yellow", "Billie Eilish Birds of a Feather")
                    in 12..16 -> listOf("Dua Lipa Levitating", "Harry Styles As It Was", "Softly Karan Aujla", "Tame Impala The Less I Know The Better")
                    in 17..20 -> listOf("The Weeknd Save Your Tears", "Kesariya Arijit Singh", "Arctic Monkeys 505", "Post Malone Circles")
                    else -> listOf("The Weeknd After Hours", "Joji Slow Dancing in the Dark", "Cigarettes After Sex Apocalypse", "Kun Faya Kun A R Rahman")
                }
                val timeAlbums = when (hourOfDay) {
                    in 5..11 -> listOf("Parachutes Coldplay", "Divide Ed Sheeran", "For Emma Forever Ago Bon Iver")
                    in 12..16 -> listOf("Future Nostalgia Dua Lipa", "Currents Tame Impala", "Making Memories Karan Aujla")
                    in 17..20 -> listOf("After Hours The Weeknd", "AM Arctic Monkeys", "Rockstar A R Rahman")
                    else -> listOf("After Hours The Weeknd", "Cry Cigarettes After Sex", "Nectar Joji", "Aashiqui 2")
                }
                MoodProfile(
                    moodTitle = timeVibeLabel(hourOfDay),
                    summary = "Auto-read from your listening taste${if (recentHint != null) " ($recentHint)" else ""} and current time of day.",
                    playlistTitle = "Arythm Flow · $seed",
                    searchSeed = if (recentHint != null) "$recentHint top songs" else timeVibeLabel(hourOfDay),
                    fallbackQueries = (extraQueries + timeSongs).distinct(),
                    albumQueries = timeAlbums
                )
            }
        }
    }

    internal fun extractSongQueriesFromItems(items: List<TinyFishSearchItem>): List<String> {
        val noisePattern = Regex(
            "(?i)\\b(spotify|youtube|gaana|jiosaavn|wynk|apple music|lyrics|mp3|download|official video|full song|playlist|wikipedia|top \\d+|songs list)\\b"
        )
        val candidates = mutableListOf<String>()
        for (item in items) {
            val cleanedTitle = item.title
                .replace(Regex("\\|.*$"), "")
                .replace(Regex("\\[.*?]"), "")
                .replace(noisePattern, " ")
                .replace(Regex("\\s+"), " ")
                .trim(' ', '-', '·', ':', ',')

            if (cleanedTitle.length in 5..65 && !cleanedTitle.contains("http", ignoreCase = true)) {
                candidates.add(cleanedTitle)
            }

            // Extract quoted song titles from snippets if present
            val quoted = Regex(""""([^"]{4,45})"""").findAll(item.snippet)
            for (match in quoted) {
                val q = match.groupValues[1]
                    .replace(noisePattern, " ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                if (q.length in 4..45) {
                    candidates.add(q)
                }
            }
        }
        return candidates.distinctBy { it.lowercase() }.take(8)
    }

    companion object {
        const val PLACEHOLDER_KEY = "TINYFISH_API_KEY_PLACEHOLDER"
        const val FREEMODEL_PLACEHOLDER_KEY = "FREEMODEL_API_KEY_PLACEHOLDER"
        const val FREEMODEL_BASE_URL = "https://freemodel.in/v1"
    }
}
