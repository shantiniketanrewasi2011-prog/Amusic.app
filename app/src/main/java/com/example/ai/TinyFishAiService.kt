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
import java.util.concurrent.TimeUnit

data class TinyFishSearchItem(
    val title: String,
    val url: String,
    val description: String,
    val snippet: String
)

class TinyFishAiService {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private fun requireApiKey(): String {
        val key = BuildConfig.TINYFISH_API_KEY.trim()
        if (key.isBlank() || key == PLACEHOLDER_KEY) {
            throw IllegalStateException(
                "TinyFish API key is not configured. Add TINYFISH_API_KEY in the Secrets panel."
            )
        }
        return key
    }

    private fun searchTinyFish(query: String, numResults: Int = 10, country: String = "in"): List<TinyFishSearchItem> {
        val apiKey = requireApiKey()
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val url = "https://api.search.tinyfish.ai?query=$encoded&num_results=$numResults&country=$country"
        val request = Request.Builder()
            .url(url)
            .header("X-API-Key", apiKey)
            .header("Accept", "application/json")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (response.code == 401 || response.code == 403) {
                throw IllegalStateException("TinyFish API key rejected (HTTP ${response.code}). Check TINYFISH_API_KEY in Secrets.")
            }
            if (!response.isSuccessful) {
                val errMsg = runCatching {
                    JSONObject(raw).optJSONObject("error")?.optString("message")
                }.getOrNull()
                throw IllegalStateException(errMsg?.takeIf { it.isNotBlank() } ?: "TinyFish API error (HTTP ${response.code})")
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
        val apiKey = requireApiKey()
        val payload = JSONObject().put("url", targetUrl).toString()
        val request = Request.Builder()
            .url("https://api.fetch.tinyfish.ai")
            .header("X-API-Key", apiKey)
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

    suspend fun readListenerMood(
        userMoodPrompt: String,
        recentTracks: List<Track>,
        hourOfDay: Int
    ): MoodReadingResult = withContext(Dispatchers.IO) {
        val vibeProfile = classifyMoodProfile(userMoodPrompt, recentTracks, hourOfDay)
        val searchQuery = buildString {
            append(userMoodPrompt.trim().ifBlank { vibeProfile.searchSeed })
            append(" best bollywood hindi punjabi songs playlist")
        }

        val items = try {
            searchTinyFish(searchQuery, numResults = 10, country = "in")
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            throw e
        } catch (e: Exception) {
            throw IllegalStateException(e.localizedMessage ?: "TinyFish AI could not connect right now.", e)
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
            searchTinyFish(query, numResults = 6, country = "in")
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            throw e
        } catch (e: Exception) {
            throw IllegalStateException(e.localizedMessage ?: "TinyFish Song DNA request failed.", e)
        }

        val corpus = items.joinToString(" ") { "${it.title} ${it.description} ${it.snippet}" }
        val lowerCorpus = corpus.lowercase()

        val detectedTags = buildList {
            if (lowerCorpus.contains("romant") || lowerCorpus.contains("love")) add("Romantic")
            if (lowerCorpus.contains("sad") || lowerCorpus.contains("heartbreak") || lowerCorpus.contains("emotional")) add("Soulful & Deep")
            if (lowerCorpus.contains("dance") || lowerCorpus.contains("party") || lowerCorpus.contains("club") || lowerCorpus.contains("upbeat")) add("High Energy")
            if (lowerCorpus.contains("sufi") || lowerCorpus.contains("spiritual") || lowerCorpus.contains("qawwali")) add("Sufi Aura")
            if (lowerCorpus.contains("punjabi") || lowerCorpus.contains("hip hop") || lowerCorpus.contains("rap")) add("Punjabi Groove")
            if (lowerCorpus.contains("acoustic") || lowerCorpus.contains("chill") || lowerCorpus.contains("lofi")) add("Warm Acoustic")
            if (lowerCorpus.contains("90s") || lowerCorpus.contains("classic") || lowerCorpus.contains("retro")) add("Golden Nostalgia")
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

        val vibeSummary = topSnippet ?: "\"${track.title}\" by ${track.artist} blends expressive ${track.genre} phrasing with memorable melodic hooks."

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
        val fallbackSimilar = listOf(
            "${track.artist} top bollywood songs",
            "${track.artist} romantic hits",
            "Arijit Singh Pritam hits",
            "Trending Bollywood hits"
        )
        val similarQueries = (extractedSimilar + fallbackSimilar)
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
            searchTinyFish(query, numResults = 10, country = "in")
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            throw e
        } catch (e: Exception) {
            throw IllegalStateException(e.localizedMessage ?: "TinyFish AI Radio failed.", e)
        }

        val extracted = extractSongQueriesFromItems(items)
            .filterNot { it.equals("${seedTrack.title} ${seedTrack.artist}", ignoreCase = true) }

        val seedArtist = seedTrack.artist.split(",").firstOrNull()?.trim().orEmpty().ifBlank { "Arijit Singh" }
        val defaults = listOf(
            "$seedArtist best songs",
            "$seedArtist hits bollywood",
            "${seedTrack.genre} bollywood trending",
            "Arijit Singh Pritam hits",
            "Shreya Ghoshal hits",
            "Karan Aujla top songs",
            "Atif Aslam romantic songs",
            "Trending Hindi 2025"
        )
        (extracted + defaults)
            .distinctBy { it.lowercase() }
            .take(10)
    }

    fun streamLyricsTranslation(
        track: Track,
        lyricsText: String,
        targetLanguage: String
    ): Flow<String> = flow {
        val searchQuery = "${track.title} ${track.artist} lyrics meaning $targetLanguage"
        val items = try {
            searchTinyFish(searchQuery, numResults = 5, country = "in")
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            throw e
        } catch (e: Exception) {
            throw IllegalStateException(e.localizedMessage ?: "TinyFish lyrics lookup failed.", e)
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
                    playlistTitle = "Amusic Mix · $seed & Friends",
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
