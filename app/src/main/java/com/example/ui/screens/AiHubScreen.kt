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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AlbumCollection
import com.example.model.MoodReadingResult
import com.example.model.Track
import com.example.ui.components.AlbumCardHorizontal
import com.example.ui.components.ArtworkImage
import com.example.ui.components.TrackCardHorizontal
import com.example.ui.components.TrackListItem
import com.example.ui.viewmodel.MoodUiState
import java.util.Locale

private val quickMoodPrompts = listOf(
    "Auto-read my mood from recent songs",
    "Late night chill drive & lo-fi synth",
    "Deep focus instrumental & calm ambient",
    "High energy gym & workout pump",
    "Emotional heartbreak slow ballads",
    "Feel-good upbeat pop & dance",
    "Rainy 90s Hindi nostalgia"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiHubScreen(
    moodUiState: MoodUiState,
    currentTrack: Track?,
    currentTrackId: String?,
    isPlaying: Boolean,
    downloadingIds: Set<String>,
    onReadMood: (String) -> Unit,
    onSaveMoodPlaylist: (MoodReadingResult) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onAddToQueue: (Track) -> Unit = {},
    onToggleFavorite: (Track) -> Unit,
    onOpenTrackOptions: (Track) -> Unit,
    onAnalyzeCurrentSongDna: (Track) -> Unit,
    onOpenAlbum: (AlbumCollection) -> Unit = {},
    isGeneratingVoiceQueue: Boolean = false,
    onVoiceAiQueue: (String) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var moodPrompt by rememberSaveable { mutableStateOf("") }
    val voiceQueueLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrBlank()) {
                moodPrompt = spoken
                onVoiceAiQueue(spoken)
            }
        }
    }

    fun launchVoiceQueuePrompt() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak mood, singer, or vibe…")
        }
        try {
            voiceQueueLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            onShowMessage("Voice recognition is unavailable on this device")
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val auraCenter = Offset(size.width * 0.22f, size.height * 0.10f)
                val auraRadius = size.width * 0.65f
                val auraBrush = Brush.radialGradient(
                    colors = listOf(primaryColor.copy(alpha = 0.18f), Color.Transparent),
                    center = auraCenter,
                    radius = auraRadius
                )
                onDrawBehind {
                    drawCircle(brush = auraBrush, radius = auraRadius, center = auraCenter)
                }
            }
    ) {
        val isWide = maxWidth >= 600.dp
        val hPad = if (isWide) 24.dp else 16.dp
        val bottomPad = if (isWide) 48.dp else 180.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 960.dp)
                .align(Alignment.Center)
                .statusBarsPadding()
                .testTag("ai_hub_screen"),
            contentPadding = PaddingValues(start = hPad, end = hPad, top = 14.dp, bottom = bottomPad),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.45f)),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Psychology,
                            contentDescription = "TinyFish AI Hub",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "AI Hub",
                        style = MaterialTheme.typography.headlineLarge
                    )
                    Text(
                        text = "TinyFish AI Mood Reader · Song DNA · Lyrics AI",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // TinyFish AI Mood Reader Input Card
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                border = BorderStroke(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        listOf(primaryColor.copy(alpha = 0.48f), tertiaryColor.copy(alpha = 0.36f))
                    )
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "How are you feeling right now?",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Describe your vibe or let TinyFish AI read your mood from your listening history and time of day.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = moodPrompt,
                        onValueChange = { moodPrompt = it },
                        placeholder = { Text("e.g., Late night chill drive, Arijit sad songs, workout bass…") },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (moodPrompt.isNotEmpty()) {
                                    IconButton(
                                        onClick = { moodPrompt = "" },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = "Clear mood prompt")
                                    }
                                }
                                IconButton(
                                    onClick = { launchVoiceQueuePrompt() },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("ai_hub_voice_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Mic,
                                        contentDescription = "Speak prompt for AI queue",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        },
                        maxLines = 2,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_mood_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        quickMoodPrompts.forEach { prompt ->
                            AssistChip(
                                onClick = {
                                    moodPrompt = prompt
                                    onVoiceAiQueue(prompt)
                                },
                                label = { Text(prompt) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                if (moodPrompt.isBlank()) {
                                    launchVoiceQueuePrompt()
                                } else {
                                    onVoiceAiQueue(moodPrompt)
                                }
                            },
                            enabled = !isGeneratingVoiceQueue,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("ai_hub_voice_play_btn")
                        ) {
                            if (isGeneratingVoiceQueue) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when {
                                    isGeneratingVoiceQueue -> "Building…"
                                    moodPrompt.isBlank() -> "Speak & Auto-Play"
                                    else -> "AI Queue & Play"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = { onReadMood(moodPrompt) },
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("read_mood_btn")
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (moodPrompt.isBlank()) "Read History" else "Preview Mix",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Current Track AI Quick Card (Song DNA)
        if (currentTrack != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .clickable { onAnalyzeCurrentSongDna(currentTrack) }
                        .testTag("ai_hub_song_dna_card")
                ) {
                    Row(
                        modifier = Modifier
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.08f)
                                    )
                                )
                            )
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ArtworkImage(
                            artworkUrl = currentTrack.artworkUrl,
                            contentDescription = currentTrack.title,
                            modifier = Modifier.size(52.dp),
                            cornerRadius = 12.dp,
                            maxSizePx = 192
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "TINYFISH AI · SONG DNA",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = currentTrack.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Decode sonic spectrum & similar hits",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.GraphicEq,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Decode",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                }
            }
        }

        // TinyFish AI Mood Result Display
        when (moodUiState) {
            is MoodUiState.Idle -> Unit

            is MoodUiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "TinyFish AI is reading your mood & matching songs & albums…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            is MoodUiState.Error -> {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "TinyFish AI Mood Reader",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = moodUiState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            is MoodUiState.Success -> {
                val res = moodUiState.result
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
                                        )
                                    )
                                )
                                .padding(18.dp)
                        ) {
                            Text(
                                text = "MOOD DETECTED · ${res.detectedMood.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = res.playlistTitle,
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = res.moodSummary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = {
                                        res.tracks.firstOrNull()?.let { onPlayTrack(it, res.tracks) }
                                    },
                                    enabled = res.tracks.isNotEmpty(),
                                    shape = CircleShape
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Play Mix")
                                }
                                OutlinedButton(
                                    onClick = { onSaveMoodPlaylist(res) },
                                    enabled = res.tracks.isNotEmpty(),
                                    shape = CircleShape
                                ) {
                                    Icon(Icons.Filled.BookmarkAdd, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Save Playlist")
                                }
                            }
                        }
                    }
                }

                // Playable Cards Carousel
                if (res.albums.isNotEmpty()) {
                    item {
                        Text(
                            text = "Matching Albums",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(res.albums, key = { "mood_album_${it.id}" }) { album ->
                                AlbumCardHorizontal(
                                    album = album,
                                    onClick = { onOpenAlbum(album) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }

                if (res.tracks.isNotEmpty()) {
                    item {
                        Text(
                            text = "Play in Cards",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(res.tracks, key = { "mood_card_${it.id}" }) { track ->
                                TrackCardHorizontal(
                                    track = track,
                                    isCurrentTrack = track.id == currentTrackId,
                                    onClick = { onPlayTrack(track, res.tracks) },
                                    onMoreClick = { onOpenTrackOptions(track) }
                                )
                            }
                        }
                    }

                    items(res.tracks, key = { "mood_row_${it.id}" }) { track ->
                        TrackListItem(
                            track = track,
                            isCurrentTrack = track.id == currentTrackId,
                            isPlaying = isPlaying,
                            isDownloading = track.id in downloadingIds,
                            onClick = { onPlayTrack(track, res.tracks) },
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
