package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AlbumCollection
import com.example.model.Playlist
import com.example.model.Track
import com.example.ui.components.AlbumCardHorizontal
import com.example.ui.components.AlbumDetailSheet
import com.example.ui.components.ArtworkImage
import com.example.ui.components.TrackListItem
import com.example.ui.theme.SyneFontFamily
import java.io.File
import java.util.Locale

enum class LibraryTab(val label: String) {
    PLAYLISTS("Playlists"),
    ALBUMS("Albums"),
    LIKED("Liked"),
    DOWNLOADS("Offline"),
    LOCAL("Local Audio"),
    HISTORY("History")
}

@Composable
fun LibraryScreen(
    playlists: List<Playlist>,
    favorites: List<Track>,
    downloads: List<Track>,
    localTracks: List<Track>,
    recentHistory: List<Track>,
    savedAlbums: List<AlbumCollection> = emptyList(),
    libraryAlbums: List<AlbumCollection> = emptyList(),
    currentTrackId: String?,
    isPlaying: Boolean,
    downloadingIds: Set<String>,
    onImportLocalUris: (List<Uri>) -> Unit,
    onCreatePlaylistClick: () -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onToggleSaveAlbum: (AlbumCollection) -> Unit = {},
    onOpenWrapped: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onAddToQueue: (Track) -> Unit = {},
    onShufflePlay: (List<Track>) -> Unit = {},
    onToggleFavorite: (Track) -> Unit,
    onOpenTrackOptions: (Track) -> Unit,
    onClearHistory: () -> Unit,
    onOpenSearch: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableStateOf(LibraryTab.PLAYLISTS) }
    var playlistsGridView by rememberSaveable { mutableStateOf(false) }
    var albumsListView by rememberSaveable { mutableStateOf(false) }
    var selectedAlbum by remember { mutableStateOf<AlbumCollection?>(null) }
    val savedAlbumKeys = remember(savedAlbums) {
        savedAlbums.flatMap { listOf(it.id, it.title.trim().lowercase()) }.toSet()
    }

    // Play-policy compliant zero-permission SAF picker for local device audio files
    val localAudioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onImportLocalUris(uris)
            selectedTab = LibraryTab.LOCAL
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isTablet = maxWidth >= 600.dp
        val isExpandedTablet = maxWidth >= 840.dp
        val hPad = if (isTablet) 24.dp else 16.dp
        val gridColumns = when {
            isExpandedTablet -> 4
            isTablet -> 3
            else -> 2
        }
        val bottomPad = if (isTablet) 40.dp else 180.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("library_screen"),
            contentPadding = PaddingValues(bottom = bottomPad)
        ) {
            item(key = "library_header", contentType = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = hPad, end = if (isTablet) 20.dp else 12.dp, top = 8.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.arythm_logo),
                            contentDescription = "Arythm Profile",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Your Library",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = SyneFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = onOpenSearch,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("library_search_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = "Search library and music"
                            )
                        }
                        IconButton(
                            onClick = { localAudioPicker.launch(arrayOf("audio/*")) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("import_local_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FolderOpen,
                                contentDescription = "Import local audio"
                            )
                        }
                        IconButton(
                            onClick = onCreatePlaylistClick,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("create_playlist_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "New Playlist"
                            )
                        }
                    }
                }
            }

            // Spotify Filter Pills
            item(key = "library_tabs", contentType = "tabs") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = hPad),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(LibraryTab.entries, key = { it.name }) { tab ->
                        FilterChip(
                            selected = tab == selectedTab,
                            onClick = { selectedTab = tab },
                            label = {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                                )
                            },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ),
                            border = null,
                            modifier = Modifier.testTag("library_tab_${tab.name.lowercase()}")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Spotify "Recents" Sort + Grid/List View Toggle Bar
            if (selectedTab == LibraryTab.PLAYLISTS || selectedTab == LibraryTab.ALBUMS) {
                item(key = "library_sort_toggle", contentType = "sort_toggle") {
                    val isCurrentlyGrid = if (selectedTab == LibraryTab.ALBUMS) !albumsListView else playlistsGridView
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = hPad, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.SwapVert,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (selectedTab == LibraryTab.ALBUMS) "Albums · Recents" else "Recents",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = {
                                if (selectedTab == LibraryTab.ALBUMS) {
                                    albumsListView = !albumsListView
                                } else {
                                    playlistsGridView = !playlistsGridView
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("library_view_mode_toggle")
                        ) {
                            Icon(
                                imageVector = if (isCurrentlyGrid) Icons.AutoMirrored.Filled.List else Icons.Filled.GridView,
                                contentDescription = if (isCurrentlyGrid) "Switch to list view" else "Switch to grid view",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // YouTube Music style Recent Activity Horizontal Carousel
            if (libraryAlbums.isNotEmpty() && selectedTab == LibraryTab.PLAYLISTS) {
                item(key = "library_recent_activity", contentType = "recent_activity") {
                    Text(
                        text = "Recent activity",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = hPad, vertical = 6.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = hPad),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("library_recent_activity_row")
                    ) {
                        items(libraryAlbums.take(10), key = { "rec_alb_${it.id}_${it.title}" }) { album ->
                            AlbumCardHorizontal(
                                album = album,
                                onClick = { selectedAlbum = album }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }

            when (selectedTab) {
                LibraryTab.ALBUMS -> {
                    if (libraryAlbums.isEmpty()) {
                        item(key = "empty_albums") {
                            EmptyLibraryCard(
                                icon = Icons.Filled.Album,
                                title = "No music albums yet",
                                subtitle = "Play tracks on Home or save any album to see your YouTube Music style Albums collection here."
                            )
                        }
                    } else if (albumsListView) {
                        items(libraryAlbums, key = { "alb_list_${it.id}_${it.title}" }) { album ->
                            val isSaved = album.id in savedAlbumKeys || album.title.trim().lowercase() in savedAlbumKeys
                            SpotifyAlbumListRow(
                                album = album,
                                isSaved = isSaved,
                                horizontalPadding = hPad,
                                onClick = { selectedAlbum = album }
                            )
                        }
                    } else {
                        val albumRows = libraryAlbums.chunked(gridColumns)
                        items(albumRows, key = { row -> "alb_row_" + row.joinToString("_") { it.id } }) { rowAlbums ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = hPad, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                rowAlbums.forEach { album ->
                                    val isSaved = album.id in savedAlbumKeys || album.title.trim().lowercase() in savedAlbumKeys
                                    LibraryAlbumGridCard(
                                        album = album,
                                        isSaved = isSaved,
                                        onClick = { selectedAlbum = album },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(gridColumns - rowAlbums.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                LibraryTab.PLAYLISTS -> {
                    if (playlistsGridView) {
                        item(key = "library_pinned_grid") {
                            val pinnedEntries = listOf(
                                Triple("Liked Songs", "${favorites.size} songs", LibraryTab.LIKED),
                                Triple("Music Albums", "${libraryAlbums.size} albums", LibraryTab.ALBUMS),
                                Triple("Offline Saved", "${downloads.size} cached", LibraryTab.DOWNLOADS),
                                Triple("Local Audio", "${localTracks.size} files", LibraryTab.LOCAL)
                            )
                            val pinnedRows = pinnedEntries.chunked(gridColumns)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = hPad, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pinnedRows.forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        rowItems.forEach { (title, count, targetTab) ->
                                            LibrarySummaryTile(
                                                title = title,
                                                count = count,
                                                icon = when (targetTab) {
                                                    LibraryTab.LIKED -> Icons.Filled.Favorite
                                                    LibraryTab.ALBUMS -> Icons.Filled.Album
                                                    LibraryTab.DOWNLOADS -> Icons.Filled.DownloadDone
                                                    else -> Icons.Filled.AudioFile
                                                },
                                                accent = when (targetTab) {
                                                    LibraryTab.LIKED -> Color(0xFF7C3AED)
                                                    LibraryTab.ALBUMS -> MaterialTheme.colorScheme.primary
                                                    LibraryTab.DOWNLOADS -> MaterialTheme.colorScheme.tertiary
                                                    else -> MaterialTheme.colorScheme.secondary
                                                },
                                                onClick = { selectedTab = targetTab },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .then(
                                                        if (targetTab == LibraryTab.ALBUMS) Modifier.testTag("library_tile_albums") else Modifier
                                                    )
                                            )
                                        }
                                        repeat(gridColumns - rowItems.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Spotify-style Pinned Collection Rows
                        item(key = "pinned_liked_songs") {
                            SpotifyPinnedRow(
                                title = "Liked Songs",
                                subtitle = "Playlist · ${favorites.size} song${if (favorites.size == 1) "" else "s"}",
                                icon = Icons.Filled.Favorite,
                                gradient = listOf(Color(0xFF5B21B6), Color(0xFF8B5CF6), Color(0xFF22D3EE)),
                                isPinned = true,
                                horizontalPadding = hPad,
                                onClick = { selectedTab = LibraryTab.LIKED }
                            )
                        }
                        item(key = "pinned_albums") {
                            SpotifyPinnedRow(
                                title = "Music Albums",
                                subtitle = "Collection · ${libraryAlbums.size} album${if (libraryAlbums.size == 1) "" else "s"}",
                                icon = Icons.Filled.Album,
                                gradient = listOf(Color(0xFF0F766E), Color(0xFF14B8A6)),
                                isPinned = true,
                                horizontalPadding = hPad,
                                onClick = { selectedTab = LibraryTab.ALBUMS },
                                modifier = Modifier.testTag("library_tile_albums")
                            )
                        }
                        item(key = "pinned_downloads") {
                            SpotifyPinnedRow(
                                title = "Offline Saved",
                                subtitle = "Downloads · ${downloads.size} cached",
                                icon = Icons.Filled.DownloadDone,
                                gradient = listOf(Color(0xFF047857), Color(0xFF10B981)),
                                isPinned = false,
                                horizontalPadding = hPad,
                                onClick = { selectedTab = LibraryTab.DOWNLOADS }
                            )
                        }
                        item(key = "pinned_local_audio") {
                            SpotifyPinnedRow(
                                title = "Local Audio",
                                subtitle = "Device files · ${localTracks.size} file${if (localTracks.size == 1) "" else "s"}",
                                icon = Icons.Filled.AudioFile,
                                gradient = listOf(Color(0xFFB45309), Color(0xFFF59E0B)),
                                isPinned = false,
                                horizontalPadding = hPad,
                                onClick = { selectedTab = LibraryTab.LOCAL }
                            )
                        }
                        item(key = "pinned_wrapped") {
                            SpotifyPinnedRow(
                                title = "Arythm Wrapped · 2026 Replay",
                                subtitle = "Your listening insights & top stats",
                                icon = Icons.Filled.AutoAwesome,
                                gradient = listOf(Color(0xFFBE185D), Color(0xFFD946EF)),
                                isPinned = false,
                                horizontalPadding = hPad,
                                onClick = onOpenWrapped
                            )
                        }
                    }

                    if (playlists.isEmpty()) {
                        item(key = "empty_playlists") {
                            EmptyLibraryCard(
                                icon = Icons.AutoMirrored.Filled.QueueMusic,
                                title = "No custom playlists yet",
                                subtitle = "Tap \"+\" above to build your first Arythm playlist."
                            )
                        }
                    } else if (playlistsGridView) {
                        val playlistRows = playlists.chunked(gridColumns)
                        items(playlistRows, key = { row -> "pl_grid_" + row.joinToString("_") { it.id.toString() } }) { rowPlaylists ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = hPad, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                rowPlaylists.forEach { playlist ->
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable { onOpenPlaylist(playlist) }
                                            .testTag("playlist_card_${playlist.id}")
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            ArtworkImage(
                                                artworkUrl = playlist.coverUrl,
                                                contentDescription = playlist.name,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(140.dp),
                                                cornerRadius = 12.dp,
                                                maxSizePx = 360
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(
                                                text = playlist.name,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Playlist · ${playlist.trackCount} songs",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                repeat(gridColumns - rowPlaylists.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        items(playlists, key = { "pl_${it.id}" }) { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenPlaylist(playlist) }
                                    .padding(horizontal = hPad, vertical = 7.dp)
                                    .testTag("playlist_card_${playlist.id}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArtworkImage(
                                    artworkUrl = playlist.coverUrl,
                                    contentDescription = playlist.name,
                                    modifier = Modifier.size(56.dp),
                                    cornerRadius = 10.dp,
                                    maxSizePx = 200
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = playlist.name,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append("Playlist · ${playlist.trackCount} song${if (playlist.trackCount == 1) "" else "s"}")
                                            if (playlist.description.isNotBlank()) {
                                                append(" · ")
                                                append(playlist.description)
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onDeletePlaylist(playlist.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Delete playlist",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

            LibraryTab.LIKED -> {
                if (favorites.isEmpty()) {
                    item {
                        EmptyLibraryCard(
                            icon = Icons.Filled.Favorite,
                            title = "No liked songs yet",
                            subtitle = "Heart any track from Home, Search, or the Player to keep it here."
                        )
                    }
                } else {
                    item {
                        LibraryPlayShuffleRow(
                            subtitle = "${favorites.size} liked song${if (favorites.size == 1) "" else "s"}",
                            onPlayAll = { favorites.firstOrNull()?.let { onPlayTrack(it, favorites) } },
                            onShuffleAll = { onShufflePlay(favorites) }
                        )
                    }
                    items(favorites, key = { "fav_${it.id}" }) { track ->
                        Box(modifier = Modifier.padding(horizontal = 8.dp)) {
                            TrackListItem(
                                track = track,
                                isCurrentTrack = track.id == currentTrackId,
                                isPlaying = isPlaying,
                                isDownloading = track.id in downloadingIds,
                                onClick = { onPlayTrack(track, favorites) },
                                onFavoriteClick = { onToggleFavorite(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                onMoreClick = { onOpenTrackOptions(track) }
                            )
                        }
                    }
                }
            }

            LibraryTab.DOWNLOADS -> {
                if (downloads.isEmpty()) {
                    item {
                        EmptyLibraryCard(
                            icon = Icons.Filled.DownloadDone,
                            title = "No offline downloads yet",
                            subtitle = "Download any streamed track from its options menu or player to listen offline."
                        )
                    }
                } else {
                    item {
                        val totalBytes = remember(downloads) {
                            downloads.sumOf { t ->
                                t.localPath?.let { path -> runCatching { File(path).length() }.getOrDefault(0L) } ?: 0L
                            }
                        }
                        val sizeMb = totalBytes / (1024.0 * 1024.0)
                        LibraryPlayShuffleRow(
                            subtitle = String.format(Locale.US, "%d offline · %.1f MB cached", downloads.size, sizeMb),
                            onPlayAll = { downloads.firstOrNull()?.let { onPlayTrack(it, downloads) } },
                            onShuffleAll = { onShufflePlay(downloads) }
                        )
                    }
                    items(downloads, key = { "dl_${it.id}" }) { track ->
                        Box(modifier = Modifier.padding(horizontal = 8.dp)) {
                            TrackListItem(
                                track = track,
                                isCurrentTrack = track.id == currentTrackId,
                                isPlaying = isPlaying,
                                isDownloading = track.id in downloadingIds,
                                onClick = { onPlayTrack(track, downloads) },
                                onFavoriteClick = { onToggleFavorite(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                onMoreClick = { onOpenTrackOptions(track) }
                            )
                        }
                    }
                }
            }

            LibraryTab.LOCAL -> {
                if (localTracks.isEmpty()) {
                    item {
                        EmptyLibraryCard(
                            icon = Icons.Filled.LibraryMusic,
                            title = "Play your local MP3, FLAC & WAV files",
                            subtitle = "Tap \"Import\" to select audio files directly from your device storage."
                        )
                    }
                } else {
                    item {
                        LibraryPlayShuffleRow(
                            subtitle = "${localTracks.size} device file${if (localTracks.size == 1) "" else "s"}",
                            onPlayAll = { localTracks.firstOrNull()?.let { onPlayTrack(it, localTracks) } },
                            onShuffleAll = { onShufflePlay(localTracks) }
                        )
                    }
                    items(localTracks, key = { "loc_${it.id}" }) { track ->
                        Box(modifier = Modifier.padding(horizontal = 8.dp)) {
                            TrackListItem(
                                track = track,
                                isCurrentTrack = track.id == currentTrackId,
                                isPlaying = isPlaying,
                                isDownloading = false,
                                onClick = { onPlayTrack(track, localTracks) },
                                onFavoriteClick = { onToggleFavorite(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                onMoreClick = { onOpenTrackOptions(track) }
                            )
                        }
                    }
                }
            }

            LibraryTab.HISTORY -> {
                if (recentHistory.isEmpty()) {
                    item {
                        EmptyLibraryCard(
                            icon = Icons.Filled.History,
                            title = "No playback history yet",
                            subtitle = "Tracks you play automatically appear here and feed your Arythm Wrapped stats."
                        )
                    }
                } else {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.End
                        ) {
                            OutlinedButton(onClick = onClearHistory) {
                                Text("Clear History")
                            }
                        }
                    }
                    items(recentHistory, key = { "hist_${it.id}" }) { track ->
                        Box(modifier = Modifier.padding(horizontal = 8.dp)) {
                            TrackListItem(
                                track = track,
                                isCurrentTrack = track.id == currentTrackId,
                                isPlaying = isPlaying,
                                isDownloading = track.id in downloadingIds,
                                onClick = { onPlayTrack(track, recentHistory) },
                                onFavoriteClick = { onToggleFavorite(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                onMoreClick = { onOpenTrackOptions(track) }
                            )
                        }
                    }
                }
            }
            }
        }

        selectedAlbum?.let { album ->
            val isSaved = album.id in savedAlbumKeys || album.title.trim().lowercase() in savedAlbumKeys
            AlbumDetailSheet(
                album = album,
                currentTrackId = currentTrackId,
                isPlaying = isPlaying,
                downloadingIds = downloadingIds,
                isSaved = isSaved,
                onToggleSaveAlbum = onToggleSaveAlbum,
                onDismiss = { selectedAlbum = null },
                onPlayTrack = { track, queue -> onPlayTrack(track, queue) },
                onShufflePlay = onShufflePlay,
                onToggleFavorite = onToggleFavorite,
                onAddToQueue = onAddToQueue,
                onOpenTrackOptions = onOpenTrackOptions
            )
        }
    }
}

@Composable
private fun LibraryAlbumGridCard(
    album: AlbumCollection,
    isSaved: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("library_album_card_${album.id}")
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(146.dp)
            ) {
                ArtworkImage(
                    artworkUrl = album.artworkUrl,
                    contentDescription = album.title,
                    modifier = Modifier.fillMaxSize(),
                    cornerRadius = 14.dp
                )
                if (isSaved) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Saved Album",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(4.dp)
                                .size(14.dp)
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Open ${album.title}",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = album.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildString {
                    append("Album · ")
                    append(album.artist)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LibrarySummaryTile(
    title: String,
    count: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = count,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun EmptyLibraryCard(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(42.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LibraryPlayShuffleRow(
    subtitle: String,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onPlayAll,
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .testTag("library_play_all_btn")
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Play All")
            }
            OutlinedButton(
                onClick = onShuffleAll,
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .testTag("library_shuffle_all_btn")
            ) {
                Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Shuffle")
            }
        }
    }
}

@Composable
private fun SpotifyPinnedRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    gradient: List<Color>,
    isPinned: Boolean,
    horizontalPadding: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = horizontalPadding, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.linearGradient(gradient)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = Color.White,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isPinned) {
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SpotifyAlbumListRow(
    album: AlbumCollection,
    isSaved: Boolean,
    horizontalPadding: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = horizontalPadding, vertical = 7.dp)
            .testTag("library_album_row_${album.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(
            artworkUrl = album.artworkUrl,
            contentDescription = album.title,
            modifier = Modifier.size(56.dp),
            cornerRadius = 10.dp,
            maxSizePx = 200
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = album.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Album · ${album.artist} · ${album.tracks.size} songs",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isSaved) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Saved album",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
