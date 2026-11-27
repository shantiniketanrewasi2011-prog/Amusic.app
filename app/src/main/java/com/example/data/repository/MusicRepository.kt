package com.example.data.repository

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.FavoriteTrackEntity
import com.example.data.local.ListeningHistoryEntity
import com.example.data.local.LocalTrackEntity
import com.example.data.local.MusicDao
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistTrackEntity
import com.example.data.local.toDomain
import com.example.data.remote.AudiusApi
import com.example.data.remote.AudiusTrackDto
import com.example.data.remote.ItunesTrackDto
import com.example.data.remote.JioSaavnHelper
import com.example.data.remote.LrcParser
import com.example.data.remote.NetworkModule
import com.example.data.remote.YouTubeLookupHelper
import com.example.model.AlbumCollection
import com.example.model.CatalogProvider
import com.example.model.CuratedBollywoodPlaylist
import com.example.model.LyricsResult
import com.example.model.Playlist
import com.example.model.Track
import com.example.model.TrackSource
import com.example.model.WrappedStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class MusicRepository(
    private val context: Context,
    private val dao: MusicDao
) {
    private val downloadsDir: File by lazy {
        File(context.filesDir, "downloads").apply { mkdirs() }
    }

    private val localArtworkDir: File by lazy {
        File(context.filesDir, "local_art").apply { mkdirs() }
    }

    private val youtubeIdCache = mutableMapOf<String, String>()
    private val youtubeCandidatesCache = mutableMapOf<String, List<String>>()

    val favoriteIdsFlow: Flow<Set<String>> = dao.observeFavoriteIds().map { it.toSet() }

    val downloadsFlow: Flow<List<Track>> = combine(
        dao.observeDownloads(),
        favoriteIdsFlow
    ) { downloads, favIds ->
        downloads.map { it.toDomain(isFavorite = it.id in favIds) }
    }

    val downloadedIdsFlow: Flow<Set<String>> = dao.observeDownloads().map { list ->
        list.map { it.id }.toSet()
    }

    val favoritesFlow: Flow<List<Track>> = combine(
        dao.observeFavorites(),
        downloadedIdsFlow
    ) { favs, dlIds ->
        favs.map { it.toDomain(isDownloaded = it.id in dlIds) }
    }

    val localTracksFlow: Flow<List<Track>> = combine(
        dao.observeLocalTracks(),
        favoriteIdsFlow
    ) { locals, favIds ->
        locals.map { it.toDomain(isFavorite = it.id in favIds) }
    }

    val recentHistoryFlow: Flow<List<Track>> = combine(
        dao.observeRecentHistory(),
        favoriteIdsFlow,
        downloadedIdsFlow
    ) { history, favIds, dlIds ->
        history
            .distinctBy { it.trackId }
            .take(50)
            .map { it.toDomain(isFavorite = it.trackId in favIds, isDownloaded = it.trackId in dlIds) }
    }

    val playlistsFlow: Flow<List<Playlist>> = combine(
        dao.observePlaylists(),
        dao.observeAllPlaylistTracks()
    ) { playlists, allTracks ->
        val grouped = allTracks.groupBy { it.playlistId }
        playlists.map { entity ->
            val items = grouped[entity.id].orEmpty()
            Playlist(
                id = entity.id,
                name = entity.name,
                description = entity.description,
                trackCount = items.size,
                coverUrl = items.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl,
                createdAt = entity.createdAt
            )
        }
    }

    val wrappedStatsFlow: Flow<WrappedStats> = dao.observeAllHistory().map { history ->
        if (history.isEmpty()) {
            WrappedStats()
        } else {
            val totalPlays = history.size
            val totalMinutes = history.sumOf { it.durationSec.coerceAtLeast(30L) } / 60L
            val topArtistEntry = history.groupBy { it.artist }.maxByOrNull { it.value.size }
            val topTrackGroup = history.groupBy { it.trackId }.maxByOrNull { it.value.size }
            val topTrack = topTrackGroup?.value?.firstOrNull()
            val topGenre = history
                .map { it.genre.ifBlank { "Bollywood" } }
                .groupingBy { it }
                .eachCount()
                .maxByOrNull { it.value }
                ?.key ?: "Bollywood"

            val (personaTitle, personaSub) = when {
                totalPlays >= 50 -> "Sonic Architect" to "You live inside your headphones—always discovering fresh Bollywood & global waves."
                totalPlays >= 20 -> "Rhythm Curator" to "Balanced taste with deep replay devotion across eras."
                else -> "Rising Listener" to "Your Arythm soundtrack is heating up—keep spinning tracks!"
            }

            WrappedStats(
                totalPlays = totalPlays,
                totalMinutes = totalMinutes.coerceAtLeast(1L),
                topArtist = topArtistEntry?.key ?: "Unknown",
                topArtistPlays = topArtistEntry?.value?.size ?: 0,
                topTrackTitle = topTrack?.title ?: "Untitled",
                topTrackArtist = topTrack?.artist ?: "",
                topTrackArtwork = topTrack?.artworkUrl,
                topGenre = topGenre,
                personaTitle = personaTitle,
                personaSubtitle = personaSub
            )
        }
    }

    fun observePlaylistTracks(playlistId: Long): Flow<List<Track>> = combine(
        dao.observeTracksForPlaylist(playlistId),
        favoriteIdsFlow,
        downloadedIdsFlow
    ) { entries, favIds, dlIds ->
        entries.map { it.toDomain(isFavorite = it.trackId in favIds, isDownloaded = it.trackId in dlIds) }
    }

    fun getCuratedBollywoodSeeds(): List<CuratedBollywoodPlaylist> = listOf(
        // Throwback Eras (matching Echo/Spotify Bollywood playlists)
        CuratedBollywoodPlaylist(
            id = "bolly_90s_dance",
            title = "90s Bollywood Dance",
            subtitle = "Retro floors & iconic beats",
            eraLabel = "90s",
            artistHighlight = "Alka Yagnik, Udit Narayan",
            searchQuery = "Alka Yagnik 90s bollywood dance",
            category = "THROWBACK"
        ),
        CuratedBollywoodPlaylist(
            id = "bolly_10s_dance",
            title = "10s Bollywood Dance",
            subtitle = "Club & party bangers",
            eraLabel = "10s",
            artistHighlight = "Badshah, Yo Yo Honey Singh",
            searchQuery = "Badshah Yo Yo Honey Singh bollywood",
            category = "THROWBACK"
        ),
        CuratedBollywoodPlaylist(
            id = "bolly_00s_romance",
            title = "00s Bollywood Romance",
            subtitle = "Pure nostalgic love",
            eraLabel = "00s",
            artistHighlight = "Alka Yagnik, Sonu Nigam",
            searchQuery = "Sonu Nigam Alka Yagnik romantic",
            category = "THROWBACK"
        ),
        CuratedBollywoodPlaylist(
            id = "bolly_90s_sad",
            title = "90s Bollywood Sad Songs",
            subtitle = "Heartbreak classics",
            eraLabel = "90s",
            artistHighlight = "Kumar Sanu",
            searchQuery = "Kumar Sanu 90s sad bollywood",
            category = "THROWBACK"
        ),
        CuratedBollywoodPlaylist(
            id = "bolly_sangeet",
            title = "90s Bollywood Sangeet",
            subtitle = "Wedding celebration anthems",
            eraLabel = "90s",
            artistHighlight = "Alka Yagnik, Sukhwinder",
            searchQuery = "bollywood wedding sangeet hits",
            category = "THROWBACK"
        ),
        CuratedBollywoodPlaylist(
            id = "bolly_90s_chill",
            title = "90s Chill: Bollywood",
            subtitle = "Golden era evenings",
            eraLabel = "90s",
            artistHighlight = "Kumar Sanu, Kavita",
            searchQuery = "Kumar Sanu chill romantic 90s",
            category = "THROWBACK"
        ),
        CuratedBollywoodPlaylist(
            id = "bolly_chai_baarish",
            title = "Chai, Baarish aur 90s",
            subtitle = "Monsoon acoustic nostalgia",
            eraLabel = "90s",
            artistHighlight = "Kumar Sanu, Lata Mangeshkar",
            searchQuery = "bollywood rain monsoon songs",
            category = "THROWBACK"
        ),
        CuratedBollywoodPlaylist(
            id = "bolly_00s_dance",
            title = "00s Bollywood Dance",
            subtitle = "Millennium chart toppers",
            eraLabel = "00s",
            artistHighlight = "Sunidhi Chauhan, Shaan",
            searchQuery = "Sunidhi Chauhan bollywood dance",
            category = "THROWBACK"
        ),
        // Spotify-Style Hindi & Punjabi Hits
        CuratedBollywoodPlaylist(
            id = "spotify_hot_hits_hindi",
            title = "Hot Hits Hindi",
            subtitle = "Top Bollywood chartbusters",
            eraLabel = "NOW",
            artistHighlight = "Arijit Singh, Pritam, Shreya",
            searchQuery = "Arijit Singh bollywood hits",
            category = "HINDI_HITS"
        ),
        CuratedBollywoodPlaylist(
            id = "spotify_punjabi_101",
            title = "Punjabi 101",
            subtitle = "Sidhu, Karan Aujla, Shubh",
            eraLabel = "HOT",
            artistHighlight = "Sidhu Moose Wala, Karan Aujla",
            searchQuery = "Sidhu Moose Wala Karan Aujla",
            category = "HINDI_HITS"
        ),
        CuratedBollywoodPlaylist(
            id = "spotify_bollywood_mush",
            title = "Bollywood Mush",
            subtitle = "Love ballads & soulful duets",
            eraLabel = "LOVE",
            artistHighlight = "Shreya Ghoshal, Atif Aslam",
            searchQuery = "Shreya Ghoshal Atif Aslam bollywood",
            category = "HINDI_HITS"
        ),
        CuratedBollywoodPlaylist(
            id = "spotify_desi_workout",
            title = "Desi Gym & Pump",
            subtitle = "High-energy Bollywood & Haryanvi",
            eraLabel = "GYM",
            artistHighlight = "Yo Yo Honey Singh, MC Square",
            searchQuery = "Yo Yo Honey Singh Shubh Cheema Y",
            category = "HINDI_HITS"
        ),
        CuratedBollywoodPlaylist(
            id = "spotify_sufi_soul",
            title = "Sufi & Soulful",
            subtitle = "Deep midnight qawwali & sufi",
            eraLabel = "SOUL",
            artistHighlight = "Rahat Fateh Ali Khan, A.R. Rahman",
            searchQuery = "A.R. Rahman Rahat Fateh Ali Khan",
            category = "HINDI_HITS"
        ),
        CuratedBollywoodPlaylist(
            id = "spotify_indie_india",
            title = "Indie India Chill",
            subtitle = "Warm acoustic Hindi indie",
            eraLabel = "INDIE",
            artistHighlight = "Anuv Jain, Prateek Kuhad",
            searchQuery = "Anuv Jain Prateek Kuhad",
            category = "HINDI_HITS"
        )
    )

    suspend fun loadCuratedPlaylistsWithArt(): List<CuratedBollywoodPlaylist> = withContext(Dispatchers.IO) {
        val seeds = getCuratedBollywoodSeeds()
        val semaphore = Semaphore(2)
        coroutineScope {
            seeds.mapIndexed { idx, seed ->
                async {
                    // Only pre-hydrate the first 8 playlists eagerly; remaining load on open
                    if (idx >= 8) return@async seed
                    semaphore.withPermit {
                        val saavnTracks = JioSaavnHelper.searchFullLengthSongs(seed.searchQuery, limit = 12)
                        val tracks = if (saavnTracks.isNotEmpty()) {
                            saavnTracks
                        } else {
                            searchItunes(seed.searchQuery, limit = 12).getOrDefault(emptyList())
                        }
                        seed.copy(
                            tracks = tracks,
                            coverUrl = tracks.firstOrNull()?.artworkUrl
                        )
                    }
                }
            }.awaitAll()
        }
    }

    suspend fun fetchCuratedPlaylistById(curatedId: String): CuratedBollywoodPlaylist? = withContext(Dispatchers.IO) {
        val seed = getCuratedBollywoodSeeds().firstOrNull { it.id == curatedId } ?: return@withContext null
        val saavnTracks = JioSaavnHelper.searchFullLengthSongs(seed.searchQuery, limit = 18)
        val tracks = if (saavnTracks.isNotEmpty()) {
            saavnTracks
        } else {
            searchItunes(seed.searchQuery, limit = 18).getOrDefault(emptyList())
        }
        seed.copy(tracks = tracks, coverUrl = tracks.firstOrNull()?.artworkUrl)
    }

    suspend fun fetchTrendingSongs(): List<Track> = withContext(Dispatchers.IO) {
        val saavnTrending = JioSaavnHelper.fetchTrendingBollywoodSongs(limit = 25)
        if (saavnTrending.isNotEmpty()) return@withContext saavnTrending

        val audiusTrending = tryAudiusApis { api, host ->
            api.getTrendingTracks(limit = 20).data.filter { it.isStreamable }.map { it.toTrack(host) }
        }.getOrDefault(emptyList())
        if (audiusTrending.isNotEmpty()) return@withContext audiusTrending

        searchItunes("Arijit Singh Karan Aujla Diljit Dosanjh trending", limit = 20)
            .getOrDefault(emptyList())
    }

    suspend fun fetchTracksForMood(
        moodLabel: String,
        provider: CatalogProvider
    ): Result<List<Track>> = withContext(Dispatchers.IO) {
        val query = when (moodLabel) {
            "All" -> "Arijit Singh Pritam bollywood hits"
            "Podcasts" -> "hindi podcast story talk"
            "Romance" -> "bollywood romantic hindi love songs"
            "Feel good" -> "feel good bollywood hindi upbeat"
            "Party" -> "bollywood party dance Badshah Honey Singh"
            "Relax" -> "bollywood lofi chill acoustic"
            "Energize" -> "punjabi gym workout Karan Aujla Sidhu"
            "Commute" -> "hindi road trip bollywood drive"
            "Workout" -> "bollywood workout pump bass"
            "Sad" -> "arijit singh sad bollywood heartbreak"
            "Focus" -> "indian instrumental lofi ambient"
            "Sleep" -> "peaceful flute bollywood sleep relax"
            else -> "$moodLabel bollywood hindi"
        }

        if (provider == CatalogProvider.AUDIUS && moodLabel == "All") {
            val audius = tryAudiusApis { api, host ->
                api.getTrendingTracks(limit = 25).data.filter { it.isStreamable }.map { it.toTrack(host) }
            }
            if (audius.isSuccess && audius.getOrNull()?.isNotEmpty() == true) {
                return@withContext audius
            }
        }

        val fullSaavn = JioSaavnHelper.searchFullLengthSongs(query, limit = 25)
        if (fullSaavn.isNotEmpty()) {
            return@withContext Result.success(fullSaavn)
        }

        val audiusFallback = tryAudiusApis { api, host ->
            api.searchTracks(query = query, limit = 20).data.filter { it.isStreamable }.map { it.toTrack(host) }
        }
        if (audiusFallback.isSuccess && audiusFallback.getOrNull()?.isNotEmpty() == true) {
            return@withContext audiusFallback
        }

        searchItunes(query, limit = 25)
    }

    suspend fun fetchBollywoodNewReleases(): List<Track> = withContext(Dispatchers.IO) {
        val queries = listOf(
            "Dhanda Nyoliwala Karan Aujla",
            "Yo Yo Honey Singh Shreya Ghoshal bollywood",
            "Arijit Singh 2025 bollywood"
        )
        val batches = coroutineScope {
            queries.map { q ->
                async {
                    val saavn = JioSaavnHelper.searchFullLengthSongs(q, limit = 8)
                    saavn.ifEmpty { searchItunes(q, limit = 8).getOrDefault(emptyList()) }
                }
            }.awaitAll()
        }
        batches.flatten().distinctBy { it.id }.take(20)
    }

    suspend fun fetchTracksForQueries(queries: List<String>): List<Track> = withContext(Dispatchers.IO) {
        if (queries.isEmpty()) return@withContext emptyList()
        coroutineScope {
            queries.map { q ->
                async {
                    JioSaavnHelper.searchFullLengthSongs(q, limit = 3).firstOrNull()
                        ?: tryAudiusApis { api, host ->
                            api.searchTracks(query = q, limit = 3).data.firstOrNull { it.isStreamable }?.toTrack(host)
                        }.getOrNull()
                        ?: searchItunes(q, limit = 3).getOrDefault(emptyList()).firstOrNull()
                }
            }.awaitAll().filterNotNull().distinctBy { it.id }
        }
    }

    suspend fun fetchRelatedTracks(
        seedTrack: Track,
        excludeIds: Set<String> = emptySet(),
        limit: Int = 12
    ): List<Track> = withContext(Dispatchers.IO) {
        val primaryArtist = seedTrack.artist.split(",").firstOrNull()?.trim().orEmpty()
        val queries = listOfNotNull(
            primaryArtist.takeIf { it.isNotBlank() }?.let { "$it top songs" },
            "${seedTrack.genre.ifBlank { "Bollywood" }} trending hits"
        )
        val collected = mutableListOf<Track>()
        for (q in queries) {
            val saavn = JioSaavnHelper.searchFullLengthSongs(q, limit = 12)
            if (saavn.isNotEmpty()) {
                collected.addAll(saavn)
            } else {
                val audius = tryAudiusApis { api, host ->
                    api.searchTracks(query = q, limit = 10).data.filter { it.isStreamable }.map { it.toTrack(host) }
                }.getOrDefault(emptyList())
                if (audius.isNotEmpty()) {
                    collected.addAll(audius)
                } else {
                    searchItunes(q, limit = 10).onSuccess { collected.addAll(it) }
                }
            }
        }
        if (collected.size < 4) {
            collected.addAll(fetchTrendingSongs())
        }
        collected
            .filter { it.id != seedTrack.id && it.id !in excludeIds && it.streamUrl.isNotBlank() }
            .distinctBy { it.id }
            .take(limit)
    }

    suspend fun findYouTubeVideoId(track: Track): String? = withContext(Dispatchers.IO) {
        findCandidateVideoIds(track).firstOrNull()
    }

    suspend fun findCandidateVideoIds(track: Track): List<String> = withContext(Dispatchers.IO) {
        val explicit = track.youtubeVideoId?.takeIf { it.isNotBlank() }
        val cached = youtubeCandidatesCache[track.id]
        if (!cached.isNullOrEmpty()) {
            return@withContext if (explicit != null && explicit !in cached) {
                listOf(explicit) + cached
            } else {
                cached
            }
        }
        val query = "${track.title} ${track.artist} official music video"
        val primary = YouTubeLookupHelper.findCandidateVideoIds(query, limit = 3)
        val combined = if (primary.isNotEmpty()) {
            primary
        } else {
            YouTubeLookupHelper.findCandidateVideoIds("${track.title} ${track.artist} lyrical", limit = 3)
        }
        val finalIds = (listOfNotNull(explicit) + combined).distinct()
        if (finalIds.isNotEmpty()) {
            youtubeCandidatesCache[track.id] = finalIds
            youtubeIdCache[track.id] = finalIds.first()
        }
        finalIds
    }

    suspend fun fetchPersonalizedSuggestions(
        seedArtists: List<String>,
        seedGenres: List<String>,
        excludeIds: Set<String>
    ): Pair<List<Track>, List<AlbumCollection>> = withContext(Dispatchers.IO) {
        val queries = mutableListOf<String>()
        seedArtists
            .map { it.split(",").firstOrNull()?.trim().orEmpty() }
            .filter { it.isNotBlank() && !it.equals("Bollywood Artist", ignoreCase = true) && !it.equals("Unknown", ignoreCase = true) }
            .distinct()
            .take(3)
            .forEach { artist ->
                queries.add("$artist hit songs")
            }
        seedGenres
            .filter { it.isNotBlank() }
            .distinct()
            .take(2)
            .forEach { genre ->
                queries.add("$genre top songs albums")
            }
        if (queries.isEmpty()) {
            queries.addAll(
                listOf(
                    "Aashiqui 2 Arijit Singh album",
                    "Rockstar A.R. Rahman Mohit Chauhan",
                    "Yeh Jawaani Hai Deewani Pritam",
                    "Karan Aujla Making Memories"
                )
            )
        }

        val fetchedLists = coroutineScope {
            queries.distinct().take(4).map { q ->
                async {
                    val saavn = JioSaavnHelper.searchFullLengthSongs(q, limit = 12)
                    saavn.ifEmpty { searchItunes(q, limit = 12).getOrDefault(emptyList()) }
                }
            }.awaitAll()
        }

        val allTracks = fetchedLists.flatten().distinctBy { it.id }
        val suggestedSongs = allTracks
            .filter { it.id !in excludeIds }
            .ifEmpty { allTracks }
            .take(18)

        val albumGroups = allTracks
            .filter { it.album.isNotBlank() && !it.album.equals("Bollywood", ignoreCase = true) }
            .groupBy { it.album.trim() }
            .entries
            .sortedByDescending { it.value.size }
            .take(10)
            .mapIndexed { idx, (albumTitle, tracks) ->
                val lead = tracks.first()
                AlbumCollection(
                    id = "album_${idx}_${albumTitle.lowercase().replace(Regex("[^a-z0-9]"), "_")}",
                    title = albumTitle,
                    artist = lead.artist.split(",").firstOrNull()?.trim().orEmpty().ifBlank { "Various Artists" },
                    artworkUrl = tracks.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl,
                    subtitle = if (tracks.size > 1) "${tracks.size} songs" else "Single",
                    tracks = tracks
                )
            }

        suggestedSongs to albumGroups
    }

    suspend fun findMusicVideoUrl(track: Track): String? = withContext(Dispatchers.IO) {
        if (!track.videoUrl.isNullOrBlank()) return@withContext track.videoUrl
        runCatching {
            val res = NetworkModule.itunesApi.searchMusicVideos("${track.title} ${track.artist}")
            res.results.firstOrNull { !it.previewUrl.isNullOrBlank() }?.previewUrl
        }.getOrNull()
    }

    suspend fun searchTracks(
        query: String,
        provider: CatalogProvider = CatalogProvider.ITUNES
    ): Result<List<Track>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext Result.success(emptyList())

        if (provider == CatalogProvider.ITUNES) {
            val saavn = JioSaavnHelper.searchFullLengthSongs(trimmed, limit = 25)
            if (saavn.isNotEmpty()) {
                return@withContext Result.success(saavn)
            }
            val itunesResult = searchItunes(trimmed, limit = 25)
            if (itunesResult.isSuccess && itunesResult.getOrNull()?.isNotEmpty() == true) {
                return@withContext itunesResult
            }
        }

        val audiusResult = tryAudiusApis { api, host ->
            val response = api.searchTracks(query = trimmed, limit = 25)
            response.data.filter { it.isStreamable }.map { it.toTrack(host) }
        }
        if (audiusResult.isSuccess && audiusResult.getOrNull()?.isNotEmpty() == true) {
            audiusResult
        } else {
            val saavnFallback = JioSaavnHelper.searchFullLengthSongs(trimmed, limit = 25)
            if (saavnFallback.isNotEmpty()) Result.success(saavnFallback)
            else searchItunes(trimmed, limit = 25)
        }
    }

    private suspend fun searchItunes(term: String, limit: Int = 25): Result<List<Track>> = runCatching {
        val response = NetworkModule.itunesApi.searchSongs(term = term, limit = limit)
        response.results.mapNotNull { it.toTrack() }
    }

    private suspend fun <T> tryAudiusApis(
        block: suspend (AudiusApi, String) -> T
    ): Result<T> {
        var lastError: Throwable? = null
        NetworkModule.audiusApis.forEachIndexed { idx, api ->
            val host = NetworkModule.audiusHosts[idx]
            try {
                return Result.success(block(api, host))
            } catch (t: Throwable) {
                lastError = t
            }
        }
        return Result.failure(lastError ?: IllegalStateException("Unable to reach Audius discovery nodes"))
    }

    suspend fun fetchLyrics(track: Track): Result<LyricsResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanTitle = track.title
                .replace(Regex("""\(.*?\)"""), "")
                .replace(Regex("""\[.*?]"""), "")
                .trim()
            val cleanArtist = track.artist.trim()

            val direct = runCatching {
                NetworkModule.lrcLibApi.getLyrics(
                    artistName = cleanArtist,
                    trackName = cleanTitle,
                    albumName = track.album.takeIf { it.isNotBlank() },
                    duration = track.durationSec.takeIf { it > 0 }?.toInt()
                )
            }.getOrNull()

            val record = direct ?: NetworkModule.lrcLibApi
                .searchLyrics("$cleanArtist $cleanTitle")
                .firstOrNull { !it.syncedLyrics.isNullOrBlank() || !it.plainLyrics.isNullOrBlank() }

            if (record == null) {
                LyricsResult(
                    trackId = track.id,
                    syncedLines = emptyList(),
                    plainText = null
                )
            } else {
                LyricsResult(
                    trackId = track.id,
                    syncedLines = LrcParser.parse(record.syncedLyrics),
                    plainText = record.plainLyrics,
                    isInstrumental = record.instrumental
                )
            }
        }
    }

    suspend fun setFavorite(track: Track, favorite: Boolean) = withContext(Dispatchers.IO) {
        if (!favorite) {
            dao.deleteFavorite(track.id)
        } else {
            dao.insertFavorite(
                FavoriteTrackEntity(
                    id = track.id,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    durationSec = track.durationSec,
                    artworkUrl = track.artworkUrl,
                    streamUrl = track.streamUrl,
                    genre = track.genre,
                    source = track.source.name,
                    localPath = track.localPath
                )
            )
        }
    }

    suspend fun createPlaylist(name: String, description: String): Long = withContext(Dispatchers.IO) {
        dao.insertPlaylist(PlaylistEntity(name = name.trim(), description = description.trim()))
    }

    suspend fun saveCuratedPlaylistToLibrary(curated: CuratedBollywoodPlaylist): Long = withContext(Dispatchers.IO) {
        val id = dao.insertPlaylist(
            PlaylistEntity(name = curated.title, description = curated.subtitle)
        )
        curated.tracks.forEach { track ->
            dao.insertTrackToPlaylist(
                PlaylistTrackEntity(
                    playlistId = id,
                    trackId = track.id,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    durationSec = track.durationSec,
                    artworkUrl = track.artworkUrl,
                    streamUrl = track.streamUrl,
                    genre = track.genre,
                    source = track.source.name,
                    localPath = track.localPath
                )
            )
        }
        id
    }

    suspend fun deletePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
        dao.clearPlaylistTracks(playlistId)
        dao.deletePlaylist(playlistId)
    }

    suspend fun addTrackToPlaylist(playlistId: Long, track: Track) = withContext(Dispatchers.IO) {
        dao.insertTrackToPlaylist(
            PlaylistTrackEntity(
                playlistId = playlistId,
                trackId = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationSec = track.durationSec,
                artworkUrl = track.artworkUrl,
                streamUrl = track.streamUrl,
                genre = track.genre,
                source = track.source.name,
                localPath = track.localPath
            )
        )
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String) = withContext(Dispatchers.IO) {
        dao.removeTrackFromPlaylist(playlistId, trackId)
    }

    suspend fun downloadTrack(track: Track): Result<Track> = withContext(Dispatchers.IO) {
        runCatching {
            val safeId = track.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val targetFile = File(downloadsDir, "$safeId.m4a")
            val candidateUrls = listOfNotNull(
                track.streamUrl.takeIf { it.isNotBlank() },
                JioSaavnHelper.buildFallbackStreamUrl(track.streamUrl)
            ).distinct()
            var downloaded = false
            var lastCode = 0
            for (url in candidateUrls) {
                val request = Request.Builder().url(url).build()
                NetworkModule.okHttpClient.newCall(request).execute().use { response ->
                    lastCode = response.code
                    if (response.isSuccessful) {
                        val body = response.body ?: return@use
                        body.byteStream().use { input ->
                            FileOutputStream(targetFile).use { output ->
                                input.copyTo(output)
                            }
                        }
                        if (targetFile.length() > 0L) {
                            downloaded = true
                        }
                    }
                }
                if (downloaded) break
            }
            if (!downloaded) {
                error("Download failed with HTTP $lastCode")
            }
            val entity = DownloadedTrackEntity(
                id = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationSec = track.durationSec,
                artworkUrl = track.artworkUrl,
                streamUrl = track.streamUrl,
                genre = track.genre,
                localFilePath = targetFile.absolutePath,
                fileSizeBytes = targetFile.length()
            )
            dao.insertDownload(entity)
            track.copy(
                source = TrackSource.OFFLINE,
                localPath = targetFile.absolutePath,
                isDownloaded = true
            )
        }
    }

    suspend fun deleteDownload(trackId: String) = withContext(Dispatchers.IO) {
        dao.getDownloadById(trackId)?.let { entity ->
            runCatching { File(entity.localFilePath).delete() }
        }
        dao.deleteDownload(trackId)
    }

    suspend fun resolveOfflinePath(trackId: String): String? = withContext(Dispatchers.IO) {
        val entity = dao.getDownloadById(trackId) ?: return@withContext null
        val file = File(entity.localFilePath)
        if (file.exists() && file.length() > 0L) file.absolutePath else null
    }

    suspend fun resolveOfflinePathsMap(): Map<String, String> = withContext(Dispatchers.IO) {
        dao.getAllDownloadPaths()
            .mapNotNull { row ->
                val file = File(row.localFilePath)
                if (file.exists() && file.length() > 0L) row.id to file.absolutePath else null
            }
            .toMap()
    }

    suspend fun importLocalAudioUris(uris: List<Uri>): List<Track> = withContext(Dispatchers.IO) {
        val imported = mutableListOf<LocalTrackEntity>()
        for (uri in uris) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val rawTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                val rawArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                val rawAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                val rawDurationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                val artBytes = retriever.embeddedPicture

                val fallbackName = uri.lastPathSegment
                    ?.substringAfterLast('/')
                    ?.substringBeforeLast('.')
                    ?.ifBlank { "Local Track" }
                    ?: "Local Track"

                val id = "local_${uri.toString().hashCode().toUInt()}"
                var artworkPath: String? = null
                if (artBytes != null && artBytes.isNotEmpty()) {
                    val artFile = File(localArtworkDir, "$id.jpg")
                    artFile.writeBytes(artBytes)
                    artworkPath = artFile.absolutePath
                }

                imported.add(
                    LocalTrackEntity(
                        id = id,
                        title = rawTitle?.ifBlank { fallbackName } ?: fallbackName,
                        artist = rawArtist?.ifBlank { "Local Artist" } ?: "Local Artist",
                        album = rawAlbum?.ifBlank { "Device Storage" } ?: "Device Storage",
                        durationSec = rawDurationMs / 1000L,
                        artworkPath = artworkPath,
                        contentUri = uri.toString()
                    )
                )
            } catch (_: Throwable) {
                val id = "local_${UUID.randomUUID()}"
                val fallbackName = uri.lastPathSegment?.substringAfterLast('/') ?: "Audio File"
                imported.add(
                    LocalTrackEntity(
                        id = id,
                        title = fallbackName,
                        artist = "Local Audio",
                        album = "Device Storage",
                        durationSec = 0L,
                        artworkPath = null,
                        contentUri = uri.toString()
                    )
                )
            } finally {
                runCatching { retriever.release() }
            }
        }
        if (imported.isNotEmpty()) {
            dao.insertLocalTracks(imported)
        }
        imported.map { it.toDomain() }
    }

    suspend fun removeLocalTrack(trackId: String) = withContext(Dispatchers.IO) {
        dao.deleteLocalTrack(trackId)
    }

    suspend fun recordPlay(track: Track) = withContext(Dispatchers.IO) {
        dao.insertHistory(
            ListeningHistoryEntity(
                trackId = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationSec = track.durationSec,
                artworkUrl = track.artworkUrl,
                streamUrl = track.streamUrl,
                genre = track.genre,
                source = track.source.name,
                localPath = track.localPath
            )
        )
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        dao.clearHistory()
    }

    suspend fun fetchSimilarShelves(seedArtists: List<String>): List<com.example.model.SimilarShelf> = withContext(Dispatchers.IO) {
        if (seedArtists.isEmpty()) return@withContext emptyList()
        coroutineScope {
            seedArtists.map { artist ->
                async {
                    val query = "$artist hit songs"
                    val saavn = JioSaavnHelper.searchFullLengthSongs(query, limit = 10)
                    val tracks = saavn.ifEmpty { searchItunes(query, limit = 10).getOrDefault(emptyList()) }
                    com.example.model.SimilarShelf(
                        seedId = artist.lowercase().replace(Regex("[^a-z0-9]"), "_"),
                        seedLabel = artist,
                        tracks = tracks
                    )
                }
            }.awaitAll().filter { it.tracks.isNotEmpty() }
        }
    }

    private fun AudiusTrackDto.toTrack(host: String): Track {
        val cleanHost = host.trimEnd('/')
        return Track(
            id = "audius_$id",
            title = title,
            artist = user?.name ?: "Independent Artist",
            album = mood?.let { "$it Mix" } ?: (genre ?: "Audius"),
            durationSec = duration,
            artworkUrl = artwork?.large ?: artwork?.medium ?: artwork?.small,
            streamUrl = "$cleanHost/v1/tracks/$id/stream?app_name=Arythm",
            genre = genre ?: "Discovery",
            playCount = playCount,
            source = TrackSource.AUDIUS
        )
    }

    private fun ItunesTrackDto.toTrack(): Track? {
        val stream = previewUrl ?: return null
        val id = trackId ?: return null
        val highResArt = artworkUrl100?.replace("100x100bb", "600x600bb")
        return Track(
            id = "itunes_$id",
            title = trackName ?: "Untitled",
            artist = artistName ?: "Unknown Artist",
            album = collectionName ?: "Bollywood",
            // iTunes previewUrl streams are 30 seconds; match durationSec so seekbar never jumps
            durationSec = 30L,
            artworkUrl = highResArt,
            streamUrl = stream,
            genre = primaryGenreName ?: "Bollywood",
            source = TrackSource.ITUNES
        )
    }
}
