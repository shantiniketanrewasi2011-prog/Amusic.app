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
import com.example.model.Track
import com.example.model.WrappedStats
import com.example.player.PlaybackController
import com.example.player.PlayerUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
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
        "Romance",
        "Feel good",
        "Party",
        "Relax",
        "Energize",
        "Commute",
        "Workout",
        "Sad",
        "Focus",
        "Sleep"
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
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppUpdateConfig())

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
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val favoriteIds: StateFlow<Set<String>> = repository.favoriteIdsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val downloadedIds: StateFlow<Set<String>> = repository.downloadedIdsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val customFlashCardTracks: StateFlow<List<Track>> = combine(
        preferences.customFlashCardTracksFlow,
        favoriteIds,
        downloadedIds
    ) { tracks, favs, dls ->
        tracks.map { it.copy(isFavorite = it.id in favs, isDownloaded = it.id in dls) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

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
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _rawPersonalizedSongs = MutableStateFlow<List<Track>>(emptyList())
    val personalizedSongs: StateFlow<List<Track>> = combine(
        _rawPersonalizedSongs,
        favoriteIds,
        downloadedIds
    ) { tracks, favs, dls ->
        tracks.map { it.copy(isFavorite = it.id in favs, isDownloaded = it.id in dls) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _personalizedSubtitle = MutableStateFlow("TinyFish AI · Tailored mixes & albums as you listen")
    val personalizedSubtitle: StateFlow<String> = _personalizedSubtitle.asStateFlow()

    private val _autoTasteBadge = MutableStateFlow("TinyFish AI Mix")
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
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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
                    tracks = tracks
                )
            }

        val enrichedPersonalized = personalized.map { album ->
            album.copy(
                tracks = album.tracks.map {
                    it.copy(isFavorite = it.id in favIdSet, isDownloaded = it.id in dlIdSet)
                }
            )
        }

        (saved + userTrackGroups + enrichedPersonalized)
            .distinctBy { it.title.trim().lowercase() }
            .take(36)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FeedUiState.Loading)

    private val _rawNewReleases = MutableStateFlow<List<Track>>(emptyList())
    val newReleases: StateFlow<List<Track>> = combine(
        _rawNewReleases,
        favoriteIds,
        downloadedIds
    ) { tracks, favs, dls ->
        tracks.map { it.copy(isFavorite = it.id in favs, isDownloaded = it.id in dls) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _rawTrendingSongs = MutableStateFlow<List<Track>>(emptyList())
    val trendingSongs: StateFlow<List<Track>> = combine(
        _rawTrendingSongs,
        favoriteIds,
        downloadedIds
    ) { tracks, favs, dls ->
        tracks.map { it.copy(isFavorite = it.id in favs, isDownloaded = it.id in dls) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), repository.getCuratedBollywoodSeeds())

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
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FeedUiState.Success(emptyList()))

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
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _lyricsState = MutableStateFlow(LyricsUiState())
    val lyricsState: StateFlow<LyricsUiState> = _lyricsState.asStateFlow()

    private val _moodUiState = MutableStateFlow<MoodUiState>(MoodUiState.Idle)
    val moodUiState: StateFlow<MoodUiState> = _moodUiState.asStateFlow()

    private val _songDnaState = MutableStateFlow<SongDnaUiState>(SongDnaUiState.Idle)
    val songDnaState: StateFlow<SongDnaUiState> = _songDnaState.asStateFlow()

    private val _translationState = MutableStateFlow<LyricsTranslationUiState>(LyricsTranslationUiState.Idle)
    val translationState: StateFlow<LyricsTranslationUiState> = _translationState.asStateFlow()

    private val _listenTogetherRoom = MutableStateFlow(ListenTogetherRoom())
    val listenTogetherRoom: StateFlow<ListenTogetherRoom> = _listenTogetherRoom.asStateFlow()

    private val _downloadingTrackIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadingTrackIds: StateFlow<Set<String>> = _downloadingTrackIds.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _homeRefreshNonce = MutableStateFlow(0)

    private var searchJob: Job? = null
    private var translationJob: Job? = null
    private var flowSparkJob: Job? = null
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

            combine(currentTrackFlow, recentHistory, favorites, _homeRefreshNonce) { currentTrack, history, favs, nonce ->
                listOf(currentTrack, history, favs, nonce)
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
                    oldTrack?.id == newTrack?.id && oldHist == newHist && oldFav == newFav && old[3] == new[3]
                }
                .collectLatest { values ->
                    val currentTrack = values[0] as Track?
                    @Suppress("UNCHECKED_CAST")
                    val history = values[1] as List<Track>
                    @Suppress("UNCHECKED_CAST")
                    val favs = values[2] as List<Track>
                    val nonce = values[3] as Int
                    delay(550L)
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
                            refreshSalt = nonce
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
                            }
                            if (albums.isNotEmpty()) {
                                _rawPersonalizedAlbums.value = albums
                            }
                        }
                    }
                }
        }

        viewModelScope.launch {
            selectedSingers.collect { singers ->
                runCatching {
                    val shelves = repository.fetchSimilarShelves(singers)
                    _rawSimilarShelves.value = shelves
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

    fun refreshHomeDiscovery() {
        repository.bumpDiscoveryGeneration()
        _homeRefreshNonce.update { it + 1 }
        loadHomeDiscovery(_selectedMood.value, forceRefresh = true)
    }

    fun loadHomeDiscovery(mood: String = _selectedMood.value, forceRefresh: Boolean = false) {
        _selectedMood.value = mood
        viewModelScope.launch {
            _rawMoodFeed.value = FeedUiState.Loading
            val provider = settings.value.catalogProvider
            repository.fetchTracksForMood(mood, provider).fold(
                onSuccess = { list -> _rawMoodFeed.value = FeedUiState.Success(list) },
                onFailure = { err ->
                    _rawMoodFeed.value = FeedUiState.Error(
                        err.message ?: "Unable to load music catalog."
                    )
                }
            )
        }
        if (forceRefresh || _rawTrendingSongs.value.isEmpty()) {
            viewModelScope.launch {
                val trending = runCatching { repository.fetchTrendingSongs() }.getOrDefault(emptyList())
                if (trending.isNotEmpty()) {
                    _rawTrendingSongs.value = trending
                }
            }
        }
        if (forceRefresh || _rawNewReleases.value.isEmpty()) {
            viewModelScope.launch {
                if (!forceRefresh) delay(250L)
                val releases = runCatching { repository.fetchBollywoodNewReleases() }.getOrDefault(emptyList())
                if (releases.isNotEmpty()) {
                    _rawNewReleases.value = releases
                }
            }
        }
        if (_curatedPlaylists.value.all { it.tracks.isEmpty() }) {
            viewModelScope.launch {
                delay(500L)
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

    // TinyFish AI: Read listener's mood & build playable Bollywood/Spotify mix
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
                val resolvedTracks = repository.fetchTracksForQueries(reading.searchQueries)
                val resolvedAlbums = repository.searchAlbums(userMoodPrompt.ifBlank { reading.detectedMood })
                val favs = favoriteIds.value
                val dls = downloadedIds.value
                val enriched = resolvedTracks.map {
                    it.copy(isFavorite = it.id in favs, isDownloaded = it.id in dls)
                }
                _moodUiState.value = MoodUiState.Success(reading.copy(tracks = enriched, albums = resolvedAlbums))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _moodUiState.value = MoodUiState.Error(
                    e.localizedMessage ?: "TinyFish AI could not read your mood right now."
                )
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
        viewModelScope.launch {
            _songDnaState.value = SongDnaUiState.Loading
            try {
                val dna = aiService.analyzeSongDna(track)
                val similar = repository.fetchTracksForQueries(dna.similarQueries)
                _songDnaState.value = SongDnaUiState.Success(dna, similar)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _songDnaState.value = SongDnaUiState.Error(
                    e.localizedMessage ?: "Failed to analyze Song DNA."
                )
            }
        }
    }

    fun resetSongDna() {
        _songDnaState.value = SongDnaUiState.Idle
    }

    // TinyFish AI: Radio queue from any song
    fun startAiRadio(seedTrack: Track) {
        viewModelScope.launch {
            showMessage("Building AI Radio for \"${seedTrack.title}\"…")
            try {
                val queries = aiService.generateRadioQueries(seedTrack)
                val tracks = repository.fetchTracksForQueries(queries)
                if (tracks.isNotEmpty()) {
                    if (playerState.value.currentTrack?.id == seedTrack.id) {
                        playbackController.replaceUpcomingQueue(tracks)
                    } else {
                        playbackController.playTrack(seedTrack, listOf(seedTrack) + tracks)
                    }
                    showMessage("AI Radio queued ${tracks.size} matching songs")
                } else {
                    val fallback = repository.fetchRelatedTracks(seedTrack, limit = 10)
                    if (fallback.isNotEmpty()) {
                        playbackController.replaceUpcomingQueue(fallback)
                        showMessage("Auto-queued ${fallback.size} matching songs")
                    } else {
                        showMessage("Could not find radio tracks right now")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val fallback = repository.fetchRelatedTracks(seedTrack, limit = 10)
                if (fallback.isNotEmpty()) {
                    if (playerState.value.currentTrack?.id == seedTrack.id) {
                        playbackController.replaceUpcomingQueue(fallback)
                    } else {
                        playbackController.playTrack(seedTrack, listOf(seedTrack) + fallback)
                    }
                    showMessage("Queued ${fallback.size} matching songs")
                } else {
                    showMessage(e.localizedMessage ?: "AI Radio unavailable")
                }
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
            return
        }
        searchJob = viewModelScope.launch {
            delay(380L)
            executeSearch(query)
        }
    }

    fun submitSearch(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        if (query.isBlank()) return
        viewModelScope.launch {
            preferences.addRecentSearch(query)
            executeSearch(query)
        }
    }

    private suspend fun executeSearch(query: String) {
        _rawSearchState.value = FeedUiState.Loading
        val result = repository.searchTracks(query, settings.value.catalogProvider)
        val albums = runCatching { repository.searchAlbums(query) }.getOrDefault(emptyList())
        _rawSearchAlbums.value = albums
        result.fold(
            onSuccess = { tracks -> _rawSearchState.value = FeedUiState.Success(tracks) },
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

    fun playTrack(track: Track, queue: List<Track>) {
        if (playerState.value.contentMode == PlayerContentMode.VIDEO) {
            playbackController.setContentMode(PlayerContentMode.SONG)
        }
        val expandedQueue = if (settings.value.autoCreateQueue && queue.size <= 1) {
            val pool = (trendingSongs.value + newReleases.value + (moodFeed.value as? FeedUiState.Success)?.tracks.orEmpty())
                .filter { it.id != track.id }
                .distinctBy { it.id }
                .take(10)
            listOf(track) + pool
        } else {
            queue
        }
        playbackController.playTrack(track, expandedQueue)
    }

    fun shufflePlayAll(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val shuffled = tracks.shuffled()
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
                    playbackController.playTrack(starter, listOf(starter))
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
            try {
                val queries = aiService.generateFlowQueries(seedTrack, activeVibe)
                val primaryDeferred = async { repository.fetchTracksForQueries(queries) }
                val relatedDeferred = async {
                    repository.fetchRelatedTracks(seedTrack = seedTrack, limit = 12)
                }
                val primaryTracks = primaryDeferred.await()
                    .filter { it.id != seedTrack.id }
                    .distinctBy { it.id }
                val relatedTracks = relatedDeferred.await()
                    .filter { it.id != seedTrack.id }
                    .distinctBy { it.id }
                val tracks = (primaryTracks + relatedTracks).distinctBy { it.id }.take(15)
                if (tracks.isNotEmpty()) {
                    if (playerState.value.currentTrack?.id == seedTrack.id) {
                        playbackController.replaceUpcomingQueue(tracks)
                    } else {
                        playbackController.playTrack(seedTrack, listOf(seedTrack) + tracks)
                    }
                    if (!playerState.value.isPlaying && !playerState.value.isBuffering) {
                        playbackController.togglePlayPause()
                    }
                    showMessage("Music Flow synced · $activeVibe (${tracks.size} songs)")
                } else {
                    val fallback = repository.fetchTrendingSongs().filter { it.id != seedTrack.id }.take(10)
                    if (fallback.isNotEmpty()) {
                        playbackController.replaceUpcomingQueue(fallback)
                        showMessage("Music Flow queued ${fallback.size} matching songs")
                    } else {
                        showMessage("Keeping your current Music Flow active")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                val fallback = repository.fetchRelatedTracks(seedTrack, limit = 10)
                if (fallback.isNotEmpty()) {
                    playbackController.replaceUpcomingQueue(fallback)
                    showMessage("Music Flow queued ${fallback.size} matching songs")
                }
            } finally {
                playbackController.setFlowState(sparking = false, vibeLabel = activeVibe)
            }
        }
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
