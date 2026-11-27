package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AlbumCollection
import com.example.model.CuratedBollywoodPlaylist
import com.example.model.Track
import com.example.ui.components.AlbumCardHorizontal
import com.example.ui.components.AlbumDetailSheet
import com.example.ui.components.ArtworkImage
import com.example.ui.components.AutoMovingMusicFlashDeck
import com.example.ui.components.CuratedPlaylistCard
import com.example.ui.components.TrackCardHorizontal
import com.example.ui.components.TrackListItem
import com.example.ui.theme.SyneFontFamily
import com.example.ui.viewmodel.FeedUiState

@Composable
fun HomeScreen(
    moodChips: List<String>,
    selectedMood: String,
    moodFeed: FeedUiState,
    newReleases: List<Track>,
    trendingSongs: List<Track>,
    curatedPlaylists: List<CuratedBollywoodPlaylist>,
    recentHistory: List<Track>,
    personalizedSongs: List<Track> = emptyList(),
    personalizedAlbums: List<AlbumCollection> = emptyList(),
    personalizedSubtitle: String = "Personalized picks for you",
    customFlashCardTracks: List<Track> = emptyList(),
    similarShelves: List<com.example.model.SimilarShelf> = emptyList(),
    currentTrackId: String?,
    isPlaying: Boolean,
    downloadingIds: Set<String>,
    onSelectMood: (String) -> Unit,
    onRetry: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onAddToQueue: (Track) -> Unit = {},
    onToggleFavorite: (Track) -> Unit,
    onOpenTrackOptions: (Track) -> Unit,
    onOpenCuratedPlaylist: (CuratedBollywoodPlaylist) -> Unit,
    onOpenAiHub: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenWrapped: () -> Unit,
    onOpenListenTogether: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHdSoundStudio: () -> Unit = {},
    onOpenCustomizeCards: () -> Unit = {},
    onOpenSelectSingers: () -> Unit = {},
    onShufflePlay: (List<Track>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showReplayBanner by rememberSaveable { mutableStateOf(true) }
    var expandAllTrending by rememberSaveable { mutableStateOf(false) }
    var selectedAlbum by remember { mutableStateOf<AlbumCollection?>(null) }

    val moodTracks = (moodFeed as? FeedUiState.Success)?.tracks.orEmpty()
    val displayCardTracks = remember(customFlashCardTracks, trendingSongs, newReleases, moodTracks) {
        if (customFlashCardTracks.isNotEmpty()) {
            customFlashCardTracks
        } else {
            (trendingSongs.take(5) + newReleases.take(5) + moodTracks.take(4))
                .distinctBy { it.id }
                .take(10)
        }
    }
    val quickPicks = remember(recentHistory, trendingSongs, newReleases) {
        (recentHistory + trendingSongs + newReleases)
            .distinctBy { it.id }
            .take(6)
    }
    val throwbackPlaylists = remember(curatedPlaylists) {
        curatedPlaylists.filter { it.category == "THROWBACK" }
    }
    val hindiHitPlaylists = remember(curatedPlaylists) {
        curatedPlaylists.filter { it.category == "HINDI_HITS" }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 600.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("home_screen"),
            contentPadding = PaddingValues(bottom = 188.dp)
        ) {
            // Top Bar — clean responsive actions (never clips on narrow portrait screens)
            item(key = "home_top_bar", contentType = "top_bar") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.arythm_logo),
                            contentDescription = "Arythm Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    1.dp,
                                    Brush.linearGradient(listOf(Color(0xFFD946EF), Color(0xFF22D3EE))),
                                    RoundedCornerShape(12.dp)
                                )
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Arythm",
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = SyneFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "by Ayush Raj",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onOpenHdSoundStudio,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("home_hd_studio_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.HighQuality,
                                contentDescription = "HD Sound Studio",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = onOpenHistory,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("home_history_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = "History"
                            )
                        }
                        if (isWide) {
                            IconButton(
                                onClick = onOpenWrapped,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("open_wrapped_chip")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = "Arythm Wrapped"
                                )
                            }
                            IconButton(
                                onClick = onOpenListenTogether,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("home_listen_together_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Group,
                                    contentDescription = "Listen Together"
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .padding(start = 2.dp, end = 4.dp)
                                .clip(CircleShape)
                        ) {
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("home_settings_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = "Settings",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // Mood Filter Chips Row + Quick Portrait Shortcuts
            item(key = "home_mood_chips", contentType = "mood_chips") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(moodChips, key = { it }) { mood ->
                        val selected = mood == selectedMood
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectMood(mood) },
                            label = { Text(mood) },
                            shape = RoundedCornerShape(12.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            border = null,
                            modifier = Modifier.testTag("mood_chip_${mood.lowercase().replace(" ", "_")}")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "shortcut_cards") {
                        AssistChip(
                            onClick = onOpenCustomizeCards,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = if (customFlashCardTracks.isNotEmpty()) {
                                        "Your Cards (${customFlashCardTracks.size})"
                                    } else {
                                        "Set Card Songs"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                            },
                            modifier = Modifier.testTag("home_shortcut_custom_cards")
                        )
                    }
                    item(key = "shortcut_singers") {
                        AssistChip(
                            onClick = onOpenSelectSingers,
                            leadingIcon = {
                                Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("Select Singers", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("home_shortcut_singers")
                        )
                    }
                    if (!isWide) {
                        item(key = "shortcut_listen_together") {
                            AssistChip(
                                onClick = onOpenListenTogether,
                                leadingIcon = {
                                    Icon(Icons.Filled.Group, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Listen Together", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("home_listen_together_btn")
                            )
                        }
                        item(key = "shortcut_wrapped") {
                            AssistChip(
                                onClick = onOpenWrapped,
                                leadingIcon = {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("2026 Replay", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("open_wrapped_chip")
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Spotify-style 2-Column Quick Picks Grid
            if (quickPicks.size >= 2) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .testTag("spotify_quick_picks_grid"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickPicks.chunked(2).forEach { rowTracks ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowTracks.forEach { track ->
                                    val isCurrent = track.id == currentTrackId
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isCurrent) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(56.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onPlayTrack(track, quickPicks) }
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            ArtworkImage(
                                                artworkUrl = track.artworkUrl,
                                                contentDescription = track.title,
                                                modifier = Modifier.size(56.dp),
                                                cornerRadius = 0.dp,
                                                maxSizePx = 192
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = track.title,
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp)
                                            )
                                        }
                                    }
                                }
                                if (rowTracks.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }

            // 2026 REPLAY Banner
            if (showReplayBanner) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable(onClick = onOpenWrapped)
                            .testTag("replay_banner_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "2026 REPLAY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Your Year in Music",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Tap to explore your top songs, artists & stats",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { showReplayBanner = false }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Dismiss replay banner",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            // Single lag-free auto-moving flash card deck (users can pick their own songs anytime)
            if (displayCardTracks.isNotEmpty()) {
                item(key = "home_flash_deck", contentType = "flash_deck") {
                    AutoMovingMusicFlashDeck(
                        tracks = displayCardTracks,
                        isCustomSelection = customFlashCardTracks.isNotEmpty(),
                        currentTrackId = currentTrackId,
                        isPlaying = isPlaying,
                        isWide = isWide,
                        onPlayTrack = onPlayTrack,
                        onToggleFavorite = onToggleFavorite,
                        onOpenCustomizeCards = onOpenCustomizeCards
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }

            // TinyFish AI Mood Reader Entry Card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onOpenAiHub)
                        .testTag("home_ai_mood_card")
                ) {
                    Row(
                        modifier = Modifier
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f)
                                    )
                                )
                            )
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Psychology,
                                    contentDescription = "AI Mood Reader",
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "TINYFISH AI MOOD READER",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Let AI read your mood & play full Bollywood hits",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 2
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Open AI Hub",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Dynamic "Similar to <Singer>" Horizontal Shelves (Echo Music Screenshots 1 & 2 style)
            if (similarShelves.isNotEmpty()) {
                items(similarShelves, key = { "shelf_${it.seedId}" }) { shelf ->
                    Spacer(modifier = Modifier.height(4.dp))
                    EchoSectionHeader(
                        title = "SIMILAR TO ${shelf.seedLabel.uppercase()}",
                        subtitle = "Personalized shelves based on your favorite singer",
                        onClickArrow = { shelf.tracks.firstOrNull()?.let { onPlayTrack(it, shelf.tracks) } }
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("similar_shelf_${shelf.seedId}")
                    ) {
                        items(shelf.tracks, key = { "shelf_track_${shelf.seedId}_${it.id}" }) { track ->
                            TrackCardHorizontal(
                                track = track,
                                isCurrentTrack = track.id == currentTrackId,
                                onClick = { onPlayTrack(track, shelf.tracks) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }

            // Dedicated ALL TRENDING SONGS Section (requested explicitly by user!)
            if (trendingSongs.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.LocalFireDepartment,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "TRENDING SONGS",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "All Trending Full-Length Hits (${trendingSongs.size})",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                        TextButton(
                            onClick = { expandAllTrending = !expandAllTrending },
                            modifier = Modifier.testTag("trending_toggle_all_btn")
                        ) {
                            Text(if (expandAllTrending) "Cards View" else "See All (${trendingSongs.size})")
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistChip(
                            onClick = { trendingSongs.firstOrNull()?.let { onPlayTrack(it, trendingSongs) } },
                            leadingIcon = {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("Play All", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("home_trending_play_all")
                        )
                        AssistChip(
                            onClick = { onShufflePlay(trendingSongs) },
                            leadingIcon = {
                                Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("Shuffle Trending", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("home_trending_shuffle")
                        )
                    }

                    if (!expandAllTrending) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.testTag("trending_songs_row")
                        ) {
                            items(trendingSongs, key = { "tr_${it.id}" }, contentType = { "track_card" }) { track ->
                                TrackCardHorizontal(
                                    track = track,
                                    isCurrentTrack = track.id == currentTrackId,
                                    onClick = { onPlayTrack(track, trendingSongs) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }

                if (expandAllTrending) {
                    items(trendingSongs, key = { "tr_full_${it.id}" }, contentType = { "track_row" }) { track ->
                        Box(modifier = Modifier.padding(horizontal = 8.dp)) {
                            TrackListItem(
                                track = track,
                                isCurrentTrack = track.id == currentTrackId,
                                isPlaying = isPlaying,
                                isDownloading = track.id in downloadingIds,
                                onClick = { onPlayTrack(track, trendingSongs) },
                                onFavoriteClick = { onToggleFavorite(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                onMoreClick = { onOpenTrackOptions(track) }
                            )
                        }
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }

            // BAND BAAJA BARAAT / THROWBACK TO THE OG ERAS OF MUSIC
            if (throwbackPlaylists.isNotEmpty()) {
                item {
                    EchoSectionHeader(
                        title = "GET READY! SHAADI SEASON IS UPON US ✨",
                        subtitle = "BAND BAAJA BARAAT & OG ERAS",
                        onClickArrow = null
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(throwbackPlaylists, key = { it.id }) { pl ->
                            CuratedPlaylistCard(
                                playlist = pl,
                                onClick = { onOpenCuratedPlaylist(pl) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                }
            }

            // NEW RELEASES
            if (newReleases.isNotEmpty()) {
                item {
                    EchoSectionHeader(
                        title = "NEW RELEASES",
                        subtitle = "Fresh Bollywood & Punjabi Drops",
                        onClickArrow = { newReleases.firstOrNull()?.let { onPlayTrack(it, newReleases) } }
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(newReleases, key = { "nr_${it.id}" }) { track ->
                            TrackCardHorizontal(
                                track = track,
                                isCurrentTrack = track.id == currentTrackId,
                                onClick = { onPlayTrack(track, newReleases) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                }
            }

            // HINDI HITS (Spotify-style Bollywood Playlists)
            if (hindiHitPlaylists.isNotEmpty()) {
                item {
                    EchoSectionHeader(
                        title = "HINDI HITS",
                        subtitle = "Spotify-style Bollywood & Punjabi mixes",
                        onClickArrow = null
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(hindiHitPlaylists, key = { it.id }) { pl ->
                            CuratedPlaylistCard(
                                playlist = pl,
                                onClick = { onOpenCuratedPlaylist(pl) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                }
            }

            // Recently Played Carousel
            if (recentHistory.isNotEmpty()) {
                item {
                    EchoSectionHeader(
                        title = "RECENTLY PLAYED",
                        subtitle = "Jump right back in",
                        onClickArrow = onOpenHistory
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(recentHistory.take(10), key = { "rec_${it.id}" }) { track ->
                            TrackCardHorizontal(
                                track = track,
                                isCurrentTrack = track.id == currentTrackId,
                                onClick = { onPlayTrack(track, recentHistory) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                }
            }

            // Playable Mood Tracks Feed
            item {
                EchoSectionHeader(
                    title = if (selectedMood == "All") "BOLLYWOOD & TRENDING SONGS" else "${selectedMood.uppercase()} MIX",
                    subtitle = "Tap any song to stream HD audio or switch to video",
                    onClickArrow = null
                )
            }

            when (moodFeed) {
                is FeedUiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }

                is FeedUiState.Error -> {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(moodFeed.message, style = MaterialTheme.typography.bodyMedium)
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedButton(onClick = onRetry) {
                                Icon(Icons.Filled.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry")
                            }
                        }
                    }
                }

                is FeedUiState.Success -> {
                    items(moodFeed.tracks, key = { "feed_${it.id}" }, contentType = { "track_row" }) { track ->
                        Box(modifier = Modifier.padding(horizontal = 8.dp)) {
                            TrackListItem(
                                track = track,
                                isCurrentTrack = track.id == currentTrackId,
                                isPlaying = isPlaying,
                                isDownloading = track.id in downloadingIds,
                                onClick = { onPlayTrack(track, moodFeed.tracks) },
                                onFavoriteClick = { onToggleFavorite(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                onMoreClick = { onOpenTrackOptions(track) }
                            )
                        }
                    }
                }
            }

            // Spotify-style Albums For You Carousel (personalized per device)
            if (personalizedAlbums.isNotEmpty()) {
                item(key = "home_albums_section", contentType = "album_section") {
                    Spacer(modifier = Modifier.height(16.dp))
                    EchoSectionHeader(
                        title = "ALBUMS FOR YOU",
                        subtitle = "Albums curated from what this device listens to",
                        onClickArrow = null
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("home_albums_row")
                    ) {
                        items(personalizedAlbums, key = { "alb_${it.id}" }, contentType = { "album_card" }) { album ->
                            AlbumCardHorizontal(
                                album = album,
                                onClick = { selectedAlbum = album }
                            )
                        }
                    }
                }
            }

            // Spotify-style Suggested Songs For You (personalized per device listening taste)
            if (personalizedSongs.isNotEmpty()) {
                item(key = "home_suggested_header", contentType = "section_header") {
                    Spacer(modifier = Modifier.height(16.dp))
                    EchoSectionHeader(
                        title = "SUGGESTED FOR YOU",
                        subtitle = personalizedSubtitle,
                        onClickArrow = { personalizedSongs.firstOrNull()?.let { onPlayTrack(it, personalizedSongs) } }
                    )
                }
                items(personalizedSongs, key = { "sug_${it.id}" }, contentType = { "track_row" }) { track ->
                    Box(modifier = Modifier.padding(horizontal = 8.dp)) {
                        TrackListItem(
                            track = track,
                            isCurrentTrack = track.id == currentTrackId,
                            isPlaying = isPlaying,
                            isDownloading = track.id in downloadingIds,
                            onClick = { onPlayTrack(track, personalizedSongs) },
                            onFavoriteClick = { onToggleFavorite(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onMoreClick = { onOpenTrackOptions(track) }
                        )
                    }
                }
            }
        }

        selectedAlbum?.let { album ->
            AlbumDetailSheet(
                album = album,
                currentTrackId = currentTrackId,
                isPlaying = isPlaying,
                downloadingIds = downloadingIds,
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
private fun EchoSectionHeader(
    title: String,
    subtitle: String?,
    onClickArrow: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(30.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (onClickArrow != null) {
            IconButton(
                onClick = onClickArrow,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "See all",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
