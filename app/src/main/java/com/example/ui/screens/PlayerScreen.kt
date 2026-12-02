package com.example.ui.screens

import android.annotation.SuppressLint
import android.os.Build
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn as Media3OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.abs
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.model.PlayerContentMode
import com.example.model.PlayerStyle
import com.example.model.RepeatModeOption
import com.example.model.SleepTimerOption
import com.example.model.Track
import com.example.model.TrackSource
import com.example.player.PlayerUiState
import com.example.ui.components.ArtworkImage
import com.example.ui.components.EqualizerBars
import com.example.ui.components.RotatingScallopedPlayButton
import com.example.ui.components.formatDurationMs
import com.example.ui.components.formatDurationSec
import com.example.ui.viewmodel.LyricsTranslationUiState
import com.example.ui.viewmodel.LyricsUiState
import kotlinx.coroutines.flow.StateFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    playerState: PlayerUiState,
    positionMsFlow: StateFlow<Long>,
    playerStyle: PlayerStyle,
    showAudioBadge: Boolean,
    hdAudioEnabled: Boolean = true,
    audioQualityBadge: String = "FULL HD · 320K",
    lyricsState: LyricsUiState,
    translationState: LyricsTranslationUiState,
    isFavorite: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    downloadedIds: Set<String> = emptySet(),
    downloadingIds: Set<String> = emptySet(),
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
    onTryNextVideoCandidate: () -> Unit = {},
    onStartAiRadio: (Track) -> Unit,
    onSparkFlowWithVibe: (Track, String?) -> Unit = { t, _ -> onStartAiRadio(t) },
    onOpenSongDna: (Track) -> Unit,
    onOpenOptions: (Track) -> Unit,
    onShareTrack: (Track) -> Unit,
    onShareLyricLine: (Track, String) -> Unit = { _, _ -> },
    onToggleFavorite: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenTempoPitch: () -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit = {},
    onSelectSleepTimer: (SleepTimerOption) -> Unit,
    onJumpToQueueIndex: (Int) -> Unit,
    onRemoveQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit = { _, _ -> },
    onClearUpcomingQueue: () -> Unit = {},
    onShuffleUpcomingQueue: () -> Unit = {},
    onFillAiQueue: () -> Unit = {},
    onSaveQueueAsPlaylist: (String) -> Unit = {},
    onToggleAutoQueue: (Boolean) -> Unit = {},
    onRetryLyrics: (Track) -> Unit,
    onTranslateLyrics: (Track, String) -> Unit,
    onClearTranslation: () -> Unit
) {
    var drivingMode by remember { mutableStateOf(false) }
    var isVideoFullscreen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(playerState.contentMode, showLyrics) {
        if (playerState.contentMode != PlayerContentMode.VIDEO || showLyrics) {
            isVideoFullscreen = false
        }
    }

    BackHandler {
        when {
            isVideoFullscreen -> isVideoFullscreen = false
            drivingMode -> drivingMode = false
            ambientMode -> onSetAmbientMode(false)
            showLyrics -> onSetShowLyrics(false)
            else -> onCollapse()
        }
    }

    val track = playerState.currentTrack ?: return
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }

    val totalDuration = playerState.durationMs.takeIf { it > 0L }
        ?: (track.durationSec.coerceAtLeast(1) * 1000L)

    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val backgroundColor = MaterialTheme.colorScheme.background
    val playerBgBrush = remember(primaryColor, tertiaryColor, backgroundColor) {
        Brush.verticalGradient(
            colors = listOf(
                primaryColor.copy(alpha = 0.30f),
                tertiaryColor.copy(alpha = 0.12f),
                backgroundColor,
                backgroundColor
            )
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(playerBgBrush)
            .drawWithCache {
                val topLeftOrb = Offset(size.width * 0.2f, size.height * 0.22f)
                val topLeftRadius = size.width * 0.65f
                val orb1 = Brush.radialGradient(
                    colors = listOf(primaryColor.copy(alpha = 0.22f), Color.Transparent),
                    center = topLeftOrb,
                    radius = topLeftRadius
                )
                val midRightOrb = Offset(size.width * 0.85f, size.height * 0.42f)
                val midRightRadius = size.width * 0.58f
                val orb2 = Brush.radialGradient(
                    colors = listOf(tertiaryColor.copy(alpha = 0.16f), Color.Transparent),
                    center = midRightOrb,
                    radius = midRightRadius
                )
                onDrawBehind {
                    drawCircle(brush = orb1, radius = topLeftRadius, center = topLeftOrb)
                    drawCircle(brush = orb2, radius = midRightRadius, center = midRightOrb)
                }
            }
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .testTag("player_screen")
    ) {
        val isLandscapeOrTablet = maxWidth >= 600.dp
        val isCompactHeight = maxHeight < 480.dp

        if (isLandscapeOrTablet) {
            // 2-Pane Landscape / Tablet Layout (scales gracefully on compact phones & wide tablets)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal = if (isCompactHeight) 18.dp else 24.dp,
                        vertical = if (isCompactHeight) 6.dp else 14.dp
                    )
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
                                        "VIDEO · HD AUDIO"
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

                Spacer(modifier = Modifier.height(if (isCompactHeight) 6.dp else 14.dp))

                // Main 2-Pane Content
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(if (isCompactHeight) 18.dp else 28.dp),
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
                            compactLandscape = isCompactHeight,
                            isVideoFullscreen = isVideoFullscreen,
                            totalDurationMs = totalDuration,
                            lyricsState = lyricsState,
                            translationState = translationState,
                            positionMsFlow = positionMsFlow,
                            onSeekTo = onSeekTo,
                            onRetryLyrics = onRetryLyrics,
                            onTranslateLyrics = onTranslateLyrics,
                            onClearTranslation = onClearTranslation,
                            onShareLyricLine = { line -> onShareLyricLine(track, line) },
                            onRefreshVideo = onRefreshYouTubeVideo,
                            onTryNextVideoCandidate = onTryNextVideoCandidate,
                            onEnterFullscreenVideo = { isVideoFullscreen = true },
                            onSwitchToSong = { onSelectContentMode(PlayerContentMode.SONG) },
                            onSkipNext = onSkipNext,
                            onSparkFlow = { vibe -> onSparkFlowWithVibe(track, vibe) }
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

                        Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 18.dp))

                        PlayerSeekbarSection(
                            positionMsFlow = positionMsFlow,
                            totalDuration = totalDuration,
                            playerState = playerState,
                            useLightTrack = false,
                            onSeekTo = onSeekTo
                        )

                        Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 22.dp))

                        val sideBtnSize = if (isCompactHeight) 54.dp else 72.dp
                        val mainBtnSize = if (isCompactHeight) 60.dp else 76.dp
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .size(sideBtnSize)
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable(onClick = onSkipPrevious)
                                    .testTag("player_prev_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.SkipPrevious,
                                        contentDescription = "Previous track",
                                        modifier = Modifier.size(if (isCompactHeight) 26.dp else 30.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = MaterialTheme.colorScheme.primary,
                                shadowElevation = 8.dp,
                                modifier = Modifier
                                    .size(mainBtnSize)
                                    .clip(RoundedCornerShape(22.dp))
                                    .clickable(onClick = onTogglePlayPause)
                                    .testTag("player_play_pause_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (playerState.isBuffering) {
                                        CircularProgressIndicator(
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 3.dp,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (playerState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                            contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(if (isCompactHeight) 30.dp else 36.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .size(sideBtnSize)
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable(onClick = onSkipNext)
                                    .testTag("player_next_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.SkipNext,
                                        contentDescription = "Next track",
                                        modifier = Modifier.size(if (isCompactHeight) 26.dp else 30.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(if (isCompactHeight) 6.dp else 10.dp))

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
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { onOpenOptions(track) }
                            .testTag("player_more_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "More song options",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        } else {
            // Portrait Phone Layout — zero overflow/clipping across 320dp..599dp widths
            val isNarrowPortrait = maxWidth < 400.dp
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxSize()
                    .align(Alignment.Center)
                    .padding(horizontal = if (isNarrowPortrait) 14.dp else 20.dp, vertical = 8.dp),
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

                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        PlayerModeSegmentedPill(
                            contentMode = playerState.contentMode,
                            showLyrics = showLyrics,
                            compact = isNarrowPortrait,
                            onSelectMode = { mode ->
                                onSetShowLyrics(false)
                                onSelectContentMode(mode)
                            }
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

                Spacer(modifier = Modifier.height(4.dp))

                // Scrollable quick-utility pill row in portrait (Badge + Song DNA + Tempo/Pitch + Drive + Ambient)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showAudioBadge) {
                        AssistChip(
                            onClick = onOpenEqualizer,
                            label = {
                                Text(
                                    text = if (playerState.contentMode == PlayerContentMode.VIDEO) {
                                        "VIDEO · HD AUDIO"
                                    } else if (hdAudioEnabled) {
                                        audioQualityBadge
                                    } else {
                                        track.source.label
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            },
                            modifier = Modifier.testTag("player_hd_badge")
                        )
                    }
                    AssistChip(
                        onClick = { onOpenSongDna(track) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("Song DNA", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("player_song_dna_btn")
                    )
                    AssistChip(
                        onClick = onOpenTempoPitch,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Tune,
                                contentDescription = null,
                                tint = if (playerState.playbackSpeed != 1.0f || playerState.playbackPitch != 1.0f) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("Speed", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("player_speed_btn")
                    )
                    AssistChip(
                        onClick = { drivingMode = true },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.DirectionsCar,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("Drive", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("player_drive_mode_btn")
                    )
                    AssistChip(
                        onClick = { onSetAmbientMode(true) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Fullscreen,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("Ambient", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("player_ambient_btn")
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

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
                        compactLandscape = false,
                        isVideoFullscreen = isVideoFullscreen,
                        totalDurationMs = totalDuration,
                        lyricsState = lyricsState,
                        translationState = translationState,
                        positionMsFlow = positionMsFlow,
                        onSeekTo = onSeekTo,
                        onRetryLyrics = onRetryLyrics,
                        onTranslateLyrics = onTranslateLyrics,
                        onClearTranslation = onClearTranslation,
                        onShareLyricLine = { line -> onShareLyricLine(track, line) },
                        onRefreshVideo = onRefreshYouTubeVideo,
                        onTryNextVideoCandidate = onTryNextVideoCandidate,
                        onEnterFullscreenVideo = { isVideoFullscreen = true },
                        onSwitchToSong = { onSelectContentMode(PlayerContentMode.SONG) },
                        onSkipNext = onSkipNext,
                        onSparkFlow = { vibe -> onSparkFlowWithVibe(track, vibe) }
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

                PlayerSeekbarSection(
                    positionMsFlow = positionMsFlow,
                    totalDuration = totalDuration,
                    playerState = playerState,
                    useLightTrack = false,
                    onSeekTo = onSeekTo
                )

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

                    RotatingScallopedPlayButton(
                        isPlaying = playerState.isPlaying,
                        isBuffering = playerState.isBuffering,
                        playIcon = Icons.Filled.PlayArrow,
                        pauseIcon = Icons.Filled.Pause,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        size = 76.dp,
                        iconSize = 36.dp,
                        onClick = onTogglePlayPause,
                        testTag = "player_play_pause_btn",
                        lobes = 10,
                        rotationDurationMs = 8000
                    )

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
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f),
                    tonalElevation = 4.dp,
                    border = BorderStroke(
                        width = 0.85.dp,
                        brush = Brush.horizontalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.16f),
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            )
                        )
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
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

        // Fullscreen Video Overlay (synced muted video + live app HD audio)
        AnimatedVisibility(
            visible = isVideoFullscreen &&
                playerState.contentMode == PlayerContentMode.VIDEO &&
                !showLyrics &&
                !drivingMode &&
                !ambientMode,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            FullscreenVideoOverlay(
                track = track,
                playerState = playerState,
                positionMsFlow = positionMsFlow,
                totalDurationMs = totalDuration,
                onTogglePlayPause = onTogglePlayPause,
                onSkipPrevious = onSkipPrevious,
                onSkipNext = onSkipNext,
                onSeekTo = onSeekTo,
                onSetPlaybackSpeed = onSetPlaybackSpeed,
                onRefreshVideo = onRefreshYouTubeVideo,
                onTryNextVideoCandidate = onTryNextVideoCandidate,
                onExitFullscreen = { isVideoFullscreen = false }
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

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (playerState.autoCreateQueueEnabled) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    },
                    border = BorderStroke(
                        0.75.dp,
                        if (playerState.autoCreateQueueEnabled) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (playerState.isAutoQueueing || playerState.isSparkingFlow) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (playerState.autoCreateQueueEnabled) {
                                        "AI Auto-Queue · ${playerState.flowVibeLabel}"
                                    } else {
                                        "AI Auto-Queue Paused"
                                    },
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        playerState.isAutoQueueing || playerState.isSparkingFlow ->
                                            "AI is adding matching zero-repeat tracks…"
                                        playerState.autoCreateQueueEnabled ->
                                            "Auto-queues Desi & vibe-matched songs at end"
                                        else ->
                                            "Turn on to keep endless AI picks playing"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Switch(
                            checked = playerState.autoCreateQueueEnabled,
                            onCheckedChange = onToggleAutoQueue,
                            modifier = Modifier.testTag("queue_ai_auto_switch")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistChip(
                        onClick = onFillAiQueue,
                        enabled = !playerState.isAutoQueueing && !playerState.isSparkingFlow,
                        leadingIcon = {
                            if (playerState.isAutoQueueing || playerState.isSparkingFlow) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        },
                        label = {
                            Text(
                                text = if (playerState.isAutoQueueing) "Adding…" else "+ 25 AI",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        },
                        modifier = Modifier.testTag("queue_fill_ai_btn")
                    )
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Next in Queue",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Hold & drag to reorder",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))

                val queueListState = rememberLazyListState()
                val hapticFeedback = LocalHapticFeedback.current
                val currentQueueState by rememberUpdatedState(playerState.queue)
                val queueKeys = remember(playerState.queue) {
                    val counts = HashMap<String, Int>(playerState.queue.size)
                    playerState.queue.map { track ->
                        val c = (counts[track.id] ?: 0) + 1
                        counts[track.id] = c
                        if (c == 1) "q_${track.id}" else "q_${track.id}_dup$c"
                    }
                }
                var draggedIndex by remember { mutableStateOf<Int?>(null) }
                var dragDeltaY by remember { mutableFloatStateOf(0f) }

                LazyColumn(
                    state = queueListState,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .height(340.dp)
                        .testTag("queue_lazy_list")
                ) {
                    itemsIndexed(
                        items = playerState.queue,
                        key = { index, _ -> queueKeys[index] }
                    ) { index, item ->
                        val itemKey = queueKeys[index]
                        val currentItemIndex by rememberUpdatedState(index)
                        val active = index == playerState.currentIndex
                        val isDragged = draggedIndex == index
                        val itemDownloading = item.id in downloadingIds
                        val itemDownloaded = item.isDownloaded || item.id in downloadedIds

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = when {
                                isDragged -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                active -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f)
                                else -> MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.6f)
                            },
                            border = if (isDragged || active) {
                                BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = if (isDragged) 0.85f else 0.4f)
                                )
                            } else {
                                BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .zIndex(if (isDragged) 2f else 0f)
                                .graphicsLayer {
                                    if (isDragged) {
                                        translationY = dragDeltaY
                                        scaleX = 1.02f
                                        scaleY = 1.02f
                                    }
                                }
                                .pointerInput(itemKey, playerState.queue.size) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                            draggedIndex = currentItemIndex
                                            dragDeltaY = 0f
                                        },
                                        onDragEnd = {
                                            draggedIndex = null
                                            dragDeltaY = 0f
                                        },
                                        onDragCancel = {
                                            draggedIndex = null
                                            dragDeltaY = 0f
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val fromIdx = draggedIndex ?: return@detectDragGesturesAfterLongPress
                                            dragDeltaY += dragAmount.y
                                            val visibleItems = queueListState.layoutInfo.visibleItemsInfo
                                            val currentInfo = visibleItems.firstOrNull { it.index == fromIdx }
                                                ?: return@detectDragGesturesAfterLongPress
                                            val draggedCenter = currentInfo.offset + currentInfo.size / 2f + dragDeltaY

                                            val targetInfo = visibleItems.firstOrNull { info ->
                                                info.index != fromIdx &&
                                                    draggedCenter >= info.offset &&
                                                    draggedCenter <= info.offset + info.size
                                            }
                                            if (targetInfo != null && targetInfo.index in currentQueueState.indices) {
                                                val toIdx = targetInfo.index
                                                val offsetShift = currentInfo.offset - targetInfo.offset
                                                onMoveQueueItem(fromIdx, toIdx)
                                                draggedIndex = toIdx
                                                dragDeltaY += offsetShift
                                                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    )
                                }
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onJumpToQueueIndex(index) }
                                .testTag("queue_item_${index}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 8.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DragHandle,
                                    contentDescription = "Hold and drag to reorder",
                                    tint = if (isDragged) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    modifier = Modifier
                                        .padding(end = 6.dp)
                                        .size(20.dp)
                                )
                                ArtworkImage(
                                    artworkUrl = item.artworkUrl,
                                    contentDescription = item.title,
                                    modifier = Modifier.size(44.dp),
                                    cornerRadius = 10.dp,
                                    maxSizePx = 160
                                )
                                Spacer(modifier = Modifier.width(10.dp))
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
                                        style = MaterialTheme.typography.bodySmall,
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
                                            .padding(horizontal = 4.dp)
                                            .size(16.dp)
                                    )
                                }

                                if (item.source != TrackSource.LOCAL) {
                                    IconButton(
                                        onClick = { if (!itemDownloading && !itemDownloaded) onDownloadTrack(item) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("queue_download_btn_${index}")
                                    ) {
                                        when {
                                            itemDownloading -> CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp
                                            )
                                            itemDownloaded -> Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = "Downloaded offline",
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            else -> Icon(
                                                imageVector = Icons.Filled.Download,
                                                contentDescription = "Download ${item.title}",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        showQueueSheet = false
                                        onOpenOptions(item)
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("queue_more_btn_${index}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.MoreVert,
                                        contentDescription = "Options for ${item.title}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                if (!active) {
                                    IconButton(
                                        onClick = { onRemoveQueueIndex(index) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("queue_remove_btn_${index}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Remove from queue",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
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

    // Sleep Timer Dialog
    if (showSleepDialog) {
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            title = { Text("Sleep Timer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SleepTimerOption.entries.forEach { option ->
                        val selected = playerState.activeSleepTimer == option
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                width = if (selected) 1.dp else 0.7.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onSelectSleepTimer(option)
                                    showSleepDialog = false
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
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
    compact: Boolean = false,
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
                val title = if (compact && mode == PlayerContentMode.MUSIC_FLOW) "Flow" else mode.label
                Surface(
                    shape = CircleShape,
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onSelectMode(mode) }
                        .testTag("player_mode_${mode.name.lowercase()}")
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        modifier = Modifier.padding(
                            horizontal = if (compact) 10.dp else 12.dp,
                            vertical = 7.dp
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerSeekbarSection(
    positionMsFlow: StateFlow<Long>,
    totalDuration: Long,
    playerState: PlayerUiState,
    useLightTrack: Boolean,
    onSeekTo: (Long) -> Unit
) {
    val livePositionMs by positionMsFlow.collectAsStateWithLifecycle()
    var isSeeking by remember { mutableStateOf(false) }
    var sliderDragMs by remember { mutableFloatStateOf(0f) }
    val displayPositionMs = if (isSeeking) sliderDragMs.toLong() else livePositionMs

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
        colors = if (useLightTrack) {
            SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
            )
        } else {
            SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
            )
        },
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
}

@Composable
private fun PlayerCenterStage(
    track: Track,
    playerState: PlayerUiState,
    playerStyle: PlayerStyle,
    showLyrics: Boolean,
    compactLandscape: Boolean,
    isVideoFullscreen: Boolean,
    totalDurationMs: Long,
    lyricsState: LyricsUiState,
    translationState: LyricsTranslationUiState,
    positionMsFlow: StateFlow<Long>,
    onSeekTo: (Long) -> Unit,
    onRetryLyrics: (Track) -> Unit,
    onTranslateLyrics: (Track, String) -> Unit,
    onClearTranslation: () -> Unit,
    onShareLyricLine: (String) -> Unit,
    onRefreshVideo: () -> Unit,
    onTryNextVideoCandidate: () -> Unit,
    onEnterFullscreenVideo: () -> Unit,
    onSwitchToSong: () -> Unit,
    onSkipNext: () -> Unit,
    onSparkFlow: (String?) -> Unit
) {
    AnimatedContent(
        targetState = if (showLyrics) "LYRICS" else playerState.contentMode.name,
        label = "player_center_content"
    ) { stage ->
        when (stage) {
            "LYRICS" -> {
                val positionMs by positionMsFlow.collectAsStateWithLifecycle()
                LyricsPanel(
                    lyricsState = lyricsState,
                    translationState = translationState,
                    positionMs = positionMs,
                    durationMs = totalDurationMs,
                    onSeekTo = onSeekTo,
                    onRetryLyrics = { onRetryLyrics(track) },
                    onTranslateLyrics = { lang -> onTranslateLyrics(track, lang) },
                    onClearTranslation = onClearTranslation,
                    onShareLyricLine = onShareLyricLine
                )
            }

            PlayerContentMode.VIDEO.name -> {
                if (isVideoFullscreen) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color.Black)
                    )
                } else {
                    MusicVideoStage(
                        track = track,
                        videoId = playerState.activeYouTubeVideoId,
                        directVideoUrl = playerState.activeVideoUrl,
                        isPlaying = playerState.isPlaying,
                        isLoadingVideo = playerState.isLoadingVideo,
                        playbackSpeed = playerState.playbackSpeed,
                        positionMsFlow = positionMsFlow,
                        compactLandscape = compactLandscape,
                        isFullscreen = false,
                        onRefreshVideo = onRefreshVideo,
                        onTryNextVideoCandidate = onTryNextVideoCandidate,
                        onToggleFullscreen = onEnterFullscreenVideo,
                        onSwitchToSong = onSwitchToSong
                    )
                }
            }

            PlayerContentMode.MUSIC_FLOW.name -> {
                MusicFlowStage(
                    track = track,
                    nextTrack = playerState.queue.getOrNull(playerState.currentIndex + 1),
                    isPlaying = playerState.isPlaying,
                    isSparkingFlow = playerState.isSparkingFlow,
                    flowVibeLabel = playerState.flowVibeLabel,
                    compactLandscape = compactLandscape,
                    onSkipNext = onSkipNext,
                    onSparkFlow = onSparkFlow
                )
            }

            else -> {
                if (playerStyle == PlayerStyle.VINYL_GLASS) {
                    VinylGlassArtwork(
                        artworkUrl = track.artworkUrl,
                        title = track.title,
                        isPlaying = playerState.isPlaying,
                        compactLandscape = compactLandscape
                    )
                } else {
                    val primaryColor = MaterialTheme.colorScheme.primary
                    val tertiaryColor = MaterialTheme.colorScheme.tertiary
                    val artScale by animateFloatAsState(
                        targetValue = if (playerState.isPlaying) 1.0f else 0.94f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessLow
                        ),
                        label = "player_art_scale"
                    )
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithCache {
                                val haloRadius = minOf(size.width, size.height) * 0.56f
                                val c = Offset(size.width / 2f, size.height / 2f)
                                val haloBrush = Brush.radialGradient(
                                    colors = listOf(
                                        primaryColor.copy(alpha = if (playerState.isPlaying) 0.28f else 0.14f),
                                        tertiaryColor.copy(alpha = if (playerState.isPlaying) 0.14f else 0.06f),
                                        Color.Transparent
                                    ),
                                    center = c,
                                    radius = haloRadius
                                )
                                onDrawBehind {
                                    drawCircle(brush = haloBrush, radius = haloRadius, center = c)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val side = minOf(maxWidth * 0.88f, maxHeight * 0.92f)
                        val artCorner = if (compactLandscape) 22.dp else 28.dp
                        Surface(
                            shape = RoundedCornerShape(artCorner),
                            tonalElevation = 8.dp,
                            shadowElevation = if (playerState.isPlaying) 20.dp else 10.dp,
                            border = BorderStroke(
                                width = 1.2.dp,
                                brush = Brush.linearGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.24f),
                                        primaryColor.copy(alpha = if (playerState.isPlaying) 0.55f else 0.22f),
                                        tertiaryColor.copy(alpha = 0.24f)
                                    )
                                )
                            ),
                            modifier = Modifier
                                .size(side)
                                .graphicsLayer {
                                    scaleX = artScale
                                    scaleY = artScale
                                }
                        ) {
                            ArtworkImage(
                                artworkUrl = track.artworkUrl,
                                contentDescription = "${track.title} cover art",
                                modifier = Modifier.fillMaxSize(),
                                cornerRadius = artCorner,
                                maxSizePx = 720
                            )
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Media3OptIn(UnstableApi::class)
@Composable
private fun MusicVideoStage(
    track: Track,
    videoId: String?,
    directVideoUrl: String? = null,
    isPlaying: Boolean,
    isLoadingVideo: Boolean,
    playbackSpeed: Float = 1.0f,
    videoFitMode: String = "FIT",
    videoQuality: String = "720p",
    positionMsFlow: StateFlow<Long>,
    compactLandscape: Boolean,
    isFullscreen: Boolean,
    onRefreshVideo: () -> Unit,
    onTryNextVideoCandidate: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onSwitchToSong: () -> Unit
) {
    val context = LocalContext.current
    var reloadKey by remember { mutableIntStateOf(0) }
    var failedVideoId by remember(track.id, reloadKey) { mutableStateOf<String?>(null) }
    var webViewFailedFallback by remember(track.id, reloadKey) { mutableStateOf(false) }

    val validVideoId = videoId?.takeIf { it.isNotBlank() && it != failedVideoId }
    val validDirectUrl = directVideoUrl?.takeIf { it.isNotBlank() }
    val iframeHtml = remember(validVideoId, reloadKey) {
        validVideoId?.let { id -> buildMutedSyncVideoHtml(id) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isFullscreen) Modifier.fillMaxSize() else Modifier)
            .testTag("player_video_stage"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = if (isFullscreen) Arrangement.Center else Arrangement.Top
    ) {
        Box(
            modifier = Modifier
                .then(
                    when {
                        isFullscreen -> Modifier.fillMaxSize()
                        compactLandscape -> Modifier.weight(1f, fill = false).aspectRatio(16f / 9f)
                        else -> Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                    }
                )
                .clip(RoundedCornerShape(if (isFullscreen) 0.dp else 22.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            when {
                isLoadingVideo && validVideoId == null && validDirectUrl == null -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White)
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Finding HD music video…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                    }
                }

                // Prefer direct HD MP4/M4V video stream cleanly if YouTube embed failed or is unavailable
                validDirectUrl != null && (webViewFailedFallback || validVideoId == null) -> {
                    NativeDirectVideoPlayer(
                        videoUrl = validDirectUrl,
                        isPlaying = isPlaying,
                        playbackSpeed = playbackSpeed,
                        positionMsFlow = positionMsFlow,
                        videoFitMode = videoFitMode,
                        isFullscreen = isFullscreen,
                        onToggleFullscreen = onToggleFullscreen
                    )
                }

                iframeHtml != null && validVideoId != null -> {
                    val webView = remember(context) {
                        runCatching {
                            WebView(context).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                setBackgroundColor(android.graphics.Color.BLACK)
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    mediaPlaybackRequiresUserGesture = false
                                    loadWithOverviewMode = true
                                    useWideViewPort = true
                                    mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                    cacheMode = WebSettings.LOAD_DEFAULT
                                    javaScriptCanOpenWindowsAutomatically = true
                                    databaseEnabled = true
                                }
                                android.webkit.CookieManager.getInstance().setAcceptCookie(true)
                                android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                webChromeClient = WebChromeClient()
                            }
                        }.getOrNull()
                    }

                    if (webView == null) {
                        if (validDirectUrl != null) {
                            NativeDirectVideoPlayer(
                                videoUrl = validDirectUrl,
                                isPlaying = isPlaying,
                                playbackSpeed = playbackSpeed,
                                positionMsFlow = positionMsFlow,
                                videoFitMode = videoFitMode,
                                isFullscreen = isFullscreen,
                                onToggleFullscreen = onToggleFullscreen
                            )
                        } else {
                            VideoUnavailableAudioFallback(track = track, isPlaying = isPlaying)
                        }
                    } else {
                        var webViewDisposed by remember(webView) { mutableStateOf(false) }
                        var lastLoadedKey by remember(webView) { mutableStateOf<String?>(null) }
                        var lastSyncSec by remember(webView, validVideoId) { mutableIntStateOf(-10) }
                        var lastSyncedPlaying by remember(webView, validVideoId) { mutableStateOf<Boolean?>(null) }

                        DisposableEffect(webView, validVideoId) {
                            webView.webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    return false
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?
                                ): Boolean {
                                    webViewDisposed = true
                                    failedVideoId = validVideoId
                                    webViewFailedFallback = true
                                    return true
                                }
                            }
                            val bridge = object {
                                @JavascriptInterface
                                fun onVideoError(code: Int) {
                                    if (webViewDisposed) return
                                    runCatching {
                                        webView.post {
                                            if (!webViewDisposed && failedVideoId != validVideoId) {
                                                failedVideoId = validVideoId
                                                onTryNextVideoCandidate()
                                                if (validDirectUrl != null) {
                                                    webViewFailedFallback = true
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            runCatching { webView.addJavascriptInterface(bridge, "ArythmVideoBridge") }
                            onDispose {
                                runCatching { webView.removeJavascriptInterface("ArythmVideoBridge") }
                            }
                        }

                        DisposableEffect(webView) {
                            onDispose {
                                webViewDisposed = true
                                runCatching {
                                    webView.stopLoading()
                                    webView.onPause()
                                    (webView.parent as? ViewGroup)?.removeView(webView)
                                    webView.removeAllViews()
                                    webView.destroy()
                                }
                            }
                        }

                        AndroidView(
                            factory = { webView },
                            update = { view ->
                                if (webViewDisposed) return@AndroidView
                                val key = "$validVideoId-$reloadKey"
                                if (lastLoadedKey != key) {
                                    lastLoadedKey = key
                                    runCatching {
                                        view.loadDataWithBaseURL(
                                            "https://www.youtube-nocookie.com",
                                            iframeHtml,
                                            "text/html",
                                            "utf-8",
                                            null
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        // Transparent touch shield keeps clean video surface without external tap chrome
                        if (!isFullscreen) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable(onClick = onToggleFullscreen)
                            )
                        }

                        // Sync HUD fit mode, speed, and quality dynamically to WebView without recomposing
                        LaunchedEffect(videoFitMode, playbackSpeed, videoQuality, validVideoId, reloadKey, webViewDisposed) {
                            if (webViewDisposed) return@LaunchedEffect
                            runCatching {
                                webView.evaluateJavascript(
                                    "if (window.updateVideoHudOptions) { window.updateVideoHudOptions('$videoFitMode', $playbackSpeed, '$videoQuality'); }",
                                    null
                                )
                            }
                        }

                        // Tight 350ms audio-video sync ticker: syncs play/pause, seeks immediately, and updates pendingSec for ready/buffered resync
                        LaunchedEffect(isPlaying, playbackSpeed, validVideoId, reloadKey, webViewDisposed) {
                            var lastExpectedMs = positionMsFlow.value
                            var firstTick = true
                            while (isActive && !webViewDisposed) {
                                val currentAudioMs = positionMsFlow.value
                                val targetSecFloat = (currentAudioMs / 1000.0).coerceAtLeast(0.0)
                                val playingChanged = lastSyncedPlaying != isPlaying
                                val jumpMs = abs(currentAudioMs - lastExpectedMs)
                                val forceSeek = firstTick || playingChanged || jumpMs > 950L

                                if (forceSeek || abs((currentAudioMs / 1000).toInt() - lastSyncSec) >= 1) {
                                    lastSyncedPlaying = isPlaying
                                    lastSyncSec = (currentAudioMs / 1000L).toInt().coerceAtLeast(0)
                                    runCatching {
                                        webView.evaluateJavascript(
                                            "if (window.syncVideoState) { window.syncVideoState($isPlaying, $targetSecFloat, $forceSeek); }",
                                            null
                                        )
                                    }
                                }
                                firstTick = false
                                lastExpectedMs = if (isPlaying) {
                                    currentAudioMs + (350f * playbackSpeed).toLong()
                                } else {
                                    currentAudioMs
                                }
                                delay(350L)
                            }
                        }
                    }
                }

                validDirectUrl != null -> {
                    NativeDirectVideoPlayer(
                        videoUrl = validDirectUrl,
                        isPlaying = isPlaying,
                        playbackSpeed = playbackSpeed,
                        positionMsFlow = positionMsFlow,
                        videoFitMode = videoFitMode,
                        isFullscreen = isFullscreen,
                        onToggleFullscreen = onToggleFullscreen
                    )
                }

                else -> {
                    VideoUnavailableAudioFallback(track = track, isPlaying = isPlaying)
                }
            }

            if (!isFullscreen) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.6f)
                    ) {
                        IconButton(
                            onClick = {
                                failedVideoId = null
                                webViewFailedFallback = false
                                reloadKey++
                                onRefreshVideo()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("video_reload_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Reload video",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.6f)
                    ) {
                        IconButton(
                            onClick = onToggleFullscreen,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("video_fullscreen_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Fullscreen,
                                contentDescription = "Fullscreen video",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }

        if (!isFullscreen) {
            Spacer(modifier = Modifier.height(if (compactLandscape) 4.dp else 8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (validDirectUrl != null && (webViewFailedFallback || validVideoId == null)) {
                        "HD Video synced with app audio"
                    } else {
                        "Video synced with app audio"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = onToggleFullscreen) {
                        Icon(Icons.Filled.Fullscreen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Fullscreen")
                    }
                    TextButton(onClick = onSwitchToSong) {
                        Text("Audio Mode")
                    }
                }
            }
        }
    }
}

@Media3OptIn(UnstableApi::class)
@Composable
private fun NativeDirectVideoPlayer(
    videoUrl: String,
    isPlaying: Boolean,
    playbackSpeed: Float,
    positionMsFlow: StateFlow<Long>,
    videoFitMode: String,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit
) {
    val context = LocalContext.current
    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
        }
    }

    LaunchedEffect(videoUrl) {
        exoPlayer.setMediaItem(MediaItem.fromUri(videoUrl))
        exoPlayer.prepare()
    }

    LaunchedEffect(videoUrl, isPlaying, playbackSpeed) {
        exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed.coerceIn(0.5f, 2.0f), 1.0f)
        if (isPlaying) {
            exoPlayer.play()
        } else {
            exoPlayer.pause()
        }
        var needsInitialSeek = true
        while (isActive) {
            if (exoPlayer.playbackState == Player.STATE_READY) {
                val audioPosMs = positionMsFlow.value.coerceAtLeast(0L)
                val videoDurMs = exoPlayer.duration
                val targetPosMs = if (videoDurMs > 0L && audioPosMs >= videoDurMs) {
                    audioPosMs % videoDurMs
                } else {
                    audioPosMs
                }
                val drift = abs(exoPlayer.currentPosition - targetPosMs)
                if (needsInitialSeek || drift > 850L) {
                    exoPlayer.seekTo(targetPosMs)
                    needsInitialSeek = false
                }
            }
            delay(350L)
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            runCatching { exoPlayer.release() }
        }
    }

    val resizeMode = when (videoFitMode) {
        "FILL" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        "ZOOM" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    player = exoPlayer
                    this.resizeMode = resizeMode
                    setKeepContentOnPlayerReset(true)
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) view.player = exoPlayer
                if (view.resizeMode != resizeMode) view.resizeMode = resizeMode
            },
            modifier = Modifier.fillMaxSize()
        )
        if (!isFullscreen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(onClick = onToggleFullscreen)
            )
        }
    }
}

@Composable
private fun VideoUnavailableAudioFallback(
    track: Track,
    isPlaying: Boolean
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        ArtworkImage(
            artworkUrl = track.artworkUrl,
            contentDescription = track.title,
            modifier = Modifier.fillMaxSize(),
            cornerRadius = 0.dp
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(16.dp)
        ) {
            EqualizerBars(
                isPlaying = isPlaying,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(width = 44.dp, height = 22.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Video stream unavailable for this track",
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Playing Full HD audio cleanly",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun FullscreenVideoOverlay(
    track: Track,
    playerState: PlayerUiState,
    positionMsFlow: StateFlow<Long>,
    totalDurationMs: Long,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onRefreshVideo: () -> Unit,
    onTryNextVideoCandidate: () -> Unit,
    onExitFullscreen: () -> Unit
) {
    BackHandler { onExitFullscreen() }
    var showHud by remember { mutableStateOf(true) }
    var videoFitMode by remember { mutableStateOf("FIT") }
    var videoQuality by remember { mutableStateOf("720p") }

    val speedLabel = when {
        abs(playerState.playbackSpeed - 0.75f) < 0.05f -> "0.75x"
        abs(playerState.playbackSpeed - 1.25f) < 0.05f -> "1.25x"
        abs(playerState.playbackSpeed - 1.5f) < 0.05f -> "1.5x"
        abs(playerState.playbackSpeed - 2.0f) < 0.05f -> "2.0x"
        else -> "1.0x"
    }

    LaunchedEffect(showHud, playerState.isPlaying) {
        if (showHud && playerState.isPlaying) {
            delay(4000L)
            showHud = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable { showHud = !showHud }
            .testTag("video_fullscreen_overlay")
    ) {
        MusicVideoStage(
            track = track,
            videoId = playerState.activeYouTubeVideoId,
            directVideoUrl = playerState.activeVideoUrl,
            isPlaying = playerState.isPlaying,
            isLoadingVideo = playerState.isLoadingVideo,
            playbackSpeed = playerState.playbackSpeed,
            videoFitMode = videoFitMode,
            videoQuality = videoQuality,
            positionMsFlow = positionMsFlow,
            compactLandscape = false,
            isFullscreen = true,
            onRefreshVideo = onRefreshVideo,
            onTryNextVideoCandidate = onTryNextVideoCandidate,
            onToggleFullscreen = onExitFullscreen,
            onSwitchToSong = onExitFullscreen
        )

        AnimatedVisibility(
            visible = showHud,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.76f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.88f)
                            )
                        )
                    )
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.55f),
                            modifier = Modifier.size(48.dp)
                        ) {
                            IconButton(
                                onClick = onExitFullscreen,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("video_back_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = track.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.75f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.Black.copy(alpha = 0.60f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { onExitFullscreen() }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.MusicNote,
                                        contentDescription = "Song",
                                        tint = Color.White.copy(alpha = 0.7f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Song",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.7f)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color.White.copy(alpha = 0.22f)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PlayArrow,
                                            contentDescription = "Video",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Video",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.Black.copy(alpha = 0.60f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                            modifier = Modifier
                                .clickable {
                                    videoFitMode = when (videoFitMode) {
                                        "FIT" -> "FILL"
                                        "FILL" -> "ZOOM"
                                        else -> "FIT"
                                    }
                                }
                                .testTag("video_fit_btn")
                        ) {
                            Text(
                                text = videoFitMode,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.Black.copy(alpha = 0.60f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                            modifier = Modifier
                                .clickable {
                                    val nextSpeed = when (speedLabel) {
                                        "1.0x" -> 1.25f
                                        "1.25x" -> 1.5f
                                        "1.5x" -> 2.0f
                                        "2.0x" -> 0.75f
                                        else -> 1.0f
                                    }
                                    onSetPlaybackSpeed(nextSpeed)
                                }
                                .testTag("video_speed_btn")
                        ) {
                            Text(
                                text = speedLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.Black.copy(alpha = 0.60f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                            modifier = Modifier
                                .clickable {
                                    videoQuality = when (videoQuality) {
                                        "720p" -> "1080p"
                                        "1080p" -> "Auto"
                                        else -> "720p"
                                    }
                                }
                                .testTag("video_quality_btn")
                        ) {
                            Text(
                                text = videoQuality,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Center Play/Pause and 10s Rewind/Forward Controls
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(36.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.45f),
                        modifier = Modifier.size(54.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val cur = positionMsFlow.value
                                onSeekTo(maxOf(0L, cur - 10000L))
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("video_rewind_10_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Replay10,
                                contentDescription = "Rewind 10 seconds",
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }

                    RotatingScallopedPlayButton(
                        isPlaying = playerState.isPlaying,
                        isBuffering = playerState.isBuffering,
                        playIcon = Icons.Filled.PlayArrow,
                        pauseIcon = Icons.Filled.Pause,
                        containerColor = Color.White,
                        contentColor = Color.Black,
                        size = 72.dp,
                        iconSize = 36.dp,
                        onClick = onTogglePlayPause,
                        testTag = "video_play_pause_btn",
                        lobes = 10,
                        rotationDurationMs = 6000
                    )

                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.45f),
                        modifier = Modifier.size(54.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val cur = positionMsFlow.value
                                onSeekTo(minOf(totalDurationMs, cur + 10000L))
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("video_forward_10_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Forward10,
                                contentDescription = "Forward 10 seconds",
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }

                VideoSeekbarHud(
                    positionMsFlow = positionMsFlow,
                    totalDurationMs = totalDurationMs,
                    onSeekTo = onSeekTo,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun VideoSeekbarHud(
    positionMsFlow: StateFlow<Long>,
    totalDurationMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentPos by positionMsFlow.collectAsStateWithLifecycle()
    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }
    val currentMs = if (isDragging) {
        (dragProgress * totalDurationMs.coerceAtLeast(1L)).toLong()
    } else {
        currentPos
    }

    Column(modifier = modifier) {
        Slider(
            value = if (totalDurationMs > 0L) {
                if (isDragging) dragProgress else (currentPos.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
            } else 0f,
            onValueChange = { frac ->
                isDragging = true
                dragProgress = frac
            },
            onValueChangeFinished = {
                isDragging = false
                val targetMs = (dragProgress * totalDurationMs.coerceAtLeast(1L)).toLong()
                onSeekTo(targetMs)
            },
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.35f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("video_seek_slider")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatDurationMs(currentMs),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White
            )
            Text(
                text = formatDurationMs(totalDurationMs),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White.copy(alpha = 0.85f)
            )
        }
    }
}

private fun buildMutedSyncVideoHtml(videoId: String): String {
    val safeId = videoId.replace(Regex("[^A-Za-z0-9_-]"), "")
    return """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
          <meta name="referrer" content="strict-origin-when-cross-origin">
          <style>
            html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: #000; overflow: hidden; }
            #player { position: fixed; inset: 0; width: 100%; height: 100%; transform-origin: center center; transition: transform 0.2s ease; }
            #player.fit { object-fit: contain; transform: scale(1.0); }
            #player.fill { object-fit: cover; transform: scale(1.18); }
            #player.zoom { object-fit: cover; transform: scale(1.38); }
          </style>
        </head>
        <body>
          <div id="player" class="fit"></div>
          <script>
            var tag = document.createElement('script');
            tag.src = "https://www.youtube.com/iframe_api";
            var firstScriptTag = document.getElementsByTagName('script')[0];
            firstScriptTag.parentNode.insertBefore(tag, firstScriptTag);

            var player = null;
            var pendingPlay = true;
            var pendingSec = 0;
            var pendingRate = 1.0;

            function onYouTubeIframeAPIReady() {
              player = new YT.Player('player', {
                host: 'https://www.youtube-nocookie.com',
                videoId: '$safeId',
                playerVars: {
                  autoplay: 1,
                  mute: 1,
                  controls: 0,
                  modestbranding: 1,
                  rel: 0,
                  iv_load_policy: 3,
                  playsinline: 1,
                  fs: 0,
                  disablekb: 1,
                  origin: 'https://www.youtube-nocookie.com'
                },
                events: {
                  onReady: function(e) {
                    try {
                      e.target.mute();
                      if (e.target.setPlaybackRate) e.target.setPlaybackRate(pendingRate);
                      if (pendingSec >= 0.5) e.target.seekTo(pendingSec, true);
                      if (pendingPlay) e.target.playVideo(); else e.target.pauseVideo();
                    } catch (err) {}
                  },
                  onStateChange: function(e) {
                    try {
                      if (e.data === 1 && player && player.getCurrentTime) {
                        var cur = player.getCurrentTime();
                        if (Math.abs(cur - pendingSec) > 2.5) {
                          player.seekTo(pendingSec, true);
                        }
                        if (player.setPlaybackRate) player.setPlaybackRate(pendingRate);
                      }
                    } catch (err) {}
                  },
                  onError: function(e) {
                    if (window.ArythmVideoBridge && window.ArythmVideoBridge.onVideoError) {
                      window.ArythmVideoBridge.onVideoError(e.data || 0);
                    }
                  }
                }
              });
            }

            window.updateVideoHudOptions = function(fitMode, rate, quality) {
              var el = document.getElementById('player');
              if (el) {
                el.className = (fitMode === 'FILL') ? 'fill' : (fitMode === 'ZOOM' ? 'zoom' : 'fit');
              }
              pendingRate = Number(rate) || 1.0;
              if (player) {
                try {
                  if (player.setPlaybackRate) player.setPlaybackRate(pendingRate);
                  if (player.setPlaybackQuality && quality) {
                    var q = (quality === '1080p') ? 'hd1080' : ((quality === '720p') ? 'hd720' : 'default');
                    player.setPlaybackQuality(q);
                  }
                } catch (err) {}
              }
            };

            window.syncVideoState = function(shouldPlay, targetSec, forceSeek) {
              pendingPlay = !!shouldPlay;
              pendingSec = Number(targetSec) || 0;
              if (!player || typeof player.getPlayerState !== 'function') return;
              try {
                player.mute();
                var cur = (player.getCurrentTime && player.getCurrentTime()) || 0;
                var threshold = forceSeek ? 0.6 : 2.5;
                if (Math.abs(cur - pendingSec) > threshold) {
                  player.seekTo(pendingSec, true);
                }
                var st = player.getPlayerState();
                if (pendingPlay && st !== 1 && st !== 3) {
                  player.playVideo();
                } else if (!pendingPlay && st === 1) {
                  player.pauseVideo();
                }
              } catch (err) {}
            };
          </script>
        </body>
        </html>
    """.trimIndent()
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
        color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (highlighted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        border = if (!highlighted) {
            BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        } else {
            null
        },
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
    isSparkingFlow: Boolean = false,
    flowVibeLabel: String = "Auto Match",
    compactLandscape: Boolean = false,
    onSkipNext: () -> Unit = {},
    onSparkFlow: (String?) -> Unit
) {
    val flowVibes = remember {
        listOf(
            "Auto Match",
            "Bollywood",
            "Punjabi",
            "Haryanvi",
            "Bhojpuri",
            "Romantic",
            "Energy Boost",
            "Midnight Chill"
        )
    }
    val staticHaloState: State<Float> = remember { mutableFloatStateOf(1.0f) }
    val haloScaleState: State<Float> = if (isPlaying) {
        val pulseTransition = rememberInfiniteTransition(label = "music_flow_pulse")
        pulseTransition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.09f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "flow_halo_scale"
        )
    } else {
        staticHaloState
    }
    val primaryColor = MaterialTheme.colorScheme.primary
    val haloBrush = remember(primaryColor, isPlaying) {
        Brush.radialGradient(
            listOf(
                primaryColor.copy(alpha = if (isPlaying) 0.34f else 0.14f),
                Color.Transparent
            )
        )
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .testTag("player_music_flow_stage")
    ) {
        Box(
            modifier = Modifier
                .size(if (compactLandscape) 126.dp else 188.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        val s = haloScaleState.value
                        scaleX = s
                        scaleY = s
                    }
                    .clip(CircleShape)
                    .background(haloBrush)
            )
            Box(
                modifier = Modifier
                    .size(if (compactLandscape) 114.dp else 168.dp)
                    .clip(CircleShape)
                    .border(2.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.72f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                ArtworkImage(
                    artworkUrl = track.artworkUrl,
                    contentDescription = track.title,
                    modifier = Modifier.size(if (compactLandscape) 104.dp else 156.dp),
                    cornerRadius = if (compactLandscape) 52.dp else 78.dp,
                    maxSizePx = 420
                )
            }
        }

        Spacer(modifier = Modifier.height(if (compactLandscape) 6.dp else 10.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EqualizerBars(
                isPlaying = isPlaying,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(width = 32.dp, height = if (compactLandscape) 14.dp else 18.dp)
            )
            Text(
                text = "MUSIC FLOW · ${flowVibeLabel.uppercase()}",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
        }

        if (!compactLandscape) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
            ) {
                flowVibes.forEach { vibe ->
                    val active = vibe.equals(flowVibeLabel, ignoreCase = true)
                    Surface(
                        shape = CircleShape,
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            0.75.dp,
                            if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(enabled = !isSparkingFlow) { onSparkFlow(vibe) }
                            .testTag("music_flow_vibe_${vibe.lowercase().replace(" ", "_")}")
                    ) {
                        Text(
                            text = vibe,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            if (nextTrack != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.8f),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onSkipNext)
                        .testTag("music_flow_up_next_card")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ArtworkImage(
                            artworkUrl = nextTrack.artworkUrl,
                            contentDescription = nextTrack.title,
                            modifier = Modifier.size(38.dp),
                            cornerRadius = 9.dp,
                            maxSizePx = 140
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "UP NEXT IN FLOW",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${nextTrack.title} · ${nextTrack.artist}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = "Skip to next in Flow",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(if (compactLandscape) 6.dp else 10.dp))

        Button(
            onClick = { onSparkFlow(flowVibeLabel) },
            enabled = !isSparkingFlow,
            shape = CircleShape,
            modifier = Modifier.testTag("music_flow_spark_btn")
        ) {
            if (isSparkingFlow) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isSparkingFlow) "Tuning AI Auto-Queue…" else "Refresh AI Flow")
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
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF06050A))
            .clickable(onClick = onTogglePlayPause)
            .padding(24.dp)
            .testTag("ambient_mode_overlay"),
        contentAlignment = Alignment.Center
    ) {
        val isLandscape = maxWidth > maxHeight && maxHeight < 520.dp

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

        if (isLandscape) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                ArtworkImage(
                    artworkUrl = track.artworkUrl,
                    contentDescription = track.title,
                    modifier = Modifier.size(180.dp),
                    cornerRadius = 26.dp
                )
                Column(horizontalAlignment = Alignment.Start) {
                    EqualizerBars(
                        isPlaying = isPlaying,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(width = 48.dp, height = 24.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        maxLines = 2
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.65f)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (isPlaying) "Tap anywhere to pause" else "Paused · Tap to resume",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.45f)
                    )
                }
            }
        } else {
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
    isPlaying: Boolean,
    compactLandscape: Boolean = false
) {
    val staticZeroState: State<Float> = remember { mutableFloatStateOf(0f) }
    val angleState: State<Float> = if (isPlaying) {
        val infiniteTransition = rememberInfiniteTransition(label = "vinyl_spin")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 12_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "vinyl_angle"
        )
    } else {
        staticZeroState
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val discSize = minOf(maxWidth * 0.78f, maxHeight * 0.78f, if (compactLandscape) 160.dp else 236.dp)
        val innerArtSize = discSize * 0.65f

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(discSize)
                    .graphicsLayer { rotationZ = angleState.value }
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
                    .drawBehind {
                        val grooveColor = Color.White.copy(alpha = 0.08f)
                        val maxR = size.minDimension / 2f
                        listOf(0.92f, 0.84f, 0.76f).forEach { factor ->
                            drawCircle(
                                color = grooveColor,
                                radius = maxR * factor,
                                style = Stroke(width = 1.2f)
                            )
                        }
                    }
                    .border(
                        width = 2.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                ArtworkImage(
                    artworkUrl = artworkUrl,
                    contentDescription = "$title vinyl label",
                    modifier = Modifier.size(innerArtSize),
                    cornerRadius = innerArtSize / 2,
                    maxSizePx = 512
                )
                Box(
                    modifier = Modifier
                        .size(if (compactLandscape) 18.dp else 24.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.background)
                        .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                )
            }

            Spacer(modifier = Modifier.height(if (compactLandscape) 6.dp else 12.dp))

            EqualizerBars(
                isPlaying = isPlaying,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(width = 36.dp, height = if (compactLandscape) 16.dp else 22.dp)
            )
        }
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
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050408))
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .testTag("driving_mode_overlay")
    ) {
        val isLandscape = maxWidth > maxHeight && maxHeight < 520.dp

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

        if (isLandscape) {
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(top = 36.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(0.42f)
                ) {
                    ArtworkImage(
                        artworkUrl = track.artworkUrl,
                        contentDescription = track.title,
                        modifier = Modifier.size(136.dp),
                        cornerRadius = 22.dp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(0.58f)
                ) {
                    DrivingControlsRow(
                        isPlaying = isPlaying,
                        onSkipPrevious = onSkipPrevious,
                        onTogglePlayPause = onTogglePlayPause,
                        onSkipNext = onSkipNext,
                        compact = true
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    DrivingFavoriteChip(isFavorite = isFavorite, onToggleFavorite = onToggleFavorite)
                }
            }
        } else {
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
                DrivingControlsRow(
                    isPlaying = isPlaying,
                    onSkipPrevious = onSkipPrevious,
                    onTogglePlayPause = onTogglePlayPause,
                    onSkipNext = onSkipNext,
                    compact = false
                )
                Spacer(modifier = Modifier.height(22.dp))
                DrivingFavoriteChip(isFavorite = isFavorite, onToggleFavorite = onToggleFavorite)
            }
        }
    }
}

@Composable
private fun DrivingControlsRow(
    isPlaying: Boolean,
    onSkipPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    compact: Boolean
) {
    val sideSize = if (compact) 70.dp else 86.dp
    val centerSize = if (compact) 84.dp else 104.dp
    Row(
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = Color(0xFF1E1B29),
            modifier = Modifier
                .size(sideSize)
                .clip(RoundedCornerShape(26.dp))
                .clickable(onClick = onSkipPrevious)
                .testTag("drive_prev_btn")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.SkipPrevious,
                    contentDescription = "Previous track",
                    tint = Color.White,
                    modifier = Modifier.size(if (compact) 34.dp else 40.dp)
                )
            }
        }

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .size(centerSize)
                .clip(CircleShape)
                .clickable(onClick = onTogglePlayPause)
                .testTag("drive_play_pause_btn")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(if (compact) 42.dp else 50.dp)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(26.dp),
            color = Color(0xFF1E1B29),
            modifier = Modifier
                .size(sideSize)
                .clip(RoundedCornerShape(26.dp))
                .clickable(onClick = onSkipNext)
                .testTag("drive_next_btn")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = "Next track",
                    tint = Color.White,
                    modifier = Modifier.size(if (compact) 34.dp else 40.dp)
                )
            }
        }
    }
}

@Composable
private fun DrivingFavoriteChip(
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit
) {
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
