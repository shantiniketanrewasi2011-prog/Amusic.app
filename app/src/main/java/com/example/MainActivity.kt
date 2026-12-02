package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.model.ActiveUpdateBanner
import com.example.model.AlbumCollection
import com.example.model.EqualizerPreset
import com.example.model.PlayerContentMode
import com.example.model.Track
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.AlbumDetailSheet
import com.example.ui.components.ArtworkImage
import com.example.ui.components.CreatePlaylistDialog
import com.example.ui.components.CustomizeFlashCardsSheet
import com.example.ui.components.HdSoundStudioSheet
import com.example.ui.components.MiniPlayerBar
import com.example.ui.components.SongDnaSheet
import com.example.ui.components.SpotifyTabletSidebar
import com.example.ui.components.TabletSidebarNavItem
import com.example.ui.components.TrackOptionsSheet
import com.example.ui.components.WelcomeSplashOverlay
import com.example.ui.components.formatDurationSec
import com.example.ui.navigation.AmusicRoute
import com.example.ui.screens.AiHubScreen
import com.example.ui.screens.CuratedPlaylistDetailScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ListenTogetherScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.PlaylistDetailScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WrappedScreen
import com.example.ui.theme.AmusicTheme
import com.example.ui.viewmodel.AmusicViewModel
import com.example.ui.viewmodel.LyricsTranslationUiState
import com.example.ui.viewmodel.LyricsUiState
import com.example.ui.viewmodel.SongDnaUiState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private data class TopNavItem(
    val label: String,
    val route: AmusicRoute,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val topNavItems = listOf(
    TopNavItem("Home", AmusicRoute.Home, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    TopNavItem("Search", AmusicRoute.Search, Icons.Filled.Search, Icons.Outlined.Search, "nav_search"),
    TopNavItem("AI Mood", AmusicRoute.AiHub, Icons.Filled.Psychology, Icons.Outlined.Psychology, "nav_ai_hub"),
    TopNavItem("Library", AmusicRoute.Library, Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic, "nav_library")
)

class MainActivity : ComponentActivity() {

    private val viewModel: AmusicViewModel by viewModels {
        val app = application as AmusicApplication
        AmusicViewModel.Factory(
            repository = app.musicRepository,
            preferences = app.preferencesRepository,
            playbackController = app.playbackController,
            aiService = app.tinyFishAiService
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        intent?.data?.let { viewModel.handleSpotifyAuthCallback(it) }
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            AmusicTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor,
                accentPalette = settings.accentPalette
            ) {
                AmusicAppRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.data?.let { viewModel.handleSpotifyAuthCallback(it) }
    }

    override fun onStop() {
        super.onStop()
        viewModel.persistSessionImmediately()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AmusicAppRoot(viewModel: AmusicViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val currentTrack by remember(viewModel) {
        viewModel.playerState
            .map { it.currentTrack }
            .distinctUntilChanged { a, b ->
                a?.id == b?.id &&
                    a?.artworkUrl == b?.artworkUrl &&
                    a?.album == b?.album &&
                    a?.isFavorite == b?.isFavorite
            }
    }.collectAsStateWithLifecycle(initialValue = null)
    val isPlaying by remember(viewModel) {
        viewModel.playerState
            .map { it.isPlaying }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)
    val currentTrackId = currentTrack?.id
    val hdAudioEnabled by remember(viewModel) {
        viewModel.hdAudioConfig
            .map { it.hdAudioEnabled }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = true)
    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val isGeneratingVoiceQueue by viewModel.isGeneratingVoiceQueue.collectAsStateWithLifecycle()
    val activeUpdateBanner by viewModel.activeUpdateBanner.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var isPlayerExpanded by rememberSaveable { mutableStateOf(false) }
    var playerShowLyrics by rememberSaveable { mutableStateOf(false) }
    var playerAmbientMode by rememberSaveable { mutableStateOf(false) }
    var hasRestoredNavigation by rememberSaveable { mutableStateOf(false) }
    var showWelcomeSplash by rememberSaveable { mutableStateOf(true) }

    var showMoreSheet by remember { mutableStateOf(false) }
    var showCustomizeCardsSheet by remember { mutableStateOf(false) }
    var showSelectSingersDialog by remember { mutableStateOf(false) }
    var optionsTrack by remember { mutableStateOf<Track?>(null) }
    var optionsPlaylistId by remember { mutableStateOf<Long?>(null) }
    var trackForPlaylist by remember { mutableStateOf<Track?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showSongDnaTrack by remember { mutableStateOf<Track?>(null) }
    var showEqualizerDialog by remember { mutableStateOf(false) }
    var showTempoPitchDialog by remember { mutableStateOf(false) }
    var detailsTrack by remember { mutableStateOf<Track?>(null) }

    var askedNotificationPermission by rememberSaveable { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedNotificationPermission) {
            askedNotificationPermission = true
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    fun openWebsite(url: String = "https://arythm-ar.vercel.app") {
        val cleanUrl = url.trim().let {
            if (it.startsWith("http://") || it.startsWith("https://")) it
            else "https://$it"
        }
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            viewModel.showMessage("Unable to open $cleanUrl")
        }
    }

    fun shareTrack(track: Track) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(
                Intent.EXTRA_TEXT,
                "Listening to \"${track.title}\" by ${track.artist} on Arythm (by Ayush Raj)"
            )
        }
        runCatching {
            context.startActivity(Intent.createChooser(sendIntent, "Share Song"))
        }.onFailure {
            viewModel.showMessage("No share app available on this device")
        }
    }

    fun shareLyricQuote(track: Track, lyricLine: String) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(
                Intent.EXTRA_TEXT,
                "\"$lyricLine\"\n— ${track.title} by ${track.artist} (Arythm)"
            )
        }
        runCatching {
            context.startActivity(Intent.createChooser(sendIntent, "Share Lyric Quote"))
        }.onFailure {
            viewModel.showMessage("No share app available on this device")
        }
    }

    fun openSongDna(track: Track) {
        showSongDnaTrack = track
        viewModel.loadSongDna(track)
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeMessage()
    }

    val playerError by remember(viewModel) {
        viewModel.playerState
            .map { it.errorMessage }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null)

    LaunchedEffect(playerError) {
        val err = playerError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(err)
        viewModel.playbackController.clearError()
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isTopLevelRoute = topNavItems.any { item ->
        currentDestination?.hasRoute(item.route::class) == true
    }

    // Restore exact last screen, expanded player state, and playback session on cold launch
    LaunchedEffect(Unit) {
        if (!hasRestoredNavigation) {
            if (viewModel.shouldResumeLastSession()) {
                val saved = viewModel.getSavedSession()
                val restoredRoute: AmusicRoute? = when (saved.lastRouteKey) {
                    "SEARCH" -> AmusicRoute.Search
                    "AI_HUB" -> AmusicRoute.AiHub
                    "LIBRARY" -> AmusicRoute.Library
                    "SETTINGS" -> AmusicRoute.Settings
                    "HISTORY" -> AmusicRoute.History
                    "LISTEN_TOGETHER" -> AmusicRoute.ListenTogether
                    "WRAPPED" -> AmusicRoute.Wrapped
                    "PLAYLIST_DETAIL" -> {
                        val plId = saved.lastPlaylistId
                        val plName = saved.lastPlaylistName
                        if (plId != null && !plName.isNullOrBlank()) {
                            AmusicRoute.PlaylistDetail(plId, plName)
                        } else null
                    }
                    "CURATED_PLAYLIST_DETAIL" -> {
                        val cId = saved.lastCuratedId
                        if (!cId.isNullOrBlank()) AmusicRoute.CuratedPlaylistDetail(cId) else null
                    }
                    else -> null
                }
                if (restoredRoute != null) {
                    navController.navigate(restoredRoute) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                    }
                }
                if (saved.wasPlayerExpanded && saved.queue.isNotEmpty()) {
                    isPlayerExpanded = true
                }
            }
            hasRestoredNavigation = true
        }
    }

    // Continuously record active screen + player sheet state for instant resume
    LaunchedEffect(hasRestoredNavigation, navBackStackEntry, isPlayerExpanded) {
        if (!hasRestoredNavigation) return@LaunchedEffect
        val dest = navBackStackEntry?.destination
        when {
            dest?.hasRoute<AmusicRoute.PlaylistDetail>() == true -> {
                val args = runCatching { navBackStackEntry?.toRoute<AmusicRoute.PlaylistDetail>() }.getOrNull()
                viewModel.updateNavigationSnapshot(
                    wasPlayerExpanded = isPlayerExpanded,
                    lastRouteKey = "PLAYLIST_DETAIL",
                    lastPlaylistId = args?.playlistId,
                    lastPlaylistName = args?.playlistName
                )
            }
            dest?.hasRoute<AmusicRoute.CuratedPlaylistDetail>() == true -> {
                val args = runCatching { navBackStackEntry?.toRoute<AmusicRoute.CuratedPlaylistDetail>() }.getOrNull()
                viewModel.updateNavigationSnapshot(
                    wasPlayerExpanded = isPlayerExpanded,
                    lastRouteKey = "CURATED_PLAYLIST_DETAIL",
                    lastCuratedId = args?.curatedId
                )
            }
            dest?.hasRoute<AmusicRoute.Search>() == true -> viewModel.updateNavigationSnapshot(isPlayerExpanded, "SEARCH")
            dest?.hasRoute<AmusicRoute.AiHub>() == true -> viewModel.updateNavigationSnapshot(isPlayerExpanded, "AI_HUB")
            dest?.hasRoute<AmusicRoute.Library>() == true -> viewModel.updateNavigationSnapshot(isPlayerExpanded, "LIBRARY")
            dest?.hasRoute<AmusicRoute.Settings>() == true -> viewModel.updateNavigationSnapshot(isPlayerExpanded, "SETTINGS")
            dest?.hasRoute<AmusicRoute.History>() == true -> viewModel.updateNavigationSnapshot(isPlayerExpanded, "HISTORY")
            dest?.hasRoute<AmusicRoute.ListenTogether>() == true -> viewModel.updateNavigationSnapshot(isPlayerExpanded, "LISTEN_TOGETHER")
            dest?.hasRoute<AmusicRoute.Wrapped>() == true -> viewModel.updateNavigationSnapshot(isPlayerExpanded, "WRAPPED")
            else -> viewModel.updateNavigationSnapshot(isPlayerExpanded, "HOME")
        }
    }

    fun navigateTopLevel(route: AmusicRoute) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useTabletSidebar = maxWidth >= 600.dp
        val sidebarWidth = if (maxWidth >= 900.dp) 276.dp else 248.dp

        Scaffold(
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                )
            },
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useTabletSidebar && !isPlayerExpanded) {
                    val sidebarNavItems = topNavItems.map { item ->
                        TabletSidebarNavItem(
                            label = if (item.route == AmusicRoute.Library) "Your Library" else item.label,
                            isSelected = currentDestination?.hasRoute(item.route::class) == true,
                            selectedIcon = item.selectedIcon,
                            unselectedIcon = item.unselectedIcon,
                            testTag = item.testTag,
                            onClick = { navigateTopLevel(item.route) }
                        )
                    }
                    TabletSidebarOverlay(
                        navItems = sidebarNavItems,
                        isMoreSelected = currentDestination?.hasRoute(AmusicRoute.Settings::class) == true,
                        onOpenMore = { showMoreSheet = true },
                        viewModel = viewModel,
                        favoriteIds = favoriteIds,
                        sidebarWidth = sidebarWidth,
                        onOpenPlayer = { isPlayerExpanded = true }
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(1.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = AmusicRoute.Home,
                        enterTransition = { fadeIn(animationSpec = tween(180)) },
                        exitTransition = { fadeOut(animationSpec = tween(140)) },
                        popEnterTransition = { fadeIn(animationSpec = tween(180)) },
                        popExitTransition = { fadeOut(animationSpec = tween(140)) }
                    ) {
                        composable<AmusicRoute.Home> {
                            val selectedMood by viewModel.selectedMood.collectAsStateWithLifecycle()
                            val moodFeed by viewModel.moodFeed.collectAsStateWithLifecycle()
                            val newReleases by viewModel.newReleases.collectAsStateWithLifecycle()
                            val trendingSongs by viewModel.trendingSongs.collectAsStateWithLifecycle()
                            val curatedPlaylists by viewModel.curatedPlaylists.collectAsStateWithLifecycle()
                            val recentHistory by viewModel.recentHistory.collectAsStateWithLifecycle()
                            val personalizedSongs by viewModel.personalizedSongs.collectAsStateWithLifecycle()
                            val personalizedAlbums by viewModel.personalizedAlbums.collectAsStateWithLifecycle()
                            val personalizedSubtitle by viewModel.personalizedSubtitle.collectAsStateWithLifecycle()
                            val autoTasteBadge by viewModel.autoTasteBadge.collectAsStateWithLifecycle()
                            val savedAlbums by viewModel.savedAlbums.collectAsStateWithLifecycle()
                            val savedAlbumKeys = remember(savedAlbums) {
                                savedAlbums.flatMap { listOf(it.id, it.title.trim().lowercase()) }.toSet()
                            }
                            val customFlashCardTracks by viewModel.customFlashCardTracks.collectAsStateWithLifecycle()
                            val similarShelves by viewModel.similarShelves.collectAsStateWithLifecycle()
                            val isSyncingAlbums by viewModel.isSyncingAlbums.collectAsStateWithLifecycle()
                            val downloadingIds by viewModel.downloadingTrackIds.collectAsStateWithLifecycle()

                            HomeScreen(
                                moodChips = viewModel.moodChips,
                                selectedMood = selectedMood,
                                moodFeed = moodFeed,
                                newReleases = newReleases,
                                trendingSongs = trendingSongs,
                                curatedPlaylists = curatedPlaylists,
                                recentHistory = recentHistory,
                                personalizedSongs = personalizedSongs,
                                personalizedAlbums = personalizedAlbums,
                                personalizedSubtitle = personalizedSubtitle,
                                autoTasteBadge = autoTasteBadge,
                                savedAlbumIds = savedAlbumKeys,
                                isSyncingAlbums = isSyncingAlbums,
                                onToggleSaveAlbum = viewModel::toggleSaveAlbum,
                                onOpenAlbum = viewModel::openAlbum,
                                customFlashCardTracks = customFlashCardTracks,
                                similarShelves = similarShelves,
                                currentTrackId = currentTrackId,
                                isPlaying = isPlaying,
                                downloadingIds = downloadingIds,
                                onSelectMood = viewModel::selectMoodChip,
                                onRetry = { viewModel.loadHomeDiscovery(forceRefresh = true) },
                                onRefreshHome = viewModel::refreshHomeDiscovery,
                                onPlayTrack = { track, queue ->
                                    ensureNotificationPermission()
                                    viewModel.playTrack(track, queue)
                                },
                                onAddToQueue = viewModel::addToQueue,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onOpenTrackOptions = { track ->
                                    optionsPlaylistId = null
                                    optionsTrack = track
                                },
                                onOpenCuratedPlaylist = { curated ->
                                    navController.navigate(AmusicRoute.CuratedPlaylistDetail(curated.id))
                                },
                                onOpenAiHub = { navigateTopLevel(AmusicRoute.AiHub) },
                                onOpenHistory = { navController.navigate(AmusicRoute.History) },
                                onOpenWrapped = { navController.navigate(AmusicRoute.Wrapped) },
                                onOpenListenTogether = { navController.navigate(AmusicRoute.ListenTogether) },
                                onOpenSettings = { navController.navigate(AmusicRoute.Settings) },
                                onOpenHdSoundStudio = { showEqualizerDialog = true },
                                onOpenCustomizeCards = { showCustomizeCardsSheet = true },
                                onOpenSelectSingers = { showSelectSingersDialog = true },
                                onShufflePlay = { tracks ->
                                    ensureNotificationPermission()
                                    viewModel.shufflePlayAll(tracks)
                                },
                                isGeneratingVoiceQueue = isGeneratingVoiceQueue,
                                onVoiceAiQueue = { spoken ->
                                    ensureNotificationPermission()
                                    viewModel.generateAndPlayVoiceAiQueue(spoken)
                                },
                                onShowMessage = viewModel::showMessage
                            )
                        }

                        composable<AmusicRoute.Search> {
                            val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
                            val searchFeed by viewModel.searchFeed.collectAsStateWithLifecycle()
                            val searchAlbums by viewModel.searchAlbums.collectAsStateWithLifecycle()
                            val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
                            val downloadingIds by viewModel.downloadingTrackIds.collectAsStateWithLifecycle()

                            SearchScreen(
                                query = searchQuery,
                                searchFeed = searchFeed,
                                searchAlbums = searchAlbums,
                                recentSearches = recentSearches,
                                provider = settings.catalogProvider,
                                currentTrackId = currentTrackId,
                                isPlaying = isPlaying,
                                downloadingIds = downloadingIds,
                                onQueryChange = viewModel::onSearchQueryChanged,
                                onSubmitSearch = viewModel::submitSearch,
                                onClearRecentSearches = viewModel::clearRecentSearches,
                                onPlayTrack = { track, queue ->
                                    ensureNotificationPermission()
                                    viewModel.playFromSearch(track, queue)
                                },
                                onPlayAll = { tracks ->
                                    ensureNotificationPermission()
                                    tracks.firstOrNull()?.let { first ->
                                        viewModel.playTrack(first, tracks, preserveExplicitQueue = true)
                                    }
                                },
                                onAddToQueue = viewModel::addToQueue,
                                onShufflePlay = { tracks ->
                                    ensureNotificationPermission()
                                    viewModel.shufflePlayAll(tracks)
                                },
                                onToggleFavorite = viewModel::toggleFavorite,
                                onOpenTrackOptions = { track ->
                                    optionsPlaylistId = null
                                    optionsTrack = track
                                },
                                onOpenAlbum = viewModel::openAlbum,
                                onShowMessage = viewModel::showMessage,
                                isGeneratingVoiceQueue = isGeneratingVoiceQueue,
                                onVoiceAiQueue = { spoken ->
                                    ensureNotificationPermission()
                                    viewModel.generateAndPlayVoiceAiQueue(spoken)
                                }
                            )
                        }

                        composable<AmusicRoute.AiHub> {
                            val moodUiState by viewModel.moodUiState.collectAsStateWithLifecycle()
                            val downloadingIds by viewModel.downloadingTrackIds.collectAsStateWithLifecycle()

                            AiHubScreen(
                                moodUiState = moodUiState,
                                currentTrack = currentTrack,
                                currentTrackId = currentTrackId,
                                isPlaying = isPlaying,
                                downloadingIds = downloadingIds,
                                onReadMood = viewModel::readMoodWithAi,
                                onSaveMoodPlaylist = viewModel::saveMoodMixAsPlaylist,
                                onPlayTrack = { track, queue ->
                                    ensureNotificationPermission()
                                    viewModel.playTrack(track, queue)
                                },
                                onAddToQueue = viewModel::addToQueue,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onOpenTrackOptions = { track ->
                                    optionsPlaylistId = null
                                    optionsTrack = track
                                },
                                onAnalyzeCurrentSongDna = { track -> openSongDna(track) },
                                onOpenAlbum = viewModel::openAlbum,
                                isGeneratingVoiceQueue = isGeneratingVoiceQueue,
                                onVoiceAiQueue = { spoken ->
                                    ensureNotificationPermission()
                                    viewModel.generateAndPlayVoiceAiQueue(spoken)
                                },
                                onShowMessage = viewModel::showMessage
                            )
                        }

                        composable<AmusicRoute.Library> {
                            val playlists by viewModel.playlists.collectAsStateWithLifecycle()
                            val favorites by viewModel.favorites.collectAsStateWithLifecycle()
                            val downloads by viewModel.downloads.collectAsStateWithLifecycle()
                            val localTracks by viewModel.localTracks.collectAsStateWithLifecycle()
                            val recentHistory by viewModel.recentHistory.collectAsStateWithLifecycle()
                            val savedAlbums by viewModel.savedAlbums.collectAsStateWithLifecycle()
                            val libraryAlbums by viewModel.libraryAlbums.collectAsStateWithLifecycle()
                            val downloadingIds by viewModel.downloadingTrackIds.collectAsStateWithLifecycle()

                            LibraryScreen(
                                playlists = playlists,
                                favorites = favorites,
                                downloads = downloads,
                                localTracks = localTracks,
                                recentHistory = recentHistory,
                                savedAlbums = savedAlbums,
                                libraryAlbums = libraryAlbums,
                                currentTrackId = currentTrackId,
                                isPlaying = isPlaying,
                                downloadingIds = downloadingIds,
                                onImportLocalUris = viewModel::importLocalFiles,
                                onCreatePlaylistClick = { showCreatePlaylistDialog = true },
                                onDeletePlaylist = viewModel::deletePlaylist,
                                onOpenPlaylist = { playlist ->
                                    navController.navigate(
                                        AmusicRoute.PlaylistDetail(
                                            playlistId = playlist.id,
                                            playlistName = playlist.name
                                        )
                                    )
                                },
                                onToggleSaveAlbum = viewModel::toggleSaveAlbum,
                                onOpenAlbum = viewModel::openAlbum,
                                onOpenWrapped = { navController.navigate(AmusicRoute.Wrapped) },
                                onPlayTrack = { track, queue ->
                                    ensureNotificationPermission()
                                    viewModel.playTrack(track, queue)
                                },
                                onAddToQueue = viewModel::addToQueue,
                                onShufflePlay = { tracks ->
                                    ensureNotificationPermission()
                                    viewModel.shufflePlayAll(tracks)
                                },
                                onToggleFavorite = viewModel::toggleFavorite,
                                onOpenTrackOptions = { track ->
                                    optionsPlaylistId = null
                                    optionsTrack = track
                                },
                                onClearHistory = viewModel::clearListeningHistory,
                                onOpenSearch = { navigateTopLevel(AmusicRoute.Search) }
                            )
                        }

                        composable<AmusicRoute.Settings> {
                            val adminUpdateConfig by viewModel.adminUpdateConfig.collectAsStateWithLifecycle()
                            val spotifyProfile by viewModel.spotifyProfile.collectAsStateWithLifecycle()
                            val isSyncingSpotify by viewModel.isSyncingSpotify.collectAsStateWithLifecycle()
                            val sleepTimer by remember(viewModel) {
                                viewModel.playerState.map { it.activeSleepTimer }.distinctUntilChanged()
                            }.collectAsStateWithLifecycle(initialValue = com.example.model.SleepTimerOption.OFF)
                            val sleepRemaining by remember(viewModel) {
                                viewModel.playerState.map { it.sleepTimerRemainingSec }.distinctUntilChanged()
                            }.collectAsStateWithLifecycle(initialValue = 0)

                            SettingsScreen(
                                settings = settings,
                                activeSleepTimer = sleepTimer,
                                sleepTimerRemainingSec = sleepRemaining,
                                onSetThemeMode = viewModel::setThemeMode,
                                onSetDynamicColor = viewModel::setDynamicColor,
                                onSetAccentPalette = viewModel::setAccentPalette,
                                onSetPlayerStyle = viewModel::setPlayerStyle,
                                onSetCatalogProvider = viewModel::setCatalogProvider,
                                onSetAutoSkipOnError = viewModel::setAutoSkipOnError,
                                onSetShowQualityBadge = viewModel::setShowQualityBadge,
                                onSetRepeatMode = viewModel::setRepeatMode,
                                onSetAutoCreateQueue = viewModel::setAutoCreateQueue,
                                onSetSleepTimer = viewModel::setSleepTimer,
                                onSetAudioQuality = viewModel::setAudioQuality,
                                onSetResumeLastSession = viewModel::setResumeLastSession,
                                onSetSleepTimerFadeOut = viewModel::setSleepTimerFadeOut,
                                onOpenHdSoundStudio = { showEqualizerDialog = true },
                                adminUpdateConfig = adminUpdateConfig,
                                onOpenWebsite = { openWebsite() },
                                onSaveAdminUpdateConfig = viewModel::saveAdminUpdateConfig,
                                onPreviewUpdateCard = viewModel::previewUpdateCard,
                                onCheckRemoteUpdate = viewModel::checkRemoteUpdate,
                                spotifyProfile = spotifyProfile,
                                isSyncingSpotify = isSyncingSpotify,
                                onStartSpotifyOAuth = { customClientId ->
                                    val authUrl = viewModel.buildSpotifyAuthUrl(customClientId)
                                    if (authUrl != null) {
                                        openWebsite(authUrl)
                                    } else {
                                        viewModel.showMessage("Enter a Spotify App Client ID or configure SPOTIFY_CLIENT_ID in Secrets.")
                                    }
                                },
                                onSyncSpotifyUrl = viewModel::syncSpotifyPublicUrl,
                                onRefreshSpotifySync = viewModel::refreshSpotifySync,
                                onDisconnectSpotify = viewModel::disconnectSpotify
                            )
                        }

                        composable<AmusicRoute.History> {
                            val recentHistory by viewModel.recentHistory.collectAsStateWithLifecycle()
                            val downloadingIds by viewModel.downloadingTrackIds.collectAsStateWithLifecycle()

                            HistoryScreen(
                                recentHistory = recentHistory,
                                currentTrackId = currentTrackId,
                                isPlaying = isPlaying,
                                downloadingIds = downloadingIds,
                                onBack = { navController.popBackStack() },
                                onOpenSearch = { navigateTopLevel(AmusicRoute.Search) },
                                onShufflePlay = { tracks ->
                                    ensureNotificationPermission()
                                    viewModel.shufflePlayAll(tracks)
                                },
                                onPlayTrack = { track, queue ->
                                    ensureNotificationPermission()
                                    viewModel.playTrack(track, queue)
                                },
                                onAddToQueue = viewModel::addToQueue,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onOpenTrackOptions = { track ->
                                    optionsPlaylistId = null
                                    optionsTrack = track
                                }
                            )
                        }

                        composable<AmusicRoute.ListenTogether> {
                            val listenTogetherRoom by viewModel.listenTogetherRoom.collectAsStateWithLifecycle()

                            ListenTogetherScreen(
                                room = listenTogetherRoom,
                                onBack = { navController.popBackStack() },
                                onCreateRoom = viewModel::createListenTogetherRoom,
                                onJoinRoom = viewModel::joinListenTogetherRoom,
                                onDisconnect = viewModel::disconnectListenTogetherRoom,
                                onOpenSettings = { navController.navigate(AmusicRoute.Settings) },
                                onShowMessage = viewModel::showMessage
                            )
                        }

                        composable<AmusicRoute.PlaylistDetail> { backStackEntry ->
                            val args = backStackEntry.toRoute<AmusicRoute.PlaylistDetail>()
                            val playlistTracks by remember(args.playlistId) {
                                viewModel.observePlaylistTracks(args.playlistId)
                            }.collectAsStateWithLifecycle(initialValue = emptyList())
                            val downloadingIds by viewModel.downloadingTrackIds.collectAsStateWithLifecycle()

                            PlaylistDetailScreen(
                                playlistName = args.playlistName,
                                tracks = playlistTracks,
                                currentTrackId = currentTrackId,
                                isPlaying = isPlaying,
                                downloadingIds = downloadingIds,
                                onBack = { navController.popBackStack() },
                                onPlayTrack = { track, queue ->
                                    ensureNotificationPermission()
                                    viewModel.playTrack(track, queue, preserveExplicitQueue = true)
                                },
                                onAddToQueue = viewModel::addToQueue,
                                onShufflePlay = { tracks ->
                                    ensureNotificationPermission()
                                    viewModel.shufflePlayAll(tracks)
                                },
                                onToggleFavorite = viewModel::toggleFavorite,
                                onOpenTrackOptions = { track ->
                                    optionsPlaylistId = args.playlistId
                                    optionsTrack = track
                                }
                            )
                        }

                        composable<AmusicRoute.CuratedPlaylistDetail> { backStackEntry ->
                            val args = backStackEntry.toRoute<AmusicRoute.CuratedPlaylistDetail>()
                            val curatedPlaylists by viewModel.curatedPlaylists.collectAsStateWithLifecycle()
                            val downloadingIds by viewModel.downloadingTrackIds.collectAsStateWithLifecycle()
                            val curated = curatedPlaylists.firstOrNull { it.id == args.curatedId }
                            if (curated != null) {
                                CuratedPlaylistDetailScreen(
                                    playlist = curated,
                                    currentTrackId = currentTrackId,
                                    isPlaying = isPlaying,
                                    downloadingIds = downloadingIds,
                                    onBack = { navController.popBackStack() },
                                    onPlayTrack = { track, queue ->
                                        ensureNotificationPermission()
                                        viewModel.playTrack(track, queue, preserveExplicitQueue = true)
                                    },
                                    onAddToQueue = viewModel::addToQueue,
                                    onShufflePlay = { tracks ->
                                        ensureNotificationPermission()
                                        viewModel.shufflePlayAll(tracks)
                                    },
                                    onSaveToLibrary = { viewModel.saveCuratedPlaylist(curated) },
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onOpenTrackOptions = { track ->
                                        optionsPlaylistId = null
                                        optionsTrack = track
                                    },
                                    onEnsureLoaded = { viewModel.ensureCuratedPlaylistLoaded(args.curatedId) }
                                )
                            } else {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    TextButton(onClick = { navController.popBackStack() }) {
                                        Text("Playlist unavailable · Go Back")
                                    }
                                }
                            }
                        }

                        composable<AmusicRoute.Wrapped> {
                            val wrappedStats by viewModel.wrappedStats.collectAsStateWithLifecycle()

                            WrappedScreen(
                                stats = wrappedStats,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }

                    // Bottom Overlay on Smartphones (< 600dp): Isolated MiniPlayerDockOverlay + Echo Floating Pill Bottom Navigation
                    if (!useTabletSidebar && !isPlayerExpanded) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.navigationBars)
                                .padding(bottom = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            MiniPlayerDockOverlay(
                                viewModel = viewModel,
                                hdAudioActive = hdAudioEnabled,
                                onOpenPlayer = { isPlayerExpanded = true }
                            )

                            if (isTopLevelRoute) {
                                Spacer(modifier = Modifier.height(4.dp))
                                EchoFloatingBottomNav(
                                    items = topNavItems,
                                    isSelected = { item ->
                                        currentDestination?.hasRoute(item.route::class) == true
                                    },
                                    onSelectItem = { item -> navigateTopLevel(item.route) },
                                    onOpenMore = { showMoreSheet = true }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Fullscreen Now Playing Overlay (isolated from NavHost & fast tween transition)
        AnimatedVisibility(
            visible = isPlayerExpanded && currentTrack != null,
            enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 6 },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(180)) { it / 6 }
        ) {
            ExpandedPlayerOverlay(
                viewModel = viewModel,
                playerStyle = settings.playerStyle,
                showAudioBadge = settings.showAudioQualityBadge,
                hdAudioEnabled = hdAudioEnabled,
                audioQualityBadge = settings.audioQuality.badgeLabel,
                favoriteIds = favoriteIds,
                showLyrics = playerShowLyrics,
                ambientMode = playerAmbientMode,
                onSetShowLyrics = { playerShowLyrics = it },
                onSetAmbientMode = { playerAmbientMode = it },
                onCollapse = { isPlayerExpanded = false },
                onStartAiRadio = {
                    ensureNotificationPermission()
                    viewModel.startAiRadio(it)
                },
                onSparkFlowWithVibe = { track, vibe ->
                    ensureNotificationPermission()
                    viewModel.sparkMusicFlow(track, vibe)
                },
                onOpenSongDna = { openSongDna(it) },
                onOpenOptions = {
                    optionsPlaylistId = null
                    optionsTrack = it
                },
                onShareTrack = { shareTrack(it) },
                onShareLyricLine = { t, line -> shareLyricQuote(t, line) },
                onOpenEqualizer = { showEqualizerDialog = true },
                onOpenTempoPitch = { showTempoPitchDialog = true }
            )
        }

        // Welcome to Arythm Splash Screen on Launch
        AnimatedVisibility(
            visible = showWelcomeSplash,
            exit = fadeOut(animationSpec = tween(durationMillis = 480))
        ) {
            WelcomeSplashOverlay(
                onFinished = { showWelcomeSplash = false }
            )
        }
    }

    // Launch Update Card — only shown when an update is published in Admin Panel or update.json
    val currentBanner = activeUpdateBanner
    if (!showWelcomeSplash && currentBanner != null) {
        LaunchUpdateCardDialog(
            banner = currentBanner,
            onDismiss = { viewModel.dismissUpdateCard() },
            onUpdateClick = {
                openWebsite(currentBanner.updateUrl)
            }
        )
    }

    // More / Account Sheet
    if (showMoreSheet) {
        val activeEqPreset by viewModel.activeEqualizerPreset.collectAsStateWithLifecycle()
        ModalBottomSheet(
            onDismissRequest = { showMoreSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
                    .testTag("more_bottom_sheet")
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.arythm_logo),
                            contentDescription = "Arythm Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(
                                text = "Arythm",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Developed by Ayush Raj",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(8.dp))

                MoreSheetItem(
                    icon = Icons.Filled.Psychology,
                    title = "TinyFish AI Mood Reader",
                    subtitle = "Mood curation & Song DNA",
                    onClick = { showMoreSheet = false; navigateTopLevel(AmusicRoute.AiHub) }
                )
                MoreSheetItem(
                    icon = Icons.Filled.History,
                    title = "Listening History",
                    subtitle = "Recently played & local history",
                    onClick = { showMoreSheet = false; navController.navigate(AmusicRoute.History) }
                )
                MoreSheetItem(
                    icon = Icons.Filled.Group,
                    title = "Listen Together",
                    subtitle = "Host or join a live listening room",
                    onClick = { showMoreSheet = false; navController.navigate(AmusicRoute.ListenTogether) }
                )
                MoreSheetItem(
                    icon = Icons.Filled.AutoAwesome,
                    title = "2026 Replay · Arythm Wrapped",
                    subtitle = "Your top artists, songs & minutes",
                    onClick = { showMoreSheet = false; navController.navigate(AmusicRoute.Wrapped) }
                )
                MoreSheetItem(
                    icon = Icons.Filled.Equalizer,
                    title = "HD Sound Studio & EQ",
                    subtitle = "${settings.audioQuality.badgeLabel} · ${activeEqPreset.title}",
                    onClick = { showMoreSheet = false; showEqualizerDialog = true }
                )
                MoreSheetItem(
                    icon = Icons.Filled.AutoAwesome,
                    title = "Home Flash Card Songs",
                    subtitle = "Choose your own songs on the Home carousel",
                    onClick = { showMoreSheet = false; showCustomizeCardsSheet = true }
                )
                MoreSheetItem(
                    icon = Icons.Filled.Language,
                    title = "Official Arythm Website",
                    subtitle = "arythm-ar.vercel.app",
                    onClick = { showMoreSheet = false; openWebsite() }
                )
                MoreSheetItem(
                    icon = Icons.Filled.Settings,
                    title = "Settings & Theme",
                    subtitle = "Appearance, streaming source & Admin Panel",
                    onClick = { showMoreSheet = false; navController.navigate(AmusicRoute.Settings) }
                )
            }
        }
    }

    // Custom Home Flash Cards Song Picker Sheet
    if (showCustomizeCardsSheet) {
        val customFlashCardTracks by viewModel.customFlashCardTracks.collectAsStateWithLifecycle()
        val trendingSongs by viewModel.trendingSongs.collectAsStateWithLifecycle()
        val favorites by viewModel.favorites.collectAsStateWithLifecycle()
        val recentHistory by viewModel.recentHistory.collectAsStateWithLifecycle()
        val localTracks by viewModel.localTracks.collectAsStateWithLifecycle()
        val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
        val searchFeed by viewModel.searchFeed.collectAsStateWithLifecycle()

        CustomizeFlashCardsSheet(
            customCardTracks = customFlashCardTracks,
            trendingSongs = trendingSongs,
            favorites = favorites,
            recentHistory = recentHistory,
            localTracks = localTracks,
            searchQuery = searchQuery,
            searchFeed = searchFeed,
            onSearchQueryChange = viewModel::onSearchQueryChanged,
            onSubmitSearch = viewModel::submitSearch,
            onAddTrack = viewModel::addTrackToFlashCards,
            onRemoveTrack = viewModel::removeTrackFromFlashCards,
            onMoveTrack = viewModel::moveFlashCardTrack,
            onClearCustom = viewModel::clearCustomFlashCards,
            onDismiss = { showCustomizeCardsSheet = false }
        )
    }

    // Select Favorite Singers Dialog
    if (showSelectSingersDialog) {
        val selectedSingers by viewModel.selectedSingers.collectAsStateWithLifecycle()
        SelectSingersDialog(
            currentSingers = selectedSingers,
            onSave = { updated ->
                viewModel.saveSelectedSingers(updated)
                showSelectSingersDialog = false
            },
            onDismiss = { showSelectSingersDialog = false }
        )
    }

    // Track Options Sheet
    optionsTrack?.let { selectedTrack ->
        val downloadedIds by viewModel.downloadedIds.collectAsStateWithLifecycle()
        val downloadingIds by viewModel.downloadingTrackIds.collectAsStateWithLifecycle()
        val customFlashCardTracks by viewModel.customFlashCardTracks.collectAsStateWithLifecycle()
        val syncedTrack = selectedTrack.copy(
            isFavorite = selectedTrack.id in favoriteIds,
            isDownloaded = selectedTrack.id in downloadedIds
        )
        val isPinned = customFlashCardTracks.any { it.id == syncedTrack.id }
        TrackOptionsSheet(
            track = syncedTrack,
            isDownloading = syncedTrack.id in downloadingIds,
            isPinnedToFlashCards = isPinned,
            onDismiss = { optionsTrack = null },
            onStartRadio = {
                ensureNotificationPermission()
                viewModel.startAiRadio(syncedTrack)
            },
            onPlayNext = { viewModel.playNext(syncedTrack) },
            onAddToQueue = { viewModel.addToQueue(syncedTrack) },
            onToggleFavorite = { viewModel.toggleFavorite(syncedTrack) },
            onAddToPlaylist = { trackForPlaylist = syncedTrack },
            onToggleFlashCard = {
                if (isPinned) {
                    viewModel.removeTrackFromFlashCards(syncedTrack.id)
                } else {
                    viewModel.addTrackToFlashCards(syncedTrack)
                }
            },
            onShare = { shareTrack(syncedTrack) },
            onViewArtist = {
                isPlayerExpanded = false
                navigateTopLevel(AmusicRoute.Search)
                viewModel.submitSearch(syncedTrack.artist)
            },
            onOpenSongDna = { openSongDna(syncedTrack) },
            onOpenAmbientMode = {
                ensureNotificationPermission()
                if (viewModel.playerState.value.currentTrack?.id != syncedTrack.id) {
                    viewModel.playTrack(syncedTrack, listOf(syncedTrack))
                }
                playerShowLyrics = false
                playerAmbientMode = true
                isPlayerExpanded = true
            },
            onShowLyrics = {
                ensureNotificationPermission()
                if (viewModel.playerState.value.currentTrack?.id != syncedTrack.id) {
                    viewModel.playTrack(syncedTrack, listOf(syncedTrack))
                }
                playerAmbientMode = false
                playerShowLyrics = true
                isPlayerExpanded = true
            },
            onDownloadOrDelete = {
                if (syncedTrack.isDownloaded) {
                    viewModel.deleteDownload(syncedTrack)
                } else {
                    viewModel.downloadTrack(syncedTrack)
                }
            },
            onOpenListenTogether = {
                isPlayerExpanded = false
                navController.navigate(AmusicRoute.ListenTogether)
            },
            onShowDetails = { detailsTrack = syncedTrack },
            onOpenEqualizer = { showEqualizerDialog = true },
            onOpenAdvancedTempoPitch = { showTempoPitchDialog = true },
            onRemoveFromPlaylist = optionsPlaylistId?.let { plId ->
                { viewModel.removeTrackFromPlaylist(plId, syncedTrack.id) }
            }
        )
    }

    val activeAlbumDetail by viewModel.activeAlbumDetail.collectAsStateWithLifecycle()
    val isLoadingAlbumTracks by viewModel.isLoadingAlbumTracks.collectAsStateWithLifecycle()
    activeAlbumDetail?.let { album ->
        val savedAlbums by viewModel.savedAlbums.collectAsStateWithLifecycle()
        val savedAlbumKeys = remember(savedAlbums) {
            savedAlbums.flatMap { listOf(it.id, it.title.trim().lowercase()) }.toSet()
        }
        val isSaved = album.id in savedAlbumKeys || album.title.trim().lowercase() in savedAlbumKeys
        val downloadingIds by viewModel.downloadingTrackIds.collectAsStateWithLifecycle()

        AlbumDetailSheet(
            album = album,
            currentTrackId = currentTrackId,
            isPlaying = isPlaying,
            downloadingIds = downloadingIds,
            isSaved = isSaved,
            isLoadingTracks = isLoadingAlbumTracks,
            onToggleSaveAlbum = viewModel::toggleSaveAlbum,
            onDismiss = viewModel::dismissAlbum,
            onPlayTrack = { track, queue ->
                ensureNotificationPermission()
                viewModel.playTrack(track, queue, preserveExplicitQueue = true)
            },
            onShufflePlay = { tracks ->
                ensureNotificationPermission()
                viewModel.shufflePlayAll(tracks)
            },
            onToggleFavorite = viewModel::toggleFavorite,
            onAddToQueue = viewModel::addToQueue,
            onOpenTrackOptions = { track ->
                optionsPlaylistId = null
                optionsTrack = track
            }
        )
    }

    // TinyFish AI Song DNA Sheet
    showSongDnaTrack?.let { dnaTrack ->
        val songDnaState by viewModel.songDnaState.collectAsStateWithLifecycle()
        SongDnaSheet(
            track = dnaTrack,
            state = songDnaState,
            isSeedFavorite = dnaTrack.id in favoriteIds,
            onRetry = { viewModel.loadSongDna(dnaTrack) },
            onPlaySimilar = { similar, queue ->
                ensureNotificationPermission()
                viewModel.playTrack(similar, queue)
                showSongDnaTrack = null
                viewModel.resetSongDna()
            },
            onAddToQueue = viewModel::addToQueue,
            onToggleFavorite = viewModel::toggleFavorite,
            onStartAiRadio = { seed ->
                ensureNotificationPermission()
                viewModel.startAiRadio(seed)
            },
            onPlayNext = viewModel::playNext,
            onDismiss = {
                showSongDnaTrack = null
                viewModel.resetSongDna()
            }
        )
    }

    // Full HD Sound Studio & 5-Band Equalizer Sheet
    if (showEqualizerDialog) {
        val hdConfig by viewModel.hdAudioConfig.collectAsStateWithLifecycle()
        val audioDiagnostics by viewModel.audioDiagnostics.collectAsStateWithLifecycle()
        HdSoundStudioSheet(
            hdConfig = hdConfig,
            diagnostics = audioDiagnostics,
            selectedQuality = settings.audioQuality,
            onUpdateHdConfig = viewModel::updateHdAudioConfig,
            onSelectQuality = viewModel::setAudioQuality,
            onDismiss = { showEqualizerDialog = false }
        )
    }

    // Advanced Tempo & Pitch Dialog
    if (showTempoPitchDialog) {
        val currentSnapshot = viewModel.playerState.value
        var draftSpeed by remember(currentSnapshot.playbackSpeed) { mutableFloatStateOf(currentSnapshot.playbackSpeed) }
        var draftPitch by remember(currentSnapshot.playbackPitch) { mutableFloatStateOf(currentSnapshot.playbackPitch) }

        AlertDialog(
            onDismissRequest = { showTempoPitchDialog = false },
            title = { Text("Tempo & Pitch") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = String.format("Playback Tempo: %.2fx", draftSpeed),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(
                        value = draftSpeed,
                        onValueChange = {
                            draftSpeed = it
                            viewModel.setPlaybackParameters(draftSpeed, draftPitch)
                        },
                        valueRange = 0.5f..2.0f
                    )
                    Text(
                        text = String.format("Audio Pitch: %.2fx", draftPitch),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(
                        value = draftPitch,
                        onValueChange = {
                            draftPitch = it
                            viewModel.setPlaybackParameters(draftSpeed, draftPitch)
                        },
                        valueRange = 0.5f..1.5f
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(
                            onClick = {
                                draftSpeed = 0.85f
                                draftPitch = 0.85f
                                viewModel.setPlaybackParameters(0.85f, 0.85f)
                            },
                            label = { Text("Slowed 0.85x") }
                        )
                        AssistChip(
                            onClick = {
                                draftSpeed = 1.2f
                                draftPitch = 1.15f
                                viewModel.setPlaybackParameters(1.2f, 1.15f)
                            },
                            label = { Text("Nightcore") }
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        draftSpeed = 1.0f
                        draftPitch = 1.0f
                        viewModel.setPlaybackParameters(1.0f, 1.0f)
                    }
                ) {
                    Text("Reset")
                }
            },
            confirmButton = {
                Button(onClick = { showTempoPitchDialog = false }) { Text("Done") }
            }
        )
    }

    // Song Details Dialog
    detailsTrack?.let { infoTrack ->
        AlertDialog(
            onDismissRequest = { detailsTrack = null },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ArtworkImage(
                        artworkUrl = infoTrack.artworkUrl,
                        contentDescription = infoTrack.title,
                        modifier = Modifier.size(48.dp),
                        cornerRadius = 10.dp,
                        maxSizePx = 160
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Song Details",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = infoTrack.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SongMetadataRow("Artist", infoTrack.artist)
                    if (infoTrack.album.isNotBlank()) SongMetadataRow("Album", infoTrack.album)
                    SongMetadataRow("Genre", infoTrack.genre)
                    if (infoTrack.durationSec > 0) SongMetadataRow("Duration", formatDurationSec(infoTrack.durationSec))
                    SongMetadataRow("Source", infoTrack.source.label)
                    SongMetadataRow("Storage", if (infoTrack.isDownloaded) "Saved offline on device" else "Cloud HD stream")
                }
            },
            confirmButton = {
                Button(onClick = { detailsTrack = null }, shape = CircleShape) { Text("Close") }
            }
        )
    }

    // Add to Playlist Dialog
    trackForPlaylist?.let { pendingTrack ->
        val playlists by viewModel.playlists.collectAsStateWithLifecycle()
        AddToPlaylistDialog(
            playlists = playlists,
            onDismiss = { trackForPlaylist = null },
            onSelectPlaylist = { playlist ->
                viewModel.addTrackToPlaylist(playlist.id, playlist.name, pendingTrack)
            },
            onCreateNew = { showCreatePlaylistDialog = true }
        )
    }

    // Create Playlist Dialog
    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylistDialog = false },
            onCreate = { name, desc -> viewModel.createPlaylist(name, desc) }
        )
    }
}

@Composable
private fun TabletSidebarOverlay(
    navItems: List<TabletSidebarNavItem>,
    isMoreSelected: Boolean,
    onOpenMore: () -> Unit,
    viewModel: AmusicViewModel,
    favoriteIds: Set<String>,
    sidebarWidth: Dp,
    onOpenPlayer: () -> Unit
) {
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val isFavorite = playerState.currentTrack?.id in favoriteIds
    SpotifyTabletSidebar(
        navItems = navItems,
        isMoreSelected = isMoreSelected,
        onOpenMore = onOpenMore,
        playerState = playerState,
        positionMsFlow = viewModel.playbackPositionMs,
        isFavorite = isFavorite,
        onToggleFavorite = viewModel::toggleFavorite,
        onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
        onPrevious = { viewModel.playbackController.skipPrevious() },
        onNext = { viewModel.playbackController.skipNext() },
        onSeekTo = { viewModel.playbackController.seekTo(it) },
        onOpenPlayer = onOpenPlayer,
        sidebarWidth = sidebarWidth,
        modifier = Modifier
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    )
}

@Composable
private fun MiniPlayerDockOverlay(
    viewModel: AmusicViewModel,
    hdAudioActive: Boolean,
    onOpenPlayer: () -> Unit
) {
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    if (playerState.currentTrack != null) {
        MiniPlayerBar(
            playerState = playerState,
            positionMsFlow = viewModel.playbackPositionMs,
            hdAudioActive = hdAudioActive,
            onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
            onPrevious = { viewModel.playbackController.skipPrevious() },
            onNext = { viewModel.playbackController.skipNext() },
            onOpenPlayer = onOpenPlayer
        )
    }
}

@Composable
private fun ExpandedPlayerOverlay(
    viewModel: AmusicViewModel,
    playerStyle: com.example.model.PlayerStyle,
    showAudioBadge: Boolean,
    hdAudioEnabled: Boolean,
    audioQualityBadge: String,
    favoriteIds: Set<String>,
    showLyrics: Boolean,
    ambientMode: Boolean,
    onSetShowLyrics: (Boolean) -> Unit,
    onSetAmbientMode: (Boolean) -> Unit,
    onCollapse: () -> Unit,
    onStartAiRadio: (Track) -> Unit,
    onSparkFlowWithVibe: (Track, String?) -> Unit,
    onOpenSongDna: (Track) -> Unit,
    onOpenOptions: (Track) -> Unit,
    onShareTrack: (Track) -> Unit,
    onShareLyricLine: (Track, String) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenTempoPitch: () -> Unit
) {
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()
    val translationState by viewModel.translationState.collectAsStateWithLifecycle()
    val downloadedIds by viewModel.downloadedIds.collectAsStateWithLifecycle()
    val downloadingIds by viewModel.downloadingTrackIds.collectAsStateWithLifecycle()
    val activeTrack = playerState.currentTrack ?: return
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize()
    ) {
        PlayerScreen(
            playerState = playerState,
            positionMsFlow = viewModel.playbackPositionMs,
            playerStyle = playerStyle,
            showAudioBadge = showAudioBadge,
            hdAudioEnabled = hdAudioEnabled,
            audioQualityBadge = audioQualityBadge,
            lyricsState = lyricsState,
            translationState = translationState,
            isFavorite = activeTrack.id in favoriteIds,
            isDownloaded = activeTrack.id in downloadedIds,
            isDownloading = activeTrack.id in downloadingIds,
            downloadedIds = downloadedIds,
            downloadingIds = downloadingIds,
            showLyrics = showLyrics,
            ambientMode = ambientMode,
            onSetShowLyrics = onSetShowLyrics,
            onSetAmbientMode = onSetAmbientMode,
            onCollapse = {
                if (playerState.contentMode == PlayerContentMode.VIDEO) {
                    viewModel.setPlayerContentMode(PlayerContentMode.SONG)
                }
                onCollapse()
            },
            onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
            onSeekTo = { viewModel.playbackController.seekTo(it) },
            onSkipNext = { viewModel.playbackController.skipNext() },
            onSkipPrevious = { viewModel.playbackController.skipPrevious() },
            onToggleShuffle = { viewModel.playbackController.toggleShuffle() },
            onCycleRepeat = { viewModel.playbackController.cycleRepeatMode() },
            onSelectContentMode = viewModel::setPlayerContentMode,
            onRefreshYouTubeVideo = { viewModel.playbackController.refreshYouTubeVideo() },
            onTryNextVideoCandidate = { viewModel.playbackController.tryNextVideoCandidate() },
            onSetPlaybackSpeed = { speed ->
                viewModel.setPlaybackParameters(speed, playerState.playbackPitch)
            },
            onStartAiRadio = onStartAiRadio,
            onSparkFlowWithVibe = onSparkFlowWithVibe,
            onOpenSongDna = onOpenSongDna,
            onOpenOptions = onOpenOptions,
            onShareTrack = onShareTrack,
            onShareLyricLine = onShareLyricLine,
            onToggleFavorite = viewModel::toggleFavorite,
            onDownloadTrack = viewModel::downloadTrack,
            onOpenEqualizer = onOpenEqualizer,
            onOpenTempoPitch = onOpenTempoPitch,
            onSelectSleepTimer = viewModel::setSleepTimer,
            onJumpToQueueIndex = { viewModel.playbackController.jumpToQueueIndex(it) },
            onRemoveQueueIndex = { viewModel.playbackController.removeFromQueue(it) },
            onMoveQueueItem = viewModel::moveQueueItem,
            onClearUpcomingQueue = viewModel::clearUpcomingQueue,
            onShuffleUpcomingQueue = viewModel::shuffleUpcomingQueue,
            onFillAiQueue = viewModel::fillQueueTo25WithAi,
            onSaveQueueAsPlaylist = { playlistName ->
                viewModel.saveQueueAsPlaylist(playlistName, playerState.queue)
            },
            onToggleAutoQueue = viewModel::setAutoCreateQueue,
            onRetryLyrics = viewModel::fetchLyricsForTrack,
            onTranslateLyrics = viewModel::translateCurrentLyrics,
            onClearTranslation = viewModel::clearTranslation
        )
    }
}

@Composable
private fun EchoFloatingBottomNav(
    items: List<TopNavItem>,
    isSelected: (TopNavItem) -> Boolean,
    onSelectItem: (TopNavItem) -> Unit,
    onOpenMore: () -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
        tonalElevation = 8.dp,
        shadowElevation = 14.dp,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.horizontalGradient(
                listOf(
                    Color.White.copy(alpha = 0.16f),
                    primaryColor.copy(alpha = 0.36f),
                    tertiaryColor.copy(alpha = 0.24f),
                    Color.White.copy(alpha = 0.12f)
                )
            )
        ),
        modifier = Modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("floating_bottom_nav")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val selected = isSelected(item)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (selected) {
                                Brush.horizontalGradient(
                                    listOf(
                                        primaryColor.copy(alpha = 0.24f),
                                        tertiaryColor.copy(alpha = 0.18f)
                                    )
                                )
                            } else {
                                Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                            }
                        )
                        .clickable { onSelectItem(item) }
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                        .testTag(item.testTag)
                ) {
                    Icon(
                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = item.label,
                        tint = if (selected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onOpenMore)
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .testTag("nav_more")
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreHoriz,
                    contentDescription = "More",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "More",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun MoreSheetItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SongMetadataRow(label: String, value: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LaunchUpdateCardDialog(
    banner: ActiveUpdateBanner,
    onDismiss: () -> Unit,
    onUpdateClick: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        BackHandler(onBack = onDismiss)
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 10.dp,
            shadowElevation = 16.dp,
            modifier = Modifier
                .padding(20.dp)
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .testTag("launch_update_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                    MaterialTheme.colorScheme.tertiary.copy(alpha = 0.22f)
                                )
                            )
                        )
                        .padding(start = 20.dp, top = 16.dp, bottom = 20.dp, end = 12.dp)
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .minimumInteractiveComponentSize()
                            .testTag("update_card_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close update popup",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 44.dp, top = 4.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.arythm_logo),
                            contentDescription = "Arythm Update Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Text(
                                    text = "New Version · v${banner.versionName}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = banner.title,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = banner.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Language,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = banner.updateUrl,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Button(
                        onClick = onUpdateClick,
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("update_card_update_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SystemUpdate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Update")
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectSingersDialog(
    currentSingers: List<String>,
    onSave: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var singersList by remember { mutableStateOf(currentSingers) }
    var newSingerInput by remember { mutableStateOf("") }

    val popularSuggestions = listOf("Kaka", "Zain Zohaib", "Arijit Singh", "Karan Aujla", "Lakisha Rani", "Shreya Ghoshal", "Darshan Raval", "Jubin Nautiyal", "Diljit Dosanjh", "A.R. Rahman")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Favorite Singers") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Add or pick your favorite singers to customize your Home similar shelves.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newSingerInput,
                        onValueChange = { newSingerInput = it },
                        label = { Text("Add custom singer") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_singer_input")
                    )
                    Button(
                        onClick = {
                            val clean = newSingerInput.trim()
                            if (clean.isNotBlank() && clean !in singersList) {
                                singersList = singersList + clean
                                newSingerInput = ""
                            }
                        },
                        modifier = Modifier.testTag("add_singer_btn")
                    ) {
                        Text("Add")
                    }
                }

                Text(
                    text = "CURRENTLY SELECTED (${singersList.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    singersList.forEach { singer ->
                        AssistChip(
                            onClick = {
                                if (singersList.size > 1) {
                                    singersList = singersList.filterNot { it.equals(singer, ignoreCase = true) }
                                }
                            },
                            label = { Text(singer) },
                            trailingIcon = {
                                Icon(Icons.Filled.Close, contentDescription = "Remove $singer", modifier = Modifier.size(14.dp))
                            },
                            modifier = Modifier.testTag("selected_singer_chip_${singer.lowercase().replace(" ", "_")}")
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                Text(
                    text = "POPULAR SUGGESTIONS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    popularSuggestions.filter { sug -> singersList.none { it.equals(sug, ignoreCase = true) } }.forEach { sug ->
                        AssistChip(
                            onClick = { singersList = singersList + sug },
                            label = { Text("+ $sug") },
                            modifier = Modifier.testTag("suggest_singer_${sug.lowercase().replace(" ", "_")}")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(singersList) },
                modifier = Modifier.testTag("save_singers_btn")
            ) {
                Text("Save & Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}


