package com.example.ui.screens

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AlbumCollection
import com.example.model.CatalogProvider
import com.example.model.Track
import com.example.ui.components.AlbumCardHorizontal
import com.example.ui.components.TrackListItem
import com.example.ui.theme.SyneFontFamily
import com.example.ui.viewmodel.FeedUiState
import java.util.Locale

private data class ExploreCategory(
    val title: String,
    val query: String,
    val startColor: Color,
    val endColor: Color
)

private val exploreCategories = listOf(
    ExploreCategory("Haryanvi Hits", "haryanvi top hit songs", Color(0xFFF97316), Color(0xFFEA580C)),
    ExploreCategory("Bhojpuri Dhamaka", "bhojpuri hit songs pawan khesari", Color(0xFFEF4444), Color(0xFFDC2626)),
    ExploreCategory("Punjabi Beats", "punjabi top hits karan aujla diljit", Color(0xFF8B5CF6), Color(0xFF6D28D9)),
    ExploreCategory("Bollywood Romance", "bollywood romantic hindi love songs", Color(0xFFEC4899), Color(0xFFBE185D)),
    ExploreCategory("90s Classics", "90s hindi evergreen kumar sanu alka yagnik", Color(0xFF06B6D4), Color(0xFF0284C7)),
    ExploreCategory("Desi Hip-Hop", "desi hip hop rap badshah sidhu moose wala", Color(0xFF10B981), Color(0xFF047857)),
    ExploreCategory("Bhakti & Sufi", "sufi bhajan devotional a r rahman", Color(0xFFF59E0B), Color(0xFFD97706)),
    ExploreCategory("Indie Acoustic", "hindi indie acoustic anuv jain prateek kuhad", Color(0xFF6366F1), Color(0xFF4338CA))
)

private val trendingArtistChips = listOf(
    "Haryanvi Top",
    "Bhojpuri Hits",
    "Arijit Singh",
    "Karan Aujla",
    "Pawan Singh",
    "Pranjal Dahiya",
    "Shreya Ghoshal",
    "Diljit Dosanjh",
    "Khesari Lal"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    query: String,
    searchFeed: FeedUiState,
    recentSearches: List<String>,
    provider: CatalogProvider,
    currentTrackId: String?,
    isPlaying: Boolean,
    downloadingIds: Set<String>,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onClearRecentSearches: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onPlayAll: (List<Track>) -> Unit = { tracks -> tracks.firstOrNull()?.let { onPlayTrack(it, tracks) } },
    onAddToQueue: (Track) -> Unit = {},
    onShufflePlay: (List<Track>) -> Unit = {},
    onToggleFavorite: (Track) -> Unit,
    onOpenTrackOptions: (Track) -> Unit,
    searchAlbums: List<AlbumCollection> = emptyList(),
    onOpenAlbum: (AlbumCollection) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    isGeneratingVoiceQueue: Boolean = false,
    onVoiceAiQueue: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val voiceSearchLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrBlank()) {
                onSubmitSearch(spoken)
            }
        }
    }
    val voiceAiQueueLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrBlank()) {
                onVoiceAiQueue(spoken)
            }
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val orbCenter = Offset(size.width * 0.82f, size.height * 0.08f)
                val orbRadius = size.width * 0.65f
                val orbBrush = Brush.radialGradient(
                    colors = listOf(primaryColor.copy(alpha = 0.16f), Color.Transparent),
                    center = orbCenter,
                    radius = orbRadius
                )
                onDrawBehind {
                    drawCircle(brush = orbBrush, radius = orbRadius, center = orbCenter)
                }
            }
            .testTag("search_screen")
    ) {
        val isTablet = maxWidth >= 600.dp
        val hPad = if (isTablet) 24.dp else 16.dp
        val bottomPad = if (isTablet) 40.dp else 168.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 980.dp)
                    .padding(horizontal = hPad, vertical = 14.dp)
            ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Search & Explore",
                    style = MaterialTheme.typography.headlineLarge
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = if (provider == CatalogProvider.ITUNES) "HD Catalog" else "Audius Stream",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search songs, artists, moods…") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "Search icon"
                    )
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = { onQueryChange("") },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Clear search"
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(
                                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                    )
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a song, artist, or mood…")
                                }
                                try {
                                    voiceSearchLauncher.launch(intent)
                                } catch (_: ActivityNotFoundException) {
                                    onShowMessage("Voice search is unavailable on this device")
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("search_voice_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Mic,
                                contentDescription = "Voice search",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                singleLine = true,
                shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        focusManager.clearFocus()
                        onSubmitSearch(query)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_input")
            )
        }

        if (query.isBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 980.dp)
                    .padding(horizontal = hPad)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    tonalElevation = 4.dp,
                    shadowElevation = 6.dp,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        width = 1.dp,
                        brush = Brush.horizontalGradient(
                            listOf(primaryColor.copy(alpha = 0.55f), tertiaryColor.copy(alpha = 0.45f))
                        )
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(enabled = !isGeneratingVoiceQueue) {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(
                                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                )
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak mood or vibe to auto-play queue…")
                            }
                            try {
                                voiceAiQueueLauncher.launch(intent)
                            } catch (_: ActivityNotFoundException) {
                                onShowMessage("Voice input is unavailable on this device")
                            }
                        }
                        .testTag("search_voice_ai_card")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isGeneratingVoiceQueue) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Mic,
                                        contentDescription = "Voice AI DJ",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "VOICE AI DJ · AUTO QUEUE",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (isGeneratingVoiceQueue) {
                                    "Building your custom AI queue…"
                                } else {
                                    "Tap & speak any mood or vibe — AI builds & plays your queue"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (recentSearches.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recent Searches",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        TextButton(onClick = onClearRecentSearches) {
                            Text("Clear")
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        recentSearches.forEach { term ->
                            AssistChip(
                                onClick = { onSubmitSearch(term) },
                                label = { Text(term) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.History,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                Text(
                    text = "Trending Artists & Mixes",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 12.dp)
                ) {
                    items(trendingArtistChips, key = { it }, contentType = { "artist_chip" }) { artist ->
                        AssistChip(
                            onClick = { onSubmitSearch(artist) },
                            label = { Text(artist) },
                            shape = CircleShape,
                            modifier = Modifier.testTag("search_artist_chip_${artist.lowercase().replace(" ", "_")}")
                        )
                    }
                }

                Text(
                    text = "Browse Vibes",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                )

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = if (isTablet) 180.dp else 155.dp),
                    contentPadding = PaddingValues(bottom = bottomPad),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(exploreCategories, key = { it.title }, contentType = { "explore_category" }) { category ->
                        val cardBrush = remember(category.title) {
                            Brush.linearGradient(listOf(category.startColor, category.endColor))
                        }
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            tonalElevation = 4.dp,
                            shadowElevation = 6.dp,
                            border = BorderStroke(0.9.dp, Color.White.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .height(98.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { onSubmitSearch(category.query) }
                                .testTag("explore_card_${category.title}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(cardBrush)
                                    .drawWithCache {
                                        val highlightCenter = Offset(size.width * 0.15f, size.height * 0.15f)
                                        val highlightBrush = Brush.radialGradient(
                                            colors = listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                                            center = highlightCenter,
                                            radius = size.width * 0.72f
                                        )
                                        onDrawBehind {
                                            drawCircle(
                                                brush = highlightBrush,
                                                radius = size.width * 0.72f,
                                                center = highlightCenter
                                            )
                                        }
                                    }
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = category.title,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = SyneFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = Color.White,
                                    modifier = Modifier.align(Alignment.TopStart)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .align(Alignment.BottomEnd)
                                        .graphicsLayer { rotationZ = 18f }
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.MusicNote,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            when (searchFeed) {
                is FeedUiState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                is FeedUiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = searchFeed.message,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                is FeedUiState.Success -> {
                    if (searchFeed.tracks.isEmpty() && searchAlbums.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No matching tracks or albums for \"$query\"",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        val resultsListState = rememberLazyListState()
                        LazyColumn(
                            state = resultsListState,
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 980.dp),
                            contentPadding = PaddingValues(
                                start = if (isTablet) 16.dp else 8.dp,
                                end = if (isTablet) 16.dp else 8.dp,
                                bottom = bottomPad
                            )
                        ) {
                            if (searchAlbums.isNotEmpty()) {
                                item(key = "search_albums_header", contentType = "section_header") {
                                    Text(
                                        text = "Albums",
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                                item(key = "search_albums_row", contentType = "albums_row") {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp),
                                        modifier = Modifier.padding(bottom = 14.dp)
                                    ) {
                                        items(searchAlbums, key = { "search_alb_${it.id}" }, contentType = { "album_card" }) { album ->
                                            AlbumCardHorizontal(
                                                album = album,
                                                onClick = { onOpenAlbum(album) }
                                            )
                                        }
                                    }
                                }
                            }

                            if (searchFeed.tracks.isNotEmpty()) {
                                item(key = "search_songs_header", contentType = "songs_actions") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Button(
                                                onClick = { onPlayAll(searchFeed.tracks) },
                                                shape = CircleShape,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("search_play_all_btn")
                                            ) {
                                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Play All (${searchFeed.tracks.size})")
                                            }
                                            OutlinedButton(
                                                onClick = { onShufflePlay(searchFeed.tracks) },
                                                shape = CircleShape,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("search_shuffle_all_btn")
                                            ) {
                                                Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Shuffle")
                                            }
                                        }
                                        AssistChip(
                                            onClick = { onVoiceAiQueue(query) },
                                            enabled = !isGeneratingVoiceQueue,
                                            leadingIcon = {
                                                if (isGeneratingVoiceQueue) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(14.dp),
                                                        strokeWidth = 2.dp
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Filled.AutoAwesome,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            },
                                            label = {
                                                Text(
                                                    text = if (isGeneratingVoiceQueue) {
                                                        "Generating AI Queue…"
                                                    } else {
                                                        "Build & Play AI Queue for \"$query\""
                                                    },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            modifier = Modifier.testTag("search_ai_queue_btn")
                                        )
                                    }
                                }
                                items(searchFeed.tracks, key = { it.id }, contentType = { "track_row" }) { track ->
                                    TrackListItem(
                                        track = track,
                                        isCurrentTrack = track.id == currentTrackId,
                                        isPlaying = isPlaying,
                                        isDownloading = track.id in downloadingIds,
                                        onClick = { onPlayTrack(track, searchFeed.tracks) },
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
        }
    }
}
