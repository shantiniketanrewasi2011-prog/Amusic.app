package com.example.ai

import com.example.BuildConfig
import com.example.model.MoodReadingResult
import com.example.model.SongDnaResult
import com.example.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Collections
import java.util.concurrent.TimeUnit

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

class TinyFishAiService {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val autoTasteCache: MutableMap<String, AutoTasteRecommendation> =
        Collections.synchronizedMap(
            object : LinkedHashMap<String, AutoTasteRecommendation>(24, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, AutoTasteRecommendation>?): Boolean {
                    return size > 24
                }
            }
        )

    fun hasConfiguredApiKey(): Boolean {
        val key = BuildConfig.TINYFISH_API_KEY.trim()
        return key.isNotBlank() && key != PLACEHOLDER_KEY
    }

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
        refreshSalt: Int = 0
    ): AutoTasteRecommendation = withContext(Dispatchers.IO) {
        val seedTrack = currentTrack ?: recentHistory.firstOrNull() ?: favorites.firstOrNull()
        val primaryArtist = seedTrack?.artist
            ?.split(",")
            ?.firstOrNull()
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals("Bollywood Artist", ignoreCase = true) && !it.equals("Unknown", ignoreCase = true) }

        val topHistoryArtists = (recentHistory + favorites)
            .mapNotNull { t ->
                t.artist.split(",").firstOrNull()?.trim()?.takeIf {
                    it.isNotBlank() && !it.equals("Bollywood Artist", ignoreCase = true) && !it.equals("Unknown", ignoreCase = true)
                }
            }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key }
            .take(4)

        val cacheKey = "${seedTrack?.id.orEmpty()}|${primaryArtist.orEmpty()}|${topHistoryArtists.take(2).joinToString(",")}|${hourOfDay / 4}|$refreshSalt"
        autoTasteCache[cacheKey]?.let { return@withContext it }

        val liveQuery = if (seedTrack != null && primaryArtist != null) {
            "songs and albums similar to ${seedTrack.title} $primaryArtist bollywood hindi punjabi"
        } else {
            "best trending bollywood hindi punjabi albums similar to ${topHistoryArtists.firstOrNull() ?: "Arijit Singh"}"
        }

        val liveItems = searchTinyFishIfConfigured(liveQuery, numResults = 8, country = "in")
        val aiExtracted = extractSongQueriesFromItems(liveItems)

        val expansion = buildSimilarityGraph(
            seedTrack = seedTrack,
            primaryArtist = primaryArtist,
            historyArtists = topHistoryArtists,
            hourOfDay = hourOfDay
        )

        val rng = kotlin.random.Random(System.nanoTime() xor refreshSalt.toLong())
        val combinedSongs = (aiExtracted + expansion.songQueries)
            .map { it.trim() }
            .filter { it.length >= 4 }
            .distinctBy { it.lowercase() }
            .shuffled(rng)
            .take(8)

        val combinedAlbums = expansion.albumQueries
            .map { it.trim() }
            .filter { it.length >= 4 }
            .distinctBy { it.lowercase() }
            .take(6)

        val combinedArtists = expansion.similarArtists
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .take(5)

        val subtitle = when {
            seedTrack != null && primaryArtist != null ->
                "TinyFish AI · Because you listen to ${seedTrack.title} · $primaryArtist"
            primaryArtist != null ->
                "TinyFish AI · Inspired by your $primaryArtist plays"
            else ->
                "TinyFish AI · Auto-curated for your ${timeVibeLabel(hourOfDay)} flow"
        }

        val recommendation = AutoTasteRecommendation(
            tasteProfileLabel = expansion.tasteProfileLabel,
            subtitle = subtitle,
            songQueries = combinedSongs,
            albumQueries = combinedAlbums,
            similarArtists = combinedArtists
        )
        autoTasteCache[cacheKey] = recommendation
        recommendation
    }

    suspend fun readListenerMood(
        userMoodPrompt: String,
        recentTracks: List<Track>,
        hourOfDay: Int
    ): MoodReadingResult = withContext(Dispatchers.IO) {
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
            .distinctBy { it.lowercase() }
            .take(8)

        val liveInsight = items
            .mapNotNull { it.snippet.ifBlank { it.description }.takeIf { s -> s.length > 24 } }
            .firstOrNull()
            ?.replace(Regex("\\s+"), " ")
            ?.take(150)

        val summary = buildString {
            append(vibeProfile.summary)
            if (!liveInsight.isNullOrBlank()) {
                append(" TinyFish AI matched: ")
                append(liveInsight)
                if (!liveInsight.endsWith(".")) append(".")
            }
        }

        MoodReadingResult(
            detectedMood = vibeProfile.moodTitle,
            moodSummary = summary,
            playlistTitle = vibeProfile.playlistTitle,
            searchQueries = combinedQueries
        )
    }

    suspend fun analyzeSongDna(track: Track): SongDnaResult = withContext(Dispatchers.IO) {
        val query = "\"${track.title}\" \"${track.artist}\" song meaning mood genre"
        val items = try {
            searchTinyFishIfConfigured(query, numResults = 6, country = "in")
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }

        val corpus = items.joinToString(" ") { "${it.title} ${it.description} ${it.snippet}" } +
            " ${track.title} ${track.artist} ${track.album} ${track.genre}"
        val lowerCorpus = corpus.lowercase()

        val detectedTags = buildList {
            if (lowerCorpus.contains("romant") || lowerCorpus.contains("love") || lowerCorpus.contains("ishq") || lowerCorpus.contains("tum") || lowerCorpus.contains("kesariya")) add("Romantic")
            if (lowerCorpus.contains("sad") || lowerCorpus.contains("heartbreak") || lowerCorpus.contains("emotional") || lowerCorpus.contains("channa")) add("Soulful & Deep")
            if (lowerCorpus.contains("dance") || lowerCorpus.contains("party") || lowerCorpus.contains("club") || lowerCorpus.contains("upbeat") || lowerCorpus.contains("tauba") || lowerCorpus.contains("dhurandhar")) add("High Energy")
            if (lowerCorpus.contains("sufi") || lowerCorpus.contains("spiritual") || lowerCorpus.contains("qawwali") || lowerCorpus.contains("kun")) add("Sufi Aura")
            if (lowerCorpus.contains("punjabi") || lowerCorpus.contains("hip hop") || lowerCorpus.contains("rap") || lowerCorpus.contains("aujla") || lowerCorpus.contains("diljit")) add("Punjabi Groove")
            if (lowerCorpus.contains("acoustic") || lowerCorpus.contains("chill") || lowerCorpus.contains("lofi") || lowerCorpus.contains("anuv")) add("Warm Acoustic")
            if (lowerCorpus.contains("90s") || lowerCorpus.contains("classic") || lowerCorpus.contains("retro") || lowerCorpus.contains("kumar sanu")) add("Golden Nostalgia")
            if (isEmpty()) {
                add(track.genre.ifBlank { "Bollywood" })
                add("Melodic")
                add("Listener Favorite")
            }
        }.distinct().take(5)

        val topSnippet = items
            .mapNotNull { it.snippet.ifBlank { it.description }.takeIf { s -> s.length > 28 } }
            .firstOrNull()
            ?.replace(Regex("\\s+"), " ")
            ?.take(210)

        val vibeSummary = topSnippet ?: "\"${track.title}\" by ${track.artist} blends expressive ${track.genre} phrasing with rich harmonic hooks from ${track.album.ifBlank { "contemporary Desi cinema" }}."

        val musicalElements = buildString {
            append("Genre: ${track.genre}")
            if (track.album.isNotBlank()) append(" · Album: ${track.album}")
            if (track.durationSec > 0L) {
                val mins = track.durationSec / 60
                val secs = track.durationSec % 60
                append(" · Runtime: ${mins}:${secs.toString().padStart(2, '0')}")
            }
            append(" · Lead Vocal: ${track.artist}")
        }

        val bestMoment = when {
            detectedTags.any { it.contains("High Energy") || it.contains("Groove") } ->
                "Late-evening drives, workouts, and weekend celebration queues."
            detectedTags.any { it.contains("Soulful") || it.contains("Acoustic") } ->
                "Rainy evenings, quiet focus sessions, and midnight headphone listening."
            else ->
                "Anytime Bollywood mix, evening wind-down, or singing along with synced lyrics."
        }

        val extractedSimilar = extractSongQueriesFromItems(items)
            .filterNot { it.contains(track.title, ignoreCase = true) }
        val expansion = buildSimilarityGraph(
            seedTrack = track,
            primaryArtist = track.artist.split(",").firstOrNull()?.trim(),
            historyArtists = emptyList(),
            hourOfDay = 20
        )
        val similarQueries = (extractedSimilar + expansion.songQueries)
            .distinctBy { it.lowercase() }
            .take(5)

        SongDnaResult(
            trackTitle = track.title,
            vibeSummary = vibeSummary,
            moodTags = detectedTags,
            musicalElements = musicalElements,
            bestMoment = bestMoment,
            similarQueries = similarQueries
        )
    }

    suspend fun generateRadioQueries(seedTrack: Track): List<String> = withContext(Dispatchers.IO) {
        val query = "songs similar to ${seedTrack.title} ${seedTrack.artist} bollywood"
        val items = try {
            searchTinyFishIfConfigured(query, numResults = 10, country = "in")
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }

        val extracted = extractSongQueriesFromItems(items)
            .filterNot { it.equals("${seedTrack.title} ${seedTrack.artist}", ignoreCase = true) }

        val expansion = buildSimilarityGraph(
            seedTrack = seedTrack,
            primaryArtist = seedTrack.artist.split(",").firstOrNull()?.trim(),
            historyArtists = emptyList(),
            hourOfDay = 19
        )
        (extracted + expansion.songQueries + expansion.albumQueries)
            .distinctBy { it.lowercase() }
            .take(10)
    }

    suspend fun generateFlowQueries(seedTrack: Track, vibeTag: String? = null): List<String> = withContext(Dispatchers.IO) {
        val leadArtist = seedTrack.artist.split(",").firstOrNull()?.trim().orEmpty().ifBlank { "Arijit Singh" }
        val cleanVibe = vibeTag?.trim().orEmpty()
        if (cleanVibe.isNotBlank() && !cleanVibe.equals("Auto Match", ignoreCase = true)) {
            val vibeQuery = "best $cleanVibe bollywood hindi punjabi songs similar to ${seedTrack.title} $leadArtist"
            val items = searchTinyFishIfConfigured(vibeQuery, numResults = 8, country = "in")
            val extracted = extractSongQueriesFromItems(items)
            val fallback = when (cleanVibe.lowercase()) {
                "energy boost" -> listOf(
                    "Karan Aujla Tauba Tauba",
                    "Badshah Kar Gayi Chull",
                    "Diljit Dosanjh Proper Patola",
                    "Yo Yo Honey Singh Brown Rang",
                    "Sidhu Moose Wala 295",
                    "Zinda Bhaag Milkha Bhaag"
                )
                "midnight chill" -> listOf(
                    "Anuv Jain Husn",
                    "Prateek Kuhad Cold Mess",
                    "Arijit Singh Shayad",
                    "Kun Faya Kun A R Rahman",
                    "Tu Hai Kahan AUR",
                    "Tere Hawaale Arijit Singh"
                )
                "romantic" -> listOf(
                    "Tum Hi Ho Arijit Singh",
                    "Apna Bana Le Bhediya",
                    "Atif Aslam Tera Hone Laga Hoon",
                    "Shreya Ghoshal Teri Meri",
                    "Kesariya Brahmastra",
                    "Pehle Bhi Main Vishal Mishra"
                )
                "punjabi" -> listOf(
                    "Softly Karan Aujla",
                    "Lover Diljit Dosanjh",
                    "Cheema Y Shubh",
                    "Excuses AP Dhillon",
                    "295 Sidhu Moose Wala",
                    "Libaas Kaka"
                )
                else -> listOf("$leadArtist $cleanVibe hits", "$cleanVibe bollywood songs")
            }
            return@withContext (extracted + fallback).distinctBy { it.lowercase() }.shuffled().take(8)
        }
        generateRadioQueries(seedTrack).shuffled()
    }

    fun streamLyricsTranslation(
        track: Track,
        lyricsText: String,
        targetLanguage: String
    ): Flow<String> = flow {
        val searchQuery = "${track.title} ${track.artist} lyrics meaning $targetLanguage"
        val items = try {
            searchTinyFishIfConfigured(searchQuery, numResults = 5, country = "in")
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }

        val firstUrl = items.firstOrNull { it.url.startsWith("http") }?.url
        val fetchedText = if (!firstUrl.isNullOrBlank()) {
            fetchTinyFishPage(firstUrl)
                ?.replace(Regex("\\s+"), " ")
                ?.take(700)
        } else null

        val insights = items.mapNotNull { item ->
            item.snippet.ifBlank { item.description }.takeIf { it.length > 20 }
        }.take(3)

        val builder = StringBuilder()
        builder.append("TinyFish AI · $targetLanguage Context & Meaning\n")
        builder.append("${track.title} — ${track.artist}\n\n")
        emit(builder.toString())

        if (insights.isNotEmpty()) {
            builder.append("Lyrical Meaning Highlights:\n")
            insights.forEach { snippet ->
                builder.append("• ").append(snippet.replace(Regex("\\s+"), " ").trim()).append("\n")
            }
            builder.append("\n")
            emit(builder.toString())
        } else {
            builder.append("Theme & Interpretation ($targetLanguage):\n")
            builder.append("• \"${track.title}\" expresses the signature emotional atmosphere of ${track.artist}, from ${track.album.ifBlank { "modern Bollywood" }}.\n\n")
            emit(builder.toString())
        }

        if (!fetchedText.isNullOrBlank()) {
            builder.append("Source Breakdown ($targetLanguage):\n")
            builder.append(fetchedText.trim()).append("\n\n")
            emit(builder.toString())
        }

        val lines = lyricsText.lines().map { it.trim() }.filter { it.isNotBlank() }.take(18)
        if (lines.isNotEmpty()) {
            builder.append("Original Lyrics Reference:\n")
            lines.forEach { line ->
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
        hourOfDay: Int
    ): SimilarityExpansion {
        val signature = listOfNotNull(
            seedTrack?.title,
            seedTrack?.artist,
            seedTrack?.album,
            seedTrack?.genre,
            primaryArtist,
            historyArtists.firstOrNull()
        ).joinToString(" ").lowercase()

        return when {
            signature.contains("arijit") || signature.contains("pritam") || signature.contains("aashiqui") || signature.contains("brahmastra") ->
                SimilarityExpansion(
                    tasteProfileLabel = "Soulful Bollywood Romance",
                    songQueries = listOf(
                        "Arijit Singh Pritam best songs",
                        "Atif Aslam romantic Bollywood hits",
                        "Vishal Mishra romantic songs",
                        "Darshan Raval love hits",
                        "Mithoon Tum Hi Ho hits",
                        "Jubin Nautiyal romantic hits"
                    ),
                    albumQueries = listOf(
                        "Aashiqui 2 full album",
                        "Yeh Jawaani Hai Deewani songs",
                        "Ae Dil Hai Mushkil album",
                        "Animal Bollywood album songs"
                    ),
                    similarArtists = listOf("Arijit Singh", "Pritam", "Atif Aslam", "Vishal Mishra", "Shreya Ghoshal")
                )

            signature.contains("aujla") || signature.contains("sidhu") || signature.contains("diljit") || signature.contains("shubh") || signature.contains("ap dhillon") || signature.contains("punjabi") ->
                SimilarityExpansion(
                    tasteProfileLabel = "Punjabi Urban & Bass",
                    songQueries = listOf(
                        "Karan Aujla top Punjabi songs",
                        "Diljit Dosanjh latest hits",
                        "Shubh Punjabi bass hits",
                        "AP Dhillon hit songs",
                        "Talwiinder new songs",
                        "Guru Randhawa dance hits"
                    ),
                    albumQueries = listOf(
                        "Making Memories Karan Aujla",
                        "MoonChild Era Diljit Dosanjh",
                        "Moosetape Sidhu Moose Wala",
                        "Ghost Diljit Dosanjh album"
                    ),
                    similarArtists = listOf("Karan Aujla", "Diljit Dosanjh", "Shubh", "AP Dhillon", "Talwiinder")
                )

            signature.contains("anuv") || signature.contains("prateek") || signature.contains("aur") || signature.contains("indie") || signature.contains("acoustic") ->
                SimilarityExpansion(
                    tasteProfileLabel = "Hindi Indie & Warm Acoustic",
                    songQueries = listOf(
                        "Anuv Jain acoustic songs",
                        "Prateek Kuhad indie hits",
                        "Aditya Rikhari Sahiba hits",
                        "AUR Tu Hai Kahan vibes",
                        "Mitraz indie Hindi songs",
                        "Hasan Raheem chill hits"
                    ),
                    albumQueries = listOf(
                        "Husn Anuv Jain indie",
                        "Kasoor Prateek Kuhad album",
                        "Shikayat AUR Hindi indie",
                        "Coke Studio India soulful hits"
                    ),
                    similarArtists = listOf("Anuv Jain", "Prateek Kuhad", "AUR", "Aditya Rikhari", "Mitraz")
                )

            signature.contains("badshah") || signature.contains("honey") || signature.contains("raftaar") || signature.contains("divine") || signature.contains("shashwat") || signature.contains("dhurandhar") || signature.contains("hip hop") ->
                SimilarityExpansion(
                    tasteProfileLabel = "High-Voltage Desi Hip-Hop & Bass",
                    songQueries = listOf(
                        "Yo Yo Honey Singh party hits",
                        "Badshah Bollywood club songs",
                        "DIVINE Desi hip hop hits",
                        "Hanumankind high energy hits",
                        "Nucleya Bollywood bass remix",
                        "Vishal Dadlani high energy songs"
                    ),
                    albumQueries = listOf(
                        "Glory Yo Yo Honey Singh",
                        "Ek Tha Raja Badshah",
                        "Street Dancer 3D album",
                        "Pathaan Jawan Vishal Sheykhar"
                    ),
                    similarArtists = listOf("Badshah", "Yo Yo Honey Singh", "DIVINE", "Karan Aujla", "Vishal-Shekhar")
                )

            signature.contains("shreya") || signature.contains("kumar sanu") || signature.contains("alka") || signature.contains("udit") || signature.contains("sonu") || signature.contains("90s") ->
                SimilarityExpansion(
                    tasteProfileLabel = "Golden Melody & Evergreen Classics",
                    songQueries = listOf(
                        "Shreya Ghoshal evergreen hits",
                        "Sonu Nigam romantic Bollywood",
                        "KK soulful Bollywood hits",
                        "Kumar Sanu Alka Yagnik 90s",
                        "Udit Narayan classic hits",
                        "Mohit Chauhan Rockstar songs"
                    ),
                    albumQueries = listOf(
                        "Rockstar A R Rahman album",
                        "Veer Zaara soundtrack",
                        "Dilwale Dulhania Le Jayenge",
                        "Kal Ho Naa Ho Shankar Ehsaan Loy"
                    ),
                    similarArtists = listOf("Shreya Ghoshal", "Sonu Nigam", "KK", "Mohit Chauhan", "Udit Narayan")
                )

            signature.contains("rahman") || signature.contains("sufi") || signature.contains("nusrat") || signature.contains("rahat") ->
                SimilarityExpansion(
                    tasteProfileLabel = "Sufi Soul & Cinema Scores",
                    songQueries = listOf(
                        "A R Rahman timeless Hindi songs",
                        "Rahat Fateh Ali Khan Sufi",
                        "Kailash Kher soulful hits",
                        "Mohit Chauhan Kun Faya Kun",
                        "Amit Trivedi Qawwali indie"
                    ),
                    albumQueries = listOf(
                        "Rockstar A R Rahman",
                        "Raanjhanaa soundtrack",
                        "Jodhaa Akbar album",
                        "Lootera Amit Trivedi"
                    ),
                    similarArtists = listOf("A.R. Rahman", "Mohit Chauhan", "Rahat Fateh Ali Khan", "Amit Trivedi")
                )

            else -> {
                val lead = primaryArtist ?: historyArtists.firstOrNull() ?: "Arijit Singh"
                SimilarityExpansion(
                    tasteProfileLabel = "${timeVibeLabel(hourOfDay)} Mix",
                    songQueries = listOfNotNull(
                        "$lead top songs",
                        seedTrack?.album?.takeIf { it.isNotBlank() && !it.equals("Bollywood", ignoreCase = true) }?.let { "$it album songs" },
                        "Pritam Arijit Singh hits",
                        "Shreya Ghoshal romantic Bollywood",
                        "Karan Aujla trending Punjabi",
                        "Anuv Jain acoustic Hindi"
                    ),
                    albumQueries = listOf(
                        "Aashiqui 2 album",
                        "Yeh Jawaani Hai Deewani album",
                        "Stree 2 Bollywood soundtrack",
                        "Making Memories Karan Aujla"
                    ),
                    similarArtists = (listOfNotNull(primaryArtist) + historyArtists + listOf("Arijit Singh", "Shreya Ghoshal", "Pritam", "Karan Aujla")).distinct().take(5)
                )
            }
        }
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
        val fallbackQueries: List<String>
    )

    private fun classifyMoodProfile(
        userPrompt: String,
        recentTracks: List<Track>,
        hourOfDay: Int
    ): MoodProfile {
        val text = userPrompt.lowercase()
        val recentArtists = recentTracks
            .map { it.artist.split(",").firstOrNull()?.trim().orEmpty() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(3)
        val recentHint = recentArtists.firstOrNull()

        return when {
            text.contains("90s") || text.contains("rain") || text.contains("nostalg") || text.contains("baarish") ->
                MoodProfile(
                    moodTitle = "90s Monsoon Nostalgia",
                    summary = "Warm golden-era Bollywood classics selected for a nostalgic, comforting atmosphere.",
                    playlistTitle = "Chai, Baarish & 90s Bollywood",
                    searchSeed = "90s bollywood rain romantic Kumar Sanu Alka Yagnik",
                    fallbackQueries = listOf(
                        "Tujhe Dekha To Kumar Sanu",
                        "Tip Tip Barsa Pani Alka Yagnik",
                        "Pehla Nasha Udit Narayan",
                        "Rim Jhim Gire Sawan Kishore Kumar",
                        "Kuch Kuch Hota Hai Udit Narayan",
                        "Chura Ke Dil Mera Kumar Sanu"
                    )
                )

            text.contains("sad") || text.contains("heartbreak") || text.contains("breakup") || text.contains("cry") ->
                MoodProfile(
                    moodTitle = "Soulful Heartbreak",
                    summary = "Deep emotional Hindi and Punjabi ballads curated to match reflective feelings.",
                    playlistTitle = "Arijit & Midnight Heartbreak",
                    searchSeed = "Arijit Singh sad bollywood heartbreak",
                    fallbackQueries = listOf(
                        "Channa Mereya Arijit Singh",
                        "Agar Tum Saath Ho Alka Yagnik Arijit",
                        "Hamari Adhuri Kahani Arijit Singh",
                        "Tadap Tadap KK",
                        "Phir Bhi Tumko Chaahunga Arijit Singh",
                        "Banjaara Mohammed Irfan"
                    )
                )

            text.contains("gym") || text.contains("workout") || text.contains("energy") || text.contains("pump") || text.contains("party") ->
                MoodProfile(
                    moodTitle = "High-Voltage Pump",
                    summary = "Explosive Punjabi and Bollywood bangers built to keep momentum locked at peak energy.",
                    playlistTitle = "Desi Gym & Party Ignition",
                    searchSeed = "Karan Aujla Sidhu Moose Wala Honey Singh party gym",
                    fallbackQueries = listOf(
                        "Softly Karan Aujla",
                        "295 Sidhu Moose Wala",
                        "Brown Rang Yo Yo Honey Singh",
                        "Tauba Tauba Karan Aujla",
                        "Kar Gayi Chull Badshah",
                        "Zinda Siddharth Mahadevan"
                    )
                )

            text.contains("night") || text.contains("drive") || text.contains("chill") || text.contains("indie") || hourOfDay >= 21 || hourOfDay < 5 ->
                MoodProfile(
                    moodTitle = "Midnight Neon Drive",
                    summary = "Smooth late-night Hindi indie and atmospheric Bollywood grooves tuned for after-hours listening.",
                    playlistTitle = "Midnight Drive · Hindi Chill",
                    searchSeed = "Anuv Jain Prateek Kuhad Arijit Singh midnight drive",
                    fallbackQueries = listOf(
                        "Husn Anuv Jain",
                        "Kesariya Arijit Singh",
                        "Kun Faya Kun A R Rahman",
                        "Kasoor Prateek Kuhad",
                        "Shayad Arijit Singh",
                        "Raataan Lambiyan Jubin Nautiyal"
                    )
                )

            text.contains("love") || text.contains("romant") ->
                MoodProfile(
                    moodTitle = "Pure Bollywood Romance",
                    summary = "Velvet duets and timeless Hindi love anthems curated for an uplifting romantic mood.",
                    playlistTitle = "Bollywood Mush & Love",
                    searchSeed = "Shreya Ghoshal Arijit Singh Atif Aslam romantic",
                    fallbackQueries = listOf(
                        "Tum Hi Ho Arijit Singh",
                        "Pehli Nazar Mein Atif Aslam",
                        "Tera Ban Jaunga Akhil Sachdeva",
                        "Apna Bana Le Arijit Singh",
                        "Raabta Arijit Singh",
                        "Tere Sang Yaara Atif Aslam"
                    )
                )

            else -> {
                val seed = recentHint ?: "Arijit Singh Pritam"
                val extraQueries = recentArtists.map { "$it top hits" }
                MoodProfile(
                    moodTitle = "Personalized Desi Flow",
                    summary = "Blended from your listening taste${if (recentHint != null) " ($recentHint)" else ""} and current time of day.",
                    playlistTitle = "Arythm Mix · $seed & Friends",
                    searchSeed = "$seed trending bollywood hindi hits",
                    fallbackQueries = (extraQueries + listOf(
                        "Kesariya Arijit Singh",
                        "Chaleya Arijit Singh",
                        "Softly Karan Aujla",
                        "Satranga Arijit Singh",
                        "Pehle Bhi Main Vishal Mishra",
                        "Tu Hai Kahan AUR"
                    )).distinct()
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
                    candidates.add("$q bollywood")
                }
            }
        }
        return candidates.distinctBy { it.lowercase() }.take(8)
    }

    companion object {
        const val PLACEHOLDER_KEY = "TINYFISH_API_KEY_PLACEHOLDER"
    }
}
