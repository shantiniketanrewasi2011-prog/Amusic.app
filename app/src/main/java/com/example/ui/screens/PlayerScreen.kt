package com.example.ui.screens

import android.annotation.SuppressLint
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.model.PlayerContentMode
import com.example.model.PlayerStyle
import com.example.model.RepeatModeOption
import com.example.model.SleepTimerOption
import com.example.model.Track
import com.example.model.TrackSource
import com.example.player.PlayerUiState
import com.example.ui.components.ArtworkImage
import com.example.ui.components.EqualizerBars
import com.example.ui.components.ScallopedCircleShape
import com.example.ui.components.formatDurationMs
import com.example.ui.components.formatDurationSec
import com.example.ui.viewmodel.LyricsTranslationUiState
import com.example.ui.viewmodel.LyricsUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    playerState: PlayerUiState,
    playerStyle: PlayerStyle,
    showAudioBadge: Boolean,
    hdAudioEnabled: Boolean = true,
    audioQualityBadge: String = "FULL HD · 320K",
    lyricsState: LyricsUiState,
    translationState: LyricsTranslationUiState,
    isFavorite: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    showLyrics: Boolean,
    ambientMode: Boolean,
    onSetShowLyrics: (Boolean) -> Unit,
    onSetAmbientMode: (Boolean) -> Unit,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSelectContentMode: (PlayerContentMode) -> Unit,
    onRefreshYouTubeVideo: () -> Unit,
    onStartAiRadio: (Track) -> Unit,
    onOpenSongDna: (Track) -> Unit,
    onOpenOptions: (Track) -> Unit,
    onShareTrack: (Track) -> Unit,
    onShareLyricLine: (Track, String) -> Unit = { _, _ -> },
    onToggleFavorite: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenTempoPitch: () -> Unit,
    onSelectSleepTimer: (SleepTimerOption) -> Unit,
    onJumpToQueueIndex: (Int) -> Unit,
    onRemoveQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit = { _, _ -> },
    onClearUpcomingQueue: () -> Unit = {},
    onShuffleUpcomingQueue: () -> Unit = {},
    onSaveQueueAsPlaylist: (String) -> Unit = {},
    onRetryLyrics: (Track) -> Unit,
    onTranslateLyrics: (Track, String) -> Unit,
    onClearTranslation: () -> Unit
) {
    var drivingMode by remember { mutableStateOf(false) }

    BackHandler {
        when {
            drivingMode -> drivingMode = false
            ambientMode -> onSetAmbientMode(false)
            showLyrics -> onSetShowLyrics(false)
            else -> onCollapse()
        }
    }

    val track = playerState.currentTrack ?: return
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }

    var isSeeking by remember { mutableStateOf(false) }
    var sliderDragMs by remember { mutableFloatStateOf(0f) }

    val totalDuration = playerState.durationMs.coerceAtLeast(1L)
    val displayPositionMs = if (isSeeking) sliderDragMs.toLong() else playerState.positionMs

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .testTag("player_screen")
    ) {
        val isLandscapeOrTablet = maxWidth >= 600.dp

        if (isLandscapeOrTablet) {
            // 2-Pane Echo Landscape / Tablet Layout (matching Screenshots 1 & 3)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 14.dp)
            ) {
                // Top Bar: Collapse + Segmented Pill on Left + Badge / More on Right
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        IconButton(
                            onClick = onCollapse,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("player_collapse_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                contentDescription = "Minimize player",
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        PlayerModeSegmentedPill(
                            contentMode = playerState.contentMode,
                            showLyrics = showLyrics,
                            onSelectMode = { mode ->
                                onSetShowLyrics(false)
                                onSelectContentMode(mode)
                            }
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (showAudioBadge) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onOpenEqualizer() }
                                    .testTag("player_hd_badge")
                            ) {
                                Text(
                                    text = if (playerState.contentMode == PlayerContentMode.VIDEO) {
                                        "YOUTUBE VIDEO"
                                    } else if (hdAudioEnabled) {
                                        audioQualityBadge
                                    } else {
                                        track.source.label
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = { drivingMode = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("player_drive_mode_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DirectionsCar,
                                contentDescription = "Car Drive Mode"
                            )
                        }
                        IconButton(
                            onClick = { onShareTrack(track) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("player_share_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = "Share track"
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Main 2-Pane Content
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left Pane: Album Art / Direct YouTube Video / Lyrics / Music Flow
                    Box(
                        modifier = Modifier
                            .weight(0.46f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        PlayerCenterStage(
                            track = track,
                            playerState = playerState,
                            playerStyle = playerStyle,
                            showLyrics = showLyrics,
                            lyricsState = lyricsState,
                            translationState = translationState,
                            displayPositionMs = displayPositionMs,
                            onSeekTo = onSeekTo,
                            onRetryLyrics = onRetryLyrics,
                            onTranslateLyrics = onTranslateLyrics,
                            onClearTranslation = onClearTranslation,
                            onShareLyricLine = { line -> onShareLyricLine(track, line) },
                            onRefreshYouTube = onRefreshYouTubeVideo,
                            onSwitchToSong = { onSelectContentMode(PlayerContentMode.SONG) },
                            onSparkFlow = { onStartAiRadio(track) }
                        )
                    }

                    // Right Pane: Metadata + 3 Square Actions + Seekbar + Squircle Transport Controls
                    Column(
                        modifier = Modifier
                            .weight(0.54f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))

                            // 3 Rounded-Square Action Buttons (Download | Song DNA | Favorite) matching Screenshots 1 & 3
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (track.source != TrackSource.LOCAL) {
                                    EchoSquareActionButton(
                                        onClick = { if (!isDownloading && !isDownloaded) onDownloadTrack(track) },
                                        highlighted = isDownloaded,
                                        testTag = "player_download_btn"
                                    ) {
                                        when {
                                            isDownloading -> CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp
                                            )
                                            isDownloaded -> Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = "Downloaded offline",
                                                tint = MaterialTheme.colorScheme.onPrimary
                                            )
                                            else -> Icon(
                                                imageVector = Icons.Filled.Download,
                                                contentDescription = "Download track"
                                            )
                                        }
                                    }
                                }
                                EchoSquareActionButton(
                                    onClick = { onOpenSongDna(track) },
                                    highlighted = false,
                                    testTag = "player_song_dna_btn"
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = "TinyFish AI Song DNA",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                EchoSquareActionButton(
                                    onClick = { onToggleFavorite(track) },
                                    highlighted = isFavorite,
                                    testTag = "player_favorite_btn"
                                ) {
                                    Icon(
                                        imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                        contentDescription = if (isFavorite) "Remove favorite" else "Favorite track"
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        // Seekbar + Timestamps
                        Slider(
                            value = displayPositionMs.toFloat().coerceIn(0f, totalDuration.toFloat()),
                            onValueChange = { value ->
                                isSeeking = true
                                sliderDragMs = value
                            },
                            onValueChangeFinished = {
                                onSeekTo(sliderDragMs.toLong())
                                isSeeking = false
                            },
                            valueRange = 0f..totalDuration.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color.White,
                                inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("player_seekbar")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formatDurationMs(displayPositionMs),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            StatusHintLabel(playerState)
                            Text(
                                text = formatDurationMs(totalDuration),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.height(22.dp))

                        // Squircle Transport Row matching Screenshot 3 (Previous | Play/Pause | Next)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable(onClick = onSkipPrevious)
                                    .testTag("player_prev_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.SkipPrevious,
                                        contentDescription = "Previous track",
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = Color.White,
                                shadowElevation = 8.dp,
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .clickable(onClick = onTogglePlayPause)
                                    .testTag("player_play_pause_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (playerState.isBuffering) {
                                        CircularProgressIndicator(
                                            color = Color(0xFF141218),
                                            strokeWidth = 3.dp,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (playerState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                            contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                                            tint = Color(0xFF141218),
                                            modifier = Modifier.size(36.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable(onClick = onSkipNext)
                                    .testTag("player_next_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.SkipNext,
                                        contentDescription = "Next track",
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Bottom Action Bar matching Screenshots 1 & 3: 5 square icons on left + Circular More on right
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EchoSquareActionButton(
                            onClick = { showQueueSheet = true },
                            highlighted = false,
                            testTag = "player_queue_btn"
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Open queue")
                                if (playerState.queue.size > 1) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                    ) {
                                        Text(
                                            text = "${playerState.queue.size.coerceAtMost(99)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        }
                        EchoSquareActionButton(
                            onClick = { showSleepDialog = true },
                            highlighted = playerState.sleepTimerRemainingSec > 0,
                            testTag = "player_sleep_btn"
                        ) {
                            Icon(Icons.Filled.Bedtime, contentDescription = "Sleep timer")
                        }
                        EchoSquareActionButton(
                            onClick = { onSetShowLyrics(!showLyrics) },
                            highlighted = showLyrics,
                            testTag = "player_lyrics_btn"
                        ) {
                            Icon(Icons.Filled.Lyrics, contentDescription = "Toggle synced lyrics")
                        }
                        EchoSquareActionButton(
                            onClick = onToggleShuffle,
                            highlighted = playerState.shuffleEnabled,
                            testTag = "player_shuffle_btn"
                        ) {
                            Icon(Icons.Filled.Shuffle, contentDescription = "Toggle shuffle")
                        }
                        EchoSquareActionButton(
                            onClick = onCycleRepeat,
                            highlighted = playerState.repeatMode != RepeatModeOption.OFF,
                            testTag = "player_repeat_btn"
                        ) {
                            Icon(
                                imageVector = if (playerState.repeatMode == RepeatModeOption.ONE) {
                                    Icons.Filled.RepeatOne
                                } else {
                                    Icons.Filled.Repeat
                                },
                                contentDescription = "Cycle repeat mode"
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color.White,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .clickable { onOpenOptions(track) }
                            .testTag("player_more_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "More song options",
                                tint = Color(0xFF141218)
                            )
                        }
                    }
                }
            }
        } else {
            // Portrait Phone Layout
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxSize()
                    .align(Alignment.Center)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onCollapse,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("player_collapse_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = "Minimize player",
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    PlayerModeSegmentedPill(
                        contentMode = playerState.contentMode,
                        showLyrics = showLyrics,
                        onSelectMode = { mode ->
                            onSetShowLyrics(false)
                            onSelectContentMode(mode)
                        }
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { drivingMode = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("player_drive_mode_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DirectionsCar,
                                contentDescription = "Car Drive Mode"
                            )
                        }
                        IconButton(
                            onClick = { onOpenOptions(track) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("player_more_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "More song options"
                            )
                        }
                    }
                }

                if (showAudioBadge) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onOpenEqualizer() }
                            .testTag("player_hd_badge")
                    ) {
                        Text(
                            text = if (playerState.contentMode == PlayerContentMode.VIDEO) {
                                "YOUTUBE VIDEO"
                            } else if (hdAudioEnabled) {
                                audioQualityBadge
                            } else {
                                track.source.label
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    PlayerCenterStage(
                        track = track,
                        playerState = playerState,
                        playerStyle = playerStyle,
                        showLyrics = showLyrics,
                        lyricsState = lyricsState,
                        translationState = translationState,
                        displayPositionMs = displayPositionMs,
                        onSeekTo = onSeekTo,
                        onRetryLyrics = onRetryLyrics,
                        onTranslateLyrics = onTranslateLyrics,
                        onClearTranslation = onClearTranslation,
                        onShareLyricLine = { line -> onShareLyricLine(track, line) },
                        onRefreshYouTube = onRefreshYouTubeVideo,
                        onSwitchToSong = { onSelectContentMode(PlayerContentMode.SONG) },
                        onSparkFlow = { onStartAiRadio(track) }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.headlineMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = { onShareTrack(track) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("player_share_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "Share track",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = { onToggleFavorite(track) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("player_favorite_btn")
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = if (isFavorite) "Remove favorite" else "Favorite track",
                            tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Slider(
                    value = displayPositionMs.toFloat().coerceIn(0f, totalDuration.toFloat()),
                    onValueChange = { value ->
                        isSeeking = true
                        sliderDragMs = value
                    },
                    onValueChangeFinished = {
                        onSeekTo(sliderDragMs.toLong())
                        isSeeking = false
                    },
                    valueRange = 0f..totalDuration.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("player_seekbar")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatDurationMs(displayPositionMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StatusHintLabel(playerState)
                    Text(
                        text = formatDurationMs(totalDuration),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onToggleShuffle,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("player_shuffle_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shuffle,
                            contentDescription = "Toggle shuffle",
                            tint = if (playerState.shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = onSkipPrevious,
                        modifier = Modifier
                            .size(56.dp)
                            .testTag("player_prev_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipPrevious,
                            contentDescription = "Previous track",
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    Surface(
                        shape = ScallopedCircleShape(),
                        color = MaterialTheme.colorScheme.primary,
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .size(76.dp)
                            .clip(ScallopedCircleShape())
                            .clickable(onClick = onTogglePlayPause)
                            .testTag("player_play_pause_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (playerState.isBuffering) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(28.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = if (playerState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onSkipNext,
                        modifier = Modifier
                            .size(56.dp)
                            .testTag("player_next_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = "Next track",
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    IconButton(
                        onClick = onCycleRepeat,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("player_repeat_btn")
                    ) {
                        Icon(
                            imageVector = if (playerState.repeatMode == RepeatModeOption.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                            contentDescription = "Cycle repeat mode",
                            tint = if (playerState.repeatMode != RepeatModeOption.OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onSetShowLyrics(!showLyrics) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("player_lyrics_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lyrics,
                                contentDescription = "Toggle synced lyrics",
                                tint = if (showLyrics) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = { showQueueSheet = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("player_queue_btn")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (playerState.queue.size > 1) {
                                        Badge(containerColor = MaterialTheme.colorScheme.primary) {
                                            Text("${playerState.queue.size.coerceAtMost(99)}")
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                    contentDescription = "Open queue",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (track.source != TrackSource.LOCAL) {
                            IconButton(
                                onClick = { if (!isDownloading && !isDownloaded) onDownloadTrack(track) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("player_download_btn")
                            ) {
                                when {
                                    isDownloading -> CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp
                                    )
                                    isDownloaded -> Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Downloaded offline",
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                    else -> Icon(
                                        imageVector = Icons.Filled.Download,
                                        contentDescription = "Download track",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = { onOpenSongDna(track) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("player_song_dna_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = "TinyFish AI Song DNA",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        IconButton(
                            onClick = onOpenEqualizer,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("player_eq_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Equalizer,
                                contentDescription = "Audio Equalizer",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = onOpenTempoPitch,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("player_speed_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tune,
                                contentDescription = "Tempo and pitch",
                                tint = if (playerState.playbackSpeed != 1.0f || playerState.playbackPitch != 1.0f) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }

                        IconButton(
                            onClick = { showSleepDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("player_sleep_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bedtime,
                                contentDescription = "Sleep timer",
                                tint = if (playerState.sleepTimerRemainingSec > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Ambient Mode Fullscreen Overlay
        AnimatedVisibility(
            visible = ambientMode && !drivingMode,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            AmbientModeOverlay(
                track = track,
                isPlaying = playerState.isPlaying,
                onTogglePlayPause = onTogglePlayPause,
                onExit = { onSetAmbientMode(false) }
            )
        }

        // Car / Drive Safe Mode Fullscreen Overlay
        AnimatedVisibility(
            visible = drivingMode,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            DrivingModeOverlay(
                track = track,
                isPlaying = playerState.isPlaying,
                isFavorite = isFavorite,
                onTogglePlayPause = onTogglePlayPause,
                onSkipPrevious = onSkipPrevious,
                onSkipNext = onSkipNext,
                onToggleFavorite = { onToggleFavorite(track) },
                onExit = { drivingMode = false }
            )
        }
    }

    // Echo-style Queue Modal Sheet
    if (showQueueSheet) {
        val totalQueueDurationSec = remember(playerState.queue) {
            playerState.queue.sumOf { it.durationSec }
        }
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Queue",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "${playerState.queue.size} songs · ${formatDurationSec(totalQueueDurationSec)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onSetAmbientMode(true); showQueueSheet = false }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Fullscreen,
                                contentDescription = "Ambient Mode",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ambient", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QueuePillButton(
                        icon = Icons.Filled.Shuffle,
                        label = "Shuffle",
                        active = playerState.shuffleEnabled,
                        onClick = onToggleShuffle,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("queue_shuffle_pill")
                    )
                    QueuePillButton(
                        icon = if (playerState.repeatMode == RepeatModeOption.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                        label = when (playerState.repeatMode) {
                            RepeatModeOption.OFF -> "Repeat"
                            RepeatModeOption.ALL -> "Repeat All"
                            RepeatModeOption.ONE -> "Repeat 1"
                        },
                        active = playerState.repeatMode != RepeatModeOption.OFF,
                        onClick = onCycleRepeat,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("queue_repeat_pill")
                    )
                    QueuePillButton(
                        icon = Icons.Filled.Radio,
                        label = "Radio",
                        active = false,
                        onClick = {
                            onStartAiRadio(track)
                            showQueueSheet = false
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("queue_radio_pill")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistChip(
                        onClick = onShuffleUpcomingQueue,
                        leadingIcon = {
                            Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Mix Upcoming", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("queue_mix_upcoming_btn")
                    )
                    AssistChip(
                        onClick = {
                            onSaveQueueAsPlaylist("${track.title} Mix")
                        },
                        leadingIcon = {
                            Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Save Playlist", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("queue_save_playlist_btn")
                    )
                    AssistChip(
                        onClick = onClearUpcomingQueue,
                        leadingIcon = {
                            Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Clear", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("queue_clear_upcoming_btn")
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Continue Playing · Next in Queue",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.height(320.dp)
                ) {
                    itemsIndexed(playerState.queue) { index, item ->
                        val active = index == playerState.currentIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                    else Color.Transparent
                                )
                                .clickable { onJumpToQueueIndex(index) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ArtworkImage(
                                artworkUrl = item.artworkUrl,
                                contentDescription = item.title,
                                modifier = Modifier.size(44.dp),
                                cornerRadius = 10.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.artist}${if (item.durationSec > 0) " · ${formatDurationSec(item.durationSec)}" else ""}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (active) {
                                EqualizerBars(
                                    isPlaying = playerState.isPlaying,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .padding(end = 6.dp)
                                        .size(18.dp)
                                )
                            } else {
                                if (index > 0) {
                                    IconButton(
                                        onClick = { onMoveQueueItem(index, index - 1) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ArrowUpward,
                                            contentDescription = "Move up in queue",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (index < playerState.queue.lastIndex) {
                                    IconButton(
                                        onClick = { onMoveQueueItem(index, index + 1) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ArrowDownward,
                                            contentDescription = "Move down in queue",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onRemoveQueueIndex(index) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Remove from queue"
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Sleep Timer Dialog
    if (showSleepDialog) {
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            title = { Text("Sleep Timer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SleepTimerOption.entries.forEach { option ->
                        val selected = playerState.activeSleepTimer == option
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectSleepTimer(option)
                                    showSleepDialog = false
                                }
                        ) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun PlayerModeSegmentedPill(
    contentMode: PlayerContentMode,
    showLyrics: Boolean,
    onSelectMode: (PlayerContentMode) -> Unit
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
        modifier = Modifier.testTag("player_mode_segmented_pill")
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlayerContentMode.entries.forEach { mode ->
                val selected = contentMode == mode && !showLyrics
                Surface(
                    shape = CircleShape,
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onSelectMode(mode) }
                        .testTag("player_mode_${mode.name.lowercase()}")
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerCenterStage(
    track: Track,
    playerState: PlayerUiState,
    playerStyle: PlayerStyle,
    showLyrics: Boolean,
    lyricsState: LyricsUiState,
    translationState: LyricsTranslationUiState,
    displayPositionMs: Long,
    onSeekTo: (Long) -> Unit,
    onRetryLyrics: (Track) -> Unit,
    onTranslateLyrics: (Track, String) -> Unit,
    onClearTranslation: () -> Unit,
    onShareLyricLine: (String) -> Unit,
    onRefreshYouTube: () -> Unit,
    onSwitchToSong: () -> Unit,
    onSparkFlow: () -> Unit
) {
    AnimatedContent(
        targetState = if (showLyrics) "LYRICS" else playerState.contentMode.name,
        label = "player_center_content"
    ) { stage ->
        when (stage) {
            "LYRICS" -> {
                LyricsPanel(
                    lyricsState = lyricsState,
                    translationState = translationState,
                    positionMs = displayPositionMs,
                    onSeekTo = onSeekTo,
                    onRetryLyrics = { onRetryLyrics(track) },
                    onTranslateLyrics = { lang -> onTranslateLyrics(track, lang) },
                    onClearTranslation = onClearTranslation,
                    onShareLyricLine = onShareLyricLine
                )
            }

            PlayerContentMode.VIDEO.name -> {
                YouTubeDirectVideoStage(
                    track = track,
                    youtubeVideoId = playerState.activeYouTubeVideoId,
                    isLoadingVideo = playerState.isLoadingVideo,
                    onRefreshYouTube = onRefreshYouTube,
                    onSwitchToSong = onSwitchToSong
                )
            }

            PlayerContentMode.MUSIC_FLOW.name -> {
                MusicFlowStage(
                    track = track,
                    nextTrack = playerState.queue.getOrNull(playerState.currentIndex + 1),
                    isPlaying = playerState.isPlaying,
                    onSparkFlow = onSparkFlow
                )
            }

            else -> {
                if (playerStyle == PlayerStyle.VINYL_GLASS) {
                    VinylGlassArtwork(
                        artworkUrl = track.artworkUrl,
                        title = track.title,
                        isPlaying = playerState.isPlaying
                    )
                } else {
                    ArtworkImage(
                        artworkUrl = track.artworkUrl,
                        contentDescription = "${track.title} cover art",
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .aspectRatio(1f),
                        cornerRadius = 28.dp
                    )
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun YouTubeDirectVideoStage(
    track: Track,
    youtubeVideoId: String?,
    isLoadingVideo: Boolean,
    onRefreshYouTube: () -> Unit,
    onSwitchToSong: () -> Unit
) {
    val context = LocalContext.current
    var reloadKey by remember { mutableIntStateOf(0) }

    val targetUrl = remember(track.id, youtubeVideoId, reloadKey) {
        if (!youtubeVideoId.isNullOrBlank()) {
            "https://m.youtube.com/watch?v=$youtubeVideoId"
        } else {
            val q = Uri.encode("${track.title} ${track.artist} official video")
            "https://m.youtube.com/results?search_query=$q"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("player_video_stage"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .clip(RoundedCornerShape(22.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (isLoadingVideo && youtubeVideoId.isNullOrBlank()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color.White)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Loading YouTube video…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )
                }
            } else {
                val webView = remember(context) {
                    WebView(context).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            mediaPlaybackRequiresUserGesture = false
                            loadWithOverviewMode = true
                            useWideViewPort = true
                            cacheMode = WebSettings.LOAD_DEFAULT
                        }
                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val url = request?.url?.toString().orEmpty()
                                return !(url.startsWith("https://") || url.startsWith("http://"))
                            }
                        }
                    }
                }

                DisposableEffect(webView) {
                    onDispose {
                        webView.stopLoading()
                        webView.onPause()
                        webView.destroy()
                    }
                }

                AndroidView(
                    factory = { webView },
                    update = { view ->
                        if (view.url != targetUrl) {
                            view.loadUrl(targetUrl)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (!youtubeVideoId.isNullOrBlank()) {
                    "Playing directly from YouTube"
                } else {
                    "YouTube Video Search"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = {
                        reloadKey++
                        onRefreshYouTube()
                    }
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reload")
                }
                TextButton(onClick = onSwitchToSong) {
                    Text("Audio Mode")
                }
            }
        }
    }
}

@Composable
private fun EchoSquareActionButton(
    onClick: () -> Unit,
    highlighted: Boolean,
    testTag: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (highlighted) Color.White else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (highlighted) Color(0xFF141218) else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
private fun StatusHintLabel(playerState: PlayerUiState) {
    when {
        playerState.sleepTimerRemainingSec > 0 -> {
            val mins = playerState.sleepTimerRemainingSec / 60
            val secs = playerState.sleepTimerRemainingSec % 60
            Text(
                text = String.format("Sleep %d:%02d", mins, secs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
        }
        playerState.playbackSpeed != 1.0f || playerState.playbackPitch != 1.0f -> {
            Text(
                text = String.format("%.2fx · %.2fp", playerState.playbackSpeed, playerState.playbackPitch),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun MusicFlowStage(
    track: Track,
    nextTrack: Track?,
    isPlaying: Boolean,
    onSparkFlow: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .testTag("player_music_flow_stage")
    ) {
        Box(
            modifier = Modifier
                .size(210.dp)
                .clip(CircleShape)
                .border(3.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            ArtworkImage(
                artworkUrl = track.artworkUrl,
                contentDescription = track.title,
                modifier = Modifier.size(194.dp),
                cornerRadius = 97.dp
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        EqualizerBars(
            isPlaying = isPlaying,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(width = 44.dp, height = 24.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "CONTINUOUS MUSIC FLOW",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
        if (nextTrack != null) {
            Text(
                text = "Up next: ${nextTrack.title} · ${nextTrack.artist}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = onSparkFlow,
            shape = CircleShape,
            modifier = Modifier.testTag("music_flow_spark_btn")
        ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Refresh TinyFish AI Flow")
        }
    }
}

@Composable
private fun AmbientModeOverlay(
    track: Track,
    isPlaying: Boolean,
    onTogglePlayPause: () -> Unit,
    onExit: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF06050A))
            .clickable(onClick = onTogglePlayPause)
            .padding(28.dp)
            .testTag("ambient_mode_overlay"),
        contentAlignment = Alignment.Center
    ) {
        IconButton(
            onClick = onExit,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .minimumInteractiveComponentSize()
                .testTag("ambient_exit_btn")
        ) {
            Icon(
                imageVector = Icons.Filled.FullscreenExit,
                contentDescription = "Exit Ambient Mode",
                tint = Color.White.copy(alpha = 0.8f)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ArtworkImage(
                artworkUrl = track.artworkUrl,
                contentDescription = track.title,
                modifier = Modifier.size(230.dp),
                cornerRadius = 32.dp
            )
            Spacer(modifier = Modifier.height(26.dp))
            EqualizerBars(
                isPlaying = isPlaying,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(width = 48.dp, height = 26.dp)
            )
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = track.title,
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = track.artist,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White.copy(alpha = 0.65f),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = if (isPlaying) "Tap anywhere to pause" else "Paused · Tap to resume",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.45f)
            )
        }
    }
}

@Composable
private fun QueuePillButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun VinylGlassArtwork(
    artworkUrl: String?,
    title: String,
    isPlaying: Boolean
) {
    val infiniteTransition = rememberInfiniteTransition(label = "vinyl_spin")
    val angle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "vinyl_angle"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(240.dp)
                .rotate(if (isPlaying) angle else 0f)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF1F1A30),
                            Color(0xFF0A0812),
                            Color(0xFF262038),
                            Color(0xFF0A0812)
                        )
                    )
                )
                .border(
                    width = 2.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            ArtworkImage(
                artworkUrl = artworkUrl,
                contentDescription = "$title vinyl label",
                modifier = Modifier.size(156.dp),
                cornerRadius = 78.dp
            )
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.background)
                    .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        EqualizerBars(
            isPlaying = isPlaying,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(width = 36.dp, height = 22.dp)
        )
    }
}

@Composable
private fun DrivingModeOverlay(
    track: Track,
    isPlaying: Boolean,
    isFavorite: Boolean,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onExit: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050408))
            .padding(horizontal = 24.dp, vertical = 20.dp)
            .testTag("driving_mode_overlay")
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.DirectionsCar,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "DRIVE SAFE MODE",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Surface(
                shape = CircleShape,
                color = Color(0xFF1E1B29),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onExit)
                    .testTag("drive_mode_exit_btn")
            ) {
                Text(
                    text = "Exit",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
        }

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ArtworkImage(
                artworkUrl = track.artworkUrl,
                contentDescription = track.title,
                modifier = Modifier.size(180.dp),
                cornerRadius = 28.dp
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = track.title,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = track.artist,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White.copy(alpha = 0.72f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(34.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = Color(0xFF1E1B29),
                    modifier = Modifier
                        .size(86.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .clickable(onClick = onSkipPrevious)
                        .testTag("drive_prev_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.SkipPrevious,
                            contentDescription = "Previous track",
                            tint = Color.White,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(104.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onTogglePlayPause)
                        .testTag("drive_play_pause_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(50.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = Color(0xFF1E1B29),
                    modifier = Modifier
                        .size(86.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .clickable(onClick = onSkipNext)
                        .testTag("drive_next_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = "Next track",
                            tint = Color.White,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Surface(
                shape = CircleShape,
                color = if (isFavorite) MaterialTheme.colorScheme.primaryContainer else Color(0xFF1E1B29),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onToggleFavorite)
                    .testTag("drive_fav_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = if (isFavorite) "Remove favorite" else "Favorite track",
                        tint = if (isFavorite) MaterialTheme.colorScheme.onPrimaryContainer else Color.White
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isFavorite) "Liked" else "Like Song",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isFavorite) MaterialTheme.colorScheme.onPrimaryContainer else Color.White
                    )
                }
            }
        }
    }
}
