package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ai.TinyFishAiService
import com.example.data.local.AmusicSettings
import com.example.data.local.PreferencesRepository
import com.example.data.remote.JioSaavnHelper
import com.example.data.remote.NetworkModule
import com.example.data.remote.SpotifyPkceChallenge
import com.example.data.remote.SpotifySyncHelper
import com.example.data.repository.MusicRepository
import com.example.model.AccentPalette
import com.example.model.ActiveUpdateBanner
import com.example.model.AlbumCollection
import com.example.model.AppThemeMode
import com.example.model.AppUpdateConfig
import com.example.model.AudioFormatDiagnostics
import com.example.model.AudioQualityTier
import com.example.model.CatalogProvider
import com.example.model.CuratedBollywoodPlaylist
import com.example.model.EqualizerPreset
import com.example.model.HdAudioConfig
import com.example.model.ListenTogetherRoom
import com.example.model.LyricsResult
import com.example.model.MoodReadingResult
import com.example.model.PlayerContentMode
import com.example.model.PlayerStyle
import com.example.model.Playlist
import com.example.model.RepeatModeOption
import com.example.model.SavedPlaybackSession
import com.example.model.SleepTimerOption
import com.example.model.SongDnaResult
import com.example.model.SpotifySyncProfile
import com.example.model.Track
import com.example.model.WrappedStats
import com.example.model.deduplicateTracksBySongKey
import com.example.model.isAuthoritativeMusicArtworkUrl
import com.example.model.isGenericCompilationArtwork
import com.example.model.isJunkCompilationAlbum
import com.example.model.normalizeSongKey
import com.example.model.normalizeTrackKey
import com.example.model.sortTracksNewestFirst
import com.example.player.PlaybackController
import com.example.player.PlayerUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

sealed interface FeedUiState {
    data object Loading : FeedUiState
    data class Success(val tracks: List<Track>) : FeedUiState
    data class Error(val message: String) : FeedUiState
}

data class LyricsUiState(
    val isLoading: Boolean = false,
    val result: LyricsResult? = null,
    val error: String? = null
)

sealed interface MoodUiState {
    data object Idle : MoodUiState
    data object Loading : MoodUiState
    data class Success(val result: MoodReadingResult) : MoodUiState
    data class Error(val message: String) : MoodUiState
}

sealed interface SongDnaUiState {
    data object Idle : SongDnaUiState
    data object Loading : SongDnaUiState
    data class Success(val result: SongDnaResult, val similarTracks: List<Track>) : SongDnaUiState
    data class Error(val message: String) : SongDnaUiState
}

sealed interface LyricsTranslationUiState {
    data object Idle : LyricsTranslationUiState
    data object Loading : LyricsTranslationUiState
    data class Streaming(val text: String, val targetLanguage: String) : LyricsTranslationUiState
    data class Success(val text: String, val targetLanguage: String) : LyricsTranslationUiState
    data class Error(val message: String) : LyricsTranslationUiState
}

class AmusicViewModel(
    private val repository: MusicRepository,
    private val preferences: PreferencesRepository,
    val playbackController: PlaybackController,
    private val aiService: TinyFishAiService
) : ViewModel() {

    val moodChips = listOf(
        "All",
        "Podcasts",
        "Haryanvi",
        "Bhojpuri",
        "Punjabi",
        "Bollywood",
        "Romance",
        "Party Dhamaka",
        "90s Nostalgia",
        "Desi Hip Hop",
        "Bhakti & Sufi",
        "Gym Pump",
        "Sad & Soulful",
        "Indie Acoustic"
    )

    val settings: StateFlow<AmusicSettings> = preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AmusicSettings())

    val recentSearches: StateFlow<List<String>> = preferences.recentSearchesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playerState: StateFlow<PlayerUiState> = playbackController.state
    val playbackPositionMs: StateFlow<Long> = playbackController.positionMs
    val activeEqualizerPreset: StateFlow<EqualizerPreset> = playbackController.activeEqualizerPreset
    val hdAudioConfig: StateFlow<HdAudioConfig> = playbackController.hdAudioConfig
    val audioDiagnostics: StateFlow<AudioFormatDiagnostics> = playbackController.audioDiagnostics

    val adminUpdateConfig: StateFlow<AppUpdateConfig> = preferences.updateConfigFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppUpdateConfig())

    private val _remoteUpdateBanner = MutableStateFlow<ActiveUpdateBanner?>(null)
    private val _updateDismissed = MutableStateFlow(false)

    val activeUpdateBanner: StateFlow<ActiveUpdateBanner?> = combine(
        adminUpdateConfig,
        _remoteUpdateBanner,
        _updateDismissed
    ) { adminConfig, remoteBanner, dismissed ->
        if (dismissed) {
            null
        } else if (!adminConfig.isUpdateActive && remoteBanner == null) {
            null
        } else if (remoteBanner != null) {
            remoteBanner
        } else if (adminConfig.isUpdateActive) {
            val cleanWebsite = adminConfig.websiteUrl.trim()
                .ifBlank { "https://arythm-ar.vercel.app" }
                .let { if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it" }
            ActiveUpdateBanner(
                versionCode = adminConfig.versionCode,
                versionName = adminConfig.versionName.trim().ifBlank { "2.0" },
                title = adminConfig.title.trim().ifBlank { "New Arythm Update Available" },
                message = adminConfig.message.trim().ifBlank {
                    "Tap Update below to visit the official Arythm website."
                },
                updateUrl = cleanWebsite,
                sourceLabel = "New Version"
            )
        } else {
            null
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val favoriteIds: StateFlow<Set<String>> = repository.favoriteIdsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val downloadedIds: StateFlow<Set<String>> = repository.downloadedIdsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val customFlashCardTracks: StateFlow<List<Track>> = combine(
        preferences.customFlashCardTracksFlow,
        favoriteIds,
        downloadedIds
    ) { tracks, favs, dls ->
        tracks.map { it.copy(isFavorite = it.id in favs, isDownloaded = it.id in dls) }
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedSingers: StateFlow<List<String>> = preferences.selectedSingersFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, listOf("Kaka", "Zain Zohaib", "Arijit Singh", "Karan Aujla", "Lakisha Rani"))

    private val _rawSimilarShelves = MutableStateFlow<List<com.example.model.SimilarShelf>>(emptyList())
    val similarShelves: StateFlow<List<com.example.model.SimilarShelf>> = combine(
        _rawSimilarShelves,
        favoriteIds,
        downloadedIds
    ) { shelves, favs, dls ->
        shelves.map { shelf ->
            shelf.copy(
                tracks = shelf.tracks.map { it.copy(isFavorite = it.id in favs, isDownloaded = it.id in dls) }
            )
        }
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _rawPersonalizedSongs = MutableStateFlow<List<Track>>(emptyList())
    val personalizedSongs: StateFlow<List<Track>> = combine(
        _rawPersonalizedSongs,
        favoriteIds,
        downloadedIds
    ) { tracks, favs, dls ->
        tracks.map { it.copy(isFavorite = it.id in favs, isDownloaded = it.id in dls) }
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _rawPersonalizedAlbums = MutableStateFlow<List<AlbumCollection>>(emptyList())
    val personalizedAlbums: StateFlow<List<AlbumCollection>> = combine(
        _rawPersonalizedAlbums,
        favoriteIds,
        downloadedIds
    ) { albums, favs, dls ->
        albums.map { album ->
            album.copy(
                tracks = album.tracks.map { it.copy(isFavorite = it.id in favs, isDownloaded = it.id in dls) }
            )
        }
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isSyncingAlbums = MutableStateFlow(false)
    val isSyncingAlbums: StateFlow<Boolean> = _isSyncingAlbums.asStateFlow()

    val spotifyProfile: StateFlow<SpotifySyncProfile> = preferences.spotifyProfileFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, SpotifySyncProfile())

    private val _isSyncingSpotify = MutableStateFlow(false)
    val isSyncingSpotify: StateFlow<Boolean> = _isSyncingSpotify.asStateFlow()

    private var pendingSpotifyPkce: SpotifyPkceChallenge? = null
    private var pendingSpotifyClientId: String = ""

    private val _personalizedSubtitle = MutableStateFlow("FreeModel AI · Personalized mixes & albums as you listen")
    val personalizedSubtitle: StateFlow<String> = _personalizedSubtitle.asStateFlow()

    private val _autoTasteBadge = MutableStateFlow("Your AI Mix")
    val autoTasteBadge: StateFlow<String> = _autoTasteBadge.asStateFlow()

    val favorites: StateFlow<List<Track>> = repository.favoritesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloads: StateFlow<List<Track>> = repository.downloadsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val localTracks: StateFlow<List<Track>> = repository.localTracksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentHistory: StateFlow<List<Track>> = repository.recentHistoryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedAlbums: StateFlow<List<AlbumCollection>> = combine(
        preferences.savedAlbumsFlow,
        favoriteIds,
        downloadedIds
    ) { albums, favs, dls ->
        albums.map { album ->
            album.copy(
                tracks = album.tracks.map { it.copy(isFavorite = it.id in favs, isDownloaded = it.id in dls) }
            )
        }
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val libraryAlbums: StateFlow<List<AlbumCollection>> = combine(
        savedAlbums,
        personalizedAlbums,
        favorites,
        downloads,
        recentHistory
    ) { saved, personalized, favs, dls, history ->
        val favIdSet = favs.map { it.id }.toSet()
        val dlIdSet = dls.map { it.id }.toSet()
        val userTrackGroups = (favs + dls + history)
            .distinctBy { it.id }
            .filter { it.album.isNotBlank() && !it.album.equals("Bollywood", ignoreCase = true) }
            .groupBy { it.album.trim() }
            .entries
            .sortedByDescending { it.value.size }
            .take(18)
            .map { (albumTitle, rawTracks) ->
                val tracks = rawTracks.map {
                    it.copy(isFavorite = it.id in favIdSet, isDownloaded = it.id in dlIdSet)
                }
                val lead = tracks.first()
                AlbumCollection(
                    id = "lib_album_${albumTitle.lowercase().replace(Regex("[^a-z0-9]"), "_")}",
                    title = albumTitle,
                    artist = lead.artist.split(",").firstOrNull()?.trim().orEmpty().ifBlank { "Various Artists" },
                    artworkUrl = tracks.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl,
                    subtitle = if (tracks.size > 1) "${tracks.size} songs · Album" else "Single · Album",
                    tracks = tracks,
                    browseId = null,
                    sourceLabel = "Arythm Library"
                )
            }

        val enrichedPersonalized = personalized.map { album ->
            album.copy(
                tracks = album.tracks.map {
                    it.copy(isFavorite = it.id in favIdSet, isDownloaded = it.id in dlIdSet)
                }
            )
        }

        (saved + enrichedPersonalized + userTrackGroups)
            .distinctBy { it.title.trim().lowercase() }
            .take(36)
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<Playlist>> = repository.playlistsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val wrappedStats: StateFlow<WrappedStats> = repository.wrappedStatsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), WrappedStats())

    private val _selectedMood = MutableStateFlow("All")
    val selectedMood: StateFlow<String> = _selectedMood.asStateFlow()

    private val _rawMoodFeed = MutableStateFlow<FeedUiState>(FeedUiState.Loading)
    val moodFeed: StateFlow<FeedUiState> = combine(
        _rawMoodFeed,
        favoriteIds,
        downloadedIds
    ) { feed, favs, dls ->
        when (feed) {
            is FeedUiState.Success -> FeedUiState.Success(
                feed.tracks.map { it.copy(isFavorite = it.id in favs, isDownloaded = it.id in dls) }
            )
            else -> feed
        }
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FeedUiState.Loading)

    private val _rawNewReleases = MutableStateFlow<List<Track>>(emptyList())
    val newReleases: StateFlow<List<Track>> = combine(
        _rawNewReleases,
        favoriteIds,
        downloadedIds
    ) { tracks, favs, dls ->
        tracks.map { it.copy(isFavorite = it.id in favs, isDownloaded = it.id in dls) }
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _rawTrendingSongs = MutableStateFlow<List<Track>>(emptyList())
    val trendingSongs: StateFlow<List<Track>> = combine(
        _rawTrendingSongs,
        favoriteIds,
        downloadedIds
    ) { tracks, favs, dls ->
        tracks.map { it.copy(isFavorite = it.id in favs, isDownloaded = it.id in dls) }
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _curatedPlaylists = MutableStateFlow<List<CuratedBollywoodPlaylist>>(
        repository.getCuratedBollywoodSeeds()
    )
    val curatedPlaylists: StateFlow<List<CuratedBollywoodPlaylist>> = combine(
        _curatedPlaylists,
        favoriteIds,
        downloadedIds
    ) { playlists, favs, dls ->
        playlists.map { pl ->
            pl.copy(
                tracks = pl.tracks.map { it.copy(isFavorite = it.id in favs, isDownloaded = it.id in dls) }
            )
        }
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), repository.getCuratedBollywoodSeeds())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _rawSearchState = MutableStateFlow<FeedUiState>(FeedUiState.Success(emptyList()))
    val searchFeed: StateFlow<FeedUiState> = combine(
        _rawSearchState,
        favoriteIds,
        downloadedIds
    ) { feed, favs, dls ->
        when (feed) {
            is FeedUiState.Success -> FeedUiState.Success(
                feed.tracks.map { it.copy(isFavorite = it.id in favs, isDownloaded = it.id in dls) }
            )
            else -> feed
        }
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FeedUiState.Success(emptyList()))

    private val _rawSearchAlbums = MutableStateFlow<List<AlbumCollection>>(emptyList())
    val searchAlbums: StateFlow<List<AlbumCollection>> = combine(
        _rawSearchAlbums,
        favoriteIds,
        downloadedIds
    ) { albums, favs, dls ->
        albums.map { alb ->
            alb.copy(
                tracks = alb.tracks.map { it.copy(isFavorite = it.id in favs, isDownloaded = it.id in dls) }
            )
        }
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _rawSelectedAlbum = MutableStateFlow<AlbumCollection?>(null)
    private val _isLoadingAlbumTracks = MutableStateFlow(false)
    val isLoadingAlbumTracks: StateFlow<Boolean> = _isLoadingAlbumTracks.asStateFlow()

    val activeAlbumDetail: StateFlow<AlbumCollection?> = combine(
        _rawSelectedAlbum,
        favoriteIds,
        downloadedIds
    ) { album, favs, dls ->
        album?.copy(
            tracks = album.tracks.map { it.copy(isFavorite = it.id in favs, isDownloaded = it.id in dls) }
        )
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _lyricsState = MutableStateFlow(LyricsUiState())
    val lyricsState: StateFlow<LyricsUiState> = _lyricsState.asStateFlow()

    private val _moodUiState = MutableStateFlow<MoodUiState>(MoodUiState.Idle)
    val moodUiState: StateFlow<MoodUiState> = _moodUiState.asStateFlow()

    private val _rawSongDnaState = MutableStateFlow<SongDnaUiState>(SongDnaUiState.Idle)
    val songDnaState: StateFlow<SongDnaUiState> = combine(
        _rawSongDnaState,
        favoriteIds,
        downloadedIds
    ) { state, favs, dls ->
        when (state) {
            is SongDnaUiState.Success -> state.copy(
                similarTracks = state.similarTracks.map {
                    it.copy(isFavorite = it.id in favs, isDownloaded = it.id in dls)
                }
            )
            else -> state
        }
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SongDnaUiState.Idle)

    private val _translationState = MutableStateFlow<LyricsTranslationUiState>(LyricsTranslationUiState.Idle)
    val translationState: StateFlow<LyricsTranslationUiState> = _translationState.asStateFlow()

    private val _listenTogetherRoom = MutableStateFlow(ListenTogetherRoom())
    val listenTogetherRoom: StateFlow<ListenTogetherRoom> = _listenTogetherRoom.asStateFlow()

    private val _downloadingTrackIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadingTrackIds: StateFlow<Set<String>> = _downloadingTrackIds.asStateFlow()

    private val _isGeneratingVoiceQueue = MutableStateFlow(false)
    val isGeneratingVoiceQueue: StateFlow<Boolean> = _isGeneratingVoiceQueue.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _homeRefreshNonce = MutableStateFlow(0)

    private var searchJob: Job? = null
    private var moodFeedJob: Job? = null
    private var translationJob: Job? = null
    private var flowSparkJob: Job? = null
    private var albumLoadJob: Job? = null
    private var searchAutoQueueJob: Job? = null
    private var voiceQueueJob: Job? = null
    private var trackArtworkVerifyJob: Job? = null
    private var songDnaJob: Job? = null
    private var lastLyricsTrackId: String? = null
    private var lastFlowSparkedTrackId: String? = null

    init {
        loadHomeDiscovery()
        checkRemoteUpdate()

        playbackController.onRepeatModePersisted = { mode ->
            viewModelScope.launch {
                preferences.setRepeatMode(mode)
            }
        }

        playbackController.aiAutoQueueProvider = { seedTrack, currentQueue, vibeLabel ->
            val recent = recentHistory.value
            val excludedIds = (currentQueue.map { it.id } + recent.take(25).map { it.id } + seedTrack.id).toSet()
            val excludedKeys = (currentQueue + recent.take(25) + seedTrack)
                .map { normalizeTrackKey(it) }
                .filter { it.isNotEmpty() }
                .toSet()
            val excludedTitles = (currentQueue.map { it.title } + recent.take(25).map { it.title } + seedTrack.title).distinct()

            val queries = if (vibeLabel.isNotBlank() && !vibeLabel.equals("Auto Match", ignoreCase = true)) {
                aiService.generateFlowQueries(
                    seedTrack = seedTrack,
                    vibeTag = vibeLabel,
                    recentTracks = recent,
                    excludeTitles = excludedTitles
                )
            } else {
                aiService.generateRadioQueries(
                    seedTrack = seedTrack,
                    recentTracks = recent,
                    excludeTitles = excludedTitles,
                    vibeTag = vibeLabel
                )
            }

            val (aiTracks, relatedTracks) = coroutineScope {
                val aiDeferred = async {
                    if (queries.isNotEmpty()) {
                        runCatching {
                            repository.fetchTracksForQueries(
                                queries = queries.take(25),
                                excludeIds = excludedIds,
                                excludeKeys = excludedKeys,
                                excludeTitles = excludedTitles
                            )
                        }.getOrDefault(emptyList())
                    } else {
                        emptyList()
                    }
                }
                val relatedDeferred = async {
                    runCatching {
                        repository.fetchRelatedTracks(
                            seedTrack = seedTrack,
                            excludeIds = excludedIds,
                            limit = 24,
                            extraQueries = queries.take(5),
                            excludeTitles = excludedTitles
                        )
                    }.getOrDefault(emptyList())
                }
                aiDeferred.await() to relatedDeferred.await()
            }

            val combined = deduplicateTracksBySongKey(
                tracks = aiTracks + relatedTracks,
                extraExcludedIds = excludedIds,
                extraExcludedKeys = excludedKeys,
                extraExcludedTitles = excludedTitles
            )

            val finalQueue = if (combined.size >= 20) {
                combined.take(25)
            } else {
                val backfill = trendingSongs.value.ifEmpty {
                    runCatching { repository.fetchTrendingSongs() }.getOrDefault(emptyList())
                }
                deduplicateTracksBySongKey(
                    tracks = combined + backfill,
                    extraExcludedIds = excludedIds,
                    extraExcludedKeys = excludedKeys,
                    extraExcludedTitles = excludedTitles
                ).take(25)
            }

            if (finalQueue.isNotEmpty()) {
                viewModelScope.launch {
                    val synced = runCatching {
                        repository.syncTracksArtworkWithYouTube(finalQueue, maxItems = 25)
                    }.getOrNull() ?: return@launch
                    if (synced != finalQueue) {
                        playbackController.refreshTracksMetadata(synced)
                    }
                }
            }

            val nextVibe = vibeLabel.takeIf { it.isNotBlank() && !it.equals("Auto Match", ignoreCase = true) }
                ?: _autoTasteBadge.value.takeIf { it.isNotBlank() }
                ?: "AI Auto-Queue"
            nextVibe to finalQueue
        }

        viewModelScope.launch {
            settings.collect { currentSettings ->
                JioSaavnHelper.preferredQualityTier = currentSettings.audioQuality
                playbackController.setAutoSkipOnError(currentSettings.autoSkipOnError)
                playbackController.setAutoCreateQueue(currentSettings.autoCreateQueue)
                playbackController.setRepeatMode(currentSettings.repeatMode)
                playbackController.setSleepFadeOutEnabled(currentSettings.sleepTimerFadeOut)
                playbackController.applyHdAudioConfig(currentSettings.hdAudioConfig)
            }
        }

        viewModelScope.launch {
            settings
                .map { it.playbackSpeed }
                .distinctUntilChanged()
                .collect { speed ->
                    playbackController.setPlaybackParameters(speed)
                }
        }

        viewModelScope.launch {
            playerState
                .map { it.currentTrack }
                .distinctUntilChanged { a, b -> a?.id == b?.id }
                .collect { track ->
                    if (track != null && track.id != lastLyricsTrackId) {
                        lastLyricsTrackId = track.id
                        _translationState.value = LyricsTranslationUiState.Idle
                        fetchLyricsForTrack(track)
                    }
                }
        }
        viewModelScope.launch {
            val currentTrackFlow = playerState
                .map { it.currentTrack }
                .distinctUntilChanged { a, b -> a?.id == b?.id }

            combine(currentTrackFlow, recentHistory, favorites, _homeRefreshNonce, spotifyProfile) { values ->
                @Suppress("UNCHECKED_CAST")
                listOf(
                    values[0],
                    values[1],
                    values[2],
                    values[3],
                    values[4]
                )
            }
                .distinctUntilChanged { old, new ->
                    val oldTrack = old[0] as Track?
                    val newTrack = new[0] as Track?
                    @Suppress("UNCHECKED_CAST")
                    val oldHist = (old[1] as List<Track>).take(4).map { it.id }
                    @Suppress("UNCHECKED_CAST")
                    val newHist = (new[1] as List<Track>).take(4).map { it.id }
                    @Suppress("UNCHECKED_CAST")
                    val oldFav = (old[2] as List<Track>).take(4).map { it.id }
                    @Suppress("UNCHECKED_CAST")
                    val newFav = (new[2] as List<Track>).take(4).map { it.id }
                    val oldSpot = old[4] as SpotifySyncProfile
                    val newSpot = new[4] as SpotifySyncProfile
                    oldTrack?.id == newTrack?.id &&
                        oldHist == newHist &&
                        oldFav == newFav &&
                        old[3] == new[3] &&
                        oldSpot.syncedAtMs == newSpot.syncedAtMs &&
                        oldSpot.isConnected == newSpot.isConnected
                }
                .collectLatest { values ->
                    val currentTrack = values[0] as Track?
                    @Suppress("UNCHECKED_CAST")
                    val history = values[1] as List<Track>
                    @Suppress("UNCHECKED_CAST")
                    val favs = values[2] as List<Track>
                    val nonce = values[3] as Int
                    val spotify = values[4] as SpotifySyncProfile
                    delay(450L)
                    val excludeIds = buildSet {
                        currentTrack?.id?.let { add(it) }
                        history.take(10).forEach { add(it.id) }
                    }
                    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                    val rec = runCatching {
                        aiService.suggestSimilarMusicAuto(
                            currentTrack = currentTrack,
                            recentHistory = history,
                            favorites = favs,
                            hourOfDay = hour,
                            refreshSalt = nonce,
                            spotifyArtists = if (spotify.isConnected) spotify.topArtists else emptyList(),
                            spotifyTracks = if (spotify.isConnected) spotify.topTracks else emptyList()
                        )
                    }.getOrNull()

                    if (rec != null) {
                        _personalizedSubtitle.value = rec.subtitle
                        _autoTasteBadge.value = rec.tasteProfileLabel
                        runCatching {
                            repository.fetchPersonalizedFromAiQueries(
                                songQueries = rec.songQueries,
                                albumQueries = rec.albumQueries,
                                excludeIds = excludeIds
                            )
                        }.onSuccess { (songs, albums) ->
                            if (songs.isNotEmpty()) {
                                _rawPersonalizedSongs.value = songs
                                viewModelScope.launch {
                                    val synced = runCatching {
                                        repository.syncTracksArtworkWithYouTube(songs, maxItems = 20)
                                    }.getOrNull() ?: return@launch
                                    if (synced != songs && _rawPersonalizedSongs.value == songs) {
                                        _rawPersonalizedSongs.value = synced
                                        playbackController.refreshTracksMetadata(synced)
                                    }
                                }
                            }
                            if (albums.isNotEmpty()) {
                                _rawPersonalizedAlbums.value = albums
                                    .distinctBy { it.title.trim().lowercase() }
                                    .take(18)
                            }
                        }
                    }
                    // Automatic background Studio Album sync triggered by listener taste changes
                    if (!_isSyncingAlbums.value) {
                        syncHomeAlbums(forceRefresh = false, notifyUser = false)
                    }
                }
        }

        viewModelScope.launch {
            var isFirstEmission = true
            combine(selectedSingers, recentHistory, favorites, spotifyProfile) { singers, history, favs, spotify ->
                val historyArtists = (history + favs)
                    .mapNotNull { t ->
                        t.artist.split(",").firstOrNull()?.trim()?.takeIf {
                            it.isNotBlank() &&
                                !it.equals("Bollywood Artist", ignoreCase = true) &&
                                !it.equals("Unknown", ignoreCase = true) &&
                                !it.equals("Unknown Artist", ignoreCase = true) &&
                                !it.equals("Various Artists", ignoreCase = true) &&
                                !it.equals("Local Artist", ignoreCase = true)
                        }
                    }
                    .groupingBy { it }
                    .eachCount()
                    .entries
                    .sortedByDescending { it.value }
                    .map { it.key }
                val spotifySeeds = if (spotify.isConnected) spotify.topArtists else emptyList()
                (historyArtists + spotifySeeds + singers)
                    .distinctBy { it.lowercase() }
                    .take(6)
            }
                .distinctUntilChanged()
                .collectLatest { dynamicSingers ->
                    if (isFirstEmission) {
                        isFirstEmission = false
                        delay(650L)
                    } else {
                        delay(350L)
                    }
                    runCatching {
                        val shelves = repository.fetchSimilarShelves(dynamicSingers)
                        _rawSimilarShelves.value = shelves
                        viewModelScope.launch {
                            val syncedShelves = shelves.map { shelf ->
                                val syncedTracks = runCatching {
                                    repository.syncTracksArtworkWithYouTube(shelf.tracks, maxItems = 10)
                                }.getOrDefault(shelf.tracks)
                                shelf.copy(tracks = syncedTracks)
                            }
                            if (syncedShelves != shelves && _rawSimilarShelves.value == shelves) {
                                _rawSimilarShelves.value = syncedShelves
                            }
                        }
                    }
                }
        }

        viewModelScope.launch {
            delay(2_200L)
            runCatching { repository.repairPersistedBadArtwork() }
            runCatching {
                val activeQueue = playerState.value.queue
                if (activeQueue.isNotEmpty()) {
                    val dupArt = repository.findDuplicateArtworkUrls(activeQueue)
                    val suspicious = activeQueue.filter {
                        repository.trackNeedsArtworkVerification(it, dupArt) || !isAuthoritativeMusicArtworkUrl(it.artworkUrl)
                    }
                    if (suspicious.isNotEmpty()) {
                        val repaired = repository.syncTracksArtworkWithYouTube(
                            tracks = suspicious,
                            extraDuplicateArtUrls = dupArt,
                            maxItems = 24
                        )
                        playbackController.refreshTracksMetadata(repaired)
                        repaired.forEach { repository.persistSyncedTrackArtwork(it) }
                    }
                }
            }
            runCatching {
                val savedCards = preferences.customFlashCardTracksFlow.firstOrNull().orEmpty()
                val dupCardArt = repository.findDuplicateArtworkUrls(savedCards)
                val hasBadCard = savedCards.any { card ->
                    repository.trackNeedsArtworkVerification(card, dupCardArt)
                }
                if (hasBadCard) {
                    val repairedCards = repository.enrichGenericArtworks(
                        tracks = savedCards,
                        extraDuplicateArtUrls = dupCardArt
                    )
                    if (repairedCards != savedCards) {
                        preferences.saveCustomFlashCardTracks(repairedCards)
                    }
                }
            }
        }
    }

    fun toggleSaveAlbum(album: AlbumCollection) {
        viewModelScope.launch {
            val saved = preferences.toggleSaveAlbum(album)
            showMessage(
                if (saved) "Saved album \"${album.title}\" to Your Library"
                else "Removed \"${album.title}\" from Saved Albums"
            )
        }
    }

    fun saveSelectedSingers(singers: List<String>) {
        viewModelScope.launch {
            preferences.saveSelectedSingers(singers)
            showMessage("Updated favorite singers")
        }
    }

    fun checkRemoteUpdate(customUrl: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val remote = NetworkModule.fetchRemoteUpdateManifest(customUrl)
            if (remote != null) {
                _remoteUpdateBanner.value = remote
            }
        }
    }

    fun saveAdminUpdateConfig(config: AppUpdateConfig) {
        viewModelScope.launch {
            preferences.saveUpdateConfig(config)
            val result = withContext(Dispatchers.IO) {
                NetworkModule.publishUpdateToCloud(config)
            }
            result.fold(
                onSuccess = {
                    if (config.isUpdateActive) {
                        _updateDismissed.value = false
                        _remoteUpdateBanner.value = ActiveUpdateBanner(
                            versionCode = config.versionCode,
                            versionName = config.versionName.trim().ifBlank { "2.0" },
                            title = config.title.trim().ifBlank { "New Arythm Update Available" },
                            message = config.message.trim().ifBlank {
                                "Tap Update below to visit the official Arythm website."
                            },
                            updateUrl = config.websiteUrl.trim().ifBlank { "https://arythm-ar.vercel.app" },
                            sourceLabel = "Live Update"
                        )
                        showMessage("Update published & broadcasted to all installed devices!")
                    } else {
                        _remoteUpdateBanner.value = null
                        _updateDismissed.value = true
                        showMessage("Update broadcast turned OFF for all devices")
                    }
                },
                onFailure = { err ->
                    if (config.isUpdateActive) {
                        _updateDismissed.value = false
                        showMessage("Saved locally, but cloud sync failed (${err.localizedMessage ?: "error"}). Check internet.")
                    } else {
                        _remoteUpdateBanner.value = null
                        _updateDismissed.value = true
                        showMessage("Saved locally (Broadcast OFF).")
                    }
                }
            )
        }
    }

    fun previewUpdateCard() {
        _updateDismissed.value = false
    }

    fun dismissUpdateCard() {
        _updateDismissed.value = true
    }

    fun addTrackToFlashCards(track: Track) {
        viewModelScope.launch {
            val current = customFlashCardTracks.value
            if (current.any { it.id == track.id }) {
                showMessage("\"${track.title}\" is already on your Home Cards")
                return@launch
            }
            val updated = (listOf(track) + current).distinctBy { it.id }.take(15)
            preferences.saveCustomFlashCardTracks(updated)
            showMessage("Added \"${track.title}\" to Home Cards")
        }
    }

    fun removeTrackFromFlashCards(trackId: String) {
        viewModelScope.launch {
            val updated = customFlashCardTracks.value.filterNot { it.id == trackId }
            preferences.saveCustomFlashCardTracks(updated)
            showMessage("Removed song from Home Cards")
        }
    }

    fun moveFlashCardTrack(fromIndex: Int, toIndex: Int) {
        val current = customFlashCardTracks.value.toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        val item = current.removeAt(fromIndex)
        current.add(toIndex, item)
        viewModelScope.launch {
            preferences.saveCustomFlashCardTracks(current)
        }
    }

    fun clearCustomFlashCards() {
        viewModelScope.launch {
            preferences.saveCustomFlashCardTracks(emptyList())
            showMessage("Home Cards restored to Trending & New Hits")
        }
    }

    private fun syncHomeAlbums(forceRefresh: Boolean = false, notifyUser: Boolean = false) {
        if (_isSyncingAlbums.value && !forceRefresh) return
        viewModelScope.launch {
            _isSyncingAlbums.value = true
            try {
                val activeTrack = playerState.value.currentTrack
                val spotify = spotifyProfile.value
                val trackSeeds = listOfNotNull(activeTrack) + recentHistory.value + favorites.value
                val historyArtists = (trackSeeds
                    .mapNotNull { t ->
                        t.artist.split(",").firstOrNull()?.trim()?.takeIf {
                            it.isNotBlank() &&
                                !it.equals("Unknown", true) &&
                                !it.equals("Bollywood Artist", true) &&
                                !it.equals("Various Artists", true)
                        }
                    } + if (spotify.isConnected) spotify.topArtists else emptyList())
                    .groupingBy { it }
                    .eachCount()
                    .entries
                    .sortedByDescending { it.value }
                    .map { it.key }
                    .distinctBy { it.lowercase() }
                    .take(5)

                val albumSeeds = (trackSeeds
                    .mapNotNull { t ->
                        t.album.trim().takeIf {
                            it.isNotBlank() && !it.equals("Bollywood", true) && !isJunkCompilationAlbum(it, t.artist)
                        }
                    } + if (spotify.isConnected) spotify.topTracks.take(3) else emptyList())
                    .distinct()
                    .take(5)

                val syncedAlbums = runCatching {
                    repository.syncYouTubeMusicAlbums(
                        seedQueries = albumSeeds,
                        artistSeeds = historyArtists,
                        limit = 16,
                        forceRefresh = forceRefresh
                    )
                }.getOrDefault(emptyList())

                if (syncedAlbums.isNotEmpty()) {
                    _rawPersonalizedAlbums.value = if (albumSeeds.isNotEmpty() || historyArtists.isNotEmpty()) {
                        syncedAlbums
                            .distinctBy { it.title.trim().lowercase() }
                            .take(18)
                    } else {
                        (syncedAlbums + _rawPersonalizedAlbums.value)
                            .distinctBy { it.title.trim().lowercase() }
                            .take(18)
                    }
                    if (notifyUser) {
                        showMessage("Synced ${syncedAlbums.size} studio albums for your taste")
                    }
                } else if (notifyUser) {
                    showMessage("Albums are up to date")
                }
            } finally {
                _isSyncingAlbums.value = false
            }
        }
    }

    fun buildSpotifyAuthUrl(customClientId: String? = null): String? {
        val cleanClientId = customClientId?.trim()?.takeIf { it.isNotBlank() }
            ?: spotifyProfile.value.customClientId.trim().takeIf { it.isNotBlank() }
            ?: SpotifySyncHelper.configuredBuildClientId()
        if (cleanClientId.isBlank()) {
            return null
        }
        val pkce = SpotifySyncHelper.generatePkceChallenge()
        pendingSpotifyPkce = pkce
        pendingSpotifyClientId = cleanClientId
        return SpotifySyncHelper.buildAuthorizeUrl(
            clientId = cleanClientId,
            codeChallenge = pkce.codeChallenge,
            state = pkce.state
        )
    }

    fun handleSpotifyAuthCallback(uri: Uri) {
        if (!uri.scheme.equals("arythm", ignoreCase = true) ||
            !uri.host.equals("spotify-callback", ignoreCase = true)
        ) {
            return
        }
        val error = uri.getQueryParameter("error")
        if (!error.isNullOrBlank()) {
            showMessage("Spotify sign-in cancelled ($error)")
            return
        }
        val code = uri.getQueryParameter("code")?.trim().orEmpty()
        val returnedState = uri.getQueryParameter("state")?.trim().orEmpty()
        val pkce = pendingSpotifyPkce
        val clientId = pendingSpotifyClientId
        if (code.isBlank() || pkce == null || clientId.isBlank()) {
            showMessage("Spotify sign-in session expired. Please tap Sign in with Spotify again.")
            return
        }
        if (returnedState.isNotBlank() && returnedState != pkce.state) {
            showMessage("Spotify authorization state mismatch. Please retry.")
            return
        }
        pendingSpotifyPkce = null
        viewModelScope.launch {
            _isSyncingSpotify.value = true
            try {
                val tokens = SpotifySyncHelper.exchangeCodeForTokens(
                    clientId = clientId,
                    code = code,
                    codeVerifier = pkce.codeVerifier
                ).getOrElse { err ->
                    showMessage(err.localizedMessage ?: "Spotify token exchange failed")
                    return@launch
                }
                val profile = SpotifySyncHelper.fetchUserSpotifyTaste(
                    accessToken = tokens.accessToken,
                    refreshToken = tokens.refreshToken,
                    expiresAtMs = System.currentTimeMillis() + tokens.expiresInSec * 1000L,
                    customClientId = clientId
                ).getOrElse { err ->
                    showMessage(err.localizedMessage ?: "Unable to fetch Spotify listening taste")
                    return@launch
                }
                preferences.saveSpotifyProfile(profile)
                syncHomeAlbums(forceRefresh = true, notifyUser = false)
                showMessage("Connected Spotify (${profile.displayName}) · Synced ${profile.topArtists.size} artists!")
            } finally {
                _isSyncingSpotify.value = false
            }
        }
    }

    fun syncSpotifyPublicUrl(url: String) {
        val clean = url.trim()
        if (clean.isBlank()) {
            showMessage("Paste a Spotify playlist, album, artist, or profile link")
            return
        }
        viewModelScope.launch {
            _isSyncingSpotify.value = true
            try {
                val result = SpotifySyncHelper.syncFromPublicSpotifyUrl(clean)
                result.fold(
                    onSuccess = { profile ->
                        preferences.saveSpotifyProfile(profile)
                        syncHomeAlbums(forceRefresh = true, notifyUser = false)
                        showMessage("Synced Spotify: ${profile.displayName} (${profile.topArtists.size} artists)")
                    },
                    onFailure = { err ->
                        showMessage(err.localizedMessage ?: "Could not sync Spotify link")
                    }
                )
            } finally {
                _isSyncingSpotify.value = false
            }
        }
    }

    fun refreshSpotifySync() {
        val current = spotifyProfile.value
        if (!current.isConnected) return
        viewModelScope.launch {
            _isSyncingSpotify.value = true
            try {
                if (current.connectionMethod == "LINK" && current.sourceUrl.isNotBlank()) {
                    SpotifySyncHelper.syncFromPublicSpotifyUrl(current.sourceUrl).fold(
                        onSuccess = { updated ->
                            preferences.saveSpotifyProfile(updated)
                            syncHomeAlbums(forceRefresh = true, notifyUser = false)
                            showMessage("Refreshed Spotify sync (${updated.topArtists.size} artists)")
                        },
                        onFailure = { err ->
                            showMessage(err.localizedMessage ?: "Spotify refresh failed")
                        }
                    )
                } else if (current.connectionMethod == "OAUTH") {
                    val clientId = current.customClientId.ifBlank { SpotifySyncHelper.configuredBuildClientId() }
                    var activeToken = current.accessToken
                    var activeRefresh = current.refreshToken
                    var activeExpires = current.tokenExpiresAtMs
                    if (System.currentTimeMillis() >= current.tokenExpiresAtMs - 60_000L &&
                        current.refreshToken.isNotBlank() &&
                        clientId.isNotBlank()
                    ) {
                        val refreshed = SpotifySyncHelper.refreshAccessToken(clientId, current.refreshToken).getOrNull()
                        if (refreshed != null) {
                            activeToken = refreshed.accessToken
                            activeRefresh = refreshed.refreshToken
                            activeExpires = System.currentTimeMillis() + refreshed.expiresInSec * 1000L
                        }
                    }
                    if (activeToken.isBlank()) {
                        showMessage("Spotify session expired. Please reconnect.")
                        return@launch
                    }
                    SpotifySyncHelper.fetchUserSpotifyTaste(
                        accessToken = activeToken,
                        refreshToken = activeRefresh,
                        expiresAtMs = activeExpires,
                        customClientId = current.customClientId
                    ).fold(
                        onSuccess = { updated ->
                            preferences.saveSpotifyProfile(updated)
                            syncHomeAlbums(forceRefresh = true, notifyUser = false)
                            showMessage("Refreshed Spotify taste (${updated.topArtists.size} artists)")
                        },
                        onFailure = { err ->
                            showMessage(err.localizedMessage ?: "Spotify refresh failed")
                        }
                    )
                }
            } finally {
                _isSyncingSpotify.value = false
            }
        }
    }

    fun disconnectSpotify() {
        viewModelScope.launch {
            preferences.clearSpotifyProfile()
            _homeRefreshNonce.update { it + 1 }
            showMessage("Disconnected Spotify sync")
        }
    }

    fun refreshHomeDiscovery() {
        repository.bumpDiscoveryGeneration()
        _homeRefreshNonce.update { it + 1 }
        loadHomeDiscovery(_selectedMood.value, forceRefresh = true)
    }

    fun loadHomeDiscovery(mood: String = _selectedMood.value, forceRefresh: Boolean = false) {
        _selectedMood.value = mood
        if (forceRefresh || _rawPersonalizedAlbums.value.isEmpty()) {
            syncHomeAlbums(forceRefresh = forceRefresh, notifyUser = false)
        }
        moodFeedJob?.cancel()
        moodFeedJob = viewModelScope.launch {
            _rawMoodFeed.value = FeedUiState.Loading
            val provider = settings.value.catalogProvider
            repository.fetchTracksForMood(mood, provider, forceRefresh = forceRefresh).fold(
                onSuccess = { list ->
                    if (_selectedMood.value == mood) {
                        _rawMoodFeed.value = FeedUiState.Success(list)
                        viewModelScope.launch {
                            val synced = runCatching {
                                repository.syncTracksArtworkWithYouTube(list, maxItems = 24)
                            }.getOrNull() ?: return@launch
                            if (synced != list && _selectedMood.value == mood) {
                                _rawMoodFeed.value = FeedUiState.Success(synced)
                                playbackController.refreshTracksMetadata(synced)
                            }
                        }
                    }
                },
                onFailure = { err ->
                    if (_selectedMood.value == mood) {
                        _rawMoodFeed.value = FeedUiState.Error(
                            err.message ?: "Unable to load music catalog."
                        )
                    }
                }
            )
        }
        if (forceRefresh || _rawTrendingSongs.value.isEmpty()) {
            viewModelScope.launch {
                val trending = runCatching {
                    repository.fetchTrendingSongs(forceRefresh = forceRefresh)
                }.getOrDefault(emptyList())
                if (trending.isNotEmpty()) {
                    _rawTrendingSongs.value = trending
                    val synced = runCatching {
                        repository.syncTracksArtworkWithYouTube(trending, maxItems = 24)
                    }.getOrNull()
                    if (synced != null && synced != trending) {
                        _rawTrendingSongs.value = synced
                        playbackController.refreshTracksMetadata(synced)
                    }
                }
            }
        }
        if (forceRefresh || _rawNewReleases.value.isEmpty()) {
            viewModelScope.launch {
                if (!forceRefresh) delay(200L)
                val releases = runCatching { repository.fetchBollywoodNewReleases() }.getOrDefault(emptyList())
                if (releases.isNotEmpty()) {
                    _rawNewReleases.value = releases
                    val synced = runCatching {
                        repository.syncTracksArtworkWithYouTube(releases, maxItems = 20)
                    }.getOrNull()
                    if (synced != null && synced != releases) {
                        _rawNewReleases.value = synced
                        playbackController.refreshTracksMetadata(synced)
                    }
                }
            }
        }
        if (_curatedPlaylists.value.all { it.tracks.isEmpty() }) {
            viewModelScope.launch {
                delay(450L)
                val loaded = runCatching { repository.loadCuratedPlaylistsWithArt() }.getOrNull() ?: return@launch
                _curatedPlaylists.update { current ->
                    val byId = current.associateBy { it.id }
                    loaded.map { item ->
                        val existing = byId[item.id]
                        if (existing != null && existing.tracks.isNotEmpty()) existing else item
                    }
                }
            }
        }
    }

    fun ensureCuratedPlaylistLoaded(curatedId: String) {
        val current = _curatedPlaylists.value.firstOrNull { it.id == curatedId } ?: return
        if (current.tracks.isNotEmpty()) return
        viewModelScope.launch {
            val loaded = repository.fetchCuratedPlaylistById(curatedId) ?: return@launch
            _curatedPlaylists.update { list ->
                list.map { if (it.id == curatedId) loaded else it }
            }
        }
    }

    fun selectMoodChip(mood: String) {
        if (mood == _selectedMood.value) return
        loadHomeDiscovery(mood)
    }

    // TinyFish AI: Read listener's mood & build playable mood-tailored mix + official albums
    fun readMoodWithAi(userMoodPrompt: String) {
        viewModelScope.launch {
            _moodUiState.value = MoodUiState.Loading
            try {
                val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                val reading = aiService.readListenerMood(
                    userMoodPrompt = userMoodPrompt,
                    recentTracks = recentHistory.value,
                    hourOfDay = hour
                )
                val albumSeeds = (reading.albumQueries + listOfNotNull(
                    userMoodPrompt.trim().takeIf { it.isNotBlank() }
                )).distinctBy { it.lowercase() }.take(4)

                val (resolvedTracks, resolvedAlbums) = coroutineScope {
                    val tracksDeferred = async { repository.fetchTracksForQueries(reading.searchQueries) }
                    val albumsDeferred = albumSeeds.map { q ->
                        async { runCatching { repository.searchAlbums(q) }.getOrDefault(emptyList()) }
                    }
                    val tracks = tracksDeferred.await()
                    val albums = albumsDeferred.awaitAll()
                        .flatten()
                        .filterNot { isJunkCompilationAlbum(it.title, it.artist) }
                        .distinctBy { it.title.trim().lowercase() }
                        .take(8)
                    tracks to albums
                }
                val favs = favoriteIds.value
                val dls = downloadedIds.value
                val enriched = resolvedTracks.map {
                    it.copy(isFavorite = it.id in favs, isDownloaded = it.id in dls)
                }
                _moodUiState.value = MoodUiState.Success(reading.copy(tracks = enriched, albums = resolvedAlbums))
                launch {
                    val synced = repository.syncTracksArtworkWithYouTube(enriched, maxItems = 18)
                    val cur = _moodUiState.value
                    if (cur is MoodUiState.Success && cur.result.playlistTitle == reading.playlistTitle) {
                        val favIdsNow = favoriteIds.value
                        val dlIdsNow = downloadedIds.value
                        val updated = synced.map { it.copy(isFavorite = it.id in favIdsNow, isDownloaded = it.id in dlIdsNow) }
                        _moodUiState.value = MoodUiState.Success(cur.result.copy(tracks = updated))
                        playbackController.refreshTracksMetadata(updated)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _moodUiState.value = MoodUiState.Error(
                    e.localizedMessage ?: "TinyFish AI could not read your mood right now."
                )
            }
        }
    }

    fun generateAndPlayVoiceAiQueue(spokenOrTypedPrompt: String) {
        val cleanPrompt = spokenOrTypedPrompt.trim()
        if (cleanPrompt.isBlank()) {
            showMessage("Speak what kind of songs you want to hear")
            return
        }
        voiceQueueJob?.cancel()
        searchAutoQueueJob?.cancel()
        voiceQueueJob = viewModelScope.launch {
            _isGeneratingVoiceQueue.value = true
            _moodUiState.value = MoodUiState.Loading
            showMessage("AI is building your queue for \"$cleanPrompt\"…")
            try {
                val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                val plan = aiService.generateAiQueueFromPrompt(
                    userPrompt = cleanPrompt,
                    recentTracks = recentHistory.value,
                    hourOfDay = hour
                )
                val albumSeeds = (plan.albumQueries + listOf(cleanPrompt))
                    .distinctBy { it.lowercase() }
                    .take(4)

                val (resolvedTracks, resolvedAlbums) = coroutineScope {
                    val tracksDeferred = async {
                        repository.fetchTracksForQueries(plan.searchQueries.take(25))
                    }
                    val albumsDeferred = albumSeeds.map { q ->
                        async { runCatching { repository.searchAlbums(q) }.getOrDefault(emptyList()) }
                    }
                    val primaryTracks = tracksDeferred.await()
                    val combinedTracks = if (primaryTracks.size >= 20) {
                        primaryTracks
                    } else {
                        val fallbackSearch = repository.searchTracks(cleanPrompt, settings.value.catalogProvider)
                            .getOrDefault(emptyList())
                        val extraRelated = primaryTracks.firstOrNull()?.let { seed ->
                            runCatching { repository.fetchRelatedTracks(seed, limit = 20) }.getOrDefault(emptyList())
                        }.orEmpty()
                        deduplicateTracksBySongKey(primaryTracks + fallbackSearch + extraRelated)
                    }
                    val wantsRetro = cleanPrompt.contains("90s", true) ||
                        cleanPrompt.contains("old", true) ||
                        cleanPrompt.contains("purana", true) ||
                        cleanPrompt.contains("retro", true)
                    val tracks = (if (wantsRetro) combinedTracks else sortTracksNewestFirst(combinedTracks))
                        .take(25)
                    val albums = albumsDeferred.awaitAll()
                        .flatten()
                        .filterNot { isJunkCompilationAlbum(it.title, it.artist) }
                        .distinctBy { it.title.trim().lowercase() }
                        .take(8)
                    tracks to albums
                }

                val favs = favoriteIds.value
                val dls = downloadedIds.value
                val enriched = resolvedTracks.map {
                    it.copy(isFavorite = it.id in favs, isDownloaded = it.id in dls)
                }

                _moodUiState.value = MoodUiState.Success(
                    plan.copy(tracks = enriched, albums = resolvedAlbums)
                )

                if (enriched.isNotEmpty()) {
                    playbackController.playTrack(
                        track = enriched.first(),
                        queue = enriched,
                        skipInitialAutoAppend = enriched.size >= 20
                    )
                    playbackController.refreshTracksMetadata(enriched)
                    showMessage("Playing ${enriched.size} AI-curated songs · ${plan.playlistTitle}")
                    launch {
                        val synced = repository.syncTracksArtworkWithYouTube(enriched, maxItems = 25)
                        val favIdsNow = favoriteIds.value
                        val dlIdsNow = downloadedIds.value
                        val updated = synced.map { it.copy(isFavorite = it.id in favIdsNow, isDownloaded = it.id in dlIdsNow) }
                        playbackController.refreshTracksMetadata(updated)
                        val cur = _moodUiState.value
                        if (cur is MoodUiState.Success && cur.result.playlistTitle == plan.playlistTitle) {
                            _moodUiState.value = MoodUiState.Success(cur.result.copy(tracks = updated))
                        }
                    }
                } else {
                    showMessage("Could not match playable songs for \"$cleanPrompt\". Try another vibe.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _moodUiState.value = MoodUiState.Error(
                    e.localizedMessage ?: "AI could not generate your queue right now."
                )
                showMessage("AI queue generation failed. Please try again.")
            } finally {
                _isGeneratingVoiceQueue.value = false
            }
        }
    }

    fun saveMoodMixAsPlaylist(result: MoodReadingResult) {
        if (result.tracks.isEmpty()) return
        viewModelScope.launch {
            val id = repository.createPlaylist(result.playlistTitle, result.moodSummary)
            result.tracks.forEach { repository.addTrackToPlaylist(id, it) }
            showMessage("Saved \"${result.playlistTitle}\" to Library")
        }
    }

    // TinyFish AI: Song DNA analysis
    fun loadSongDna(track: Track) {
        songDnaJob?.cancel()
        songDnaJob = viewModelScope.launch {
            _rawSongDnaState.value = SongDnaUiState.Loading
            try {
                val dna = aiService.analyzeSongDna(track)
                val seedKey = normalizeTrackKey(track).ifBlank { normalizeSongKey(track.title) }
                val excludedKeys = if (seedKey.isNotEmpty()) setOf(seedKey) else emptySet()
                val queried = repository.fetchTracksForQueries(
                    queries = dna.similarQueries,
                    excludeIds = setOf(track.id),
                    excludeKeys = excludedKeys,
                    excludeTitles = listOf(track.title)
                )
                val dedupedQueried = deduplicateTracksBySongKey(
                    tracks = queried,
                    extraExcludedIds = setOf(track.id),
                    extraExcludedKeys = excludedKeys,
                    extraExcludedTitles = listOf(track.title)
                )
                val mergedSimilar = if (dedupedQueried.size >= 5) {
                    dedupedQueried.take(10)
                } else {
                    val relatedFallback = repository.fetchRelatedTracks(
                        seedTrack = track,
                        excludeIds = setOf(track.id) + dedupedQueried.map { it.id },
                        limit = 10
                    )
                    deduplicateTracksBySongKey(
                        tracks = dedupedQueried + relatedFallback,
                        extraExcludedIds = setOf(track.id),
                        extraExcludedKeys = excludedKeys,
                        extraExcludedTitles = listOf(track.title)
                    ).take(10)
                }
                _rawSongDnaState.value = SongDnaUiState.Success(dna, mergedSimilar)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _rawSongDnaState.value = SongDnaUiState.Error(
                    e.localizedMessage ?: "Failed to analyze Song DNA."
                )
            }
        }
    }

    fun resetSongDna() {
        songDnaJob?.cancel()
        _rawSongDnaState.value = SongDnaUiState.Idle
    }

    // AI Radio queue from any song (20-25 zero-repeat matched songs)
    fun startAiRadio(seedTrack: Track) {
        viewModelScope.launch {
            playbackController.setFlowState(sparking = true, vibeLabel = "AI Auto-Queue")
            showMessage("Building 20–25 song AI Radio for \"${seedTrack.title}\"…")
            val recent = recentHistory.value
            val excludedIds = (recent.take(25).map { it.id } + seedTrack.id).toSet()
            val excludedKeys = (recent.take(25) + seedTrack)
                .map { normalizeTrackKey(it) }
                .filter { it.isNotEmpty() }
                .toSet()
            val excludedTitles = (recent.take(25).map { it.title } + seedTrack.title).distinct()
            try {
                val queriesDeferred = async {
                    aiService.generateRadioQueries(
                        seedTrack = seedTrack,
                        recentTracks = recent,
                        excludeTitles = excludedTitles,
                        vibeTag = playerState.value.flowVibeLabel
                    )
                }
                val relatedDeferred = async {
                    runCatching {
                        repository.fetchRelatedTracks(
                            seedTrack = seedTrack,
                            excludeIds = excludedIds,
                            limit = 24,
                            excludeTitles = excludedTitles
                        )
                    }.getOrDefault(emptyList())
                }
                val queries = queriesDeferred.await()
                val aiTracks = if (queries.isNotEmpty()) {
                    runCatching {
                        repository.fetchTracksForQueries(
                            queries = queries.take(25),
                            excludeIds = excludedIds,
                            excludeKeys = excludedKeys,
                            excludeTitles = excludedTitles
                        )
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
                val relatedTracks = relatedDeferred.await()

                val combined = deduplicateTracksBySongKey(
                    tracks = aiTracks + relatedTracks,
                    extraExcludedIds = excludedIds,
                    extraExcludedKeys = excludedKeys,
                    extraExcludedTitles = excludedTitles
                )
                val finalTracks = if (combined.size >= 20) {
                    combined.take(24)
                } else {
                    val backfill = trendingSongs.value.ifEmpty {
                        runCatching { repository.fetchTrendingSongs() }.getOrDefault(emptyList())
                    }
                    deduplicateTracksBySongKey(
                        tracks = combined + backfill,
                        extraExcludedIds = excludedIds,
                        extraExcludedKeys = excludedKeys,
                        extraExcludedTitles = excludedTitles
                    ).take(24)
                }

                if (finalTracks.isNotEmpty()) {
                    if (playerState.value.currentTrack?.id == seedTrack.id) {
                        playbackController.replaceUpcomingQueue(finalTracks)
                    } else {
                        playbackController.playTrack(seedTrack, listOf(seedTrack) + finalTracks, skipInitialAutoAppend = true)
                    }
                    showMessage("AI Radio queued ${finalTracks.size} zero-repeat songs")
                } else {
                    showMessage("Could not find radio tracks right now")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val fallback = repository.fetchRelatedTracks(seedTrack, excludeIds = excludedIds, limit = 24)
                if (fallback.isNotEmpty()) {
                    if (playerState.value.currentTrack?.id == seedTrack.id) {
                        playbackController.replaceUpcomingQueue(fallback)
                    } else {
                        playbackController.playTrack(seedTrack, listOf(seedTrack) + fallback, skipInitialAutoAppend = true)
                    }
                    showMessage("Queued ${fallback.size} matching songs")
                } else {
                    showMessage(e.localizedMessage ?: "AI Radio unavailable")
                }
            } finally {
                playbackController.setFlowState(
                    sparking = false,
                    vibeLabel = _autoTasteBadge.value.ifBlank { "AI Auto-Queue" }
                )
            }
        }
    }

    // TinyFish AI: Lyrics Translation & Meaning
    fun translateCurrentLyrics(track: Track, targetLanguage: String) {
        val lyrics = _lyricsState.value.result
        val rawText = lyrics?.plainText
            ?: lyrics?.syncedLines?.joinToString("\n") { it.text }
        if (rawText.isNullOrBlank()) {
            _translationState.value = LyricsTranslationUiState.Error("Load track lyrics first to translate.")
            return
        }
        translationJob?.cancel()
        translationJob = viewModelScope.launch {
            _translationState.value = LyricsTranslationUiState.Loading
            var latest = ""
            try {
                aiService.streamLyricsTranslation(track, rawText, targetLanguage)
                    .collect { partial ->
                        latest = partial
                        _translationState.value = LyricsTranslationUiState.Streaming(partial, targetLanguage)
                    }
                _translationState.value = LyricsTranslationUiState.Success(latest, targetLanguage)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _translationState.value = LyricsTranslationUiState.Error(
                    e.localizedMessage ?: "Lyrics translation failed."
                )
            }
        }
    }

    fun clearTranslation() {
        translationJob?.cancel()
        _translationState.value = LyricsTranslationUiState.Idle
    }

    // Listen Together Room controls
    fun createListenTogetherRoom(username: String) {
        val cleanName = username.trim().ifBlank { "AyushListener" }
        val code = "ARY-${(1000..9999).random()}"
        _listenTogetherRoom.value = ListenTogetherRoom(
            roomCode = code,
            username = cleanName,
            isHost = true,
            isConnected = true,
            participants = listOf("$cleanName (Host)")
        )
        showMessage("Created Listen Together room $code")
    }

    fun joinListenTogetherRoom(username: String, roomCode: String) {
        val cleanName = username.trim().ifBlank { "Guest" }
        val cleanCode = roomCode.trim().uppercase()
        if (cleanCode.isBlank()) return
        _listenTogetherRoom.value = ListenTogetherRoom(
            roomCode = cleanCode,
            username = cleanName,
            isHost = false,
            isConnected = true,
            participants = listOf("Host", "$cleanName (You)")
        )
        showMessage("Joined room $cleanCode")
    }

    fun disconnectListenTogetherRoom() {
        _listenTogetherRoom.value = ListenTogetherRoom()
        showMessage("Disconnected from Listen Together")
    }

    fun saveCuratedPlaylist(curated: CuratedBollywoodPlaylist) {
        viewModelScope.launch {
            repository.saveCuratedPlaylistToLibrary(curated)
            showMessage("Saved \"${curated.title}\" to Your Library")
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        if (query.isBlank()) {
            _rawSearchState.value = FeedUiState.Success(emptyList())
            _rawSearchAlbums.value = emptyList()
            return
        }
        searchJob = viewModelScope.launch {
            delay(280L)
            executeSearch(query)
        }
    }

    fun submitSearch(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        if (query.isBlank()) return
        searchJob = viewModelScope.launch {
            preferences.addRecentSearch(query)
            executeSearch(query)
        }
    }

    private suspend fun executeSearch(query: String) {
        _rawSearchState.value = FeedUiState.Loading
        val (result, albums) = coroutineScope {
            val tracksDeferred = async { repository.searchTracks(query, settings.value.catalogProvider) }
            val albumsDeferred = async { runCatching { repository.searchAlbums(query) }.getOrDefault(emptyList()) }
            tracksDeferred.await() to albumsDeferred.await()
        }
        _rawSearchAlbums.value = albums
        result.fold(
            onSuccess = { tracks ->
                _rawSearchState.value = FeedUiState.Success(tracks)
                // Background artwork sync via YouTube Music / YouTube across visible search results
                val duplicateArt = repository.findDuplicateArtworkUrls(tracks)
                val toSync = tracks.filter {
                    repository.trackNeedsArtworkVerification(it, duplicateArt) || !isAuthoritativeMusicArtworkUrl(it.artworkUrl)
                }
                if (toSync.isNotEmpty()) {
                    viewModelScope.launch {
                        val targetSlice = toSync.take(30)
                        val polished = runCatching {
                            repository.syncTracksArtworkWithYouTube(
                                tracks = targetSlice,
                                extraDuplicateArtUrls = duplicateArt,
                                maxItems = 30
                            )
                        }.getOrNull() ?: return@launch
                        val polishedById = polished.associateBy { it.id }
                        val merged = tracks.map { polishedById[it.id] ?: it }
                        if (_searchQuery.value.trim() == query.trim() && merged != tracks) {
                            _rawSearchState.value = FeedUiState.Success(merged)
                            playbackController.refreshTracksMetadata(polished)
                        }
                    }
                }
            },
            onFailure = { err ->
                _rawSearchState.value = FeedUiState.Error(
                    err.message ?: "Search failed. Check your connection."
                )
            }
        )
    }

    fun clearRecentSearches() {
        viewModelScope.launch { preferences.clearRecentSearches() }
    }

    fun openAlbum(album: AlbumCollection) {
        albumLoadJob?.cancel()
        _rawSelectedAlbum.value = album
        if (album.tracks.isNotEmpty() && album.tracks.all { it.streamUrl.isNotBlank() }) {
            _isLoadingAlbumTracks.value = false
            return
        }
        _isLoadingAlbumTracks.value = true
        albumLoadJob = viewModelScope.launch {
            try {
                val hydrated = repository.fetchAlbumTracks(album)
                if (_rawSelectedAlbum.value?.id == album.id) {
                    _rawSelectedAlbum.value = hydrated
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep lightweight metadata visible even if fetch fails
            } finally {
                if (_rawSelectedAlbum.value?.id == album.id) {
                    _isLoadingAlbumTracks.value = false
                }
            }
        }
    }

    fun dismissAlbum() {
        albumLoadJob?.cancel()
        _rawSelectedAlbum.value = null
        _isLoadingAlbumTracks.value = false
    }

    fun playFromSearch(track: Track, searchTracks: List<Track> = emptyList()) {
        if (playerState.value.contentMode == PlayerContentMode.VIDEO) {
            playbackController.setContentMode(PlayerContentMode.SONG)
        }
        val extraDupArt = repository.findDuplicateArtworkUrls(searchTracks)
        if (!settings.value.autoCreateQueue) {
            searchAutoQueueJob?.cancel()
            val cleanQueue = deduplicateTracksBySongKey(
                tracks = searchTracks.ifEmpty { listOf(track) },
                preferredFirst = null
            ).let { list -> if (list.any { it.id == track.id }) list else listOf(track) + list }
            playbackController.playTrack(track, cleanQueue)
            verifyTrackArtworkIfNeeded(track, extraDupArt)
            return
        }
        launchAutoSimilarQueue(track, extraDupArt)
    }

    fun playTrack(
        track: Track,
        queue: List<Track> = listOf(track),
        preserveExplicitQueue: Boolean = false
    ) {
        if (playerState.value.contentMode == PlayerContentMode.VIDEO) {
            playbackController.setContentMode(PlayerContentMode.SONG)
        }
        val extraDupArt = repository.findDuplicateArtworkUrls(queue)
        if (settings.value.autoCreateQueue && !preserveExplicitQueue) {
            launchAutoSimilarQueue(track, extraDupArt)
            return
        }
        searchAutoQueueJob?.cancel()
        val deduped = deduplicateTracksBySongKey(queue)
        val finalQueue = if (deduped.any { it.id == track.id }) deduped else listOf(track) + deduped
        playbackController.playTrack(track, finalQueue)
        verifyTrackArtworkIfNeeded(track, extraDupArt)
    }

    private fun verifyTrackArtworkIfNeeded(
        track: Track,
        extraDuplicateArtUrls: Set<String> = emptySet()
    ) {
        val needsSync = !isAuthoritativeMusicArtworkUrl(track.artworkUrl) ||
            repository.trackNeedsArtworkVerification(track, extraDuplicateArtUrls)
        if (!needsSync) return
        trackArtworkVerifyJob?.cancel()
        trackArtworkVerifyJob = viewModelScope.launch {
            val repaired = runCatching {
                repository.syncTracksArtworkWithYouTube(
                    tracks = listOf(track),
                    extraDuplicateArtUrls = extraDuplicateArtUrls,
                    maxItems = 1
                ).firstOrNull()
            }.getOrNull() ?: return@launch
            if (repaired.artworkUrl != track.artworkUrl || repaired.album != track.album || repaired.youtubeVideoId != track.youtubeVideoId) {
                playbackController.refreshTracksMetadata(listOf(repaired))
                repository.persistSyncedTrackArtwork(repaired)
            }
        }
    }

    private fun launchAutoSimilarQueue(
        track: Track,
        extraDuplicateArtUrls: Set<String> = emptySet()
    ) {
        searchAutoQueueJob?.cancel()
        playbackController.playTrack(track, listOf(track), skipInitialAutoAppend = true)
        verifyTrackArtworkIfNeeded(track, extraDuplicateArtUrls)
        searchAutoQueueJob = viewModelScope.launch {
            val activeVibe = playerState.value.flowVibeLabel.ifBlank { "Auto Match" }
            playbackController.setFlowState(sparking = true, vibeLabel = activeVibe)
            try {
                val recent = recentHistory.value
                val excludedIds = (recent.take(25).map { it.id } + track.id).toSet()
                val excludedKeys = (recent.take(25) + track)
                    .map { normalizeTrackKey(it) }
                    .filter { it.isNotEmpty() }
                    .toSet()
                val excludedTitles = (recent.take(25).map { it.title } + track.title).distinct()

                val queriesDeferred = async {
                    runCatching {
                        aiService.generateRadioQueries(
                            seedTrack = track,
                            recentTracks = recent,
                            excludeTitles = excludedTitles,
                            vibeTag = activeVibe
                        )
                    }.getOrDefault(emptyList())
                }
                val relatedDeferred = async {
                    runCatching {
                        repository.fetchRelatedTracks(
                            seedTrack = track,
                            excludeIds = excludedIds,
                            limit = 24,
                            excludeTitles = excludedTitles
                        )
                    }.getOrDefault(emptyList())
                }

                val aiQueries = queriesDeferred.await()
                val aiTracks = if (aiQueries.isNotEmpty()) {
                    runCatching {
                        repository.fetchTracksForQueries(
                            queries = aiQueries.take(25),
                            excludeIds = excludedIds,
                            excludeKeys = excludedKeys,
                            excludeTitles = excludedTitles
                        )
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
                val relatedTracks = relatedDeferred.await()

                val mergedQueue = deduplicateTracksBySongKey(
                    tracks = aiTracks + relatedTracks,
                    extraExcludedIds = excludedIds,
                    extraExcludedKeys = excludedKeys,
                    extraExcludedTitles = excludedTitles
                )

                val similarQueue = if (mergedQueue.size >= 20) {
                    mergedQueue.take(24)
                } else {
                    val backfill = trendingSongs.value.ifEmpty {
                        runCatching { repository.fetchTrendingSongs() }.getOrDefault(emptyList())
                    }
                    deduplicateTracksBySongKey(
                        tracks = mergedQueue + backfill,
                        extraExcludedIds = excludedIds,
                        extraExcludedKeys = excludedKeys,
                        extraExcludedTitles = excludedTitles
                    ).take(24)
                }

                if (similarQueue.isNotEmpty() && playerState.value.currentTrack?.id == track.id) {
                    playbackController.replaceUpcomingQueue(similarQueue)
                    val syncedQueue = runCatching {
                        repository.syncTracksArtworkWithYouTube(similarQueue, maxItems = 24)
                    }.getOrNull()
                    if (syncedQueue != null && syncedQueue != similarQueue && playerState.value.currentTrack?.id == track.id) {
                        playbackController.refreshTracksMetadata(syncedQueue)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                val fallback = runCatching {
                    repository.fetchRelatedTracks(track, excludeIds = setOf(track.id), limit = 24)
                }.getOrDefault(emptyList())
                if (fallback.isNotEmpty() && playerState.value.currentTrack?.id == track.id) {
                    playbackController.replaceUpcomingQueue(fallback)
                }
            } finally {
                val nextLabel = if (activeVibe.equals("Auto Match", ignoreCase = true)) {
                    _autoTasteBadge.value.takeIf { it.isNotBlank() } ?: "Auto Match"
                } else {
                    activeVibe
                }
                playbackController.setFlowState(sparking = false, vibeLabel = nextLabel)
            }
        }
    }

    fun shufflePlayAll(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val unique = deduplicateTracksBySongKey(tracks)
        val shuffled = unique.shuffled()
        playbackController.playTrack(shuffled.first(), shuffled)
    }

    fun addToQueue(track: Track) {
        playbackController.addToQueue(track)
        showMessage("Added \"${track.title}\" to queue")
    }

    fun playNext(track: Track) {
        playbackController.playNextInQueue(track)
        showMessage("Playing \"${track.title}\" next")
    }

    fun setPlayerContentMode(mode: PlayerContentMode) {
        playbackController.setContentMode(mode)
        if (mode == PlayerContentMode.MUSIC_FLOW) {
            val snapshot = playerState.value
            val current = snapshot.currentTrack
            if (current != null) {
                if (!snapshot.isPlaying && !snapshot.isBuffering) {
                    playbackController.togglePlayPause()
                }
                val remaining = (snapshot.queue.size - 1 - snapshot.currentIndex).coerceAtLeast(0)
                if (remaining < 5 || lastFlowSparkedTrackId != current.id) {
                    sparkMusicFlow(current, snapshot.flowVibeLabel)
                }
            } else {
                val starter = personalizedSongs.value.firstOrNull()
                    ?: trendingSongs.value.firstOrNull()
                if (starter != null) {
                    playbackController.playTrack(starter, listOf(starter), skipInitialAutoAppend = true)
                    sparkMusicFlow(starter, snapshot.flowVibeLabel)
                }
            }
        }
    }

    fun sparkMusicFlow(seedTrack: Track, vibeTag: String? = null) {
        val activeVibe = vibeTag?.takeIf { it.isNotBlank() } ?: playerState.value.flowVibeLabel.ifBlank { "Auto Match" }
        lastFlowSparkedTrackId = seedTrack.id
        flowSparkJob?.cancel()
        flowSparkJob = viewModelScope.launch {
            playbackController.setFlowState(sparking = true, vibeLabel = activeVibe)
            val recent = recentHistory.value
            val excludedIds = (recent.take(25).map { it.id } + seedTrack.id).toSet()
            val excludedKeys = (recent.take(25) + seedTrack)
                .map { normalizeTrackKey(it) }
                .filter { it.isNotEmpty() }
                .toSet()
            val excludedTitles = (recent.take(25).map { it.title } + seedTrack.title).distinct()
            try {
                val queries = aiService.generateFlowQueries(
                    seedTrack = seedTrack,
                    vibeTag = activeVibe,
                    recentTracks = recent,
                    excludeTitles = excludedTitles
                )
                val primaryDeferred = async {
                    repository.fetchTracksForQueries(
                        queries = queries.take(25),
                        excludeIds = excludedIds,
                        excludeKeys = excludedKeys,
                        excludeTitles = excludedTitles
                    )
                }
                val relatedDeferred = async {
                    repository.fetchRelatedTracks(
                        seedTrack = seedTrack,
                        excludeIds = excludedIds,
                        limit = 24,
                        extraQueries = queries.take(4),
                        excludeTitles = excludedTitles
                    )
                }
                val primaryTracks = primaryDeferred.await()
                val relatedTracks = relatedDeferred.await()
                val combined = deduplicateTracksBySongKey(
                    tracks = primaryTracks + relatedTracks,
                    extraExcludedIds = excludedIds,
                    extraExcludedKeys = excludedKeys,
                    extraExcludedTitles = excludedTitles
                )
                val tracks = if (combined.size >= 20) {
                    combined.take(24)
                } else {
                    val backfill = trendingSongs.value.ifEmpty {
                        runCatching { repository.fetchTrendingSongs() }.getOrDefault(emptyList())
                    }
                    deduplicateTracksBySongKey(
                        tracks = combined + backfill,
                        extraExcludedIds = excludedIds,
                        extraExcludedKeys = excludedKeys,
                        extraExcludedTitles = excludedTitles
                    ).take(24)
                }
                if (tracks.isNotEmpty()) {
                    if (playerState.value.currentTrack?.id == seedTrack.id) {
                        playbackController.replaceUpcomingQueue(tracks)
                    } else {
                        playbackController.playTrack(seedTrack, listOf(seedTrack) + tracks, skipInitialAutoAppend = true)
                    }
                    if (!playerState.value.isPlaying && !playerState.value.isBuffering) {
                        playbackController.togglePlayPause()
                    }
                    showMessage("Music Flow synced · $activeVibe (${tracks.size} songs)")
                } else {
                    showMessage("Keeping your current Music Flow active")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                val fallback = repository.fetchRelatedTracks(seedTrack, limit = 24)
                if (fallback.isNotEmpty()) {
                    playbackController.replaceUpcomingQueue(fallback)
                    showMessage("Music Flow queued ${fallback.size} matching songs")
                }
            } finally {
                playbackController.setFlowState(sparking = false, vibeLabel = activeVibe)
            }
        }
    }

    fun fillQueueTo25WithAi() {
        val current = playerState.value.currentTrack
        if (current == null) {
            showMessage("Play a song first to fill queue with 20–25 matching songs")
            return
        }
        showMessage("Expanding queue with 20–25 zero-repeat matching songs…")
        playbackController.extendQueueWithAiNow()
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            val targetFav = track.id !in favoriteIds.value
            repository.setFavorite(track, targetFav)
            playbackController.updateCurrentTrackMetadata(track.copy(isFavorite = targetFav))
            showMessage(if (targetFav) "Saved to Liked Songs" else "Removed from Liked Songs")
        }
    }

    fun downloadTrack(track: Track) {
        if (track.id in _downloadingTrackIds.value) return
        if (track.id in downloadedIds.value) {
            showMessage("Already saved for offline playback")
            return
        }
        viewModelScope.launch {
            _downloadingTrackIds.update { it + track.id }
            showMessage("Downloading \"${track.title}\"…")
            repository.downloadTrack(track).fold(
                onSuccess = { offlineTrack ->
                    playbackController.updateCurrentTrackMetadata(offlineTrack)
                    showMessage("Downloaded \"${track.title}\" for offline listening")
                },
                onFailure = { err ->
                    showMessage("Download failed: ${err.message ?: "Network error"}")
                }
            )
            _downloadingTrackIds.update { it - track.id }
        }
    }

    fun deleteDownload(track: Track) {
        viewModelScope.launch {
            repository.deleteDownload(track.id)
            showMessage("Removed offline download")
        }
    }

    fun importLocalFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val imported = repository.importLocalAudioUris(uris)
            showMessage("Imported ${imported.size} audio file${if (imported.size == 1) "" else "s"}")
        }
    }

    fun createPlaylist(name: String, description: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.createPlaylist(name, description)
            showMessage("Created playlist \"$name\"")
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            showMessage("Deleted playlist")
        }
    }

    fun addTrackToPlaylist(playlistId: Long, playlistName: String, track: Track) {
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlistId, track)
            showMessage("Added to \"$playlistName\"")
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: String) {
        viewModelScope.launch {
            repository.removeTrackFromPlaylist(playlistId, trackId)
        }
    }

    fun observePlaylistTracks(playlistId: Long): Flow<List<Track>> {
        return repository.observePlaylistTracks(playlistId)
    }

    fun fetchLyricsForTrack(track: Track) {
        viewModelScope.launch {
            _lyricsState.value = LyricsUiState(isLoading = true)
            repository.fetchLyrics(track).fold(
                onSuccess = { lyrics ->
                    _lyricsState.value = LyricsUiState(isLoading = false, result = lyrics)
                },
                onFailure = { err ->
                    _lyricsState.value = LyricsUiState(
                        isLoading = false,
                        error = err.message ?: "Could not load lyrics"
                    )
                }
            )
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferences.setDynamicColor(enabled) }
    }

    fun setAccentPalette(palette: AccentPalette) {
        viewModelScope.launch { preferences.setAccentPalette(palette) }
    }

    fun setPlayerStyle(style: PlayerStyle) {
        viewModelScope.launch { preferences.setPlayerStyle(style) }
    }

    fun setCatalogProvider(provider: CatalogProvider) {
        viewModelScope.launch {
            preferences.setCatalogProvider(provider)
            loadHomeDiscovery(_selectedMood.value)
        }
    }

    fun setPlaybackParameters(speed: Float, pitch: Float) {
        viewModelScope.launch {
            preferences.setPlaybackSpeed(speed)
            playbackController.setPlaybackParameters(speed, pitch)
        }
    }

    fun setEqualizerPreset(preset: EqualizerPreset) {
        val updated = hdAudioConfig.value.copy(
            hdAudioEnabled = true,
            preset = preset,
            useCustomBands = false
        )
        updateHdAudioConfig(updated)
        showMessage("Equalizer set to ${preset.title}")
    }

    fun updateHdAudioConfig(config: HdAudioConfig) {
        playbackController.applyHdAudioConfig(config)
        viewModelScope.launch { preferences.saveHdAudioConfig(config) }
    }

    fun setAudioQuality(tier: AudioQualityTier) {
        JioSaavnHelper.preferredQualityTier = tier
        viewModelScope.launch {
            preferences.setAudioQuality(tier)
            if (tier == AudioQualityTier.HD_STUDIO && !hdAudioConfig.value.hdAudioEnabled) {
                val updated = hdAudioConfig.value.copy(hdAudioEnabled = true)
                playbackController.applyHdAudioConfig(updated)
                preferences.saveHdAudioConfig(updated)
            }
            showMessage("Audio quality set to ${tier.title}")
        }
    }

    fun setResumeLastSession(enabled: Boolean) {
        viewModelScope.launch { preferences.setResumeLastSession(enabled) }
    }

    fun setSleepTimerFadeOut(enabled: Boolean) {
        playbackController.setSleepFadeOutEnabled(enabled)
        viewModelScope.launch { preferences.setSleepTimerFadeOut(enabled) }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        playbackController.moveQueueItem(fromIndex, toIndex)
    }

    fun clearUpcomingQueue() {
        playbackController.clearUpcomingQueue()
        showMessage("Cleared upcoming queue")
    }

    fun shuffleUpcomingQueue() {
        playbackController.shuffleUpcomingQueue()
        showMessage("Shuffled upcoming queue")
    }

    fun saveQueueAsPlaylist(name: String, tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val cleanName = name.trim().ifBlank { "Arythm Queue Mix" }
        viewModelScope.launch {
            val id = repository.createPlaylist(cleanName, "Saved from playing queue (${tracks.size} tracks)")
            tracks.forEach { repository.addTrackToPlaylist(id, it) }
            showMessage("Saved queue to \"$cleanName\"")
        }
    }

    suspend fun getSavedSession(): SavedPlaybackSession = preferences.getSavedSessionOnce()

    suspend fun shouldResumeLastSession(): Boolean = preferences.getSettingsOnce().resumeLastSession

    fun updateNavigationSnapshot(
        wasPlayerExpanded: Boolean,
        lastRouteKey: String,
        lastPlaylistId: Long? = null,
        lastPlaylistName: String? = null,
        lastCuratedId: String? = null
    ) {
        playbackController.updateNavigationState(
            wasPlayerExpanded = wasPlayerExpanded,
            lastRouteKey = lastRouteKey,
            lastPlaylistId = lastPlaylistId,
            lastPlaylistName = lastPlaylistName,
            lastCuratedId = lastCuratedId
        )
    }

    fun persistSessionImmediately() {
        playbackController.persistSessionImmediately()
    }

    fun setAutoSkipOnError(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoSkipOnError(enabled) }
    }

    fun setShowQualityBadge(enabled: Boolean) {
        viewModelScope.launch { preferences.setShowQualityBadge(enabled) }
    }

    fun setRepeatMode(mode: RepeatModeOption) {
        playbackController.setRepeatMode(mode)
        viewModelScope.launch { preferences.setRepeatMode(mode) }
    }

    fun setAutoCreateQueue(enabled: Boolean) {
        playbackController.setAutoCreateQueue(enabled)
        viewModelScope.launch { preferences.setAutoCreateQueue(enabled) }
    }

    fun setSleepTimer(option: SleepTimerOption) {
        playbackController.setSleepTimer(option)
        val msg = if (option == SleepTimerOption.OFF) {
            "Sleep timer cancelled"
        } else {
            "Sleep timer set for ${option.label}"
        }
        showMessage(msg)
    }

    fun clearListeningHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            showMessage("Listening history cleared")
        }
    }

    fun showMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun consumeMessage() {
        _snackbarMessage.value = null
    }

    class Factory(
        private val repository: MusicRepository,
        private val preferences: PreferencesRepository,
        private val playbackController: PlaybackController,
        private val aiService: TinyFishAiService
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AmusicViewModel(repository, preferences, playbackController, aiService) as T
        }
    }
}
