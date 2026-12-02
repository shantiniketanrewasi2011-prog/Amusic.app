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
import com.example.data.remote.YouTubeMusicHelper
import com.example.model.AlbumCollection
import com.example.model.CatalogProvider
import com.example.model.CuratedBollywoodPlaylist
import com.example.model.LyricsResult
import com.example.model.Playlist
import com.example.model.Track
import com.example.model.TrackSource
import com.example.model.WrappedStats
import com.example.model.artistsShareToken
import com.example.model.cleanTrackDisplayTitle
import com.example.model.deduplicateTracksBySongKey
import com.example.model.extractReleaseYear
import com.example.model.isAuthoritativeMusicArtworkUrl
import com.example.model.isGenericCompilationArtwork
import com.example.model.isJunkCompilationAlbum
import com.example.model.isVersionNoiseTitle
import com.example.model.normalizeSongKey
import com.example.model.normalizeTrackKey
import com.example.model.sortTracksNewestFirst
import com.example.model.titlesLooselyMatch
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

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

    private data class OfficialArtPatch(
        val artworkUrl: String,
        val album: String? = null,
        val videoId: String? = null
    )

    private val youtubeIdCache = ConcurrentHashMap<String, String>()
    private val youtubeCandidatesCache = ConcurrentHashMap<String, List<String>>()
    private val videoUrlCache = ConcurrentHashMap<String, String>()
    private val officialArtworkCache = ConcurrentHashMap<String, OfficialArtPatch>()
    private val artworkSyncMissCache = ConcurrentHashMap<String, Long>()
    private val inFlightArtLookups = ConcurrentHashMap<String, CompletableDeferred<OfficialArtPatch?>>()

    private data class CachedTrackFeed(
        val tracks: List<Track>,
        val fetchedAtMs: Long
    )

    private val moodFeedCache = ConcurrentHashMap<String, CachedTrackFeed>()

    @Volatile
    private var trendingFeedCache: CachedTrackFeed? = null

    @Volatile
    private var discoveryGeneration: Long = System.currentTimeMillis()

    fun bumpDiscoveryGeneration() {
        discoveryGeneration = System.currentTimeMillis()
        moodFeedCache.clear()
        trendingFeedCache = null
    }

    private fun nextDiscoveryRandom(): kotlin.random.Random {
        return kotlin.random.Random(discoveryGeneration xor System.nanoTime())
    }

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
                    // Only pre-hydrate the first 6 playlists eagerly; remaining load on open
                    if (idx >= 6) return@async seed
                    semaphore.withPermit {
                        val saavnTracks = JioSaavnHelper.searchFullLengthSongs(seed.searchQuery, limit = 10)
                        val rawTracks = if (saavnTracks.isNotEmpty()) {
                            saavnTracks
                        } else {
                            searchItunes(seed.searchQuery, limit = 10).getOrDefault(emptyList())
                        }
                        val tracks = enrichGenericArtworks(deduplicateTracksBySongKey(rawTracks))
                        val validCover = tracks.firstOrNull { !isGenericCompilationArtwork(it.artworkUrl, it.album) }?.artworkUrl
                            ?: tracks.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl
                        seed.copy(
                            tracks = tracks,
                            coverUrl = validCover
                        )
                    }
                }
            }.awaitAll()
        }
    }

    suspend fun fetchCuratedPlaylistById(curatedId: String): CuratedBollywoodPlaylist? = withContext(Dispatchers.IO) {
        val seed = getCuratedBollywoodSeeds().firstOrNull { it.id == curatedId } ?: return@withContext null
        val saavnTracks = JioSaavnHelper.searchFullLengthSongs(seed.searchQuery, limit = 18)
        val rawTracks = if (saavnTracks.isNotEmpty()) {
            saavnTracks
        } else {
            searchItunes(seed.searchQuery, limit = 18).getOrDefault(emptyList())
        }
        val tracks = enrichGenericArtworks(deduplicateTracksBySongKey(rawTracks))
        seed.copy(tracks = tracks, coverUrl = tracks.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl)
    }

    suspend fun fetchTrendingSongs(forceRefresh: Boolean = false): List<Track> = withContext(Dispatchers.IO) {
        val cached = trendingFeedCache
        val now = System.currentTimeMillis()
        if (!forceRefresh && cached != null && now - cached.fetchedAtMs < 5 * 60_000L && cached.tracks.isNotEmpty()) {
            return@withContext cached.tracks
        }

        val viralQueries = listOf(
            "latest bollywood songs 2025 2026",
            "Karan Aujla Diljit Dosanjh trending",
            "Arijit Singh Vishal Mishra trending hits",
            "Haryanvi Bhojpuri trending songs"
        )

        val (chartSongs, extraBatches) = coroutineScope {
            val chartDeferred = async { JioSaavnHelper.fetchTrendingBollywoodSongs(limit = 30) }
            val extraDeferred = viralQueries.map { q ->
                async { JioSaavnHelper.searchFullLengthSongs(q, limit = 12) }
            }
            chartDeferred.await() to extraDeferred.awaitAll().flatten()
        }

        val deduped = deduplicateTracksBySongKey(chartSongs + extraBatches)
        if (deduped.isNotEmpty()) {
            val ordered = sortTracksNewestFirst(deduped).take(25)
            val polished = enrichGenericArtworks(ordered)
            trendingFeedCache = CachedTrackFeed(polished, System.currentTimeMillis())
            return@withContext polished
        }

        val audiusTrending = tryAudiusApis { api, host ->
            api.getTrendingTracks(limit = 25).data.filter { it.isStreamable }.map { it.toTrack(host) }
        }.getOrDefault(emptyList())
        if (audiusTrending.isNotEmpty()) {
            val polished = enrichGenericArtworks(sortTracksNewestFirst(deduplicateTracksBySongKey(audiusTrending)).take(25))
            trendingFeedCache = CachedTrackFeed(polished, System.currentTimeMillis())
            return@withContext polished
        }

        val itunesFallback = enrichGenericArtworks(
            sortTracksNewestFirst(
                deduplicateTracksBySongKey(
                    searchItunes("Arijit Singh Karan Aujla", limit = 25).getOrDefault(emptyList())
                )
            ).take(25)
        )
        if (itunesFallback.isNotEmpty()) {
            trendingFeedCache = CachedTrackFeed(itunesFallback, System.currentTimeMillis())
        }
        itunesFallback
    }

    suspend fun fetchTracksForMood(
        moodLabel: String,
        provider: CatalogProvider,
        forceRefresh: Boolean = false
    ): Result<List<Track>> = withContext(Dispatchers.IO) {
        val normalized = moodLabel.trim().lowercase()
        val cacheKey = "${normalized}_${provider.name}"
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            moodFeedCache[cacheKey]?.let { cached ->
                if (now - cached.fetchedAtMs < 8 * 60_000L && cached.tracks.isNotEmpty()) {
                    return@withContext Result.success(cached.tracks)
                }
            }
        }

        val rng = nextDiscoveryRandom()
        val isPodcastMood = normalized.contains("podcast")
        val isNostalgiaMood = normalized.contains("90s") || normalized.contains("nostalgia") || normalized.contains("retro")

        val queriesForMood: List<String> = when {
            normalized == "all" -> listOf(
                "latest bollywood songs 2025 2026",
                "Karan Aujla Diljit Dosanjh latest Punjabi",
                "Arijit Singh Shreya Ghoshal romantic hits",
                "Haryanvi Bhojpuri trending songs"
            )
            normalized.contains("haryanvi") -> listOf(
                "latest haryanvi songs 2025 2026 Masoom Sharma",
                "Gulzaar Chhaniwala Renuka Panwar haryanvi hits",
                "Pranjal Dahiya Khasa Aala Chahar haryanvi",
                "Ajay Hooda Diler Kharkiya haryanvi dj"
            )
            normalized.contains("bhojpuri") -> listOf(
                "latest bhojpuri songs 2025 2026 Pawan Singh",
                "Khesari Lal Yadav Shilpi Raj bhojpuri hits",
                "Arvind Akela Kallu Neelkamal Singh bhojpuri",
                "Ritesh Pandey Pramod Premi Yadav bhojpuri"
            )
            normalized.contains("punjabi") -> listOf(
                "latest punjabi songs 2025 2026 Karan Aujla",
                "Diljit Dosanjh Shubh AP Dhillon punjabi hits",
                "Sidhu Moose Wala Talwiinder punjabi songs",
                "B Praak Ammy Virk Jordan Sandhu punjabi"
            )
            normalized.contains("bollywood") -> listOf(
                "latest bollywood songs 2025 2026 Arijit Singh",
                "Vishal Mishra Pritam Sachin Jigar bollywood",
                "Shreya Ghoshal Jubin Nautiyal hindi hits",
                "Badshah Yo Yo Honey Singh bollywood"
            )
            normalized.contains("romance") || normalized.contains("romantic") -> listOf(
                "latest hindi romantic songs 2025 Arijit Singh",
                "Vishal Mishra Shreya Ghoshal romantic hindi",
                "Atif Aslam Darshan Raval love songs",
                "Jubin Nautiyal romantic bollywood hits"
            )
            normalized.contains("party") || normalized.contains("dhamaka") -> listOf(
                "latest bollywood party dance songs Badshah",
                "Yo Yo Honey Singh Karan Aujla party",
                "Bhojpuri Haryanvi DJ dance hits",
                "Neha Kakkar Mika Singh dance party"
            )
            isNostalgiaMood -> listOf(
                "90s hindi romantic Kumar Sanu Alka Yagnik",
                "Udit Narayan Kavita Krishnamurthy 90s hits",
                "Sonu Nigam KK evergreen bollywood",
                "Kishore Kumar Lata Mangeshkar classics"
            )
            normalized.contains("hip hop") || normalized.contains("rap") -> listOf(
                "latest desi hip hop rap 2025 Karan Aujla",
                "DIVINE Seedhe Maut Raftaar rap",
                "Yo Yo Honey Singh Badshah hip hop",
                "Shubh Hanumankind King rap hits"
            )
            normalized.contains("bhakti") || normalized.contains("sufi") -> listOf(
                "latest bhakti sufi songs Hansraj Raghuwanshi",
                "Rahat Fateh Ali Khan Nusrat sufi",
                "A R Rahman Kun Faya Kun Kailash Kher",
                "Jubin Nautiyal Gulshan Kumar Shiv Krishna Bhajan"
            )
            normalized.contains("gym") || normalized.contains("pump") || normalized.contains("workout") || normalized.contains("energize") -> listOf(
                "latest punjabi gym workout Karan Aujla Shubh",
                "Sidhu Moose Wala AP Dhillon gym",
                "Haryanvi high bass gym workout songs",
                "Bollywood workout energy pump songs"
            )
            normalized.contains("sad") || normalized.contains("soulful") || normalized.contains("heartbreak") -> listOf(
                "latest arijit singh sad bollywood songs",
                "B Praak Jaani emotional heartbreak",
                "Jubin Nautiyal Vishal Mishra sad songs",
                "KK Atif Aslam soulful heartbreak"
            )
            normalized.contains("indie") || normalized.contains("acoustic") || normalized.contains("relax") -> listOf(
                "Anuv Jain Aditya Rikhari latest indie hindi",
                "Prateek Kuhad AUR Mitraz indie chill",
                "Talwiinder Hasan Raheem indie chill",
                "Bollywood unplugged acoustic chill"
            )
            isPodcastMood -> listOf(
                "Hindi Podcast The Ranveer Show",
                "Hindi Kahaniyan Horror Mystery Podcast",
                "Chanakya Neeti Mahabharat Hindi Audio",
                "Motivational Hindi Podcast Sandeep Maheshwari"
            )
            else -> listOf("$moodLabel latest hindi punjabi hits")
        }

        if (isPodcastMood) {
            val (podcastEpisodes, saavnShows) = coroutineScope {
                val itunesDeferred = listOf("Hindi Podcast", "Desi Kahaniyan", "Motivation Hindi").map { term ->
                    async { searchItunesPodcasts(term, limit = 10).getOrDefault(emptyList()) }
                }
                val saavnDeferred = queriesForMood.map { q ->
                    async { JioSaavnHelper.searchFullLengthSongs(q, limit = 10) }
                }
                itunesDeferred.awaitAll().flatten() to saavnDeferred.awaitAll().flatten()
            }
            val combinedPodcasts = deduplicateTracksBySongKey(podcastEpisodes + saavnShows)
                .let { sortTracksNewestFirst(it) }
                .take(25)
            if (combinedPodcasts.isNotEmpty()) {
                val polished = enrichGenericArtworks(combinedPodcasts)
                moodFeedCache[cacheKey] = CachedTrackFeed(polished, System.currentTimeMillis())
                return@withContext Result.success(polished)
            }
        }

        if (provider == CatalogProvider.AUDIUS && moodLabel == "All") {
            val audius = tryAudiusApis { api, host ->
                api.getTrendingTracks(limit = 25).data.filter { it.isStreamable }.map { it.toTrack(host) }
            }
            if (audius.isSuccess && audius.getOrNull()?.isNotEmpty() == true) {
                val ordered = sortTracksNewestFirst(deduplicateTracksBySongKey(audius.getOrThrow())).take(25)
                moodFeedCache[cacheKey] = CachedTrackFeed(ordered, System.currentTimeMillis())
                return@withContext Result.success(ordered)
            }
        }

        val fullSaavn = coroutineScope {
            queriesForMood.map { q ->
                async { JioSaavnHelper.searchFullLengthSongs(q, limit = 15) }
            }.awaitAll().flatten()
        }.let { deduplicateTracksBySongKey(it) }

        if (fullSaavn.isNotEmpty()) {
            val ordered = if (isNostalgiaMood) {
                fullSaavn.sortedByDescending { it.playCount }.take(25)
            } else {
                sortTracksNewestFirst(fullSaavn).take(25)
            }
            val polished = enrichGenericArtworks(ordered)
            moodFeedCache[cacheKey] = CachedTrackFeed(polished, System.currentTimeMillis())
            return@withContext Result.success(polished)
        }

        val primaryQuery = queriesForMood.first()
        val audiusFallback = tryAudiusApis { api, host ->
            api.searchTracks(query = primaryQuery, limit = 25).data.filter { it.isStreamable }.map { it.toTrack(host) }
        }
        if (audiusFallback.isSuccess && audiusFallback.getOrNull()?.isNotEmpty() == true) {
            val ordered = sortTracksNewestFirst(deduplicateTracksBySongKey(audiusFallback.getOrThrow())).take(25)
            moodFeedCache[cacheKey] = CachedTrackFeed(ordered, System.currentTimeMillis())
            return@withContext Result.success(ordered)
        }

        searchItunes(primaryQuery, limit = 25).map { list ->
            val ordered = sortTracksNewestFirst(deduplicateTracksBySongKey(list)).take(25)
            if (ordered.isNotEmpty()) {
                moodFeedCache[cacheKey] = CachedTrackFeed(ordered, System.currentTimeMillis())
            }
            ordered
        }
    }

    suspend fun fetchBollywoodNewReleases(): List<Track> = withContext(Dispatchers.IO) {
        val releasePool = listOf(
            "latest bollywood songs 2025 2026",
            "Karan Aujla Tauba Tauba Softly",
            "Arijit Singh Vishal Mishra 2025",
            "Diljit Dosanjh Shubh latest",
            "Haryanvi new song 2025",
            "Anuv Jain Aditya Rikhari new song"
        )
        val batches = coroutineScope {
            releasePool.take(4).map { q ->
                async {
                    val saavn = JioSaavnHelper.searchFullLengthSongs(q, limit = 10)
                    saavn.ifEmpty { searchItunes(q, limit = 10).getOrDefault(emptyList()) }
                }
            }.awaitAll()
        }
        enrichGenericArtworks(
            sortTracksNewestFirst(deduplicateTracksBySongKey(batches.flatten())).take(24)
        )
    }

    suspend fun fetchTracksForQueries(
        queries: List<String>,
        excludeIds: Set<String> = emptySet(),
        excludeKeys: Set<String> = emptySet(),
        excludeTitles: Collection<String> = emptyList()
    ): List<Track> = withContext(Dispatchers.IO) {
        if (queries.isEmpty()) return@withContext emptyList()
        fun isExcludedCandidate(track: Track): Boolean {
            if (track.id in excludeIds) return true
            val key = normalizeTrackKey(track)
            if (key.isNotEmpty() && key in excludeKeys) return true
            return excludeTitles.any { ex ->
                titlesLooselyMatch(track.title, ex) ||
                    titlesLooselyMatch(cleanTrackDisplayTitle(track.title), ex)
            }
        }
        val querySemaphore = Semaphore(8)
        val raw = coroutineScope {
            queries.take(28).map { q ->
                async {
                    querySemaphore.withPermit {
                        val saavn = JioSaavnHelper.searchFullLengthSongs(q, limit = 6)
                            .filterNot(::isExcludedCandidate)
                        val candidates = if (saavn.isNotEmpty()) {
                            saavn
                        } else {
                            val audius = tryAudiusApis { api, host ->
                                api.searchTracks(query = q, limit = 5).data
                                    .filter { it.isStreamable }
                                    .map { it.toTrack(host) }
                            }.getOrDefault(emptyList()).filterNot(::isExcludedCandidate)
                            audius.ifEmpty {
                                searchItunes(q, limit = 5).getOrDefault(emptyList()).filterNot(::isExcludedCandidate)
                            }
                        }
                        val allowNoise = isVersionNoiseTitle(q)
                        val clean = if (allowNoise) {
                            candidates
                        } else {
                            candidates.filterNot { isVersionNoiseTitle(it.title) || isJunkCompilationAlbum(it.album, it.artist) }
                                .ifEmpty { candidates }
                        }
                        val qKey = normalizeSongKey(q)
                        val best = clean.maxByOrNull { cand ->
                            val candKey = normalizeSongKey(cand.title)
                            (if (candKey.isNotEmpty() && qKey.contains(candKey)) 10 else 0) +
                                (if (!isGenericCompilationArtwork(cand.artworkUrl, cand.album)) 4 else 0) +
                                (if (!isJunkCompilationAlbum(cand.album, cand.artist)) 4 else 0) +
                                (if (!isVersionNoiseTitle(cand.title)) 2 else 0)
                        }
                        listOfNotNull(best)
                    }
                }
            }.awaitAll().flatten()
        }
        enrichGenericArtworks(
            deduplicateTracksBySongKey(
                tracks = raw,
                extraExcludedIds = excludeIds,
                extraExcludedKeys = excludeKeys,
                extraExcludedTitles = excludeTitles
            )
        )
    }

    suspend fun fetchRelatedTracks(
        seedTrack: Track,
        excludeIds: Set<String> = emptySet(),
        limit: Int = 24,
        extraQueries: List<String> = emptyList(),
        excludeTitles: List<String> = emptyList()
    ): List<Track> = withContext(Dispatchers.IO) {
        val primaryArtist = seedTrack.artist.split(",").firstOrNull()?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals("Unknown", true) && !it.equals("Bollywood Artist", true) }
            .orEmpty()
        val albumClean = seedTrack.album.trim()
            .takeIf { it.isNotBlank() && !it.equals("Bollywood", true) && !isJunkCompilationAlbum(it) }
        val genreClean = seedTrack.genre.trim().takeIf { it.isNotBlank() } ?: "Music"

        val ytmUpNextQueries = runCatching {
            val vid = seedTrack.youtubeVideoId?.takeIf { it.length == 11 }
                ?: YouTubeMusicHelper.searchSongMetadata(seedTrack.title, seedTrack.artist)?.videoId
            if (!vid.isNullOrBlank()) {
                YouTubeMusicHelper.fetchUpNextRecommendations(vid, limit = 12)
            } else {
                emptyList()
            }
        }.getOrDefault(emptyList())

        val baseQueries = listOfNotNull(
            primaryArtist.takeIf { it.isNotBlank() }?.let { "$it top songs" },
            primaryArtist.takeIf { it.isNotBlank() }?.let { "$it latest songs" },
            albumClean?.let { "$it songs" },
            if (primaryArtist.isNotBlank()) "$primaryArtist $genreClean hits" else "$genreClean popular songs"
        )
        val queries = (extraQueries + ytmUpNextQueries + baseQueries)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .take(10)

        val semaphore = Semaphore(6)
        val (artistCatalog, queryBatches) = coroutineScope {
            val catalogDeferred = async {
                if (primaryArtist.isNotBlank()) {
                    JioSaavnHelper.fetchArtistCatalogSongs(primaryArtist, targetCount = 45)
                } else {
                    emptyList()
                }
            }
            val queriesDeferred = queries.map { q ->
                async {
                    semaphore.withPermit {
                        val saavn = JioSaavnHelper.searchFullLengthSongs(q, limit = 12)
                        if (saavn.isNotEmpty()) {
                            saavn
                        } else {
                            val audius = tryAudiusApis { api, host ->
                                api.searchTracks(query = q, limit = 8).data.filter { it.isStreamable }.map { it.toTrack(host) }
                            }.getOrDefault(emptyList())
                            audius.ifEmpty { searchItunes(q, limit = 10).getOrDefault(emptyList()) }
                        }
                    }
                }
            }
            catalogDeferred.await() to queriesDeferred.awaitAll()
        }

        // Interleave results across YTM Up Next, query batches, and artist catalog for rich zero-repeat queue
        val interleaved = ArrayList<Track>(96)
        val pools = (queryBatches + listOf(artistCatalog)).filter { it.isNotEmpty() }
        val maxLen = pools.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (pool in pools) {
                if (i < pool.size) interleaved.add(pool[i])
            }
        }

        if (interleaved.size < limit) {
            interleaved.addAll(fetchTrendingSongs())
        }

        val seedIsNoise = isVersionNoiseTitle(seedTrack.title)
        val playable = interleaved.filter { it.streamUrl.isNotBlank() }
        val cleanFirst = if (seedIsNoise) {
            playable
        } else {
            val studioOnly = playable.filterNot { isVersionNoiseTitle(it.title) || isJunkCompilationAlbum(it.album, it.artist) }
            if (studioOnly.size >= limit) studioOnly else studioOnly + playable
        }

        val seedKey = normalizeTrackKey(seedTrack).ifBlank { normalizeSongKey(seedTrack.title) }
        val deduped = deduplicateTracksBySongKey(
            tracks = cleanFirst,
            extraExcludedIds = excludeIds + seedTrack.id,
            extraExcludedKeys = if (seedKey.isNotEmpty()) setOf(seedKey) else emptySet(),
            extraExcludedTitles = listOf(seedTrack.title) + excludeTitles
        ).take(limit)
        enrichGenericArtworks(deduped)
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
        val leadArtist = track.artist.split(",").firstOrNull()?.trim().orEmpty()
        val queries = listOf(
            "${track.title} $leadArtist official music video",
            "${track.title} $leadArtist full video song",
            "${track.title} $leadArtist lyrical video",
            "${track.title} video song"
        )
        val verified = YouTubeLookupHelper.findVerifiedEmbeddableVideoIds(queries, limit = 5)
        val finalIds = (listOfNotNull(explicit) + verified).distinct()
        if (finalIds.isNotEmpty()) {
            youtubeCandidatesCache[track.id] = finalIds
            youtubeIdCache[track.id] = finalIds.first()
        }
        finalIds
    }

    suspend fun syncYouTubeMusicAlbums(
        seedQueries: List<String> = emptyList(),
        artistSeeds: List<String> = emptyList(),
        limit: Int = 16,
        forceRefresh: Boolean = false
    ): List<AlbumCollection> = withContext(Dispatchers.IO) {
        val cleanSeeds = (seedQueries + artistSeeds.map { "$it album" } + artistSeeds)
            .map { it.trim() }
            .filter { it.isNotBlank() && !isJunkCompilationAlbum(it) }
            .distinctBy { it.lowercase() }
            .take(8)

        val (seededYtmAlbums, saavnSeededAlbums, officialAlbums) = coroutineScope {
            val seedDeferred = cleanSeeds.map { q ->
                async { YouTubeMusicHelper.searchAlbums(q, limit = 4, allowCompilations = false) }
            }
            val saavnDeferred = cleanSeeds.take(4).map { q ->
                async { JioSaavnHelper.searchAlbums(q, limit = 3, allowCompilations = false) }
            }
            val officialDeferred = async {
                if (cleanSeeds.size >= 3) {
                    // Strictly keep albums aligned with user's taste first; pass cleanSeeds
                    YouTubeMusicHelper.fetchFeaturedOfficialAlbums(
                        seedQueries = cleanSeeds,
                        limit = limit,
                        forceRefresh = forceRefresh
                    )
                } else {
                    YouTubeMusicHelper.fetchFeaturedOfficialAlbums(
                        seedQueries = cleanSeeds,
                        limit = limit,
                        forceRefresh = forceRefresh
                    )
                }
            }
            Triple(
                seedDeferred.awaitAll().flatten(),
                saavnDeferred.awaitAll().flatten(),
                officialDeferred.await()
            )
        }

        val combined = (seededYtmAlbums + saavnSeededAlbums + officialAlbums)
            .filter { !isJunkCompilationAlbum(it.title, it.artist) }
            .distinctBy { it.title.trim().lowercase() }

        // Ensure synced album cards each have distinct cover images
        val seenArt = HashSet<String>()
        val uniqueArtAlbums = combined.filter { album ->
            val key = album.artworkUrl?.trim()?.lowercase()
            if (key.isNullOrBlank()) true else seenArt.add(key)
        }
        val finalAlbums = (if (uniqueArtAlbums.size >= (limit / 2).coerceAtLeast(4)) uniqueArtAlbums else combined)
            .take(limit)

        if (finalAlbums.isNotEmpty()) return@withContext finalAlbums

        val fallbackQueries = cleanSeeds.ifEmpty {
            listOf("Aashiqui 2", "Rockstar", "Making Memories Karan Aujla", "Stree 2")
        }.take(4)
        coroutineScope {
            fallbackQueries.map { q ->
                async { JioSaavnHelper.searchAlbums(q, limit = 4, allowCompilations = false) }
            }.awaitAll().flatten()
        }
            .filter { !isJunkCompilationAlbum(it.title, it.artist) }
            .distinctBy { it.title.trim().lowercase() }
            .take(limit)
    }

    suspend fun fetchPersonalizedFromAiQueries(
        songQueries: List<String>,
        albumQueries: List<String>,
        excludeIds: Set<String>
    ): Pair<List<Track>, List<AlbumCollection>> = withContext(Dispatchers.IO) {
        val allQueries = (songQueries.take(8) + albumQueries.take(3))
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .take(10)

        if (allQueries.isEmpty()) {
            return@withContext fetchPersonalizedSuggestions(emptyList(), emptyList(), excludeIds)
        }

        val ytmAlbumQueries = albumQueries
            .map { it.trim() }
            .filter { it.isNotBlank() && !isJunkCompilationAlbum(it) }
            .ifEmpty { songQueries.take(4) }
            .distinctBy { it.lowercase() }
            .take(5)

        val semaphore = Semaphore(6)
        val (fetchedLists, ytmAlbums) = coroutineScope {
            val songsDeferred = allQueries.map { q ->
                async {
                    semaphore.withPermit {
                        val saavn = JioSaavnHelper.searchFullLengthSongs(q, limit = 10)
                        saavn.ifEmpty { searchItunes(q, limit = 10).getOrDefault(emptyList()) }
                    }
                }
            }
            val albumsDeferred = async {
                syncYouTubeMusicAlbums(
                    seedQueries = ytmAlbumQueries,
                    limit = 16
                )
            }
            songsDeferred.awaitAll() to albumsDeferred.await()
        }

        val allTracks = deduplicateTracksBySongKey(fetchedLists.flatten())
        val suggestedSongs = enrichGenericArtworks(
            sortTracksNewestFirst(
                allTracks
                    .filter { it.id !in excludeIds }
                    .ifEmpty { allTracks }
            ).take(24)
        )

        val cleanAlbums = if (ytmAlbums.isNotEmpty()) {
            ytmAlbums.filterNot { isJunkCompilationAlbum(it.title, it.artist) }
        } else {
            allTracks
                .filter {
                    it.album.isNotBlank() &&
                        !it.album.equals("Bollywood", ignoreCase = true) &&
                        !isGenericCompilationArtwork(it.artworkUrl, it.album) &&
                        !isJunkCompilationAlbum(it.album, it.artist)
                }
                .groupBy { it.album.trim() }
                .entries
                .sortedByDescending { it.value.size }
                .take(10)
                .map { (_, tracks) ->
                    val lead = tracks.first()
                    val albumTitle = lead.album.trim()
                    AlbumCollection(
                        id = "album_${albumTitle.lowercase().replace(Regex("[^a-z0-9]"), "_")}",
                        title = albumTitle,
                        artist = lead.artist.split(",").firstOrNull()?.trim().orEmpty().ifBlank { "Various Artists" },
                        artworkUrl = tracks.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl,
                        subtitle = if (tracks.size > 1) "${tracks.size} songs · Album" else "Single · Album",
                        tracks = tracks,
                        browseId = null,
                        sourceLabel = "Arythm Mix"
                    )
                }
        }

        val combinedAlbums = cleanAlbums
            .distinctBy { it.title.trim().lowercase() }
            .take(16)

        suggestedSongs to combinedAlbums
    }

    suspend fun fetchPersonalizedSuggestions(
        seedArtists: List<String>,
        seedGenres: List<String>,
        excludeIds: Set<String>
    ): Pair<List<Track>, List<AlbumCollection>> = withContext(Dispatchers.IO) {
        val queries = mutableListOf<String>()
        val cleanArtists = seedArtists
            .map { it.split(",").firstOrNull()?.trim().orEmpty() }
            .filter { it.isNotBlank() && !it.equals("Bollywood Artist", ignoreCase = true) && !it.equals("Unknown", ignoreCase = true) }
            .distinct()
            .take(3)
        cleanArtists.forEach { artist ->
            queries.add("$artist songs")
        }
        seedGenres
            .filter { it.isNotBlank() }
            .distinct()
            .take(2)
            .forEach { genre ->
                queries.add("$genre music")
            }
        if (queries.isEmpty()) {
            queries.addAll(
                listOf(
                    "Aashiqui 2 Mithoon",
                    "Rockstar A.R. Rahman",
                    "Making Memories Karan Aujla",
                    "Stree 2 Sachin Jigar"
                )
            )
        }

        val (fetchedLists, ytmAlbums) = coroutineScope {
            val songsDeferred = queries.distinct().take(4).map { q ->
                async {
                    val saavn = JioSaavnHelper.searchFullLengthSongs(q, limit = 12)
                    saavn.ifEmpty { searchItunes(q, limit = 12).getOrDefault(emptyList()) }
                }
            }
            val albumsDeferred = async {
                syncYouTubeMusicAlbums(
                    seedQueries = queries,
                    artistSeeds = cleanArtists,
                    limit = 16
                )
            }
            songsDeferred.awaitAll() to albumsDeferred.await()
        }

        val allTracks = deduplicateTracksBySongKey(fetchedLists.flatten())
        val suggestedSongs = enrichGenericArtworks(
            allTracks
                .filter { it.id !in excludeIds }
                .ifEmpty { allTracks }
                .take(18)
        )

        val cleanAlbums = if (ytmAlbums.isNotEmpty()) {
            ytmAlbums.filterNot { isJunkCompilationAlbum(it.title, it.artist) }
        } else {
            allTracks
                .filter {
                    it.album.isNotBlank() &&
                        !it.album.equals("Bollywood", ignoreCase = true) &&
                        !isGenericCompilationArtwork(it.artworkUrl, it.album) &&
                        !isJunkCompilationAlbum(it.album, it.artist)
                }
                .groupBy { it.album.trim() }
                .entries
                .sortedByDescending { it.value.size }
                .take(10)
                .map { (_, tracks) ->
                    val lead = tracks.first()
                    val albumTitle = lead.album.trim()
                    AlbumCollection(
                        id = "album_${albumTitle.lowercase().replace(Regex("[^a-z0-9]"), "_")}",
                        title = albumTitle,
                        artist = lead.artist.split(",").firstOrNull()?.trim().orEmpty().ifBlank { "Various Artists" },
                        artworkUrl = tracks.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl,
                        subtitle = if (tracks.size > 1) "${tracks.size} songs · Album" else "Single · Album",
                        tracks = tracks,
                        browseId = null,
                        sourceLabel = "Arythm Mix"
                    )
                }
        }

        val combinedAlbums = cleanAlbums
            .distinctBy { it.title.trim().lowercase() }
            .take(16)

        suggestedSongs to combinedAlbums
    }

    suspend fun findMusicVideoUrl(track: Track): String? = withContext(Dispatchers.IO) {
        if (!track.videoUrl.isNullOrBlank()) return@withContext track.videoUrl
        videoUrlCache[track.id]?.let { return@withContext it }

        val cleanTitle = track.title
            .replace(Regex("""\(.*?\)"""), "")
            .replace(Regex("""\[.*?]"""), "")
            .trim()
        val leadArtist = track.artist.split(",").firstOrNull()?.trim().orEmpty()
        val searchTerms = listOfNotNull(
            "$cleanTitle $leadArtist".trim().takeIf { it.isNotBlank() },
            cleanTitle.takeIf { it.isNotBlank() && it != "$cleanTitle $leadArtist".trim() }
        )

        for (term in searchTerms) {
            val found = runCatching {
                val res = NetworkModule.itunesApi.searchMusicVideos(term, limit = 5)
                res.results.firstOrNull { !it.previewUrl.isNullOrBlank() }?.previewUrl
            }.getOrNull()
            if (!found.isNullOrBlank()) {
                videoUrlCache[track.id] = found
                return@withContext found
            }
        }
        null
    }

    suspend fun searchTracks(
        query: String,
        provider: CatalogProvider = CatalogProvider.ITUNES
    ): Result<List<Track>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext Result.success(emptyList())

        val allowVersionNoise = isVersionNoiseTitle(trimmed)

        fun rankAndLimit(rawTracks: List<Track>): List<Track> {
            val deduped = deduplicateTracksBySongKey(rawTracks)
            if (allowVersionNoise) return deduped.take(80)
            val (cleanStudio, remixesAndNoise) = deduped.partition {
                !isVersionNoiseTitle(it.title) && !isJunkCompilationAlbum(it.album, it.artist)
            }
            return (cleanStudio + remixesAndNoise.take(8)).take(80)
        }

        suspend fun fetchDeepSaavnTracks(): List<Track> = coroutineScope {
            val queryClean = trimmed.lowercase()
            val ytmSearchDeferred = async { YouTubeMusicHelper.searchYtmTracks(trimmed, limit = 50) }
            val artistCatalogDeferred = async { JioSaavnHelper.fetchArtistCatalogSongs(trimmed, targetCount = 70) }
            val searchMainDeferred = async { JioSaavnHelper.searchFullLengthSongs(trimmed, limit = 50, page = 1) }
            val searchExtraDeferred = async { JioSaavnHelper.searchFullLengthSongs("$trimmed official song", limit = 40, page = 1) }
            val itunesDeferred = async { searchItunes(trimmed, limit = 50).getOrDefault(emptyList()) }

            val rawList = ytmSearchDeferred.await() +
                artistCatalogDeferred.await() +
                searchMainDeferred.await() +
                searchExtraDeferred.await() +
                itunesDeferred.await()

            val ranked = rawList.sortedWith(compareByDescending<Track> { track ->
                val tLower = track.title.lowercase()
                val aLower = track.artist.lowercase()
                when {
                    tLower == queryClean || aLower == queryClean -> 100
                    tLower.contains(queryClean) || aLower.contains(queryClean) -> 80
                    queryClean.split(" ").any { word -> word.length >= 3 && (tLower.contains(word) || aLower.contains(word)) } -> 50
                    else -> 10
                }
            }.thenByDescending { track ->
                track.releaseYear
            })

            rankAndLimit(ranked)
        }

        if (provider == CatalogProvider.ITUNES) {
            val saavnTracks = fetchDeepSaavnTracks()
            if (saavnTracks.isNotEmpty()) {
                return@withContext Result.success(saavnTracks)
            }
            val itunesResult = searchItunes(trimmed, limit = 50)
            if (itunesResult.isSuccess && itunesResult.getOrNull()?.isNotEmpty() == true) {
                return@withContext itunesResult.map { rankAndLimit(it) }
            }
        }

        val audiusResult = tryAudiusApis { api, host ->
            val response = api.searchTracks(query = trimmed, limit = 50)
            response.data.filter { it.isStreamable }.map { it.toTrack(host) }
        }
        if (audiusResult.isSuccess && audiusResult.getOrNull()?.isNotEmpty() == true) {
            audiusResult.map { rankAndLimit(it) }
        } else {
            val saavnFallback = fetchDeepSaavnTracks()
            if (saavnFallback.isNotEmpty()) {
                Result.success(saavnFallback)
            } else {
                searchItunes(trimmed, limit = 50).map { rankAndLimit(it) }
            }
        }
    }

    private suspend fun searchItunes(term: String, limit: Int = 25): Result<List<Track>> = runCatching {
        val response = NetworkModule.itunesApi.searchSongs(term = term, limit = limit)
        response.results.mapNotNull { it.toTrack() }
    }

    private suspend fun searchItunesPodcasts(term: String, limit: Int = 12): Result<List<Track>> = runCatching {
        val response = NetworkModule.itunesApi.searchSongs(
            term = term,
            country = "IN",
            media = "podcast",
            entity = "podcastEpisode",
            limit = limit
        )
        response.results.mapNotNull { dto ->
            dto.toTrack()?.copy(genre = "Podcast")
        }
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
                    val raw = saavn.ifEmpty { searchItunes(query, limit = 10).getOrDefault(emptyList()) }
                    val tracks = enrichGenericArtworks(deduplicateTracksBySongKey(raw))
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
        val stream = previewUrl?.takeIf { it.isNotBlank() }
            ?: episodeUrl?.takeIf { it.isNotBlank() }
            ?: return null
        val id = trackId ?: return null
        val highResArt = artworkUrl100
            ?.replace("100x100bb", "600x600bb")
            ?.replace("100x100", "600x600")
        val durationSec = if (!episodeUrl.isNullOrBlank() && previewUrl.isNullOrBlank()) {
            ((trackTimeMillis ?: 300_000L) / 1000L).coerceAtLeast(30L)
        } else {
            30L
        }
        return Track(
            id = "itunes_$id",
            title = trackName ?: "Untitled",
            artist = artistName ?: "Unknown Artist",
            album = collectionName ?: "Bollywood",
            // iTunes music previewUrl streams are 30s; podcast episodes use full episode duration
            durationSec = durationSec,
            artworkUrl = highResArt,
            streamUrl = stream,
            genre = primaryGenreName ?: "Bollywood",
            releaseYear = extractReleaseYear(releaseDate),
            source = TrackSource.ITUNES
        )
    }

    suspend fun searchAlbums(query: String): List<AlbumCollection> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()
        val allowCompilations = trimmed.contains("mashup", true) ||
            trimmed.contains("remix", true) ||
            trimmed.contains("jukebox", true)

        val (ytAlbums, saavnAlbums) = coroutineScope {
            val ytDeferred = async { YouTubeMusicHelper.searchAlbums(trimmed, limit = 10, allowCompilations = allowCompilations) }
            val saavnDeferred = async { JioSaavnHelper.searchAlbums(trimmed, limit = 6, allowCompilations = allowCompilations) }
            ytDeferred.await() to saavnDeferred.await()
        }

        val combined = (ytAlbums + saavnAlbums)
            .filter { allowCompilations || !isJunkCompilationAlbum(it.title, it.artist) }
            .distinctBy { it.title.trim().lowercase() }
            .take(12)
        if (combined.isNotEmpty()) return@withContext combined

        val tracks = enrichGenericArtworks(
            deduplicateTracksBySongKey(
                JioSaavnHelper.searchFullLengthSongs(trimmed, limit = 18)
                    .ifEmpty { searchItunes(trimmed, limit = 18).getOrDefault(emptyList()) }
            )
        )
        tracks
            .filter { it.album.isNotBlank() && !isJunkCompilationAlbum(it.album, it.artist) }
            .groupBy { it.album.trim() }
            .map { (albumTitle, albumTracks) ->
                val lead = albumTracks.first()
                AlbumCollection(
                    id = "search_album_${albumTitle.lowercase().replace(Regex("[^a-z0-9]"), "_")}",
                    title = albumTitle,
                    artist = lead.artist.split(",").firstOrNull()?.trim() ?: "Various Artists",
                    artworkUrl = albumTracks.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl,
                    subtitle = "${albumTracks.size} songs · Album",
                    tracks = albumTracks,
                    browseId = null,
                    sourceLabel = "Arythm Mix"
                )
            }
            .take(8)
    }

    suspend fun fetchAlbumTracks(album: AlbumCollection): AlbumCollection = withContext(Dispatchers.IO) {
        suspend fun ensureDistinctSongArtworks(rawTracks: List<Track>): List<Track> {
            if (rawTracks.isEmpty()) return rawTracks
            // Identify any shared/duplicate cover URLs (including the parent album art) so every track resolves its own song artwork
            val urlCounts = rawTracks.mapNotNull { it.artworkUrl?.trim()?.takeIf { u -> u.isNotBlank() } }
                .groupingBy { it }
                .eachCount()
            val sharedUrls = urlCounts.filter { it.value >= 2 }.keys
            val synced = if (sharedUrls.isNotEmpty()) {
                syncTracksArtworkWithYouTube(rawTracks, extraDuplicateArtUrls = sharedUrls, maxItems = 24)
            } else {
                enrichGenericArtworks(rawTracks, maxItems = 24)
            }
            // If two songs in the album still share the exact same cover after sync and have a videoId, use per-video thumbnail
            val finalUrlCounts = synced.mapNotNull { it.artworkUrl?.trim()?.takeIf { u -> u.isNotBlank() } }
                .groupingBy { it }
                .eachCount()
            return synced.map { track ->
                val art = track.artworkUrl?.trim()
                val vid = track.youtubeVideoId?.takeIf { it.length == 11 }
                if (vid != null && (art.isNullOrBlank() || (finalUrlCounts[art] ?: 0) >= 2)) {
                    track.copy(artworkUrl = "https://i.ytimg.com/vi/$vid/hqdefault.jpg")
                } else {
                    track
                }
            }
        }

        if (album.tracks.isNotEmpty() && album.tracks.all { it.streamUrl.isNotBlank() }) {
            val enriched = ensureDistinctSongArtworks(album.tracks)
            return@withContext album.copy(
                tracks = enriched,
                artworkUrl = album.artworkUrl ?: enriched.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl,
                subtitle = "${enriched.size} songs · ${album.sourceLabel}"
            )
        }

        val resolvedTracks = when {
            !album.browseId.isNullOrBlank() -> YouTubeMusicHelper.fetchAlbumTracks(
                browseId = album.browseId,
                albumTitle = album.title,
                albumArtist = album.artist,
                albumArtworkUrl = album.artworkUrl
            )
            album.id.startsWith("saavn_album_") -> JioSaavnHelper.fetchAlbumDetails(album.id)
                .ifEmpty { JioSaavnHelper.searchFullLengthSongs("${album.title} ${album.artist}", limit = 15) }
            else -> JioSaavnHelper.searchFullLengthSongs("${album.title} ${album.artist}", limit = 15)
                .ifEmpty { searchItunes("${album.title} ${album.artist}", limit = 12).getOrDefault(emptyList()) }
        }

        val normalizedTracks = deduplicateTracksBySongKey(resolvedTracks).map { track ->
            if (track.artworkUrl.isNullOrBlank() && !album.artworkUrl.isNullOrBlank()) {
                track.copy(album = album.title, artworkUrl = album.artworkUrl)
            } else if (track.album.isBlank() || track.album.equals("Bollywood", ignoreCase = true)) {
                track.copy(album = album.title)
            } else {
                track
            }
        }
        val finalTracks = ensureDistinctSongArtworks(normalizedTracks)

        album.copy(
            tracks = finalTracks,
            artworkUrl = album.artworkUrl ?: finalTracks.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl,
            subtitle = if (finalTracks.isNotEmpty()) "${finalTracks.size} songs · ${album.sourceLabel}" else album.subtitle
        )
    }

    fun findDuplicateArtworkUrls(tracks: List<Track>): Set<String> {
        val urlAlbumsMap = HashMap<String, MutableSet<String>>()
        val urlDistinctSongKeys = HashMap<String, MutableSet<String>>()
        for (t in tracks) {
            val art = t.artworkUrl?.trim()?.takeIf { it.isNotBlank() } ?: continue
            val albumKey = t.album.trim().lowercase()
            if (albumKey.isNotBlank() && albumKey != "bollywood") {
                urlAlbumsMap.getOrPut(art) { HashSet() }.add(albumKey)
            }
            val songKey = normalizeTrackKey(t).ifBlank { t.id }
            urlDistinctSongKeys.getOrPut(art) { HashSet() }.add(songKey)
        }
        return urlDistinctSongKeys.filter { (url, songKeys) ->
            if (songKeys.size < 2) return@filter false
            val albums = urlAlbumsMap[url].orEmpty()
            // Different albums sharing one cover, or no valid studio album name -> shared compilation art
            albums.size >= 2 ||
                albums.isEmpty() ||
                albums.any { isJunkCompilationAlbum(it) }
        }.keys
    }

    fun trackNeedsArtworkVerification(
        track: Track,
        duplicateArtUrls: Set<String> = emptySet()
    ): Boolean {
        if (!track.localPath.isNullOrBlank() || track.title.isBlank()) return false
        val albumBlankOrGeneric = track.album.isBlank() || track.album.equals("Bollywood", ignoreCase = true)
        return track.artworkUrl.isNullOrBlank() ||
            isGenericCompilationArtwork(track.artworkUrl, track.album) ||
            isJunkCompilationAlbum(track.album, track.artist) ||
            (track.artworkUrl != null && track.artworkUrl in duplicateArtUrls) ||
            albumBlankOrGeneric
    }

    suspend fun enrichGenericArtworks(
        tracks: List<Track>,
        extraDuplicateArtUrls: Set<String> = emptySet(),
        maxItems: Int = 36
    ): List<Track> = resolveAndApplyArtworkSync(
        tracks = tracks,
        extraDuplicateArtUrls = extraDuplicateArtUrls,
        maxItems = maxItems,
        syncAllNonAuthoritative = false
    )

    suspend fun syncTracksArtworkWithYouTube(
        tracks: List<Track>,
        extraDuplicateArtUrls: Set<String> = emptySet(),
        maxItems: Int = 28
    ): List<Track> = resolveAndApplyArtworkSync(
        tracks = tracks,
        extraDuplicateArtUrls = extraDuplicateArtUrls,
        maxItems = maxItems,
        syncAllNonAuthoritative = true
    )

    private suspend fun resolveAndApplyArtworkSync(
        tracks: List<Track>,
        extraDuplicateArtUrls: Set<String>,
        maxItems: Int,
        syncAllNonAuthoritative: Boolean
    ): List<Track> = withContext(Dispatchers.IO) {
        if (tracks.isEmpty()) return@withContext tracks

        val duplicateArtUrls = findDuplicateArtworkUrls(tracks) + extraDuplicateArtUrls

        val candidatesToSync = if (syncAllNonAuthoritative) {
            val prioritized = tracks.filter { track ->
                track.localPath.isNullOrBlank() &&
                    track.title.isNotBlank() &&
                    (!isAuthoritativeMusicArtworkUrl(track.artworkUrl) || trackNeedsArtworkVerification(track, duplicateArtUrls))
            }
            val (suspicious, unverified) = prioritized.partition { trackNeedsArtworkVerification(it, duplicateArtUrls) }
            (suspicious + unverified).take(maxItems)
        } else {
            tracks.filter { trackNeedsArtworkVerification(it, duplicateArtUrls) }.take(maxItems)
        }
        if (candidatesToSync.isEmpty()) return@withContext tracks

        val semaphore = Semaphore(6)
        val resolvedById = ConcurrentHashMap<String, OfficialArtPatch>()
        val now = System.currentTimeMillis()

        coroutineScope {
            candidatesToSync.map { track ->
                async {
                    val cleanTitle = cleanTrackDisplayTitle(track.title)
                    val titleKey = normalizeSongKey(track.title)
                    if (titleKey.isBlank()) return@async

                    val cleanFullArtist = track.artist.trim().takeIf {
                        it.isNotBlank() &&
                            !it.equals("Bollywood Artist", true) &&
                            !it.equals("Unknown", true) &&
                            !it.equals("Unknown Artist", true) &&
                            !it.equals("Various Artists", true)
                    }.orEmpty()
                    val rawLeadArtist = cleanFullArtist.split(",").firstOrNull()?.trim().orEmpty()
                    val artistCacheToken = rawLeadArtist.lowercase().ifBlank { track.id }
                    val needsVerification = trackNeedsArtworkVerification(track, duplicateArtUrls)
                    val cacheKey = "${titleKey}_${artistCacheToken}_$needsVerification"
                    val avoidBrokenArt = track.artworkUrl?.takeIf {
                        it in duplicateArtUrls || isGenericCompilationArtwork(it, track.album)
                    }

                    officialArtworkCache[cacheKey]?.let { cached ->
                        if (avoidBrokenArt == null || cached.artworkUrl != avoidBrokenArt) {
                            resolvedById[track.id] = cached
                            return@async
                        }
                    }

                    val missedAt = artworkSyncMissCache[cacheKey]
                    if (missedAt != null && now - missedAt < 10 * 60_000L) {
                        return@async
                    }

                    val existingFlight = inFlightArtLookups[cacheKey]
                    if (existingFlight != null) {
                        val shared = runCatching { existingFlight.await() }.getOrNull()
                        if (shared != null && (avoidBrokenArt == null || shared.artworkUrl != avoidBrokenArt)) {
                            resolvedById[track.id] = shared
                        }
                        return@async
                    }

                    val deferred = CompletableDeferred<OfficialArtPatch?>()
                    val raced = inFlightArtLookups.putIfAbsent(cacheKey, deferred)
                    if (raced != null) {
                        val shared = runCatching { raced.await() }.getOrNull()
                        if (shared != null && (avoidBrokenArt == null || shared.artworkUrl != avoidBrokenArt)) {
                            resolvedById[track.id] = shared
                        }
                        return@async
                    }

                    val found = try {
                        semaphore.withPermit {
                            withTimeoutOrNull(5_500L) {
                                resolveOfficialPatchForTrack(
                                    track = track,
                                    cleanTitle = cleanTitle,
                                    targetKey = titleKey,
                                    fullArtist = cleanFullArtist,
                                    leadArtist = rawLeadArtist,
                                    avoidBrokenArtUrl = avoidBrokenArt,
                                    allowYouTubeVideoFallback = needsVerification || track.source == TrackSource.AUDIUS
                                )
                            }
                        }
                    } finally {
                        inFlightArtLookups.remove(cacheKey, deferred)
                    }

                    deferred.complete(found)
                    if (found != null) {
                        if (rawLeadArtist.isNotBlank()) {
                            officialArtworkCache[cacheKey] = found
                        }
                        resolvedById[track.id] = found
                    } else if (rawLeadArtist.isNotBlank()) {
                        artworkSyncMissCache[cacheKey] = System.currentTimeMillis()
                    }
                }
            }.awaitAll()
        }

        if (resolvedById.isEmpty()) return@withContext tracks

        tracks.map { track ->
            val patch = resolvedById[track.id]
            if (patch != null && !isGenericCompilationArtwork(patch.artworkUrl)) {
                val replaceAlbum = !patch.album.isNullOrBlank() && (
                    track.album.isBlank() ||
                        track.album.equals("Bollywood", ignoreCase = true) ||
                        isGenericCompilationArtwork(track.artworkUrl, track.album) ||
                        isJunkCompilationAlbum(track.album, track.artist)
                    )
                track.copy(
                    artworkUrl = patch.artworkUrl,
                    album = if (replaceAlbum) patch.album!! else track.album,
                    youtubeVideoId = track.youtubeVideoId ?: patch.videoId
                )
            } else {
                track
            }
        }
    }

    private suspend fun resolveOfficialPatchForTrack(
        track: Track,
        cleanTitle: String,
        targetKey: String,
        fullArtist: String,
        leadArtist: String,
        avoidBrokenArtUrl: String? = null,
        allowYouTubeVideoFallback: Boolean = true
    ): OfficialArtPatch? {
        val wantNoise = isVersionNoiseTitle(track.title)

        // 1. YouTube Music official Songs + Top Result shelf (square artwork + strict title & multi-artist verification)
        val ytmMatch = runCatching {
            YouTubeMusicHelper.searchSongMetadata(cleanTitle, fullArtist)
        }.getOrNull()
        if (ytmMatch != null &&
            ytmMatch.artworkUrl.isNotBlank() &&
            !isGenericCompilationArtwork(ytmMatch.artworkUrl, ytmMatch.album) &&
            (avoidBrokenArtUrl == null || ytmMatch.artworkUrl != avoidBrokenArtUrl)
        ) {
            return OfficialArtPatch(
                artworkUrl = ytmMatch.artworkUrl,
                album = ytmMatch.album.takeIf { it.isNotBlank() && !isJunkCompilationAlbum(it) },
                videoId = ytmMatch.videoId
            )
        }

        // 2. Strictly verified & scored iTunes official studio album cover (600x600bb)
        val itunesPatch = runCatching {
            val res = NetworkModule.itunesApi.searchSongs(
                term = "$cleanTitle $leadArtist".trim(),
                limit = 8
            )
            val matched = res.results
                .mapNotNull { dto ->
                    val candTitle = dto.trackName.orEmpty()
                    val candArtist = dto.artistName.orEmpty()
                    val candAlbum = dto.collectionName.orEmpty()
                    val rawArt = dto.artworkUrl100
                        ?.replace("100x100bb", "600x600bb")
                        ?.replace("100x100", "600x600")
                        ?: return@mapNotNull null
                    if (isJunkCompilationAlbum(candAlbum, candArtist) || isGenericCompilationArtwork(rawArt, candAlbum)) {
                        return@mapNotNull null
                    }
                    if (avoidBrokenArtUrl != null && rawArt == avoidBrokenArtUrl) return@mapNotNull null
                    val candKey = normalizeSongKey(candTitle)
                    val titleExact = candKey.isNotEmpty() && candKey == targetKey
                    val titleLoose = !titleExact && titlesLooselyMatch(candTitle, track.title)
                    if (!titleExact && !titleLoose) return@mapNotNull null
                    val artistOk = fullArtist.isBlank() || artistsShareToken(candArtist, fullArtist)
                    if (!artistOk) return@mapNotNull null
                    val candNoise = isVersionNoiseTitle(candTitle)
                    if (!wantNoise && candNoise) return@mapNotNull null

                    val score = (if (titleExact) 20 else 6) +
                        (if (candAlbum.isNotBlank()) 6 else 0) +
                        (if (!candNoise) 5 else 0)
                    score to (rawArt to candAlbum)
                }
                .maxByOrNull { it.first }
                ?.second
            if (matched != null) {
                val (highRes, officialAlbum) = matched
                OfficialArtPatch(
                    artworkUrl = highRes,
                    album = officialAlbum.takeIf { it.isNotBlank() && !isJunkCompilationAlbum(it) }
                )
            } else {
                null
            }
        }.getOrNull()
        if (itunesPatch != null) return itunesPatch

        // 3. Official non-compilation JioSaavn studio release (only if current track needs verification)
        if (allowYouTubeVideoFallback) {
            val saavnMatch = runCatching {
                val query = "$cleanTitle $leadArtist".trim()
                val results = JioSaavnHelper.searchFullLengthSongs(query, limit = 10)
                results
                    .mapNotNull { cand ->
                        val art = cand.artworkUrl?.takeIf {
                            !isGenericCompilationArtwork(it, cand.album) &&
                                (avoidBrokenArtUrl == null || it != avoidBrokenArtUrl)
                        } ?: return@mapNotNull null
                        if (isJunkCompilationAlbum(cand.album, cand.artist) || cand.album.equals("Bollywood", ignoreCase = true)) {
                            return@mapNotNull null
                        }
                        val candKey = normalizeSongKey(cand.title)
                        val titleExact = candKey.isNotEmpty() && candKey == targetKey
                        val titleLoose = !titleExact && titlesLooselyMatch(cand.title, track.title)
                        if (!titleExact && !titleLoose) return@mapNotNull null
                        val artistOk = fullArtist.isBlank() || artistsShareToken(cand.artist, fullArtist)
                        if (!artistOk) return@mapNotNull null
                        val candNoise = isVersionNoiseTitle(cand.title)
                        if (!wantNoise && candNoise) return@mapNotNull null

                        val score = (if (titleExact) 20 else 6) +
                            (if (cand.album.isNotBlank()) 8 else 0) +
                            (if (!candNoise) 5 else 0)
                        score to cand.copy(artworkUrl = art)
                    }
                    .maxByOrNull { it.first }
                    ?.second
            }.getOrNull()
            if (saavnMatch?.artworkUrl != null) {
                return OfficialArtPatch(
                    artworkUrl = saavnMatch.artworkUrl,
                    album = saavnMatch.album.takeIf { it.isNotBlank() && !isJunkCompilationAlbum(it) }
                )
            }
        }

        // 4. YouTube Music video fallback & YouTube song thumbnail sync (always ensures accurate track thumbnail)
        if (allowYouTubeVideoFallback) {
            val ytmVideoMatch = runCatching {
                YouTubeMusicHelper.searchVideoFallback(cleanTitle, fullArtist)
            }.getOrNull()
            if (ytmVideoMatch != null &&
                ytmVideoMatch.artworkUrl.isNotBlank() &&
                !isGenericCompilationArtwork(ytmVideoMatch.artworkUrl) &&
                (avoidBrokenArtUrl == null || ytmVideoMatch.artworkUrl != avoidBrokenArtUrl)
            ) {
                return OfficialArtPatch(
                    artworkUrl = ytmVideoMatch.artworkUrl,
                    album = ytmVideoMatch.album.takeIf { it.isNotBlank() && !isJunkCompilationAlbum(it) },
                    videoId = ytmVideoMatch.videoId
                )
            }

            val ytMatch = runCatching {
                YouTubeLookupHelper.findSongThumbnailMatch(cleanTitle, fullArtist)
            }.getOrNull()
            if (ytMatch != null &&
                ytMatch.thumbnailUrl.isNotBlank() &&
                !isGenericCompilationArtwork(ytMatch.thumbnailUrl) &&
                (avoidBrokenArtUrl == null || ytMatch.thumbnailUrl != avoidBrokenArtUrl)
            ) {
                return OfficialArtPatch(
                    artworkUrl = ytMatch.thumbnailUrl,
                    album = null,
                    videoId = ytMatch.videoId
                )
            }
        }

        return null
    }

    suspend fun persistSyncedTrackArtwork(track: Track) = withContext(Dispatchers.IO) {
        val art = track.artworkUrl?.takeIf { it.isNotBlank() && !isGenericCompilationArtwork(it) } ?: return@withContext
        val album = track.album.takeIf { it.isNotBlank() && !isJunkCompilationAlbum(it) }.orEmpty()
        runCatching { dao.updateFavoriteArtwork(track.id, art, album) }
        runCatching { dao.updateHistoryArtwork(track.id, art, album) }
        runCatching { dao.updatePlaylistTrackArtwork(track.id, art, album) }
        runCatching { dao.updateDownloadArtwork(track.id, art, album) }
    }

    suspend fun repairPersistedBadArtwork() = withContext(Dispatchers.IO) {
        val playlistTracks = dao.observeAllPlaylistTracks().firstOrNull().orEmpty().map { it.toDomain() }
        val persisted = (
            favoritesFlow.firstOrNull().orEmpty() +
                recentHistoryFlow.firstOrNull().orEmpty() +
                downloadsFlow.firstOrNull().orEmpty() +
                playlistTracks
            ).distinctBy { it.id }

        val duplicateArt = findDuplicateArtworkUrls(persisted)
        val targets = persisted.filter {
            trackNeedsArtworkVerification(it, duplicateArt) || !isAuthoritativeMusicArtworkUrl(it.artworkUrl)
        }.take(30)

        if (targets.isEmpty()) return@withContext
        val repaired = syncTracksArtworkWithYouTube(targets, extraDuplicateArtUrls = duplicateArt, maxItems = 30)
        repaired.forEachIndexed { idx, updated ->
            val orig = targets[idx]
            val newArt = updated.artworkUrl
            if (!newArt.isNullOrBlank() && newArt != orig.artworkUrl && !isGenericCompilationArtwork(newArt)) {
                val newAlbum = updated.album.takeIf { it.isNotBlank() && !isJunkCompilationAlbum(it) }.orEmpty()
                runCatching { dao.updateFavoriteArtwork(updated.id, newArt, newAlbum) }
                runCatching { dao.updateHistoryArtwork(updated.id, newArt, newAlbum) }
                runCatching { dao.updatePlaylistTrackArtwork(updated.id, newArt, newAlbum) }
                runCatching { dao.updateDownloadArtwork(updated.id, newArt, newAlbum) }
            }
        }
    }
}
