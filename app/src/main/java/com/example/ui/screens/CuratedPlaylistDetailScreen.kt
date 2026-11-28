package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.CuratedBollywoodPlaylist
import com.example.model.Track
import com.example.ui.components.ArtworkImage
import com.example.ui.components.TrackListItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CuratedPlaylistDetailScreen(
    playlist: CuratedBollywoodPlaylist,
    currentTrackId: String?,
    isPlaying: Boolean,
    downloadingIds: Set<String>,
    onBack: () -> Unit,
    onEnsureLoaded: () -> Unit = {},
    onPlayTrack: (Track, List<Track>) -> Unit,
    onAddToQueue: (Track) -> Unit = {},
    onShufflePlay: (List<Track>) -> Unit,
    onSaveToLibrary: () -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onOpenTrackOptions: (Track) -> Unit
) {
    BackHandler { onBack() }
    LaunchedEffect(playlist.id) {
        if (playlist.tracks.isEmpty()) {
            onEnsureLoaded()
        }
    }

    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val heroGradient = remember(primary, tertiary) {
        Brush.verticalGradient(
            listOf(
                primary.copy(alpha = 0.36f),
                tertiary.copy(alpha = 0.14f),
                Color.Transparent
            )
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = playlist.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("curated_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = onSaveToLibrary,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.BookmarkAdd, contentDescription = "Save playlist to Library")
                    }
                }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isTablet = maxWidth >= 600.dp
            val hPad = if (isTablet) 24.dp else 14.dp
            val bottomPad = if (isTablet) 40.dp else 180.dp

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("curated_playlist_detail"),
                contentPadding = PaddingValues(bottom = bottomPad),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                item(key = "curated_hero_${playlist.id}", contentType = "hero") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(heroGradient)
                            .padding(horizontal = hPad, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Column(
                            modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                shadowElevation = 16.dp,
                                modifier = Modifier.size(if (isTablet) 216.dp else 188.dp)
                            ) {
                                ArtworkImage(
                                    artworkUrl = playlist.coverUrl,
                                    contentDescription = playlist.title,
                                    modifier = Modifier.fillMaxSize(),
                                    cornerRadius = 18.dp,
                                    maxSizePx = 512
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = playlist.title,
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${playlist.subtitle} · ${playlist.artistHighlight}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            ) {
                                Text(
                                    text = "Arythm Handpicked · ${playlist.tracks.size} songs",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))

                            // Spotify-style Action Toolbar: Save on left, Shuffle + Big Play FAB on right
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        onClick = onSaveToLibrary,
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.BookmarkAdd,
                                                contentDescription = "Save to Library",
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Save", style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = { onShufflePlay(playlist.tracks) },
                                        enabled = playlist.tracks.isNotEmpty(),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("curated_shuffle_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Shuffle,
                                            contentDescription = "Shuffle",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Surface(
                                        onClick = {
                                            playlist.tracks.firstOrNull()?.let { onPlayTrack(it, playlist.tracks) }
                                        },
                                        enabled = playlist.tracks.isNotEmpty(),
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        shadowElevation = 6.dp,
                                        modifier = Modifier
                                            .size(52.dp)
                                            .testTag("curated_play_all_btn")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Filled.PlayArrow,
                                                contentDescription = "Play All",
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (playlist.tracks.isEmpty()) {
                    item(key = "curated_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator()
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Loading ${playlist.title}…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(playlist.tracks, key = { "cur_${playlist.id}_${it.id}" }, contentType = { "track_row" }) { track ->
                        Box(
                            modifier = Modifier
                                .widthIn(max = 900.dp)
                                .fillMaxWidth()
                                .padding(horizontal = hPad)
                        ) {
                            TrackListItem(
                                track = track,
                                isCurrentTrack = track.id == currentTrackId,
                                isPlaying = isPlaying,
                                isDownloading = track.id in downloadingIds,
                                onClick = { onPlayTrack(track, playlist.tracks) },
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
}
