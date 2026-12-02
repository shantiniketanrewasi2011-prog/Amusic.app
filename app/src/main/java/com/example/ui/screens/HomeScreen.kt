package com.example.ui.screens

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.Settings
import java.util.Locale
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AlbumCollection
import com.example.model.CuratedBollywoodPlaylist
import com.example.model.Track
import com.example.ui.components.AlbumCardHorizontal
import com.example.ui.components.ArtworkImage
import com.example.ui.components.AutoMovingMusicFlashDeck
import com.example.ui.components.CuratedPlaylistCard
import com.example.ui.components.TrackCardHorizontal
import com.example.ui.components.TrackListItem
import com.example.ui.theme.SyneFontFamily
import com.example.ui.viewmodel.FeedUiState

@OptIn(ExperimentalFoundationApi::class)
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
    personalizedSubtitle: String = "FreeModel AI · Tailored mixes & albums as you listen",
    autoTasteBadge: String = "Your AI Mix",
    savedAlbumIds: Set<String> = emptySet(),
    isSyncingAlbums: Boolean = false,
    onToggleSaveAlbum: (AlbumCollection) -> Unit = {},
    onOpenAlbum: (AlbumCollection) -> Unit = {},
    customFlashCardTracks: List<Track> = emptyList(),
    similarShelves: List<com.example.model.SimilarShelf> = emptyList(),
    currentTrackId: String?,
    isPlaying: Boolean,
    downloadingIds: Set<String>,
    onSelectMood: (String) -> Unit,
    onRetry: () -> Unit,
    onRefreshHome: () -> Unit = onRetry,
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
    isGeneratingVoiceQueue: Boolean = false,
    onVoiceAiQueue: (String) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val voiceQueueLauncher = rememberLauncherForActivityResult(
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

    fun launchVoiceAiQueue() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Bolo kaisa gana sunna hai…")
        }
        try {
            voiceQueueLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            onShowMessage("Voice input unavailable on this device. Opening AI Hub.")
            onOpenAiHub()
        }
    }

    var showReplayBanner by rememberSaveable { mutableStateOf(true) }
    var expandAllTrending by rememberSaveable { mutableStateOf(false) }
    var showAlbumsAsGrid by rememberSaveable { mutableStateOf(false) }

    val topListenedArtist = remember(recentHistory) {
        recentHistory
            .mapNotNull { t ->
                t.artist.split(",").firstOrNull()?.trim()?.takeIf {
                    it.isNotBlank() && !it.equals("Unknown", true) && !it.equals("Bollywood Artist", true)
                }
            }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
    }

    val greetingData = remember(recentHistory.size, topListenedArtist, autoTasteBadge) {
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val headline = when (hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Afternoon flow"
            in 17..20 -> "Evening vibes"
            else -> "Late night mix"
        }
        val subtitle = when {
            !topListenedArtist.isNullOrBlank() ->
                "Personalized for you · More $topListenedArtist & $autoTasteBadge"
            recentHistory.isNotEmpty() ->
                "Tuned to your plays · $autoTasteBadge"
            else -> when (hour) {
                in 5..11 -> "Fresh Bollywood, Punjabi & morning acoustics"
                in 12..16 -> "Upbeat Bollywood, Punjabi, Haryanvi & Bhojpuri"
                in 17..20 -> "Smooth sunset melodies & desi hits"
                else -> "Deep bass, late-night soul & midnight vibes"
            }
        }
        headline to subtitle
    }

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
    val quickPicks = remember(recentHistory, personalizedSongs, trendingSongs, newReleases) {
        (recentHistory.take(4) + personalizedSongs.take(4) + trendingSongs + newReleases)
            .distinctBy { it.id }
            .take(6)
    }
    val throwbackPlaylists = remember(curatedPlaylists) {
        curatedPlaylists.filter { it.category == "THROWBACK" }
    }
    val hindiHitPlaylists = remember(curatedPlaylists) {
        curatedPlaylists.filter { it.category == "HINDI_HITS" }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val backgroundColor = MaterialTheme.colorScheme.background
    val ambientWashBrush = remember(primaryColor, tertiaryColor, backgroundColor) {
        Brush.verticalGradient(
            listOf(
                primaryColor.copy(alpha = 0.22f),
                tertiaryColor.copy(alpha = 0.09f),
                backgroundColor
            )
        )
    }
    val logoBorderBrush = remember {
        Brush.linearGradient(listOf(Color(0xFFD946EF), Color(0xFF22D3EE)))
    }
    val aiMoodBrush = remember(primaryColor, tertiaryColor) {
        Brush.horizontalGradient(
            listOf(
                primaryColor.copy(alpha = 0.24f),
                tertiaryColor.copy(alpha = 0.18f)
            )
        )
    }
    val featuredAlbumBrush = remember(primaryColor, tertiaryColor) {
        Brush.horizontalGradient(
            listOf(
                primaryColor.copy(alpha = 0.16f),
                tertiaryColor.copy(alpha = 0.10f),
                Color.Transparent
            )
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 600.dp
        val isExpandedTablet = maxWidth >= 840.dp
        val hPad = if (isWide) 24.dp else 16.dp
        val rowCardInset = if (isWide) 20.dp else 12.dp
        val trackRowInset = if (isWide) 18.dp else 8.dp
        val quickPicksColumns = if (isExpandedTablet) 3 else 2
        val albumGridColumns = when {
            isExpandedTablet -> 4
            isWide -> 3
            else -> 2
        }
        val bottomPad = if (isWide) 40.dp else 188.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("home_screen"),
            contentPadding = PaddingValues(bottom = bottomPad)
        ) {
            // Top Bar + Ambient Dual-Aura Header Wash
            item(key = "home_top_bar", contentType = "top_bar") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ambientWashBrush)
                        .drawWithCache {
                            val leftCenter = Offset(size.width * 0.14f, size.height * 0.2f)
                            val leftRadius = size.width * 0.55f
                            val leftBrush = Brush.radialGradient(
                                colors = listOf(primaryColor.copy(alpha = 0.22f), Color.Transparent),
                                center = leftCenter,
                                radius = leftRadius
                            )
                            val rightCenter = Offset(size.width * 0.88f, size.height * 0.35f)
                            val rightRadius = size.width * 0.48f
                            val rightBrush = Brush.radialGradient(
                                colors = listOf(tertiaryColor.copy(alpha = 0.16f), Color.Transparent),
                                center = rightCenter,
                                radius = rightRadius
                            )
                            onDrawBehind {
                                drawCircle(brush = leftBrush, radius = leftRadius, center = leftCenter)
                                drawCircle(brush = rightBrush, radius = rightRadius, center = rightCenter)
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(start = hPad, end = if (isWide) 18.dp else 10.dp, top = 4.dp, bottom = 6.dp),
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
                                    logoBorderBrush,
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

                    // Dynamic Creative Greeting Line + Fresh Mix Button (YouTube Music / Spotify vibe)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = hPad, end = hPad, top = 2.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = greetingData.first,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = SyneFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = greetingData.second,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onRefreshHome)
                                .testTag("home_refresh_mix_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Refresh fresh suggestions",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Fresh Mix",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // Mood Filter Chips Row + Quick Portrait Shortcuts
            item(key = "home_mood_chips", contentType = "mood_chips") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = hPad),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(moodChips, key = { it }) { mood ->
                        val selected = mood == selectedMood
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectMood(mood) },
                            leadingIcon = {
                                val chipIcon = when {
                                    mood.contains("Podcast", ignoreCase = true) -> Icons.Filled.Mic
                                    mood.contains("Haryanvi", ignoreCase = true) -> Icons.Filled.LocalFireDepartment
                                    mood.contains("Bhojpuri", ignoreCase = true) -> Icons.Filled.AutoAwesome
                                    mood.contains("Punjabi", ignoreCase = true) -> Icons.Filled.Album
                                    mood.contains("Bollywood", ignoreCase = true) -> Icons.Filled.PlayArrow
                                    mood.contains("Party", ignoreCase = true) -> Icons.Filled.LocalFireDepartment
                                    mood.contains("All", ignoreCase = true) -> Icons.Filled.GraphicEq
                                    else -> if (selected) Icons.Filled.GraphicEq else null
                                }
                                if (chipIcon != null) {
                                    Icon(
                                        imageVector = chipIcon,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                        tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
                                    )
                                }
                            },
                            label = {
                                Text(
                                    text = mood,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                )
                            },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.85f)
                            ),
                            border = if (selected) null else BorderStroke(
                                0.75.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.testTag("mood_chip_${mood.lowercase().replace(" ", "_")}")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = hPad),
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
                    item(key = "shortcut_voice_ai") {
                        AssistChip(
                            onClick = { launchVoiceAiQueue() },
                            leadingIcon = {
                                if (isGeneratingVoiceQueue) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Mic,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            },
                            label = {
                                Text(
                                    text = if (isGeneratingVoiceQueue) "Building AI Queue…" else "Voice AI DJ",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                                )
                            },
                            modifier = Modifier.testTag("home_shortcut_voice_ai")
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

            // Immediate Active Mood / Podcasts Section directly below Mood Chips for lag-free response
            if (selectedMood != "All") {
                item(key = "home_active_mood_header", contentType = "active_mood_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = hPad, vertical = 4.dp)
                            .testTag("home_active_mood_section"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "${selectedMood.uppercase()} · TOP PICKS",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    selectedMood.contains("Podcast", true) -> "Latest Hindi podcasts & audio shows first"
                                    selectedMood.contains("90s", true) -> "Classic 90s superhits & nostalgic chartbusters"
                                    else -> "Most updated $selectedMood hits on top"
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        AssistChip(
                            onClick = { onSelectMood("All") },
                            label = { Text("All Chips", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("home_mood_clear_btn")
                        )
                    }

                    if (moodTracks.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = hPad, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AssistChip(
                                onClick = { moodTracks.firstOrNull()?.let { onPlayTrack(it, moodTracks) } },
                                leadingIcon = {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Play Mix", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("home_mood_play_all")
                            )
                            AssistChip(
                                onClick = { onShufflePlay(moodTracks) },
                                leadingIcon = {
                                    Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Shuffle", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("home_mood_shuffle")
                            )
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = rowCardInset),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.testTag("home_active_mood_row")
                        ) {
                            items(moodTracks.take(8), key = { "mood_card_${selectedMood}_${it.id}" }, contentType = { "track_card" }) { track ->
                                TrackCardHorizontal(
                                    track = track,
                                    isCurrentTrack = track.id == currentTrackId,
                                    onClick = { onPlayTrack(track, moodTracks) },
                                    onMoreClick = { onOpenTrackOptions(track) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }

                when (moodFeed) {
                    is FeedUiState.Loading -> {
                        item(key = "home_active_mood_loading") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = hPad, vertical = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    Text(
                                        text = "Loading fresh $selectedMood picks…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    is FeedUiState.Error -> {
                        item(key = "home_active_mood_error") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(moodFeed.message, style = MaterialTheme.typography.bodyMedium)
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(onClick = onRetry) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry")
                                }
                            }
                        }
                    }

                    is FeedUiState.Success -> {
                        if (moodFeed.tracks.isEmpty()) {
                            item(key = "home_active_mood_empty") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "No results found for $selectedMood right now.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    OutlinedButton(onClick = onRetry) {
                                        Icon(Icons.Filled.Refresh, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Retry")
                                    }
                                }
                            }
                        } else {
                            items(moodFeed.tracks, key = { "active_mood_item_${selectedMood}_${it.id}" }, contentType = { "track_row" }) { track ->
                                Box(modifier = Modifier.padding(horizontal = trackRowInset)) {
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
                }
                item(key = "home_active_mood_spacer") {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            // Spotify-style Responsive 2-Col (Phone) / 3-Col (Tablet) Quick Picks Grid
            if (quickPicks.size >= 2) {
                item(key = "home_quick_picks", contentType = "quick_picks") {
                    val quickRows = remember(quickPicks, quickPicksColumns) {
                        quickPicks.chunked(quickPicksColumns)
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = hPad)
                            .testTag("spotify_quick_picks_grid"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickRows.forEach { rowTracks ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowTracks.forEach { track ->
                                    key(track.id) {
                                    val isCurrent = track.id == currentTrackId
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (isCurrent) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.58f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.86f)
                                        },
                                        tonalElevation = if (isCurrent) 4.dp else 1.dp,
                                        shadowElevation = if (isCurrent) 5.dp else 1.dp,
                                        border = BorderStroke(
                                            width = if (isCurrent) 1.15.dp else 0.75.dp,
                                            brush = if (isCurrent) {
                                                Brush.linearGradient(listOf(primaryColor, tertiaryColor))
                                            } else {
                                                Brush.linearGradient(
                                                    listOf(
                                                        Color.White.copy(alpha = 0.14f),
                                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                                                    )
                                                )
                                            }
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(60.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .combinedClickable(
                                                onClick = { onPlayTrack(track, quickPicks) },
                                                onLongClick = { onOpenTrackOptions(track) }
                                            )
                                            .testTag("quick_pick_${track.id}")
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            ArtworkImage(
                                                artworkUrl = track.artworkUrl,
                                                contentDescription = track.title,
                                                modifier = Modifier.size(60.dp),
                                                cornerRadius = 0.dp,
                                                maxSizePx = 192
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = track.title,
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        fontWeight = FontWeight.SemiBold
                                                    ),
                                                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = track.artist,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (isCurrent) {
                                                Icon(
                                                    imageVector = Icons.Filled.GraphicEq,
                                                    contentDescription = "Now playing",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier
                                                        .padding(horizontal = 2.dp)
                                                        .size(15.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { onOpenTrackOptions(track) },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("quick_pick_more_${track.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.MoreVert,
                                                    contentDescription = "Options for ${track.title}",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                            }
                                        }
                                    }
                                    }
                                }
                                repeat(quickPicksColumns - rowTracks.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }

            // Prominent TRENDING NOW Section near the top (Latest viral & most updated first)
            if (trendingSongs.isNotEmpty()) {
                item(key = "home_trending_header", contentType = "trending_section") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = hPad, vertical = 4.dp)
                            .testTag("home_trending_now_section"),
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
                                    text = "TRENDING NOW",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Top Viral & Newest Charts (${trendingSongs.size})",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
                            .padding(horizontal = hPad, vertical = 4.dp),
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
                            contentPadding = PaddingValues(horizontal = rowCardInset),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.testTag("trending_songs_row")
                        ) {
                            items(trendingSongs, key = { "tr_${it.id}" }, contentType = { "track_card" }) { track ->
                                TrackCardHorizontal(
                                    track = track,
                                    isCurrentTrack = track.id == currentTrackId,
                                    onClick = { onPlayTrack(track, trendingSongs) },
                                    onMoreClick = { onOpenTrackOptions(track) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                    }
                }

                if (expandAllTrending) {
                    items(trendingSongs, key = { "tr_full_${it.id}" }, contentType = { "track_row" }) { track ->
                        Box(modifier = Modifier.padding(horizontal = trackRowInset)) {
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
                    item(key = "home_trending_spacer") { Spacer(modifier = Modifier.height(14.dp)) }
                }
            }

            // 2026 REPLAY Banner
            if (showReplayBanner) {
                item(key = "home_replay_banner", contentType = "replay_banner") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 3.dp,
                        shadowElevation = 4.dp,
                        border = BorderStroke(
                            width = 0.9.dp,
                            brush = Brush.horizontalGradient(
                                listOf(
                                    primaryColor.copy(alpha = 0.45f),
                                    tertiaryColor.copy(alpha = 0.30f)
                                )
                            )
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = hPad, vertical = 4.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(onClick = onOpenWrapped)
                            .testTag("replay_banner_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            primaryColor.copy(alpha = 0.14f),
                                            tertiaryColor.copy(alpha = 0.08f),
                                            Color.Transparent
                                        )
                                    )
                                )
                                .padding(horizontal = 14.dp, vertical = 12.dp),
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
                        onOpenCustomizeCards = onOpenCustomizeCards,
                        onOpenTrackOptions = onOpenTrackOptions
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }

            // Voice AI Queue & Mood Reader Entry Card
            item(key = "home_ai_mood_entry", contentType = "ai_entry") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    tonalElevation = 4.dp,
                    shadowElevation = 6.dp,
                    border = BorderStroke(
                        width = 1.dp,
                        brush = Brush.horizontalGradient(
                            listOf(
                                primaryColor.copy(alpha = 0.55f),
                                tertiaryColor.copy(alpha = 0.45f)
                            )
                        )
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = hPad, vertical = 2.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(onClick = onOpenAiHub)
                        .testTag("home_ai_mood_card")
                ) {
                    Row(
                        modifier = Modifier
                            .background(aiMoodBrush)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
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
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "VOICE AI DJ · AUTO QUEUE",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (isGeneratingVoiceQueue) {
                                    "Creating your custom AI song queue…"
                                } else {
                                    "Speak any mood or singer — AI queues & plays it"
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 2
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable(enabled = !isGeneratingVoiceQueue) { launchVoiceAiQueue() }
                                .testTag("home_voice_ai_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (isGeneratingVoiceQueue) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Mic,
                                        contentDescription = "Speak for AI Queue",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = if (isGeneratingVoiceQueue) "Wait" else "Speak",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Automatic TinyFish AI "MORE LIKE WHAT YOU LISTEN TO" (updates live as user plays music)
            if (personalizedSongs.isNotEmpty()) {
                item(key = "home_auto_ai_mix", contentType = "auto_ai_mix") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = hPad, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "MORE LIKE WHAT YOU LISTEN TO",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.tertiaryContainer
                                    ) {
                                        Text(
                                            text = autoTasteBadge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = personalizedSubtitle,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = hPad, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistChip(
                            onClick = { personalizedSongs.firstOrNull()?.let { onPlayTrack(it, personalizedSongs) } },
                            leadingIcon = {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("Play Mix", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("home_ai_play_all")
                        )
                        AssistChip(
                            onClick = { onShufflePlay(personalizedSongs) },
                            leadingIcon = {
                                Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("Shuffle Like This", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("home_ai_shuffle")
                        )
                    }

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = rowCardInset),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("home_auto_ai_row")
                    ) {
                        items(personalizedSongs, key = { "auto_ai_${it.id}" }, contentType = { "track_card" }) { track ->
                            TrackCardHorizontal(
                                track = track,
                                isCurrentTrack = track.id == currentTrackId,
                                onClick = { onPlayTrack(track, personalizedSongs) },
                                onMoreClick = { onOpenTrackOptions(track) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }

            // YouTube Music Synced Albums Section (Personalized Spotlight + Row/Grid Toggle + Sync Action)
            if (personalizedAlbums.isNotEmpty() || isSyncingAlbums) {
                item(key = "home_albums_section", contentType = "album_section") {
                    val spotlightAlbum = personalizedAlbums.firstOrNull()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = hPad, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Album,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "CURATED STUDIO ALBUMS",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (!topListenedArtist.isNullOrBlank()) {
                                        "Synced for your $topListenedArtist & music taste"
                                    } else {
                                        "Official studio & soundtrack albums synced live"
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                modifier = Modifier.testTag("home_auto_synced_albums_badge")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (isSyncingAlbums) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(13.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = "Automatically synced studio albums",
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = if (isSyncingAlbums) "Auto-syncing" else "Auto-synced",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showAlbumsAsGrid = !showAlbumsAsGrid },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("home_albums_view_toggle")
                            ) {
                                Icon(
                                    imageVector = if (showAlbumsAsGrid) Icons.AutoMirrored.Filled.List else Icons.Filled.GridView,
                                    contentDescription = if (showAlbumsAsGrid) "Switch albums to horizontal row" else "Switch albums to grid view",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    if (personalizedAlbums.isEmpty() && isSyncingAlbums) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = hPad, vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Text(
                                    text = "Auto-syncing personalized studio albums…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Featured Spotlight Album Banner
                    if (spotlightAlbum != null) {
                        val isSpotlightSaved = spotlightAlbum.id in savedAlbumIds ||
                            spotlightAlbum.title.trim().lowercase() in savedAlbumIds
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = hPad, vertical = 6.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { onOpenAlbum(spotlightAlbum) }
                                .testTag("home_featured_album_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .background(featuredAlbumBrush)
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArtworkImage(
                                    artworkUrl = spotlightAlbum.artworkUrl,
                                    contentDescription = spotlightAlbum.title,
                                    modifier = Modifier.size(72.dp),
                                    cornerRadius = 12.dp,
                                    maxSizePx = 256
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                    ) {
                                        Text(
                                            text = buildString {
                                                append(spotlightAlbum.sourceLabel.uppercase())
                                                if (spotlightAlbum.year.isNotBlank()) append(" · ${spotlightAlbum.year}")
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = spotlightAlbum.title,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append(spotlightAlbum.artist)
                                            if (spotlightAlbum.tracks.isNotEmpty()) {
                                                append(" · ${spotlightAlbum.tracks.size} songs")
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onToggleSaveAlbum(spotlightAlbum) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("home_spotlight_save_album_btn")
                                ) {
                                    Icon(
                                        imageVector = if (isSpotlightSaved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                        contentDescription = if (isSpotlightSaved) "Remove album" else "Save album",
                                        tint = if (isSpotlightSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            val firstTrack = spotlightAlbum.tracks.firstOrNull()
                                            if (firstTrack != null) {
                                                onPlayTrack(firstTrack, spotlightAlbum.tracks)
                                            } else {
                                                onOpenAlbum(spotlightAlbum)
                                            }
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.PlayArrow,
                                            contentDescription = "Play ${spotlightAlbum.title}",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (showAlbumsAsGrid) {
                        val albumRows = remember(personalizedAlbums, albumGridColumns) {
                            personalizedAlbums.chunked(albumGridColumns)
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = hPad, vertical = 4.dp)
                                .testTag("home_albums_grid"),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            albumRows.forEach { rowAlbums ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowAlbums.forEach { album ->
                                        val isSaved = album.id in savedAlbumIds ||
                                            album.title.trim().lowercase() in savedAlbumIds
                                        key(album.id) {
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(16.dp))
                                                .clickable { onOpenAlbum(album) }
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Box {
                                                    ArtworkImage(
                                                        artworkUrl = album.artworkUrl,
                                                        contentDescription = album.title,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(if (isWide) 152.dp else 132.dp),
                                                        cornerRadius = 12.dp,
                                                        maxSizePx = 360
                                                    )
                                                    IconButton(
                                                        onClick = { onToggleSaveAlbum(album) },
                                                        modifier = Modifier
                                                            .align(Alignment.TopEnd)
                                                            .minimumInteractiveComponentSize()
                                                    ) {
                                                        Surface(
                                                            shape = CircleShape,
                                                            color = if (isSaved) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.65f),
                                                            modifier = Modifier.size(28.dp)
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(
                                                                    imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                                                    contentDescription = if (isSaved) "Saved" else "Save album",
                                                                    tint = if (isSaved) MaterialTheme.colorScheme.onPrimary else Color.White,
                                                                    modifier = Modifier.size(15.dp)
                                                                )
                                                            }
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
                                                        append(album.artist)
                                                        if (album.year.isNotBlank()) append(" · ${album.year}")
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        }
                                    }
                                    repeat(albumGridColumns - rowAlbums.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    } else if (personalizedAlbums.isNotEmpty()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = rowCardInset),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.testTag("home_albums_row")
                        ) {
                            items(personalizedAlbums, key = { "alb_${it.id}" }, contentType = { "album_card" }) { album ->
                                val isSaved = album.id in savedAlbumIds ||
                                    album.title.trim().lowercase() in savedAlbumIds
                                AlbumCardHorizontal(
                                    album = album,
                                    isSaved = isSaved,
                                    onToggleSave = { onToggleSaveAlbum(album) },
                                    onClick = { onOpenAlbum(album) }
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }

            // Dynamic "Similar to <Artist>" Horizontal Shelves
            if (similarShelves.isNotEmpty()) {
                items(similarShelves, key = { "shelf_${it.seedId}" }, contentType = { "similar_shelf" }) { shelf ->
                    val fromHistory = recentHistory.any { t ->
                        t.artist.contains(shelf.seedLabel, ignoreCase = true)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    EchoSectionHeader(
                        title = if (fromHistory) {
                            "BECAUSE YOU LISTENED TO ${shelf.seedLabel.uppercase()}"
                        } else {
                            "SIMILAR TO ${shelf.seedLabel.uppercase()}"
                        },
                        subtitle = if (fromHistory) {
                            "Personalized from your recent plays"
                        } else {
                            "Curated hits from ${shelf.seedLabel}"
                        },
                        horizontalPadding = hPad,
                        onClickArrow = { shelf.tracks.firstOrNull()?.let { onPlayTrack(it, shelf.tracks) } }
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = rowCardInset),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("similar_shelf_${shelf.seedId}")
                    ) {
                        items(shelf.tracks, key = { "shelf_track_${shelf.seedId}_${it.id}" }, contentType = { "track_card" }) { track ->
                            TrackCardHorizontal(
                                track = track,
                                isCurrentTrack = track.id == currentTrackId,
                                onClick = { onPlayTrack(track, shelf.tracks) },
                                onMoreClick = { onOpenTrackOptions(track) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }

            // BAND BAAJA BARAAT / THROWBACK TO THE OG ERAS OF MUSIC
            if (throwbackPlaylists.isNotEmpty()) {
                item(key = "home_throwback", contentType = "curated_row") {
                    EchoSectionHeader(
                        title = "GET READY! SHAADI SEASON IS UPON US ✨",
                        subtitle = "BAND BAAJA BARAAT & OG ERAS",
                        horizontalPadding = hPad,
                        onClickArrow = null
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = rowCardInset),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(throwbackPlaylists, key = { it.id }, contentType = { "curated_card" }) { pl ->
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
                item(key = "home_new_releases", contentType = "new_releases_row") {
                    EchoSectionHeader(
                        title = "NEW RELEASES",
                        subtitle = "Newest Bollywood & Desi Drops First",
                        horizontalPadding = hPad,
                        onClickArrow = { newReleases.firstOrNull()?.let { onPlayTrack(it, newReleases) } }
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = rowCardInset),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(newReleases, key = { "nr_${it.id}" }, contentType = { "track_card" }) { track ->
                            TrackCardHorizontal(
                                track = track,
                                isCurrentTrack = track.id == currentTrackId,
                                onClick = { onPlayTrack(track, newReleases) },
                                onMoreClick = { onOpenTrackOptions(track) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                }
            }

            // HINDI HITS (Spotify-style Bollywood Playlists)
            if (hindiHitPlaylists.isNotEmpty()) {
                item(key = "home_hindi_hits", contentType = "curated_row") {
                    EchoSectionHeader(
                        title = "HINDI HITS",
                        subtitle = "Spotify-style Bollywood & Punjabi mixes",
                        horizontalPadding = hPad,
                        onClickArrow = null
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = rowCardInset),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(hindiHitPlaylists, key = { it.id }, contentType = { "curated_card" }) { pl ->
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
                item(key = "home_recent_history", contentType = "recent_row") {
                    EchoSectionHeader(
                        title = "RECENTLY PLAYED",
                        subtitle = "Jump right back in",
                        horizontalPadding = hPad,
                        onClickArrow = onOpenHistory
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = rowCardInset),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(recentHistory.take(10), key = { "rec_${it.id}" }, contentType = { "track_card" }) { track ->
                            TrackCardHorizontal(
                                track = track,
                                isCurrentTrack = track.id == currentTrackId,
                                onClick = { onPlayTrack(track, recentHistory) },
                                onMoreClick = { onOpenTrackOptions(track) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                }
            }

            // Playable Latest & Popular Mix (shown when "All" chip is active; specific mood chips appear at top!)
            if (selectedMood == "All") {
                item(key = "home_mood_header", contentType = "section_header") {
                    EchoSectionHeader(
                        title = "LATEST BOLLYWOOD & DESI HITS",
                        subtitle = "Updated 2024–2026 hits on top · classics below",
                        horizontalPadding = hPad,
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
                            Box(modifier = Modifier.padding(horizontal = trackRowInset)) {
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
            }

        }
    }
}

@Composable
private fun EchoSectionHeader(
    title: String,
    subtitle: String?,
    horizontalPadding: Dp = 16.dp,
    onClickArrow: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                modifier = Modifier.size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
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
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable(onClick = onClickArrow)
            ) {
                Box(
                    modifier = Modifier.padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "See all",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
